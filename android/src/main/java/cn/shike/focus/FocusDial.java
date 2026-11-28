package cn.shike.focus;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

final class FocusDial extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float progress = 1;
    private Shader arcColor;

    @Override protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
        arcColor = new LinearGradient(0, 0, w, h, 0xff537fff, 0xff2056ff, Shader.TileMode.CLAMP);
    }

    FocusDial(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setProgress(float value) {
        if (value != progress) {
            progress = value;
            invalidate();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float center = Math.min(getWidth(), getHeight()) / 2f;
        float stroke = getResources().getDisplayMetrics().density * 10f;
        float offset = stroke + 1;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setShader(null);
        paint.setColor(0xffdce7fd);
        canvas.drawCircle(center, center, center - offset, paint);
        paint.setColor(0xff4b6bfb);
        paint.setShader(arcColor);
        if (progress > 0) {
            canvas.drawArc(offset, offset, 2 * center - offset, 2 * center - offset,
                    -90, 360 * progress, false, paint);
        }
    }
}
