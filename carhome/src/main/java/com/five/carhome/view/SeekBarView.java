package com.five.carhome.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import com.five.carhome.core.Palette;
import com.five.carhome.core.Ui;

/** 播放进度条（自绘）：大卡片可点击/拖动跳转，迷你条只读显示。 */
public final class SeekBarView extends View {
    public interface Listener {
        void onScrubStart();

        void onSeek(long ms);

        void onScrubEnd();
    }

    private Palette p;
    private long duration = 0;
    private long position = 0;
    private boolean interactive = false;
    private boolean showKnob = true;
    private float railDesignH = 5f;
    private float knobDesignD = 14f;

    private boolean scrubbing = false;
    private float scrubRatio = 0f;
    private Listener listener;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public SeekBarView(Context context) {
        super(context);
    }

    public void configure(float railHDesign, float knobDDesign, boolean knob, boolean interactive) {
        this.railDesignH = railHDesign;
        this.knobDesignD = knobDDesign;
        this.showKnob = knob;
        this.interactive = interactive;
        setClickable(interactive);
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    public void setPalette(Palette palette) {
        this.p = palette;
        invalidate();
    }

    public void setData(long positionMs, long durationMs) {
        this.position = Math.max(0, positionMs);
        this.duration = Math.max(0, durationMs);
        invalidate();
    }

    private float ratio() {
        if (scrubbing) return scrubRatio;
        if (duration <= 0) return 0f;
        return Math.max(0f, Math.min(1f, position / (float) duration));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (p == null) return;
        int w = getWidth();
        int h = getHeight();
        float cy = h / 2f;
        float knobR = Ui.p(knobDesignD) / 2f;
        float railH = Math.max(2f, Ui.p(railDesignH));
        float left = showKnob ? knobR : 0f;
        float right = w - (showKnob ? knobR : 0f);
        if (right <= left) return;
        float rr = railH / 2f;

        // rail
        paint.setColor(p.rail);
        rect.set(left, cy - rr, right, cy + rr);
        canvas.drawRoundRect(rect, rr, rr, paint);

        // fill
        float r = ratio();
        float fillRight = left + (right - left) * r;
        if (fillRight > left + 0.5f) {
            paint.setColor(p.acc);
            rect.set(left, cy - rr, fillRight, cy + rr);
            canvas.drawRoundRect(rect, rr, rr, paint);
        }

        // knob
        if (showKnob) {
            float kx = left + (right - left) * r;
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(kx, cy, knobR, paint);
            paint.setColor(p.acc);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Ui.p(2f));
            canvas.drawCircle(kx, cy, knobR, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!interactive || duration <= 0) return super.onTouchEvent(e);
        int w = getWidth();
        float knobR = Ui.p(knobDesignD) / 2f;
        float left = showKnob ? knobR : 0f;
        float right = w - (showKnob ? knobR : 0f);
        float usable = Math.max(1f, right - left);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                scrubbing = true;
                scrubRatio = clamp((e.getX() - left) / usable);
                if (listener != null) listener.onScrubStart();
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!scrubbing) return true;
                scrubRatio = clamp((e.getX() - left) / usable);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!scrubbing) return true;
                float r = clamp((e.getX() - left) / usable);
                scrubbing = false;
                if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    scrubRatio = r;
                    long target = (long) (duration * r);
                    if (listener != null) {
                        listener.onSeek(target);
                        listener.onScrubEnd();
                    }
                } else if (listener != null) {
                    listener.onScrubEnd();
                }
                invalidate();
                return true;
        }
        return true;
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }
}
