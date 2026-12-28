package com.five.carhome.view;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.five.carhome.R;
import com.five.carhome.core.DriveState;
import com.five.carhome.core.Palette;
import com.five.carhome.core.PlateLimit;
import com.five.carhome.core.Prefs;
import com.five.carhome.core.Ui;

import java.util.Calendar;
import java.util.Locale;

/** v7 时间与出行卡：大时钟 + 日期/农历/限行 + 车外温度 + 设置齿轮。variant 0=横排（宽版），1=堆叠（半屏/横条）。 */
public final class ClockCardView extends LinearLayout {
    public interface Listener {
        void onSettings();
    }

    private final Listener listener;
    private final int variant;
    private Palette p;
    private TextView titleTv, syncTv, clockTv, dateTv, lunarTv, limitTv, weatherTv;
    private FrameLayout gearBtn;
    private ImageView gearIc;
    private String lastSig = "";

    public ClockCardView(Context ctx, Listener l, int variant) {
        super(ctx);
        this.listener = l;
        this.variant = variant;
        setOrientation(VERTICAL);

        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.p(28), 0, Ui.p(24), 0);
        addView(head, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.p(52)));
        titleTv = Ui.tv(ctx, "时间与出行", 19, 0xFFA6B4C6, 1);
        head.addView(titleTv);
        View sp = new View(ctx);
        head.addView(sp, new LayoutParams(0, 1, 1f));
        syncTv = Ui.tv(ctx, "● 已同步", 18, 0xFF718196, 0);
        head.addView(syncTv);

        if (variant == 1) {
            LinearLayout body = new LinearLayout(ctx);
            body.setOrientation(VERTICAL);
            body.setPadding(Ui.p(28), 0, Ui.p(28), Ui.p(16));
            addView(body, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
            clockTv = Ui.tv(ctx, "12:42", 88, 0xFFFFFFFF, 0);
            Ui.tnum(clockTv);
            body.addView(clockTv, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
            dateTv = Ui.tv(ctx, "", 22, 0xFFFFFFFF, 0);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            dlp.topMargin = Ui.p(8);
            body.addView(dateTv, dlp);
            LinearLayout subRow = new LinearLayout(ctx);
            subRow.setOrientation(HORIZONTAL);
            subRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            slp.topMargin = Ui.p(8);
            body.addView(subRow, slp);
            lunarTv = Ui.tv(ctx, "", 19, 0xFFA6B4C6, 0);
            subRow.addView(lunarTv);
            limitTv = Ui.tv(ctx, "", 18, 0xFFE0A860, 1);
            limitTv.setPadding(Ui.p(10), Ui.p(4), Ui.p(10), Ui.p(4));
            LinearLayout.LayoutParams lmlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            lmlp.leftMargin = Ui.p(8);
            subRow.addView(limitTv, lmlp);
            weatherTv = Ui.tv(ctx, "", 19, 0xFFA6B4C6, 0);
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            wlp.topMargin = Ui.p(6);
            body.addView(weatherTv, wlp);
        } else {
            LinearLayout body = new LinearLayout(ctx);
            body.setOrientation(HORIZONTAL);
            body.setGravity(Gravity.CENTER_VERTICAL);
            body.setPadding(Ui.p(28), 0, Ui.p(24), Ui.p(18));
            addView(body, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
            clockTv = Ui.tv(ctx, "12:42", 76, 0xFFFFFFFF, 0);
            Ui.tnum(clockTv);
            body.addView(clockTv, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

            LinearLayout meta = new LinearLayout(ctx);
            meta.setOrientation(VERTICAL);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
            mlp.leftMargin = Ui.p(24);
            body.addView(meta, mlp);
            dateTv = Ui.tv(ctx, "", 22, 0xFFFFFFFF, 0);
            meta.addView(dateTv, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
            LinearLayout subRow = new LinearLayout(ctx);
            subRow.setOrientation(HORIZONTAL);
            subRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            slp.topMargin = Ui.p(8);
            meta.addView(subRow, slp);
            lunarTv = Ui.tv(ctx, "", 19, 0xFFA6B4C6, 0);
            subRow.addView(lunarTv);
            limitTv = Ui.tv(ctx, "", 18, 0xFFE0A860, 1);
            limitTv.setPadding(Ui.p(10), Ui.p(4), Ui.p(10), Ui.p(4));
            LinearLayout.LayoutParams lmlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            lmlp.leftMargin = Ui.p(8);
            subRow.addView(limitTv, lmlp);
            weatherTv = Ui.tv(ctx, "", 19, 0xFFA6B4C6, 0);
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            wlp.topMargin = Ui.p(8);
            meta.addView(weatherTv, wlp);

            gearBtn = new FrameLayout(ctx);
            gearIc = Ui.icon(ctx, R.drawable.ic_gear, 0xFFA6B4C6, 26);
            gearBtn.addView(gearIc, new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            gearBtn.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (listener != null) listener.onSettings();
                }
            });
            body.addView(gearBtn, new LayoutParams(Ui.p(72), Ui.p(72)));
        }
        update();
    }

    public void applyPalette(Palette palette) {
        this.p = palette;
        setBackground(Ui.card(p, Ui.p(p.rCard)));
        titleTv.setTextColor(p.txt2);
        syncTv.setTextColor(p.txt3);
        clockTv.setTextColor(p.txt);
        dateTv.setTextColor(p.txt);
        lunarTv.setTextColor(p.txt2);
        limitTv.setTextColor(p.acc);
        limitTv.setBackground(Ui.round(p.accSoft, Ui.p(8)));
        weatherTv.setTextColor(p.txt2);
        if (gearBtn != null) {
            gearBtn.setBackground(Ui.roundStroke(p.surface2, Ui.p(p.rCtl), p.line, 1f));
            gearIc.setColorFilter(p.txt2);
        }
    }

    public void update() {
        Calendar c = Calendar.getInstance();
        String hm = String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
        String[] wd = DateCardView.WEEK;
        String dateStr = (c.get(Calendar.MONTH) + 1) + "月" + c.get(Calendar.DAY_OF_MONTH) + "日 " + wd[c.get(Calendar.DAY_OF_WEEK) - 1];
        int[] lunar = DateCardView.lunarOf(c.getTimeInMillis());
        String lunarStr = DateCardView.lunarText(lunar[0], lunar[1], lunar[2] == 1);
        String fest = DateCardView.festivalAt(c, lunar);
        String limit = PlateLimit.todayText();
        boolean restricted = PlateLimit.restricted(getContext());
        int temp = DriveState.get().outsideTemp;
        String weather = temp != -999 ? "车外 " + temp + "°" : "";
        String sig = hm + "|" + dateStr + "|" + lunarStr + "|" + fest + "|" + limit + "|" + restricted + "|" + weather;
        if (sig.equals(lastSig)) return;
        lastSig = sig;
        clockTv.setText(hm);
        dateTv.setText(dateStr);
        lunarTv.setText(fest != null && !fest.isEmpty() ? lunarStr + " · " + fest : lunarStr);
        if (limit.isEmpty()) {
            limitTv.setVisibility(GONE);
        } else {
            limitTv.setVisibility(VISIBLE);
            limitTv.setText(restricted ? "今日" + limit : limit);
        }
        weatherTv.setVisibility(weather.isEmpty() ? GONE : VISIBLE);
        weatherTv.setText(weather);
    }
}
