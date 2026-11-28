package com.custom.pixellauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Focus & Distraction-Free Home Profiles ("Standard", "Work", "Evening", "Travel"):
 * - Independently snapshots home pages, dock apps, AND placed widgets per mode
 * - First visit to Work / Evening / Travel curates an out-of-the-box layout from installed apps
 * - Mutes distracting apps in App Drawer & prompts mindful pause on launch during Work / Evening
 */
public final class FocusModeHelper {

    public static final int MODE_STANDARD = 0;
    public static final int MODE_WORK = 1;
    public static final int MODE_EVENING = 2;
    public static final int MODE_TRAVEL = 3;

    private static final String PREFS_NAME = "PixelLauncherPrefs";
    private static final String PREF_KEY_ACTIVE_MODE = "pref_active_focus_mode";
    private static final String PREF_KEY_SCHEMA_VER = "pref_focus_schema_ver";
    private static final int FOCUS_SCHEMA_VER = 2;

    private static final String KEY_PAGES_JSON = "home_pages_json";
    private static final String KEY_DOCK_JSON = "dock_apps_json";
    private static final String KEY_WIDGETS_JSON = "page_widgets_json";

    private static final String SNAPSHOT_PAGES_PREFIX = "focus_v2_pages_";
    private static final String SNAPSHOT_DOCK_PREFIX = "focus_v2_dock_";
    private static final String SNAPSHOT_WIDGETS_PREFIX = "focus_v2_widgets_";

    private FocusModeHelper() {}

    public static void ensureSchemaUpgraded(Context context) {
        if (context == null) return;
        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (sp.getInt(PREF_KEY_SCHEMA_VER, 1) >= FOCUS_SCHEMA_VER) return;
        int curMode = getActiveMode(context);
        SharedPreferences.Editor ed = sp.edit();
        ed.putInt(PREF_KEY_SCHEMA_VER, FOCUS_SCHEMA_VER);
        String prePages = sp.getString(KEY_PAGES_JSON, null);
        String preDock = sp.getString(KEY_DOCK_JSON, null);
        String preWidgets = sp.getString(KEY_WIDGETS_JSON, "[]");
        if (prePages != null) ed.putString(SNAPSHOT_PAGES_PREFIX + MODE_STANDARD, prePages);
        if (preDock != null) ed.putString(SNAPSHOT_DOCK_PREFIX + MODE_STANDARD, preDock);
        ed.putString(SNAPSHOT_WIDGETS_PREFIX + MODE_STANDARD, preWidgets != null ? preWidgets : "[]");
        if (curMode != MODE_STANDARD) {
            ed.putInt(PREF_KEY_ACTIVE_MODE, MODE_STANDARD);
        }
        ed.commit();
    }

    public static int getActiveMode(Context context) {
        if (context == null) return MODE_STANDARD;
        int m = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(PREF_KEY_ACTIVE_MODE, MODE_STANDARD);
        if (m < MODE_STANDARD || m > MODE_TRAVEL) return MODE_STANDARD;
        return m;
    }

    public static String getModeLabel(int mode) {
        if (mode == MODE_WORK) return "Work";
        if (mode == MODE_EVENING) return "Evening";
        if (mode == MODE_TRAVEL) return "Travel";
        return "Standard";
    }

    public static String getFocusBadgeText(Context context) {
        int m = getActiveMode(context);
        if (m == MODE_WORK) return "Work Focus";
        if (m == MODE_EVENING) return "Evening Focus";
        if (m == MODE_TRAVEL) return "Travel Mode";
        return "";
    }

    public static boolean switchFocusMode(Context context, int targetMode) {
        return switchFocusMode(context, targetMode, null, 20);
    }

    public static boolean switchFocusMode(Context context, int targetMode, List<AppInfo> catalogApps, int maxPageSlots) {
        if (context == null || targetMode < MODE_STANDARD || targetMode > MODE_TRAVEL) return false;
        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int currentMode = getActiveMode(context);
        if (currentMode == targetMode) return false;

        SharedPreferences.Editor ed = sp.edit();
        if (sp.getInt(PREF_KEY_SCHEMA_VER, 1) < FOCUS_SCHEMA_VER) {
            ed.putInt(PREF_KEY_SCHEMA_VER, FOCUS_SCHEMA_VER);
            // Pre-v2 saved snapshots were identical to Standard; preserve current layout safely under Standard
            String prePages = sp.getString(KEY_PAGES_JSON, null);
            String preDock = sp.getString(KEY_DOCK_JSON, null);
            String preWidgets = sp.getString(KEY_WIDGETS_JSON, "[]");
            if (currentMode != MODE_STANDARD) {
                if (prePages != null) ed.putString(SNAPSHOT_PAGES_PREFIX + MODE_STANDARD, prePages);
                if (preDock != null) ed.putString(SNAPSHOT_DOCK_PREFIX + MODE_STANDARD, preDock);
                ed.putString(SNAPSHOT_WIDGETS_PREFIX + MODE_STANDARD, preWidgets != null ? preWidgets : "[]");
                currentMode = MODE_STANDARD;
            }
        }

        // Save current active layout (pages + dock + widgets) into current mode snapshot
        String curPages = sp.getString(KEY_PAGES_JSON, null);
        String curDock = sp.getString(KEY_DOCK_JSON, null);
        String curWidgets = sp.getString(KEY_WIDGETS_JSON, "[]");
        if (curPages != null) ed.putString(SNAPSHOT_PAGES_PREFIX + currentMode, curPages);
        if (curDock != null) ed.putString(SNAPSHOT_DOCK_PREFIX + currentMode, curDock);
        ed.putString(SNAPSHOT_WIDGETS_PREFIX + currentMode, curWidgets != null ? curWidgets : "[]");

        String nextPages = sp.getString(SNAPSHOT_PAGES_PREFIX + targetMode, null);
        String nextDock = sp.getString(SNAPSHOT_DOCK_PREFIX + targetMode, null);
        String nextWidgets = sp.getString(SNAPSHOT_WIDGETS_PREFIX + targetMode, null);

        if (nextPages != null && !nextPages.isEmpty()) {
            ed.putString(KEY_PAGES_JSON, nextPages);
            if (nextDock != null && !nextDock.isEmpty()) {
                ed.putString(KEY_DOCK_JSON, nextDock);
            }
            ed.putString(KEY_WIDGETS_JSON, nextWidgets != null ? nextWidgets : "[]");
        } else if (targetMode != MODE_STANDARD && catalogApps != null && !catalogApps.isEmpty()) {
            seedCuratedModeLayout(ed, targetMode, catalogApps, Math.max(8, maxPageSlots));
        }

        ed.putInt(PREF_KEY_ACTIVE_MODE, targetMode);
        ed.commit();
        return true;
    }

    public static boolean isAppDistractingInActiveMode(Context context, AppInfo app) {
        if (context == null || app == null || app.packageName == null) return false;
        int mode = getActiveMode(context);
        if (mode == MODE_STANDARD || mode == MODE_TRAVEL) return false;

        String p = app.packageName.toLowerCase(Locale.ROOT);
        String l = app.label != null ? app.label.toLowerCase(Locale.ROOT) : "";

        // Never mute essential calling/SMS/system/clock utilities
        if (p.contains("dialer") || p.contains("telecom") || p.contains("contacts")
                || p.contains("mms") || p.contains("messaging") || p.equals("com.android.settings")
                || p.contains("deskclock") || p.contains("clock") || p.contains("alarm")
                || p.contains("calculator") || p.contains("camera") || p.contains("calendar")) {
            return false;
        }

        if (mode == MODE_WORK) {
            if (app.appCategory == ProfileHelper.CAT_GAMES || app.appCategory == ProfileHelper.CAT_SOCIAL) {
                return true;
            }
            return p.contains("spotify") || p.contains("youtube") || p.contains("netflix")
                    || p.contains("primevideo") || p.contains("disney") || p.contains("hotstar")
                    || p.contains("apple.android.music") || p.contains("simpmusic")
                    || p.contains("snaptube") || p.contains("poweramp") || p.contains("music")
                    || p.contains("game") || p.contains("pubg") || p.contains("bgmi")
                    || p.contains("candycrush") || p.contains("whatsapp") || p.contains("instagram")
                    || p.contains("facebook") || p.contains("snapchat") || p.contains("reddit")
                    || p.contains("discord") || p.contains("telegram") || l.contains("game");
        }

        if (mode == MODE_EVENING) {
            if (!ProfileHelper.isPrimaryProfile(app.userHandle)) {
                return true;
            }
            return p.contains("slack") || p.contains("teams") || p.contains("microsoft.office")
                    || p.contains("zoom") || p.contains("authenticator")
                    || p.contains("android.apps.docs") || p.contains("android.gm")
                    || p.contains("outlook") || p.contains("jira") || p.contains("notion")
                    || p.contains("linkedin");
        }

        return false;
    }

    private static void seedCuratedModeLayout(
            SharedPreferences.Editor ed, int mode, List<AppInfo> catalogApps, int maxSlots) {
        List<AppInfo> pickedGrid = new ArrayList<>();
        Set<String> usedKeys = new HashSet<>();

        // Curate Dock first (5 slots)
        AppInfo[] dockSlots = new AppInfo[5];
        String[] dockKeywords0 = {"dialer", "phone", "telecom"};
        String[] dockKeywords1 = {"messaging", "mms", "messages"};
        String[] dockKeywords2 = (mode == MODE_TRAVEL)
                ? new String[]{"maps", "chrome", "browser"}
                : new String[]{"chrome", "brave", "browser"};
        String[] dockKeywords3 = (mode == MODE_WORK)
                ? new String[]{"calendar", "gm", "docs", "calculator"}
                : ((mode == MODE_EVENING)
                        ? new String[]{"spotify", "apple.android.music", "music", "photos"}
                        : new String[]{"camera", "maps"});
        String[] dockKeywords4 = (mode == MODE_WORK)
                ? new String[]{"settings", "calculator", "files"}
                : ((mode == MODE_EVENING)
                        ? new String[]{"youtube", "photos", "gallery"}
                        : new String[]{"photos", "gallery", "weather", "settings"});

        dockSlots[0] = pickBestMatch(catalogApps, dockKeywords0, usedKeys, mode);
        dockSlots[1] = pickBestMatch(catalogApps, dockKeywords1, usedKeys, mode);
        dockSlots[2] = pickBestMatch(catalogApps, dockKeywords2, usedKeys, mode);
        dockSlots[3] = pickBestMatch(catalogApps, dockKeywords3, usedKeys, mode);
        dockSlots[4] = pickBestMatch(catalogApps, dockKeywords4, usedKeys, mode);

        // Curate Home Grid apps matching mode focus (rows 1..3, leaving space clean)
        String[] priorityKeywords;
        if (mode == MODE_WORK) {
            priorityKeywords = new String[]{
                    "calendar", "gm", "mail", "outlook", "docs", "drive", "keep", "notes",
                    "slack", "teams", "zoom", "meet", "calculator", "clock", "deskclock",
                    "authenticator", "contacts", "files", "documentsui", "settings"
            };
        } else if (mode == MODE_EVENING) {
            priorityKeywords = new String[]{
                    "spotify", "apple.android.music", "simpmusic", "music", "poweramp", "justplayer",
                    "youtube", "netflix", "prime", "photos", "gallery", "kindle", "reader",
                    "duolingo", "weather", "deskclock", "clock", "camera"
            };
        } else {
            priorityKeywords = new String[]{
                    "maps", "earth", "translate", "uber", "ola", "rapido", "irctc", "makemytrip",
                    "wallet", "gpay", "paisa", "phonepe", "paytm", "camera", "photos",
                    "weather", "compass", "bluetooth", "calculator", "chrome", "settings"
            };
        }

        int gridLimit = Math.min(12, maxSlots);
        for (String kw : priorityKeywords) {
            if (pickedGrid.size() >= gridLimit) break;
            for (AppInfo a : catalogApps) {
                if (a == null || !ProfileHelper.isPrimaryProfile(a.userHandle)) continue;
                if (usedKeys.contains(appKey(a))) continue;
                if (!matchesFocusGridFilter(mode, a)) continue;
                String p = a.packageName.toLowerCase(Locale.ROOT);
                String l = a.label != null ? a.label.toLowerCase(Locale.ROOT) : "";
                if (p.contains(kw) || l.contains(kw)) {
                    pickedGrid.add(a);
                    usedKeys.add(appKey(a));
                    break;
                }
            }
        }

        // Fill up to at least 8 curated apps by category affinity so every mode visibly transforms Home
        for (AppInfo a : catalogApps) {
            if (pickedGrid.size() >= Math.min(8, maxSlots)) break;
            if (a == null || !ProfileHelper.isPrimaryProfile(a.userHandle)) continue;
            if (usedKeys.contains(appKey(a))) continue;
            if (matchesCategoryForMode(mode, a)) {
                pickedGrid.add(a);
                usedKeys.add(appKey(a));
            }
        }

        try {
            JSONArray pagesArr = new JSONArray();
            JSONArray page0Arr = new JSONArray();
            for (int i = 0; i < pickedGrid.size() && i < maxSlots; i++) {
                AppInfo a = pickedGrid.get(i);
                JSONObject obj = new JSONObject();
                obj.put("slot", i);
                obj.put("type", LauncherItem.TYPE_APP);
                obj.put("pkg", a.packageName);
                obj.put("act", a.activityName);
                obj.put("user", a.userSerial);
                page0Arr.put(obj);
            }
            pagesArr.put(page0Arr);

            JSONArray dockArr = new JSONArray();
            for (int i = 0; i < 5; i++) {
                JSONObject obj = new JSONObject();
                AppInfo a = dockSlots[i];
                if (a != null) {
                    obj.put("pkg", a.packageName);
                    obj.put("act", a.activityName);
                    obj.put("label", a.label);
                }
                dockArr.put(obj);
            }

            String pJson = pagesArr.toString();
            String dJson = dockArr.toString();
            String wJson = "[]";
            ed.putString(KEY_PAGES_JSON, pJson);
            ed.putString(KEY_DOCK_JSON, dJson);
            ed.putString(KEY_WIDGETS_JSON, wJson);
            ed.putString(SNAPSHOT_PAGES_PREFIX + mode, pJson);
            ed.putString(SNAPSHOT_DOCK_PREFIX + mode, dJson);
            ed.putString(SNAPSHOT_WIDGETS_PREFIX + mode, wJson);
        } catch (Throwable ignored) {}
    }

    private static AppInfo pickBestMatch(List<AppInfo> apps, String[] keywords, Set<String> used, int mode) {
        for (String kw : keywords) {
            for (AppInfo a : apps) {
                if (a == null || !ProfileHelper.isPrimaryProfile(a.userHandle)) continue;
                String p = a.packageName.toLowerCase(Locale.ROOT);
                String l = a.label != null ? a.label.toLowerCase(Locale.ROOT) : "";
                if ((p.contains(kw) || l.contains(kw)) && matchesFocusGridFilter(mode, a)) {
                    used.add(appKey(a));
                    return a;
                }
            }
        }
        return null;
    }

    private static boolean matchesFocusGridFilter(int mode, AppInfo a) {
        if (mode == MODE_WORK) {
            if (a.appCategory == ProfileHelper.CAT_GAMES || a.appCategory == ProfileHelper.CAT_SOCIAL) return false;
            String p = a.packageName.toLowerCase(Locale.ROOT);
            return !p.contains("spotify") && !p.contains("youtube") && !p.contains("netflix")
                    && !p.contains("whatsapp") && !p.contains("instagram");
        }
        if (mode == MODE_EVENING) {
            String p = a.packageName.toLowerCase(Locale.ROOT);
            return !p.contains("slack") && !p.contains("teams") && !p.contains("authenticator");
        }
        return true;
    }

    private static boolean matchesCategoryForMode(int mode, AppInfo a) {
        if (!matchesFocusGridFilter(mode, a)) return false;
        if (mode == MODE_WORK) {
            return a.appCategory == ProfileHelper.CAT_PRODUCTIVITY
                    || a.appCategory == ProfileHelper.CAT_FINANCE
                    || a.appCategory == ProfileHelper.CAT_TOOLS;
        }
        if (mode == MODE_EVENING) {
            return a.appCategory == ProfileHelper.CAT_MEDIA || a.appCategory == ProfileHelper.CAT_GAMES;
        }
        return a.appCategory == ProfileHelper.CAT_FINANCE || a.appCategory == ProfileHelper.CAT_MEDIA;
    }

    private static String appKey(AppInfo a) {
        return a.packageName + "/" + a.activityName + "#" + a.userSerial;
    }
}
