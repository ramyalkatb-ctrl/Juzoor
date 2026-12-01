package com.ramyelbanna.juzoor.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.util.Locale;

/**
 * Juzoor 5.2.0 - small offline donut chart for the Trial APK size breakdown.
 * The view owns no data source: the Activity passes the uncompressed byte
 * counts and localized labels, so the chart stays reusable and testable.
 */
public final class PieChartView extends View {

    private long[] values = new long[0];
    private String[] labels = new String[0];
    private int[] colors = new int[0];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public PieChartView(Context context) {
        super(context);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    public void setData(long[] values, String[] labels, int[] colors) {
        this.values = values == null ? new long[0] : values;
        this.labels = labels == null ? new String[0] : labels;
        this.colors = colors == null ? new int[0] : colors;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = Ui.dp(getContext(), 250);
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long total = 0;
        for (long value : values) total += Math.max(0, value);
        if (total <= 0) return;

        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        float size = Math.min(getWidth() * 0.48f, getHeight() - Ui.dp(getContext(), 16));
        float left = rtl ? getWidth() - Ui.dp(getContext(), 6) - size : Ui.dp(getContext(), 6);
        float top = (getHeight() - size) / 2f;
        RectF oval = new RectF(left, top, left + size, top + size);

        float start = -90f;
        for (int i = 0; i < values.length; i++) {
            long value = Math.max(0, values[i]);
            if (value == 0) continue;
            float sweep = value * 360f / total;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(i < colors.length ? colors[i] : Ui.GOLD);
            canvas.drawArc(oval, start, sweep, true, paint);
            start += sweep;
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Theme.surface(1));
        float hole = size * 0.52f;
        canvas.drawCircle(oval.centerX(), oval.centerY(), hole / 2f, paint);

        float textSize = Ui.dp(getContext(), 11);
        paint.setTextSize(textSize);
        paint.setStyle(Paint.Style.FILL);
        float x = rtl ? Ui.dp(getContext(), 8) : left + size + Ui.dp(getContext(), 14);
        float y = top + textSize + Ui.dp(getContext(), 2);
        for (int i = 0; i < labels.length && i < values.length; i++) {
            paint.setColor(i < colors.length ? colors[i] : Ui.GOLD);
            canvas.drawRect(x, y - textSize, x + textSize, y, paint);
            paint.setColor(Ui.text());
            int percent = (int) Math.round(Math.max(0, values[i]) * 100.0 / total);
            canvas.drawText(labels[i], x + textSize + Ui.dp(getContext(), 8), y, paint);
            paint.setColor(Ui.muted());
            String detail = String.format(Locale.US, "%d%%", percent);
            canvas.drawText(detail, x + textSize + Ui.dp(getContext(), 8),
                    y + textSize + Ui.dp(getContext(), 2), paint);
            y += textSize * 2.7f;
        }
    }
}
