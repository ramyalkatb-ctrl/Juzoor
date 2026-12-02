package com.ramyelbanna.juzoor;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ramyelbanna.juzoor.core.JuzoorFiles;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;
import com.ramyelbanna.juzoor.engine.ModdingToolkit;
import com.ramyelbanna.juzoor.engine.PatchSafety;
import com.ramyelbanna.juzoor.ui.Anim;
import com.ramyelbanna.juzoor.ui.Ui;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Juzoor 5.7.0 - one-tap restore of an original APK.
 *
 * <p>Every patch engine copies the selected APK to {@code Juzoor_Backups/}
 * before it writes anything. This screen lists those copies newest first and
 * can restore, share or delete each one. Restoring writes a fresh copy to the
 * modding output folder; it never overwrites the currently installed app.</p>
 */
public class SafetyActivity extends BaseActivity {

    private LinearLayout list;

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        buildUi();
    }

    @Override
    protected boolean showBackground() {
        return true;
    }

    private void buildUi() {
        this.body.removeAllViews();
        topBar(getString(R.string.safety_title), true);
        File dir = PatchSafety.backupDir(this);
        LinearLayout intro = Ui.card(this);
        intro.addView(Ui.text(this, getString(R.string.safety_desc), 13.0f,
                Ui.muted(), false));
        intro.addView(Ui.text(this, dir.getAbsolutePath(), 10.5f, Ui.GOLD, false));
        intro.addView(Ui.text(this, getString(Prefs.patchAutoBackup()
                        ? R.string.safety_on : R.string.safety_off),
                11.0f, Prefs.patchAutoBackup() ? Ui.SUCCESS : Ui.WARNING, false));
        this.body.addView(intro);

        list = Ui.column(this);
        LinearLayout.LayoutParams lp = Ui.lp(-1, -2);
        lp.topMargin = Ui.dp(this, 10.0f);
        this.body.addView(list, lp);
        load(dir);
    }

    private void load(File dir) {
        list.removeAllViews();
        List<PatchSafety.Backup> backups = PatchSafety.list(dir);
        if (backups.isEmpty()) {
            list.addView(Ui.text(this, getString(R.string.safety_none), 13.0f,
                    Ui.muted(), false));
            return;
        }
        list.addView(Ui.text(this, getString(R.string.safety_count, backups.size()),
                12.0f, Ui.NEON, true));
        SimpleDateFormat date = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
        for (final PatchSafety.Backup backup : backups) {
            LinearLayout card = Ui.card(this);
            LinearLayout.LayoutParams clp = Ui.lp(-1, -2);
            clp.topMargin = Ui.dp(this, 8.0f);
            card.addView(Ui.text(this, backup.originalName, 14.0f, Ui.text(), true));
            card.addView(Ui.text(this, (backup.packageName.isEmpty() ? "—" : backup.packageName)
                    + " · " + date.format(new Date(backup.createdAt)), 10.5f,
                    Ui.muted(), false));
            card.addView(Ui.text(this, backup.tool + " · "
                    + com.ramyelbanna.juzoor.engine.ConversionEngine.human(backup.bytes)
                    + " · " + backup.file.getName(), 10.5f, Ui.muted(), false));
            LinearLayout actions = Ui.row(this);
            LinearLayout.LayoutParams alp = Ui.lp(-1, -2);
            alp.topMargin = Ui.dp(this, 8.0f);
            TextView restore = Ui.button(this, getString(R.string.safety_restore), true);
            restore.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    restore(backup);
                }
            });
            actions.addView(restore, Ui.lp(0, -2, 1.0f));
            TextView share = Ui.button(this, getString(R.string.safety_share), false);
            LinearLayout.LayoutParams slp = Ui.lp(0, -2, 1.0f);
            slp.setMarginStart(Ui.dp(this, 6.0f));
            share.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    share(backup);
                }
            });
            actions.addView(share, slp);
            TextView delete = Ui.button(this, getString(R.string.safety_delete), false);
            LinearLayout.LayoutParams dlp = Ui.lp(0, -2, 1.0f);
            dlp.setMarginStart(Ui.dp(this, 6.0f));
            delete.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    confirmDelete(backup);
                }
            });
            actions.addView(delete, dlp);
            card.addView(actions, alp);
            list.addView(card, clp);
            Anim.enter(card, 1);
        }
    }

    private void restore(final PatchSafety.Backup backup) {
        try {
            final File restored = PatchSafety.restore(backup,
                    ModdingToolkit.outDir(this, null));
            Log.i("Safety", "Restored " + backup.originalName);
            LogManager.s(getString(R.string.log_safety_restore, restored.getAbsolutePath()));
            AlertDialog.Builder builder = new AlertDialog.Builder(this);
            builder.setTitle(getString(R.string.safety_restored));
            builder.setMessage(getString(R.string.safety_restored_body,
                    restored.getAbsolutePath()));
            builder.setPositiveButton(getString(R.string.safety_share),
                    new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            try {
                                startActivity(JuzoorFiles.shareIntent(SafetyActivity.this,
                                        restored, getString(R.string.safety_share)));
                            } catch (Throwable t) {
                                toast(String.valueOf(t));
                            }
                        }
                    });
            builder.setNegativeButton(getString(R.string.curr_cancel), null);
            builder.show();
        } catch (Throwable t) {
            toast(getString(R.string.safety_restore_failed, String.valueOf(t)));
            LogManager.e(getString(R.string.safety_restore_failed, String.valueOf(t)));
        }
    }

    private void share(PatchSafety.Backup backup) {
        try {
            Intent intent = JuzoorFiles.shareIntent(this, backup.file,
                    getString(R.string.safety_share));
            startActivity(intent);
            LogManager.i(getString(R.string.log_safety_share, backup.file.getName()));
        } catch (Throwable t) {
            toast(String.valueOf(t));
        }
    }

    private void confirmDelete(final PatchSafety.Backup backup) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.safety_delete));
        builder.setMessage(getString(R.string.safety_delete_confirm, backup.originalName));
        builder.setPositiveButton(getString(R.string.safety_delete),
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        PatchSafety.delete(backup);
                        Log.i("Safety", "Deleted backup " + backup.file.getName());
                        LogManager.i(getString(R.string.log_safety_delete,
                                backup.file.getName()));
                        load(PatchSafety.backupDir(SafetyActivity.this));
                    }
                });
        builder.setNegativeButton(getString(R.string.curr_cancel), null);
        builder.show();
    }
}
