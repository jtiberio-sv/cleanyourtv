package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/**
 * Theme key nave_buttons, for the Nave wallpaper: the top-bar buttons (volume, eye, gear) become keys at the foot of
 * the cockpit's centre panel, under the map, in place of the four little lamps there: a patch in the panel's own
 * colours (Tray, a layer of NaveScreens) paints the lamps out, and the keys sit on the bare panel, centred, at the
 * lamps' own pitch. Each key is drawn level
 * (metal edge, dark glass, cyan icon); focus lights the edge and a cyan halo instead of the white pill.
 *
 * <p>Only the drawing and the place on screen change: the buttons stay in the top bar's layout, so the focus order,
 * the keys and the menus anchored to them work as before.
 */
final class NaveButtons {
    /** A key's size, the keys' pitch (the four lamps') and their centre line, in pixels of the 1920x1080 video. */
    static final float KEY_W = 88, KEY_H = 40, PITCH = 109.5f, Y = 1045, CENTRE_X = 960;
    /**
     * The patch over the four lamps (767-1152 across, 1067 down to the frame's edge, glowing a few pixels around), with
     * its feathered edge: it fades out over TRAY_FEATHER on all four sides. The bottom one falls past the frame's edge.
     */
    static final float[] TRAY = {740, 1044, 1180, 1092};
    static final float TRAY_FEATHER = 12;
    /** The panel's colour at the patch's edges, row by row (video y, then RGB): the mean of 24 frames over the loop. */
    static final int[][] PANEL_ROWS = {
            {1036, 43, 43, 45}, {1044, 43, 42, 45}, {1052, 42, 42, 45}, {1058, 40, 41, 45},
            {1064, 36, 39, 43}, {1070, 32, 36, 41}, {1076, 28, 33, 38}, {1080, 26, 31, 36}};
    /** How far the focus halo reaches past the key's edge, in video pixels, before FOCUS_SCALE: 3 rings 2.2 apart, 3 wide. */
    static final float HALO = 3 * 2.2f + 1.5f;
    /** The key's face width before the view is scaled to the video, in dp; the view is 42dp, room for the halo. */
    static final float FACE_DP = 32;
    /** The icon's height, in video pixels. */
    static final float ICON_PX = 20;
    /** How much a focused button swells. */
    static final float FOCUS_SCALE = 1.06f;

    private static final int[][] STATES = {{android.R.attr.state_focused}, {}};
    private static final ColorStateList ICON = new ColorStateList(STATES, new int[]{0xFFC8F6FF, 0xFF7CCDE6});

    private NaveButtons() {
    }

    /** The centre of button {@code index} of {@code count} (0 = leftmost) in the 1920x1080 video. */
    static float[] slot(int index, int count) {
        return new float[]{CENTRE_X + (index - (count - 1) / 2f) * PITCH, Y};
    }

    /** Half the width a key takes on screen, in video pixels. */
    static float halfWidth() {
        return KEY_W / 2;
    }

    /** The panel's colour (opaque ARGB) at row {@code y} of the video, between the measured rows. */
    static int panelColour(float y) {
        int[][] rows = PANEL_ROWS;
        if (y <= rows[0][0]) return argb(255, rows[0][1], rows[0][2], rows[0][3]);
        for (int i = 1; i < rows.length; i++) {
            if (y > rows[i][0]) continue;
            float t = (y - rows[i - 1][0]) / (rows[i][0] - rows[i - 1][0]);
            int[] a = rows[i - 1], b = rows[i];
            return argb(255, mix(a[1], b[1], t), mix(a[2], b[2], t), mix(a[3], b[3], t));
        }
        int[] last = rows[rows.length - 1];
        return argb(255, last[1], last[2], last[3]);
    }

    /** The patch's opacity, 0-1, at a point of the video: 1 inside, down to 0 across the feather on every side. */
    static float trayOpacity(float x, float y) {
        float edge = Math.min(Math.min(x - TRAY[0], TRAY[2] - x), Math.min(y - TRAY[1], TRAY[3] - y));
        float t = Math.max(0, Math.min(1, edge / TRAY_FEATHER));
        return t * t * (3 - 2 * t);   // smoothstep: no visible line where the fade starts
    }

    private static int mix(int a, int b, float t) {
        return Math.round(a + (b - a) * t);
    }

    private static int argb(int a, int r, int g, int b) {
        return a << 24 | r << 16 | g << 8 | b;
    }

    /** The key's face on screen, in window pixels, as the view is now (moved and scaled onto its slot). */
    static RectF face(View button, float density) {
        int[] at = new int[2];
        button.getLocationInWindow(at);
        float cx = at[0] + button.getWidth() * button.getScaleX() / 2;
        float cy = at[1] + button.getHeight() * button.getScaleY() / 2;
        float w = FACE_DP * density * button.getScaleX() / 2, h = w * KEY_H / KEY_W;
        return new RectF(cx - w, cy - h, cx + w, cy + h);
    }

    /** The view's scale that brings a face {@code facePx} wide to KEY_W, with the video drawn at {@code videoScale}. */
    static float scale(float facePx, float videoScale) {
        return KEY_W * videoScale / facePx;
    }

    /**
     * Restyles the buttons of {@code bar} and keeps them on the keys' row of {@code root}, where the wallpaper is
     * drawn. Call once the buttons are set up (icon-only, focus listeners), since this replaces the focus listener.
     */
    static void apply(ViewGroup bar, View root, float density, boolean animate, long focusMs) {
        float facePx = FACE_DP * density;
        for (int i = 0; i < bar.getChildCount(); i++) {
            View child = bar.getChildAt(i);
            if (!(child instanceof TextView)) continue;
            TextView button = (TextView) child;
            button.setBackground(new Face(facePx));
            fitIcon(button, density);
            button.setOnFocusChangeListener((v, focused) -> {
                float k = scale(facePx, root.getWidth() > 0 ? videoScale(root) : 1f) * (focused ? FOCUS_SCALE : 1f);
                v.animate().cancel();
                if (animate) v.animate().scaleX(k).scaleY(k).setDuration(focusMs).start();
                else {
                    v.setScaleX(k);
                    v.setScaleY(k);
                }
            });
        }
        View.OnLayoutChangeListener relayout = (v, l, t, r, b, ol, ot, or, ob) -> bar.post(() -> place(bar, root, facePx));
        bar.addOnLayoutChangeListener(relayout);
        root.addOnLayoutChangeListener(relayout);
        bar.post(() -> place(bar, root, facePx));
    }

    /** The icon smaller than a pill's and centred, in the cyan of the cockpit. Call again after swapping the icon. */
    static void fitIcon(TextView button, float density) {
        Drawable icon = button.getCompoundDrawablesRelative()[0];
        button.setCompoundDrawableTintList(ICON);
        if (icon == null) return;
        int size = Math.round(ICON_PX / KEY_W * FACE_DP * density);
        icon.setBounds(0, 0, size, size);
        button.setCompoundDrawablesRelative(icon, null, null, null);
        button.setCompoundDrawablePadding(0);
        int width = button.getLayoutParams() != null && button.getLayoutParams().width > 0
                ? button.getLayoutParams().width : Math.round(42 * density);
        int pad = Math.max(0, (width - size) / 2);
        button.setPaddingRelative(pad, 0, pad, 0);
    }

    private static float videoScale(View root) {
        return NaveScreens.videoOnView(root.getWidth(), root.getHeight())[0];
    }

    private static boolean shown(View button) {
        return button.getVisibility() == View.VISIBLE && button.getBackground() instanceof Face;
    }

    /** Moves each shown button onto its key slot; the layout keeps their order, left to right. */
    private static void place(ViewGroup bar, View root, float facePx) {
        if (root.getWidth() == 0 || bar.getWidth() == 0) return;
        float[] video = NaveScreens.videoOnView(root.getWidth(), root.getHeight());
        int[] barAt = new int[2];
        int[] rootAt = new int[2];
        bar.getLocationInWindow(barAt);
        root.getLocationInWindow(rootAt);
        float base = scale(facePx, video[0]);
        int count = 0;
        for (int i = 0; i < bar.getChildCount(); i++) if (shown(bar.getChildAt(i))) count++;
        int index = 0;
        for (int i = 0; i < bar.getChildCount(); i++) {
            View button = bar.getChildAt(i);
            if (!shown(button)) continue;
            float[] at = slot(index++, count);
            float x = video[1] + at[0] * video[0];
            float y = video[2] + at[1] * video[0];
            float laidX = barAt[0] - rootAt[0] + button.getLeft() + button.getWidth() / 2f;
            float laidY = barAt[1] - rootAt[1] + button.getTop() + button.getHeight() / 2f;
            button.setTranslationX(x - laidX);
            button.setTranslationY(y - laidY);
            button.setRotation(0);
            float k = base * (button.isFocused() ? FOCUS_SCALE : 1f);
            button.setScaleX(k);
            button.setScaleY(k);
        }
    }

    /** A key seen straight on: metal edge, dark glass; focused, the edge and a halo go cyan. */
    static final class Face extends Drawable {
        private final float width, height, corner, inset;
        private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glass = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private boolean focused;

        Face(float width) {
            this.width = width;
            height = width * KEY_H / KEY_W;
            corner = width * 8 / KEY_W;
            inset = width * 2.5f / KEY_W;
            halo.setStyle(Paint.Style.STROKE);
            halo.setStrokeWidth(width * 3 / KEY_W);
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            shade();
        }

        private void shade() {
            Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY(), w = width / 2, h = height / 2;
            edge.setShader(focused
                    ? new LinearGradient(cx - w, cy - h, cx + w, cy + h, 0xFF4FB8D6, 0xFFB4F2FF, Shader.TileMode.CLAMP)
                    : new LinearGradient(cx - w, cy - h, cx + w, cy + h, 0xFF6E7178, 0xFFA9ADB6, Shader.TileMode.CLAMP));
            glass.setShader(new LinearGradient(cx, cy - h, cx, cy + h,
                    focused ? 0xFF14465A : 0xFF2A2B31, focused ? 0xFF0A2A36 : 0xFF1C1D22, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY(), w = width / 2, h = height / 2;
            if (focused) {
                // a soft cyan halo: three rings, fainter outwards
                float step = width * 2.2f / KEY_W;
                for (int i = 3; i >= 1; i--) {
                    halo.setColor((0x00D9FF) | ((int) (200 / (i + 0.5f)) << 24));
                    box.set(cx - w - step * i, cy - h - step * i, cx + w + step * i, cy + h + step * i);
                    canvas.drawRoundRect(box, corner + step * i, corner + step * i, halo);
                }
            }
            box.set(cx - w, cy - h, cx + w, cy + h);
            canvas.drawRoundRect(box, corner, corner, edge);
            box.inset(inset, inset);
            canvas.drawRoundRect(box, corner - inset, corner - inset, glass);
        }

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(int[] state) {
            boolean now = false;
            for (int s : state) if (s == android.R.attr.state_focused) now = true;
            if (now == focused) return false;
            focused = now;
            shade();
            invalidateSelf();
            return true;
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /**
     * The patch that paints the four lamps out: the panel's colours row by row, fading out at its edges. Built once
     * into a bitmap when Home's size is known; drawn under Home's views, over the video.
     */
    @SuppressLint("ViewConstructor")   // built in code only
    static final class Tray extends NaveScreens.Layer {
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private Bitmap patch;
        private float left, top;

        Tray(Context context) {
            super(context);
        }

        @Override
        RectF area(int width, int height) {
            float[] v = NaveScreens.videoOnView(width, height);
            return new RectF(TRAY[0] * v[0] + v[1], TRAY[1] * v[0] + v[2], TRAY[2] * v[0] + v[1],
                    TRAY[3] * v[0] + v[2]);
        }

        @Override
        void placed(int width, int height) {
            float[] v = NaveScreens.videoOnView(width, height);
            RectF area = area(width, height);
            int l = (int) Math.floor(area.left), t = (int) Math.floor(area.top);
            int w = Math.max(1, (int) Math.ceil(area.right) - l), h = Math.max(1, Math.min(height, (int) Math.ceil(area.bottom)) - t);
            int[] pixels = new int[w * h];
            for (int py = 0; py < h; py++) {
                float y = (t + py + 0.5f - v[2]) / v[0];
                int colour = panelColour(y) & 0xFFFFFF;
                for (int px = 0; px < w; px++) {
                    float x = (l + px + 0.5f - v[1]) / v[0];
                    pixels[py * w + px] = Math.round(255 * trayOpacity(x, y)) << 24 | colour;
                }
            }
            if (patch != null) patch.recycle();
            patch = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
            left = l;
            top = t;
        }

        @Override
        void drawHome(Canvas canvas) {
            if (patch != null) canvas.drawBitmap(patch, left, top, paint);
        }

        @Override
        boolean followsMusic() {
            return false;
        }
    }
}
