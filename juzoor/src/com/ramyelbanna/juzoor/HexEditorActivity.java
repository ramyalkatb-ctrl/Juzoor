package com.ramyelbanna.juzoor;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.engine.HexEdit;
import com.ramyelbanna.juzoor.ui.Ui;

import java.io.File;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Juzoor 5.0.0 - Premium hex editor for .so, .dex and other binaries.
 *
 * <p>It offers a bounded hex dump, streaming pattern search and byte patching
 * with an automatic {@code .bak} backup.  Every operation runs on one
 * background executor, so a large library never blocks the UI thread.</p>
 */
public class HexEditorActivity extends BaseActivity {

    private static final int REQ_PICK = 4701;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private File input;
    private TextView pathLabel;
    private TextView output;
    private EditText offsetField;
    private EditText lengthField;
    private EditText patternField;
    private EditText patchOffsetField;
    private EditText replacementField;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        buildUi();
    }

    private void buildUi() {
        this.body.removeAllViews();
        topBar(getString(R.string.hex_title), true);

        LinearLayout intro = Ui.card(this);
        intro.addView(Ui.text(this, getString(R.string.hex_sub), 13.0f, Ui.muted(), false));
        intro.addView(Ui.text(this, getString(R.string.hex_backup_note), 11.0f, Ui.GOLD, true));
        this.body.addView(intro, Ui.lp(-1, -2));

        LinearLayout fileCard = Ui.card(this);
        LinearLayout.LayoutParams flp = Ui.lp(-1, -2);
        flp.topMargin = Ui.dp(this, 10.0f);
        fileCard.addView(Ui.text(this, getString(R.string.hex_input_label), 11.0f, Ui.GOLD, true));
        pathLabel = Ui.text(this, getString(R.string.hex_none), 11.0f, Ui.muted(), false);
        fileCard.addView(pathLabel);
        TextView choose = Ui.button(this, getString(R.string.hex_pick), false);
        LinearLayout.LayoutParams clp = Ui.lp(-1, -2);
        clp.topMargin = Ui.dp(this, 8.0f);
        choose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent intent = new Intent(HexEditorActivity.this, FileBrowserActivity.class);
                intent.putExtra("pick", true);
                intent.putExtra("all", true);
                startActivityForResult(intent, REQ_PICK);
            }
        });
        fileCard.addView(choose, clp);
        this.body.addView(fileCard, flp);

        LinearLayout readCard = Ui.card(this);
        LinearLayout.LayoutParams rlp = Ui.lp(-1, -2);
        rlp.topMargin = Ui.dp(this, 10.0f);
        readCard.addView(Ui.text(this, getString(R.string.hex_read_title), 11.0f, Ui.GOLD, true));
        LinearLayout readRow = Ui.row(this);
        readRow.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        offsetField = field(getString(R.string.hex_offset), "0");
        lengthField = field(getString(R.string.hex_length), "512");
        readRow.addView(offsetField, Ui.lp(0, -2, 1.0f));
        LinearLayout.LayoutParams llp = Ui.lp(0, -2, 1.0f);
        llp.setMarginStart(Ui.dp(this, 8.0f));
        readRow.addView(lengthField, llp);
        readCard.addView(readRow);
        TextView dump = Ui.button(this, getString(R.string.hex_dump), true);
        LinearLayout.LayoutParams dlp = Ui.lp(-1, -2);
        dlp.topMargin = Ui.dp(this, 8.0f);
        dump.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                dump();
            }
        });
        readCard.addView(dump, dlp);
        this.body.addView(readCard, rlp);

        LinearLayout searchCard = Ui.card(this);
        LinearLayout.LayoutParams slp = Ui.lp(-1, -2);
        slp.topMargin = Ui.dp(this, 10.0f);
        searchCard.addView(Ui.text(this, getString(R.string.hex_search_title), 11.0f, Ui.GOLD, true));
        patternField = field(getString(R.string.hex_pattern), "");
        searchCard.addView(patternField, Ui.lp(-1, -2));
        TextView search = Ui.button(this, getString(R.string.hex_search), false);
        LinearLayout.LayoutParams selp = Ui.lp(-1, -2);
        selp.topMargin = Ui.dp(this, 8.0f);
        search.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                search();
            }
        });
        searchCard.addView(search, selp);
        this.body.addView(searchCard, slp);

        LinearLayout patchCard = Ui.card(this);
        LinearLayout.LayoutParams plp = Ui.lp(-1, -2);
        plp.topMargin = Ui.dp(this, 10.0f);
        patchCard.addView(Ui.text(this, getString(R.string.hex_patch_title), 11.0f, Ui.GOLD, true));
        patchOffsetField = field(getString(R.string.hex_patch_offset), "");
        replacementField = field(getString(R.string.hex_replacement), "");
        patchCard.addView(patchOffsetField, Ui.lp(-1, -2));
        LinearLayout.LayoutParams relp = Ui.lp(-1, -2);
        relp.topMargin = Ui.dp(this, 8.0f);
        patchCard.addView(replacementField, relp);
        TextView patch = Ui.button(this, getString(R.string.hex_patch), false);
        LinearLayout.LayoutParams pblp = Ui.lp(-1, -2);
        pblp.topMargin = Ui.dp(this, 8.0f);
        patch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                patch();
            }
        });
        patchCard.addView(patch, pblp);
        this.body.addView(patchCard, plp);

        output = Ui.text(this, getString(R.string.hex_idle), 10.0f, Ui.muted(), false);
        output.setTypeface(Typeface.MONOSPACE);
        output.setTextIsSelectable(true);
        LinearLayout outCard = Ui.card(this);
        LinearLayout.LayoutParams olp = Ui.lp(-1, -2);
        olp.topMargin = Ui.dp(this, 12.0f);
        outCard.addView(output);
        this.body.addView(outCard, olp);
    }

    private EditText field(String hint, String value) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setText(value);
        field.setHintTextColor(Ui.muted());
        field.setTextColor(Ui.text());
        field.setTextSize(12.0f);
        field.setTypeface(Typeface.MONOSPACE);
        field.setSingleLine(true);
        field.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        field.setTextDirection(View.TEXT_DIRECTION_LTR);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setBackground(Ui.round(Ui.surface2(), Ui.dp(this, 8.0f)));
        int pad = Ui.dp(this, 9.0f);
        field.setPadding(pad, pad, pad, pad);
        return field;
    }

    private boolean ready() {
        if (input == null || !input.isFile()) {
            toast(getString(R.string.hex_need_file));
            return false;
        }
        return true;
    }

    private void dump() {
        if (!ready()) return;
        try {
            long offset = Long.parseLong(number(offsetField), 16);
            int length = Integer.parseInt(number(lengthField));
            final File target = input;
            output.setText(getString(R.string.hex_running));
            io.execute(new Runnable() {
                @Override
                public void run() {
                    String text;
                    try {
                        text = HexEdit.dump(target, offset, length);
                    } catch (Throwable t) {
                        text = getString(R.string.hex_failed, String.valueOf(t));
                    }
                    show(text);
                }
            });
        } catch (Throwable t) {
            toast(getString(R.string.hex_invalid_number));
        }
    }

    private void search() {
        if (!ready()) return;
        final byte[] pattern;
        try {
            pattern = HexEdit.parseHex(patternField.getText().toString());
        } catch (Throwable t) {
            toast(getString(R.string.hex_invalid_hex));
            return;
        }
        final File target = input;
        output.setText(getString(R.string.hex_running));
        io.execute(new Runnable() {
            @Override
            public void run() {
                String text;
                try {
                    long[] hits = HexEdit.find(target, pattern, 200);
                    StringBuilder sb = new StringBuilder();
                    sb.append(getString(R.string.hex_hits, hits.length, HexEdit.hex(pattern))).append("\n\n");
                    for (long hit : hits) {
                        sb.append(String.format(Locale.US, "0x%08x", hit)).append('\n');
                    }
                    if (hits.length == 0) sb.append(getString(R.string.hex_no_hits)).append('\n');
                    text = sb.toString();
                    LogManager.i(getString(R.string.hex_search_log, target.getName(),
                            HexEdit.hex(pattern), hits.length));
                } catch (Throwable t) {
                    text = getString(R.string.hex_failed, String.valueOf(t));
                }
                show(text);
            }
        });
    }

    private void patch() {
        if (!ready()) return;
        final long offset;
        final byte[] replacement;
        try {
            offset = Long.parseLong(number(patchOffsetField), 16);
            replacement = HexEdit.parseHex(replacementField.getText().toString());
        } catch (Throwable t) {
            toast(getString(R.string.hex_invalid_patch));
            return;
        }
        final File target = input;
        output.setText(getString(R.string.hex_running));
        io.execute(new Runnable() {
            @Override
            public void run() {
                String text;
                try {
                    HexEdit.patch(target, offset, replacement);
                    text = getString(R.string.hex_patched, replacement.length,
                            Long.toHexString(offset), new File(target.getParentFile(),
                                    target.getName() + ".bak").getAbsolutePath());
                    LogManager.s(getString(R.string.hex_patch_log, target.getName(),
                            Long.toHexString(offset), replacement.length));
                } catch (Throwable t) {
                    text = getString(R.string.hex_failed, String.valueOf(t));
                }
                show(text);
            }
        });
    }

    private void show(final String text) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (isFinishing()) return;
                output.setText(text);
                toast(getString(R.string.hex_done));
            }
        });
    }

    private static String number(EditText field) {
        String value = field.getText().toString().trim().toLowerCase(Locale.US);
        if (value.startsWith("0x")) value = value.substring(2);
        return value;
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_PICK || result != RESULT_OK || data == null) return;
        String path = data.getStringExtra(ConversionService.EXTRA_PATH);
        if (path == null) return;
        input = new File(path);
        pathLabel.setText(input.getAbsolutePath());
        LogManager.i(getString(R.string.log_file_selected, input.getName(),
                String.valueOf(input.length())));
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }
}
