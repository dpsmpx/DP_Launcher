// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.qacatalog;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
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

    private static final String POST_ACTION = "com.dpsmpx.dplauncher.qacatalog.POST_QA_NOTIFICATIONS";
    private static final String CLEAR_ACTION = "com.dpsmpx.dplauncher.qacatalog.CLEAR_QA_NOTIFICATIONS";
    private static final String CHANNEL = "dp_qa_notifications";

    private void notificationAction(Context context, boolean post) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (post) {
            if (!manager.areNotificationsEnabled()) throw new IllegalStateException("fixture notifications disabled");
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Disposable QA", NotificationManager.IMPORTANCE_LOW));
            String[] titles = {"DP QA public title", "DP QA secret title", "DP QA summary title"};
            for (int i = 0; i < titles.length; i++) {
                Notification notification = new Notification.Builder(context, CHANNEL)
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setContentTitle(titles[i]).setContentText("Synthetic test notification")
                        .setGroup(CHANNEL).setGroupSummary(i == 2)
                        .setVisibility(i == 1 ? Notification.VISIBILITY_SECRET : Notification.VISIBILITY_PUBLIC)
                        .build();
                manager.notify(7100 + i, notification);
            }
        } else {
            for (int i = 0; i < 3; i++) manager.cancel(7100 + i);
        }
        setResultCode(Activity.RESULT_OK);
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (!isOrderedBroadcast()) return;
        setResultCode(Activity.RESULT_CANCELED);
        boolean alphaAction = ALPHA_ACTION.equals(intent.getAction());
        boolean post = POST_ACTION.equals(intent.getAction());
        boolean clear = CLEAR_ACTION.equals(intent.getAction());
        if ((!alphaAction && !BETA_ACTION.equals(intent.getAction()) && !post && !clear)
                || (context.getApplicationInfo().flags & ApplicationInfo.FLAG_TEST_ONLY) == 0
                || !Process.myUserHandle().equals(UserHandle.getUserHandleForUid(0))
                || !("ranchu".equals(Build.HARDWARE) || "goldfish".equals(Build.HARDWARE)
                     || Build.FINGERPRINT.startsWith("generic"))) {
            setResultData("fixture guard rejected");
            return;
        }

        if (post || clear) {
            try { notificationAction(context, post); }
            catch (RuntimeException error) { setResultData(error.getClass().getSimpleName()); }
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
