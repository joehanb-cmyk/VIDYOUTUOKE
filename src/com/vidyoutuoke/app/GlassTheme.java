package com.vidyoutuoke.app;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;

public final class GlassTheme {
    private GlassTheme() {}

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
}
