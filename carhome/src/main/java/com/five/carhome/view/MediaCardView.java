package com.five.carhome.view;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.five.carhome.R;
import com.five.carhome.core.Palette;
import com.five.carhome.core.Ui;
import com.five.carhome.media.CoverLoader;
import com.five.carhome.media.MediaState;
import com.five.carhome.media.UnionClient;

/** v7 媒体卡：variant 0=横排（620×164），1=大卡（620×464），2=迷你条（无标题栏，全屏底栏用）。 */
public final class MediaCardView extends LinearLayout {
    public interface Listener {
        void onPrev();

        void onToggle();

        void onNext();

        void onOpenPlayer();
    }

    private final Listener listener;
    private final int variant;
    private Palette p;
    private TextView titleTv, artistTv, timeTv, headTitle, headRight;
    private ImageView coverImg, coverGlyph, icPrev, icPlay, icNext;
    private FrameLayout coverBox, btnPrev, btnPlay, btnNext;
    private View trackFill;
    private int trackW = 1;
    private String coverUrl = "";
    private String lastSig = "";
    private String srcPkg = "";
    private String srcLabel = "";

    private final CoverLoader.Cb coverCb = new CoverLoader.Cb() {
        @Override
        public void onCover(String url, Bitmap bmp) {
            if (url != null && url.equals(coverUrl) && bmp != null) {
                coverImg.setImageBitmap(bmp);
                coverImg.setVisibility(VISIBLE);
                coverGlyph.setVisibility(GONE);
            }
        }
    };

    public MediaCardView(Context ctx, Listener l, int variant) {
        super(ctx);
        this.listener = l;
        this.variant = variant;
        setOrientation(VERTICAL);

        if (variant != 2) {
            LinearLayout head = new LinearLayout(ctx);
            head.setOrientation(HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(Ui.p(28), 0, Ui.p(24), 0);
            addView(head, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(52)));
            headTitle = Ui.tv(ctx, variant == 1 ? "正在播放" : "媒体", 19, 0xFFA6B4C6, 1);
            head.addView(headTitle);
            View sp = new View(ctx);
            head.addView(sp, new LayoutParams(0, 1, 1f));
            headRight = Ui.tv(ctx, "● 原厂多媒体", 18, 0xFF718196, 0);
            head.addView(headRight);
        }

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (variant == 2) {
            row.setPadding(Ui.p(18), 0, Ui.p(18), 0);
            addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        } else {
            row.setPadding(Ui.p(28), 0, Ui.p(24), Ui.p(16));
            addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        }

        int coverSize = variant == 1 ? 152 : (variant == 2 ? 72 : 104);
        coverBox = new FrameLayout(ctx);
        coverBox.setClipToOutline(true);
        coverBox.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        row.addView(coverBox, new LayoutParams(Ui.p(coverSize), Ui.p(coverSize)));
        coverImg = new ImageView(ctx);
        coverImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverImg.setVisibility(GONE);
        coverBox.addView(coverImg, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        coverGlyph = Ui.icon(ctx, R.drawable.ic_music, 0xCCFFFFFF, variant == 1 ? 52 : (variant == 2 ? 28 : 42));
        coverBox.addView(coverGlyph, new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        LinearLayout info = new LinearLayout(ctx);
        info.setOrientation(VERTICAL);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        ilp.leftMargin = Ui.p(variant == 2 ? 14 : 20);
        ilp.rightMargin = Ui.p(12);
        row.addView(info, ilp);
        titleTv = Ui.tv(ctx, "未在播放", variant == 1 ? 34 : (variant == 2 ? 21 : 26), 0xFFFFFFFF, 1);
        info.addView(titleTv, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        artistTv = Ui.tv(ctx, "原厂多媒体待机中", variant == 1 ? 21 : (variant == 2 ? 17 : 19), 0xFFA6B4C6, 0);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        alp.topMargin = Ui.p(6);
        info.addView(artistTv, alp);

        if (variant != 2) {
            LinearLayout prog = new LinearLayout(ctx);
            prog.setOrientation(HORIZONTAL);
            prog.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            plp.topMargin = Ui.p(12);
            info.addView(prog, plp);
            FrameLayout track = new FrameLayout(ctx);
            track.setTag("track");
            trackFill = new View(ctx);
            track.addView(trackFill, new FrameLayout.LayoutParams(0, LayoutParams.MATCH_PARENT));
            prog.addView(track, new LinearLayout.LayoutParams(0, Ui.p(6), 1f));
            timeTv = Ui.tv(ctx, "0:00 / 0:00", 17, 0xFF718196, 0);
            Ui.tnum(timeTv);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            tlp.leftMargin = Ui.p(12);
            prog.addView(timeTv, tlp);
            track.addOnLayoutChangeListener(new OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int left, int top, int right, int bottom, int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    trackW = Math.max(1, right - left);
                }
            });
        }

        if (variant != 2) {
            LinearLayout ctl = new LinearLayout(ctx);
            ctl.setOrientation(HORIZONTAL);
            ctl.setGravity(Gravity.CENTER_VERTICAL);
            int bs = variant == 1 ? 88 : 72;
            btnPrev = mbtn(ctx, R.drawable.ic_prev, bs, new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (listener != null) listener.onPrev();
                }
            });
            icPrev = (ImageView) btnPrev.getChildAt(0);
            ctl.addView(btnPrev, new LayoutParams(Ui.p(bs), Ui.p(bs)));
            btnPlay = mbtn(ctx, R.drawable.ic_play, bs, new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (listener != null) listener.onToggle();
                }
            });
            icPlay = (ImageView) btnPlay.getChildAt(0);
            LinearLayout.LayoutParams plp2 = new LinearLayout.LayoutParams(Ui.p(bs), Ui.p(bs));
            plp2.leftMargin = Ui.p(8);
            ctl.addView(btnPlay, plp2);
            btnNext = mbtn(ctx, R.drawable.ic_next, bs, new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (listener != null) listener.onNext();
                }
            });
            icNext = (ImageView) btnNext.getChildAt(0);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(Ui.p(bs), Ui.p(bs));
            nlp.leftMargin = Ui.p(8);
            ctl.addView(btnNext, nlp);
            row.addView(ctl);
        }

        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onOpenPlayer();
            }
        });
    }

    private FrameLayout mbtn(Context ctx, int icon, int size, OnClickListener l) {
        FrameLayout f = new FrameLayout(ctx);
        ImageView iv = Ui.icon(ctx, icon, 0xFFFFFFFF, size >= 88 ? 34 : 28);
        f.addView(iv, new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        f.setOnClickListener(l);
        return f;
    }

    public void applyPalette(Palette palette) {
        this.p = palette;
        if (variant != 2) setBackground(Ui.card(p, Ui.p(p.rCard)));
        if (headTitle != null) headTitle.setTextColor(p.txt2);
        if (headRight != null) headRight.setTextColor(p.txt3);
        titleTv.setTextColor(p.txt);
        artistTv.setTextColor(p.txt2);
        if (timeTv != null) timeTv.setTextColor(p.txt3);
        coverBox.setBackground(Ui.round(p.surface2, Ui.p(variant == 1 ? 22 : 16)));
        coverGlyph.setColorFilter(0xCCFFFFFF);
        View track = findViewWithTag("track");
        if (track != null) track.setBackground(Ui.round(p.surface3, Ui.p(3)));
        if (trackFill != null) trackFill.setBackground(Ui.round(p.acc, Ui.p(3)));
        if (btnPrev != null) {
            btnPrev.setBackground(Ui.roundStroke(p.surface2, Ui.p(16), p.line, 1f));
            btnNext.setBackground(Ui.roundStroke(p.surface2, Ui.p(16), p.line, 1f));
            btnPlay.setBackground(Ui.round(p.acc, Ui.p(16)));
            icPrev.setColorFilter(p.txt);
            icNext.setColorFilter(p.txt);
            icPlay.setColorFilter(p.accInk);
        }
    }

    public void bind(MediaState st) {
        if (st == null || !st.hasMedia) {
            lastSig = "";
            titleTv.setText("未在播放");
            artistTv.setText("原厂多媒体待机中");
            if (headRight != null) headRight.setText("● 原厂多媒体");
            if (timeTv != null) timeTv.setText("0:00 / 0:00");
            if (icPlay != null) icPlay.setImageResource(R.drawable.ic_play);
            if (trackFill != null) trackFill.setLayoutParams(new FrameLayout.LayoutParams(0, LayoutParams.MATCH_PARENT));
            return;
        }
        String src = sourceName(st.pkg);
        int artId = st.coverBmp == null ? 0 : System.identityHashCode(st.coverBmp);
        String sig = st.title + "|" + st.artist + "|" + st.isPlaying() + "|" + st.coverUrl + "|" + artId + "|" + src;
        if (!sig.equals(lastSig)) {
            lastSig = sig;
            titleTv.setText(st.title == null || st.title.isEmpty() ? "未知曲目" : st.title);
            artistTv.setText(st.artist == null || st.artist.isEmpty() ? src : st.artist);
            if (headRight != null) headRight.setText("● " + src);
            if (icPlay != null) icPlay.setImageResource(st.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
            if (st.coverBmp != null) {
                coverUrl = "";
                coverImg.setImageBitmap(st.coverBmp);
                coverImg.setVisibility(VISIBLE);
                coverGlyph.setVisibility(GONE);
            } else if (st.coverUrl != null && !st.coverUrl.isEmpty()) {
                if (!st.coverUrl.equals(coverUrl)) {
                    coverUrl = st.coverUrl;
                    CoverLoader.load(getContext(), coverUrl, coverCb);
                }
            } else {
                coverUrl = "";
                coverImg.setVisibility(GONE);
                coverGlyph.setVisibility(VISIBLE);
            }
        }
        updateProgress(st.currentPositionMs(), st.durationMs);
    }

    private String sourceName(String pkg) {
        if (pkg == null || pkg.isEmpty() || UnionClient.UNION_PKG.equals(pkg) || "com.kugou.android.auto".equals(pkg)) {
            return "原厂多媒体";
        }
        if (pkg.equals(srcPkg)) return srcLabel;
        String label = "";
        try {
            PackageManager pm = getContext().getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence cs = pm.getApplicationLabel(ai);
            label = cs == null ? "" : cs.toString();
        } catch (Throwable ignored) {
        }
        if (label.isEmpty()) label = "第三方音乐";
        srcPkg = pkg;
        srcLabel = label;
        return label;
    }

    public void updateProgress(long cur, long dur) {
        if (timeTv != null) timeTv.setText(Ui.fmtTime(cur) + " / " + Ui.fmtTime(dur));
        if (trackFill != null) {
            float f = dur > 0 ? Math.max(0f, Math.min(1f, cur / (float) dur)) : 0f;
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) trackFill.getLayoutParams();
            lp.width = Math.round(trackW * f);
            trackFill.setLayoutParams(lp);
        }
    }
}
