package com.ramyelbanna.juzoor;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.engine.DeviceApps;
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
 * Juzoor 5.7.0 - the "My Device" tab.
 *
 * <p>A Lucky Patcher style list of installed apps and games. The list comes
 * from PackageManager (no root), with a search box, an optional system-app
 * filter, and a bottom sheet for Extract APK, Apply Patches and Advanced Edit.
 * Splits are copied together with the base APK so the selected app remains
 * complete.</p>
 */
public class DeviceScannerActivity extends BaseActivity {

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final List<DeviceApps.App> all = new ArrayList<>();
    private final List<DeviceApps.App> shown = new ArrayList<>();
    private RecyclerView list;
    private AppAdapter adapter;
    private TextView status;
    private EditText search;
    private boolean includeSystem;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        includeSystem = Prefs.deviceSystemApps();
        buildUi();
        refresh();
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
    protected boolean scrollBody() {
        return false;
    }

    private void buildUi() {
        this.body.removeAllViews();
        topBar(getString(R.string.device_title), true);
        this.body.addView(Ui.text(this, getString(R.string.device_desc), 12.0f,
                Ui.muted(), false));

        LinearLayout filters = Ui.row(this);
        LinearLayout.LayoutParams flp = Ui.lp(-1, -2);
        flp.topMargin = Ui.dp(this, 10.0f);
        final TextView system = Ui.chip(this,
                getString(includeSystem ? R.string.device_system_on : R.string.device_system_off),
                includeSystem ? Ui.NEON : Ui.muted());
        system.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                includeSystem = !includeSystem;
                Prefs.setDeviceSystemApps(includeSystem);
                Log.i("DeviceScanner", "Include system apps: " + includeSystem);
                LogManager.i(getString(R.string.log_device_system, String.valueOf(includeSystem)));
                buildUi();
                refresh();
            }
        });
        filters.addView(system);
        TextView refresh = Ui.chip(this, getString(R.string.device_refresh), Ui.GOLD);
        LinearLayout.LayoutParams rlp = Ui.lp(-2, -2);
        rlp.setMarginStart(Ui.dp(this, 6.0f));
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Log.i("DeviceScanner", "Manual refresh");
                LogManager.i(getString(R.string.log_device_refresh));
                refresh();
            }
        });
        filters.addView(refresh, rlp);
        this.body.addView(filters, flp);

        search = new EditText(this);
        search.setHint(getString(R.string.device_search_hint));
        search.setHintTextColor(Ui.muted());
        search.setTextColor(Ui.text());
        search.setTextSize(13.0f);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setBackground(Ui.stroke(Ui.surface(), Ui.GOLD, Ui.dp(this, 12.0f),
                Ui.dp(this, 1.0f)));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable editable) {
                applyFilter(editable == null ? "" : editable.toString());
            }
        });
        LinearLayout.LayoutParams slp = Ui.lp(-1, -2);
        slp.topMargin = Ui.dp(this, 10.0f);
        this.body.addView(search, slp);

        status = Ui.text(this, getString(R.string.device_scanning), 10.5f,
                Ui.muted(), false);
        LinearLayout.LayoutParams stlp = Ui.lp(-1, -2);
        stlp.topMargin = Ui.dp(this, 8.0f);
        this.body.addView(status, stlp);

        list = new RecyclerView(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setHasFixedSize(true);
        list.setItemAnimator(null);
        list.setBackgroundColor(0x00000000);
        adapter = new AppAdapter();
        list.setAdapter(adapter);
        this.body.addView(list, new LinearLayout.LayoutParams(-1, 0, 1.0f));
        Anim.enter(list, 1);
    }

    private void refresh() {
        includeSystem = Prefs.deviceSystemApps();
        status.setText(getString(R.string.device_scanning));
        all.clear();
        shown.clear();
        adapter.notifyDataSetChanged();
        io.execute(new Runnable() {
            @Override
            public void run() {
                final List<DeviceApps.App> loaded = DeviceApps.load(DeviceScannerActivity.this, includeSystem);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        all.addAll(loaded);
                        applyFilter(search == null ? "" : search.getText().toString());
                        status.setText(getString(R.string.device_count, all.size()));
                        Log.i("DeviceScanner", "Scanned " + all.size() + " apps");
                        LogManager.i(getString(R.string.log_device_scan, all.size()));
                    }
                });
            }
        });
    }

    private void applyFilter(String query) {
        if (adapter == null) return;
        String q = query == null ? "" : query.trim().toLowerCase(Locale.US);
        shown.clear();
        for (DeviceApps.App app : all) {
            if (q.isEmpty() || app.label.toLowerCase(Locale.US).contains(q)
                    || app.packageName.toLowerCase(Locale.US).contains(q)) {
                shown.add(app);
            }
        }
        adapter.notifyDataSetChanged();
        if (status != null) {
            status.setText(all.isEmpty() ? getString(R.string.device_scanning)
                    : getString(R.string.device_count, shown.size()));
        }
    }

    /** Bottom sheet with the three actions from the specification. */
    private void openActions(final DeviceApps.App app) {
        Log.i("DeviceScanner", "Selected " + app.packageName);
        LogManager.i(getString(R.string.log_device_selected, app.label, app.packageName));
        final BottomSheetDialog sheet = new BottomSheetDialog(this);
        LinearLayout content = sheetContent(app);
        content.addView(sheetButton(getString(R.string.device_extract), Ui.GOLD,
                new Runnable() {
                    @Override
                    public void run() {
                        sheet.dismiss();
                        extract(app, null, null);
                    }
                }));
        content.addView(sheetButton(getString(R.string.mod_unlock_title), Ui.GOLD,
                new Runnable() {
                    @Override
                    public void run() {
                        Log.i("DeviceScanner", "Free purchases selected for "
                                + app.packageName);
                        sheet.dismiss();
                        extract(app, "patch", "unlock");
                    }
                }));
        content.addView(sheetButton(getString(R.string.parallel_device), Ui.NEON,
                new Runnable() {
                    @Override
                    public void run() {
                        Log.i("DeviceScanner", "Side-by-side install for "
                                + app.packageName);
                        LogManager.i(getString(R.string.parallel_log_open));
                        sheet.dismiss();
                        Intent intent = new Intent(DeviceScannerActivity.this,
                                ParallelInstallActivity.class);
                        intent.putExtra(ParallelInstallActivity.EXTRA_PACKAGE,
                                app.packageName);
                        startActivity(intent);
                    }
                }));
        content.addView(sheetButton(getString(R.string.device_patches), Ui.NEON,
                new Runnable() {
                    @Override
                    public void run() {
                        sheet.dismiss();
                        openPatchMenu(app);
                    }
                }));
        content.addView(sheetButton(getString(R.string.device_advanced), Ui.SUCCESS,
                new Runnable() {
                    @Override
                    public void run() {
                        sheet.dismiss();
                        extract(app, "edit", null);
                    }
                }));
        sheet.setContentView(content);
        sheet.show();
    }

    /** Sub-menu of the free one-click patches. */
    private void openPatchMenu(final DeviceApps.App app) {
        final BottomSheetDialog sheet = new BottomSheetDialog(this);
        LinearLayout content = sheetContent(app);
        content.addView(Ui.text(this, getString(R.string.device_patch_choose),
                12.0f, Ui.muted(), false));
        final String[] ids = {"unlock", "ads", "bool", "iap", "signature", "lvl", "anticheat",
                "emulator", "version", "debug", "secure", "clone", "spoof", "template"};
        for (final String id : ids) {
            content.addView(sheetButton(getString(toolTitle(id)), Ui.GOLD,
                    new Runnable() {
                        @Override
                        public void run() {
                            sheet.dismiss();
                            extract(app, "patch", id);
                        }
                    }));
        }
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(content);
        sheet.setContentView(scroll);
        sheet.show();
    }

    private LinearLayout sheetContent(DeviceApps.App app) {
        LinearLayout content = Ui.column(this);
        int pad = Ui.dp(this, 18.0f);
        content.setPadding(pad, pad, pad, pad);
        content.addView(Ui.text(this, app.label, 18.0f, Ui.text(), true));
        content.addView(Ui.text(this, app.subtitle(), 12.0f, Ui.muted(), false));
        content.addView(Ui.text(this, getString(R.string.device_actions_hint),
                11.0f, Ui.muted(), false),
                Ui.lp(-1, -2));
        return content;
    }

    private TextView sheetButton(String label, int color, final Runnable action) {
        TextView button = Ui.text(this, label, 14.0f, color, true);
        button.setGravity(Gravity.CENTER_VERTICAL);
        button.setPadding(Ui.dp(this, 4.0f), Ui.dp(this, 14.0f),
                Ui.dp(this, 4.0f), Ui.dp(this, 14.0f));
        button.setClickable(true);
        button.setBackground(Ui.round(Ui.surface(), Ui.dp(this, 10.0f)));
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 8.0f);
        button.setLayoutParams(lp);
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Anim.press(view);
                action.run();
            }
        });
        return button;
    }

    /**
     * Extracts the APK on a worker thread. {@code mode} is null (show the
     * report), "patch" (open the modding engine) or "edit" (open the full
     * conversion pipeline).
     */
    private void extract(final DeviceApps.App app, final String mode, final String toolId) {
        status.setText(getString(R.string.device_extracting, app.label));
        Log.i("DeviceScanner", "Extracting " + app.packageName);
        io.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final File base = DeviceApps.extract(DeviceScannerActivity.this, app);
                    final String report = DeviceApps.extractReport(DeviceScannerActivity.this, app, base);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing()) return;
                            status.setText(getString(R.string.device_count, shown.size()));
                            LogManager.s(getString(R.string.log_device_extract,
                                    app.label, base.getAbsolutePath()));
                            if ("patch".equals(mode)) {
                                Intent intent = new Intent(DeviceScannerActivity.this,
                                        ModdingToolActivity.class);
                                intent.putExtra(ModdingToolActivity.EXTRA_TOOL, toolId);
                                intent.putExtra(ConversionService.EXTRA_PATH,
                                        base.getAbsolutePath());
                                startActivity(intent);
                            } else if ("edit".equals(mode)) {
                                Intent intent = new Intent(DeviceScannerActivity.this,
                                        ProgressActivity.class);
                                intent.putExtra(ConversionService.EXTRA_PATH,
                                        base.getAbsolutePath());
                                startActivity(intent);
                                LogManager.i(getString(R.string.log_device_edit, app.label));
                            } else {
                                showExtractReport(app, base, report);
                            }
                        }
                    });
                } catch (final Throwable t) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing()) return;
                            toast(getString(R.string.device_extract_failed, String.valueOf(t)));
                            LogManager.e(getString(R.string.device_extract_failed,
                                    String.valueOf(t)));
                        }
                    });
                }
            }
        });
    }

    private void showExtractReport(final DeviceApps.App app, final File base, String report) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.device_extract_done, app.label));
        builder.setMessage(report);
        builder.setPositiveButton(getString(R.string.device_patches),
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        openPatchMenu(app);
                    }
                });
        builder.setNegativeButton(getString(R.string.device_advanced),
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        Intent intent = new Intent(DeviceScannerActivity.this, ProgressActivity.class);
                        intent.putExtra(ConversionService.EXTRA_PATH, base.getAbsolutePath());
                        startActivity(intent);
                    }
                });
        builder.setNeutralButton(getString(R.string.device_share), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                try {
                    startActivity(com.ramyelbanna.juzoor.core.JuzoorFiles.shareIntent(
                            DeviceScannerActivity.this, base,
                            getString(R.string.device_share)));
                } catch (Throwable t) {
                    toast(String.valueOf(t));
                }
            }
        });
        builder.show();
    }

    /** Maps a patch id to a localized title. */
    static int toolTitle(String id) {
        if ("unlock".equals(id)) return R.string.mod_unlock_title;
        if ("ads".equals(id)) return R.string.mod_ads_title;
        if ("bool".equals(id)) return R.string.mod_bool_title;
        if ("iap".equals(id)) return R.string.mod_iap_title;
        if ("signature".equals(id)) return R.string.mod_signature_title;
        if ("lvl".equals(id)) return R.string.mod_lvl_title;
        if ("anticheat".equals(id)) return R.string.mod_anticheat_title;
        if ("emulator".equals(id)) return R.string.mod_emulator_title;
        if ("version".equals(id)) return R.string.mod_version_title;
        if ("debug".equals(id)) return R.string.mod_debug_title;
        if ("secure".equals(id)) return R.string.mod_secure_title;
        if ("clone".equals(id) || "cloner".equals(id)) return R.string.mod_cloner_title;
        if ("spoof".equals(id)) return R.string.mod_spoof_title;
        if ("template".equals(id)) return R.string.mod_templates_title;
        return R.string.modding_title;
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }

    private final class AppAdapter extends RecyclerView.Adapter<AppHolder> {

        @NonNull
        @Override
        public AppHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(DeviceScannerActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int pad = Ui.dp(DeviceScannerActivity.this, 10.0f);
            row.setPadding(pad, pad, pad, pad);
            row.setBackground(Ui.round(Ui.surface(), Ui.dp(DeviceScannerActivity.this, 12.0f)));
            Ui.ripple(row, 0x30D4AF37);
            row.setClickable(true);

            ImageView icon = new ImageView(DeviceScannerActivity.this);
            icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
            int size = Ui.dp(DeviceScannerActivity.this, 44.0f);
            row.addView(icon, new LinearLayout.LayoutParams(size, size));

            LinearLayout texts = Ui.column(DeviceScannerActivity.this);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1.0f);
            tlp.setMarginStart(Ui.dp(DeviceScannerActivity.this, 10.0f));
            TextView name = Ui.text(DeviceScannerActivity.this, "", 14.0f, Ui.text(), true);
            TextView meta = Ui.text(DeviceScannerActivity.this, "", 10.5f, Ui.muted(), false);
            texts.addView(name);
            texts.addView(meta);
            row.addView(texts, tlp);

            TextView badge = Ui.text(DeviceScannerActivity.this, "", 9.0f, Ui.WARNING, true);
            row.addView(badge);
            row.setTag(new Object[]{icon, name, meta, badge});
            return new AppHolder(row);
        }

        @Override
        public void onBindViewHolder(@NonNull AppHolder holder, int position) {
            final DeviceApps.App app = shown.get(position);
            Object[] views = (Object[]) holder.itemView.getTag();
            ImageView icon = (ImageView) views[0];
            TextView name = (TextView) views[1];
            TextView meta = (TextView) views[2];
            TextView badge = (TextView) views[3];
            name.setText(app.label);
            meta.setText(app.subtitle());
            badge.setText(app.system ? getString(R.string.device_system_badge) : "");
            icon.setImageDrawable(null);
            try {
                icon.setImageDrawable(getPackageManager().getApplicationIcon(app.packageName));
            } catch (Throwable t) {
                icon.setImageResource(android.R.drawable.sym_def_app_icon);
            }
            holder.itemView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    openActions(app);
                }
            });
        }

        @Override
        public int getItemCount() {
            return shown.size();
        }
    }

    private static final class AppHolder extends RecyclerView.ViewHolder {
        AppHolder(View itemView) {
            super(itemView);
        }
    }
}
