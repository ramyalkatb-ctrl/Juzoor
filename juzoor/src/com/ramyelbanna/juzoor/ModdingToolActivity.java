package com.ramyelbanna.juzoor;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.engine.ModdingToolkit;
import com.ramyelbanna.juzoor.engine.PatchSafety;
import com.ramyelbanna.juzoor.ui.Anim;
import com.ramyelbanna.juzoor.ui.Ui;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Juzoor 5.7.0 - host for one offline modding engine.
 *
 * <p>Every run is preceded by a read-only preview of the exact methods and
 * Smali instructions that will change, then by an automatic backup and a DEX
 * dry run. The screen can export the recipe as a {@code .jpatch} file or open
 * the restore screen; no license check is performed because modding is free.</p>
 */
public class ModdingToolActivity extends BaseActivity {

    public static final String EXTRA_TOOL = "mod_tool";
    public static final String EXTRA_ARG = "mod_arg";
    public static final String EXTRA_TEMPLATE = "mod_template";
    public static final String EXTRA_NEED_TARGET = "mod_need_target";
    private static final int REQ_PICK = 5401;

    private String toolId = "bool";
    private String templateId = "god";
    private File input;
    private TextView pathLabel;
    private TextView output;
    private TextView methodHint;
    private EditText classField;
    private EditText amountField;
    private String lastPreview = "";
    private String lastReport = "";
    private File lastOutput;
    private TextView installButton;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        Intent intent = getIntent();
        if (intent != null) {
            String id = intent.getStringExtra(EXTRA_TOOL);
            if (id != null) toolId = id;
            String arg = intent.getStringExtra(EXTRA_ARG);
            String template = intent.getStringExtra(EXTRA_TEMPLATE);
            if (template != null && !template.isEmpty()) templateId = template;
            String path = intent.getStringExtra(ConversionService.EXTRA_PATH);
            if (path != null) input = new File(path);
            argFromIntent = arg;
            needTarget = intent.getBooleanExtra(EXTRA_NEED_TARGET, false);
        }
        if (input == null && !needTarget) input = new File(getPackageCodePath());
        buildUi();
        if (!Prefs.moddingWarningAck()) {
            showSafetyWarning();
        } else if (needTarget && input == null) {
            pickTarget();
        }
    }

    /** The Device tab can reach a patch engine without opening ModdingActivity. */
    private void showSafetyWarning() {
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
                        if (needTarget && input == null) pickTarget();
                    }
                });
        builder.setNegativeButton(R.string.modding_warning_decline,
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        LogManager.w(getString(R.string.modding_warning_declined));
                        finish();
                    }
                });
        builder.show();
    }

    private void pickTarget() {
        Intent intent = new Intent(ModdingToolActivity.this, FileBrowserActivity.class);
        intent.putExtra("pick", true);
        intent.putExtra("filter", "apk");
        startActivityForResult(intent, REQ_PICK);
    }

    private String argFromIntent;
    private boolean needTarget;

    private void buildUi() {
        this.body.removeAllViews();
        topBar(getString(titleRes()), true);

        LinearLayout head = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, getString(descRes()), 13.0f, Ui.muted(), false),
                Ui.lp(0, -2, 1.0f));
        row.addView(Ui.chip(this, getString(R.string.license_badge_free), Ui.NEON));
        head.addView(row);
        this.body.addView(head, Ui.lp(-1, -2));

        LinearLayout warning = Ui.card(this);
        warning.addView(Ui.text(this, getString(R.string.modding_warning_title),
                13.0f, Ui.WARNING, true));
        warning.addView(Ui.text(this, getString(R.string.modding_warning_body),
                11.0f, Ui.muted(), false));
        LinearLayout.LayoutParams wlp = Ui.lp(-1, -2);
        wlp.topMargin = Ui.dp(this, 10.0f);
        this.body.addView(warning, wlp);

        LinearLayout safety = Ui.card(this);
        LinearLayout.LayoutParams slp = Ui.lp(-1, -2);
        slp.topMargin = Ui.dp(this, 10.0f);
        safety.addView(Ui.text(this, getString(R.string.modding_safety_title),
                14.0f, Ui.NEON, true));
        safety.addView(Ui.text(this, getString(Prefs.patchAutoBackup()
                        ? R.string.modding_safety_on : R.string.modding_safety_off),
                11.0f, Ui.muted(), false));
        TextView restore = Ui.button(this, getString(R.string.modding_restore), false);
        LinearLayout.LayoutParams rlp = Ui.lp(-1, -2);
        rlp.topMargin = Ui.dp(this, 8.0f);
        restore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                startActivity(new Intent(ModdingToolActivity.this, SafetyActivity.class));
            }
        });
        safety.addView(restore, rlp);
        this.body.addView(safety, slp);

        LinearLayout fileCard = Ui.card(this);
        LinearLayout.LayoutParams flp = Ui.lp(-1, -2);
        flp.topMargin = Ui.dp(this, 10.0f);
        fileCard.addView(Ui.text(this, getString(R.string.modding_tool_input),
                11.0f, Ui.NEON, true));
        pathLabel = Ui.text(this, input == null
                ? getString(R.string.modding_tool_no_file)
                : input.getAbsolutePath(), 11.0f, Ui.muted(), false);
        LinearLayout.LayoutParams plp = Ui.lp(-1, -2);
        plp.topMargin = Ui.dp(this, 4.0f);
        fileCard.addView(pathLabel, plp);
        TextView choose = Ui.button(this, getString(R.string.tool_choose_file), false);
        LinearLayout.LayoutParams clp = Ui.lp(-1, -2);
        clp.topMargin = Ui.dp(this, 10.0f);
        choose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                pickTarget();
            }
        });
        fileCard.addView(choose, clp);
        this.body.addView(fileCard, flp);

        if ("template".equals(toolId)) templateForm();
        if ("unlock".equals(toolId)) unlockForm();

        LinearLayout actions = Ui.row(this);
        LinearLayout.LayoutParams alp = Ui.lp(-1, -2);
        alp.topMargin = Ui.dp(this, 14.0f);
        TextView preview = Ui.button(this, getString(R.string.modding_tool_preview), false);
        preview.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                previewThenRun(false);
            }
        });
        actions.addView(preview, Ui.lp(0, -2, 1.0f));
        TextView run = Ui.button(this, getString(R.string.modding_tool_run), true);
        LinearLayout.LayoutParams runLp = Ui.lp(0, -2, 1.0f);
        runLp.setMarginStart(Ui.dp(this, 8.0f));
        run.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                previewThenRun(true);
            }
        });
        actions.addView(run, runLp);
        this.body.addView(actions, alp);

        TextView export = Ui.button(this, getString(R.string.modding_export), false);
        LinearLayout.LayoutParams elp = Ui.lp(-1, -2);
        elp.topMargin = Ui.dp(this, 8.0f);
        export.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                exportPatch();
            }
        });
        this.body.addView(export, elp);

        installButton = Ui.button(this, getString(R.string.parallel_mod_install), false);
        LinearLayout.LayoutParams ilp = Ui.lp(-1, -2);
        ilp.topMargin = Ui.dp(this, 8.0f);
        installButton.setVisibility(lastOutput == null ? View.GONE : View.VISIBLE);
        installButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (lastOutput == null || !lastOutput.isFile()) {
                    toast(getString(R.string.modding_tool_no_file));
                    return;
                }
                openParallel(lastOutput);
            }
        });
        this.body.addView(installButton, ilp);

        output = Ui.text(this, getString(R.string.modding_tool_idle), 10.5f,
                Ui.muted(), false);
        output.setTextIsSelectable(true);
        LinearLayout outCard = Ui.card(this);
        LinearLayout.LayoutParams olp = Ui.lp(-1, -2);
        olp.topMargin = Ui.dp(this, 12.0f);
        outCard.addView(output);
        this.body.addView(outCard, olp);
        Anim.enter(outCard, 1);
    }

    /** Template picker and target-class field. */
    private void templateForm() {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 10.0f);
        card.addView(Ui.text(this, getString(R.string.mod_template_label),
                11.0f, Ui.NEON, true));
        LinearLayout chips = Ui.row(this);
        chips.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        final String[] ids = ModdingToolkit.TEMPLATES;
        for (final String id : ids) {
            TextView chip = Ui.chip(this, getString(templateRes(id)),
                    id.equals(templateId) ? Ui.NEON : Ui.muted());
            chip.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 6.0f),
                    Ui.dp(this, 12.0f), Ui.dp(this, 6.0f));
            LinearLayout.LayoutParams clp = Ui.lp(-2, -2);
            clp.setMarginEnd(Ui.dp(this, 6.0f));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    argFromIntent = classField == null ? argFromIntent
                            : classField.getText().toString();
                    templateId = id;
                    Log.i("Modding", "Template selected: " + id);
                    LogManager.i(getString(R.string.log_modding_template,
                            getString(templateRes(id))));
                    lastPreview = "";
                    buildUi();
                }
            });
            chips.addView(chip, clp);
        }
        android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(chips);
        card.addView(scroll, Ui.lp(-1, -2));

        card.addView(Ui.text(this, getString(R.string.mod_template_class),
                11.0f, Ui.NEON, true));
        classField = new EditText(this);
        classField.setHint(getString(R.string.mod_template_class_hint));
        classField.setHintTextColor(Ui.muted());
        classField.setTextColor(Ui.text());
        classField.setTextSize(12.0f);
        classField.setSingleLine(true);
        classField.setInputType(InputType.TYPE_CLASS_TEXT);
        if (argFromIntent != null) classField.setText(argFromIntent);
        card.addView(classField, Ui.lp(-1, -2));
        methodHint = Ui.text(this, getString(R.string.mod_template_method_hint,
                methodName(templateId)), 11.0f, Ui.muted(), false);
        card.addView(methodHint);
        card.addView(Ui.text(this, getString(R.string.mod_template_class_note),
                11.0f, Ui.muted(), false));
        this.body.addView(card, lp);
    }

    /** 5.8.0 - the maximum returned by patched coin/gem/gold getters. */
    private void unlockForm() {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 10.0f);
        card.addView(Ui.text(this, getString(R.string.mod_unlock_amount),
                11.0f, Ui.NEON, true));
        amountField = new EditText(this);
        amountField.setHint(getString(R.string.mod_unlock_amount_hint));
        amountField.setHintTextColor(Ui.muted());
        amountField.setTextColor(Ui.text());
        amountField.setTextSize(12.0f);
        amountField.setSingleLine(true);
        amountField.setInputType(InputType.TYPE_CLASS_NUMBER);
        long amount = Prefs.unlockAmount();
        if (argFromIntent != null) {
            try {
                amount = Long.parseLong(argFromIntent.trim());
            } catch (NumberFormatException ignored) {
                // Fall back to the saved amount.
            }
        }
        amountField.setText(String.valueOf(amount));
        card.addView(amountField, Ui.lp(-1, -2));
        card.addView(Ui.text(this, getString(R.string.mod_unlock_amount_note),
                11.0f, Ui.muted(), false));
        this.body.addView(card, lp);
    }

    /** Persists the amount and returns it as the engine argument. */
    private String unlockArg() {
        long amount = Prefs.unlockAmount();
        if (amountField != null) {
            try {
                amount = Long.parseLong(amountField.getText().toString().trim());
            } catch (NumberFormatException ignored) {
                Log.w("Modding", "Invalid unlimited amount");
                toast(getString(R.string.mod_unlock_amount_invalid));
                LogManager.w(getString(R.string.mod_unlock_amount_invalid));
                return null;
            }
            if (amount < 1L) {
                Log.w("Modding", "Unlimited amount below 1: " + amount);
                toast(getString(R.string.mod_unlock_amount_invalid));
                LogManager.w(getString(R.string.mod_unlock_amount_invalid));
                return null;
            }
            if (amount > Integer.MAX_VALUE) amount = Integer.MAX_VALUE;
            amountField.setText(String.valueOf(amount));
            Prefs.setUnlockAmount(amount);
            Log.i("Modding", "Unlimited amount: " + amount);
            LogManager.i(getString(R.string.log_unlock_amount, String.valueOf(amount)));
        }
        return String.valueOf(amount);
    }

    /** Computes the read-only diff, then optionally applies it. */
    private void previewThenRun(final boolean apply) {
        final String name = getString(titleRes());
        if (input == null || !input.isFile()) {
            toast(getString(R.string.modding_tool_no_file));
            return;
        }
        final String arg;
        if ("unlock".equals(toolId)) {
            String amount = unlockArg();
            if (amount == null) return;
            arg = amount;
        } else {
            arg = classField == null ? "" : classField.getText().toString().trim();
        }
        lastReport = "";
        output.setText(getString(R.string.modding_tool_previewing));
        Log.i("Modding", "Previewing engine " + toolId + " on " + input.getName());
        LogManager.i(getString(R.string.log_modding_preview, name, input.getName()));
        new Thread(new Runnable() {
            @Override
            public void run() {
                final ModdingToolkit.Preview preview = ModdingToolkit.preview(
                        ModdingToolActivity.this, toolId, input, arg, templateId);
                lastPreview = preview.text;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        output.setText(preview.text);
                        AlertDialog.Builder builder = new AlertDialog.Builder(ModdingToolActivity.this);
                        builder.setTitle(getString(R.string.modding_tool_diff_title));
                        builder.setMessage(preview.text);
                        if (apply) {
                            builder.setPositiveButton(getString(R.string.modding_tool_apply),
                                    new DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(DialogInterface dialog, int which) {
                                            runEngineNow(arg);
                                        }
                                    });
                            builder.setNegativeButton(getString(R.string.curr_cancel), null);
                        } else {
                            builder.setPositiveButton(getString(R.string.common_close), null);
                        }
                        builder.show();
                        Log.i("Modding", "Preview: " + preview.methods + " match(es)");
                        LogManager.i(getString(R.string.log_modding_preview_count,
                                preview.methods, preview.classes));
                    }
                });
            }
        }, "juzoor-preview").start();
    }

    private void runEngineNow(final String arg) {
        final String name = getString(titleRes());
        output.setText(getString(R.string.modding_tool_running));
        Log.i("Modding", "Starting engine " + toolId + " on " + input.getName());
        LogManager.i(getString(R.string.log_modding_tool_start, name, input.getName()));
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String report = ModdingToolkit.run(ModdingToolActivity.this,
                        toolId, input, arg, templateId, null);
                final File saved = saveReport(toolId, report);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        lastReport = report;
                        output.setText(report + (saved == null ? ""
                                : "\n\n" + getString(R.string.modding_tool_report_saved,
                                saved.getAbsolutePath())));
                        if (report.startsWith("Modding engine failed")) {
                            toast(getString(R.string.modding_tool_failed,
                                    firstLine(report)));
                            LogManager.e(getString(R.string.log_modding_tool_failed,
                                    name, firstLine(report)));
                        } else if (report.contains("none (input unchanged)")) {
                            toast(getString(R.string.modding_tool_nothing));
                            LogManager.i(getString(R.string.modding_tool_nothing));
                        } else {
                            toast(getString(R.string.modding_tool_done));
                            LogManager.s(getString(R.string.log_modding_tool_done,
                                    name, saved == null ? toolId : saved.getName()));
                            lastOutput = outputPath(report);
                            if (installButton != null) {
                                installButton.setVisibility(lastOutput == null
                                        ? View.GONE : View.VISIBLE);
                            }
                            if (lastOutput != null && Prefs.parallelAutoPrompt()) {
                                offerParallelInstall(lastOutput);
                            }
                        }
                    }
                });
            }
        }, "juzoor-mod-" + toolId).start();
    }

    /** Reads the signed output path from an engine report. */
    private static File outputPath(String report) {
        if (report == null) return null;
        Matcher matcher = Pattern.compile("(?m)^Output:\\s+(.+)$").matcher(report);
        String path = null;
        while (matcher.find()) path = matcher.group(1).trim();
        if (path == null || path.isEmpty()) return null;
        File file = new File(path);
        return file.isFile() ? file : null;
    }

    private void offerParallelInstall(final File apk) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.parallel_auto_title);
        builder.setMessage(R.string.parallel_auto_body);
        builder.setPositiveButton(R.string.parallel_auto_install,
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        openParallel(apk);
                    }
                });
        builder.setNegativeButton(R.string.parallel_auto_later, null);
        builder.show();
    }

    private void openParallel(File apk) {
        Intent intent = new Intent(this, ParallelInstallActivity.class);
        intent.putExtra(ParallelInstallActivity.EXTRA_PATH, apk.getAbsolutePath());
        intent.putExtra(ParallelInstallActivity.EXTRA_AUTO, true);
        if (input != null && input.isFile()
                && input.getName().toLowerCase(java.util.Locale.US).endsWith("-base.apk")) {
            List<String> splitPaths = new ArrayList<>();
            File parent = input.getParentFile();
            File[] siblings = parent == null ? null : parent.listFiles();
            if (siblings != null) {
                for (File sibling : siblings) {
                    if (sibling.isFile() && !sibling.equals(input)
                            && sibling.getName().toLowerCase(java.util.Locale.US).endsWith(".apk")) {
                        splitPaths.add(sibling.getAbsolutePath());
                    }
                }
            }
            if (!splitPaths.isEmpty()) {
                intent.putExtra(ParallelInstallActivity.EXTRA_SPLITS,
                        splitPaths.toArray(new String[0]));
            }
        }
        Log.i("Modding", "Opening side-by-side install for " + apk.getName());
        startActivity(intent);
    }

    /** Writes a portable .jpatch recipe next to the modding reports. */
    private void exportPatch() {
        if (lastPreview == null || lastPreview.isEmpty()) {
            toast(getString(R.string.modding_export_first));
            return;
        }
        try {
            PatchSafety.Patch patch = new PatchSafety.Patch();
            patch.tool = toolId;
            patch.target = input == null ? "" : input.getName();
            patch.arg = "unlock".equals(toolId)
                    ? String.valueOf(Prefs.unlockAmount())
                    : classField == null ? "" : classField.getText().toString().trim();
            patch.template = templateId;
            patch.createdAt = System.currentTimeMillis();
            patch.diff = lastPreview + (lastReport.isEmpty() ? "" : "\n\n" + lastReport);
            File file = PatchSafety.exportPatch(ModdingToolkit.outDir(this, null), patch);
            toast(getString(R.string.modding_export_done, file.getAbsolutePath()));
            Log.i("Modding", "Patch exported: " + file.getName());
            LogManager.s(getString(R.string.log_patch_export, file.getAbsolutePath()));
        } catch (Throwable t) {
            toast(getString(R.string.modding_export_failed, String.valueOf(t)));
            LogManager.e(getString(R.string.modding_export_failed, String.valueOf(t)));
        }
    }

    private File saveReport(String id, String report) {
        try {
            File dir = ModdingToolkit.outDir(this, null);
            File file = new File(dir, "modding-" + id + "-report.txt");
            FileOutputStream out = new FileOutputStream(file);
            try {
                out.write(report.getBytes(StandardCharsets.UTF_8));
            } finally {
                out.close();
            }
            return file;
        } catch (Throwable t) {
            Log.w("Modding", "Could not save modding report", t);
            return null;
        }
    }

    private static String firstLine(String text) {
        if (text == null) return "";
        int index = text.indexOf('\n');
        return index < 0 ? text : text.substring(0, index);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_PICK || result != RESULT_OK || data == null) return;
        String p = data.getStringExtra(ConversionService.EXTRA_PATH);
        if (p == null) return;
        input = new File(p);
        pathLabel.setText(input.getAbsolutePath());
        lastPreview = "";
        lastReport = "";
        Log.i("Modding", "Selected APK: " + input.getName());
        LogManager.i(getString(R.string.log_file_selected, input.getName(),
                String.valueOf(input.length())));
    }

    private int titleRes() {
        if ("unlock".equals(toolId)) return R.string.mod_unlock_title;
        if ("iap".equals(toolId)) return R.string.mod_iap_title;
        if ("ads".equals(toolId)) return R.string.mod_ads_title;
        if ("spoof".equals(toolId)) return R.string.mod_spoof_title;
        if ("template".equals(toolId)) return R.string.mod_templates_title;
        if ("signature".equals(toolId)) return R.string.mod_signature_title;
        if ("lvl".equals(toolId)) return R.string.mod_lvl_title;
        if ("anticheat".equals(toolId)) return R.string.mod_anticheat_title;
        if ("emulator".equals(toolId)) return R.string.mod_emulator_title;
        if ("version".equals(toolId)) return R.string.mod_version_title;
        if ("debug".equals(toolId)) return R.string.mod_debug_title;
        if ("secure".equals(toolId)) return R.string.mod_secure_title;
        if ("clone".equals(toolId) || "cloner".equals(toolId)) return R.string.mod_cloner_title;
        return R.string.mod_bool_title;
    }

    private int descRes() {
        if ("unlock".equals(toolId)) return R.string.mod_unlock_desc;
        if ("iap".equals(toolId)) return R.string.mod_iap_desc;
        if ("ads".equals(toolId)) return R.string.mod_ads_desc;
        if ("spoof".equals(toolId)) return R.string.mod_spoof_desc;
        if ("template".equals(toolId)) return R.string.mod_templates_desc;
        if ("signature".equals(toolId)) return R.string.mod_signature_desc;
        if ("lvl".equals(toolId)) return R.string.mod_lvl_desc;
        if ("anticheat".equals(toolId)) return R.string.mod_anticheat_desc;
        if ("emulator".equals(toolId)) return R.string.mod_emulator_desc;
        if ("version".equals(toolId)) return R.string.mod_version_desc;
        if ("debug".equals(toolId)) return R.string.mod_debug_desc;
        if ("secure".equals(toolId)) return R.string.mod_secure_desc;
        if ("clone".equals(toolId) || "cloner".equals(toolId)) return R.string.mod_cloner_desc;
        return R.string.mod_bool_desc;
    }

    private static int templateRes(String id) {
        if ("ammo".equals(id)) return R.string.mod_template_ammo;
        if ("coins".equals(id)) return R.string.mod_template_coins;
        if ("health".equals(id)) return R.string.mod_template_health;
        if ("damage".equals(id)) return R.string.mod_template_damage;
        return R.string.mod_template_god;
    }

    private static String methodName(String id) {
        if ("ammo".equals(id)) return "public static getAmmo()I -> 9999";
        if ("coins".equals(id)) return "public static getCoins()I -> 999999";
        if ("health".equals(id)) return "public static getHealth()I -> 9999";
        if ("damage".equals(id)) return "public takeDamage(I)V -> return";
        return "public static isGodMode()Z -> true";
    }
}
