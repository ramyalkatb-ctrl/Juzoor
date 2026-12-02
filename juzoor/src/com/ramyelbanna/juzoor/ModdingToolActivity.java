package com.ramyelbanna.juzoor;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.engine.ModdingToolkit;
import com.ramyelbanna.juzoor.ui.Anim;
import com.ramyelbanna.juzoor.ui.Ui;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Juzoor 5.4.1 - host for one offline modding engine.
 *
 * <p>The screen is reached only from {@link ModdingActivity}, and the Run
 * action checks the license again so a direct intent cannot bypass Premium.
 * Every engine writes a new signed APK and leaves the selected file intact.</p>
 */
public class ModdingToolActivity extends BaseActivity {

    public static final String EXTRA_TOOL = "mod_tool";
    private static final int REQ_PICK = 5401;

    private String toolId = "bool";
    private String templateId = "god";
    private File input;
    private TextView pathLabel;
    private TextView output;
    private TextView methodHint;
    private EditText classField;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        String id = getIntent().getStringExtra(EXTRA_TOOL);
        if (id != null) toolId = id;
        input = new File(getPackageCodePath());
        buildUi();
    }

    private void buildUi() {
        this.body.removeAllViews();
        topBar(getString(titleRes()), true);

        LinearLayout head = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, getString(descRes()), 13.0f, Ui.muted(), false),
                Ui.lp(0, -2, 1.0f));
        row.addView(Ui.chip(this, getString(R.string.mod_tool_gated), Ui.NEON));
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

        LinearLayout fileCard = Ui.card(this);
        LinearLayout.LayoutParams flp = Ui.lp(-1, -2);
        flp.topMargin = Ui.dp(this, 10.0f);
        fileCard.addView(Ui.text(this, getString(R.string.modding_tool_input),
                11.0f, Ui.NEON, true));
        pathLabel = Ui.text(this, input.getAbsolutePath(), 11.0f, Ui.muted(), false);
        LinearLayout.LayoutParams plp = Ui.lp(-1, -2);
        plp.topMargin = Ui.dp(this, 4.0f);
        fileCard.addView(pathLabel, plp);
        TextView choose = Ui.button(this, getString(R.string.tool_choose_file), false);
        LinearLayout.LayoutParams clp = Ui.lp(-1, -2);
        clp.topMargin = Ui.dp(this, 10.0f);
        choose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent intent = new Intent(ModdingToolActivity.this, FileBrowserActivity.class);
                intent.putExtra("pick", true);
                intent.putExtra("filter", "apk");
                startActivityForResult(intent, REQ_PICK);
            }
        });
        fileCard.addView(choose, clp);
        this.body.addView(fileCard, flp);

        if ("template".equals(toolId)) templateForm();

        TextView run = Ui.button(this, getString(R.string.modding_tool_run), true);
        LinearLayout.LayoutParams rlp = Ui.lp(-1, -2);
        rlp.topMargin = Ui.dp(this, 14.0f);
        run.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                runEngine();
            }
        });
        this.body.addView(run, rlp);

        output = Ui.text(this, getString(R.string.modding_tool_idle), 10.5f,
                Ui.muted(), false);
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
                    templateId = id;
                    Log.i("Modding", "Template selected: " + id);
                    LogManager.i(getString(R.string.log_modding_template,
                            getString(templateRes(id))));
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
        card.addView(classField, Ui.lp(-1, -2));
        methodHint = Ui.text(this, getString(R.string.mod_template_method_hint,
                methodName(templateId)), 11.0f, Ui.muted(), false);
        card.addView(methodHint);
        card.addView(Ui.text(this, getString(R.string.mod_template_class_note),
                11.0f, Ui.muted(), false));
        this.body.addView(card, lp);
    }

    private void runEngine() {
        final String name = getString(titleRes());
        final String feature = name;
        LicenseGate.require(this, feature, new Runnable() {
            @Override
            public void run() {
                if (input == null || !input.isFile()) {
                    toast(getString(R.string.modding_tool_no_file));
                    return;
                }
                final String arg = classField == null ? null : classField.getText().toString().trim();
                final String template = templateId;
                output.setText(getString(R.string.modding_tool_running));
                Log.i("Modding", "Starting engine " + toolId + " on " + input.getName());
                LogManager.i(getString(R.string.log_modding_tool_start, name, input.getName()));
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final String report = ModdingToolkit.run(ModdingToolActivity.this,
                                toolId, input, arg, template, null);
                        final File saved = saveReport(toolId, report);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (isFinishing()) return;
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
                                }
                            }
                        });
                    }
                }, "juzoor-mod-" + toolId).start();
            }
        });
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
        Log.i("Modding", "Selected APK: " + input.getName());
        LogManager.i(getString(R.string.log_file_selected, input.getName(),
                String.valueOf(input.length())));
    }

    private int titleRes() {
        if ("iap".equals(toolId)) return R.string.mod_iap_title;
        if ("ads".equals(toolId)) return R.string.mod_ads_title;
        if ("spoof".equals(toolId)) return R.string.mod_spoof_title;
        if ("template".equals(toolId)) return R.string.mod_templates_title;
        return R.string.mod_bool_title;
    }

    private int descRes() {
        if ("iap".equals(toolId)) return R.string.mod_iap_desc;
        if ("ads".equals(toolId)) return R.string.mod_ads_desc;
        if ("spoof".equals(toolId)) return R.string.mod_spoof_desc;
        if ("template".equals(toolId)) return R.string.mod_templates_desc;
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
