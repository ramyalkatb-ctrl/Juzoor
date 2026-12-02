package com.ramyelbanna.juzoor.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import com.ramyelbanna.juzoor.R;
import com.ramyelbanna.juzoor.core.Prefs;

import java.util.Random;

/**
 * Juzoor 5.9.0 - "Neon Horror" cinematic hero.
 *
 * <p>A Matrix-inspired silhouette in a long coat lifts an Android robot by the
 * neck above its head while digital rain falls behind it. The whole scene is
 * drawn with Canvas paths (no bitmaps), so it stays crisp at every density and
 * costs one view. The first four seconds are the cinematic lift; afterwards
 * only a slow glow pulse and the rain keep moving.</p>
 *
 * <p>The figure is an original stylized silhouette, not a likeness of any
 * actor or film frame. It is deliberately abstract: dark coat, rectangular
 * glasses, neon rim light and a green data-rain background.</p>
 */
public class MatrixHeroView extends View {

    private static final int NEON = 0xFF39FF88;
    private static final int CYAN = 0xFF22D3EE;
    private static final int VOID = 0xFF030605;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rainPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scanPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final char[] glyph = new char[1];
    private Shader backgroundShader;
    private Shader glowShader;
    private Shader scanShader;
    private final RectF rect = new RectF();
    private final Random random = new Random(0x4A555A4F);
    private Column[] columns = new Column[0];
    private final float[] sparks = new float[18];

    private ValueAnimator lift;
    private ValueAnimator pulse;
    private float phase;
    private float pulseValue;
    private long startNanos;
    private int width;
    private int height;

    public MatrixHeroView(Context context) {
        super(context);
        init();
    }

    public MatrixHeroView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public MatrixHeroView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        rainPaint.setTypeface(Typeface.MONOSPACE);
        rainPaint.setColor(NEON);
        textPaint.setTypeface(Typeface.MONOSPACE);
        textPaint.setColor(NEON);
        scanPaint.setShader(new LinearGradient(0f, 0f, 0f, 1f,
                new int[]{0x00000000, 0x3339FF88, 0x00000000},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        setBackgroundColor(VOID);
        setContentDescription(getContext().getString(R.string.hero_matrix_desc));
        for (int i = 0; i < sparks.length; i += 2) {
            sparks[i] = random.nextFloat();
            sparks[i + 1] = random.nextFloat();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int hMode = MeasureSpec.getMode(heightMeasureSpec);
        int h = MeasureSpec.getSize(heightMeasureSpec);
        if (hMode != MeasureSpec.EXACTLY) {
            h = (int) (Ui.dp(getContext(), 228f));
            if (hMode == MeasureSpec.AT_MOST) h = Math.min(h, MeasureSpec.getSize(heightMeasureSpec));
        }
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        width = w;
        height = h;
        rebuildRain();
        rebuildShaders();
        startNanos = System.nanoTime();
    }

    private void rebuildShaders() {
        if (width <= 0 || height <= 0) return;
        backgroundShader = new LinearGradient(0f, 0f, 0f, height,
                new int[]{0xFF030605, 0xFF061109, 0xFF030605},
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP);
        float cx = width * 0.5f;
        float cy = height * 0.52f;
        float radius = Math.max(width, height) * 0.66f;
        glowShader = new RadialGradient(cx, cy, radius,
                new int[]{0xFF39FF88, 0x1839FF88, 0x00000000},
                new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP);
        scanShader = new LinearGradient(0f, 0f, 0f, 36f,
                new int[]{0x00000000, 0x2639FF88, 0x00000000},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
    }

    private void rebuildRain() {
        if (width <= 0 || height <= 0) return;
        rainPaint.setTextSize(Math.max(Ui.dp(getContext(), 9f), width / 46f));
        int count = Math.max(10, width / Math.max(1, (int) rainPaint.getTextSize()));
        columns = new Column[count];
        float step = (float) width / count;
        for (int i = 0; i < count; i++) {
            columns[i] = new Column();
            columns[i].x = i * step + step * 0.5f;
            columns[i].y = random.nextFloat() * height;
            columns[i].speed = 24f + random.nextFloat() * 62f;
            columns[i].length = 5 + random.nextInt(12);
            columns[i].alpha = 0.16f + random.nextFloat() * 0.44f;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (getWindowVisibility() == VISIBLE) start();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) start();
        else stop();
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    private void start() {
        if (isInEditMode()) return;
        if ("off".equals(Prefs.animationSpeed())) {
            phase = 1f;
            pulseValue = 0.55f;
            startNanos = System.nanoTime();
            postInvalidate();
            return;
        }
        if (lift == null) {
            lift = ValueAnimator.ofFloat(0f, 1f);
            lift.setDuration(4200L);
            lift.setInterpolator(new DecelerateInterpolator(1.45f));
            lift.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    Object value = animation.getAnimatedValue();
                    if (value instanceof Float) phase = (Float) value;
                    postInvalidateOnAnimation();
                }
            });
        }
        if (pulse == null) {
            pulse = ValueAnimator.ofFloat(0f, 1f);
            pulse.setDuration(2600L);
            pulse.setRepeatCount(ValueAnimator.INFINITE);
            pulse.setRepeatMode(ValueAnimator.REVERSE);
            pulse.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    Object value = animation.getAnimatedValue();
                    if (value instanceof Float) pulseValue = (Float) value;
                    postInvalidateOnAnimation();
                }
            });
        }
        phase = 0f;
        pulseValue = 0f;
        startNanos = System.nanoTime();
        lift.start();
        pulse.start();
    }

    private void stop() {
        if (lift != null) lift.cancel();
        if (pulse != null) pulse.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (width <= 0 || height <= 0) return;
        float t = (System.nanoTime() - startNanos) / 1_000_000_000f;
        if (phase == 0f && lift != null && lift.isRunning()) phase = 0f;
        if (phase <= 0f) phase = 0.001f;

        drawBackground(canvas);
        drawEmblem(canvas);
        drawRain(canvas, t);
        drawSparks(canvas, t);

        // A short, subtle camera shake while the figure rises.
        float shake = Math.max(0f, 1f - phase * 3.2f);
        float dx = (float) Math.sin(t * 47f) * Ui.dp(getContext(), 0.8f) * shake;
        float dy = (float) Math.cos(t * 53f) * Ui.dp(getContext(), 0.7f) * shake;
        canvas.save();
        canvas.translate(dx, dy);
        drawFigure(canvas);
        canvas.restore();

        drawScanline(canvas, t);

        // Re-arm the frame loop after the entrance finished: the rain and the
        // pulse are the only moving parts from here on.
        if (lift != null && !lift.isRunning() && pulse != null && pulse.isRunning()) {
            postInvalidateOnAnimation();
        }
    }

    private void drawBackground(Canvas canvas) {
        paint.setShader(backgroundShader);
        canvas.drawRect(0, 0, width, height, paint);
        paint.setShader(glowShader);
        paint.setAlpha(0x32 + (int) (pulseValue * 0x1A));
        canvas.drawRect(0, 0, width, height, paint);
        paint.setAlpha(255);
        paint.setShader(null);
    }

    /** A faint gold Juzoor tree behind the scene, tying the hero to the logo. */
    private void drawEmblem(Canvas canvas) {
        float cx = width * 0.5f;
        float cy = height * 0.17f;
        float rx = width * 0.115f;
        float ry = height * 0.12f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, Ui.dp(getContext(), 0.9f)));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0x35D4AF37);
        path.reset();
        path.moveTo(cx, cy - ry);
        path.lineTo(cx + rx, cy - ry * 0.45f);
        path.lineTo(cx + rx, cy + ry * 0.45f);
        path.lineTo(cx, cy + ry);
        path.lineTo(cx - rx, cy + ry * 0.45f);
        path.lineTo(cx - rx, cy - ry * 0.45f);
        path.close();
        canvas.drawPath(path, paint);
        path.reset();
        path.moveTo(cx, cy + ry);
        path.lineTo(cx, height * 0.82f);
        path.moveTo(cx, height * 0.56f);
        path.lineTo(cx - width * 0.10f, height * 0.66f);
        path.moveTo(cx, height * 0.62f);
        path.lineTo(cx + width * 0.11f, height * 0.72f);
        path.moveTo(cx, height * 0.82f);
        path.lineTo(cx - width * 0.08f, height * 0.92f);
        path.moveTo(cx, height * 0.82f);
        path.lineTo(cx + width * 0.08f, height * 0.92f);
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawRain(Canvas canvas, float time) {
        float textSize = rainPaint.getTextSize();
        for (Column column : columns) {
            column.y += column.speed * (1f / 60f);
            if (column.y - column.length * textSize > height) {
                column.y = -textSize;
                column.speed = 24f + random.nextFloat() * 62f;
                column.length = 5 + random.nextInt(12);
            }
            for (int i = 0; i < column.length; i++) {
                float y = column.y - i * textSize;
                if (y < -textSize || y > height + textSize) continue;
                int alpha = (int) (255f * column.alpha * (1f - (float) i / column.length));
                rainPaint.setColor((alpha << 24) | (NEON & 0x00FFFFFF));
                glyph[0] = (char) (0x30A0 + (Math.abs((int) (y * 13 + i * 7
                        + column.x)) % 96));
                canvas.drawText(glyph, 0, 1, column.x, y, rainPaint);
            }
        }
    }

    private void drawSparks(Canvas canvas, float time) {
        for (int i = 0; i < sparks.length; i += 2) {
            float x = sparks[i] * width;
            float base = sparks[i + 1];
            float y = (base + time * (0.006f + (i % 5) * 0.001f)) % 1f * height;
            int alpha = 0x40 + (int) (0x80 * (0.5f + 0.5f
                    * Math.sin(time * 2.1f + i)));
            paint.setColor((alpha << 24) | (i % 4 == 0 ? CYAN : NEON));
            canvas.drawCircle(x, y, Ui.dp(getContext(), i % 3 == 0 ? 1.6f : 1.0f),
                    paint);
        }
    }

    private void drawFigure(Canvas canvas) {
        float lift = smooth(phase, 0.16f, 0.72f);
        float rise = 1f - Math.min(1f, phase / 0.28f);
        float offsetY = rise * height * 0.16f;
        float alpha = Math.min(1f, phase / 0.20f);
        float breath = 0.5f + 0.5f * pulseValue;

        float cx = width * 0.5f;
        float baseY = height * 0.94f;
        float scale = 0.94f + 0.06f * Math.min(1f, phase * 1.4f);

        float centerY = height * 0.5f;
        canvas.save();
        canvas.translate(cx, centerY);
        canvas.scale(scale, scale);
        canvas.translate(-cx, -centerY);
        canvas.translate(0f, offsetY);

        // Wide translucent rim light.
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeCap(Paint.Cap.ROUND);
        glow.setStrokeJoin(Paint.Join.ROUND);
        int rimAlpha = (int) (0x18 + 0x12 * breath);
        glow.setColor((rimAlpha << 24) | (NEON & 0x00FFFFFF));
        glow.setStrokeWidth(11f);
        canvas.drawPath(coatPath(), glow);
        canvas.drawPath(headPath(), glow);

        // Coat body.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xEE041008);
        canvas.drawPath(coatPath(), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.0f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(withAlpha(NEON, alpha * 0.92f));
        canvas.drawPath(coatPath(), paint);

        // Collar / shirt V.
        paint.setColor(withAlpha(CYAN, alpha * 0.55f));
        paint.setStrokeWidth(1.5f);
        canvas.drawPath(collarPath(), paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(NEON, alpha * 0.10f));
        canvas.drawPath(collarPath(), paint);

        // Legs and left arm: thick silhouette strokes.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(8f);
        paint.setColor(withAlpha(0xFF07130B, alpha));
        canvas.drawLine(cx - width * 0.045f, height * 0.56f,
                cx - width * 0.075f, height * 0.915f, paint);
        canvas.drawLine(cx + width * 0.045f, height * 0.56f,
                cx + width * 0.075f, height * 0.915f, paint);
        paint.setColor(withAlpha(NEON, alpha * 0.28f));
        paint.setStrokeWidth(1.2f);
        canvas.drawLine(cx - width * 0.048f, height * 0.57f,
                cx - width * 0.076f, height * 0.91f, paint);
        canvas.drawLine(cx + width * 0.048f, height * 0.57f,
                cx + width * 0.076f, height * 0.91f, paint);

        // Left arm hangs down.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(7.5f);
        paint.setColor(withAlpha(0xFF07130B, alpha));
        path.reset();
        path.moveTo(cx - width * 0.135f, height * 0.40f);
        path.cubicTo(cx - width * 0.19f, height * 0.49f,
                cx - width * 0.17f, height * 0.62f,
                cx - width * 0.15f, height * 0.73f);
        canvas.drawPath(path, paint);
        paint.setStrokeWidth(1.4f);
        paint.setColor(withAlpha(NEON, alpha * 0.38f));
        canvas.drawPath(path, paint);

        // Right arm: the hand travels from waist level to the Android's neck.
        float handX = cx + width * (0.10f - 0.10f * lift);
        float handY = height * (0.38f - 0.285f * lift);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(7.5f);
        paint.setColor(withAlpha(0xFF07130B, alpha));
        path.reset();
        path.moveTo(cx + width * 0.135f, height * 0.40f);
        path.cubicTo(cx + width * 0.20f, height * (0.36f - 0.10f * lift),
                cx + width * 0.17f, height * (0.27f - 0.07f * lift),
                handX, handY);
        canvas.drawPath(path, paint);
        paint.setStrokeWidth(1.5f);
        paint.setColor(withAlpha(NEON, alpha * 0.55f));
        canvas.drawPath(path, paint);

        // Android robot held above the head.
        float androidX = cx + width * (0.13f - 0.13f * lift);
        float androidY = height * (0.42f - 0.33f * lift);
        drawAndroid(canvas, androidX, androidY, alpha, breath);

        // Gripping hand and fingers.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFF07130B, alpha));
        canvas.drawCircle(handX, handY, 4.2f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f);
        paint.setColor(withAlpha(NEON, alpha * 0.8f));
        canvas.drawCircle(handX, handY, 4.2f, paint);
        canvas.drawLine(handX - 3.5f, handY - 2.5f,
                cx - width * 0.005f, androidY + 5.0f, paint);
        canvas.drawLine(handX + 3.0f, handY - 2.0f,
                cx + width * 0.012f, androidY + 5.0f, paint);

        // Head, neck, glasses.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFF07130B, alpha));
        canvas.drawPath(headPath(), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.7f);
        paint.setColor(withAlpha(NEON, alpha * 0.9f));
        canvas.drawPath(headPath(), paint);
        paint.setStrokeWidth(4.2f);
        paint.setColor(withAlpha(NEON, alpha * 0.13f));
        canvas.drawPath(headPath(), paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(NEON, alpha * 0.85f));
        rect.set(cx - width * 0.043f, height * 0.225f,
                cx - width * 0.012f, height * 0.245f);
        canvas.drawRoundRect(rect, 1.2f, 1.2f, paint);
        rect.set(cx + width * 0.012f, height * 0.225f,
                cx + width * 0.043f, height * 0.245f);
        canvas.drawRoundRect(rect, 1.2f, 1.2f, paint);
        paint.setStrokeWidth(1.4f);
        paint.setColor(withAlpha(NEON, alpha * 0.65f));
        canvas.drawLine(cx - width * 0.012f, height * 0.235f,
                cx + width * 0.012f, height * 0.235f, paint);

        // A few coat seams / data lines.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.9f);
        paint.setColor(withAlpha(CYAN, alpha * 0.25f));
        canvas.drawLine(cx - width * 0.02f, height * 0.48f,
                cx - width * 0.01f, height * 0.90f, paint);
        canvas.drawLine(cx + width * 0.03f, height * 0.48f,
                cx + width * 0.055f, height * 0.90f, paint);

        canvas.restore();
    }

    private void drawAndroid(Canvas canvas, float x, float y, float alpha,
                             float breath) {
        float w = width * 0.095f;
        float h = height * 0.115f;
        float glowAlpha = 0.30f + 0.25f * breath;

        // Glow halo.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(CYAN, alpha * glowAlpha * 0.20f));
        canvas.drawCircle(x, y, w * 0.85f, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFF07130B, alpha));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.2f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(withAlpha(CYAN, alpha * 0.95f));

        // Head: a rounded dome, the classic Android silhouette.
        rect.set(x - w * 0.48f, y - h * 0.48f, x + w * 0.48f, y + h * 0.05f);
        canvas.drawRoundRect(rect, w * 0.48f, w * 0.48f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFF07130B, alpha));
        canvas.drawRoundRect(rect, w * 0.48f, w * 0.48f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(withAlpha(CYAN, alpha * 0.95f));
        canvas.drawRoundRect(rect, w * 0.48f, w * 0.48f, paint);

        // Antennae.
        canvas.drawLine(x - w * 0.22f, y - h * 0.48f,
                x - w * 0.34f, y - h * 0.68f, paint);
        canvas.drawLine(x + w * 0.22f, y - h * 0.48f,
                x + w * 0.34f, y - h * 0.68f, paint);

        // Eyes.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(NEON, alpha));
        canvas.drawCircle(x - w * 0.19f, y - h * 0.30f, w * 0.055f, paint);
        canvas.drawCircle(x + w * 0.19f, y - h * 0.30f, w * 0.055f, paint);

        // Body.
        rect.set(x - w * 0.34f, y + h * 0.02f, x + w * 0.34f, y + h * 0.44f);
        canvas.drawRoundRect(rect, w * 0.12f, w * 0.12f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(0xFF07130B, alpha));
        canvas.drawRoundRect(rect, w * 0.12f, w * 0.12f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(withAlpha(CYAN, alpha * 0.9f));
        canvas.drawRoundRect(rect, w * 0.12f, w * 0.12f, paint);

        // Arms and legs.
        paint.setStrokeWidth(2.0f);
        canvas.drawLine(x - w * 0.34f, y + h * 0.10f,
                x - w * 0.56f, y + h * 0.30f, paint);
        canvas.drawLine(x + w * 0.34f, y + h * 0.10f,
                x + w * 0.56f, y + h * 0.30f, paint);
        canvas.drawLine(x - w * 0.18f, y + h * 0.44f,
                x - w * 0.22f, y + h * 0.68f, paint);
        canvas.drawLine(x + w * 0.18f, y + h * 0.44f,
                x + w * 0.22f, y + h * 0.68f, paint);

        // Android chest highlight.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(CYAN, alpha * 0.45f));
        canvas.drawCircle(x, y + h * 0.22f, w * 0.07f, paint);
    }

    private void drawScanline(Canvas canvas, float time) {
        float y = (time * 0.18f % 1f) * (height + 80f) - 40f;
        scanPaint.setShader(scanShader);
        canvas.save();
        canvas.translate(0f, y - 18f);
        canvas.drawRect(0f, 0f, width, 36f, scanPaint);
        canvas.restore();
        scanPaint.setShader(null);
    }

    private Path coatPath() {
        float cx = width * 0.5f;
        float w = width;
        float h = height;
        path.reset();
        path.moveTo(cx - w * 0.14f, h * 0.34f);
        path.lineTo(cx + w * 0.14f, h * 0.34f);
        path.lineTo(cx + w * 0.17f, h * 0.44f);
        path.lineTo(cx + w * 0.21f, h * 0.57f);
        path.lineTo(cx + w * 0.23f, h * 0.94f);
        path.lineTo(cx + w * 0.10f, h * 0.94f);
        path.lineTo(cx + w * 0.06f, h * 0.57f);
        path.lineTo(cx - w * 0.06f, h * 0.57f);
        path.lineTo(cx - w * 0.10f, h * 0.94f);
        path.lineTo(cx - w * 0.23f, h * 0.94f);
        path.lineTo(cx - w * 0.21f, h * 0.57f);
        path.lineTo(cx - w * 0.17f, h * 0.44f);
        path.close();
        return path;
    }

    private Path collarPath() {
        float cx = width * 0.5f;
        float w = width;
        float h = height;
        path.reset();
        path.moveTo(cx - w * 0.105f, h * 0.335f);
        path.lineTo(cx, h * 0.45f);
        path.lineTo(cx + w * 0.105f, h * 0.335f);
        path.lineTo(cx + w * 0.06f, h * 0.315f);
        path.lineTo(cx, h * 0.39f);
        path.lineTo(cx - w * 0.06f, h * 0.315f);
        path.close();
        return path;
    }

    private Path headPath() {
        float cx = width * 0.5f;
        float w = width;
        float h = height;
        path.reset();
        rect.set(cx - w * 0.052f, h * 0.165f,
                cx + w * 0.052f, h * 0.305f);
        path.addRoundRect(rect, w * 0.052f, h * 0.07f, Path.Direction.CW);
        return path;
    }

    private static float smooth(float value, float start, float end) {
        float t = Math.max(0f, Math.min(1f, (value - start) / (end - start)));
        return t * t * (3f - 2f * t);
    }

    private static int withAlpha(int color, float alpha) {
        int a = (int) (255f * Math.max(0f, Math.min(1f, alpha)));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    private static final class Column {
        float x;
        float y;
        float speed;
        int length;
        float alpha;
    }
}
