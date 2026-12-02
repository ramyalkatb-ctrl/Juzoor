package com.ramyelbanna.juzoor;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.util.Log;

import com.ramyelbanna.juzoor.engine.ApkInstaller;

/**
 * Juzoor 5.9.0 - receives the result of a {@link PackageInstaller} session.
 *
 * <p>The installer is asynchronous: Android shows its own confirmation sheet
 * and later sends the status to this receiver.  Keeping the receiver in the
 * manifest means the result is still delivered if the activity was paused
 * while the user was reading the system dialog.</p>
 */
public class InstallResultReceiver extends BroadcastReceiver {

    public static final String ACTION_INSTALL_RESULT =
            "com.ramyelbanna.juzoor.INSTALL_RESULT";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS,
                PackageInstaller.STATUS_FAILURE);
        String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        Log.i("InstallResultReceiver", "session status=" + status + " " + message);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // Android asks the app to launch its confirmation UI before the
            // final status is delivered. Without this the session would sit
            // forever on devices that use the pending-action flow.
            try {
                Intent confirmation = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirmation != null) {
                    confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(confirmation);
                    Log.i("InstallResultReceiver", "launched installer confirmation");
                }
            } catch (Throwable t) {
                Log.w("InstallResultReceiver", "could not launch confirmation", t);
                ApkInstaller.deliver(PackageInstaller.STATUS_FAILURE,
                        "Could not open the installer confirmation");
            }
            return;
        }
        ApkInstaller.deliver(status, message);
    }
}
