package com.five.carhome.view;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.five.carhome.R;
import com.five.carhome.core.CarBus;
import com.five.carhome.core.Events;
import com.five.carhome.core.LogX;
import com.five.carhome.core.Palette;
import com.five.carhome.core.Ui;

/**
 * v7 桌面车控快卡：variant 0=2×2 关/通风（宽版/半屏），1=四窗四档纵向（竖版），2=四窗横排（横条）。
 * 完整四档/天窗/遮阳帘/后视镜/充电口收进 P06 车控中心；行驶中自动简化为「全部关窗 + 通风」。
 */
public final class CarQuickCardView extends LinearLayout {
    public interface Listener {
        void onWindow(int idx, int level);

        void onAllClose();

        void onMore();

        void onHint(String msg);
    }

    private static final String K_WIN = "car.basic.window_status";
    private static final String K_ROOF = "car.basic.sunroof_status";
    private static final String K_SHADE = "car.basic.sunshade_status";
    private static final String[] WIN_NAMES = {"左前", "右前", "左后", "右后"};
    private static final String[] LEVEL_LABELS = {"关闭", "留缝", "半开", "全开"};

    private final Listener listener;
    private final int variant;
    private final Handler h = new Handler(Looper.getMainLooper());
    private Palette p;
    private TextView statusTv;
    private final TextView[] winState = new TextView[4];
    private final TextView[][] winChips = new TextView[4][4];
    private final TextView[] quickState = new TextView[4];
    private final TextView[][] quickBtns = new TextView[4][2];
    private final int[] winVals = {-1, -1, -1, -1};
    private int roofVal = -1, shadeVal = -1;
    private boolean connected = false;
    private boolean driving = false;
    private LinearLayout body;
    private LinearLayout foot1, foot2;
    private TextView allCloseBtn, moreBtn, roofBtn, shadeBtn;

    public CarQuickCardView(Context ctx, Listener l, int variant) {
        super(ctx);
        this.listener = l;
        this.variant = variant;
        setOrientation(VERTICAL);

        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.p(28), 0, Ui.p(24), 0);
        addView(head, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(52)));
        TextView title = Ui.tv(ctx, variant == 0 ? "车控" : "车控 · 四窗", 19, 0xFFA6B4C6, 1);
        head.addView(title);
        View sp = new View(ctx);
        head.addView(sp, new LayoutParams(0, 1, 1f));
        statusTv = Ui.tv(ctx, "● 未连接", 18, 0xFF718196, 0);
        head.addView(statusTv);

        body = new LinearLayout(ctx);
        body.setOrientation(VERTICAL);
        body.setPadding(Ui.p(24), Ui.p(4), Ui.p(24), Ui.p(16));
        addView(body, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        if (variant == 0) {
            for (int r = 0; r < 2; r++) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
                if (r > 0) rlp.topMargin = Ui.p(10);
                body.addView(row, rlp);
                for (int c = 0; c < 2; c++) {
                    final int idx = r * 2 + c;
                    LinearLayout box = winQuick(ctx, idx);
                    LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
                    if (c > 0) blp.leftMargin = Ui.p(10);
                    row.addView(box, blp);
                }
            }
            foot1 = footRow(ctx, new String[]{"全部关窗", "更多车控"}, new boolean[]{true, false});
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(72));
            flp.topMargin = Ui.p(10);
            body.addView(foot1, flp);
        } else if (variant == 1) {
            for (int i = 0; i < 4; i++) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Ui.p(20), 0, Ui.p(20), 0);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
                if (i > 0) rlp.topMargin = Ui.p(10);
                body.addView(row, rlp);
                TextView wn = Ui.tv(ctx, WIN_NAMES[i] + "窗", 22, 0xFFFFFFFF, 1);
                row.addView(wn, new LayoutParams(Ui.p(130), LayoutParams.WRAP_CONTENT));
                LinearLayout seg = new LinearLayout(ctx);
                seg.setOrientation(HORIZONTAL);
                row.addView(seg, new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
                for (int j = 0; j < 4; j++) {
                    final int idx = i, lv = j;
                    TextView b = Ui.tv(ctx, LEVEL_LABELS[j], 20, 0xFFA6B4C6, 0);
                    b.setGravity(Gravity.CENTER);
                    b.setOnClickListener(new OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (listener != null) listener.onWindow(idx, lv);
                        }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
                    if (j > 0) lp.leftMargin = Ui.p(10);
                    seg.addView(b, lp);
                    winChips[i][j] = b;
                }
            }
            foot1 = footRow(ctx, new String[]{"全部关窗", "车辆状态"}, new boolean[]{true, false});
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(72));
            flp.topMargin = Ui.p(12);
            body.addView(foot1, flp);
            foot2 = footRow(ctx, new String[]{"天窗 0%", "遮阳帘 0%"}, true);
            LinearLayout.LayoutParams f2lp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(72));
            f2lp.topMargin = Ui.p(10);
            body.addView(foot2, f2lp);
            roofBtn = (TextView) foot2.getChildAt(0);
            shadeBtn = (TextView) foot2.getChildAt(1);
        } else {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(HORIZONTAL);
            body.addView(row, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
            for (int i = 0; i < 4; i++) {
                LinearLayout box = winQuick(ctx, i);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
                if (i > 0) blp.leftMargin = Ui.p(12);
                row.addView(box, blp);
            }
            foot1 = footRow(ctx, new String[]{"全部关窗", "天窗 / 遮阳帘 / 后视镜 / 充电口"}, new boolean[]{true, false});
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(72));
            flp.topMargin = Ui.p(12);
            body.addView(foot1, flp);
            foot2 = footRow(ctx, new String[]{"车内空气 · PM2.5", "车辆状态总览"}, true);
            LinearLayout.LayoutParams f2lp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(72));
            f2lp.topMargin = Ui.p(10);
            body.addView(foot2, f2lp);
        }
    }

    private LinearLayout winQuick(Context ctx, final int idx) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(VERTICAL);
        box.setPadding(Ui.p(16), Ui.p(10), Ui.p(16), Ui.p(12));
        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(top, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        TextView name = Ui.tv(ctx, WIN_NAMES[idx], 20, 0xFFFFFFFF, 1);
        top.addView(name);
        View sp = new View(ctx);
        top.addView(sp, new LayoutParams(0, 1, 1f));
        TextView st = Ui.tv(ctx, "—", 18, 0xFF718196, 0);
        top.addView(st);
        quickState[idx] = st;

        LinearLayout btns = new LinearLayout(ctx);
        btns.setOrientation(HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
        blp.topMargin = Ui.p(10);
        box.addView(btns, blp);
        String[] labels = {"关", "通风"};
        for (int j = 0; j < 2; j++) {
            final int lv = j;
            TextView b = Ui.tv(ctx, labels[j], 21, 0xFFFFFFFF, 0);
            b.setGravity(Gravity.CENTER);
            b.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (listener != null) listener.onWindow(idx, lv);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
            if (j > 0) lp.leftMargin = Ui.p(10);
            btns.addView(b, lp);
            quickBtns[idx][j] = b;
        }
        return box;
    }

    private LinearLayout footRow(Context ctx, String[] labels, boolean[] primary) {
        return footRow(ctx, labels, false);
    }

    private LinearLayout footRow(Context ctx, String[] labels, boolean secondRow) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(HORIZONTAL);
        for (int i = 0; i < labels.length; i++) {
            final int which = i;
            TextView b = Ui.tv(ctx, labels[i], 19, 0xFFFFFFFF, 0);
            b.setGravity(Gravity.CENTER);
            b.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (listener == null) return;
                    if (!secondRow && which == 0) listener.onAllClose();
                    else listener.onMore();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
            if (i > 0) lp.leftMargin = Ui.p(10);
            row.addView(b, lp);
            if (i == 0) allCloseBtn = b;
            else moreBtn = b;
        }
        return row;
    }

    public void applyPalette(Palette palette) {
        this.p = palette;
        setBackground(Ui.card(p, Ui.p(p.rCard)));
        statusTv.setTextColor(connected ? p.ok : p.txt3);
        statusTv.setText(connected ? "● 已连接" : "● 未连接");
        for (int i = 0; i < 4; i++) {
            if (winState[i] != null) winState[i].setTextColor(winVals[i] > 1 ? p.ok : p.txt3);
            for (int j = 0; j < 4; j++) {
                TextView b = winChips[i][j];
                if (b != null) styleChip(b, isLevel(i, j));
            }
            for (int j = 0; j < 2; j++) {
                TextView b = quickBtns[i][j];
                if (b != null) styleChip(b, isQuick(i, j));
            }
        }
        if (allCloseBtn != null) {
            allCloseBtn.setBackground(Ui.round(p.acc, Ui.p(p.rCtl)));
            allCloseBtn.setTextColor(p.accInk);
        }
        if (moreBtn != null) {
            moreBtn.setBackground(Ui.ctl(p, Ui.p(p.rCtl)));
            moreBtn.setTextColor(p.txt);
        }
        if (roofBtn != null) {
            roofBtn.setBackground(Ui.ctl(p, Ui.p(p.rCtl)));
            roofBtn.setTextColor(p.txt);
        }
        if (shadeBtn != null) {
            shadeBtn.setBackground(Ui.ctl(p, Ui.p(p.rCtl)));
            shadeBtn.setTextColor(p.txt);
        }
    }

    private void styleChip(TextView b, boolean on) {
        if (p == null) return;
        if (on) {
            b.setBackground(Ui.roundStroke(p.accSoft, Ui.p(p.rCtl), p.acc, 1f));
            b.setTextColor(p.acc);
            b.setTypeface(Ui.tf(2));
        } else {
            b.setBackground(Ui.roundStroke(p.surface2, Ui.p(p.rCtl), p.line, 1f));
            b.setTextColor(p.txt);
            b.setTypeface(Ui.tf(0));
        }
    }

    private boolean isLevel(int idx, int lv) {
        int v = winVals[idx];
        if (lv == 0) return v == 1;
        if (lv == 1) return v == 17;
        if (lv == 2) return v == 15;
        return v == 2;
    }

    private boolean isQuick(int idx, int lv) {
        int v = winVals[idx];
        if (lv == 0) return v == 1;
        return v == 17 || v == 15 || v == 2;
    }

    public void setDriving(boolean d) {
        driving = d;
    }

    public void refresh() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final String[] v = CarBus.readQuiet(getContext(), K_WIN, K_ROOF, K_SHADE);
                    h.post(new Runnable() {
                        @Override
                        public void run() {
                            applyValues(v);
                        }
                    });
                } catch (Throwable t) {
                    LogX.w("CarQuick", "refresh failed: " + t);
                }
            }
        }, "carQuick-read").start();
    }

    private void applyValues(String[] v) {
        connected = v != null && (v[0] != null || v[1] != null || v[2] != null);
        int[] w = CarBus.parseArray(v == null ? null : v[0]);
        if (w != null && w.length >= 4) {
            for (int i = 0; i < 4; i++) winVals[i] = w[i];
        }
        roofVal = CarBus.parseInt(v == null ? null : v[1], -1);
        if (roofVal == 200) roofVal = 0;
        if (roofVal > 100) roofVal = -1;
        shadeVal = CarBus.parseInt(v == null ? null : v[2], -1);
        if (shadeVal > 100) shadeVal = -1;
        if (p == null) p = Palette.get(getContext());
        applyPalette(p);
        for (int i = 0; i < 4; i++) {
            if (quickState[i] != null) {
                quickState[i].setText(winText(winVals[i]));
                quickState[i].setTextColor(winVals[i] > 1 ? p.ok : p.txt3);
            }
            if (winState[i] != null) {
                winState[i].setText(winText(winVals[i]));
                winState[i].setTextColor(winVals[i] > 1 ? p.ok : p.txt3);
            }
        }
        if (roofBtn != null) roofBtn.setText("天窗 " + (roofVal < 0 ? "--" : roofVal + "%"));
        if (shadeBtn != null) shadeBtn.setText("遮阳帘 " + (shadeVal < 0 ? "--" : shadeVal + "%"));
    }

    private static String winText(int v) {
        if (v < 0) return "—";
        if (v <= 1) return "关闭";
        if (v == 2) return "全开";
        if (v == 17) return "留缝";
        if (v == 15) return "半开";
        return "开 " + v + "%";
    }
}
