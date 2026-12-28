package com.five.carhome.media;

import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * 第三方音乐 App（网易云、QQ 音乐等）的媒体会话通道。
 * 原厂聚合器（UnionClient）只认酷狗等内置播放源；第三方 App 走系统 MediaSession，
 * 由 MediaSessionListener（通知使用权服务）读取歌名/歌手/封面并下发播放控制。
 */
public final class SessionMedia {
    public interface Listener {
        /** 主线程回调。note 仅供日志/自检展示。 */
        void onState(MediaState state, String note);
    }

    private static final MediaState STATE = new MediaState();
    private static final Set<String> SKIP_PKGS = new HashSet<>();
    private static Listener listener;
    private static MediaSessionListener service;
    private static String lastNote = "";

    private SessionMedia() {
    }

    public static MediaState getState() {
        return STATE;
    }

    public static void setListener(Listener l) {
        listener = l;
    }

    public static boolean isConnected() {
        return service != null;
    }

    /** 已由原厂媒体协议直连的包（网易云、蓝牙音乐等），通知使用权通道不再重复接管。 */
    static void setSkipPackages(Collection<String> pkgs) {
        SKIP_PKGS.clear();
        if (pkgs != null) SKIP_PKGS.addAll(pkgs);
    }

    static boolean isSkipPackage(String pkg) {
        return pkg != null && SKIP_PKGS.contains(pkg);
    }

    /** 系统设置里是否已给 five 桌面开启「通知使用权」。 */
    public static boolean isNotificationAccessGranted(Context ctx) {
        try {
            String flat = Settings.Secure.getString(ctx.getContentResolver(), "enabled_notification_listeners");
            if (flat == null || flat.isEmpty()) return false;
            ComponentName me = new ComponentName(ctx.getApplicationContext(), MediaSessionListener.class);
            for (String s : flat.split(":")) {
                ComponentName cn = ComponentName.unflattenFromString(s);
                if (cn != null && cn.equals(me)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    static void attach(MediaSessionListener s) {
        service = s;
    }

    static void detach(MediaSessionListener s) {
        if (service == s) service = null;
    }

    static void clear(String note) {
        STATE.connected = false;
        STATE.hasMedia = false;
        STATE.title = "";
        STATE.artist = "";
        STATE.album = "";
        STATE.pkg = "";
        STATE.coverUrl = "";
        STATE.coverBmp = null;
        STATE.durationMs = 0;
        STATE.playState = 0;
        STATE.disableNext = false;
        STATE.disablePrevious = false;
        STATE.setPosition(0);
        notifyUi(note);
    }

    static void notifyUi(String note) {
        lastNote = note == null ? "" : note;
        Listener l = listener;
        if (l != null) l.onState(STATE, lastNote);
    }

    public static String stats() {
        return (service != null ? "已连接" : "未连接")
                + " | " + STATE.stateText()
                + " | " + (STATE.hasMedia ? STATE.title : "无媒体")
                + (STATE.hasMedia && !STATE.pkg.isEmpty() ? " (" + STATE.pkg + ")" : "")
                + (lastNote.isEmpty() ? "" : " | " + lastNote);
    }

    public static void playPause() {
        if (service != null) service.playPause();
    }

    public static void next() {
        if (service != null) service.next();
    }

    public static void previous() {
        if (service != null) service.previous();
    }

    public static void seekTo(long ms) {
        if (service != null) service.seekTo(ms);
    }
}
