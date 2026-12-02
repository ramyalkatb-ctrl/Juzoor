package com.ramyelbanna.juzoor;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import com.ramyelbanna.juzoor.SettingsActivity;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.ui.Ui;

/* loaded from: /workspace/apk_extract/classes.dex */
public class SettingsActivity extends BaseActivity {

    interface Cb {
        void on(boolean z);
    }

    interface Scb {
        void on(String str);
    }

    interface IntCb {
        void on(int value);
    }

    @Override // com.ramyelbanna.juzoor.BaseActivity, android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        buildUi();
    }

    @Override
    protected boolean bottomNav() {
        return true;
    }

    @Override
    protected int navSection() {
        return com.ramyelbanna.juzoor.ui.BottomNav.SETTINGS;
    }

    private void buildUi() {
        this.body.removeAllViews();
        topBar(getString(R.string.settings_title), true);

        // --- License (Trial / Premium) ---
        header(getString(R.string.license_title));
        boolean premium = com.ramyelbanna.juzoor.core.LicenseManager.isPremium(this);
        LinearLayout licCard = Ui.card(this);
        LinearLayout licRow = Ui.row(this);
        licRow.addView(Ui.text(this, getString(R.string.license_status), 14.0f, Ui.text(), false),
                Ui.lp(0, -2, 1.0f));
        licRow.addView(Ui.chip(this,
                getString(premium ? R.string.license_badge_premium : R.string.license_badge_trial),
                premium ? Ui.SUCCESS : Ui.WARNING));
        licCard.addView(licRow);
        TextView licDesc = Ui.text(this,
                getString(premium ? R.string.license_premium_desc : R.string.license_trial_desc),
                12.0f, Ui.muted(), false);
        licDesc.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        licCard.addView(licDesc);
        this.body.addView(licCard, Ui.lp(-1, -2));
        TextView manage = Ui.button(this, getString(premium ? R.string.license_title : R.string.license_upgrade_title), true);
        LinearLayout.LayoutParams mlp = Ui.lp(-1, -2);
        mlp.topMargin = Ui.dp(this, 8.0f);
        manage.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                open(LicenseActivity.class);
            }
        });
        this.body.addView(manage, mlp);

        header(getString(R.string.settings_conversion));
        toggle(getString(R.string.confirm_opt_resources), Prefs.decodeResources(), new Cb() { // from class: com.ramyelbanna.juzoor.SettingsActivity$$ExternalSyntheticLambda0
            @Override // com.ramyelbanna.juzoor.SettingsActivity.Cb
            public final void on(boolean z) {
                SettingsActivity.lambda$buildUi$0(z);
            }
        });
        toggle(getString(R.string.confirm_opt_smali), Prefs.disassembleDex(), new Cb() { // from class: com.ramyelbanna.juzoor.SettingsActivity$$ExternalSyntheticLambda2
            @Override // com.ramyelbanna.juzoor.SettingsActivity.Cb
            public final void on(boolean z) {
                SettingsActivity.lambda$buildUi$1(z);
            }
        });
        toggle(getString(R.string.confirm_opt_project), Prefs.generateProject(), new Cb() { // from class: com.ramyelbanna.juzoor.SettingsActivity$$ExternalSyntheticLambda3
            @Override // com.ramyelbanna.juzoor.SettingsActivity.Cb
            public final void on(boolean z) {
                SettingsActivity.lambda$buildUi$2(z);
            }
        });
        toggle(getString(R.string.confirm_opt_assets), Prefs.copyAssets(), new Cb() { // from class: com.ramyelbanna.juzoor.SettingsActivity$$ExternalSyntheticLambda4
            @Override // com.ramyelbanna.juzoor.SettingsActivity.Cb
            public final void on(boolean z) {
                SettingsActivity.lambda$buildUi$3(z);
            }
        });
        header(getString(R.string.settings_decrypt));
        toggle(getString(R.string.confirm_opt_native), Prefs.decryptNative(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setDecryptNative(z);
                LogManager.i("Setting: decrypt native = " + z);
            }
        });
        toggle(getString(R.string.confirm_opt_strings), Prefs.decryptStrings(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setDecryptStrings(z);
                LogManager.i("Setting: decrypt strings = " + z);
            }
        });
        toggle(getString(R.string.confirm_opt_libs), Prefs.analyzeLibraries(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setAnalyzeLibraries(z);
                LogManager.i("Setting: analyze libraries = " + z);
            }
        });
        toggle(getString(R.string.confirm_opt_report), Prefs.writeReport(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setWriteReport(z);
                LogManager.i("Setting: write report = " + z);
            }
        });
        toggle(getString(R.string.confirm_opt_java), Prefs.javaTree(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setJavaTree(z);
                LogManager.i("Setting: java tree = " + z);
            }
        });
        header(getString(R.string.settings_security));
        info(getString(R.string.settings_security_guard), getString(R.string.settings_security_guard_d));
        toggle(getString(R.string.settings_scan), Prefs.securityScan(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setSecurityScan(z);
                LogManager.i("Setting: security analysis = " + z);
            }
        });
        info(getString(R.string.settings_scan), getString(R.string.settings_scan_d));
        // --- Juzoor 4.6.0: root is allowed by default and never blocks ---
        toggle(getString(R.string.settings_allow_root), Prefs.allowRoot(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setAllowRoot(z);
                Log.i("Settings", "Root diagnostics: " + z);
                LogManager.i(getString(R.string.log_allow_root, String.valueOf(z)));
                toast(getString(z ? R.string.settings_allow_root_on
                        : R.string.settings_allow_root_off));
            }
        });
        info(getString(R.string.settings_allow_root), getString(R.string.settings_allow_root_d));
        header(getString(R.string.source_title));
        info(getString(R.string.settings_source_engine), getString(R.string.settings_source_engine_d));
        // 5.0.0 - only a real, bundled engine is advertised. CFR and Procyon
        // are not bundled and cannot run on-device, so they are not offered.
        info(getString(R.string.settings_decompiler),
                getString(R.string.decompiler_jadx) + " 1.5.1");
        info(getString(R.string.settings_decompiler), getString(R.string.settings_decompiler_d));
        toggle(getString(R.string.settings_kotlin), Prefs.kotlinStubs(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setKotlinStubs(z);
                LogManager.i("Setting: kotlin stubs = " + z);
            }
        });
        info(getString(R.string.settings_kotlin), getString(R.string.settings_kotlin_d));
        header(getString(R.string.settings_cross));
        info(getString(R.string.settings_cross_windows), getString(R.string.settings_cross_windows_d));
        info(getString(R.string.settings_cross_linux), getString(R.string.settings_cross_linux_d));
        info(getString(R.string.settings_cross_macos), getString(R.string.settings_cross_macos_d));
        TextView cross = Ui.button(this, getString(R.string.settings_cross_open), false);
        LinearLayout.LayoutParams crossLp = Ui.lp(-1, -2);
        crossLp.topMargin = Ui.dp(this, 10.0f);
        cross.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                open(CrossPlatformActivity.class);
            }
        });
        this.body.addView(cross, crossLp);
        header(getString(R.string.settings_signing));
        toggle(getString(R.string.settings_v1), Prefs.signV1(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setSignV1(z);
                LogManager.i("Setting: signature v1 = " + z);
            }
        });
        toggle(getString(R.string.settings_v2), Prefs.signV2(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setSignV2(z);
                LogManager.i("Setting: signature v2 = " + z);
            }
        });
        toggle(getString(R.string.settings_v3), Prefs.signV3(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setSignV3(z);
                LogManager.i("Setting: signature v3 = " + z);
            }
        });
        toggle(getString(R.string.settings_default_key), Prefs.defaultKey(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setDefaultKey(z);
                LogManager.i("Setting: built-in signing key = " + z);
            }
        });
        info(getString(R.string.settings_default_key), getString(R.string.settings_default_key_d));
        header(getString(R.string.settings_theme));
        toggle(getString(R.string.settings_dark), Prefs.dark(), new Cb() { // from class: com.ramyelbanna.juzoor.SettingsActivity$$ExternalSyntheticLambda5
            @Override // com.ramyelbanna.juzoor.SettingsActivity.Cb
            public final void on(boolean z) {
                SettingsActivity.this.lambda$buildUi$4(z);
            }
        });
        fontScaleRow();
        editorFontSizeRow();

        // --- Juzoor 5.0.0/5.1.0: code viewer, haptics and editor controls ---
        final String[] themeIds = com.ramyelbanna.juzoor.engine.CodeTheme.IDS;
        String[] themeNames = new String[themeIds.length];
        for (int i = 0; i < themeIds.length; i++) themeNames[i] = getString(codeThemeRes(themeIds[i]));
        choice(getString(R.string.settings_code_theme), themeNames, themeIds, Prefs.codeTheme(),
                new Scb() {
                    @Override
                    public void on(String str) {
                        Prefs.setCodeTheme(str);
                        Log.i("Settings", "Theme changed to " + str);
                        LogManager.i(getString(R.string.log_code_theme, themeName(str)));
                        buildUi();
                    }
                });
        info(getString(R.string.settings_code_theme), getString(R.string.settings_code_theme_d));
        choice(getString(R.string.settings_editor_family),
                new String[]{getString(R.string.editor_family_mono),
                        getString(R.string.editor_family_sans),
                        getString(R.string.editor_family_serif)},
                new String[]{"monospace", "sans", "serif"}, Prefs.editorFontFamily(),
                new Scb() {
                    @Override
                    public void on(String str) {
                        Prefs.setEditorFontFamily(str);
                        Log.i("Settings", "Editor font family: " + str);
                        LogManager.i(getString(R.string.log_editor_family, str));
                        buildUi();
                    }
                });
        info(getString(R.string.settings_editor_family), getString(R.string.settings_editor_family_d));
        toggle(getString(R.string.settings_word_wrap), Prefs.editorWordWrap(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setEditorWordWrap(z);
                Log.i("Settings", "Editor word wrap: " + z);
                LogManager.i(getString(R.string.log_word_wrap, String.valueOf(z)));
            }
        });
        info(getString(R.string.settings_word_wrap), getString(R.string.settings_word_wrap_d));
        toggle(getString(R.string.settings_line_numbers), Prefs.editorLineNumbers(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setEditorLineNumbers(z);
                Log.i("Settings", "Editor line numbers: " + z);
                LogManager.i(getString(R.string.log_line_numbers, String.valueOf(z)));
            }
        });
        info(getString(R.string.settings_line_numbers), getString(R.string.settings_line_numbers_d));
        toggle(getString(R.string.settings_syntax), Prefs.editorSyntax(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setEditorSyntax(z);
                Log.i("Settings", "Syntax highlighting: " + z);
                LogManager.i(getString(R.string.log_syntax, String.valueOf(z)));
            }
        });
        info(getString(R.string.settings_syntax), getString(R.string.settings_syntax_d));
        toggle(getString(R.string.settings_haptics), Prefs.haptics(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setHaptics(z);
                Log.i("Settings", "Haptic feedback: " + z);
                LogManager.i(getString(R.string.log_haptics, String.valueOf(z)));
            }
        });
        info(getString(R.string.settings_haptics), getString(R.string.settings_haptics_d));

        // --- Juzoor 4.5.0: interface, motion and dynamic colour ---
        header(getString(R.string.settings_interface));
        toggle(getString(R.string.settings_bg_logo), Prefs.bgLogo(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setBgLogo(z);
                LogManager.i("Setting: emblem background = " + z);
                recreate();
            }
        });
        info(getString(R.string.settings_bg_logo), getString(R.string.settings_bg_logo_d));
        toggle(getString(R.string.settings_neon_glow), Prefs.neonGlow(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setNeonGlow(z);
                Log.i("Settings", "Neon glow background: " + z);
                LogManager.i(getString(R.string.log_neon_glow, String.valueOf(z)));
                toast(getString(z ? R.string.settings_neon_glow_on
                        : R.string.settings_neon_glow_off));
                recreate();
            }
        });
        info(getString(R.string.settings_neon_glow), getString(R.string.settings_neon_glow_d));
        toggle(getString(R.string.settings_cinematic), Prefs.cinematicHero(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setCinematicHero(z);
                Log.i("Settings", "Cinematic hero: " + z);
                LogManager.i(getString(R.string.log_settings_cinematic, String.valueOf(z)));
                recreate();
            }
        });
        info(getString(R.string.settings_cinematic), getString(R.string.settings_cinematic_d));
        bgOpacityRow();
        toggle(getString(R.string.settings_dynamic_color), Prefs.dynamicColor(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setDynamicColor(z);
                com.ramyelbanna.juzoor.ui.Theme.invalidate();
                LogManager.i("Setting: dynamic colour = " + z);
                recreate();
            }
        });
        info(getString(R.string.settings_dynamic_color), getString(R.string.settings_dynamic_color_d));
        choice(getString(R.string.settings_animation_speed),
                new String[]{getString(R.string.animation_off),
                        getString(R.string.animation_normal),
                        getString(R.string.animation_fast)},
                new String[]{"off", "normal", "fast"}, Prefs.animationSpeed(),
                new Scb() {
                    @Override
                    public void on(String str) {
                        Prefs.setAnimationSpeed(str);
                        Log.i("Settings", "Animation speed: " + str);
                        LogManager.i(getString(R.string.log_animation_speed, str));
                        buildUi();
                    }
                });
        info(getString(R.string.settings_animation_speed), getString(R.string.settings_animation_speed_d));
        choice(getString(R.string.settings_card_style),
                new String[]{getString(R.string.card_rounded), getString(R.string.card_square)},
                new String[]{"rounded", "square"}, Prefs.cardStyle(),
                new Scb() {
                    @Override
                    public void on(String str) {
                        Prefs.setCardStyle(str);
                        Log.i("Settings", "Card style: " + str);
                        LogManager.i(getString(R.string.log_card_style, str));
                        recreate();
                    }
                });
        info(getString(R.string.settings_card_style), getString(R.string.settings_card_style_d));

        // --- Juzoor 4.5.0: deep reversing preferences ---
        header(getString(R.string.settings_reversing));
        toggle(getString(R.string.settings_deep_disasm), Prefs.deepDisasm(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setDeepDisasm(z);
                LogManager.i("Setting: deep disassembly = " + z);
            }
        });
        info(getString(R.string.settings_deep_disasm), getString(R.string.settings_deep_disasm_d));
        toggle(getString(R.string.settings_pseudo_debug), Prefs.pseudoDebugger(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setPseudoDebugger(z);
                LogManager.i("Setting: pseudo-debugger = " + z);
            }
        });
        info(getString(R.string.settings_pseudo_debug), getString(R.string.settings_pseudo_debug_d));
        choice(getString(R.string.settings_transpiler_lang),
                new String[]{getString(R.string.pro_lang_java), getString(R.string.pro_lang_kotlin),
                        getString(R.string.pro_lang_cpp), getString(R.string.pro_lang_csharp),
                        getString(R.string.pro_lang_python)},
                com.ramyelbanna.juzoor.engine.SmaliTranspiler.LANGS,
                Prefs.transpilerLang(),
                new Scb() {
                    @Override
                    public void on(String str) {
                        Prefs.setTranspilerLang(str);
                        LogManager.i("Transpiler target language = " + str);
                        buildUi();
                    }
                });
        info(getString(R.string.settings_transpiler_lang), getString(R.string.settings_transpiler_lang_d));

        // --- Juzoor 4.5.0: unrestricted string extraction ---
        header(getString(R.string.settings_strings));
        info(getString(R.string.settings_last_strings), String.valueOf(Prefs.lastStringCount()));
        toggle(getString(R.string.settings_deep_scan), Prefs.deepScan(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setDeepScan(z);
                Log.i("Settings", "Deep forensic scan: " + z);
                LogManager.i(getString(R.string.log_deep_scan, String.valueOf(z)));
            }
        });
        info(getString(R.string.settings_deep_scan), getString(R.string.settings_deep_scan_d));
        info(getString(R.string.settings_last_transpile),
                Prefs.lastTranspile().isEmpty() ? "-" : Prefs.lastTranspile());
        info(getString(R.string.settings_strings), getString(R.string.settings_strings_unlimited));

        // --- Juzoor 5.4.1: offline modding safety gate ---
        header(getString(R.string.settings_modding));
        info(getString(R.string.settings_modding), getString(R.string.settings_modding_desc));
        TextView modding = Ui.button(this, getString(R.string.settings_modding_open), false);
        LinearLayout.LayoutParams moddingLp = Ui.lp(-1, -2);
        moddingLp.topMargin = Ui.dp(this, 8.0f);
        modding.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Log.i("Settings", "Open modding suite");
                LogManager.i(getString(R.string.log_modding_open));
                open(ModdingActivity.class);
            }
        });
        this.body.addView(modding, moddingLp);

        toggle(getString(R.string.settings_auto_backup), Prefs.patchAutoBackup(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setPatchAutoBackup(z);
                Log.i("Settings", "Patch auto-backup: " + z);
                LogManager.i(getString(R.string.log_auto_backup, String.valueOf(z)));
                toast(getString(z ? R.string.settings_auto_backup_on
                        : R.string.settings_auto_backup_off));
            }
        });
        info(getString(R.string.settings_auto_backup), getString(R.string.settings_auto_backup_d));
        toggle(getString(R.string.settings_currency_getters), Prefs.patchCurrencyGetters(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setPatchCurrencyGetters(z);
                Log.i("Settings", "Currency getter patching: " + z);
                LogManager.i(getString(R.string.log_currency_getters, String.valueOf(z)));
            }
        });
        info(getString(R.string.settings_currency_getters),
                getString(R.string.settings_currency_getters_d));
        info(getString(R.string.settings_unlock_amount),
                getString(R.string.settings_unlock_amount_d,
                        String.valueOf(Prefs.unlockAmount())));
        toggle(getString(R.string.settings_device_system), Prefs.deviceSystemApps(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setDeviceSystemApps(z);
                Log.i("Settings", "Device scanner system apps: " + z);
                LogManager.i(getString(R.string.log_device_system, String.valueOf(z)));
            }
        });
        info(getString(R.string.settings_device_system), getString(R.string.settings_device_system_d));

        // --- Juzoor 5.9.0: side-by-side install architecture ---
        header(getString(R.string.settings_parallel));
        info(getString(R.string.settings_parallel), getString(R.string.settings_parallel_desc));
        toggle(getString(R.string.settings_parallel_auto), Prefs.parallelAutoPrompt(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setParallelAutoPrompt(z);
                Log.i("Settings", "Side-by-side prompt: " + z);
                LogManager.i(getString(R.string.log_settings_parallel_auto,
                        String.valueOf(z)));
            }
        });
        info(getString(R.string.settings_parallel_auto),
                getString(R.string.settings_parallel_auto_d));
        toggle(getString(R.string.settings_parallel_root), Prefs.rootInstall(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setRootInstall(z);
                Log.i("Settings", "Silent root install: " + z);
                LogManager.i(getString(R.string.log_settings_parallel_root,
                        String.valueOf(z)));
            }
        });
        info(getString(R.string.settings_parallel_root),
                getString(R.string.settings_parallel_root_d));
        toggle(getString(R.string.settings_parallel_merge), Prefs.mergeSplits(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setMergeSplits(z);
                Log.i("Settings", "Merge compatible splits: " + z);
                LogManager.i(getString(R.string.log_settings_parallel_merge,
                        String.valueOf(z)));
            }
        });
        info(getString(R.string.settings_parallel_merge),
                getString(R.string.settings_parallel_merge_d));
        TextView openParallel = Ui.button(this, getString(R.string.parallel_title), false);
        LinearLayout.LayoutParams opLp = Ui.lp(-1, -2);
        opLp.topMargin = Ui.dp(this, 8.0f);
        openParallel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Log.i("Settings", "Open side-by-side install");
                open(ParallelInstallActivity.class);
            }
        });
        this.body.addView(openParallel, opLp);
        TextView restore = Ui.button(this, getString(R.string.modding_restore), false);
        LinearLayout.LayoutParams restoreLp = Ui.lp(-1, -2);
        restoreLp.topMargin = Ui.dp(this, 8.0f);
        restore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Log.i("Settings", "Open restore screen");
                LogManager.i(getString(R.string.log_safety_open));
                open(SafetyActivity.class);
            }
        });
        this.body.addView(restore, restoreLp);
        TextView resetModding = Ui.button(this, getString(R.string.settings_modding_warning_reset), false);
        LinearLayout.LayoutParams resetModdingLp = Ui.lp(-1, -2);
        resetModdingLp.topMargin = Ui.dp(this, 8.0f);
        resetModding.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Prefs.resetModdingWarning();
                Log.i("Settings", "Modding warning reset");
                LogManager.i(getString(R.string.log_modding_warning_reset));
                toast(getString(R.string.settings_modding_warning_reset_done));
            }
        });
        this.body.addView(resetModding, resetModdingLp);

        header(getString(R.string.settings_language));
        choice(getString(R.string.settings_language), new String[]{getString(R.string.language_arabic), getString(R.string.language_english)}, new String[]{"ar", "en"}, Prefs.lang(), new Scb() { // from class: com.ramyelbanna.juzoor.SettingsActivity$$ExternalSyntheticLambda6
            @Override // com.ramyelbanna.juzoor.SettingsActivity.Scb
            public final void on(String str) {
                SettingsActivity.this.lambda$buildUi$5(str);
            }
        });
        header(getString(R.string.settings_server));
        info(getString(R.string.settings_server), getString(R.string.settings_server_value));
        info(getString(R.string.settings_privacy), getString(R.string.settings_privacy_value));
        header(getString(R.string.settings_export));
        info(getString(R.string.settings_save_path), Prefs.saveTreeUri().isEmpty()
                ? Prefs.savePath() : android.net.Uri.decode(Prefs.saveTreeUri()));
        TextView button = Ui.button(this, getString(R.string.settings_change_path), false);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 10.0f);
        button.setOnClickListener(new View.OnClickListener() { // from class: com.ramyelbanna.juzoor.SettingsActivity$$ExternalSyntheticLambda7
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                SettingsActivity.this.lambda$buildUi$6(view);
            }
        });
        this.body.addView(button, lp);
        header(getString(R.string.settings_engine));
        threadCountRow();
        choice(getString(R.string.settings_memory_limit),
                new String[]{getString(R.string.memory_low), getString(R.string.memory_medium),
                        getString(R.string.memory_high)},
                new String[]{"low", "medium", "high"}, Prefs.memoryLimit(),
                new Scb() {
                    @Override
                    public void on(String str) {
                        Prefs.setMemoryLimit(str);
                        Log.i("Settings", "Memory limit: " + str);
                        LogManager.i(getString(R.string.log_memory_limit, str));
                    }
                });
        info(getString(R.string.settings_memory_limit), getString(R.string.settings_memory_limit_d));
        header(getString(R.string.settings_cache));
        toggle(getString(R.string.settings_auto_clear), Prefs.autoClearCache(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setAutoClearCache(z);
                Log.i("Settings", "Auto-clear cache: " + z);
                LogManager.i(getString(R.string.log_auto_clear, String.valueOf(z)));
            }
        });
        info(getString(R.string.settings_auto_clear), getString(R.string.settings_auto_clear_d));
        TextView clearCache = Ui.button(this, getString(R.string.settings_clear_cache), false);
        LinearLayout.LayoutParams cclp = Ui.lp(-1, -2);
        cclp.topMargin = Ui.dp(this, 8.0f);
        clearCache.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(final View view) {
                view.setEnabled(false);
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final com.ramyelbanna.juzoor.core.CacheCleaner.Result result =
                                App.clearTemporaryCache(SettingsActivity.this, "settings");
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (isFinishing()) return;
                                view.setEnabled(true);
                                toast(getString(result.skipped
                                        ? R.string.settings_cache_kept
                                        : R.string.settings_cache_cleared, result.line()));
                                buildUi();
                            }
                        });
                    }
                }, "juzoor-cache").start();
            }
        });
        this.body.addView(clearCache, cclp);
        header(getString(R.string.settings_logs));
        toggle(getString(R.string.settings_live_logging), Prefs.liveLogging(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setLiveLogging(z);
                LogManager.i("Live Logcat mirror = " + z);
            }
        });
        info(getString(R.string.settings_live_logging), getString(R.string.settings_live_logging_d));
        toggle(getString(R.string.settings_log_autoscroll), Prefs.logAutoScroll(), new Cb() {
            @Override
            public void on(boolean z) {
                Prefs.setLogAutoScroll(z);
                Log.i("Settings", "Log auto-scroll: " + z);
                LogManager.i(getString(R.string.log_autoscroll, String.valueOf(z)));
            }
        });
        info(getString(R.string.settings_log_autoscroll), getString(R.string.settings_log_autoscroll_d));
        toggle(getString(R.string.settings_autolog), Prefs.autoLog(), new Cb() { // from class: com.ramyelbanna.juzoor.SettingsActivity$$ExternalSyntheticLambda8
            @Override // com.ramyelbanna.juzoor.SettingsActivity.Cb
            public final void on(boolean z) {
                SettingsActivity.lambda$buildUi$7(z);
            }
        });
        info(getString(R.string.log_path), LogManager.getLogDir() == null ? "-" : LogManager.getLogDir().getAbsolutePath());
        choice(getString(R.string.settings_log_format),
                new String[]{"TXT", "CSV", "JSON"},
                com.ramyelbanna.juzoor.core.LogExport.FORMATS, Prefs.logExportFormat(),
                new Scb() {
                    @Override
                    public void on(String str) {
                        Prefs.setLogExportFormat(str);
                        Log.i("Settings", "Log export format: " + str);
                        LogManager.i(getString(R.string.log_export_format, str));
                        buildUi();
                    }
                });
        info(getString(R.string.settings_log_format), getString(R.string.settings_log_format_d));
        info(getString(R.string.settings_log_capacity), getString(LogManager.trialCapped()
                ? R.string.license_capacity_trial : R.string.license_capacity_premium));
        choice(getString(R.string.settings_max_log_lines),
                new String[]{getString(R.string.log_lines_1000), getString(R.string.log_lines_5000),
                        getString(R.string.log_lines_unlimited)},
                new String[]{"1000", "5000", "0"}, String.valueOf(Prefs.maxLogLines()),
                new Scb() {
                    @Override
                    public void on(String str) {
                        Prefs.setMaxLogLines(Integer.parseInt(str));
                        Log.i("Settings", "Max log lines: " + str);
                        LogManager.i(getString(R.string.log_max_lines, str));
                        buildUi();
                    }
                });
        info(getString(R.string.settings_max_log_lines), getString(R.string.settings_max_log_lines_d));
        choice(getString(R.string.settings_log_level),
                new String[]{getString(R.string.log_all), LogManager.INFO, LogManager.WARN, LogManager.ERROR},
                new String[]{"0", "1", "2", "3"},
                String.valueOf(Prefs.logLevel()),
                new Scb() {
                    @Override
                    public void on(String str) {
                        Prefs.setLogLevel(Integer.parseInt(str));
                        LogManager.i("Log level = " + str);
                        buildUi();
                    }
                });
        TextView clearLogs = Ui.button(this, getString(R.string.settings_clear_logs), false);
        LinearLayout.LayoutParams cllp = Ui.lp(-1, -2);
        cllp.topMargin = Ui.dp(this, 8.0f);
        clearLogs.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                LogManager.clear();
                LogManager.i(getString(R.string.log_logs_cleared));
                toast(getString(R.string.settings_logs_cleared));
                buildUi();
            }
        });
        this.body.addView(clearLogs, cllp);

        header(getString(R.string.settings_notifications));
        toggle(getString(R.string.settings_notifications), Prefs.notifications(), new Cb() { // from class: com.ramyelbanna.juzoor.SettingsActivity$$ExternalSyntheticLambda9
            @Override // com.ramyelbanna.juzoor.SettingsActivity.Cb
            public final void on(boolean z) {
                SettingsActivity.lambda$buildUi$8(z);
            }
        });
        header(getString(R.string.settings_support));
        info(getString(R.string.telegram_channel_title), getString(R.string.telegram_handle) + " \u00b7 " + LicenseActivity.TELEGRAM_URL);
        TextView tg = Ui.button(this, getString(R.string.telegram_open), false);
        LinearLayout.LayoutParams tglp = Ui.lp(-1, -2);
        tglp.topMargin = Ui.dp(this, 8.0f);
        tg.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                openExternal(LicenseActivity.TELEGRAM_URL, getString(R.string.telegram_logged));
            }
        });
        this.body.addView(tg, tglp);
        info(getString(R.string.whatsapp_title), "+" + LicenseActivity.WHATSAPP_NUMBER);
        TextView wa = Ui.button(this, getString(R.string.whatsapp_open), false);
        LinearLayout.LayoutParams walp = Ui.lp(-1, -2);
        walp.topMargin = Ui.dp(this, 8.0f);
        wa.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                openExternal(LicenseActivity.WHATSAPP_URL, getString(R.string.whatsapp_logged));
            }
        });
        this.body.addView(wa, walp);

        header(getString(R.string.settings_about_section));
        info(getString(R.string.settings_version), Prefs.VERSION + " (" + Prefs.conversions() + " " + getString(R.string.result_conversions) + ")");
        TextView button2 = Ui.button(this, getString(R.string.settings_reset), false);
        LinearLayout.LayoutParams lp2 = Ui.lp(-1, -2);
        lp2.topMargin = Ui.dp(this, 10.0f);
        button2.setOnClickListener(new View.OnClickListener() { // from class: com.ramyelbanna.juzoor.SettingsActivity$$ExternalSyntheticLambda10
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                SettingsActivity.this.lambda$buildUi$9(view);
            }
        });
        this.body.addView(button2, lp2);
        TextView button3 = Ui.button(this, getString(R.string.menu_about), true);
        LinearLayout.LayoutParams lp3 = Ui.lp(-1, -2);
        lp3.topMargin = Ui.dp(this, 10.0f);
        button3.setOnClickListener(new View.OnClickListener() { // from class: com.ramyelbanna.juzoor.SettingsActivity$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                SettingsActivity.this.lambda$buildUi$10(view);
            }
        });
        this.body.addView(button3, lp3);
    }

    static /* synthetic */ void lambda$buildUi$0(boolean z) {
        Prefs.setDecodeResources(z);
        LogManager.i("Setting: decode resources = " + z);
    }

    static /* synthetic */ void lambda$buildUi$1(boolean z) {
        Prefs.setDisassembleDex(z);
        LogManager.i("Setting: disassemble dex = " + z);
    }

    static /* synthetic */ void lambda$buildUi$2(boolean z) {
        Prefs.setGenerateProject(z);
        LogManager.i("Setting: generate project = " + z);
    }

    static /* synthetic */ void lambda$buildUi$3(boolean z) {
        Prefs.setCopyAssets(z);
        LogManager.i("Setting: copy assets = " + z);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$buildUi$4(boolean z) {
        Prefs.setDark(z);
        LogManager.i(getString(R.string.log_theme_changed,
                getString(z ? R.string.theme_dark : R.string.theme_light)));
        recreate();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$buildUi$5(String str) {
        // App.setLanguage() persists the tag, calls
        // AppCompatDelegate.setApplicationLocales() and logs
        // Log.d("Localization", "Language changed to: EN|AR").
        ((App) getApplication()).setLanguage(str);
        toast(getString(R.string.settings_language_applied));
        recreate();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$buildUi$6(View view) {
        pickFolder();
    }

    static /* synthetic */ void lambda$buildUi$7(boolean z) {
        Prefs.setAutoLog(z);
        LogManager.setAutoSave(z);
        LogManager.i("Auto-save logs = " + z);
    }

    static /* synthetic */ void lambda$buildUi$8(boolean z) {
        Prefs.setNotifications(z);
        LogManager.i("Notifications = " + z);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$buildUi$9(View view) {
        Prefs.reset();
        LogManager.setAutoSave(true);
        ((App) getApplication()).applyLocale();
        LogManager.i(getString(R.string.log_settings_reset));
        recreate();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$buildUi$10(View view) {
        open(AboutActivity.class);
    }

    private static int codeThemeRes(String id) {
        if (com.ramyelbanna.juzoor.engine.CodeTheme.MONOKAI.equals(id)) return R.string.code_theme_monokai;
        if (com.ramyelbanna.juzoor.engine.CodeTheme.SOLARIZED.equals(id)) return R.string.code_theme_solarized;
        if (com.ramyelbanna.juzoor.engine.CodeTheme.MIDNIGHT.equals(id)) return R.string.code_theme_midnight;
        return R.string.code_theme_dracula;
    }

    private String themeName(String id) {
        return getString(codeThemeRes(id));
    }

    /** Editor base size: 10 sp – 24 sp, independent of the UI scale. */
    private void editorFontSizeRow() {
        intSlider(getString(R.string.settings_editor_font_size),
                getString(R.string.settings_editor_font_size_d),
                10, 24, Prefs.editorFontSize(), " sp", new IntCb() {
                    @Override
                    public void on(int value) {
                        Prefs.setEditorFontSize(value);
                        Log.i("Settings", "Editor font size: " + value + " sp");
                        LogManager.i(getString(R.string.log_editor_font_size, value));
                    }
                });
    }

    /** Decompiler worker threads: 1 – 8. */
    private void threadCountRow() {
        intSlider(getString(R.string.settings_threads),
                getString(R.string.settings_threads_d),
                1, 8, Prefs.threadCount(), "", new IntCb() {
                    @Override
                    public void on(int value) {
                        Prefs.setThreadCount(value);
                        Log.i("Settings", "Engine threads: " + value);
                        LogManager.i(getString(R.string.log_threads, value));
                    }
                });
    }

    /** Emblem opacity: 0 % – 100 %. */
    private void bgOpacityRow() {
        intSlider(getString(R.string.settings_bg_opacity),
                getString(R.string.settings_bg_opacity_d),
                0, 100, Prefs.bgLogoOpacity(), "%", new IntCb() {
                    @Override
                    public void on(int value) {
                        Prefs.setBgLogoOpacity(value);
                        Log.i("Settings", "Background logo opacity: " + value + "%");
                        LogManager.i(getString(R.string.log_bg_opacity, value));
                        // Let the SeekBar finish its touch sequence before the
                        // screen is rebuilt with the new window alpha.
                        body.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                if (!isFinishing()) recreate();
                            }
                        }, 120L);
                    }
                });
    }

    /** Shared slider card used by font size, thread count and opacity. */
    private void intSlider(String label, String description, final int min, int max,
                           int value, final String suffix, final IntCb cb) {
        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.round(Ui.surface(), Ui.dp(this, 12.0f)));
        int dp = Ui.dp(this, 13.0f);
        card.setPadding(dp, dp, dp, dp);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, label, 14.0f, Ui.text(), false),
                Ui.lp(0, -2, 1.0f));
        final TextView current = Ui.text(this, value + suffix, 13.0f, Ui.GOLD, true);
        row.addView(current);
        card.addView(row);
        final SeekBar bar = new SeekBar(this);
        bar.setMax(Math.max(1, max - min));
        bar.setProgress(Math.max(0, value - min));
        bar.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                current.setText((min + progress) + suffix);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                cb.on(min + seekBar.getProgress());
            }
        });
        card.addView(bar, Ui.lp(-1, -2));
        card.addView(Ui.text(this, description, 11.0f, Ui.muted(), false));
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 8.0f);
        this.body.addView(card, lp);
    }

    /** 100% – 150% slider, applied to every screen as soon as it is released. */
    private void fontScaleRow() {
        LinearLayout card = Ui.column(this);
        card.setBackground(Ui.round(Ui.surface(), Ui.dp(this, 12.0f)));
        int dp = Ui.dp(this, 13.0f);
        card.setPadding(dp, dp, dp, dp);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, getString(R.string.settings_font_scale), 14.0f, Ui.text(), false),
                Ui.lp(0, -2, 1.0f));
        final TextView value = Ui.text(this, percent(Prefs.fontScale()), 13.0f, Ui.GOLD, true);
        row.addView(value);
        card.addView(row);
        final SeekBar bar = new SeekBar(this);
        bar.setMax(10);
        bar.setProgress(scaleToStep(Prefs.fontScale()));
        bar.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int step, boolean fromUser) {
                value.setText(percent(stepToScale(step)));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                float scale = stepToScale(seekBar.getProgress());
                Prefs.setFontScale(scale);
                ((App) getApplication()).applyFontScale();
                LogManager.i("Font scale = " + percent(scale));
                // Recreate once, not on every pixel of the drag.
                recreate();
            }
        });
        card.addView(bar, Ui.lp(-1, -2));
        card.addView(Ui.text(this, getString(R.string.settings_font_scale_d), 11.0f, Ui.muted(), false));
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 8.0f);
        this.body.addView(card, lp);
    }

    private static int scaleToStep(float scale) {
        int step = Math.round((scale - 1.0f) * 20.0f);
        return Math.max(0, Math.min(10, step));
    }

    private static float stepToScale(int step) {
        return 1.0f + Math.max(0, Math.min(10, step)) * 0.05f;
    }

    private static String percent(float scale) {
        return Math.round(scale * 100.0f) + "%";
    }

    private void pickFolder() {
        try {
            startActivityForResult(new Intent("android.intent.action.OPEN_DOCUMENT_TREE"), 33);
        } catch (Exception unused) {
            toast(getString(R.string.err_save));
        }
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i, int i2, Intent intent) {
        super.onActivityResult(i, i2, intent);
        if (i != 33 || i2 != -1 || intent == null || intent.getData() == null) {
            return;
        }
        android.net.Uri treeUri = intent.getData();
        String tree = treeUri.toString();
        Prefs.setSaveTreeUri(tree);
        try {
            getContentResolver().takePersistableUriPermission(treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Throwable t) {
            LogManager.w("Could not persist save tree permission: " + t);
        }
        LogManager.i("Save tree set to " + tree);
        buildUi();
    }

    private void header(String str) {
        TextView text = Ui.text(this, str, 12.0f, Ui.GOLD, true);
        text.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 22.0f);
        lp.bottomMargin = Ui.dp(this, 8.0f);
        this.body.addView(text, lp);
    }

    private void toggle(String str, boolean z, final Cb cb) {
        LinearLayout row = Ui.row(this);
        row.setBackground(Ui.round(Ui.surface(), Ui.dp(this, 12.0f)));
        int dp = Ui.dp(this, 13.0f);
        row.setPadding(dp, dp, dp, dp);
        row.addView(Ui.text(this, str, 14.0f, Ui.text(), false), Ui.lp(0, -2, 1.0f));
        final boolean[] zArr = {z};
        String str2 = z ? getString(R.string.settings_on) : getString(R.string.settings_off);
        int i = Ui.SUCCESS;
        final TextView text = Ui.text(this, str2, 12.0f, z ? Ui.SUCCESS : Ui.muted(), true);
        text.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 6.0f), Ui.dp(this, 12.0f), Ui.dp(this, 6.0f));
        int surface2 = Ui.surface2();
        if (!z) {
            i = 872415231;
        }
        text.setBackground(Ui.stroke(surface2, i, Ui.dp(this, 20.0f), Ui.dp(this, 1.0f)));
        row.addView(text);
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() { // from class: com.ramyelbanna.juzoor.SettingsActivity$$ExternalSyntheticLambda11
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                SettingsActivity.this.lambda$toggle$11(zArr, text, cb, view);
            }
        });
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 8.0f);
        this.body.addView(row, lp);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$toggle$11(boolean[] zArr, TextView textView, Cb cb, View view) {
        boolean z = !zArr[0];
        zArr[0] = z;
        textView.setText(z ? getString(R.string.settings_on) : getString(R.string.settings_off));
        boolean z2 = zArr[0];
        int i = Ui.SUCCESS;
        textView.setTextColor(z2 ? Ui.SUCCESS : Ui.muted());
        int surface2 = Ui.surface2();
        if (!zArr[0]) {
            i = 872415231;
        }
        textView.setBackground(Ui.stroke(surface2, i, Ui.dp(this, 20.0f), Ui.dp(this, 1.0f)));
        cb.on(zArr[0]);
    }

    private void choice(String str, String[] strArr, String[] strArr2, String str2, final Scb scb) {
        LinearLayout row = Ui.row(this);
        row.setBackground(Ui.round(Ui.surface(), Ui.dp(this, 12.0f)));
        int dp = Ui.dp(this, 13.0f);
        row.setPadding(dp, dp, dp, dp);
        row.addView(Ui.text(this, str, 14.0f, Ui.text(), false));
        LinearLayout chips = Ui.row(this);
        for (int i = 0; i < strArr.length; i++) {
            final String str3 = strArr2[i];
            TextView chip = Ui.chip(this, strArr[i], str3.equals(str2) ? Ui.GOLD : Ui.muted());
            chip.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 6.0f), Ui.dp(this, 12.0f), Ui.dp(this, 6.0f));
            LinearLayout.LayoutParams lp = Ui.lp(-2, -2);
            lp.setMarginStart(Ui.dp(this, 6.0f));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    scb.on(str3);
                }
            });
            chips.addView(chip, lp);
        }
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chips);
        row.addView(hs, Ui.lp(0, -2, 1.0f));
        LinearLayout.LayoutParams lp2 = Ui.lp(-1, -2);
        lp2.topMargin = Ui.dp(this, 8.0f);
        this.body.addView(row, lp2);
    }

    private void info(String str, String str2) {
        LinearLayout column = Ui.column(this);
        column.setBackground(Ui.round(Ui.surface(), Ui.dp(this, 12.0f)));
        int dp = Ui.dp(this, 13.0f);
        column.setPadding(dp, dp, dp, dp);
        column.addView(Ui.text(this, str, 13.0f, Ui.text(), false));
        column.addView(Ui.text(this, str2, 11.0f, Ui.muted(), false));
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 8.0f);
        this.body.addView(column, lp);
    }

    private void openExternal(String url, String logMessage) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            LogManager.i(logMessage);
        } catch (Throwable t) {
            LogManager.w("Could not open " + url + ": " + t);
            toast(getString(R.string.license_failed));
        }
    }
}
