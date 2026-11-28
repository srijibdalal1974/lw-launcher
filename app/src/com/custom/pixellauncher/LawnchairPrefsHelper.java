package com.custom.pixellauncher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

/**
 * Central repository of Lawnchair-parity launcher preferences and clean system actions,
 * integrated with LW Launcher's Liquid Glass / Pixel Clean / AMOLED Minimal styling.
 */
public final class LawnchairPrefsHelper {

    public static final String PREFS_NAME = "PixelLauncherPrefs";

    // Home screen keys
    public static final String KEY_INFINITE_SCROLL = "pref_lc_infinite_scroll";
    public static final String KEY_WALLPAPER_SCROLL = "pref_lc_wallpaper_scroll";
    public static final String KEY_DOT_PAGINATION = "pref_lc_dot_pagination";
    public static final String KEY_SHOW_STATUS_BAR = "pref_lc_show_status_bar";
    public static final String KEY_STATUS_BAR_THEME = "pref_lc_status_bar_theme"; // 0=Auto, 1=Light icons, 2=Dark icons
    public static final String KEY_LABEL_SCALE = "pref_lc_label_scale";
    public static final String KEY_TWO_LINE_LABELS = "pref_lc_two_line_labels";
    public static final String KEY_ICON_SHADOW = "pref_lc_icon_shadow";

    // Widget behavior keys
    public static final String KEY_WIDGET_ROUNDED = "pref_lc_widget_rounded";
    public static final String KEY_WIDGET_OVERLAP = "pref_lc_widget_overlap";
    public static final String KEY_WIDGET_REMOVE_CONSTRAINTS = "pref_lc_widget_remove_constraints";

    // At a Glance modular keys
    public static final String KEY_GLANCE_WEATHER = "pref_lc_glance_weather";
    public static final String KEY_GLANCE_BATTERY = "pref_lc_glance_battery";
    public static final String KEY_GLANCE_NOW_PLAYING = "pref_lc_glance_now_playing";
    public static final String KEY_GLANCE_SHOW_TIME = "pref_lc_glance_show_time";

    // Dock keys
    public static final String KEY_SHOW_DOCK = "pref_lc_show_dock";
    public static final String KEY_DOCK_BACKGROUND = "pref_lc_dock_background";
    public static final String KEY_DOCK_ICON_COUNT = "pref_lc_dock_icon_count"; // 4 or 5
    public static final String KEY_DOCK_SHOW_LABELS = "pref_lc_dock_show_labels";

    // App drawer keys
    public static final String KEY_DRAWER_COLUMNS = "pref_lc_drawer_columns"; // 3, 4, 5
    public static final String KEY_DRAWER_REMEMBER_POS = "pref_lc_drawer_remember_pos";
    public static final String KEY_DRAWER_SHOW_SUGGESTIONS = "pref_lc_drawer_show_suggestions";
    public static final String KEY_DRAWER_SHOW_SCROLLBAR = "pref_lc_drawer_show_scrollbar";
    public static final String KEY_DRAWER_OPACITY_PCT = "pref_lc_drawer_opacity_pct"; // 100, 80, 60

    // Search bar keys
    public static final String KEY_SEARCH_WEB_SUGGESTIONS = "pref_lc_search_web_suggestions";
    public static final String KEY_SEARCH_SHOW_GEMINI = "pref_lc_search_show_gemini";
    public static final String KEY_SEARCH_SHOW_VOICE = "pref_lc_search_show_voice";
    public static final String KEY_SEARCH_SHOW_LENS = "pref_lc_search_show_lens";

    // Folder keys
    public static final String KEY_FOLDER_PREVIEW_GRID = "pref_lc_folder_preview_grid"; // 2 (2x2) or 3 (3x3)
    public static final String KEY_FOLDER_OPEN_COLS = "pref_lc_folder_open_cols"; // 3 or 4
    public static final String KEY_FOLDER_SHOW_LABELS = "pref_lc_folder_show_labels";
    public static final String KEY_FOLDER_AUTO_NAME = "pref_lc_folder_auto_name";
    public static final String KEY_FOLDER_BG_OPACITY_PCT = "pref_lc_folder_bg_opacity_pct"; // 100, 75, 50

    // Home button gesture
    public static final String KEY_HOME_BUTTON_ACTION = "pref_lc_home_button_action"; // 0=Page 1, 1=Page 1 / Search, 2=Page 1 / Drawer

    public static final int STATUS_BAR_AUTO = 0;
    public static final int STATUS_BAR_LIGHT_ICONS = 1;
    public static final int STATUS_BAR_DARK_ICONS = 2;

    public static final int HOME_BTN_DEFAULT = 0;
    public static final int HOME_BTN_SEARCH_ON_HOME = 1;
    public static final int HOME_BTN_DRAWER_ON_HOME = 2;

    private LawnchairPrefsHelper() {}

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isInfiniteScrollEnabled(Context c) {
        return c != null && prefs(c).getBoolean(KEY_INFINITE_SCROLL, false);
    }

    public static void setInfiniteScrollEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_INFINITE_SCROLL, enabled).apply();
    }

    public static boolean isWallpaperScrollEnabled(Context c) {
        return c == null || prefs(c).getBoolean(KEY_WALLPAPER_SCROLL, true);
    }

    public static void setWallpaperScrollEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_WALLPAPER_SCROLL, enabled).apply();
    }

    public static boolean isDotPaginationEnabled(Context c) {
        return c != null && prefs(c).getBoolean(KEY_DOT_PAGINATION, false);
    }

    public static void setDotPaginationEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_DOT_PAGINATION, enabled).apply();
    }

    public static boolean isShowStatusBar(Context c) {
        return c == null || prefs(c).getBoolean(KEY_SHOW_STATUS_BAR, true);
    }

    public static void setShowStatusBar(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_SHOW_STATUS_BAR, show).apply();
    }

    public static int getStatusBarTheme(Context c) {
        return c == null ? STATUS_BAR_AUTO : prefs(c).getInt(KEY_STATUS_BAR_THEME, STATUS_BAR_AUTO);
    }

    public static void setStatusBarTheme(Context c, int mode) {
        if (c != null) prefs(c).edit().putInt(KEY_STATUS_BAR_THEME, Math.max(0, Math.min(2, mode))).apply();
    }

    public static String getStatusBarThemeLabel(int mode) {
        if (mode == STATUS_BAR_LIGHT_ICONS) return "Light Icons";
        if (mode == STATUS_BAR_DARK_ICONS) return "Dark Icons";
        return "Auto (Wallpaper)";
    }

    public static float getLabelScale(Context c) {
        return c == null ? 1.0f : Math.max(0.8f, Math.min(1.25f, prefs(c).getFloat(KEY_LABEL_SCALE, 1.0f)));
    }

    public static void setLabelScale(Context c, float scale) {
        if (c != null) prefs(c).edit().putFloat(KEY_LABEL_SCALE, Math.max(0.8f, Math.min(1.25f, scale))).apply();
    }

    public static boolean isTwoLineLabelsEnabled(Context c) {
        return c != null && prefs(c).getBoolean(KEY_TWO_LINE_LABELS, false);
    }

    public static void setTwoLineLabelsEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_TWO_LINE_LABELS, enabled).apply();
    }

    public static boolean isIconShadowEnabled(Context c) {
        return c == null || prefs(c).getBoolean(KEY_ICON_SHADOW, true);
    }

    public static void setIconShadowEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_ICON_SHADOW, enabled).apply();
    }

    public static boolean isWidgetRoundedCorners(Context c) {
        return c == null || prefs(c).getBoolean(KEY_WIDGET_ROUNDED, true);
    }

    public static void setWidgetRoundedCorners(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_WIDGET_ROUNDED, enabled).apply();
    }

    public static boolean isWidgetOverlapAllowed(Context c) {
        return c != null && prefs(c).getBoolean(KEY_WIDGET_OVERLAP, false);
    }

    public static void setWidgetOverlapAllowed(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_WIDGET_OVERLAP, enabled).apply();
    }

    public static boolean isWidgetSizeUnconstrained(Context c) {
        return c == null || prefs(c).getBoolean(KEY_WIDGET_REMOVE_CONSTRAINTS, true);
    }

    public static void setWidgetSizeUnconstrained(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_WIDGET_REMOVE_CONSTRAINTS, enabled).apply();
    }

    public static boolean isGlanceWeatherEnabled(Context c) {
        return c == null || prefs(c).getBoolean(KEY_GLANCE_WEATHER, true);
    }

    public static void setGlanceWeatherEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_GLANCE_WEATHER, enabled).apply();
    }

    public static boolean isGlanceBatteryEnabled(Context c) {
        return c == null || prefs(c).getBoolean(KEY_GLANCE_BATTERY, true);
    }

    public static void setGlanceBatteryEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_GLANCE_BATTERY, enabled).apply();
    }

    public static boolean isGlanceNowPlayingEnabled(Context c) {
        return c == null || prefs(c).getBoolean(KEY_GLANCE_NOW_PLAYING, true);
    }

    public static void setGlanceNowPlayingEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_GLANCE_NOW_PLAYING, enabled).apply();
    }

    public static boolean isGlanceShowTime(Context c) {
        return c != null && prefs(c).getBoolean(KEY_GLANCE_SHOW_TIME, false);
    }

    public static void setGlanceShowTime(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_GLANCE_SHOW_TIME, enabled).apply();
    }

    public static boolean isShowDock(Context c) {
        return c == null || prefs(c).getBoolean(KEY_SHOW_DOCK, true);
    }

    public static void setShowDock(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_SHOW_DOCK, show).apply();
    }

    public static boolean isDockBackgroundEnabled(Context c) {
        return c != null && prefs(c).getBoolean(KEY_DOCK_BACKGROUND, false);
    }

    public static void setDockBackgroundEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_DOCK_BACKGROUND, enabled).apply();
    }

    public static int getDockIconCount(Context c) {
        if (c == null) return 5;
        int n = prefs(c).getInt(KEY_DOCK_ICON_COUNT, 5);
        return (n == 4) ? 4 : 5;
    }

    public static void setDockIconCount(Context c, int count) {
        if (c != null) prefs(c).edit().putInt(KEY_DOCK_ICON_COUNT, (count == 4) ? 4 : 5).apply();
    }

    public static boolean isDockShowLabels(Context c) {
        return c != null && prefs(c).getBoolean(KEY_DOCK_SHOW_LABELS, false);
    }

    public static void setDockShowLabels(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_DOCK_SHOW_LABELS, show).apply();
    }

    public static int getDrawerColumns(Context c) {
        if (c == null) return 4;
        int cols = prefs(c).getInt(KEY_DRAWER_COLUMNS, 4);
        return Math.max(3, Math.min(5, cols));
    }

    public static void setDrawerColumns(Context c, int cols) {
        if (c != null) prefs(c).edit().putInt(KEY_DRAWER_COLUMNS, Math.max(3, Math.min(5, cols))).apply();
    }

    public static boolean isDrawerRememberPosition(Context c) {
        return c != null && prefs(c).getBoolean(KEY_DRAWER_REMEMBER_POS, false);
    }

    public static void setDrawerRememberPosition(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_DRAWER_REMEMBER_POS, enabled).apply();
    }

    public static boolean isDrawerShowSuggestions(Context c) {
        return c == null || prefs(c).getBoolean(KEY_DRAWER_SHOW_SUGGESTIONS, true);
    }

    public static void setDrawerShowSuggestions(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_DRAWER_SHOW_SUGGESTIONS, show).apply();
    }

    public static boolean isDrawerShowScrollbar(Context c) {
        return c == null || prefs(c).getBoolean(KEY_DRAWER_SHOW_SCROLLBAR, true);
    }

    public static void setDrawerShowScrollbar(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_DRAWER_SHOW_SCROLLBAR, show).apply();
    }

    public static int getDrawerOpacityPct(Context c) {
        if (c == null) return 100;
        int pct = prefs(c).getInt(KEY_DRAWER_OPACITY_PCT, 100);
        if (pct == 60 || pct == 80) return pct;
        return 100;
    }

    public static void setDrawerOpacityPct(Context c, int pct) {
        if (c != null) prefs(c).edit().putInt(KEY_DRAWER_OPACITY_PCT, pct).apply();
    }

    public static boolean isSearchWebSuggestionsEnabled(Context c) {
        return c == null || prefs(c).getBoolean(KEY_SEARCH_WEB_SUGGESTIONS, true);
    }

    public static void setSearchWebSuggestionsEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_SEARCH_WEB_SUGGESTIONS, enabled).apply();
    }

    public static boolean isSearchShowGemini(Context c) {
        return c == null || prefs(c).getBoolean(KEY_SEARCH_SHOW_GEMINI, true);
    }

    public static void setSearchShowGemini(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_SEARCH_SHOW_GEMINI, show).apply();
    }

    public static boolean isSearchShowVoice(Context c) {
        return c == null || prefs(c).getBoolean(KEY_SEARCH_SHOW_VOICE, true);
    }

    public static void setSearchShowVoice(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_SEARCH_SHOW_VOICE, show).apply();
    }

    public static boolean isSearchShowLens(Context c) {
        return c == null || prefs(c).getBoolean(KEY_SEARCH_SHOW_LENS, true);
    }

    public static void setSearchShowLens(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_SEARCH_SHOW_LENS, show).apply();
    }

    public static int getFolderPreviewGrid(Context c) {
        if (c == null) return 2;
        return prefs(c).getInt(KEY_FOLDER_PREVIEW_GRID, 2) == 3 ? 3 : 2;
    }

    public static void setFolderPreviewGrid(Context c, int grid) {
        if (c != null) prefs(c).edit().putInt(KEY_FOLDER_PREVIEW_GRID, grid == 3 ? 3 : 2).apply();
    }

    public static int getFolderOpenCols(Context c) {
        if (c == null) return 3;
        return prefs(c).getInt(KEY_FOLDER_OPEN_COLS, 3) == 4 ? 4 : 3;
    }

    public static void setFolderOpenCols(Context c, int cols) {
        if (c != null) prefs(c).edit().putInt(KEY_FOLDER_OPEN_COLS, cols == 4 ? 4 : 3).apply();
    }

    public static boolean isFolderShowLabels(Context c) {
        return c == null || prefs(c).getBoolean(KEY_FOLDER_SHOW_LABELS, true);
    }

    public static void setFolderShowLabels(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_FOLDER_SHOW_LABELS, show).apply();
    }

    public static boolean isFolderAutoNameEnabled(Context c) {
        return c == null || prefs(c).getBoolean(KEY_FOLDER_AUTO_NAME, true);
    }

    public static void setFolderAutoNameEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_FOLDER_AUTO_NAME, enabled).apply();
    }

    public static int getFolderBgOpacityPct(Context c) {
        if (c == null) return 100;
        int pct = prefs(c).getInt(KEY_FOLDER_BG_OPACITY_PCT, 100);
        if (pct == 55 || pct == 80) return pct;
        return 100;
    }

    public static void setFolderBgOpacityPct(Context c, int pct) {
        if (c != null) prefs(c).edit().putInt(KEY_FOLDER_BG_OPACITY_PCT, pct).apply();
    }

    public static int getHomeButtonAction(Context c) {
        return c == null ? HOME_BTN_DEFAULT : prefs(c).getInt(KEY_HOME_BUTTON_ACTION, HOME_BTN_DEFAULT);
    }

    public static void setHomeButtonAction(Context c, int action) {
        if (c != null) prefs(c).edit().putInt(KEY_HOME_BUTTON_ACTION, Math.max(0, Math.min(2, action))).apply();
    }

    public static String getHomeButtonActionLabel(int action) {
        if (action == HOME_BTN_SEARCH_ON_HOME) return "Open Search";
        if (action == HOME_BTN_DRAWER_ON_HOME) return "Open Drawer";
        return "Jump to Page 1";
    }

    public static void restartLauncher(final Activity activity) {
        if (activity == null) return;
        final Intent launch = new Intent(activity, MainActivity.class);
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    activity.startActivity(launch);
                    activity.finish();
                    android.os.Process.killProcess(android.os.Process.myPid());
                } catch (Throwable ignored) {}
            }
        }, 120L);
    }
}
