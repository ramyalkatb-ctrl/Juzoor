package com.ramyelbanna.juzoor;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ramyelbanna.juzoor.core.LicenseManager;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.engine.PremiumToolkit;
import com.ramyelbanna.juzoor.engine.ProToolkit;
import com.ramyelbanna.juzoor.engine.SmaliTranspiler;
import com.ramyelbanna.juzoor.ui.Ui;

import java.io.File;

/**
 * Juzoor 4.3.0 - generic host for the 22 offline Premium tools.
 *
 * <p>The screen is reachable only through {@link LicenseGate}, and the Run
 * action is gated a second time so a deep link cannot bypass the check.</p>
 */
public class ToolActivity extends BaseActivity {

    public static final String EXTRA_TOOL = "tool";
    public static final String EXTRA_PATH = "path";
    private static final int REQ_PICK = 4201;
    private static final int REQ_PAYLOAD = 4202;

    private String toolId = "sigcheck";
    private File input;
    private TextView pathLabel;
    private TextView output;
    private TextView runButton;
    private EditText argField1;
    private EditText argField2;
    private EditText argField3;
    private File payload;
    private TextView payloadLabel;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        String id = getIntent().getStringExtra(EXTRA_TOOL);
        if (id != null) toolId = id;
        String p = getIntent().getStringExtra(EXTRA_PATH);
        input = p != null ? new File(p) : new File(getPackageCodePath());
        buildUi();
    }

    private void buildUi() {
        this.body.removeAllViews();
        topBar(getString(titleRes(toolId)), true);

        boolean premium = LicenseManager.isPremium(this);

        LinearLayout head = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, getString(descRes(toolId)), 13.0f, Ui.muted(), false), Ui.lp(0, -2, 1.0f));
        row.addView(Ui.chip(this, premium ? getString(R.string.license_badge_premium)
                        : getString(R.string.premium_locked_badge),
                premium ? Ui.SUCCESS : Ui.WARNING));
        head.addView(row);
        this.body.addView(head, Ui.lp(-1, -2));

        // 4.5.0 — the transpiler renders to five targets; the choice is a
        // persisted preference so the next run keeps the same language.
        if ("transpiler".equals(toolId)) languageChips();

        LinearLayout fileCard = Ui.card(this);
        LinearLayout.LayoutParams flp = Ui.lp(-1, -2);
        flp.topMargin = Ui.dp(this, 10.0f);
        fileCard.addView(Ui.text(this, getString(R.string.tool_input_label), 11.0f, Ui.GOLD, true));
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
                Intent intent = new Intent(ToolActivity.this, FileBrowserActivity.class);
                intent.putExtra("pick", true);
                intent.putExtra("filter", isPro(toolId) ? "all" : "apk");
                startActivityForResult(intent, REQ_PICK);
            }
        });
        fileCard.addView(choose, clp);
        this.body.addView(fileCard, flp);

        extraInputs();

        runButton = Ui.button(this, getString(R.string.tool_run), true);
        LinearLayout.LayoutParams rlp = Ui.lp(-1, -2);
        rlp.topMargin = Ui.dp(this, 14.0f);
        runButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                runTool();
            }
        });
        this.body.addView(runButton, rlp);

        output = Ui.text(this, getString(R.string.tool_idle), 10.5f, Ui.muted(), false);
        LinearLayout outCard = Ui.card(this);
        LinearLayout.LayoutParams olp = Ui.lp(-1, -2);
        olp.topMargin = Ui.dp(this, 12.0f);
        outCard.addView(output);
        this.body.addView(outCard, olp);
    }

    /** Target-language selector for the universal Smali transpiler. */
    private void languageChips() {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 10.0f);
        card.addView(Ui.text(this, getString(R.string.pro_lang_label), 11.0f, Ui.GOLD, true));
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        final String current = Prefs.transpilerLang();
        final String[] langs = SmaliTranspiler.LANGS;
        for (final String lang : langs) {
            TextView chip = Ui.chip(this, getString(langRes(lang)),
                    lang.equals(current) ? Ui.GOLD : Ui.muted());
            chip.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 6.0f),
                    Ui.dp(this, 12.0f), Ui.dp(this, 6.0f));
            LinearLayout.LayoutParams clp = Ui.lp(-2, -2);
            clp.setMarginEnd(Ui.dp(this, 6.0f));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    Prefs.setTranspilerLang(lang);
                    LogManager.i("Transpiler target language = " + SmaliTranspiler.label(lang));
                    buildUi();
                }
            });
            row.addView(chip, clp);
        }
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row);
        card.addView(hs, Ui.lp(-1, -2));
        this.body.addView(card, lp);
    }

    private static int langRes(String lang) {
        if ("kotlin".equals(lang)) return R.string.pro_lang_kotlin;
        if ("cpp".equals(lang)) return R.string.pro_lang_cpp;
        if ("csharp".equals(lang)) return R.string.pro_lang_csharp;
        if ("python".equals(lang)) return R.string.pro_lang_python;
        return R.string.pro_lang_java;
    }

    /**
     * 5.2.0 - the three tools that need more than one path get a small,
     * focused form instead of a dead button: asset target/payload, native
     * offset/bytes, and the resource replacement ZIP.
     */
    private void extraInputs() {
        if (!"addasset".equals(toolId) && !"nspatch".equals(toolId)
                && !"respack".equals(toolId) && !"xposedgen".equals(toolId)) return;
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 10.0f);
        if ("addasset".equals(toolId)) {
            card.addView(Ui.text(this, getString(R.string.tool_asset_target), 11.0f, Ui.GOLD, true));
            argField1 = field(getString(R.string.tool_asset_target_hint));
            card.addView(argField1, Ui.lp(-1, -2));
            card.addView(Ui.text(this, getString(R.string.tool_asset_payload), 11.0f, Ui.GOLD, true));
            payloadLabel = Ui.text(this, getString(R.string.tool_no_payload), 11.0f, Ui.muted(), false);
            card.addView(payloadLabel);
            card.addView(payloadButton(), topMargin(10));
        } else if ("xposedgen".equals(toolId)) {
            card.addView(Ui.text(this, getString(R.string.tool_xposed_class), 11.0f, Ui.GOLD, true));
            argField1 = field(getString(R.string.tool_xposed_class_hint));
            card.addView(argField1, Ui.lp(-1, -2));
            card.addView(Ui.text(this, getString(R.string.tool_xposed_class_note), 11.0f,
                    Ui.muted(), false));
        } else if ("nspatch".equals(toolId)) {
            card.addView(Ui.text(this, getString(R.string.tool_native_path), 11.0f, Ui.GOLD, true));
            argField1 = field(getString(R.string.tool_native_path_hint));
            card.addView(argField1, Ui.lp(-1, -2));
            card.addView(Ui.text(this, getString(R.string.tool_native_offset), 11.0f, Ui.GOLD, true));
            argField2 = field(getString(R.string.tool_native_offset_hint));
            card.addView(argField2, Ui.lp(-1, -2));
            card.addView(Ui.text(this, getString(R.string.tool_native_hex), 11.0f, Ui.GOLD, true));
            argField3 = field(getString(R.string.tool_native_hex_hint));
            card.addView(argField3, Ui.lp(-1, -2));
        } else {
            card.addView(Ui.text(this, getString(R.string.tool_resource_zip), 11.0f, Ui.GOLD, true));
            card.addView(Ui.text(this, getString(R.string.tool_resource_zip_hint), 11.0f, Ui.muted(), false));
            payloadLabel = Ui.text(this, getString(R.string.tool_no_payload), 11.0f, Ui.muted(), false);
            card.addView(payloadLabel);
            card.addView(payloadButton(), topMargin(10));
        }
        this.body.addView(card, lp);
    }

    private EditText field(String hint) {
        EditText edit = new EditText(this);
        edit.setHint(hint);
        edit.setHintTextColor(Ui.muted());
        edit.setTextColor(Ui.text());
        edit.setTextSize(12.0f);
        edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_TEXT);
        return edit;
    }

    private LinearLayout.LayoutParams topMargin(int dp) {
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, dp);
        return lp;
    }

    private TextView payloadButton() {
        TextView pick = Ui.button(this, getString(R.string.tool_choose_payload), false);
        pick.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent intent = new Intent(ToolActivity.this, FileBrowserActivity.class);
                intent.putExtra("pick", true);
                intent.putExtra("filter", "all");
                startActivityForResult(intent, REQ_PAYLOAD);
            }
        });
        return pick;
    }

    private void runTool() {
        final String name = getString(titleRes(toolId));
        LicenseGate.require(this, name, new Runnable() {
            @Override
            public void run() {
                if (input == null || !input.exists()) {
                    toast(getString(R.string.err_no_file));
                    return;
                }
                if (("addasset".equals(toolId) || "respack".equals(toolId))
                        && (payload == null || !payload.isFile())) {
                    toast(getString(R.string.tool_need_payload));
                    return;
                }
                final String arg1 = argField1 == null ? null : argField1.getText().toString().trim();
                final String arg2 = argField2 == null ? null : argField2.getText().toString().trim();
                final String arg3 = argField3 == null ? null : argField3.getText().toString().trim();
                if ("nspatch".equals(toolId)
                        && (arg1 == null || arg1.isEmpty() || arg2 == null || arg2.isEmpty()
                        || arg3 == null || arg3.isEmpty())) {
                    toast(getString(R.string.tool_need_patch));
                    return;
                }
                output.setText(getString(R.string.tool_running));
                LogManager.i(getString(R.string.log_premium_tool_opened, name));
                final File target = input;
                final File payloadFile = payload;
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final String report = isPro(toolId)
                                ? ProToolkit.run(ToolActivity.this, toolId, target)
                                : PremiumToolkit.run(ToolActivity.this, toolId, target,
                                arg1, arg2, arg3, payloadFile);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (isFinishing()) return;
                                output.setText(report);
                                toast(getString(R.string.tool_done));
                            }
                        });
                    }
                }, "juzoor-tool-" + toolId).start();
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK && resultCode == RESULT_OK && data != null) {
            String p = data.getStringExtra(ConversionService.EXTRA_PATH);
            if (p != null) {
                input = new File(p);
                pathLabel.setText(input.getAbsolutePath());
                LogManager.i(getString(R.string.log_file_selected, input.getName(),
                        String.valueOf(input.length())));
            }
        } else if (requestCode == REQ_PAYLOAD && resultCode == RESULT_OK && data != null) {
            String p = data.getStringExtra(ConversionService.EXTRA_PATH);
            if (p != null) {
                payload = new File(p);
                if (payloadLabel != null) payloadLabel.setText(payload.getAbsolutePath());
                LogManager.i(getString(R.string.log_file_selected, payload.getName(),
                        String.valueOf(payload.length())));
            }
        }
    }

    /** True when {@code id} belongs to the 4.5.0 premium reversing suite. */
    public static boolean isPro(String id) {
        if (id == null) return false;
        for (String pro : ProToolkit.IDS) {
            if (pro.equals(id)) return true;
        }
        return false;
    }

    /** Maps a tool id to its localized title. */
    public static int titleRes(String id) {
        if ("transpiler".equals(id)) return R.string.pro_transpiler_title;
        if ("pseudodebug".equals(id)) return R.string.pro_pseudodebug_title;
        if ("repack".equals(id)) return R.string.pro_repack_title;
        if ("obfuscate".equals(id)) return R.string.pro_obfuscate_title;
        if ("certclone".equals(id)) return R.string.pro_certclone_title;
        if ("scriptdec".equals(id)) return R.string.pro_scriptdec_title;
        if ("hookgen".equals(id)) return R.string.pro_hookgen_title;
        if ("dbx".equals(id)) return R.string.pro_dbx_title;
        if ("deepdisasm".equals(id)) return R.string.pro_deepdisasm_title;
        if ("traffic".equals(id)) return R.string.tool_traffic;
        if ("sigcheck".equals(id)) return R.string.tool_sigcheck;
        if ("resobf".equals(id)) return R.string.tool_resobf;
        if ("cloner".equals(id)) return R.string.tool_cloner;
        if ("frida".equals(id)) return R.string.tool_frida;
        if ("antidebug".equals(id)) return R.string.tool_antidebug;
        if ("cfg".equals(id)) return R.string.tool_cfg;
        if ("secrets".equals(id)) return R.string.tool_secrets;
        if ("cve".equals(id)) return R.string.tool_cve;
        if ("deobf".equals(id)) return R.string.tool_deobf;
        if ("strbatch".equals(id)) return R.string.tool_strbatch;
        if ("decoder".equals(id)) return R.string.tool_decoder;
        if ("nsc".equals(id)) return R.string.tool_nsc;
        if ("loginj".equals(id)) return R.string.tool_loginj;
        if ("permrm".equals(id)) return R.string.tool_permrm;
        if ("zipalign".equals(id)) return R.string.tool_zipalign;
        if ("dex2jar".equals(id)) return R.string.tool_dex2jar;
        if ("trycatch".equals(id)) return R.string.tool_trycatch;
        if ("layoutrm".equals(id)) return R.string.tool_layoutrm;
        if ("transmgr".equals(id)) return R.string.tool_transmgr;
        if ("certgen".equals(id)) return R.string.tool_certgen;
        if ("bypass".equals(id)) return R.string.tool_bypass;
        if ("sqlite".equals(id)) return R.string.tool_sqlite_viewer;
        if ("trackerrm".equals(id)) return R.string.tool_trackerrm;
        if ("smali2java".equals(id)) return R.string.tool_smali2java;
        if ("strob".equals(id)) return R.string.tool_strob;
        if ("addasset".equals(id)) return R.string.tool_addasset;
        if ("xposedgen".equals(id)) return R.string.tool_xposedgen;
        if ("nspatch".equals(id)) return R.string.tool_nspatch;
        if ("respack".equals(id)) return R.string.tool_respack;
        return R.string.premium_tools_title;
    }

    /** Maps a tool id to its localized one-line description. */
    public static int descRes(String id) {
        if ("transpiler".equals(id)) return R.string.pro_transpiler_desc;
        if ("pseudodebug".equals(id)) return R.string.pro_pseudodebug_desc;
        if ("repack".equals(id)) return R.string.pro_repack_desc;
        if ("obfuscate".equals(id)) return R.string.pro_obfuscate_desc;
        if ("certclone".equals(id)) return R.string.pro_certclone_desc;
        if ("scriptdec".equals(id)) return R.string.pro_scriptdec_desc;
        if ("hookgen".equals(id)) return R.string.pro_hookgen_desc;
        if ("dbx".equals(id)) return R.string.pro_dbx_desc;
        if ("deepdisasm".equals(id)) return R.string.pro_deepdisasm_desc;
        if ("traffic".equals(id)) return R.string.tool_traffic_desc;
        if ("sigcheck".equals(id)) return R.string.tool_sigcheck_desc;
        if ("resobf".equals(id)) return R.string.tool_resobf_desc;
        if ("cloner".equals(id)) return R.string.tool_cloner_desc;
        if ("frida".equals(id)) return R.string.tool_frida_desc;
        if ("antidebug".equals(id)) return R.string.tool_antidebug_desc;
        if ("cfg".equals(id)) return R.string.tool_cfg_desc;
        if ("secrets".equals(id)) return R.string.tool_secrets_desc;
        if ("cve".equals(id)) return R.string.tool_cve_desc;
        if ("deobf".equals(id)) return R.string.tool_deobf_desc;
        if ("strbatch".equals(id)) return R.string.tool_strbatch_desc;
        if ("decoder".equals(id)) return R.string.tool_decoder_desc;
        if ("nsc".equals(id)) return R.string.tool_nsc_desc;
        if ("loginj".equals(id)) return R.string.tool_loginj_desc;
        if ("permrm".equals(id)) return R.string.tool_permrm_desc;
        if ("zipalign".equals(id)) return R.string.tool_zipalign_desc;
        if ("dex2jar".equals(id)) return R.string.tool_dex2jar_desc;
        if ("trycatch".equals(id)) return R.string.tool_trycatch_desc;
        if ("layoutrm".equals(id)) return R.string.tool_layoutrm_desc;
        if ("transmgr".equals(id)) return R.string.tool_transmgr_desc;
        if ("certgen".equals(id)) return R.string.tool_certgen_desc;
        if ("bypass".equals(id)) return R.string.tool_bypass_desc;
        if ("sqlite".equals(id)) return R.string.tool_sqlite_viewer_desc;
        if ("trackerrm".equals(id)) return R.string.tool_trackerrm_desc;
        if ("smali2java".equals(id)) return R.string.tool_smali2java_desc;
        if ("strob".equals(id)) return R.string.tool_strob_desc;
        if ("addasset".equals(id)) return R.string.tool_addasset_desc;
        if ("xposedgen".equals(id)) return R.string.tool_xposedgen_desc;
        if ("nspatch".equals(id)) return R.string.tool_nspatch_desc;
        if ("respack".equals(id)) return R.string.tool_respack_desc;
        return R.string.premium_tools_desc;
    }
}
