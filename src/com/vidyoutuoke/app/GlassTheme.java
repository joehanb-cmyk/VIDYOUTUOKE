package com.vidyoutuoke.app;

import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;

public final class GlassTheme {
    private GlassTheme() {}

    // Bright lavender-white used only for the D-pad / keyboard focus ring.
    public static final int FOCUS_COLOR = Color.rgb(236, 226, 255);

    public static GradientDrawable background() {
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[] {
                Color.rgb(10, 7, 39),
                Color.rgb(19, 18, 75),
                Color.rgb(5, 35, 83),
                Color.rgb(22, 7, 55)
            });
        d.setGradientType(GradientDrawable.LINEAR_GRADIENT);
        return d;
    }

    public static GradientDrawable glassPanel(int radiusPx, int strokePx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.argb(155, 48, 58, 118));
        d.setCornerRadius(radiusPx);
        d.setStroke(Math.max(1, strokePx), Color.argb(155, 142, 164, 255));
        return d;
    }

    public static GradientDrawable glassButton(int radiusPx, int strokePx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.argb(115, 78, 68, 145));
        d.setCornerRadius(radiusPx);
        d.setStroke(Math.max(1, strokePx), Color.argb(135, 183, 157, 255));
        return d;
    }

    public static GradientDrawable neonButton(int radiusPx) {
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            new int[] {
                Color.rgb(91, 55, 225),
                Color.rgb(173, 39, 235),
                Color.rgb(40, 145, 255)
            });
        d.setCornerRadius(radiusPx);
        d.setStroke(1, Color.argb(210, 206, 190, 255));
        return d;
    }

    // ------------------------------------------------------------------
    // Focus and pressed states
    //
    // The factories above return plain GradientDrawables, which ignore view
    // state, so a Button using them shows no D-pad focus and no press
    // feedback. These helpers wrap a theme drawable in a StateListDrawable
    // that keeps the exact same shape, radius and fill and only changes:
    //   focused         -> thick bright ring + slight lightening
    //   pressed         -> slight lightening
    //   focused+pressed -> ring + stronger lightening
    // ------------------------------------------------------------------

    /**
     * Returns a StateListDrawable built from copies of {@code normal}. If
     * {@code normal} is null, already a StateListDrawable, or cannot be
     * copied, it is returned unchanged.
     */
    public static Drawable focusable(Drawable normal, int focusStrokePx) {
        if (normal == null || normal instanceof StateListDrawable) {
            return normal;
        }

        Drawable.ConstantState state = normal.getConstantState();
        if (state == null) return normal;

        Drawable base = state.newDrawable().mutate();

        Drawable pressed = state.newDrawable().mutate();
        pressed.setColorFilter(lighten(64));

        Drawable focused = state.newDrawable().mutate();
        ringify(focused, focusStrokePx);
        focused.setColorFilter(lighten(40));

        Drawable focusedPressed = state.newDrawable().mutate();
        ringify(focusedPressed, focusStrokePx);
        focusedPressed.setColorFilter(lighten(90));

        StateListDrawable list = new StateListDrawable();
        list.addState(new int[] {
            android.R.attr.state_pressed,
            android.R.attr.state_focused
        }, focusedPressed);
        list.addState(new int[] {android.R.attr.state_pressed}, pressed);
        list.addState(new int[] {android.R.attr.state_focused}, focused);
        list.addState(new int[] {}, base);
        return list;
    }

    private static void ringify(Drawable d, int strokePx) {
        if (d instanceof GradientDrawable) {
            ((GradientDrawable) d).setStroke(
                Math.max(2, strokePx), FOCUS_COLOR);
        }
    }

    private static PorterDuffColorFilter lighten(int alpha) {
        return new PorterDuffColorFilter(
            Color.argb(alpha, 255, 255, 255), PorterDuff.Mode.SRC_ATOP);
    }

    /**
     * Gives one view focus and pressed feedback and makes it focusable.
     * Only touches views whose background is a GradientDrawable (that is,
     * one of the drawables from this class); anything else is left alone.
     * Safe to call more than once.
     */
    public static void applyFocus(View view) {
        if (view == null) return;

        Drawable background = view.getBackground();
        if (!(background instanceof GradientDrawable)) return;

        float density = view.getResources().getDisplayMetrics().density;
        int strokePx = (int) (3 * density + 0.5f);

        Drawable wrapped = focusable(background, strokePx);
        if (wrapped != background) view.setBackground(wrapped);

        view.setFocusable(true);
    }

    /**
     * Applies applyFocus() to every Button and clickable view under
     * {@code root}. EditText fields are included only when
     * {@code includeTextFields} is true (their focus ring would otherwise
     * show on phones every time the keyboard opens).
     */
    public static void applyFocusToTree(View root, boolean includeTextFields) {
        if (root == null) return;

        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyFocusToTree(group.getChildAt(i), includeTextFields);
            }
        }

        if (root instanceof EditText) {
            if (includeTextFields) applyFocus(root);
        } else if (root instanceof Button || root.isClickable()) {
            applyFocus(root);
        }
    }
}
