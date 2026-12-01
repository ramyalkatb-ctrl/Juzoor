package com.ramyelbanna.juzoor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;

import com.ramyelbanna.juzoor.core.LicenseManager;
import com.ramyelbanna.juzoor.core.LogManager;

/**
 * Central gate for Premium-only features.
 *
 * <p>On Trial every attempt is logged as a warning and the user is shown a
 * localized upgrade dialog.  On Premium the action runs immediately.</p>
 */
public final class LicenseGate {

    private LicenseGate() {
    }

    public static boolean isPremium(Activity activity) {
        return LicenseManager.isPremium(activity);
    }

    /**
     * Runs {@code action} when Premium is active.  Otherwise logs the blocked
     * feature and shows the upgrade dialog.
     *
     * @return true when the action was allowed to run.
     */
    public static boolean require(final Activity activity, final String feature, final Runnable action) {
        if (LicenseManager.isPremium(activity)) {
            android.util.Log.d("License", "Premium access granted: " + feature);
            action.run();
            return true;
        }
        // MANDATORY (4.3.0): every blocked attempt is visible in logcat.
        android.util.Log.w("License", "Blocked access to " + feature + " in Trial mode");
        LogManager.w(activity.getString(R.string.license_locked_log, feature));
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle(R.string.license_locked_title);
        builder.setMessage(R.string.license_locked_msg);
        builder.setPositiveButton(R.string.license_locked_ok, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                activity.startActivity(new Intent(activity, LicenseActivity.class));
            }
        });
        builder.setNegativeButton(R.string.license_locked_cancel, null);
        builder.show();
        return false;
    }

    /** Convenience overload that opens an Activity only when Premium. */
    public static boolean open(final Activity activity, final String feature, final Class<?> target) {
        return require(activity, feature, new Runnable() {
            @Override
            public void run() {
                activity.startActivity(new Intent(activity, target));
            }
        });
    }
}
