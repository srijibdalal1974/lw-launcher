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
 * - SURFACE_LIQUID_GLASS (1): Translucent frosted glass sheen + specular hairline rims + deep backdrop blur
 * - SURFACE_AMOLED_MINIMAL (2): True pitch-black OLED / high-contrast crisp minimal surfaces (strictly enforced as 100% solid on Android 11)
 */
public final class LauncherTheme {

    public static final int SURFACE_PIXEL_CLEAN = 0;
    public static final int SURFACE_LIQUID_GLASS = 1;
    public static final int SURFACE_AMOLED_MINIMAL = 2;

    private static final String PREFS_NAME = "PixelLauncherPrefs";
    public static final String PREF_KEY_SURFACE_STYLE = "pref_surface_style";
    private static volatile int cachedApi30Seed = Color.TRANSPARENT;
    private static volatile long cachedApi30SeedTimeMs = 0L;
    private static final long API30_WALLPAPER_CACHE_TTL_MS = 12_000L;

    private LauncherTheme() {}

    public static void invalidateWallpaperCache() {
        cachedApi30Seed = Color.TRANSPARENT;
        cachedApi30SeedTimeMs = 0L;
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
        return Build.VERSION.SDK_INT >= 31;
    }

    public static int getActiveSurfaceStyle(Context context) {
        if (Build.VERSION.SDK_INT < 31) {
            // Android 11 has no system window blur; strictly enforce solid AMOLED Minimal
            return SURFACE_AMOLED_MINIMAL;
        }
        if (context == null) {
            return SURFACE_PIXEL_CLEAN;
        }
        try {
            SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            int mode = sp.getInt(PREF_KEY_SURFACE_STYLE, SURFACE_PIXEL_CLEAN);
            if (mode == SURFACE_LIQUID_GLASS || mode == SURFACE_AMOLED_MINIMAL) {
                return mode;
            }
        } catch (Throwable ignored) {}
        return SURFACE_PIXEL_CLEAN;
    }

    public static void setActiveSurfaceStyle(Context context, int style) {
        if (context == null) return;
        int clamped = (!isSurfaceStyleSupported())
                ? SURFACE_AMOLED_MINIMAL
                : ((style == SURFACE_LIQUID_GLASS || style == SURFACE_AMOLED_MINIMAL) ? style : SURFACE_PIXEL_CLEAN);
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
        if (style == SURFACE_LIQUID_GLASS) return "Liquid Glass";
        if (style == SURFACE_AMOLED_MINIMAL) return "AMOLED Minimal";
        return "Pixel Clean";
    }

    public static float getDrawerBlurRadiusDp(Context context) {
        if (Build.VERSION.SDK_INT < 31) {
            return 0f;
        }
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) return 42f;
        if (style == SURFACE_AMOLED_MINIMAL) return 10f;
        return 30f;
    }

    public static boolean isNightMode(Context context) {
        if (context == null) return true;
        return isNightMode(context.getResources().getConfiguration());
    }

    public static boolean isNightMode(Configuration config) {
        if (config == null) return true;
        return (config.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int resolveSystemColor(Context context, String resName, int fallbackColor) {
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

    private static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    public static int drawerSheetColor(Context context, boolean isNight) {
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            if (isNight) {
                return 0x6E12161E;
            } else {
                int tint = resolveSystemColor(context, "system_neutral1_50", 0xFFF2F6FC);
                return withAlpha(tint, 0x80);
            }
        }
        if (style == SURFACE_AMOLED_MINIMAL) {
            return amoledSurfaceColor(isNight, 0xF5000000, 0xF7FFFFFF);
        }
        if (isNight) {
            return 0xB8181A1C;
        } else {
            int base = resolveSystemColor(context, "system_neutral1_50", 0xFFF0F4FA);
            return withAlpha(base, 0xC4);
        }
    }

    public static int drawerSheetStrokeColor(Context context, boolean isNight) {
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            return isNight ? 0x44FFFFFF : 0x80FFFFFF;
        }
        if (style == SURFACE_AMOLED_MINIMAL) {
            return isNight ? 0x22FFFFFF : 0x1A000000;
        }
        return Color.TRANSPARENT;
    }

    public static int drawerSheetStrokeColor(boolean isNight) {
        return Color.TRANSPARENT;
    }

    public static int drawerSearchSurfaceColor(Context context, boolean isNight) {
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            return isNight ? 0x7A1E242E : 0xB8FFFFFF;
        }
        if (style == SURFACE_AMOLED_MINIMAL) {
            return isNight ? 0xFF0A0A0D : 0xFFFFFFFF;
        }
        if (isNight) {
            return 0xFF17181A;
        } else {
            return resolveSystemColor(context, "system_neutral1_0", 0xFFFFFFFF);
        }
    }

    public static int drawerSearchStrokeColor(Context context, boolean isNight) {
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            return isNight ? 0x4DFFFFFF : 0x99FFFFFF;
        }
        if (style == SURFACE_AMOLED_MINIMAL) {
            return isNight ? 0x38FFFFFF : 0x26000000;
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
            return isNight ? 0x5E1A2029 : 0x9EFFFFFF;
        }
        if (style == SURFACE_AMOLED_MINIMAL) {
            return isNight ? 0xFF060608 : 0xFFFFFFFF;
        }
        return isNight ? 0xFF1E2126 : 0xFFFFFFFF;
    }

    public static int cardStrokeColor(Context context, boolean isNight) {
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            return isNight ? 0x42FFFFFF : 0x7AFFFFFF;
        }
        if (style == SURFACE_AMOLED_MINIMAL) {
            return isNight ? 0x2EFFFFFF : 0x1F000000;
        }
        return isNight ? 0x18FFFFFF : 0x14000000;
    }

    public static int sheetOpaqueColor(Context context, boolean isNight) {
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            return isNight ? 0xCF121720 : 0xE3F4F8FF;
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

    public static GradientDrawable makeLiquidGlassDrawable(
            boolean isNight, float topRadiusPx, float bottomRadiusPx, float strokeWidthPx, boolean isSheet) {
        int topTint = isNight
                ? (isSheet ? 0x941E2634 : 0x9E161E2B)
                : (isSheet ? 0xCCFFFFFF : 0xC6FFFFFF);
        int botTint = isNight
                ? (isSheet ? 0x8210141C : 0x910D121B)
                : (isSheet ? 0xACE8F0FC : 0xB8E8EFFC);
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{topTint, botTint});
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadii(new float[]{
                topRadiusPx, topRadiusPx,
                topRadiusPx, topRadiusPx,
                bottomRadiusPx, bottomRadiusPx,
                bottomRadiusPx, bottomRadiusPx
        });
        int rimColor = isNight ? 0x56FFFFFF : 0xCCFFFFFF;
        if (strokeWidthPx > 0f) {
            d.setStroke(Math.max(1, Math.round(strokeWidthPx)), rimColor);
        }
        return d;
    }

    public static GradientDrawable makeSurfaceCardDrawable(Context context, boolean isNight, float radiusDp) {
        float density = context.getResources().getDisplayMetrics().density;
        float radiusPx = radiusDp * density;
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            return makeLiquidGlassDrawable(isNight, radiusPx, radiusPx, 1.0f * density, false);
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
        float density = context.getResources().getDisplayMetrics().density;
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_LIQUID_GLASS) {
            popupView.setBackground(makeLiquidGlassDrawable(isNight, 24f * density, 24f * density, 1.1f * density, false));
            popupView.setElevation(14f * density);
        } else if (style == SURFACE_AMOLED_MINIMAL) {
            popupView.setBackground(makeRoundedRectDrawable(
                    amoledSurfaceColor(isNight, 0xF8000000, 0xFCFFFFFF),
                    isNight ? 0x33FFFFFF : 0x22000000,
                    22f * density,
                    1.0f * density));
            popupView.setElevation(0f);
        }
    }

    public static void applySettingsSheetTheme(Context context, boolean isNight, View sheetRoot) {
        if (context == null || sheetRoot == null) return;
        int style = getActiveSurfaceStyle(context);
        if (style == SURFACE_PIXEL_CLEAN) return;
        float density = context.getResources().getDisplayMetrics().density;
        if (style == SURFACE_LIQUID_GLASS) {
            sheetRoot.setBackground(makeLiquidGlassDrawable(isNight, 28f * density, 0f, 1.1f * density, true));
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
            if (style == SURFACE_LIQUID_GLASS) {
                GradientDrawable d = makeLiquidGlassDrawable(isNight, 0f, 0f, 0f, true);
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
                        0f,
                        0f
                ));
            }
        }

        if (drawerHandle != null) {
            drawerHandle.setBackground(makeRoundedRectDrawable(
                    drawerHandleColor(isNight),
                    Color.TRANSPARENT,
                    2.5f * density,
                    0f
            ));
        }

        if (searchBarContainer != null) {
            if (style == SURFACE_LIQUID_GLASS) {
                searchBarContainer.setBackground(makeLiquidGlassDrawable(isNight, 28f * density, 28f * density, 1.1f * density, false));
                searchBarContainer.setElevation(2f * density);
            } else {
                searchBarContainer.setBackground(makeRoundedRectDrawable(
                        drawerSearchSurfaceColor(context, isNight),
                        drawerSearchStrokeColor(context, isNight),
                        28f * density,
                        (style == SURFACE_AMOLED_MINIMAL ? 1.0f : 0.8f) * density
                ));
                searchBarContainer.setElevation((isNight || style == SURFACE_AMOLED_MINIMAL) ? 0f : 3f * density);
            }
        }

        int iconTint = iconSecondary(isNight);
        if (ivSearchIcon != null) {
            ivSearchIcon.clearColorFilter();
        }
        if (ivActionBtn != null) {
            ivActionBtn.setColorFilter(iconTint);
        }

        if (etSearch != null) {
            etSearch.setTextColor(textPrimary(isNight));
            etSearch.setHintTextColor(textSecondary(isNight));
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
            searchPill.setBackground(makeLiquidGlassDrawable(isNight, 28f * density, 28f * density, 1.1f * density, false));
            searchPill.setElevation(1f * density);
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
            tvHint.setTextColor(isNight ? 0xB3E3E5EA : 0xFF5F6368);
        }
        int iconTint = isNight ? 0xFFE3E5EA : 0xFF444746;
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
            panelCard.setBackground(makeLiquidGlassDrawable(isNight, 28f * density, 28f * density, 1.15f * density, false));
        } else if (style == SURFACE_AMOLED_MINIMAL) {
            panelCard.setBackground(makeRoundedRectDrawable(
                    amoledSurfaceColor(isNight, 0xFA000000, 0xFCFFFFFF),
                    isNight ? 0x33FFFFFF : 0x20000000,
                    28f * density, 1.0f * density));
        } else {
            int fill = isNight ? 0xF20B0C0E : withAlpha(resolveSystemColor(context, "system_neutral1_50", 0xFFF4F7FC), 0xF7);
            int stroke = isNight ? 0x1AFFFFFF : 0x14000000;
            panelCard.setBackground(makeRoundedRectDrawable(fill, stroke, 28f * density, 0.8f * density));
        }

        int textColor = textPrimary(isNight);
        int iconTint = iconSecondary(isNight);
        int rowFill;
        int rowStroke;
        if (style == SURFACE_LIQUID_GLASS) {
            rowFill = isNight ? 0x701E2838 : 0xB8FFFFFF;
            rowStroke = isNight ? 0x3DFFFFFF : 0x90FFFFFF;
        } else if (style == SURFACE_AMOLED_MINIMAL) {
            rowFill = isNight ? 0xFF0E0E11 : 0xFFF3F5F8;
            rowStroke = isNight ? 0x24FFFFFF : 0x16000000;
        } else {
            rowFill = isNight ? 0xFF1B1C20 : 0xFFE9EEF6;
            rowStroke = isNight ? 0x0FFFFFFF : 0x0A000000;
        }

        float outerR = 20f * density;
        float innerR = 6f * density;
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
                row.setBackground(makeSegmentedRowDrawable(rowFill, rowStroke, topR, botR, 0.6f * density));
            }
            if (row instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) row;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View child = vg.getChildAt(i);
                    if (child instanceof ImageView) {
                        ((ImageView) child).setColorFilter(iconTint);
                    } else if (child instanceof TextView) {
                        ((TextView) child).setTextColor(textColor);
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
