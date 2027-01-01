// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.qacatalog;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

/** Only the shell on the disposable emulator starts this service while the fixture is visible. */
public final class TaskProbeService extends Service {
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        return START_NOT_STICKY;
    }
}
