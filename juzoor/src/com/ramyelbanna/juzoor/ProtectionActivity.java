package com.ramyelbanna.juzoor;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.ui.Ui;

/**
 * Juzoor 4.3.0 - self unpack protection screen.
 *
 * Shown when the application detects that it is being used to unpack
 * Juzoor itself.  The screen is intentionally independent from
 * {@link BaseActivity} so it can never recurse into the guard logic.
 */
public class ProtectionActivity extends Activity {

    private static final long AUTO_CLOSE_MS = 3500L;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable closer = new Runnable() {
        @Override
        public void run() {
            close();
        }
    };

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(com.ramyelbanna.juzoor.core.LocaleHelper.wrap(base));
    }

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);

        LogManager.e(getString(R.string.protection_log));

        Window window = getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        window.setBackgroundDrawableResource(android.R.color.black);
        window.setStatusBarColor(0xFF000000);
        window.setNavigationBarColor(0xFF000000);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF000000);
        scroll.setFillViewport(true);

        LinearLayout root = Ui.column(this);
        int pad = Ui.dp(this, 24.0f);
        root.setPadding(pad, Ui.dp(this, 48.0f), pad, pad);
        scroll.addView(root);
        setContentView(scroll);

        TextView icon = Ui.text(this, "\u26a0\ufe0f", 64.0f, 0xFFFF3B30, true);
        icon.setGravity(Gravity.CENTER);
        root.addView(icon, Ui.lp(-1, -2));

        TextView title = Ui.text(this, getString(R.string.protection_title), 26.0f, 0xFFFF3B30, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, Ui.dp(this, 14.0f), 0, Ui.dp(this, 16.0f));
        root.addView(title);

        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.stroke(0xFF141414, 0xFF3A1414, Ui.dp(this, 18.0f), Ui.dp(this, 1.0f)));
        card.setPadding(Ui.dp(this, 18.0f), Ui.dp(this, 18.0f), Ui.dp(this, 18.0f), Ui.dp(this, 18.0f));
        root.addView(card, Ui.lp(-1, -2));

        TextView message = Ui.text(this, getString(R.string.protection_message), 15.0f, 0xFFE6E6E6, false);
        message.setLineSpacing(Ui.dp(this, 4.0f), 1.0f);
        card.addView(message);

        TextView exit = Ui.button(this, getString(R.string.protection_exit), false);
        exit.setTextColor(0xFFFF3B30);
        exit.setBackground(Ui.stroke(0xFF1A0000, 0xFFFF3B30, Ui.dp(this, 16.0f), Ui.dp(this, 1.0f)));
        exit.setOnClickListener(v -> close());
        LinearLayout.LayoutParams exitLp = Ui.lp(-1, Ui.dp(this, 52.0f));
        exitLp.topMargin = Ui.dp(this, 26.0f);
        root.addView(exit, exitLp);

        handler.postDelayed(closer, AUTO_CLOSE_MS);
    }

    private void close() {
        try {
            handler.removeCallbacks(closer);
        } catch (Throwable ignored) {
        }
        try {
            finishAffinity();
        } catch (Throwable ignored) {
        }
        try {
            android.os.Process.killProcess(android.os.Process.myPid());
        } catch (Throwable ignored) {
        }
        try {
            System.exit(0);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onBackPressed() {
        close();
    }

    @Override
    protected void onDestroy() {
        try {
            handler.removeCallbacks(closer);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }
}
