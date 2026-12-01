package com.ramyelbanna.juzoor;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.ramyelbanna.juzoor.core.CacheCleaner;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;

import java.util.Locale;

/* loaded from: /workspace/apk_extract/classes.dex */
public class App extends Application {

    /** Logcat tag used for every language switch (requirement of the 4.3.0 spec). */
    public static final String LOCALE_TAG = "Localization";

    private int startedActivities;
    private final Handler lifecycle = new Handler(Looper.getMainLooper());
    private final Runnable clearCacheTask = new Runnable() {
        @Override
        public void run() {
            if (startedActivities > 0 || !Prefs.autoClearCache()) return;
            // cache/work can contain a whole unpacked APK and Jadx tree, so
            // the deletion runs off the UI thread. The method itself also
            // refuses to delete while a conversion or batch is running.
            new Thread(new Runnable() {
                @Override
                public void run() {
                    clearTemporaryCache(App.this, "app exit");
                }
            }, "juzoor-cache").start();
        }
    };

    @Override // android.app.Application
    public void onCreate() {
        super.onCreate();
        Prefs.init(this);
        LogManager.init(this);
        LogManager.setAutoSave(Prefs.autoLog());
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity activity, Bundle state) {
            }

            @Override
            public void onActivityStarted(Activity activity) {
                startedActivities++;
                lifecycle.removeCallbacks(clearCacheTask);
            }

            @Override
            public void onActivityResumed(Activity activity) {
            }

            @Override
            public void onActivityPaused(Activity activity) {
            }

            @Override
            public void onActivityStopped(Activity activity) {
                startedActivities = Math.max(0, startedActivities - 1);
                if (startedActivities == 0 && !activity.isChangingConfigurations()) {
                    lifecycle.removeCallbacks(clearCacheTask);
                    lifecycle.postDelayed(clearCacheTask, 1500L);
                }
            }

            @Override
            public void onActivitySaveInstanceState(Activity activity, Bundle state) {
            }

            @Override
            public void onActivityDestroyed(Activity activity) {
            }
        });
        applyLocale();
        LogManager.i("Juzoor started \u2014 v" + Prefs.VERSION);
    }

    /**
     * 5.0.0 - clears the temporary cache folders.  Called when the last
     * activity stops and the "Auto-clear cache" setting is on, or manually
     * from Settings.
     */
    public static CacheCleaner.Result clearTemporaryCache(Context context, String reason) {
        // A running conversion or batch owns cache/work; deleting it mid-run
        // would corrupt the output and leak the service notification. The
        // share provider's cache/export folder is not in the cleanup list
        // because a share target may still read it.
        if (com.ramyelbanna.juzoor.ConversionService.isRunning()
                || com.ramyelbanna.juzoor.BatchQueue.isRunning()) {
            LogManager.i(context.getString(R.string.log_cache_skipped));
            CacheCleaner.Result skipped = new CacheCleaner.Result();
            skipped.skipped = true;
            return skipped;
        }
        CacheCleaner.Result result = CacheCleaner.clear(context.getCacheDir());
        String line = "Cache cleared (" + reason + "): " + result.line();
        Log.i("Settings", line);
        LogManager.i(line);
        return result;
    }

    @Override // android.app.Application, android.content.ComponentCallbacks
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        applyLocale();
    }

    /**
     * Applies the language saved in {@link Prefs#lang()} to the whole process.
     *
     * <p>Two mechanisms are used on purpose:</p>
     * <ul>
     *   <li>{@link AppCompatDelegate#setApplicationLocales(LocaleListCompat)} — the
     *       official per-app language API.  On API 33+ it is backed by the
     *       framework {@code LocaleManager} and survives process death; on
     *       API 26-32 AppCompat persists it through its metadata holder service.</li>
     *   <li>A direct {@link Configuration} update — guarantees that the resources
     *       of this process are already in the right locale for the very first
     *       frame, even on API 26 where the activities are plain
     *       {@link android.app.Activity} subclasses.</li>
     * </ul>
     */
    public void applyLocale() {
        String tag = Prefs.lang();
        Locale locale = localeFor(tag);
        Locale.setDefault(locale);

        LocaleListCompat wanted = LocaleListCompat.forLanguageTags(tag);
        if (!wanted.equals(AppCompatDelegate.getApplicationLocales())) {
            AppCompatDelegate.setApplicationLocales(wanted);
        }

        Configuration configuration = new Configuration(getResources().getConfiguration());
        configuration.setLocale(locale);
        configuration.setLayoutDirection(locale);
        configuration.fontScale = Prefs.fontScale();
        getResources().updateConfiguration(configuration, getResources().getDisplayMetrics());
    }

    /** Maps a stored language tag to a concrete {@link Locale}. */
    public static Locale localeFor(String tag) {
        if (tag == null || tag.trim().isEmpty()) return new Locale("ar");
        if ("ar".equalsIgnoreCase(tag)) return new Locale("ar");
        if ("en".equalsIgnoreCase(tag)) return Locale.US;
        return Locale.forLanguageTag(tag);
    }

    /**
     * Changes the application language, logs it to Logcat under the
     * {@code Localization} tag and applies it immediately.
     *
     * @return the upper-case language code that was applied ({@code EN} / {@code AR}).
     */
    public String setLanguage(String tag) {
        String normalized = "en".equalsIgnoreCase(tag) ? "en" : "ar";
        Prefs.setLang(normalized);
        applyLocale();
        String label = normalized.toUpperCase(Locale.US);
        Log.d(LOCALE_TAG, "Language changed to: " + label);
        LogManager.i("Language changed to: " + label);
        return label;
    }

    /** Applies the saved 100%–150% font scale to every screen without a restart. */
    public void applyFontScale() {
        Configuration configuration = new Configuration(getResources().getConfiguration());
        configuration.fontScale = Prefs.fontScale();
        getResources().updateConfiguration(configuration, getResources().getDisplayMetrics());
    }
}
