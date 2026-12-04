package com.litechat.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import com.litechat.app.R;

/** The in-app mark: a soft blue tile with a four-point spark. */
public class LogoView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path spark = new Path();
    private final RectF tile = new RectF();
    private LinearGradient gradient;

    public LogoView(Context context) {
        this(context, null);
    }

    public LogoView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float size = Math.min(w, h);
        tile.set(0, 0, size, size);
        gradient = new LinearGradient(0, 0, size, size,
                getContext().getColor(R.color.logo_start),
                getContext().getColor(R.color.logo_end), Shader.TileMode.CLAMP);
        float cx = size / 2f;
        float cy = size / 2f;
        float r = size * 0.29f;
        float k = r * 0.13f;
        spark.reset();
        spark.moveTo(cx, cy - r);
        spark.cubicTo(cx + k, cy - k, cx + k, cy - k, cx + r, cy);
        spark.cubicTo(cx + k, cy + k, cx + k, cy + k, cx, cy + r);
        spark.cubicTo(cx - k, cy + k, cx - k, cy + k, cx - r, cy);
        spark.cubicTo(cx - k, cy - k, cx - k, cy - k, cx, cy - r);
        spark.close();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        float radius = size * 0.30f;
        paint.setShader(gradient);
        paint.setAlpha(255);
        canvas.drawRoundRect(0, 0, size, size, radius, radius, paint);
        paint.setShader(null);

        // subtle bottom shade for depth
        paint.setColor(0x12000000);
        canvas.drawRoundRect(0, size * 0.58f, size, size, radius, radius, paint);

        paint.setColor(0xF2FFFFFF);
        canvas.drawPath(spark, paint);
        paint.setColor(0xCCFFFFFF);
        canvas.drawCircle(size * 0.755f, size * 0.245f, size * 0.042f, paint);
    }
}
