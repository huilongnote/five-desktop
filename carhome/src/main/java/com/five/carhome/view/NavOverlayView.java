package com.five.carhome.view;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.five.carhome.R;
import com.five.carhome.core.AmapBroadcast;
import com.five.carhome.core.Palette;
import com.five.carhome.core.Ui;

import java.util.List;

/**
 * 高德导航浮层（叠在地图卡上）：转向指引条 + 车道/红绿灯条 + ETA 条。
 * 数据全部来自 AmapBroadcast（高德标准广播）；任何一项没数据就整条隐藏，不留空壳。
 */
public final class NavOverlayView extends FrameLayout {
    private Palette p;
    private final LinearLayout turnCard, laneStrip, etaCard;
    private final FrameLayout turnIconBox;
    private final ImageView turnIcon;
    private final TextView distTv, roadTv, etaTv, etaSubTv;
    private final LinearLayout laneBox;
    private final TextView lightTv;
    private final TextView destTv, arrTv, metaTv;
    private final FrameLayout goBtn;
    private final ImageView goIc;
    private int cardW = 760;
    private int etaW = 760;
    private int etaBottom = 24;
    private boolean laneEnabled = true;
    private boolean etaEnabled = true;

    public NavOverlayView(Context ctx) {
        super(ctx);
        setClipChildren(false);

        // ===== 转向指引条 =====
        turnCard = new LinearLayout(ctx);
        turnCard.setOrientation(LinearLayout.HORIZONTAL);
        turnCard.setGravity(Gravity.CENTER_VERTICAL);
        turnCard.setPadding(Ui.p(22), Ui.p(16), Ui.p(22), Ui.p(16));
        turnIconBox = new FrameLayout(ctx);
        turnIcon = Ui.icon(ctx, R.drawable.ic_turn, 0xFFFFFFFF, 40);
        turnIconBox.addView(turnIcon, new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        turnCard.addView(turnIconBox, new LinearLayout.LayoutParams(Ui.p(72), Ui.p(72)));

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.p(18);
        turnCard.addView(col, clp);
        distTv = Ui.tv(ctx, "300 米", 40, 0xFFFFFFFF, 2);
        Ui.tnum(distTv);
        col.addView(distTv, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        roadTv = Ui.tv(ctx, "", 19, 0xFFA6B4C6, 0);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.p(6);
        col.addView(roadTv, rlp);

        LinearLayout etaCol = new LinearLayout(ctx);
        etaCol.setOrientation(LinearLayout.VERTICAL);
        etaCol.setGravity(Gravity.END);
        etaTv = Ui.tv(ctx, "", 28, 0xFFFFFFFF, 1);
        Ui.tnum(etaTv);
        etaCol.addView(etaTv, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        etaSubTv = Ui.tv(ctx, "", 18, 0xFFA6B4C6, 0);
        Ui.tnum(etaSubTv);
        LinearLayout.LayoutParams eslp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        eslp.topMargin = Ui.p(4);
        etaCol.addView(etaSubTv, eslp);
        turnCard.addView(etaCol);
        addView(turnCard, new LayoutParams(Ui.p(cardW), Ui.p(112)));

        // ===== 车道 / 红绿灯条 =====
        laneStrip = new LinearLayout(ctx);
        laneStrip.setOrientation(LinearLayout.HORIZONTAL);
        laneStrip.setGravity(Gravity.CENTER_VERTICAL);
        laneStrip.setPadding(Ui.p(18), Ui.p(10), Ui.p(18), Ui.p(10));
        laneBox = new LinearLayout(ctx);
        laneBox.setOrientation(LinearLayout.HORIZONTAL);
        laneBox.setGravity(Gravity.CENTER_VERTICAL);
        laneStrip.addView(laneBox, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        lightTv = Ui.tv(ctx, "", 24, 0xFFF2B84B, 1);
        Ui.tnum(lightTv);
        LinearLayout.LayoutParams ltlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        ltlp.leftMargin = Ui.p(14);
        laneStrip.addView(lightTv, ltlp);
        addView(laneStrip, new LayoutParams(LayoutParams.WRAP_CONTENT, Ui.p(72)));

        // ===== ETA 条 =====
        etaCard = new LinearLayout(ctx);
        etaCard.setOrientation(LinearLayout.HORIZONTAL);
        etaCard.setGravity(Gravity.CENTER_VERTICAL);
        etaCard.setPadding(Ui.p(22), Ui.p(14), Ui.p(22), Ui.p(14));
        LinearLayout ecol = new LinearLayout(ctx);
        ecol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams eclp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        etaCard.addView(ecol, eclp);
        destTv = Ui.tv(ctx, "", 19, 0xFFA6B4C6, 0);
        ecol.addView(destTv, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        arrTv = Ui.tv(ctx, "", 32, 0xFFFFFFFF, 2);
        Ui.tnum(arrTv);
        ecol.addView(arrTv, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        metaTv = Ui.tv(ctx, "", 19, 0xFFA6B4C6, 0);
        Ui.tnum(metaTv);
        metaTv.setSingleLine(false);
        LinearLayout.LayoutParams mtlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        mtlp.leftMargin = Ui.p(18);
        etaCard.addView(metaTv, mtlp);
        goBtn = new FrameLayout(ctx);
        goIc = Ui.icon(ctx, R.drawable.ic_turn, 0xFFFFFFFF, 32);
        goBtn.addView(goIc, new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(Ui.p(72), Ui.p(72));
        glp.leftMargin = Ui.p(18);
        etaCard.addView(goBtn, glp);
        addView(etaCard, new LayoutParams(Ui.p(etaW), Ui.p(112)));

        setVisibility(GONE);
    }

    public void setLaneEnabled(boolean on) {
        laneEnabled = on;
    }

    public void setEtaEnabled(boolean on) {
        etaEnabled = on;
    }

    /** 由宿主按布局设置浮条宽度与底部位置（设计像素）。 */
    public void setGeometry(int turnW, int etaW, int etaBottom) {
        this.cardW = turnW;
        this.etaW = etaW;
        this.etaBottom = etaBottom;
        requestLayout();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        int w = r - l, h = b - t;
        int m = Ui.p(24);
        turnCard.layout(m, m, m + Ui.p(cardW), m + Ui.p(112));
        laneStrip.layout(m, m + Ui.p(128), m + laneStrip.getMeasuredWidth(), m + Ui.p(128) + Ui.p(72));
        int eh = Ui.p(112);
        int ey = h - Ui.p(etaBottom) - eh;
        etaCard.layout(m, ey, m + Ui.p(etaW), ey + eh);
    }

    public void applyPalette(Palette palette) {
        this.p = palette;
        turnCard.setBackground(Ui.roundStroke(p.surface, Ui.p(16), p.line2, 1f));
        turnIconBox.setBackground(Ui.round(p.route, Ui.p(14)));
        distTv.setTextColor(p.txt);
        roadTv.setTextColor(p.txt2);
        etaTv.setTextColor(p.txt);
        etaSubTv.setTextColor(p.txt2);
        laneStrip.setBackground(Ui.roundStroke(p.surface, Ui.p(14), p.line2, 1f));
        lightTv.setTextColor(p.warn);
        etaCard.setBackground(Ui.roundStroke(p.surface, Ui.p(16), p.line2, 1f));
        destTv.setTextColor(p.txt2);
        arrTv.setTextColor(p.txt);
        metaTv.setTextColor(p.txt2);
        goBtn.setBackground(Ui.round(p.acc, Ui.p(14)));
        goIc.setColorFilter(p.accInk);
    }

    /** 刷新浮层内容与显隐。 */
    public void bind() {
        AmapBroadcast.NavState n = AmapBroadcast.nav();
        boolean navOk = AmapBroadcast.navValid();
        boolean laneOk = AmapBroadcast.laneValid();
        boolean lightOk = AmapBroadcast.lightValid();
        boolean any = navOk || laneOk || lightOk;
        setVisibility(any ? VISIBLE : GONE);
        if (!any) return;

        turnCard.setVisibility(navOk ? VISIBLE : GONE);
        etaCard.setVisibility(navOk && etaEnabled && etaW > 0 ? VISIBLE : GONE);
        if (navOk) {
            turnIcon.setImageResource(turnIconRes(n.icon));
            String dis = n.segDisText;
            if (dis == null || dis.isEmpty()) {
                dis = n.segDis >= 1000 ? String.format(java.util.Locale.US, "%.1f 公里", n.segDis / 1000f) : n.segDis + " 米";
            }
            distTv.setText(dis);
            roadTv.setText(n.road == null || n.road.isEmpty() ? "继续前行" : n.road);
            String eta = n.etaText;
            if (eta == null || eta.isEmpty()) eta = "";
            etaTv.setText(eta);
            String sub = "";
            if (n.remainTimeText != null && !n.remainTimeText.isEmpty()) sub = n.remainTimeText;
            else if (n.remainTimeSec > 0) sub = Math.max(1, n.remainTimeSec / 60) + " 分钟";
            if (n.remainDisText != null && !n.remainDisText.isEmpty()) sub = sub.isEmpty() ? n.remainDisText : sub + " · " + n.remainDisText;
            else if (n.remainDis > 0) sub = sub.isEmpty() ? (n.remainDis >= 1000 ? String.format(java.util.Locale.US, "%.1f km", n.remainDis / 1000f) : n.remainDis + " m") : sub + " · " + (n.remainDis >= 1000 ? String.format(java.util.Locale.US, "%.1f km", n.remainDis / 1000f) : n.remainDis + " m");
            etaSubTv.setText(sub);
            destTv.setText(n.dest == null || n.dest.isEmpty() ? "导航中" : "前往 · " + n.dest);
            arrTv.setText(eta.isEmpty() ? "预计到达" : eta + " 到达");
            String meta = "";
            if (n.remainTimeSec > 0) meta = Math.max(1, n.remainTimeSec / 60) + " 分钟";
            if (n.remainDis > 0) meta = meta.isEmpty() ? String.format(java.util.Locale.US, "%.1f km", n.remainDis / 1000f) : meta + "\n" + String.format(java.util.Locale.US, "%.1f km", n.remainDis / 1000f);
            metaTv.setText(meta);
        }

        boolean showLane = laneEnabled && (laneOk || lightOk);
        laneStrip.setVisibility(showLane ? VISIBLE : GONE);
        if (showLane) {
            laneBox.removeAllViews();
            if (laneOk) {
                List<AmapBroadcast.Lane> lanes = AmapBroadcast.lanes();
                for (int i = 0; i < lanes.size(); i++) {
                    AmapBroadcast.Lane ln = lanes.get(i);
                    TextView box = Ui.tv(getContext(), laneGlyph(ln.icon), 22, 0xFF6B7D92, 1);
                    box.setGravity(Gravity.CENTER);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.p(44), Ui.p(48));
                    if (i > 0) lp.leftMargin = Ui.p(8);
                    laneBox.addView(box, lp);
                    box.setTag(ln.recommend ? "on" : "off");
                }
            }
            lightTv.setVisibility(lightOk ? VISIBLE : GONE);
            if (lightOk) {
                AmapBroadcast.LightState l = AmapBroadcast.light();
                String txt;
                if (l.status == 1) txt = "红灯 " + l.countdown + "s";
                else if (l.status == 4) txt = "绿灯 " + l.countdown + "s";
                else txt = "信号灯 " + l.countdown + "s";
                lightTv.setText(txt);
                lightTv.setTextColor(l.status == 1 ? p.warn : p.ok);
            }
            styleLaneBoxes();
        }
    }

    private void styleLaneBoxes() {
        if (p == null) return;
        for (int i = 0; i < laneBox.getChildCount(); i++) {
            View v = laneBox.getChildAt(i);
            boolean on = "on".equals(v.getTag());
            v.setBackground(Ui.roundStroke(on ? p.accSoft : 0x00000000, Ui.p(8), on ? p.acc : p.line2, 1f));
            if (v instanceof TextView) ((TextView) v).setTextColor(on ? p.acc : p.txt3);
        }
    }

    private static int turnIconRes(int icon) {
        switch (icon) {
            case 2:
            case 4:
                return R.drawable.ic_arrow_left;
            case 3:
            case 5:
                return R.drawable.ic_arrow_right;
            case 1:
                return R.drawable.ic_arrow_up;
            case 8:
                return R.drawable.ic_arrow_down;
            default:
                return R.drawable.ic_turn;
        }
    }

    private static String laneGlyph(int icon) {
        switch (icon) {
            case 1:
                return "↑";
            case 2:
                return "↰";
            case 3:
                return "↱";
            case 4:
                return "↖";
            case 5:
                return "↗";
            default:
                return "↑";
        }
    }
}
