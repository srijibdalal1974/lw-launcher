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

    // Pixel Launcher parity & Private Space keys
    public static final String KEY_OVERVIEW_SUGGESTIONS = "pref_px_overview_suggestions";
    public static final String KEY_BLOCKED_SUGGESTION_PKGS = "pref_px_blocked_suggestion_pkgs";
    public static final String KEY_SEARCH_SHOW_SHORTCUTS = "pref_px_search_shortcuts";
    public static final String KEY_SEARCH_SHOW_SETTINGS_RESULTS = "pref_px_search_settings_results";
    public static final String KEY_SEARCH_SHOW_PLAY_STORE = "pref_px_search_play_store";
    public static final String KEY_SHOW_BROWSER_TABS = "pref_px_show_browser_tabs";
    public static final String KEY_SHOW_LONG_APP_NAMES = "pref_px_show_long_app_names";
    public static final String KEY_DRAWER_SHOW_SECTION_HEADERS = "pref_px_drawer_section_headers";
    public static final String KEY_DRAWER_SHOW_GEMINI = "pref_px_drawer_show_gemini";
    public static final String KEY_GLANCE_ALERTS = "pref_px_glance_alerts";
    public static final String KEY_GLANCE_TIMERS_ALARMS = "pref_px_glance_timers_alarms";
    public static final String KEY_GLANCE_SENSITIVE_LOCKSCREEN = "pref_px_glance_sensitive_lockscreen";
    public static final String KEY_PRIVATE_HIDE_WHEN_LOCKED = "pref_px_private_hide_locked";
    public static final String KEY_PRIVATE_AUTO_LOCK_MODE = "pref_px_private_auto_lock"; // 0=Screen locks, 1=After closing drawer, 2=Manual
    public static final String KEY_FEED_PROVIDER_MODE = "pref_px_feed_provider"; // 0=Google Discover Overlay, 1=Open Google App Directly
    public static final String KEY_THEMED_DRAWER_ICONS = "pref_lc_themed_drawer_icons";
    public static final String KEY_WALLPAPER_ZOOM = "pref_lc_wallpaper_zoom";
    public static final String KEY_TOP_SHADOW = "pref_lc_top_shadow";

    // Drawer sizing, continuous icon corner roundness, App Lock & Glass blur tuning
    public static final String KEY_DRAWER_ICON_SCALE = "pref_lc_drawer_icon_scale";
    public static final String KEY_ICON_CORNER_ROUNDNESS_PCT = "pref_lc_icon_corner_roundness_pct";
    public static final String KEY_APP_LOCK_RELOCK_MODE = "pref_px_app_lock_relock_mode"; // 0=Every launch, 1=Until screen locks
    public static final String KEY_APP_LOCK_SHOW_BADGE = "pref_px_app_lock_show_badge";
    public static final String KEY_GLASS_BLUR_STRENGTH_PCT = "pref_lc_glass_blur_strength_pct";

    public static final int APP_LOCK_RELOCK_EVERY_LAUNCH = 0;
    public static final int APP_LOCK_RELOCK_SCREEN_OFF = 1;

    public static final int PRIVATE_AUTOLOCK_SCREEN_OFF = 0;
    public static final int PRIVATE_AUTOLOCK_DRAWER_CLOSE = 1;
    public static final int PRIVATE_AUTOLOCK_MANUAL = 2;

    public static final int FEED_MODE_BUILTIN_DISCOVER = 0;
    public static final int FEED_MODE_GOOGLE_APP = 1;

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

    public static boolean isOverviewSuggestionsEnabled(Context c) {
        return c == null || prefs(c).getBoolean(KEY_OVERVIEW_SUGGESTIONS, true);
    }

    public static void setOverviewSuggestionsEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_OVERVIEW_SUGGESTIONS, enabled).apply();
    }

    public static java.util.Set<String> getBlockedSuggestionPackages(Context c) {
        java.util.Set<String> out = new java.util.HashSet<>();
        if (c == null) return out;
        try {
            java.util.Set<String> raw = prefs(c).getStringSet(KEY_BLOCKED_SUGGESTION_PKGS, null);
            if (raw != null) out.addAll(raw);
        } catch (Throwable ignored) {}
        return out;
    }

    public static void setBlockedSuggestionPackages(Context c, java.util.Set<String> pkgs) {
        if (c == null) return;
        java.util.Set<String> copy = new java.util.HashSet<>();
        if (pkgs != null) copy.addAll(pkgs);
        prefs(c).edit().putStringSet(KEY_BLOCKED_SUGGESTION_PKGS, copy).apply();
    }

    public static boolean isSearchShowShortcuts(Context c) {
        return c == null || prefs(c).getBoolean(KEY_SEARCH_SHOW_SHORTCUTS, true);
    }

    public static void setSearchShowShortcuts(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_SEARCH_SHOW_SHORTCUTS, show).apply();
    }

    public static boolean isSearchShowSettingsResults(Context c) {
        return c == null || prefs(c).getBoolean(KEY_SEARCH_SHOW_SETTINGS_RESULTS, true);
    }

    public static void setSearchShowSettingsResults(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_SEARCH_SHOW_SETTINGS_RESULTS, show).apply();
    }

    public static boolean isSearchShowPlayStore(Context c) {
        return c == null || prefs(c).getBoolean(KEY_SEARCH_SHOW_PLAY_STORE, true);
    }

    public static void setSearchShowPlayStore(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_SEARCH_SHOW_PLAY_STORE, show).apply();
    }

    public static boolean isShowBrowserTabsEnabled(Context c) {
        return c != null && prefs(c).getBoolean(KEY_SHOW_BROWSER_TABS, false);
    }

    public static void setShowBrowserTabsEnabled(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_SHOW_BROWSER_TABS, show).apply();
    }

    public static boolean isShowLongAppNamesEnabled(Context c) {
        if (c == null) return false;
        if (prefs(c).contains(KEY_SHOW_LONG_APP_NAMES)) {
            return prefs(c).getBoolean(KEY_SHOW_LONG_APP_NAMES, false);
        }
        return prefs(c).getBoolean(KEY_TWO_LINE_LABELS, false);
    }

    public static void setShowLongAppNamesEnabled(Context c, boolean show) {
        if (c != null) {
            prefs(c).edit()
                    .putBoolean(KEY_SHOW_LONG_APP_NAMES, show)
                    .putBoolean(KEY_TWO_LINE_LABELS, show)
                    .apply();
        }
    }

    public static boolean isDrawerShowSectionHeaders(Context c) {
        return c != null && prefs(c).getBoolean(KEY_DRAWER_SHOW_SECTION_HEADERS, false);
    }

    public static void setDrawerShowSectionHeaders(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_DRAWER_SHOW_SECTION_HEADERS, show).apply();
    }

    public static boolean isDrawerShowGemini(Context c) {
        return c != null && prefs(c).getBoolean(KEY_DRAWER_SHOW_GEMINI, false);
    }

    public static void setDrawerShowGemini(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_DRAWER_SHOW_GEMINI, show).apply();
    }

    public static boolean isGlanceAlertsEnabled(Context c) {
        return c == null || prefs(c).getBoolean(KEY_GLANCE_ALERTS, true);
    }

    public static void setGlanceAlertsEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_GLANCE_ALERTS, enabled).apply();
    }

    public static boolean isGlanceTimersAlarmsEnabled(Context c) {
        return c == null || prefs(c).getBoolean(KEY_GLANCE_TIMERS_ALARMS, true);
    }

    public static void setGlanceTimersAlarmsEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_GLANCE_TIMERS_ALARMS, enabled).apply();
    }

    public static boolean isGlanceSensitiveOnLockscreen(Context c) {
        return c != null && prefs(c).getBoolean(KEY_GLANCE_SENSITIVE_LOCKSCREEN, false);
    }

    public static void setGlanceSensitiveOnLockscreen(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_GLANCE_SENSITIVE_LOCKSCREEN, enabled).apply();
    }

    public static boolean isPrivateHideWhenLocked(Context c) {
        return c != null && prefs(c).getBoolean(KEY_PRIVATE_HIDE_WHEN_LOCKED, false);
    }

    public static void setPrivateHideWhenLocked(Context c, boolean hide) {
        if (c != null) prefs(c).edit().putBoolean(KEY_PRIVATE_HIDE_WHEN_LOCKED, hide).apply();
    }

    public static int getPrivateAutoLockMode(Context c) {
        if (c == null) return PRIVATE_AUTOLOCK_SCREEN_OFF;
        int v = prefs(c).getInt(KEY_PRIVATE_AUTO_LOCK_MODE, PRIVATE_AUTOLOCK_SCREEN_OFF);
        return Math.max(0, Math.min(2, v));
    }

    public static void setPrivateAutoLockMode(Context c, int mode) {
        if (c != null) prefs(c).edit().putInt(KEY_PRIVATE_AUTO_LOCK_MODE, Math.max(0, Math.min(2, mode))).apply();
    }

    public static String getPrivateAutoLockLabel(int mode) {
        if (mode == PRIVATE_AUTOLOCK_DRAWER_CLOSE) return "Every time app drawer closes";
        if (mode == PRIVATE_AUTOLOCK_MANUAL) return "Only when locked manually";
        return "Only after device screen locks";
    }

    public static int getFeedProviderMode(Context c) {
        return c == null ? FEED_MODE_BUILTIN_DISCOVER : prefs(c).getInt(KEY_FEED_PROVIDER_MODE, FEED_MODE_BUILTIN_DISCOVER);
    }

    public static void setFeedProviderMode(Context c, int mode) {
        if (c != null) prefs(c).edit().putInt(KEY_FEED_PROVIDER_MODE, Math.max(0, Math.min(1, mode))).apply();
    }

    public static String getFeedProviderLabel(int mode) {
        return mode == FEED_MODE_GOOGLE_APP ? "Open Google App directly" : "Pixel Discover Feed (Synced)";
    }

    public static boolean isThemedDrawerIconsEnabled(Context c) {
        return c != null && prefs(c).getBoolean(KEY_THEMED_DRAWER_ICONS, false);
    }

    public static void setThemedDrawerIconsEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_THEMED_DRAWER_ICONS, enabled).apply();
    }

    public static boolean isWallpaperZoomEnabled(Context c) {
        return c == null || prefs(c).getBoolean(KEY_WALLPAPER_ZOOM, true);
    }

    public static void setWallpaperZoomEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_WALLPAPER_ZOOM, enabled).apply();
    }

    public static boolean isTopShadowEnabled(Context c) {
        return c != null && prefs(c).getBoolean(KEY_TOP_SHADOW, false);
    }

    public static void setTopShadowEnabled(Context c, boolean enabled) {
        if (c != null) prefs(c).edit().putBoolean(KEY_TOP_SHADOW, enabled).apply();
    }

    public static float getDrawerIconScale(Context c) {
        if (c == null) return 1.0f;
        return Math.max(0.70f, Math.min(1.30f, prefs(c).getFloat(KEY_DRAWER_ICON_SCALE, 1.0f)));
    }

    public static void setDrawerIconScale(Context c, float scale) {
        if (c != null) {
            prefs(c).edit().putFloat(KEY_DRAWER_ICON_SCALE, Math.max(0.70f, Math.min(1.30f, scale))).apply();
        }
    }

    public static int getIconCornerRoundnessPct(Context c) {
        if (c == null) return 100;
        int shape = prefs(c).getInt("pref_icon_shape", IconNormalizer.SHAPE_CIRCLE);
        int defPct = shape == IconNormalizer.SHAPE_ROUNDED_SQUARE ? 38
                : (shape == IconNormalizer.SHAPE_SQUIRCLE ? 66 : 100);
        return Math.max(8, Math.min(100, prefs(c).getInt(KEY_ICON_CORNER_ROUNDNESS_PCT, defPct)));
    }

    public static void setIconCornerRoundnessPct(Context c, int pct) {
        if (c != null) {
            prefs(c).edit().putInt(KEY_ICON_CORNER_ROUNDNESS_PCT, Math.max(8, Math.min(100, pct))).apply();
        }
    }

    public static int getAppLockRelockMode(Context c) {
        if (c == null) return APP_LOCK_RELOCK_EVERY_LAUNCH;
        int m = prefs(c).getInt(KEY_APP_LOCK_RELOCK_MODE, APP_LOCK_RELOCK_EVERY_LAUNCH);
        return m == APP_LOCK_RELOCK_SCREEN_OFF ? APP_LOCK_RELOCK_SCREEN_OFF : APP_LOCK_RELOCK_EVERY_LAUNCH;
    }

    public static void setAppLockRelockMode(Context c, int mode) {
        if (c != null) {
            prefs(c).edit().putInt(KEY_APP_LOCK_RELOCK_MODE,
                    mode == APP_LOCK_RELOCK_SCREEN_OFF ? APP_LOCK_RELOCK_SCREEN_OFF : APP_LOCK_RELOCK_EVERY_LAUNCH).apply();
        }
    }

    public static boolean isAppLockShowBadge(Context c) {
        return c == null || prefs(c).getBoolean(KEY_APP_LOCK_SHOW_BADGE, true);
    }

    public static void setAppLockShowBadge(Context c, boolean show) {
        if (c != null) prefs(c).edit().putBoolean(KEY_APP_LOCK_SHOW_BADGE, show).apply();
    }

    public static int getGlassBlurStrengthPct(Context c) {
        if (c == null) return 100;
        return Math.max(60, Math.min(140, prefs(c).getInt(KEY_GLASS_BLUR_STRENGTH_PCT, 100)));
    }

    public static void setGlassBlurStrengthPct(Context c, int pct) {
        if (c != null) prefs(c).edit().putInt(KEY_GLASS_BLUR_STRENGTH_PCT, Math.max(60, Math.min(140, pct))).apply();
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
