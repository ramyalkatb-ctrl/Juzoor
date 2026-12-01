package com.ramyelbanna.juzoor.ui;

import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import com.ramyelbanna.juzoor.core.Prefs;

/**
 * Juzoor 4.5.0 — small, dependency-free motion helpers.
 *
 * <p>Every animation is skipped when the user turns motion off in Settings, and
 * every one is a plain {@code ViewPropertyAnimator} so nothing leaks a handler
 * or keeps a reference to a destroyed Activity.</p>
 */
public final class Anim {

    private Anim() {
    }

    /** Fade + rise a freshly added card into place. */
    public static void enter(View view, int index) {
        if (view == null || !motion()) return;
        view.setAlpha(0f);
        view.setTranslationY(Ui.dp(view.getContext(), 14f));
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(Math.min(duration(220L), index * 28L))
                .setDuration(duration(260L))
                .setInterpolator(new DecelerateInterpolator(1.6f))
                .start();
    }

    /** Gentle press feedback for tappable cards. */
    public static void press(View view) {
        if (view == null || !motion()) return;
        view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(duration(90L)).start();
    }

    public static void release(View view) {
        if (view == null || !motion()) return;
        view.animate().scaleX(1f).scaleY(1f)
                .setDuration(duration(180L))
                .setInterpolator(new OvershootInterpolator(2.2f))
                .start();
    }

    /** Pop-in for badges and chips. */
    public static void pop(View view) {
        if (view == null || !motion()) return;
        view.setScaleX(0.6f);
        view.setScaleY(0.6f);
        view.setAlpha(0f);
        view.animate().scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(duration(240L))
                .setInterpolator(new OvershootInterpolator(2.6f))
                .start();
    }

    /** Cross-fade a content swap (used when a tool finishes). */
    public static void swap(final View view, final Runnable change) {
        if (view == null || !motion()) {
            if (change != null) change.run();
            return;
        }
        view.animate().alpha(0f).setDuration(duration(110L)).withEndAction(new Runnable() {
            @Override
            public void run() {
                if (change != null) change.run();
                view.animate().alpha(1f).setDuration(duration(170L)).start();
            }
        }).start();
    }

    /** True when the user selected Normal or Fast motion. */
    public static boolean motion() {
        return !"off".equals(Prefs.animationSpeed());
    }

    /** Fast motion halves every duration; Off is handled before we get here. */
    public static long duration(long base) {
        return "fast".equals(Prefs.animationSpeed()) ? Math.max(40L, base / 2L) : base;
    }
}
