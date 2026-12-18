package com.custom.pixellauncher;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.LruCache;

/**
 * Normalizes all launcher icons (AdaptiveIconDrawable, square/rounded-square bitmaps,
 * circular icons, and irregular legacy cutouts) into uniform anti-aliased Pixel shapes,
 * and generates Material You Monochrome Themed Icons for Android 11-17.
 */
public final class IconNormalizer {

    public static final int SHAPE_CIRCLE = 0;
    public static final int SHAPE_SQUIRCLE = 1;
    public static final int SHAPE_ROUNDED_SQUARE = 2;
    public static final int SHAPE_TEARDROP = 3;
    public static final int SHAPE_CUSTOM = 4;

    public static final int THEMED_OFF = 0;
    public static final int THEMED_NATIVE_AND_AUTO = 1;

    private static final int OUTPUT_SIZE_PX = 192;
    private static final int THEMED_SIZE_PX = 160;
    private static final int CIRCLE_PADDING_PX = 2;
    private static final int SAMPLE_SIZE_PX = 160;

    private IconNormalizer() {}

    public static Drawable normalizeToPixelCircle(Context context, Drawable raw) {
        return normalizeWithShape(context, raw, SHAPE_CIRCLE);
    }

    public static Drawable normalizeWithShape(Context context, Drawable raw, int shapeMode) {
        if (context == null || raw == null) {
            return raw;
        }
        int roundnessPct = LawnchairPrefsHelper.getIconCornerRoundnessPct(context);
        return normalizeWithShape(context, raw, shapeMode, roundnessPct);
    }

    public static Drawable normalizeWithShape(Context context, Drawable raw, int shapeMode, int customRoundnessPct) {
        if (context == null || raw == null) {
            return raw;
        }
        try {
            Bitmap result = createNormalizedShapeBitmap(raw, shapeMode, customRoundnessPct);
            if (result != null) {
                return new BitmapDrawable(context.getResources(), result);
            }
        } catch (Throwable ignored) {
        }
        return raw;
    }

    public static Drawable createThemedDrawable(Context context, Drawable raw, int shapeMode, boolean isNight) {
        if (context == null || raw == null) return null;
        int customRoundnessPct = LawnchairPrefsHelper.getIconCornerRoundnessPct(context);
        return createThemedDrawable(context, raw, shapeMode, customRoundnessPct, isNight);
    }

    public static Drawable createThemedDrawable(
            Context context, Drawable raw, int shapeMode, int customRoundnessPct, boolean isNight) {
        if (context == null || raw == null) return null;
        try {
            final int size = THEMED_SIZE_PX;
            final int pad = CIRCLE_PADDING_PX;
            final int cSize = size - (2 * pad);
            int bgFill = LauncherTheme.themedIconBackground(context, isNight);
            int fgTint = LauncherTheme.themedIconForeground(context, isNight);

            // Extract validated monochrome foreground first (guarantees non-blank, non-solid silhouette)
            Bitmap monoBmp = null;
            Drawable monochrome = extractMonochromeLayer(raw);
            if (monochrome != null) {
                monoBmp = rasterizeAndValidateMonochromeDrawable(monochrome, size, pad, cSize, fgTint);
            }
            if (monoBmp == null) {
                Drawable fgSrc = null;
                boolean adaptiveFg = false;
                if (Build.VERSION.SDK_INT >= 26 && raw instanceof AdaptiveIconDrawable) {
                    fgSrc = ((AdaptiveIconDrawable) raw).getForeground();
                    adaptiveFg = (fgSrc != null);
                }
                monoBmp = rasterizeToMonochromeSilhouette(raw, fgSrc, size, pad, cSize, adaptiveFg, bgFill, fgTint);
            }
            if (monoBmp == null) {
                return null;
            }

            // Single-pass anti-aliased shape fill + SRC_ATOP silhouette composition (no duplicate Bitmap copy)
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas outCanvas = new Canvas(out);
            Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            bgPaint.setStyle(Paint.Style.FILL);
            bgPaint.setColor(bgFill);
            Path shapePath = buildShapePath(pad, size - pad, shapeMode, customRoundnessPct);
            outCanvas.drawPath(shapePath, bgPaint);

            Paint fgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            fgPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
            outCanvas.drawBitmap(monoBmp, 0f, 0f, fgPaint);
            monoBmp.recycle();

            return new BitmapDrawable(context.getResources(), out);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Drawable extractMonochromeLayer(Drawable raw) {
        if (Build.VERSION.SDK_INT >= 33 && raw instanceof AdaptiveIconDrawable) {
            try {
                java.lang.reflect.Method m = AdaptiveIconDrawable.class.getMethod("getMonochrome");
                Object mono = m.invoke(raw);
                if (mono instanceof Drawable) {
                    return (Drawable) mono;
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static Bitmap rasterizeAndValidateMonochromeDrawable(
            Drawable monochrome, int size, int pad, int cSize, int fgTint) {
        Bitmap bmp = null;
        try {
            Drawable d = monochrome.mutate();
            bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            int extra = Math.round(cSize * 0.25f);
            Rect prev = d.copyBounds();
            d.setBounds(pad - extra, pad - extra, size - pad + extra, size - pad + extra);
            d.draw(c);
            d.setBounds(prev);

            int total = size * size;
            int[] px = new int[total];
            bmp.getPixels(px, 0, size, 0, 0, size, size);

            int visible = 0;
            for (int color : px) {
                if (Color.alpha(color) > 24) {
                    visible++;
                }
            }
            // Reject blank or solid-fill broken <monochrome> layers so logos are never erased
            if (visible < total * 0.010f || visible > total * 0.86f) {
                bmp.recycle();
                return null;
            }

            int tintR = Color.red(fgTint);
            int tintG = Color.green(fgTint);
            int tintB = Color.blue(fgTint);
            for (int i = 0; i < total; i++) {
                int a = Color.alpha(px[i]);
                px[i] = (a > 12) ? Color.argb(a, tintR, tintG, tintB) : Color.TRANSPARENT;
            }
            bmp.setPixels(px, 0, size, 0, 0, size, size);
            return bmp;
        } catch (Throwable ignored) {
            if (bmp != null) bmp.recycle();
            return null;
        }
    }

    private static Bitmap rasterizeToMonochromeSilhouette(
            Drawable fullRaw, Drawable fgSrc, int size, int pad, int cSize, boolean isAdaptiveFg, int bgFill, int fgTint) {
        Drawable src = (fgSrc != null) ? fgSrc : fullRaw;
        if (src == null) return null;

        final int total = size * size;
        Bitmap rawBmp = renderSourceBitmapForSilhouette(src, size, pad, cSize, isAdaptiveFg);
        int[] px = new int[total];
        rawBmp.getPixels(px, 0, size, 0, 0, size, size);

        int opaqueCount = countOpaquePixels(px, 32);
        boolean detailedFgArt = isDetailedIllustration(px, size);
        // Adaptive icons whose foreground is nearly empty, off-center, a thin highlight sheen,
        // or a padded multi-color square artwork sticker inside transparent margins: composite full icon.
        boolean fallbackToFullComposite = false;
        if (isAdaptiveFg && fullRaw != null && src != fullRaw) {
            if (opaqueCount < total * 0.010f) {
                fallbackToFullComposite = true;
            } else if (Build.VERSION.SDK_INT >= 26 && fullRaw instanceof AdaptiveIconDrawable) {
                int centerOpaque = countRegionOpaquePixels(px, size, 0.28f, 0.72f, 40);
                int centerSolid = countRegionOpaquePixels(px, size, 0.28f, 0.72f, 185);
                int centerArea = Math.round(size * 0.44f) * Math.round(size * 0.44f);
                boolean fgMissingCenter = centerOpaque < centerArea * 0.06f;
                boolean fgMostlyHighlightOrPartial = (opaqueCount < total * 0.16f && centerSolid < centerArea * 0.06f)
                        || countRegionOpaquePixels(px, size, 0.34f, 0.72f, 180) < centerArea * 0.025f;
                boolean paddedArtworkSticker = detailedFgArt && (total - opaqueCount) > (total * 0.22f);
                if (fgMissingCenter || paddedArtworkSticker || (fgMostlyHighlightOrPartial
                        && hasDetailedAdaptiveBackground(((AdaptiveIconDrawable) fullRaw).getBackground()))) {
                    fallbackToFullComposite = true;
                }
            }
        }
        if (fallbackToFullComposite) {
            rawBmp.recycle();
            isAdaptiveFg = false;
            rawBmp = renderSourceBitmapForSilhouette(fullRaw, size, pad, cSize, false);
            rawBmp.getPixels(px, 0, size, 0, 0, size, size);
            opaqueCount = countOpaquePixels(px, 32);
        }

        if (opaqueCount == 0) {
            rawBmp.recycle();
            return null;
        }

        final int tintR = Color.red(fgTint);
        final int tintG = Color.green(fgTint);
        final int tintB = Color.blue(fgTint);

        int transparentCount = 0;
        long lumTotal = 0;
        int minLum = 255, maxLum = 0;
        int minR = 255, maxR = 0, minG = 255, maxG = 0, minB = 255, maxB = 0;
        int[] lumBins = new int[32];
        long[] binR = new long[32];
        long[] binG = new long[32];
        long[] binB = new long[32];

        for (int c : px) {
            int a = Color.alpha(c);
            if (a < 40) {
                transparentCount++;
            } else {
                int r = Color.red(c);
                int g = Color.green(c);
                int b = Color.blue(c);
                int lum = (r * 299 + g * 587 + b * 114) / 1000;
                lumTotal += lum;
                if (lum < minLum) minLum = lum;
                if (lum > maxLum) maxLum = lum;
                if (r < minR) minR = r;
                if (r > maxR) maxR = r;
                if (g < minG) minG = g;
                if (g > maxG) maxG = g;
                if (b < minB) minB = b;
                if (b > maxB) maxB = b;
                int bin = Math.max(0, Math.min(31, lum >> 3));
                lumBins[bin]++;
                binR[bin] += r;
                binG[bin] += g;
                binB[bin] += b;
            }
        }

        boolean hasClearTransparency = transparentCount > (total * 0.16f);
        int maxChanRange = Math.max(maxR - minR, Math.max(maxG - minG, maxB - minB));

        int peakBin = 0;
        for (int b = 1; b < lumBins.length; b++) {
            if (lumBins[b] > lumBins[peakBin]) {
                peakBin = b;
            }
        }
        int domCount = 0;
        long domR = 0, domG = 0, domB = 0;
        for (int b = Math.max(0, peakBin - 2); b <= Math.min(31, peakBin + 2); b++) {
            domCount += lumBins[b];
            domR += binR[b];
            domG += binG[b];
            domB += binB[b];
        }
        int refDomR = domCount > 0 ? (int) (domR / domCount) : 128;
        int refDomG = domCount > 0 ? (int) (domG / domCount) : 128;
        int refDomB = domCount > 0 ? (int) (domB / domCount) : 128;
        int refDomLum = (refDomR * 299 + refDomG * 587 + refDomB * 114) / 1000;

        // Full-sized plates (>=38% of frame) use standard plate extraction; medium shapes (28%-38%)
        // only strip a backing plate when 76%+ of pixels and 85%+ of the outer boundary share one
        // solid plate color (strips YouTube's red pill while keeping gradient bubbles like Messages whole).
        boolean fullPlateSized = opaqueCount >= (total * 0.38f);
        boolean mediumSolidPlate = opaqueCount > (total * 0.28f)
                && domCount > (opaqueCount * 0.76f)
                && isOpaqueBoundaryUniform(px, size, refDomR, refDomG, refDomB, 40, 0.85f);
        boolean uniformOuterPlate = mediumSolidPlate
                || (fullPlateSized && (domCount > (opaqueCount * 0.78f)
                        || isOpaqueBoundaryUniform(px, size, refDomR, refDomG, refDomB, 54, 0.72f)));
        boolean hasBadgePlate = hasClearTransparency
                && (fullPlateSized || mediumSolidPlate)
                && uniformOuterPlate
                && (maxLum - minLum > 36 || maxChanRange > 42)
                && domCount > (opaqueCount * 0.44f);
        boolean detailedArt = isDetailedIllustration(px, size);
        boolean isMulticolorDisc = hasClearTransparency
                && fullPlateSized
                && !hasBadgePlate
                && maxChanRange > 54;

        if (detailedArt) {
            int[] outPx = new int[total];
            renderPositiveDuotoneArtwork(px, outPx, size, bgFill, fgTint);
            rawBmp.setPixels(outPx, 0, size, 0, 0, size, size);
            return rawBmp;
        }

        if (isMulticolorDisc) {
            int[] discPx = extractMulticolorDiscSilhouette(px, size, opaqueCount, bgFill, fgTint);
            rawBmp.setPixels(discPx, 0, size, 0, 0, size, size);
            return rawBmp;
        }

        if (hasClearTransparency && !hasBadgePlate) {
            for (int i = 0; i < total; i++) {
                int a = Color.alpha(px[i]);
                px[i] = (a >= 20) ? Color.argb(a, tintR, tintG, tintB) : Color.TRANSPARENT;
            }
            rawBmp.setPixels(px, 0, size, 0, 0, size, size);
            return rawBmp;
        }

        // Determine background reference color: prefer uniform perimeter ring when available
        int refR = refDomR, refG = refDomG, refB = refDomB, refLum = refDomLum;
        int[] edgeSample = samplePerimeterBackgroundColor(px, size);
        if (edgeSample != null) {
            refR = edgeSample[0];
            refG = edgeSample[1];
            refB = edgeSample[2];
            refLum = (refR * 299 + refG * 587 + refB * 114) / 1000;
        }

        int[] outPx = new int[total];
        int extractedVisible = 0;
        int threshold = hasBadgePlate ? 11 : 8;
        for (int i = 0; i < total; i++) {
            int c = px[i];
            int a = Color.alpha(c);
            if (a < 24) {
                outPx[i] = Color.TRANSPARENT;
                continue;
            }
            int r = Color.red(c);
            int g = Color.green(c);
            int b = Color.blue(c);
            int lum = (r * 299 + g * 587 + b * 114) / 1000;
            int dLum = Math.abs(lum - refLum);
            int dChan = Math.max(Math.abs(r - refR), Math.max(Math.abs(g - refG), Math.abs(b - refB)));
            int dist = Math.max(dLum, (dChan * 3) >> 2);
            int outA = Math.min(255, Math.max(0, (dist - threshold) * 6));
            if (outA > 14) {
                int finalA = Math.min(a, outA);
                outPx[i] = Color.argb(finalA, tintR, tintG, tintB);
                if (finalA >= 40) extractedVisible++;
            } else {
                outPx[i] = Color.TRANSPARENT;
            }
        }

        // Guard against completely empty extraction while preserving thin glyphs (e.g. Calculator + - × =)
        int minExpected = hasClearTransparency
                ? Math.max(24, Math.round(opaqueCount * 0.006f))
                : Math.max(64, Math.round(opaqueCount * 0.015f));
        if (extractedVisible < minExpected) {
            renderPositiveDuotoneArtwork(px, outPx, size, bgFill, fgTint);
        }

        rawBmp.setPixels(outPx, 0, size, 0, 0, size, size);
        return rawBmp;
    }

    /**
     * Checks whether the outermost opaque boundary ring of a cutout icon shares a single uniform
     * plate color (true for boxed/circular plates like Calculator/Camera/Brave, false for multi-tone
     * foreground silhouettes like Messages).
     */
    private static boolean isOpaqueBoundaryUniform(
            int[] px, int size, int refR, int refG, int refB, int maxColorDiff, float minMatchRatio) {
        int total = 0;
        int matching = 0;
        int[] dx = {-1, 1, 0, 0};
        int[] dy = {0, 0, -1, 1};
        for (int y = 2; y < size - 2; y += 2) {
            int row = y * size;
            for (int x = 2; x < size - 2; x += 2) {
                int c = px[row + x];
                if (Color.alpha(c) < 160) continue;
                boolean isBoundary = false;
                for (int k = 0; k < 4; k++) {
                    if (Color.alpha(px[(y + dy[k] * 2) * size + (x + dx[k] * 2)]) < 40) {
                        isBoundary = true;
                        break;
                    }
                }
                if (!isBoundary) continue;
                total++;
                int diff = Math.abs(Color.red(c) - refR)
                        + Math.abs(Color.green(c) - refG)
                        + Math.abs(Color.blue(c) - refB);
                if (diff <= maxColorDiff) {
                    matching++;
                }
            }
        }
        return total >= 12 && matching >= (total * minMatchRatio);
    }

    /**
     * Preserves recognizable inner rings/segments on multicolor circular badges (e.g., Chrome, games)
     * instead of collapsing the entire disc into a solid featureless circle.
     */
    private static int[] extractMulticolorDiscSilhouette(
            int[] px, int size, int opaqueCount, int bgFill, int fgTint) {
        final int tintR = Color.red(fgTint);
        final int tintG = Color.green(fgTint);
        final int tintB = Color.blue(fgTint);
        int[] outPx = new int[px.length];
        int whiteDividers = 0;
        for (int c : px) {
            if (Color.alpha(c) >= 140) {
                int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
                int maxC = Math.max(r, Math.max(g, b));
                int minC = Math.min(r, Math.min(g, b));
                int lum = (r * 299 + g * 587 + b * 114) / 1000;
                if (lum >= 198 && (maxC - minC) <= 44) {
                    whiteDividers++;
                }
            }
        }
        // Icons with neutral bright dividers (e.g., Chrome white ring): carve crisp transparent gaps
        if (whiteDividers >= Math.max(40, Math.round(opaqueCount * 0.020f))
                && whiteDividers <= Math.round(opaqueCount * 0.48f)) {
            int step = 2;
            for (int y = step; y < size - step; y++) {
                int row = y * size;
                for (int x = step; x < size - step; x++) {
                    int idx = row + x;
                    int c = px[idx];
                    int a = Color.alpha(c);
                    if (a < 24) {
                        outPx[idx] = Color.TRANSPARENT;
                        continue;
                    }
                    int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
                    int maxC = Math.max(r, Math.max(g, b));
                    int minC = Math.min(r, Math.min(g, b));
                    int lum = (r * 299 + g * 587 + b * 114) / 1000;
                    if (lum >= 198 && (maxC - minC) <= 44) {
                        outPx[idx] = Color.TRANSPARENT;
                        continue;
                    }
                    int cx = px[row + (x + step)];
                    int cy = px[(y + step) * size + x];
                    int dx = Color.alpha(cx) >= 80
                            ? Math.abs(r - Color.red(cx)) + Math.abs(g - Color.green(cx)) + Math.abs(b - Color.blue(cx))
                            : 0;
                    int dy = Color.alpha(cy) >= 80
                            ? Math.abs(r - Color.red(cy)) + Math.abs(g - Color.green(cy)) + Math.abs(b - Color.blue(cy))
                            : 0;
                    int edge = Math.max(dx, dy);
                    int outA = (edge > 58) ? 0 : a;
                    outPx[idx] = (outA > 0) ? Color.argb(Math.min(a, outA), tintR, tintG, tintB) : Color.TRANSPARENT;
                }
            }
            return outPx;
        }
        renderPositiveDuotoneArtwork(px, outPx, size, bgFill, fgTint);
        return outPx;
    }

    private static Bitmap renderSourceBitmapForSilhouette(
            Drawable src, int size, int pad, int cSize, boolean isAdaptiveFg) {
        Bitmap rawBmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas rc = new Canvas(rawBmp);
        if (Build.VERSION.SDK_INT >= 26 && src instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable aid = (AdaptiveIconDrawable) src;
            int extra = Math.round(cSize * 0.25f);
            Rect fullBounds = new Rect(pad - extra, pad - extra, size - pad + extra, size - pad + extra);
            Drawable bg = aid.getBackground();
            if (bg != null) {
                Drawable db = bg.mutate();
                Rect prevBg = db.copyBounds();
                db.setBounds(fullBounds);
                db.draw(rc);
                db.setBounds(prevBg);
            }
            Drawable fg = aid.getForeground();
            if (fg != null) {
                Drawable df = fg.mutate();
                Rect prevFg = df.copyBounds();
                df.setBounds(fullBounds);
                df.draw(rc);
                df.setBounds(prevFg);
            }
            return rawBmp;
        }
        Drawable d = src.mutate();
        Rect prev = d.copyBounds();
        if (isAdaptiveFg) {
            int extra = Math.round(cSize * 0.25f);
            d.setBounds(pad - extra, pad - extra, size - pad + extra, size - pad + extra);
        } else {
            int inset = pad + Math.round(cSize * 0.14f);
            d.setBounds(inset, inset, size - inset, size - inset);
        }
        d.draw(rc);
        d.setBounds(prev);
        return rawBmp;
    }

    /**
     * Distinguishes painted/photographic multi-color illustrations (games, character portraits)
     * from simple flat/geometric logos so they route cleanly to smooth duotone rendering instead
     * of solid plate flood-fill or binary cutout crushing.
     */
    private static boolean isDetailedIllustration(int[] px, int size) {
        int[] buckets = new int[512];
        int sampled = 0;
        for (int y = 0; y < size; y += 2) {
            int row = y * size;
            for (int x = 0; x < size; x += 2) {
                int c = px[row + x];
                if (Color.alpha(c) < 120) continue;
                int b = ((Color.red(c) >> 5) << 6) | ((Color.green(c) >> 5) << 3) | (Color.blue(c) >> 5);
                buckets[b]++;
                sampled++;
            }
        }
        if (sampled < 64) return false;
        int minSig = Math.max(2, Math.round(sampled * 0.010f));
        int sigBuckets = 0;
        int top1 = 0, top2 = 0, top3 = 0, top4 = 0, top5 = 0;
        for (int cnt : buckets) {
            if (cnt >= minSig) sigBuckets++;
            if (cnt > top1) {
                top5 = top4; top4 = top3; top3 = top2; top2 = top1; top1 = cnt;
            } else if (cnt > top2) {
                top5 = top4; top4 = top3; top3 = top2; top2 = cnt;
            } else if (cnt > top3) {
                top5 = top4; top4 = top3; top3 = cnt;
            } else if (cnt > top4) {
                top5 = top4; top4 = cnt;
            } else if (cnt > top5) {
                top5 = cnt;
            }
        }
        float top5Share = (top1 + top2 + top3 + top4 + top5) / (float) sampled;
        return sigBuckets >= 11 && top5Share < 0.68f;
    }

    private static int countOpaquePixels(int[] px, int alphaThreshold) {
        int count = 0;
        for (int c : px) {
            if (Color.alpha(c) >= alphaThreshold) count++;
        }
        return count;
    }

    private static int countRegionOpaquePixels(int[] px, int size, float fracStart, float fracEnd, int alphaThreshold) {
        int x0 = Math.max(0, Math.round(size * fracStart));
        int x1 = Math.min(size - 1, Math.round(size * fracEnd));
        int count = 0;
        for (int y = x0; y <= x1; y++) {
            int row = y * size;
            for (int x = x0; x <= x1; x++) {
                if (Color.alpha(px[row + x]) >= alphaThreshold) count++;
            }
        }
        return count;
    }

    private static boolean hasDetailedAdaptiveBackground(Drawable bg) {
        if (bg == null) return false;
        if (bg instanceof ColorDrawable) return false;
        Bitmap bmp = null;
        try {
            int s = 32;
            bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Drawable d = bg.mutate();
            Rect prev = d.copyBounds();
            d.setBounds(0, 0, s, s);
            d.draw(c);
            d.setBounds(prev);
            int minLum = 255, maxLum = 0;
            int minR = 255, maxR = 0, minG = 255, maxG = 0, minB = 255, maxB = 0;
            for (int y = 4; y < s - 4; y += 2) {
                for (int x = 4; x < s - 4; x += 2) {
                    int px = bmp.getPixel(x, y);
                    int r = Color.red(px), g = Color.green(px), b = Color.blue(px);
                    int lum = (r * 299 + g * 587 + b * 114) / 1000;
                    if (lum < minLum) minLum = lum;
                    if (lum > maxLum) maxLum = lum;
                    if (r < minR) minR = r;
                    if (r > maxR) maxR = r;
                    if (g < minG) minG = g;
                    if (g > maxG) maxG = g;
                    if (b < minB) minB = b;
                    if (b > maxB) maxB = b;
                }
            }
            int chanRange = Math.max(maxR - minR, Math.max(maxG - minG, maxB - minB));
            return (maxLum - minLum) > 42 || chanRange > 48;
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (bmp != null) bmp.recycle();
        }
    }

    private static int[] samplePerimeterBackgroundColor(int[] px, int size) {
        int r0 = Math.round(size * 0.22f);
        int r1 = Math.round(size * 0.78f);
        long sr = 0, sg = 0, sb = 0;
        int count = 0;
        int[] samplesR = new int[64];
        int[] samplesG = new int[64];
        int[] samplesB = new int[64];

        for (int y = r0; y <= r1; y += Math.max(1, (r1 - r0) / 8)) {
            for (int x : new int[]{r0, r1}) {
                int c = px[y * size + x];
                if (Color.alpha(c) >= 200 && count < samplesR.length) {
                    int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
                    samplesR[count] = r;
                    samplesG[count] = g;
                    samplesB[count] = b;
                    sr += r; sg += g; sb += b;
                    count++;
                }
            }
        }
        for (int x = r0; x <= r1; x += Math.max(1, (r1 - r0) / 8)) {
            for (int y : new int[]{r0, r1}) {
                int c = px[y * size + x];
                if (Color.alpha(c) >= 200 && count < samplesR.length) {
                    int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
                    samplesR[count] = r;
                    samplesG[count] = g;
                    samplesB[count] = b;
                    sr += r; sg += g; sb += b;
                    count++;
                }
            }
        }
        if (count < 8) return null;
        int ar = (int) (sr / count), ag = (int) (sg / count), ab = (int) (sb / count);
        int consistent = 0;
        for (int i = 0; i < count; i++) {
            int diff = Math.abs(samplesR[i] - ar) + Math.abs(samplesG[i] - ag) + Math.abs(samplesB[i] - ab);
            if (diff <= 64) consistent++;
        }
        return (consistent >= count * 0.65f) ? new int[]{ar, ag, ab} : null;
    }

    /**
     * Converts detailed multi-color artwork (games, portraits, badges) into a natural positive
     * Material You monochrome duotone using the theme's dark shadow and bright highlight colors,
     * keeping shadows dark and highlights bright without inverted X-ray edge glow.
     */
    private static void renderPositiveDuotoneArtwork(
            int[] srcPx, int[] outPx, int size, int bgFill, int fgTint) {
        final int total = size * size;
        final float[] lumArr = new float[total];
        final float[] smooth = new float[total];
        final int[] alpha = new int[total];

        for (int i = 0; i < total; i++) {
            int c = srcPx[i];
            int a = Color.alpha(c);
            alpha[i] = a;
            if (a >= 24) {
                int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
                lumArr[i] = (r * 299f + g * 587f + b * 114f) / 1000f;
            }
        }

        // Light 3x3 smoothing suppresses dither noise without washing out detail
        for (int y = 0; y < size; y++) {
            int row = y * size;
            for (int x = 0; x < size; x++) {
                int idx = row + x;
                if (alpha[idx] < 24) {
                    smooth[idx] = 0f;
                    continue;
                }
                float wSum = 0f;
                float vSum = 0f;
                for (int dy = -1; dy <= 1; dy++) {
                    int yy = y + dy;
                    if (yy < 0 || yy >= size) continue;
                    int yRow = yy * size;
                    for (int dx = -1; dx <= 1; dx++) {
                        int xx = x + dx;
                        if (xx < 0 || xx >= size) continue;
                        int nIdx = yRow + xx;
                        if (alpha[nIdx] < 24) continue;
                        float w = (dx == 0 && dy == 0) ? 6f : ((dx == 0 || dy == 0) ? 2f : 1f);
                        wSum += w;
                        vSum += w * lumArr[nIdx];
                    }
                }
                smooth[idx] = (wSum > 0f) ? (vSum / wSum) : lumArr[idx];
            }
        }

        final float half = size * 0.5f;
        final float innerMaxSq = (size * 0.45f) * (size * 0.45f);
        final int[] hist = new int[256];
        int sampled = 0;
        for (int y = 0; y < size; y++) {
            float dy = y - half;
            int row = y * size;
            for (int x = 0; x < size; x++) {
                int idx = row + x;
                if (alpha[idx] < 64) continue;
                float dx = x - half;
                if (dx * dx + dy * dy > innerMaxSq) continue;
                int bin = Math.max(0, Math.min(255, Math.round(smooth[idx])));
                hist[bin]++;
                sampled++;
            }
        }

        int p05 = 12, p95 = 242;
        if (sampled >= 32) {
            int lowTarget = Math.max(1, Math.round(sampled * 0.05f));
            int highTarget = Math.max(lowTarget + 1, Math.round(sampled * 0.95f));
            int acc = 0;
            boolean foundLow = false;
            for (int b = 0; b < 256; b++) {
                acc += hist[b];
                if (!foundLow && acc >= lowTarget) {
                    p05 = b;
                    foundLow = true;
                }
                if (acc >= highTarget) {
                    p95 = b;
                    break;
                }
            }
        }

        // Order palette strictly darker -> lighter so photos and game art stay positive, never X-ray inverted
        float bgLum = (Color.red(bgFill) * 299f + Color.green(bgFill) * 587f + Color.blue(bgFill) * 114f) / 1000f;
        float fgLum = (Color.red(fgTint) * 299f + Color.green(fgTint) * 587f + Color.blue(fgTint) * 114f) / 1000f;
        int darkTone = (bgLum <= fgLum) ? bgFill : fgTint;
        int lightTone = (bgLum <= fgLum) ? fgTint : bgFill;

        int shR = Math.round(Color.red(darkTone) * 0.68f);
        int shG = Math.round(Color.green(darkTone) * 0.68f);
        int shB = Math.round(Color.blue(darkTone) * 0.68f);
        int hiR = Math.min(255, Math.round(Color.red(lightTone) * 0.88f + 255f * 0.12f));
        int hiG = Math.min(255, Math.round(Color.green(lightTone) * 0.88f + 255f * 0.12f));
        int hiB = Math.min(255, Math.round(Color.blue(lightTone) * 0.88f + 255f * 0.12f));

        float span = p95 - p05;
        for (int i = 0; i < total; i++) {
            int a = alpha[i];
            if (a < 24) {
                outPx[i] = Color.TRANSPARENT;
                continue;
            }
            float norm = (span < 16f)
                    ? 0.62f
                    : Math.max(0f, Math.min(1f, (smooth[i] - p05) / Math.max(40f, span)));
            float toneT = norm * norm * (3f - 2f * norm);
            int r = Math.max(0, Math.min(255, Math.round(shR + (hiR - shR) * toneT)));
            int g = Math.max(0, Math.min(255, Math.round(shG + (hiG - shG) * toneT)));
            int b = Math.max(0, Math.min(255, Math.round(shB + (hiB - shB) * toneT)));
            outPx[i] = Color.argb(a, r, g, b);
        }
    }

    private static Bitmap createNormalizedShapeBitmap(Drawable raw, int shapeMode, int customRoundnessPct) {
        final int size = OUTPUT_SIZE_PX;
        final int pad = CIRCLE_PADDING_PX;
        final int cSize = size - (2 * pad);
        final float center = size * 0.5f;

        Bitmap contentBmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas contentCanvas = new Canvas(contentBmp);

        if (Build.VERSION.SDK_INT >= 26 && raw instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable aid = (AdaptiveIconDrawable) raw;
            Drawable bg = aid.getBackground();
            Drawable fg = aid.getForeground();
            if (bg != null || fg != null) {
                int extra = Math.round(cSize * 0.25f);
                Rect layerBounds = new Rect(pad - extra, pad - extra, size - pad + extra, size - pad + extra);
                if (bg != null) {
                    Rect prevBg = bg.copyBounds();
                    bg.setBounds(layerBounds);
                    bg.draw(contentCanvas);
                    bg.setBounds(prevBg);
                } else {
                    contentCanvas.drawColor(Color.WHITE);
                }
                if (fg != null) {
                    Rect prevFg = fg.copyBounds();
                    fg.setBounds(layerBounds);
                    fg.draw(contentCanvas);
                    fg.setBounds(prevFg);
                }
                Bitmap masked = clipBitmapToShape(contentBmp, size, pad, shapeMode, customRoundnessPct);
                contentBmp.recycle();
                return masked;
            }
        }

        Bitmap sample = rasterizeSample(raw, SAMPLE_SIZE_PX);
        drawNormalizedLegacyIcon(sample, contentCanvas, size, pad, cSize, center);
        sample.recycle();

        Bitmap masked = clipBitmapToShape(contentBmp, size, pad, shapeMode, customRoundnessPct);
        contentBmp.recycle();
        return masked;
    }

    public static Bitmap clipBitmapToShape(Bitmap src, int size, int pad, int shapeMode) {
        return clipBitmapToShape(src, size, pad, shapeMode, 100);
    }

    public static Bitmap clipBitmapToShape(Bitmap src, int size, int pad, int shapeMode, int customRoundnessPct) {
        float center = size * 0.5f;
        float radius = (size - 2 * pad) * 0.5f;
        if (shapeMode == SHAPE_CIRCLE || (shapeMode == SHAPE_CUSTOM && customRoundnessPct >= 99)) {
            return clipBitmapToCircle(src, size, center, radius);
        }
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas outCanvas = new Canvas(out);
        Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        shapePaint.setShader(new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        Path path = buildShapePath(pad, size - pad, shapeMode, customRoundnessPct);
        outCanvas.drawPath(path, shapePaint);
        return out;
    }

    public static Path buildShapePath(float min, float max, int shapeMode) {
        return buildShapePath(min, max, shapeMode, 100);
    }

    public static Path buildShapePath(float min, float max, int shapeMode, int customRoundnessPct) {
        Path p = new Path();
        float span = max - min;
        float cx = (min + max) * 0.5f;
        float cy = (min + max) * 0.5f;
        if (shapeMode == SHAPE_CUSTOM) {
            int clampedPct = Math.max(8, Math.min(100, customRoundnessPct));
            if (clampedPct >= 99) {
                p.addCircle(cx, cy, span * 0.5f, Path.Direction.CW);
            } else {
                float r = span * (clampedPct / 100f) * 0.5f;
                p.addRoundRect(new RectF(min, min, max, max), r, r, Path.Direction.CW);
            }
        } else if (shapeMode == SHAPE_ROUNDED_SQUARE) {
            float r = span * 0.24f;
            p.addRoundRect(new RectF(min, min, max, max), r, r, Path.Direction.CW);
        } else if (shapeMode == SHAPE_TEARDROP) {
            float bigR = span * 0.5f;
            float tipR = span * 0.14f;
            float[] radii = {bigR, bigR, bigR, bigR, tipR, tipR, bigR, bigR};
            p.addRoundRect(new RectF(min, min, max, max), radii, Path.Direction.CW);
        } else if (shapeMode == SHAPE_SQUIRCLE) {
            // Smooth superellipse / squircle approximation (n ~ 4.2)
            float half = span * 0.5f;
            int steps = 64;
            for (int i = 0; i <= steps; i++) {
                double theta = (2.0 * Math.PI * i) / steps;
                double cosT = Math.cos(theta);
                double sinT = Math.sin(theta);
                double exp = 0.48; // ~2/4.2 squircle fullness
                float x = cx + (float) (Math.signum(cosT) * Math.pow(Math.abs(cosT), exp) * half);
                float y = cy + (float) (Math.signum(sinT) * Math.pow(Math.abs(sinT), exp) * half);
                if (i == 0) p.moveTo(x, y);
                else p.lineTo(x, y);
            }
            p.close();
        } else {
            p.addCircle(cx, cy, span * 0.5f, Path.Direction.CW);
        }
        return p;
    }

    private static Bitmap rasterizeSample(Drawable raw, int sampleSize) {
        Bitmap sample = Bitmap.createBitmap(sampleSize, sampleSize, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(sample);

        int iw = raw.getIntrinsicWidth();
        int ih = raw.getIntrinsicHeight();
        int left = 0;
        int top = 0;
        int right = sampleSize;
        int bottom = sampleSize;
        if (iw > 0 && ih > 0 && iw != ih) {
            float scale = Math.min((float) sampleSize / iw, (float) sampleSize / ih);
            int dw = Math.max(1, Math.round(iw * scale));
            int dh = Math.max(1, Math.round(ih * scale));
            left = (sampleSize - dw) / 2;
            top = (sampleSize - dh) / 2;
            right = left + dw;
            bottom = top + dh;
        }

        Rect prev = raw.copyBounds();
        raw.setBounds(left, top, right, bottom);
        raw.draw(c);
        raw.setBounds(prev);
        return sample;
    }

    private static void drawNormalizedLegacyIcon(
            Bitmap sample,
            Canvas dest,
            int destSize,
            int pad,
            int cSize,
            float center) {
        final int w = sample.getWidth();
        final int h = sample.getHeight();
        int[] pixels = new int[w * h];
        sample.getPixels(pixels, 0, w, 0, 0, w, h);

        int minX = w, minY = h, maxX = -1, maxY = -1;
        long lumSum = 0;
        int opaqueCount = 0;

        for (int y = 0; y < h; y++) {
            int rowOff = y * w;
            for (int x = 0; x < w; x++) {
                int px = pixels[rowOff + x];
                int a = Color.alpha(px);
                if (a > 20) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                    if (a > 160) {
                        opaqueCount++;
                        lumSum += (Color.red(px) * 299L + Color.green(px) * 587L + Color.blue(px) * 114L) / 1000L;
                    }
                }
            }
        }

        if (maxX < minX || maxY < minY || opaqueCount == 0) {
            dest.drawColor(Color.WHITE);
            return;
        }

        int boxW = maxX - minX + 1;
        int boxH = maxY - minY + 1;
        float bcx = (minX + maxX) * 0.5f;
        float bcy = (minY + maxY) * 0.5f;
        float halfSpan = Math.max(boxW, boxH) * 0.5f;

        // Inspect corner patches outside inscribed circle & perimeter ring inside bounding box
        int cornerSamples = 0;
        int cornerOpaque = 0;
        int ringSamples = 0;
        int ringOpaque = 0;

        for (int y = minY; y <= maxY; y++) {
            int rowOff = y * w;
            float ny = (y - bcy) / halfSpan;
            float ay = Math.abs(ny);
            for (int x = minX; x <= maxX; x++) {
                float nx = (x - bcx) / halfSpan;
                float ax = Math.abs(nx);
                int a = Color.alpha(pixels[rowOff + x]);

                if (ax >= 0.70f && ax <= 0.90f && ay >= 0.70f && ay <= 0.90f) {
                    cornerSamples++;
                    if (a > 150) cornerOpaque++;
                }

                float r = (float) Math.hypot(nx, ny);
                if (r >= 0.80f && r <= 0.94f) {
                    ringSamples++;
                    if (a > 150) ringOpaque++;
                }
            }
        }

        float cornerRatio = cornerSamples > 0 ? (float) cornerOpaque / cornerSamples : 0f;
        float ringRatio = ringSamples > 0 ? (float) ringOpaque / ringSamples : 0f;
        float aspect = (float) boxW / Math.max(1, boxH);

        Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        Rect srcRect = new Rect(minX, minY, maxX + 1, maxY + 1);

        if (cornerRatio >= 0.35f) {
            // Square or rounded-square icon (e.g., Harman, Free Fire, Poppy Playtime, Link to Windows)
            Integer uniformEdgeColor = detectUniformEdgeColor(pixels, w, minX, minY, maxX, maxY);
            if (uniformEdgeColor != null) {
                dest.drawColor(uniformEdgeColor);
                float artSize = cSize * 0.80f;
                float halfArt = artSize * 0.5f;
                float artW = halfArt * (boxW >= boxH ? 2f : 2f * aspect);
                float artH = halfArt * (boxH >= boxW ? 2f : 2f / Math.max(0.1f, aspect));
                RectF dstRect = new RectF(center - artW * 0.5f, center - artH * 0.5f, center + artW * 0.5f, center + artH * 0.5f);
                dest.drawBitmap(sample, srcRect, dstRect, bmpPaint);
            } else {
                // Full-bleed artwork square -> expand slightly (1.03x) so inscribed circle cuts cleanly inside rounded corners
                float bleed = cSize * 0.015f;
                RectF dstRect = new RectF(pad - bleed, pad - bleed, destSize - pad + bleed, destSize - pad + bleed);
                dest.drawBitmap(sample, srcRect, dstRect, bmpPaint);
            }
        } else if (ringRatio >= 0.82f && aspect >= 0.85f && aspect <= 1.18f) {
            // Already circular icon -> fit cleanly to exact standard circle size
            RectF dstRect = new RectF(pad, pad, destSize - pad, destSize - pad);
            dest.drawBitmap(sample, srcRect, dstRect, bmpPaint);
        } else {
            // Irregular transparent cutout silhouette -> place centered on a Pixel adaptive circle plate
            long avgLum = lumSum / opaqueCount;
            dest.drawColor(avgLum > 225 ? 0xFFECEFF1 : Color.WHITE);

            float maxInner = cSize * 0.68f;
            float scale = Math.min(maxInner / boxW, maxInner / boxH);
            float drawW = boxW * scale;
            float drawH = boxH * scale;
            RectF dstRect = new RectF(
                    center - drawW * 0.5f,
                    center - drawH * 0.5f,
                    center + drawW * 0.5f,
                    center + drawH * 0.5f
            );
            dest.drawBitmap(sample, srcRect, dstRect, bmpPaint);
        }
    }

    private static Integer detectUniformEdgeColor(int[] pixels, int stride, int minX, int minY, int maxX, int maxY) {
        int bw = maxX - minX + 1;
        int bh = maxY - minY + 1;
        if (bw < 16 || bh < 16) return null;

        int insetX = Math.max(2, bw / 14);
        int insetY = Math.max(2, bh / 14);
        int midX = (minX + maxX) / 2;
        int midY = (minY + maxY) / 2;

        int[] probeColors = {
                pixels[(minY + insetY) * stride + midX],
                pixels[(maxY - insetY) * stride + midX],
                pixels[midY * stride + (minX + insetX)],
                pixels[midY * stride + (maxX - insetX)]
        };

        int sumR = 0, sumG = 0, sumB = 0;
        for (int c : probeColors) {
            if (Color.alpha(c) < 220) return null;
            sumR += Color.red(c);
            sumG += Color.green(c);
            sumB += Color.blue(c);
        }
        int avgR = sumR / 4;
        int avgG = sumG / 4;
        int avgB = sumB / 4;

        for (int c : probeColors) {
            int diff = Math.abs(Color.red(c) - avgR) + Math.abs(Color.green(c) - avgG) + Math.abs(Color.blue(c) - avgB);
            if (diff > 36) return null;
        }
        return Color.rgb(avgR, avgG, avgB);
    }

    private static Bitmap clipBitmapToCircle(Bitmap src, int size, float center, float radius) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas outCanvas = new Canvas(out);
        Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        circlePaint.setShader(new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        outCanvas.drawCircle(center, center, radius, circlePaint);
        return out;
    }

    public static final class AdaptiveLaunchLayers {
        public final Bitmap bgBitmap;
        public final int bgColor;
        public final Bitmap fgBitmap;
        public final boolean isAdaptive;

        AdaptiveLaunchLayers(Bitmap bgBitmap, int bgColor, Bitmap fgBitmap, boolean isAdaptive) {
            this.bgBitmap = bgBitmap;
            this.bgColor = bgColor;
            this.fgBitmap = fgBitmap;
            this.isAdaptive = isAdaptive;
        }
    }

    private static final LruCache<String, AdaptiveLaunchLayers> LAUNCH_LAYER_CACHE = new LruCache<>(48);

    public static void prewarmLaunchLayers(final Context context, final java.util.List<AppInfo> apps, final int rasterPx) {
        if (context == null || apps == null || apps.isEmpty()) return;
        final java.util.List<AppInfo> snapshot = new java.util.ArrayList<>(apps);
        new Thread(new Runnable() {
            @Override
            public void run() {
                int count = 0;
                for (AppInfo a : snapshot) {
                    if (a == null || a.packageName.isEmpty()) continue;
                    extractAdaptiveLaunchLayers(context, a.packageName, a.activityName, a.icon, a.splashAccentColor, rasterPx);
                    if (++count >= 24) break;
                }
            }
        }, "LaunchLayerWarmup").start();
    }

    public static int extractSplashTintColor(Drawable raw) {
        if (raw == null) return Color.TRANSPARENT;
        try {
            if (Build.VERSION.SDK_INT >= 26 && raw instanceof AdaptiveIconDrawable) {
                AdaptiveIconDrawable aid = (AdaptiveIconDrawable) raw;
                Drawable bg = aid.getBackground();
                if (bg instanceof ColorDrawable) {
                    int c = ((ColorDrawable) bg).getColor();
                    if (Color.alpha(c) >= 128) return c;
                }
                int sampledBg = sampleDrawableDominantColor(bg, true);
                if (Color.alpha(sampledBg) >= 128) return sampledBg;
                return sampleDrawableDominantColor(raw, false);
            }
            return sampleDrawableDominantColor(raw, true);
        } catch (Throwable ignored) {
            return Color.TRANSPARENT;
        }
    }

    public static AdaptiveLaunchLayers extractAdaptiveLaunchLayers(
            Context context,
            String packageName,
            String activityName,
            Drawable fallbackIcon,
            int precomputedAccent,
            int sizePx) {
        final int targetPx = Math.max(96, sizePx);
        final String pkg = packageName != null ? packageName : "";
        final String act = activityName != null ? activityName : "";
        final String cacheKey = (!pkg.isEmpty()) ? (pkg + "/" + act + "@" + targetPx) : "";

        if (!cacheKey.isEmpty()) {
            AdaptiveLaunchLayers cached = LAUNCH_LAYER_CACHE.get(cacheKey);
            if (cached != null
                    && cached.fgBitmap != null && !cached.fgBitmap.isRecycled()
                    && (cached.bgBitmap == null || !cached.bgBitmap.isRecycled())) {
                return cached;
            }
        }

        Drawable raw = null;
        if (context != null && !pkg.isEmpty()) {
            try {
                PackageManager pm = context.getPackageManager();
                if (!act.isEmpty()) {
                    raw = pm.getActivityIcon(new ComponentName(pkg, act));
                }
                if (raw == null) {
                    raw = pm.getApplicationIcon(pkg);
                }
            } catch (Throwable ignored) {}
        }
        if (raw == null) {
            raw = fallbackIcon;
        }

        AdaptiveLaunchLayers result = null;
        if (Build.VERSION.SDK_INT >= 26 && raw instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable aid = (AdaptiveIconDrawable) raw;
            Drawable bg = aid.getBackground();
            Drawable fg = aid.getForeground();
            int bgColor = Color.alpha(precomputedAccent) >= 128 ? precomputedAccent : extractSplashTintColor(raw);

            Bitmap bgBitmap = null;
            boolean bgIsComplexArtwork = false;
            if (bg != null && !(bg instanceof ColorDrawable)) {
                try {
                    bgBitmap = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888);
                    Canvas bc = new Canvas(bgBitmap);
                    int extra = Math.round(targetPx * 0.25f);
                    Rect prev = bg.copyBounds();
                    bg.setBounds(-extra, -extra, targetPx + extra, targetPx + extra);
                    bg.draw(bc);
                    bg.setBounds(prev);
                    Integer uniform = detectUniformBitmapColor(bgBitmap, 72);
                    if (uniform != null) {
                        bgColor = uniform;
                    } else {
                        // High-contrast multi-color artwork in background (e.g. Chrome wheel): don't stretch across portrait card
                        bgIsComplexArtwork = true;
                    }
                    bgBitmap.recycle();
                    bgBitmap = null;
                } catch (Throwable ignored) {
                    if (bgBitmap != null) {
                        bgBitmap.recycle();
                        bgBitmap = null;
                    }
                }
            }

            Bitmap fgBitmap = null;
            if (!bgIsComplexArtwork && fg != null) {
                try {
                    int fgSize = Math.max(targetPx, Math.round(targetPx * 1.5f));
                    fgBitmap = Bitmap.createBitmap(fgSize, fgSize, Bitmap.Config.ARGB_8888);
                    Canvas fc = new Canvas(fgBitmap);
                    Rect prev = fg.copyBounds();
                    fg.setBounds(0, 0, fgSize, fgSize);
                    fg.draw(fc);
                    fg.setBounds(prev);
                } catch (Throwable ignored) {
                    if (fgBitmap != null) {
                        fgBitmap.recycle();
                        fgBitmap = null;
                    }
                }
            }

            if (fgBitmap == null) {
                if (bgIsComplexArtwork) {
                    bgColor = Color.TRANSPARENT;
                }
                Bitmap full = rasterizeDrawableSafe(fallbackIcon != null ? fallbackIcon : raw, targetPx);
                result = new AdaptiveLaunchLayers(null, bgColor, full, false);
            } else {
                result = new AdaptiveLaunchLayers(null, bgColor, fgBitmap, true);
            }
        }

        if (result == null) {
            Drawable src = fallbackIcon != null ? fallbackIcon : raw;
            int tint = Color.alpha(precomputedAccent) >= 128 ? precomputedAccent : extractSplashTintColor(src);
            Bitmap fg = rasterizeDrawableSafe(src, targetPx);
            result = new AdaptiveLaunchLayers(null, tint, fg, false);
        }

        if (!cacheKey.isEmpty() && result.fgBitmap != null) {
            LAUNCH_LAYER_CACHE.put(cacheKey, result);
        }
        return result;
    }

    private static Bitmap rasterizeDrawableSafe(Drawable d, int sizePx) {
        if (d == null || sizePx <= 0) return null;
        if (d instanceof BitmapDrawable) {
            Bitmap b = ((BitmapDrawable) d).getBitmap();
            if (b != null && !b.isRecycled()) return b;
        }
        try {
            Bitmap bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Rect prev = d.copyBounds();
            d.setBounds(0, 0, sizePx, sizePx);
            d.draw(c);
            d.setBounds(prev);
            return bmp;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int sampleDrawableDominantColor(Drawable d, boolean preferEdge) {
        if (d == null) return Color.TRANSPARENT;
        Bitmap tiny = null;
        try {
            tiny = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(tiny);
            Rect prev = d.copyBounds();
            d.setBounds(0, 0, 16, 16);
            d.draw(c);
            d.setBounds(prev);

            long sumR = 0, sumG = 0, sumB = 0;
            int count = 0;
            for (int y = 1; y < 15; y += 2) {
                for (int x = 1; x < 15; x += 2) {
                    if (preferEdge && x > 4 && x < 11 && y > 4 && y < 11) continue;
                    int px = tiny.getPixel(x, y);
                    if (Color.alpha(px) >= 180) {
                        sumR += Color.red(px);
                        sumG += Color.green(px);
                        sumB += Color.blue(px);
                        count++;
                    }
                }
            }
            if (count == 0) {
                for (int y = 3; y < 13; y += 2) {
                    for (int x = 3; x < 13; x += 2) {
                        int px = tiny.getPixel(x, y);
                        if (Color.alpha(px) >= 160) {
                            sumR += Color.red(px);
                            sumG += Color.green(px);
                            sumB += Color.blue(px);
                            count++;
                        }
                    }
                }
            }
            return count > 0 ? Color.rgb((int) (sumR / count), (int) (sumG / count), (int) (sumB / count)) : Color.TRANSPARENT;
        } catch (Throwable ignored) {
            return Color.TRANSPARENT;
        } finally {
            if (tiny != null) tiny.recycle();
        }
    }

    private static Integer detectUniformBitmapColor(Bitmap bmp, int maxSpread) {
        if (bmp == null || bmp.getWidth() < 8 || bmp.getHeight() < 8) return null;
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int[] pts = {
                bmp.getPixel(w / 5, h / 5),
                bmp.getPixel(w / 2, h / 5),
                bmp.getPixel((4 * w) / 5, h / 5),
                bmp.getPixel(w / 5, h / 2),
                bmp.getPixel(w / 2, h / 2),
                bmp.getPixel((4 * w) / 5, h / 2),
                bmp.getPixel(w / 5, (4 * h) / 5),
                bmp.getPixel((4 * w) / 5, (4 * h) / 5)
        };
        int sr = 0, sg = 0, sb = 0;
        for (int c : pts) {
            if (Color.alpha(c) < 230) return null;
            sr += Color.red(c);
            sg += Color.green(c);
            sb += Color.blue(c);
        }
        int ar = sr / pts.length, ag = sg / pts.length, ab = sb / pts.length;
        for (int c : pts) {
            if (Math.abs(Color.red(c) - ar) + Math.abs(Color.green(c) - ag) + Math.abs(Color.blue(c) - ab) > maxSpread) {
                return null;
            }
        }
        return Color.rgb(ar, ag, ab);
    }
}
