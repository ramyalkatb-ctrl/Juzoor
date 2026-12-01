package com.ramyelbanna.juzoor;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ramyelbanna.juzoor.core.LicenseManager;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.ui.Ui;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * License / upgrade screen: current tier, serial activation, marketing copy and
 * the official WhatsApp + Telegram channels.
 */
public class LicenseActivity extends BaseActivity {

    public static final String TELEGRAM_URL = "https://t.me/juzooor";
    public static final String WHATSAPP_NUMBER = "201030669852";
    public static final String WHATSAPP_URL = "https://wa.me/" + WHATSAPP_NUMBER;

    private EditText serialField;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        buildUi();
    }

    private void buildUi() {
        this.body.removeAllViews();
        topBar(getString(R.string.license_title), true);

        boolean premium = LicenseManager.isPremium(this);

        // --- Status card ---
        LinearLayout status = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, getString(R.string.license_status), 14.0f, Ui.text(), false), Ui.lp(0, -2, 1.0f));
        row.addView(Ui.chip(this, premium ? getString(R.string.license_badge_premium) : getString(R.string.license_badge_trial),
                premium ? Ui.SUCCESS : Ui.WARNING));
        status.addView(row);
        TextView desc = Ui.text(this, getString(premium ? R.string.license_premium_desc : R.string.license_trial_desc),
                13.0f, Ui.muted(), false);
        desc.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        status.addView(desc);
        if (premium) {
            String serial = Prefs.licenseSerial();
            String masked = serial.length() > 9
                    ? serial.substring(0, 9) + "****" + serial.substring(serial.length() - 2) : serial;
            status.addView(Ui.text(this, getString(R.string.license_serial_masked) + ": " + masked,
                    12.0f, Ui.GOLD, true));
            long since = Prefs.licenseSince();
            if (since > 0) {
                String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(since));
                status.addView(Ui.text(this, getString(R.string.license_since) + ": " + date,
                        11.0f, Ui.muted(), false));
            }
        }
        LinearLayout.LayoutParams slp = Ui.lp(-1, -2);
        slp.topMargin = Ui.dp(this, 6.0f);
        this.body.addView(status, slp);

        if (!premium) {
            // --- Activation card ---
            LinearLayout activate = Ui.card(this);
            LinearLayout.LayoutParams alp = Ui.lp(-1, -2);
            alp.topMargin = Ui.dp(this, 12.0f);
            activate.addView(Ui.text(this, getString(R.string.license_serial_label), 13.0f, Ui.GOLD, true));

            serialField = new EditText(this);
            serialField.setHint(getString(R.string.license_serial_hint));
            serialField.setHintTextColor(Ui.muted());
            serialField.setTextColor(Ui.text());
            serialField.setTextSize(15.0f);
            serialField.setSingleLine(true);
            serialField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
            serialField.setPadding(0, Ui.dp(this, 10.0f), 0, Ui.dp(this, 10.0f));
            activate.addView(serialField, Ui.lp(-1, -2));

            TextView activateBtn = Ui.button(this, getString(R.string.license_activate), true);
            LinearLayout.LayoutParams blp = Ui.lp(-1, -2);
            blp.topMargin = Ui.dp(this, 10.0f);
            activateBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    attemptActivation();
                }
            });
            activate.addView(activateBtn, blp);
            this.body.addView(activate, alp);

            // --- Marketing ---
            LinearLayout marketing = Ui.card(this);
            LinearLayout.LayoutParams mlp = Ui.lp(-1, -2);
            mlp.topMargin = Ui.dp(this, 12.0f);
            marketing.addView(Ui.text(this, getString(R.string.license_upgrade_title), 16.0f, Ui.GOLD, true));
            TextView up = Ui.text(this, getString(R.string.license_upgrade_desc), 13.0f, Ui.muted(), false);
            up.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
            marketing.addView(up);
            TextView promo = Ui.text(this, getString(R.string.license_marketing), 13.0f, Ui.text(), false);
            promo.setPadding(0, Ui.dp(this, 10.0f), 0, 0);
            marketing.addView(promo);
            this.body.addView(marketing, mlp);
        } else {
            TextView deactivate = Ui.button(this, getString(R.string.license_deactivate), false);
            LinearLayout.LayoutParams dlp = Ui.lp(-1, -2);
            dlp.topMargin = Ui.dp(this, 14.0f);
            deactivate.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    LicenseManager.deactivate();
                    toast(getString(R.string.license_trial));
                    buildUi();
                }
            });
            this.body.addView(deactivate, dlp);
        }

        // --- Support channels ---
        TextView whatsapp = Ui.button(this, getString(R.string.license_whatsapp), false);
        LinearLayout.LayoutParams wlp = Ui.lp(-1, -2);
        wlp.topMargin = Ui.dp(this, 18.0f);
        whatsapp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                openUrl(WHATSAPP_URL, getString(R.string.whatsapp_logged));
            }
        });
        this.body.addView(whatsapp, wlp);

        TextView telegram = Ui.button(this, getString(R.string.license_telegram), false);
        LinearLayout.LayoutParams tlp = Ui.lp(-1, -2);
        tlp.topMargin = Ui.dp(this, 8.0f);
        telegram.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                openUrl(TELEGRAM_URL, getString(R.string.telegram_logged));
            }
        });
        this.body.addView(telegram, tlp);
    }

    private void attemptActivation() {
        String code = serialField == null ? "" : serialField.getText().toString();
        LicenseManager.Result result = LicenseManager.activate(this, code);
        switch (result) {
            case OK:
                toast(getString(R.string.license_success));
                buildUi();
                break;
            case EMPTY:
                toast(getString(R.string.license_failed_empty));
                break;
            case INVALID:
                toast(getString(R.string.license_failed_invalid));
                break;
            case ALREADY_PREMIUM:
                toast(getString(R.string.license_already));
                buildUi();
                break;
            case DEVICE_MISMATCH:
                toast(getString(R.string.license_device_mismatch));
                break;
            default:
                toast(getString(R.string.license_failed));
                break;
        }
    }

    private void openUrl(String url, String logMessage) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            LogManager.i(logMessage);
        } catch (ActivityNotFoundException e) {
            LogManager.w(getString(R.string.log_whatsapp_failed) + " (" + url + ")");
            toast(getString(R.string.license_failed));
        }
    }
}
