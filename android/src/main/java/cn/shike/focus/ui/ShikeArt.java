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
        PLUS, CLOCK, FLAME, BOOK, TARGET, BACKUP, INFO, CHEVRON, BACK, PLAY, PAUSE, AWARD, LANDSCAPE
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
        if (icon == Icon.LANDSCAPE) {
            drawLandscape(canvas);
            return;
        }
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
                line(canvas, 3, 10, 12, 3, 21, 10, 21, 21, 14.5f, 21, 14.5f, 14, 9.5f, 14, 9.5f, 21, 3, 21, 3, 10);
                break;
            case CHECK:
                canvas.drawRoundRect(4, 4, 20, 20, 3, 3, paint);
                line(canvas, 8, 12, 11, 15, 16, 9);
                break;
            case CHART:
                line(canvas, 4, 20, 20, 20);
                canvas.drawLine(6, 16, 6, 11, paint);
                canvas.drawLine(12, 16, 12, 7, paint);
                canvas.drawLine(18, 16, 18, 4, paint);
                break;
            case GROWTH:
                canvas.drawLine(12, 21, 12, 12, paint);
                canvas.drawOval(2, 5, 12, 13, paint);
                canvas.drawOval(12, 4, 22, 12, paint);
                break;
            case PERSON:
                canvas.drawCircle(12, 8, 3.7f, paint);
                canvas.drawArc(4, 13, 20, 27, 190, 160, false, paint);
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
            case AWARD:
                line(canvas, 12, 2, 21, 7, 21, 17, 12, 22, 3, 17, 3, 7, 12, 2);
                canvas.drawCircle(12, 12, 3.5f, paint);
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

    private void drawLandscape(Canvas canvas) {
        float width = getWidth(), height = getHeight();
        if (height <= 0) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, 0, height, 0xffeef3ff, 0xfff7f9fc, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, paint);
        paint.setShader(new LinearGradient(0, height * .35f, 0, height, 0xffe3edff, 0xfff7f9fc, Shader.TileMode.CLAMP));
        path.reset();
        path.moveTo(width * .36f, height * .75f);
        path.cubicTo(width * .51f, height * .8f, width * .64f, height * .4f, width * .75f, height * .48f);
        path.cubicTo(width * .85f, height * .56f, width * .88f, height * .72f, width, height * .53f);
        path.lineTo(width, height);
        path.lineTo(width * .36f, height);
        path.close();
        canvas.drawPath(path, paint);
        paint.setShader(new LinearGradient(0, height * .5f, 0, height, 0xffdbe8fc, 0xfff7f9fc, Shader.TileMode.CLAMP));
        path.reset();
        path.moveTo(width * .65f, height);
        path.cubicTo(width * .78f, height, width * .86f, height * .58f, width, height * .67f);
        path.lineTo(width, height);
        path.close();
        canvas.drawPath(path, paint);
        paint.setShader(null);
    }
}
