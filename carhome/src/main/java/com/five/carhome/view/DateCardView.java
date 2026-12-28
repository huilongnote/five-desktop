package com.five.carhome.view;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.icu.util.ChineseCalendar;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.five.carhome.R;
import com.five.carhome.core.Palette;
import com.five.carhome.core.Ui;

import java.util.Calendar;
import java.util.Locale;

/**
 * 日期卡片：日期 / 星期 / 农历 / 节日 / 距下一个节日天数，右上角齿轮为设置入口。
 * 时间本身已由车机导航栏显示，这里不重复显示时钟。
 */
public final class DateCardView extends FrameLayout {
    public interface Listener {
        void onSettings();
    }

    private final Listener listener;
    private Palette p;
    private final FrameLayout gearBtn;
    private final TextView bigTv;
    private final TextView weekTv;
    private final TextView lunarTv;
    private final TextView festTv;
    private final TextView nextTv;
    private final LinearLayout tagRow;
    private String lastSig = "";

    public static final String[] WEEK = {"星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"};

    public DateCardView(Context ctx, Listener listener) {
        super(ctx);
        this.listener = listener;
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setPadding(Ui.p(26), Ui.p(16), Ui.p(26), Ui.p(16));
        addView(content, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout main = new LinearLayout(ctx);
        main.setOrientation(LinearLayout.HORIZONTAL);
        main.setGravity(Gravity.BOTTOM);
        content.addView(main, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        bigTv = Ui.tv(ctx, "", 48, 0xFFF2F6FB, 2);
        main.addView(bigTv, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        weekTv = Ui.tv(ctx, "", 20, 0xFF9FB0C4, 1);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        wlp.leftMargin = Ui.p(12);
        main.addView(weekTv, wlp);

        lunarTv = Ui.tv(ctx, "", 18, 0xFF9FB0C4, 0);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        llp.topMargin = Ui.p(8);
        content.addView(lunarTv, llp);

        tagRow = new LinearLayout(ctx);
        tagRow.setOrientation(LinearLayout.HORIZONTAL);
        tagRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.p(8);
        content.addView(tagRow, tlp);
        festTv = Ui.tv(ctx, "", 13, 0xFFCFE0FF, 1);
        festTv.setGravity(Gravity.CENTER);
        festTv.setPadding(Ui.p(11), Ui.p(5), Ui.p(11), Ui.p(5));
        tagRow.addView(festTv, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        nextTv = Ui.tv(ctx, "", 13, 0xFF6B7D92, 0);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        nlp.leftMargin = Ui.p(10);
        tagRow.addView(nextTv, nlp);

        // 齿轮（设置）放在卡片右上角
        gearBtn = new FrameLayout(ctx);
        android.widget.ImageView gear = new android.widget.ImageView(ctx);
        gear.setImageResource(R.drawable.ic_gear);
        gear.setLayoutParams(new FrameLayout.LayoutParams(Ui.p(21), Ui.p(21), Gravity.CENTER));
        gearBtn.addView(gear);
        gear.setTag("gear-icon");
        Ui.press(gearBtn);
        gearBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (DateCardView.this.listener != null) DateCardView.this.listener.onSettings();
            }
        });
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(Ui.p(44), Ui.p(44), Gravity.TOP | Gravity.END);
        glp.topMargin = Ui.p(14);
        glp.rightMargin = Ui.p(14);
        addView(gearBtn, glp);
    }

    public void applyPalette(Palette palette) {
        this.p = palette;
        setBackground(Ui.roundStroke(p.panel, Ui.p(28), p.line, 1f));
        bigTv.setTextColor(p.txt);
        weekTv.setTextColor(p.txt2);
        lunarTv.setTextColor(p.txt2);
        festTv.setTextColor(p.accTxt);
        festTv.setBackground(Ui.round(p.accSoft, Ui.p(999)));
        nextTv.setTextColor(p.txt3);
        gearBtn.setBackground(Ui.roundStroke(p.tileBg, Ui.p(22), p.tileLine, 1f));
        if (gearBtn.getChildCount() > 0 && gearBtn.getChildAt(0) instanceof android.widget.ImageView) {
            ((android.widget.ImageView) gearBtn.getChildAt(0)).setColorFilter(p.txt2);
        } else {
            android.widget.ImageView iv = gearBtn.findViewWithTag("gear-icon");
            if (iv != null) iv.setColorFilter(p.txt2);
        }
        update(true);
    }

    /** 每天刷新一次即可（内部按日期签名去重）。 */
    public void update(boolean force) {
        try {
            Calendar now = Calendar.getInstance();
            String sig = now.get(Calendar.YEAR) + "-" + now.get(Calendar.DAY_OF_YEAR);
            if (!force && sig.equals(lastSig)) return;
            lastSig = sig;
            bigTv.setText((now.get(Calendar.MONTH) + 1) + "月" + now.get(Calendar.DAY_OF_MONTH) + "日");
            weekTv.setText(WEEK[now.get(Calendar.DAY_OF_WEEK) - 1]);

            long todayStart = startOfDay(now.getTimeInMillis());
            int[] lunar = lunarOf(now.getTimeInMillis());
            lunarTv.setText(lunarText(lunar[0], lunar[1], lunar[2] == 1));

            String todayFest = festivalAt(now, lunar);
            String[] next = nextFestival(todayStart, 370);
            if (todayFest != null) {
                festTv.setText(todayFest);
                festTv.setVisibility(VISIBLE);
            } else {
                festTv.setVisibility(GONE);
            }
            if (next != null) {
                nextTv.setText("距" + next[0] + " " + next[1] + " 天");
                nextTv.setVisibility(VISIBLE);
            } else {
                nextTv.setVisibility(VISIBLE);
                nextTv.setText("");
            }
            if (p != null) {
                festTv.setBackground(Ui.round(p.accSoft, Ui.p(999)));
            }
        } catch (Throwable t) {
            if (lunarTv != null && (lunarTv.getText() == null || lunarTv.getText().length() == 0)) {
                lunarTv.setText("农历");
            }
        }
    }

    // ======================= 农历 / 节日计算（android.icu.util.ChineseCalendar） =======================
    public static long startOfDay(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** 返回 {农历月(1-12), 农历日(1-30), 是否闰月}。 */
    public static int[] lunarOf(long ms) {
        try {
            ChineseCalendar cc = new ChineseCalendar();
            cc.setTimeInMillis(ms);
            int month = cc.get(ChineseCalendar.MONTH) + 1;
            int day = cc.get(ChineseCalendar.DAY_OF_MONTH);
            int leap = 0;
            try {
                leap = cc.get(ChineseCalendar.IS_LEAP_MONTH);
            } catch (Throwable ignored) {
            }
            return new int[]{month, day, leap};
        } catch (Throwable t) {
            return new int[]{0, 0, 0};
        }
    }

    public static String lunarText(int month, int day, boolean leap) {
        if (month < 1 || month > 12 || day < 1 || day > 30) return "农历";
        String m;
        switch (month) {
            case 1: m = "正月"; break;
            case 11: m = "十一月"; break;
            case 12: m = "腊月"; break;
            default: m = month + "月";
        }
        return "农历" + (leap ? "闰" : "") + m + dayName(day);
    }

    private static String dayName(int d) {
        if (d == 10) return "初十";
        if (d == 20) return "二十";
        if (d == 30) return "三十";
        String[] num = {"", "一", "二", "三", "四", "五", "六", "七", "八", "九", "十"};
        if (d < 10) return "初" + num[d];
        if (d < 20) return "十" + num[d - 10];
        return "廿" + num[d - 20];
    }

    private static String solarFestival(int month, int day) {
        if (month == 1 && day == 1) return "元旦";
        if (month == 2 && day == 14) return "情人节";
        if (month == 3 && day == 8) return "妇女节";
        if (month == 4 && day == 1) return "愚人节";
        if (month == 5 && day == 1) return "劳动节";
        if (month == 6 && day == 1) return "儿童节";
        if (month == 9 && day == 10) return "教师节";
        if (month == 10 && day == 1) return "国庆节";
        if (month == 12 && day == 24) return "平安夜";
        if (month == 12 && day == 25) return "圣诞节";
        return null;
    }

    private static String lunarFestival(int month, int day, boolean leap) {
        if (leap) return null;
        if (month == 1 && day == 1) return "春节";
        if (month == 1 && day == 15) return "元宵节";
        if (month == 2 && day == 2) return "龙抬头";
        if (month == 5 && day == 5) return "端午节";
        if (month == 7 && day == 7) return "七夕节";
        if (month == 7 && day == 15) return "中元节";
        if (month == 8 && day == 15) return "中秋节";
        if (month == 9 && day == 9) return "重阳节";
        if (month == 12 && day == 8) return "腊八节";
        return null;
    }

    public static String festivalAt(Calendar cal, int[] lunar) {
        String s = solarFestival(cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH));
        if (s != null) return s;
        if (lunar != null && lunar.length >= 3) return lunarFestival(lunar[0], lunar[1], lunar[2] == 1);
        return null;
    }

    /** 从明天开始向后找最近的节日，返回 {名称, 天数}。 */
    public static String[] nextFestival(long todayStart, int maxDays) {
        Calendar c = Calendar.getInstance();
        for (int d = 1; d <= maxDays; d++) {
            c.setTimeInMillis(todayStart + d * 86400000L);
            String s = solarFestival(c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
            if (s == null) {
                int[] lunar = lunarOf(c.getTimeInMillis());
                s = lunarFestival(lunar[0], lunar[1], lunar[2] == 1);
            }
            if (s != null) return new String[]{s, String.valueOf(d)};
        }
        return null;
    }
}
