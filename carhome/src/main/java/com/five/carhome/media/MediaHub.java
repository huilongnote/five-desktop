package com.five.carhome.media;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.five.carhome.core.Diag;
import com.five.carhome.core.LogX;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 音乐源调度：
 * 1) 原厂聚合器（UnionClient 连 com.gwm.app.media.union，酷狗等内置源走它）；
 * 2) 原厂媒体协议 App（网易云 com.gwm.app.media.neteasemusic、蓝牙音乐等，声明了
 *    com.gwm.app.media.action.session 的媒体服务；它们不在聚合器白名单里，需要直连）；
 * 3) 标准 MediaSession 的第三方 App（QQ 音乐等，走通知使用权服务 SessionMedia）。
 * 谁在播就显示谁；都没在播时显示最近活跃的那个；控制命令发给当前显示的那个源。
 */
public final class MediaHub {
    public interface Listener {
        /** 主线程回调。note 仅供日志/自检展示。 */
        void onState(MediaState state, String note);
    }

    private static final class Source {
        final String key;
        final MediaState state;
        final boolean third;
        final UnionClient client;
        long at = 0;

        Source(String key, MediaState state, boolean third, UnionClient client) {
            this.key = key;
            this.state = state;
            this.third = third;
            this.client = client;
        }
    }

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final UnionClient union;
    private final List<Source> sources = new ArrayList<>();
    private final Map<String, ComponentName> targets = new LinkedHashMap<>();
    private final Map<String, Source> gwmSources = new LinkedHashMap<>();
    private Source active;
    private Listener listener;
    private boolean gwmConnected = false;

    public MediaHub(Context ctx) {
        app = ctx.getApplicationContext();
        union = new UnionClient(app);
        final Source us = new Source("union", union.getState(), false, union);
        sources.add(us);
        union.setListener(new UnionClient.Listener() {
            @Override
            public void onState(MediaState st, String note) {
                us.at = SystemClock.elapsedRealtime();
                recompute("union:" + note);
            }
        });
        final Source ts = new Source("third", SessionMedia.getState(), true, null);
        sources.add(ts);
        SessionMedia.setListener(new SessionMedia.Listener() {
            @Override
            public void onState(MediaState st, String note) {
                ts.at = SystemClock.elapsedRealtime();
                recompute("third:" + note);
            }
        });
        discover();
        pickSource();
    }

    public void setListener(Listener l) {
        this.listener = l;
        pickSource();
    }

    private void discover() {
        try {
            Intent i = new Intent(UnionClient.ACTION_SESSION);
            i.addCategory(UnionClient.CATEGORY_SERVER);
            List<ResolveInfo> list = app.getPackageManager().queryIntentServices(i, 0);
            if (list != null) {
                for (ResolveInfo ri : list) {
                    ServiceInfo si = ri == null ? null : ri.serviceInfo;
                    if (si == null || si.packageName == null || si.name == null) continue;
                    if (UnionClient.UNION_PKG.equals(si.packageName)) continue;
                    Bundle md = si.metaData;
                    if (md == null || !md.containsKey("mediaType") || !md.containsKey("mediaMark")) continue;
                    targets.put(si.packageName, new ComponentName(si.packageName, si.name));
                }
            }
            LogX.i("MediaHub", "discovered gwm media services: " + targets.keySet());
            SessionMedia.setSkipPackages(targets.keySet());
        } catch (Throwable t) {
            LogX.w("MediaHub", "discover failed: " + Diag.safeText(t));
        }
    }

    /**
     * 连接所有原厂媒体协议 App（网易云、蓝牙音乐等）。开机 45 秒内不连，避免开机时把第三方音乐 App 的进程拉起来；
     * 之后每次桌面回到前台（onStart）都会补连。
     */
    private void connectGwmTargets() {
        if (gwmConnected) return;
        if (SystemClock.elapsedRealtime() < 45000L) return;
        gwmConnected = true;
        for (String pkg : targets.keySet()) {
            ensureGwm(pkg);
        }
    }

    private void ensureGwm(String pkg) {
        if (pkg == null || pkg.isEmpty() || gwmSources.containsKey(pkg)) return;
        ComponentName cn = targets.get(pkg);
        if (cn == null) return;
        final UnionClient c = new UnionClient(app, "Gwm:" + shortPkg(pkg), cn);
        final Source s = new Source(pkg, c.getState(), false, c);
        c.setListener(new UnionClient.Listener() {
            @Override
            public void onState(MediaState st, String note) {
                s.at = SystemClock.elapsedRealtime();
                recompute("gwm:" + pkg + ":" + note);
            }
        });
        gwmSources.put(pkg, s);
        sources.add(s);
        c.connect();
        LogX.i("MediaHub", "connect gwm media " + pkg + " -> " + cn.flattenToShortString());
    }

    private static String shortPkg(String pkg) {
        int i = pkg.lastIndexOf('.');
        return i >= 0 && i + 1 < pkg.length() ? pkg.substring(i + 1) : pkg;
    }

    private void pickSource() {
        Source best = null;
        boolean bestPlay = false;
        boolean bestHas = false;
        long bestAt = -1;
        for (Source s : sources) {
            boolean has = s.state.hasMedia;
            boolean play = has && s.state.isPlaying();
            if (best == null) {
                best = s;
                bestPlay = play;
                bestHas = has;
                bestAt = s.at;
                continue;
            }
            boolean better;
            if (play != bestPlay) better = play;
            else if (has != bestHas) better = has;
            else better = s.at > bestAt;
            if (better) {
                best = s;
                bestPlay = play;
                bestHas = has;
                bestAt = s.at;
            }
        }
        active = best;
    }

    private void recompute(String note) {
        pickSource();
        try {
            Diag.setMediaSummary("源=" + (active == null ? "?" : active.key) + " | " + stats());
        } catch (Throwable ignored) {
        }
        Listener l = listener;
        if (l != null) l.onState(getState(), note);
    }

    public MediaState getState() {
        return active == null ? union.getState() : active.state;
    }

    public boolean isUsingThird() {
        return active != null && active.third;
    }

    /** 当前显示源对应的包名（第三方 / 原厂协议 App）；原厂聚合器返回空串。 */
    public String activePackage() {
        Source a = active;
        if (a == null || "union".equals(a.key)) return "";
        if (a.third) return a.state.pkg == null ? "" : a.state.pkg;
        return a.key;
    }

    public boolean isConnected() {
        if (union.isConnected() || SessionMedia.isConnected()) return true;
        for (Source s : gwmSources.values()) {
            if (s.client != null && s.client.isConnected()) return true;
        }
        return false;
    }

    public String stats() {
        StringBuilder sb = new StringBuilder();
        sb.append("use=").append(active == null ? "?" : active.key);
        sb.append(" union[").append(union.stats()).append("]");
        for (Map.Entry<String, Source> e : gwmSources.entrySet()) {
            sb.append(" ").append(e.getKey()).append("[").append(e.getValue().client.stats()).append("]");
        }
        sb.append(" third[").append(SessionMedia.stats()).append("]");
        return sb.toString();
    }

    public void connect() {
        union.connect();
        connectGwmTargets();
        for (Source s : gwmSources.values()) {
            if (s.client != null) s.client.connect();
        }
    }

    public void disconnect() {
        union.disconnect();
        for (Source s : gwmSources.values()) {
            if (s.client != null) s.client.disconnect();
        }
        SessionMedia.setListener(null);
    }

    public void reconnectNow() {
        union.reconnectNow();
        for (Source s : gwmSources.values()) {
            if (s.client != null) s.client.reconnectNow();
        }
    }

    public void playPause() {
        Source a = active;
        if (a == null) {
            union.playPause();
            return;
        }
        if (a.third) SessionMedia.playPause();
        else if (a.client != null) a.client.playPause();
    }

    public void next() {
        Source a = active;
        if (a == null) {
            union.next();
            return;
        }
        if (a.third) SessionMedia.next();
        else if (a.client != null) a.client.next();
    }

    public void previous() {
        Source a = active;
        if (a == null) {
            union.previous();
            return;
        }
        if (a.third) SessionMedia.previous();
        else if (a.client != null) a.client.previous();
    }

    public void seekTo(long ms) {
        Source a = active;
        if (a == null) {
            union.seekTo(ms);
            return;
        }
        if (a.third) SessionMedia.seekTo(ms);
        else if (a.client != null) a.client.seekTo(ms);
    }
}
