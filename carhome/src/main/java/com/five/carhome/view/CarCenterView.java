package com.five.carhome.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.five.carhome.R;
import com.five.carhome.core.CarBus;
import com.five.carhome.core.DriveState;
import com.five.carhome.core.Events;
import com.five.carhome.core.LogX;
import com.five.carhome.core.Palette;
import com.five.carhome.core.Ui;

/**
 * P06 车控中心（二级全屏页）：车身状态总览 + 四窗四档 + 车辆状态 + 天窗/遮阳帘比例 + 后视镜/充电口盖。
 * 行驶中（D/R 挡或车速 > 3）自动把四档锁为「全部关窗 + 通风」两键。
 */
public final class CarCenterView extends FrameLayout {
    public interface Listener {
        void onBack();

        void onHint(String msg);
    }

    private static final String K_WIN = "car.basic.window_status";
    private static final String K_ROOF = "car.basic.sunroof_status";
    private static final String K_SHADE = "car.basic.sunshade_status";
    private static final String K_MIRROR = "car.drive.setting.outside_view_mirror_fold_state";
    private static final String K_CHARGE = "car.ev.setting.charging_flap_enable";
    private static final String[] WIN_NAMES = {"左前窗", "右前窗", "左后窗", "右后窗"};
    private static final String[] LEVEL_LABELS = {"关闭", "留缝", "半开", "全开"};

    private final Listener listener;
    private final Handler h = new Handler(Looper.getMainLooper());
    private Palette p;
    private TextView adapterPill, gearPill;
    private CarTopView carTop;
    private final TextView[] winState = new TextView[4];
    private final TextView[][] winChips = new TextView[4][4];
    private final TextView[] vVal = new TextView[6];
    private final TextView[] vSub = new TextView[6];
    private TextView roofValTv, shadeValTv;
    private SeekBarView roofBar, shadeBar;
    private TextView mirrorBtn, chargeBtn;
    private final int[] winVals = {-1, -1, -1, -1};
    private int roofVal = -1, shadeVal = -1;
    private String mirrorRaw = null, chargeRaw = null;
    private boolean connected = false;
    private boolean driving = false;
    private boolean roofScrub = false, shadeScrub = false;
    private final java.util.HashMap<String, String> pending = new java.util.HashMap<>();
    private final java.util.HashMap<String, Long> pendingAt = new java.util.HashMap<>();
    private final int[] winPending = {-1, -1, -1, -1};
    private final long[] winPendingAt = {0, 0, 0, 0};
    private boolean polling = false;
    private boolean reading = false;

    public CarCenterView(Context ctx, Listener l) {
        super(ctx);
        this.listener = l;
        setClickable(true);

        // ===== 顶栏 =====
        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(88), Gravity.TOP | Gravity.START);
        addView(head, hlp);

        LinearLayout back = new LinearLayout(ctx);
        back.setOrientation(LinearLayout.HORIZONTAL);
        back.setGravity(Gravity.CENTER);
        ImageView backIc = Ui.icon(ctx, R.drawable.ic_back, 0xFFEBF0F6, 24);
        back.addView(backIc);
        TextView backTv = Ui.tv(ctx, "返回桌面", 21, 0xFFEBF0F6, 0);
        LinearLayout.LayoutParams btlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        btlp.leftMargin = Ui.p(10);
        back.addView(backTv, btlp);
        back.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onBack();
            }
        });
        head.addView(back, new LinearLayout.LayoutParams(Ui.p(150), Ui.p(72)));

        TextView title = Ui.tv(ctx, "车辆控制", 32, 0xFFEBF0F6, 2);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Ui.p(18);
        head.addView(title, tlp);
        TextView sub = Ui.tv(ctx, "四窗 · 天窗 · 遮阳帘 · 后视镜 · 充电口", 19, 0xFFA6B4C6, 0);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        slp.leftMargin = Ui.p(18);
        head.addView(sub, slp);
        View sp = new View(ctx);
        head.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));

        adapterPill = pill(ctx, "● GWM Adapter 已连接");
        head.addView(adapterPill);
        gearPill = pill(ctx, "驻车 P 挡 · 全功能可用");
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, Ui.p(56));
        glp.leftMargin = Ui.p(12);
        head.addView(gearPill, glp);

        // ===== 左列 =====
        LinearLayout left = new LinearLayout(ctx);
        left.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(Ui.p(1200), LayoutParams.MATCH_PARENT, Gravity.TOP | Gravity.START);
        llp.topMargin = Ui.p(104);
        addView(left, llp);

        // 车身状态总览
        LinearLayout ov = card(ctx, "车身状态总览", "点击车窗 / 充电口可直接控制");
        left.addView(ov, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 300f));
        carTop = new CarTopView(ctx);
        LinearLayout.LayoutParams ctlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(230));
        ctlp.topMargin = Ui.p(4);
        ov.addView(carTop, ctlp);

        // 四窗开度
        LinearLayout wc = card(ctx, "四窗开度（实车四档标定）", "● 每次操作即时回读");
        LinearLayout.LayoutParams wclp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 436f);
        wclp.topMargin = Ui.p(16);
        left.addView(wc, wclp);
        LinearLayout wbody = new LinearLayout(ctx);
        wbody.setOrientation(LinearLayout.VERTICAL);
        wbody.setPadding(Ui.p(24), Ui.p(6), Ui.p(24), Ui.p(12));
        wc.addView(wbody, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        for (int i = 0; i < 4; i++) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.p(20), 0, Ui.p(20), 0);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
            if (i > 0) rlp.topMargin = Ui.p(6);
            wbody.addView(row, rlp);
            TextView wn = Ui.tv(ctx, WIN_NAMES[i], 22, 0xFFEBF0F6, 1);
            row.addView(wn, new LinearLayout.LayoutParams(Ui.p(130), LayoutParams.WRAP_CONTENT));
            LinearLayout seg = new LinearLayout(ctx);
            seg.setOrientation(LinearLayout.HORIZONTAL);
            row.addView(seg, new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
            for (int j = 0; j < 4; j++) {
                final int idx = i, lv = j;
                TextView b = Ui.tv(ctx, LEVEL_LABELS[j], 20, 0xFFA6B4C6, 0);
                b.setGravity(Gravity.CENTER);
                b.setOnClickListener(new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        clickLevel(idx, lv);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
                if (j > 0) lp.leftMargin = Ui.p(10);
                seg.addView(b, lp);
                winChips[i][j] = b;
            }
        }

        // ===== 右列 =====
        LinearLayout right = new LinearLayout(ctx);
        right.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams rlp2 = new FrameLayout.LayoutParams(Ui.p(640), LayoutParams.MATCH_PARENT, Gravity.TOP | Gravity.START);
        rlp2.leftMargin = Ui.p(1216);
        rlp2.topMargin = Ui.p(104);
        addView(right, rlp2);

        // 车辆状态
        LinearLayout vs = card(ctx, "车辆状态", "只读");
        right.addView(vs, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 340f));
        LinearLayout vgrid = new LinearLayout(ctx);
        vgrid.setOrientation(LinearLayout.VERTICAL);
        vgrid.setPadding(Ui.p(24), Ui.p(8), Ui.p(24), Ui.p(16));
        vs.addView(vgrid, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        String[] keys = {"剩余续航", "电量 / 油量", "胎压 前左 / 前右", "胎压 后左 / 后右", "车外 / 车内温度", "车门 / 后备箱 / 手刹"};
        for (int r = 0; r < 3; r++) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
            if (r > 0) rowlp.topMargin = Ui.p(8);
            vgrid.addView(row, rowlp);
            for (int c = 0; c < 2; c++) {
                final int idx = r * 2 + c;
                LinearLayout cell = new LinearLayout(ctx);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setPadding(Ui.p(14), Ui.p(8), Ui.p(14), Ui.p(8));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
                if (c > 0) clp.leftMargin = Ui.p(12);
                row.addView(cell, clp);
                TextView k = Ui.tv(ctx, keys[idx], 16, 0xFF718196, 0);
                cell.addView(k);
                TextView v = Ui.tv(ctx, "—", 23, 0xFFEBF0F6, 2);
                Ui.tnum(v);
                cell.addView(v);
                TextView subTv = Ui.tv(ctx, "", 15, 0xFF718196, 0);
                cell.addView(subTv);
                vVal[idx] = v;
                vSub[idx] = subTv;
            }
        }

        // 天窗与遮阳帘
        LinearLayout rs = card(ctx, "天窗与遮阳帘", "10% 一档");
        LinearLayout.LayoutParams rslp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 230f);
        rslp.topMargin = Ui.p(16);
        right.addView(rs, rslp);
        LinearLayout rbody = new LinearLayout(ctx);
        rbody.setOrientation(LinearLayout.VERTICAL);
        rbody.setPadding(Ui.p(24), Ui.p(6), Ui.p(24), Ui.p(12));
        rs.addView(rbody, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout roofBox = sliderBox(ctx, "天窗", 0);
        rbody.addView(roofBox, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout shadeBox = sliderBox(ctx, "遮阳帘", 1);
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
        sblp.topMargin = Ui.p(12);
        rbody.addView(shadeBox, sblp);

        // 后视镜与充电口盖
        LinearLayout mc = card(ctx, "后视镜与充电口盖", "");
        LinearLayout.LayoutParams mclp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 158f);
        mclp.topMargin = Ui.p(16);
        right.addView(mc, mclp);
        LinearLayout mrow = new LinearLayout(ctx);
        mrow.setOrientation(LinearLayout.HORIZONTAL);
        mrow.setPadding(Ui.p(24), Ui.p(8), Ui.p(24), Ui.p(20));
        mc.addView(mrow, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        mirrorBtn = Ui.tv(ctx, "后视镜 · 展开", 21, 0xFFEBF0F6, 0);
        mirrorBtn.setGravity(Gravity.CENTER);
        mirrorBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean folded = "1".equals(mirrorRaw);
                int target = folded ? 0 : 1;
                Events.tap("CarCenter", "mirror", "target=" + target);
                write(K_MIRROR, String.valueOf(target), target == 1 ? "后视镜 → 折叠" : "后视镜 → 展开");
            }
        });
        mrow.addView(mirrorBtn, new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
        chargeBtn = Ui.tv(ctx, "充电口盖 · 关", 21, 0xFFEBF0F6, 0);
        chargeBtn.setGravity(Gravity.CENTER);
        chargeBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean open = chargeRaw != null && !"0".equals(chargeRaw);
                int target = open ? 0 : 1;
                Events.tap("CarCenter", "charge", "target=" + target);
                write(K_CHARGE, String.valueOf(target), target == 1 ? "充电口盖 → 开" : "充电口盖 → 关");
            }
        });
        LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
        cblp.leftMargin = Ui.p(12);
        mrow.addView(chargeBtn, cblp);
    }

    private TextView pill(Context ctx, String text) {
        TextView t = Ui.tv(ctx, text, 19, 0xFFA6B4C6, 0);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.p(20), 0, Ui.p(20), 0);
        return t;
    }

    private LinearLayout card(Context ctx, String title, String right) {
        LinearLayout c = new LinearLayout(ctx);
        c.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.p(28), 0, Ui.p(24), 0);
        c.addView(head, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(52)));
        TextView t = Ui.tv(ctx, title, 19, 0xFFA6B4C6, 1);
        head.addView(t);
        View sp = new View(ctx);
        head.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        if (right != null && !right.isEmpty()) {
            TextView r = Ui.tv(ctx, right, 18, 0xFF718196, 0);
            head.addView(r);
        }
        return c;
    }

    private LinearLayout sliderBox(Context ctx, String label, final int which) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.p(18), Ui.p(6), Ui.p(18), Ui.p(6));
        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(top, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        TextView l = Ui.tv(ctx, label, 21, 0xFFEBF0F6, 1);
        top.addView(l);
        View sp = new View(ctx);
        top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView v = Ui.tv(ctx, "0%", 22, 0xFFE0A860, 1);
        Ui.tnum(v);
        top.addView(v);
        if (which == 0) roofValTv = v;
        else shadeValTv = v;

        SeekBarView bar = new SeekBarView(ctx);
        bar.configure(14f, 22f, true, true);
        bar.setData(0, 100);
        bar.setListener(new SeekBarView.Listener() {
            @Override
            public void onScrubStart() {
                if (which == 0) roofScrub = true;
                else shadeScrub = true;
            }

            @Override
            public void onSeek(long ms) {
                int raw = (int) Math.max(0, Math.min(100, ms));
                int val = Math.round(raw / 10f) * 10;
                if (which == 0) {
                    roofVal = val;
                    roofValTv.setText(val + "%");
                    if (roofBar != null) roofBar.setData(val, 100);
                    Events.tap("CarCenter", "roofRatio", "value=" + val);
                    write(K_ROOF, String.valueOf(val), "天窗 → " + val + "%");
                } else {
                    shadeVal = val;
                    shadeValTv.setText(val + "%");
                    if (shadeBar != null) shadeBar.setData(val, 100);
                    Events.tap("CarCenter", "shadeRatio", "value=" + val);
                    write(K_SHADE, String.valueOf(val), "遮阳帘 → " + val + "%");
                }
            }

            @Override
            public void onScrubEnd() {
                if (which == 0) roofScrub = false;
                else shadeScrub = false;
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(36));
        blp.topMargin = Ui.p(4);
        box.addView(bar, blp);
        if (which == 0) roofBar = bar;
        else shadeBar = bar;
        return box;
    }

    private void clickLevel(int idx, int lv) {
        if (driving) {
            if (listener != null) listener.onHint("行驶中已锁定四档，请用「全部关窗」或「通风」");
            return;
        }
        int code;
        String label;
        if (lv == 0) {
            code = CarBus.winCloseCode(getContext());
            label = "关闭";
        } else if (lv == 1) {
            code = CarBus.winVentCode(getContext());
            label = "留缝";
        } else if (lv == 2) {
            code = CarBus.winHalfCode(getContext());
            label = "半开";
        } else {
            code = CarBus.winOpenCode(getContext());
            label = "全开";
        }
        Events.tap("CarCenter", "winLevel", "index=" + idx + " code=" + code + " label=" + label);
        winPending[idx] = lv == 0 ? 1 : (lv == 1 ? 17 : (lv == 2 ? 15 : 2));
        winPendingAt[idx] = SystemClock.elapsedRealtime();
        winVals[idx] = winPending[idx];
        if (p != null) styleChips();
        write(CarBus.windowActionKey(), "[" + idx + "," + code + "]", WIN_NAMES[idx] + " → " + label);
    }

    private void write(final String key, final String value, final String label) {
        if (listener != null) listener.onHint("正在发送「" + label + "」…");
        pending.put(key, value);
        pendingAt.put(key, SystemClock.elapsedRealtime());
        new Thread(new Runnable() {
            @Override
            public void run() {
                final CarBus.WriteResult r = CarBus.write(getContext(), key, value);
                Events.log("CarCenter", "write", "key=" + key + " value=" + value + " ret=" + r.ret + " ok=" + r.ok);
                h.post(new Runnable() {
                    @Override
                    public void run() {
                        if (listener != null) listener.onHint(r.ok ? "已发送「" + label + "」· 回读中" : "发送失败：" + label);
                        if (!r.ok) {
                            pending.remove(key);
                            pendingAt.remove(key);
                        }
                        refresh();
                        h.removeCallbacks(followUp);
                        h.postDelayed(followUp, 500);
                        h.postDelayed(followUp, 1200);
                        h.postDelayed(followUp, 2200);
                        h.postDelayed(followUp, 3500);
                    }
                });
            }
        }, "carCenter-write").start();
    }

    private final Runnable followUp = new Runnable() {
        @Override
        public void run() {
            refresh();
        }
    };

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (!polling) return;
            refresh();
            h.postDelayed(this, 1000);
        }
    };

    public void startPolling() {
        if (polling) return;
        polling = true;
        h.removeCallbacks(poll);
        h.post(poll);
    }

    public void stopPolling() {
        polling = false;
        h.removeCallbacks(poll);
        h.removeCallbacks(followUp);
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE && getVisibility() == VISIBLE) startPolling();
        else stopPolling();
    }

    private String hold(String key, String read) {
        String want = pending.get(key);
        if (want == null) return read;
        Long t = pendingAt.get(key);
        long age = t == null ? 99999L : SystemClock.elapsedRealtime() - t;
        if (want.equals(read) || age > 4500L) {
            pending.remove(key);
            pendingAt.remove(key);
            return read;
        }
        return want;
    }

    private void styleChips() {
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                TextView b = winChips[i][j];
                boolean on = isLevel(i, j);
                if (on) {
                    b.setBackground(Ui.round(p.acc, Ui.p(12)));
                    b.setTextColor(p.accInk);
                    b.setTypeface(Ui.tf(2));
                } else {
                    b.setBackground(Ui.roundStroke(p.surface, Ui.p(12), p.line, 1f));
                    b.setTextColor(p.txt2);
                    b.setTypeface(Ui.tf(0));
                }
                b.setAlpha(driving && j > 1 ? 0.45f : 1f);
            }
        }
    }

    public void applyPalette(Palette palette) {
        this.p = palette;
        setBackgroundColor(p.bg);
        for (int i = 0; i < getChildCount(); i++) {
            View c = getChildAt(i);
            if (c instanceof LinearLayout) {
                LinearLayout ll = (LinearLayout) c;
                for (int j = 0; j < ll.getChildCount(); j++) {
                    View cc = ll.getChildAt(j);
                    if (cc instanceof LinearLayout) cc.setBackground(Ui.card(p, Ui.p(p.rCard)));
                }
            }
        }
        adapterPill.setBackground(Ui.roundStroke(p.surface, Ui.p(999), p.line, 1f));
        adapterPill.setTextColor(connected ? p.ok : p.txt3);
        adapterPill.setText(connected ? "● GWM Adapter 已连接" : "● GWM Adapter 未连接");
        gearPill.setBackground(Ui.roundStroke(p.surface, Ui.p(999), p.line, 1f));
        gearPill.setTextColor(p.txt2);
        gearPill.setText(driving ? "行驶中 · 已锁定四档" : "驻车 P 挡 · 全功能可用");
        styleChips();
        for (int i = 0; i < 6; i++) {
            if (vVal[i] != null) vVal[i].setTextColor(p.txt);
            if (vSub[i] != null) vSub[i].setTextColor(p.txt3);
        }
        if (roofValTv != null) roofValTv.setTextColor(p.acc);
        if (shadeValTv != null) shadeValTv.setTextColor(p.acc);
        if (roofBar != null) roofBar.setPalette(p);
        if (shadeBar != null) shadeBar.setPalette(p);
        if (mirrorBtn != null) {
            boolean folded = "1".equals(mirrorRaw);
            mirrorBtn.setBackground(Ui.roundStroke(folded ? p.accSoft : p.surface2, Ui.p(p.rCtl), folded ? p.acc : p.line, 1f));
            mirrorBtn.setTextColor(folded ? p.acc : p.txt);
        }
        if (chargeBtn != null) {
            boolean open = chargeRaw != null && !"0".equals(chargeRaw);
            chargeBtn.setBackground(Ui.roundStroke(open ? p.accSoft : p.surface2, Ui.p(p.rCtl), open ? p.acc : p.line, 1f));
            chargeBtn.setTextColor(open ? p.acc : p.txt);
        }
        if (carTop != null) carTop.setPalette(p);
    }

    private boolean isLevel(int idx, int lv) {
        int v = winVals[idx];
        if (lv == 0) return v == 1;
        if (lv == 1) return v == 17;
        if (lv == 2) return v == 15;
        return v == 2;
    }

    public void setDriving(boolean d) {
        driving = d;
        if (p != null) applyPalette(p);
    }

    public void refresh() {
        if (reading) return;
        reading = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final String[] v = CarBus.readQuiet(getContext(), K_WIN, K_ROOF, K_SHADE, K_MIRROR, K_CHARGE);
                    h.post(new Runnable() {
                        @Override
                        public void run() {
                            reading = false;
                            applyValues(v);
                        }
                    });
                } catch (Throwable t) {
                    reading = false;
                    LogX.w("CarCenter", "refresh failed: " + t);
                }
            }
        }, "carCenter-read").start();
    }

    private void applyValues(String[] v) {
        connected = v != null && (v[0] != null || v[1] != null || v[2] != null);
        int[] w = CarBus.parseArray(v == null ? null : v[0]);
        if (w != null && w.length >= 4) {
            for (int i = 0; i < 4; i++) {
                int rv = w[i];
                if (winPending[i] >= 0) {
                    long age = SystemClock.elapsedRealtime() - winPendingAt[i];
                    if (rv == winPending[i] || age > 4000L) {
                        winPending[i] = -1;
                        winVals[i] = rv;
                    } else {
                        winVals[i] = winPending[i];
                    }
                } else {
                    winVals[i] = rv;
                }
            }
        }
        int rv = CarBus.parseInt(v == null ? null : v[1], -1);
        if (rv == 200) rv = 0;
        if (rv > 100) rv = -1;
        roofVal = CarBus.parseInt(hold(K_ROOF, rv < 0 ? "--" : String.valueOf(rv)), -1);
        int sv = CarBus.parseInt(v == null ? null : v[2], -1);
        if (sv > 100) sv = -1;
        shadeVal = CarBus.parseInt(hold(K_SHADE, sv < 0 ? "--" : String.valueOf(sv)), -1);
        mirrorRaw = hold(K_MIRROR, v == null ? null : v[3]);
        chargeRaw = hold(K_CHARGE, v == null ? null : v[4]);
        if (p == null) p = Palette.get(getContext());
        applyPalette(p);
        if (roofValTv != null) roofValTv.setText(roofVal < 0 ? "--" : roofVal + "%");
        if (shadeValTv != null) shadeValTv.setText(shadeVal < 0 ? "--" : shadeVal + "%");
        if (roofBar != null && !roofScrub) roofBar.setData(Math.max(0, roofVal), 100);
        if (shadeBar != null && !shadeScrub) shadeBar.setData(Math.max(0, shadeVal), 100);
        if (mirrorBtn != null) mirrorBtn.setText("后视镜 · " + ("1".equals(mirrorRaw) ? "折叠" : "展开"));
        if (chargeBtn != null) chargeBtn.setText("充电口盖 · " + (chargeRaw != null && !"0".equals(chargeRaw) ? "开" : "关"));
        DriveState.State ds = DriveState.get();
        if (vVal[0] != null) vVal[0].setText(ds.rangeKm >= 0 ? ds.rangeKm + " km" : "—");
        if (vSub[0] != null) {
            String fr = ds.fuelRangeKm >= 0 ? "燃油 " + ds.fuelRangeKm : "";
            String er = ds.evRangeKm >= 0 ? "纯电 " + ds.evRangeKm : "";
            String s = fr.isEmpty() ? er : (er.isEmpty() ? fr : fr + " · " + er);
            vSub[0].setText(s.isEmpty() ? " " : s + " km");
        }
        if (vVal[1] != null) {
            String b = ds.batteryPct >= 0 ? ds.batteryPct + "%" : "—";
            String f = ds.fuelPct >= 0 ? ds.fuelPct + "%" : "—";
            vVal[1].setText(b + " / " + f);
        }
        if (vSub[1] != null) vSub[1].setText(ds.totalOdometer >= 0 ? "总里程 " + ds.totalOdometer + " km" : "总里程 —");
        if (vVal[2] != null) vVal[2].setText(pairText(0, 1));
        if (vSub[2] != null) vSub[2].setText(tempPairText(0, 1));
        if (vVal[3] != null) vVal[3].setText(pairText(2, 3));
        if (vSub[3] != null) vSub[3].setText(tempPairText(2, 3));
        if (vVal[4] != null) {
            String out = ds.outsideTemp != -999 ? ds.outsideTemp + "°" : "—";
            String in = ds.insideTemp != -999 ? ds.insideTemp + "°" : "—";
            vVal[4].setText(out + " / " + in);
        }
        if (vSub[4] != null) vSub[4].setText("充电 " + chargeText(ds.charging) + " · 枪 " + gunText(ds.chargeGun));
        if (vVal[5] != null) vVal[5].setText(doorText(ds) + " / " + trunkText(ds.trunk) + " / " + brakeText(ds.handBrake));
        if (vSub[5] != null) vSub[5].setText("大灯 " + (ds.headlight ? "开" : "关") + " · 挡位 " + (ds.gearText.isEmpty() ? "—" : ds.gearText));
        if (carTop != null) {
            carTop.setData(roofVal, chargeRaw != null && !"0".equals(chargeRaw),
                    "车门 " + doorText(ds), "后备箱 " + trunkText(ds.trunk), "手刹 " + brakeText(ds.handBrake));
        }
    }

    private static String fmt1(float v) {
        if (Math.abs(v - Math.round(v)) < 0.05f) return String.valueOf(Math.round(v));
        return String.format(java.util.Locale.US, "%.1f", v);
    }

    private static String pairText(int a, int b) {
        float pa = DriveState.tirePressure(a), pb = DriveState.tirePressure(b);
        if (pa < 0 && pb < 0) return "—";
        return (pa >= 0 ? fmt1(pa) : "—") + " / " + (pb >= 0 ? fmt1(pb) : "—") + " kPa";
    }

    private static String tempPairText(int a, int b) {
        float ta = DriveState.tireTemp(a), tb = DriveState.tireTemp(b);
        if (ta <= -1000 && tb <= -1000) return "胎温 —";
        return "胎温 " + (ta > -1000 ? fmt1(ta) : "—") + " / " + (tb > -1000 ? fmt1(tb) : "—") + " °C";
    }

    private static String doorText(DriveState.State ds) {
        int[] d = DriveState.doorArray();
        if (d == null) return "—";
        for (int i = 0; i < Math.min(4, d.length); i++) if (d[i] == 1) return "开";
        return "已关";
    }

    private static String trunkText(int v) {
        if (v < 0) return "—";
        return v == 1 ? "开" : "已关";
    }

    private static String brakeText(int v) {
        if (v < 0) return "—";
        return v == 1 ? "已拉" : "已松";
    }

    private static String chargeText(int v) {
        if (v < 0) return "—";
        if (v == 0) return "未充电";
        if (v == 1) return "充电中";
        if (v == 2) return "充电完成";
        return "状态 " + v;
    }

    private static String gunText(int v) {
        if (v < 0) return "—";
        return v == 0 ? "未连接" : "已连接";
    }

    /** 车身俯视示意（Canvas 自绘）：车身轮廓 + 全景天窗 + 四角状态点 + 文案。 */
    static final class CarTopView extends View {
        private Palette p;
        private int roofVal = -1;
        private boolean chargeOpen = false;
        private String doorTxt = "车门 —", trunkTxt = "后备箱 —", brakeTxt = "手刹 —";
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path body = new Path();
        private final Path roof = new Path();
        private final RectF r = new RectF();

        CarTopView(Context ctx) {
            super(ctx);
        }

        void setPalette(Palette pal) {
            p = pal;
            invalidate();
        }

        void setData(int roof, boolean charge, String door, String trunk, String brake) {
            roofVal = roof;
            chargeOpen = charge;
            doorTxt = door;
            trunkTxt = trunk;
            brakeTxt = brake;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (p == null) return;
            int w = getWidth(), h = getHeight();
            float sx = w / 1100f, sy = h / 260f;
            canvas.save();
            canvas.scale(sx, sy);

            body.reset();
            body.moveTo(260, 40);
            body.quadTo(550, 8, 840, 40);
            body.lineTo(890, 210);
            body.quadTo(550, 246, 210, 210);
            body.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.surface2);
            canvas.drawPath(body, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3);
            paint.setColor(p.line2);
            canvas.drawPath(body, paint);

            roof.reset();
            roof.moveTo(330, 70);
            roof.quadTo(550, 48, 770, 70);
            roof.lineTo(790, 145);
            roof.quadTo(550, 128, 310, 145);
            roof.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Theme_alpha(p.mapWater, 0x8C));
            canvas.drawPath(roof, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3);
            paint.setColor(p.route);
            canvas.drawPath(roof, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.ok);
            canvas.drawCircle(300, 60, 8, paint);
            canvas.drawCircle(800, 60, 8, paint);
            canvas.drawCircle(280, 196, 8, paint);
            canvas.drawCircle(820, 196, 8, paint);

            paint.setColor(p.txt2);
            paint.setTextSize(20);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("全景天窗 " + (roofVal < 0 ? "--" : roofVal + "%"), 550, 118, paint);
            paint.setColor(p.txt3);
            paint.setTextSize(18);
            canvas.drawText(doorTxt + " · " + trunkTxt + " · " + brakeTxt, 550, 196, paint);
            canvas.restore();
        }

        private static int Theme_alpha(int color, int a) {
            return (color & 0x00FFFFFF) | ((a & 0xFF) << 24);
        }
    }
}
