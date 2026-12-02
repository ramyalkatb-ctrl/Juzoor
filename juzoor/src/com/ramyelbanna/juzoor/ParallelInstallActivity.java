package com.ramyelbanna.juzoor;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ramyelbanna.juzoor.core.JuzoorFiles;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.engine.ApkInstaller;
import com.ramyelbanna.juzoor.engine.LogSink;
import com.ramyelbanna.juzoor.engine.PatchSafety;
import com.ramyelbanna.juzoor.engine.SideBySide;
import com.ramyelbanna.juzoor.ui.Anim;
import com.ramyelbanna.juzoor.ui.BottomNav;
import com.ramyelbanna.juzoor.ui.Ui;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Juzoor 5.9.0 - the side-by-side installation screen.
 *
 * <p>It is the bridge between a patched APK and a working install. The screen
 * analyzes the target, shows the exact package/signature/split references,
 * edits the clone package, builds a signed APK set and either opens Android's
 * installer or uses root's silent {@code pm install}. The "replace with data
 * kept" transaction is available when root is present.</p>
 */
public class ParallelInstallActivity extends BaseActivity {

    public static final String EXTRA_PATH = "parallel_path";
    public static final String EXTRA_SPLITS = "parallel_splits";
    public static final String EXTRA_PACKAGE = "parallel_package";
    public static final String EXTRA_AUTO = "parallel_auto";
    private static final int REQ_PICK = 5901;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private File base;
    private File originalBase;
    private String requestedPackage;
    private final List<File> splits = new ArrayList<>();
    private SideBySide.Inspection inspection;
    private SideBySide.CloneBuild built;
    private String clonePackage = "";
    private int mode = ApkInstaller.MODE_SIDE_BY_SIDE;
    private boolean autoRun;
    private boolean busy;

    private TextView targetLabel;
    private TextView status;
    private LinearLayout report;
    private EditText cloneField;
    private LinearLayout modeBox;
    private final TextView[] modeChips = new TextView[3];
    private TextView buildButton;
    private TextView installButton;
    private TextView shareButton;
    private final ApkInstaller.ResultListener installListener = new ApkInstaller.ResultListener() {
        @Override
        public void onInstallResult(final boolean success, final String message) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (isFinishing()) return;
                    busy = false;
                    setEnabled(true);
                    if (success) {
                        status.setText(getString(R.string.parallel_install_success));
                        toast(getString(R.string.parallel_install_success));
                        LogManager.s(getString(R.string.parallel_log_success,
                                inspection == null ? "" : inspection.packageName));
                    } else {
                        status.setText(getString(R.string.parallel_install_failed, message));
                        toast(getString(R.string.parallel_install_failed, message));
                        LogManager.e(getString(R.string.parallel_log_fail, message));
                    }
                }
            });
        }
    };

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        readIntent(getIntent());
        buildUi();
        if (base != null) {
            analyze();
        } else if (requestedPackage != null) {
            resolvePackage(requestedPackage);
        }
        Log.i("ParallelInstall", "Screen opened");
        LogManager.i(getString(R.string.parallel_log_open));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        readIntent(intent);
        if (base != null) analyze();
        else if (requestedPackage != null) resolvePackage(requestedPackage);
    }

    private void readIntent(Intent intent) {
        if (intent == null) return;
        String path = intent.getStringExtra(EXTRA_PATH);
        if (path == null) path = intent.getStringExtra(ConversionService.EXTRA_PATH);
        if (path != null && !path.isEmpty()) {
            base = new File(path);
            originalBase = base;
            splits.clear();
            String[] values = intent.getStringArrayExtra(EXTRA_SPLITS);
            if (values != null) {
                for (String value : values) {
                    if (value != null && !value.isEmpty()) splits.add(new File(value));
                }
            }
        } else {
            String pkg = intent.getStringExtra(EXTRA_PACKAGE);
            if (pkg != null && !pkg.isEmpty()) requestedPackage = pkg;
        }
        autoRun = intent.getBooleanExtra(EXTRA_AUTO, false);
    }

    @Override
    protected boolean bottomNav() {
        return true;
    }

    @Override
    protected int navSection() {
        return BottomNav.DEVICE;
    }

    @Override
    protected boolean showBackground() {
        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        ApkInstaller.addListener(installListener);
        String late = ApkInstaller.takeResultMessage();
        if (late != null) {
            if (late.startsWith("ok:")) {
                busy = false;
                setEnabled(true);
                status.setText(getString(R.string.parallel_install_success));
            } else {
                busy = false;
                setEnabled(true);
                String message = late.substring(Math.min(5, late.length()));
                status.setText(getString(R.string.parallel_install_failed, message));
            }
        }
    }

    @Override
    protected void onPause() {
        ApkInstaller.removeListener(installListener);
        super.onPause();
    }

    private void buildUi() {
        this.body.removeAllViews();
        topBar(getString(R.string.parallel_title), true);

        LinearLayout intro = Ui.card(this);
        LinearLayout.LayoutParams ilp = Ui.lp(-1, -2);
        ilp.topMargin = Ui.dp(this, 8.0f);
        intro.addView(Ui.text(this, getString(R.string.parallel_badge), 10.5f,
                Ui.NEON, true));
        intro.addView(Ui.text(this, getString(R.string.parallel_desc), 12.0f,
                Ui.muted(), false));
        this.body.addView(intro, ilp);

        LinearLayout targetCard = Ui.card(this);
        LinearLayout.LayoutParams tlp = Ui.lp(-1, -2);
        tlp.topMargin = Ui.dp(this, 10.0f);
        targetCard.addView(Ui.text(this, getString(R.string.parallel_target),
                11.0f, Ui.GOLD, true));
        targetLabel = Ui.text(this, base == null ? getString(R.string.parallel_no_file)
                : base.getAbsolutePath(), 11.0f, Ui.muted(), false);
        targetLabel.setTextIsSelectable(true);
        targetCard.addView(targetLabel, Ui.lp(-1, -2));
        TextView choose = Ui.button(this, getString(R.string.parallel_pick), false);
        LinearLayout.LayoutParams clp = Ui.lp(-1, -2);
        clp.topMargin = Ui.dp(this, 8.0f);
        choose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent intent = new Intent(ParallelInstallActivity.this,
                        FileBrowserActivity.class);
                intent.putExtra("pick", true);
                intent.putExtra("filter", "apk");
                startActivityForResult(intent, REQ_PICK);
            }
        });
        targetCard.addView(choose, clp);
        this.body.addView(targetCard, tlp);

        status = Ui.text(this, getString(R.string.parallel_analyzing), 11.0f,
                Ui.muted(), false);
        status.setTextIsSelectable(true);
        LinearLayout.LayoutParams slp = Ui.lp(-1, -2);
        slp.topMargin = Ui.dp(this, 8.0f);
        this.body.addView(status, slp);

        report = Ui.column(this);
        this.body.addView(report, Ui.lp(-1, -2));

        LinearLayout cloneCard = Ui.card(this);
        LinearLayout.LayoutParams clp2 = Ui.lp(-1, -2);
        clp2.topMargin = Ui.dp(this, 10.0f);
        cloneCard.addView(Ui.text(this, getString(R.string.parallel_clone_package),
                11.0f, Ui.GOLD, true));
        cloneField = new EditText(this);
        cloneField.setHint(getString(R.string.parallel_clone_hint));
        cloneField.setHintTextColor(Ui.muted());
        cloneField.setTextColor(Ui.text());
        cloneField.setTextSize(12.0f);
        cloneField.setSingleLine(true);
        cloneField.setInputType(InputType.TYPE_CLASS_TEXT);
        cloneField.setText(clonePackage);
        cloneCard.addView(cloneField, Ui.lp(-1, -2));
        cloneCard.addView(Ui.text(this, getString(R.string.parallel_clone_hint),
                10.5f, Ui.muted(), false));
        TextView regenerate = Ui.button(this, getString(R.string.parallel_regenerate),
                false);
        LinearLayout.LayoutParams rlp = Ui.lp(-1, -2);
        rlp.topMargin = Ui.dp(this, 8.0f);
        regenerate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (inspection == null) return;
                java.util.Set<String> taken = new java.util.HashSet<>();
                taken.add(inspection.packageName);
                String next = SideBySide.suggestClonePackage(inspection.packageName,
                        taken);
                if (!next.isEmpty()) {
                    clonePackage = next;
                    cloneField.setText(next);
                    Log.i("ParallelInstall", "Clone package regenerated: " + next);
                }
            }
        });
        cloneCard.addView(regenerate, rlp);
        this.body.addView(cloneCard, clp2);

        LinearLayout modeCard = Ui.card(this);
        LinearLayout.LayoutParams mlp = Ui.lp(-1, -2);
        mlp.topMargin = Ui.dp(this, 10.0f);
        modeCard.addView(Ui.text(this, getString(R.string.parallel_mode), 11.0f,
                Ui.GOLD, true));
        modeBox = Ui.column(this);
        modeBox.addView(modeRow(ApkInstaller.MODE_SIDE_BY_SIDE,
                getString(R.string.parallel_mode_side),
                getString(R.string.parallel_mode_side_note)));
        modeBox.addView(modeRow(ApkInstaller.MODE_REPLACE_KEEP_DATA,
                getString(R.string.parallel_mode_replace),
                getString(R.string.parallel_mode_replace_note)));
        modeBox.addView(modeRow(ApkInstaller.MODE_UPDATE,
                getString(R.string.parallel_mode_update),
                getString(R.string.parallel_mode_update_note)));
        modeCard.addView(modeBox);
        this.body.addView(modeCard, mlp);

        LinearLayout actions = Ui.row(this);
        LinearLayout.LayoutParams alp = Ui.lp(-1, -2);
        alp.topMargin = Ui.dp(this, 12.0f);
        buildButton = Ui.button(this, getString(R.string.parallel_build), false);
        buildButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                buildAndMaybeInstall(false);
            }
        });
        actions.addView(buildButton, Ui.lp(0, -2, 1.0f));
        installButton = Ui.button(this, getString(R.string.parallel_install), true);
        LinearLayout.LayoutParams ilp2 = Ui.lp(0, -2, 1.0f);
        ilp2.setMarginStart(Ui.dp(this, 8.0f));
        installButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                buildAndMaybeInstall(true);
            }
        });
        actions.addView(installButton, ilp2);
        this.body.addView(actions, alp);

        shareButton = Ui.button(this, getString(R.string.parallel_share), false);
        LinearLayout.LayoutParams shlp = Ui.lp(-1, -2);
        shlp.topMargin = Ui.dp(this, 8.0f);
        shareButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                shareBuilt();
            }
        });
        this.body.addView(shareButton, shlp);

        TextView analyze = Ui.button(this, getString(R.string.parallel_reanalyze), false);
        LinearLayout.LayoutParams anlp = Ui.lp(-1, -2);
        anlp.topMargin = Ui.dp(this, 8.0f);
        analyze.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                analyze();
            }
        });
        this.body.addView(analyze, anlp);
        setEnabled(true);
    }

    private LinearLayout modeRow(final int value, String label, String note) {
        LinearLayout card = Ui.column(this);
        card.setPadding(Ui.dp(this, 10.0f), Ui.dp(this, 10.0f),
                Ui.dp(this, 10.0f), Ui.dp(this, 10.0f));
        card.setBackground(Ui.stroke(Ui.surface2(), value == mode ? Ui.NEON : 0x30FFFFFF,
                Ui.dp(this, 12.0f), Ui.dp(this, 1.0f)));
        TextView title = Ui.text(this, label, 13.0f,
                value == mode ? Ui.NEON : Ui.text(), true);
        card.addView(title);
        card.addView(Ui.text(this, note, 10.5f, Ui.muted(), false));
        final TextView chip = title;
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                mode = value;
                refreshModes();
                Log.i("ParallelInstall", "Mode selected: " + value);
            }
        });
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 6.0f);
        card.setLayoutParams(lp);
        modeChips[value] = chip;
        return card;
    }

    private void refreshModes() {
        if (cloneField != null) {
            cloneField.setEnabled(mode == ApkInstaller.MODE_SIDE_BY_SIDE);
        }
        for (int i = 0; i < modeChips.length; i++) {
            TextView chip = modeChips[i];
            if (chip == null) continue;
            chip.setTextColor(i == mode ? Ui.NEON : Ui.text());
            View parent = (View) chip.getParent();
            parent.setBackground(Ui.stroke(Ui.surface2(),
                    i == mode ? Ui.NEON : 0x30FFFFFF,
                    Ui.dp(this, 12.0f), Ui.dp(this, 1.0f)));
        }
    }

    private void analyze() {
        if (base == null || !base.isFile()) {
            status.setText(getString(R.string.parallel_no_file));
            return;
        }
        status.setText(getString(R.string.parallel_analyzing));
        setEnabled(false);
        final File target = base;
        final File[] splitArray = splits.toArray(new File[0]);
        io.execute(new Runnable() {
            @Override
            public void run() {
                final SideBySide.Inspection result;
                try {
                    result = SideBySide.inspect(ParallelInstallActivity.this,
                            target, splitArray, clonePackage);
                } catch (final Throwable t) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing()) return;
                            status.setText(getString(R.string.parallel_analysis_failed,
                                    String.valueOf(t)));
                            setEnabled(true);
                        }
                    });
                    return;
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        inspection = result;
                        clonePackage = result.clonePackage;
                        if (cloneField != null) {
                            cloneField.setText(clonePackage);
                            cloneField.setEnabled(mode == ApkInstaller.MODE_SIDE_BY_SIDE);
                        }
                        status.setText(getString(R.string.parallel_log_analyze,
                                result.packageName));
                        renderAnalysis();
                        setEnabled(true);
                        Log.i("ParallelInstall", "Analyzed " + result.packageName
                                + " refs=" + result.dexRefs);
                        LogManager.i(getString(R.string.parallel_log_analyze,
                                result.packageName));
                        if (autoRun) {
                            autoRun = false;
                            buildAndMaybeInstall(true);
                        }
                    }
                });
            }
        });
    }

    private void renderAnalysis() {
        report.removeAllViews();
        if (inspection == null) return;
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams clp = Ui.lp(-1, -2);
        clp.topMargin = Ui.dp(this, 10.0f);
        card.addView(Ui.text(this, getString(R.string.parallel_analysis), 13.0f,
                Ui.GOLD, true));
        kv(card, getString(R.string.parallel_package), inspection.packageName);
        kv(card, getString(R.string.parallel_version),
                inspection.versionName + " (" + inspection.versionCode + ")");
        kv(card, getString(R.string.parallel_signature), inspection.shortSignature());
        kv(card, getString(R.string.parallel_sdk),
                inspection.minSdk + " → " + inspection.targetSdk);
        kv(card, getString(R.string.parallel_installed),
                inspection.installed
                        ? getString(R.string.parallel_installed_yes,
                        inspection.installedVersionName,
                        inspection.installedVersionCode)
                        : getString(R.string.parallel_installed_no));
        kv(card, getString(R.string.parallel_splits),
                getString(R.string.parallel_splits_value, inspection.splits.size()));
        kv(card, getString(R.string.parallel_abis),
                inspection.abis.isEmpty() ? "—" : join(inspection.abis));
        kv(card, getString(R.string.parallel_clone_package_short),
                inspection.clonePackage);
        kv(card, getString(R.string.parallel_refs),
                getString(R.string.parallel_refs_value, inspection.manifestRefs,
                        inspection.dexRefs, inspection.resourceRefs,
                        inspection.nativeRefs, inspection.assetRefs));
        if (inspection.installed) {
            addNote(card, getString(inspection.installedSignatureMatches
                    ? R.string.parallel_signature_matches
                    : R.string.parallel_signature_differs),
                    inspection.installedSignatureMatches ? Ui.SUCCESS : Ui.WARNING);
        }
        if (!inspection.splits.isEmpty()) {
            addNote(card, getString(inspection.mergeable
                    ? R.string.parallel_mergeable
                    : R.string.parallel_not_mergeable), Ui.INFO);
        }
        section(card, getString(R.string.parallel_blockers), localizedBlockers(),
                Ui.ERROR);
        section(card, getString(R.string.parallel_warnings), localizedWarnings(),
                Ui.WARNING);
        section(card, getString(R.string.parallel_notes), localizedNotes(), Ui.muted());
        report.addView(card, clp);
        Anim.enter(card, 1);
    }

    private List<String> localizedBlockers() {
        List<String> out = new ArrayList<>();
        if (inspection == null) return out;
        if (inspection.blockerNoPackage) out.add(getString(R.string.parallel_block_no_package));
        if (inspection.blockerSplit) out.add(getString(R.string.parallel_block_split));
        if (inspection.blockerCloneSame) out.add(getString(R.string.parallel_block_clone_same));
        if (inspection.blockerSharedUser) out.add(getString(
                R.string.parallel_block_shared_user, inspection.sharedUserId));
        if (inspection.blockerCloneSignature) out.add(getString(
                R.string.parallel_block_clone_signature));
        if (inspection.blockerMinSdk) out.add(getString(R.string.parallel_block_min_sdk,
                inspection.minSdk, Build.VERSION.SDK_INT));
        if (inspection.blockerAbi) out.add(getString(R.string.parallel_block_abi));
        if (inspection.blockerProvider) out.add(getString(R.string.parallel_block_provider,
                inspection.providerConflictValue));
        if (out.isEmpty() && !inspection.blockers.isEmpty()) {
            out.add(getString(R.string.parallel_block_generic));
        }
        return out;
    }

    private List<String> localizedWarnings() {
        List<String> out = new ArrayList<>();
        if (inspection == null) return out;
        if (inspection.warningSignaturePinning) out.add(getString(
                R.string.parallel_warning_signature));
        if (inspection.warningSharedUser) out.add(getString(
                R.string.parallel_warning_shared_user));
        if (inspection.warningDebuggable) out.add(getString(
                R.string.parallel_warning_debuggable));
        if (inspection.warningSplits) out.add(getString(inspection.mergeable
                        ? R.string.parallel_warning_splits_merge
                        : R.string.parallel_warning_splits_session,
                inspection.splits.size()));
        if (inspection.warningNoSignature) out.add(getString(
                R.string.parallel_warning_no_signature));
        if (inspection.warningCloneSigner) out.add(getString(
                R.string.parallel_warning_clone_signer));
        return out;
    }

    private List<String> localizedNotes() {
        List<String> out = new ArrayList<>();
        if (inspection == null) return out;
        if (inspection.noteRoot) out.add(getString(R.string.parallel_note_root));
        if (inspection.noteNoRoot) out.add(getString(R.string.parallel_note_no_root));
        if (inspection.noteUnknownSources) out.add(getString(
                R.string.parallel_note_unknown_sources));
        if (inspection.noteCloneUpdate) out.add(getString(
                R.string.parallel_note_clone_update));
        return out;
    }

    private void kv(LinearLayout parent, String key, String value) {
        LinearLayout row = Ui.row(parent.getContext());
        row.setPadding(0, Ui.dp(this, 4.0f), 0, 0);
        row.addView(Ui.text(this, key, 11.5f, Ui.muted(), false), Ui.lp(0, -2, 1.0f));
        TextView text = Ui.text(this, value == null ? "—" : value, 11.5f,
                Ui.text(), false);
        text.setGravity(Gravity.END);
        row.addView(text, Ui.lp(0, -2, 1.0f));
        parent.addView(row);
    }

    private void section(LinearLayout parent, String title, List<String> lines,
                         int color) {
        if (lines == null || lines.isEmpty()) return;
        TextView header = Ui.text(this, title, 11.0f, color, true);
        header.setPadding(0, Ui.dp(this, 8.0f), 0, 0);
        parent.addView(header);
        for (String line : lines) {
            parent.addView(Ui.text(this, "• " + line, 10.5f, color, false));
        }
    }

    private void addNote(LinearLayout parent, String text, int color) {
        TextView note = Ui.text(this, text, 10.5f, color, false);
        note.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        parent.addView(note);
    }

    private void buildAndMaybeInstall(final boolean installAfter) {
        if (busy || inspection == null) return;
        if (mode == ApkInstaller.MODE_SIDE_BY_SIDE) {
            List<String> blocks = localizedBlockers();
            if (!blocks.isEmpty()) {
                toast(getString(R.string.parallel_blockers) + ": " + blocks.get(0));
                return;
            }
        }
        if (mode == ApkInstaller.MODE_SIDE_BY_SIDE) {
            String requested = cloneField == null ? "" : cloneField.getText().toString().trim();
            if (!requested.equals(inspection.packageName)
                    && requested.length() != inspection.packageName.length()) {
                toast(getString(R.string.parallel_error_no_clone));
                return;
            }
            if (requested.equals(inspection.packageName)) {
                toast(getString(R.string.parallel_error_no_clone));
                return;
            }
            clonePackage = requested;
        }
        String expectedPackage = mode == ApkInstaller.MODE_SIDE_BY_SIDE
                ? cloneField.getText().toString().trim() : inspection.packageName;
        if (installAfter && built != null && built.primary != null
                && built.clonePackage.equals(expectedPackage)) {
            installBuilt();
            return;
        }
        if (mode == ApkInstaller.MODE_UPDATE && !inspection.installedSignatureMatches) {
            toast(getString(R.string.parallel_mode_update_note));
            return;
        }
        final String targetClone = mode == ApkInstaller.MODE_SIDE_BY_SIDE
                ? clonePackage : inspection.packageName;
        busy = true;
        setEnabled(false);
        status.setText(getString(R.string.parallel_building));
        final LogSink sink = new LogSink() {
            @Override
            public boolean isCancelled() {
                return isFinishing();
            }

            @Override
            public void log(String level, String message) {
                Log.i("ParallelInstall", level + " " + message);
            }

            @Override
            public void progress(int percent, String message) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing()) status.setText(getString(R.string.parallel_progress_short, percent));
                    }
                });
            }
        };
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final SideBySide.CloneBuild result;
                    if (mode == ApkInstaller.MODE_UPDATE) {
                        result = new SideBySide.CloneBuild();
                        result.primary = inspection.base;
                        result.directory = inspection.base.getParentFile();
                        result.clonePackage = inspection.packageName;
                        result.apks.add(inspection.base);
                        result.bytes = inspection.base.length();
                        result.splitCount = inspection.splits.size();
                        for (File split : inspection.splits) result.apks.add(split);
                    } else {
                        result = SideBySide.build(ParallelInstallActivity.this,
                                inspection, targetClone, Prefs.mergeSplits(), null, sink);
                    }
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing()) return;
                            built = result;
                            busy = false;
                            setEnabled(true);
                            status.setText(getString(R.string.parallel_built,
                                    result.describe()));
                            toast(getString(R.string.parallel_built,
                                    result.clonePackage));
                            LogManager.s(getString(R.string.parallel_log_build,
                                    result.primary == null ? "" : result.primary.getName()));
                            if (installAfter) installBuilt();
                        }
                    });
                } catch (final Throwable t) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing()) return;
                            busy = false;
                            setEnabled(true);
                            status.setText(getString(R.string.parallel_build_failed,
                                    String.valueOf(t)));
                            toast(getString(R.string.parallel_build_failed,
                                    String.valueOf(t)));
                            LogManager.e(getString(R.string.parallel_build_failed,
                                    String.valueOf(t)));
                        }
                    });
                }
            }
        }, "juzoor-parallel-build").start();
    }

    private void installBuilt() {
        if (built == null || built.primary == null) return;
        boolean willUseRoot = mode == ApkInstaller.MODE_REPLACE_KEEP_DATA
                || (ApkInstaller.isRootProbablyAvailable() && Prefs.rootInstall());
        if (!willUseRoot && !ApkInstaller.hasInstallPermission(this)) {
            new AlertDialog.Builder(this)
                    .setTitle(getString(R.string.parallel_permission))
                    .setMessage(getString(R.string.parallel_permission))
                    .setPositiveButton(getString(R.string.parallel_permission_action),
                            new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    try {
                                        startActivity(ApkInstaller.unknownSourcesIntent(
                                                ParallelInstallActivity.this));
                                    } catch (Throwable t) {
                                        toast(String.valueOf(t));
                                    }
                                }
                            })
                    .setNegativeButton(getString(R.string.common_close), null)
                    .show();
            return;
        }
        final File rollback;
        try {
            rollback = mode == ApkInstaller.MODE_REPLACE_KEEP_DATA
                    ? rollbackSource() : null;
        } catch (Throwable t) {
            toast(getString(R.string.parallel_install_failed, String.valueOf(t)));
            return;
        }
        busy = true;
        setEnabled(false);
        status.setText(getString(R.string.parallel_install_started));
        LogManager.i(getString(R.string.parallel_log_install,
                inspection.packageName));
        final int installMode = mode;
        final String packageName = built.clonePackage;
        io.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    ApkInstaller.install(ParallelInstallActivity.this, built.apks,
                            installMode, packageName, rollback, new LogSink() {
                                @Override
                                public boolean isCancelled() {
                                    return isFinishing();
                                }

                                @Override
                                public void log(String level, String message) {
                                    Log.i("ParallelInstall", message);
                                }

                                @Override
                                public void progress(int percent, String message) {
                                }
                            });
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing()) return;
                            boolean rootPath = installMode == ApkInstaller.MODE_REPLACE_KEEP_DATA
                                    || (ApkInstaller.isRootProbablyAvailable()
                                    && Prefs.rootInstall());
                            if (rootPath) {
                                busy = false;
                                setEnabled(true);
                                status.setText(getString(R.string.parallel_install_success));
                            }
                            // Session installs finish through InstallResultReceiver.
                        }
                    });
                } catch (final ApkInstaller.PermissionRequired required) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            busy = false;
                            setEnabled(true);
                            status.setText(getString(R.string.parallel_permission));
                        }
                    });
                } catch (final Throwable t) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing()) return;
                            busy = false;
                            setEnabled(true);
                            status.setText(getString(R.string.parallel_install_failed,
                                    String.valueOf(t)));
                            toast(getString(R.string.parallel_install_failed,
                                    String.valueOf(t)));
                            LogManager.e(getString(R.string.parallel_log_fail,
                                    String.valueOf(t)));
                        }
                    });
                }
            }
        });
    }

    /** Prefer a pre-patch backup for the rollback, then the original APK. */
    private File rollbackSource() throws Exception {
        if (inspection != null) {
            for (PatchSafety.Backup backup : PatchSafety.list(PatchSafety.backupDir(this))) {
                if (inspection.packageName.equals(backup.packageName)) {
                    return backup.file;
                }
            }
        }
        File source = originalBase == null ? inspection.base : originalBase;
        return PatchSafety.createBackup(source, PatchSafety.backupDir(this),
                "replace").file;
    }

    private void shareBuilt() {
        if (built == null || built.primary == null || !built.primary.isFile()) {
            toast(getString(R.string.parallel_build));
            return;
        }
        try {
            startActivity(JuzoorFiles.shareIntent(this, built.primary,
                    getString(R.string.parallel_share)));
        } catch (Throwable t) {
            toast(getString(R.string.parallel_share_failed, String.valueOf(t)));
        }
    }

    private void setEnabled(boolean enabled) {
        if (buildButton != null) buildButton.setEnabled(enabled);
        if (installButton != null) installButton.setEnabled(enabled);
        if (shareButton != null) shareButton.setEnabled(enabled);
        if (cloneField != null) cloneField.setEnabled(enabled
                && mode == ApkInstaller.MODE_SIDE_BY_SIDE);
    }

    private void resolvePackage(final String packageName) {
        status.setText(getString(R.string.parallel_analyzing));
        io.execute(new Runnable() {
            @Override
            public void run() {
                File apk = null;
                File[] splitFiles = null;
                try {
                    PackageManager pm = getPackageManager();
                    PackageInfo info = pm.getPackageInfo(packageName, 0);
                    ApplicationInfo app = info.applicationInfo;
                    if (app != null) {
                        apk = new File(app.sourceDir);
                        splitFiles = app.splitSourceDirs == null
                                ? new File[0]
                                : toFiles(app.splitSourceDirs);
                    }
                } catch (Throwable t) {
                    Log.w("ParallelInstall", "Could not resolve " + packageName, t);
                }
                final File found = apk;
                final File[] foundSplits = splitFiles;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        if (found == null) {
                            status.setText(getString(R.string.parallel_no_file));
                            return;
                        }
                        base = found;
                        originalBase = found;
                        splits.clear();
                        if (foundSplits != null) {
                            for (File split : foundSplits) splits.add(split);
                        }
                        targetLabel.setText(found.getAbsolutePath());
                        analyze();
                    }
                });
            }
        });
    }

    private static File[] toFiles(String[] values) {
        if (values == null) return new File[0];
        File[] out = new File[values.length];
        for (int i = 0; i < values.length; i++) out[i] = new File(values[i]);
        return out;
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_PICK || result != RESULT_OK || data == null) return;
        String path = data.getStringExtra(ConversionService.EXTRA_PATH);
        if (path == null || path.isEmpty()) return;
        base = new File(path);
        originalBase = base;
        splits.clear();
        targetLabel.setText(base.getAbsolutePath());
        built = null;
        inspection = null;
        analyze();
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }

    private static String join(List<String> values) {
        StringBuilder out = new StringBuilder();
        for (String value : values) {
            if (out.length() > 0) out.append(", ");
            out.append(value);
        }
        return out.toString();
    }
}
