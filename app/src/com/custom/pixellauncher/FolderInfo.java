package com.custom.pixellauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.List;

public class FolderInfo {
    public String id;
    public String name;
    public boolean coverMode = false;
    public final List<AppInfo> apps = new ArrayList<>();

    private transient Drawable cachedComposedIcon;
    private transient int cachedIconKey;

    public FolderInfo(String id, String name) {
        this.id = id;
        this.name = name != null ? name : "Folder";
    }

    public void invalidateIconCache() {
        cachedComposedIcon = null;
        cachedIconKey = 0;
    }

    private int computeIconCacheKey(boolean useThemedIcons, boolean isNight, int style, int shapeMode, int wallSeed, int previewGrid, int bgPct) {
        int h = (useThemedIcons ? 1 : 0);
        h = 31 * h + (isNight ? 1 : 0);
        h = 31 * h + style;
        h = 31 * h + shapeMode;
        h = 31 * h + wallSeed;
        h = 31 * h + previewGrid;
        h = 31 * h + bgPct;
        h = 31 * h + (coverMode ? 1 : 0);
        h = 31 * h + apps.size();
        int maxMini = (previewGrid == 3) ? 9 : 4;
        int previewCount = coverMode ? Math.min(1, apps.size()) : Math.min(maxMini, apps.size());
        for (int i = 0; i < previewCount; i++) {
            AppInfo a = apps.get(i);
            if (a != null) {
                h = 31 * h + a.packageName.hashCode();
                h = 31 * h + a.activityName.hashCode();
                Drawable disp = a.getDisplayIcon(useThemedIcons);
                h = 31 * h + (disp != null ? System.identityHashCode(disp) : 0);
            }
        }
        return h;
    }

    public Drawable createIcon(Context context) {
        return createIcon(context, false);
    }

    public Drawable createIcon(Context context, boolean useThemedIcons) {
        if (context == null) return null;
        boolean isNight = LauncherTheme.isNightMode(context);
        int style = LauncherTheme.getActiveSurfaceStyle(context);
        int shapeMode = getSavedIconShape(context);
        int roundPct = LawnchairPrefsHelper.getIconCornerRoundnessPct(context);
        int wallSeed = LauncherTheme.getApi30WallpaperSeed(context);
        int previewGrid = LawnchairPrefsHelper.getFolderPreviewGrid(context);
        int bgPct = LawnchairPrefsHelper.getFolderBgOpacityPct(context);
        int key = computeIconCacheKey(useThemedIcons, isNight, style, shapeMode * 128 + roundPct, wallSeed, previewGrid, bgPct);
        if (cachedComposedIcon != null && cachedIconKey == key) {
            return cachedComposedIcon;
        }

        int size = 192;
        int pad = 2;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        Path platePath = IconNormalizer.buildShapePath(pad, size - pad, shapeMode, roundPct);

        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int plateColor;
        if (style == LauncherTheme.SURFACE_LIQUID_GLASS) {
            int pill = LauncherTheme.resolvePixelBlurBaseTone(context, isNight, true);
            plateColor = LauncherTheme.withAlpha(pill, isNight ? 0xA8 : 0xC4);
        } else if (style == LauncherTheme.SURFACE_LIQUID_GLASS_IOS) {
            plateColor = isNight ? 0x2C0D1724 : 0x38FFFFFF;
        } else if (style == LauncherTheme.SURFACE_AMOLED_MINIMAL) {
            plateColor = LauncherTheme.amoledSurfaceColor(isNight, 0xEA000000, 0xF5FFFFFF);
        } else {
            plateColor = isNight ? 0xB824282E : 0xD8ECF1F8;
        }
        if (bgPct < 100) {
            int scaledA = Math.round(Color.alpha(plateColor) * (bgPct / 100f));
            plateColor = Color.argb(scaledA, Color.red(plateColor), Color.green(plateColor), Color.blue(plateColor));
        }
        bgPaint.setColor(plateColor);
        canvas.drawPath(platePath, bgPaint);

        if (style == LauncherTheme.SURFACE_LIQUID_GLASS_IOS) {
            canvas.save();
            canvas.clipPath(platePath);
            Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
            gloss.setShader(new android.graphics.RadialGradient(
                    size * 0.28f, size * 0.24f, size * 0.72f,
                    isNight ? 0x1CFFFFFF : 0x2EFFFFFF,
                    0x00FFFFFF,
                    android.graphics.Shader.TileMode.CLAMP));
            canvas.drawRect(pad, pad, size - pad, size - pad, gloss);
            canvas.restore();
        }

        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        if (style == LauncherTheme.SURFACE_LIQUID_GLASS_IOS) {
            borderPaint.setStrokeWidth(2.1f);
            float cx = size * 0.5f;
            android.graphics.SweepGradient sg = new android.graphics.SweepGradient(
                    cx, cx,
                    new int[]{0x1CA8CEEE, 0x7CE4F3FF, 0x1CA8CEEE, 0xB6FFFFFF, 0xB6FFFFFF, 0x5AD0EEFF, 0x1CA8CEEE},
                    new float[]{0.0f, 0.14f, 0.34f, 0.52f, 0.74f, 0.88f, 1.0f});
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setRotate(-15f, cx, cx);
            sg.setLocalMatrix(m);
            borderPaint.setShader(sg);
        } else if (style == LauncherTheme.SURFACE_LIQUID_GLASS) {
            borderPaint.setStrokeWidth(1.5f);
            borderPaint.setColor(isNight ? 0x28FFFFFF : 0x5EFFFFFF);
        } else {
            borderPaint.setStrokeWidth(2.2f);
            if (style == LauncherTheme.SURFACE_AMOLED_MINIMAL) {
                borderPaint.setColor(isNight ? 0x44FFFFFF : 0x26000000);
            } else {
                borderPaint.setColor(isNight ? 0x33FFFFFF : 0x26000000);
            }
        }
        Path strokePath = IconNormalizer.buildShapePath(pad + 1.5f, size - pad - 1.5f, shapeMode, roundPct);
        canvas.drawPath(strokePath, borderPaint);

        Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        if (coverMode && !apps.isEmpty()) {
            Drawable cover = apps.get(0).getDisplayIcon(useThemedIcons);
            drawMiniIcon(canvas, cover, 14, 14, size - 14, size - 14, bmpPaint);
            // Subtle stack/cover badge in bottom-right corner
            Paint badgeBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            badgeBg.setColor(LauncherTheme.accentPrimary(context, isNight));
            canvas.drawCircle(size - 28f, size - 28f, 18f, badgeBg);
            Paint badgeStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            badgeStroke.setStyle(Paint.Style.STROKE);
            badgeStroke.setStrokeWidth(3f);
            badgeStroke.setColor(isNight ? 0xFF101214 : Color.WHITE);
            canvas.drawCircle(size - 28f, size - 28f, 18f, badgeStroke);
            Drawable out = new BitmapDrawable(context.getResources(), bitmap);
            cachedComposedIcon = out;
            cachedIconKey = key;
            return out;
        }

        if (previewGrid == 3) {
            int miniSize = 42;
            int[] cols = {24, 75, 126};
            int count = Math.min(apps.size(), 9);
            for (int i = 0; i < count; i++) {
                Drawable d = apps.get(i).getDisplayIcon(useThemedIcons);
                int r = i / 3;
                int c = i % 3;
                drawMiniIcon(canvas, d, cols[c], cols[r], cols[c] + miniSize, cols[r] + miniSize, bmpPaint);
            }
        } else {
            int miniSize = 62;
            int[][] offsets = {
                    {26, 26}, {104, 26},
                    {26, 104}, {104, 104}
            };

            int count = Math.min(apps.size(), 4);
            for (int i = 0; i < count; i++) {
                Drawable d = apps.get(i).getDisplayIcon(useThemedIcons);
                drawMiniIcon(canvas, d, offsets[i][0], offsets[i][1], offsets[i][0] + miniSize, offsets[i][1] + miniSize, bmpPaint);
            }
        }

        Drawable out = new BitmapDrawable(context.getResources(), bitmap);
        cachedComposedIcon = out;
        cachedIconKey = key;
        return out;
    }

    private static void drawMiniIcon(Canvas canvas, Drawable d, int l, int t, int r, int b, Paint bmpPaint) {
        if (d == null) return;
        if (d instanceof BitmapDrawable) {
            Bitmap bmp = ((BitmapDrawable) d).getBitmap();
            if (bmp != null && !bmp.isRecycled()) {
                canvas.drawBitmap(bmp, null, new RectF(l, t, r, b), bmpPaint);
                return;
            }
        }
        Rect prev = d.copyBounds();
        d.setBounds(l, t, r, b);
        d.draw(canvas);
        d.setBounds(prev);
    }

    private static int getSavedIconShape(Context context) {
        if (context == null) return IconNormalizer.SHAPE_CIRCLE;
        try {
            return context.getSharedPreferences("PixelLauncherPrefs", Context.MODE_PRIVATE)
                    .getInt("pref_icon_shape", IconNormalizer.SHAPE_CIRCLE);
        } catch (Throwable ignored) {
            return IconNormalizer.SHAPE_CIRCLE;
        }
    }
}
