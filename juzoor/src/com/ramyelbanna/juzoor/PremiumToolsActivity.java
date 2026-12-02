package com.ramyelbanna.juzoor;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ramyelbanna.juzoor.core.LicenseManager;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.engine.PremiumToolkit;
import com.ramyelbanna.juzoor.engine.ProToolkit;
import com.ramyelbanna.juzoor.ui.Anim;
import com.ramyelbanna.juzoor.ui.BottomNav;
import com.ramyelbanna.juzoor.ui.Ui;

/**
 * Catalog of the Premium offline toolkit.
 *
 * <p>Every row is gated through {@link LicenseGate}.  Tools that already have a
 * dedicated screen open it; the remaining engines are reached through the
 * conversion pipeline, so the row explains where to find them.</p>
 *
 * <p>Section 2 lists every self-contained offline engine hosted by
 * {@link ToolActivity} and implemented in {@link PremiumToolkit}; 5.2.0 adds
 * the Smali string obfuscator, asset injector, Xposed module generator, native
 * library patcher and resource packer. 5.4.1 adds the six-engine offline
 * modding suite reached through {@link ModdingActivity}. All are hard-locked in
 * Trial mode.</p>
 */
public class PremiumToolsActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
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
        topBar(getString(R.string.premium_tools_title), true);

        boolean premium = LicenseManager.isPremium(this);
        LinearLayout head = Ui.card(this);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, getString(R.string.premium_tools_desc), 13.0f, Ui.muted(), false), Ui.lp(0, -2, 1.0f));
        row.addView(Ui.chip(this, premium ? getString(R.string.license_badge_premium) : getString(R.string.license_badge_trial),
                premium ? Ui.SUCCESS : Ui.WARNING));
        head.addView(row);
        head.addView(Ui.text(this, getString(R.string.premium_tool_offline), 11.0f, Ui.GOLD, true));
        LinearLayout.LayoutParams hlp = Ui.lp(-1, -2);
        hlp.topMargin = Ui.dp(this, 6.0f);
        this.body.addView(head, hlp);

        tool(R.string.premium_tool_aab, FileBrowserActivity.class, "aab");
        tool(R.string.premium_tool_split, FileBrowserActivity.class, "xapk");
        tool(R.string.premium_tool_signature, RepackageActivity.class, null);
        tool(R.string.premium_tool_arsc, ProjectTreeActivity.class, null);
        tool(R.string.premium_tool_hex, GlobalSearchActivity.class, null);
        tool(R.string.hex_title, HexEditorActivity.class, null);
        tool(R.string.premium_tool_callgraph, GlobalSearchActivity.class, null);
        tool(R.string.premium_tool_sqlite, AssetsViewerActivity.class, null);
        tool(R.string.premium_tool_version, ProjectEditorActivity.class, null);
        tool(R.string.premium_tool_assets, AssetsViewerActivity.class, null);
        tool(R.string.premium_tool_detector, SecurityActivity.class, null);
        tool(R.string.premium_tool_manifest, ManifestEditorActivity.class, null);
        toolById(R.string.premium_tool_frida, "frida");
        tool(R.string.premium_tool_sast, SecurityActivity.class, null);
        tool(R.string.premium_tool_cert, RepackageActivity.class, null);
        tool(R.string.premium_tool_dex, ResultActivity.class, null);
        tool(R.string.premium_tool_keystore, RepackageActivity.class, null);
        tool(R.string.premium_tool_native, CrossPlatformActivity.class, null);
        tool(R.string.premium_tool_vault, ProjectTreeActivity.class, null);
        tool(R.string.premium_tool_ssl, SecurityActivity.class, null);
        tool(R.string.premium_tool_tracker, SecurityActivity.class, null);
        toolById(R.string.premium_tool_strings, "decoder");
        tool(R.string.premium_tool_regex, GlobalSearchActivity.class, null);
        tool(R.string.premium_tool_batch, BatchActivity.class, null);
        tool(R.string.premium_tool_diff, ApkDiffActivity.class, null);

        // ---- Section 2: twenty-two standalone offline engines (4.3.0) ----
        LinearLayout section = Ui.card(this);
        LinearLayout.LayoutParams slp = Ui.lp(-1, -2);
        slp.topMargin = Ui.dp(this, 18.0f);
        section.addView(Ui.text(this, getString(R.string.premium_tools_new), 16.0f, Ui.GOLD, true));
        section.addView(Ui.text(this, getString(R.string.premium_tools_new_desc), 12.0f, Ui.muted(), false));
        this.body.addView(section, slp);

        for (String id : PremiumToolkit.IDS) {
            premiumTool(id);
        }

        // ---- Section 3: nine deep-reversing engines (4.5.0) ----
        LinearLayout proHead = Ui.card(this);
        LinearLayout.LayoutParams phlp = Ui.lp(-1, -2);
        phlp.topMargin = Ui.dp(this, 18.0f);
        proHead.addView(Ui.text(this, getString(R.string.pro_section_title), 16.0f, Ui.GOLD, true));
        proHead.addView(Ui.text(this, getString(R.string.pro_section_desc), 12.0f, Ui.muted(), false));
        this.body.addView(proHead, phlp);

        for (String id : ProToolkit.IDS) {
            premiumTool(id);
        }

        // ---- Section 4: offline modding suite (5.4.1) ----
        LinearLayout modHead = Ui.card(this);
        LinearLayout.LayoutParams mhlp = Ui.lp(-1, -2);
        mhlp.topMargin = Ui.dp(this, 18.0f);
        LinearLayout modRow = Ui.row(this);
        modRow.addView(Ui.text(this, getString(R.string.modding_title), 16.0f,
                Ui.NEON, true), Ui.lp(0, -2, 1.0f));
        modHead.addView(modRow);
        modHead.addView(Ui.text(this, getString(R.string.modding_desc), 12.0f,
                Ui.muted(), false));
        modHead.addView(Ui.text(this, getString(R.string.modding_section_desc), 11.0f,
                Ui.WARNING, false));
        modHead.setClickable(true);
        Ui.ripple(modHead, 0);
        modHead.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                LicenseGate.require(PremiumToolsActivity.this,
                        getString(R.string.modding_title), new Runnable() {
                            @Override
                            public void run() {
                                android.util.Log.i("Modding", "Open modding suite");
                                Intent intent = new Intent(PremiumToolsActivity.this,
                                        ModdingActivity.class);
                                startActivity(intent);
                                LogManager.i(getString(R.string.log_modding_open));
                            }
                        });
            }
        });
        this.body.addView(modHead, mhlp);
        Anim.enter(modHead, 4);

        // ---- Free tools are always reachable, on every tier ----
        LinearLayout freeCard = Ui.card(this);
        LinearLayout.LayoutParams fclp = Ui.lp(-1, -2);
        fclp.topMargin = Ui.dp(this, 18.0f);
        LinearLayout freeRow = Ui.row(this);
        freeRow.addView(Ui.text(this, getString(R.string.free_tools_title), 16.0f, Ui.text(), true),
                Ui.lp(0, -2, 1.0f));
        freeRow.addView(Ui.chip(this, getString(R.string.free_open), Ui.GOLD));
        freeCard.addView(freeRow);
        freeCard.addView(Ui.text(this, getString(R.string.free_tools_desc), 12.0f, Ui.muted(), false));
        freeCard.setClickable(true);
        Ui.ripple(freeCard, 0);
        freeCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                open(FreeToolsActivity.class);
                LogManager.i(getString(R.string.log_nav_open, getString(R.string.free_tools_title)));
            }
        });
        this.body.addView(freeCard, fclp);
        Anim.enter(freeCard, 1);

        if (!premium) {
            TextView upgrade = Ui.button(this, getString(R.string.license_locked_ok), true);
            LinearLayout.LayoutParams ulp = Ui.lp(-1, -2);
            ulp.topMargin = Ui.dp(this, 20.0f);
            upgrade.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    open(LicenseActivity.class);
                }
            });
            this.body.addView(upgrade, ulp);
        }
    }

    private void tool(final int nameRes, final Class<?> target, final String filter) {
        final String name = getString(nameRes);
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 8.0f);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, name, 15.0f, Ui.text(), true), Ui.lp(0, -2, 1.0f));
        boolean premium = LicenseManager.isPremium(this);
        row.addView(Ui.chip(this, premium ? getString(R.string.premium_open_badge) : "\ud83d\udd12 " + getString(R.string.premium_locked_badge),
                premium ? Ui.SUCCESS : Ui.WARNING));
        card.addView(row);
        card.setClickable(true);
        Ui.ripple(card, 0);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                LicenseGate.require(PremiumToolsActivity.this, name, new Runnable() {
                    @Override
                    public void run() {
                        Intent intent = new Intent(PremiumToolsActivity.this, target);
                        if (filter != null) intent.putExtra("filter", filter);
                        startActivity(intent);
                        LogManager.i(getString(R.string.log_premium_tool_opened, name));
                    }
                });
            }
        });
        this.body.addView(card, lp);
    }

    /** Opens one specific {@link ToolActivity} engine. */
    private void toolById(final int nameRes, final String id) {
        final String name = getString(nameRes);
        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 8.0f);
        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, name, 15.0f, Ui.text(), true), Ui.lp(0, -2, 1.0f));
        boolean premium = LicenseManager.isPremium(this);
        row.addView(Ui.chip(this, premium ? getString(R.string.premium_open_badge)
                        : "\ud83d\udd12 " + getString(R.string.premium_locked_badge),
                premium ? Ui.SUCCESS : Ui.WARNING));
        card.addView(row);
        card.setClickable(true);
        Ui.ripple(card, 0);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                LicenseGate.require(PremiumToolsActivity.this, name, new Runnable() {
                    @Override
                    public void run() {
                        Intent intent = new Intent(PremiumToolsActivity.this, ToolActivity.class);
                        intent.putExtra(ToolActivity.EXTRA_TOOL, id);
                        startActivity(intent);
                        LogManager.i(getString(R.string.log_premium_tool_opened, name));
                    }
                });
            }
        });
        this.body.addView(card, lp);
    }

    /** Row for one of the twenty-two {@link PremiumToolkit} engines. */
    private void premiumTool(final String id) {
        final String name = getString(ToolActivity.titleRes(id));
        final String desc = getString(ToolActivity.descRes(id));
        boolean premium = LicenseManager.isPremium(this);

        LinearLayout card = Ui.card(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 8.0f);

        LinearLayout row = Ui.row(this);
        row.addView(Ui.text(this, name, 15.0f, Ui.text(), true), Ui.lp(0, -2, 1.0f));
        row.addView(Ui.chip(this, premium ? getString(R.string.premium_open_badge) : "\ud83d\udd12 " + getString(R.string.premium_locked_badge),
                premium ? Ui.SUCCESS : Ui.WARNING));
        card.addView(row);
        card.addView(Ui.text(this, desc, 12.0f, Ui.muted(), false));

        card.setClickable(true);
        Ui.ripple(card, 0);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                LicenseGate.require(PremiumToolsActivity.this, name, new Runnable() {
                    @Override
                    public void run() {
                        Intent intent = new Intent(PremiumToolsActivity.this, ToolActivity.class);
                        intent.putExtra(ToolActivity.EXTRA_TOOL, id);
                        startActivity(intent);
                        LogManager.i(getString(R.string.log_premium_tool_opened, name));
                    }
                });
            }
        });
        this.body.addView(card, lp);
    }
}
