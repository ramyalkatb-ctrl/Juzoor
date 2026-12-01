package com.ramyelbanna.juzoor.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.EditText;

/**
 * 5.1.0 code editor surface: a toggleable line-number gutter drawn in the
 * same view, a selectable font family and two-finger pinch-to-zoom.
 *
 * <p>The gutter is part of the editor's left padding, so it scrolls vertically
 * with the code but stays pinned horizontally.  Only the visible line numbers
 * are drawn on every frame, which keeps the cost independent of file length.</p>
 */
public class CodeEditText extends EditText {

    private final Paint gutterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ScaleGestureDetector scaleDetector;
    private float zoom = 1.0f;
    private float baseSp = 12.0f;
    private int gutterWidth;
    private int gutterBackground = 0xFF1E1E26;
    private boolean lineNumbers = true;

    public CodeEditText(Context context) {
        super(context);
        gutterPaint.setTypeface(android.graphics.Typeface.MONOSPACE);
        gutterPaint.setTextAlign(Paint.Align.RIGHT);
        scaleDetector = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        setZoom(zoom * detector.getScaleFactor());
                        return true;
                    }
                });
        updateGutter();
    }

    public void setBaseTextSize(float sp) {
        this.baseSp = sp;
        applyTextSize();
    }

    public float getZoom() {
        return zoom;
    }

    public void setZoom(float value) {
        float next = Math.max(0.75f, Math.min(2.0f, value));
        if (Math.abs(next - zoom) < 0.01f) return;
        zoom = next;
        applyTextSize();
    }

    public void setGutterColors(int background, int text) {
        this.gutterBackground = background;
        gutterPaint.setColor(text);
        invalidate();
    }

    /** 5.1.0 - the line-number gutter can be turned off in Settings. */
    public void setLineNumbersEnabled(boolean enabled) {
        if (this.lineNumbers == enabled) return;
        this.lineNumbers = enabled;
        updateGutter();
        invalidate();
    }

    public boolean isLineNumbersEnabled() {
        return lineNumbers;
    }

    /** 5.1.0 - monospace, sans-serif or serif editor face. */
    public void setCodeTypeface(String family) {
        android.graphics.Typeface face;
        if ("sans".equals(family)) face = android.graphics.Typeface.SANS_SERIF;
        else if ("serif".equals(family)) face = android.graphics.Typeface.SERIF;
        else face = android.graphics.Typeface.MONOSPACE;
        setTypeface(face);
        gutterPaint.setTypeface(face);
        updateGutter();
        invalidate();
    }

    private void applyTextSize() {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, baseSp * zoom);
        updateGutter();
        requestLayout();
        invalidate();
    }

    private void updateGutter() {
        int digits = Math.max(3, String.valueOf(Math.max(1, getLineCount())).length());
        gutterPaint.setTextSize(getTextSize() * 0.78f);
        gutterWidth = lineNumbers
                ? (int) (gutterPaint.measureText("8") * digits
                + 22 * getResources().getDisplayMetrics().density)
                : 0;
        int top = getPaddingTop();
        int right = getPaddingRight();
        int bottom = getPaddingBottom();
        if (getPaddingLeft() != gutterWidth) {
            setPadding(gutterWidth, top, right, bottom);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        return super.onTouchEvent(event);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!lineNumbers) return;
        // Paint the gutter after the text so a horizontally scrolled long line
        // cannot show through the line numbers, then draw the numbers on top.
        canvas.drawRect(getScrollX(), getScrollY(), getScrollX() + gutterWidth,
                getScrollY() + getHeight(), gutterFill());
        drawLineNumbers(canvas);
    }

    private final Paint fill = new Paint();

    private Paint gutterFill() {
        fill.setColor(gutterBackground);
        return fill;
    }

    private void drawLineNumbers(Canvas canvas) {
        Layout layout = getLayout();
        if (layout == null) return;
        int scrollY = getScrollY();
        int first = layout.getLineForVertical(Math.max(0, scrollY - getExtendedPaddingTop()));
        int last = layout.getLineForVertical(scrollY + getHeight());
        int top = getExtendedPaddingTop();
        int lineHeight = getLineHeight();
        float x = getScrollX() + gutterWidth - 8 * getResources().getDisplayMetrics().density;
        for (int line = first; line <= last && line < layout.getLineCount(); line++) {
            float baseline = layout.getLineBaseline(line) + top;
            if (baseline < scrollY - lineHeight) continue;
            if (baseline > scrollY + getHeight() + lineHeight) break;
            canvas.drawText(String.valueOf(line + 1), x, baseline, gutterPaint);
        }
    }

    @Override
    protected void onTextChanged(CharSequence text, int start, int lengthBefore, int lengthAfter) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter);
        updateGutter();
    }
}
