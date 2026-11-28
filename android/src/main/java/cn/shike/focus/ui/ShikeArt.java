package cn.shike.focus.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

public final class ShikeArt extends View {
    public enum Icon {
        BRAND, HOME, CHECK, CHART, GROWTH, PERSON, CALENDAR, BELL,
        PLUS, CLOCK, FLAME, BOOK, VOCABULARY, STRETCH, WATER, MOON, TARGET, BACKUP,
        INFO, CHEVRON, BACK, PLAY, PAUSE, RISING_BARS
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Icon icon;
    private final int color;

    public ShikeArt(Context context, Icon icon, int color) {
        super(context);
        this.icon = icon;
        this.color = color;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        float side = Math.min(getWidth(), getHeight());
        canvas.save();
        canvas.translate((getWidth() - side) / 2, (getHeight() - side) / 2);
        canvas.scale(side / 24f, side / 24f);
        paint.setStrokeWidth(1.65f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);

        switch (icon) {
            case BRAND:
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(2, 2, 23, 24, 0xff628cff, 0xff2452e8, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(0, 0, 24, 24, 6, 6, paint);
                paint.setShader(null);
                paint.setColor(0xffffffff);
                paint.setStrokeWidth(2.5f);
                canvas.drawLine(7, 16, 12, 8, paint);
                canvas.drawLine(12, 16, 17, 8, paint);
                break;
            case HOME:
                if (isSelected()) paint.setStyle(Paint.Style.FILL);
                line(canvas, 3, 10, 12, 3, 21, 10, 21, 21, 14.5f, 21, 14.5f, 14, 9.5f, 14, 9.5f, 21, 3, 21, 3, 10);
                break;
            case CHECK:
                if (isSelected()) paint.setStyle(Paint.Style.FILL);
                canvas.drawRoundRect(4, 4, 20, 20, 3, 3, paint);
                paint.setStyle(Paint.Style.STROKE);
                if (isSelected()) paint.setColor(0xffffffff);
                line(canvas, 8, 12, 11, 15, 16, 9);
                break;
            case CHART:
                if (isSelected()) paint.setStrokeWidth(3);
                line(canvas, 4, 20, 20, 20);
                canvas.drawLine(6, 16, 6, 11, paint);
                canvas.drawLine(12, 16, 12, 7, paint);
                canvas.drawLine(18, 16, 18, 4, paint);
                break;
            case GROWTH:
                canvas.drawLine(12, 21, 12, 12, paint);
                if (isSelected()) paint.setStyle(Paint.Style.FILL);
                path.reset();
                path.moveTo(12, 14);
                path.quadTo(3, 15, 2, 5);
                path.quadTo(12, 4, 12, 14);
                path.quadTo(12, 4, 22, 4);
                path.quadTo(22, 14, 12, 14);
                canvas.drawPath(path, paint);
                break;
            case PERSON:
                if (isSelected()) paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(12, 8, 3.7f, paint);
                canvas.drawRoundRect(4, 14, 20, 21, 4, 4, paint);
                break;
            case CALENDAR:
                canvas.drawRoundRect(3.5f, 5, 20.5f, 21, 3, 3, paint);
                line(canvas, 4, 10, 20, 10);
                canvas.drawLine(8, 3, 8, 7, paint);
                canvas.drawLine(16, 3, 16, 7, paint);
                line(canvas, 8, 15, 11, 15);
                break;
            case BELL:
                path.reset();
                path.moveTo(4, 17);
                path.quadTo(7, 14, 7, 9);
                path.cubicTo(7, 2, 17, 2, 17, 9);
                path.quadTo(17, 14, 20, 17);
                path.close();
                canvas.drawPath(path, paint);
                canvas.drawArc(9, 17, 15, 22, 30, 120, false, paint);
                break;
            case PLUS:
                canvas.drawCircle(12, 12, 8.5f, paint);
                line(canvas, 8, 12, 16, 12);
                line(canvas, 12, 8, 12, 16);
                break;
            case CLOCK:
                canvas.drawCircle(12, 13, 8, paint);
                line(canvas, 12, 8, 12, 13, 15, 15);
                line(canvas, 9, 2, 15, 2);
                break;
            case FLAME:
                path.reset();
                path.moveTo(12, 2.5f);
                path.cubicTo(14, 8, 21, 9, 20, 15);
                path.cubicTo(19, 23, 5, 23, 4, 16);
                path.cubicTo(3, 11, 9, 9, 9, 6);
                path.quadTo(10, 10, 12, 9);
                path.close();
                canvas.drawPath(path, paint);
                break;
            case BOOK:
                canvas.drawRoundRect(3, 5, 21, 19, 2, 2, paint);
                canvas.drawLine(12, 5, 12, 19, paint);
                line(canvas, 6, 9, 9, 9);
                line(canvas, 15, 9, 18, 9);
                break;
            case TARGET:
                canvas.drawCircle(12, 12, 9, paint);
                canvas.drawCircle(12, 12, 5, paint);
                canvas.drawCircle(12, 12, 1.6f, paint);
                break;
            case VOCABULARY:
                canvas.drawRoundRect(4, 3, 20, 21, 2, 2, paint);
                line(canvas, 8, 16, 12, 7, 16, 16);
                line(canvas, 10, 13, 14, 13);
                break;
            case STRETCH:
                canvas.drawCircle(14, 4, 1.8f, paint);
                line(canvas, 6, 11, 10, 7, 14, 8, 17, 12, 21, 12);
                line(canvas, 13, 8, 10, 14, 15, 16, 16, 21);
                line(canvas, 10, 14, 7, 20, 3, 21);
                break;
            case WATER:
                path.reset();
                path.moveTo(12, 2);
                path.cubicTo(10, 7, 5, 11, 5, 15);
                path.cubicTo(5, 24, 19, 24, 19, 15);
                path.cubicTo(19, 11, 14, 5, 12, 2);
                canvas.drawPath(path, paint);
                break;
            case MOON:
                path.reset();
                path.moveTo(10, 3);
                path.cubicTo(-2, 7, 4, 26, 17, 20);
                path.quadTo(20, 19, 21, 16);
                path.cubicTo(12, 19, 6, 11, 10, 3);
                canvas.drawPath(path, paint);
                break;
            case RISING_BARS:
                paint.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 4; i++) {
                    float x = 1 + i * 6;
                    float y = 17 - i * 2.4f;
                    paint.setShader(new LinearGradient(0, y, 0, 23, color, color & 0x00ffffff, Shader.TileMode.CLAMP));
                    canvas.drawRoundRect(x, y, x + 4, 23, 1, 1, paint);
                }
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(.8f);
                path.reset();
                path.moveTo(1, 14);
                path.quadTo(14, 12, 21, 2);
                canvas.drawPath(path, paint);
                line(canvas, 18, 2, 21, 2, 21, 5);
                break;
            case BACKUP:
                canvas.drawRoundRect(4, 4, 20, 20, 3, 3, paint);
                line(canvas, 12, 7, 12, 15);
                line(canvas, 8, 11, 12, 15, 16, 11);
                break;
            case INFO:
                canvas.drawCircle(12, 12, 9, paint);
                canvas.drawLine(12, 11, 12, 16, paint);
                canvas.drawPoint(12, 8, paint);
                break;
            case CHEVRON:
                line(canvas, 9, 7, 14, 12, 9, 17);
                break;
            case BACK:
                line(canvas, 15, 6, 9, 12, 15, 18);
                break;
            case PLAY:
                paint.setStyle(Paint.Style.FILL);
                line(canvas, 7, 4, 20, 12, 7, 20, 7, 4);
                break;
            case PAUSE:
                paint.setStrokeWidth(3);
                canvas.drawLine(9, 6, 9, 18, paint);
                canvas.drawLine(15, 6, 15, 18, paint);
                break;
            default:
                break;
        }
        canvas.restore();
    }

    private void line(Canvas canvas, float... points) {
        path.reset();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
        canvas.drawPath(path, paint);
    }
}
