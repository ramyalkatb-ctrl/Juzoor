package com.ramyelbanna.juzoor.ui;

import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;

import com.ramyelbanna.juzoor.core.Prefs;

/**
 * Juzoor 4.5.0 — Material 3 design tokens.
 *
 * <p>The app keeps its gold-on-charcoal identity, but every surface, outline and
 * state layer is derived from a small token set so the whole UI can shift at
 * once.  When {@link Prefs#dynamicColor()} is on and the device runs Android
 * 8.1+, the secondary accent is sampled from the wallpaper
 * ({@link WallpaperManager#getWallpaperColors}) — the same idea as Material You,
 * implemented without a Compose dependency so it works on the plain
 * {@code Activity} hierarchy the app already uses.</p>
 */
public final class Theme {

    /** Material 3 shape scale (dp). */
    public static final float R_XS = 8f;
    public static final float R_S = 12f;
    public static final float R_M = 16f;
    public static final float R_L = 20f;
    public static final float R_XL = 28f;

    private static int accent = 0;
    private static boolean accentResolved = false;

    private Theme() {
    }

    /** Brand gold — the primary role. */
    public static int primary() {
        return Ui.GOLD;
    }

    /**
     * Secondary accent.  Defaults to brand gold; replaced by the wallpaper hue
     * when dynamic colour is enabled and the platform exposes it.
     */
    public static int accent(Context context) {
        if (!Prefs.dynamicColor()) return Ui.GOLD;
        if (accentResolved) return accent;
        accentResolved = true;
        accent = Ui.GOLD;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                WallpaperManager wm = WallpaperManager.getInstance(context);
                if (wm != null) {
                    android.app.WallpaperColors colors =
                            wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                    if (colors != null && colors.getPrimaryColor() != null) {
                        float[] hsv = new float[3];
                        Color.colorToHSV(colors.getPrimaryColor().toArgb(), hsv);
                        // Keep the Juzoor gold saturation/value envelope so the
                        // sampled hue still reads as part of the brand.
                        hsv[1] = Math.max(0.45f, Math.min(0.85f, hsv[1]));
                        hsv[2] = Math.max(0.72f, Math.min(0.92f, hsv[2]));
                        accent = Color.HSVToColor(hsv);
                    }
                }
            }
        } catch (Throwable ignored) {
            accent = Ui.GOLD;
        }
        return accent;
    }

    /** Clears the memoised wallpaper accent (called when the toggle changes). */
    public static void invalidate() {
        accentResolved = false;
        accent = 0;
    }

    /** Tonal surface: the base surface lifted by {@code level} (0..4). */
    public static int surface(int level) {
        int base = Ui.surface();
        if (!Ui.dark()) return base;
        int lift = Math.min(4, Math.max(0, level)) * 6;
        return Color.rgb(clamp(Color.red(base) + lift), clamp(Color.green(base) + lift),
                clamp(Color.blue(base) + lift));
    }

    /** 14% accent over the surface — the Material 3 "primary container" tone. */
    public static int accentContainer() {
        return blend(Ui.surface(), Ui.GOLD, 0.14f);
    }

    /** 22% accent — used for selected navigation indicators. */
    public static int accentState() {
        return blend(Ui.surface(), Ui.GOLD, 0.22f);
    }

    public static int outline() {
        return Ui.dark() ? 0xFF3A3325 : 0xFFD9D2C0;
    }

    public static int blend(int base, int overlay, float ratio) {
        float r = Math.max(0f, Math.min(1f, ratio));
        return Color.rgb(
                (int) (Color.red(base) * (1 - r) + Color.red(overlay) * r),
                (int) (Color.green(base) * (1 - r) + Color.green(overlay) * r),
                (int) (Color.blue(base) * (1 - r) + Color.blue(overlay) * r));
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }
}
