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
import com.five.carhome.core.Scenes;
import com.five.carhome.core.Ui;

/** P10 场景与快捷面板：居中浮层 1360×760，4×2 场景卡 + 底部快捷条（音量/亮度/昼夜/常亮）。 */
public final class ScenePanelView extends FrameLayout {
    public interface Listener {
        void onScene(String id);

        void onClose();

        void onVolume(int v);

        void onBrightness(int v);

        void onDayNight();

        void onKeepScreen(boolean on);
    }

    private static final int[] SCENE_ICONS = {R.drawable.ic_home, R.drawable.ic_work, R.drawable.ic_bolt, R.drawable.ic_moon,
            R.drawable.ic_snow, R.drawable.ic_coffee, R.drawable.ic_tent, R.drawable.ic_plus};

    private final Listener listener;
    private Palette p;
    private final LinearLayout[] cards = new LinearLayout[8];
    private final ImageView[] cardIcons = new ImageView[8];
    private final TextView[] cardNames = new TextView[8];
    private final TextView[] cardDescs = new TextView[8];
    private TextView currentPill, closeTv;
    private SeekBarView volBar, brightBar;
    private TextView volVal, brightVal, dayNightTv, keepTv;
    private LinearLayout panel;
    private String active = "";

    public ScenePanelView(Context ctx, Listener l) {
        super(ctx);
        this.listener = l;
        setBackgroundColor(0x99000000);
        setClickable(true);
        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onClose();
            }
        });

        panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(Ui.p(32), Ui.p(28), Ui.p(32), Ui.p(28));
        panel.setClickable(true);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(Ui.p(1360), LayoutParams.MATCH_PARENT, Gravity.CENTER);
        plp.topMargin = Ui.p(8);
        plp.bottomMargin = Ui.p(8);
        addView(panel, plp);

        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(head, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(56)));
        ImageView lic = Ui.icon(ctx, R.drawable.ic_layer, 0xFFE0A860, 28);
        head.addView(lic);
        TextView title = Ui.tv(ctx, "场景与快捷控制", 28, 0xFFEBF0F6, 2);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Ui.p(14);
        head.addView(title, tlp);
        View sp = new View(ctx);
        head.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        currentPill = Ui.tv(ctx, "● 当前：日常通勤", 19, 0xFFA6B4C6, 0);
        currentPill.setPadding(Ui.p(20), 0, Ui.p(20), 0);
        currentPill.setGravity(Gravity.CENTER);
        head.addView(currentPill, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, Ui.p(56)));
        closeTv = Ui.tv(ctx, "✕", 24, 0xFFEBF0F6, 0);
        closeTv.setGravity(Gravity.CENTER);
        closeTv.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onClose();
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.p(72), Ui.p(56));
        clp.leftMargin = Ui.p(12);
        head.addView(closeTv, clp);

        // 4×2 场景卡
        LinearLayout grid = new LinearLayout(ctx);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
        glp.topMargin = Ui.p(20);
        panel.addView(grid, glp);
        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
            if (r > 0) rlp.topMargin = Ui.p(16);
            grid.addView(row, rlp);
            for (int c = 0; c < 4; c++) {
                final int idx = r * 4 + c;
                Scenes.Scene sc = Scenes.ALL[idx];
                LinearLayout card = new LinearLayout(ctx);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(Ui.p(20), Ui.p(20), Ui.p(20), Ui.p(20));
                ImageView ic = Ui.icon(ctx, SCENE_ICONS[idx], 0xFFE0A860, 38);
                card.addView(ic);
                View sp2 = new View(ctx);
                card.addView(sp2, new LinearLayout.LayoutParams(1, 0, 1f));
                TextView nm = Ui.tv(ctx, sc.name, 24, 0xFFEBF0F6, 2);
                card.addView(nm);
                TextView ds = Ui.tv(ctx, sc.desc, 17, 0xFFA6B4C6, 0);
                ds.setSingleLine(false);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
                dlp.topMargin = Ui.p(6);
                card.addView(ds, dlp);
                card.setOnClickListener(new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (listener != null) listener.onScene(sc.id);
                    }
                });
                LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
                if (c > 0) clp2.leftMargin = Ui.p(16);
                row.addView(card, clp2);
                cards[idx] = card;
                cardIcons[idx] = ic;
                cardNames[idx] = nm;
                cardDescs[idx] = ds;
            }
        }

        // 底部快捷条
        LinearLayout ctl = new LinearLayout(ctx);
        ctl.setOrientation(LinearLayout.HORIZONTAL);
        ctl.setGravity(Gravity.CENTER_VERTICAL);
        ctl.setPadding(Ui.p(24), 0, Ui.p(24), 0);
        LinearLayout.LayoutParams ctlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(104));
        ctlp.topMargin = Ui.p(20);
        panel.addView(ctl, ctlp);

        LinearLayout volBox = ctlItem(ctx, "媒体音量", 0);
        ctl.addView(volBox, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        volVal = (TextView) volBox.getChildAt(0);
        volBar = (SeekBarView) volBox.getChildAt(1);
        volBar.setListener(new SeekBarView.Listener() {
            @Override
            public void onScrubStart() {
            }

            @Override
            public void onSeek(long ms) {
                int v = (int) Math.max(0, Math.min(100, ms));
                volVal.setText("媒体音量 " + v + "%");
                if (listener != null) listener.onVolume(v);
            }

            @Override
            public void onScrubEnd() {
            }
        });

        LinearLayout brightBox = ctlItem(ctx, "屏幕亮度", 1);
        LinearLayout.LayoutParams bblp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        bblp.leftMargin = Ui.p(24);
        ctl.addView(brightBox, bblp);
        brightVal = (TextView) brightBox.getChildAt(0);
        brightBar = (SeekBarView) brightBox.getChildAt(1);
        brightBar.setListener(new SeekBarView.Listener() {
            @Override
            public void onScrubStart() {
            }

            @Override
            public void onSeek(long ms) {
                int v = (int) Math.max(0, Math.min(100, ms));
                brightVal.setText("屏幕亮度 " + v + "%");
                if (listener != null) listener.onBrightness(v);
            }

            @Override
            public void onScrubEnd() {
            }
        });

        LinearLayout dnBox = new LinearLayout(ctx);
        dnBox.setOrientation(LinearLayout.VERTICAL);
        dnBox.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams dnLp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        dnLp.leftMargin = Ui.p(24);
        ctl.addView(dnBox, dnLp);
        dayNightTv = Ui.tv(ctx, "昼夜模式 · 自动", 17, 0xFFA6B4C6, 0);
        dnBox.addView(dayNightTv);
        dnBox.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onDayNight();
            }
        });

        LinearLayout keepBox = new LinearLayout(ctx);
        keepBox.setOrientation(LinearLayout.VERTICAL);
        keepBox.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        klp.leftMargin = Ui.p(24);
        ctl.addView(keepBox, klp);
        keepTv = Ui.tv(ctx, "屏幕常亮 · 关", 17, 0xFFA6B4C6, 0);
        keepBox.addView(keepTv);
        keepBox.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onKeepScreen(true);
            }
        });

        setVisibility(GONE);
    }

    private LinearLayout ctlItem(Context ctx, String label, int which) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView tv = Ui.tv(ctx, label + " 50%", 17, 0xFFA6B4C6, 0);
        box.addView(tv);
        SeekBarView bar = new SeekBarView(ctx);
        bar.configure(10f, 0f, false, true);
        bar.setData(50, 100);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(28));
        blp.topMargin = Ui.p(8);
        box.addView(bar, blp);
        return box;
    }

    public void setActive(String id) {
        active = id == null ? "" : id;
        if (p != null) applyPalette(p);
    }

    public void setDayNightText(String t) {
        if (dayNightTv != null) dayNightTv.setText("昼夜模式 · " + t);
    }

    public void setKeepScreen(boolean on) {
        if (keepTv != null) keepTv.setText("屏幕常亮 · " + (on ? "开" : "关"));
    }

    public void setVolume(int v) {
        if (volVal != null) volVal.setText("媒体音量 " + v + "%");
        if (volBar != null) volBar.setData(v, 100);
    }

    public void setBrightness(int v) {
        if (brightVal != null) brightVal.setText("屏幕亮度 " + v + "%");
        if (brightBar != null) brightBar.setData(v, 100);
    }

    public void applyPalette(Palette palette) {
        this.p = palette;
        panel.setBackground(Ui.roundStroke(p.surface, Ui.p(24), p.line2, 1f));
        currentPill.setBackground(Ui.roundStroke(p.surface2, Ui.p(999), p.line, 1f));
        currentPill.setTextColor(p.txt2);
        closeTv.setBackground(Ui.roundStroke(p.surface2, Ui.p(p.rCtl), p.line, 1f));
        closeTv.setTextColor(p.txt);
        for (int i = 0; i < 8; i++) {
            boolean on = Scenes.ALL[i].id.equals(active);
            cards[i].setBackground(Ui.roundStroke(on ? p.accSoft : p.surface2, Ui.p(16), on ? p.acc : p.line, 1f));
            cardIcons[i].setColorFilter(p.acc);
            cardNames[i].setTextColor(p.txt);
            cardDescs[i].setTextColor(p.txt2);
        }
        View ctl = panel.getChildAt(2);
        if (ctl != null) ctl.setBackground(Ui.roundStroke(p.surface2, Ui.p(16), p.line, 1f));
        if (volBar != null) volBar.setPalette(p);
        if (brightBar != null) brightBar.setPalette(p);
        if (volVal != null) volVal.setTextColor(p.txt2);
        if (brightVal != null) brightVal.setTextColor(p.txt2);
        if (dayNightTv != null) dayNightTv.setTextColor(p.txt2);
        if (keepTv != null) keepTv.setTextColor(p.txt2);
    }
}
