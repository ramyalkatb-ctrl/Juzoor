package com.ramyelbanna.juzoor;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;

import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.ui.Anim;
import com.ramyelbanna.juzoor.ui.BottomNav;
import com.ramyelbanna.juzoor.ui.Ui;

/**
 * Juzoor 5.4.1 - entry point for the six offline modding engines.
 *
 * <p>The first visit shows the mandatory offline warning. Accepting it is
 * stored in preferences so the dialog appears once, and the Settings screen
 * can reset it. Every card is gated twice: here and again when the engine
 * actually runs.</p>
 */
public class ModdingActivity extends BaseActivity {

    private static final String TAG = "Modding";
    private boolean warningShown;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        buildUi();
        if (!warningShown && !Prefs.moddingWarningAck()) showWarning();
    }

    @Override
    protected boolean bottomNav() {
        return true;
    }

    @Override
    protected int navSection() {
        return BottomNav.TOOLS;
    }

    @Override
    protected boolean showBackground() {
        return true;
    }

    private void buildUi() {
        this.body.removeAllViews();
        topBar(getString(R.string.modding_title), true);

        LinearLayout head = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, getString(R.string.modding_desc), 13.0f,
                Ui.muted(), false), Ui.lp(0, -2, 1.0f));
        row.addView(Ui.chip(this, getString(R.string.license_badge_premium), Ui.NEON));
        head.addView(row);
        LinearLayout.LayoutParams hlp = Ui.lp(-1, -2);
        hlp.topMargin = Ui.dp(this, 6.0f);
        this.body.addView(head, hlp);

        LinearLayout warning = Ui.card(this);
        warning.addView(Ui.text(this, getString(R.string.modding_warning_title),
                14.0f, Ui.WARNING, true));
        warning.addView(Ui.text(this, getString(R.string.modding_warning_body),
                12.0f, Ui.muted(), false), Ui.lp(-1, -2));
        LinearLayout.LayoutParams wlp = Ui.lp(-1, -2);
        wlp.topMargin = Ui.dp(this, 10.0f);
        this.body.addView(warning, wlp);

        LinearLayout section = Ui.card(this);
        section.addView(Ui.text(this, getString(R.string.modding_section_title),
                16.0f, Ui.NEON, true));
        section.addView(Ui.text(this, getString(R.string.modding_section_desc),
                12.0f, Ui.muted(), false));
        LinearLayout.LayoutParams slp = Ui.lp(-1, -2);
        slp.topMargin = Ui.dp(this, 18.0f);
        this.body.addView(section, slp);

        tool(R.string.mod_iap_title, R.string.mod_iap_desc, "iap");
        tool(R.string.mod_bool_title, R.string.mod_bool_desc, "bool");
        tool(R.string.mod_ads_title, R.string.mod_ads_desc, "ads");
        currencyTool();
        tool(R.string.mod_spoof_title, R.string.mod_spoof_desc, "spoof");
        tool(R.string.mod_templates_title, R.string.mod_templates_desc, "template");
    }

    /** A locked card that opens a {@link ModdingToolActivity} engine. */
    private void tool(int titleRes, int descRes, final String id) {
        final String name = getString(titleRes);
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 8.0f);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, name, 15.0f, Ui.text(), true), Ui.lp(0, -2, 1.0f));
        row.addView(Ui.chip(this, getString(R.string.mod_tool_gated), Ui.NEON));
        card.addView(row);
        card.addView(Ui.text(this, getString(descRes), 12.0f, Ui.muted(), false));
        card.setClickable(true);
        Ui.ripple(card, 0);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                LicenseGate.require(ModdingActivity.this, name, new Runnable() {
                    @Override
                    public void run() {
                        Log.i(TAG, "Opening modding engine " + id);
                        LogManager.i(getString(R.string.log_modding_tool_start, name, id));
                        Intent intent = new Intent(ModdingActivity.this, ModdingToolActivity.class);
                        intent.putExtra(ModdingToolActivity.EXTRA_TOOL, id);
                        startActivity(intent);
                    }
                });
            }
        });
        this.body.addView(card, lp);
        Anim.enter(card, 1);
    }

    /** The currency engine has its own scan/edit screen. */
    private void currencyTool() {
        final String name = getString(R.string.mod_currency_title);
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 8.0f);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, name, 15.0f, Ui.text(), true), Ui.lp(0, -2, 1.0f));
        row.addView(Ui.chip(this, getString(R.string.mod_tool_gated), Ui.NEON));
        card.addView(row);
        card.addView(Ui.text(this, getString(R.string.mod_currency_desc),
                12.0f, Ui.muted(), false));
        card.setClickable(true);
        Ui.ripple(card, 0);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                LicenseGate.require(ModdingActivity.this, name, new Runnable() {
                    @Override
                    public void run() {
                        Log.i(TAG, "Opening currency injector");
                        LogManager.i(getString(R.string.log_modding_tool_start,
                                name, "currency"));
                        startActivity(new Intent(ModdingActivity.this, CurrencyInjectorActivity.class));
                    }
                });
            }
        });
        this.body.addView(card, lp);
        Anim.enter(card, 2);
    }

    private void showWarning() {
        warningShown = true;
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.modding_warning_title);
        builder.setMessage(R.string.modding_warning_body);
        builder.setCancelable(false);
        builder.setPositiveButton(R.string.modding_warning_accept,
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        Prefs.setModdingWarningAck(true);
                        Log.i("Modding", "Offline modding warning accepted");
                        LogManager.s(getString(R.string.modding_warning_logged));
                        LogManager.i(getString(R.string.log_modding_warning));
                    }
                });
        builder.setNegativeButton(R.string.modding_warning_decline,
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        Log.i("Modding", "Offline modding warning declined");
                        LogManager.w(getString(R.string.modding_warning_declined));
                        new Handler().post(new Runnable() {
                            @Override
                            public void run() {
                                finish();
                            }
                        });
                    }
                });
        builder.show();
    }
}
