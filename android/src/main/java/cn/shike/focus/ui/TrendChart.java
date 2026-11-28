package cn.shike.focus.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

public final class TrendChart extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path line = new Path();
    private final Path area = new Path();
    private final long[] values;
    private final String[] labels;
    private final long maximum;
    private final long unit;
    private final String unitName;

    public TrendChart(Context context, long[] values, String[] labels, String description) {
        super(context);
        this.values = values;
        this.labels = labels;
        long max = 1;
        for (long value : values) max = Math.max(max, value);
        unit = max >= 3600000 ? 3600000 : max >= 60000 ? 60000 : 1000;
        unitName = unit == 3600000 ? "小时" : unit == 60000 ? "分" : "秒";
        long step = Math.max(1, (long) Math.ceil(max / (4d * unit)));
        maximum = step * 4 * unit;
        setContentDescription(description);
        setFocusable(true);
    }

    @Override protected void onDraw(Canvas canvas) {
        float density = getResources().getDisplayMetrics().density;
        paint.setTextSize(9 * density);
        float left = Math.max(paint.measureText(String.valueOf(maximum / unit)), paint.measureText(unitName)) + density * 8;
        float right = getWidth() - density * 8;
        float top = density * 18, bottom = getHeight() - density * 21;
        if (right <= left || bottom <= top || values.length < 2) return;
        paint.setStrokeWidth(density);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setColor(0xff526078);
        canvas.drawText(unitName, left - density * 6, density * 9, paint);
        for (int i = 0; i <= 4; i++) {
            float y = top + (bottom - top) * i / 4;
            paint.setColor(0xff526078);
            canvas.drawText(String.valueOf(maximum / unit / 4 * (4 - i)), left - density * 6, y + density * 3, paint);
            paint.setColor(0xffe9eef7);
            canvas.drawLine(left, y, right, y, paint);
        }
        line.reset();
        area.reset();
        float step = (right - left) / (values.length - 1);
        for (int i = 0; i < values.length; i++) {
            float x = left + step * i;
            float y = bottom - (bottom - top) * ((float) values[i] / maximum);
            if (i == 0) line.moveTo(x, y); else line.lineTo(x, y);
        }
        area.addPath(line);
        area.lineTo(right, bottom);
        area.lineTo(left, bottom);
        area.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, top, 0, bottom, 0xffc6dbff, 0x14c6dbff, Shader.TileMode.CLAMP));
        canvas.drawPath(area, paint);
        paint.setShader(null);
        paint.setColor(0xff4b6bfb);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.8f * density);
        canvas.drawPath(line, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(9 * density);
        paint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < values.length; i++) {
            float x = left + step * i;
            float y = bottom - (bottom - top) * ((float) values[i] / maximum);
            if (values[i] > 0) {
                paint.setColor(0xff4b6bfb);
                canvas.drawCircle(x, y, 3 * density, paint);
                paint.setColor(0xffffffff);
                canvas.drawCircle(x, y, 1.6f * density, paint);
            }
            paint.setColor(0xff526078);
            float labelX = Math.max(paint.measureText(labels[i]) / 2f,
                    Math.min(getWidth() - paint.measureText(labels[i]) / 2f, x));
            canvas.drawText(labels[i], labelX, getHeight() - density * 5, paint);
        }
    }
}
