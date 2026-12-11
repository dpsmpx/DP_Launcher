// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.qacatalog;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Process;
import android.os.UserHandle;

/** Test fixture only. Changes only fixed components owned by this disposable APK. */
public final class CatalogControlReceiver extends BroadcastReceiver {
    private static final String ALPHA_ACTION = "com.dpsmpx.dplauncher.qacatalog.SET_ALPHA_STATE";
    private static final String BETA_ACTION = "com.dpsmpx.dplauncher.qacatalog.SET_BETA_STATE";

    @Override public void onReceive(Context context, Intent intent) {
        if (!isOrderedBroadcast()) return;
        setResultCode(Activity.RESULT_CANCELED);
        boolean alphaAction = ALPHA_ACTION.equals(intent.getAction());
        if ((!alphaAction && !BETA_ACTION.equals(intent.getAction()))
                || (context.getApplicationInfo().flags & ApplicationInfo.FLAG_TEST_ONLY) == 0
                || !Process.myUserHandle().equals(UserHandle.getUserHandleForUid(0))
                || !("ranchu".equals(Build.HARDWARE) || "goldfish".equals(Build.HARDWARE)
                     || Build.FINGERPRINT.startsWith("generic"))) {
            setResultData("fixture guard rejected");
            return;
        }

        int state = intent.getIntExtra("state", -1);
        if (state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                && state != PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) {
            setResultData("invalid fixture state");
            return;
        }
        // Never allow the caller to choose a package or component. This is the
        // APK's own fixed Alpha/Beta aliases; Gamma remains enabled.
        ComponentName component = new ComponentName(context.getPackageName(),
                context.getPackageName() + (alphaAction ? ".Alpha" : ".Beta"));
        try {
            PackageManager pm = context.getPackageManager();
            pm.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP);
            int actual = pm.getComponentEnabledSetting(component);
            setResultData("state=" + actual);
            if (actual == state) setResultCode(Activity.RESULT_OK);
        } catch (RuntimeException error) {
            setResultData(error.getClass().getSimpleName() + ": " + error.getMessage());
        }
    }
}
