package com.ramyelbanna.juzoor;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.engine.ConversionResult;
import com.ramyelbanna.juzoor.ui.Anim;
import com.ramyelbanna.juzoor.ui.MatrixHeroView;
import com.ramyelbanna.juzoor.ui.Ui;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * 5.0.0 home dashboard.
 *
 * <p>The first screen is deliberately short: a gold emblem, one prominent
 * "Select APK" action backed by the native document picker, the running
 * conversion card and the tools.  Selecting a file opens the bottom-sheet
 * options screen, then the full-screen live progress canvas.</p>
 */
public class MainActivity extends BaseActivity {

    private static final int REQ_PICK_APK = 701;

    @Override // com.ramyelbanna.juzoor.BaseActivity, android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        build();
        if (bundle == null) handleIncoming(getIntent());
    }

    /** Accept an APK shared from another app (ACTION_VIEW / ACTION_SEND). */
    private void handleIncoming(Intent intent) {
        if (intent == null) return;
        Uri uri = intent.getData();
        if (uri == null && intent.hasExtra(Intent.EXTRA_STREAM)) {
            Object extra = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (extra instanceof Uri) uri = (Uri) extra;
        }
        if (uri == null || "file".equals(uri.getScheme())) return;
        importAndConfirm(uri);
    }

    /** Opens the native Android document picker, not the legacy browser. */
    private void pickApk() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                "application/vnd.android.package-archive",
                "application/octet-stream",
                "application/zip",
                "*/*"
        });
        try {
            startActivityForResult(intent, REQ_PICK_APK);
            LogManager.i(getString(R.string.home_pick_log));
        } catch (Throwable t) {
            LogManager.w(getString(R.string.home_pick_failed, String.valueOf(t)));
            toast(getString(R.string.result_no_handler));
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_PICK_APK || result != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        importAndConfirm(uri);
    }

    /**
     * Copies a content URI into the private cache before the conversion.  A
     * persisted URI is nice, but copying makes the picker work with every
     * provider (Downloads, Drive, Telegram, OEM file managers) without keeping
     * a long-lived grant.
     */
    private void importAndConfirm(Uri uri) {
        try {
            String name = null;
            Cursor c = getContentResolver().query(uri, null, null, null, null);
            if (c != null) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (c.moveToFirst() && idx >= 0) name = c.getString(idx);
                c.close();
            }
            if (name == null || name.isEmpty()) name = "incoming.apk";
            File dir = new File(getCacheDir(), "incoming");
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, name);
            InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) return;
            FileOutputStream fos = new FileOutputStream(out);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
            fos.close();
            in.close();
            LogManager.i(getString(R.string.home_pick_ready, name));
            Intent next = new Intent(this, ConfirmActivity.class);
            next.putExtra(ConversionService.EXTRA_PATH, out.getAbsolutePath());
            startActivity(next);
        } catch (Throwable t) {
            LogManager.e(getString(R.string.home_pick_copy_failed, String.valueOf(t)));
            toast(getString(R.string.err_no_file));
        }
    }

    @Override
    protected boolean bottomNav() {
        return true;
    }

    @Override
    protected int navSection() {
        return com.ramyelbanna.juzoor.ui.BottomNav.HOME;
    }

    @Override
    protected boolean showBackground() {
        return true;
    }

    @Override // android.app.Activity
    protected void onResume() {
        super.onResume();
        // If the language changed while this screen was in the back stack,
        // BaseActivity.onResume() has already called recreate().  Painting the
        // old body now would flash the previous language, so stop here and let
        // the recreated instance draw with the new locale.
        if (localeRecreating) return;
        // Re-validate the device-bound license on every return to the home
        // screen so a copied preference file cannot keep Premium alive.
        com.ramyelbanna.juzoor.core.LicenseManager.verify(this);
        this.body.removeAllViews();
        build();
    }

    private void build() {
        header();
        hero();
        runningCard();
        recentCard();
        stats();
        addHeader(getString(R.string.home_tools));
        tool(getString(R.string.device_title), getString(R.string.device_short_desc),
                DeviceScannerActivity.class, getString(R.string.badge_device));
        tool(getString(R.string.parallel_title), getString(R.string.parallel_short_desc),
                ParallelInstallActivity.class, getString(R.string.parallel_badge));
        tool(getString(R.string.modding_title), getString(R.string.modding_short_desc),
                ModdingActivity.class, getString(R.string.badge_free_mod));
        tool(getString(R.string.free_tools_title), getString(R.string.free_tools_desc),
                FreeToolsActivity.class, "FREE");
        tool(getString(R.string.premium_tools_title), getString(R.string.premium_tools_desc),
                PremiumToolsActivity.class, "PRO");
        tool(getString(R.string.home_tool_security), getString(R.string.home_tool_security_d),
                SecurityActivity.class, "SAST");
        tool(getString(R.string.home_tool_tree), getString(R.string.home_tool_tree_d),
                ProjectTreeActivity.class, "TREE");
        tool(getString(R.string.home_tool_search), getString(R.string.home_tool_search_d),
                GlobalSearchActivity.class, "FIND");
        tool(getString(R.string.home_tool_canvas), getString(R.string.home_tool_canvas_d),
                LiveCanvasActivity.class, "LIVE");
        tool(getString(R.string.home_tool_batch), getString(R.string.home_tool_batch_d),
                BatchActivity.class, "QUEUE");
        tool(getString(R.string.home_tool_repackage), getString(R.string.home_tool_repackage_d),
                RepackageActivity.class, "SIGN");
        tool(getString(R.string.home_tool_assets), getString(R.string.home_tool_assets_d),
                AssetsViewerActivity.class, "ASSET");
        tool(getString(R.string.home_tool_diff), getString(R.string.home_tool_diff_d),
                ApkDiffActivity.class, "DIFF");
        tool(getString(R.string.home_tool_cross), getString(R.string.home_tool_cross_d),
                CrossPlatformActivity.class, "PE·ELF·DMG");

        TextView about = Ui.button(this, getString(R.string.menu_about), false);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 20.0f);
        about.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                open(AboutActivity.class);
            }
        });
        this.body.addView(about, lp);
        TextView tagline = Ui.text(this, getString(R.string.app_tagline), 12.0f, Ui.muted(), false);
        tagline.setGravity(Gravity.CENTER);
        tagline.setPadding(0, Ui.dp(this, 14.0f), 0, 0);
        this.body.addView(tagline);
    }

    private void header() {
        LinearLayout row = Ui.row(this);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo_juzoor);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setContentDescription(getString(R.string.home_logo_desc));
        logo.setBackground(Ui.round(Ui.surface2(), Ui.dp(this, 12.0f)));
        int logoSize = Ui.dp(this, 46.0f);
        row.addView(logo, new LinearLayout.LayoutParams(logoSize, logoSize));
        LinearLayout column = Ui.column(this);
        LinearLayout nameRow = Ui.row(this);
        nameRow.addView(Ui.text(this, getString(R.string.app_name), 19.0f, Ui.text(), true));
        boolean premium = com.ramyelbanna.juzoor.core.LicenseManager.isPremium(this);
        TextView tierBadge = Ui.chip(this,
                getString(premium ? R.string.license_badge_premium : R.string.license_badge_trial),
                premium ? Ui.SUCCESS : Ui.WARNING);
        LinearLayout.LayoutParams tlp = Ui.lp(-2, -2);
        tlp.setMarginStart(Ui.dp(this, 8.0f));
        nameRow.addView(tierBadge, tlp);
        column.addView(nameRow);
        column.addView(Ui.text(this, getString(R.string.app_tagline), 11.0f, Ui.muted(), false));
        LinearLayout.LayoutParams lp = Ui.lp(0, -2, 1.0f);
        lp.setMarginStart(Ui.dp(this, 10.0f));
        row.addView(column, lp);
        TextView log = Ui.chip(this, getString(R.string.main_chip_logcat), Ui.GOLD);
        log.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                open(LogcatActivity.class);
            }
        });
        row.addView(log);
        TextView settings = Ui.chip(this, "⚙", Ui.GOLD);
        settings.setPadding(Ui.dp(this, 11.0f), Ui.dp(this, 4.0f),
                Ui.dp(this, 11.0f), Ui.dp(this, 4.0f));
        settings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                open(SettingsActivity.class);
            }
        });
        LinearLayout.LayoutParams slp = Ui.lp(-2, -2);
        slp.setMarginStart(Ui.dp(this, 6.0f));
        row.addView(settings, slp);
        this.body.addView(row);
    }

    private void hero() {
        LinearLayout card = Ui.card(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 18.0f);
        this.body.addView(card, lp);
        Anim.enter(card, 1);

        if (Prefs.cinematicHero()) {
            MatrixHeroView hero = new MatrixHeroView(this);
            hero.setContentDescription(getString(R.string.hero_matrix_desc));
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1,
                    Ui.dp(this, 184.0f));
            card.addView(hero, hlp);
        } else {
            ImageView emblem = new ImageView(this);
            emblem.setImageResource(R.drawable.logo_juzoor);
            emblem.setScaleType(ImageView.ScaleType.CENTER_CROP);
            emblem.setContentDescription(getString(R.string.home_logo_desc));
            int size = Ui.dp(this, 96.0f);
            card.addView(emblem, new LinearLayout.LayoutParams(size, size));
        }
        TextView title = Ui.text(this, getString(R.string.home_hero_title),
                26.0f, Ui.text(), true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, Ui.dp(this, 14.0f), 0, Ui.dp(this, 6.0f));
        card.addView(title);
        TextView sub = Ui.text(this, getString(R.string.home_hero_sub), 13.0f, Ui.muted(), false);
        sub.setGravity(Gravity.CENTER);
        card.addView(sub);

        TextView select = Ui.button(this, getString(R.string.home_select_apk), true);
        LinearLayout.LayoutParams slp = Ui.lp(-1, -2);
        slp.topMargin = Ui.dp(this, 18.0f);
        select.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                pickApk();
            }
        });
        card.addView(select, slp);

        TextView browse = Ui.button(this, getString(R.string.home_browse_files), false);
        LinearLayout.LayoutParams blp = Ui.lp(-1, -2);
        blp.topMargin = Ui.dp(this, 8.0f);
        browse.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                open(FileBrowserActivity.class);
            }
        });
        card.addView(browse, blp);

        LinearLayout formats = Ui.row(this);
        formats.setGravity(Gravity.CENTER);
        formats.setPadding(0, Ui.dp(this, 14.0f), 0, 0);
        formats.addView(Ui.chip(this, "APK", Ui.GOLD));
        addFormat(formats, "APK+");
        addFormat(formats, "XAPK");
        addFormat(formats, "APKS");
        addFormat(formats, "AAB");
        card.addView(formats);
    }

    private void addFormat(LinearLayout row, String text) {
        LinearLayout.LayoutParams lp = Ui.lp(-2, -2);
        lp.setMarginStart(Ui.dp(this, 6.0f));
        row.addView(Ui.chip(this, text, Ui.GOLD), lp);
    }

    /** Shows a live progress card while a conversion survives in the service. */
    private void runningCard() {
        if (!ConversionService.isRunning()) return;
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 14.0f);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, getString(R.string.home_running), 15.0f, Ui.GOLD, true),
                Ui.lp(0, -2, 1.0f));
        row.addView(Ui.chip(this, ConversionService.getProgress() + "%", Ui.GOLD));
        card.addView(row);
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(ConversionService.getProgress());
        LinearLayout.LayoutParams blp = Ui.lp(-1, -2);
        blp.topMargin = Ui.dp(this, 8.0f);
        card.addView(bar, blp);
        card.addView(Ui.text(this, ConversionService.getStep(), 11.0f, Ui.muted(), false));
        TextView open = Ui.button(this, getString(R.string.home_open_canvas), false);
        LinearLayout.LayoutParams olp = Ui.lp(-1, -2);
        olp.topMargin = Ui.dp(this, 10.0f);
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                open(LiveCanvasActivity.class);
            }
        });
        card.addView(open, olp);
        this.body.addView(card, lp);
        Anim.enter(card, 2);
    }

    /** One-tap return to the last recovered project. */
    private void recentCard() {
        ConversionResult result = ConversionService.getLastResult();
        if (result == null || result.outputDir == null || !result.outputDir.isDirectory()) return;
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 14.0f);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, getString(R.string.home_recent), 15.0f, Ui.GOLD, true),
                Ui.lp(0, -2, 1.0f));
        row.addView(Ui.chip(this, result.classCount + " " + getString(R.string.result_classes),
                Ui.SUCCESS));
        card.addView(row);
        card.addView(Ui.text(this, result.outputDir.getName(), 12.0f, Ui.muted(), false));
        TextView open = Ui.button(this, getString(R.string.home_open_result), false);
        LinearLayout.LayoutParams olp = Ui.lp(-1, -2);
        olp.topMargin = Ui.dp(this, 10.0f);
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                open(ResultActivity.class);
            }
        });
        card.addView(open, olp);
        this.body.addView(card, lp);
        Anim.enter(card, 3);
    }

    private void stats() {
        LinearLayout row = Ui.row(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 14.0f);
        this.body.addView(row, lp);
        addStat(row, String.valueOf(Prefs.conversions()), getString(R.string.stat_conversions));
        addStat(row, String.valueOf(LogManager.count(LogManager.ERROR)), getString(R.string.stat_errors));
        addStat(row, LogManager.isAutoSave() ? getString(R.string.settings_on)
                : getString(R.string.settings_off), getString(R.string.stat_autolog));
    }

    private void addStat(LinearLayout row, String value, String label) {
        LinearLayout column = Ui.column(this);
        column.setGravity(Gravity.CENTER);
        column.addView(Ui.text(this, value, 20.0f, Ui.GOLD, true));
        column.addView(Ui.text(this, label, 10.0f, Ui.muted(), false));
        row.addView(column, Ui.lp(0, -2, 1.0f));
    }

    private void addHeader(String text) {
        TextView view = Ui.text(this, text, 12.0f, Ui.GOLD, true);
        view.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 26.0f);
        lp.bottomMargin = Ui.dp(this, 8.0f);
        this.body.addView(view, lp);
    }

    /** Screens that require Premium; they show a lock and are gated on click. */
    private static boolean premiumScreen(Class<?> cls) {
        return cls == SecurityActivity.class
                || cls == RepackageActivity.class
                || cls == ResultActivity.class
                || cls == LiveCanvasActivity.class
                || cls == BatchActivity.class
                || cls == ProjectTreeActivity.class
                || cls == GlobalSearchActivity.class
                || cls == AssetsViewerActivity.class
                || cls == ApkDiffActivity.class
                || cls == CrossPlatformActivity.class
                || cls == PremiumToolsActivity.class;
    }

    private void tool(String name, String desc, final Class<?> cls, String badge) {
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 8.0f);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, name, 15.0f, Ui.GOLD, true), Ui.lp(0, -2, 1.0f));
        final boolean locked = !com.ramyelbanna.juzoor.core.LicenseManager.isPremium(this)
                && premiumScreen(cls);
        row.addView(Ui.chip(this, locked ? "\ud83d\udd12 " + badge : badge,
                locked ? Ui.WARNING : Ui.GOLD));
        card.addView(row);
        TextView text = Ui.text(this, desc, 13.0f, Ui.muted(), false);
        text.setPadding(0, Ui.dp(this, 6.0f), 0, 0);
        card.addView(text);
        card.setClickable(true);
        Ui.ripple(card, 0);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (locked) {
                    LicenseGate.require(MainActivity.this, name, new Runnable() {
                        @Override
                        public void run() {
                            open(cls);
                        }
                    });
                } else {
                    open(cls);
                }
            }
        });
        this.body.addView(card, lp);
    }
}
