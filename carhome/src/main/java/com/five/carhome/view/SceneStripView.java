package com.five.carhome.view;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.five.carhome.R;
import com.five.carhome.core.Palette;
import com.five.carhome.core.Ui;

/** v7 场景条：回家 / 去公司 / 去充电 / 驻车休息 四个大热区。 */
public final class SceneStripView extends LinearLayout {
    public interface Listener {
        void onScene(String id);
    }

    private static final String[] IDS = {"home", "work", "charge", "rest"};
    private static final String[] NAMES = {"回家", "去公司", "去充电", "驻车休息"};
    private static final int[] ICONS = {R.drawable.ic_home, R.drawable.ic_work, R.drawable.ic_bolt, R.drawable.ic_moon};

    private final Listener listener;
    private final LinearLayout[] boxes = new LinearLayout[4];
    private final ImageView[] icons = new ImageView[4];
    private final TextView[] labels = new TextView[4];
    private Palette p;
    private String active = "";

    public SceneStripView(Context ctx, Listener l) {
        super(ctx);
        this.listener = l;
        setOrientation(HORIZONTAL);
        setPadding(Ui.p(24), Ui.p(8), Ui.p(24), Ui.p(16));
        for (int i = 0; i < 4; i++) {
            final String id = IDS[i];
            LinearLayout box = new LinearLayout(ctx);
            box.setOrientation(VERTICAL);
            box.setGravity(Gravity.CENTER);
            ImageView ic = Ui.icon(ctx, ICONS[i], 0xFFE0A860, 28);
            box.addView(ic);
            TextView tv = Ui.tv(ctx, NAMES[i], 19, 0xFFA6B4C6, 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.p(8);
            box.addView(tv, lp);
            box.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (listener != null) listener.onScene(id);
                }
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
            if (i > 0) blp.leftMargin = Ui.p(12);
            addView(box, blp);
            boxes[i] = box;
            icons[i] = ic;
            labels[i] = tv;
        }
    }

    public void applyPalette(Palette palette) {
        this.p = palette;
        setBackground(Ui.card(p, Ui.p(p.rCard)));
        for (int i = 0; i < 4; i++) {
            boolean on = IDS[i].equals(active);
            boxes[i].setBackground(Ui.roundStroke(on ? p.accSoft : p.surface2, Ui.p(p.rCtl), on ? p.acc : p.line, 1f));
            icons[i].setColorFilter(p.acc);
            labels[i].setTextColor(on ? p.txt : p.txt2);
        }
    }

    public void setActive(String id) {
        active = id == null ? "" : id;
        if (p != null) applyPalette(p);
    }
}
