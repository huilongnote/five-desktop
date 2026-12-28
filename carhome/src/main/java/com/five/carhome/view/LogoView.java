package com.five.carhome.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import androidx.core.graphics.PathParser;

import com.five.carhome.core.Palette;

/**
 * 横版主标「五 · 山河」（560×160 设计稿）：原生绘制，颜色跟随当前主题
 * （底板 --bg / 山脊 --ridge1 --ridge2 / 5 与字标 --acc / 山峰 --ok / 桌面 --txt / 副标 --txt3）。
 */
public class LogoView extends View {
    private static final String D_5 = "M60 36 H34 V60 H76 C96 60 104 74 98 88 C92 102 74 108 56 102 C44 98 36 91 34 82";
    private static final String D_PEAK = "M60 36 L78 20 L96 36";
    private static final String D_F = "M204 48 V112 M204 48 C204 34 214 28 226 30 M188 66 H220";
    private static final String D_I = "M244 72 V112";
    private static final String D_V = "M270 72 L288 112 L306 72";
    private static final String D_E = "M324 94 H362 C362 105 353 112 341 112 C328 112 320 103 320 92 C320 80 328 72 341 72 C351 72 359 77 362 84";
    private static final String D_R1 = "M0 96 L30 78 L56 92 L88 68 L128 90 V128 H0 Z";
    private static final String D_R2 = "M0 108 L36 92 L68 104 L102 84 L128 100 V128 H0 Z";

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path p5 = PathParser.createPathFromPathData(D_5);
    private final Path peak = PathParser.createPathFromPathData(D_PEAK);
    private final Path pf = PathParser.createPathFromPathData(D_F);
    private final Path pi = PathParser.createPathFromPathData(D_I);
    private final Path pv = PathParser.createPathFromPathData(D_V);
    private final Path pe = PathParser.createPathFromPathData(D_E);
    private final Path ridge1 = PathParser.createPathFromPathData(D_R1);
    private final Path ridge2 = PathParser.createPathFromPathData(D_R2);
    private final Path tile = new Path();
    private final RectF tileRect = new RectF(0, 0, 128, 128);
    private Palette p;

    public LogoView(Context c) {
        super(c);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(10f);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        tile.addRoundRect(tileRect, 28f, 28f, Path.Direction.CW);
    }

    public void setPalette(Palette palette) {
        p = palette;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (p == null) return;
        float w = getWidth();
        float h = getHeight();
        float s = Math.min(w / 560f, h / 160f);
        c.save();
        c.translate((w - 560f * s) / 2f, (h - 160f * s) / 2f);
        c.scale(s, s);

        c.save();
        c.translate(16f, 16f);
        fill.setColor(p.bg);
        c.drawPath(tile, fill);
        c.clipPath(tile);
        fill.setColor(p.ridge1);
        c.drawPath(ridge1, fill);
        fill.setColor(p.ridge2);
        c.drawPath(ridge2, fill);
        stroke.setColor(p.acc);
        c.drawPath(p5, stroke);
        stroke.setColor(p.ok);
        c.drawPath(peak, stroke);
        c.restore();

        stroke.setColor(p.acc);
        c.drawPath(pf, stroke);
        c.drawPath(pi, stroke);
        c.drawPath(pv, stroke);
        c.drawPath(pe, stroke);
        fill.setColor(p.acc);
        c.drawCircle(244f, 52f, 6f, fill);

        text.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        text.setTextSize(44f);
        text.setLetterSpacing(0f);
        text.setColor(p.txt);
        c.drawText("桌面", 392f, 103f, text);

        text.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        text.setTextSize(16f);
        text.setLetterSpacing(3f / 16f);
        text.setColor(p.txt3);
        c.drawText("山河 · FIVE CAR DESKTOP", 182f, 140f, text);
        c.restore();
    }
}
