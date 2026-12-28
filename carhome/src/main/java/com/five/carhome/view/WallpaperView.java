package com.five.carhome.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

import com.five.carhome.core.Palette;

/** v7 壁纸：主题底色渐变 + 两层山脊剪影（山河/青瓷/大漠/冰川/越野/琥珀/森野 共用，只换令牌）。 */
public final class WallpaperView extends View {
    private Palette p;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private LinearGradient bg;
    private int w, h;
    private final Path ridge1 = new Path();
    private final Path ridge2 = new Path();

    public WallpaperView(Context context) {
        super(context);
    }

    public void setPalette(Palette palette) {
        this.p = palette;
        rebuild();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        this.w = w;
        this.h = h;
        rebuild();
    }

    private void rebuild() {
        if (w <= 0 || h <= 0 || p == null) return;
        bg = new LinearGradient(0, 0, 0, h, new int[]{p.bg, p.bg2}, null, Shader.TileMode.CLAMP);
        ridge1.reset();
        ridge1.moveTo(0, h * 0.80f);
        ridge1.lineTo(w * 0.10f, h * 0.72f);
        ridge1.lineTo(w * 0.20f, h * 0.78f);
        ridge1.lineTo(w * 0.33f, h * 0.66f);
        ridge1.lineTo(w * 0.45f, h * 0.76f);
        ridge1.lineTo(w * 0.58f, h * 0.68f);
        ridge1.lineTo(w * 0.70f, h * 0.78f);
        ridge1.lineTo(w * 0.84f, h * 0.70f);
        ridge1.lineTo(w, h * 0.78f);
        ridge1.lineTo(w, h);
        ridge1.lineTo(0, h);
        ridge1.close();
        ridge2.reset();
        ridge2.moveTo(0, h * 0.90f);
        ridge2.lineTo(w * 0.14f, h * 0.84f);
        ridge2.lineTo(w * 0.28f, h * 0.90f);
        ridge2.lineTo(w * 0.42f, h * 0.82f);
        ridge2.lineTo(w * 0.56f, h * 0.90f);
        ridge2.lineTo(w * 0.72f, h * 0.84f);
        ridge2.lineTo(w * 0.86f, h * 0.91f);
        ridge2.lineTo(w, h * 0.86f);
        ridge2.lineTo(w, h);
        ridge2.lineTo(0, h);
        ridge2.close();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (bg == null || p == null) {
            canvas.drawColor(p == null ? 0xFF0C1119 : p.bg);
            return;
        }
        paint.setShader(bg);
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        if (p.family == 3) {
            paint.setColor(p.line);
            paint.setStrokeWidth(1f);
            float step = Math.max(48f, w / 24f);
            for (float x = 0; x < w; x += step) canvas.drawLine(x, 0, x, h, paint);
            for (float y = 0; y < h; y += step) canvas.drawLine(0, y, w, y, paint);
        } else if (p.family == 4) {
            paint.setColor(p.line);
            paint.setStrokeWidth(1.5f);
            for (int i = 0; i < 5; i++) {
                float y0 = h * (0.55f + i * 0.08f);
                canvas.drawLine(0, y0, w * 0.35f, y0 - h * 0.05f, paint);
                canvas.drawLine(w * 0.35f, y0 - h * 0.05f, w * 0.7f, y0 + h * 0.02f, paint);
                canvas.drawLine(w * 0.7f, y0 + h * 0.02f, w, y0 - h * 0.03f, paint);
            }
        }

        paint.setColor(p.ridge1);
        canvas.drawPath(ridge1, paint);
        paint.setColor(p.ridge2);
        canvas.drawPath(ridge2, paint);
    }
}
