package com.gathin.tvhome;

import android.content.Context;
import android.media.MediaPlayer;
import android.util.Log;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.io.File;

/**
 * Theme key wallpaper_video: files/wallpaper.mp4 plays muted and looping behind Home. It draws on a SurfaceView, so
 * the hardware decoder writes straight to a display layer and none of Home's views is redrawn per video frame.
 * The player only exists while Home is in front: leaving Home releases the decoder for the app being opened.
 * With wallpaper_video_start the video starts at that second each time Home comes to the front (the Nave starts in
 * the night, a minute before sunrise), and loops over the whole file from there.
 */
final class WallpaperVideo implements SurfaceHolder.Callback {
    static final String FILE_NAME = "wallpaper.mp4";
    private static final String TAG = "TvHome.Video";

    private final File file;
    private final int startMs;
    private final SurfaceView surface;
    private final View shade;
    /** Runs once if the file cannot be played, so the caller can show the pictures instead. */
    private final Runnable onFailure;
    private SurfaceHolder holder;
    private MediaPlayer player;
    private boolean active;
    private boolean failed;

    WallpaperVideo(Context context, FrameLayout root, File file, int startSeconds, int dim, Runnable onFailure) {
        this.file = file;
        this.startMs = startSeconds * 1000;
        this.onFailure = onFailure;
        surface = new SurfaceView(context);
        surface.setFocusable(false);
        surface.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        surface.getHolder().addCallback(this);
        root.addView(surface, 0, fill());
        // wallpaper_dim as one static view over the video: the window above the video layer does not redraw when
        // a video frame changes, so the shade costs nothing per frame.
        if (dim > 0) {
            shade = new View(context);
            shade.setFocusable(false);
            shade.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            shade.setBackgroundColor((Math.min(90, dim) * 255 / 100) << 24);
            root.addView(shade, 1, fill());
        } else {
            shade = null;
        }
    }

    private static FrameLayout.LayoutParams fill() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    /** How many views this adds at the bottom of the root: the video and, with a dim, its shade. */
    int layers() {
        return shade != null ? 2 : 1;
    }

    void start() {
        active = true;
        open();
    }

    void stop() {
        active = false;
        release();
    }

    @Override
    public void surfaceCreated(SurfaceHolder created) {
        holder = created;
        open();
    }

    @Override
    public void surfaceChanged(SurfaceHolder changed, int format, int width, int height) {
        // MATCH_PARENT on a fixed-size TV: nothing to redo.
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder destroyed) {
        holder = null;
        release();
    }

    private void open() {
        if (!active || failed || player != null || holder == null) return;
        MediaPlayer next = new MediaPlayer();
        try {
            next.setDataSource(file.getPath());
            next.setDisplay(holder);
            next.setLooping(true);
            next.setVolume(0f, 0f);
            next.setOnPreparedListener(prepared -> {
                prepared.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
                if (startMs > 0 && startMs < prepared.getDuration()) {
                    // Start once the decoder is at the start point, so the first frame shown is that one.
                    prepared.setOnSeekCompleteListener(sought -> {
                        sought.setOnSeekCompleteListener(null);
                        if (sought == player) sought.start();
                    });
                    prepared.seekTo(startMs, MediaPlayer.SEEK_CLOSEST_SYNC);
                } else {
                    prepared.start();
                }
            });
            next.setOnErrorListener((failing, what, extra) -> {
                Log.w(TAG, "Cannot play " + file.getName() + ": " + what + "/" + extra);
                fail();
                return true;
            });
            player = next;
            next.prepareAsync();
        } catch (Exception failure) {
            Log.w(TAG, "Cannot open " + file.getName(), failure);
            player = next;
            fail();
        }
    }

    private void release() {
        if (player == null) return;
        player.release();
        player = null;
    }

    private void fail() {
        if (failed) return;
        failed = true;
        release();
        surface.setVisibility(View.GONE);
        if (shade != null) shade.setVisibility(View.GONE);
        if (onFailure != null) onFailure.run();
    }
}
