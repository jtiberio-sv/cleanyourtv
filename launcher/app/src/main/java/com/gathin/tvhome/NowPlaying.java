package com.gathin.tvhome;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.MediaMetadata;
import android.media.audiofx.Visualizer;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/**
 * What plays on the TV, for the Nave's right screen (nave_screens): the title and artist come from the playing media
 * session (Spotify and any other player), which Android hands over only to an enabled notification listener
 * (NowPlayingListener, turned on with `cmd notification allow_listener`). The spectrum comes from a Visualizer on the
 * output mix, which needs RECORD_AUDIO granted (`pm grant`). Without either, that part simply stays empty. Nothing
 * runs while Home is hidden: the sessions are dropped and the Visualizer released in stop().
 */
final class NowPlaying implements MediaSessionManager.OnActiveSessionsChangedListener {
    private static final String TAG = "TvHome.NowPlaying";
    /** The low and high edges of the spectrum, in Hz: kick drum to cymbals. */
    private static final float LOW_HZ = 50, HIGH_HZ = 12_000;
    /** How many dB the bars span below the loudest recent band. */
    private static final float RANGE_DB = 34;
    /** Below this a band is silence (an FFT magnitude of 2 on the Visualizer's 8-bit scale). */
    private static final float NOISE_DB = 6;

    interface Display {
        void showTrack(String title, String artist, boolean playing);

        void showLevels(float[] levels);

        /** The bass of the latest capture, in dB on the waveform's 8-bit scale (see bassDb). */
        void showBass(float db, long ms);

        void stopped();
    }

    private final Context context;
    private final Display display;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ComponentName listener;
    private final List<MediaController> controllers = new ArrayList<>();
    private final float[] levels = new float[NaveScreens.MusicScreen.BARS];
    private MediaSessionManager sessions;
    private Visualizer visualizer;
    private boolean started;
    private boolean warned;
    /** The loudest band lately, in dB; it falls slowly so quiet songs still fill the screen. */
    private float ceiling = 30;

    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            refresh();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            refresh();
        }

        @Override
        public void onSessionDestroyed() {
            refresh();
        }
    };

    NowPlaying(Context context, Display display) {
        this.context = context;
        this.display = display;
        listener = new ComponentName(context, NowPlayingListener.class);
    }

    void start() {
        if (started) return;
        started = true;
        sessions = context.getSystemService(MediaSessionManager.class);
        if (sessions == null) return;
        try {
            sessions.addOnActiveSessionsChangedListener(this, listener, handler);
            onActiveSessionsChanged(sessions.getActiveSessions(listener));
        } catch (SecurityException notAllowed) {
            // The notification listener is not enabled: no titles, and no spectrum without a title either.
            if (!warned) Log.i(TAG, "Notification listener off: cmd notification allow_listener " + listener.flattenToString());
            warned = true;
            sessions = null;
        }
    }

    void stop() {
        if (!started) return;
        started = false;
        if (sessions != null) sessions.removeOnActiveSessionsChangedListener(this);
        sessions = null;
        for (MediaController controller : controllers) controller.unregisterCallback(callback);
        controllers.clear();
        releaseVisualizer();
        display.stopped();
    }

    @Override
    public void onActiveSessionsChanged(List<MediaController> active) {
        for (MediaController controller : controllers) controller.unregisterCallback(callback);
        controllers.clear();
        if (started && active != null) {
            for (MediaController controller : active) {
                controller.registerCallback(callback, handler);
                controllers.add(controller);
            }
        }
        refresh();
    }

    /** The first playing session wins; when none plays, the screen empties and the Visualizer is released. */
    private void refresh() {
        if (!started) return;
        MediaController playing = null;
        for (MediaController controller : controllers) {
            PlaybackState state = controller.getPlaybackState();
            if (state != null && state.getState() == PlaybackState.STATE_PLAYING) {
                playing = controller;
                break;
            }
        }
        if (playing == null) {
            display.showTrack(null, null, false);
            releaseVisualizer();
            return;
        }
        MediaMetadata metadata = playing.getMetadata();
        String title = metadata == null ? null : metadata.getString(MediaMetadata.METADATA_KEY_TITLE);
        String artist = metadata == null ? null : metadata.getString(MediaMetadata.METADATA_KEY_ARTIST);
        if (metadata != null && (artist == null || artist.isEmpty())) {
            artist = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
        }
        display.showTrack(title, artist, true);
        openVisualizer();
    }

    private void openVisualizer() {
        if (visualizer != null) return;
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return;
        try {
            Visualizer next = new Visualizer(0);
            next.setEnabled(false);
            int[] range = Visualizer.getCaptureSizeRange();
            next.setCaptureSize(Math.min(1024, range[1]));
            int rate = Math.min(Visualizer.getMaxCaptureRate(), 20_000);   // mHz: up to 20 captures a second
            next.setDataCaptureListener(new Visualizer.OnDataCaptureListener() {
                @Override
                public void onWaveFormDataCapture(Visualizer v, byte[] waveform, int samplingRate) {
                    if (visualizer != v) return;
                    display.showBass(bassDb(waveform, samplingRate / 1000f), SystemClock.uptimeMillis());
                }

                @Override
                public void onFftDataCapture(Visualizer v, byte[] fft, int samplingRate) {
                    if (visualizer != v) return;
                    ceiling = bands(fft, samplingRate / 1000f, levels, ceiling);
                    display.showLevels(levels);
                }
            }, rate, true, true);
            next.setEnabled(true);
            visualizer = next;
        } catch (RuntimeException unavailable) {
            Log.w(TAG, "No Visualizer on the output mix", unavailable);
        }
    }

    private void releaseVisualizer() {
        if (visualizer == null) return;
        Visualizer old = visualizer;
        visualizer = null;
        try {
            old.setEnabled(false);
        } catch (RuntimeException ignored) {
            // already gone
        }
        old.release();
    }

    /** Where the bass ends for the kick, in Hz: the kick drum's body, under the bass line's upper notes. */
    private static final float KICK_HZ = 150;

    /**
     * The bass of a waveform capture (8-bit unsigned, 128 is silence), in dB: the mean square of the capture run twice
     * through a one-pole low-pass at KICK_HZ. The kick is read here and not on the FFT because the Visualizer's 8-bit
     * FFT overflows on the bass bins of loud music (it halves a value until it fits), so the low bars sit near full
     * all the time and a kick shows no jump there.
     */
    static float bassDb(byte[] waveform, float sampleHz) {
        if (waveform.length == 0 || sampleHz <= 0) return 0;
        float a = (float) (1 - Math.exp(-2 * Math.PI * KICK_HZ / sampleHz));
        float y1 = 0, y2 = 0;
        double sum = 0;
        for (byte b : waveform) {
            float x = (b & 0xFF) - 128;
            y1 += a * (x - y1);
            y2 += a * (y1 - y2);
            sum += y2 * y2;
        }
        return (float) (10 * Math.log10(sum / waveform.length + 1e-3));
    }

    /**
     * Groups an FFT capture (Visualizer layout: DC, Nyquist, then real and imaginary pairs) into out.length bands spaced
     * evenly on a log scale between LOW_HZ and HIGH_HZ, each 0-1 over RANGE_DB below the ceiling. Returns the next
     * ceiling: it jumps up to a louder band and slides down slowly.
     */
    static float bands(byte[] fft, float sampleHz, float[] out, float ceiling) {
        int bins = fft.length / 2;
        float binHz = sampleHz / fft.length;
        float loudest = 0;
        float ratio = (float) Math.pow(HIGH_HZ / LOW_HZ, 1.0 / out.length);
        float from = LOW_HZ;
        for (int b = 0; b < out.length; b++) {
            float to = from * ratio;
            int first = Math.max(1, (int) (from / binHz));
            int last = Math.min(bins - 1, Math.max(first, (int) (to / binHz)));
            float peak = 0;
            for (int k = first; k <= last; k++) {
                float re = fft[2 * k], im = fft[2 * k + 1];
                peak = Math.max(peak, re * re + im * im);
            }
            float db = peak > 0 ? (float) (10 * Math.log10(peak)) : 0;
            loudest = Math.max(loudest, db);
            out[b] = db;
            from = to;
        }
        float next = loudest > ceiling ? loudest : Math.max(12, ceiling - 0.05f);
        float floor = Math.max(NOISE_DB, next - RANGE_DB);
        for (int b = 0; b < out.length; b++) {
            out[b] = Math.max(0, Math.min(1, (out[b] - floor) / (next - floor)));
        }
        return next;
    }
}
