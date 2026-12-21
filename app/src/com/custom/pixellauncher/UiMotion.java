package com.custom.pixellauncher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.GridView;

import java.lang.reflect.Field;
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
    private static Method cachedCreateColorFilterEffect = null;
    private static Method cachedCreateChainEffect = null;
    private static Method cachedSetRenderEffect = null;
    private static Object cachedClampTileMode = null;
    private static boolean checkedRenderEffect = false;
    private static final int TAG_TRANSLATE_SPRING = 0x7F0A1105;
    private static final int HAPTIC_GESTURE_THRESHOLD_ACTIVATE = 23; // API 34+ HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE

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

    public interface SpringListener {
        void onUpdate(float value);
        void onEnd(boolean canceled);
    }

    public static final class SpringHandle {
        private ValueAnimator loop;
        private boolean canceled = false;
        private boolean ended = false;
        float velocity = 0f;

        public float getVelocity() {
            return velocity;
        }

        public void cancel() {
            canceled = true;
            if (loop != null) {
                loop.cancel();
            }
        }

        public boolean isRunning() {
            return loop != null && loop.isRunning() && !canceled && !ended;
        }
    }

    public static SpringHandle startSpring(
            final float startValue,
            final float targetValue,
            final float initialVelocityPerSec,
            final float stiffness,
            final float dampingRatio,
            final float threshold,
            final SpringListener listener) {
        final SpringHandle handle = new SpringHandle();
        handle.velocity = initialVelocityPerSec;
        if (Math.abs(targetValue - startValue) <= threshold && Math.abs(initialVelocityPerSec) <= threshold * 12f) {
            if (listener != null) {
                listener.onUpdate(targetValue);
                listener.onEnd(false);
            }
            handle.ended = true;
            return handle;
        }
        final float effStiffness = Math.max(40f, stiffness);
        final float cCrit = 2f * (float) Math.sqrt(effStiffness);
        final float cDamp = Math.max(0.2f, dampingRatio) * cCrit;
        final float velThresh = Math.max(threshold * 14f, 0.05f);
        final float[] pos = new float[]{startValue};
        final float[] vel = new float[]{initialVelocityPerSec};
        final long[] lastNs = new long[]{0L};

        final ValueAnimator loop = ValueAnimator.ofFloat(0f, 1f);
        loop.setDuration(10000L);
        loop.setRepeatCount(ValueAnimator.INFINITE);
        loop.setInterpolator(null);
        handle.loop = loop;
        loop.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                if (handle.canceled || handle.ended) return;
                long now = System.nanoTime();
                float dt = lastNs[0] == 0L ? (1f / 120f) : ((now - lastNs[0]) * 1e-9f);
                lastNs[0] = now;
                dt = Math.max(0.0005f, Math.min(0.032f, dt));
                float rem = dt;
                int sub = 0;
                while (rem > 0f && sub < 10) {
                    float h = Math.min(0.004f, rem);
                    float force = -effStiffness * (pos[0] - targetValue) - cDamp * vel[0];
                    vel[0] += force * h;
                    pos[0] += vel[0] * h;
                    rem -= h;
                    sub++;
                }
                handle.velocity = vel[0];
                if (Math.abs(pos[0] - targetValue) <= threshold && Math.abs(vel[0]) <= velThresh) {
                    pos[0] = targetValue;
                    vel[0] = 0f;
                    handle.velocity = 0f;
                    handle.ended = true;
                    if (listener != null) listener.onUpdate(targetValue);
                    loop.cancel();
                    if (listener != null) listener.onEnd(false);
                    return;
                }
                if (listener != null) {
                    listener.onUpdate(pos[0]);
                }
            }
        });
        loop.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationCancel(Animator animation) {
                if (!handle.ended) {
                    handle.ended = true;
                    if (listener != null) listener.onEnd(true);
                }
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (!handle.ended) {
                    handle.ended = true;
                    if (listener != null) listener.onEnd(handle.canceled);
                }
            }
        });
        loop.start();
        return handle;
    }

    public static void resetIconScaleImmediate(View target) {
        if (target == null) return;
        target.setTag(TAG_PRESS_DOWN_COORDS, null);
        Object oldTag = target.getTag(TAG_SCALE_ANIMATOR);
        target.setTag(TAG_SCALE_ANIMATOR, null);
        if (oldTag instanceof SpringHandle) {
            ((SpringHandle) oldTag).cancel();
        } else if (oldTag instanceof ValueAnimator) {
            ((ValueAnimator) oldTag).cancel();
        }
        target.animate().cancel();
        if (target.getScaleX() != 1.0f) target.setScaleX(1.0f);
        if (target.getScaleY() != 1.0f) target.setScaleY(1.0f);
    }

    public static void handleIconPressMotion(final View iconTarget, MotionEvent event) {
        if (iconTarget == null || event == null) return;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            iconTarget.setTag(TAG_PRESS_DOWN_COORDS, new float[]{event.getRawX(), event.getRawY()});
            springViewScale(iconTarget, 0.90f, 920f, 0.96f);
        } else if (action == MotionEvent.ACTION_MOVE) {
            Object tag = iconTarget.getTag(TAG_PRESS_DOWN_COORDS);
            if (tag instanceof float[]) {
                float[] xy = (float[]) tag;
                float slop = android.view.ViewConfiguration.get(iconTarget.getContext()).getScaledTouchSlop();
                if (Math.hypot(event.getRawX() - xy[0], event.getRawY() - xy[1]) > slop) {
                    iconTarget.setTag(TAG_PRESS_DOWN_COORDS, null);
                    springViewScale(iconTarget, 1.0f, 680f, 0.85f);
                }
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            iconTarget.setTag(TAG_PRESS_DOWN_COORDS, null);
            springViewScale(iconTarget, 1.0f, 560f, 0.66f);
        }
    }

    private static void springViewScale(final View target, final float endScale, float stiffness, float dampingRatio) {
        if (target == null) return;
        float startVel = 0f;
        Object oldTag = target.getTag(TAG_SCALE_ANIMATOR);
        if (oldTag instanceof SpringHandle) {
            startVel = ((SpringHandle) oldTag).getVelocity();
            ((SpringHandle) oldTag).cancel();
        } else if (oldTag instanceof ValueAnimator) {
            ((ValueAnimator) oldTag).cancel();
        }
        target.animate().cancel();

        float startScale = target.getScaleX();
        if (Math.abs(startScale - endScale) < 0.002f && Math.abs(startVel) < 0.05f) {
            target.setScaleX(endScale);
            target.setScaleY(endScale);
            return;
        }
        SpringHandle handle = startSpring(
                startScale, endScale, startVel, stiffness, dampingRatio, 0.0015f,
                new SpringListener() {
                    @Override
                    public void onUpdate(float value) {
                        target.setScaleX(value);
                        target.setScaleY(value);
                    }

                    @Override
                    public void onEnd(boolean canceled) {
                        Object cur = target.getTag(TAG_SCALE_ANIMATOR);
                        if (!canceled) {
                            target.setTag(TAG_SCALE_ANIMATOR, null);
                            target.setScaleX(endScale);
                            target.setScaleY(endScale);
                        }
                    }
                });
        target.setTag(TAG_SCALE_ANIMATOR, handle);
    }

    private static boolean childBlurUnsupported = false;

    public static void applyChildBackgroundBlur(final View view, final Drawable foregroundGlass, final float blurDp, final float cornerDp) {
        if (view == null) return;
        if (Build.VERSION.SDK_INT < 31 || blurDp <= 0.5f || childBlurUnsupported) {
            view.setBackground(foregroundGlass);
            return;
        }
        final Runnable applyTask = new Runnable() {
            @Override
            public void run() {
                if (childBlurUnsupported) {
                    view.setBackground(foregroundGlass);
                    return;
                }
                try {
                    if (!view.isAttachedToWindow()) {
                        view.setBackground(foregroundGlass);
                        return;
                    }
                    Object vri = View.class.getMethod("getViewRootImpl").invoke(view);
                    if (vri == null) {
                        view.setBackground(foregroundGlass);
                        return;
                    }
                    Method createBbd = vri.getClass().getMethod("createBackgroundBlurDrawable");
                    Object bbdObj = createBbd.invoke(vri);
                    if (!(bbdObj instanceof Drawable)) {
                        childBlurUnsupported = true;
                        view.setBackground(foregroundGlass);
                        return;
                    }
                    Drawable bbd = (Drawable) bbdObj;
                    float density = view.getContext().getResources().getDisplayMetrics().density;
                    int blurPx = Math.max(1, Math.round(blurDp * density));
                    float cornerPx = Math.max(0f, cornerDp * density);
                    try {
                        bbd.getClass().getMethod("setBlurRadius", int.class).invoke(bbd, blurPx);
                    } catch (Throwable ignored) {}
                    try {
                        bbd.getClass().getMethod("setCornerRadius", float.class).invoke(bbd, cornerPx);
                    } catch (Throwable t1) {
                        try {
                            bbd.getClass().getMethod("setCornerRadius", float.class, float.class, float.class, float.class)
                                    .invoke(bbd, cornerPx, cornerPx, cornerPx, cornerPx);
                        } catch (Throwable ignored) {}
                    }
                    if (foregroundGlass != null) {
                        view.setBackground(new LayerDrawable(new Drawable[]{bbd, foregroundGlass}));
                    } else {
                        view.setBackground(bbd);
                    }
                } catch (Throwable t) {
                    childBlurUnsupported = true;
                    view.setBackground(foregroundGlass);
                }
            }
        };
        if (view.isAttachedToWindow()) {
            applyTask.run();
        } else {
            view.setBackground(foregroundGlass);
            view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    v.removeOnAttachStateChangeListener(this);
                    v.post(applyTask);
                }

                @Override
                public void onViewDetachedFromWindow(View v) {}
            });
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
                        // SPLASH_SCREEN_STYLE_SOLID_COLOR (0) avoids a competing system icon zoom after LaunchTransitionView.
                        ActivityOptions.class.getMethod("setSplashScreenStyle", int.class).invoke(ao, 0);
                    } catch (Throwable ignored) {}
                }
                opts = ao.toBundle();
                if (opts != null && Build.VERSION.SDK_INT >= 31) {
                    opts.putInt("android.activity.splashScreenStyle", 0);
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
        Object old = view.getTag(TAG_POPUP_ANIMATOR);
        if (old instanceof ValueAnimator) {
            ((ValueAnimator) old).cancel();
        } else if (old instanceof SpringHandle) {
            ((SpringHandle) old).cancel();
        }
        view.animate().cancel();

        final float density = view.getResources().getDisplayMetrics().density;
        final float startOffsetY = startOffsetYDp * density;
        final float startScale = LauncherTheme.isLiquidGlassIos(view.getContext()) ? 0.42f : 0.72f;
        final float fracX = Math.max(0.08f, Math.min(0.92f, pivotFractionX));
        final float fracY = Math.max(0.04f, Math.min(0.96f, pivotFractionY));

        view.setScaleX(startScale);
        view.setScaleY(startScale);
        view.setTranslationY(startOffsetY);
        view.setAlpha(0f);

        final Runnable launchSpring = new Runnable() {
            @Override
            public void run() {
                if (view.getWidth() > 0 && view.getHeight() > 0) {
                    view.setPivotX(view.getWidth() * fracX);
                    view.setPivotY(view.getHeight() * fracY);
                }
                DisplayRefreshHelper.requestInteractiveBoost(view.getContext(), true);
                DisplayRefreshHelper.boostPopupSurface(view, true);
                final float stiffness = LauncherTheme.isLiquidGlassIos(view.getContext()) ? 600f : 680f;
                final float damping = LauncherTheme.isLiquidGlassIos(view.getContext()) ? 0.74f : 0.84f;
                SpringHandle handle = startSpring(
                        0f, 1f, 0f, stiffness, damping, 0.002f,
                        new SpringListener() {
                            @Override
                            public void onUpdate(float value) {
                                float clampedPos = Math.max(0f, value);
                                float s = startScale + (1f - startScale) * clampedPos;
                                view.setScaleX(s);
                                view.setScaleY(s);
                                view.setTranslationY(startOffsetY * (1f - value));
                                view.setAlpha(Math.max(0f, Math.min(1f, value * 2.4f)));
                            }

                            @Override
                            public void onEnd(boolean canceled) {
                                view.setTag(TAG_POPUP_ANIMATOR, null);
                                if (!canceled) {
                                    view.setScaleX(1.0f);
                                    view.setScaleY(1.0f);
                                    view.setTranslationY(0f);
                                    view.setAlpha(1.0f);
                                }
                                DisplayRefreshHelper.requestInteractiveBoost(view.getContext(), false);
                            }
                        });
                view.setTag(TAG_POPUP_ANIMATOR, handle);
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
                    launchSpring.run();
                    return true;
                }
            });
        } else {
            view.post(launchSpring);
        }
    }

    public static void animateMenuShrinkOut(
            final View view,
            final float pivotFractionX,
            final float pivotFractionY,
            final Runnable onFinished) {
        if (view == null || !view.isAttachedToWindow()) {
            if (onFinished != null) onFinished.run();
            return;
        }
        Object old = view.getTag(TAG_POPUP_ANIMATOR);
        if (old instanceof ValueAnimator) {
            ((ValueAnimator) old).cancel();
        } else if (old instanceof SpringHandle) {
            ((SpringHandle) old).cancel();
        }
        view.animate().cancel();
        if (view.getWidth() > 0 && view.getHeight() > 0) {
            view.setPivotX(view.getWidth() * Math.max(0.08f, Math.min(0.92f, pivotFractionX)));
            view.setPivotY(view.getHeight() * Math.max(0.04f, Math.min(0.96f, pivotFractionY)));
        }
        final float capturedScale = view.getScaleX() > 0.25f ? view.getScaleX() : 1.0f;
        final float capturedAlpha = view.getAlpha() > 0.05f ? view.getAlpha() : 1.0f;
        final float endScale = 0.45f;
        runSynchronizedLayerAnim(
                view,
                160,
                EMPHASIZED_ACCEL,
                null,
                new ProgressCallback() {
                    @Override
                    public void onProgress(float rawT, float easedT) {
                        float s = capturedScale - (capturedScale - endScale) * easedT;
                        view.setScaleX(s);
                        view.setScaleY(s);
                        view.setAlpha(Math.max(0f, capturedAlpha * (1f - rawT * 1.45f)));
                    }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        view.setScaleX(endScale);
                        view.setScaleY(endScale);
                        view.setAlpha(0f);
                        if (onFinished != null) onFinished.run();
                    }
                }
        );
    }

    public static void resetPopupScaleState(View view) {
        if (view == null) return;
        Object old = view.getTag(TAG_POPUP_ANIMATOR);
        if (old instanceof ValueAnimator) {
            ((ValueAnimator) old).cancel();
        } else if (old instanceof SpringHandle) {
            ((SpringHandle) old).cancel();
        }
        view.setTag(TAG_POPUP_ANIMATOR, null);
        view.animate().cancel();
        view.setScaleX(1.0f);
        view.setScaleY(1.0f);
        view.setTranslationY(0f);
        view.setAlpha(1.0f);
    }

    /**
     * Spring controller that condenses floating glass capsules (Search bar, Widget Mode pill,
     * floating action header) while scrolling down and smoothly restores them when scrolling up.
     */
    public static final class ScrollCondenseController {
        private final View targetView;
        private final float minScaleX;
        private final float minScaleY;
        private final float shiftYDp;
        private float currentFraction = 0f;
        private boolean targetCondensed = false;
        private SpringHandle springHandle;

        public ScrollCondenseController(View targetView, float minScaleX, float minScaleY, float shiftYDp) {
            this.targetView = targetView;
            this.minScaleX = minScaleX;
            this.minScaleY = minScaleY;
            this.shiftYDp = shiftYDp;
        }

        public void setCondensed(boolean condensed) {
            if (targetView == null) return;
            if (targetCondensed == condensed && springHandle != null) return;
            if (targetCondensed == condensed && Math.abs(currentFraction - (condensed ? 1f : 0f)) < 0.01f) {
                return;
            }
            targetCondensed = condensed;
            float startVel = 0f;
            if (springHandle != null) {
                startVel = springHandle.getVelocity();
                springHandle.cancel();
            }
            final float goal = condensed ? 1f : 0f;
            final float density = targetView.getResources().getDisplayMetrics().density;
            springHandle = startSpring(
                    currentFraction, goal, startVel, 460f, 0.84f, 0.004f,
                    new SpringListener() {
                        @Override
                        public void onUpdate(float value) {
                            currentFraction = value;
                            applyFraction(value, density);
                        }

                        @Override
                        public void onEnd(boolean canceled) {
                            if (!canceled) {
                                currentFraction = goal;
                                applyFraction(goal, density);
                            }
                        }
                    });
        }

        public void resetImmediate() {
            if (springHandle != null) {
                springHandle.cancel();
                springHandle = null;
            }
            targetCondensed = false;
            currentFraction = 0f;
            if (targetView != null) {
                targetView.setScaleX(1f);
                targetView.setScaleY(1f);
                targetView.setTranslationY(0f);
            }
        }

        private void applyFraction(float f, float density) {
            if (targetView == null) return;
            float clamped = Math.max(-0.08f, Math.min(1.08f, f));
            if (targetView.getWidth() > 0 && targetView.getHeight() > 0) {
                targetView.setPivotX(targetView.getWidth() * 0.5f);
                targetView.setPivotY(shiftYDp > 0f ? targetView.getHeight() : 0f);
            }
            targetView.setScaleX(1f - (1f - minScaleX) * clamped);
            targetView.setScaleY(1f - (1f - minScaleY) * clamped);
            targetView.setTranslationY(shiftYDp * density * clamped);
        }
    }

    public static void performThresholdHaptic(View view, boolean strongActivate) {
        if (view == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                view.performHapticFeedback(strongActivate ? HAPTIC_GESTURE_THRESHOLD_ACTIVATE : HapticFeedbackConstants.CLOCK_TICK);
            } else {
                view.performHapticFeedback(strongActivate ? HapticFeedbackConstants.KEYBOARD_TAP : HapticFeedbackConstants.CLOCK_TICK);
            }
        } catch (Throwable ignored) {}
    }

    public static void animateReturnOvershoot(final View view) {
        if (view == null) return;
        Object oldTag = view.getTag(TAG_SCALE_ANIMATOR);
        if (oldTag instanceof SpringHandle) {
            ((SpringHandle) oldTag).cancel();
        } else if (oldTag instanceof ValueAnimator) {
            ((ValueAnimator) oldTag).cancel();
        }
        view.animate().cancel();
        view.setAlpha(1f);
        view.setScaleX(1.045f);
        view.setScaleY(1.045f);
        SpringHandle handle = startSpring(
                1.045f, 1.0f, 0f, 360f, 0.76f, 0.002f,
                new SpringListener() {
                    @Override
                    public void onUpdate(float value) {
                        view.setScaleX(value);
                        view.setScaleY(value);
                    }

                    @Override
                    public void onEnd(boolean canceled) {
                        view.setTag(TAG_SCALE_ANIMATOR, null);
                        if (!canceled) {
                            view.setScaleX(1.0f);
                            view.setScaleY(1.0f);
                        }
                    }
                });
        view.setTag(TAG_SCALE_ANIMATOR, handle);
    }

    public static void animateSpringScaleTo(final View target, final float endScale, float stiffness, float damping) {
        if (target == null) return;
        Object oldTag = target.getTag(TAG_SCALE_ANIMATOR);
        float startVel = 0f;
        if (oldTag instanceof SpringHandle) {
            startVel = ((SpringHandle) oldTag).getVelocity();
            ((SpringHandle) oldTag).cancel();
        } else if (oldTag instanceof ValueAnimator) {
            ((ValueAnimator) oldTag).cancel();
        }
        target.animate().cancel();
        float startS = target.getScaleX() > 0.2f ? target.getScaleX() : 1.0f;
        if (Math.abs(startS - endScale) < 0.004f) {
            target.setScaleX(endScale);
            target.setScaleY(endScale);
            return;
        }
        SpringHandle handle = startSpring(
                startS, endScale, startVel, stiffness, damping, 0.002f,
                new SpringListener() {
                    @Override
                    public void onUpdate(float value) {
                        target.setScaleX(value);
                        target.setScaleY(value);
                    }

                    @Override
                    public void onEnd(boolean canceled) {
                        target.setTag(TAG_SCALE_ANIMATOR, null);
                        if (!canceled) {
                            target.setScaleX(endScale);
                            target.setScaleY(endScale);
                        }
                    }
                });
        target.setTag(TAG_SCALE_ANIMATOR, handle);
    }

    public static void animateSpringGridSettle(final View target, final float startScale, final float startAlpha) {
        if (target == null) return;
        Object oldTag = target.getTag(TAG_SCALE_ANIMATOR);
        if (oldTag instanceof SpringHandle) ((SpringHandle) oldTag).cancel();
        else if (oldTag instanceof ValueAnimator) ((ValueAnimator) oldTag).cancel();
        target.animate().cancel();
        target.setTranslationX(0f);
        target.setTranslationY(0f);
        target.setScaleX(startScale);
        target.setScaleY(startScale);
        target.setAlpha(startAlpha);
        SpringHandle handle = startSpring(
                0f, 1f, 0f, 340f, 0.76f, 0.002f,
                new SpringListener() {
                    @Override
                    public void onUpdate(float t) {
                        float s = startScale + (1.0f - startScale) * t;
                        target.setScaleX(s);
                        target.setScaleY(s);
                        target.setAlpha(Math.max(0f, Math.min(1f, startAlpha + (1f - startAlpha) * t * 1.35f)));
                    }

                    @Override
                    public void onEnd(boolean canceled) {
                        target.setTag(TAG_SCALE_ANIMATOR, null);
                        if (!canceled) {
                            target.setScaleX(1.0f);
                            target.setScaleY(1.0f);
                            target.setAlpha(1.0f);
                        }
                    }
                });
        target.setTag(TAG_SCALE_ANIMATOR, handle);
    }

    public static void animateSpringTranslationToZero(final View target, final float startDx, final float startDy) {
        if (target == null) return;
        Object oldTag = target.getTag(TAG_TRANSLATE_SPRING);
        if (oldTag instanceof SpringHandle) {
            ((SpringHandle) oldTag).cancel();
        }
        target.animate().cancel();
        target.setTranslationX(startDx);
        target.setTranslationY(startDy);
        SpringHandle handle = startSpring(
                0f, 1f, 0f, 350f, 0.78f, 0.002f,
                new SpringListener() {
                    @Override
                    public void onUpdate(float t) {
                        float inv = 1f - t;
                        target.setTranslationX(startDx * inv);
                        target.setTranslationY(startDy * inv);
                    }

                    @Override
                    public void onEnd(boolean canceled) {
                        target.setTag(TAG_TRANSLATE_SPRING, null);
                        if (!canceled) {
                            target.setTranslationX(0f);
                            target.setTranslationY(0f);
                        }
                    }
                });
        target.setTag(TAG_TRANSLATE_SPRING, handle);
    }

    public static void animateFolderPopIn(final View dialogView, final float pivotX, final float pivotY) {
        if (dialogView == null) return;
        Object old = dialogView.getTag(TAG_POPUP_ANIMATOR);
        if (old instanceof ValueAnimator) {
            ((ValueAnimator) old).cancel();
        } else if (old instanceof SpringHandle) {
            ((SpringHandle) old).cancel();
        }
        dialogView.animate().cancel();
        dialogView.setPivotX(pivotX);
        dialogView.setPivotY(pivotY);
        final float density = dialogView.getResources().getDisplayMetrics().density;
        final float startScale = 0.36f;
        final float[] morphProgress = new float[]{0f};
        final float startCornerPx = 18f * density;
        final float endCornerPx = 28f * density;

        dialogView.setClipToOutline(true);
        dialogView.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                float t = Math.max(0f, Math.min(1f, morphProgress[0]));
                float r = startCornerPx + (endCornerPx - startCornerPx) * t;
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
            }
        });
        applyFolderSharedElementChildren(dialogView, 0f);
        dialogView.setScaleX(startScale);
        dialogView.setScaleY(startScale);
        dialogView.setAlpha(0f);

        final Runnable launchSpring = new Runnable() {
            @Override
            public void run() {
                dialogView.setPivotX(pivotX);
                dialogView.setPivotY(pivotY);
                DisplayRefreshHelper.requestInteractiveBoost(dialogView.getContext(), true);
                DisplayRefreshHelper.boostPopupSurface(dialogView, true);
                SpringHandle handle = startSpring(
                        0f, 1f, 0f, 350f, 0.77f, 0.002f,
                        new SpringListener() {
                            @Override
                            public void onUpdate(float value) {
                                morphProgress[0] = value;
                                float s = startScale + (1f - startScale) * Math.max(0f, value);
                                dialogView.setScaleX(s);
                                dialogView.setScaleY(s);
                                dialogView.setAlpha(Math.max(0f, Math.min(1f, value * 2.1f)));
                                dialogView.invalidateOutline();
                                applyFolderSharedElementChildren(dialogView, value);
                            }

                            @Override
                            public void onEnd(boolean canceled) {
                                dialogView.setTag(TAG_POPUP_ANIMATOR, null);
                                if (!canceled) {
                                    morphProgress[0] = 1f;
                                    dialogView.setScaleX(1.0f);
                                    dialogView.setScaleY(1.0f);
                                    dialogView.setAlpha(1.0f);
                                    dialogView.invalidateOutline();
                                    applyFolderSharedElementChildren(dialogView, 1f);
                                }
                                DisplayRefreshHelper.requestInteractiveBoost(dialogView.getContext(), false);
                            }
                        });
                dialogView.setTag(TAG_POPUP_ANIMATOR, handle);
            }
        };
        final ViewTreeObserver vto = dialogView.getViewTreeObserver();
        if (vto.isAlive()) {
            vto.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    ViewTreeObserver currVto = dialogView.getViewTreeObserver();
                    if (currVto.isAlive()) {
                        currVto.removeOnPreDrawListener(this);
                    }
                    launchSpring.run();
                    return true;
                }
            });
        } else {
            dialogView.post(launchSpring);
        }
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
        } else if (old instanceof SpringHandle) {
            ((SpringHandle) old).cancel();
        }
        dialogView.animate().cancel();
        dialogView.setPivotX(pivotX);
        dialogView.setPivotY(pivotY);
        final float density = dialogView.getResources().getDisplayMetrics().density;
        final float startCornerPx = 18f * density;
        final float endCornerPx = 28f * density;
        final float[] morphProgress = new float[]{1f};
        dialogView.setClipToOutline(true);
        dialogView.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                float t = Math.max(0f, Math.min(1f, morphProgress[0]));
                float r = startCornerPx + (endCornerPx - startCornerPx) * t;
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
            }
        });

        DisplayRefreshHelper.requestInteractiveBoost(dialogView.getContext(), true);
        SpringHandle handle = startSpring(
                1f, 0f, 0f, 620f, 0.88f, 0.006f,
                new SpringListener() {
                    @Override
                    public void onUpdate(float t) {
                        float clamped = Math.max(0f, Math.min(1f, t));
                        morphProgress[0] = clamped;
                        float s = 0.36f + (capturedScale - 0.36f) * clamped;
                        dialogView.setScaleX(s);
                        dialogView.setScaleY(s);
                        dialogView.setAlpha(Math.max(0f, Math.min(1f, capturedAlpha * clamped * 1.4f)));
                        dialogView.invalidateOutline();
                        applyFolderSharedElementChildren(dialogView, clamped);
                    }

                    @Override
                    public void onEnd(boolean canceled) {
                        dialogView.setTag(TAG_POPUP_ANIMATOR, null);
                        DisplayRefreshHelper.requestInteractiveBoost(dialogView.getContext(), false);
                        if (!canceled) {
                            dialogView.setScaleX(0.36f);
                            dialogView.setScaleY(0.36f);
                            dialogView.setAlpha(0f);
                            if (onFinished != null) {
                                onFinished.run();
                            }
                        }
                    }
                });
        dialogView.setTag(TAG_POPUP_ANIMATOR, handle);
    }

    private static void applyFolderSharedElementChildren(View dialogView, float t) {
        if (dialogView == null) return;
        float clampedT = Math.max(0f, Math.min(1.1f, t));
        View title = dialogView.findViewById(R.id.et_folder_title);
        if (title != null) {
            title.setAlpha(Math.max(0f, Math.min(1f, (clampedT - 0.18f) * 1.35f)));
            title.setTranslationY((1f - Math.min(1f, clampedT)) * (-6f * dialogView.getResources().getDisplayMetrics().density));
        }
        View dots = dialogView.findViewById(R.id.ll_folder_dots);
        if (dots != null) {
            dots.setAlpha(Math.max(0f, Math.min(1f, (clampedT - 0.25f) * 1.4f)));
        }
        View pager = dialogView.findViewById(R.id.pager_folder_apps);
        if (pager instanceof ViewGroup) {
            GridView gv = findFirstVisibleGrid((ViewGroup) pager);
            if (gv != null && gv.getWidth() > 0 && gv.getHeight() > 0) {
                float cx = gv.getWidth() * 0.5f;
                float cy = gv.getHeight() * 0.5f;
                float inv = 1f - clampedT;
                for (int i = 0; i < gv.getChildCount(); i++) {
                    View cell = gv.getChildAt(i);
                    if (cell == null) continue;
                    float icx = (cell.getLeft() + cell.getRight()) * 0.5f;
                    float icy = (cell.getTop() + cell.getBottom()) * 0.5f;
                    cell.setTranslationX((cx - icx) * 0.42f * inv);
                    cell.setTranslationY((cy - icy) * 0.42f * inv);
                    float cs = 0.62f + 0.38f * Math.max(0f, clampedT);
                    cell.setScaleX(cs);
                    cell.setScaleY(cs);
                    View lbl = cell.findViewById(R.id.tv_app_label);
                    if (lbl != null) {
                        lbl.setAlpha(Math.max(0f, Math.min(1f, (clampedT - 0.22f) * 1.35f)));
                    }
                }
            }
        }
    }

    private static GridView findFirstVisibleGrid(ViewGroup vg) {
        if (vg == null) return null;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if (c instanceof GridView) return (GridView) c;
            if (c instanceof ViewGroup) {
                GridView found = findFirstVisibleGrid((ViewGroup) c);
                if (found != null) return found;
            }
        }
        return null;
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
            int style = LauncherTheme.getActiveSurfaceStyle(targetView.getContext());
            int quantizedStep = (radiusDp <= 0.4f) ? 0 : Math.max(1, Math.round(radiusDp * 2f));
            int tagSig = (quantizedStep << 3) | (style & 7);
            Object prev = targetView.getTag(TAG_VIEW_BLUR_DP);
            if (prev instanceof Integer) {
                if ((Integer) prev == tagSig) return;
            } else if (quantizedStep == 0) {
                return;
            }
            targetView.setTag(TAG_VIEW_BLUR_DP, tagSig);
            // Native RenderEffect path (Android 12+) with saturation chain boost for Glass/Blur modes
            try {
                if (!checkedRenderEffect) {
                    checkedRenderEffect = true;
                    Class<?> reClass = Class.forName("android.graphics.RenderEffect");
                    Class<?> tmClass = Class.forName("android.graphics.Shader$TileMode");
                    cachedClampTileMode = Enum.valueOf((Class) tmClass, "CLAMP");
                    cachedCreateBlurEffect = reClass.getMethod("createBlurEffect", float.class, float.class, tmClass);
                    cachedSetRenderEffect = View.class.getMethod("setRenderEffect", reClass);
                    try {
                        cachedCreateColorFilterEffect = reClass.getMethod("createColorFilterEffect", ColorFilter.class);
                        cachedCreateChainEffect = reClass.getMethod("createChainEffect", reClass, reClass);
                    } catch (Throwable ignored) {}
                }
                if (cachedSetRenderEffect == null || cachedCreateBlurEffect == null) return;
                if (radiusDp <= 0.4f) {
                    cachedSetRenderEffect.invoke(targetView, new Object[]{null});
                } else {
                    float rPx = radiusDp * targetView.getResources().getDisplayMetrics().density;
                    Object blurEffect = cachedCreateBlurEffect.invoke(null, rPx, rPx, cachedClampTileMode);
                    Object finalEffect = blurEffect;
                    if (cachedCreateColorFilterEffect != null && cachedCreateChainEffect != null
                            && LauncherTheme.isLiquidGlass(style)) {
                        float sat = 1.18f;
                        ColorMatrix cm = new ColorMatrix();
                        cm.setSaturation(sat);
                        Object satEffect = cachedCreateColorFilterEffect.invoke(null, new ColorMatrixColorFilter(cm));
                        if (satEffect != null) {
                            finalEffect = cachedCreateChainEffect.invoke(null, blurEffect, satEffect);
                        }
                    }
                    cachedSetRenderEffect.invoke(targetView, finalEffect);
                }
            } catch (Throwable ignored) {}
        } else {
            // Subtle tonal scrim fallback (Android 11 / API 30) — zero GPU blur cost
            if (radiusDp > 0.4f) {
                if (!softBlurPrepared) {
                    prepareSolidScrim(targetView);
                }
                if (softBlurOverlay != null) {
                    float fraction = Math.min(1f, radiusDp / SOFT_BLUR_MAX_DP);
                    int alpha = (int) (fraction * 0.28f * 255);
                    boolean isNight = LauncherTheme.isNightMode(targetView.getContext());
                    int tintBase = LauncherTheme.resolveSystemColor(
                            targetView.getContext(),
                            isNight ? "system_accent2_800" : "system_neutral1_100",
                            isNight ? 0xFF1A222E : 0xFFEAF0FA);
                    softBlurOverlay.setBackgroundColor(LauncherTheme.withAlpha(tintBase, alpha));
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
    private static final int TAG_FLOATING_CORNER_RADIUS_PX = 0x7F0A0093;
    private static final int TAG_FLOATING_CORNER_LISTENER = 0x7F0A0094;
    private static final int TAG_LAST_APPLIED_SURFACE_CORNER = 0x7F0A0095;
    private static final int TAG_LAST_APPLIED_BBD_CORNER = 0x7F0A0096;
    private static boolean checkedSurfaceBlurMethod = false;
    private static Method cachedGetViewRootImpl = null;
    private static Method cachedGetSurfaceControl = null;
    private static java.lang.reflect.Constructor<?> cachedTxCtor = null;
    private static Method cachedTxSetBgBlur = null;
    private static Method cachedTxSetCornerRadius = null;
    private static Method cachedTxApply = null;
    private static boolean checkedBlurDrawableMethods = false;
    private static Method cachedBlurSetCornerRadius1 = null;
    private static Method cachedBlurSetCornerRadius4 = null;
    private static Field cachedBlurCornerTLField = null;
    private static Field cachedDecorBlurDrawableField = null;

    private static void ensureSurfaceBlurMethods() {
        if (checkedSurfaceBlurMethod) return;
        checkedSurfaceBlurMethod = true;
        try {
            cachedGetViewRootImpl = View.class.getMethod("getViewRootImpl");
            Class<?> vriCls = Class.forName("android.view.ViewRootImpl");
            cachedGetSurfaceControl = vriCls.getMethod("getSurfaceControl");
            Class<?> scCls = Class.forName("android.view.SurfaceControl");
            Class<?> txCls = Class.forName("android.view.SurfaceControl$Transaction");
            cachedTxCtor = txCls.getConstructor();
            cachedTxSetBgBlur = txCls.getMethod("setBackgroundBlurRadius", scCls, int.class);
            try {
                cachedTxSetCornerRadius = txCls.getMethod("setCornerRadius", scCls, float.class);
            } catch (Throwable ignored) {}
            cachedTxApply = txCls.getMethod("apply");
        } catch (Throwable ignored) {}
    }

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
            ensureSurfaceBlurMethods();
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
     * Applies true hardware SurfaceFlinger rounded-corner background blur onto a floating Dialog Window
     * strictly within its rounded card bounds, keeping surrounding desktop sharp and un-dimmed.
     */
    public static void applyFloatingDialogCornerBlur(Window window, float cornerDp, boolean enabled) {
        if (window == null) return;
        try {
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = window.getAttributes();
            if (lp != null) {
                lp.dimAmount = 0f;
                window.setAttributes(lp);
            }
        } catch (Throwable ignored) {}
        if (!enabled || Build.VERSION.SDK_INT < 31) {
            try {
                window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            } catch (Throwable ignored) {}
            clearFloatingDialogBlurListener(window);
            View decorOff = window.getDecorView();
            if (decorOff != null) {
                applySurfaceCornerRadius(decorOff, 0f);
            }
            setWindowBackgroundBlurRadius(window, 0);
            return;
        }
        try {
            float density = window.getContext().getResources().getDisplayMetrics().density;
            float mult = Math.max(0.5f, Math.min(1.6f, LawnchairPrefsHelper.getGlassBlurStrengthPct(window.getContext()) / 100f));
            float blurDp = (LauncherTheme.isLiquidGlassIos(window.getContext()) ? 44f : 34f) * mult;
            float cornerPx = cornerDp * density;
            window.setBackgroundDrawable(LauncherTheme.makeRoundedRectDrawable(
                    0x01FFFFFF, Color.TRANSPARENT, cornerPx, 0f));
            setWindowBackgroundBlurRadius(window, Math.round(blurDp * density));
            View decor = window.getDecorView();
            if (decor != null) {
                decor.setTag(TAG_FLOATING_CORNER_RADIUS_PX, cornerPx);
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Enforces exact rounded-corner clipping on both Android 12–17 BackgroundBlurDrawable and
     * the floating Dialog's SurfaceControl after show(), preventing square blur corners outside cards.
     */
    public static void syncFloatingDialogRoundedBlur(final Window window, float cornerDp, boolean enabled) {
        if (window == null) return;
        final View decor = window.getDecorView();
        if (decor == null) return;
        if (!enabled || Build.VERSION.SDK_INT < 31) {
            clearFloatingDialogBlurListener(window);
            applySurfaceCornerRadius(decor, 0f);
            return;
        }
        float density = window.getContext().getResources().getDisplayMetrics().density;
        final float radiusPx = Math.max(0f, cornerDp * density);
        decor.setTag(TAG_FLOATING_CORNER_RADIUS_PX, radiusPx);
        applyFloatingBlurCornersNow(decor, radiusPx);

        if (!(decor.getTag(TAG_FLOATING_CORNER_LISTENER) instanceof ViewTreeObserver.OnPreDrawListener)) {
            ViewTreeObserver.OnPreDrawListener preDraw = new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    Object rObj = decor.getTag(TAG_FLOATING_CORNER_RADIUS_PX);
                    float r = (rObj instanceof Float) ? (Float) rObj : radiusPx;
                    applyFloatingBlurCornersNow(decor, r);
                    return true;
                }
            };
            decor.setTag(TAG_FLOATING_CORNER_LISTENER, preDraw);
            decor.getViewTreeObserver().addOnPreDrawListener(preDraw);
        }
    }

    public static void clearFloatingDialogBlurListener(Window window) {
        if (window == null) return;
        View decor = window.getDecorView();
        if (decor == null) return;
        Object tag = decor.getTag(TAG_FLOATING_CORNER_LISTENER);
        if (tag instanceof ViewTreeObserver.OnPreDrawListener) {
            try {
                decor.getViewTreeObserver().removeOnPreDrawListener((ViewTreeObserver.OnPreDrawListener) tag);
            } catch (Throwable ignored) {}
        }
        decor.setTag(TAG_FLOATING_CORNER_LISTENER, null);
        decor.setTag(TAG_LAST_APPLIED_SURFACE_CORNER, null);
        decor.setTag(TAG_LAST_APPLIED_BBD_CORNER, null);
    }

    private static void applyFloatingBlurCornersNow(View decor, float radiusPx) {
        if (decor == null || Build.VERSION.SDK_INT < 31) return;
        try {
            applyBlurCornerToDrawableTree(decor, decor.getBackground(), radiusPx);
            if (!checkedBlurDrawableMethods) {
                checkedBlurDrawableMethods = true;
                try {
                    Class<?> decorCls = Class.forName("com.android.internal.policy.DecorView");
                    cachedDecorBlurDrawableField = decorCls.getDeclaredField("mBackgroundBlurDrawable");
                    cachedDecorBlurDrawableField.setAccessible(true);
                } catch (Throwable ignored) {}
            }
            if (cachedDecorBlurDrawableField != null && decor.getClass().getName().endsWith("DecorView")) {
                Object bbd = cachedDecorBlurDrawableField.get(decor);
                if (bbd instanceof Drawable) {
                    applyBlurCornerToSingleDrawable(decor, (Drawable) bbd, radiusPx);
                }
            }
        } catch (Throwable ignored) {}
        applySurfaceCornerRadius(decor, radiusPx);
    }

    private static void applyBlurCornerToDrawableTree(View decor, Drawable d, float radiusPx) {
        if (d == null) return;
        applyBlurCornerToSingleDrawable(decor, d, radiusPx);
        if (d instanceof LayerDrawable) {
            LayerDrawable ld = (LayerDrawable) d;
            for (int i = 0; i < ld.getNumberOfLayers(); i++) {
                applyBlurCornerToDrawableTree(decor, ld.getDrawable(i), radiusPx);
            }
        }
    }

    private static void applyBlurCornerToSingleDrawable(View decor, Drawable d, float radiusPx) {
        if (d == null || !d.getClass().getName().contains("BackgroundBlurDrawable")) return;
        try {
            if (cachedBlurSetCornerRadius4 == null && cachedBlurSetCornerRadius1 == null
                    && decor.getTag(TAG_LAST_APPLIED_BBD_CORNER) == null) {
                Class<?> cls = d.getClass();
                try {
                    cachedBlurSetCornerRadius4 = cls.getMethod("setCornerRadius", float.class, float.class, float.class, float.class);
                } catch (Throwable ignored) {}
                try {
                    cachedBlurSetCornerRadius1 = cls.getMethod("setCornerRadius", float.class);
                } catch (Throwable ignored) {}
            }
            // Avoid infinite invalidateSelf()->onPreDraw loops when radius is already active
            int sig = System.identityHashCode(d) * 31 + Float.floatToRawIntBits(radiusPx);
            Object prev = decor.getTag(TAG_LAST_APPLIED_BBD_CORNER);
            if (prev instanceof Integer && ((Integer) prev) == sig) {
                return;
            }
            decor.setTag(TAG_LAST_APPLIED_BBD_CORNER, sig);
            if (cachedBlurSetCornerRadius4 != null) {
                cachedBlurSetCornerRadius4.invoke(d, radiusPx, radiusPx, radiusPx, radiusPx);
            } else if (cachedBlurSetCornerRadius1 != null) {
                cachedBlurSetCornerRadius1.invoke(d, radiusPx);
            }
        } catch (Throwable ignored) {}
    }

    private static void applySurfaceCornerRadius(View decor, float radiusPx) {
        if (decor == null || Build.VERSION.SDK_INT < 31) return;
        int w = decor.getWidth();
        int h = decor.getHeight();
        if (w <= 0 || h <= 0) return;
        try {
            ensureSurfaceBlurMethods();
            if (cachedTxSetCornerRadius == null || cachedGetViewRootImpl == null
                    || cachedGetSurfaceControl == null || cachedTxCtor == null || cachedTxApply == null) {
                return;
            }
            Object vri = cachedGetViewRootImpl.invoke(decor);
            if (vri != null) {
                Object sc = cachedGetSurfaceControl.invoke(vri);
                if (sc != null) {
                    int[] prev = (decor.getTag(TAG_LAST_APPLIED_SURFACE_CORNER) instanceof int[])
                            ? (int[]) decor.getTag(TAG_LAST_APPLIED_SURFACE_CORNER)
                            : null;
                    int rBits = Float.floatToRawIntBits(radiusPx);
                    int scId = System.identityHashCode(sc);
                    if (prev != null && prev.length == 4
                            && prev[0] == w && prev[1] == h && prev[2] == rBits && prev[3] == scId) {
                        return;
                    }
                    Object tx = cachedTxCtor.newInstance();
                    cachedTxSetCornerRadius.invoke(tx, sc, radiusPx);
                    cachedTxApply.invoke(tx);
                    decor.setTag(TAG_LAST_APPLIED_SURFACE_CORNER, new int[]{w, h, rBits, scId});
                }
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Legacy hook kept as safe no-op: painting a bitmap from homeScreen overwrote translucent glass
     * with an opaque flat block; floating Liquid Glass now uses real hardware Window blur instead.
     */
    public static void applyInCardFrostedGlass(
            final View cardView,
            final View backdropSourceView,
            final boolean isNight,
            final float cornerDp) {
        // Real per-window hardware SurfaceFlinger blur is applied by FloatingGlassPopup / Dialog hosts.
    }
}
