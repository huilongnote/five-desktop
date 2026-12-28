package com.five.carhome.core;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 尺寸缩放与视图构造小工具。
 * 布局全部按 1920×1080 设计稿像素书写，用 p() 换算到当前屏幕实际像素（scale = 屏宽 / 1920）。
 */
public final class Ui {
    private static volatile float s = 1f;

    private Ui() {
    }

    public static void setScale(float v) {
        if (v > 0.2f && v < 4f) s = v;
    }

    public static float scale() {
        return s;
    }

    /** 设计稿像素 -> 实际像素 */
    public static int p(float designPx) {
        return Math.round(designPx * s);
    }

    public static int px(Context c, float dp) {
        return Math.round(dp * c.getResources().getDisplayMetrics().density);
    }

    public static float spx(Context c, float dp) {
        return dp * c.getResources().getDisplayMetrics().density;
    }

    public static Typeface tf(int weight) {
        // 0 normal, 1 medium(600), 2 bold(700)
        if (weight == 1) return Typeface.create("sans-serif-medium", Typeface.NORMAL);
        if (weight == 2) return Typeface.create("sans-serif", Typeface.BOLD);
        return Typeface.create("sans-serif", Typeface.NORMAL);
    }

    public static TextView tv(Context c, String text, float designSize, int color, int weight) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, p(designSize));
        t.setTextColor(color);
        t.setTypeface(tf(weight));
        t.setIncludeFontPadding(false);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    public static GradientDrawable round(int fill, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static GradientDrawable roundStroke(int fill, float radiusPx, int strokeColor, float strokePx) {
        GradientDrawable g = round(fill, radiusPx);
        if (strokePx > 0f) g.setStroke(Math.max(1, Math.round(strokePx)), strokeColor);
        return g;
    }

    public static GradientDrawable grad(int c1, int c2, float radiusPx) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static GradientDrawable gradV(int top, int bottom, float radiusPx) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static ImageView icon(Context c, int resId, int color, float designSize) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(resId);
        iv.setColorFilter(color);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int px = p(designSize);
        iv.setLayoutParams(new ViewGroup.LayoutParams(px, px));
        return iv;
    }

    public static View space(Context c, int designW, int designH) {
        View v = new View(c);
        v.setLayoutParams(new ViewGroup.LayoutParams(p(designW), p(designH)));
        return v;
    }

    public static LinearLayout.LayoutParams llp(int wPx, int hPx) {
        return new LinearLayout.LayoutParams(wPx, hPx);
    }

    public static LinearLayout.LayoutParams llpW(int hPx, float weight) {
        return new LinearLayout.LayoutParams(0, hPx, weight);
    }

    public static boolean isDark(Context c) {
        return (c.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    /** 轻微按压反馈：按下变淡，松手恢复；不拦截 click。 */
    public static void press(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        view.setAlpha(0.72f);
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        view.animate().alpha(1f).setDuration(90).start();
                        break;
                }
                return false;
            }
        });
    }

    /** 等宽数字（tabular-nums），防止直行中数字跳动。 */
    public static void tnum(TextView t) {
        if (t != null) t.setFontFeatureSettings("tnum");
    }

    /** v7 卡片底：实底 surface + 1px/2px 描边 + 主题圆角。 */
    public static GradientDrawable card(Palette p, float radiusPx) {
        return roundStroke(p.surface, radiusPx, p.line, p.cardBw);
    }

    /** v7 内控件底：surface2 + 细描边 + 控件圆角。 */
    public static GradientDrawable ctl(Palette p, float radiusPx) {
        return roundStroke(p.surface2, radiusPx, p.line, 1f);
    }

    public static String fmtTime(long ms) {
        if (ms < 0) ms = 0;
        long total = ms / 1000L;
        long h = total / 3600L;
        long m = (total % 3600L) / 60L;
        long sec = total % 60L;
        if (h > 0) return String.format("%d:%02d:%02d", h, m, sec);
        return String.format("%02d:%02d", m, sec);
    }
}
