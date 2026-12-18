package com.custom.pixellauncher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.AbsListView;
import android.widget.EditText;

/**
 * Interactive Pixel-style App Drawer controller supporting real-time vertical finger tracking,
 * mid-air holding, velocity-aware opening/closing, and conflict-free GridView scrolling.
 */
public class AppDrawerController {

    public interface Host {
        boolean canStartOpeningDrawer();
        boolean isTouchInScrollbar(float rawX, float rawY);
        void onDrawerOpenFractionChanged(float openFraction);
        void onDrawerDragStarted();
        void onDrawerDragEnded();
        void dispatchCancelToChildren(MotionEvent cancelEvent);
        void hideKeyboard();
        int getScreenHeight();
    }

    private static final int DRAG_NONE = 0;
    private static final int DRAG_OPENING = 1;
    private static final int DRAG_CLOSING = 2;

    private static final TimeInterpolator QUINTIC_EASE_OUT = new TimeInterpolator() {
        @Override
        public float getInterpolation(float t) {
            t -= 1.0f;
            return t * t * t * t * t + 1.0f;
        }
    };

    private final View homeScreen;
    private final View appDrawer;
    private final AbsListView gvApps;
    private final EditText etDrawerSearch;
    private final Host host;

    private final int touchSlop;
    private final int minFlingVelocity;
    private final int maxFlingVelocity;

    private VelocityTracker velocityTracker;
    private UiMotion.SpringHandle drawerSpring;
    private boolean isAnimatingToOpen = false;
    private boolean isAnimatingToClose = false;

    private boolean isDragging = false;
    private int dragMode = DRAG_NONE;
    private boolean eligibleForOpenDrag = false;
    private boolean eligibleForCloseDrag = false;
    private boolean isDispatchingSyntheticCancel = false;

    private float downRawX;
    private float downRawY;
    private float dragAnchorRawY;
    private float dragInitialTransY;

    public AppDrawerController(
            Context context,
            View homeScreen,
            View appDrawer,
            AbsListView gvApps,
            EditText etDrawerSearch,
            Host host) {
        this.homeScreen = homeScreen;
        this.appDrawer = appDrawer;
        this.gvApps = gvApps;
        this.etDrawerSearch = etDrawerSearch;
        this.host = host;

        ViewConfiguration vc = ViewConfiguration.get(context);
        this.touchSlop = vc.getScaledTouchSlop();
        this.minFlingVelocity = Math.max(vc.getScaledMinimumFlingVelocity() * 4, 420);
        this.maxFlingVelocity = vc.getScaledMaximumFlingVelocity();
    }

    public boolean isOpen() {
        return appDrawer != null && appDrawer.getVisibility() == View.VISIBLE && !isAnimatingToClose;
    }

    public boolean isVisibleOrAnimating() {
        return appDrawer != null && appDrawer.getVisibility() == View.VISIBLE;
    }

    public boolean isDragging() {
        return isDragging;
    }

    /**
     * Checks whether the app drawer GridView is scrolled strictly to row 0 top.
     */
    public boolean isDrawerGridAtTop() {
        if (gvApps == null || gvApps.getCount() == 0 || gvApps.getChildCount() == 0) {
            return true;
        }
        if (gvApps.getFirstVisiblePosition() > 0) {
            return false;
        }
        View firstChild = gvApps.getChildAt(0);
        return firstChild == null || firstChild.getTop() >= gvApps.getPaddingTop() - 2;
    }

    public boolean onDispatchTouchEvent(MotionEvent ev) {
        if (isDispatchingSyntheticCancel || appDrawer == null || homeScreen == null) {
            return false;
        }

        final int action = ev.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                handleActionDown(ev);
                return false;

            case MotionEvent.ACTION_MOVE:
                return handleActionMove(ev);

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                return handleActionRelease(ev);
        }
        return isDragging;
    }

    private void handleActionDown(MotionEvent ev) {
        downRawX = ev.getRawX();
        downRawY = ev.getRawY();
        isDragging = false;
        dragMode = DRAG_NONE;
        eligibleForOpenDrag = false;
        eligibleForCloseDrag = false;
        initOrResetVelocityTracker(ev);

        boolean drawerShowing = (appDrawer.getVisibility() == View.VISIBLE);
        boolean animRunning = (drawerSpring != null && drawerSpring.isRunning());

        if (animRunning) {
            // Catch the app drawer cleanly mid-animation so the user can hold it mid-air
            boolean wasOpening = isAnimatingToOpen;
            cancelAnimator();
            isDragging = true;
            dragMode = wasOpening ? DRAG_OPENING : DRAG_CLOSING;
            dragAnchorRawY = downRawY;
            dragInitialTransY = appDrawer.getTranslationY();
            enableHardwareLayers(true);
            homeScreen.setVisibility(View.VISIBLE);
            host.onDrawerDragStarted();
            return;
        }

        if (!drawerShowing) {
            if (host.canStartOpeningDrawer()) {
                eligibleForOpenDrag = true;
            }
        } else {
            boolean inScrollbar = host.isTouchInScrollbar(downRawX, downRawY);
            boolean startedInHeader = isTouchAboveGrid(downRawY);
            if (!inScrollbar && (startedInHeader || isDrawerGridAtTop())) {
                eligibleForCloseDrag = true;
            }
        }
    }

    private boolean isTouchAboveGrid(float rawY) {
        if (gvApps == null) return true;
        int[] loc = new int[2];
        gvApps.getLocationOnScreen(loc);
        return rawY < loc[1];
    }

    private boolean handleActionMove(MotionEvent ev) {
        addMovementToTracker(ev);
        float rawX = ev.getRawX();
        float rawY = ev.getRawY();
        float dx = rawX - downRawX;
        float dy = rawY - downRawY;

        if (!isDragging) {
            if (eligibleForOpenDrag) {
                if (!host.canStartOpeningDrawer()
                        || (Math.abs(dx) > touchSlop && Math.abs(dx) >= Math.abs(dy))) {
                    eligibleForOpenDrag = false;
                    return false;
                }
                if (dy < -touchSlop && Math.abs(dy) > Math.abs(dx) * 1.25f) {
                    beginInteractiveOpen(ev);
                    return true;
                }
            } else if (eligibleForCloseDrag) {
                if (dy < -touchSlop) {
                    // User is swiping bottom-to-top to scroll down inside GridView: lock out drawer closing
                    eligibleForCloseDrag = false;
                    return false;
                }
                if (Math.abs(dx) > touchSlop && Math.abs(dx) >= Math.abs(dy)) {
                    eligibleForCloseDrag = false;
                    return false;
                }
                if (dy > touchSlop && Math.abs(dy) > Math.abs(dx) * 1.25f) {
                    beginInteractiveClose(ev);
                    return true;
                }
            }
            return false;
        }

        float screenH = Math.max(1f, host.getScreenHeight());
        float newTransY = clamp(dragInitialTransY + (rawY - dragAnchorRawY), 0f, screenH);
        applyTransitionForTranslationY(newTransY, screenH);
        return true;
    }

    private void beginInteractiveOpen(MotionEvent currentEv) {
        int screenH = Math.max(1, host.getScreenHeight());
        isDragging = true;
        dragMode = DRAG_OPENING;
        eligibleForOpenDrag = false;
        dragAnchorRawY = downRawY;
        dragInitialTransY = screenH;

        resetDrawerSearchAndScrollTop();
        appDrawer.setVisibility(View.VISIBLE);
        appDrawer.requestFocus();
        homeScreen.setVisibility(View.VISIBLE);
        enableHardwareLayers(true);
        float startTransY = clamp(screenH + (currentEv.getRawY() - dragAnchorRawY), 0f, screenH);
        applyTransitionForTranslationY(startTransY, screenH);

        host.onDrawerDragStarted();
        DisplayRefreshHelper.requestInteractiveBoost(appDrawer.getContext(), true);
        sendSyntheticCancel(currentEv);
    }

    private void beginInteractiveClose(MotionEvent currentEv) {
        isDragging = true;
        dragMode = DRAG_CLOSING;
        eligibleForCloseDrag = false;
        dragAnchorRawY = downRawY;
        dragInitialTransY = appDrawer.getTranslationY();

        host.hideKeyboard();
        homeScreen.setVisibility(View.VISIBLE);
        enableHardwareLayers(true);
        float screenH = Math.max(1f, host.getScreenHeight());
        applyTransitionForTranslationY(clamp(dragInitialTransY + (currentEv.getRawY() - dragAnchorRawY), 0f, screenH), screenH);

        host.onDrawerDragStarted();
        DisplayRefreshHelper.requestInteractiveBoost(appDrawer.getContext(), true);
        sendSyntheticCancel(currentEv);
    }

    private boolean handleActionRelease(MotionEvent ev) {
        boolean wasDragging = isDragging;
        float vy = 0f;
        if (wasDragging) {
            addMovementToTracker(ev);
            if (velocityTracker != null) {
                velocityTracker.computeCurrentVelocity(1000, maxFlingVelocity);
                vy = velocityTracker.getYVelocity();
            }
        }

        int modeAtRelease = dragMode;
        isDragging = false;
        dragMode = DRAG_NONE;
        eligibleForOpenDrag = false;
        eligibleForCloseDrag = false;
        recycleVelocityTracker();

        if (!wasDragging) {
            return false;
        }

        host.onDrawerDragEnded();

        int screenH = Math.max(1, host.getScreenHeight());
        float curTransY = appDrawer.getTranslationY();
        float openFraction = 1f - (curTransY / screenH);

        boolean shouldOpen;
        if (Math.abs(vy) >= minFlingVelocity) {
            // Upward flick (vy < 0) always opens; downward flick (vy > 0) closes
            shouldOpen = (vy < 0);
        } else {
            if (modeAtRelease == DRAG_CLOSING) {
                shouldOpen = (openFraction >= 0.72f);
            } else {
                shouldOpen = (openFraction >= 0.18f);
            }
        }

        animateDrawerTo(shouldOpen, vy);
        return true;
    }

    public void open() {
        if (appDrawer == null || homeScreen == null) return;
        if (appDrawer.getVisibility() == View.VISIBLE && isAnimatingToOpen) return;
        if (appDrawer.getVisibility() == View.VISIBLE && !isAnimatingToClose && appDrawer.getTranslationY() <= 1f) {
            resetDrawerSearchAndScrollTop();
            return;
        }

        int screenH = Math.max(1, host.getScreenHeight());
        if (appDrawer.getVisibility() != View.VISIBLE) {
            resetDrawerSearchAndScrollTop();
            appDrawer.setVisibility(View.VISIBLE);
            appDrawer.requestFocus();
            applyTransitionForTranslationY(screenH, screenH);
        }
        homeScreen.setVisibility(View.VISIBLE);
        animateDrawerTo(true, 0f);
    }

    public void close() {
        if (appDrawer == null || homeScreen == null) return;
        if (appDrawer.getVisibility() != View.VISIBLE) return;
        if (isAnimatingToClose) return;

        host.hideKeyboard();
        homeScreen.setVisibility(View.VISIBLE);
        animateDrawerTo(false, 0f);
    }

    public void collapseImmediately() {
        if (appDrawer == null || homeScreen == null) return;
        cancelAnimator();
        isDragging = false;
        dragMode = DRAG_NONE;
        eligibleForOpenDrag = false;
        eligibleForCloseDrag = false;
        recycleVelocityTracker();
        enableHardwareLayers(false);
        host.hideKeyboard();
        int screenH = Math.max(1, host.getScreenHeight());
        appDrawer.setTranslationY(screenH);
        appDrawer.setAlpha(0f);
        appDrawer.setVisibility(View.GONE);
        homeScreen.setScaleX(1.0f);
        homeScreen.setScaleY(1.0f);
        homeScreen.setAlpha(1.0f);
        UiMotion.setBackdropBlurDp(homeScreen, 0f);
        UiMotion.clearSoftwareBlur();
        homeScreen.setVisibility(View.VISIBLE);
        DisplayRefreshHelper.setFrameContentVelocity(appDrawer, 0f);
        DisplayRefreshHelper.requestInteractiveBoost(appDrawer.getContext(), false);
        resetDrawerSearchAndScrollTop();
        if (gvApps != null) gvApps.setTranslationY(0f);
        host.onDrawerOpenFractionChanged(0f);
    }

    private void animateDrawerTo(final boolean open, float velocityY) {
        final int screenH = Math.max(1, host.getScreenHeight());
        final float startTransY = appDrawer.getTranslationY();
        final float targetTransY = open ? 0f : screenH;

        cancelAnimator();

        if (Math.abs(targetTransY - startTransY) < 1f) {
            applyTransitionForTranslationY(targetTransY, screenH);
            onDrawerAnimationSettled(open);
            return;
        }

        float dist = Math.abs(targetTransY - startTransY);
        isAnimatingToOpen = open;
        isAnimatingToClose = !open;
        homeScreen.setVisibility(View.VISIBLE);
        enableHardwareLayers(true);
        DisplayRefreshHelper.requestInteractiveBoost(appDrawer.getContext(), true);
        DisplayRefreshHelper.setFrameContentVelocity(appDrawer, Math.abs(velocityY) > 10f ? velocityY : dist * 4f);

        float clampedVel = Math.max(-8000f, Math.min(8000f, velocityY));
        final UiMotion.SpringHandle[] holder = new UiMotion.SpringHandle[1];
        holder[0] = UiMotion.startSpring(
                startTransY, targetTransY, clampedVel, 390f, 0.80f, 0.9f,
                new UiMotion.SpringListener() {
                    @Override
                    public void onUpdate(float transY) {
                        applyTransitionForTranslationY(clamp(transY, 0f, screenH), screenH);
                    }

                    @Override
                    public void onEnd(boolean canceled) {
                        if (drawerSpring == holder[0]) {
                            drawerSpring = null;
                        }
                        isAnimatingToOpen = false;
                        isAnimatingToClose = false;
                        if (!canceled) {
                            applyTransitionForTranslationY(targetTransY, screenH);
                            onDrawerAnimationSettled(open);
                        }
                        if (!isDragging) {
                            enableHardwareLayers(false);
                        }
                    }
                });
        drawerSpring = holder[0];
    }

    private void onDrawerAnimationSettled(boolean open) {
        DisplayRefreshHelper.setFrameContentVelocity(appDrawer, 0f);
        DisplayRefreshHelper.requestInteractiveBoost(appDrawer.getContext(), false);
        if (gvApps != null) gvApps.setTranslationY(0f);
        if (open) {
            appDrawer.setVisibility(View.VISIBLE);
            homeScreen.setVisibility(View.VISIBLE);
        } else {
            appDrawer.setVisibility(View.GONE);
            homeScreen.setVisibility(View.VISIBLE);
            resetDrawerSearchAndScrollTop();
        }
    }

    private void applyTransitionForTranslationY(float transY, float screenH) {
        appDrawer.setTranslationY(transY);
        float openFraction = clamp(1f - (transY / Math.max(1f, screenH)), 0f, 1f);
        appDrawer.setAlpha(clamp((openFraction - 0.02f) / 0.22f, 0f, 1f));
        if (gvApps != null) {
            float density = gvApps.getResources().getDisplayMetrics().density;
            gvApps.setTranslationY((1f - openFraction) * 18f * density);
        }

        float homeScale = 1.0f - (0.055f * openFraction);
        homeScreen.setScaleX(homeScale);
        homeScreen.setScaleY(homeScale);
        int style = LauncherTheme.getActiveSurfaceStyle(appDrawer.getContext());
        float fadeStrength = (style == LauncherTheme.SURFACE_LIQUID_GLASS_IOS) ? 0.74f
                : ((style == LauncherTheme.SURFACE_LIQUID_GLASS) ? 0.76f : 0.58f);
        homeScreen.setAlpha(1.0f - (fadeStrength * openFraction));
        UiMotion.setBackdropBlurDp(homeScreen, 30f * openFraction);
        host.onDrawerOpenFractionChanged(openFraction);
    }

    private int computeSettleDuration(float distancePx, float screenH, float absVelocityY) {
        float ratio = Math.min(1f, distancePx / Math.max(1f, screenH));
        int base;
        if (absVelocityY > minFlingVelocity) {
            float effectiveVel = Math.min(absVelocityY, maxFlingVelocity * 0.65f);
            int velDuration = Math.round(1000f * (distancePx / Math.max(effectiveVel, screenH * 2.5f)));
            base = Math.max(160, Math.min(280, velDuration + 90));
        } else {
            base = Math.max(170, Math.min(300, Math.round(160 + ratio * 130)));
        }
        return DisplayRefreshHelper.scaleDurationMs(base);
    }

    private void resetDrawerSearchAndScrollTop() {
        boolean rememberPos = appDrawer != null && LawnchairPrefsHelper.isDrawerRememberPosition(appDrawer.getContext());
        if (gvApps != null && !rememberPos) {
            gvApps.setSelection(0);
        }
        if (etDrawerSearch != null) {
            if (etDrawerSearch.length() > 0) {
                etDrawerSearch.setText("");
            }
            etDrawerSearch.clearFocus();
        }
        if (appDrawer != null) {
            appDrawer.requestFocus();
        }
    }

    private void sendSyntheticCancel(MotionEvent src) {
        MotionEvent cancelEvent = MotionEvent.obtain(src);
        cancelEvent.setAction(MotionEvent.ACTION_CANCEL);
        isDispatchingSyntheticCancel = true;
        try {
            host.dispatchCancelToChildren(cancelEvent);
        } finally {
            isDispatchingSyntheticCancel = false;
            cancelEvent.recycle();
        }
    }

    private void cancelAnimator() {
        if (drawerSpring != null) {
            drawerSpring.cancel();
            drawerSpring = null;
        }
        isAnimatingToOpen = false;
        isAnimatingToClose = false;
    }

    private void enableHardwareLayers(boolean enabled) {
        int layer = enabled ? View.LAYER_TYPE_HARDWARE : View.LAYER_TYPE_NONE;
        if (appDrawer.getLayerType() != layer) {
            appDrawer.setLayerType(layer, null);
        }
        if (homeScreen.getLayerType() != layer) {
            homeScreen.setLayerType(layer, null);
        }
    }

    private void initOrResetVelocityTracker(MotionEvent ev) {
        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain();
        } else {
            velocityTracker.clear();
        }
        velocityTracker.addMovement(ev);
    }

    private void addMovementToTracker(MotionEvent ev) {
        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain();
        }
        velocityTracker.addMovement(ev);
    }

    private void recycleVelocityTracker() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }

    private static float clamp(float val, float min, float max) {
        return Math.max(min, Math.min(max, val));
    }
}
