package com.custom.pixellauncher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.Xml;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 3rd-party APK Icon Pack Engine (ADW/Nova/Lawnchair/Apex compatible),
 * Smart Hybrid Adaptive Masking for un-themed icons, per-app overrides
 * (custom label, custom icon, swipe-up secondary launch target, biometric lock),
 * and App Drawer folder persistence.
 */
public final class IconPackHelper {

    public static final class IconPackInfo {
        public final String packageName;
        public final String label;
        public final Drawable icon;

        IconPackInfo(String packageName, String label, Drawable icon) {
            this.packageName = packageName;
            this.label = label;
            this.icon = icon;
        }
    }

    public static final class AppCustomOverride {
        public String customLabel = "";
        public String customIconPack = "";
        public String customIconDrawable = "";
        public String swipeUpPkg = "";
        public String swipeUpAct = "";
        public String swipeUpLabel = "";
        public boolean locked = false;

        public boolean isEmpty() {
            return customLabel.isEmpty() && customIconDrawable.isEmpty()
                    && swipeUpPkg.isEmpty() && !locked;
        }
    }

    public static final class DrawerFolderSpec {
        public String id;
        public String name;
        public final List<String> componentKeys = new ArrayList<>();

        public DrawerFolderSpec(String id, String name) {
            this.id = id;
            this.name = name != null && !name.isEmpty() ? name : "Folder";
        }
    }

    public static final class LoadedPack {
        public final String packageName;
        public final Resources resources;
        public final Map<String, String> componentToDrawable = new HashMap<>();
        public final Map<String, String> pkgToDrawable = new HashMap<>();
        public final Map<String, String> calendarPrefixMap = new HashMap<>();
        public final List<String> allDrawableNames = new ArrayList<>();
        public final List<String> iconBackNames = new ArrayList<>();
        public String iconMaskName = "";
        public String iconUponName = "";
        public float iconScale = 0.78f;
        public int packDominantColor = Color.TRANSPARENT;

        LoadedPack(String packageName, Resources resources) {
            this.packageName = packageName;
            this.resources = resources;
        }
    }

    private static final String PREFS_NAME = "PixelLauncherPrefs";
    private static final String PREF_KEY_ICON_PACK = "pref_active_icon_pack_pkg";
    private static final String PREF_KEY_APP_CUSTOMS_JSON = "pref_app_custom_overrides_json";
    private static final String PREF_KEY_DRAWER_FOLDERS_JSON = "pref_drawer_folders_json";

    private static final String[] ICON_PACK_ACTIONS = new String[]{
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.anddoes.launcher.THEME",
            "com.gau.go.launcherex.theme",
            "com.teslacoilsw.launcher.THEME"
    };

    private static final Map<String, LoadedPack> PACK_CACHE = new HashMap<>();

    private IconPackHelper() {}

    public static String getActiveIconPackPackage(Context context) {
        if (context == null) return "";
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(PREF_KEY_ICON_PACK, "");
    }

    public static void setActiveIconPackPackage(Context context, String packageName) {
        if (context == null) return;
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(PREF_KEY_ICON_PACK, packageName != null ? packageName : "")
                .apply();
    }

    public static void clearCache() {
        PACK_CACHE.clear();
    }

    public static List<IconPackInfo> queryInstalledIconPacks(Context context) {
        List<IconPackInfo> out = new ArrayList<>();
        if (context == null) return out;
        PackageManager pm = context.getPackageManager();
        Map<String, IconPackInfo> seen = new LinkedHashMap<>();

        for (String action : ICON_PACK_ACTIONS) {
            try {
                Intent i = new Intent(action);
                List<ResolveInfo> list = pm.queryIntentActivities(i, PackageManager.GET_META_DATA);
                if (list == null) continue;
                for (ResolveInfo ri : list) {
                    if (ri == null || ri.activityInfo == null) continue;
                    String pkg = ri.activityInfo.packageName;
                    if (pkg == null || pkg.isEmpty() || seen.containsKey(pkg)) continue;
                    CharSequence lblCs = ri.loadLabel(pm);
                    String lbl = lblCs != null ? lblCs.toString() : pkg;
                    Drawable ic = null;
                    try {
                        ic = pm.getApplicationIcon(pkg);
                    } catch (Throwable ignored) {}
                    seen.put(pkg, new IconPackInfo(pkg, lbl, ic));
                }
            } catch (Throwable ignored) {}
        }

        out.addAll(seen.values());
        Collections.sort(out, new Comparator<IconPackInfo>() {
            @Override
            public int compare(IconPackInfo a, IconPackInfo b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return out;
    }

    public static synchronized LoadedPack loadIconPack(Context context, String packPkg) {
        if (context == null || packPkg == null || packPkg.isEmpty()) return null;
        LoadedPack cached = PACK_CACHE.get(packPkg);
        if (cached != null) return cached;

        try {
            PackageManager pm = context.getPackageManager();
            Resources res = pm.getResourcesForApplication(packPkg);
            LoadedPack pack = new LoadedPack(packPkg, res);
            parseAppFilter(pack, res, packPkg);
            parseDrawableXml(pack, res, packPkg);
            if (pack.allDrawableNames.isEmpty() && !pack.componentToDrawable.isEmpty()) {
                Set<String> uniq = new HashSet<>(pack.componentToDrawable.values());
                pack.allDrawableNames.addAll(uniq);
                Collections.sort(pack.allDrawableNames);
            }
            pack.packDominantColor = samplePackPaletteColor(pack);
            PACK_CACHE.put(packPkg, pack);
            return pack;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void parseAppFilter(LoadedPack pack, Resources res, String packPkg) {
        XmlPullParser parser = null;
        InputStream rawAsset = null;
        try {
            int xmlId = res.getIdentifier("appfilter", "xml", packPkg);
            if (xmlId != 0) {
                parser = res.getXml(xmlId);
            } else {
                rawAsset = res.getAssets().open("appfilter.xml");
                parser = Xml.newPullParser();
                parser.setInput(rawAsset, "UTF-8");
            }
            int ev = parser.getEventType();
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG) {
                    String tag = parser.getName();
                    if ("item".equals(tag)) {
                        String comp = normalizeComponentAttr(parser.getAttributeValue(null, "component"));
                        String draw = parser.getAttributeValue(null, "drawable");
                        if (!comp.isEmpty() && draw != null && !draw.isEmpty()) {
                            pack.componentToDrawable.put(comp, draw);
                            int slash = comp.indexOf('/');
                            if (slash > 0) {
                                String pkgOnly = comp.substring(0, slash);
                                if (!pack.pkgToDrawable.containsKey(pkgOnly)) {
                                    pack.pkgToDrawable.put(pkgOnly, draw);
                                }
                            }
                        }
                    } else if ("calendar".equals(tag)) {
                        String comp = normalizeComponentAttr(parser.getAttributeValue(null, "component"));
                        String prefix = parser.getAttributeValue(null, "prefix");
                        if (!comp.isEmpty() && prefix != null && !prefix.isEmpty()) {
                            pack.calendarPrefixMap.put(comp, prefix);
                        }
                    } else if ("iconback".equals(tag)) {
                        for (int a = 0; a < parser.getAttributeCount(); a++) {
                            String v = parser.getAttributeValue(a);
                            if (v != null && !v.isEmpty()) pack.iconBackNames.add(v);
                        }
                    } else if ("iconmask".equals(tag)) {
                        String v = parser.getAttributeValue(null, "img1");
                        if (v == null && parser.getAttributeCount() > 0) v = parser.getAttributeValue(0);
                        if (v != null) pack.iconMaskName = v;
                    } else if ("iconupon".equals(tag)) {
                        String v = parser.getAttributeValue(null, "img1");
                        if (v == null && parser.getAttributeCount() > 0) v = parser.getAttributeValue(0);
                        if (v != null) pack.iconUponName = v;
                    } else if ("scale".equals(tag)) {
                        try {
                            String f = parser.getAttributeValue(null, "factor");
                            if (f != null) {
                                pack.iconScale = Math.max(0.45f, Math.min(1.05f, Float.parseFloat(f)));
                            }
                        } catch (Throwable ignored) {}
                    }
                }
                ev = parser.next();
            }
        } catch (Throwable ignored) {
        } finally {
            if (rawAsset != null) {
                try { rawAsset.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private static void parseDrawableXml(LoadedPack pack, Resources res, String packPkg) {
        XmlPullParser parser = null;
        InputStream rawAsset = null;
        Set<String> uniq = new HashSet<>(pack.allDrawableNames);
        try {
            int xmlId = res.getIdentifier("drawable", "xml", packPkg);
            if (xmlId != 0) {
                parser = res.getXml(xmlId);
            } else {
                rawAsset = res.getAssets().open("drawable.xml");
                parser = Xml.newPullParser();
                parser.setInput(rawAsset, "UTF-8");
            }
            int ev = parser.getEventType();
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && "item".equals(parser.getName())) {
                    String draw = parser.getAttributeValue(null, "drawable");
                    if (draw != null && !draw.isEmpty() && !uniq.contains(draw)) {
                        uniq.add(draw);
                        pack.allDrawableNames.add(draw);
                    }
                }
                ev = parser.next();
            }
        } catch (Throwable ignored) {
        } finally {
            if (rawAsset != null) {
                try { rawAsset.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private static String normalizeComponentAttr(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.startsWith("ComponentInfo{") && s.endsWith("}")) {
            s = s.substring("ComponentInfo{".length(), s.length() - 1);
        }
        return s;
    }

    private static int samplePackPaletteColor(LoadedPack pack) {
        if (pack == null) return Color.TRANSPARENT;
        String candidate = !pack.iconBackNames.isEmpty()
                ? pack.iconBackNames.get(0)
                : (!pack.allDrawableNames.isEmpty() ? pack.allDrawableNames.get(0) : "");
        if (candidate.isEmpty()) return Color.TRANSPARENT;
        Drawable d = loadPackDrawable(pack, candidate);
        return d != null ? IconNormalizer.extractSplashTintColor(d) : Color.TRANSPARENT;
    }

    public static Drawable loadPackDrawable(LoadedPack pack, String drawableName) {
        if (pack == null || drawableName == null || drawableName.isEmpty()) return null;
        try {
            int id = pack.resources.getIdentifier(drawableName, "drawable", pack.packageName);
            if (id != 0) {
                return pack.resources.getDrawable(id, null);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static Drawable resolvePackOrHybridIcon(
            Context context,
            LoadedPack activePack,
            String pkg,
            String activity,
            Drawable fallbackRaw,
            int shapeMode,
            AppCustomOverride perAppOverride) {
        if (context == null) return fallbackRaw;

        // 1. Explicit per-app icon override always wins
        if (perAppOverride != null && !perAppOverride.customIconDrawable.isEmpty() && !perAppOverride.customIconPack.isEmpty()) {
            LoadedPack overridePack = loadIconPack(context, perAppOverride.customIconPack);
            Drawable d = loadPackDrawable(overridePack, perAppOverride.customIconDrawable);
            if (d != null) {
                return IconNormalizer.normalizeWithShape(context, d, shapeMode);
            }
        }

        if (activePack != null && pkg != null) {
            String key = pkg + "/" + (activity != null ? activity : "");

            // 2. Dynamic Calendar icon support
            String calPrefix = activePack.calendarPrefixMap.get(key);
            if (calPrefix != null && !calPrefix.isEmpty()) {
                int dom = Calendar.getInstance().get(Calendar.DAY_OF_MONTH);
                Drawable d = loadPackDrawable(activePack, calPrefix + dom);
                if (d != null) {
                    return IconNormalizer.normalizeWithShape(context, d, shapeMode);
                }
            }

            // 3. Exact ComponentInfo match, then package fallback
            String drawName = activePack.componentToDrawable.get(key);
            if (drawName == null) drawName = activePack.pkgToDrawable.get(pkg);
            if (drawName != null) {
                Drawable d = loadPackDrawable(activePack, drawName);
                if (d != null) {
                    return IconNormalizer.normalizeWithShape(context, d, shapeMode);
                }
            }

            // 4. Smart Hybrid Masking for un-themed apps (pack mask/back OR harmonic tonal plate)
            Drawable masked = applyHybridMask(context, activePack, fallbackRaw, pkg, shapeMode);
            if (masked != null) {
                return masked;
            }
        }

        return IconNormalizer.normalizeWithShape(context, fallbackRaw, shapeMode);
    }

    private static Drawable applyHybridMask(
            Context context, LoadedPack pack, Drawable raw, String pkg, int shapeMode) {
        if (raw == null) return null;
        try {
            final int size = 192;
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);

            boolean drewPackBack = false;
            if (!pack.iconBackNames.isEmpty()) {
                int idx = Math.abs(pkg.hashCode()) % pack.iconBackNames.size();
                Drawable back = loadPackDrawable(pack, pack.iconBackNames.get(idx));
                if (back != null) {
                    back.setBounds(0, 0, size, size);
                    back.draw(canvas);
                    drewPackBack = true;
                }
            }
            if (!drewPackBack && pack.packDominantColor != Color.TRANSPARENT) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                int c = pack.packDominantColor;
                int softBg = Color.argb(255,
                        Math.min(255, (Color.red(c) * 2 + 235) / 3),
                        Math.min(255, (Color.green(c) * 2 + 235) / 3),
                        Math.min(255, (Color.blue(c) * 2 + 235) / 3));
                p.setColor(softBg);
                canvas.drawRect(0, 0, size, size, p);
            } else if (!drewPackBack) {
                canvas.drawColor(Color.WHITE);
            }

            Drawable fg = raw;
            if (Build.VERSION.SDK_INT >= 26 && raw instanceof AdaptiveIconDrawable) {
                Drawable aidFg = ((AdaptiveIconDrawable) raw).getForeground();
                if (aidFg != null && drewPackBack) {
                    fg = aidFg;
                }
            }
            float scale = Math.max(0.55f, Math.min(0.92f, pack.iconScale));
            int fgSize = Math.round(size * scale);
            int off = (size - fgSize) / 2;
            fg.setBounds(off, off, off + fgSize, off + fgSize);
            fg.draw(canvas);

            if (!pack.iconMaskName.isEmpty()) {
                Drawable maskD = loadPackDrawable(pack, pack.iconMaskName);
                if (maskD != null) {
                    Bitmap maskBmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                    Canvas mc = new Canvas(maskBmp);
                    maskD.setBounds(0, 0, size, size);
                    maskD.draw(mc);
                    Paint mp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    mp.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
                    canvas.drawBitmap(maskBmp, 0f, 0f, mp);
                    maskBmp.recycle();
                }
            } else {
                Bitmap clipped = IconNormalizer.clipBitmapToShape(out, size, 2, shapeMode);
                out.recycle();
                out = clipped;
            }

            if (!pack.iconUponName.isEmpty()) {
                Drawable upon = loadPackDrawable(pack, pack.iconUponName);
                if (upon != null) {
                    upon.setBounds(0, 0, size, size);
                    upon.draw(canvas);
                }
            }

            return new BitmapDrawable(context.getResources(), out);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ---- Per-App Customizations (Custom Label, Custom Icon, Swipe-Up App, Biometric Lock) ----

    public static String makeComponentKey(String pkg, String act) {
        return (pkg != null ? pkg : "") + "/" + (act != null ? act : "");
    }

    public static Map<String, AppCustomOverride> getAllCustomOverrides(Context context) {
        Map<String, AppCustomOverride> map = new HashMap<>();
        if (context == null) return map;
        try {
            String raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(PREF_KEY_APP_CUSTOMS_JSON, "{}");
            JSONObject root = new JSONObject(raw);
            JSONArray keys = root.names();
            if (keys == null) return map;
            for (int i = 0; i < keys.length(); i++) {
                String k = keys.optString(i, "");
                JSONObject o = root.optJSONObject(k);
                if (k.isEmpty() || o == null) continue;
                AppCustomOverride cfg = new AppCustomOverride();
                cfg.customLabel = o.optString("label", "");
                cfg.customIconPack = o.optString("pack", "");
                cfg.customIconDrawable = o.optString("draw", "");
                cfg.swipeUpPkg = o.optString("swipePkg", "");
                cfg.swipeUpAct = o.optString("swipeAct", "");
                cfg.swipeUpLabel = o.optString("swipeLabel", "");
                cfg.locked = o.optBoolean("locked", false);
                if (!cfg.isEmpty()) map.put(k, cfg);
            }
        } catch (Throwable ignored) {}
        return map;
    }

    public static AppCustomOverride getOverride(Context context, String pkg, String act) {
        return getAllCustomOverrides(context).get(makeComponentKey(pkg, act));
    }

    public static boolean isAppLocked(Context context, String pkg, String act) {
        if (context == null || pkg == null || pkg.isEmpty()) return false;
        Map<String, AppCustomOverride> all = getAllCustomOverrides(context);
        if (act != null && !act.isEmpty()) {
            AppCustomOverride ov = all.get(makeComponentKey(pkg, act));
            if (ov != null && ov.locked) return true;
        }
        String prefix = pkg + "/";
        for (Map.Entry<String, AppCustomOverride> e : all.entrySet()) {
            if (e.getKey() != null && e.getKey().startsWith(prefix) && e.getValue() != null && e.getValue().locked) {
                return true;
            }
        }
        return false;
    }

    public static void setAppLocked(Context context, String pkg, String act, boolean locked) {
        if (context == null || pkg == null || pkg.isEmpty()) return;
        Map<String, AppCustomOverride> all = getAllCustomOverrides(context);
        if (act != null && !act.isEmpty()) {
            AppCustomOverride cur = all.get(makeComponentKey(pkg, act));
            AppCustomOverride draft = new AppCustomOverride();
            if (cur != null) {
                draft.customLabel = cur.customLabel;
                draft.customIconPack = cur.customIconPack;
                draft.customIconDrawable = cur.customIconDrawable;
                draft.swipeUpPkg = cur.swipeUpPkg;
                draft.swipeUpAct = cur.swipeUpAct;
                draft.swipeUpLabel = cur.swipeUpLabel;
            }
            draft.locked = locked;
            saveOverride(context, pkg, act, draft);
        }
        if (!locked) {
            // Clear any component-level lock flags for this package so unlock consistently unlocks the app
            String prefix = pkg + "/";
            for (Map.Entry<String, AppCustomOverride> e : all.entrySet()) {
                if (e.getKey() != null && e.getKey().startsWith(prefix)
                        && e.getValue() != null && e.getValue().locked) {
                    AppCustomOverride v = e.getValue();
                    v.locked = false;
                    int slash = e.getKey().indexOf('/');
                    String eAct = slash >= 0 ? e.getKey().substring(slash + 1) : "";
                    saveOverride(context, pkg, eAct, v);
                }
            }
        }
    }

    public static Set<String> getLockedPackages(Context context) {
        Set<String> pkgs = new HashSet<>();
        Map<String, AppCustomOverride> all = getAllCustomOverrides(context);
        for (Map.Entry<String, AppCustomOverride> e : all.entrySet()) {
            if (e.getValue() != null && e.getValue().locked && e.getKey() != null) {
                int slash = e.getKey().indexOf('/');
                pkgs.add(slash > 0 ? e.getKey().substring(0, slash) : e.getKey());
            }
        }
        return pkgs;
    }

    public static void saveOverride(Context context, String pkg, String act, AppCustomOverride cfg) {
        if (context == null || pkg == null || pkg.isEmpty()) return;
        try {
            Map<String, AppCustomOverride> all = getAllCustomOverrides(context);
            String key = makeComponentKey(pkg, act);
            if (cfg == null || cfg.isEmpty()) {
                all.remove(key);
            } else {
                all.put(key, cfg);
            }
            JSONObject root = new JSONObject();
            for (Map.Entry<String, AppCustomOverride> e : all.entrySet()) {
                AppCustomOverride v = e.getValue();
                JSONObject o = new JSONObject();
                o.put("label", v.customLabel);
                o.put("pack", v.customIconPack);
                o.put("draw", v.customIconDrawable);
                o.put("swipePkg", v.swipeUpPkg);
                o.put("swipeAct", v.swipeUpAct);
                o.put("swipeLabel", v.swipeUpLabel);
                o.put("locked", v.locked);
                root.put(e.getKey(), o);
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(PREF_KEY_APP_CUSTOMS_JSON, root.toString())
                    .apply();
        } catch (Throwable ignored) {}
    }

    // ---- App Drawer Folders Persistence ----

    public static List<DrawerFolderSpec> loadDrawerFolders(Context context) {
        List<DrawerFolderSpec> out = new ArrayList<>();
        if (context == null) return out;
        try {
            String raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(PREF_KEY_DRAWER_FOLDERS_JSON, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                DrawerFolderSpec spec = new DrawerFolderSpec(o.optString("id"), o.optString("name"));
                JSONArray comps = o.optJSONArray("comps");
                if (comps != null) {
                    for (int c = 0; c < comps.length(); c++) {
                        String ck = comps.optString(c, "");
                        if (!ck.isEmpty()) spec.componentKeys.add(ck);
                    }
                }
                if (!spec.componentKeys.isEmpty()) {
                    out.add(spec);
                }
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public static void saveDrawerFolders(Context context, List<DrawerFolderSpec> folders) {
        if (context == null) return;
        try {
            JSONArray arr = new JSONArray();
            if (folders != null) {
                for (DrawerFolderSpec spec : folders) {
                    if (spec == null || spec.componentKeys.isEmpty()) continue;
                    JSONObject o = new JSONObject();
                    o.put("id", spec.id);
                    o.put("name", spec.name);
                    JSONArray comps = new JSONArray();
                    for (String k : spec.componentKeys) comps.put(k);
                    o.put("comps", comps);
                    arr.put(o);
                }
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(PREF_KEY_DRAWER_FOLDERS_JSON, arr.toString())
                    .apply();
        } catch (Throwable ignored) {}
    }
}
