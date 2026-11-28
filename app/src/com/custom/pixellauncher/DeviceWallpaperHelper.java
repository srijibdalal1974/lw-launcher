package com.custom.pixellauncher;

import android.app.WallpaperColors;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.service.wallpaper.WallpaperService;

import org.xmlpull.v1.XmlPullParser;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Discovers the active device wallpaper and real static/live wallpapers installed on the device
 * without using hardcoded gradient placeholders or private signature providers.
 */
final class DeviceWallpaperHelper {

    static final class WallpaperOption {
        final String id;
        final String title;
        final boolean isLive;
        final ComponentName liveComponent;
        final String packageName;
        final int thumbResId;
        final int fullResId;
        final boolean isBuiltIn;
        final Bitmap thumbnailBitmap;

        WallpaperOption(
                String id,
                String title,
                boolean isLive,
                ComponentName liveComponent,
                String packageName,
                int thumbResId,
                int fullResId,
                boolean isBuiltIn,
                Bitmap thumbnailBitmap) {
            this.id = id;
            this.title = title;
            this.isLive = isLive;
            this.liveComponent = liveComponent;
            this.packageName = packageName;
            this.thumbResId = thumbResId;
            this.fullResId = fullResId;
            this.isBuiltIn = isBuiltIn;
            this.thumbnailBitmap = thumbnailBitmap;
        }
    }

    private static final String ACTION_LAUNCHER3_PARTNER =
            "com.android.launcher3.action.PARTNER_CUSTOMIZATION";
    private static final String ACTION_WALLPAPER_PARTNER =
            "com.android.wallpaper.action.PARTNER_CUSTOMIZATION";
    private static final String ANDROID_NS =
            "http://schemas.android.com/apk/res/android";

    private static volatile String cachedActiveKey = null;
    private static volatile Bitmap cachedCurrentThumb = null;
    private static volatile List<WallpaperOption> cachedOptions = null;
    private static volatile String cachedOptionsKey = null;

    private DeviceWallpaperHelper() {}

    static synchronized void invalidateCache() {
        cachedActiveKey = null;
        cachedCurrentThumb = null;
        cachedOptions = null;
        cachedOptionsKey = null;
    }

    static Bitmap getCachedCurrentThumb(Context ctx) {
        String key = buildActiveWallpaperKey(ctx);
        if (cachedCurrentThumb != null && !cachedCurrentThumb.isRecycled() && key.equals(cachedActiveKey)) {
            return cachedCurrentThumb;
        }
        return null;
    }

    static List<WallpaperOption> getCachedOptions(Context ctx, boolean isNight) {
        String key = buildActiveWallpaperKey(ctx) + "|night=" + isNight;
        if (cachedOptions != null && key.equals(cachedOptionsKey)) {
            return cachedOptions;
        }
        return null;
    }

    private static String buildActiveWallpaperKey(Context ctx) {
        try {
            WallpaperManager wm = WallpaperManager.getInstance(ctx);
            WallpaperInfo info = wm != null ? wm.getWallpaperInfo() : null;
            if (info != null && info.getComponent() != null) {
                return "live:" + info.getComponent().flattenToShortString();
            }
            if (Build.VERSION.SDK_INT >= 24 && wm != null) {
                return "static:" + wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM);
            }
        } catch (Throwable ignored) {}
        return "static";
    }

    static Bitmap loadCurrentWallpaperThumbnail(Context ctx, int reqW, int reqH) {
        if (ctx == null) return null;
        String activeKey = buildActiveWallpaperKey(ctx);
        if (cachedCurrentThumb != null && !cachedCurrentThumb.isRecycled() && activeKey.equals(cachedActiveKey)) {
            return cachedCurrentThumb;
        }

        PackageManager pm = ctx.getPackageManager();
        WallpaperManager wm = WallpaperManager.getInstance(ctx);
        Bitmap result = null;

        // 1. Live wallpaper active on the device (e.g. Pixel Live Wallpapers)
        try {
            WallpaperInfo liveInfo = wm != null ? wm.getWallpaperInfo() : null;
            if (liveInfo != null) {
                Drawable thumb = liveInfo.loadThumbnail(pm);
                if (thumb == null) {
                    thumb = liveInfo.loadIcon(pm);
                }
                result = drawableToCenterCropBitmap(thumb, reqW, reqH);
            }
        } catch (Throwable ignored) {}

        // 2. Fast static wallpaper peek (if system exposes it cleanly)
        if (result == null && wm != null) {
            try {
                Drawable fast = wm.peekFastDrawable();
                result = drawableToCenterCropBitmap(fast, reqW, reqH);
            } catch (Throwable ignored) {}
        }

        // 3. Direct static wallpaper drawable (may throw SecurityException without storage access on Android 13+)
        if (result == null && wm != null) {
            try {
                Drawable full = wm.getDrawable();
                result = drawableToCenterCropBitmap(full, reqW, reqH);
            } catch (SecurityException ignored) {
            } catch (Throwable ignored) {}
        }

        // 4. Device built-in default wallpaper ONLY if the device is actually still on factory default id (<= 1)
        if (result == null && wm != null) {
            boolean isFactoryDefault = false;
            try {
                if (Build.VERSION.SDK_INT >= 24) {
                    isFactoryDefault = wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM) <= 1;
                }
            } catch (Throwable ignored) {}
            if (isFactoryDefault) {
                try {
                    Drawable builtIn = wm.getBuiltInDrawable(reqW, reqH, true, 0.5f, 0.5f);
                    result = drawableToCenterCropBitmap(builtIn, reqW, reqH);
                } catch (Throwable ignored) {}
            }
        }

        // 5. Real locally-applied static wallpaper cache (matches current FLAG_SYSTEM wallpaperId)
        if (result == null) {
            result = loadSavedAppliedThumb(ctx, activeKey, reqW, reqH);
        }

        // 6. Real active WallpaperColors wave artwork when Android 14+ blocks direct bitmap read
        if (result == null) {
            result = buildActiveColorsBitmap(ctx, wm, reqW, reqH);
        }

        if (result != null) {
            synchronized (DeviceWallpaperHelper.class) {
                cachedActiveKey = activeKey;
                cachedCurrentThumb = result;
            }
        }
        return result;
    }

    static List<WallpaperOption> loadAvailableDeviceWallpapers(
            Context ctx, int maxCount, int cardW, int cardH, boolean preferNight) {
        if (ctx == null) return new ArrayList<>();
        String activeKey = buildActiveWallpaperKey(ctx);
        String cacheKey = activeKey + "|night=" + preferNight;
        synchronized (DeviceWallpaperHelper.class) {
            if (cachedOptions != null && cacheKey.equals(cachedOptionsKey)) {
                return cachedOptions;
            }
        }

        PackageManager pm = ctx.getPackageManager();
        WallpaperManager wm = WallpaperManager.getInstance(ctx);
        ComponentName activeLiveComp = null;
        try {
            WallpaperInfo activeInfo = wm != null ? wm.getWallpaperInfo() : null;
            if (activeInfo != null) {
                activeLiveComp = activeInfo.getComponent();
            }
        } catch (Throwable ignored) {}

        List<WallpaperOption> liveOptions = collectLiveWallpapers(ctx, pm, activeLiveComp, cardW, cardH, maxCount * 2);
        List<WallpaperOption> staticOptions = collectStaticWallpapers(ctx, pm, wm, cardW, cardH, preferNight, maxCount * 2);
        List<WallpaperOption> bundledOptions = collectBundledWallpapers(ctx, cardW, cardH);

        List<WallpaperOption> merged = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        int si = 0;
        int bi = 0;
        int li = 0;
        while (merged.size() < maxCount
                && (si < staticOptions.size() || bi < bundledOptions.size() || li < liveOptions.size())) {
            if (bi < bundledOptions.size()) {
                WallpaperOption opt = bundledOptions.get(bi++);
                if (seenIds.add(opt.id)) merged.add(opt);
            }
            if (merged.size() >= maxCount) break;
            if (si < staticOptions.size()) {
                WallpaperOption opt = staticOptions.get(si++);
                if (seenIds.add(opt.id)) merged.add(opt);
            }
            if (merged.size() >= maxCount) break;
            if (li < liveOptions.size()) {
                WallpaperOption opt = liveOptions.get(li++);
                if (seenIds.add(opt.id)) merged.add(opt);
            }
        }

        synchronized (DeviceWallpaperHelper.class) {
            cachedOptionsKey = cacheKey;
            cachedOptions = merged;
        }
        return merged;
    }

    private static List<WallpaperOption> collectLiveWallpapers(
            Context ctx,
            PackageManager pm,
            ComponentName activeComp,
            int cardW,
            int cardH,
            int limit) {
        List<WallpaperOption> out = new ArrayList<>();
        try {
            Intent query = new Intent(WallpaperService.SERVICE_INTERFACE);
            List<ResolveInfo> services = pm.queryIntentServices(query, PackageManager.GET_META_DATA);
            if (services == null) return out;

            Set<String> seenComp = new HashSet<>();
            // Prefer real scenic/video live wallpapers over icon-based interactive template engines
            List<ResolveInfo> scenic = new ArrayList<>();
            List<ResolveInfo> generators = new ArrayList<>();
            for (ResolveInfo ri : services) {
                if (ri == null || ri.serviceInfo == null) continue;
                String pkg = ri.serviceInfo.packageName;
                String cls = ri.serviceInfo.name != null ? ri.serviceInfo.name : "";
                boolean isGeneratorIcon = cls.contains("AiWallpaperService")
                        || cls.contains("EmojiWallpaperService")
                        || cls.contains("CatSmileWallpaperService")
                        || cls.contains("MagicPortraitWallpaperService")
                        || cls.contains("CinematicWallpaperService")
                        || cls.contains("PackWallpaperService");
                if (isGeneratorIcon) {
                    generators.add(ri);
                } else if ((pkg != null && pkg.contains("pixel.livewallpaper")) || cls.contains("wallpapers2")) {
                    scenic.add(0, ri);
                } else {
                    scenic.add(ri);
                }
            }
            List<ResolveInfo> prioritized = new ArrayList<>(scenic);
            // Only append template generator entries if very few scenic live wallpapers exist
            if (scenic.size() < 2) {
                prioritized.addAll(generators);
            }

            for (ResolveInfo ri : prioritized) {
                if (out.size() >= limit) break;
                if (ri.serviceInfo == null) continue;
                ComponentName comp = new ComponentName(ri.serviceInfo.packageName, ri.serviceInfo.name);
                if (activeComp != null && activeComp.equals(comp)) continue;
                String key = "live:" + comp.flattenToShortString();
                if (!seenComp.add(key)) continue;

                try {
                    WallpaperInfo info = new WallpaperInfo(ctx, ri);
                    Drawable thumb = info.loadThumbnail(pm);
                    if (thumb == null) continue;
                    Bitmap bmp = drawableToCenterCropBitmap(thumb, cardW, cardH);
                    if (bmp == null) continue;
                    CharSequence label = info.loadLabel(pm);
                    String title = label != null ? label.toString() : comp.getShortClassName();
                    out.add(new WallpaperOption(
                            key, title, true, comp, ri.serviceInfo.packageName, 0, 0, false, bmp));
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static List<WallpaperOption> collectStaticWallpapers(
            Context ctx,
            PackageManager pm,
            WallpaperManager wm,
            int cardW,
            int cardH,
            boolean preferNight,
            int limit) {
        List<WallpaperOption> out = new ArrayList<>();
        Set<String> partnerPkgs = new LinkedHashSet<>();

        try {
            addReceiverPackages(pm, ACTION_LAUNCHER3_PARTNER, partnerPkgs);
            addReceiverPackages(pm, ACTION_WALLPAPER_PARTNER, partnerPkgs);
        } catch (Throwable ignored) {}

        partnerPkgs.add("com.google.android.apps.wallpaper.pixel");
        partnerPkgs.add("com.android.wallpaperpicker");
        partnerPkgs.add("com.android.wallpaper");

        Set<String> seenStems = new HashSet<>();
        for (String pkg : partnerPkgs) {
            if (out.size() >= limit) break;
            try {
                Resources res = pm.getResourcesForApplication(pkg);
                if (res == null) continue;
                collectFromWallpapersXml(res, pkg, cardW, cardH, preferNight, limit, seenStems, out);
                if (out.size() < limit) {
                    collectFromLegacyArray(res, pkg, "wallpapers", cardW, cardH, limit, seenStems, out);
                }
                if (out.size() < limit) {
                    collectFromLegacyArray(res, pkg, "partner_wallpapers", cardW, cardH, limit, seenStems, out);
                }
            } catch (Throwable ignored) {}
        }

        if (out.isEmpty() && wm != null) {
            try {
                Drawable builtIn = wm.getBuiltInDrawable(cardW, cardH, true, 0.5f, 0.5f);
                Bitmap bmp = drawableToCenterCropBitmap(builtIn, cardW, cardH);
                if (bmp != null) {
                    out.add(new WallpaperOption(
                            "builtin:default", "Default wallpaper", false, null, ctx.getPackageName(), 0, 0, true, bmp));
                }
            } catch (Throwable ignored) {}
        }
        return out;
    }

    private static List<WallpaperOption> collectBundledWallpapers(Context ctx, int cardW, int cardH) {
        List<WallpaperOption> out = new ArrayList<>();
        Resources res = ctx.getResources();
        String pkg = ctx.getPackageName();
        int[] ids = new int[]{
                R.drawable.bundled_wp_fjord,
                R.drawable.bundled_wp_alpine,
                R.drawable.bundled_wp_dunes,
                R.drawable.bundled_wp_nebula
        };
        String[] titles = new String[]{
                "Glacier Fjord",
                "Alpine Mist",
                "Twilight Dunes",
                "Nebula Silk"
        };
        for (int i = 0; i < ids.length; i++) {
            Bitmap thumb = decodeSampledResource(res, ids[i], cardW, cardH);
            if (thumb != null) {
                out.add(new WallpaperOption(
                        "bundled:" + titles[i],
                        titles[i],
                        false,
                        null,
                        pkg,
                        ids[i],
                        ids[i],
                        false,
                        thumb));
            }
        }
        return out;
    }

    private static void addReceiverPackages(PackageManager pm, String action, Set<String> out) {
        List<ResolveInfo> list = pm.queryBroadcastReceivers(new Intent(action), 0);
        if (list == null) return;
        for (ResolveInfo ri : list) {
            if (ri != null && ri.activityInfo != null && ri.activityInfo.packageName != null) {
                out.add(ri.activityInfo.packageName);
            }
        }
    }

    private static void collectFromWallpapersXml(
            Resources res,
            String pkg,
            int cardW,
            int cardH,
            boolean preferNight,
            int limit,
            Set<String> seenStems,
            List<WallpaperOption> out) {
        int xmlId = res.getIdentifier("wallpapers", "xml", pkg);
        if (xmlId == 0) return;

        List<StaticXmlEntry> preferred = new ArrayList<>();
        List<StaticXmlEntry> alternate = new ArrayList<>();
        try (XmlResourceParser parser = res.getXml(xmlId)) {
            int eventType = parser.getEventType();
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG) {
                    String tag = parser.getName();
                    if ("static-wallpaper".equals(tag) || "wallpaper".equals(tag)) {
                        String idAttr = getXmlStringAttr(parser, "id");
                        int srcId = getXmlResAttr(parser, "src");
                        if (srcId == 0) srcId = getXmlResAttr(parser, "drawable");
                        int thumbId = getXmlResAttr(parser, "thumbnail");
                        if (thumbId == 0) thumbId = srcId;
                        int titleId = getXmlResAttr(parser, "title");
                        String title = "";
                        if (titleId != 0) {
                            try {
                                title = res.getString(titleId);
                            } catch (Throwable ignored) {}
                        }
                        if (title.isEmpty()) title = idAttr != null ? idAttr : "Wallpaper";
                        if (srcId != 0 && thumbId != 0) {
                            String stem = normalizeWallpaperStem(idAttr != null ? idAttr : String.valueOf(srcId));
                            StaticXmlEntry entry = new StaticXmlEntry(idAttr, stem, title, thumbId, srcId);
                            String lowerId = idAttr != null ? idAttr.toLowerCase(Locale.US) : "";
                            boolean matchesMode = (preferNight && lowerId.endsWith("_dark"))
                                    || (!preferNight && lowerId.endsWith("_light"))
                                    || (!lowerId.endsWith("_dark") && !lowerId.endsWith("_light"));
                            if (matchesMode) {
                                preferred.add(entry);
                            } else {
                                alternate.add(entry);
                            }
                        }
                    }
                }
                eventType = parser.next();
            }
        } catch (Throwable ignored) {}

        // Spread picks across categories and skip repeating red/pink items first when varied options exist
        List<StaticXmlEntry> ordered = new ArrayList<>(preferred.size() + alternate.size());
        if (preferred.size() > 6) {
            int step = Math.max(2, preferred.size() / Math.max(1, limit));
            for (int offset = 1; offset <= step; offset++) {
                int start = offset % step;
                for (int i = start; i < preferred.size(); i += step) {
                    ordered.add(preferred.get(i));
                }
            }
        } else {
            ordered.addAll(preferred);
        }
        ordered.addAll(alternate);

        for (StaticXmlEntry entry : ordered) {
            if (out.size() >= limit) break;
            if (!seenStems.add(pkg + ":" + entry.stem)) continue;
            Bitmap thumb = decodeSampledResource(res, entry.thumbId, cardW, cardH);
            if (thumb == null) continue;
            out.add(new WallpaperOption(
                    "static:" + pkg + ":" + entry.srcId,
                    entry.title,
                    false,
                    null,
                    pkg,
                    entry.thumbId,
                    entry.srcId,
                    false,
                    thumb));
        }
    }

    private static void collectFromLegacyArray(
            Resources res,
            String pkg,
            String arrayName,
            int cardW,
            int cardH,
            int limit,
            Set<String> seenStems,
            List<WallpaperOption> out) {
        int arrId = res.getIdentifier(arrayName, "array", pkg);
        if (arrId == 0) return;
        try {
            String[] extras = res.getStringArray(arrId);
            if (extras == null) return;
            for (String extra : extras) {
                if (out.size() >= limit) break;
                if (extra == null || extra.trim().isEmpty()) continue;
                String name = extra.trim();
                int fullId = res.getIdentifier(name, "drawable", pkg);
                if (fullId == 0) continue;
                int smallId = res.getIdentifier(name + "_small", "drawable", pkg);
                int thumbId = smallId != 0 ? smallId : fullId;
                if (!seenStems.add(pkg + ":" + normalizeWallpaperStem(name))) continue;
                Bitmap thumb = decodeSampledResource(res, thumbId, cardW, cardH);
                if (thumb == null) continue;
                out.add(new WallpaperOption(
                        "static:" + pkg + ":" + fullId,
                        name,
                        false,
                        null,
                        pkg,
                        thumbId,
                        fullId,
                        false,
                        thumb));
            }
        } catch (Throwable ignored) {}
    }

    private static String normalizeWallpaperStem(String id) {
        if (id == null) return "";
        String lower = id.toLowerCase(Locale.US).trim();
        if (lower.endsWith("_dark")) return lower.substring(0, lower.length() - 5);
        if (lower.endsWith("_light")) return lower.substring(0, lower.length() - 6);
        return lower;
    }

    private static int getXmlResAttr(XmlResourceParser parser, String name) {
        int res = parser.getAttributeResourceValue(null, name, 0);
        if (res != 0) return res;
        res = parser.getAttributeResourceValue(ANDROID_NS, name, 0);
        if (res != 0) return res;
        int count = parser.getAttributeCount();
        for (int i = 0; i < count; i++) {
            if (name.equals(parser.getAttributeName(i))) {
                int v = parser.getAttributeResourceValue(i, 0);
                if (v != 0) return v;
            }
        }
        return 0;
    }

    private static String getXmlStringAttr(XmlResourceParser parser, String name) {
        String s = parser.getAttributeValue(null, name);
        if (s != null) return s;
        s = parser.getAttributeValue(ANDROID_NS, name);
        if (s != null) return s;
        int count = parser.getAttributeCount();
        for (int i = 0; i < count; i++) {
            if (name.equals(parser.getAttributeName(i))) {
                return parser.getAttributeValue(i);
            }
        }
        return null;
    }

    private static final class StaticXmlEntry {
        final String idAttr;
        final String stem;
        final String title;
        final int thumbId;
        final int srcId;

        StaticXmlEntry(String idAttr, String stem, String title, int thumbId, int srcId) {
            this.idAttr = idAttr;
            this.stem = stem;
            this.title = title;
            this.thumbId = thumbId;
            this.srcId = srcId;
        }
    }

    static Bitmap decodeSampledResource(Resources res, int resId, int reqW, int reqH) {
        if (res == null || resId == 0) return null;
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeResource(res, resId, opts);
            if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                Drawable d = res.getDrawable(resId, null);
                return drawableToCenterCropBitmap(d, reqW, reqH);
            }
            int sample = 1;
            int targetW = Math.max(1, reqW);
            int targetH = Math.max(1, reqH);
            while ((opts.outWidth / (sample * 2)) >= targetW && (opts.outHeight / (sample * 2)) >= targetH) {
                sample *= 2;
            }
            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = sample;
            decodeOpts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap raw = BitmapFactory.decodeResource(res, resId, decodeOpts);
            if (raw == null) return null;
            Bitmap cropped = centerCropBitmap(raw, targetW, targetH);
            if (cropped != raw) {
                raw.recycle();
            }
            return cropped;
        } catch (Throwable ignored) {
            return null;
        }
    }

    static void applyStaticWallpaperAsync(
            final Context ctx,
            final WallpaperOption opt,
            final int whichFlags,
            final Runnable onSuccess,
            final Runnable onError) {
        if (ctx == null || opt == null) {
            if (onError != null) onError.run();
            return;
        }
        final Context appCtx = ctx.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                Bitmap applyBmp = null;
                try {
                    WallpaperManager wm = WallpaperManager.getInstance(appCtx);
                    if (opt.isBuiltIn) {
                        android.util.DisplayMetrics dm = appCtx.getResources().getDisplayMetrics();
                        int w = Math.min(2160, Math.max(720, dm.widthPixels));
                        int h = Math.min(2400, Math.max(1280, dm.heightPixels));
                        Drawable builtIn = wm.getBuiltInDrawable(w, h, true, 0.5f, 0.5f);
                        applyBmp = drawableToBitmapRaw(builtIn, w, h);
                    } else if (opt.packageName != null && opt.fullResId != 0) {
                        Resources res = appCtx.getPackageManager().getResourcesForApplication(opt.packageName);
                        android.util.DisplayMetrics dm = appCtx.getResources().getDisplayMetrics();
                        int maxW = Math.min(2160, Math.max(1080, dm.widthPixels * 2));
                        int maxH = Math.min(2400, Math.max(1920, dm.heightPixels));
                        applyBmp = decodeMaxSizeResource(res, opt.fullResId, maxW, maxH);
                    }
                    if (applyBmp != null) {
                        int id = -1;
                        if (Build.VERSION.SDK_INT >= 24) {
                            id = wm.setBitmap(applyBmp, null, true, whichFlags);
                        } else {
                            wm.setBitmap(applyBmp);
                        }
                        if ((whichFlags & WallpaperManager.FLAG_SYSTEM) != 0) {
                            int sysId = id > 0 ? id : (Build.VERSION.SDK_INT >= 24 ? wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM) : 0);
                            saveAppliedThumb(appCtx, "static:" + sysId, applyBmp);
                        }
                        ok = true;
                    }
                } catch (Throwable ignored) {
                } finally {
                    if (applyBmp != null && !applyBmp.isRecycled()) {
                        applyBmp.recycle();
                    }
                }

                if (ok) {
                    invalidateCache();
                    LauncherTheme.invalidateWallpaperCache();
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (onSuccess != null) onSuccess.run();
                        }
                    });
                } else {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (onError != null) onError.run();
                        }
                    });
                }
            }
        }).start();
    }

    private static Bitmap decodeMaxSizeResource(Resources res, int resId, int maxW, int maxH) {
        if (res == null || resId == 0) return null;
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeResource(res, resId, opts);
            if (opts.outWidth <= 0 || opts.outHeight <= 0) {
                Drawable d = res.getDrawable(resId, null);
                return drawableToBitmapRaw(d, maxW, maxH);
            }
            int sample = 1;
            while ((opts.outWidth / sample) > maxW || (opts.outHeight / sample) > maxH) {
                sample *= 2;
            }
            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = sample;
            decodeOpts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeResource(res, resId, decodeOpts);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void saveAppliedThumb(Context ctx, String key, Bitmap src) {
        if (ctx == null || key == null || src == null || src.isRecycled()) return;
        java.io.File outFile = new java.io.File(ctx.getFilesDir(), "active_wallpaper_thumb.png");
        Bitmap scaled = centerCropBitmap(src, 220, 240);
        if (scaled == null) return;
        try (java.io.FileOutputStream fos = new java.io.FileOutputStream(outFile)) {
            scaled.compress(Bitmap.CompressFormat.PNG, 90, fos);
            ctx.getSharedPreferences("lw_wallpaper_cache", Context.MODE_PRIVATE)
                    .edit().putString("applied_key", key).apply();
        } catch (Throwable ignored) {
        } finally {
            if (scaled != src && !scaled.isRecycled()) scaled.recycle();
        }
    }

    private static Bitmap loadSavedAppliedThumb(Context ctx, String expectedKey, int reqW, int reqH) {
        if (ctx == null || expectedKey == null) return null;
        try {
            String savedKey = ctx.getSharedPreferences("lw_wallpaper_cache", Context.MODE_PRIVATE)
                    .getString("applied_key", null);
            if (!expectedKey.equals(savedKey)) return null;
            java.io.File file = new java.io.File(ctx.getFilesDir(), "active_wallpaper_thumb.png");
            if (!file.exists()) return null;
            Bitmap decoded = BitmapFactory.decodeFile(file.getAbsolutePath());
            if (decoded == null) return null;
            Bitmap cropped = centerCropBitmap(decoded, reqW, reqH);
            if (cropped != decoded && !decoded.isRecycled()) decoded.recycle();
            return cropped;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Bitmap buildActiveColorsBitmap(Context ctx, WallpaperManager wm, int reqW, int reqH) {
        int c1 = LauncherTheme.accentPrimary(ctx, LauncherTheme.isNightMode(ctx));
        int c2 = blendColor(c1, 0xFF10181C, 0.55f);
        int c3 = blendColor(c1, 0xFFFFFFFF, 0.25f);
        if (Build.VERSION.SDK_INT >= 27 && wm != null) {
            try {
                WallpaperColors wc = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                if (wc != null) {
                    c1 = wc.getPrimaryColor().toArgb();
                    c2 = wc.getSecondaryColor() != null ? wc.getSecondaryColor().toArgb() : blendColor(c1, 0xFF10181C, 0.45f);
                    c3 = wc.getTertiaryColor() != null ? wc.getTertiaryColor().toArgb() : blendColor(c1, 0xFFFFFFFF, 0.28f);
                }
            } catch (Throwable ignored) {}
        }
        int w = Math.max(8, reqW);
        int h = Math.max(8, reqH);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0f, 0f, w, h, new int[]{c2, c1, blendColor(c1, c3, 0.55f)}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, p);

        // Soft organic Material You contour waves in the exact active wallpaper tones
        Paint wave = new Paint(Paint.ANTI_ALIAS_FLAG);
        wave.setStyle(Paint.Style.FILL);
        android.graphics.Path path1 = new android.graphics.Path();
        path1.moveTo(0f, h * 0.48f);
        path1.cubicTo(w * 0.35f, h * 0.30f, w * 0.68f, h * 0.66f, w, h * 0.42f);
        path1.lineTo(w, h);
        path1.lineTo(0f, h);
        path1.close();
        wave.setColor((0x88 << 24) | (c3 & 0x00FFFFFF));
        canvas.drawPath(path1, wave);

        android.graphics.Path path2 = new android.graphics.Path();
        path2.moveTo(0f, h * 0.72f);
        path2.cubicTo(w * 0.32f, h * 0.56f, w * 0.70f, h * 0.86f, w, h * 0.68f);
        path2.lineTo(w, h);
        path2.lineTo(0f, h);
        path2.close();
        wave.setColor((0x66 << 24) | (c2 & 0x00FFFFFF));
        canvas.drawPath(path2, wave);
        return bmp;
    }

    private static int blendColor(int from, int to, float ratio) {
        float inv = 1f - ratio;
        int r = Math.round(Color.red(from) * inv + Color.red(to) * ratio);
        int g = Math.round(Color.green(from) * inv + Color.green(to) * ratio);
        int b = Math.round(Color.blue(from) * inv + Color.blue(to) * ratio);
        return Color.argb(255, r, g, b);
    }

    private static Bitmap drawableToCenterCropBitmap(Drawable d, int reqW, int reqH) {
        if (d == null) return null;
        if (d instanceof BitmapDrawable) {
            Bitmap b = ((BitmapDrawable) d).getBitmap();
            if (b != null && !b.isRecycled()) {
                return centerCropBitmap(b, reqW, reqH);
            }
        }
        int dw = d.getIntrinsicWidth() > 0 ? d.getIntrinsicWidth() : reqW;
        int dh = d.getIntrinsicHeight() > 0 ? d.getIntrinsicHeight() : reqH;
        float scale = Math.max((float) reqW / dw, (float) reqH / dh);
        int renderW = Math.max(1, Math.round(dw * scale));
        int renderH = Math.max(1, Math.round(dh * scale));
        Bitmap bmp = Bitmap.createBitmap(Math.max(1, reqW), Math.max(1, reqH), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        int left = (reqW - renderW) / 2;
        int top = (reqH - renderH) / 2;
        d.setBounds(left, top, left + renderW, top + renderH);
        d.draw(canvas);
        return bmp;
    }

    private static Bitmap drawableToBitmapRaw(Drawable d, int fallbackW, int fallbackH) {
        if (d == null) return null;
        if (d instanceof BitmapDrawable) {
            Bitmap b = ((BitmapDrawable) d).getBitmap();
            if (b != null && !b.isRecycled()) {
                return b.copy(Bitmap.Config.ARGB_8888, false);
            }
        }
        int w = d.getIntrinsicWidth() > 0 ? Math.min(2160, d.getIntrinsicWidth()) : fallbackW;
        int h = d.getIntrinsicHeight() > 0 ? Math.min(2400, d.getIntrinsicHeight()) : fallbackH;
        Bitmap bmp = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        d.setBounds(0, 0, w, h);
        d.draw(canvas);
        return bmp;
    }

    private static Bitmap centerCropBitmap(Bitmap src, int reqW, int reqH) {
        if (src == null || src.isRecycled()) return null;
        int sw = src.getWidth();
        int sh = src.getHeight();
        if (sw <= 0 || sh <= 0) return null;
        float scale = Math.max((float) reqW / sw, (float) reqH / sh);
        int dstW = Math.max(1, reqW);
        int dstH = Math.max(1, reqH);
        Bitmap out = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        float scaledW = sw * scale;
        float scaledH = sh * scale;
        float dx = (dstW - scaledW) / 2f;
        float dy = (dstH - scaledH) / 2f;
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(scale, scale);
        m.postTranslate(dx, dy);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        canvas.drawBitmap(src, m, p);
        return out;
    }
}
