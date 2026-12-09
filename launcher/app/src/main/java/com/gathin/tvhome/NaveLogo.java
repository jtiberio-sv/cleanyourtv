package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

/**
 * The Tyber symbol that now and then takes the place of the clock on the Nave's left screen (nave_screens): the
 * version on the robot's chest, with the triangle under the bar, drawn as vectors so it is sharp at any size. Every
 * EVERY_MS it fades in over the time, stays FOR_MS and fades out; while music plays it swells and glows on each kick.
 *
 * <p>The left screen is seen at an angle, so a flat unit across it looks shorter than a flat unit down it. The
 * symbol is drawn that much wider in the flat box ({@link #widthFactor}), so on the glass it keeps its own
 * proportions instead of looking stretched.
 */
final class NaveLogo {
    /** The four pieces (bar, triangle, stem, right arm) as measured on a 479x426 photo of the chest, x/y pairs. */
    static final float[][] PIECES = {
            {72, 22, 349, 22, 295, 99, 23, 99},
            {23, 124, 106, 124, 106, 234},
            {133, 123, 220, 123, 220, 412, 133, 354},
            {257, 123, 316, 123, 380, 23, 470, 23, 347, 207, 347, 355, 257, 418},
    };
    static final float X0 = 23, Y0 = 22, X1 = 470, Y1 = 418;
    /** Width over height of the symbol itself. */
    static final float ASPECT = (X1 - X0) / (Y1 - Y0);
    /** Every 30 s, for 12 s, from 15 s past (and 45 s past) the minute, so the clock is not hidden as it turns. */
    static final long EVERY_MS = 30_000, FOR_MS = 12_000, FADE_MS = 800, AT_MS = 15_000;
    /** The symbol's height in the flat box, and how much it swells on a kick. */
    static final float HEIGHT = 0.8f, PULSE = 0.1f;
    private static final float GLOW = 12, PULSE_GLOW = 22;
    /** The chest's gradient, top left to bottom right: cyan, blue, violet, magenta, pink, orange, yellow. */
    private static final int[] COLORS = {
            0xFF00D9FF, 0xFF3B82F6, 0xFF8B5CF6, 0xFFD946EF, 0xFFEC4899, 0xFFFF8A3D, 0xFFFFCE40};
    private static final float[] STOPS = {0, 0.22f, 0.42f, 0.58f, 0.72f, 0.86f, 1};

    private NaveLogo() {
    }

    /** How much the symbol shows at ms (wall clock): 0 hidden, 1 in full, eased in between. */
    static float amount(long ms) {
        long phase = Math.floorMod(ms - AT_MS, EVERY_MS);
        if (phase >= FOR_MS) return 0;
        float t = phase < FADE_MS ? phase / (float) FADE_MS
                : phase > FOR_MS - FADE_MS ? (FOR_MS - phase) / (float) FADE_MS : 1;
        return t * t * (3 - 2 * t);
    }

    /** How long until amount next changes: a frame while fading, else the next fade. */
    static long nextChangeIn(long ms, long frameMs) {
        long phase = Math.floorMod(ms - AT_MS, EVERY_MS);
        if (phase >= FOR_MS) return EVERY_MS - phase;
        if (phase < FADE_MS || phase >= FOR_MS - FADE_MS) return frameMs;
        return FOR_MS - FADE_MS - phase;
    }

    /**
     * A point of the flat box (u, v from 0 to 1) on the glass, a quad top-left, top-right, bottom-right, bottom-left:
     * the projective map of the unit square onto it (Heckbert).
     */
    static float[] onGlass(float[] g, float u, float v) {
        float sx = g[0] - g[2] + g[4] - g[6], sy = g[1] - g[3] + g[5] - g[7];
        float dx1 = g[2] - g[4], dx2 = g[6] - g[4], dy1 = g[3] - g[5], dy2 = g[7] - g[5];
        float den = dx1 * dy2 - dx2 * dy1;
        float gg = (sx * dy2 - dx2 * sy) / den, h = (dx1 * sy - sx * dy1) / den;
        float a = g[2] - g[0] + gg * g[2], b = g[6] - g[0] + h * g[6];
        float d = g[3] - g[1] + gg * g[3], e = g[7] - g[1] + h * g[7];
        float w = gg * u + h * v + 1;
        return new float[]{(a * u + b * v + g[0]) / w, (d * u + e * v + g[1]) / w};
    }

    /**
     * How much wider than its own shape the symbol is drawn in the flat box (flatW x flatH) of this glass, so that
     * on the glass, around the middle, it has its own proportions.
     */
    static float widthFactor(float[] glass, float flatW, float flatH) {
        float[] c = onGlass(glass, 0.5f, 0.5f);
        float[] x = onGlass(glass, 0.5f + 1 / flatW, 0.5f);
        float[] y = onGlass(glass, 0.5f, 0.5f + 1 / flatH);
        float across = (float) Math.hypot(x[0] - c[0], x[1] - c[1]);
        float down = (float) Math.hypot(y[0] - c[0], y[1] - c[1]);
        return down / across;
    }

    /**
     * The symbol drawn once, centred in a flat box of flatW x flatH: {the symbol with its glow, a wider glow alone
     * that is laid over it on a kick}.
     */
    static Bitmap[] render(float flatW, float flatH, float widthFactor) {
        float h = flatH * HEIGHT, w = h * ASPECT * widthFactor;
        float left = (flatW - w) / 2, top = (flatH - h) / 2;
        Path[] pieces = new Path[PIECES.length];
        float[][] points = new float[PIECES.length][];
        for (int p = 0; p < PIECES.length; p++) {
            float[] src = PIECES[p];
            float[] pts = new float[src.length];
            Path path = new Path();
            for (int i = 0; i < src.length; i += 2) {
                pts[i] = left + (src[i] - X0) / (X1 - X0) * w;
                pts[i + 1] = top + (src[i + 1] - Y0) / (Y1 - Y0) * h;
                if (i == 0) path.moveTo(pts[0], pts[1]);
                else path.lineTo(pts[i], pts[i + 1]);
            }
            path.close();
            pieces[p] = path;
            points[p] = pts;
        }
        // t = 0.6 x + 0.7 y across the symbol's box, shifted so the top-left corner is pure cyan.
        float ax = 0.6f / (1.1f * w), ay = 0.7f / (1.1f * h), len2 = ax * ax + ay * ay;
        float t0 = -0.05f / 1.1f;
        Shader gradient = new LinearGradient(
                left - t0 * ax / len2, top - t0 * ay / len2,
                left + (1 - t0) * ax / len2, top + (1 - t0) * ay / len2,
                COLORS, STOPS, Shader.TileMode.CLAMP);

        Bitmap logo = Bitmap.createBitmap((int) flatW, (int) flatH, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(logo);
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setShader(gradient);
        glow.setAlpha(0xD8);
        glow.setMaskFilter(new BlurMaskFilter(GLOW, BlurMaskFilter.Blur.NORMAL));
        for (Path path : pieces) canvas.drawPath(path, glow);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(gradient);
        for (Path path : pieces) canvas.drawPath(path, fill);
        // Facets: each edge with the middle of its piece makes a face, lit from its slope like a cut gem.
        Paint facet = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (float[] pts : points) facets(canvas, pts, facet);

        Bitmap pulse = Bitmap.createBitmap((int) flatW, (int) flatH, Bitmap.Config.ARGB_8888);
        Paint wide = new Paint(Paint.ANTI_ALIAS_FLAG);
        wide.setShader(gradient);
        wide.setMaskFilter(new BlurMaskFilter(PULSE_GLOW, BlurMaskFilter.Blur.NORMAL));
        Canvas pulseCanvas = new Canvas(pulse);
        for (Path path : pieces) pulseCanvas.drawPath(path, wide);
        return new Bitmap[]{logo, pulse};
    }

    private static void facets(Canvas canvas, float[] pts, Paint paint) {
        int n = pts.length / 2;
        float cx = 0, cy = 0;
        for (int i = 0; i < n; i++) {
            cx += pts[2 * i];
            cy += pts[2 * i + 1];
        }
        cx /= n;
        cy /= n;
        for (int i = 0; i < n; i++) {
            float ax = pts[2 * i], ay = pts[2 * i + 1];
            float bx = pts[(2 * i + 2) % pts.length], by = pts[(2 * i + 3) % pts.length];
            float light = facetLight(ax, ay, bx, by, cx, cy);
            int alpha = Math.round(Math.abs(light) * 45);
            if (alpha < 2) continue;
            paint.setColor(light > 0 ? 0xFFFFFFFF : 0xFF000000);
            paint.setAlpha(alpha);
            Path face = new Path();
            face.moveTo(ax, ay);
            face.lineTo(bx, by);
            face.lineTo(cx, cy);
            face.close();
            canvas.drawPath(face, paint);
        }
    }

    /** From -1 (shadow) to 1 (lit): how the face on edge a-b, sloping out from c, takes the light. */
    static float facetLight(float ax, float ay, float bx, float by, float cx, float cy) {
        float ex = bx - ax, ey = by - ay, len = (float) Math.hypot(ex, ey);
        if (len == 0) return 0;
        float nx = ey / len, ny = -ex / len;
        if (((ax + bx) / 2 - cx) * nx + ((ay + by) / 2 - cy) * ny < 0) {
            nx = -nx;
            ny = -ny;
        }
        return 0.6f * nx + 0.8f * ny;
    }
}
