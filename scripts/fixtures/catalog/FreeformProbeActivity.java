// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.qacatalog;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

/** Temporary launcher entry, enabled only for the isolated freeform test. */
public final class FreeformProbeActivity extends Activity {
    private static FreeformProbeActivity current;
    private static int instances;
    private final int instance = ++instances;
    private int taps;
    private TextView content;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        current = this;
        taps = state == null ? 0 : state.getInt("taps");
        content = new TextView(this);
        content.setBackgroundColor(0xff203854);
        content.setTextColor(0xffffffff);
        content.setGravity(Gravity.CENTER);
        content.setTextSize(25);
        content.setOnClickListener(v -> { taps++; render(); });
        render();
        setContentView(content);
    }

    private void render() { content.setText("Window " + instance + "\n" + taps); }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("taps",taps);
    }

    @Override protected void onDestroy() {
        if (current == this) current = null;
        super.onDestroy();
    }

    public static final class Control extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            if (!isOrderedBroadcast()) return;
            if ("qa.enable".equals(intent.getAction()) || "qa.disable".equals(intent.getAction())) {
                int state = "qa.enable".equals(intent.getAction()) ?
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DEFAULT;
                context.getPackageManager().setComponentEnabledSetting(
                    new ComponentName(context,FreeformProbeActivity.class),state,PackageManager.DONT_KILL_APP);
                setResultData("configured");
            } else if (current != null) {
                Rect b = current.getWindowManager().getCurrentWindowMetrics().getBounds();
                setResultData("window=" + current.getTaskId() + "," + current.instance + "," +
                        current.isInMultiWindowMode() + "," + current.hasWindowFocus() + "," +
                        current.taps + "," + b.left + "," + b.top + "," + b.right + "," + b.bottom);
            }
        }
    }
}
