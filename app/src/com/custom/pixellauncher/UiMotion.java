package com.custom.pixellauncher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

import java.lang.reflect.Method;

/**
 * Shared fluid animation utilities for Pixel-style tactile icon feedback,
 * clip-reveal app launches, popups, SurfaceFlinger wallpaper blur, and frame-paced motion.
 */
public final class UiMotion {

    private static final Interpolator DECEL_CUBIC = new DecelerateInterpolator(1.8f);
    public static final Interpolator EMPHASIZED_DECEL = new PathInterpolator(0.05f, 0.7f, 0.1f, 1.0f);
    public static final Interpolator EMPHASIZED_ACCEL = new PathInterpolator(0.30f, 0.0f, 0.80f, 0.15f);

    private static Method cachedCreateBlurEffect = null;
    private static Method cachedSetRenderEffect = null;
    private static Object cachedClampTileMode = null;
    private static boolean checkedRenderEffect = false;

    private static Method cachedSetBackgroundBlurRadius = null;
    private static boolean checkedBgBlurMethod = false;
    private static Method cachedLpSetBlurBehindRadius = null;
    private static boolean checkedLpBlurMethod = false;

    // ---- Solid scrim fallback for API 30 (Android 11) ----
    private static View softBlurOverlay;
    private static boolean softBlurPrepared = false;
    private static ColorDrawable windowDimDrawable;
    private static final float SOFT_BLUR_MAX_DP = 26f;

    private static final int TAG_SCALE_ANIMATOR = 0x7F0A1101;
    private static final int TAG_PRESS_DOWN_COORDS = 0x7F0A1102;
    private static final int TAG_POPUP_ANIMATOR = 0x7F0A1103;
    private static final int TAG_VIEW_BLUR_DP = 0x7F0A1104;

    private UiMotion() {}

    public static void attachIconTouchSpring(View hitView, final View iconTarget) {
        if (hitView == null) return;
        if (iconTarget == null) {
            hitView.setOnTouchListener(null);
            return;
        }
        hitView.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                handleIconPressMotion(iconTarget, event);
                return false;
            }
        });
    }

    public static void handleIconPressMotion(final View iconTarget, MotionEvent event) {
        if (iconTarget == null || event == null) return;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            iconTarget.setTag(TAG_PRESS_DOWN_COORDS, new float[]{event.getRawX(), event.getRawY()});
            animateViewScalePaced(iconTarget, 0.90f, 72, DECEL_CUBIC);
        } else if (action == MotionEvent.ACTION_MOVE) {
            Object tag = iconTarget.getTag(TAG_PRESS_DOWN_COORDS);
            if (tag instanceof float[]) {
                float[] xy = (float[]) tag;
                float slop = android.view.ViewConfiguration.get(iconTarget.getContext()).getScaledTouchSlop();
                if (Math.hypot(event.getRawX() - xy[0], event.getRawY() - xy[1]) > slop) {
                    iconTarget.setTag(TAG_PRESS_DOWN_COORDS, null);
                    animateViewScalePaced(iconTarget, 1.0f, 120, DECEL_CUBIC);
                }
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            iconTarget.setTag(TAG_PRESS_DOWN_COORDS, null);
            animateViewScalePaced(
                    iconTarget,
                    1.0f,
                    155,
                    new OvershootInterpolator(DisplayRefreshHelper.scaleOvershootTension(1.55f))
            );
        }
    }

    private static void animateViewScalePaced(final View target, final float endScale, int baseDurationMs, Interpolator interpolator) {
        if (target == null) return;
        Object oldTag = target.getTag(TAG_SCALE_ANIMATOR);
        if (oldTag instanceof ValueAnimator) {
            ((ValueAnimator) oldTag).cancel();
        }
        target.animate().cancel();

        final float startScaleX = target.getScaleX();
        final float startScaleY = target.getScaleY();
        if (Math.abs(startScaleX - endScale) < 0.002f && Math.abs(startScaleY - endScale) < 0.002f) {
            target.setScaleX(endScale);
            target.setScaleY(endScale);
            return;
        }

        final DisplayRefreshHelper.FramePacer pacer = new DisplayRefreshHelper.FramePacer();
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(DisplayRefreshHelper.scaleDurationMs(baseDurationMs));
        va.setInterpolator(interpolator);
        va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                if (!pacer.shouldRender(animation)) return;
                float t = (float) animation.getAnimatedValue();
                target.setScaleX(startScaleX + (endScale - startScaleX) * t);
                target.setScaleY(startScaleY + (endScale - startScaleY) * t);
            }
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                target.setTag(TAG_SCALE_ANIMATOR, null);
                target.setScaleX(endScale);
                target.setScaleY(endScale);
            }
        });
        target.setTag(TAG_SCALE_ANIMATOR, va);
        va.start();
    }

    public static Rect measureScreenBounds(View sourceView) {
        if (sourceView == null || sourceView.getWidth() <= 0 || sourceView.getHeight() <= 0 || !sourceView.isAttachedToWindow()) {
            return null;
        }
        Object oldTag = sourceView.getTag(TAG_SCALE_ANIMATOR);
        if (oldTag instanceof ValueAnimator) {
            ((ValueAnimator) oldTag).cancel();
        }
        sourceView.animate().cancel();
        sourceView.setScaleX(1.0f);
        sourceView.setScaleY(1.0f);
        int[] loc = new int[2];
        sourceView.getLocationOnScreen(loc);
        return new Rect(loc[0], loc[1], loc[0] + sourceView.getWidth(), loc[1] + sourceView.getHeight());
    }

    public static Bundle buildClipRevealBundle(View sourceView) {
        if (sourceView == null || sourceView.getWidth() <= 0 || sourceView.getHeight() <= 0) {
            return null;
        }
        try {
            ActivityOptions ao = ActivityOptions.makeScaleUpAnimation(
                    sourceView, 0, 0, sourceView.getWidth(), sourceView.getHeight());
            if (ao != null) {
                return ao.toBundle();
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static void launchWithClipReveal(Activity activity, Intent intent, View sourceView) {
        launchWithClipReveal(activity, intent, sourceView, false);
    }

    public static void launchWithClipReveal(Activity activity, Intent intent, View sourceView, boolean overlayHandledMorph) {
        if (activity == null || intent == null) return;
        Bundle opts = null;
        Rect sourceBounds = measureScreenBounds(sourceView);
        if (sourceBounds != null) {
            intent.setSourceBounds(sourceBounds);
        }
        try {
            ActivityOptions ao = null;
            if (overlayHandledMorph) {
                // LaunchTransitionView drives the 120Hz adaptive icon morph; dissolve the incoming activity cleanly without a clashing tiny zoom box.
                ao = ActivityOptions.makeCustomAnimation(activity, R.anim.launch_fade_in, R.anim.launch_hold);
            } else if (sourceBounds != null) {
                ao = ActivityOptions.makeScaleUpAnimation(sourceView, 0, 0, sourceBounds.width(), sourceBounds.height());
            } else {
                ao = ActivityOptions.makeBasic();
            }
            if (ao != null) {
                if (Build.VERSION.SDK_INT >= 33) {
                    try {
                        ActivityOptions.class.getMethod("setSplashScreenStyle", int.class).invoke(ao, 1);
                    } catch (Throwable ignored) {}
                }
                opts = ao.toBundle();
                if (opts != null && Build.VERSION.SDK_INT >= 31) {
                    opts.putInt("android.activity.splashScreenStyle", 1);
                }
            }
        } catch (Throwable ignored) {}
        if (opts != null) {
            activity.startActivity(intent, opts);
        } else {
            activity.startActivity(intent);
        }
    }

    private interface ProgressCallback {
        void onProgress(float rawT, float easedT);
    }

    private static void runSynchronizedLayerAnim(
            final View view,
            final int baseDurationMs,
            final Interpolator interp,
            final Runnable preStartSetup,
            final ProgressCallback progressCallback,
            final Runnable endReset) {
        if (view == null) return;
        Object old = view.getTag(TAG_POPUP_ANIMATOR);
        if (old instanceof ValueAnimator) {
            ((ValueAnimator) old).cancel();
        }
        view.animate().cancel();
        DisplayRefreshHelper.requestInteractiveBoost(view.getContext(), true);
        view.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        final Runnable launchAnim = new Runnable() {
            @Override
            public void run() {
                if (preStartSetup != null) {
                    preStartSetup.run();
                }
                DisplayRefreshHelper.boostPopupSurface(view, true);
                final DisplayRefreshHelper.FramePacer pacer = new DisplayRefreshHelper.FramePacer();
                final ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
                va.setDuration(DisplayRefreshHelper.scaleDurationMs(baseDurationMs));
                va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    @Override
                    public void onAnimationUpdate(ValueAnimator animation) {
                        if (!pacer.shouldRender(animation)) return;
                        float rawT = (float) animation.getAnimatedValue();
                        float easedT = interp != null ? interp.getInterpolation(rawT) : rawT;
                        progressCallback.onProgress(rawT, easedT);
                    }
                });
                va.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        finish();
                    }

                    @Override
                    public void onAnimationCancel(Animator animation) {
                        finish();
                    }

                    private void finish() {
                        view.setTag(TAG_POPUP_ANIMATOR, null);
                        view.setLayerType(View.LAYER_TYPE_NONE, null);
                        if (endReset != null) {
                            endReset.run();
                        }
                        DisplayRefreshHelper.requestInteractiveBoost(view.getContext(), false);
                    }
                });
                view.setTag(TAG_POPUP_ANIMATOR, va);
                va.start();
            }
        };

        final ViewTreeObserver vto = view.getViewTreeObserver();
        if (vto.isAlive()) {
            vto.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    ViewTreeObserver currVto = view.getViewTreeObserver();
                    if (currVto.isAlive()) {
                        currVto.removeOnPreDrawListener(this);
                    }
                    launchAnim.run();
                    return true;
                }
            });
        } else {
            view.post(launchAnim);
        }
    }

    public static void animatePopIn(final View view) {
        animatePopIn(view, 0.5f, 0.85f, 10f);
    }

    public static void animatePopIn(
            final View view,
            final float pivotFractionX,
            final float pivotFractionY,
            final float startOffsetYDp) {
        if (view == null) return;
        final float startOffsetY = startOffsetYDp * view.getResources().getDisplayMetrics().density;
        view.setScaleX(0.88f);
        view.setScaleY(0.88f);
        view.setTranslationY(startOffsetY);
        view.setAlpha(0f);

        runSynchronizedLayerAnim(
                view,
                210,
                EMPHASIZED_DECEL,
                new Runnable() {
                    @Override
                    public void run() {
                        if (view.getWidth() > 0 && view.getHeight() > 0) {
                            view.setPivotX(view.getWidth() * Math.max(0.08f, Math.min(0.92f, pivotFractionX)));
                            view.setPivotY(view.getHeight() * Math.max(0f, Math.min(1f, pivotFractionY)));
                        }
                    }
                },
                new ProgressCallback() {
                    @Override
                    public void onProgress(float rawT, float easedT) {
                        float s = 0.88f + 0.12f * easedT;
                        view.setScaleX(s);
                        view.setScaleY(s);
                        view.setTranslationY(startOffsetY * (1f - easedT));
                        view.setAlpha(Math.max(0f, Math.min(1f, rawT * 2.1f)));
                    }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        view.setScaleX(1.0f);
                        view.setScaleY(1.0f);
                        view.setTranslationY(0f);
                        view.setAlpha(1.0f);
                    }
                }
        );
    }

    public static void animateFolderPopIn(final View dialogView, final float pivotX, final float pivotY) {
        if (dialogView == null) return;
        dialogView.setPivotX(pivotX);
        dialogView.setPivotY(pivotY);
        dialogView.setScaleX(0.42f);
        dialogView.setScaleY(0.42f);
        dialogView.setAlpha(0f);

        runSynchronizedLayerAnim(
                dialogView,
                220,
                EMPHASIZED_DECEL,
                null,
                new ProgressCallback() {
                    @Override
                    public void onProgress(float rawT, float easedT) {
                        float s = 0.42f + 0.58f * easedT;
                        dialogView.setScaleX(s);
                        dialogView.setScaleY(s);
                        dialogView.setAlpha(Math.max(0f, Math.min(1f, rawT * 2.0f)));
                    }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        dialogView.setScaleX(1.0f);
                        dialogView.setScaleY(1.0f);
                        dialogView.setAlpha(1.0f);
                    }
                }
        );
    }

    public static void animateFolderPopOut(
            final View dialogView,
            final float pivotX,
            final float pivotY,
            final Runnable onFinished) {
        if (dialogView == null || !dialogView.isAttachedToWindow()) {
            if (onFinished != null) onFinished.run();
            return;
        }
        final float capturedScale = dialogView.getScaleX() > 0.2f ? dialogView.getScaleX() : 1.0f;
        final float capturedAlpha = dialogView.getAlpha() > 0.05f ? dialogView.getAlpha() : 1.0f;
        Object old = dialogView.getTag(TAG_POPUP_ANIMATOR);
        if (old instanceof ValueAnimator) {
            ((ValueAnimator) old).cancel();
        }
        dialogView.setPivotX(pivotX);
        dialogView.setPivotY(pivotY);
        dialogView.setScaleX(capturedScale);
        dialogView.setScaleY(capturedScale);
        dialogView.setAlpha(capturedAlpha);

        runSynchronizedLayerAnim(
                dialogView,
                175,
                EMPHASIZED_ACCEL,
                new Runnable() {
                    @Override
                    public void run() {
                        dialogView.setPivotX(pivotX);
                        dialogView.setPivotY(pivotY);
                        dialogView.setScaleX(capturedScale);
                        dialogView.setScaleY(capturedScale);
                        dialogView.setAlpha(capturedAlpha);
                    }
                },
                new ProgressCallback() {
                    @Override
                    public void onProgress(float rawT, float easedT) {
                        float s = capturedScale - ((capturedScale - 0.42f) * easedT);
                        dialogView.setScaleX(s);
                        dialogView.setScaleY(s);
                        dialogView.setAlpha(Math.max(0f, capturedAlpha * (1.0f - (rawT * 1.35f))));
                    }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        dialogView.setScaleX(0.42f);
                        dialogView.setScaleY(0.42f);
                        dialogView.setAlpha(0f);
                        if (onFinished != null) {
                            onFinished.run();
                        }
                    }
                }
        );
        dialogView.invalidate();
    }

    public static void animateSheetSlideIn(final View view) {
        if (view == null) return;
        final float startY = 44f * view.getResources().getDisplayMetrics().density;
        view.setTranslationY(startY);
        view.setScaleX(0.97f);
        view.setScaleY(0.97f);
        view.setAlpha(0f);

        runSynchronizedLayerAnim(
                view,
                235,
                EMPHASIZED_DECEL,
                null,
                new ProgressCallback() {
                    @Override
                    public void onProgress(float rawT, float easedT) {
                        view.setTranslationY(startY * (1f - easedT));
                        float s = 0.97f + 0.03f * easedT;
                        view.setScaleX(s);
                        view.setScaleY(s);
                        view.setAlpha(Math.max(0f, Math.min(1f, rawT * 1.9f)));
                    }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        view.setTranslationY(0f);
                        view.setScaleX(1.0f);
                        view.setScaleY(1.0f);
                        view.setAlpha(1.0f);
                    }
                }
        );
    }

    /**
     * Applies Android 12+ hardware RenderEffect Gaussian blur to a view (0dp clears it).
     * Strictly a no-op on API < 31 so Android 11 AMOLED surfaces are never dimmed.
     */
    public static void setViewBlurOnlyDp(View targetView, float radiusDp) {
        if (targetView == null || Build.VERSION.SDK_INT < 31) return;
        setBackdropBlurDp(targetView, radiusDp);
    }

    public static void setBackdropBlurDp(View targetView, float radiusDp) {
        if (targetView == null) return;

        if (Build.VERSION.SDK_INT >= 31) {
            int quantizedStep = (radiusDp <= 0.6f) ? 0 : Math.max(1, Math.round(radiusDp / 1.5f));
            Object prev = targetView.getTag(TAG_VIEW_BLUR_DP);
            if (prev instanceof Integer) {
                if ((Integer) prev == quantizedStep) return;
            } else if (quantizedStep == 0) {
                return;
            }
            targetView.setTag(TAG_VIEW_BLUR_DP, quantizedStep);
            // Native RenderEffect path (Android 12+)
            try {
                if (!checkedRenderEffect) {
                    checkedRenderEffect = true;
                    Class<?> reClass = Class.forName("android.graphics.RenderEffect");
                    Class<?> tmClass = Class.forName("android.graphics.Shader$TileMode");
                    cachedClampTileMode = Enum.valueOf((Class) tmClass, "CLAMP");
                    cachedCreateBlurEffect = reClass.getMethod("createBlurEffect", float.class, float.class, tmClass);
                    cachedSetRenderEffect = View.class.getMethod("setRenderEffect", reClass);
                }
                if (cachedSetRenderEffect == null || cachedCreateBlurEffect == null) return;
                if (radiusDp <= 0.6f) {
                    cachedSetRenderEffect.invoke(targetView, new Object[]{null});
                } else {
                    float rPx = radiusDp * targetView.getResources().getDisplayMetrics().density;
                    Object effect = cachedCreateBlurEffect.invoke(null, rPx, rPx, cachedClampTileMode);
                    cachedSetRenderEffect.invoke(targetView, effect);
                }
            } catch (Throwable ignored) {}
        } else {
            // Solid scrim fallback (Android 11 / API 30) — zero GPU cost
            if (radiusDp > 0.6f) {
                if (!softBlurPrepared) {
                    prepareSolidScrim(targetView);
                }
                if (softBlurOverlay != null) {
                    float fraction = Math.min(1f, radiusDp / SOFT_BLUR_MAX_DP);
                    int alpha = (int) (fraction * 0.42f * 255);
                    softBlurOverlay.setBackgroundColor(Color.argb(alpha, 18, 18, 22));
                    softBlurOverlay.setScaleX(targetView.getScaleX());
                    softBlurOverlay.setScaleY(targetView.getScaleY());
                    softBlurOverlay.setPivotX(targetView.getWidth() / 2f);
                    softBlurOverlay.setPivotY(targetView.getHeight() / 2f);
                    softBlurOverlay.setVisibility(View.VISIBLE);
                }
            } else {
                if (softBlurOverlay != null) {
                    softBlurOverlay.setBackgroundColor(Color.TRANSPARENT);
                    softBlurOverlay.setVisibility(View.GONE);
                }
            }
        }
    }

    /**
     * Creates a lightweight solid-color scrim View as a blur stand-in on API 30.
     * Zero bitmap allocation, zero GPU blur cost.
     */
    private static void prepareSolidScrim(View target) {
        clearSoftwareBlur();
        try {
            ViewGroup parent = (ViewGroup) target.getParent();
            if (parent != null) {
                View scrim = new View(target.getContext());
                scrim.setBackgroundColor(Color.TRANSPARENT);
                scrim.setClickable(false);
                scrim.setFocusable(false);
                scrim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                scrim.setVisibility(View.GONE);

                int idx = parent.indexOfChild(target);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                );
                parent.addView(scrim, idx + 1, lp);
                softBlurOverlay = scrim;
                softBlurPrepared = true;
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Removes the scrim overlay used on API 30.
     */
    public static void clearSoftwareBlur() {
        if (softBlurOverlay != null) {
            ViewGroup parent = (ViewGroup) softBlurOverlay.getParent();
            if (parent != null) parent.removeView(softBlurOverlay);
            softBlurOverlay = null;
        }
        softBlurPrepared = false;
    }

    /**
     * Clears the window-level dim scrim used as a blur fallback on API 30.
     */
    public static void clearWindowDimScrim(Window window) {
        if (window == null || Build.VERSION.SDK_INT >= 31) return;
        View decor = window.getDecorView();
        if (decor != null) {
            decor.setForeground(null);
        }
        windowDimDrawable = null;
    }

    private static final int TAG_WINDOW_BLUR_RADIUS = 0x7F0A0092;
    private static boolean checkedSurfaceBlurMethod = false;
    private static Method cachedGetViewRootImpl = null;
    private static Method cachedGetSurfaceControl = null;
    private static java.lang.reflect.Constructor<?> cachedTxCtor = null;
    private static Method cachedTxSetBgBlur = null;
    private static Method cachedTxApply = null;

    /**
     * Drives Android 12+ SurfaceFlinger background blur behind the Launcher window (blurring live wallpaper)
     * matching Pixel Launcher's backgroundBlurRadius (~30dp).
     * On Android 11 (API 30), app surfaces are solid AMOLED and must not be dimmed with a decor foreground scrim.
     */
    public static void setWindowBackgroundBlurRadius(Window window, int radiusPx) {
        if (window == null) return;

        if (Build.VERSION.SDK_INT < 31) {
            clearWindowDimScrim(window);
            return;
        }
        View decor = window.getDecorView();
        int clamped = Math.max(0, radiusPx);
        if (decor != null) {
            Object prev = decor.getTag(TAG_WINDOW_BLUR_RADIUS);
            if (prev instanceof Integer && ((Integer) prev) == clamped) {
                return;
            }
            decor.setTag(TAG_WINDOW_BLUR_RADIUS, clamped);
        }

        try {
            if (!checkedBgBlurMethod) {
                checkedBgBlurMethod = true;
                cachedSetBackgroundBlurRadius = Window.class.getMethod("setBackgroundBlurRadius", int.class);
            }
            if (cachedSetBackgroundBlurRadius != null) {
                cachedSetBackgroundBlurRadius.invoke(window, clamped);
            }
        } catch (Throwable ignored) {}

        // Also apply directly on the ViewRootImpl SurfaceControl so SurfaceFlinger blurs Wallpaper behind window immediately
        if (decor == null) return;
        try {
            if (!checkedSurfaceBlurMethod) {
                checkedSurfaceBlurMethod = true;
                cachedGetViewRootImpl = View.class.getMethod("getViewRootImpl");
                Class<?> vriCls = Class.forName("android.view.ViewRootImpl");
                cachedGetSurfaceControl = vriCls.getMethod("getSurfaceControl");
                Class<?> scCls = Class.forName("android.view.SurfaceControl");
                Class<?> txCls = Class.forName("android.view.SurfaceControl$Transaction");
                cachedTxCtor = txCls.getConstructor();
                cachedTxSetBgBlur = txCls.getMethod("setBackgroundBlurRadius", scCls, int.class);
                cachedTxApply = txCls.getMethod("apply");
            }
            if (cachedGetViewRootImpl != null && cachedGetSurfaceControl != null
                    && cachedTxCtor != null && cachedTxSetBgBlur != null && cachedTxApply != null) {
                Object vri = cachedGetViewRootImpl.invoke(decor);
                if (vri != null) {
                    Object sc = cachedGetSurfaceControl.invoke(vri);
                    if (sc != null) {
                        Object tx = cachedTxCtor.newInstance();
                        cachedTxSetBgBlur.invoke(tx, sc, clamped);
                        cachedTxApply.invoke(tx);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Applies Android 12+ Window blur-behind onto floating Dialog sheets (used by Liquid Glass theme).
     */
    public static void setDialogBlurBehindDp(Window window, float radiusDp) {
        if (window == null || Build.VERSION.SDK_INT < 31) return;
        try {
            if (!checkedLpBlurMethod) {
                checkedLpBlurMethod = true;
                cachedLpSetBlurBehindRadius = WindowManager.LayoutParams.class.getMethod("setBlurBehindRadius", int.class);
            }
            WindowManager.LayoutParams lp = window.getAttributes();
            int radiusPx = (radiusDp > 0.6f)
                    ? Math.max(1, Math.round(radiusDp * window.getContext().getResources().getDisplayMetrics().density))
                    : 0;
            if (radiusPx > 0) {
                window.addFlags(4); // WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            } else {
                window.clearFlags(4);
            }
            if (cachedLpSetBlurBehindRadius != null) {
                cachedLpSetBlurBehindRadius.invoke(lp, radiusPx);
            }
            window.setAttributes(lp);
        } catch (Throwable ignored) {}
    }

    /**
     * Applies true frosted blur strictly inside the bounds of a popup or panel card without
     * blurring or dimming the rest of the screen underneath.
     */
    public static void applyInCardFrostedGlass(
            final View cardView,
            final View backdropSourceView,
            final boolean isNight,
            final float cornerDp) {
        if (cardView == null || backdropSourceView == null) return;
        if (LauncherTheme.getActiveSurfaceStyle(cardView.getContext()) != LauncherTheme.SURFACE_LIQUID_GLASS) {
            return;
        }
        final ViewTreeObserver vto = cardView.getViewTreeObserver();
        if (!vto.isAlive()) return;
        vto.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (cardView.getWidth() <= 0 || cardView.getHeight() <= 0) {
                    return true;
                }
                ViewTreeObserver cur = cardView.getViewTreeObserver();
                if (cur.isAlive()) {
                    cur.removeOnPreDrawListener(this);
                }
                applyFrostedCardDrawableNow(cardView, backdropSourceView, isNight, cornerDp);
                return true;
            }
        });
    }

    private static void applyFrostedCardDrawableNow(
            View cardView, View backdropSourceView, boolean isNight, float cornerDp) {
        try {
            int cardW = cardView.getWidth();
            int cardH = cardView.getHeight();
            if (cardW <= 0 || cardH <= 0 || backdropSourceView.getWidth() <= 0 || backdropSourceView.getHeight() <= 0) {
                return;
            }
            float density = cardView.getResources().getDisplayMetrics().density;
            float cornerPx = cornerDp * density;

            int[] backdropLoc = new int[2];
            backdropSourceView.getLocationOnScreen(backdropLoc);

            int cardScreenX;
            int cardScreenY;
            View rootView = cardView.getRootView();
            if (rootView != null && rootView == backdropSourceView.getRootView()) {
                int[] rootLoc = new int[2];
                rootView.getLocationOnScreen(rootLoc);
                int lx = 0;
                int ly = 0;
                View cur = cardView;
                while (cur != null && cur != rootView) {
                    lx += cur.getLeft();
                    ly += cur.getTop();
                    Object p = cur.getParent();
                    cur = (p instanceof View) ? (View) p : null;
                }
                cardScreenX = rootLoc[0] + lx;
                cardScreenY = rootLoc[1] + ly;
            } else if (rootView != null) {
                int[] winLoc = new int[2];
                rootView.getLocationOnScreen(winLoc);
                cardScreenX = winLoc[0] + cardView.getLeft();
                cardScreenY = winLoc[1] + cardView.getTop();
            } else {
                int[] cLoc = new int[2];
                cardView.getLocationOnScreen(cLoc);
                cardScreenX = cLoc[0];
                cardScreenY = cLoc[1];
            }

            float relX = cardScreenX - backdropLoc[0];
            float relY = cardScreenY - backdropLoc[1];

            int bw = Math.max(24, Math.min(128, Math.round(cardW / 8f)));
            int bh = Math.max(24, Math.min(180, Math.round(cardH / 8f)));
            final Bitmap blurredBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(blurredBmp);

            // Seed wallpaper ambient tones under the cropped desktop icons for cohesive frosting
            int baseColor = resolveCardAmbientBackdropColor(cardView.getContext(), isNight);
            c.drawColor(baseColor);

            int save = c.save();
            c.scale(bw / (float) cardW, bh / (float) cardH);
            c.translate(-relX, -relY);
            backdropSourceView.draw(c);
            c.restoreToCount(save);

            fastBoxBlurInPlace(blurredBmp, 4, 2);

            Drawable blurLayer = new Drawable() {
                private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                private final Matrix shaderMatrix = new Matrix();
                private final RectF rectF = new RectF();
                private final BitmapShader shader = new BitmapShader(
                        blurredBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);

                {
                    paint.setShader(shader);
                }

                @Override
                public void draw(Canvas canvas) {
                    Rect b = getBounds();
                    if (b.isEmpty() || blurredBmp.isRecycled()) return;
                    rectF.set(b);
                    shaderMatrix.setScale(b.width() / (float) blurredBmp.getWidth(),
                            b.height() / (float) blurredBmp.getHeight());
                    shaderMatrix.postTranslate(b.left, b.top);
                    shader.setLocalMatrix(shaderMatrix);
                    canvas.drawRoundRect(rectF, cornerPx, cornerPx, paint);
                }

                @Override
                public void setAlpha(int alpha) {
                    paint.setAlpha(alpha);
                }

                @Override
                public void setColorFilter(ColorFilter colorFilter) {
                    paint.setColorFilter(colorFilter);
                }

                @Override
                public int getOpacity() {
                    return PixelFormat.TRANSLUCENT;
                }
            };

            Drawable glassTop = LauncherTheme.makeLiquidGlassDrawable(
                    isNight, cornerPx, cornerPx, 1.15f * density, false);
            cardView.setBackground(new LayerDrawable(new Drawable[]{blurLayer, glassTop}));
        } catch (Throwable ignored) {}
    }

    private static int resolveCardAmbientBackdropColor(android.content.Context ctx, boolean isNight) {
        try {
            if (Build.VERSION.SDK_INT >= 27) {
                WallpaperManager wm = WallpaperManager.getInstance(ctx);
                WallpaperColors wc = wm != null ? wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) : null;
                if (wc != null && wc.getPrimaryColor() != null) {
                    int c = wc.getPrimaryColor().toArgb();
                    int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
                    return isNight
                            ? Color.argb(0xFF, Math.round(r * 0.35f), Math.round(g * 0.35f), Math.round(b * 0.35f))
                            : Color.argb(0xFF, Math.round(r * 0.35f + 255 * 0.65f),
                                    Math.round(g * 0.35f + 255 * 0.65f), Math.round(b * 0.35f + 255 * 0.65f));
                }
            }
        } catch (Throwable ignored) {}
        return isNight ? 0xFF1A202B : 0xFFE8EEF8;
    }

    private static void fastBoxBlurInPlace(Bitmap bmp, int radius, int passes) {
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w <= 2 || h <= 2 || radius < 1) return;
        int[] px = new int[w * h];
        int[] tmp = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        int div = radius * 2 + 1;
        for (int pass = 0; pass < passes; pass++) {
            for (int y = 0; y < h; y++) {
                int row = y * w;
                int sr = 0, sg = 0, sb = 0, sa = 0;
                for (int i = -radius; i <= radius; i++) {
                    int c = px[row + Math.max(0, Math.min(w - 1, i))];
                    sa += Color.alpha(c); sr += Color.red(c); sg += Color.green(c); sb += Color.blue(c);
                }
                for (int x = 0; x < w; x++) {
                    tmp[row + x] = Color.argb(sa / div, sr / div, sg / div, sb / div);
                    int removeC = px[row + Math.max(0, x - radius)];
                    int addC = px[row + Math.min(w - 1, x + radius + 1)];
                    sa += Color.alpha(addC) - Color.alpha(removeC);
                    sr += Color.red(addC) - Color.red(removeC);
                    sg += Color.green(addC) - Color.green(removeC);
                    sb += Color.blue(addC) - Color.blue(removeC);
                }
            }
            for (int x = 0; x < w; x++) {
                int sr = 0, sg = 0, sb = 0, sa = 0;
                for (int i = -radius; i <= radius; i++) {
                    int c = tmp[Math.max(0, Math.min(h - 1, i)) * w + x];
                    sa += Color.alpha(c); sr += Color.red(c); sg += Color.green(c); sb += Color.blue(c);
                }
                for (int y = 0; y < h; y++) {
                    px[y * w + x] = Color.argb(sa / div, sr / div, sg / div, sb / div);
                    int removeC = tmp[Math.max(0, y - radius) * w + x];
                    int addC = tmp[Math.min(h - 1, y + radius + 1) * w + x];
                    sa += Color.alpha(addC) - Color.alpha(removeC);
                    sr += Color.red(addC) - Color.red(removeC);
                    sg += Color.green(addC) - Color.green(removeC);
                    sb += Color.blue(addC) - Color.blue(removeC);
                }
            }
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h);
    }
}
