package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Theme key nave_screens, for the Nave video (wallpaper_video): the two side screens of the cockpit come alive. The
 * left one shows the time and the date, the right one what is playing (title, artist and the spectrum) while a media
 * session plays. Each screen is drawn in a flat box and mapped onto the glass with a perspective matrix, so the text
 * sits in the screen as if the cockpit drew it. The 18 LEDs above the windscreen, dark in the video, light up with
 * the same spectrum, mirrored as in the Ambient app: bass in the two middle LEDs, treble at the ends, with a kick on
 * the bass. Every 30 s the Tyber symbol takes the place of the clock for 12 s (NaveLogo), swelling on the kick
 * while music plays, and the cockpit's own lamps, strip and visors light with the music too (NavePanel). The clock
 * redraws once a minute; the right screen, the LEDs and the panel redraw at about 30 fps only while music plays and
 * Home is in front.
 *
 * <p>Cheap per frame on purpose: text (with its glow) is drawn once into a small bitmap when it changes, and only
 * that bitmap goes through the perspective each frame, since blurred text in perspective is rasterised on the CPU
 * every time. Each layer is laid out over just the rectangle it draws in, so a redraw damages that rectangle and not
 * the whole of Home.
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
    /** How far the halo of a LED reaches, in lens radii, and how much flatter than round the lenses look. */
    static final float LED_HALO = 3, LED_SQUASH = 0.88f;
    /** The Tyber gradient the LEDs take, from the bass in the middle to the treble at the ends. */
    private static final int[] TYBER = {0xFF00D9FF, 0xFF3B82F6, 0xFF8B5CF6, 0xFFD946EF, 0xFFEC4899};
    private static final int CYAN = 0xFF8CEBFF;
    private static final long FRAME_MS = 33;

    private final ClockScreen clock;
    private final MusicScreen music;
    private final Layer[] layers;
    private final NowPlaying nowPlaying;
    private boolean started;

    /** {@code keys}: nave_buttons, whose keys take the place of the four lamps under the map (NaveButtons.Tray). */
    NaveScreens(Context context, FrameLayout root, int index, boolean keys) {
        Typeface medium = font(context, R.font.outfit_medium);
        Typeface regular = font(context, R.font.outfit_regular);
        clock = new ClockScreen(context, medium, regular);
        LedRow leds = new LedRow(context);
        music = new MusicScreen(context, medium, regular);
        leds.music = music;
        clock.music = music;
        NavePanel.Light[][] groups = keys ? NavePanel.withoutFootLamps(NavePanel.groups()) : NavePanel.groups();
        layers = new Layer[3 + groups.length + (keys ? 1 : 0)];
        layers[0] = clock;
        layers[1] = music;
        layers[2] = leds;
        for (int g = 0; g < groups.length; g++) {
            NavePanel.Glow glow = new NavePanel.Glow(context, groups[g]);
            glow.music = music;
            layers[3 + g] = glow;
        }
        if (keys) layers[layers.length - 1] = new NaveButtons.Tray(context);
        music.followers = layers;
        for (int i = 0; i < layers.length; i++) root.addView(layers[i], index + i, new FrameLayout.LayoutParams(0, 0));
        // Each layer covers only its own rectangle of Home, worked out from Home's size.
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) root.post(() -> placeAll(layers, r - l, b - t));
        });
        if (root.getWidth() > 0) root.post(() -> placeAll(layers, root.getWidth(), root.getHeight()));
        nowPlaying = new NowPlaying(context, music);
    }

    private static void placeAll(Layer[] layers, int width, int height) {
        for (Layer layer : layers) layer.place(width, height);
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
        for (Layer layer : layers) layer.setVisibility(View.GONE);
    }

    private static Typeface font(Context context, int id) {
        try {
            return context.getResources().getFont(id);
        } catch (Exception missing) {
            return Typeface.DEFAULT;
        }
    }

    /** The scale and offset of the video on a view of width x height: {scale, dx, dy}. */
    static float[] videoOnView(float width, float height) {
        float scale = Math.max(width / VIDEO_W, height / VIDEO_H);
        return new float[]{scale, (width - VIDEO_W * scale) / 2, (height - VIDEO_H * scale) / 2};
    }

    /**
     * The matrix from the flat box to the glass on a view of width x height, where the video is scaled to cover it
     * and centred (MediaPlayer's VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING).
     */
    static float[] glassOnView(float[] glass, float width, float height) {
        float[] v = videoOnView(width, height);
        float[] out = new float[8];
        for (int i = 0; i < 8; i += 2) {
            out[i] = glass[i] * v[0] + v[1];
            out[i + 1] = glass[i + 1] * v[0] + v[2];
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

    /** The rectangle the LED row and its halos cover on a view of width x height: {left, top, right, bottom}. */
    static float[] ledArea(float width, float height) {
        float[] v = videoOnView(width, height);
        float[] area = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (int i = 0; i < LEDS; i++) {
            float[] led = led(i);
            float x = led[0] * v[0] + v[1], y = led[1] * v[0] + v[2], reach = led[2] * v[0] * LED_HALO;
            area[0] = Math.min(area[0], x - reach);
            area[1] = Math.min(area[1], y - reach * LED_SQUASH);
            area[2] = Math.max(area[2], x + reach);
            area[3] = Math.max(area[3], y + reach * LED_SQUASH);
        }
        return area;
    }

    /** "TER · 8 DEZ": weekday and month without the abbreviation dot, in capitals, in the TV's language. */
    static String dateLabel(LocalDateTime now, Locale locale) {
        String day = DateTimeFormatter.ofPattern("EEE", locale).format(now).replace(".", "");
        String month = DateTimeFormatter.ofPattern("MMM", locale).format(now).replace(".", "");
        return (day + " · " + now.getDayOfMonth() + " " + month).toUpperCase(locale);
    }

    /**
     * A view laid out over just the part of Home it draws in. Subclasses draw in Home's coordinates; the view shifts
     * the canvas by its own position.
     */
    @SuppressLint("ViewConstructor")   // built in code only
    abstract static class Layer extends View {
        private int homeW, homeH;
        private float left, top;

        Layer(Context context) {
            super(context);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void place(int width, int height) {
            if (width <= 0 || height <= 0 || (width == homeW && height == homeH)) return;
            homeW = width;
            homeH = height;
            RectF area = area(width, height);
            int l = Math.max(0, (int) Math.floor(area.left) - 2), t = Math.max(0, (int) Math.floor(area.top) - 2);
            int r = Math.min(width, (int) Math.ceil(area.right) + 2);
            int b = Math.min(height, (int) Math.ceil(area.bottom) + 2);
            left = l;
            top = t;
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(Math.max(0, r - l), Math.max(0, b - t));
            params.gravity = Gravity.TOP | Gravity.LEFT;
            params.leftMargin = l;
            params.topMargin = t;
            setLayoutParams(params);
            placed(width, height);
            invalidate();
        }

        /** The rectangle this layer draws in, on Home of width x height. */
        abstract RectF area(int width, int height);

        /** Home's size is known: build what depends on it. */
        abstract void placed(int width, int height);

        @Override
        protected final void onDraw(Canvas canvas) {
            if (homeW == 0) return;
            int save = canvas.save();
            canvas.translate(-left, -top);
            drawHome(canvas);
            canvas.restoreToCount(save);
        }

        abstract void drawHome(Canvas canvas);

        /** Whether a music frame should redraw this layer now. */
        boolean followsMusic() {
            return true;
        }
    }

    /**
     * One side screen: a flat box mapped onto its glass. The text goes into a bitmap of the flat box when it changes
     * (drawText), and each draw puts that bitmap, and anything live (drawLive), through the perspective.
     */
    @SuppressLint("ViewConstructor")   // built in code only
    private abstract static class Screen extends Layer {
        private final float[] glass;
        private final Matrix matrix = new Matrix();
        private final float[] flat = {0, 0, FLAT_W, 0, FLAT_W, FLAT_H, 0, FLAT_H};
        private final Bitmap textBitmap = Bitmap.createBitmap((int) FLAT_W, (int) FLAT_H, Bitmap.Config.ARGB_8888);
        private final Canvas textCanvas = new Canvas(textBitmap);
        private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private boolean hasText;

        Screen(Context context, float[] glass) {
            super(context);
            this.glass = glass;
        }

        @Override
        RectF area(int width, int height) {
            float[] g = glassOnView(glass, width, height);
            RectF area = new RectF(g[0], g[1], g[0], g[1]);
            for (int i = 2; i < 8; i += 2) area.union(g[i], g[i + 1]);
            return area;
        }

        @Override
        void placed(int width, int height) {
            matrix.setPolyToPoly(flat, 0, glassOnView(glass, width, height), 0, 4);
        }

        /** Redraws the text bitmap with drawText and shows it. */
        final void refreshText() {
            textBitmap.eraseColor(Color.TRANSPARENT);
            hasText = drawText(textCanvas);
            invalidate();
        }

        /** How opaque the text is, 0-255. */
        int textAlpha() {
            return 255;
        }

        /** Draws the text of the flat box; false when there is none. */
        abstract boolean drawText(Canvas canvas);

        /** What changes every frame, in the flat box. */
        void drawLive(Canvas canvas) {
        }

        @Override
        final void drawHome(Canvas canvas) {
            int save = canvas.save();
            canvas.concat(matrix);
            int alpha = textAlpha();
            if (hasText && alpha > 0) {
                bitmapPaint.setAlpha(alpha);
                canvas.drawBitmap(textBitmap, 0, 0, bitmapPaint);
            }
            drawLive(canvas);
            canvas.restoreToCount(save);
        }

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

    /**
     * The left screen: the time, large, and the date under it. Redraws on the minute while Home is in front, and
     * every 30 s gives way to the Tyber symbol for 12 s (NaveLogo).
     */
    @SuppressLint("ViewConstructor")   // built in code only
    private static final class ClockScreen extends Screen {
        private final TextPaint time, date;
        private final Runnable tick = this::tick;
        private final Runnable logoTick = this::logoTick;
        private final Bitmap logo, logoPulse;
        private final Paint logoPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private String timeText = "", dateText = "";
        /** How much the symbol shows, 0-1; the time fades by as much. */
        private float logoAmount;
        MusicScreen music;

        ClockScreen(Context context, Typeface medium, Typeface regular) {
            super(context, LEFT);
            time = text(medium, 150, CYAN);
            date = text(regular, 50, (CYAN & 0x00FFFFFF) | 0xD2000000);
            Bitmap[] symbol = NaveLogo.render(FLAT_W, FLAT_H, NaveLogo.widthFactor(LEFT, FLAT_W, FLAT_H));
            logo = symbol[0];
            logoPulse = symbol[1];
        }

        void start() {
            tick();
            logoTick();
        }

        void stop() {
            removeCallbacks(tick);
            removeCallbacks(logoTick);
        }

        /** Follows the symbol's fades; while it shows in full, music frames redraw it for the kick. */
        private void logoTick() {
            removeCallbacks(logoTick);
            long now = System.currentTimeMillis();
            float next = NaveLogo.amount(now);
            if (next != logoAmount) {
                logoAmount = next;
                invalidate();
            }
            postDelayed(logoTick, Math.max(1, NaveLogo.nextChangeIn(now, FRAME_MS)));
        }

        @Override
        boolean followsMusic() {
            return logoAmount > 0;
        }

        @Override
        int textAlpha() {
            return Math.round(255 * (1 - logoAmount));
        }

        @Override
        void drawLive(Canvas canvas) {
            if (logoAmount <= 0) return;
            float kick = music != null && music.playing() ? music.kick() : 0;
            int save = canvas.save();
            float scale = 1 + NaveLogo.PULSE * kick;
            canvas.scale(scale, scale, FLAT_W / 2, FLAT_H / 2);
            logoPaint.setAlpha(Math.round(255 * logoAmount));
            canvas.drawBitmap(logo, 0, 0, logoPaint);
            if (kick > 0.02f) {
                logoPaint.setAlpha(Math.round(255 * logoAmount * kick));
                canvas.drawBitmap(logoPulse, 0, 0, logoPaint);
            }
            canvas.restoreToCount(save);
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
                refreshText();
            }
            long ms = 60_000L - (System.currentTimeMillis() % 60_000L) + 50;
            postDelayed(tick, ms);
        }

        @Override
        boolean drawText(Canvas canvas) {
            if (timeText.isEmpty()) return false;
            canvas.drawText(timeText, FLAT_W / 2, 172, time);
            canvas.drawText(dateText, FLAT_W / 2, 262, date);
            return true;
        }
    }

    /**
     * The right screen: title and artist of what is playing, and the spectrum below them. Empty when nothing plays,
     * so the screen looks as the video has it.
     */
    @SuppressLint("ViewConstructor")   // built in code only
    static final class MusicScreen extends Screen implements NowPlaying.Display {
        /** The layers a music frame redraws (this one among them), each when it follows the music. */
        Layer[] followers = {};
        static final int BARS = 18;
        private static final float BAR_X0 = 40, BAR_X1 = FLAT_W - 40, BAR_BASE = 270, BAR_MAX = 140, BAR_GAP = 0.32f;
        private final TextPaint title, artist;
        private final Paint bars = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] target = new float[BARS];
        private final float[] shown = new float[BARS];
        private final Runnable frame = this::frame;
        private String titleText = "", artistText = "";
        private boolean playing;
        /** Finds the kicks in the bass of the waveform captures. */
        private final Kick kicks = new Kick();
        /** The LEDs: each spectrum pair through its own automatic gain, then quick to fall (see LedGain). */
        private final LedGain[] ledGains = new LedGain[BARS / 2];
        private final float[] leds = new float[BARS / 2];

        {
            for (int i = 0; i < ledGains.length; i++) ledGains[i] = new LedGain();
        }
        /** The kick: 1 on a beat, then fading frame by frame. */
        private float kick;

        MusicScreen(Context context, Typeface medium, Typeface regular) {
            super(context, RIGHT);
            title = text(medium, 52, CYAN);
            artist = text(regular, 38, 0xC8D9B8FF);
            bars.setShader(new LinearGradient(BAR_X0, 0, BAR_X1, 0,
                    new int[]{0xFF00D9FF, 0xFF8B5CF6, 0xFFD946EF}, null, Shader.TileMode.CLAMP));
        }

        @Override
        public void showTrack(String nextTitle, String nextArtist, boolean nowPlaying) {
            String nextTitleText = nextTitle == null ? "" : nextTitle;
            String nextArtistText = nextArtist == null ? "" : nextArtist;
            boolean was = playing;
            playing = nowPlaying && !nextTitleText.isEmpty();
            if (!nextTitleText.equals(titleText) || !nextArtistText.equals(artistText) || was != playing) {
                titleText = nextTitleText;
                artistText = nextArtistText;
                refreshText();
            }
            if (!playing) {
                java.util.Arrays.fill(target, 0);
                java.util.Arrays.fill(shown, 0);
                java.util.Arrays.fill(leds, 0);
                for (LedGain gain : ledGains) gain.reset();
                kicks.reset();
                kick = 0;
                removeCallbacks(frame);
            } else if (!was) {
                frame();
            }
            invalidateFollowers(true);
        }

        @Override
        public void showLevels(float[] levels) {
            System.arraycopy(levels, 0, target, 0, BARS);
        }

        @Override
        public void showBass(float db, long ms) {
            if (playing && kicks.hit(db, ms)) kick = 1;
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
            for (int i = 0; i < leds.length; i++) {
                float lit = ledGains[i].level(Math.max(target[2 * i], target[2 * i + 1]));
                leds[i] = lit > leds[i] ? lit : leds[i] * LedGain.FALL;
            }
            invalidateFollowers(false);
            kick *= 0.8f;
            postDelayed(frame, FRAME_MS);
        }

        /** Redraws this screen and the layers that follow the music (all of them when the music starts or stops). */
        private void invalidateFollowers(boolean all) {
            invalidate();
            for (Layer layer : followers) {
                if (layer != this && (all || layer.followsMusic())) layer.invalidate();
            }
        }

        /** The kick, 1 on a beat then fading to 0. */
        float kick() {
            return kick;
        }

        /** How lit a panel light is (see NavePanel), 0 and up (past 1 it stays at full). */
        float panelLevel(int level) {
            switch (level) {
                case NavePanel.KICK:
                    return kick;
                case NavePanel.BASS:
                    // The low bars sit near full on loud music (see NowPlaying.bassDb), so the strip rests dim
                    // and flares with the kick.
                    return 0.25f + 0.9f * kick;
                case NavePanel.ALL: {
                    float sum = 0;
                    for (float bar : shown) sum += bar;
                    return sum / BARS * 1.6f;
                }
                default:
                    return (float) Math.pow(bandLevel(shown, level), 1.5) * 1.15f;
            }
        }

        boolean playing() {
            return playing;
        }

        /**
         * A kick is the bass of a capture jumping KICK_DB over its recent average and over the capture before it, at
         * most one each MIN_GAP_MS (a kick's tail spans two or three captures). Tried on a 124 BPM track decoded as the
         * Visualizer gives it: one hit on each beat, where the FFT's low bars caught one beat in six.
         */
        static final class Kick {
            static final float KICK_DB = 2.5f, RISE_DB = 1, QUIET_DB = 12, AVERAGE = 0.08f;
            static final long MIN_GAP_MS = 180;
            private float average = Float.NaN, last;
            private long lastHit = Long.MIN_VALUE / 2;

            boolean hit(float db, long ms) {
                if (Float.isNaN(average)) average = last = db;
                boolean hit = db > QUIET_DB && db - average > KICK_DB && db - last > RISE_DB
                        && ms - lastHit >= MIN_GAP_MS;
                if (hit) lastHit = ms;
                average += (db - average) * AVERAGE;
                last = db;
                return hit;
            }

            void reset() {
                average = Float.NaN;
                lastHit = Long.MIN_VALUE / 2;
            }
        }

        /** The loudest bar of band (0-3) of the spectrum, bass to treble, the bars split as evenly as they go. */
        static float bandLevel(float[] bars, int band) {
            float max = 0;
            for (int i = band * bars.length / 4; i < (band + 1) * bars.length / 4; i++) max = Math.max(max, bars[i]);
            return max;
        }

        /**
         * How lit the LEDs of spectrum pair bar are, 0 and up (past 1 they stay at full): a little of the bar as it
         * is, most of it its swing (LedGain), and the kick on the bass.
         */
        float ledLevel(int bar) {
            float level = Math.max(shown[2 * bar], shown[2 * bar + 1]);
            return 0.25f * level + leds[bar] + (bar < 2 ? 0.6f * kick : 0);
        }

        /**
         * The LEDs' automatic gain for one spectrum pair. The bars sit on a fixed RANGE_DB scale, where loud music keeps
         * a bar wavering between, say, 0.7 and 0.9, and the LEDs barely moved. Here each pair follows its own recent
         * floor (rising slowly to the level, dropping at once) and peak (the other way round), and the level is read
         * between them: that same bar now swings its LEDs from dark to full. MIN_SPAN keeps a near-steady bar from
         * blowing its noise up.
         */
        static final class LedGain {
            static final float DRIFT = 0.03f, MIN_SPAN = 0.15f, FALL = 0.72f;
            private float floor = Float.NaN, peak;

            float level(float value) {
                if (Float.isNaN(floor)) floor = peak = value;
                floor = value < floor ? value : floor + (value - floor) * DRIFT;
                peak = value > peak ? value : peak + (value - peak) * DRIFT;
                return Math.max(0, Math.min(1, (value - floor) / Math.max(MIN_SPAN, peak - floor)));
            }

            void reset() {
                floor = Float.NaN;
            }
        }

        @Override
        boolean drawText(Canvas canvas) {
            if (!playing) return false;
            CharSequence titleFit = TextUtils.ellipsize(titleText, title, FLAT_W - 60, TextUtils.TruncateAt.END);
            CharSequence artistFit = TextUtils.ellipsize(artistText, artist, FLAT_W - 60, TextUtils.TruncateAt.END);
            canvas.drawText(titleFit, 0, titleFit.length(), FLAT_W / 2, 66, title);
            if (artistFit.length() > 0) canvas.drawText(artistFit, 0, artistFit.length(), FLAT_W / 2, 114, artist);
            return true;
        }

        @Override
        void drawLive(Canvas canvas) {
            if (!playing) return;
            float step = (BAR_X1 - BAR_X0) / BARS;
            float width = step * (1 - BAR_GAP);
            for (int i = 0; i < BARS; i++) {
                float h = Math.max(4, shown[i] * BAR_MAX);
                float x = BAR_X0 + i * step + (step - width) / 2;
                canvas.drawRect(x, BAR_BASE - h, x + width, BAR_BASE, bars);
            }
        }
    }

    /**
     * The LED row above the windscreen. Each LED is a lit lens and the halo it throws on the wall, two radial
     * gradients built once per size in the colour of its spectrum pair; a frame only changes their alpha. Nothing is
     * drawn while no music plays, so the row looks as the video has it (dark).
     */
    @SuppressLint("ViewConstructor")   // built in code only
    static final class LedRow extends Layer {
        private final Paint[] lens = new Paint[LEDS], halo = new Paint[LEDS];
        private final float[] x = new float[LEDS], y = new float[LEDS], r = new float[LEDS];
        MusicScreen music;

        LedRow(Context context) {
            super(context);
        }

        @Override
        RectF area(int width, int height) {
            float[] a = ledArea(width, height);
            return new RectF(a[0], a[1], a[2], a[3]);
        }

        @Override
        void placed(int width, int height) {
            float[] v = videoOnView(width, height);
            for (int i = 0; i < LEDS; i++) {
                float[] led = led(i);
                x[i] = led[0] * v[0] + v[1];
                y[i] = led[1] * v[0] + v[2];
                r[i] = led[2] * v[0];
                int color = tyber(ledBar(i) / (LEDS / 2f - 1));
                int core = blend(color, 0xFFFFFFFF, 0.25f);
                lens[i] = new Paint(Paint.ANTI_ALIAS_FLAG);
                lens[i].setShader(new RadialGradient(x[i], y[i], r[i],
                        new int[]{core, color, color & 0x00FFFFFF}, new float[]{0, 0.8f, 1}, Shader.TileMode.CLAMP));
                halo[i] = new Paint(Paint.ANTI_ALIAS_FLAG);
                halo[i].setShader(new RadialGradient(x[i], y[i], r[i] * LED_HALO,
                        new int[]{(color & 0x00FFFFFF) | 0x66000000, (color & 0x00FFFFFF) | 0x22000000,
                                color & 0x00FFFFFF}, new float[]{0, 0.35f, 1}, Shader.TileMode.CLAMP));
            }
        }

        @Override
        void drawHome(Canvas canvas) {
            if (music == null || !music.playing() || lens[0] == null) return;
            for (int i = 0; i < LEDS; i++) {
                int alpha = Math.round(Math.min(1, music.ledLevel(ledBar(i))) * 255);
                if (alpha < 3) continue;
                halo[i].setAlpha(alpha);
                lens[i].setAlpha(alpha);
                int save = canvas.save();
                // seen from below the lenses are a little flatter than round
                canvas.scale(1, LED_SQUASH, x[i], y[i]);
                canvas.drawCircle(x[i], y[i], r[i] * LED_HALO, halo[i]);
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
