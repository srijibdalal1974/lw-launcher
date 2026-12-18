package com.custom.pixellauncher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.HorizontalScrollView;

/**
 * Custom paged HorizontalScrollView for smooth, snap-accurate Pixel-style home screen paging.
 * Disables native OverScroller coasting and drives transitions with VelocityTracker + quintic ease-out.
 */
public class SmoothHomePager extends HorizontalScrollView {

    public interface OnPageSnapListener {
        void onSnapToPage(int targetPage, float velocityPxPerSec);
    }

    public interface PagingMetricsProvider {
        int getPageWidth();
        int getPageCount();
    }

    public interface OnLeftEdgeFeedListener {
        boolean isLeftFeedEnabled();
        void onLeftFeedDragProgress(float dragPx);
        void onLeftFeedDragRelease(float velocityX, float dragPx);
    }

    private static final TimeInterpolator QUINTIC_EASE_OUT = new TimeInterpolator() {
        @Override
        public float getInterpolation(float t) {
            return (float) (1.0 - Math.pow(1.0 - t, 4.2));
        }
    };

    private int touchSlop;
    private int minFlingVelocity;
    private int maxFlingVelocity;

    private float downRawX;
    private float downRawY;
    private float lastMoveRawX;
    private float leftFeedAnchorRawX;
    private int downScrollX;
    private int startPage;
    private boolean isPaging = false;
    private boolean dragBlocked = false;
    private float overscrollPx = 0f;
    private float maxOverscrollPx = 42f;

    private VelocityTracker velocityTracker;
    private UiMotion.SpringHandle snapSpring;
    private OnPageSnapListener onPageSnapListener;
    private PagingMetricsProvider metricsProvider;
    private OnLeftEdgeFeedListener leftFeedListener;
    private float leftFeedDragPx = 0f;
    private boolean isDraggingLeftFeed = false;
    private boolean infiniteScrollEnabled = false;

    public void setInfiniteScrollEnabled(boolean enabled) {
        this.infiniteScrollEnabled = enabled;
    }

    public void setOnLeftEdgeFeedListener(OnLeftEdgeFeedListener listener) {
        this.leftFeedListener = listener;
    }

    public SmoothHomePager(Context context) {
        super(context);
        init(context);
    }

    public SmoothHomePager(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public SmoothHomePager(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        ViewConfiguration vc = ViewConfiguration.get(context);
        touchSlop = vc.getScaledTouchSlop();
        minFlingVelocity = Math.max(vc.getScaledMinimumFlingVelocity() * 3, 460);
        maxFlingVelocity = vc.getScaledMaximumFlingVelocity();
        maxOverscrollPx = 28f * context.getResources().getDisplayMetrics().density;
        setHorizontalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
    }

    private void applyOverscrollTranslation(float tx) {
        overscrollPx = tx;
        if (getChildCount() > 0) {
            getChildAt(0).setTranslationX(tx);
        }
    }

    private void releaseOverscrollSpring() {
        if (getChildCount() == 0) {
            overscrollPx = 0f;
            return;
        }
        final View child = getChildAt(0);
        final float startTx = child.getTranslationX();
        if (Math.abs(overscrollPx) > 0.5f || Math.abs(startTx) > 0.5f) {
            overscrollPx = 0f;
            cancelSnapAnimation();
            snapSpring = UiMotion.startSpring(
                    startTx, 0f, 0f, 520f, 0.78f, 0.4f,
                    new UiMotion.SpringListener() {
                        @Override
                        public void onUpdate(float value) {
                            child.setTranslationX(value);
                        }

                        @Override
                        public void onEnd(boolean canceled) {
                            snapSpring = null;
                            child.setTranslationX(0f);
                        }
                    });
        } else {
            overscrollPx = 0f;
            child.setTranslationX(0f);
        }
    }

    public void setOnPageSnapListener(OnPageSnapListener listener) {
        this.onPageSnapListener = listener;
    }

    public void setPagingMetricsProvider(PagingMetricsProvider provider) {
        this.metricsProvider = provider;
    }

    public void setDragBlocked(boolean blocked) {
        this.dragBlocked = blocked;
        if (blocked) {
            isPaging = false;
            if (isDraggingLeftFeed) {
                isDraggingLeftFeed = false;
                leftFeedDragPx = 0f;
                if (leftFeedListener != null) {
                    leftFeedListener.onLeftFeedDragRelease(-500f, 0f);
                }
            }
            recycleVelocityTracker();
        }
    }

    public boolean isPaging() {
        return isPaging;
    }

    public boolean isAnimatingSnap() {
        return snapSpring != null && snapSpring.isRunning();
    }

    @Override
    public void fling(int velocityX) {
        // Intentionally disabled: page transitions are driven deterministically on release.
    }

    private int getResolvedPageWidth() {
        if (metricsProvider != null) {
            int w = metricsProvider.getPageWidth();
            if (w > 0) return w;
        }
        return Math.max(1, getWidth());
    }

    private int getResolvedPageCount() {
        if (metricsProvider != null) {
            int c = metricsProvider.getPageCount();
            if (c > 0) return c;
        }
        if (getChildCount() > 0 && getChildAt(0) instanceof ViewGroup) {
            return Math.max(1, ((ViewGroup) getChildAt(0)).getChildCount());
        }
        return 1;
    }

    private int clampPage(int page) {
        int count = getResolvedPageCount();
        return Math.max(0, Math.min(count - 1, page));
    }

    private void initOrResetVelocityTracker(MotionEvent ev) {
        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain();
        } else {
            velocityTracker.clear();
        }
        addScreenMovementToTracker(ev);
    }

    private void addMovementToTracker(MotionEvent ev) {
        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain();
        }
        addScreenMovementToTracker(ev);
    }

    private void addScreenMovementToTracker(MotionEvent ev) {
        if (velocityTracker == null || ev == null) return;
        MotionEvent screenEv = MotionEvent.obtain(ev);
        screenEv.setLocation(ev.getRawX(), ev.getRawY());
        velocityTracker.addMovement(screenEv);
        screenEv.recycle();
    }

    private void recycleVelocityTracker() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }

    public void cancelSnapAnimation() {
        if (snapSpring != null) {
            snapSpring.cancel();
            snapSpring = null;
        }
    }

    private void setPagesHardwareLayer(boolean enabled) {
        if (getChildCount() == 0 || !(getChildAt(0) instanceof ViewGroup)) return;
        ViewGroup container = (ViewGroup) getChildAt(0);
        int layerType = enabled ? View.LAYER_TYPE_HARDWARE : View.LAYER_TYPE_NONE;
        for (int i = 0; i < container.getChildCount(); i++) {
            View page = container.getChildAt(i);
            if (page.getLayerType() != layerType) {
                page.setLayerType(layerType, null);
            }
        }
    }

    public void smoothScrollToPage(final int targetPage, final float velocityPxPerSec) {
        final int clampedPage = clampPage(targetPage);
        if (!isLaidOut()) {
            post(new Runnable() {
                @Override
                public void run() {
                    scrollTo(clampedPage * getResolvedPageWidth(), 0);
                }
            });
            return;
        }
        int pageW = getResolvedPageWidth();
        final int targetX = clampedPage * pageW;
        final int currentX = getScrollX();

        cancelSnapAnimation();
        if (currentX == targetX) {
            setPagesHardwareLayer(false);
            return;
        }

        int distance = Math.abs(targetX - currentX);
        DisplayRefreshHelper.requestInteractiveBoost(getContext(), true);
        DisplayRefreshHelper.setFrameContentVelocity(this, Math.abs(velocityPxPerSec) > 10f ? velocityPxPerSec : distance * 4f);
        setPagesHardwareLayer(true);

        // Negate touch velocityX so leftward finger flings (vx < 0) propel scrollX rightward smoothly
        float clampedInitVel = Math.max(-7500f, Math.min(7500f, -velocityPxPerSec));
        final UiMotion.SpringHandle[] holder = new UiMotion.SpringHandle[1];
        holder[0] = UiMotion.startSpring(
                currentX, targetX, clampedInitVel, 360f, 0.79f, 0.8f,
                new UiMotion.SpringListener() {
                    @Override
                    public void onUpdate(float value) {
                        scrollTo(Math.round(value), 0);
                    }

                    @Override
                    public void onEnd(boolean canceled) {
                        if (snapSpring == holder[0]) {
                            snapSpring = null;
                        }
                        if (!canceled) {
                            scrollTo(targetX, 0);
                        }
                        setPagesHardwareLayer(false);
                        DisplayRefreshHelper.setFrameContentVelocity(SmoothHomePager.this, 0f);
                        DisplayRefreshHelper.requestInteractiveBoost(getContext(), false);
                    }
                });
        snapSpring = holder[0];
    }

    private int computeScrollDuration(int distancePx, int pageW, float absVelocity) {
        float halfW = Math.max(1f, pageW * 0.5f);
        float distanceRatio = Math.min(1.0f, distancePx / (float) Math.max(1, pageW));
        int baseDuration;
        if (absVelocity > minFlingVelocity) {
            float effectiveVel = Math.min(absVelocity, maxFlingVelocity * 0.6f);
            baseDuration = Math.round(1000f * (distancePx / Math.max(effectiveVel, halfW * 3.0f)));
            baseDuration = Math.max(170, Math.min(270, baseDuration + 100));
        } else {
            baseDuration = Math.round(160 + distanceRatio * 115);
        }
        return DisplayRefreshHelper.scaleDurationMs(Math.max(160, Math.min(280, baseDuration)));
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        boolean singlePageLeftFeed = (getResolvedPageCount() <= 1 && leftFeedListener != null && leftFeedListener.isLeftFeedEnabled());
        if (dragBlocked || (getResolvedPageCount() <= 1 && !singlePageLeftFeed)) {
            isPaging = false;
            return false;
        }

        final int action = ev.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                cancelSnapAnimation();
                downRawX = ev.getRawX();
                downRawY = ev.getRawY();
                lastMoveRawX = downRawX;
                leftFeedAnchorRawX = downRawX;
                downScrollX = getScrollX();
                startPage = clampPage(Math.round((float) downScrollX / getResolvedPageWidth()));
                isPaging = false;
                isDraggingLeftFeed = false;
                leftFeedDragPx = 0f;
                initOrResetVelocityTracker(ev);
                break;

            case MotionEvent.ACTION_MOVE:
                addMovementToTracker(ev);
                float curRawX = ev.getRawX();
                float rawDx = curRawX - downRawX;
                float dx = Math.abs(rawDx);
                float dy = Math.abs(ev.getRawY() - downRawY);
                if (dx > touchSlop && dx > dy * 0.85f) {
                    if (singlePageLeftFeed && rawDx < 0) {
                        return false;
                    }
                    isPaging = true;
                    lastMoveRawX = curRawX;
                    leftFeedAnchorRawX = curRawX;
                    setPagesHardwareLayer(true);
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    return true;
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                float endDx = Math.abs(ev.getRawX() - downRawX);
                float endDy = Math.abs(ev.getRawY() - downRawY);
                boolean movedOnEnd = (action == MotionEvent.ACTION_UP)
                        && (Math.hypot(endDx, endDy) > touchSlop);
                isPaging = false;
                isDraggingLeftFeed = false;
                leftFeedDragPx = 0f;
                recycleVelocityTracker();
                setPagesHardwareLayer(false);
                if (movedOnEnd) {
                    return true;
                }
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        boolean singlePageLeftFeed = (getResolvedPageCount() <= 1 && leftFeedListener != null && leftFeedListener.isLeftFeedEnabled());
        if (dragBlocked || (getResolvedPageCount() <= 1 && !singlePageLeftFeed)) {
            isPaging = false;
            return false;
        }

        final int action = ev.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                cancelSnapAnimation();
                downRawX = ev.getRawX();
                downRawY = ev.getRawY();
                lastMoveRawX = downRawX;
                leftFeedAnchorRawX = downRawX;
                downScrollX = getScrollX();
                startPage = clampPage(Math.round((float) downScrollX / getResolvedPageWidth()));
                isPaging = false;
                isDraggingLeftFeed = false;
                leftFeedDragPx = 0f;
                initOrResetVelocityTracker(ev);
                return true;

            case MotionEvent.ACTION_MOVE:
                addMovementToTracker(ev);
                float rawX = ev.getRawX();
                if (!isPaging) {
                    float rawDx = rawX - downRawX;
                    float dx = Math.abs(rawDx);
                    float dy = Math.abs(ev.getRawY() - downRawY);
                    if (dx > touchSlop && dx > dy * 0.85f) {
                        if (singlePageLeftFeed && rawDx < 0) {
                            return false;
                        }
                        isPaging = true;
                        lastMoveRawX = rawX;
                        leftFeedAnchorRawX = rawX;
                        setPagesHardwareLayer(true);
                        if (getParent() != null) {
                            getParent().requestDisallowInterceptTouchEvent(true);
                        }
                    }
                }
                if (isPaging) {
                    float deltaX = lastMoveRawX - rawX;
                    lastMoveRawX = rawX;
                    int pageW = getResolvedPageWidth();
                    int maxScrollX = Math.max(0, (getResolvedPageCount() - 1) * pageW);
                    int curX = getScrollX();

                    if (isDraggingLeftFeed) {
                        leftFeedDragPx = Math.max(0f, Math.min(pageW, rawX - leftFeedAnchorRawX));
                        if (leftFeedListener != null) {
                            leftFeedListener.onLeftFeedDragProgress(leftFeedDragPx);
                        }
                        if (leftFeedDragPx <= 0.5f && rawX <= leftFeedAnchorRawX && deltaX > 0) {
                            isDraggingLeftFeed = false;
                        }
                        return true;
                    }

                    if (overscrollPx > 0.5f && deltaX > 0) {
                        float nextOver = Math.max(0f, overscrollPx - deltaX);
                        applyOverscrollTranslation(nextOver);
                        return true;
                    } else if (overscrollPx < -0.5f && deltaX < 0) {
                        float nextOver = Math.min(0f, overscrollPx - deltaX);
                        applyOverscrollTranslation(nextOver);
                        return true;
                    }

                    int rawNextX = Math.round(curX + deltaX);
                    if (rawNextX < 0) {
                        scrollTo(0, 0);
                        if (leftFeedListener != null && leftFeedListener.isLeftFeedEnabled()) {
                            isDraggingLeftFeed = true;
                            leftFeedAnchorRawX = rawX + rawNextX;
                            leftFeedDragPx = Math.max(0f, Math.min(pageW, rawX - leftFeedAnchorRawX));
                            leftFeedListener.onLeftFeedDragProgress(leftFeedDragPx);
                        } else {
                            float over = Math.min(maxOverscrollPx, overscrollPx + (-rawNextX) * 0.28f);
                            applyOverscrollTranslation(over);
                        }
                    } else if (rawNextX > maxScrollX) {
                        scrollTo(maxScrollX, 0);
                        float over = Math.max(-maxOverscrollPx, overscrollPx - (rawNextX - maxScrollX) * 0.28f);
                        applyOverscrollTranslation(over);
                    } else {
                        if (overscrollPx != 0f) applyOverscrollTranslation(0f);
                        scrollTo(rawNextX, 0);
                    }
                    return true;
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                addMovementToTracker(ev);
                float vx = 0f;
                if (velocityTracker != null) {
                    velocityTracker.computeCurrentVelocity(1000, maxFlingVelocity);
                    vx = velocityTracker.getXVelocity();
                }
                if (isDraggingLeftFeed) {
                    float finalDrag = leftFeedDragPx;
                    isDraggingLeftFeed = false;
                    leftFeedDragPx = 0f;
                    isPaging = false;
                    recycleVelocityTracker();
                    setPagesHardwareLayer(false);
                    if (leftFeedListener != null) {
                        leftFeedListener.onLeftFeedDragRelease(vx, finalDrag);
                    }
                    return true;
                }
                float boundaryOver = overscrollPx;
                boolean hadOverscroll = Math.abs(overscrollPx) > 0.5f;
                releaseOverscrollSpring();
                boolean wasPaging = isPaging || getScrollX() != startPage * getResolvedPageWidth();
                isPaging = false;
                recycleVelocityTracker();
                int count = getResolvedPageCount();
                if (hadOverscroll && infiniteScrollEnabled && count > 1) {
                    if (startPage == count - 1 && (boundaryOver < -(maxOverscrollPx * 0.35f) || vx <= -minFlingVelocity)) {
                        UiMotion.performThresholdHaptic(this, false);
                        if (onPageSnapListener != null) {
                            onPageSnapListener.onSnapToPage(0, vx);
                        } else {
                            smoothScrollToPage(0, vx);
                        }
                        return true;
                    } else if (startPage == 0 && (boundaryOver > (maxOverscrollPx * 0.35f) || vx >= minFlingVelocity)) {
                        UiMotion.performThresholdHaptic(this, false);
                        if (onPageSnapListener != null) {
                            onPageSnapListener.onSnapToPage(count - 1, vx);
                        } else {
                            smoothScrollToPage(count - 1, vx);
                        }
                        return true;
                    }
                } else if (hadOverscroll && Math.abs(boundaryOver) > maxOverscrollPx * 0.45f) {
                    UiMotion.performThresholdHaptic(this, false);
                }
                if (wasPaging && !hadOverscroll) {
                    int targetPage = resolveTargetPage(vx);
                    if (onPageSnapListener != null) {
                        onPageSnapListener.onSnapToPage(targetPage, vx);
                    } else {
                        smoothScrollToPage(targetPage, vx);
                    }
                    return true;
                }
                setPagesHardwareLayer(false);
                if (hadOverscroll) return true;
                break;
        }
        return true;
    }

    private int resolveTargetPage(float velocityX) {
        int pageW = getResolvedPageWidth();
        int count = getResolvedPageCount();
        int curScroll = getScrollX();
        int deltaScroll = curScroll - (startPage * pageW);

        int targetPage = startPage;
        if (Math.abs(velocityX) >= minFlingVelocity) {
            if (velocityX > 0) {
                targetPage = (curScroll <= startPage * pageW)
                        ? startPage - 1
                        : (int) Math.floor((float) curScroll / pageW);
            } else {
                targetPage = (curScroll >= startPage * pageW)
                        ? startPage + 1
                        : (int) Math.ceil((float) curScroll / pageW);
            }
        } else {
            if (deltaScroll <= -(pageW * 0.28f)) {
                targetPage = startPage - 1;
            } else if (deltaScroll >= (pageW * 0.28f)) {
                targetPage = startPage + 1;
            }
        }
        if (infiniteScrollEnabled && count > 1) {
            if (targetPage < 0) return count - 1;
            if (targetPage >= count) return 0;
        }
        return Math.max(0, Math.min(count - 1, targetPage));
    }
}
