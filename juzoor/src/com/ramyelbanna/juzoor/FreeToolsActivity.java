package com.ramyelbanna.juzoor;

import android.content.Intent;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.engine.ApkIconChanger;
import com.ramyelbanna.juzoor.engine.FreeTools;
import com.ramyelbanna.juzoor.ui.Anim;
import com.ramyelbanna.juzoor.ui.BottomNav;
import com.ramyelbanna.juzoor.ui.PieChartView;
import com.ramyelbanna.juzoor.ui.Theme;
import com.ramyelbanna.juzoor.ui.Ui;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Juzoor 5.2.0 — the Trial utility collection.
 *
 * <p>Most tools are read-only: hex, hashes, APK info, manifest, exact/DEX
 * search, signature, image and log views.  The 5.2.0 additions include the
 * permissions viewer, native-library viewer, size donut chart and the local
 * launcher-icon replacer.  Long jobs run on one background executor so the UI
 * thread never blocks, and every action is mirrored to the in-app log.</p>
 */
public class FreeToolsActivity extends BaseActivity {

    public static final String EXTRA_TOOL = "free_tool";
    private static final int REQ_PICK = 4301;
    private static final int REQ_IMAGE = 4302;

    private static final String[] IDS = {"apk", "info", "sig", "manifest", "hash", "md5",
            "search", "dexsearch", "assets", "perms", "native", "size", "icon", "iconchg",
            "log", "image", "hex", "theme"};

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private String toolId = "hex";
    private File input;
    private TextView pathLabel;
    private TextView output;
    private LinearLayout preview;
    private EditText queryField;
    private File imageInput;
    private TextView imageLabel;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        String id = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_TOOL);
        if (id != null) toolId = id;
        input = new File(getPackageCodePath());
        buildUi();
    }

    @Override
    protected boolean bottomNav() {
        return true;
    }

    @Override
    protected int navSection() {
        return BottomNav.TOOLS;
    }

    @Override
    protected boolean showBackground() {
        return true;
    }

    private void buildUi() {
        this.body.removeAllViews();
        this.queryField = null;
        topBar(getString(titleRes(toolId)), true);

        LinearLayout head = Ui.card(this);
        head.addView(Ui.text(this, getString(descRes(toolId)), 13.0f, Ui.muted(), false));
        head.addView(Ui.text(this, getString(R.string.free_section_desc), 11.0f, Ui.GOLD, true));
        this.body.addView(head, Ui.lp(-1, -2));

        // Tool selector — every free tool is one tap away.
        LinearLayout chips = Ui.row(this);
        for (final String id : IDS) {
            TextView chip = Ui.chip(this, getString(titleRes(id)),
                    id.equals(toolId) ? Ui.GOLD : Ui.muted());
            chip.setPadding(Ui.dp(this, 12.0f), Ui.dp(this, 6.0f),
                    Ui.dp(this, 12.0f), Ui.dp(this, 6.0f));
            LinearLayout.LayoutParams lp = Ui.lp(-2, -2);
            lp.setMarginEnd(Ui.dp(this, 6.0f));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    toolId = id;
                    LogManager.i(getString(R.string.log_nav_open, getString(titleRes(id))));
                    buildUi();
                }
            });
            chips.addView(chip, lp);
        }
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chips);
        LinearLayout.LayoutParams hlp = Ui.lp(-1, -2);
        hlp.topMargin = Ui.dp(this, 12.0f);
        this.body.addView(hs, hlp);

        if ("theme".equals(toolId)) {
            themeCard();
            return;
        }
        if ("log".equals(toolId)) {
            searchCard();
            return;
        }

        LinearLayout fileCard = Ui.card(this);
        LinearLayout.LayoutParams flp = Ui.lp(-1, -2);
        flp.topMargin = Ui.dp(this, 12.0f);
        fileCard.addView(Ui.text(this, getString(R.string.tool_input_label), 11.0f, Ui.GOLD, true));
        pathLabel = Ui.text(this, input.getAbsolutePath(), 11.0f, Ui.muted(), false);
        LinearLayout.LayoutParams plp = Ui.lp(-1, -2);
        plp.topMargin = Ui.dp(this, 4.0f);
        fileCard.addView(pathLabel, plp);
        TextView choose = Ui.button(this, getString(R.string.free_pick), false);
        LinearLayout.LayoutParams clp = Ui.lp(-1, -2);
        clp.topMargin = Ui.dp(this, 10.0f);
        choose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent intent = new Intent(FreeToolsActivity.this, FileBrowserActivity.class);
                intent.putExtra("pick", true);
                intent.putExtra("filter", "all");
                startActivityForResult(intent, REQ_PICK);
            }
        });
        fileCard.addView(choose, clp);
        this.body.addView(fileCard, flp);

        if ("iconchg".equals(toolId)) imageCard();

        if ("search".equals(toolId) || "dexsearch".equals(toolId)) {
            boolean dex = "dexsearch".equals(toolId);
            LinearLayout queryCard = Ui.card(this);
            LinearLayout.LayoutParams qlp = Ui.lp(-1, -2);
            qlp.topMargin = Ui.dp(this, 10.0f);
            queryCard.addView(Ui.text(this, getString(dex
                    ? R.string.free_dex_label : R.string.free_exact_label), 11.0f, Ui.GOLD, true));
            queryField = new EditText(this);
            queryField.setHint(getString(dex ? R.string.free_dex_hint : R.string.free_exact_hint));
            queryField.setHintTextColor(Ui.muted());
            queryField.setTextColor(Ui.text());
            queryField.setTextSize(13.0f);
            queryField.setSingleLine(true);
            queryField.setInputType(InputType.TYPE_CLASS_TEXT);
            queryCard.addView(queryField, Ui.lp(-1, -2));
            this.body.addView(queryCard, qlp);
        }

        TextView run = Ui.button(this, getString(R.string.free_run), true);
        LinearLayout.LayoutParams rlp = Ui.lp(-1, -2);
        rlp.topMargin = Ui.dp(this, 14.0f);
        run.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                runTool();
            }
        });
        this.body.addView(run, rlp);

        preview = Ui.column(this);
        LinearLayout.LayoutParams prlp = Ui.lp(-1, -2);
        prlp.topMargin = Ui.dp(this, 12.0f);
        this.body.addView(preview, prlp);

        LinearLayout outCard = Ui.card(this);
        LinearLayout.LayoutParams olp = Ui.lp(-1, -2);
        olp.topMargin = Ui.dp(this, 12.0f);
        output = Ui.text(this, getString(R.string.free_idle), 10.5f, Ui.muted(), false);
        output.setTextIsSelectable(true);
        outCard.addView(output);
        this.body.addView(outCard, olp);
        Anim.enter(outCard, 3);
    }

    /** 5.2.0 - custom image selector for the Trial icon changer. */
    private void imageCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 10.0f);
        card.addView(Ui.text(this, getString(R.string.free_icon_change_image), 11.0f, Ui.GOLD, true));
        imageLabel = Ui.text(this, imageInput == null
                ? getString(R.string.free_icon_change_no_image)
                : imageInput.getAbsolutePath(), 11.0f, Ui.muted(), false);
        imageLabel.setSingleLine(true);
        imageLabel.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        card.addView(imageLabel);
        TextView choose = Ui.button(this, getString(R.string.free_icon_change_pick), false);
        LinearLayout.LayoutParams clp = Ui.lp(-1, -2);
        clp.topMargin = Ui.dp(this, 10.0f);
        choose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent intent = new Intent(FreeToolsActivity.this, FileBrowserActivity.class);
                intent.putExtra("pick", true);
                intent.putExtra("filter", "all");
                startActivityForResult(intent, REQ_IMAGE);
            }
        });
        card.addView(choose, clp);
        card.addView(Ui.text(this, getString(R.string.free_icon_change_note), 11.0f,
                Ui.muted(), false));
        this.body.addView(card, lp);
    }

    /** Live log search with an input field and an incremental result list. */
    private void searchCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 12.0f);
        final EditText field = new EditText(this);
        field.setHint(getString(R.string.free_search_hint));
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        field.setTextSize(13.0f);
        field.setTextColor(Ui.text());
        field.setHintTextColor(Ui.muted());
        card.addView(field, Ui.lp(-1, -2));
        output = Ui.text(this, getString(R.string.free_search_none), 10.5f, Ui.muted(), false);
        output.setTextIsSelectable(true);
        LinearLayout.LayoutParams olp = Ui.lp(-1, -2);
        olp.topMargin = Ui.dp(this, 10.0f);
        card.addView(output, olp);
        this.body.addView(card, lp);

        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                String q = e == null ? "" : e.toString().trim();
                if (q.isEmpty()) {
                    output.setText(getString(R.string.free_search_none));
                    return;
                }
                String report = FreeTools.searchLogs(q);
                output.setText(report);
                LogManager.i(getString(R.string.free_search_count, countLines(report)));
            }
        });
        Anim.enter(card, 2);
    }

    /** Dark / light switcher, applied immediately. */
    private void themeCard() {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 12.0f);
        card.addView(Ui.text(this, getString(R.string.free_theme_title), 15.0f, Ui.text(), true));
        card.addView(Ui.text(this, getString(R.string.free_theme_desc), 12.0f, Ui.muted(), false));
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 12.0f), 0, 0);
        TextView dark = Ui.chip(this, getString(R.string.theme_dark),
                Prefs.dark() ? Ui.GOLD : Ui.muted());
        TextView light = Ui.chip(this, getString(R.string.theme_light),
                Prefs.dark() ? Ui.muted() : Ui.GOLD);
        LinearLayout.LayoutParams clp = Ui.lp(-2, -2);
        clp.setMarginEnd(Ui.dp(this, 8.0f));
        row.addView(dark, clp);
        row.addView(light);
        card.addView(row);
        this.body.addView(card, lp);

        View.OnClickListener flip = new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String msg = FreeTools.toggleTheme(FreeToolsActivity.this);
                toast(msg);
                LogManager.i(msg);
                recreate();
            }
        };
        dark.setOnClickListener(flip);
        light.setOnClickListener(flip);
        Anim.enter(card, 2);
    }

    private void runTool() {
        if (input == null || !input.exists()) {
            toast(getString(R.string.err_no_file));
            return;
        }
        final File target = input;
        final File chosenImage = imageInput;
        final String id = toolId;
        final String query = queryField == null ? "" : queryField.getText().toString().trim();
        if ("search".equals(id) && query.isEmpty()) {
            toast(getString(R.string.free_exact_need));
            return;
        }
        if ("dexsearch".equals(id) && query.isEmpty()) {
            toast(getString(R.string.free_dex_need));
            return;
        }
        if ("iconchg".equals(id) && (chosenImage == null || !chosenImage.isFile())) {
            toast(getString(R.string.free_icon_change_need_image));
            return;
        }
        output.setText(getString(R.string.free_running));
        LogManager.i(getString(R.string.log_file_selected, target.getName(),
                String.valueOf(target.length())));
        io.execute(new Runnable() {
            @Override
            public void run() {
                String text;
                FreeTools.Icon icon = null;
                FreeTools.SizeBreakdown sizes = null;
                try {
                    if ("hash".equals(id)) {
                        text = FreeTools.hashes(target);
                    } else if ("md5".equals(id)) {
                        text = FreeTools.md5(target);
                    } else if ("sig".equals(id)) {
                        text = FreeTools.signature(target);
                    } else if ("manifest".equals(id)) {
                        text = FreeTools.manifestRaw(target);
                    } else if ("search".equals(id)) {
                        text = FreeTools.exactSearch(target, query);
                    } else if ("dexsearch".equals(id)) {
                        FreeTools.DexSearch found = FreeTools.dexStrings(target, query);
                        text = (found.hits == 0 ? getString(R.string.free_dex_none)
                                : getString(R.string.free_dex_count, found.hits, found.entries))
                                + "\n\n" + found.report;
                    } else if ("assets".equals(id)) {
                        FreeTools.AssetExtract extracted = FreeTools.extractAssets(FreeToolsActivity.this, target);
                        if (!extracted.error.isEmpty()) {
                            text = getString(R.string.free_assets_failed, extracted.error);
                        } else if (extracted.files == 0) {
                            text = getString(R.string.free_assets_none);
                        } else {
                            text = getString(R.string.free_assets_done, extracted.files,
                                    com.ramyelbanna.juzoor.engine.ConversionEngine.human(extracted.bytes),
                                    extracted.directory.getAbsolutePath());
                        }
                    } else if ("perms".equals(id)) {
                        FreeTools.Permissions permissions = FreeTools.permissions(
                                FreeToolsActivity.this, target);
                        text = getString(R.string.free_perms_summary, permissions.declaredInManifest,
                                permissions.dangerous) + "\n\n" + permissions.report;
                    } else if ("native".equals(id)) {
                        java.util.List<FreeTools.NativeLib> libs = FreeTools.nativeLibraries(target);
                        long bytes = 0;
                        StringBuilder nativeReport = new StringBuilder();
                        for (FreeTools.NativeLib lib : libs) {
                            bytes += lib.bytes;
                            nativeReport.append(getString(R.string.free_native_line, lib.path,
                                    lib.abi, lib.bits, lib.machine,
                                    com.ramyelbanna.juzoor.engine.ConversionEngine.human(lib.bytes)))
                                    .append('\n');
                        }
                        text = getString(R.string.free_native_summary, libs.size(),
                                com.ramyelbanna.juzoor.engine.ConversionEngine.human(bytes))
                                + "\n\n" + nativeReport;
                    } else if ("size".equals(id)) {
                        sizes = FreeTools.sizeBreakdown(target);
                        text = getString(R.string.free_size_summary,
                                com.ramyelbanna.juzoor.engine.ConversionEngine.human(sizes.total),
                                sizes.entries) + "\n\n" + sizes.report;
                    } else if ("iconchg".equals(id)) {
                        ApkIconChanger.Result changed = ApkIconChanger.replace(
                                FreeToolsActivity.this, target, chosenImage);
                        text = changed.success
                                ? getString(R.string.free_icon_change_done,
                                changed.output.getAbsolutePath(), changed.replaced,
                                changed.signature)
                                : getString(R.string.free_icon_change_failed, changed.error);
                    } else if ("apk".equals(id) || "info".equals(id)) {
                        text = FreeTools.apkInfo(FreeToolsActivity.this, target);
                        if ("info".equals(id)) {
                            try {
                                icon = FreeTools.icon(FreeToolsActivity.this, target);
                            } catch (Throwable ignored) {
                                // The dashboard text is still useful without an icon.
                            }
                        }
                    } else if ("icon".equals(id)) {
                        icon = FreeTools.icon(FreeToolsActivity.this, target);
                        text = getString(R.string.free_apk_icon, icon.file.getAbsolutePath(),
                                icon.width, icon.height);
                    } else if ("image".equals(id)) {
                        text = FreeTools.imageInfo(target);
                    } else {
                        text = FreeTools.hex(target);
                    }
                } catch (Throwable t) {
                    text = "Tool failed: " + t;
                }
                final String report = text;
                final FreeTools.Icon resultIcon = icon;
                final FreeTools.SizeBreakdown resultSizes = sizes;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        output.setText(report);
                        if ("image".equals(id)) showPreview(target);
                        if ("iconchg".equals(id) && chosenImage != null) showPreview(chosenImage);
                        if (resultIcon != null) showPreview(resultIcon.file);
                        if (resultSizes != null) showPie(resultSizes);
                        toast(getString(R.string.tool_done));
                    }
                });
            }
        });
    }

    /** 5.2.0 - donut chart for the uncompressed APK size breakdown. */
    private void showPie(FreeTools.SizeBreakdown sizes) {
        if (preview == null || sizes == null) return;
        preview.removeAllViews();
        PieChartView chart = new PieChartView(this);
        chart.setData(sizes.values(),
                new String[]{getString(R.string.free_size_dex), getString(R.string.free_size_res),
                        getString(R.string.free_size_assets), getString(R.string.free_size_libs),
                        getString(R.string.free_size_meta), getString(R.string.free_size_other)},
                new int[]{Ui.GOLD, 0xFF64B5F6, 0xFF81C784, 0xFFBA68C8, 0xFFFFB74D, 0xFF90A4AE});
        preview.addView(chart, Ui.lp(-1, Ui.dp(this, 250)));
        Anim.enter(chart, 1);
    }

    private void showPreview(File file) {
        if (preview == null) return;
        preview.removeAllViews();
        try {
            BitmapFactory.Options probe = new BitmapFactory.Options();
            probe.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), probe);
            if (probe.outWidth <= 0) return;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            int scale = 1;
            while (probe.outWidth / (scale * 2) > 720) scale *= 2;
            opts.inSampleSize = scale;
            ImageView view = new ImageView(this);
            view.setImageBitmap(BitmapFactory.decodeFile(file.getAbsolutePath(), opts));
            view.setAdjustViewBounds(true);
            view.setBackground(Ui.round(Theme.surface(1), Ui.dp(this, Theme.R_M)));
            preview.addView(view, Ui.lp(-1, -2));
            Anim.enter(view, 1);
        } catch (Throwable t) {
            LogManager.w("Preview failed: " + t);
        }
    }

    private static int countLines(String s) {
        if (s == null || s.isEmpty()) return 0;
        int n = 1;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == '\n') n++;
        return n;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK && resultCode == RESULT_OK && data != null) {
            String p = data.getStringExtra(ConversionService.EXTRA_PATH);
            if (p != null) {
                input = new File(p);
                if (pathLabel != null) pathLabel.setText(input.getAbsolutePath());
                LogManager.i(getString(R.string.log_file_selected, input.getName(),
                        String.valueOf(input.length())));
            }
        } else if (requestCode == REQ_IMAGE && resultCode == RESULT_OK && data != null) {
            String p = data.getStringExtra(ConversionService.EXTRA_PATH);
            if (p != null) {
                imageInput = new File(p);
                if (imageLabel != null) imageLabel.setText(imageInput.getAbsolutePath());
                showPreview(imageInput);
                LogManager.i(getString(R.string.log_file_selected, imageInput.getName(),
                        String.valueOf(imageInput.length())));
            }
        }
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }

    /** Maps a free tool id to its localized title. */
    public static int titleRes(String id) {
        if ("hash".equals(id)) return R.string.free_hash_title;
        if ("md5".equals(id)) return R.string.free_md5_title;
        if ("apk".equals(id)) return R.string.free_apk_title;
        if ("info".equals(id)) return R.string.free_info_title;
        if ("sig".equals(id)) return R.string.free_sig_title;
        if ("manifest".equals(id)) return R.string.free_manifest_title;
        if ("search".equals(id)) return R.string.free_exact_title;
        if ("dexsearch".equals(id)) return R.string.free_dex_title;
        if ("assets".equals(id)) return R.string.free_assets_title;
        if ("perms".equals(id)) return R.string.free_perms_title;
        if ("native".equals(id)) return R.string.free_native_title;
        if ("size".equals(id)) return R.string.free_size_title;
        if ("icon".equals(id)) return R.string.free_icon_title;
        if ("iconchg".equals(id)) return R.string.free_icon_change_title;
        if ("log".equals(id)) return R.string.free_log_title;
        if ("image".equals(id)) return R.string.free_image_title;
        if ("theme".equals(id)) return R.string.free_theme_title;
        return R.string.free_hex_title;
    }

    /** Maps a free tool id to its localized description. */
    public static int descRes(String id) {
        if ("hash".equals(id)) return R.string.free_hash_desc;
        if ("md5".equals(id)) return R.string.free_md5_desc;
        if ("apk".equals(id)) return R.string.free_apk_desc;
        if ("info".equals(id)) return R.string.free_info_desc;
        if ("sig".equals(id)) return R.string.free_sig_desc;
        if ("manifest".equals(id)) return R.string.free_manifest_desc;
        if ("search".equals(id)) return R.string.free_exact_desc;
        if ("dexsearch".equals(id)) return R.string.free_dex_desc;
        if ("assets".equals(id)) return R.string.free_assets_desc;
        if ("perms".equals(id)) return R.string.free_perms_desc;
        if ("native".equals(id)) return R.string.free_native_desc;
        if ("size".equals(id)) return R.string.free_size_desc;
        if ("icon".equals(id)) return R.string.free_icon_desc;
        if ("iconchg".equals(id)) return R.string.free_icon_change_desc;
        if ("log".equals(id)) return R.string.free_log_desc;
        if ("image".equals(id)) return R.string.free_image_desc;
        if ("theme".equals(id)) return R.string.free_theme_desc;
        return R.string.free_hex_desc;
    }
}
