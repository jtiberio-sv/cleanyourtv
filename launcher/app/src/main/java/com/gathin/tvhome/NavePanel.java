package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * The cockpit's own lights, for nave_screens, lit by the music while it plays (dark otherwise, as in the video):
 * <ul>
 *   <li>A: the lilac and the pink square lamp above the side screens, with the overall loudness;</li>
 *   <li>B: the light strip that runs across the panel (cyan on the left, pink on the right), with the bass;</li>
 *   <li>C: the four lamps at the foot of the panel, one band each, bass to treble from the left;</li>
 *   <li>D: the four dark visors above the map, all at once on each kick.</li>
 * </ul>
 * Positions are measured on a 1920x1080 frame of the video. Each light's glow is drawn once into a bitmap when Home's
 * size is known; a frame only changes its alpha. Each group is its own layer over just its rectangle.
 */
final class NavePanel {
    /** What a light follows: a band of four (0-3), or the overall level, the bass, the kick. */
    static final int BAND0 = 0, ALL = 4, BASS = 5, KICK = 6;

    private NavePanel() {
    }

    /** One light: a glass to light (a polygon) or a strip (a polyline), in video coordinates. */
    static final class Light {
        final float[] shape;
        final boolean strip;
        final int color, colorEnd, level;
        /** Blur of the halo, and for a strip its width, in video pixels. */
        final float blur, width;
        /** How bright the glass itself gets, 0-1, over its halo. */
        final float core;

        Light(float[] shape, boolean strip, int color, int colorEnd, int level, float blur, float width, float core) {
            this.shape = shape;
            this.strip = strip;
            this.color = color;
            this.colorEnd = colorEnd;
            this.level = level;
            this.blur = blur;
            this.width = width;
            this.core = core;
        }

        static Light glass(int level, int color, float blur, float core, float... shape) {
            return new Light(shape, false, color, color, level, blur, 0, core);
        }

        static Light strip(int level, int color, int colorEnd, float width, float... shape) {
            return new Light(shape, true, color, colorEnd, level, 16, width, 0.7f);
        }

        /** How far the glow reaches past the shape, in video pixels. */
        float reach() {
            return blur * 2 + width;
        }
    }

    /** The groups of lights, each one layer. */
    static Light[][] groups() {
        return new Light[][]{
                {Light.glass(ALL, 0xFFC48BFF, 14, 0.6f, 441, 762, 485, 757, 485, 784, 441, 789)},
                {Light.glass(ALL, 0xFFFF5CC8, 14, 0.6f, 1435, 757, 1479, 762, 1479, 789, 1435, 784)},
                {Light.strip(BASS, 0xFF3CF0FF, 0xFF9AB8FF, 9,
                        0, 886, 100, 861, 200, 843, 300, 826, 400, 809, 500, 794, 620, 780)},
                {Light.strip(BASS, 0xFFF59BFF, 0xFFFF6BF0, 9,
                        1300, 780, 1420, 794, 1520, 809, 1620, 826, 1720, 843, 1820, 861, 1920, 886)},
                {
                        Light.glass(BAND0, 0xFF2EF2FF, 12, 0.7f, 767, 1070, 824, 1070, 824, 1082, 767, 1082),
                        Light.glass(BAND0 + 1, 0xFFB06CFF, 12, 0.7f, 877, 1070, 933, 1070, 933, 1082, 877, 1082),
                        Light.glass(BAND0 + 2, 0xFF2EF2FF, 12, 0.7f, 986, 1070, 1043, 1070, 1043, 1082, 986, 1082),
                        Light.glass(BAND0 + 3, 0xFF2EF2FF, 12, 0.7f, 1095, 1070, 1152, 1070, 1152, 1082, 1095, 1082),
                },
                {
                        Light.glass(KICK, 0xFF00D9FF, 8, 0.45f, 625, 722, 771, 718, 773, 770, 625, 782),
                        Light.glass(KICK, 0xFF6D74F7, 8, 0.45f, 805, 715, 941, 715, 941, 765, 805, 768),
                        Light.glass(KICK, 0xFFB052F2, 8, 0.45f, 979, 715, 1115, 715, 1115, 768, 979, 765),
                        Light.glass(KICK, 0xFFE447C6, 8, 0.45f, 1149, 718, 1295, 722, 1295, 782, 1147, 770),
                },
        };
    }

    /** The groups without the four lamps at the foot of the panel (the ones that follow a band), for nave_buttons. */
    static Light[][] withoutFootLamps(Light[][] groups) {
        java.util.List<Light[]> kept = new java.util.ArrayList<>();
        for (Light[] group : groups) if (group[0].level >= ALL) kept.add(group);
        return kept.toArray(new Light[0][]);
    }

    /** The rectangle a group and its glow cover on a view of width x height: {left, top, right, bottom}. */
    static float[] area(Light[] group, float width, float height) {
        float[] v = NaveScreens.videoOnView(width, height);
        float[] area = {Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (Light light : group) {
            float reach = light.reach() * v[0];
            for (int i = 0; i < light.shape.length; i += 2) {
                float x = light.shape[i] * v[0] + v[1], y = light.shape[i + 1] * v[0] + v[2];
                area[0] = Math.min(area[0], x - reach);
                area[1] = Math.min(area[1], y - reach);
                area[2] = Math.max(area[2], x + reach);
                area[3] = Math.max(area[3], y + reach);
            }
        }
        return area;
    }

    /** One group of lights as a layer. */
    @SuppressLint("ViewConstructor")   // built in code only
    static final class Glow extends NaveScreens.Layer {
        private final Light[] lights;
        private final Bitmap[] bitmaps;
        private final float[] bx, by;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        NaveScreens.MusicScreen music;

        Glow(Context context, Light[] lights) {
            super(context);
            this.lights = lights;
            bitmaps = new Bitmap[lights.length];
            bx = new float[lights.length];
            by = new float[lights.length];
        }

        @Override
        RectF area(int width, int height) {
            float[] a = NavePanel.area(lights, width, height);
            return new RectF(a[0], a[1], a[2], a[3]);
        }

        @Override
        void placed(int width, int height) {
            float[] v = NaveScreens.videoOnView(width, height);
            for (int i = 0; i < lights.length; i++) {
                if (bitmaps[i] != null) bitmaps[i].recycle();
                float[] a = NavePanel.area(new Light[]{lights[i]}, width, height);
                int w = Math.max(1, (int) Math.ceil(a[2] - a[0])), h = Math.max(1, (int) Math.ceil(a[3] - a[1]));
                bx[i] = a[0];
                by[i] = a[1];
                bitmaps[i] = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                draw(new Canvas(bitmaps[i]), lights[i], v[0], v[1] - a[0], v[2] - a[1]);
            }
        }

        /** Draws the light lit in full, its video coordinates scaled by s and shifted by dx, dy. */
        private static void draw(Canvas canvas, Light light, float s, float dx, float dy) {
            Path path = new Path();
            float[] pts = light.shape;
            for (int i = 0; i < pts.length; i += 2) {
                float x = pts[i] * s + dx, y = pts[i + 1] * s + dy;
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
            halo.setMaskFilter(new BlurMaskFilter(light.blur * s, BlurMaskFilter.Blur.NORMAL));
            Paint core = new Paint(Paint.ANTI_ALIAS_FLAG);
            int lit = NaveScreens.LedRow.blend(light.color, 0xFFFFFFFF, 0.35f);
            if (light.strip) {
                float x0 = pts[0] * s + dx, x1 = pts[pts.length - 2] * s + dx;
                halo.setStyle(Paint.Style.STROKE);
                halo.setStrokeWidth(light.width * 2.2f * s);
                halo.setStrokeCap(Paint.Cap.ROUND);
                halo.setShader(new LinearGradient(x0, 0, x1, 0, light.color, light.colorEnd, Shader.TileMode.CLAMP));
                core.setStyle(Paint.Style.STROKE);
                core.setStrokeWidth(light.width * 0.6f * s);
                core.setStrokeCap(Paint.Cap.ROUND);
                core.setStrokeJoin(Paint.Join.ROUND);
                core.setShader(new LinearGradient(x0, 0, x1, 0, lit,
                        NaveScreens.LedRow.blend(light.colorEnd, 0xFFFFFFFF, 0.35f), Shader.TileMode.CLAMP));
            } else {
                path.close();
                halo.setColor(light.color);
                core.setColor(lit);
            }
            // the halo a little stronger than the glass, so a lit visor still shows the dark frame around it
            halo.setAlpha(Math.round(Math.min(1, light.core + 0.25f) * 255));
            canvas.drawPath(path, halo);
            core.setAlpha(Math.round(light.core * 255));
            canvas.drawPath(path, core);
        }

        @Override
        void drawHome(Canvas canvas) {
            if (music == null || !music.playing()) return;
            for (int i = 0; i < lights.length; i++) {
                if (bitmaps[i] == null) continue;
                int alpha = Math.round(Math.min(1, music.panelLevel(lights[i].level)) * 255);
                if (alpha < 3) continue;
                paint.setAlpha(alpha);
                canvas.drawBitmap(bitmaps[i], bx[i], by[i], paint);
            }
        }
    }
}
