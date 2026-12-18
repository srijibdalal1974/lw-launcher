package com.custom.pixellauncher;

import android.app.WallpaperColors;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsetsController;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * Resolves system Dark/Light mode, Android 12–17 Material You dynamic palette tokens,
 * and chooseable Android 12–17 Visual Surface Styles:
 * - SURFACE_PIXEL_CLEAN  (0): Standard Material You / Pixel Clean surface (Android 12–17 default)
 * - SURFACE_LIQUID_GLASS (1): Pixel Blur — clean Material You matte acrylic blur + subtle tonal frost
 * - SURFACE_AMOLED_MINIMAL (2): True pitch-black OLED / high-contrast crisp minimal surfaces (strictly enforced as 100% solid on Android 11)
 * - SURFACE_LIQUID_GLASS_IOS (3): iOS 26/27 Liquid Glass — real AGSL optical lens refraction, edge mirroring, dynamic light flip
 */
public final class LauncherTheme {

    public static final int SURFACE_PIXEL_CLEAN = 0;
    public static final int SURFACE_LIQUID_GLASS = 1;
    public static final int SURFACE_AMOLED_MINIMAL = 2;
    public static final int SURFACE_LIQUID_GLASS_IOS = 3;

    private static final String PREFS_NAME = "PixelLauncherPrefs";
    public static final String PREF_KEY_SURFACE_STYLE = "pref_surface_style";
    private static volatile int cachedApi30Seed = Color.TRANSPARENT;
    private static volatile long cachedApi30SeedTimeMs = 0L;
    private static final long API30_WALLPAPER_CACHE_TTL_MS = 12_000L;

    private LauncherTheme() {}

    public static void invalidateWallpaperCache() {
        cachedApi30Seed = Color.TRANSPARENT;
        cachedApi30SeedTimeMs = 0L;
        LiquidGlassEngine.invalidateWallpaperBackdrop();
    }

    public static int getApi30WallpaperSeed(Context context) {
        if (context == null || Build.VERSION.SDK_INT >= 31 || Build.VERSION.SDK_INT < 27) {
            return Color.TRANSPARENT;
        }
        long now = System.currentTimeMillis();
        if (cachedApi30Seed != Color.TRANSPARENT && (now - cachedApi30SeedTimeMs) < API30_WALLPAPER_CACHE_TTL_MS) {
            return cachedApi30Seed;
        }
        int seed = extractApi30WallpaperSeed(context.getApplicationContext());
        if (seed != Color.TRANSPARENT) {
            cachedApi30Seed = seed;
            cachedApi30SeedTimeMs = now;
        }
        return seed;
    }

    private static int extractApi30WallpaperSeed(Context context) {
        try {
            WallpaperManager wm = WallpaperManager.getInstance(context);
            if (wm == null) return Color.TRANSPARENT;

            if (Build.VERSION.SDK_INT >= 27) {
                WallpaperColors wc = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                int picked = pickBestSeedFromWallpaperColors(wc);
                if (picked != Color.TRANSPARENT) {
                    return picked;
                }
            }

            // OEM live wallpapers (such as ColorOS Organic live wallpapers) often omit WallpaperColors
            // on Android 11; fall back to sampling the live wallpaper service thumbnail safely.
            WallpaperInfo info = wm.getWallpaperInfo();
            if (info != null) {
                Drawable thumb = info.loadThumbnail(context.getPackageManager());
                int picked = extractDominantAccentFromDrawable(thumb);
                if (picked != Color.TRANSPARENT) {
                    return picked;
                }
            }
        } catch (Throwable ignored) {}
        return Color.TRANSPARENT;
    }

    private static int pickBestSeedFromWallpaperColors(WallpaperColors wc) {
        if (wc == null || Build.VERSION.SDK_INT < 27) return Color.TRANSPARENT;
        Color[] candidates = new Color[]{
                wc.getSecondaryColor(),
                wc.getPrimaryColor(),
                wc.getTertiaryColor()
        };
        int bestArgb = Color.TRANSPARENT;
        float bestScore = -1f;
        float[] hsv = new float[3];
        for (Color c : candidates) {
            if (c == null) continue;
            int argb = c.toArgb();
            Color.colorToHSV(argb, hsv);
            if (hsv[2] < 0.08f) continue;
            float score = (hsv[1] >= 0.14f ? hsv[1] * 2.2f : hsv[1] * 0.4f) + hsv[2] * 0.35f;
            if (score > bestScore) {
                bestScore = score;
                bestArgb = argb;
            }
        }
        return bestArgb;
    }

    private static int extractDominantAccentFromDrawable(Drawable drawable) {
        if (drawable == null) return Color.TRANSPARENT;
        Bitmap bmp = null;
        try {
            int s = 36;
            bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            drawable.setBounds(0, 0, s, s);
            drawable.draw(canvas);
            int[] px = new int[s * s];
            bmp.getPixels(px, 0, s, 0, 0, s, s);

            // Bucket vibrant chromatic pixels into 24 hue bins so dominant wallpaper tone wins cleanly
            int[] binWeight = new int[24];
            long[] sumR = new long[24];
            long[] sumG = new long[24];
            long[] sumB = new long[24];
            float[] hsv = new float[3];
            for (int c : px) {
                if (Color.alpha(c) < 160) continue;
                Color.colorToHSV(c, hsv);
                float sat = hsv[1];
                float val = hsv[2];
                if (sat < 0.18f || val < 0.16f) continue;
                int bin = Math.max(0, Math.min(23, (int) (hsv[0] / 15f)));
                int w = Math.max(1, Math.round(sat * 12f * (0.4f + val)));
                binWeight[bin] += w;
                sumR[bin] += (long) Color.red(c) * w;
                sumG[bin] += (long) Color.green(c) * w;
                sumB[bin] += (long) Color.blue(c) * w;
            }
            int bestBin = -1;
            for (int i = 0; i < 24; i++) {
                if (binWeight[i] > 0 && (bestBin < 0 || binWeight[i] > binWeight[bestBin])) {
                    bestBin = i;
                }
            }
            if (bestBin >= 0) {
                int tw = binWeight[bestBin];
                return Color.rgb((int) (sumR[bestBin] / tw), (int) (sumG[bestBin] / tw), (int) (sumB[bestBin] / tw));
            }
        } catch (Throwable ignored) {
        } finally {
            if (bmp != null) bmp.recycle();
        }
        return Color.TRANSPARENT;
    }

    private static int resolveApi30WallpaperTonalColor(Context context, String resName, int fallbackColor) {
        int seed = getApi30WallpaperSeed(context);
        if (seed == Color.TRANSPARENT) {
            return fallbackColor;
        }
        float[] hsv = new float[3];
        Color.colorToHSV(seed, hsv);
        float hue = hsv[0];
        float baseSat = Math.max(0.28f, Math.min(0.84f, hsv[1]));
        if ("system_accent1_100".equals(resName)) {
            return hslToColor(hue, Math.min(0.76f, baseSat), 0.89f);
        } else if ("system_accent1_200".equals(resName)) {
            return hslToColor(hue, Math.min(0.84f, Math.max(0.38f, baseSat)), 0.79f);
        } else if ("system_accent1_600".equals(resName)) {
            return hslToColor(hue, Math.min(0.82f, Math.max(0.40f, baseSat)), 0.45f);
        } else if ("system_accent1_700".equals(resName)) {
            return hslToColor(hue, Math.min(0.76f, baseSat), 0.30f);
        } else if ("system_accent1_900".equals(resName)) {
            return hslToColor(hue, Math.min(0.82f, baseSat), 0.14f);
        } else if ("system_accent2_800".equals(resName)) {
            return hslToColor(hue, Math.min(0.40f, Math.max(0.16f, baseSat * 0.52f)), 0.21f);
        } else if ("system_neutral2_600".equals(resName)) {
            return hslToColor(hue, Math.min(0.20f, baseSat * 0.25f), 0.42f);
        }
        return fallbackColor;
    }

    private static int hslToColor(float hueDeg, float sat, float lum) {
        float c = (1f - Math.abs(2f * lum - 1f)) * sat;
        float x = c * (1f - Math.abs(((hueDeg / 60f) % 2f) - 1f));
        float m = lum - (c * 0.5f);
        float r1 = 0f, g1 = 0f, b1 = 0f;
        if (hueDeg < 60f) { r1 = c; g1 = x; }
        else if (hueDeg < 120f) { r1 = x; g1 = c; }
        else if (hueDeg < 180f) { g1 = c; b1 = x; }
        else if (hueDeg < 240f) { g1 = x; b1 = c; }
        else if (hueDeg < 300f) { r1 = x; b1 = c; }
        else { r1 = c; b1 = x; }
        int r = Math.max(0, Math.min(255, Math.round((r1 + m) * 255f)));
        int g = Math.max(0, Math.min(255, Math.round((g1 + m) * 255f)));
        int b = Math.max(0, Math.min(255, Math.round((b1 + m) * 255f)));
        return Color.rgb(r, g, b);
    }

    public static boolean isSurfaceStyleSupported() {
        return Build.VERSION.SDK_INT >= 30;
    }

    public static int getActiveSurfaceStyle(Context context) {
        if (context == null) {
            return SURFACE_PIXEL_CLEAN;
        }
        try {
            SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            int mode = sp.getInt(PREF_KEY_SURFACE_STYLE, SURFACE_PIXEL_CLEAN);
            if (mode == SURFACE_LIQUID_GLASS || mode == SURFACE_AMOLED_MINIMAL
                    || mode == SURFACE_LIQUID_GLASS_IOS) {
                return mode;
            }
        } catch (Throwable ignored) {}
        return SURFACE_PIXEL_CLEAN;
    }

    public static void setActiveSurfaceStyle(Context context, int style) {
        if (context == null) return;
        int clamped = (style == SURFACE_LIQUID_GLASS || style == SURFACE_AMOLED_MINIMAL
                || style == SURFACE_LIQUID_GLASS_IOS) ? style : SURFACE_PIXEL_CLEAN;
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(PREF_KEY_SURFACE_STYLE, clamped)
                .apply();
    }

    /**
     * Returns 100% opaque solid pitch-black/white on Android 11 (SDK < 31, where blur is unsupported),
     * while preserving the translucent AMOLED alpha paired with blur on Android 12–17.
     */
    public static int amoledSurfaceColor(boolean isNight, int sdk31PlusNight, int sdk31PlusLight) {
        if (Build.VERSION.SDK_INT < 31) {
            return isNight ? 0xFF000000 : 0xFFFFFFFF;
        }
        return isNight ? sdk31PlusNight : sdk31PlusLight;
    }

    public static String getSurfaceStyleLabel(int style) {
        if (style == SURFACE_LIQUID_GLASS) return "Pixel Blur";
        if (style == SURFACE_LIQUID_GLASS_IOS) return "Liquid Glass iOS";
        if (style == SURFACE_AMOLED_MINIMAL) return "AMOLED Minimal";
        return "Pixel Clean";
    }

    public static int blendArgb(int from, int to, float ratio) {
        float t = Math.max(0f, Math.min(1f, ratio));
        float inv = 1f - t;
        int a = Math.round(Color.alpha(from) * inv + Color.alpha(to) * t);
        int r = Math.round(Color.red(from) * inv + Color.red(to) * t);
        int g = Math.round(Color.green(from) * inv + Color.green(to) * t);
        int b = Math.round(Color.blue(from) * inv + Color.blue(to) * t);
        return Color.argb(a, r, g, b);
    }

    public static void applyAdaptiveInkPolarity(Context context, View root, boolean isLightBackdrop) {
        if (root == null) return;
        final int fg = isLightBackdrop ? 0xFF101824 : 0xFFF7FAFF;
        final int fgSub = isLightBackdrop ? 0xD21E2938 : 0xDDF0F5FC;
        final int shadowCol = isLightBackdrop ? 0x30FFFFFF : 0x6A000000;
        final float shadowR = isLightBackdrop ? 1.2f : 3.2f;
        applyAdaptiveInkRecursive(context, root, fg, fgSub, shadowCol, shadowR, false);
    }

    private static void applyAdaptiveInkRecursive(
            Context context, View v, int fg, int fgSub, int shadowCol, float shadowR, boolean skipImages) {
        if (v == null) return;
        int id = v.getId();
        if (id == R.id.card_wallpaper_current
                || id == R.id.card_wallpaper_theme1
                || id == R.id.card_wallpaper_theme2
                || id == R.id.card_wallpaper_theme3
                || id == R.id.btn_google_g
                || id == R.id.iv_drawer_search_icon
                || id == R.id.popup_ll_page_chips
                || id == R.id.folder_ll_page_chips
                || id == R.id.popup_item_uninstall
                || id == R.id.dock_item_uninstall
                || id == R.id.ll_drawer_predictions
                || id == R.id.dock_icons
                || id == R.id.lv_apps) {
            return;
        }
        if ("preserve_tint".equals(v.getTag())
                || v instanceof android.widget.CompoundButton
                || v instanceof android.widget.ProgressBar
                || v instanceof android.widget.AdapterView) {
            return;
        }
        boolean childSkipImages = skipImages
                || id == R.id.ll_popup_shortcuts
                || id == R.id.ll_popup_notification
                || id == R.id.dock_popup_shortcuts
                || id == R.id.dock_popup_notification;
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            boolean isSecondary = (id == R.id.tv_search_hint
                    || "text_secondary".equals(v.getTag()));
            tv.setTextColor(isSecondary ? fgSub : fg);
            if (v instanceof EditText) {
                ((EditText) v).setHintTextColor(fgSub);
            }
            if (shadowR > 0f) {
                tv.setShadowLayer(shadowR, 0f, 1f, shadowCol);
            } else {
                tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
            }
            return;
        }
        if (v instanceof ImageView) {
            if (childSkipImages) return;
            ImageView iv = (ImageView) v;
            Drawable d = iv.getDrawable();
            if (d != null) {
                boolean skipIcon = (id == R.id.btn_google_g
                        || id == R.id.iv_drawer_search_icon
                        || id == R.id.iv_app_icon
                        || d instanceof android.graphics.drawable.BitmapDrawable
                        || (Build.VERSION.SDK_INT >= 26 && d instanceof android.graphics.drawable.AdaptiveIconDrawable));
                if (!skipIcon) {
                    iv.setColorFilter(fg);
                }
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyAdaptiveInkRecursive(context, vg.getChildAt(i), fg, fgSub, shadowCol, shadowR, childSkipImages);
            }
        }
    }

    public static void applyAdaptiveLabelContrast(
            Context context, TextView tv, boolean showShadow, boolean isNight) {
        if (tv == null || context == null) return;
        if (!showShadow) {
            tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
            return;
        }
        float density = context.getResources().getDisplayMetrics().density;
        int style = getActiveSurfaceStyle(context);
        int txtCol = tv.getCurrentTextColor();
        boolean darkInk = Color.luminance(txtCol) < 0.45f;
        if (style == SURFACE_PIXEL_CLEAN || style == SURFACE_AMOLED_MINIMAL) {
            // Refined soft feather drop shadow so Pixel Clean stays crisp without heavy black halos
            tv.setShadowLayer(
                    2.0f * density,
                    0f,
                    0.75f * density,
                    darkInk ? 0x26FFFFFF : 0x66000000);
        } else {
            // Richer readability scrim-shadow for transparent / blurred Glass & Blur modes over busy wallpapers
            tv.setShadowLayer(
                    3.2f * density,
                    0f,
                    1.0f * density,
                    darkInk ? 0x3CFFFFFF : 0x94000000);
        }
    }

    public static boolean isLiquidGlass(Context context) {
        return isLiquidGlass(getActiveSurfaceStyle(context));
    }

    public static boolean isLiquidGlass(int style) {
        return style == SURFACE_LIQUID_GLASS || style == SURFACE_LIQUID_GLASS_IOS;
    }

    public static boolean isLiquidGlassIos(Context context) {
        return getActiveSurfaceStyle(context) == SURFACE_LIQUID_GLASS_IOS;
    }

    public static float getDrawerBlurRadiusDp(Context context) {
        if (Build.VERSION.SDK_INT < 31) {
            return 0f;
        }
        int style = getActiveSurfaceStyle(context);
        float mult = Math.max(0.5f, Math.min(1.6f, LawnchairPrefsHelper.getGlassBlurStrengthPct(context) / 100f));
        if (style == SURFACE_LIQUID_GLASS) return 36f * mult;
        if (style == SURFACE_LIQUID_GLASS_IOS) return 54f * mult;
        if (style == SURFACE_AMOLED_MINIMAL) return 10f;
        return 30f;
    }

    /**
     * Resolves clean Material You Pixel Blur surface tones (never darkened charcoal mud).
     * Dark surfaces follow Material 3 tonal elevation: sheets stay airy slate (~34% lightness)
     * and elevated pills/cards step slightly brighter so blurred wallpaper glow looks premium.
     */
    public static int resolvePixelBlurBaseTone(Context context, boolean isNight, boolean elevated) {
        if (isNight) {
            int neutral = context != null
                    ? resolveSystemColor(context, elevated ? "system_neutral2_700" : "system_neutral2_800",
                            elevated ? 0xFF3E4553 : 0xFF2D333E)
                    : (elevated ? 0xFF3E4553 : 0xFF2D333E);
            int accent = context != null
                    ? resolveSystemColor(context, "system_accent1_700", 0xFF31445E)
                    : 0xFF31445E;
            int mixed = blendArgb(neutral, accent, elevated ? 0.22f : 0.26f);
            // Guarantee Material 3 slate luminosity floor so Pixel Blur never turns blackened over dark walls
            int floor = elevated ? 0xFF424A59 : 0xFF323947;
            return blendArgb(mixed, floor, elevated ? 0.42f : 0.34f);
        } else {
            int neutral = context != null
                    ? resolveSystemColor(context, elevated ? "system_neutral1_0" : "system_neutral1_50",
                            elevated ? 0xFFFFFFFF : 0xFFF2F6FC)
                    : (elevated ? 0xFFFFFFFF : 0xFFF2F6FC);
            int accent = context != null
                    ? resolveSystemColor(context, "system_accent1_100", 0xFFE3ECFA)
                    : 0xFFE3ECFA;
            return blendArgb(neutral, accent, elevated ? 0.14f : 0.24f);
        }
    }

    public static int drawerBackdropScrimColor(Context context, boolean isNight) {
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            int wallTint = resolvePixelBlurBaseTone(context, isNight, false);
            return withAlpha(wallTint, isNight ? 0x18 : 0x22);
        }
        if (style == SURFACE_LIQUID_GLASS_IOS) {
            return isNight ? 0x1C08101C : 0x1CEAF4FF;
        }
        return isNight ? 0xDC14151B : 0x90E8ECF4;
    }

    public static boolean isNightMode(Context context) {
        if (context == null) return true;
        return isNightMode(context.getResources().getConfiguration());
    }

    public static boolean isNightMode(Configuration config) {
        if (config == null) return true;
        return (config.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private static final java.util.Map<String, Typeface> SYSTEM_FONT_CACHE = new java.util.HashMap<>();
    private static volatile String cachedSystemFontSig = "";

    public static void invalidateSystemFontCache() {
        synchronized (SYSTEM_FONT_CACHE) {
            SYSTEM_FONT_CACHE.clear();
            cachedSystemFontSig = "";
        }
    }

    public static String getSystemFontSignature(Context context) {
        String hFam = resolveSystemString(context, "config_headlineFontFamily", "");
        String hMed = resolveSystemString(context, "config_headlineFontFamilyMedium", "");
        String bFam = resolveSystemString(context, "config_bodyFontFamily", "");
        String bMed = resolveSystemString(context, "config_bodyFontFamilyMedium", "");
        int weightAdj = getFontWeightAdjustment(context);
        return hFam + "|" + hMed + "|" + bFam + "|" + bMed + "|" + weightAdj;
    }

    private static String resolveSystemString(Context context, String resName, String fallback) {
        try {
            android.content.res.Resources sys = android.content.res.Resources.getSystem();
            int id = sys.getIdentifier(resName, "string", "android");
            if (id != 0) {
                String val = sys.getString(id);
                if (val != null && !val.trim().isEmpty()) {
                    return val.trim();
                }
            }
            if (context != null) {
                int appId = context.getResources().getIdentifier(resName, "string", "android");
                if (appId != 0) {
                    String val = context.getResources().getString(appId);
                    if (val != null && !val.trim().isEmpty()) {
                        return val.trim();
                    }
                }
            }
        } catch (Throwable ignored) {}
        return fallback;
    }

    private static int getFontWeightAdjustment(Context context) {
        if (Build.VERSION.SDK_INT < 31 || context == null) return 0;
        try {
            Configuration cfg = context.getResources().getConfiguration();
            java.lang.reflect.Field f = Configuration.class.getField("fontWeightAdjustment");
            int val = f.getInt(cfg);
            if (val == Integer.MAX_VALUE) return 0;
            return Math.max(-300, Math.min(400, val));
        } catch (Throwable ignored) {}
        return 0;
    }

    public static Typeface resolveSystemTypeface(
            Context context, boolean mediumOrHeadline, boolean bold, boolean italic) {
        String sig = getSystemFontSignature(context);
        String cacheKey = sig + "#" + (mediumOrHeadline ? 1 : 0) + "#" + (bold ? 1 : 0) + "#" + (italic ? 1 : 0);
        synchronized (SYSTEM_FONT_CACHE) {
            if (!sig.equals(cachedSystemFontSig)) {
                SYSTEM_FONT_CACHE.clear();
                cachedSystemFontSig = sig;
            }
            Typeface cached = SYSTEM_FONT_CACHE.get(cacheKey);
            if (cached != null) return cached;
        }
        String famName;
        if (mediumOrHeadline) {
            famName = resolveSystemString(context, "config_headlineFontFamilyMedium",
                    resolveSystemString(context, "config_bodyFontFamilyMedium",
                            resolveSystemString(context, "config_headlineFontFamily", "")));
        } else {
            famName = resolveSystemString(context, "config_bodyFontFamily",
                    resolveSystemString(context, "config_headlineFontFamily", ""));
        }
        Typeface base = Typeface.DEFAULT;
        if (famName != null && !famName.isEmpty()) {
            try {
                Typeface tf = Typeface.create(famName, Typeface.NORMAL);
                if (tf != null) base = tf;
            } catch (Throwable ignored) {}
        } else if (mediumOrHeadline && Build.VERSION.SDK_INT < 28) {
            try {
                base = Typeface.create("sans-serif-medium", Typeface.NORMAL);
            } catch (Throwable ignored) {}
        }
        Typeface out;
        if (Build.VERSION.SDK_INT >= 28) {
            int baseWeight = bold ? 700 : (mediumOrHeadline ? 500 : 400);
            int adjWeight = Math.max(100, Math.min(950, baseWeight + getFontWeightAdjustment(context)));
            out = Typeface.create(base, adjWeight, italic);
        } else {
            int style = (bold ? Typeface.BOLD : Typeface.NORMAL) | (italic ? Typeface.ITALIC : 0);
            out = Typeface.create(base, style);
        }
        synchronized (SYSTEM_FONT_CACHE) {
            SYSTEM_FONT_CACHE.put(cacheKey, out);
        }
        return out;
    }

    public static void applySystemFontToViewTree(Context context, View root) {
        if (context == null || root == null) return;
        if (root instanceof android.widget.TextView) {
            android.widget.TextView tv = (android.widget.TextView) root;
            Typeface cur = tv.getTypeface();
            boolean isBold = cur != null && cur.isBold();
            boolean isItalic = cur != null && cur.isItalic();
            boolean isMed = false;
            if (Build.VERSION.SDK_INT >= 28 && cur != null) {
                try {
                    isMed = cur.getWeight() >= 500 && !isBold;
                } catch (Throwable ignored) {}
            }
            if ("font_medium".equals(tv.getTag())) {
                isMed = true;
            }
            tv.setTypeface(resolveSystemTypeface(context, isMed, isBold, isItalic));
            return;
        }
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup vg = (android.view.ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applySystemFontToViewTree(context, vg.getChildAt(i));
            }
        }
    }

    public static void syncAppLockBadge(Context context, View flIconContainer, String pkg, String act) {
        if (context == null || !(flIconContainer instanceof android.widget.FrameLayout)) return;
        android.widget.FrameLayout container = (android.widget.FrameLayout) flIconContainer;
        View existing = container.findViewWithTag("lw_app_lock_badge");
        boolean show = LawnchairPrefsHelper.isAppLockShowBadge(context)
                && IconPackHelper.isAppLocked(context, pkg, act);
        if (!show) {
            if (existing != null) existing.setVisibility(View.GONE);
            return;
        }
        float density = context.getResources().getDisplayMetrics().density;
        boolean isNight = isNightMode(context);
        ImageView badge;
        if (existing instanceof ImageView) {
            badge = (ImageView) existing;
        } else {
            badge = new ImageView(context);
            badge.setTag("lw_app_lock_badge");
            int bPx = Math.round(16f * density);
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                    bPx, bPx, android.view.Gravity.BOTTOM | android.view.Gravity.END);
            badge.setLayoutParams(lp);
            int pad = Math.round(3f * density);
            badge.setPadding(pad, pad, pad, pad);
            badge.setImageResource(R.drawable.ic_lock);
            container.addView(badge);
        }
        int bg = isNight ? 0xEB1C222B : 0xF2FFFFFF;
        int stroke = isNight ? 0x66FFFFFF : 0x33000000;
        badge.setBackground(makeRoundedRectDrawable(bg, stroke, 8f * density, 1f * density));
        badge.setColorFilter(accentPrimary(context, isNight));
        badge.setVisibility(View.VISIBLE);
    }

    public static int resolveSystemColor(Context context, String resName, int fallbackColor) {
        if (context != null) {
            if (Build.VERSION.SDK_INT >= 31) {
                try {
                    int id = context.getResources().getIdentifier(resName, "color", "android");
                    if (id != 0) {
                        return context.getColor(id);
                    }
                } catch (Throwable ignored) {}
            } else {
                return resolveApi30WallpaperTonalColor(context, resName, fallbackColor);
            }
        }
        return fallbackColor;
    }

    public static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    public static int drawerSheetColor(Context context, boolean isNight) {
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            return withAlpha(resolvePixelBlurBaseTone(context, isNight, false), isNight ? 0x6E : 0x86);
        }
        if (style == SURFACE_LIQUID_GLASS_IOS) {
            return isNight ? 0x240B1320 : 0x30F4FAFF;
        }
        if (style == SURFACE_AMOLED_MINIMAL) {
            return amoledSurfaceColor(isNight, 0xF7000000, 0xF9FFFFFF);
        }
        if (isNight) {
            int base = resolveSystemColor(context, "system_neutral1_900", 0xFF1D1F27);
            return withAlpha(base, 0xFA);
        } else {
            int base = resolveSystemColor(context, "system_neutral1_50", 0xFFF3F5FA);
            return withAlpha(base, 0xFA);
        }
    }

    public static GradientDrawable makeDrawerHeaderScrimDrawable(Context context, boolean isNight, boolean reversedForBottom) {
        int style = getActiveSurfaceStyle(context);
        int solid = drawerSheetColor(context, isNight);
        int mid = withAlpha(solid, Math.round(Color.alpha(solid) * 0.88f));
        int clear = withAlpha(solid, 0x00);
        GradientDrawable.Orientation orient = reversedForBottom
                ? GradientDrawable.Orientation.BOTTOM_TOP
                : GradientDrawable.Orientation.TOP_BOTTOM;
        int[] colors;
        if (style == SURFACE_LIQUID_GLASS) {
            int tone = resolvePixelBlurBaseTone(context, isNight, false);
            colors = new int[]{withAlpha(tone, isNight ? 0x9E : 0xB2), withAlpha(tone, isNight ? 0x4C : 0x58), clear};
        } else if (style == SURFACE_LIQUID_GLASS_IOS) {
            // Subtle edge fade above so scrolling apps slide smoothly under the Liquid Glass pill
            colors = new int[]{withAlpha(solid, isNight ? 0x26 : 0x2E), withAlpha(solid, isNight ? 0x0B : 0x10), clear};
        } else {
            colors = new int[]{solid, mid, clear};
        }
        GradientDrawable gd = new GradientDrawable(orient, colors);
        gd.setShape(GradientDrawable.RECTANGLE);
        return gd;
    }

    public static int drawerSheetStrokeColor(Context context, boolean isNight) {
        return Color.TRANSPARENT;
    }

    public static int drawerSheetStrokeColor(boolean isNight) {
        return Color.TRANSPARENT;
    }

    public static int drawerSearchSurfaceColor(Context context, boolean isNight) {
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            return withAlpha(resolvePixelBlurBaseTone(context, isNight, true), isNight ? 0xB8 : 0xD2);
        }
        if (style == SURFACE_LIQUID_GLASS_IOS) {
            return isNight ? 0x220E1826 : 0x28FFFFFF;
        }
        if (style == SURFACE_AMOLED_MINIMAL) {
            return isNight ? 0xFF0A0A0D : 0xFFFFFFFF;
        }
        if (isNight) {
            return resolveSystemColor(context, "system_neutral1_800", 0xFF2D303A);
        } else {
            return resolveSystemColor(context, "system_neutral1_0", 0xFFFFFFFF);
        }
    }

    public static int drawerSearchStrokeColor(Context context, boolean isNight) {
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            return isNight ? 0x1EFFFFFF : 0x56FFFFFF;
        }
        if (style == SURFACE_LIQUID_GLASS_IOS) {
            return isNight ? 0x96FFFFFF : 0xCEFFFFFF;
        }
        if (style == SURFACE_AMOLED_MINIMAL) {
            return isNight ? 0x2EFFFFFF : 0x20000000;
        }
        return Color.TRANSPARENT;
    }

    public static int drawerSearchStrokeColor(boolean isNight) {
        return Color.TRANSPARENT;
    }

    public static int drawerHandleColor(boolean isNight) {
        return isNight ? 0xCCE4E2E2 : 0x4D000000;
    }

    public static int textPrimary(boolean isNight) {
        return isNight ? 0xFFF1F3F4 : 0xFF1B1C1E;
    }

    public static int textSecondary(boolean isNight) {
        return isNight ? 0xFF9EA6B2 : 0xFF5F6368;
    }

    public static int iconSecondary(boolean isNight) {
        return isNight ? 0xFFE3E5EA : 0xFF444746;
    }

    public static int cardSurfaceColor(Context context, boolean isNight) {
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            return withAlpha(resolvePixelBlurBaseTone(context, isNight, true), isNight ? 0x96 : 0xB8);
        }
        if (style == SURFACE_LIQUID_GLASS_IOS) {
            return isNight ? 0x2E0B1422 : 0x3EF4FAFF;
        }
        if (style == SURFACE_AMOLED_MINIMAL) {
            return isNight ? 0xFF060608 : 0xFFFFFFFF;
        }
        return isNight ? 0xFF1E2126 : 0xFFFFFFFF;
    }

    public static int cardStrokeColor(Context context, boolean isNight) {
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            return isNight ? 0x1EFFFFFF : 0x52FFFFFF;
        }
        if (style == SURFACE_LIQUID_GLASS_IOS) {
            return isNight ? 0x98FFFFFF : 0xD2FFFFFF;
        }
        if (style == SURFACE_AMOLED_MINIMAL) {
            return isNight ? 0x2EFFFFFF : 0x1F000000;
        }
        return isNight ? 0x18FFFFFF : 0x14000000;
    }

    public static int sheetOpaqueColor(Context context, boolean isNight) {
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            return withAlpha(resolvePixelBlurBaseTone(context, isNight, false), isNight ? 0x78 : 0x94);
        }
        if (style == SURFACE_LIQUID_GLASS_IOS) {
            return isNight ? 0x280B1320 : 0x38F4FAFF;
        }
        if (style == SURFACE_AMOLED_MINIMAL) {
            return amoledSurfaceColor(isNight, 0xFA000000, 0xFCFFFFFF);
        }
        return isNight ? 0xF416181B : withAlpha(resolveSystemColor(context, "system_neutral1_50", 0xFFF4F7FC), 0xFA);
    }

    public static int accentPrimary(Context context, boolean isNight) {
        if (isNight) {
            return resolveSystemColor(context, "system_accent1_200", 0xFFA8C7FA);
        } else {
            return resolveSystemColor(context, "system_accent1_600", 0xFF1A73E8);
        }
    }

    public static int accentContainer(Context context, boolean isNight) {
        if (isNight) {
            return resolveSystemColor(context, "system_accent1_700", 0xFF0842A0);
        } else {
            return resolveSystemColor(context, "system_accent1_100", 0xFFD3E3FD);
        }
    }

    public static int onAccentContainer(Context context, boolean isNight) {
        if (isNight) {
            return resolveSystemColor(context, "system_accent1_100", 0xFFD3E3FD);
        } else {
            return resolveSystemColor(context, "system_accent1_900", 0xFF041E49);
        }
    }

    public static int themedIconBackground(Context context, boolean isNight) {
        if (isNight) {
            return resolveSystemColor(context, "system_accent2_800", 0xFF283142);
        } else {
            return resolveSystemColor(context, "system_accent1_100", 0xFFD3E3FD);
        }
    }

    public static int themedIconForeground(Context context, boolean isNight) {
        if (isNight) {
            return resolveSystemColor(context, "system_accent1_200", 0xFFA8C7FA);
        } else {
            return resolveSystemColor(context, "system_accent1_700", 0xFF174EA6);
        }
    }

    public static int notificationDotColor(Context context, boolean isNight) {
        return isNight
                ? resolveSystemColor(context, "system_accent1_200", 0xFFA8C7FA)
                : resolveSystemColor(context, "system_accent1_600", 0xFF1A73E8);
    }

    public static int scrollbarRestingColor(Context context, boolean isNight) {
        if (isNight) {
            return 0x8CDBE4E9;
        } else {
            int neutral = resolveSystemColor(context, "system_neutral2_600", 0xFF5F6368);
            return withAlpha(neutral, 0x70);
        }
    }

    public static int scrollbarActiveColor(Context context, boolean isNight) {
        return isNight ? 0xFFDBE4E9 : withAlpha(accentPrimary(context, isNight), 0xF2);
    }

    public static GradientDrawable makeTopRoundedSheetDrawable(int fillColor, int strokeColor, float topRadiusPx, float strokeWidthPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fillColor);
        d.setCornerRadii(new float[]{
                topRadiusPx, topRadiusPx,
                topRadiusPx, topRadiusPx,
                0f, 0f,
                0f, 0f
        });
        if (strokeWidthPx > 0f && strokeColor != Color.TRANSPARENT) {
            d.setStroke(Math.max(1, Math.round(strokeWidthPx)), strokeColor);
        }
        return d;
    }

    public static GradientDrawable makeRoundedRectDrawable(int fillColor, int strokeColor, float radiusPx, float strokeWidthPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fillColor);
        d.setCornerRadius(radiusPx);
        if (strokeWidthPx > 0f && strokeColor != Color.TRANSPARENT) {
            d.setStroke(Math.max(1, Math.round(strokeWidthPx)), strokeColor);
        }
        return d;
    }

    /**
     * Multi-layer optical glass surface drawable for Liquid Glass & Liquid Glass iOS:
     * renders translucent tinted body, seamless vertical top specular sheen + bottom internal
     * bounce, soft inner caustic bevel glow, and aspect-independent diagonal LinearGradient rim.
     */
    public static final class OpticalGlassDrawable extends Drawable {
        private final float[] radii;
        private final int topFill;
        private final int botFill;
        private final int glossTop;
        private final int innerGlow;
        private final float strokeWidthPx;
        private final int rimPeak;
        private final int rimCatchlight;
        private final int rimShadow;
        private final int rimCaustic;
        private final boolean strongIosGloss;
        private final boolean isSheet;

        private final Path fillPath = new Path();
        private final Path strokePath = new Path();
        private final Path innerGlowPath = new Path();
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glossPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final Paint innerGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final RectF rect = new RectF();
        private final RectF strokeRect = new RectF();
        private final RectF glowRect = new RectF();
        private final float[] innerRadii = new float[8];
        private int masterAlpha = 255;

        public OpticalGlassDrawable(
                float topRadiusPx,
                float bottomRadiusPx,
                int topFill,
                int botFill,
                int glossTop,
                int innerGlow,
                float strokeWidthPx,
                int rimPeak,
                int rimCatchlight,
                int rimShadow,
                int rimCaustic,
                boolean strongIosGloss) {
            this.radii = new float[]{
                    topRadiusPx, topRadiusPx,
                    topRadiusPx, topRadiusPx,
                    bottomRadiusPx, bottomRadiusPx,
                    bottomRadiusPx, bottomRadiusPx
            };
            this.topFill = topFill;
            this.botFill = botFill;
            this.glossTop = glossTop;
            this.innerGlow = innerGlow;
            this.strokeWidthPx = strokeWidthPx;
            this.rimPeak = rimPeak;
            this.rimCatchlight = rimCatchlight;
            this.rimShadow = rimShadow;
            this.rimCaustic = rimCaustic;
            this.strongIosGloss = strongIosGloss;
            this.isSheet = bottomRadiusPx <= 0.5f;
            innerGlowPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStyle(Paint.Style.STROKE);
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            rebuildShaders(bounds);
        }

        private void rebuildShaders(Rect bounds) {
            if (bounds == null || bounds.width() <= 0 || bounds.height() <= 0) return;
            float h = Math.max(1f, bounds.height());

            rect.set(bounds);
            fillPath.reset();
            fillPath.addRoundRect(rect, radii, Path.Direction.CW);

            fillPaint.setShader(new LinearGradient(
                    rect.left, rect.top, rect.left, rect.bottom,
                    topFill, botFill, Shader.TileMode.CLAMP));

            // Seamless vertical optical sheen across the full card (no inner cutoff seam)
            if (glossTop != Color.TRANSPARENT) {
                int halfGloss = withAlpha(glossTop, Math.round(Color.alpha(glossTop) * 0.45f));
                if (isSheet) {
                    float s1 = Math.max(0.01f, Math.min(0.06f, 36f / h));
                    float s2 = Math.max(s1 + 0.02f, Math.min(0.18f, 110f / h));
                    glossPaint.setShader(new LinearGradient(
                            rect.left, rect.top, rect.left, rect.bottom,
                            new int[]{glossTop, halfGloss, 0x00FFFFFF, 0x00FFFFFF},
                            new float[]{0.0f, s1, s2, 1.0f},
                            Shader.TileMode.CLAMP));
                } else {
                    float topEnd = Math.min(strongIosGloss ? 0.52f : 0.44f, (strongIosGloss ? 110f : 86f) / h);
                    float s1 = Math.max(0.05f, topEnd * 0.42f);
                    float s2 = Math.max(s1 + 0.08f, topEnd);
                    float s3 = Math.max(s2 + 0.06f, 1.0f - Math.min(0.24f, 44f / h));
                    int botBounce = strongIosGloss
                            ? withAlpha(glossTop, Math.round(Color.alpha(glossTop) * 0.42f))
                            : 0x00FFFFFF;
                    glossPaint.setShader(new LinearGradient(
                            rect.left, rect.top, rect.left, rect.bottom,
                            new int[]{glossTop, halfGloss, 0x00FFFFFF, 0x00FFFFFF, botBounce},
                            new float[]{0.0f, s1, s2, s3, 1.0f},
                            Shader.TileMode.CLAMP));
                }
            } else {
                glossPaint.setShader(null);
            }

            Shader topArchMask = null;
            if (isSheet) {
                float fadeH = Math.max(radii[0] * 1.9f, 56f);
                topArchMask = new LinearGradient(
                        rect.left, rect.top, rect.left, rect.top + fadeH,
                        new int[]{0xFFFFFFFF, 0xD8FFFFFF, 0x00FFFFFF},
                        new float[]{0.0f, 0.45f, 1.0f},
                        Shader.TileMode.CLAMP);
            }

            // Inner lens caustic bevel glow (aspect-independent diagonal gradient -> no center pinch)
            if (innerGlow != Color.TRANSPARENT) {
                float gw = Math.max(2f, strokeWidthPx * 1.85f);
                float gInset = strokeWidthPx * 0.9f + gw * 0.45f;
                glowRect.set(rect.left + gInset, rect.top + gInset,
                        rect.right - gInset, rect.bottom - gInset);
                for (int i = 0; i < 8; i++) {
                    innerRadii[i] = Math.max(0f, radii[i] - gInset);
                }
                innerGlowPath.reset();
                innerGlowPath.addRoundRect(glowRect, innerRadii, Path.Direction.CW);
                innerGlowPaint.setStrokeWidth(gw);
                Shader ig = new LinearGradient(
                        rect.left, rect.top, rect.right, rect.bottom,
                        new int[]{rimCaustic, innerGlow, 0x08FFFFFF, innerGlow, rimCaustic},
                        new float[]{0.0f, 0.22f, 0.50f, 0.78f, 1.0f},
                        Shader.TileMode.CLAMP);
                innerGlowPaint.setShader(topArchMask != null
                        ? new ComposeShader(ig, topArchMask, PorterDuff.Mode.DST_IN)
                        : ig);
            }

            if (strokeWidthPx > 0f) {
                float halfS = strokeWidthPx * 0.5f;
                strokeRect.set(rect.left + halfS, rect.top + halfS,
                        rect.right - halfS, rect.bottom - halfS);
                for (int i = 0; i < 8; i++) {
                    innerRadii[i] = Math.max(0f, radii[i] - halfS);
                }
                strokePath.reset();
                strokePath.addRoundRect(strokeRect, innerRadii, Path.Direction.CW);
                rimPaint.setStrokeWidth(strokeWidthPx);

                // Smooth 45-degree specular rim: bright top-left & bottom-right catchlights, quiet center
                Shader sg = new LinearGradient(
                        rect.left, rect.top, rect.right, rect.bottom,
                        new int[]{rimPeak, rimCatchlight, rimShadow, rimCaustic, rimPeak},
                        new float[]{0.0f, 0.24f, 0.50f, 0.76f, 1.0f},
                        Shader.TileMode.CLAMP);
                rimPaint.setShader(topArchMask != null
                        ? new ComposeShader(sg, topArchMask, PorterDuff.Mode.DST_IN)
                        : sg);
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            if (fillPath.isEmpty()) {
                rebuildShaders(b);
            }
            fillPaint.setAlpha(masterAlpha);
            canvas.drawPath(fillPath, fillPaint);

            if (glossTop != Color.TRANSPARENT && glossPaint.getShader() != null) {
                glossPaint.setAlpha(masterAlpha);
                canvas.drawPath(fillPath, glossPaint);
            }

            if (innerGlow != Color.TRANSPARENT && !innerGlowPath.isEmpty()) {
                canvas.save();
                canvas.clipPath(fillPath);
                innerGlowPaint.setAlpha(masterAlpha);
                canvas.drawPath(innerGlowPath, innerGlowPaint);
                canvas.restore();
            }

            if (strokeWidthPx > 0f && !strokePath.isEmpty()) {
                rimPaint.setAlpha(masterAlpha);
                canvas.drawPath(strokePath, rimPaint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            this.masterAlpha = Math.max(0, Math.min(255, alpha));
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fillPaint.setColorFilter(colorFilter);
            rimPaint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /**
     * Clean Material You "Pixel Blur" matte acrylic surface (airy tonal wallpaper-derived frost + subtle dynamic rim,
     * never blackened heavy ink).
     */
    public static Drawable makeLiquidGlassDrawable(
            boolean isNight, float topRadiusPx, float bottomRadiusPx, float strokeWidthPx, boolean isSheet) {
        return makeLiquidGlassDrawable(null, isNight, topRadiusPx, bottomRadiusPx, strokeWidthPx, isSheet);
    }

    public static Drawable makeLiquidGlassDrawable(
            Context context, boolean isNight, float topRadiusPx, float bottomRadiusPx, float strokeWidthPx, boolean isSheet) {
        int topBase = resolvePixelBlurBaseTone(context, isNight, !isSheet);
        int botBase = isNight
                ? blendArgb(topBase, resolvePixelBlurBaseTone(context, isNight, false), isSheet ? 0.50f : 0.35f)
                : blendArgb(topBase, 0xFFE6EEF9, 0.28f);
        int toneTop = withAlpha(topBase, isNight ? (isSheet ? 0x6C : 0x9C) : (isSheet ? 0x84 : 0xBC));
        int toneBot = withAlpha(botBase, isNight ? (isSheet ? 0x5E : 0x8C) : (isSheet ? 0x76 : 0xAE));
        int stroke = isSheet ? Color.TRANSPARENT : (isNight ? 0x1EFFFFFF : 0x54FFFFFF);
        float sw = isSheet ? 0f : Math.max(0.75f, Math.min(1.1f, strokeWidthPx * 0.70f));
        return new LiquidGlassEngine.PixelBlurSurfaceDrawable(
                context, topRadiusPx, bottomRadiusPx, toneTop, toneBot, stroke, sw);
    }

    /**
     * True iOS 26/27 "Liquid Glass" Optical Lens backed by hardware AGSL refraction + edge color mirroring
     * + adaptive bright/dark luminance flip when bound to a host View.
     */
    public static Drawable makeLiquidGlassIosLensDrawable(
            Context context, View hostView, boolean isNight, int role, float topRadiusPx, float bottomRadiusPx) {
        return makeLiquidGlassIosLensDrawable(context, hostView, isNight, role, topRadiusPx, bottomRadiusPx, null);
    }

    public static Drawable makeLiquidGlassIosLensDrawable(
            final Context context,
            final View hostView,
            boolean isNight,
            int role,
            float topRadiusPx,
            float bottomRadiusPx,
            final LiquidGlassEngine.InkPolarityListener inkListener) {
        if (context == null) {
            return makeLiquidGlassIosDrawable(isNight, topRadiusPx, bottomRadiusPx, 1f, bottomRadiusPx <= 0.5f);
        }
        LiquidGlassEngine.OpticalGlassLensDrawable lens = new LiquidGlassEngine.OpticalGlassLensDrawable(
                hostView, context, role, topRadiusPx, bottomRadiusPx, isNight);
        if (role == LiquidGlassEngine.ROLE_SETTINGS_ROW) {
            lens.setForcedFlipDark01(isNight ? 0.0f : 1.0f);
        } else if (inkListener != null) {
            lens.setInkPolarityListener(inkListener);
        } else if (hostView != null
                && role != LiquidGlassEngine.ROLE_SETTINGS_ROW
                && role != LiquidGlassEngine.ROLE_DRAWER_SHEET) {
            lens.setInkPolarityListener(new LiquidGlassEngine.InkPolarityListener() {
                @Override
                public void onPolarityChanged(boolean isLightBackdrop, float luminance01) {
                    applyAdaptiveInkPolarity(context, hostView, isLightBackdrop);
                }
            });
        }
        return lens;
    }

    /**
     * Fallback static iOS Liquid Glass optical bevel drawable (ultra-thin 0.9dp Fresnel catchlight,
     * whisper crystalline glaze, zero 2006 grey bands or concentric inner glow rings).
     */
    public static Drawable makeLiquidGlassIosDrawable(
            boolean isNight, float topRadiusPx, float bottomRadiusPx, float strokeWidthPx, boolean isSheet) {
        int topTint = isNight
                ? (isSheet ? 0x240A121E : 0x24101A28)
                : (isSheet ? 0x36FFFFFF : 0x32FFFFFF);
        int botTint = isNight
                ? (isSheet ? 0x1A080E18 : 0x1C0C1420)
                : (isSheet ? 0x28EAF3FF : 0x24EDF5FF);
        int glossTop = isNight ? 0x10FFFFFF : 0x1CFFFFFF;
        int innerGlow = Color.TRANSPARENT;
        int rimPeak = isNight ? 0x96FFFFFF : 0xC8FFFFFF;
        int rimCatchlight = isNight ? 0x44DCF2FF : 0x68FFFFFF;
        int rimShadow = isNight ? 0x10A4CEF2 : 0x18BFDDF8;
        int rimCaustic = isNight ? 0x54C6ECFF : 0x74DEF4FF;
        float rimSw = Math.max(0.9f, Math.min(1.85f, strokeWidthPx * 0.55f));
        return new OpticalGlassDrawable(
                topRadiusPx, bottomRadiusPx,
                topTint, botTint, glossTop, innerGlow,
                rimSw,
                rimPeak, rimCatchlight, rimShadow, rimCaustic, true);
    }

    public static Drawable makeFrostedOverlayPillDrawable(
            boolean isNight, boolean isIos, float radiusPx, float strokeWidthPx) {
        if (isIos) {
            int topTint = isNight ? 0x300E1826 : 0x40FFFFFF;
            int botTint = isNight ? 0x240A1220 : 0x30EEF6FF;
            return new OpticalGlassDrawable(
                    radiusPx, radiusPx,
                    topTint, botTint,
                    isNight ? 0x12FFFFFF : 0x20FFFFFF,
                    Color.TRANSPARENT,
                    Math.max(0.9f, Math.min(1.8f, strokeWidthPx * 0.52f)),
                    isNight ? 0x9AFFFFFF : 0xCEFFFFFF,
                    isNight ? 0x48DAF2FF : 0x6EFFFFFF,
                    isNight ? 0x12A4CEF2 : 0x1ACBE6FF,
                    isNight ? 0x56B8E8FF : 0x76DEF2FF,
                    true);
        } else {
            return makeLiquidGlassDrawable(isNight, radiusPx, radiusPx, strokeWidthPx, false);
        }
    }

    public static Drawable makeSurfaceCardDrawable(Context context, boolean isNight, float radiusDp) {
        return makeSurfaceCardDrawable(context, null, isNight, radiusDp, LiquidGlassEngine.ROLE_SETTINGS_ROW);
    }

    public static Drawable makeSurfaceCardDrawable(
            Context context, View hostView, boolean isNight, float radiusDp, int lensRole) {
        float density = context.getResources().getDisplayMetrics().density;
        float radiusPx = radiusDp * density;
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            Drawable d = makeLiquidGlassDrawable(context, isNight, radiusPx, radiusPx, 0.9f * density, false);
            if (hostView != null) {
                LiquidGlassEngine.attachTouchSpecular(hostView);
            }
            return d;
        }
        if (style == SURFACE_LIQUID_GLASS_IOS) {
            if (hostView != null) {
                LiquidGlassEngine.attachTouchSpecular(hostView);
                return makeLiquidGlassIosLensDrawable(context, hostView, isNight, lensRole, radiusPx, radiusPx);
            }
            return makeLiquidGlassIosDrawable(isNight, radiusPx, radiusPx, 1.0f * density, false);
        }
        return makeRoundedRectDrawable(
                cardSurfaceColor(context, isNight),
                cardStrokeColor(context, isNight),
                radiusPx,
                (style == SURFACE_AMOLED_MINIMAL ? 1.0f : 0.8f) * density
        );
    }

    public static void applyPopupMenuTheme(Context context, boolean isNight, View popupView) {
        if (context == null || popupView == null) return;
        applySystemFontToViewTree(context, popupView);
        float density = context.getResources().getDisplayMetrics().density;
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS || style == SURFACE_LIQUID_GLASS_IOS) {
            boolean isIos = (style == SURFACE_LIQUID_GLASS_IOS);
            popupView.setBackground(isIos
                    ? makeLiquidGlassIosLensDrawable(context, popupView, isNight, LiquidGlassEngine.ROLE_POPUP_CARD,
                            24f * density, 24f * density)
                    : makeLiquidGlassDrawable(context, isNight, 24f * density, 24f * density, 0.95f * density, false));
            LiquidGlassEngine.attachTouchSpecular(popupView);
            popupView.setElevation(0f);

            int rowFill = isIos
                    ? (isNight ? 0x18FFFFFF : 0x24FFFFFF)
                    : (isNight ? 0x36FFFFFF : 0x6CFFFFFF);
            int rowStroke = isIos
                    ? Color.TRANSPARENT
                    : (isNight ? 0x16FFFFFF : 0x36FFFFFF);
            float rowSw = isIos ? 0f : 0.55f * density;
            int[] segIds = {
                    R.id.popup_item_pin,
                    R.id.popup_item_app_lock,
                    R.id.popup_item_hide_vault,
                    R.id.popup_item_uninstall,
                    R.id.folder_item_rename,
                    R.id.folder_item_cover,
                    R.id.folder_item_dissolve,
                    R.id.folder_item_remove
            };
            for (int id : segIds) {
                View r = popupView.findViewById(id);
                if (r != null) {
                    r.setBackground(makeRoundedRectDrawable(rowFill, rowStroke, 14f * density, rowSw));
                }
            }
            int[] iconIds = {
                    R.id.popup_item_info,
                    R.id.popup_item_widgets,
                    R.id.popup_item_drag,
                    R.id.popup_item_customize
            };
            for (int id : iconIds) {
                View r = popupView.findViewById(id);
                if (r != null) {
                    r.setBackground(makeRoundedRectDrawable(rowFill, rowStroke, 16f * density, rowSw));
                }
            }
        } else if (style == SURFACE_AMOLED_MINIMAL) {
            popupView.setBackground(makeRoundedRectDrawable(
                    amoledSurfaceColor(isNight, 0xF8000000, 0xFCFFFFFF),
                    isNight ? 0x33FFFFFF : 0x22000000,
                    22f * density,
                    1.0f * density));
            popupView.setElevation(0f);
        } else {
            int outerBg = isNight ? 0xF8131419 : 0xFAEDF0F7;
            popupView.setBackground(makeRoundedRectDrawable(outerBg, Color.TRANSPARENT, 24f * density, 0f));
            popupView.setElevation(10f * density);
            int rowBg = isNight ? 0xFF262831 : 0xFFFFFFFF;
            int[] segIds = {
                    R.id.popup_item_pin,
                    R.id.popup_item_app_lock,
                    R.id.popup_item_hide_vault,
                    R.id.popup_item_uninstall
            };
            for (int id : segIds) {
                View r = popupView.findViewById(id);
                if (r != null) {
                    r.setBackground(makeRoundedRectDrawable(rowBg, Color.TRANSPARENT, 14f * density, 0f));
                }
            }
            int[] iconIds = {
                    R.id.popup_item_info,
                    R.id.popup_item_widgets,
                    R.id.popup_item_drag,
                    R.id.popup_item_customize
            };
            for (int id : iconIds) {
                View r = popupView.findViewById(id);
                if (r != null) {
                    r.setBackground(makeRoundedRectDrawable(rowBg, Color.TRANSPARENT, 16f * density, 0f));
                }
            }
        }
    }

    public static void applySettingsSheetTheme(Context context, boolean isNight, View sheetRoot) {
        if (context == null || sheetRoot == null) return;
        applySystemFontToViewTree(context, sheetRoot);
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_PIXEL_CLEAN) return;
        float density = context.getResources().getDisplayMetrics().density;
        if (style == SURFACE_LIQUID_GLASS) {
            sheetRoot.setBackground(makeLiquidGlassDrawable(context, isNight, 28f * density, 0f, 0f, true));
        } else if (style == SURFACE_LIQUID_GLASS_IOS) {
            sheetRoot.setBackground(makeLiquidGlassIosDrawable(isNight, 28f * density, 0f, 0.9f * density, true));
        } else if (style == SURFACE_AMOLED_MINIMAL) {
            sheetRoot.setBackground(makeTopRoundedSheetDrawable(
                    amoledSurfaceColor(isNight, 0xFA000000, 0xFCFFFFFF),
                    isNight ? 0x2EFFFFFF : 0x20000000,
                    28f * density,
                    1.0f * density));
        }
    }

    public static void applyAppDrawerTheme(
            Context context,
            boolean isNight,
            View appDrawer,
            View drawerHandle,
            View searchBarContainer,
            ImageView ivSearchIcon,
            EditText etSearch,
            ImageView ivActionBtn,
            DrawerFastScrollbarView scrollbarView) {
        float density = context.getResources().getDisplayMetrics().density;
        int style = getActiveSurfaceStyle(context);

        if (appDrawer != null) {
            int drawerAlphaPct = LawnchairPrefsHelper.getDrawerOpacityPct(context);
            final float sheetTopRadiusPx = 28f * density;
            if (style == SURFACE_LIQUID_GLASS) {
                Drawable d = makeLiquidGlassDrawable(context, isNight, sheetTopRadiusPx, 0f, 0f, true);
                if (drawerAlphaPct < 100 && Build.VERSION.SDK_INT >= 31) {
                    d.setAlpha(Math.round(255 * (drawerAlphaPct / 100f)));
                }
                appDrawer.setBackground(d);
            } else if (style == SURFACE_LIQUID_GLASS_IOS) {
                Drawable d = makeLiquidGlassIosDrawable(
                        isNight, sheetTopRadiusPx, 0f, 0.9f * density, true);
                if (drawerAlphaPct < 100 && Build.VERSION.SDK_INT >= 31) {
                    d.setAlpha(Math.round(255 * (drawerAlphaPct / 100f)));
                }
                appDrawer.setBackground(d);
            } else {
                int baseFill = drawerSheetColor(context, isNight);
                if (drawerAlphaPct < 100 && Build.VERSION.SDK_INT >= 31) {
                    int scaledA = Math.round(Color.alpha(baseFill) * (drawerAlphaPct / 100f));
                    baseFill = withAlpha(baseFill, Math.max(40, Math.min(255, scaledA)));
                }
                appDrawer.setBackground(makeTopRoundedSheetDrawable(
                        baseFill,
                        Color.TRANSPARENT,
                        sheetTopRadiusPx,
                        0f
                ));
            }
            appDrawer.setClipToOutline(true);
            appDrawer.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override
                public void getOutline(View view, android.graphics.Outline outline) {
                    int r = Math.round(sheetTopRadiusPx);
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight() + r, r);
                }
            });
        }

        if (drawerHandle != null) {
            int handleColor = isLiquidGlass(style)
                    ? (isNight ? 0xD8FFFFFF : 0x7A182230)
                    : drawerHandleColor(isNight);
            drawerHandle.setBackground(makeRoundedRectDrawable(
                    handleColor,
                    Color.TRANSPARENT,
                    2.5f * density,
                    0f
            ));
        }

        if (searchBarContainer != null) {
            if (style == SURFACE_LIQUID_GLASS) {
                Drawable glassPill = makeLiquidGlassDrawable(context, isNight, 28f * density, 28f * density, 0.85f * density, false);
                searchBarContainer.setBackground(glassPill);
                LiquidGlassEngine.attachTouchSpecular(searchBarContainer);
                searchBarContainer.setElevation(0f);
            } else if (style == SURFACE_LIQUID_GLASS_IOS) {
                Drawable glassPill = makeLiquidGlassIosLensDrawable(
                        context, searchBarContainer, isNight, LiquidGlassEngine.ROLE_SCROLL_PILL,
                        28f * density, 28f * density);
                searchBarContainer.setBackground(glassPill);
                LiquidGlassEngine.attachTouchSpecular(searchBarContainer);
                searchBarContainer.setElevation(0f);
            } else {
                int searchStroke = drawerSearchStrokeColor(context, isNight);
                searchBarContainer.setBackground(makeRoundedRectDrawable(
                        drawerSearchSurfaceColor(context, isNight),
                        searchStroke,
                        28f * density,
                        searchStroke != Color.TRANSPARENT ? 0.9f * density : 0f
                ));
                searchBarContainer.setElevation((isNight || style != SURFACE_PIXEL_CLEAN) ? 0f : 2f * density);
            }
        }

        int iconTint = isNight ? 0xFFE3E3E3 : 0xFF444746;
        if (isLiquidGlassIos(context) && isNight) {
            iconTint = 0xFFF6FAFF;
        }
        if (ivSearchIcon != null) {
            if (style == SURFACE_PIXEL_CLEAN) {
                ivSearchIcon.setColorFilter(iconTint);
            } else {
                ivSearchIcon.clearColorFilter();
            }
        }
        if (ivActionBtn != null) {
            ivActionBtn.setColorFilter(iconTint);
        }

        if (etSearch != null) {
            int tp = isLiquidGlass(style)
                    ? (isNight ? 0xFFF7FAFF : 0xFF141820)
                    : textPrimary(isNight);
            int ts = isLiquidGlass(style)
                    ? (isNight ? 0xD0E4ECF8 : 0xFF485260)
                    : textSecondary(isNight);
            etSearch.setTextColor(tp);
            etSearch.setHintTextColor(ts);
            if (isLiquidGlass(style) && isNight) {
                etSearch.setShadowLayer(3f, 0f, 1f, 0x66000000);
            } else {
                etSearch.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
            }
        }

        if (scrollbarView != null) {
            scrollbarView.applyTheme(context, isNight);
        }
    }

    public static void applyHomeFallbackSearchTheme(Context context, boolean isNight, View searchPill) {
        if (searchPill == null) return;
        float density = context.getResources().getDisplayMetrics().density;
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            Drawable glassPill = makeLiquidGlassDrawable(context, isNight, 28f * density, 28f * density, 0.85f * density, false);
            searchPill.setBackground(glassPill);
            LiquidGlassEngine.attachTouchSpecular(searchPill);
            searchPill.setElevation(0f);
        } else if (style == SURFACE_LIQUID_GLASS_IOS) {
            Drawable glassPill = makeLiquidGlassIosLensDrawable(
                    context, searchPill, isNight, LiquidGlassEngine.ROLE_HOME_PILL,
                    28f * density, 28f * density);
            searchPill.setBackground(glassPill);
            LiquidGlassEngine.attachTouchSpecular(searchPill);
            searchPill.setElevation(0f);
        } else if (style == SURFACE_AMOLED_MINIMAL) {
            searchPill.setBackground(makeRoundedRectDrawable(
                    amoledSurfaceColor(isNight, 0xEB000000, 0xF7FFFFFF),
                    isNight ? 0x33FFFFFF : 0x22000000,
                    28f * density, 1.0f * density));
            searchPill.setElevation(0f);
        } else {
            int bg = isNight ? 0xEB292C2E : 0xF4FFFFFF;
            int stroke = isNight ? 0x16FFFFFF : 0x12000000;
            searchPill.setBackground(makeRoundedRectDrawable(bg, stroke, 28f * density, 0.8f * density));
            searchPill.setElevation(2f * density);
        }

        TextView tvHint = searchPill.findViewById(R.id.tv_search_hint);
        if (tvHint != null) {
            tvHint.setTextColor(isLiquidGlass(style)
                    ? (isNight ? 0xEBFFFFFF : 0xFF1F2733)
                    : (isNight ? 0xB3E3E5EA : 0xFF5F6368));
            if (isLiquidGlass(style) && isNight) {
                tvHint.setShadowLayer(4f, 0f, 1f, 0x66000000);
            } else {
                tvHint.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
            }
        }
        int iconTint = isLiquidGlass(style)
                ? (isNight ? 0xFFF7FAFF : 0xFF202834)
                : (isNight ? 0xFFE3E5EA : 0xFF444746);
        ImageView ivAi = searchPill.findViewById(R.id.btn_ai_mode);
        if (ivAi != null) {
            ivAi.setColorFilter(iconTint);
        }
        ImageView ivMic = searchPill.findViewById(R.id.btn_voice_search);
        if (ivMic != null) {
            ivMic.setColorFilter(iconTint);
        }
        ImageView ivLens = searchPill.findViewById(R.id.btn_lens);
        if (ivLens != null) {
            ivLens.setColorFilter(iconTint);
        }
    }

    public static GradientDrawable makeSegmentedRowDrawable(int fillColor, int strokeColor, float topRadiusPx, float bottomRadiusPx, float strokeWidthPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fillColor);
        d.setCornerRadii(new float[]{
                topRadiusPx, topRadiusPx,
                topRadiusPx, topRadiusPx,
                bottomRadiusPx, bottomRadiusPx,
                bottomRadiusPx, bottomRadiusPx
        });
        if (strokeWidthPx > 0f && strokeColor != Color.TRANSPARENT) {
            d.setStroke(Math.max(1, Math.round(strokeWidthPx)), strokeColor);
        }
        return d;
    }

    public static void applyCustomizationPanelTheme(Context context, boolean isNight, View panelCard) {
        if (panelCard == null) return;
        float density = context.getResources().getDisplayMetrics().density;
        int style = getActiveSurfaceStyle(context);

        if (style == SURFACE_LIQUID_GLASS) {
            panelCard.setBackground(makeLiquidGlassDrawable(context, isNight, 28f * density, 28f * density, 0.95f * density, false));
            LiquidGlassEngine.attachTouchSpecular(panelCard);
            panelCard.setElevation(0f);
        } else if (style == SURFACE_LIQUID_GLASS_IOS) {
            panelCard.setBackground(makeLiquidGlassIosLensDrawable(
                    context, panelCard, isNight, LiquidGlassEngine.ROLE_POPUP_CARD,
                    28f * density, 28f * density));
            LiquidGlassEngine.attachTouchSpecular(panelCard);
            panelCard.setElevation(0f);
        } else if (style == SURFACE_AMOLED_MINIMAL) {
            panelCard.setBackground(makeRoundedRectDrawable(
                    amoledSurfaceColor(isNight, 0xFA000000, 0xFCFFFFFF),
                    isNight ? 0x33FFFFFF : 0x20000000,
                    28f * density, 1.0f * density));
        } else {
            int fill = isNight ? 0xF7111216 : withAlpha(resolveSystemColor(context, "system_neutral1_50", 0xFFF2F5FA), 0xF9);
            panelCard.setBackground(makeRoundedRectDrawable(fill, Color.TRANSPARENT, 28f * density, 0f));
        }

        int textColor = isLiquidGlass(style)
                ? (isNight ? 0xFFF7FAFF : 0xFF141820)
                : textPrimary(isNight);
        int iconTint = isLiquidGlass(style)
                ? (isNight ? 0xFFF0F6FF : 0xFF1F2733)
                : iconSecondary(isNight);
        int rowFill;
        int rowStroke;
        float rowStrokeWidth = 0f;
        if (style == SURFACE_LIQUID_GLASS) {
            rowFill = isNight ? 0x2EFFFFFF : 0x5CFFFFFF;
            rowStroke = isNight ? 0x16FFFFFF : 0x38FFFFFF;
            rowStrokeWidth = 0.55f * density;
        } else if (style == SURFACE_LIQUID_GLASS_IOS) {
            rowFill = isNight ? 0x18FFFFFF : 0x24FFFFFF;
            rowStroke = Color.TRANSPARENT;
            rowStrokeWidth = 0f;
        } else if (style == SURFACE_AMOLED_MINIMAL) {
            rowFill = isNight ? 0xFF0E0E11 : 0xFFF3F5F8;
            rowStroke = isNight ? 0x24FFFFFF : 0x16000000;
            rowStrokeWidth = 0.6f * density;
        } else {
            rowFill = isNight ? 0xFF25272F : 0xFFFFFFFF;
            rowStroke = Color.TRANSPARENT;
        }

        float outerR = 20f * density;
        float innerR = 5f * density;
        int[] rowIds = {
                R.id.row_action_wallpaper,
                R.id.row_action_widgets,
                R.id.row_action_apps,
                R.id.row_action_settings
        };
        for (int idx = 0; idx < rowIds.length; idx++) {
            View row = panelCard.findViewById(rowIds[idx]);
            if (row != null) {
                float topR = (idx == 0) ? outerR : innerR;
                float botR = (idx == rowIds.length - 1) ? outerR : innerR;
                row.setBackground(makeSegmentedRowDrawable(rowFill, rowStroke, topR, botR, rowStrokeWidth));
            }
            if (row instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) row;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View child = vg.getChildAt(i);
                    if (child instanceof ImageView) {
                        ((ImageView) child).setColorFilter(iconTint);
                    } else if (child instanceof TextView) {
                        TextView tv = (TextView) child;
                        tv.setTextColor(textColor);
                        if (isLiquidGlass(style) && isNight) {
                            tv.setShadowLayer(3f, 0f, 1f, 0x55000000);
                        } else {
                            tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
                        }
                    }
                }
            }
        }
    }

    public static void updateSystemBarsForDrawer(Window window, boolean isNight, boolean drawerVisiblyOpen) {
        if (window == null) return;
        Context ctx = window.getContext();
        int sbTheme = LawnchairPrefsHelper.getStatusBarTheme(ctx);
        boolean useDarkStatusBarIcons;
        if (drawerVisiblyOpen) {
            useDarkStatusBarIcons = !isNight;
        } else if (sbTheme == LawnchairPrefsHelper.STATUS_BAR_DARK_ICONS) {
            useDarkStatusBarIcons = true;
        } else if (sbTheme == LawnchairPrefsHelper.STATUS_BAR_LIGHT_ICONS) {
            useDarkStatusBarIcons = false;
        } else {
            // Auto wallpaper brightness check (API 31+ colorHints reflection, API 27+ luminance fallback)
            useDarkStatusBarIcons = false;
            if (Build.VERSION.SDK_INT >= 27) {
                try {
                    WallpaperManager wm = WallpaperManager.getInstance(ctx);
                    WallpaperColors wc = wm != null ? wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) : null;
                    if (wc != null) {
                        if (Build.VERSION.SDK_INT >= 31) {
                            try {
                                int hints = (Integer) WallpaperColors.class.getMethod("getColorHints").invoke(wc);
                                useDarkStatusBarIcons = (hints & 1) != 0; // HINT_SUPPORTS_DARK_TEXT = 1
                            } catch (Throwable ignored) {}
                        } else if (wc.getPrimaryColor() != null) {
                            useDarkStatusBarIcons = (Color.luminance(wc.getPrimaryColor().toArgb()) > 0.65f);
                        }
                    }
                } catch (Throwable ignored) {}
            }
        }
        boolean useDarkNavIcons = drawerVisiblyOpen && !isNight;
        View decor = window.getDecorView();

        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = decor != null ? decor.getWindowInsetsController() : null;
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                int appearance = (useDarkStatusBarIcons ? WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0)
                        | (useDarkNavIcons ? WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS : 0);
                controller.setSystemBarsAppearance(appearance, mask);
            }
        }
        if (decor != null) {
            int vis = decor.getSystemUiVisibility();
            if (useDarkStatusBarIcons) vis |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else vis &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (useDarkNavIcons) vis |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            else vis &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            decor.setSystemUiVisibility(vis);
        }
    }
}
