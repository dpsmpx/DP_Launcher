// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.qacatalog;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

/** Two isolated document windows. State comes from each activity, independent of shell dumps. */
public class SplitProbeActivity extends Activity {
    private static final SplitProbeActivity[] windows = new SplitProbeActivity[2];
    private final int index = this instanceof Second ? 1 : 0;
    private int taps;
    private TextView content;

    public static final class Second extends SplitProbeActivity {}

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        windows[index] = this;
        taps = state == null ? 0 : state.getInt("taps");
        content = new TextView(this);
        content.setBackgroundColor(index == 0 ? 0xff263c64 : 0xff274f4a);
        content.setGravity(Gravity.CENTER);
        content.setTextColor(Color.WHITE);
        content.setTextSize(26);
        content.setOnClickListener(v -> { taps++; render(); });
        render();
        setContentView(content);
    }

    private void render() {
        content.setText("Document " + (index + 1) + "\n" + taps);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("taps",taps);
    }

    @Override protected void onDestroy() {
        if (windows[index] == this) windows[index] = null;
        super.onDestroy();
    }

    private String status() {
        Rect b = getWindowManager().getCurrentWindowMetrics().getBounds();
        return getTaskId() + "," + isInMultiWindowMode() + "," + hasWindowFocus() + "," +
                taps + "," + b.left + "," + b.top + "," + b.right + "," + b.bottom;
    }

    /** Test-only explicit receiver, requires DUMP in the fixture manifest. */
    public static final class State extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            if (isOrderedBroadcast() && windows[0] != null && windows[1] != null) {
                setResultData("documents=" + windows[0].status() + ";" + windows[1].status());
            }
        }
    }
}
