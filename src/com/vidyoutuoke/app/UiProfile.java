package com.vidyoutuoke.app;

import android.app.UiModeManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.util.DisplayMetrics;

/**
 * Immutable snapshot of the device class and current window size.
 *
 * Build one with {@link #from(Context)} in onCreate() and rebuild it with
 * {@link #from(Context, Configuration)} from onConfigurationChanged(), using
 * the Configuration that callback receives. A snapshot never holds a Context,
 * so it cannot leak an Activity.
 *
 * Form factor (what the device is):
 *   TV      - UiModeManager reports television, or FEATURE_LEANBACK exists.
 *   TABLET  - not TV and smallestScreenWidthDp >= 600.
 *   PHONE   - everything else.
 *
 * Width class (how much room the window has right now, from screenWidthDp,
 * so split-screen and foldables are classified by the window, not the device):
 *   COMPACT  - under 600dp
 *   MEDIUM   - 600dp to under 840dp
 *   EXPANDED - 840dp and wider
 */
public final class UiProfile {

    public static final int FORM_PHONE = 0;
    public static final int FORM_TABLET = 1;
    public static final int FORM_TV = 2;

    public static final int WIDTH_COMPACT = 0;
    public static final int WIDTH_MEDIUM = 1;
    public static final int WIDTH_EXPANDED = 2;

    public static final int TABLET_MIN_SMALLEST_WIDTH_DP = 600;
    public static final int MEDIUM_MIN_WIDTH_DP = 600;
    public static final int EXPANDED_MIN_WIDTH_DP = 840;

    // Commonly cited Android TV overscan-safe margins (dp).
    private static final int TV_SAFE_HORIZONTAL_DP = 48;
    private static final int TV_SAFE_VERTICAL_DP = 27;

    private static final float TV_TEXT_SCALE = 1.25f;
    private static final float TV_CONTROL_SCALE = 1.25f;

    private final int formFactor;
    private final int widthClass;
    private final boolean landscape;
    private final float density;
    private final int screenWidthDp;
    private final int screenHeightDp;
    private final int smallestWidthDp;

    private UiProfile(int formFactor, int widthClass, boolean landscape,
                      float density, int screenWidthDp, int screenHeightDp,
                      int smallestWidthDp) {
        this.formFactor = formFactor;
        this.widthClass = widthClass;
        this.landscape = landscape;
        this.density = density;
        this.screenWidthDp = screenWidthDp;
        this.screenHeightDp = screenHeightDp;
        this.smallestWidthDp = smallestWidthDp;
    }

    /** Snapshot using the Context's current Configuration. */
    public static UiProfile from(Context context) {
        return from(context, context.getResources().getConfiguration());
    }

    /**
     * Snapshot for an explicit Configuration. Use this from
     * onConfigurationChanged(newConfig) so the result matches newConfig.
     */
    public static UiProfile from(Context context, Configuration config) {
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();

        float density = metrics.density;
        if (config != null && config.densityDpi > 0) {
            density = config.densityDpi / 160f;
        }
        if (density <= 0f) density = 1f;

        int widthDp = config == null ? 0 : config.screenWidthDp;
        int heightDp = config == null ? 0 : config.screenHeightDp;
        int smallestDp = config == null ? 0 : config.smallestScreenWidthDp;

        // Some configurations leave these undefined (0); derive from metrics.
        if (widthDp <= 0) {
            widthDp = Math.round(metrics.widthPixels / density);
        }
        if (heightDp <= 0) {
            heightDp = Math.round(metrics.heightPixels / density);
        }
        if (smallestDp <= 0) {
            smallestDp = Math.min(widthDp, heightDp);
        }

        boolean landscape;
        if (config != null &&
            config.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            landscape = true;
        } else if (config != null &&
            config.orientation == Configuration.ORIENTATION_PORTRAIT) {
            landscape = false;
        } else {
            landscape = widthDp > heightDp;
        }

        int form;
        if (detectTelevision(context, config)) {
            form = FORM_TV;
        } else if (smallestDp >= TABLET_MIN_SMALLEST_WIDTH_DP) {
            form = FORM_TABLET;
        } else {
            form = FORM_PHONE;
        }

        int widthClass;
        if (widthDp >= EXPANDED_MIN_WIDTH_DP) {
            widthClass = WIDTH_EXPANDED;
        } else if (widthDp >= MEDIUM_MIN_WIDTH_DP) {
            widthClass = WIDTH_MEDIUM;
        } else {
            widthClass = WIDTH_COMPACT;
        }

        return new UiProfile(form, widthClass, landscape, density,
            widthDp, heightDp, smallestDp);
    }

    private static boolean detectTelevision(
            Context context, Configuration config) {

        try {
            UiModeManager uiMode = (UiModeManager)
                context.getSystemService(Context.UI_MODE_SERVICE);

            if (uiMode != null &&
                uiMode.getCurrentModeType() ==
                    Configuration.UI_MODE_TYPE_TELEVISION) {
                return true;
            }
        } catch (Exception ignored) {
        }

        try {
            if (context.getPackageManager().hasSystemFeature(
                    PackageManager.FEATURE_LEANBACK)) {
                return true;
            }
        } catch (Exception ignored) {
        }

        return config != null &&
            (config.uiMode & Configuration.UI_MODE_TYPE_MASK) ==
                Configuration.UI_MODE_TYPE_TELEVISION;
    }

    // ---- Classification ----

    public int formFactor() { return formFactor; }
    public int widthClass() { return widthClass; }

    public boolean isPhone() { return formFactor == FORM_PHONE; }
    public boolean isTablet() { return formFactor == FORM_TABLET; }
    public boolean isTelevision() { return formFactor == FORM_TV; }

    public boolean isCompact() { return widthClass == WIDTH_COMPACT; }
    public boolean isMedium() { return widthClass == WIDTH_MEDIUM; }
    public boolean isExpanded() { return widthClass == WIDTH_EXPANDED; }

    public boolean isLandscape() { return landscape; }

    public int screenWidthDp() { return screenWidthDp; }
    public int screenHeightDp() { return screenHeightDp; }
    public int smallestWidthDp() { return smallestWidthDp; }
    public float density() { return density; }

    public int screenWidthPx() {
        return Math.round(screenWidthDp * density);
    }

    public int screenHeightPx() {
        return Math.round(screenHeightDp * density);
    }

    /**
     * True when two snapshots would lay out the same way, so callers can skip
     * a relayout for config changes that do not matter (for example a
     * keyboard attach/detach).
     */
    public boolean hasSameLayoutClassAs(UiProfile other) {
        return other != null &&
            formFactor == other.formFactor &&
            widthClass == other.widthClass &&
            landscape == other.landscape;
    }

    // ---- Adaptive dimensions ----

    /** dp to px. Same rounding the Activities used before this class. */
    public int dp(float value) {
        return (int)(value * density + 0.5f);
    }

    /** Multiplier applied to text sizes. 1.0 on phones and tablets. */
    public float textScale() {
        return isTelevision() ? TV_TEXT_SCALE : 1f;
    }

    /** Multiplier for control (button/field) sizes. 1.0 on phones/tablets. */
    public float controlScale() {
        return isTelevision() ? TV_CONTROL_SCALE : 1f;
    }

    /**
     * Text size in sp for TextView.setTextSize(float), which treats the value
     * as sp, so the user's font scale still applies on top of this.
     */
    public float sp(float value) {
        return value * textScale();
    }

    /** Control size in px: base dp multiplied by controlScale(). */
    public int scaledDp(float baseDp) {
        return dp(baseDp * controlScale());
    }

    /** Horizontal overscan-safe margin in px. 0 except on TV. */
    public int safeInsetHorizontalPx() {
        return isTelevision() ? dp(TV_SAFE_HORIZONTAL_DP) : 0;
    }

    /** Vertical overscan-safe margin in px. 0 except on TV. */
    public int safeInsetVerticalPx() {
        return isTelevision() ? dp(TV_SAFE_VERTICAL_DP) : 0;
    }

    /** Suggested number of result columns for list/grid screens. */
    public int columnCount() {
        if (isTelevision()) return 3;
        switch (widthClass) {
            case WIDTH_EXPANDED: return 3;
            case WIDTH_MEDIUM: return 2;
            default: return 1;
        }
    }

    @Override
    public String toString() {
        String form = isTelevision() ? "TV" : (isTablet() ? "TABLET" : "PHONE");
        String width = isExpanded() ? "EXPANDED"
            : (isMedium() ? "MEDIUM" : "COMPACT");

        return "UiProfile{" + form + ", " + width +
            (landscape ? ", landscape" : ", portrait") +
            ", " + screenWidthDp + "x" + screenHeightDp + "dp" +
            ", sw" + smallestWidthDp + "dp}";
    }
}
