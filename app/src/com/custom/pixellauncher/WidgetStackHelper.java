package com.custom.pixellauncher;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Interactive Zero-Root Widget Stack container supporting vertical finger swipes
 * to cycle seamlessly between stacked AppWidgets while preserving native child scrolling,
 * horizontal home paging, and Pixel/Lawnchair rounded corners without any dot-handle clutter.
 */
public final class WidgetStackHelper {

    public interface StackPageChangeListener {
        void onStackIndexChanged(int newIndex);
    }

    private WidgetStackHelper() {}

    public static final class WidgetStackFrame extends FrameLayout {
        private final List<View> stackedChildViews = new ArrayList<>();
        private final LinearLayout dotsBar;
        private final int touchSlop;
        private int activeIndex = 0;
        private float downX;
        private float downY;
        private float deltaY;
        private boolean isVerticalSwipe = false;
        private int activeSwipeDir = 0;
        private UiMotion.SpringHandle activeSpring;
        private boolean roundedCornersEnabled = true;
        private float cornerRadiusPx;
        private StackPageChangeListener pageChangeListener;

        public WidgetStackFrame(Context context) {
            this(context, null);
        }

        public WidgetStackFrame(Context context, AttributeSet attrs) {
            super(context, attrs);
            this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

            float density = context.getResources().getDisplayMetrics().density;
            this.cornerRadiusPx = 22f * density;
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    if (view.getWidth() > 0 && view.getHeight() > 0) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(),
                                roundedCornersEnabled ? cornerRadiusPx : 0f);
                    }
                }
            });
            setClipToOutline(true);

            dotsBar = new LinearLayout(context);
            dotsBar.setOrientation(LinearLayout.VERTICAL);
            dotsBar.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.END | Gravity.CENTER_VERTICAL);
            dlp.rightMargin = Math.round(6 * density);
            dotsBar.setLayoutParams(dlp);
            dotsBar.setPadding(Math.round(3 * density), Math.round(5 * density),
                    Math.round(3 * density), Math.round(5 * density));
            dotsBar.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    0x55000000, 0x26FFFFFF, 10f * density, 0.7f * density));
            dotsBar.setElevation(12f);
            dotsBar.setVisibility(GONE);
        }

        public void setRoundedCornersEnabled(boolean enabled, float radiusDp) {
            float density = getResources().getDisplayMetrics().density;
            this.roundedCornersEnabled = enabled;
            this.cornerRadiusPx = Math.max(0f, radiusDp * density);
            setClipToOutline(enabled);
            invalidateOutline();
        }

        public void setStackPageChangeListener(StackPageChangeListener l) {
            this.pageChangeListener = l;
        }

        public void setStackedChildren(List<View> children, int initialActiveIndex) {
            removeAllViews();
            stackedChildViews.clear();
            dotsBar.removeAllViews();

            if (children != null) {
                stackedChildViews.addAll(children);
            }
            if (stackedChildViews.isEmpty()) return;

            cancelStackSpring();
            this.activeIndex = Math.max(0, Math.min(stackedChildViews.size() - 1, initialActiveIndex));
            for (int i = 0; i < stackedChildViews.size(); i++) {
                View child = stackedChildViews.get(i);
                child.setVisibility(i == activeIndex ? VISIBLE : GONE);
                child.setTranslationY(0f);
                child.setTranslationZ(i == activeIndex ? 2f : 0f);
                child.setScaleX(1f);
                child.setScaleY(1f);
                child.setAlpha(i == activeIndex ? 1f : 0f);
                addView(child);
            }

            if (stackedChildViews.size() > 1) {
                float density = getResources().getDisplayMetrics().density;
                for (int i = 0; i < stackedChildViews.size(); i++) {
                    final int idx = i;
                    View dot = new View(getContext());
                    int dotW = Math.round(5 * density);
                    int dotH = Math.round((i == activeIndex ? 12 : 5) * density);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dotW, dotH);
                    lp.setMargins(0, Math.round(2 * density), 0, Math.round(2 * density));
                    dot.setLayoutParams(lp);
                    dot.setOnClickListener(new OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            showStackPage(idx, idx > activeIndex ? 1 : -1);
                        }
                    });
                    dotsBar.addView(dot);
                }
                dotsBar.setVisibility(VISIBLE);
                addView(dotsBar);
                refreshDots();
            } else {
                dotsBar.setVisibility(GONE);
            }
        }

        private void refreshDots() {
            if (dotsBar.getChildCount() <= 1) return;
            float density = getResources().getDisplayMetrics().density;
            boolean isNight = LauncherTheme.isNightMode(getContext());
            int activeCol = LauncherTheme.accentPrimary(getContext(), isNight);
            for (int i = 0; i < dotsBar.getChildCount(); i++) {
                View dot = dotsBar.getChildAt(i);
                boolean on = (i == activeIndex);
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) dot.getLayoutParams();
                int h = Math.round((on ? 12 : 5) * density);
                if (lp.height != h) {
                    lp.height = h;
                    dot.setLayoutParams(lp);
                }
                dot.setBackground(LauncherTheme.makeRoundedRectDrawable(
                        on ? activeCol : 0x88FFFFFF, Color.TRANSPARENT, 3f * density, 0));
            }
        }

        public void bringStackDotsToFront() {
            if (dotsBar.getParent() == this && dotsBar.getVisibility() == VISIBLE) {
                dotsBar.bringToFront();
            }
        }

        private void cancelStackSpring() {
            if (activeSpring != null) {
                activeSpring.cancel();
                activeSpring = null;
            }
        }

        public void showStackPage(int targetIdx, final int animDirection) {
            final int count = stackedChildViews.size();
            if (count <= 1) return;
            final int clamped = ((targetIdx % count) + count) % count;
            if (clamped == activeIndex) return;

            cancelStackSpring();
            final int prevIdx = activeIndex;
            final View oldView = stackedChildViews.get(prevIdx);
            final View newView = stackedChildViews.get(clamped);
            activeIndex = clamped;

            for (int i = 0; i < count; i++) {
                if (i != prevIdx && i != clamped) {
                    View v = stackedChildViews.get(i);
                    v.setVisibility(GONE);
                    v.setTranslationY(0f);
                    v.setScaleX(1f);
                    v.setScaleY(1f);
                    v.setAlpha(0f);
                }
            }

            final float travel = Math.max(88f, getHeight() * 0.36f);
            final float startOldY = oldView.getTranslationY();
            final float startOldS = oldView.getScaleX() > 0.2f ? oldView.getScaleX() : 1f;
            final float startOldA = oldView.getAlpha();
            final float startNewY = (newView.getVisibility() == VISIBLE)
                    ? newView.getTranslationY()
                    : (animDirection > 0 ? travel : -travel);
            final float startNewS = (newView.getVisibility() == VISIBLE && newView.getScaleX() > 0.2f)
                    ? newView.getScaleX()
                    : 0.92f;
            final float startNewA = (newView.getVisibility() == VISIBLE) ? newView.getAlpha() : 0.35f;

            newView.setVisibility(VISIBLE);
            oldView.setVisibility(VISIBLE);
            oldView.setTranslationZ(1f);
            newView.setTranslationZ(4f);
            dotsBar.bringToFront();

            UiMotion.performThresholdHaptic(this, false);
            DisplayRefreshHelper.requestInteractiveBoost(getContext(), true);
            activeSpring = UiMotion.startSpring(
                    0f, 1f, 0f, 340f, 0.78f, 0.004f,
                    new UiMotion.SpringListener() {
                        @Override
                        public void onUpdate(float t) {
                            float clampedT = Math.max(0f, Math.min(1.12f, t));
                            float oldTargetY = (animDirection > 0) ? -travel : travel;
                            oldView.setTranslationY(startOldY + (oldTargetY - startOldY) * clampedT);
                            float os = startOldS + (0.92f - startOldS) * Math.min(1f, clampedT);
                            oldView.setScaleX(os);
                            oldView.setScaleY(os);
                            oldView.setAlpha(Math.max(0f, startOldA * (1f - clampedT * 1.15f)));

                            newView.setTranslationY(startNewY * (1f - clampedT));
                            float ns = startNewS + (1.0f - startNewS) * clampedT;
                            newView.setScaleX(ns);
                            newView.setScaleY(ns);
                            newView.setAlpha(Math.max(0f, Math.min(1f, startNewA + (1f - startNewA) * clampedT * 1.25f)));
                        }

                        @Override
                        public void onEnd(boolean canceled) {
                            activeSpring = null;
                            DisplayRefreshHelper.requestInteractiveBoost(getContext(), false);
                            if (!canceled) {
                                oldView.setVisibility(GONE);
                                oldView.setTranslationY(0f);
                                oldView.setTranslationZ(0f);
                                oldView.setScaleX(1f);
                                oldView.setScaleY(1f);
                                oldView.setAlpha(0f);

                                newView.setVisibility(VISIBLE);
                                newView.setTranslationY(0f);
                                newView.setTranslationZ(2f);
                                newView.setScaleX(1f);
                                newView.setScaleY(1f);
                                newView.setAlpha(1f);
                            }
                        }
                    });

            refreshDots();
            if (pageChangeListener != null) {
                pageChangeListener.onStackIndexChanged(activeIndex);
            }
        }

        private static boolean canChildScrollVertically(View v, int direction, float localX, float localY) {
            if (v == null || v.getVisibility() != VISIBLE) return false;
            if (v.canScrollVertically(direction)) return true;
            if (v instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) v;
                for (int i = vg.getChildCount() - 1; i >= 0; i--) {
                    View child = vg.getChildAt(i);
                    if (child == null || child.getVisibility() != VISIBLE) continue;
                    float cx = localX + v.getScrollX() - child.getLeft();
                    float cy = localY + v.getScrollY() - child.getTop();
                    if (cx >= 0 && cx < child.getWidth() && cy >= 0 && cy < child.getHeight()) {
                        if (canChildScrollVertically(child, direction, cx, cy)) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            int act = ev.getActionMasked();
            if (stackedChildViews.size() <= 1) {
                return false;
            }
            if (act == MotionEvent.ACTION_DOWN) {
                downX = ev.getRawX();
                downY = ev.getRawY();
                deltaY = 0f;
                isVerticalSwipe = false;
            } else if (act == MotionEvent.ACTION_MOVE) {
                float dx = Math.abs(ev.getRawX() - downX);
                float dy = ev.getRawY() - downY;
                if (Math.abs(dy) > touchSlop * 1.4f && Math.abs(dy) > dx * 1.55f) {
                    View activeChild = (activeIndex >= 0 && activeIndex < stackedChildViews.size())
                            ? stackedChildViews.get(activeIndex) : null;
                    int dir = dy < 0 ? 1 : -1;
                    if (canChildScrollVertically(activeChild, dir, ev.getX(), ev.getY())) {
                        return false;
                    }
                    isVerticalSwipe = true;
                    deltaY = dy;
                    if (getParent() != null) {
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    return true;
                }
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                isVerticalSwipe = false;
            }
            return super.onInterceptTouchEvent(ev);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            int count = stackedChildViews.size();
            if (count <= 1) return super.onTouchEvent(ev);
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_MOVE && isVerticalSwipe) {
                cancelStackSpring();
                deltaY = ev.getRawY() - downY;
                int dir = (deltaY < 0f) ? 1 : -1;
                int peekIdx = ((activeIndex + dir) % count + count) % count;
                if (activeSwipeDir != dir) {
                    activeSwipeDir = dir;
                    for (int i = 0; i < count; i++) {
                        if (i != activeIndex && i != peekIdx) {
                            stackedChildViews.get(i).setVisibility(GONE);
                        }
                    }
                }
                float span = Math.max(120f, getHeight() * 0.42f);
                float p = Math.min(1f, Math.abs(deltaY) / span);
                View cur = stackedChildViews.get(activeIndex);
                View peek = stackedChildViews.get(peekIdx);
                float damp = deltaY * 0.46f;
                cur.setVisibility(VISIBLE);
                cur.setTranslationY(damp);
                float curS = 1f - 0.08f * p;
                cur.setScaleX(curS);
                cur.setScaleY(curS);
                cur.setAlpha(1f - 0.35f * p);
                cur.setTranslationZ(1f);

                peek.setVisibility(VISIBLE);
                peek.setTranslationY((dir > 0 ? span : -span) * (1f - p) * 0.55f);
                float peekS = 0.92f + 0.08f * p;
                peek.setScaleX(peekS);
                peek.setScaleY(peekS);
                peek.setAlpha(0.35f + 0.65f * p);
                peek.setTranslationZ(4f);
                dotsBar.bringToFront();
                return true;
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                if (isVerticalSwipe) {
                    isVerticalSwipe = false;
                    float threshold = Math.max(touchSlop * 2.2f, getHeight() * 0.14f);
                    if (act == MotionEvent.ACTION_UP && Math.abs(deltaY) > threshold) {
                        int dir = (deltaY < 0f) ? 1 : -1;
                        activeSwipeDir = 0;
                        showStackPage(activeIndex + dir, dir);
                    } else {
                        int prevDir = activeSwipeDir;
                        activeSwipeDir = 0;
                        final View cur = stackedChildViews.get(activeIndex);
                        final int peekIdx = (prevDir != 0) ? (((activeIndex + prevDir) % count + count) % count) : -1;
                        final View peek = (peekIdx >= 0 && peekIdx != activeIndex) ? stackedChildViews.get(peekIdx) : null;
                        final float sy = cur.getTranslationY();
                        final float ss = cur.getScaleX() > 0.2f ? cur.getScaleX() : 1f;
                        final float sa = cur.getAlpha();
                        cancelStackSpring();
                        activeSpring = UiMotion.startSpring(
                                0f, 1f, 0f, 340f, 0.78f, 0.004f,
                                new UiMotion.SpringListener() {
                                    @Override
                                    public void onUpdate(float t) {
                                        float inv = 1f - t;
                                        cur.setTranslationY(sy * inv);
                                        float cs = ss + (1f - ss) * t;
                                        cur.setScaleX(cs);
                                        cur.setScaleY(cs);
                                        cur.setAlpha(sa + (1f - sa) * t);
                                        if (peek != null) {
                                            peek.setAlpha(peek.getAlpha() * Math.max(0f, inv));
                                        }
                                    }

                                    @Override
                                    public void onEnd(boolean canceled) {
                                        activeSpring = null;
                                        if (!canceled) {
                                            cur.setTranslationY(0f);
                                            cur.setTranslationZ(2f);
                                            cur.setScaleX(1f);
                                            cur.setScaleY(1f);
                                            cur.setAlpha(1f);
                                            if (peek != null) {
                                                peek.setVisibility(GONE);
                                                peek.setTranslationY(0f);
                                                peek.setScaleX(1f);
                                                peek.setScaleY(1f);
                                                peek.setAlpha(0f);
                                            }
                                        }
                                    }
                                });
                    }
                    return true;
                }
            }
            return super.onTouchEvent(ev);
        }
    }
}
