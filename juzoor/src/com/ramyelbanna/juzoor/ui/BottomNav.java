package com.ramyelbanna.juzoor.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ramyelbanna.juzoor.DeviceScannerActivity;
import com.ramyelbanna.juzoor.LogcatActivity;
import com.ramyelbanna.juzoor.MainActivity;
import com.ramyelbanna.juzoor.PremiumToolsActivity;
import com.ramyelbanna.juzoor.R;
import com.ramyelbanna.juzoor.SettingsActivity;
import com.ramyelbanna.juzoor.core.LogManager;

/**
 * Juzoor 4.5.0 — Material 3 navigation bar.
 *
 * <p>Four destinations (Home, Tools, Logcat, Settings) rendered as an elevated
 * tonal surface with a pill indicator behind the active item.  The bar is built
 * programmatically like the rest of the UI so it mirrors automatically in RTL
 * and needs no XML layout.</p>
 */
public final class BottomNav {

    public static final int HOME = 0;
    public static final int TOOLS = 1;
    public static final int DEVICE = 2;
    public static final int LOG = 3;
    public static final int SETTINGS = 4;

    private BottomNav() {
    }

    public static View build(final Activity activity, int active) {
        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_INHERIT);
        bar.setBackground(barBackground(activity));
        int pad = Ui.dp(activity, 6f);
        bar.setPadding(pad, pad, pad, pad);
        bar.setElevation(Ui.dp(activity, 8f));

        bar.addView(item(activity, R.drawable.ic_nav_home, activity.getString(R.string.nav_home),
                active == HOME, new Runnable() {
                    @Override
                    public void run() {
                        go(activity, MainActivity.class);
                    }
                }), new LinearLayout.LayoutParams(0, -2, 1f));
        bar.addView(item(activity, R.drawable.ic_nav_tools, activity.getString(R.string.nav_tools),
                active == TOOLS, new Runnable() {
                    @Override
                    public void run() {
                        go(activity, PremiumToolsActivity.class);
                    }
                }), new LinearLayout.LayoutParams(0, -2, 1f));
        bar.addView(item(activity, R.drawable.ic_nav_device, activity.getString(R.string.nav_device),
                active == DEVICE, new Runnable() {
                    @Override
                    public void run() {
                        go(activity, DeviceScannerActivity.class);
                    }
                }), new LinearLayout.LayoutParams(0, -2, 1f));
        bar.addView(item(activity, R.drawable.ic_nav_log, activity.getString(R.string.nav_logcat),
                active == LOG, new Runnable() {
                    @Override
                    public void run() {
                        go(activity, LogcatActivity.class);
                    }
                }), new LinearLayout.LayoutParams(0, -2, 1f));
        bar.addView(item(activity, R.drawable.ic_nav_settings, activity.getString(R.string.nav_settings),
                active == SETTINGS, new Runnable() {
                    @Override
                    public void run() {
                        go(activity, SettingsActivity.class);
                    }
                }), new LinearLayout.LayoutParams(0, -2, 1f));
        return bar;
    }

    private static android.graphics.drawable.Drawable barBackground(Context context) {
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Theme.surface(2), Theme.surface(1)});
        float r = Ui.dp(context, Theme.R_XL);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        bg.setStroke(Math.max(1, Ui.dp(context, 0.8f)), Theme.outline());
        return bg;
    }

    private static View item(final Activity activity, int iconRes, String label,
                             boolean active, final Runnable action) {
        LinearLayout cell = new LinearLayout(activity);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(0, Ui.dp(activity, 7f), 0, Ui.dp(activity, 6f));
        cell.setClickable(true);
        cell.setFocusable(true);

        LinearLayout pill = new LinearLayout(activity);
        pill.setGravity(Gravity.CENTER);
        int ph = Ui.dp(activity, 30f);
        int pw = Ui.dp(activity, 58f);
        pill.setLayoutParams(new LinearLayout.LayoutParams(pw, ph));
        if (active) {
            pill.setBackground(Ui.round(Theme.accentState(), Ui.dp(activity, 15f)));
        }

        ImageView icon = new ImageView(activity);
        icon.setImageResource(iconRes);
        int is = Ui.dp(activity, 21f);
        icon.setLayoutParams(new LinearLayout.LayoutParams(is, is));
        icon.setColorFilter(active ? Ui.GOLD : Ui.muted());
        pill.addView(icon);
        cell.addView(pill);

        TextView text = new TextView(activity);
        text.setText(label);
        text.setTextSize(10.5f);
        text.setGravity(Gravity.CENTER);
        text.setTextColor(active ? Ui.GOLD : Ui.muted());
        if (active) text.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.topMargin = Ui.dp(activity, 3f);
        cell.addView(text, tlp);

        cell.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Theme.blend(Ui.surface(), Ui.GOLD, 0.10f)),
                null, null));
        cell.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Anim.press(view);
                view.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        action.run();
                    }
                }, 70L);
            }
        });
        return cell;
    }

    private static void go(Activity activity, Class<?> target) {
        if (activity.getClass() == target) return;
        LogManager.i(activity.getString(R.string.log_nav_open, target.getSimpleName()));
        Intent intent = new Intent(activity, target);
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        activity.startActivity(intent);
        activity.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }
}
