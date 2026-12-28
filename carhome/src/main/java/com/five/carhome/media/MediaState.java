package com.five.carhome.media;

import android.graphics.Bitmap;
import android.os.SystemClock;

/** 多媒体播放器（聚合器）当前的播放信息。 */
public final class MediaState {
    public boolean connected = false;
    public boolean hasMedia = false;
    public String title = "";
    public String artist = "";
    public String album = "";
    public String subTitle = "";
    /** 部分播放源会把歌词行塞进元数据 title；还原真实歌名后，原始歌词行存这里（暂不显示）。 */
    public String lyric = "";
    public String pkg = "";
    public String coverUrl = "";
    /** 第三方音乐 App 的封面直接以 Bitmap 给出（原厂聚合器给的是 coverUrl）。 */
    public Bitmap coverBmp = null;
    public String mediaId = "";
    public long durationMs = 0;
    /** GwmPlaybackState.state: 0 none / 1 stopped / 2 paused / 3 playing / 6 buffering ... */
    public int playState = 0;
    public boolean disableNext = false;
    public boolean disablePrevious = false;

    private long posAtMs = 0;
    private long posTimeMs = 0;

    public boolean isPlaying() {
        return playState == 3;
    }

    /** 是否来自第三方音乐 App（非原厂聚合器 / 酷狗）。 */
    public boolean isThirdParty() {
        return pkg != null && !pkg.isEmpty()
                && !"com.gwm.app.media.union".equals(pkg)
                && !"com.kugou.android.auto".equals(pkg);
    }

    public void setPosition(long ms) {
        posAtMs = Math.max(0, ms);
        posTimeMs = SystemClock.elapsedRealtime();
    }

    public long rawPositionMs() {
        return Math.max(0, posAtMs);
    }

    public long currentPositionMs() {
        long p = posAtMs;
        if (playState == 3) {
            long extra = SystemClock.elapsedRealtime() - posTimeMs;
            if (extra > 0) p += extra;
        }
        if (durationMs > 0 && p > durationMs) p = durationMs;
        return Math.max(0, p);
    }

    public String stateText() {
        switch (playState) {
            case 3:
                return "正在播放";
            case 2:
                return "已暂停";
            case 6:
            case 8:
                return "缓冲中";
            case 1:
                return "已停止";
            case 4:
            case 5:
                return "快进/快退";
            case 7:
                return "播放出错";
            default:
                return "待机";
        }
    }
}
