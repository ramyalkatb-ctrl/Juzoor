package com.ramyelbanna.juzoor;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.ui.Ui;

/* loaded from: /workspace/apk_extract/classes.dex */
public abstract class BaseActivity extends Activity {
    protected LinearLayout body;
    private float appliedFontScale = 1.0f;
    private String appliedLang = "";
    /** Set while a locale/font change is forcing a rebuild of this screen. */
    protected boolean localeRecreating = false;
    /** Slow alpha pulse for the 5.4.1 neon background. */
    private android.animation.ValueAnimator neonPulse;

    @Override
    protected void attachBaseContext(android.content.Context base) {
        // Resolve the selected language before any resource is loaded so that
        // getString() is correct on the very first frame (API 26+).
        super.attachBaseContext(com.ramyelbanna.juzoor.core.LocaleHelper.wrap(base));
    }

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        Prefs.init(this);
        // Validate the device-bound license before any screen is drawn.
        com.ramyelbanna.juzoor.core.LicenseManager.verify(this);
        String threat = SecurityGuard.inspect(this);
        if (threat != null) {
            Intent warning = new Intent(this, SecurityWarningActivity.class);
            warning.putExtra(SecurityWarningActivity.EXTRA_REASON, threat);
            warning.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(warning);
            finish();
            return;
        }
        appliedFontScale = Prefs.fontScale();
        appliedLang = Prefs.lang();
        ((App) getApplication()).applyLocale();
        // MANDATORY (4.3.0): every screen reports the language it was built in.
        android.util.Log.d(App.LOCALE_TAG, getClass().getSimpleName()
                + " loaded with locale: " + com.ramyelbanna.juzoor.core.LocaleHelper.code());
        Window window = getWindow();
        window.setBackgroundDrawableResource(android.R.color.transparent);
        // Home / tools screens paint an emblem behind their content, so the
        // decor must stay transparent for the window drawable to show. 5.4.1
        // adds the neon wireframe, which takes precedence over the gold one.
        boolean emblem = showBackground() && (Prefs.neonGlow() || Prefs.bgLogo());
        window.getDecorView().setBackgroundColor(emblem ? 0x00000000 : Ui.bg());
        window.addFlags(Integer.MIN_VALUE);
        window.setStatusBarColor(Ui.statusBarColor());
        window.setNavigationBarColor(Ui.bg());
        if (Ui.dark()) {
            window.getDecorView().setSystemUiVisibility(0);
        } else {
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
        this.body = Ui.column(this);
        int dp = Ui.dp(this, 18.0f);
        this.body.setPadding(dp, Ui.dp(this, 14.0f), dp, Ui.dp(this, 32.0f));
        View content;
        if (scrollBody()) {
            ScrollView scrollView = new ScrollView(this);
            scrollView.setFillViewport(true);
            scrollView.setBackgroundColor(0x00000000);
            scrollView.addView(this.body, new FrameLayout.LayoutParams(-1, -2));
            content = scrollView;
        } else {
            // Screens with a weighted, self-scrolling list must fill the
            // viewport; nesting that list in a ScrollView would measure every
            // row and defeat recycling.
            this.body.setBackgroundColor(0x00000000);
            content = this.body;
        }
        if (bottomNav()) {
            // Material 3 scaffold: scrolling content above, navigation bar
            // pinned below.  The body keeps its own padding so the bar never
            // overlaps the last card.
            LinearLayout root = Ui.column(this);
            root.setBackgroundColor(Ui.bg());
            root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-1, -2);
            nlp.setMargins(Ui.dp(this, 8.0f), 0, Ui.dp(this, 8.0f), Ui.dp(this, 8.0f));
            root.addView(com.ramyelbanna.juzoor.ui.BottomNav.build(this, navSection()), nlp);
            setContentView(root);
        } else {
            setContentView(content);
        }
        if (showBackground() && (Prefs.neonGlow() || Prefs.bgLogo())) {
            boolean neon = Prefs.neonGlow();
            window.setBackgroundDrawableResource(neon ? R.drawable.bg_neon : R.drawable.bg_juzoor);
            // 5.1.0 - the settings slider controls how strongly the emblem
            // shows through; the decor drawable is mutated so the window
            // background texture keeps its original colours. 5.4.1 pulses the
            // neon layer so it looks alive without re-drawing the vector.
            android.graphics.drawable.Drawable emblemDrawable =
                    window.getDecorView().getBackground();
            if (emblemDrawable != null) {
                int alpha = Math.round(255f * Prefs.bgLogoOpacity() / 100f);
                emblemDrawable.mutate().setAlpha(alpha);
                if (neon) startNeonPulse(emblemDrawable, alpha);
            }
        }
    }

    /** Slow "breathing" glow; disabled together with the motion setting. */
    private void startNeonPulse(final android.graphics.drawable.Drawable drawable, int alpha) {
        if (alpha <= 0 || "off".equals(Prefs.animationSpeed())) return;
        final float high = alpha;
        final float low = Math.max(0f, alpha * 0.55f);
        neonPulse = android.animation.ValueAnimator.ofFloat(low, high);
        neonPulse.setDuration(2600L);
        neonPulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        neonPulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        neonPulse.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        neonPulse.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(android.animation.ValueAnimator animation) {
                Object value = animation.getAnimatedValue();
                if (value instanceof Float) drawable.setAlpha(Math.round((Float) value));
            }
        });
        neonPulse.start();
    }

    @Override
    protected void onDestroy() {
        if (neonPulse != null) {
            neonPulse.cancel();
            neonPulse = null;
        }
        super.onDestroy();
    }

    /** Screens that host the Material 3 navigation bar. */
    protected boolean bottomNav() {
        return false;
    }

    /** Active navigation destination for {@link #bottomNav()} screens. */
    protected int navSection() {
        return com.ramyelbanna.juzoor.ui.BottomNav.HOME;
    }

    /** Screens that paint the gold Juzoor emblem behind the content. */
    protected boolean showBackground() {
        return false;
    }

    /** Override to build a viewport-filling body instead of a scrolling page. */
    protected boolean scrollBody() {
        return true;
    }

    /**
     * Rebuilds this screen when the saved language or font scale no longer
     * matches the configuration the Activity was created with.
     *
     * <p>This is the fix for the 4.3.0 bug where returning from
     * {@code SettingsActivity} to {@code MainActivity} kept the old language:
     * an Activity that stays in the back stack is never re-attached, so
     * {@code attachBaseContext()} is not called again.  Comparing the stored
     * preference against the value captured in {@code onCreate()} and calling
     * {@code recreate()} forces a fresh {@code attachBaseContext()} with the
     * new locale.</p>
     *
     * @return true when a rebuild was triggered and the caller must stop.
     */
    protected boolean ensureLocale() {
        String saved = Prefs.lang();
        boolean langChanged = !saved.equals(appliedLang);
        boolean fontChanged = Math.abs(Prefs.fontScale() - appliedFontScale) > 0.001f;
        if (!langChanged && !fontChanged) return false;
        appliedLang = saved;
        appliedFontScale = Prefs.fontScale();
        localeRecreating = true;
        android.util.Log.d(App.LOCALE_TAG, getClass().getSimpleName()
                + " rebuilding for locale: " + com.ramyelbanna.juzoor.core.LocaleHelper.code());
        recreate();
        return true;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        // 5.0.0 - one global haptic hook so every button, chip and card feels
        // the same.  It is intentionally driven by the preference instead of
        // being sprinkled through hundreds of click listeners.
        if (event != null && event.getActionMasked() == MotionEvent.ACTION_DOWN
                && Prefs.haptics()) {
            getWindow().getDecorView().performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Rebuild the current screen when the user changed the language or the
        // font slider in Settings, so every visible label picks up the new
        // value immediately (and the Trial/Premium badge is re-localized).
        if (ensureLocale()) return;
        android.util.Log.d(App.LOCALE_TAG, getClass().getSimpleName()
                + " resumed with locale: " + com.ramyelbanna.juzoor.core.LocaleHelper.code());
    }

    protected LinearLayout topBar(String str, boolean z) {
        LinearLayout row = Ui.row(this);
        if (z) {
            TextView text = Ui.text(this, "‹", 30.0f, Ui.GOLD, true);
            text.setPadding(Ui.dp(this, 6.0f), 0, Ui.dp(this, 14.0f), 0);
            text.setOnClickListener(new View.OnClickListener() { // from class: com.ramyelbanna.juzoor.BaseActivity$$ExternalSyntheticLambda0
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    BaseActivity.this.lambda$topBar$0(view);
                }
            });
            row.addView(text);
        }
        row.addView(Ui.text(this, str, 18.0f, Ui.text(), true), Ui.lp(0, -2, 1.0f));
        row.setPadding(0, 0, 0, Ui.dp(this, 10.0f));
        this.body.addView(row, Ui.lp(-1, -2));
        return row;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$topBar$0(View view) {
        finish();
    }

    protected void open(Class<?> cls) {
        startActivity(new Intent(this, cls));
        // Material 3 fade-through between the programmatic screens.
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    protected void toast(String str) {
        Toast.makeText(this, str, Toast.LENGTH_SHORT).show();
    }
}
