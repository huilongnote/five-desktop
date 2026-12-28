package com.five.carhome.view;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.five.carhome.R;
import com.five.carhome.core.Palette;
import com.five.carhome.core.Ui;
import com.five.carhome.media.MediaState;

/** v7 常驻 Dock（92px）：桌面 / 场景 / 车控 / 迷你媒体 / 空调 / 诊断 / 设置。 */
public final class DockView extends LinearLayout {
    public interface Listener {
        void onHome();

        void onScenes();

        void onCar();

        void onDiag();

        void onSettings();

        void onPrev();

        void onToggle();

        void onNext();

        void onClimate();
    }

    private final Listener listener;
    private Palette p;
    private LinearLayout slotHome, slotScenes, slotCar, slotDiag, slotSettings, climate;
    private ImageView icHome, icScenes, icCar, icDiag, icSettings, icClimate;
    private TextView tvHome, tvScenes, tvCar, tvDiag, tvSettings, tvClimate, tvClimateSub, gearPill;
    private ImageView cover;
    private TextView mtTitle, mtSub;
    private FrameLayout btnPrev, btnPlay, btnNext;
    private ImageView icPrev, icPlay, icNext;
    private String active = "home";

    public DockView(Context ctx, Listener l) {
        super(ctx);
        this.listener = l;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(Ui.p(16), 0, Ui.p(16), 0);

        gearPill = Ui.tv(ctx, "P 挡", 17, 0xFFE0A860, 1);
        gearPill.setGravity(Gravity.CENTER);
        gearPill.setPadding(Ui.p(14), Ui.p(6), Ui.p(14), Ui.p(6));
        LayoutParams glp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        glp.rightMargin = Ui.p(10);
        addView(gearPill, glp);

        slotHome = slot(ctx, R.drawable.ic_home, "桌面", new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onHome();
            }
        });
        View sep = new View(ctx);
        LayoutParams seplp = new LayoutParams(Ui.p(1), Ui.p(44));
        seplp.leftMargin = Ui.p(4);
        seplp.rightMargin = Ui.p(4);
        addView(sep, seplp);
        sep.setTag("sep");
        slotScenes = slot(ctx, R.drawable.ic_layer, "场景", new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onScenes();
            }
        });
        slotCar = slot(ctx, R.drawable.ic_car, "车控", new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onCar();
            }
        });

        // 迷你媒体
        LinearLayout mini = new LinearLayout(ctx);
        mini.setOrientation(HORIZONTAL);
        mini.setGravity(Gravity.CENTER_VERTICAL);
        mini.setPadding(Ui.p(16), 0, Ui.p(16), 0);
        LayoutParams mlp = new LayoutParams(0, Ui.p(72), 1.6f);
        addView(mini, mlp);

        FrameLayout coverBox = new FrameLayout(ctx);
        cover = new ImageView(ctx);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverBox.addView(cover, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        ImageView coverIc = Ui.icon(ctx, R.drawable.ic_music, 0xCCFFFFFF, 24);
        coverBox.addView(coverIc, new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        coverBox.setTag("coverBox");
        mini.addView(coverBox, new LayoutParams(Ui.p(56), Ui.p(56)));

        LinearLayout info = new LinearLayout(ctx);
        info.setOrientation(VERTICAL);
        LayoutParams ilp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        ilp.leftMargin = Ui.p(14);
        mini.addView(info, ilp);
        mtTitle = Ui.tv(ctx, "未在播放", 19, 0xFFFFFFFF, 1);
        info.addView(mtTitle, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        mtSub = Ui.tv(ctx, "原厂多媒体", 17, 0xFF6B7D92, 0);
        info.addView(mtSub, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        LinearLayout ctl = new LinearLayout(ctx);
        ctl.setOrientation(HORIZONTAL);
        ctl.setGravity(Gravity.CENTER_VERTICAL);
        btnPrev = mbtn(ctx, R.drawable.ic_prev, new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onPrev();
            }
        });
        icPrev = (ImageView) btnPrev.getChildAt(0);
        ctl.addView(btnPrev, new LayoutParams(Ui.p(64), Ui.p(64)));
        btnPlay = mbtn(ctx, R.drawable.ic_play, new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onToggle();
            }
        });
        icPlay = (ImageView) btnPlay.getChildAt(0);
        LayoutParams plp = new LayoutParams(Ui.p(64), Ui.p(64));
        plp.leftMargin = Ui.p(4);
        ctl.addView(btnPlay, plp);
        btnNext = mbtn(ctx, R.drawable.ic_next, new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onNext();
            }
        });
        icNext = (ImageView) btnNext.getChildAt(0);
        LayoutParams nlp = new LayoutParams(Ui.p(64), Ui.p(64));
        nlp.leftMargin = Ui.p(4);
        ctl.addView(btnNext, nlp);
        mini.addView(ctl);

        // 空调
        climate = new LinearLayout(ctx);
        climate.setOrientation(HORIZONTAL);
        climate.setGravity(Gravity.CENTER_VERTICAL);
        climate.setPadding(Ui.p(16), 0, Ui.p(16), 0);
        icClimate = Ui.icon(ctx, R.drawable.ic_snow, 0xFF4BC2A6, 24);
        climate.addView(icClimate);
        tvClimate = Ui.tv(ctx, "22.5°", 24, 0xFFFFFFFF, 1);
        Ui.tnum(tvClimate);
        LayoutParams clp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        clp.leftMargin = Ui.p(10);
        climate.addView(tvClimate, clp);
        tvClimateSub = Ui.tv(ctx, "自动", 17, 0xFF6B7D92, 0);
        LayoutParams cslp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        cslp.leftMargin = Ui.p(8);
        climate.addView(tvClimateSub, cslp);
        climate.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onClimate();
            }
        });
        addView(climate, new LayoutParams(Ui.p(190), Ui.p(72)));

        slotDiag = slot(ctx, R.drawable.ic_tools, "诊断", new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onDiag();
            }
        });
        slotSettings = slot(ctx, R.drawable.ic_gear, "设置", new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onSettings();
            }
        });

        icHome = (ImageView) slotHome.getChildAt(0);
        tvHome = (TextView) slotHome.getChildAt(1);
        icScenes = (ImageView) slotScenes.getChildAt(0);
        tvScenes = (TextView) slotScenes.getChildAt(1);
        icCar = (ImageView) slotCar.getChildAt(0);
        tvCar = (TextView) slotCar.getChildAt(1);
        icDiag = (ImageView) slotDiag.getChildAt(0);
        tvDiag = (TextView) slotDiag.getChildAt(1);
        icSettings = (ImageView) slotSettings.getChildAt(0);
        tvSettings = (TextView) slotSettings.getChildAt(1);
    }

    private LinearLayout slot(Context ctx, int icon, String label, OnClickListener l) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(HORIZONTAL);
        box.setGravity(Gravity.CENTER);
        ImageView iv = Ui.icon(ctx, icon, 0xFFA6B4C6, 28);
        box.addView(iv);
        TextView tv = Ui.tv(ctx, label, 20, 0xFFA6B4C6, 1);
        LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.p(12);
        box.addView(tv, lp);
        box.setOnClickListener(l);
        addView(box, new LayoutParams(0, Ui.p(72), 1f));
        return box;
    }

    private FrameLayout mbtn(Context ctx, int icon, OnClickListener l) {
        FrameLayout f = new FrameLayout(ctx);
        ImageView iv = Ui.icon(ctx, icon, 0xFFFFFFFF, 28);
        f.addView(iv, new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        f.setOnClickListener(l);
        return f;
    }

    public void applyPalette(Palette palette) {
        this.p = palette;
        setBackground(Ui.roundStroke(p.surface, Ui.p(p.rCard), p.line, p.cardBw));
        View sep = findViewWithTag("sep");
        if (sep != null) sep.setBackgroundColor(p.line);
        styleSlot(slotHome, icHome, tvHome, "home");
        styleSlot(slotScenes, icScenes, tvScenes, "scenes");
        styleSlot(slotCar, icCar, tvCar, "car");
        styleSlot(slotDiag, icDiag, tvDiag, "diag");
        styleSlot(slotSettings, icSettings, tvSettings, "settings");
        gearPill.setTextColor(p.acc);
        gearPill.setBackground(Ui.round(p.accSoft, Ui.p(999)));
        mtTitle.setTextColor(p.txt);
        mtSub.setTextColor(p.txt3);
        icClimate.setColorFilter(p.ok);
        tvClimate.setTextColor(p.txt);
        tvClimateSub.setTextColor(p.txt3);
        icPrev.setColorFilter(p.txt);
        icNext.setColorFilter(p.txt);
        icPlay.setColorFilter(p.accInk);
        btnPlay.setBackground(Ui.round(p.acc, Ui.p(p.rCtl)));
        btnPrev.setBackground(Ui.round(p.surface2, Ui.p(p.rCtl)));
        btnNext.setBackground(Ui.round(p.surface2, Ui.p(p.rCtl)));
        View coverBox = findViewWithTag("coverBox");
        if (coverBox != null) coverBox.setBackground(Ui.round(p.surface2, Ui.p(12)));
    }

    private void styleSlot(LinearLayout box, ImageView iv, TextView tv, String key) {
        boolean on = key.equals(active);
        box.setBackground(Ui.round(on ? p.accSoft : 0x00000000, Ui.p(p.rCtl)));
        iv.setColorFilter(on ? p.acc : p.txt2);
        tv.setTextColor(on ? p.acc : p.txt2);
    }

    public void setActive(String key) {
        active = key == null ? "" : key;
        if (p != null) {
            styleSlot(slotHome, icHome, tvHome, "home");
                styleSlot(slotScenes, icScenes, tvScenes, "scenes");
            styleSlot(slotCar, icCar, tvCar, "car");
            styleSlot(slotDiag, icDiag, tvDiag, "diag");
            styleSlot(slotSettings, icSettings, tvSettings, "settings");
        }
    }

    public void setGearPill(String text) {
        if (text != null && !text.isEmpty() && gearPill != null) gearPill.setText(text);
    }

    public void bind(MediaState st) {
        if (st == null || !st.hasMedia) {
            mtTitle.setText("未在播放");
            mtSub.setText("原厂多媒体");
            icPlay.setImageResource(R.drawable.ic_play);
            return;
        }
        mtTitle.setText(st.title == null || st.title.isEmpty() ? "未知曲目" : st.title);
        mtSub.setText(st.artist == null || st.artist.isEmpty() ? (st.isThirdParty() ? "第三方音乐" : "原厂多媒体") : st.artist);
        icPlay.setImageResource(st.isPlaying() ? R.drawable.ic_pause : R.drawable.ic_play);
    }

    public void setClimate(String temp, String sub) {
        if (temp != null && !temp.isEmpty()) tvClimate.setText(temp);
        if (sub != null) tvClimateSub.setText(sub);
    }
}
