package com.ramyelbanna.juzoor;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ramyelbanna.juzoor.core.KeystoreUtil;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.engine.BinaryXml;
import com.ramyelbanna.juzoor.engine.Repackager;
import com.ramyelbanna.juzoor.ui.Ui;

import java.io.File;
import java.io.InputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 5.1.0 dynamic manifest editor.
 *
 * <p>The user selects an APK and flips the three flags that matter for local
 * analysis.  The binary AXML is patched by {@link Repackager}, the archive is
 * rebuilt and signed with the bundled local key.  The current values are read
 * from the decoded manifest so the switches are never blind.</p>
 */
public class ManifestEditorActivity extends BaseActivity {

    private static final int REQ_APK = 5201;

    private interface Cb {
        void on(boolean value);
    }

    private File input;
    private boolean debuggable;
    private boolean backup;
    private boolean cleartext;
    private TextView pathLabel;
    private TextView currentLabel;
    private TextView status;
    private TextView runButton;
    private boolean busy;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        buildUi();
    }

    private void buildUi() {
        this.body.removeAllViews();
        topBar(getString(R.string.manifest_editor_title), true);

        LinearLayout intro = Ui.card(this);
        intro.addView(Ui.text(this, getString(R.string.manifest_editor_sub), 13.0f, Ui.muted(), false));
        intro.addView(Ui.text(this, getString(R.string.settings_offline_badge), 11.0f, Ui.GOLD, true));
        this.body.addView(intro, Ui.lp(-1, -2));

        TextView pick = Ui.button(this, getString(R.string.manifest_editor_pick), true);
        LinearLayout.LayoutParams plp = Ui.lp(-1, -2);
        plp.topMargin = Ui.dp(this, 12.0f);
        pick.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent intent = new Intent(ManifestEditorActivity.this, FileBrowserActivity.class);
                intent.putExtra("pick", true);
                intent.putExtra("filter", "apk");
                startActivityForResult(intent, REQ_APK);
            }
        });
        this.body.addView(pick, plp);

        LinearLayout current = Ui.card(this);
        LinearLayout.LayoutParams clp = Ui.lp(-1, -2);
        clp.topMargin = Ui.dp(this, 10.0f);
        current.addView(Ui.text(this, getString(R.string.manifest_editor_input), 11.0f, Ui.GOLD, true));
        pathLabel = Ui.text(this, "—", 11.0f, Ui.muted(), false);
        pathLabel.setSingleLine(true);
        pathLabel.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        current.addView(pathLabel);
        current.addView(Ui.text(this, getString(R.string.manifest_editor_current), 11.0f, Ui.GOLD, true));
        currentLabel = Ui.text(this, "—", 12.0f, Ui.text(), false);
        currentLabel.setTextIsSelectable(true);
        current.addView(currentLabel);
        this.body.addView(current, clp);

        toggle(getString(R.string.manifest_editor_debuggable),
                getString(R.string.manifest_editor_debuggable_d), debuggable, new Cb() {
                    @Override
                    public void on(boolean value) {
                        debuggable = value;
                    }
                });
        toggle(getString(R.string.manifest_editor_backup),
                getString(R.string.manifest_editor_backup_d), backup, new Cb() {
                    @Override
                    public void on(boolean value) {
                        backup = value;
                    }
                });
        toggle(getString(R.string.manifest_editor_cleartext),
                getString(R.string.manifest_editor_cleartext_d), cleartext, new Cb() {
                    @Override
                    public void on(boolean value) {
                        cleartext = value;
                    }
                });

        runButton = Ui.button(this, getString(R.string.manifest_editor_build), true);
        LinearLayout.LayoutParams rlp = Ui.lp(-1, -2);
        rlp.topMargin = Ui.dp(this, 16.0f);
        runButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                rebuild();
            }
        });
        this.body.addView(runButton, rlp);

        status = Ui.text(this, "", 12.0f, Ui.GOLD, false);
        status.setPadding(0, Ui.dp(this, 10.0f), 0, 0);
        this.body.addView(status);
    }

    private void toggle(String label, String description, boolean value, final Cb cb) {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 8.0f);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, label, 14.0f, Ui.text(), false), Ui.lp(0, -2, 1.0f));
        final boolean[] state = {value};
        final TextView chip = Ui.chip(this, getString(value ? R.string.settings_on : R.string.settings_off),
                value ? Ui.SUCCESS : Ui.muted());
        row.addView(chip);
        card.addView(row);
        card.addView(Ui.text(this, description, 11.0f, Ui.muted(), false));
        card.setClickable(true);
        Ui.ripple(card, 0);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                state[0] = !state[0];
                chip.setText(getString(state[0] ? R.string.settings_on : R.string.settings_off));
                chip.setTextColor(state[0] ? Ui.SUCCESS : Ui.muted());
                cb.on(state[0]);
            }
        });
        this.body.addView(card, lp);
    }

    private void rebuild() {
        if (busy) return;
        if (input == null || !input.isFile()) {
            toast(getString(R.string.manifest_editor_need));
            return;
        }
        if (!debuggable && !backup && !cleartext) {
            toast(getString(R.string.manifest_editor_need_flag));
            return;
        }
        LicenseGate.require(this, getString(R.string.manifest_editor_title), new Runnable() {
            @Override
            public void run() {
                execute();
            }
        });
    }

    private void execute() {
        busy = true;
        runButton.setEnabled(false);
        status.setText(getString(R.string.manifest_editor_running));
        LogManager.i(getString(R.string.manifest_editor_running));
        final File apk = input;
        new Thread(new Runnable() {
            @Override
            public void run() {
                Repackager.Options options = new Repackager.Options();
                options.v1 = Prefs.signV1();
                options.v2 = Prefs.signV2();
                options.v3 = Prefs.signV3();
                options.minSdk = 26;
                options.patchDebuggable = debuggable;
                options.patchBackup = backup;
                options.patchCleartext = cleartext;
                options.keystore = KeystoreUtil.defaultKeystore(ManifestEditorActivity.this);
                options.storePass = KeystoreUtil.PASSWORD;
                options.keyPass = KeystoreUtil.PASSWORD;
                options.alias = KeystoreUtil.ALIAS;
                File base = getExternalFilesDir(null);
                if (base == null) base = getCacheDir();
                File dir = new File(base, "premium");
                dir.mkdirs();
                File output = new File(dir, "manifest-" + System.currentTimeMillis() + ".apk");
                final Repackager.Result result = Repackager.run(apk, output, options, null);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        busy = false;
                        runButton.setEnabled(true);
                        if (result.success) {
                            String detail = result.manifestFlagsPatched == 0
                                    ? getString(R.string.manifest_editor_no_flags) + " · " + result.summary()
                                    : result.summary();
                            status.setText(getString(R.string.manifest_editor_done,
                                    result.output.getAbsolutePath(), detail));
                            toast(getString(R.string.manifest_editor_done,
                                    result.output.getName(), detail));
                            LogManager.s(getString(R.string.manifest_editor_done,
                                    result.output.getAbsolutePath(), detail));
                        } else {
                            status.setText(getString(R.string.manifest_editor_failed, result.error));
                            toast(getString(R.string.manifest_editor_failed, result.error));
                            LogManager.e(getString(R.string.manifest_editor_failed, result.error));
                        }
                    }
                });
            }
        }, "juzoor-manifest").start();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_APK || result != RESULT_OK || data == null) return;
        String path = data.getStringExtra(ConversionService.EXTRA_PATH);
        if (path == null) return;
        input = new File(path);
        pathLabel.setText(input.getAbsolutePath());
        currentLabel.setText(readCurrent(input));
        LogManager.i(getString(R.string.log_file_selected, input.getName(),
                String.valueOf(input.length())));
    }

    private String readCurrent(File apk) {
        try {
            ZipFile zip = new ZipFile(apk);
            try {
                ZipEntry entry = zip.getEntry("AndroidManifest.xml");
                if (entry == null) return getString(R.string.manifest_editor_missing);
                InputStream in = zip.getInputStream(entry);
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                in.close();
                String xml = BinaryXml.decode(out.toByteArray());
                return getString(R.string.manifest_editor_debuggable_label) + ": "
                        + value(xml, "debuggable") + "\n"
                        + getString(R.string.manifest_editor_backup_label) + ": "
                        + value(xml, "allowBackup") + "\n"
                        + getString(R.string.manifest_editor_cleartext_label) + ": "
                        + value(xml, "usesCleartextTraffic");
            } finally {
                zip.close();
            }
        } catch (Throwable t) {
            return getString(R.string.manifest_editor_failed, String.valueOf(t));
        }
    }

    private String value(String xml, String name) {
        Matcher m = Pattern.compile("android:" + name + "\\s*=\\s*\"([^\"]*)\"")
                .matcher(xml == null ? "" : xml);
        return m.find() ? m.group(1) : getString(R.string.manifest_editor_not_set);
    }
}
