package com.ramyelbanna.juzoor;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.engine.CodeTheme;
import com.ramyelbanna.juzoor.engine.ConversionResult;
import com.ramyelbanna.juzoor.engine.Mapping;
import com.ramyelbanna.juzoor.engine.ZipUtil;
import com.ramyelbanna.juzoor.ui.CodeEditText;
import com.ramyelbanna.juzoor.ui.Ui;

import java.io.File;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 5.0.0 offline code editor.
 *
 * <p>The editor is a single {@link CodeEditText}: a monospace text surface with
 * a synchronized line-number gutter, pinch-to-zoom and the selected Dracula /
 * Monokai / Solarized palette.  Find &amp; replace supports plain text and
 * regular expressions, edits are auto-saved after a short idle period, and a
 * sidecar {@code mapping.txt} can still be applied to the whole project.</p>
 */
public class CodeEditorActivity extends BaseActivity {

    public static final String EXTRA_FILE = "file";
    public static final String EXTRA_PROJECT = "project";
    /** Shared-element name supplied by the project tree (5.1.0). */
    public static final String EXTRA_TRANSITION = "transition";
    private static final int REQ_MAPPING = 91;

    private File project;
    private File file;
    private CodeEditText editor;
    private TextView path;
    private TextView status;
    private TextView save;
    private TextView regexChip;
    private LinearLayout findBar;
    private EditText findField;
    private EditText replaceField;
    private CodeTheme.Palette palette = CodeTheme.palette(CodeTheme.DRACULA);
    private boolean regex;
    private boolean loading;
    private boolean dirty;
    private String transitionName;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable highlightTask = new Runnable() {
        @Override
        public void run() {
            highlight();
        }
    };
    private final Runnable autoSaveTask = new Runnable() {
        @Override
        public void run() {
            if (dirty) save(true);
        }
    };

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        String filePath = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_FILE);
        transitionName = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_TRANSITION);
        String projectPath = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_PROJECT);
        if (projectPath == null && ConversionService.getLastResult() != null
                && ConversionService.getLastResult().outputDir != null) {
            projectPath = ConversionService.getLastResult().outputDir.getAbsolutePath();
        }
        this.project = projectPath == null ? null : new File(projectPath);
        this.file = filePath == null ? null : new File(filePath);
        buildUi();
    }

    private void buildUi() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.bg());
        int pad = Ui.dp(this, 14.0f);
        root.setPadding(pad, Ui.dp(this, 12.0f), pad, pad);

        LinearLayout bar = Ui.row(this);
        TextView back = Ui.text(this, "‹", 30.0f, Ui.GOLD, true);
        back.setPadding(Ui.dp(this, 4.0f), 0, Ui.dp(this, 12.0f), 0);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                saveIfDirty();
                finish();
            }
        });
        bar.addView(back);
        bar.addView(Ui.text(this, getString(R.string.code_title), 17.0f, Ui.text(), true),
                Ui.lp(0, -2, 1.0f));
        TextView find = Ui.chip(this, getString(R.string.editor_find), Ui.GOLD);
        find.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 6.0f),
                Ui.dp(this, 12.0f), Ui.dp(this, 6.0f));
        find.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                toggleFind();
            }
        });
        bar.addView(find);
        this.save = Ui.chip(this, getString(R.string.common_save), Ui.GOLD);
        this.save.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 6.0f),
                Ui.dp(this, 12.0f), Ui.dp(this, 6.0f));
        LinearLayout.LayoutParams slp = Ui.lp(-2, -2);
        slp.setMarginStart(Ui.dp(this, 6.0f));
        this.save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                save(false);
            }
        });
        bar.addView(this.save, slp);
        root.addView(bar);

        this.path = Ui.text(this, file == null ? "" : file.getAbsolutePath(), 10.0f, Ui.GOLD, false);
        this.path.setPadding(0, Ui.dp(this, 4.0f), 0, Ui.dp(this, 6.0f));
        this.path.setSingleLine(true);
        this.path.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        root.addView(this.path);

        this.findBar = buildFindBar();
        this.findBar.setVisibility(View.GONE);
        root.addView(this.findBar);

        this.palette = CodeTheme.palette(Prefs.codeTheme());
        this.editor = new CodeEditText(this);
        this.editor.setTextColor(palette.text);
        this.editor.setHintTextColor(palette.comment);
        this.editor.setCodeTypeface(Prefs.editorFontFamily());
        this.editor.setBaseTextSize(Prefs.editorFontSize());
        this.editor.setLineNumbersEnabled(Prefs.editorLineNumbers());
        this.editor.setGutterColors(palette.background, palette.comment);
        this.editor.setGravity(Gravity.TOP | Gravity.START);
        this.editor.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        this.editor.setBackgroundColor(palette.background);
        this.editor.setHorizontallyScrolling(!Prefs.editorWordWrap());
        if (transitionName != null) this.editor.setTransitionName(transitionName);
        this.editor.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (loading) return;
                dirty = true;
                if (status != null) status.setText(getString(R.string.editor_unsaved));
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (loading) return;
                ui.removeCallbacks(highlightTask);
                ui.postDelayed(highlightTask, 120L);
                ui.removeCallbacks(autoSaveTask);
                ui.postDelayed(autoSaveTask, 1800L);
            }
        });
        root.addView(this.editor, Ui.lp(-1, 0, 1.0f));

        this.status = Ui.text(this, "", 11.0f, Ui.muted(), false);
        this.status.setPadding(0, Ui.dp(this, 4.0f), 0, Ui.dp(this, 4.0f));
        root.addView(this.status);

        LinearLayout actions = Ui.row(this);
        TextView reload = Ui.button(this, getString(R.string.editor_reload), false);
        reload.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                load();
            }
        });
        actions.addView(reload, Ui.lp(0, -2, 1.0f));
        TextView tree = Ui.button(this, getString(R.string.tree_title), false);
        LinearLayout.LayoutParams tlp = Ui.lp(0, -2, 1.0f);
        tlp.setMarginStart(Ui.dp(this, 8.0f));
        tree.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent intent = new Intent(CodeEditorActivity.this, ProjectTreeActivity.class);
                if (project != null) intent.putExtra(ProjectTreeActivity.EXTRA_PROJECT, project.getAbsolutePath());
                startActivity(intent);
            }
        });
        actions.addView(tree, tlp);
        root.addView(actions);

        if (project != null && project.isDirectory()) {
            TextView mapping = Ui.button(this, getString(R.string.code_mapping), false);
            LinearLayout.LayoutParams mlp = Ui.lp(-1, -2);
            mlp.topMargin = Ui.dp(this, 8.0f);
            mapping.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    pickMapping();
                }
            });
            root.addView(mapping, mlp);
        }

        setContentView(root);
        load();
    }

    private LinearLayout buildFindBar() {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 10.0f),
                Ui.dp(this, 10.0f), Ui.dp(this, 10.0f));
        LinearLayout.LayoutParams clp = Ui.lp(-1, -2);
        clp.topMargin = Ui.dp(this, 6.0f);
        card.setLayoutParams(clp);

        this.findField = new EditText(this);
        this.findField.setSingleLine(true);
        this.findField.setTextSize(12.0f);
        this.findField.setHint(getString(R.string.editor_find_hint));
        this.findField.setTextColor(Ui.text());
        this.findField.setHintTextColor(Ui.muted());
        this.findField.setInputType(InputType.TYPE_CLASS_TEXT);
        card.addView(this.findField, Ui.lp(-1, -2));

        this.replaceField = new EditText(this);
        this.replaceField.setSingleLine(true);
        this.replaceField.setTextSize(12.0f);
        this.replaceField.setHint(getString(R.string.editor_replace_hint));
        this.replaceField.setTextColor(Ui.text());
        this.replaceField.setHintTextColor(Ui.muted());
        this.replaceField.setInputType(InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams rlp = Ui.lp(-1, -2);
        rlp.topMargin = Ui.dp(this, 6.0f);
        card.addView(this.replaceField, rlp);

        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        TextView next = Ui.chip(this, getString(R.string.editor_find_next), Ui.GOLD);
        next.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                findNext();
            }
        });
        row.addView(next);
        TextView replace = Ui.chip(this, getString(R.string.editor_replace), Ui.GOLD);
        LinearLayout.LayoutParams lp = Ui.lp(-2, -2);
        lp.setMarginStart(Ui.dp(this, 6.0f));
        replace.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                replaceCurrent();
            }
        });
        row.addView(replace, lp);
        TextView all = Ui.chip(this, getString(R.string.editor_replace_all), Ui.GOLD);
        LinearLayout.LayoutParams alp = Ui.lp(-2, -2);
        alp.setMarginStart(Ui.dp(this, 6.0f));
        all.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                replaceAll();
            }
        });
        row.addView(all, alp);
        this.regexChip = Ui.chip(this, ".*", regex ? Ui.GOLD : Ui.muted());
        LinearLayout.LayoutParams xlp = Ui.lp(-2, -2);
        xlp.setMarginStart(Ui.dp(this, 6.0f));
        this.regexChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                regex = !regex;
                regexChip.setTextColor(regex ? Ui.GOLD : Ui.muted());
                LogManager.i(getString(R.string.editor_regex_log, String.valueOf(regex)));
                toast(getString(regex ? R.string.editor_regex_on : R.string.editor_regex_off));
            }
        });
        row.addView(this.regexChip, xlp);
        card.addView(row);
        return card;
    }

    private void toggleFind() {
        if (findBar == null) return;
        boolean show = findBar.getVisibility() != View.VISIBLE;
        findBar.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            findField.requestFocus();
            if (editor != null && editor.getSelectionStart() != editor.getSelectionEnd()) {
                findField.setText(editor.getText().subSequence(
                        editor.getSelectionStart(), editor.getSelectionEnd()));
            }
        }
    }

    private void load() {
        if (file == null || !file.isFile()) {
            this.path.setText(getString(R.string.editor_missing));
            if (editor != null) {
                loading = true;
                this.editor.setText("");
                loading = false;
                dirty = false;
                this.status.setText(getString(R.string.editor_missing));
            }
            return;
        }
        this.path.setText(file.getAbsolutePath());
        if (isBinary()) {
            loading = true;
            this.editor.setText(getString(R.string.code_binary));
            loading = false;
            this.editor.setEnabled(false);
            this.save.setEnabled(false);
            this.status.setText(getString(R.string.code_binary));
            return;
        }
        try {
            byte[] data = ZipUtil.readFile(file);
            String text = new String(data, "UTF-8");
            loading = true;
            this.editor.setEnabled(true);
            this.save.setEnabled(true);
            this.editor.setText(text);
            this.editor.setSelection(0);
            loading = false;
            dirty = false;
            this.status.setText(getString(R.string.code_lines, countLines(text))
                    + " · " + getString(R.string.editor_autosave));
            highlight();
        } catch (Throwable t) {
            loading = false;
            this.editor.setText(getString(R.string.err_generic, String.valueOf(t)));
            LogManager.e("Editor read failed: " + t);
        }
    }

    private void saveIfDirty() {
        if (dirty) save(true);
    }

    private void save(boolean auto) {
        if (file == null || !file.isFile() || isBinary()) return;
        try {
            String text = editor.getText().toString();
            ZipUtil.writeFile(file, text);
            dirty = false;
            String message = auto ? getString(R.string.editor_autosaved)
                    : getString(R.string.editor_saved);
            this.status.setText(message + " · " + getString(R.string.code_lines, countLines(text)));
            if (!auto) toast(message);
            Log.i("Editor", "File saved: " + file.getAbsolutePath());
            LogManager.i("File saved: " + file.getAbsolutePath());
        } catch (Throwable t) {
            toast(getString(R.string.err_save));
            LogManager.e("Editor save failed: " + t);
        }
    }

    private boolean isBinary() {
        if (file == null) return true;
        String n = file.getName().toLowerCase(java.util.Locale.US);
        return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg")
                || n.endsWith(".webp") || n.endsWith(".gif") || n.endsWith(".ttf")
                || n.endsWith(".otf") || n.endsWith(".woff") || n.endsWith(".woff2")
                || n.endsWith(".so") || n.endsWith(".dex") || n.endsWith(".arsc")
                || n.endsWith(".apk") || n.endsWith(".zip") || n.endsWith(".jar")
                || n.endsWith(".aar") || n.endsWith(".mp3") || n.endsWith(".mp4")
                || n.endsWith(".wav") || n.endsWith(".ogg") || n.endsWith(".p12")
                || n.endsWith(".jks") || n.endsWith(".keystore");
    }

    private void pickMapping() {
        saveIfDirty();
        Intent intent = new Intent(this, FileBrowserActivity.class);
        intent.putExtra("pick", true);
        intent.putExtra("all", true);
        startActivityForResult(intent, REQ_MAPPING);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_MAPPING || result != RESULT_OK || data == null) return;
        String path = data.getStringExtra(ConversionService.EXTRA_PATH);
        if (path == null) return;
        final File mapping = new File(path);
        this.status.setText(getString(R.string.code_mapping_running));
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Mapping.Result r = Mapping.apply(project, mapping, null);
                String zipError = null;
                if (r.error == null) {
                    try {
                        ConversionResult last = ConversionService.getLastResult();
                        File zip = last != null && last.zipFile != null ? last.zipFile
                                : new File(project.getParentFile(), project.getName() + "-source.zip");
                        ZipUtil.zipDirectory(project, zip);
                    } catch (Throwable t) {
                        zipError = String.valueOf(t);
                    }
                }
                final String zerr = zipError;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        status.setText(r.error != null ? r.error
                                : getString(R.string.code_mapping_done, r.line())
                                + (zerr == null ? "" : " · ZIP: " + zerr));
                        if (r.error == null) load();
                    }
                });
            }
        }, "juzoor-mapping").start();
    }

    /* ------------------------------------------------- find and replace */

    private Pattern pattern(String query) {
        if (query == null || query.isEmpty()) return null;
        try {
            return regex ? Pattern.compile(query)
                    : Pattern.compile(Pattern.quote(query));
        } catch (PatternSyntaxException e) {
            toast(getString(R.string.editor_regex_invalid, e.getDescription()));
            return null;
        }
    }

    private void findNext() {
        String text = editor.getText().toString();
        Pattern p = pattern(findField.getText().toString());
        if (p == null) return;
        Matcher m = p.matcher(text);
        int from = Math.max(0, editor.getSelectionEnd());
        boolean found = from < text.length() && m.find(from);
        if (!found) {
            m.reset();
            found = m.find();
        }
        if (!found) {
            toast(getString(R.string.editor_no_match));
            return;
        }
        editor.requestFocus();
        editor.setSelection(m.start(), m.end());
        status.setText(getString(R.string.editor_match, m.start(), m.end()));
    }

    private void replaceCurrent() {
        String text = editor.getText().toString();
        Pattern p = pattern(findField.getText().toString());
        if (p == null) return;
        int start = editor.getSelectionStart();
        int end = editor.getSelectionEnd();
        if (start < 0 || end < start) {
            findNext();
            return;
        }
        String selected = text.substring(start, end);
        Matcher m = p.matcher(selected);
        if (!m.matches()) {
            findNext();
            return;
        }
        String replacement = replacementRaw(m);
        editor.getText().replace(start, end, replacement);
        editor.setSelection(start + replacement.length());
        status.setText(getString(R.string.editor_replaced_one));
    }

    private void replaceAll() {
        String text = editor.getText().toString();
        Pattern p = pattern(findField.getText().toString());
        if (p == null) return;
        Matcher m = p.matcher(text);
        // StringBuffer keeps the API-1 appendReplacement/appendTail overloads;
        // the StringBuilder variants only exist on newer Android releases and
        // would crash on API 26-33 despite compiling against SDK 35.
        StringBuffer out = new StringBuffer(text.length());
        int count = 0;
        try {
            while (m.find()) {
                m.appendReplacement(out, replacement(m));
                count++;
            }
            m.appendTail(out);
        } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
            // A '$' that is not a valid group reference (for example "$" or
            // "$9") makes appendReplacement throw. Leave the text untouched
            // and explain the invalid replacement instead of crashing.
            toast(getString(R.string.editor_regex_invalid, e.getMessage()));
            return;
        }
        if (count == 0) {
            toast(getString(R.string.editor_no_match));
            return;
        }
        loading = true;
        editor.setText(out.toString());
        loading = false;
        dirty = true;
        status.setText(getString(R.string.editor_replaced_all, count));
        LogManager.i(getString(R.string.editor_replaced_all, count));
        ui.post(highlightTask);
        ui.removeCallbacks(autoSaveTask);
        ui.postDelayed(autoSaveTask, 300L);
    }

    /** Regex mode keeps $1 groups; literal mode treats $ and \\ verbatim. */
    private String replacementRaw(Matcher m) {
        String value = replaceField.getText().toString();
        if (!regex) return value;
        try {
            return m.replaceFirst(value);
        } catch (Throwable t) {
            return value;
        }
    }

    /** Replacement string safe for {@link Matcher#appendReplacement}. */
    private String replacement(Matcher m) {
        String value = replaceField.getText().toString();
        // appendReplacement expands $1 itself in regex mode; a literal
        // replacement must be quoted so $ and \\ are not interpreted.
        return regex ? value : Matcher.quoteReplacement(value);
    }

    /* --------------------------------------------------------- highlighting */

    private static final Pattern KEYWORDS = Pattern.compile(
            "\\b(package|import|class|interface|enum|extends|implements|public|private|protected|static|final|void|return|new|if|else|for|while|do|switch|case|break|continue|try|catch|finally|throw|throws|int|long|boolean|float|double|char|byte|short|null|true|false|this|super|fun|val|var|object|when|is|as|in|out|override|open|data|sealed|suspend|inline|internal|companion|const|lateinit|by|where|package|typealias|reified|inline|annotation|synchronized|volatile|transient|native|abstract|instanceof|assert|goto|const)\\b");
    private static final Pattern NUMBERS = Pattern.compile("\\b(0x[0-9a-fA-F]+|\\d+(\\.\\d+)?[fFdDlL]?)\\b");
    private static final Pattern ANNOTATION = Pattern.compile("@[A-Za-z_][A-Za-z0-9_.]*");
    private static final Pattern XML_TAG = Pattern.compile("</?[A-Za-z_][A-Za-z0-9_.:-]*|/?>");
    private static final Pattern STRING = Pattern.compile("\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'");
    private static final Pattern COMMENT = Pattern.compile("//[^\\n]*|/\\*[\\s\\S]*?\\*/|<!--[\\s\\S]*?-->");
    private static final Pattern SMALI = Pattern.compile(
            "^\\s*\\.[a-zA-Z-]+|\\b(invoke-[a-z/-]+|const(?:/[a-z0-9]+)?|move(?:-[a-z/-]+)?|if-[a-z]+|goto(?:/[a-z0-9]+)?|return(?:-[a-z]+)?|new-[a-z]+|iget(?:-[a-z/-]+)?|iput(?:-[a-z/-]+)?|sget(?:-[a-z/-]+)?|sput(?:-[a-z/-]+)?|check-cast|instance-of|monitor-[a-z]+|throw|filled-new-array(?:/range)?|packed-switch|sparse-switch|array-length|aget(?:-[a-z]+)?|aput(?:-[a-z]+)?)\\b",
            Pattern.MULTILINE);

    private void highlight() {
        if (editor == null) return;
        Editable e = editor.getText();
        if (e == null) return;
        SyntaxSpan[] old = e.getSpans(0, e.length(), SyntaxSpan.class);
        for (SyntaxSpan span : old) e.removeSpan(span);
        // 5.1.0 - the Settings toggle can disable highlighting entirely.
        if (!Prefs.editorSyntax()) return;
        String text = e.toString();
        if (text.length() > 400 * 1024) return;
        String lower = text.toLowerCase(java.util.Locale.US);
        String fileName = file == null ? "" : file.getName().toLowerCase(java.util.Locale.US);
        CodeTheme.Palette colors = palette == null
                ? CodeTheme.palette(CodeTheme.DRACULA) : palette;
        if (lower.contains("<?xml") || fileName.endsWith(".xml")) {
            paint(e, XML_TAG, colors.tag, text);
            paint(e, STRING, colors.string, text);
            paint(e, COMMENT, colors.comment, text);
            return;
        }
        if (fileName.endsWith(".smali")) {
            paint(e, SMALI, colors.keyword, text);
            paint(e, ANNOTATION, colors.keyword, text);
            paint(e, NUMBERS, colors.number, text);
            paint(e, STRING, colors.string, text);
            paint(e, COMMENT, colors.comment, text);
            return;
        }
        paint(e, KEYWORDS, colors.keyword, text);
        paint(e, ANNOTATION, colors.keyword, text);
        paint(e, NUMBERS, colors.number, text);
        paint(e, STRING, colors.string, text);
        paint(e, COMMENT, colors.comment, text);
    }

    private static void paint(Editable e, Pattern p, int color, String text) {
        Matcher m = p.matcher(text);
        while (m.find()) {
            if (m.end() > m.start()) {
                e.setSpan(new SyntaxSpan(color), m.start(), m.end(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }

    private static final class SyntaxSpan extends ForegroundColorSpan {
        SyntaxSpan(int color) {
            super(color);
        }
    }

    private static int countLines(String s) {
        int n = 1;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == '\n') n++;
        return n;
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (dirty) save(true);
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacks(highlightTask);
        ui.removeCallbacks(autoSaveTask);
        super.onDestroy();
    }
}
