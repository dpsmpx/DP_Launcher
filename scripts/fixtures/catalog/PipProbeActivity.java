// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher.qacatalog;

import android.app.Activity;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.content.res.Configuration;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.Icon;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.util.Rational;
import android.view.Surface;
import android.view.TextureView;
import java.io.IOException;
import java.util.Collections;

/** Disposable, DUMP-protected video app, built separately from DP Launcher.
 * One player and one activity instance through PiP and return to fullscreen. */
public final class PipProbeActivity extends Activity implements TextureView.SurfaceTextureListener {
    private static PipProbeActivity current;
    private static int instances;
    private final MediaPlayer player = new MediaPlayer();
    private final int instance = ++instances;
    private Surface surface;
    private boolean ready, resumed, pausedByUser;
    private int frames, leaveHints, entries;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        current = this;
        TextureView texture = new TextureView(this);
        texture.setSurfaceTextureListener(this);
        setContentView(texture);
        try (AssetFileDescriptor clip = getAssets().openFd("pip.mp4")) {
            player.setDataSource(clip.getFileDescriptor(),clip.getStartOffset(),clip.getLength());
            player.setLooping(true);
            player.prepare();
            ready = true;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        setPictureInPictureParams(params());
    }

    private PictureInPictureParams params() {
        int image = pausedByUser ? android.R.drawable.ic_media_play : android.R.drawable.ic_media_pause;
        PendingIntent toggle = PendingIntent.getBroadcast(this,1,
                new Intent(this,Control.class).setAction("qa.toggle"),PendingIntent.FLAG_IMMUTABLE);
        RemoteAction action = new RemoteAction(Icon.createWithResource(this,image),
                pausedByUser ? "Play" : "Pause","Playback",toggle);
        PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(16,9)).setActions(Collections.singletonList(action));
        if (Build.VERSION.SDK_INT >= 31) builder.setAutoEnterEnabled(!pausedByUser);
        return builder.build();
    }

    private void updatePlayback() {
        if (!ready) return;
        boolean play = surface != null && !pausedByUser && (resumed || isInPictureInPictureMode());
        if (play && !player.isPlaying()) player.start();
        if (!play && player.isPlaying()) player.pause();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        updatePlayback();
    }

    @Override protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        leaveHints++;
        if (Build.VERSION.SDK_INT < 31 && ready && player.isPlaying() && !isInPictureInPictureMode()) {
            enterPictureInPictureMode(params());
        }
    }

    @Override protected void onPause() {
        resumed = false;
        super.onPause();
    }

    @Override protected void onStop() {
        updatePlayback();
        super.onStop();
    }

    @Override public void onPictureInPictureModeChanged(boolean pip, Configuration config) {
        super.onPictureInPictureModeChanged(pip,config);
        if (pip) entries++;
        updatePlayback();
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture texture,int width,int height) {
        surface = new Surface(texture);
        player.setSurface(surface);
        updatePlayback();
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture,int width,int height) {}
    @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) { frames++; }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        if (ready) player.setSurface(null);
        if (surface != null) surface.release();
        surface = null;
        return true;
    }

    @Override protected void onDestroy() {
        if (current == this) current = null;
        ready = false;
        player.release();
        if (surface != null) surface.release();
        surface = null;
        super.onDestroy();
    }

    /** Test-only state from the video app itself, including actual rendered frames. */
    public static final class Control extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            PipProbeActivity a = current;
            if (a == null || !a.ready) return;
            if ("qa.toggle".equals(intent.getAction()) && a.isInPictureInPictureMode()) {
                a.pausedByUser = !a.pausedByUser;
                a.updatePlayback();
                a.setPictureInPictureParams(a.params());
            }
            if (isOrderedBroadcast()) setResultData("video=" + android.os.Process.myPid() + "," +
                    a.getTaskId() + "," + a.instance + "," + a.hasWindowFocus() + "," +
                    a.isInPictureInPictureMode() + "," + a.player.isPlaying() + "," +
                    a.player.getCurrentPosition() + "," + a.frames + "," + a.leaveHints + "," + a.entries);
        }
    }
}
