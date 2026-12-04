package com.litechat.app.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import com.litechat.app.R;
import com.litechat.app.util.Ui;

/** Three softly bouncing dots used while waiting for the first token. */
public class TypingDotsView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float phase;
    private ValueAnimator animator;

    public TypingDotsView(Context context) {
        this(context, null);
    }

    public TypingDotsView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setColor(context.getColor(R.color.accent));
        setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                Ui.dp(context, 34), Ui.dp(context, 18)));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (animator == null || !animator.isStarted()) {
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1050);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    phase = (float) animation.getAnimatedValue();
                    invalidate();
                }
            });
            animator.start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float radius = 2.3f * density;
        float gap = 7.4f * density;
        float cx = getWidth() / 2f - gap;
        float cy = getHeight() / 2f;
        for (int i = 0; i < 3; i++) {
            float p = (phase + i * 0.16f) % 1f;
            float lift = (float) Math.sin(p * Math.PI) * 2.4f * density;
            int alpha = (int) (110 + 145 * Math.abs(Math.sin(p * Math.PI)));
            paint.setAlpha(alpha);
            canvas.drawCircle(cx + i * gap, cy - lift, radius, paint);
        }
        paint.setAlpha(255);
    }
}
