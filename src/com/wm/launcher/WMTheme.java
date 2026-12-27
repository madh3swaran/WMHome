package com.wm.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

public final class WMTheme {
    public static final String PREFS = "wm_home_prefs";

    public static final int MODE_WP81 = 0; // Windows Phone 8.1 Metro
    public static final int MODE_W10M = 1; // Windows 10 Mobile / 10X

    public static final int ICON_ORIGINAL = 0;    // Clean Original / Adaptive icons
    public static final int ICON_MONOCHROME = 1;  // Minimal Monochrome White icons

    public static final int WALLPAPER_NONE = 0;
    public static final int WALLPAPER_SYSTEM = 1;
    public static final int WALLPAPER_CUSTOM = 2;
    public static final int WALLPAPER_GRADIENT_BLUE = 3;
    public static final int WALLPAPER_GRADIENT_SUNSET = 4;
    public static final int WALLPAPER_GRADIENT_AURORA = 5;

    public static final int[] ACCENT_COLORS = {
        0xFF1BA1E2, 0xFF0078D7, 0xFF0050EF, 0xFF008A00, 0xFFA20025,
        0xFFF0A30A, 0xFFAA00FF, 0xFFD80073, 0xFFA4C400, 0xFF00ABA9,
        0xFF60A917, 0xFF6A00FF, 0xFFFA6800, 0xFF825A2C, 0xFFE81123,
        0xFF881798, 0xFF515C6B, 0xFF647687
    };

    public int launcherMode = MODE_WP81; // Switchable: W8.1 or W10M
    public boolean darkMode = true;
    public int accentColor = 0xFF1BA1E2;
    public int columns = 4;
    public int tileAlpha = 215;
    public int tileGapDp = 7;
    public int tileRadiusDp = 0;
    public float animSpeed = 1.0f; // 1x default transition speed
    public int wallpaperMode = WALLPAPER_NONE;
    public boolean wallpaperParallax = true;
    public boolean wallpaperOverlap = true; // Tiles overlap wallpaper cleanly
    public int wallpaperDim = 65;
    public int iconPackMode = ICON_ORIGINAL;
    public String externalIconPack = "";
    public boolean liveTileFlip = true;
    public boolean showTileLabels = true;
    public boolean hapticFeedback = true;
    public boolean autoUpdateCheck = true;
    public boolean gesturesBallEnabled = false;

    public static WMTheme load(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        WMTheme t = new WMTheme();
        t.launcherMode = sp.getInt("launcher_mode", MODE_WP81);
        t.darkMode = sp.getBoolean("dark_mode", true);
        t.accentColor = sp.getInt("accent_color", t.isW10() ? 0xFF0078D7 : 0xFF1BA1E2);
        t.columns = sp.getInt("columns", t.isW10() ? 6 : 4);
        t.tileAlpha = sp.getInt("tile_alpha", t.isW10() ? 188 : 235);
        t.tileGapDp = sp.getInt("tile_gap_dp", t.isW10() ? 6 : 8);
        t.tileRadiusDp = sp.getInt("tile_radius_dp", 0);
        t.animSpeed = sp.getFloat("anim_speed", 1.0f);
        t.wallpaperMode = sp.getInt("wallpaper_mode", t.isW10() ? WALLPAPER_GRADIENT_BLUE : WALLPAPER_NONE);
        t.wallpaperParallax = sp.getBoolean("wallpaper_parallax", true);
        t.wallpaperOverlap = sp.getBoolean("wallpaper_overlap", true);
        t.wallpaperDim = sp.getInt("wallpaper_dim", 65);
        t.iconPackMode = sp.getInt("icon_pack_mode", ICON_ORIGINAL);
        if (t.iconPackMode > ICON_MONOCHROME) t.iconPackMode = ICON_ORIGINAL;
        t.externalIconPack = sp.getString("external_icon_pack", "");
        t.liveTileFlip = sp.getBoolean("live_tile_flip", true);
        t.showTileLabels = sp.getBoolean("show_tile_labels", true);
        t.hapticFeedback = sp.getBoolean("haptic_feedback", true);
        t.autoUpdateCheck = sp.getBoolean("auto_update_check", true);
        t.gesturesBallEnabled = sp.getBoolean("gestures_ball_enabled", false);
        return t;
    }

    public void save(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("launcher_mode", launcherMode)
            .putBoolean("dark_mode", darkMode)
            .putInt("accent_color", accentColor)
            .putInt("columns", columns)
            .putInt("tile_alpha", tileAlpha)
            .putInt("tile_gap_dp", tileGapDp)
            .putInt("tile_radius_dp", tileRadiusDp)
            .putFloat("anim_speed", animSpeed)
            .putInt("wallpaper_mode", wallpaperMode)
            .putBoolean("wallpaper_parallax", wallpaperParallax)
            .putBoolean("wallpaper_overlap", wallpaperOverlap)
            .putInt("wallpaper_dim", wallpaperDim)
            .putInt("icon_pack_mode", iconPackMode)
            .putString("external_icon_pack", externalIconPack)
            .putBoolean("live_tile_flip", liveTileFlip)
            .putBoolean("show_tile_labels", showTileLabels)
            .putBoolean("haptic_feedback", hapticFeedback)
            .putBoolean("auto_update_check", autoUpdateCheck)
            .putBoolean("gestures_ball_enabled", gesturesBallEnabled)
            .apply();
    }

    public void switchModePreset(Context ctx, int newMode) {
        this.launcherMode = newMode;
        if (newMode == MODE_W10M) {
            this.columns = 6;
            this.tileAlpha = 188;
            this.tileGapDp = 6;
            if (this.wallpaperMode == WALLPAPER_NONE) this.wallpaperMode = WALLPAPER_GRADIENT_BLUE;
            if (this.accentColor == 0xFF1BA1E2) this.accentColor = 0xFF0078D7;
        } else {
            this.columns = 4;
            this.tileAlpha = 235;
            this.tileGapDp = 8;
            if (this.wallpaperMode == WALLPAPER_GRADIENT_BLUE) this.wallpaperMode = WALLPAPER_NONE;
            if (this.accentColor == 0xFF0078D7) this.accentColor = 0xFF1BA1E2;
        }
        save(ctx);
    }

    public boolean isW10() { return launcherMode == MODE_W10M; }

    public int effectiveIconMode() {
        return iconPackMode;
    }

    public int bgColor() { return darkMode ? (isW10() ? 0xFF0A0E14 : 0xFF000000) : 0xFFF5F5F5; }
    public int fgColor() { return darkMode ? 0xFFFFFFFF : 0xFF111111; }
    public int subFgColor() { return darkMode ? 0xFFB0B8C4 : 0xFF555555; }
    public boolean hasWallpaper() { return wallpaperMode != WALLPAPER_NONE; }

    public int tileFill(int baseColor) {
        int a = hasWallpaper() ? tileAlpha : 255;
        return (baseColor & 0x00FFFFFF) | ((a & 0xFF) << 24);
    }

    public static int darken(int color, float factor) {
        return Color.argb(Color.alpha(color),
            Math.max(0, Math.round(Color.red(color) * factor)),
            Math.max(0, Math.round(Color.green(color) * factor)),
            Math.max(0, Math.round(Color.blue(color) * factor)));
    }
}
