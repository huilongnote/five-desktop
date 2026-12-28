package com.five.carhome.media;

import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.session.MediaControllerCompat;

import com.five.carhome.core.Diag;
import com.five.carhome.core.LogX;

import org.json.JSONObject;

/**
 * 长城原厂媒体协议客户端：连接带 com.gwm.app.media.action.session 的媒体服务（原厂聚合器 UnionControlService、
 * 网易云 NetEaseMusicBrowserService、蓝牙音乐 MediaBluetoothService 等），读它推出来的会话事件
 * （METADATA_CHANGED / PLAYBACK_STATE / POSITION_CHANGED_EVENT / MEDIA_CLEAR），并用 CONTROLLER_COMMAND_MEDIA_*
 * 命令做 播放暂停/上下曲/进度。默认构造连原厂聚合器；带 ComponentName 的构造连指定媒体服务。
 */
public final class UnionClient {
    public static final String UNION_PKG = "com.gwm.app.media.union";
    public static final String UNION_SVC = "com.gwm.app.media.union.server.UnionControlService";
    public static final String ACTION_SESSION = "com.gwm.app.media.action.session";
    public static final String CATEGORY_SERVER = "com.gwm.app.media.server";

    // 会话事件（UnionController.notify* 发出）
    private static final String EVT_META = "com.gwm.media.service.METADATA_CHANGED";
    private static final String EVT_STATE = "com.gwm.media.service.PLAYBACK_STATE";
    private static final String EVT_POS = "com.gwm.media.service.POSITION_CHANGED_EVENT";
    private static final String EVT_CLEAR = "com.gwm.media.service.MEDIA_CLEAR";
    private static final String EVT_ACTIVE = "com.gwm.media.service.PLAYER_ACTIVE_EVENT";
    private static final String KEY_META = "com.gwm.media.service.extra.METADATA_CHANGED";
    private static final String KEY_STATE = "com.gwm.media.service.extra.PLAYBACK_STATE";
    private static final String KEY_POS = "com.gwm.media.service.extra.PLAYER_POSITION";
    private static final String KEY_DISPLAY_ID = "BUNDLE_DISPLAY_ID";
    private static final String KEY_EXT_PKG = "extPkg";

    // 控制命令（CustomId.CONTROLLER_COMMAND_*，通过 session.onCommand 处理）
    private static final String CMD_LOAD_LAST = "CONTROLLER_COMMAND_LOAD_LAST_MEMORY";
    private static final String CMD_PLAY_PAUSE = "CONTROLLER_COMMAND_MEDIA_PLAY_PAUSE";
    private static final String CMD_NEXT = "CONTROLLER_COMMAND_MEDIA_SKIP_TO_NEXT";
    private static final String CMD_PREV = "CONTROLLER_COMMAND_MEDIA_SKIP_TO_PREVIOUS";
    private static final String CMD_SEEK = "CONTROLLER_COMMAND_MEDIA_SEEK_TO";
    private static final String KEY_SEEK_TO = "BUNDLE_SEEK_TO";

    public interface Listener {
        /** 主线程回调。note 仅供日志/自检展示。 */
        void onState(MediaState state, String note);
    }

    private final Context app;
    private final String tag;
    private final ComponentName comp;
    private final String targetPkg;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final MediaState state = new MediaState();
    private MediaBrowserCompat browser;
    private MediaControllerCompat ctrl;
    private Listener listener;
    private boolean connecting = false;
    private boolean closed = false;
    private int eventCount = 0;
    private int reconnectTry = 0;
    private String lastNote = "";
    private String lastPkg = "";
    private String lastMetaJson = "";
    private long lastMetaJsonAt = 0L;
    private String lastStateJson = "";
    private long lastStateJsonAt = 0L;
    private String lastDisplaySig = "";
    private boolean gotGwmMeta = false;
    private boolean gotGwmState = false;

    private final Runnable reconnectTask = new Runnable() {
        @Override
        public void run() {
            if (!closed && browser == null && !connecting) {
                LogX.i(tag, "reconnect attempt #" + reconnectTry);
                connect();
            }
        }
    };

    private final MediaControllerCompat.Callback controllerCallback = new MediaControllerCompat.Callback() {
        @Override
        public void onSessionEvent(String event, Bundle extras) {
            handleEvent(event, extras);
        }

        @Override
        public void onSessionDestroyed() {
            LogX.w(tag, "session destroyed");
            state.connected = false;
            notifyUi("session destroyed");
            scheduleReconnect();
        }

        @Override
        public void onMetadataChanged(android.support.v4.media.MediaMetadataCompat md) {
            if (gotGwmMeta || md == null) return;
            applyStandardMetadata(md);
        }

        @Override
        public void onPlaybackStateChanged(android.support.v4.media.session.PlaybackStateCompat ps) {
            if (gotGwmState || ps == null) return;
            int st = ps.getState();
            if (st != state.playState) {
                state.playState = st;
                notifyUi("stdState=" + st);
            }
            state.setPosition(ps.getPosition());
        }
    };

    private final MediaBrowserCompat.ConnectionCallback connectionCallback = new MediaBrowserCompat.ConnectionCallback() {
        @Override
        public void onConnected() {
            connecting = false;
            reconnectTry = 0;
            try {
                ctrl = new MediaControllerCompat(app, browser.getSessionToken());
                ctrl.registerCallback(controllerCallback, main);
                state.connected = true;
                LogX.i(tag, "onConnected, session=" + browser.getSessionToken());
                notifyUi("connected");
                requestState();
                seedFromController();
            } catch (Throwable t) {
                LogX.e(tag, "onConnected setup failed", t);
                state.connected = false;
                notifyUi("setup failed");
                scheduleReconnect();
            }
        }

        @Override
        public void onConnectionSuspended() {
            LogX.w(tag, "onConnectionSuspended");
            connecting = false;
            state.connected = false;
            notifyUi("suspended");
        }

        @Override
        public void onConnectionFailed() {
            LogX.e(tag, "onConnectionFailed (service not found / refused)");
            connecting = false;
            state.connected = false;
            releaseBrowser();
            notifyUi("connection failed");
            scheduleReconnect();
        }
    };

    public UnionClient(Context context) {
        this(context, "Union", new ComponentName(UNION_PKG, UNION_SVC));
    }

    public UnionClient(Context context, String tag, ComponentName comp) {
        this.app = context.getApplicationContext();
        this.tag = tag;
        this.comp = comp;
        this.targetPkg = comp.getPackageName() == null ? "" : comp.getPackageName();
    }

    public String getTargetPackage() {
        return targetPkg;
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    public MediaState getState() {
        return state;
    }

    public boolean isConnected() {
        return state.connected && ctrl != null;
    }

    public String stats() {
        return "connected=" + state.connected + " events=" + eventCount + " note=" + lastNote;
    }

    public void connect() {
        if (closed || browser != null || connecting) return;
        connecting = true;
        try {
            browser = new MediaBrowserCompat(app, comp, connectionCallback, null);
            browser.connect();
            LogX.i(tag, "connect() -> " + comp.flattenToShortString());
        } catch (Throwable t) {
            connecting = false;
            browser = null;
            LogX.e(tag, "connect() threw", t);
            state.connected = false;
            notifyUi("connect threw: " + Diag.safeText(t));
            scheduleReconnect();
        }
    }

    public void disconnect() {
        closed = true;
        main.removeCallbacks(reconnectTask);
        try {
            if (ctrl != null) ctrl.unregisterCallback(controllerCallback);
        } catch (Throwable ignored) {
        }
        ctrl = null;
        releaseBrowser();
        state.connected = false;
    }

    /** 断线后重连（设置页“重连多媒体”/ 桌面回到前台时调用）。 */
    public void reconnectNow() {
        closed = false;
        main.removeCallbacks(reconnectTask);
        try {
            if (ctrl != null) ctrl.unregisterCallback(controllerCallback);
        } catch (Throwable ignored) {
        }
        ctrl = null;
        releaseBrowser();
        state.connected = false;
        connecting = false;
        reconnectTry = 0;
        LogX.i(tag, "reconnectNow()");
        connect();
    }

    private void releaseBrowser() {
        MediaBrowserCompat b = browser;
        browser = null;
        if (b != null) {
            try {
                b.disconnect();
            } catch (Throwable ignored) {
            }
        }
    }

    private void scheduleReconnect() {
        if (closed) return;
        reconnectTry++;
        main.removeCallbacks(reconnectTask);
        long delay = Math.min(15000L, 3000L + reconnectTry * 2000L);
        main.postDelayed(reconnectTask, delay);
    }

    private void requestState() {
        if (ctrl == null) return;
        try {
            ctrl.sendCommand(CMD_LOAD_LAST, base(), null);
            LogX.i(tag, "sendCommand " + CMD_LOAD_LAST + " (request current state)");
        } catch (Throwable t) {
            LogX.e(tag, "requestState failed", t);
        }
    }

    private Bundle base() {
        Bundle b = new Bundle();
        b.putInt(KEY_DISPLAY_ID, 0);
        return b;
    }

    private void handleEvent(String event, Bundle extras) {
        if (event == null || extras == null) return;
        eventCount++;
        int displayId = extras.getInt(KEY_DISPLAY_ID, 0);
        String extPkg = extras.getString(KEY_EXT_PKG, "");
        if (displayId != 0) {
            // 其它屏（仪表/副驾）的事件不驱动中控桌面
            if (eventCount <= 60) {
                LogX.d(tag, "event " + event + " displayId=" + displayId + " extPkg=" + extPkg + " (ignored)");
            }
            return;
        }
        try {
            if (EVT_META.equals(event)) {
                String json = extras.getString(KEY_META);
                long now = SystemClock.elapsedRealtime();
                // 同一事件常被送达两次（毫秒级重复），1 秒内完全相同的元数据直接忽略，避免事件量与界面刷新翻倍
                if (json != null && json.equals(lastMetaJson) && now - lastMetaJsonAt < 1000L) return;
                lastMetaJson = json == null ? "" : json;
                lastMetaJsonAt = now;
                JSONObject o = new JSONObject(json == null ? "{}" : json);
                // 用户确认：桌面就显示播放源推来的原始标题（歌词行当标题正是想要的效果），不做还原。
                state.title = str(o, "title");
                state.artist = str(o, "artist");
                state.album = str(o, "album");
                state.subTitle = str(o, "subTitle");
                state.pkg = str(o, "pkg");
                state.coverUrl = str(o, "url");
                state.mediaId = str(o, "mediaId");
                long dur = o.optLong("duration", 0);
                state.durationMs = dur < 0 ? 0 : dur;
                state.disableNext = o.optBoolean("disableNext", false);
                state.disablePrevious = o.optBoolean("disablePrevious", false);
                if (state.pkg.isEmpty()) state.pkg = targetPkg;
                state.hasMedia = !state.title.isEmpty() || !state.coverUrl.isEmpty() || state.coverBmp != null;
                gotGwmMeta = true;
                if (!state.pkg.equals(lastPkg)) {
                    lastPkg = state.pkg;
                }
                String sig = state.title + "|" + state.artist + "|" + state.album + "|" + state.coverUrl
                        + "|" + state.durationMs + "|" + state.hasMedia + "|" + state.playState;
                if (!sig.equals(lastDisplaySig)) {
                    lastDisplaySig = sig;
                    LogX.i(tag, "METADATA title=" + state.title + " | artist=" + state.artist + " | album=" + state.album
                            + " | pkg=" + state.pkg + " | duration=" + state.durationMs + " | cover=" + state.coverUrl
                            + " | mediaId=" + state.mediaId);
                    notifyUi("metadata");
                }
            } else if (EVT_STATE.equals(event)) {
                String json = extras.getString(KEY_STATE);
                long now = SystemClock.elapsedRealtime();
                if (json != null && json.equals(lastStateJson) && now - lastStateJsonAt < 1000L) return;
                lastStateJson = json == null ? "" : json;
                lastStateJsonAt = now;
                JSONObject o = new JSONObject(json == null ? "{}" : json);
                int old = state.playState;
                state.playState = o.optInt("state", 0);
                gotGwmState = true;
                if (old != 3 && state.playState == 3) {
                    // 刚开始播放：进度基准重置到当前值
                    state.setPosition(state.rawPositionMs());
                }
                LogX.i(tag, "PLAYBACK_STATE " + old + " -> " + state.playState + " (" + state.stateText() + ")");
                notifyUi("state=" + state.playState);
            } else if (EVT_POS.equals(event)) {
                state.setPosition(extras.getLong(KEY_POS, 0));
                // 进度事件每秒一次：只更新数据，不重复写日志/不驱动整页刷新
            } else if (EVT_CLEAR.equals(event)) {
                LogX.i(tag, "MEDIA_CLEAR");
                state.hasMedia = false;
                state.title = "";
                state.artist = "";
                state.album = "";
                state.subTitle = "";
                state.lyric = "";
                state.pkg = "";
                state.coverUrl = "";
                state.coverBmp = null;
                state.mediaId = "";
                state.durationMs = 0;
                state.playState = 0;
                state.setPosition(0);
                lastDisplaySig = "";
                lastMetaJson = "";
                gotGwmMeta = false;
                gotGwmState = false;
                notifyUi("clear");
            } else if (EVT_ACTIVE.equals(event)) {
                boolean active = extras.getBoolean("com.gwm.media.service.extra.IS_PLAYER_ACTIVATED", false);
                LogX.d(tag, "PLAYER_ACTIVE_EVENT active=" + active + " extPkg=" + extPkg);
            } else {
                LogX.d(tag, "event " + event + " extPkg=" + extPkg);
            }
        } catch (Throwable t) {
            LogX.e(tag, "parse event " + event + " failed", t);
        }
    }

    private static String str(JSONObject o, String key) {
        if (o == null || o.isNull(key)) return "";
        String v = o.optString(key, "");
        return v == null ? "" : v;
    }

    private void seedFromController() {
        try {
            if (!gotGwmMeta) {
                android.support.v4.media.MediaMetadataCompat md = ctrl == null ? null : ctrl.getMetadata();
                if (md != null) applyStandardMetadata(md);
            }
            if (!gotGwmState) {
                android.support.v4.media.session.PlaybackStateCompat ps = ctrl == null ? null : ctrl.getPlaybackState();
                if (ps != null) {
                    state.playState = ps.getState();
                    state.setPosition(ps.getPosition());
                }
            }
        } catch (Throwable t) {
            LogX.w(tag, "seedFromController failed: " + Diag.safeText(t));
        }
    }

    private void applyStandardMetadata(android.support.v4.media.MediaMetadataCompat md) {
        try {
            String title = md.getString(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_TITLE);
            String artist = md.getString(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_ARTIST);
            String album = md.getString(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_ALBUM);
            long dur = md.getLong(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_DURATION);
            android.graphics.Bitmap art = md.getBitmap(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_ALBUM_ART);
            if (art == null) art = md.getBitmap(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_ART);
            state.title = title == null ? "" : title;
            state.artist = artist == null ? "" : artist;
            state.album = album == null ? "" : album;
            state.durationMs = Math.max(0, dur);
            state.coverBmp = art;
            if (state.pkg.isEmpty()) state.pkg = targetPkg;
            state.hasMedia = !state.title.isEmpty() || art != null;
            String sig = state.title + "|" + state.artist + "|" + state.album + "|" + state.durationMs + "|" + state.hasMedia + "|" + state.playState;
            if (!sig.equals(lastDisplaySig)) {
                lastDisplaySig = sig;
                LogX.i(tag, "STD_META title=" + state.title + " | artist=" + state.artist + " | duration=" + state.durationMs);
                notifyUi("stdMeta");
            }
        } catch (Throwable t) {
            LogX.w(tag, "applyStandardMetadata failed: " + Diag.safeText(t));
        }
    }

    private void notifyUi(String note) {
        lastNote = note;
        Listener l = listener;
        if (l != null) l.onState(state, note);
    }

    public void playPause() {
        send(CMD_PLAY_PAUSE, base(), "playPause");
    }

    public void next() {
        send(CMD_NEXT, base(), "next");
    }

    public void previous() {
        send(CMD_PREV, base(), "previous");
    }

    public void seekTo(long ms) {
        state.setPosition(ms);
        Bundle b = base();
        b.putLong(KEY_SEEK_TO, Math.max(0, ms));
        send(CMD_SEEK, b, "seekTo " + ms);
        notifyUi("seek");
    }

    private void send(String cmd, Bundle extras, String what) {
        if (ctrl == null) {
            LogX.w(tag, "send " + cmd + " (" + what + ") ignored: not connected");
            notifyUi("未连接，命令未发送: " + what);
            return;
        }
        try {
            ctrl.sendCommand(cmd, extras, null);
            LogX.i(tag, "sendCommand " + cmd + " (" + what + ")");
        } catch (Throwable t) {
            LogX.e(tag, "sendCommand " + cmd + " (" + what + ") failed", t);
        }
    }
}
