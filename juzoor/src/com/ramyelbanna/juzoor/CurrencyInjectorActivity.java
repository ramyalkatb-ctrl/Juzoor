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
import com.ramyelbanna.juzoor.engine.ModdingToolkit;
import com.ramyelbanna.juzoor.ui.Anim;
import com.ramyelbanna.juzoor.ui.Ui;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Juzoor 5.4.1 - offline game-currency editor.
 *
 * <p>Scans the selected APK for local SQLite rows and shared-preference XML
 * integers whose names contain coins, gems, gold and similar words. Values can
 * be edited one by one, then the archive is rebuilt and signed.</p>
 */
public class CurrencyInjectorActivity extends BaseActivity {

    private static final int REQ_PICK = 5501;

    private File input;
    private TextView pathLabel;
    private TextView status;
    private LinearLayout hitsBox;
    private final List<ModdingToolkit.CurrencyHit> hits = new ArrayList<>();
    private boolean scanned;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        input = new File(getPackageCodePath());
        buildUi();
    }

    private void buildUi() {
        this.body.removeAllViews();
        topBar(getString(R.string.curr_title), true);

        LinearLayout head = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, getString(R.string.mod_currency_desc), 13.0f,
                Ui.muted(), false), Ui.lp(0, -2, 1.0f));
        row.addView(Ui.chip(this, getString(R.string.mod_tool_gated), Ui.NEON));
        head.addView(row);
        this.body.addView(head, Ui.lp(-1, -2));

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
                Intent intent = new Intent(CurrencyInjectorActivity.this, FileBrowserActivity.class);
                intent.putExtra("pick", true);
                intent.putExtra("filter", "apk");
                startActivityForResult(intent, REQ_PICK);
            }
        });
        fileCard.addView(choose, clp);
        this.body.addView(fileCard, flp);

        TextView scan = Ui.button(this, getString(R.string.curr_scan), true);
        LinearLayout.LayoutParams slp = Ui.lp(-1, -2);
        slp.topMargin = Ui.dp(this, 14.0f);
        scan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                scan();
            }
        });
        this.body.addView(scan, slp);

        status = Ui.text(this, "", 12.0f, Ui.muted(), false);
        LinearLayout statusCard = Ui.card(this);
        LinearLayout.LayoutParams stlp = Ui.lp(-1, -2);
        stlp.topMargin = Ui.dp(this, 10.0f);
        statusCard.addView(status);
        this.body.addView(statusCard, stlp);

        hitsBox = Ui.column(this);
        this.body.addView(hitsBox, Ui.lp(-1, -2));

        TextView apply = Ui.button(this, getString(R.string.curr_apply), false);
        LinearLayout.LayoutParams alp = Ui.lp(-1, -2);
        alp.topMargin = Ui.dp(this, 14.0f);
        apply.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                apply();
            }
        });
        this.body.addView(apply, alp);

        LinearLayout note = Ui.card(this);
        note.addView(Ui.text(this, getString(R.string.modding_warning_title),
                13.0f, Ui.WARNING, true));
        note.addView(Ui.text(this, getString(R.string.modding_warning_body),
                11.0f, Ui.muted(), false));
        LinearLayout.LayoutParams nlp = Ui.lp(-1, -2);
        nlp.topMargin = Ui.dp(this, 12.0f);
        this.body.addView(note, nlp);
    }

    private void scan() {
        if (input == null || !input.isFile()) {
            toast(getString(R.string.modding_tool_no_file));
            return;
        }
        final String feature = getString(R.string.curr_title);
        LicenseGate.require(this, feature, new Runnable() {
            @Override
            public void run() {
                scanned = false;
                status.setText(getString(R.string.curr_scanning));
                Log.i("Currency", "Scanning " + input.getName());
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final List<ModdingToolkit.CurrencyHit> found = new ArrayList<>();
                        String error = null;
                        try {
                            File work = new File(getCacheDir(), "currency");
                            found.addAll(ModdingToolkit.scanCurrency(input, work));
                        } catch (Throwable t) {
                            error = String.valueOf(t);
                            LogManager.e(getString(R.string.curr_failed, error));
                        }
                        final String failure = error;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (isFinishing()) return;
                                hits.clear();
                                if (failure != null) {
                                    status.setText(getString(R.string.curr_failed, failure));
                                    LogManager.e(getString(R.string.curr_failed, failure));
                                } else {
                                    hits.addAll(found);
                                    scanned = true;
                                    Set<String> entries = new HashSet<>();
                                    for (ModdingToolkit.CurrencyHit hit : hits) entries.add(hit.entry);
                                    status.setText(hits.isEmpty()
                                            ? getString(R.string.curr_none)
                                            : getString(R.string.curr_scan_result,
                                            hits.size(), entries.size()) + "\n"
                                            + getString(R.string.curr_tap));
                                    Log.i("Currency", "Scan found " + hits.size() + " value(s)");
                                    LogManager.i(getString(R.string.log_currency_scan, hits.size()));
                                }
                                renderHits();
                            }
                        });
                    }
                }, "juzoor-currency-scan").start();
            }
        });
    }

    private void renderHits() {
        hitsBox.removeAllViews();
        for (final ModdingToolkit.CurrencyHit hit : hits) {
            LinearLayout card = Ui.card(this);
            LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
            lp.topMargin = Ui.dp(this, 8.0f);
            LinearLayout row = Ui.row(this);
            row.addView(Ui.text(this, hit.label(), 14.0f, Ui.text(), true),
                    Ui.lp(0, -2, 1.0f));
            row.addView(Ui.chip(this, String.valueOf(hit.current()), Ui.NEON));
            card.addView(row);
            card.addView(Ui.text(this, hit.entry, 10.5f, Ui.muted(), false));
            card.setClickable(true);
            Ui.ripple(card, 0);
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    edit(hit);
                }
            });
            hitsBox.addView(card, lp);
            Anim.enter(card, 1);
        }
    }

    private void edit(final ModdingToolkit.CurrencyHit hit) {
        final EditText field = new EditText(this);
        field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        field.setText(String.valueOf(hit.current()));
        field.setTextColor(Ui.text());
        field.setHint(R.string.curr_edit_hint);
        field.setSelectAllOnFocus(true);
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.curr_edit_title, hit.label()));
        builder.setView(field);
        builder.setPositiveButton(R.string.curr_save, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                String text = field.getText().toString().trim();
                try {
                    long value = Long.parseLong(text);
                    hit.newValue = value;
                    Log.i("Currency", "Edited " + hit.label() + " -> " + value);
                    LogManager.i(getString(R.string.log_currency_edit, hit.label(),
                            String.valueOf(value)));
                    toast(getString(R.string.curr_edit_saved, hit.label(),
                            String.valueOf(value)));
                    renderHits();
                } catch (NumberFormatException e) {
                    toast(getString(R.string.curr_edit_invalid));
                }
            }
        });
        builder.setNegativeButton(R.string.curr_cancel, null);
        builder.show();
    }

    private void apply() {
        if (!scanned) {
            toast(getString(R.string.curr_need_scan));
            return;
        }
        int changes = 0;
        for (ModdingToolkit.CurrencyHit hit : hits) {
            if (hit.newValue != null && hit.newValue != hit.value) changes++;
        }
        if (changes == 0) {
            toast(getString(R.string.curr_no_changes));
            return;
        }
        final String feature = getString(R.string.curr_title);
        LicenseGate.require(this, feature, new Runnable() {
            @Override
            public void run() {
                status.setText(getString(R.string.curr_apply_running));
                Log.i("Currency", "Applying values and signing");
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        String report;
                        int updated = 0;
                        int files = 0;
                        try {
                            Set<String> entries = new HashSet<>();
                            for (ModdingToolkit.CurrencyHit hit : hits) {
                                if (hit.newValue != null && hit.newValue != hit.value) {
                                    updated++;
                                    entries.add(hit.entry);
                                }
                            }
                            files = entries.size();
                            report = ModdingToolkit.applyCurrency(CurrencyInjectorActivity.this,
                                    input, hits, null);
                        } catch (Throwable t) {
                            report = getString(R.string.curr_failed, String.valueOf(t));
                            LogManager.e(getString(R.string.curr_failed, String.valueOf(t)));
                        }
                        final String result = report;
                        final int changed = updated;
                        final int fileCount = files;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (isFinishing()) return;
                                status.setText(result);
                                if (result.startsWith("GAME CURRENCY INJECTOR")) {
                                    int written = reportCount(result, "Values", changed);
                                    int writtenFiles = reportCount(result, "Files", fileCount);
                                    toast(getString(R.string.curr_applied, written, writtenFiles));
                                    LogManager.s(getString(R.string.log_currency_apply, written));
                                } else if (result.equals("No currency value was changed.")) {
                                    toast(getString(R.string.curr_no_changes));
                                    LogManager.w(getString(R.string.curr_no_changes));
                                } else {
                                    toast(result);
                                    LogManager.e(result);
                                }
                            }
                        });
                    }
                }, "juzoor-currency-apply").start();
            }
        });
    }

    /** Reads the real write count from the engine report, with a safe fallback. */
    private static int reportCount(String report, String field, int fallback) {
        Matcher matcher = Pattern.compile("(?m)^" + field + ":\\s+(\\d+)").matcher(report);
        if (!matcher.find()) return fallback;
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_PICK || result != RESULT_OK || data == null) return;
        String p = data.getStringExtra(ConversionService.EXTRA_PATH);
        if (p == null) return;
        input = new File(p);
        pathLabel.setText(input.getAbsolutePath());
        hits.clear();
        scanned = false;
        hitsBox.removeAllViews();
        status.setText("");
        Log.i("Currency", "Selected APK: " + input.getName());
        LogManager.i(getString(R.string.log_file_selected, input.getName(),
                String.valueOf(input.length())));
    }
}
