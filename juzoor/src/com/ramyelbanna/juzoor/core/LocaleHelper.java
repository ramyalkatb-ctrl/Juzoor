package com.ramyelbanna.juzoor.core;

import android.content.Context;
import android.content.res.Configuration;

import com.ramyelbanna.juzoor.App;

import java.util.Locale;

/**
 * Juzoor 4.3.0 - per-activity locale wrapper.
 *
 * <p>{@link android.app.Activity#attachBaseContext(Context)} is the earliest
 * point where an Activity can receive a configuration, so every screen calls
 * {@link #wrap(Context)} there.  This guarantees that
 * {@code getString()} / {@code getResources()} return the selected language
 * on API 26-32 as well, where the activities are plain {@code Activity}
 * subclasses and therefore do not get AppCompat's automatic locale injection.</p>
 */
public final class LocaleHelper {

    private LocaleHelper() {
    }

    public static Context wrap(Context base) {
        if (base == null) return null;
        Prefs.init(base);
        Locale locale = App.localeFor(Prefs.lang());
        Locale.setDefault(locale);
        Configuration configuration = new Configuration(base.getResources().getConfiguration());
        configuration.setLocale(locale);
        configuration.setLayoutDirection(locale);
        configuration.fontScale = Prefs.fontScale();
        return base.createConfigurationContext(configuration);
    }

    /** True when the current process language is Arabic. */
    public static boolean isArabic() {
        return "ar".equalsIgnoreCase(Prefs.lang());
    }

    /** Upper-case code used by the {@code Localization} Logcat tag: EN / AR. */
    public static String code() {
        return isArabic() ? "AR" : "EN";
    }
}
