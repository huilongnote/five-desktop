package com.five.carhome.media;

import android.content.ComponentName;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;

import com.five.carhome.core.Diag;
import com.five.carhome.core.LogX;

import java.util.List;

/**
 * 第三方音乐 App（网易云、QQ 音乐等）的媒体会话监听服务。
 * 用户在系统设置里给 five 桌面开启「通知使用权」后系统会绑定本服务；
 * 通过 MediaSessionManager.getActiveSessions 拿到当前活跃的媒体会话（歌名/歌手/封面/播放态），
 * 用 MediaController.TransportControls 下发 播放暂停/上一曲/下一曲/进度。
 */
public final class MediaSessionListener extends NotificationListenerService {
    private static final String TAG = "SessionMedia";
    private static final String SELF_PKG = "com.five.carhome";

    private MediaSessionManager msm;
    private MediaController current;
    private final Handler main = new Handler(Looper.getMainLooper());

    private final MediaController.Callback cb = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            publish("state");
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            publish("metadata");
        }

        @Override
        public void onSessionDestroyed() {
            LogX.i(TAG, "session destroyed pkg=" + (current == null ? "?" : current.getPackageName()));
            dropCurrent();
            SessionMedia.clear("destroyed");
        }
    };

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsCb =
            new MediaSessionManager.OnActiveSessionsChangedListener() {
                @Override
                public void onActiveSessionsChanged(List<MediaController> controllers) {
                    pick(controllers);
                }
            };

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        LogX.i(TAG, "listener connected");
        SessionMedia.attach(this);
        try {
            msm = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
            ComponentName me = new ComponentName(this, MediaSessionListener.class);
            msm.addOnActiveSessionsChangedListener(sessionsCb, me);
            pick(msm.getActiveSessions(me));
        } catch (Throwable t) {
            LogX.w(TAG, "init failed: " + Diag.safeText(t));
        }
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        LogX.i(TAG, "listener disconnected");
        SessionMedia.detach(this);
        try {
            if (msm != null) msm.removeOnActiveSessionsChangedListener(sessionsCb);
        } catch (Throwable ignored) {
        }
        dropCurrent();
        SessionMedia.clear("disconnected");
    }

    @Override
    public void onDestroy() {
        SessionMedia.detach(this);
        dropCurrent();
        super.onDestroy();
    }

    private void dropCurrent() {
        if (current != null) {
            try {
                current.unregisterCallback(cb);
            } catch (Throwable ignored) {
            }
        }
        current = null;
    }

    private void pick(List<MediaController> list) {
        MediaController best = null;
        int bestScore = -1;
        if (list != null) {
            for (MediaController c : list) {
                if (c == null) continue;
                String pkg = c.getPackageName();
                if (pkg == null || pkg.isEmpty()) continue;
                if (UnionClient.UNION_PKG.equals(pkg) || SELF_PKG.equals(pkg)) continue;
                if (SessionMedia.isSkipPackage(pkg)) continue;
                PlaybackState ps = c.getPlaybackState();
                int st = ps == null ? 0 : ps.getState();
                boolean playing = st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING;
                boolean hasMeta = hasTitle(c.getMetadata());
                int score = (playing ? 100 : 0) + (hasMeta ? 10 : 0);
                if (score > bestScore) {
                    bestScore = score;
                    best = c;
                }
            }
        }
        if (best == null) {
            if (current != null) {
                dropCurrent();
                SessionMedia.clear("no session");
            }
            return;
        }
        if (current != null && current.getSessionToken().equals(best.getSessionToken())) {
            return;
        }
        dropCurrent();
        current = best;
        try {
            best.registerCallback(cb, main);
        } catch (Throwable t) {
            LogX.w(TAG, "registerCallback failed: " + Diag.safeText(t));
        }
        LogX.i(TAG, "pick session pkg=" + best.getPackageName() + " state="
                + (best.getPlaybackState() == null ? -1 : best.getPlaybackState().getState()));
        publish("session");
    }

    private static boolean hasTitle(MediaMetadata md) {
        if (md == null) return false;
        return !str(md, MediaMetadata.METADATA_KEY_TITLE).isEmpty()
                || !str(md, MediaMetadata.METADATA_KEY_DISPLAY_TITLE).isEmpty()
                || !str(md, MediaMetadata.METADATA_KEY_ARTIST).isEmpty();
    }

    private static String str(MediaMetadata md, String key) {
        try {
            CharSequence cs = md.getText(key);
            return cs == null ? "" : cs.toString().trim();
        } catch (Throwable t) {
            return "";
        }
    }

    private void publish(String note) {
        MediaController c = current;
        if (c == null) return;
        try {
            MediaMetadata md = c.getMetadata();
            PlaybackState ps = c.getPlaybackState();
            MediaState st = SessionMedia.getState();
            String title = "";
            String artist = "";
            String album = "";
            long dur = 0;
            Bitmap art = null;
            String artUri = "";
            if (md != null) {
                title = str(md, MediaMetadata.METADATA_KEY_TITLE);
                if (title.isEmpty()) title = str(md, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                artist = str(md, MediaMetadata.METADATA_KEY_ARTIST);
                if (artist.isEmpty()) artist = str(md, MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
                if (artist.isEmpty()) artist = str(md, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
                album = str(md, MediaMetadata.METADATA_KEY_ALBUM);
                dur = md.getLong(MediaMetadata.METADATA_KEY_DURATION);
                art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (art == null) art = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
                if (art == null) art = md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
                if (art == null) {
                    artUri = str(md, MediaMetadata.METADATA_KEY_ALBUM_ART_URI);
                    if (artUri.isEmpty()) artUri = str(md, MediaMetadata.METADATA_KEY_ART_URI);
                }
            }
            int state = ps == null ? 0 : ps.getState();
            long pos = ps == null ? 0 : ps.getPosition();
            long actions = ps == null ? 0 : ps.getActions();
            st.connected = true;
            st.pkg = c.getPackageName() == null ? "" : c.getPackageName();
            st.title = title;
            st.artist = artist;
            st.album = album;
            st.durationMs = Math.max(0, dur);
            st.playState = state;
            st.setPosition(pos);
            st.coverBmp = art;
            st.coverUrl = art == null ? artUri : "";
            st.hasMedia = !title.isEmpty() || !artist.isEmpty() || art != null || !artUri.isEmpty();
            st.disableNext = actions != 0 && (actions & PlaybackState.ACTION_SKIP_TO_NEXT) == 0;
            st.disablePrevious = actions != 0 && (actions & PlaybackState.ACTION_SKIP_TO_PREVIOUS) == 0;
            SessionMedia.notifyUi(note);
        } catch (Throwable t) {
            LogX.w(TAG, "publish failed: " + Diag.safeText(t));
        }
    }

    void playPause() {
        MediaController c = current;
        if (c == null) {
            LogX.w(TAG, "playPause ignored: no session");
            return;
        }
        try {
            PlaybackState ps = c.getPlaybackState();
            int st = ps == null ? 0 : ps.getState();
            MediaController.TransportControls tc = c.getTransportControls();
            if (st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING) tc.pause();
            else tc.play();
            LogX.i(TAG, "playPause state=" + st + " pkg=" + c.getPackageName());
        } catch (Throwable t) {
            LogX.w(TAG, "playPause failed: " + Diag.safeText(t));
        }
    }

    void next() {
        MediaController c = current;
        if (c == null) {
            LogX.w(TAG, "next ignored: no session");
            return;
        }
        try {
            c.getTransportControls().skipToNext();
            LogX.i(TAG, "next pkg=" + c.getPackageName());
        } catch (Throwable t) {
            LogX.w(TAG, "next failed: " + Diag.safeText(t));
        }
    }

    void previous() {
        MediaController c = current;
        if (c == null) {
            LogX.w(TAG, "previous ignored: no session");
            return;
        }
        try {
            c.getTransportControls().skipToPrevious();
            LogX.i(TAG, "previous pkg=" + c.getPackageName());
        } catch (Throwable t) {
            LogX.w(TAG, "previous failed: " + Diag.safeText(t));
        }
    }

    void seekTo(long ms) {
        MediaController c = current;
        if (c == null) {
            LogX.w(TAG, "seekTo ignored: no session");
            return;
        }
        try {
            c.getTransportControls().seekTo(Math.max(0, ms));
            LogX.i(TAG, "seekTo " + ms + " pkg=" + c.getPackageName());
        } catch (Throwable t) {
            LogX.w(TAG, "seekTo failed: " + Diag.safeText(t));
        }
    }
}
