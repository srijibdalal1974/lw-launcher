package com.custom.pixellauncher;

import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Optical iOS 26/27 "Liquid Glass" rendering engine for Android 12-17.
 * Provides hardware AGSL RuntimeShader thin-lens refraction (Android 13+/API 33+)
 * with color bending & bezel mirroring, localized backdrop capture for scrolling lists
 * and overlays, scroll/velocity light shifting, and automatic bright/dark luminance polarity flip.
 */
public final class LiquidGlassEngine {

    public interface InkPolarityListener {
        /**
         * @param isLightBackdrop true when pixels behind the lens are bright (flip icons/text to dark ink),
         *                        false when pixels behind the lens are dark (flip icons/text to crisp white).
         * @param luminance01     smoothed luminance in [0..1]
         */
        void onPolarityChanged(boolean isLightBackdrop, float luminance01);
    }

    public static final int ROLE_HOME_PILL = 0;       // Home Search pill, At a Glance chips, Dock bar
    public static final int ROLE_SCROLL_PILL = 1;     // Drawer Search pill, Widget Mode pill, Sticky header pill
    public static final int ROLE_POPUP_CARD = 2;      // Popup menu, Customization panel, Folder popup
    public static final int ROLE_SETTINGS_ROW = 3;    // HomeSettingsActivity cards, Widget showcase cards
    public static final int ROLE_DRAWER_SHEET = 4;    // Full drawer / picker / bottom sheet background

    private static final String LIQUID_GLASS_AGSL = ""
            + "uniform shader uBackdrop;\n"
            + "uniform float4 uSize;\n"         // (w, h, topR, botR)
            + "uniform float4 uLens;\n"         // (meniscusPx, bendPx, dispPx, frostBlurPx)
            + "uniform float4 uOptics;\n"       // (flipDark01, vibrancy, baseTintAlpha, mirrorMix)
            + "uniform float4 uLightRim;\n"     // (lightX, lightY, rimPx, specularAlpha)
            + "uniform float4 uAccent;\n"       // (r, g, b, centerOpacity)
            + "uniform float4 uTouch;\n"        // (touchX, touchY, touchGlow01, mergeTension01)
            + "float sdRoundBox(float2 pt, float2 hb, float tr, float br) {\n"
            + "    float r = (pt.y < 0.0) ? tr : br;\n"
            + "    r = clamp(r, 0.0, min(hb.x, hb.y));\n"
            + "    float2 q = abs(pt) - hb + float2(r);\n"
            + "    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;\n"
            + "}\n"
            + "half3 boostVibrancy(half3 c, float amount) {\n"
            + "    half luma = dot(c, half3(0.299, 0.587, 0.114));\n"
            + "    return clamp(mix(half3(luma), c, half(amount)), half3(0.0), half3(1.0));\n"
            + "}\n"
            + "half3 lwUnpremul(half4 p) {\n"
            + "    return (p.a > half(0.004)) ? (p.rgb / p.a) : half3(0.0);\n"
            + "}\n"
            + "half4 main(float2 fragCoord) {\n"
            + "    float2 halfSz = max(uSize.xy * 0.5, float2(2.0));\n"
            + "    float2 p = fragCoord - halfSz;\n"
            + "    float mergeBoost = clamp(uTouch.w, 0.0, 1.0);\n"
            + "    float effTr = min(min(halfSz.x, halfSz.y), uSize.z + mergeBoost * 8.0);\n"
            + "    float effBr = min(min(halfSz.x, halfSz.y), uSize.w + mergeBoost * 8.0);\n"
            + "    float d = sdRoundBox(p, halfSz, effTr, effBr);\n"
            + "    if (d > 0.85) {\n"
            + "        return half4(0.0);\n"
            + "    }\n"
            + "    float edgeAlpha = 1.0 - smoothstep(-0.75, 0.75, d);\n"
            + "    float eps = 1.35;\n"
            + "    float dx = sdRoundBox(p + float2(eps, 0.0), halfSz, effTr, effBr)\n"
            + "             - sdRoundBox(p - float2(eps, 0.0), halfSz, effTr, effBr);\n"
            + "    float dy = sdRoundBox(p + float2(0.0, eps), halfSz, effTr, effBr)\n"
            + "             - sdRoundBox(p - float2(0.0, eps), halfSz, effTr, effBr);\n"
            + "    float2 n = normalize(float2(dx, dy) + float2(1e-4, 1e-4));\n"
            + "    float meniscusSpan = max(6.0, min(uLens.x + mergeBoost * 6.0, min(halfSz.x, halfSz.y) * 0.94));\n"
            + "    float depth = clamp(-d / meniscusSpan, 0.0, 1.0);\n"
            + "    float meniscus = pow(1.0 - depth, 1.55);\n"
            + "    float outerEdge = pow(1.0 - depth, 2.65);\n"
            + "    float bend = (uLens.y + mergeBoost * 5.0) * meniscus;\n"
            + "    float disp = uLens.z * outerEdge;\n"
            + "    float domeZoom = 1.0 - 0.068 * (1.0 - meniscus * 0.62);\n"
            + "    float2 domeCoord = mix(halfSz + p * domeZoom, fragCoord, meniscus * 0.58);\n"
            + "    float2 primaryUv = domeCoord - n * bend;\n"
            + "    float blurR = max(0.5, uLens.w * (1.0 - 0.52 * meniscus));\n"
            + "    float r1 = blurR * 0.44;\n"
            + "    float r2 = blurR * 0.95;\n"
            + "    float d1 = r1 * 0.7071;\n"
            + "    float d2 = r2 * 0.7071;\n"
            + "    half3 glassRgb = lwUnpremul(uBackdrop.eval(primaryUv)) * half(0.14);\n"
            + "    glassRgb += lwUnpremul(uBackdrop.eval(primaryUv + float2(d1, d1))) * half(0.105);\n"
            + "    glassRgb += lwUnpremul(uBackdrop.eval(primaryUv + float2(-d1, d1))) * half(0.105);\n"
            + "    glassRgb += lwUnpremul(uBackdrop.eval(primaryUv + float2(d1, -d1))) * half(0.105);\n"
            + "    glassRgb += lwUnpremul(uBackdrop.eval(primaryUv + float2(-d1, -d1))) * half(0.105);\n"
            + "    glassRgb += lwUnpremul(uBackdrop.eval(primaryUv + float2(r2, 0.0))) * half(0.055);\n"
            + "    glassRgb += lwUnpremul(uBackdrop.eval(primaryUv - float2(r2, 0.0))) * half(0.055);\n"
            + "    glassRgb += lwUnpremul(uBackdrop.eval(primaryUv + float2(0.0, r2))) * half(0.055);\n"
            + "    glassRgb += lwUnpremul(uBackdrop.eval(primaryUv - float2(0.0, r2))) * half(0.055);\n"
            + "    glassRgb += lwUnpremul(uBackdrop.eval(primaryUv + float2(d2, d2))) * half(0.055);\n"
            + "    glassRgb += lwUnpremul(uBackdrop.eval(primaryUv + float2(-d2, d2))) * half(0.055);\n"
            + "    glassRgb += lwUnpremul(uBackdrop.eval(primaryUv + float2(d2, -d2))) * half(0.055);\n"
            + "    glassRgb += lwUnpremul(uBackdrop.eval(primaryUv + float2(-d2, -d2))) * half(0.055);\n"
            + "    if (disp > 0.12) {\n"
            + "        half rCh = lwUnpremul(uBackdrop.eval(primaryUv - n * disp)).r;\n"
            + "        half gCh = lwUnpremul(uBackdrop.eval(primaryUv - n * (disp * 0.18))).g;\n"
            + "        half bCh = lwUnpremul(uBackdrop.eval(primaryUv + n * disp)).b;\n"
            + "        float cMix = clamp(outerEdge * 0.88, 0.0, 0.88);\n"
            + "        glassRgb.r = mix(glassRgb.r, rCh, half(cMix));\n"
            + "        glassRgb.g = mix(glassRgb.g, gCh, half(cMix * 0.45));\n"
            + "        glassRgb.b = mix(glassRgb.b, bCh, half(cMix));\n"
            + "    }\n"
            + "    float mirrorW = uOptics.w * pow(meniscus, 1.35);\n"
            + "    if (mirrorW > 0.01) {\n"
            + "        float2 mirrorUv = fragCoord + n * (bend * 1.25);\n"
            + "        half3 mirrorSample = lwUnpremul(uBackdrop.eval(mirrorUv));\n"
            + "        glassRgb = mix(glassRgb, mirrorSample, half(mirrorW));\n"
            + "    }\n"
            + "    glassRgb = boostVibrancy(glassRgb, uOptics.y);\n"
            + "    glassRgb = clamp((glassRgb - half3(0.5)) * half(1.045) + half3(0.5), half3(0.0), half3(1.0));\n"
            + "    float flip = clamp(uOptics.x, 0.0, 1.0);\n"
            + "    half3 glazeDark = mix(half3(0.05, 0.08, 0.13), half3(uAccent.rgb * 0.24), half(0.16));\n"
            + "    half3 glazeBright = mix(half3(0.95, 0.97, 1.0), half3(uAccent.rgb), half(0.10));\n"
            + "    half3 glaze = mix(glazeDark, glazeBright, half(flip));\n"
            + "    float interiorTintAlpha = uOptics.z + (1.0 - flip) * 0.02;\n"
            + "    interiorTintAlpha *= (1.0 - 0.38 * meniscus);\n"
            + "    glassRgb = mix(glassRgb, glaze, half(clamp(interiorTintAlpha, 0.05, 0.42)));\n"
            + "    float2 lDir = normalize(uLightRim.xy + float2(1e-4, 1e-4));\n"
            + "    float lDot = clamp(dot(n, lDir), 0.0, 1.0);\n"
            + "    float cDot = clamp(dot(n, -lDir), 0.0, 1.0);\n"
            + "    float topCaustic = clamp(dot(float2(0.0, -1.0), normalize(p + float2(1e-4, 1e-4))), 0.0, 1.0);\n"
            + "    float directional = pow(lDot, 1.9) + 0.52 * pow(cDot, 2.2);\n"
            + "    float razorBand = 1.0 - smoothstep(0.0, uLightRim.z, -d);\n"
            + "    float innerThicknessBand = (1.0 - smoothstep(uLightRim.z * 0.7, uLightRim.z * 3.8, -d)) * smoothstep(0.0, uLightRim.z * 1.1, -d);\n"
            + "    float outerGlowBand = (1.0 - smoothstep(0.0, meniscusSpan * 0.52, -d)) * meniscus;\n"
            + "    float touchDist = length(fragCoord - uTouch.xy);\n"
            + "    float touchRadius = max(52.0, min(halfSz.x, halfSz.y) * 1.35);\n"
            + "    float touchField = exp(-(touchDist * touchDist) / (touchRadius * touchRadius)) * clamp(uTouch.z, 0.0, 1.0);\n"
            + "    float innerShadow = innerThicknessBand * (0.09 + 0.10 * cDot) * (1.0 - 0.45 * lDot);\n"
            + "    glassRgb *= half(1.0 - clamp(innerShadow, 0.0, 0.18));\n"
            + "    float specStrength = uLightRim.w * (0.14 + 0.88 * directional + 0.42 * touchField + 0.36 * mergeBoost);\n"
            + "    half3 specCol = mix(half3(1.0, 1.0, 1.0), half3(0.32, 0.40, 0.52), half(flip * 0.14));\n"
            + "    glassRgb = mix(glassRgb, specCol, half(clamp(razorBand * specStrength, 0.0, 0.78)));\n"
            + "    half3 headroom = half3(1.0) - glassRgb;\n"
            + "    glassRgb += headroom * half(outerGlowBand * (directional * 0.24 + topCaustic * 0.08 + touchField * 0.16 + mergeBoost * 0.14));\n"
            + "    glassRgb += headroom * half(touchField * 0.18);\n"
            + "    float outAlpha = edgeAlpha * mix(clamp(uAccent.w + 0.16 * meniscus, 0.50, 1.0), 1.0, 1.0 - smoothstep(0.0, meniscusSpan * 0.48, -d));\n"
            + "    return half4(glassRgb * half(outAlpha), half(outAlpha));\n"
            + "}\n";

    private static volatile BitmapShader cachedNoiseShader = null;
    private static volatile ColorFilter cachedSatFilterIos = null;
    private static volatile ColorFilter cachedSatFilterPixel = null;

    private static SensorManager gyroSensorManager = null;
    private static SensorEventListener gyroListener = null;
    private static volatile boolean gyroRegistered = false;
    private static volatile boolean hasGyroBaseline = false;
    private static float gyroBasePitch = 0f;
    private static float gyroBaseRoll = 0f;
    private static volatile float gyroShiftX = 0f;
    private static volatile float gyroShiftY = 0f;
    private static volatile long lastGyroNotifyMs = 0L;
    private static volatile float swipeLightBiasX = 0f;
    private static final int TAG_TOUCH_SPEC_SPRING = 0x7F0A1109;

    private static volatile boolean agslChecked = false;
    private static volatile boolean agslSupported = false;
    private static Class<?> clsRuntimeShader;
    private static java.lang.reflect.Constructor<?> ctorRuntimeShader;
    private static Method mSetFloatUniform4;
    private static Method mSetInputShader;

    private static final ExecutorService BACKDROP_EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private static volatile Bitmap cachedRawWallpaper = null;
    private static volatile Bitmap cachedSoftWallpaper = null;
    private static volatile String cachedWallpaperSig = "";
    private static volatile long lastWallpaperCheckMs = 0L;
    private static volatile boolean isLoadingWallpaper = false;
    private static volatile float wallpaperParallaxFraction = 0.5f;
    private static volatile boolean wallpaperParallaxEnabled = true;
    private static volatile float homeZoomFraction = 0f;
    private static volatile float globalLightDx = -0.68f;
    private static volatile float globalLightDy = -0.73f;

    private static final java.util.List<WeakReference<View>> OBSERVING_VIEWS = new java.util.ArrayList<>();

    private LiquidGlassEngine() {}

    public static boolean isAgslSupported() {
        if (agslChecked) return agslSupported;
        synchronized (LiquidGlassEngine.class) {
            if (agslChecked) return agslSupported;
            agslChecked = true;
            if (Build.VERSION.SDK_INT < 33) {
                agslSupported = false;
                return false;
            }
            try {
                clsRuntimeShader = Class.forName("android.graphics.RuntimeShader");
                ctorRuntimeShader = clsRuntimeShader.getConstructor(String.class);
                mSetFloatUniform4 = clsRuntimeShader.getMethod(
                        "setFloatUniform", String.class, float.class, float.class, float.class, float.class);
                mSetInputShader = clsRuntimeShader.getMethod("setInputShader", String.class, Shader.class);
                Object test = ctorRuntimeShader.newInstance(LIQUID_GLASS_AGSL);
                agslSupported = (test instanceof Shader);
            } catch (Throwable t) {
                android.util.Log.e("LGLens", "AGSL init failed", t);
                agslSupported = false;
            }
            return agslSupported;
        }
    }

    public static void registerWallpaperObserverView(View v) {
        if (v == null) return;
        synchronized (OBSERVING_VIEWS) {
            for (int i = OBSERVING_VIEWS.size() - 1; i >= 0; i--) {
                View existing = OBSERVING_VIEWS.get(i).get();
                if (existing == null || existing == v) {
                    OBSERVING_VIEWS.remove(i);
                }
            }
            OBSERVING_VIEWS.add(new WeakReference<>(v));
        }
    }

    private static void notifyObservers() {
        synchronized (OBSERVING_VIEWS) {
            for (int i = OBSERVING_VIEWS.size() - 1; i >= 0; i--) {
                View v = OBSERVING_VIEWS.get(i).get();
                if (v == null) {
                    OBSERVING_VIEWS.remove(i);
                } else {
                    v.invalidate();
                }
            }
        }
    }

    public static void invalidateWallpaperBackdrop() {
        cachedWallpaperSig = "";
        lastWallpaperCheckMs = 0L;
    }

    public static void setHomeMotionState(float parallax01, boolean parallaxEnabled, float zoomFraction, float velocityBiasX) {
        float clampedP = Math.max(0f, Math.min(1f, parallax01));
        float clampedZ = Math.max(0f, Math.min(1f, zoomFraction));
        boolean changed = Math.abs(wallpaperParallaxFraction - clampedP) > 0.002f
                || wallpaperParallaxEnabled != parallaxEnabled
                || Math.abs(homeZoomFraction - clampedZ) > 0.003f;
        wallpaperParallaxFraction = clampedP;
        wallpaperParallaxEnabled = parallaxEnabled;
        homeZoomFraction = clampedZ;

        // Subtle shift of diagonal directional catchlight as user swipes or tilts phone
        swipeLightBiasX = Math.max(-0.38f, Math.min(0.38f, velocityBiasX * 0.25f + (clampedP - 0.5f) * 0.28f));
        updateCombinedLightDirection();

        if (changed) {
            notifyObservers();
        }
    }

    private static void updateCombinedLightDirection() {
        float angleShift = Math.max(-0.55f, Math.min(0.55f, swipeLightBiasX + gyroShiftX));
        float baseAngle = (float) (-Math.PI * 0.75) + angleShift;
        globalLightDx = Math.max(-1f, Math.min(1f, (float) Math.cos(baseAngle)));
        globalLightDy = Math.max(-1f, Math.min(1f, (float) Math.sin(baseAngle) + gyroShiftY * 0.35f));
    }

    public static void startGyroscopeListening(Context context) {
        if (context == null || gyroRegistered) return;
        if (!LauncherTheme.isLiquidGlass(context)) return;
        try {
            SensorManager sm = (SensorManager) context.getApplicationContext().getSystemService(Context.SENSOR_SERVICE);
            if (sm == null) return;
            Sensor sensor = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
            if (sensor == null) {
                sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            }
            if (sensor == null) return;
            gyroSensorManager = sm;
            hasGyroBaseline = false;
            gyroListener = new SensorEventListener() {
                private final float[] rotMat = new float[9];
                private final float[] orient = new float[3];

                @Override
                public void onSensorChanged(SensorEvent event) {
                    if (event == null || event.values == null || event.values.length < 3) return;
                    long now = SystemClock.uptimeMillis();
                    if ((now - lastGyroNotifyMs) < 30L) return;
                    try {
                        SensorManager.getRotationMatrixFromVector(rotMat, event.values);
                        SensorManager.getOrientation(rotMat, orient);
                        float pitch = orient[1];
                        float roll = orient[2];
                        if (!hasGyroBaseline) {
                            hasGyroBaseline = true;
                            gyroBasePitch = pitch;
                            gyroBaseRoll = roll;
                            return;
                        }
                        float dp = Math.max(-0.45f, Math.min(0.45f, (pitch - gyroBasePitch) * 0.85f));
                        float dr = Math.max(-0.45f, Math.min(0.45f, (roll - gyroBaseRoll) * 0.85f));
                        gyroBasePitch += (pitch - gyroBasePitch) * 0.015f;
                        gyroBaseRoll += (roll - gyroBaseRoll) * 0.015f;
                        if (Math.abs(dr - gyroShiftX) > 0.015f || Math.abs(dp - gyroShiftY) > 0.015f) {
                            gyroShiftX = gyroShiftX * 0.65f + dr * 0.35f;
                            gyroShiftY = gyroShiftY * 0.65f + dp * 0.35f;
                            lastGyroNotifyMs = now;
                            updateCombinedLightDirection();
                            notifyObservers();
                        }
                    } catch (Throwable ignored) {}
                }

                @Override
                public void onAccuracyChanged(Sensor sensor, int accuracy) {}
            };
            gyroRegistered = sm.registerListener(gyroListener, sensor, SensorManager.SENSOR_DELAY_UI);
        } catch (Throwable ignored) {
            gyroRegistered = false;
        }
    }

    public static void stopGyroscopeListening(Context context) {
        if (!gyroRegistered) return;
        try {
            if (gyroSensorManager != null && gyroListener != null) {
                gyroSensorManager.unregisterListener(gyroListener);
            }
        } catch (Throwable ignored) {}
        gyroRegistered = false;
        hasGyroBaseline = false;
        gyroListener = null;
        gyroShiftX = 0f;
        gyroShiftY = 0f;
        updateCombinedLightDirection();
    }

    private static BitmapShader ensureNoiseShader() {
        BitmapShader cached = cachedNoiseShader;
        if (cached != null) return cached;
        synchronized (LiquidGlassEngine.class) {
            if (cachedNoiseShader != null) return cachedNoiseShader;
            final int s = 64;
            Bitmap bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            int[] px = new int[s * s];
            int seed = 0x51A9F3B1;
            for (int i = 0; i < px.length; i++) {
                seed ^= (seed << 13);
                seed ^= (seed >>> 17);
                seed ^= (seed << 5);
                int n1 = seed & 0xFF;
                int n2 = (seed >>> 8) & 0xFF;
                int v = (n1 + n2) >> 1;
                px[i] = Color.argb(255, v, v, v);
            }
            bmp.setPixels(px, 0, s, 0, 0, s, s);
            cachedNoiseShader = new BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            return cachedNoiseShader;
        }
    }

    private static ColorFilter getSaturationColorFilter(boolean isIos) {
        if (isIos) {
            if (cachedSatFilterIos == null) {
                ColorMatrix cm = new ColorMatrix();
                cm.setSaturation(1.34f);
                cachedSatFilterIos = new ColorMatrixColorFilter(cm);
            }
            return cachedSatFilterIos;
        }
        if (cachedSatFilterPixel == null) {
            ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(1.16f);
            cachedSatFilterPixel = new ColorMatrixColorFilter(cm);
        }
        return cachedSatFilterPixel;
    }

    private static Drawable unwrapGlassDrawable(Drawable bg) {
        if (bg instanceof OpticalGlassLensDrawable || bg instanceof PixelBlurSurfaceDrawable) {
            return bg;
        }
        if (bg instanceof LayerDrawable) {
            LayerDrawable ld = (LayerDrawable) bg;
            for (int i = ld.getNumberOfLayers() - 1; i >= 0; i--) {
                Drawable inner = unwrapGlassDrawable(ld.getDrawable(i));
                if (inner != null) return inner;
            }
        }
        return null;
    }

    public static void attachTouchSpecular(final View view) {
        if (view == null) return;
        view.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                Drawable glass = unwrapGlassDrawable(v.getBackground());
                if (glass == null) return false;
                int act = event.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
                    Object sp = v.getTag(TAG_TOUCH_SPEC_SPRING);
                    if (sp instanceof UiMotion.SpringHandle) {
                        ((UiMotion.SpringHandle) sp).cancel();
                        v.setTag(TAG_TOUCH_SPEC_SPRING, null);
                    }
                    setDrawableTouchPoint(glass, event.getX(), event.getY(), act == MotionEvent.ACTION_DOWN ? 1.0f : 0.85f);
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                    final float lx = event.getX();
                    final float ly = event.getY();
                    final Drawable targetGlass = glass;
                    UiMotion.SpringHandle handle = UiMotion.startSpring(
                            0.9f, 0f, 0f, 260f, 0.80f, 0.005f,
                            new UiMotion.SpringListener() {
                                @Override
                                public void onUpdate(float val) {
                                    setDrawableTouchPoint(targetGlass, lx, ly, Math.max(0f, val));
                                }

                                @Override
                                public void onEnd(boolean canceled) {
                                    v.setTag(TAG_TOUCH_SPEC_SPRING, null);
                                    if (!canceled) {
                                        setDrawableTouchPoint(targetGlass, lx, ly, 0f);
                                    }
                                }
                            });
                    v.setTag(TAG_TOUCH_SPEC_SPRING, handle);
                }
                return false;
            }
        });
    }

    public static void setViewMergeTension(View view, float tension01) {
        if (view == null) return;
        Drawable d = unwrapGlassDrawable(view.getBackground());
        if (d instanceof OpticalGlassLensDrawable) {
            ((OpticalGlassLensDrawable) d).setMergeTension(tension01);
        } else if (d instanceof PixelBlurSurfaceDrawable) {
            ((PixelBlurSurfaceDrawable) d).setMergeTension(tension01);
        }
    }

    private static void setDrawableTouchPoint(Drawable glass, float x, float y, float glow01) {
        if (glass instanceof OpticalGlassLensDrawable) {
            ((OpticalGlassLensDrawable) glass).setTouchSpecular(x, y, glow01);
        } else if (glass instanceof PixelBlurSurfaceDrawable) {
            ((PixelBlurSurfaceDrawable) glass).setTouchSpecular(x, y, glow01);
        }
    }

    public static void ensureWallpaperLoadedAsync(final Context context) {
        if (context == null) return;
        long now = SystemClock.uptimeMillis();
        final String curSig = resolveWallpaperSignature(context);
        if (cachedSoftWallpaper != null && !cachedSoftWallpaper.isRecycled()
                && curSig.equals(cachedWallpaperSig) && (now - lastWallpaperCheckMs) < 8000L) {
            return;
        }
        lastWallpaperCheckMs = now;
        if (isLoadingWallpaper) return;
        isLoadingWallpaper = true;
        final Context appCtx = context.getApplicationContext();
        BACKDROP_EXEC.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    DeviceWallpaperHelper.invalidateCache();
                    Bitmap thumb = DeviceWallpaperHelper.loadCurrentWallpaperThumbnail(appCtx, 420, 933);
                    if (thumb != null && !thumb.isRecycled()) {
                        Bitmap soft = softenBitmapFast(thumb, 2);
                        cachedRawWallpaper = thumb;
                        cachedSoftWallpaper = soft != null ? soft : thumb;
                        cachedWallpaperSig = curSig;
                        MAIN_HANDLER.post(new Runnable() {
                            @Override
                            public void run() {
                                notifyObservers();
                            }
                        });
                    }
                } catch (Throwable ignored) {
                } finally {
                    isLoadingWallpaper = false;
                }
            }
        });
    }

    public static Bitmap getSoftWallpaperBitmap(Context context) {
        if (context != null) {
            ensureWallpaperLoadedAsync(context);
        }
        Bitmap cached = cachedSoftWallpaper;
        if (cached != null && !cached.isRecycled()) {
            return cached;
        }
        if (context != null) {
            Bitmap quick = DeviceWallpaperHelper.getCachedCurrentThumb(context);
            if (quick != null && !quick.isRecycled()) {
                cachedRawWallpaper = quick;
                cachedSoftWallpaper = quick;
                return quick;
            }
        }
        return null;
    }

    private static String resolveWallpaperSignature(Context ctx) {
        try {
            WallpaperManager wm = WallpaperManager.getInstance(ctx);
            if (wm != null) {
                if (wm.getWallpaperInfo() != null && wm.getWallpaperInfo().getComponent() != null) {
                    return "live:" + wm.getWallpaperInfo().getComponent().flattenToShortString();
                }
                if (Build.VERSION.SDK_INT >= 24) {
                    return "id:" + wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM) + "|" + LauncherTheme.isNightMode(ctx);
                }
            }
        } catch (Throwable ignored) {}
        return "default|" + LauncherTheme.isNightMode(ctx);
    }

    private static Bitmap softenBitmapFast(Bitmap src, int radiusPasses) {
        if (src == null || src.isRecycled()) return null;
        try {
            int w = Math.max(24, src.getWidth());
            int h = Math.max(24, src.getHeight());
            Bitmap cur = src;
            for (int p = 0; p < radiusPasses; p++) {
                Bitmap small = Bitmap.createScaledBitmap(cur, Math.max(16, w / 2), Math.max(16, h / 2), true);
                Bitmap up = Bitmap.createScaledBitmap(small, w, h, true);
                if (small != up && small != cur) small.recycle();
                if (cur != src) cur.recycle();
                cur = up;
            }
            return cur;
        } catch (Throwable ignored) {
            return src;
        }
    }

    public static float sampleBitmapMeanLuminance(Bitmap bmp) {
        if (bmp == null || bmp.isRecycled()) return 0.35f;
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w <= 0 || h <= 0) return 0.35f;
        int cols = Math.min(8, w);
        int rows = Math.min(4, h);
        float sum = 0f;
        int count = 0;
        for (int r = 0; r < rows; r++) {
            int y = Math.min(h - 1, Math.max(0, Math.round((r + 0.5f) * h / rows)));
            for (int c = 0; c < cols; c++) {
                int x = Math.min(w - 1, Math.max(0, Math.round((c + 0.5f) * w / cols)));
                int px = bmp.getPixel(x, y);
                float lum = (0.299f * Color.red(px) + 0.587f * Color.green(px) + 0.114f * Color.blue(px)) / 255f;
                sum += lum;
                count++;
            }
        }
        return count > 0 ? (sum / count) : 0.35f;
    }

    public static float sampleRegionMeanLuminance(Bitmap fullScreenBmp, int leftPx, int topPx, int widthPx, int heightPx, int screenW, int screenH) {
        if (fullScreenBmp == null || fullScreenBmp.isRecycled() || screenW <= 0 || screenH <= 0) {
            return 0.35f;
        }
        int bw = fullScreenBmp.getWidth();
        int bh = fullScreenBmp.getHeight();
        float x0 = Math.max(0f, (leftPx / (float) screenW) * bw);
        float y0 = Math.max(0f, (topPx / (float) screenH) * bh);
        float x1 = Math.min(bw - 1f, ((leftPx + Math.max(1, widthPx)) / (float) screenW) * bw);
        float y1 = Math.min(bh - 1f, ((topPx + Math.max(1, heightPx)) / (float) screenH) * bh);
        float sum = 0f;
        int count = 0;
        for (int r = 0; r < 3; r++) {
            float ry = y0 + (y1 - y0) * ((r + 0.5f) / 3f);
            int iy = Math.max(0, Math.min(bh - 1, Math.round(ry)));
            for (int c = 0; c < 5; c++) {
                float rx = x0 + (x1 - x0) * ((c + 0.5f) / 5f);
                int ix = Math.max(0, Math.min(bw - 1, Math.round(rx)));
                int px = fullScreenBmp.getPixel(ix, iy);
                float lum = (0.299f * Color.red(px) + 0.587f * Color.green(px) + 0.114f * Color.blue(px)) / 255f;
                sum += lum;
                count++;
            }
        }
        return count > 0 ? (sum / count) : 0.35f;
    }

    /**
     * Captures a compact downscaled composite snapshot (Wallpaper + Home workspace)
     * for FloatingGlassPopup cards, Customization panel, Folders, and Widget Picker so their lenses
     * refract both desktop icons AND the active wallpaper cleanly.
     */
    public static Bitmap captureWorkspaceBackdropSnapshot(Context context, View homeScreenView) {
        return captureWorkspaceBackdropSnapshot(context, homeScreenView, null);
    }

    public static Bitmap captureWorkspaceBackdropSnapshot(Context context, View homeScreenView, View drawerOverlayView) {
        if (context == null) return null;
        try {
            int sw = context.getResources().getDisplayMetrics().widthPixels;
            int sh = context.getResources().getDisplayMetrics().heightPixels;
            if (sw <= 0 || sh <= 0) return null;
            int bw = Math.max(180, Math.round(sw * 0.28f));
            int bh = Math.max(360, Math.round(sh * 0.28f));
            Bitmap out = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Bitmap wp = getSoftWallpaperBitmap(context);
            if (wp != null && !wp.isRecycled()) {
                float scale = Math.max(bw / (float) wp.getWidth(), bh / (float) wp.getHeight());
                Matrix wm = new Matrix();
                wm.setScale(scale, scale);
                float dx = (bw - wp.getWidth() * scale) * 0.5f;
                float dy = (bh - wp.getHeight() * scale) * 0.5f;
                wm.postTranslate(dx, dy);
                Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
                c.drawBitmap(wp, wm, p);
            } else {
                c.drawColor(LauncherTheme.isNightMode(context) ? 0xFF0A1422 : 0xFFE6EFF9);
            }
            if (drawerOverlayView != null && drawerOverlayView.getVisibility() == View.VISIBLE
                    && drawerOverlayView.getWidth() > 0 && drawerOverlayView.getHeight() > 0) {
                int savedDrawer = c.save();
                c.scale(bw / (float) sw, bh / (float) sh);
                int[] loc = new int[2];
                drawerOverlayView.getLocationOnScreen(loc);
                c.translate(loc[0], loc[1]);
                drawerOverlayView.draw(c);
                c.restoreToCount(savedDrawer);
            } else if (homeScreenView != null && homeScreenView.getVisibility() == View.VISIBLE
                    && homeScreenView.getWidth() > 0 && homeScreenView.getHeight() > 0) {
                int savedCount = c.save();
                c.scale(bw / (float) sw, bh / (float) sh);
                int[] loc = new int[2];
                homeScreenView.getLocationOnScreen(loc);
                c.translate(loc[0], loc[1]);
                homeScreenView.draw(c);
                c.restoreToCount(savedCount);
            }
            return softenBitmapFast(out, 2);
        } catch (Throwable ignored) {
            return getSoftWallpaperBitmap(context);
        }
    }

    /**
     * Resolves unscaled screen-aligned transform matrix for any backdrop Bitmap so scaling
     * popups/folders stay locked 1:1 to their underlying screen pixels without drifting sideways.
     */
    private static void populateScreenAlignedMatrix(
            Matrix outMatrix,
            Bitmap bmp,
            boolean isSnapshotOverride,
            View hostView,
            Rect bounds,
            int sw,
            int sh,
            int[] outScreenLocScratch,
            int[] outLumRef) {
        float scale = Math.max(sw / (float) Math.max(1, bmp.getWidth()), sh / (float) Math.max(1, bmp.getHeight()));
        float zoom = isSnapshotOverride ? 1.0f : (1.0f + homeZoomFraction * 0.045f);
        float effScale = scale * zoom;
        float drawnW = bmp.getWidth() * effScale;
        float drawnH = bmp.getHeight() * effScale;
        float extraW = drawnW - sw;
        float wpX;
        float wpY;
        if (isSnapshotOverride) {
            wpX = -extraW * 0.5f;
            wpY = -(drawnH - sh) * 0.5f;
        } else {
            wpX = (extraW > 1f && wallpaperParallaxEnabled)
                    ? -extraW * wallpaperParallaxFraction
                    : -extraW * 0.5f;
            wpY = -(drawnH - sh) * 0.5f;
        }
        float vx = 0f;
        float vy = 0f;
        if (hostView != null && hostView.isAttachedToWindow()) {
            hostView.getLocationOnScreen(outScreenLocScratch);
            vx = outScreenLocScratch[0] - hostView.getPivotX() * (1f - hostView.getScaleX());
            vy = outScreenLocScratch[1] - hostView.getPivotY() * (1f - hostView.getScaleY());
        }
        outMatrix.reset();
        outMatrix.setScale(effScale, effScale);
        outMatrix.postTranslate(wpX - vx + bounds.left, wpY - vy + bounds.top);
        if (outLumRef != null && outLumRef.length >= 4) {
            outLumRef[0] = Math.round(vx - wpX);
            outLumRef[1] = Math.round(vy - wpY);
            outLumRef[2] = Math.round(drawnW);
            outLumRef[3] = Math.round(drawnH);
        }
    }

    /**
     * Captures only the narrow strip directly behind a floating pill (like Drawer Search or Widget Mode pill)
     * as apps/widgets scroll underneath it, synced 1:1 to display VSYNC via OnPreDrawListener and drawing
     * only the child views that actually overlap the pill's vertical/horizontal bounds.
     */
    public static final class LiveRegionBackdrop {
        private final WeakReference<View> overlayViewRef;
        private final WeakReference<View> underlyingContainerRef;
        private final WeakReference<View> secondaryBackdropRef;
        private final InkPolarityListener polarityListener;
        private final int baseWashArgb;

        private Bitmap stripBmp;
        private Canvas stripCanvas;
        private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Matrix wpMatrix = new Matrix();
        private boolean isCapturing = false;
        private boolean dirty = true;
        private boolean preDrawAttached = false;
        private long lastLumCheckMs = 0L;
        private float smoothedLum = -1f;
        private Boolean lastIsLight = null;
        private final int[] pillLoc = new int[2];
        private final int[] underLoc = new int[2];
        private final ViewTreeObserver.OnPreDrawListener preDrawListener = new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (dirty) {
                    dirty = false;
                    captureInternal(false);
                }
                return true;
            }
        };

        public LiveRegionBackdrop(
                View overlayPill,
                View underlyingScrollContainer,
                View secondaryBackdrop,
                int baseWashArgb,
                InkPolarityListener polarityListener) {
            this.overlayViewRef = new WeakReference<>(overlayPill);
            this.underlyingContainerRef = new WeakReference<>(underlyingScrollContainer);
            this.secondaryBackdropRef = new WeakReference<>(secondaryBackdrop);
            this.baseWashArgb = baseWashArgb;
            this.polarityListener = polarityListener;
            attachPreDrawListener(overlayPill);
        }

        private void attachPreDrawListener(final View pill) {
            if (pill == null || preDrawAttached) return;
            try {
                ViewTreeObserver vto = pill.getViewTreeObserver();
                if (vto != null && vto.isAlive()) {
                    vto.addOnPreDrawListener(preDrawListener);
                    preDrawAttached = true;
                }
            } catch (Throwable ignored) {}
        }

        public void detach() {
            if (!preDrawAttached) return;
            preDrawAttached = false;
            dirty = false;
            View pill = overlayViewRef.get();
            if (pill != null) {
                try {
                    ViewTreeObserver vto = pill.getViewTreeObserver();
                    if (vto != null && vto.isAlive()) {
                        vto.removeOnPreDrawListener(preDrawListener);
                    }
                } catch (Throwable ignored) {}
            }
        }

        public Bitmap getStripBitmap() {
            return stripBmp;
        }

        public float getSmoothedLuminance() {
            return smoothedLum < 0f ? 0.38f : smoothedLum;
        }

        /**
         * Marks the glass backdrop dirty so it refreshes synchronously on the very next
         * VSYNC frame right before the pill draws (zero dropped frames, exact 60/90/120Hz pacing).
         */
        public void markDirty() {
            dirty = true;
            View pill = overlayViewRef.get();
            if (pill != null) {
                attachPreDrawListener(pill);
                pill.invalidate();
            }
        }

        public void requestCaptureNow(boolean force) {
            if (force) {
                dirty = false;
                captureInternal(true);
            } else {
                markDirty();
            }
        }

        private void captureInternal(boolean forceLuminance) {
            if (isCapturing) return;
            View pill = overlayViewRef.get();
            View under = underlyingContainerRef.get();
            if (pill == null || under == null || !pill.isAttachedToWindow()) return;
            if (pill.getWidth() <= 4 || pill.getHeight() <= 4) return;
            if (under.getVisibility() != View.VISIBLE || under.getWidth() <= 0 || under.getHeight() <= 0) return;

            isCapturing = true;
            try {
                float scale = 0.50f;
                int tw = Math.max(96, Math.min(420, Math.round(pill.getWidth() * scale)));
                int th = Math.max(36, Math.min(120, Math.round(pill.getHeight() * scale)));
                if (stripBmp == null || stripBmp.isRecycled() || stripBmp.getWidth() != tw || stripBmp.getHeight() != th) {
                    if (stripBmp != null && !stripBmp.isRecycled()) {
                        stripBmp.recycle();
                    }
                    stripBmp = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888);
                    stripCanvas = new Canvas(stripBmp);
                }

                pill.getLocationOnScreen(pillLoc);
                under.getLocationOnScreen(underLoc);

                float effW = Math.max(1f, pill.getWidth() * Math.abs(pill.getScaleX()));
                float effH = Math.max(1f, pill.getHeight() * Math.abs(pill.getScaleY()));

                // 1. Base wallpaper aligned to pill screen coordinates (accounting for active condense scale)
                Context ctx = pill.getContext();
                int sw = Math.max(1, ctx.getResources().getDisplayMetrics().widthPixels);
                int sh = Math.max(1, ctx.getResources().getDisplayMetrics().heightPixels);
                Bitmap wp = getSoftWallpaperBitmap(ctx);
                if (wp != null && !wp.isRecycled()) {
                    float wScale = Math.max(sw / (float) wp.getWidth(), sh / (float) wp.getHeight());
                    wpMatrix.reset();
                    wpMatrix.setScale(wScale * (tw / effW), wScale * (th / effH));
                    float wpOffsetX = (sw - wp.getWidth() * wScale) * 0.5f - pillLoc[0];
                    float wpOffsetY = (sh - wp.getHeight() * wScale) * 0.5f - pillLoc[1];
                    wpMatrix.postTranslate(wpOffsetX * (tw / effW), wpOffsetY * (th / effH));
                    stripCanvas.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR);
                    stripCanvas.drawBitmap(wp, wpMatrix, bmpPaint);
                } else {
                    stripCanvas.drawColor(LauncherTheme.isNightMode(ctx) ? 0xFF0E1726 : 0xFFEAF2FA);
                }

                // 2. Optional sheet wash underneath scrolling items
                if (baseWashArgb != Color.TRANSPARENT) {
                    stripCanvas.drawColor(baseWashArgb);
                }

                // 3. Draw ONLY the child views overlapping the pill band (10x faster than full ListView/ScrollView draw)
                float sx = tw / effW;
                float sy = th / effH;
                float marginPx = 18f * ctx.getResources().getDisplayMetrics().density;
                float relMinX = -marginPx;
                float relMaxX = effW + marginPx;
                float relMinY = -marginPx;
                float relMaxY = effH + marginPx;

                int save = stripCanvas.save();
                stripCanvas.clipRect(0, 0, tw, th);
                stripCanvas.scale(sx, sy);
                float baseOffsetX = underLoc[0] - pillLoc[0];
                float baseOffsetY = underLoc[1] - pillLoc[1];
                drawOverlappingViewTree(stripCanvas, under, baseOffsetX, baseOffsetY, relMinX, relMinY, relMaxX, relMaxY);
                stripCanvas.restoreToCount(save);

                View sec = secondaryBackdropRef.get();
                if (sec != null && sec != under && sec.getVisibility() == View.VISIBLE) {
                    sec.getLocationOnScreen(underLoc);
                    int save2 = stripCanvas.save();
                    stripCanvas.clipRect(0, 0, tw, th);
                    stripCanvas.scale(sx, sy);
                    drawOverlappingViewTree(stripCanvas, sec, underLoc[0] - pillLoc[0], underLoc[1] - pillLoc[1],
                            relMinX, relMinY, relMaxX, relMaxY);
                    stripCanvas.restoreToCount(save2);
                }

                long now = SystemClock.uptimeMillis();
                if (forceLuminance || smoothedLum < 0f || (now - lastLumCheckMs) >= 120L) {
                    lastLumCheckMs = now;
                    float rawLum = sampleBitmapMeanLuminance(stripBmp);
                    if (smoothedLum < 0f) {
                        smoothedLum = rawLum;
                    } else {
                        smoothedLum = smoothedLum * 0.65f + rawLum * 0.35f;
                    }
                    if (polarityListener != null) {
                        boolean nextIsLight = (lastIsLight == null)
                                ? (smoothedLum > 0.54f)
                                : (lastIsLight ? smoothedLum > 0.46f : smoothedLum > 0.58f);
                        if (lastIsLight == null || lastIsLight != nextIsLight) {
                            lastIsLight = nextIsLight;
                            polarityListener.onPolarityChanged(nextIsLight, smoothedLum);
                        }
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                isCapturing = false;
            }
        }

        private static void drawOverlappingViewTree(
                Canvas canvas,
                View view,
                float offsetX,
                float offsetY,
                float minX,
                float minY,
                float maxX,
                float maxY) {
            if (view == null || view.getVisibility() != View.VISIBLE || view.getAlpha() <= 0.01f) return;
            float left = offsetX;
            float top = offsetY;
            float right = offsetX + view.getWidth();
            float bottom = offsetY + view.getHeight();
            if (right < minX || left > maxX || bottom < minY || top > maxY) {
                return;
            }
            if (view instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) view;
                Drawable bg = vg.getBackground();
                if (bg != null) {
                    int sBg = canvas.save();
                    canvas.translate(offsetX, offsetY);
                    bg.draw(canvas);
                    canvas.restoreToCount(sBg);
                }
                int sx = vg.getScrollX();
                int sy = vg.getScrollY();
                int count = vg.getChildCount();
                for (int i = 0; i < count; i++) {
                    View child = vg.getChildAt(i);
                    if (child == null || child.getVisibility() != View.VISIBLE) continue;
                    float cx = offsetX + child.getLeft() - sx + child.getTranslationX();
                    float cy = offsetY + child.getTop() - sy + child.getTranslationY();
                    float cRight = cx + child.getWidth();
                    float cBottom = cy + child.getHeight();
                    if (cRight < minX || cx > maxX || cBottom < minY || cy > maxY) {
                        continue;
                    }
                    // For row-level containers (ListView/ScrollView children), descend to cull further;
                    // draw individual leaf cells directly so transforms/clipping stay exact.
                    if (child instanceof ViewGroup && (vg instanceof android.widget.AbsListView
                            || vg instanceof android.widget.ScrollView
                            || (vg instanceof android.widget.LinearLayout && ((android.widget.LinearLayout) vg).getOrientation() == android.widget.LinearLayout.VERTICAL))) {
                        drawOverlappingViewTree(canvas, child, cx, cy, minX, minY, maxX, maxY);
                    } else {
                        int sChild = canvas.save();
                        canvas.translate(cx, cy);
                        child.draw(canvas);
                        canvas.restoreToCount(sChild);
                    }
                }
                return;
            }
            int sLeaf = canvas.save();
            canvas.translate(offsetX, offsetY);
            view.draw(canvas);
            canvas.restoreToCount(sLeaf);
        }
    }

    /**
     * Hardware GPU AGSL Thin-Lens Liquid Glass Drawable (with crisp optical Canvas fallback for API 31-32).
     * Bends, magnifies, disperses, and mirrors underlying wallpaper/app pixels while flipping
     * between bright crystalline and smoked dark contrast depending on backdrop luminance.
     */
    public static final class OpticalGlassLensDrawable extends Drawable {
        private final WeakReference<View> hostRef;
        private final Context appContext;
        private final int role;
        private final float topRadiusPx;
        private final float botRadiusPx;
        private final boolean isNightFallback;

        private Bitmap overrideSnapshot;
        private LiveRegionBackdrop liveBackdrop;
        private InkPolarityListener inkPolarityListener;
        private Boolean lastReportedLightBackdrop = null;
        private float forcedFlipDark01 = -1f;
        private float overrideAlpha = 1f;

        private Object runtimeShader;
        private Bitmap lastShaderBmp;
        private final Matrix shaderMatrix = new Matrix();
        private BitmapShader bitmapShader;
        private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint noisePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final Path strokePath = new Path();
        private final RectF rectF = new RectF();
        private final RectF strokeRectF = new RectF();
        private final float[] radii;
        private final int[] screenLoc = new int[2];
        private int masterAlpha = 255;
        private float touchX = -9999f;
        private float touchY = -9999f;
        private float touchGlow01 = 0f;
        private float mergeTension01 = 0f;

        public OpticalGlassLensDrawable(
                View hostView,
                Context context,
                int role,
                float topRadiusPx,
                float botRadiusPx,
                boolean isNightFallback) {
            this.hostRef = hostView != null ? new WeakReference<>(hostView) : null;
            this.appContext = context.getApplicationContext();
            this.role = role;
            this.topRadiusPx = topRadiusPx;
            this.botRadiusPx = botRadiusPx;
            this.isNightFallback = isNightFallback;
            this.radii = new float[]{
                    topRadiusPx, topRadiusPx,
                    topRadiusPx, topRadiusPx,
                    botRadiusPx, botRadiusPx,
                    botRadiusPx, botRadiusPx
            };
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
            noisePaint.setShader(ensureNoiseShader());
            noisePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.OVERLAY));
            shadowPaint.setStyle(Paint.Style.STROKE);
            ensureWallpaperLoadedAsync(appContext);
            if (hostView != null) {
                registerWallpaperObserverView(hostView);
            }
        }

        public void setTouchSpecular(float x, float y, float glow01) {
            this.touchX = x;
            this.touchY = y;
            this.touchGlow01 = Math.max(0f, Math.min(1f, glow01));
            invalidateSelf();
        }

        public void setMergeTension(float tension01) {
            float clamped = Math.max(0f, Math.min(1f, tension01));
            if (Math.abs(this.mergeTension01 - clamped) > 0.01f) {
                this.mergeTension01 = clamped;
                invalidateSelf();
            }
        }

        public void setOverrideSnapshot(Bitmap snapshot) {
            this.overrideSnapshot = snapshot;
            this.bitmapShader = null;
            invalidateSelf();
        }

        public boolean hasOverrideSnapshot() {
            return overrideSnapshot != null && !overrideSnapshot.isRecycled();
        }

        public void setLiveRegionBackdrop(LiveRegionBackdrop backdrop) {
            this.liveBackdrop = backdrop;
            this.bitmapShader = null;
            invalidateSelf();
        }

        public void setForcedFlipDark01(float flip01) {
            this.forcedFlipDark01 = flip01;
            invalidateSelf();
        }

        public void setCenterOpacity(float opacity01) {
            this.overrideAlpha = Math.max(0.35f, Math.min(1f, opacity01));
            invalidateSelf();
        }

        public void setInkPolarityListener(InkPolarityListener listener) {
            this.inkPolarityListener = listener;
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            rectF.set(bounds);
            clipPath.reset();
            clipPath.addRoundRect(rectF, radii, Path.Direction.CW);
        }

        private Bitmap resolveBackdropBitmap() {
            if (liveBackdrop != null) {
                Bitmap strip = liveBackdrop.getStripBitmap();
                if (strip != null && !strip.isRecycled()) {
                    return strip;
                }
            }
            if (overrideSnapshot != null && !overrideSnapshot.isRecycled()) {
                return overrideSnapshot;
            }
            return getSoftWallpaperBitmap(appContext);
        }

        private float resolveAdaptiveFlip01(Bitmap bmp, int regionLeft, int regionTop, int refW, int refH) {
            if (forcedFlipDark01 >= 0f) {
                return Math.max(0f, Math.min(1f, forcedFlipDark01));
            }
            float lum;
            if (liveBackdrop != null) {
                lum = liveBackdrop.getSmoothedLuminance();
            } else if (bmp != null && !bmp.isRecycled()) {
                View hv = hostRef != null ? hostRef.get() : null;
                if (hv != null && hv.isAttachedToWindow() && hv.getWidth() > 0 && hv.getHeight() > 0) {
                    lum = sampleRegionMeanLuminance(bmp, regionLeft, regionTop,
                            hv.getWidth(), hv.getHeight(), Math.max(1, refW), Math.max(1, refH));
                } else {
                    lum = sampleBitmapMeanLuminance(bmp);
                }
            } else {
                lum = isNightFallback ? 0.25f : 0.72f;
            }
            float flip = Math.max(0f, Math.min(1f, (lum - 0.44f) / 0.28f));
            if (inkPolarityListener != null) {
                final boolean nextLight = (lastReportedLightBackdrop == null)
                        ? (flip > 0.46f)
                        : (lastReportedLightBackdrop ? flip > 0.34f : flip > 0.54f);
                if (lastReportedLightBackdrop == null || lastReportedLightBackdrop != nextLight) {
                    lastReportedLightBackdrop = nextLight;
                    final float lumFinal = lum;
                    final InkPolarityListener l = inkPolarityListener;
                    View hv = hostRef != null ? hostRef.get() : null;
                    if (hv != null) {
                        hv.post(new Runnable() {
                            @Override
                            public void run() {
                                l.onPolarityChanged(nextLight, lumFinal);
                            }
                        });
                    } else {
                        MAIN_HANDLER.post(new Runnable() {
                            @Override
                            public void run() {
                                l.onPolarityChanged(nextLight, lumFinal);
                            }
                        });
                    }
                }
            }
            return flip;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty() || b.width() <= 2 || b.height() <= 2) return;
            if (clipPath.isEmpty()) {
                onBoundsChange(b);
            }

            float density = appContext.getResources().getDisplayMetrics().density;
            int sw = Math.max(1, appContext.getResources().getDisplayMetrics().widthPixels);
            int sh = Math.max(1, appContext.getResources().getDisplayMetrics().heightPixels);

            Bitmap bmp = resolveBackdropBitmap();
            if (bmp == null || bmp.isRecycled()) {
                drawFallbackCard(canvas, density, isNightFallback ? 0.15f : 0.85f);
                return;
            }

            boolean isStrip = (liveBackdrop != null && bmp == liveBackdrop.getStripBitmap());
            shaderMatrix.reset();
            int lumRefLeft = 0;
            int lumRefTop = 0;
            int lumRefW = sw;
            int lumRefH = sh;
            if (isStrip) {
                shaderMatrix.reset();
                shaderMatrix.setScale(
                        b.width() / (float) Math.max(1, bmp.getWidth()),
                        b.height() / (float) Math.max(1, bmp.getHeight()));
                shaderMatrix.postTranslate(b.left, b.top);
            } else {
                int[] lumRef = new int[4];
                View hv = hostRef != null ? hostRef.get() : null;
                boolean isSnap = (overrideSnapshot != null && bmp == overrideSnapshot);
                populateScreenAlignedMatrix(shaderMatrix, bmp, isSnap, hv, b, sw, sh, screenLoc, lumRef);
                lumRefLeft = lumRef[0];
                lumRefTop = lumRef[1];
                lumRefW = lumRef[2];
                lumRefH = lumRef[3];
            }

            if (bitmapShader == null || lastShaderBmp != bmp) {
                lastShaderBmp = bmp;
                bitmapShader = new BitmapShader(bmp, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR);
            }
            bitmapShader.setLocalMatrix(shaderMatrix);

            float flip01 = resolveAdaptiveFlip01(bmp, lumRefLeft, lumRefTop, lumRefW, lumRefH);

            if (canvas.isHardwareAccelerated() && isAgslSupported()) {
                if (drawWithAgsl(canvas, density, flip01)) {
                    return;
                }
            }
            drawCanvasRefractionFallback(canvas, density, flip01);
        }

        private boolean drawWithAgsl(Canvas canvas, float density, float flip01) {
            try {
                if (runtimeShader == null) {
                    runtimeShader = ctorRuntimeShader.newInstance(LIQUID_GLASS_AGSL);
                }
                float w = Math.max(4f, rectF.width());
                float h = Math.max(4f, rectF.height());
                float blurMult = Math.max(0.55f, Math.min(1.55f,
                        LawnchairPrefsHelper.getGlassBlurStrengthPct(appContext) / 100f));

                float meniscusDp;
                float bendDp;
                float dispDp;
                float frostBlurDp;
                float vibrancy;
                float tintAlpha;
                float mirrorMix;
                float rimDp;
                float specAlpha;
                float centerOpacity;

                if (role == ROLE_HOME_PILL || role == ROLE_SCROLL_PILL) {
                    meniscusDp = (role == ROLE_SCROLL_PILL) ? 16.5f : 15.5f;
                    bendDp = (role == ROLE_SCROLL_PILL) ? 17.5f : 16.0f;
                    dispDp = (role == ROLE_SCROLL_PILL) ? 2.50f : 2.30f;
                    frostBlurDp = ((role == ROLE_SCROLL_PILL) ? 3.2f : 4.2f) * blurMult;
                    vibrancy = (role == ROLE_SCROLL_PILL) ? 1.38f : 1.40f;
                    tintAlpha = 0.08f;
                    mirrorMix = (role == ROLE_SCROLL_PILL) ? 0.28f : 0.30f;
                    rimDp = 1.25f;
                    specAlpha = 0.72f;
                    centerOpacity = 1.0f;
                } else if (role == ROLE_POPUP_CARD) {
                    meniscusDp = 16.5f;
                    bendDp = 15.0f;
                    dispDp = 2.25f;
                    frostBlurDp = 7.5f * blurMult;
                    vibrancy = 1.32f;
                    tintAlpha = 0.24f;
                    mirrorMix = 0.24f;
                    rimDp = 1.25f;
                    specAlpha = 0.72f;
                    centerOpacity = (overrideSnapshot != null && !overrideSnapshot.isRecycled()) ? 1.0f : (overrideAlpha * 0.94f);
                } else if (role == ROLE_DRAWER_SHEET) {
                    meniscusDp = 17.0f;
                    bendDp = 14.5f;
                    dispDp = 2.00f;
                    frostBlurDp = 8.0f * blurMult;
                    vibrancy = 1.32f;
                    tintAlpha = 0.20f;
                    mirrorMix = 0.22f;
                    rimDp = 1.15f;
                    specAlpha = 0.64f;
                    centerOpacity = 0.94f;
                } else {
                    meniscusDp = 15.0f;
                    bendDp = 14.5f;
                    dispDp = 2.10f;
                    frostBlurDp = 4.8f * blurMult;
                    vibrancy = 1.34f;
                    tintAlpha = 0.12f;
                    mirrorMix = 0.24f;
                    rimDp = 1.15f;
                    specAlpha = 0.64f;
                    centerOpacity = 1.0f;
                }

                int accentColor = LauncherTheme.accentPrimary(appContext, isNightFallback);
                float ar = Color.red(accentColor) / 255f;
                float ag = Color.green(accentColor) / 255f;
                float ab = Color.blue(accentColor) / 255f;
                float tx = (touchX < -9000f) ? (w * 0.25f) : touchX;
                float ty = (touchY < -9000f) ? (h * 0.25f) : touchY;

                mSetInputShader.invoke(runtimeShader, "uBackdrop", bitmapShader);
                mSetFloatUniform4.invoke(runtimeShader, "uSize", w, h, topRadiusPx, botRadiusPx);
                mSetFloatUniform4.invoke(runtimeShader, "uLens",
                        meniscusDp * density, bendDp * density, dispDp * density, frostBlurDp * density);
                mSetFloatUniform4.invoke(runtimeShader, "uOptics",
                        flip01, vibrancy, tintAlpha, mirrorMix);
                mSetFloatUniform4.invoke(runtimeShader, "uLightRim",
                        globalLightDx, globalLightDy, rimDp * density, specAlpha);
                mSetFloatUniform4.invoke(runtimeShader, "uAccent",
                        ar, ag, ab, centerOpacity);
                mSetFloatUniform4.invoke(runtimeShader, "uTouch",
                        tx, ty, touchGlow01, mergeTension01);

                shaderPaint.setColorFilter(null);
                shaderPaint.setShader((Shader) runtimeShader);
                shaderPaint.setAlpha(masterAlpha);
                if (rectF.left != 0f || rectF.top != 0f) {
                    canvas.save();
                    canvas.translate(rectF.left, rectF.top);
                    canvas.drawRect(0f, 0f, w, h, shaderPaint);
                    canvas.restore();
                } else {
                    canvas.drawRect(0f, 0f, w, h, shaderPaint);
                }

                // Layer 3: Micro-frost crystal grain (~2.5% OVERLAY) + soft ambient depth halo (AGSL owns specular rim)
                drawNoiseAndSpecularOverlay(canvas, density, flip01, false);
                return true;
            } catch (Throwable t) {
                android.util.Log.e("LGLens", "drawWithAgsl failed role=" + role, t);
                return false;
            }
        }

        private void drawCanvasRefractionFallback(Canvas canvas, float density, float flip01) {
            // Layer 1 + 2: Saturation boost + cached crystal wallpaper backdrop for API 30-32
            shaderPaint.setShader(bitmapShader);
            shaderPaint.setColorFilter(getSaturationColorFilter(true));
            shaderPaint.setAlpha(Math.round(masterAlpha * (role == ROLE_POPUP_CARD ? 0.88f : 0.94f)));
            canvas.drawPath(clipPath, shaderPaint);
            shaderPaint.setColorFilter(null);
            drawFallbackCard(canvas, density, flip01);
        }

        private void drawFallbackCard(Canvas canvas, float density, float flip01) {
            // Keep base tint balanced dark crystal on dark backgrounds and milky frost on light backgrounds
            int darkTint = Color.argb(Math.round(0x28 * (masterAlpha / 255f)), 14, 22, 34);
            int brightTint = Color.argb(Math.round(0x22 * (masterAlpha / 255f)), 240, 246, 255);
            int fillCol = LauncherTheme.blendArgb(darkTint, brightTint, flip01);
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillCol);
            canvas.drawPath(clipPath, fillPaint);
            drawNoiseAndSpecularOverlay(canvas, density, flip01, true);
        }

        private void drawNoiseAndSpecularOverlay(Canvas canvas, float density, float flip01, boolean drawCanvasRim) {
            int saved = canvas.save();
            canvas.clipPath(clipPath);
            // Layer 3: Seamless ~2.5% monochrome micro-frost noise grain (OVERLAY)
            noisePaint.setAlpha(Math.max(1, Math.round(7f * (masterAlpha / 255f))));
            canvas.drawPath(clipPath, noisePaint);

            // Soft interactive touch glow on fallback Canvas path
            if (drawCanvasRim && touchGlow01 > 0.02f && touchX > -9000f) {
                float r = Math.max(48f * density, Math.min(rectF.width(), rectF.height()) * 0.85f);
                fillPaint.setShader(new RadialGradient(
                        rectF.left + touchX, rectF.top + touchY, r,
                        Color.argb(Math.round(36f * touchGlow01), 255, 255, 255),
                        Color.TRANSPARENT, Shader.TileMode.CLAMP));
                canvas.drawPath(clipPath, fillPaint);
                fillPaint.setShader(null);
            }
            canvas.restoreToCount(saved);

            float sw = Math.max(1f, (0.85f + mergeTension01 * 0.55f) * density);
            float half = sw * 0.5f;
            strokeRectF.set(rectF.left + half, rectF.top + half, rectF.right - half, rectF.bottom - half);
            float[] sRad = new float[8];
            for (int i = 0; i < 8; i++) {
                sRad[i] = Math.max(0f, radii[i] + mergeTension01 * 6f * density - half);
            }
            strokePath.reset();
            strokePath.addRoundRect(strokeRectF, sRad, Path.Direction.CW);

            if (role == ROLE_HOME_PILL || role == ROLE_SCROLL_PILL || role == ROLE_POPUP_CARD) {
                shadowPaint.setStrokeWidth(Math.max(1.2f, 1.3f * density));
                shadowPaint.setColor(Color.argb(Math.round(0x22 * (masterAlpha / 255f)), 0, 0, 0));
                canvas.drawPath(strokePath, shadowPaint);
            }

            if (!drawCanvasRim) {
                return;
            }

            // Layer 4: Fallback 1.15dp dual-stop diagonal specular rim + inner thickness bevel when AGSL shader isn't driving it
            float swFallback = Math.max(1f, (1.15f + mergeTension01 * 0.55f) * density);
            float cx = rectF.centerX();
            float cy = rectF.centerY();
            float hx = rectF.width() * 0.55f * -globalLightDx;
            float hy = rectF.height() * 0.55f * -globalLightDy;
            int peakAlpha = Math.round(Math.min(255f, (0x92 + mergeTension01 * 0x48 + touchGlow01 * 0x2E)) * (masterAlpha / 255f));
            int midAlpha = Math.round(0x14 * (masterAlpha / 255f));
            int tailAlpha = Math.round((0x56 + mergeTension01 * 0x28) * (masterAlpha / 255f));
            rimPaint.setStrokeWidth(swFallback);
            rimPaint.setShader(new LinearGradient(
                    cx - hx, cy - hy, cx + hx, cy + hy,
                    new int[]{
                            Color.argb(peakAlpha, 255, 255, 255),
                            Color.argb(midAlpha, 255, 255, 255),
                            Color.argb(tailAlpha, 255, 255, 255)
                    },
                    new float[]{0f, 0.46f, 1f},
                    Shader.TileMode.CLAMP));
            rimPaint.setAlpha(masterAlpha);
            canvas.drawPath(strokePath, rimPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            this.masterAlpha = Math.max(0, Math.min(255, alpha));
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            shaderPaint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /**
     * Clean Material You "Pixel Blur" matte acrylic surface drawable:
     * frosted wallpaper tonal tint with whisper-delicate border and zero 2006 specular gloss stripes.
     */
    public static final class PixelBlurSurfaceDrawable extends Drawable {
        private final Context appContext;
        private WeakReference<View> hostRef;
        private final float[] radii;
        private final int topFill;
        private final int botFill;
        private final int strokeColor;
        private final float strokeWidthPx;
        private final Path fillPath = new Path();
        private final Path strokePath = new Path();
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final Paint wallpaperPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint noisePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint touchPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final RectF strokeRect = new RectF();
        private final float[] innerRadii = new float[8];
        private final Matrix wpMatrix = new Matrix();
        private final int[] screenLoc = new int[2];
        private Bitmap overrideSnapshot;
        private Bitmap lastWpBmp;
        private BitmapShader wpShader;
        private int masterAlpha = 255;
        private float touchX = -9999f;
        private float touchY = -9999f;
        private float touchGlow01 = 0f;
        private float mergeTension01 = 0f;

        public PixelBlurSurfaceDrawable(
                float topRadiusPx,
                float bottomRadiusPx,
                int topFill,
                int botFill,
                int strokeColor,
                float strokeWidthPx) {
            this(null, topRadiusPx, bottomRadiusPx, topFill, botFill, strokeColor, strokeWidthPx);
        }

        public PixelBlurSurfaceDrawable(
                Context context,
                float topRadiusPx,
                float bottomRadiusPx,
                int topFill,
                int botFill,
                int strokeColor,
                float strokeWidthPx) {
            this.appContext = context != null ? context.getApplicationContext() : null;
            this.radii = new float[]{
                    topRadiusPx, topRadiusPx,
                    topRadiusPx, topRadiusPx,
                    bottomRadiusPx, bottomRadiusPx,
                    bottomRadiusPx, bottomRadiusPx
            };
            this.topFill = topFill;
            this.botFill = botFill;
            this.strokeColor = strokeColor;
            this.strokeWidthPx = strokeWidthPx;
            strokePaint.setStyle(Paint.Style.STROKE);
            noisePaint.setShader(ensureNoiseShader());
            noisePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.OVERLAY));
            if (appContext != null) {
                ensureWallpaperLoadedAsync(appContext);
            }
        }

        public void setOverrideSnapshot(View hostView, Bitmap snapshot) {
            this.hostRef = hostView != null ? new WeakReference<>(hostView) : null;
            this.overrideSnapshot = snapshot;
            this.wpShader = null;
            invalidateSelf();
        }

        public boolean hasOverrideSnapshot() {
            return overrideSnapshot != null && !overrideSnapshot.isRecycled();
        }

        public void setTouchSpecular(float x, float y, float glow01) {
            this.touchX = x;
            this.touchY = y;
            this.touchGlow01 = Math.max(0f, Math.min(1f, glow01));
            invalidateSelf();
        }

        public void setMergeTension(float tension01) {
            float clamped = Math.max(0f, Math.min(1f, tension01));
            if (Math.abs(this.mergeTension01 - clamped) > 0.01f) {
                this.mergeTension01 = clamped;
                invalidateSelf();
            }
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            rect.set(bounds);
            fillPath.reset();
            fillPath.addRoundRect(rect, radii, Path.Direction.CW);
            fillPaint.setShader(new LinearGradient(
                    rect.left, rect.top, rect.left, rect.bottom,
                    topFill, botFill, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            if (fillPath.isEmpty()) onBoundsChange(b);

            boolean hasOverride = (overrideSnapshot != null && !overrideSnapshot.isRecycled());
            Bitmap bgBmp = hasOverride ? overrideSnapshot
                    : ((Build.VERSION.SDK_INT < 31 && appContext != null) ? getSoftWallpaperBitmap(appContext) : null);
            if (bgBmp != null && !bgBmp.isRecycled() && appContext != null) {
                if (wpShader == null || lastWpBmp != bgBmp) {
                    lastWpBmp = bgBmp;
                    wpShader = new BitmapShader(bgBmp, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR);
                }
                int sw = Math.max(1, appContext.getResources().getDisplayMetrics().widthPixels);
                int sh = Math.max(1, appContext.getResources().getDisplayMetrics().heightPixels);
                View hv = hostRef != null ? hostRef.get() : null;
                populateScreenAlignedMatrix(wpMatrix, bgBmp, hasOverride, hv, b, sw, sh, screenLoc, null);
                wpShader.setLocalMatrix(wpMatrix);
                wallpaperPaint.setShader(wpShader);
                wallpaperPaint.setColorFilter(getSaturationColorFilter(false));
                wallpaperPaint.setAlpha(hasOverride ? masterAlpha : Math.round(masterAlpha * 0.90f));
                canvas.drawPath(fillPath, wallpaperPaint);
            }

            fillPaint.setAlpha(masterAlpha);
            canvas.drawPath(fillPath, fillPaint);

            int saved = canvas.save();
            canvas.clipPath(fillPath);
            noisePaint.setAlpha(Math.max(1, Math.round(5f * (masterAlpha / 255f))));
            canvas.drawPath(fillPath, noisePaint);
            if (touchGlow01 > 0.02f && touchX > -9000f) {
                float r = Math.max(48f, Math.min(rect.width(), rect.height()) * 0.8f);
                touchPaint.setShader(new RadialGradient(
                        rect.left + touchX, rect.top + touchY, r,
                        Color.argb(Math.round(28f * touchGlow01), 255, 255, 255),
                        Color.TRANSPARENT, Shader.TileMode.CLAMP));
                canvas.drawPath(fillPath, touchPaint);
                touchPaint.setShader(null);
            }
            canvas.restoreToCount(saved);

            if (strokeWidthPx > 0.05f && strokeColor != Color.TRANSPARENT) {
                float effSw = Math.max(0.8f, strokeWidthPx + mergeTension01 * 1.1f);
                float half = effSw * 0.5f;
                strokeRect.set(rect.left + half, rect.top + half, rect.right - half, rect.bottom - half);
                for (int i = 0; i < 8; i++) innerRadii[i] = Math.max(0f, radii[i] - half);
                strokePath.reset();
                strokePath.addRoundRect(strokeRect, innerRadii, Path.Direction.CW);

                float cx = rect.centerX();
                float cy = rect.centerY();
                float hx = rect.width() * 0.55f * -globalLightDx;
                float hy = rect.height() * 0.55f * -globalLightDy;
                int baseA = Math.round(Color.alpha(strokeColor) * (masterAlpha / 255f));
                int peak = Math.min(255, baseA + Math.round((mergeTension01 * 0x24 + touchGlow01 * 0x1A)));
                int mid = Math.max(0, Math.round(baseA * 0.45f));
                int tail = Math.min(255, Math.round(baseA * 0.72f + mergeTension01 * 0x18));
                int r = Color.red(strokeColor);
                int g = Color.green(strokeColor);
                int bl = Color.blue(strokeColor);
                strokePaint.setStrokeWidth(effSw);
                strokePaint.setShader(new LinearGradient(
                        cx - hx, cy - hy, cx + hx, cy + hy,
                        new int[]{Color.argb(peak, r, g, bl), Color.argb(mid, r, g, bl), Color.argb(tail, r, g, bl)},
                        new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP));
                strokePaint.setAlpha(masterAlpha);
                canvas.drawPath(strokePath, strokePaint);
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
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
