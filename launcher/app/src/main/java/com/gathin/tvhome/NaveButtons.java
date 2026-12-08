package com.gathin.tvhome;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/**
 * Theme key nave_buttons, for the Nave wallpaper: the top-bar buttons (volume, eye, gear) become three more lenses at
 * the right end of the LED row above the windscreen, instead of white pills floating over the window frame. Each
 * button is drawn face-on as a round lens (metal rim, dark glass, cyan icon) and the view itself is then squashed and
 * turned onto the same ellipse the lenses at that end of the row show, 34° up to the right, so the buttons follow the
 * wall's curve like the lenses next to them. Focus lights the rim and a cyan halo instead of the white pill.
 *
 * <p>Only the drawing and the place on screen change: the buttons stay in the top bar's layout, so the focus order,
 * the keys and the menus anchored to them work as before.
 */
final class NaveButtons {
    /**
     * The lens at the right end of the row (the 18th), measured on a frame of the 1920x1080 video: an ellipse of
     * 33 x 22.5 px semi-axes centred at y 37.5, its long axis 34° up to the right. The buttons are a touch larger,
     * since they carry an icon.
     */
    static final float A = 34, B = 23, ANGLE = -34, Y = 37.5f;
    /** The row's own spacing, so the buttons read as the next lenses. */
    static final float PITCH = (NaveScreens.LED_X1 - NaveScreens.LED_X0) / (NaveScreens.LEDS - 1);
    /** The round face's radius and the icon's size before the squash, in dp; the view is 42dp, room for the halo. */
    static final float FACE_DP = 16, ICON_DP = 13;
    /** How much a focused button swells. */
    static final float FOCUS_SCALE = 1.06f;

    private static final int[][] STATES = {{android.R.attr.state_focused}, {}};
    private static final ColorStateList ICON = new ColorStateList(STATES, new int[]{0xFFC8F6FF, 0xFF7CCDE6});

    private NaveButtons() {
    }

    /** The centre of button {@code index} (0 = leftmost) in the 1920x1080 video. */
    static float[] slot(int index) {
        return new float[]{NaveScreens.LED_X1 + PITCH * (index + 1), Y};
    }

    /** Half the width the tilted ellipse takes on screen, in video pixels. */
    static float halfWidth() {
        double t = Math.toRadians(ANGLE);
        return (float) Math.sqrt(A * A * Math.cos(t) * Math.cos(t) + B * B * Math.sin(t) * Math.sin(t));
    }

    /**
     * The view's {scaleX, scaleY} that turn a round face of {@code facePx} into the lens ellipse, with the video drawn
     * at {@code videoScale} on Home.
     */
    static float[] squash(float facePx, float videoScale) {
        return new float[]{A * videoScale / facePx, B * videoScale / facePx};
    }

    /**
     * Restyles the buttons of {@code bar} and keeps them over the lenses' row of {@code root}, where the wallpaper is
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
                float[] base = squash(facePx, root.getWidth() > 0 ? videoScale(root) : 1f);
                float k = focused ? FOCUS_SCALE : 1f;
                v.animate().cancel();
                if (animate) v.animate().scaleX(base[0] * k).scaleY(base[1] * k).setDuration(focusMs).start();
                else {
                    v.setScaleX(base[0] * k);
                    v.setScaleY(base[1] * k);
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
        int size = Math.round(ICON_DP * density);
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

    /** Moves each shown button onto its lens slot; the layout keeps their order, left to right. */
    private static void place(ViewGroup bar, View root, float facePx) {
        if (root.getWidth() == 0 || bar.getWidth() == 0) return;
        float[] video = NaveScreens.videoOnView(root.getWidth(), root.getHeight());
        int[] barAt = new int[2];
        int[] rootAt = new int[2];
        bar.getLocationInWindow(barAt);
        root.getLocationInWindow(rootAt);
        float[] base = squash(facePx, video[0]);
        int index = 0;
        for (int i = 0; i < bar.getChildCount(); i++) {
            View button = bar.getChildAt(i);
            if (button.getVisibility() != View.VISIBLE || !(button.getBackground() instanceof Face)) continue;
            float[] at = slot(index++);
            float x = video[1] + at[0] * video[0];
            float y = video[2] + at[1] * video[0];
            float laidX = barAt[0] - rootAt[0] + button.getLeft() + button.getWidth() / 2f;
            float laidY = barAt[1] - rootAt[1] + button.getTop() + button.getHeight() / 2f;
            button.setTranslationX(x - laidX);
            button.setTranslationY(y - laidY);
            button.setRotation(ANGLE);
            float k = button.isFocused() ? FOCUS_SCALE : 1f;
            button.setScaleX(base[0] * k);
            button.setScaleY(base[1] * k);
        }
    }

    /** A lens seen face-on: brushed metal rim, a dark groove, smoked glass; focused, the rim and a halo go cyan. */
    static final class Face extends Drawable {
        private final float radius;
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint groove = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glass = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean focused;

        Face(float radius) {
            this.radius = radius;
            groove.setColor(0xFF0B0C0F);
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            shade();
        }

        private void shade() {
            Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY(), r = radius;
            // Lit from the lower right, as the lenses at this end of the row.
            rim.setShader(focused
                    ? new LinearGradient(cx - r, cy - r, cx + r, cy + r, 0xFF4FB8D6, 0xFFB4F2FF, Shader.TileMode.CLAMP)
                    : new LinearGradient(cx - r, cy - r, cx + r, cy + r, 0xFF6E7178, 0xFFE2E4E8, Shader.TileMode.CLAMP));
            glass.setShader(new RadialGradient(cx + r * 0.15f, cy + r * 0.2f, r * 0.8f,
                    focused ? 0xFF103A4A : 0xFF3A3533, focused ? 0xFF061820 : 0xFF17171B, Shader.TileMode.CLAMP));
            halo.setShader(new RadialGradient(cx, cy, r * 1.3f, new int[]{0xB000D9FF, 0x6000D9FF, 0x0000D9FF},
                    new float[]{0.72f, 0.84f, 1f}, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY(), r = radius;
            if (focused) canvas.drawCircle(cx, cy, r * 1.3f, halo);
            canvas.drawCircle(cx, cy, r, rim);
            canvas.drawCircle(cx, cy, r * 0.8f, groove);
            canvas.drawCircle(cx, cy, r * 0.74f, glass);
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
}
