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

            this.activeIndex = Math.max(0, Math.min(stackedChildViews.size() - 1, initialActiveIndex));
            for (int i = 0; i < stackedChildViews.size(); i++) {
                View child = stackedChildViews.get(i);
                child.setVisibility(i == activeIndex ? VISIBLE : GONE);
                child.setTranslationY(0f);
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

        public void showStackPage(int targetIdx, int animDirection) {
            int count = stackedChildViews.size();
            if (count <= 1) return;
            int clamped = ((targetIdx % count) + count) % count;
            if (clamped == activeIndex) return;

            final View oldView = stackedChildViews.get(activeIndex);
            final View newView = stackedChildViews.get(clamped);
            activeIndex = clamped;
            float h = Math.max(80f, getHeight() * 0.28f);

            oldView.animate()
                    .translationY(animDirection > 0 ? -h : h)
                    .alpha(0f)
                    .setDuration(150L)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            oldView.setVisibility(GONE);
                            oldView.setTranslationY(0f);
                            oldView.setAlpha(1f);
                        }
                    })
                    .start();

            newView.setVisibility(VISIBLE);
            newView.setAlpha(0f);
            newView.setTranslationY(animDirection > 0 ? h : -h);
            newView.animate()
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration(180L)
                    .start();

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
            if (stackedChildViews.size() <= 1) return super.onTouchEvent(ev);
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_MOVE && isVerticalSwipe) {
                deltaY = ev.getRawY() - downY;
                View cur = stackedChildViews.get(activeIndex);
                float damp = Math.max(-60f, Math.min(60f, deltaY * 0.25f));
                cur.setTranslationY(damp);
                return true;
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                if (isVerticalSwipe) {
                    isVerticalSwipe = false;
                    View cur = stackedChildViews.get(activeIndex);
                    cur.animate().translationY(0f).setDuration(120L).start();
                    float threshold = Math.max(touchSlop * 2.2f, getHeight() * 0.14f);
                    if (act == MotionEvent.ACTION_UP && Math.abs(deltaY) > threshold) {
                        int dir = (deltaY < 0f) ? 1 : -1;
                        showStackPage(activeIndex + dir, dir);
                    }
                    return true;
                }
            }
            return super.onTouchEvent(ev);
        }
    }
}
