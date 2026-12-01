package com.ramyelbanna.juzoor;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.engine.ConversionEngine;
import com.ramyelbanna.juzoor.engine.SplitBundle;
import com.ramyelbanna.juzoor.ui.Ui;

import java.io.File;

/**
 * 5.0.0 pre-unpacking sheet.
 *
 * <p>Selecting an APK opens this bottom sheet with the file details and the
 * conversion switches.  The sheet is a Material {@link BottomSheetDialog}, so
 * it slides up over the home dashboard, scrolls independently and can be
 * dismissed without losing the file.  Starting the conversion opens the
 * full-screen live canvas.</p>
 */
public class ConfirmActivity extends BaseActivity {
    private LinearLayout optsHolder;
    private String path;
    private BottomSheetDialog sheet;
    private boolean starting;

    interface OnToggle {
        void on(boolean z);
    }

    @Override // com.ramyelbanna.juzoor.BaseActivity, android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        this.path = getIntent().getStringExtra(ConversionService.EXTRA_PATH);
        if (this.path == null) {
            toast(getString(R.string.err_no_file));
            finish();
            return;
        }
        final File file = new File(this.path);
        if (com.ramyelbanna.juzoor.core.SelfGuard.isSelf(file)) {
            LogManager.e(getString(R.string.protection_log));
            startActivity(new Intent(this, (Class<?>) ProtectionActivity.class));
            finish();
            return;
        }
        showSheet(file);
    }

    private void showSheet(File file) {
        this.sheet = new BottomSheetDialog(this);
        LinearLayout panel = Ui.column(this);
        panel.setBackground(sheetBackground());
        int pad = Ui.dp(this, 20.0f);
        panel.setPadding(pad, Ui.dp(this, 10.0f), pad, Ui.dp(this, 24.0f));

        View grabber = new View(this);
        grabber.setBackground(Ui.round(0x66D4AF37, Ui.dp(this, 3.0f)));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                Ui.dp(this, 42.0f), Ui.dp(this, 4.0f));
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        glp.bottomMargin = Ui.dp(this, 14.0f);
        panel.addView(grabber, glp);

        LinearLayout titleRow = Ui.row(this);
        titleRow.addView(Ui.text(this, getString(R.string.confirm_select_title),
                20.0f, Ui.text(), true), Ui.lp(0, -2, 1.0f));
        titleRow.addView(Ui.chip(this, getString(R.string.confirm_ready), Ui.SUCCESS));
        panel.addView(titleRow);

        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams clp = Ui.lp(-1, -2);
        clp.topMargin = Ui.dp(this, 14.0f);
        card.addView(Ui.text(this, getString(R.string.confirm_file), 11.0f, Ui.GOLD, true));
        card.addView(Ui.text(this, file.getName(), 20.0f, Ui.text(), true));
        card.addView(Ui.text(this, ConversionEngine.human(file.length()) + "  ·  "
                + file.getParent(), 12.0f, Ui.muted(), false));
        String badge = SplitBundle.badge(file.getName());
        if (!"APK".equals(badge)) {
            int countApks = SplitBundle.countApks(file);
            LinearLayout row = Ui.row(this);
            row.setPadding(0, Ui.dp(this, 10.0f), 0, 0);
            row.addView(Ui.chip(this, badge, Ui.GOLD));
            row.addView(Ui.spacer(this, 8));
            if (countApks > 1) {
                row.addView(Ui.chip(this, getString(R.string.confirm_splits,
                        new Object[]{Integer.valueOf(countApks)}), Ui.GOLD_LIGHT));
            } else {
                row.addView(Ui.chip(this, getString(R.string.confirm_bundle), Ui.GOLD_LIGHT));
            }
            card.addView(row);
            TextView text = Ui.text(this, getString(R.string.confirm_bundle_note),
                    11.5f, Ui.muted(), false);
            text.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
            card.addView(text);
        }
        panel.addView(card, clp);

        TextView warning = Ui.text(this, getString(R.string.confirm_warning), 12.0f,
                Ui.WARNING, false);
        warning.setPadding(0, Ui.dp(this, 12.0f), 0, 0);
        panel.addView(warning);

        final boolean aab = file.getName().toLowerCase(java.util.Locale.US).endsWith(".aab");
        if (aab) {
            TextView note = Ui.text(this, getString(R.string.err_aab), 12.0f, Ui.ERROR, false);
            note.setPadding(0, Ui.dp(this, 10.0f), 0, 0);
            panel.addView(note);
        }

        TextView options = Ui.text(this, getString(R.string.confirm_options),
                12.0f, Ui.GOLD, true);
        options.setPadding(0, Ui.dp(this, 18.0f), 0, Ui.dp(this, 6.0f));
        panel.addView(options);
        this.optsHolder = Ui.column(this);
        panel.addView(this.optsHolder);
        renderOptions();

        TextView start = Ui.button(this, getString(R.string.confirm_start), true);
        LinearLayout.LayoutParams slp = Ui.lp(-1, -2);
        slp.topMargin = Ui.dp(this, 20.0f);
        start.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startConversion(file);
            }
        });
        if (aab) {
            start.setEnabled(false);
            start.setAlpha(0.5f);
        }
        panel.addView(start, slp);

        TextView cancel = Ui.button(this, getString(R.string.common_cancel), false);
        LinearLayout.LayoutParams clp2 = Ui.lp(-1, -2);
        clp2.topMargin = Ui.dp(this, 8.0f);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                sheet.dismiss();
            }
        });
        panel.addView(cancel, clp2);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.addView(panel);
        sheet.setContentView(scroll);
        sheet.setDismissWithAnimation(true);
        sheet.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface dialog) {
                if (!starting) finish();
            }
        });
        sheet.show();
        BottomSheetBehavior<?> behavior = sheet.getBehavior();
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        behavior.setSkipCollapsed(true);
    }

    private GradientDrawable sheetBackground() {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Ui.surface());
        float r = Ui.dp(this, 26.0f);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        bg.setStroke(Math.max(1, Ui.dp(this, 0.8f)), 0x55D4AF37);
        return bg;
    }

    private void startConversion(File file) {
        starting = true;
        LogManager.i(getString(R.string.log_confirm_accepted, file.getName()));
        Intent intent = new Intent(this, (Class<?>) LiveCanvasActivity.class);
        intent.putExtra(ConversionService.EXTRA_PATH, this.path);
        startActivity(intent);
        if (sheet != null) sheet.dismiss();
        finish();
    }

    private void renderOptions() {
        this.optsHolder.removeAllViews();
        addToggle(getString(R.string.confirm_opt_resources), getString(R.string.confirm_opt_resources_d), Prefs.decodeResources(), new OnToggle() {
            @Override
            public void on(boolean z) {
                Prefs.setDecodeResources(z);
            }
        });
        addToggle(getString(R.string.confirm_opt_smali), getString(R.string.confirm_opt_smali_d), Prefs.disassembleDex(), new OnToggle() {
            @Override
            public void on(boolean z) {
                Prefs.setDisassembleDex(z);
            }
        });
        addToggle(getString(R.string.confirm_opt_project), getString(R.string.confirm_opt_project_d), Prefs.generateProject(), new OnToggle() {
            @Override
            public void on(boolean z) {
                Prefs.setGenerateProject(z);
            }
        }, true);
        addToggle(getString(R.string.confirm_opt_assets), getString(R.string.confirm_opt_assets_d), Prefs.copyAssets(), new OnToggle() {
            @Override
            public void on(boolean z) {
                Prefs.setCopyAssets(z);
            }
        });
        addToggle(getString(R.string.confirm_opt_native), getString(R.string.confirm_opt_native_d), Prefs.decryptNative(), new OnToggle() {
            @Override
            public void on(boolean z) {
                Prefs.setDecryptNative(z);
            }
        });
        addToggle(getString(R.string.confirm_opt_strings), getString(R.string.confirm_opt_strings_d), Prefs.decryptStrings(), new OnToggle() {
            @Override
            public void on(boolean z) {
                Prefs.setDecryptStrings(z);
            }
        });
        addToggle(getString(R.string.confirm_opt_libs), getString(R.string.confirm_opt_libs_d), Prefs.analyzeLibraries(), new OnToggle() {
            @Override
            public void on(boolean z) {
                Prefs.setAnalyzeLibraries(z);
            }
        }, true);
        addToggle(getString(R.string.confirm_opt_report), getString(R.string.confirm_opt_report_d), Prefs.writeReport(), new OnToggle() {
            @Override
            public void on(boolean z) {
                Prefs.setWriteReport(z);
            }
        });
        addToggle(getString(R.string.confirm_opt_source), getString(R.string.confirm_opt_source_d), Prefs.javaTree(), new OnToggle() {
            @Override
            public void on(boolean z) {
                Prefs.setJavaTree(z);
            }
        }, true);
        addToggle(getString(R.string.confirm_opt_kotlin), getString(R.string.confirm_opt_kotlin_d), Prefs.kotlinStubs(), new OnToggle() {
            @Override
            public void on(boolean z) {
                Prefs.setKotlinStubs(z);
            }
        }, true);
        addToggle(getString(R.string.confirm_opt_security), getString(R.string.confirm_opt_security_d), Prefs.securityScan(), new OnToggle() {
            @Override
            public void on(boolean z) {
                Prefs.setSecurityScan(z);
            }
        });
    }

    private void addToggle(String str, String str2, boolean z, OnToggle onToggle) {
        addToggle(str, str2, z, onToggle, false);
    }

    private void addToggle(final String str, String str2, boolean z, final OnToggle onToggle, final boolean premiumOnly) {
        LinearLayout row = Ui.row(this);
        row.setBackground(Ui.round(Ui.surface2(), Ui.dp(this, 14.0f)));
        int dp = Ui.dp(this, 13.0f);
        row.setPadding(dp, dp, dp, dp);
        LinearLayout column = Ui.column(this);
        column.addView(Ui.text(this, str, 14.0f, Ui.text(), false));
        column.addView(Ui.text(this, str2, 11.0f, Ui.muted(), false));
        row.addView(column, Ui.lp(0, -2, 1.0f));
        final boolean[] zArr = {z};
        String str3 = z ? getString(R.string.settings_on) : getString(R.string.settings_off);
        final TextView text = Ui.text(this, str3, 12.0f, z ? Ui.SUCCESS : Ui.muted(), true);
        text.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 6.0f),
                Ui.dp(this, 12.0f), Ui.dp(this, 6.0f));
        text.setBackground(Ui.stroke(Ui.surface(), z ? Ui.SUCCESS : 0x33FFFFFF,
                Ui.dp(this, 20.0f), Ui.dp(this, 1.0f)));
        row.addView(text);
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (premiumOnly && !LicenseGate.isPremium(ConfirmActivity.this)) {
                    LicenseGate.require(ConfirmActivity.this, str, new Runnable() {
                        @Override
                        public void run() {
                            applyToggle(zArr, text, onToggle);
                        }
                    });
                    return;
                }
                applyToggle(zArr, text, onToggle);
            }
        });
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 8.0f);
        this.optsHolder.addView(row, lp);
    }

    private void applyToggle(boolean[] zArr, TextView textView, OnToggle onToggle) {
        boolean z = !zArr[0];
        zArr[0] = z;
        textView.setText(z ? getString(R.string.settings_on) : getString(R.string.settings_off));
        textView.setTextColor(z ? Ui.SUCCESS : Ui.muted());
        textView.setBackground(Ui.stroke(Ui.surface(), z ? Ui.SUCCESS : 0x33FFFFFF,
                Ui.dp(this, 20.0f), Ui.dp(this, 1.0f)));
        onToggle.on(z);
    }
}
