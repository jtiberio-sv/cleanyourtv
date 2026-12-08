package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Theme key nave_screens, for the Nave video (wallpaper_video): the two side screens of the cockpit come alive. The
 * left one shows the time and the date, the right one what is playing (title, artist and the spectrum) while a media
 * session plays. Each screen is a view drawn in a flat box and mapped onto the glass with a perspective matrix, so
 * the text sits in the screen as if the cockpit drew it. The 18 LEDs above the windscreen, dark in the video, light
 * up with the same spectrum, mirrored as in the Ambient app: bass in the two middle LEDs, treble at the ends, with a
 * kick on the bass. The clock redraws once a minute; the right screen and the LEDs redraw at about 30 fps only while
 * music plays and Home is in front.
 */
final class NaveScreens {
    /** The glass of each screen in the 1920x1080 video: top-left, top-right, bottom-right, bottom-left. */
    static final float[] LEFT = {180, 860, 504, 807, 517, 960, 177, 1052};
    static final float[] RIGHT = {1416, 807, 1740, 860, 1743, 1052, 1403, 960};
    static final float VIDEO_W = 1920, VIDEO_H = 1080;
    /** The flat box each screen is drawn in before the perspective. */
    static final float FLAT_W = 680, FLAT_H = 300;
    /**
     * The LED row above the windscreen in the 1920x1080 video, measured on a frame: 18 lenses evenly spaced on one
     * line, the ones at the ends larger because the wall curves towards the camera.
     */
    static final int LEDS = 18;
    static final float LED_X0 = 362.5f, LED_X1 = 1556.5f, LED_Y = 36.5f, LED_R_MID = 15, LED_R_END = 19;
    /** The Tyber gradient the LEDs take, from the bass in the middle to the treble at the ends. */
    private static final int[] TYBER = {0xFF00D9FF, 0xFF3B82F6, 0xFF8B5CF6, 0xFFD946EF, 0xFFEC4899};
    private static final int CYAN = 0xFF8CEBFF;
    private static final long FRAME_MS = 33;

    private final ClockScreen clock;
    private final MusicScreen music;
    private final NowPlaying nowPlaying;
    private boolean started;

    NaveScreens(Context context, FrameLayout root, int index) {
        Typeface medium = font(context, R.font.outfit_medium);
        Typeface regular = font(context, R.font.outfit_regular);
        clock = new ClockScreen(context, medium, regular);
        LedRow leds = new LedRow(context);
        music = new MusicScreen(context, medium, regular, leds);
        leds.music = music;
        root.addView(clock, index, fill());
        root.addView(music, index + 1, fill());
        root.addView(leds, index + 2, fill());
        nowPlaying = new NowPlaying(context, music);
    }

    void start() {
        if (started) return;
        started = true;
        clock.start();
        nowPlaying.start();
    }

    void stop() {
        if (!started) return;
        started = false;
        clock.stop();
        nowPlaying.stop();
    }

    void hide() {
        stop();
        clock.setVisibility(View.GONE);
        music.setVisibility(View.GONE);
        music.leds.setVisibility(View.GONE);
    }

    private static Typeface font(Context context, int id) {
        try {
            return context.getResources().getFont(id);
        } catch (Exception missing) {
            return Typeface.DEFAULT;
        }
    }

    private static FrameLayout.LayoutParams fill() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    /**
     * The matrix from the flat box to the glass on a view of width x height, where the video is scaled to cover it
     * and centred (MediaPlayer's VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING).
     */
    static float[] glassOnView(float[] glass, float width, float height) {
        float scale = Math.max(width / VIDEO_W, height / VIDEO_H);
        float dx = (width - VIDEO_W * scale) / 2, dy = (height - VIDEO_H * scale) / 2;
        float[] out = new float[8];
        for (int i = 0; i < 8; i += 2) {
            out[i] = glass[i] * scale + dx;
            out[i + 1] = glass[i + 1] * scale + dy;
        }
        return out;
    }

    /** LED i of the row, left to right: its centre and lens radius in the video, {x, y, r}. */
    static float[] led(int i) {
        float middle = (LEDS - 1) / 2f;
        float off = Math.abs(i - middle) / middle;
        float x = LED_X0 + i * (LED_X1 - LED_X0) / (LEDS - 1);
        return new float[]{x, LED_Y, LED_R_MID + (LED_R_END - LED_R_MID) * off * off};
    }

    /** The spectrum pair LED i shows, mirrored: 0 (bass) for the two middle LEDs, LEDS / 2 - 1 (treble) at the ends. */
    static int ledBar(int i) {
        return (int) Math.abs(i - (LEDS - 1) / 2f);
    }

    /** "TER · 8 DEZ": weekday and month without the abbreviation dot, in capitals, in the TV's language. */
    static String dateLabel(LocalDateTime now, Locale locale) {
        String day = DateTimeFormatter.ofPattern("EEE", locale).format(now).replace(".", "");
        String month = DateTimeFormatter.ofPattern("MMM", locale).format(now).replace(".", "");
        return (day + " · " + now.getDayOfMonth() + " " + month).toUpperCase(locale);
    }

    /** A view the size of Home that draws its flat box onto one screen's glass. */
    @SuppressLint("ViewConstructor")   // built in code only
    private abstract static class Screen extends View {
        private final float[] glass;
        private final Matrix matrix = new Matrix();
        private final float[] flat = {0, 0, FLAT_W, 0, FLAT_W, FLAT_H, 0, FLAT_H};

        Screen(Context context, float[] glass) {
            super(context);
            this.glass = glass;
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            matrix.setPolyToPoly(flat, 0, glassOnView(glass, w, h), 0, 4);
        }

        @Override
        protected final void onDraw(Canvas canvas) {
            int save = canvas.save();
            canvas.concat(matrix);
            drawFlat(canvas);
            canvas.restoreToCount(save);
        }

        abstract void drawFlat(Canvas canvas);

        static TextPaint text(Typeface face, float size, int color) {
            TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
            paint.setTypeface(face);
            paint.setTextSize(size);
            paint.setColor(color);
            paint.setTextAlign(Paint.Align.CENTER);
            // The glow of a lit screen: a soft halo in the text's own colour.
            paint.setShadowLayer(size * 0.12f, 0, 0, (color & 0x00FFFFFF) | 0x99000000);
            return paint;
        }
    }

    /** The left screen: the time, large, and the date under it. Redraws on the minute while Home is in front. */
    @SuppressLint("ViewConstructor")   // built in code only
    private static final class ClockScreen extends Screen {
        private final TextPaint time, date;
        private final Runnable tick = this::tick;
        private String timeText = "", dateText = "";

        ClockScreen(Context context, Typeface medium, Typeface regular) {
            super(context, LEFT);
            time = text(medium, 150, CYAN);
            date = text(regular, 50, (CYAN & 0x00FFFFFF) | 0xD2000000);
        }

        void start() {
            tick();
        }

        void stop() {
            removeCallbacks(tick);
        }

        private void tick() {
            removeCallbacks(tick);
            LocalDateTime now = LocalDateTime.now();
            Locale locale = getResources().getConfiguration().getLocales().get(0);
            String pattern = DateFormat.is24HourFormat(getContext()) ? "HH:mm" : "h:mm";
            String nextTime = DateTimeFormatter.ofPattern(pattern, locale).format(now);
            String nextDate = dateLabel(now, locale);
            if (!nextTime.equals(timeText) || !nextDate.equals(dateText)) {
                timeText = nextTime;
                dateText = nextDate;
                invalidate();
            }
            long ms = 60_000L - (System.currentTimeMillis() % 60_000L) + 50;
            postDelayed(tick, ms);
        }

        @Override
        void drawFlat(Canvas canvas) {
            if (timeText.isEmpty()) return;
            canvas.drawText(timeText, FLAT_W / 2, 172, time);
            canvas.drawText(dateText, FLAT_W / 2, 262, date);
        }
    }

    /**
     * The right screen: title and artist of what is playing, and the spectrum below them. Empty when nothing plays,
     * so the screen looks as the video has it.
     */
    @SuppressLint("ViewConstructor")   // built in code only
    static final class MusicScreen extends Screen implements NowPlaying.Display {
        static final int BARS = 18;
        private static final float BAR_X0 = 40, BAR_X1 = FLAT_W - 40, BAR_BASE = 270, BAR_MAX = 140, BAR_GAP = 0.32f;
        private final TextPaint title, artist;
        private final Paint bars = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] target = new float[BARS];
        private final float[] shown = new float[BARS];
        private final Runnable frame = this::frame;
        final LedRow leds;
        private String titleText = "", artistText = "";
        private CharSequence titleFit = "", artistFit = "";
        private boolean playing;
        /** The bass lately, and the kick: 1 when the bass jumps above it, then fading. */
        private float bassAverage, kick;

        MusicScreen(Context context, Typeface medium, Typeface regular, LedRow leds) {
            super(context, RIGHT);
            this.leds = leds;
            title = text(medium, 52, CYAN);
            artist = text(regular, 38, 0xC8D9B8FF);
            bars.setShader(new LinearGradient(BAR_X0, 0, BAR_X1, 0,
                    new int[]{0xFF00D9FF, 0xFF8B5CF6, 0xFFD946EF}, null, Shader.TileMode.CLAMP));
        }

        @Override
        public void showTrack(String nextTitle, String nextArtist, boolean nowPlaying) {
            titleText = nextTitle == null ? "" : nextTitle;
            artistText = nextArtist == null ? "" : nextArtist;
            titleFit = TextUtils.ellipsize(titleText, title, FLAT_W - 60, TextUtils.TruncateAt.END);
            artistFit = TextUtils.ellipsize(artistText, artist, FLAT_W - 60, TextUtils.TruncateAt.END);
            boolean was = playing;
            playing = nowPlaying && !titleText.isEmpty();
            if (!playing) {
                java.util.Arrays.fill(target, 0);
                java.util.Arrays.fill(shown, 0);
                bassAverage = 0;
                kick = 0;
                removeCallbacks(frame);
            } else if (!was) {
                frame();
            }
            invalidate();
            leds.invalidate();
        }

        @Override
        public void showLevels(float[] levels) {
            System.arraycopy(levels, 0, target, 0, BARS);
        }

        @Override
        public void stopped() {
            removeCallbacks(frame);
        }

        /** Bars rise at once and fall smoothly; the screen redraws only while something plays. */
        private void frame() {
            removeCallbacks(frame);
            if (!playing) return;
            for (int i = 0; i < BARS; i++) {
                shown[i] = target[i] > shown[i] ? target[i] : shown[i] * 0.82f + target[i] * 0.18f;
            }
            float bass = Math.max(target[0], Math.max(target[1], target[2]));
            kick = bass - bassAverage > 0.25f ? 1 : kick * 0.8f;
            bassAverage = bassAverage * 0.9f + bass * 0.1f;
            invalidate();
            leds.invalidate();
            postDelayed(frame, FRAME_MS);
        }

        boolean playing() {
            return playing;
        }

        /** How lit the LEDs of spectrum pair bar are, 0 and up (past 1 they stay at full). */
        float ledLevel(int bar) {
            float level = Math.max(shown[2 * bar], shown[2 * bar + 1]);
            return (float) Math.pow(level, 1.5) * 1.15f + (bar < 2 ? 0.6f * kick : 0);
        }

        @Override
        void drawFlat(Canvas canvas) {
            if (!playing) return;
            canvas.drawText(titleFit, 0, titleFit.length(), FLAT_W / 2, 66, title);
            if (artistFit.length() > 0) canvas.drawText(artistFit, 0, artistFit.length(), FLAT_W / 2, 114, artist);
            float step = (BAR_X1 - BAR_X0) / BARS;
            float width = step * (1 - BAR_GAP);
            for (int i = 0; i < BARS; i++) {
                float h = Math.max(4, shown[i] * BAR_MAX);
                float x = BAR_X0 + i * step + (step - width) / 2;
                canvas.drawRoundRect(x, BAR_BASE - h, x + width, BAR_BASE, 3, 3, bars);
            }
        }
    }

    /**
     * The LED row above the windscreen. Each LED is a lit lens and the halo it throws on the wall, two radial
     * gradients built once per size in the colour of its spectrum pair; a frame only changes their alpha. Nothing is
     * drawn while no music plays, so the row looks as the video has it (dark).
     */
    @SuppressLint("ViewConstructor")   // built in code only
    static final class LedRow extends View {
        private static final float HALO = 3, SQUASH = 0.88f;
        private final Paint[] lens = new Paint[LEDS], halo = new Paint[LEDS];
        private final float[] x = new float[LEDS], y = new float[LEDS], r = new float[LEDS];
        MusicScreen music;

        LedRow(Context context) {
            super(context);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            float scale = Math.max(w / VIDEO_W, h / VIDEO_H);
            float dx = (w - VIDEO_W * scale) / 2, dy = (h - VIDEO_H * scale) / 2;
            for (int i = 0; i < LEDS; i++) {
                float[] led = led(i);
                x[i] = led[0] * scale + dx;
                y[i] = led[1] * scale + dy;
                r[i] = led[2] * scale;
                int color = tyber(ledBar(i) / (LEDS / 2f - 1));
                int core = blend(color, 0xFFFFFFFF, 0.25f);
                lens[i] = new Paint(Paint.ANTI_ALIAS_FLAG);
                lens[i].setShader(new RadialGradient(x[i], y[i], r[i],
                        new int[]{core, color, color & 0x00FFFFFF}, new float[]{0, 0.8f, 1}, Shader.TileMode.CLAMP));
                halo[i] = new Paint(Paint.ANTI_ALIAS_FLAG);
                halo[i].setShader(new RadialGradient(x[i], y[i], r[i] * HALO,
                        new int[]{(color & 0x00FFFFFF) | 0x66000000, (color & 0x00FFFFFF) | 0x22000000,
                                color & 0x00FFFFFF}, new float[]{0, 0.35f, 1}, Shader.TileMode.CLAMP));
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (music == null || !music.playing() || lens[0] == null) return;
            for (int i = 0; i < LEDS; i++) {
                int alpha = Math.round(Math.min(1, music.ledLevel(ledBar(i))) * 255);
                if (alpha < 3) continue;
                halo[i].setAlpha(alpha);
                lens[i].setAlpha(alpha);
                int save = canvas.save();
                // seen from below the lenses are a little flatter than round
                canvas.scale(1, SQUASH, x[i], y[i]);
                canvas.drawCircle(x[i], y[i], r[i] * HALO, halo[i]);
                canvas.drawCircle(x[i], y[i], r[i], lens[i]);
                canvas.restoreToCount(save);
            }
        }

        /** The Tyber gradient at t, 0-1. */
        static int tyber(float t) {
            float k = Math.max(0, Math.min(1, t)) * (TYBER.length - 1);
            int i = Math.min(TYBER.length - 2, (int) k);
            return blend(TYBER[i], TYBER[i + 1], k - i);
        }

        static int blend(int a, int b, float t) {
            int out = 0xFF000000;
            for (int shift = 0; shift <= 16; shift += 8) {
                int ca = (a >> shift) & 0xFF, cb = (b >> shift) & 0xFF;
                out |= Math.round(ca + (cb - ca) * t) << shift;
            }
            return out;
        }
    }
}
