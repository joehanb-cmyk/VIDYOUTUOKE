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
    public static final int TV_FOCUS_COLOR = Color.rgb(255, 55, 75);

    public static GradientDrawable background() {
        return background(false);
    }

    public static GradientDrawable background(boolean tv) {
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            tv ? new int[] {
                Color.rgb(5, 5, 7),
                Color.rgb(20, 7, 10),
                Color.rgb(34, 8, 13),
                Color.rgb(7, 5, 7)
            } : new int[] {
                Color.rgb(10, 7, 39),
                Color.rgb(19, 18, 75),
                Color.rgb(5, 35, 83),
                Color.rgb(22, 7, 55)
            });
        d.setGradientType(GradientDrawable.LINEAR_GRADIENT);
        return d;
    }

    public static GradientDrawable glassPanel(int radiusPx, int strokePx) {
        return glassPanel(radiusPx, strokePx, false);
    }

    public static GradientDrawable glassPanel(
        int radiusPx, int strokePx, boolean tv) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(tv
            ? Color.argb(220, 25, 22, 25)
            : Color.argb(155, 48, 58, 118));
        d.setCornerRadius(radiusPx);
        d.setStroke(Math.max(1, strokePx), tv
            ? Color.argb(210, 150, 38, 52)
            : Color.argb(155, 142, 164, 255));
        return d;
    }

    public static GradientDrawable glassButton(int radiusPx, int strokePx) {
        return glassButton(radiusPx, strokePx, false);
    }

    public static GradientDrawable glassButton(
        int radiusPx, int strokePx, boolean tv) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(tv
            ? Color.argb(210, 43, 28, 32)
            : Color.argb(115, 78, 68, 145));
        d.setCornerRadius(radiusPx);
        d.setStroke(Math.max(1, strokePx), tv
            ? Color.argb(210, 190, 55, 70)
            : Color.argb(135, 183, 157, 255));
        return d;
    }

    public static GradientDrawable reservedButton(int radiusPx, int strokePx) {
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            new int[] {
                Color.rgb(12, 125, 65),
                Color.rgb(25, 190, 95),
                Color.rgb(12, 145, 75)
            });
        d.setCornerRadius(radiusPx);
        d.setStroke(Math.max(1, strokePx), Color.rgb(145, 255, 190));
        return d;
    }

    public static GradientDrawable neonButton(int radiusPx) {
        return neonButton(radiusPx, false);
    }

    public static GradientDrawable neonButton(int radiusPx, boolean tv) {
        GradientDrawable d = new GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            tv ? new int[] {
                Color.rgb(115, 12, 28),
                Color.rgb(225, 25, 48),
                Color.rgb(145, 10, 30)
            } : new int[] {
                Color.rgb(91, 55, 225),
                Color.rgb(173, 39, 235),
                Color.rgb(40, 145, 255)
            });
        d.setCornerRadius(radiusPx);
        d.setStroke(1, tv
            ? Color.argb(230, 255, 105, 120)
            : Color.argb(210, 206, 190, 255));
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
        return focusable(normal, focusStrokePx, FOCUS_COLOR);
    }

    public static Drawable focusable(
        Drawable normal, int focusStrokePx, int focusColor) {
        if (normal == null || normal instanceof StateListDrawable) {
            return normal;
        }

        Drawable.ConstantState state = normal.getConstantState();
        if (state == null) return normal;

        Drawable base = state.newDrawable().mutate();

        Drawable pressed = state.newDrawable().mutate();
        pressed.setColorFilter(lighten(64));

        Drawable focused = state.newDrawable().mutate();
        ringify(focused, focusStrokePx, focusColor);
        focused.setColorFilter(lighten(40));

        Drawable focusedPressed = state.newDrawable().mutate();
        ringify(focusedPressed, focusStrokePx, focusColor);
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

    private static void ringify(
        Drawable d, int strokePx, int focusColor) {
        if (d instanceof GradientDrawable) {
            ((GradientDrawable) d).setStroke(
                Math.max(2, strokePx), focusColor);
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
        applyFocus(view, false);
    }

    public static void applyFocus(View view, boolean tv) {
        if (view == null) return;

        Drawable background = view.getBackground();
        if (!(background instanceof GradientDrawable)) return;

        float density = view.getResources().getDisplayMetrics().density;
        int strokePx = (int) (3 * density + 0.5f);

        Drawable wrapped = focusable(
            background, strokePx, tv ? TV_FOCUS_COLOR : FOCUS_COLOR);
        if (wrapped != background) view.setBackground(wrapped);

        view.setFocusable(true);
    }

    /**
     * Applies applyFocus() to every Button and clickable view under
     * {@code root}. EditText fields are included only when
     * {@code includeTextFields} is true (their focus ring would otherwise
     * show on phones every time the keyboard opens).
     */
    public static void applyFocusToTree(
        View root, boolean includeTextFields) {
        applyFocusToTree(root, includeTextFields, false);
    }

    public static void applyFocusToTree(
        View root, boolean includeTextFields, boolean tv) {
        if (root == null) return;

        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyFocusToTree(
                    group.getChildAt(i), includeTextFields, tv);
            }
        }

        if (root instanceof EditText) {
            if (includeTextFields) applyFocus(root, tv);
        } else if (root instanceof Button || root.isClickable()) {
            applyFocus(root, tv);
        }
    }
}
