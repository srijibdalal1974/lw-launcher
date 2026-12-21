package com.custom.pixellauncher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Receives PackageInstaller session status callbacks for in-app updates
 * triggered by {@link AppUpdater}.
 */
public class AppUpdateReceiver extends BroadcastReceiver {

    public static final String ACTION_INSTALL_RESULT =
            "com.custom.pixellauncher.action.APP_UPDATE_INSTALL_RESULT";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        if (!ACTION_INSTALL_RESULT.equals(intent.getAction())) return;
        AppUpdater.handleInstallStatus(context, intent);
    }
}
