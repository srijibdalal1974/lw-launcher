package com.custom.pixellauncher;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.PopupWindow;

import java.lang.reflect.Field;

/**
 * Floating anchored card popup backed by an edge-to-edge Window Dialog so Android 12–17
 * SurfaceFlinger Window.setBackgroundBlurRadius() can hardware-blur ONLY the rounded card bounds
 * over the sharp desktop and live wallpaper.
 */
public class FloatingGlassPopup {

    private final class InternalDialog extends Dialog {
        InternalDialog(Context ctx, int themeResId) {
            super(ctx, themeResId);
        }

        @Override
        public void dismiss() {
            FloatingGlassPopup.this.handleInternalDismiss();
        }

        void dismissDirectly() {
            super.dismiss();
        }
    }

    private final Context context;
    private final View contentView;
    private final int widthPx;
    private final int heightPx;
    private final boolean focusable;
    private final InternalDialog dialog;
    private float cornerDp = 24f;
    private boolean blurEnabled = true;
    private boolean shrinkOnDismiss = false;
    private float shrinkPivotFracX = 0.5f;
    private float shrinkPivotFracY = 0.5f;
    private boolean isShrinkingDismiss = false;
    private boolean realDismissPending = false;
    private PopupWindow.OnDismissListener onDismissListener;

    private static boolean hasSelfRenderedGlassBackdrop(View contentView) {
        if (contentView == null) return false;
        Drawable bg = contentView.getBackground();
        if (bg instanceof LiquidGlassEngine.OpticalGlassLensDrawable) {
            return ((LiquidGlassEngine.OpticalGlassLensDrawable) bg).hasOverrideSnapshot();
        }
        if (bg instanceof LiquidGlassEngine.PixelBlurSurfaceDrawable) {
            return ((LiquidGlassEngine.PixelBlurSurfaceDrawable) bg).hasOverrideSnapshot();
        }
        return false;
    }

    public void clearWindowBlurImmediately() {
        Window win = dialog != null ? dialog.getWindow() : null;
        if (win != null) {
            UiMotion.applyFloatingDialogCornerBlur(win, cornerDp, false);
            UiMotion.syncFloatingDialogRoundedBlur(win, cornerDp, false);
        }
    }

    public FloatingGlassPopup(Context context, View contentView, int widthPx, int heightPx, boolean focusable) {
        this.context = context;
        this.contentView = contentView;
        this.widthPx = widthPx;
        this.heightPx = heightPx;
        this.focusable = focusable;
        this.dialog = new InternalDialog(context, R.style.Theme_PixelLauncher_FloatingGlass);
        initDialogWindow();
    }

    private void initDialogWindow() {
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setCancelable(true);
        if (contentView != null) {
            if (contentView.getParent() instanceof ViewGroup) {
                ((ViewGroup) contentView.getParent()).removeView(contentView);
            }
            dialog.setContentView(contentView);
        }
        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
            if (!focusable) {
                win.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
            }
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
            View decor = win.getDecorView();
            if (decor != null) {
                decor.setPadding(0, 0, 0, 0);
            }
            if (Build.VERSION.SDK_INT >= 22) {
                try {
                    win.setElevation(0f);
                } catch (Throwable ignored) {}
            }
            if (Build.VERSION.SDK_INT >= 28) {
                try {
                    WindowManager.LayoutParams lp = win.getAttributes();
                    Field f = WindowManager.LayoutParams.class.getField("layoutInDisplayCutoutMode");
                    f.setInt(lp, 3); // LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    win.setAttributes(lp);
                } catch (Throwable ignored) {}
            }
        }
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface d) {
                if (onDismissListener != null) {
                    onDismissListener.onDismiss();
                }
            }
        });
    }

    public View getContentView() {
        return contentView;
    }

    public int getWidth() {
        return widthPx;
    }

    public void setCornerDp(float cornerDp) {
        this.cornerDp = cornerDp;
    }

    public void enableShrinkOnDismiss(float pivotFracX, float pivotFracY) {
        this.shrinkOnDismiss = true;
        this.shrinkPivotFracX = pivotFracX;
        this.shrinkPivotFracY = pivotFracY;
    }

    public void setBackgroundDrawable(Drawable drawable) {
        // Kept for call-site parity; window blur drawable is configured on showAtLocation().
    }

    public void setElevation(float elevationPx) {
        if (contentView != null) {
            contentView.setElevation(elevationPx);
        }
        if (elevationPx <= 0f) {
            Window win = dialog.getWindow();
            if (win != null) {
                UiMotion.applyFloatingDialogCornerBlur(win, cornerDp, false);
            }
        }
    }

    public void setAnimationStyle(int animationStyle) {
        Window win = dialog.getWindow();
        if (win != null) {
            win.setWindowAnimations(animationStyle);
        }
    }

    public void setOnDismissListener(PopupWindow.OnDismissListener listener) {
        this.onDismissListener = listener;
    }

    public boolean isShowing() {
        return dialog.isShowing();
    }

    public void showAtLocation(View parent, int gravity, int x, int y) {
        Window win = dialog.getWindow();
        if (win != null) {
            WindowManager.LayoutParams lp = win.getAttributes();
            if (gravity == Gravity.CENTER) {
                lp.gravity = Gravity.CENTER;
                lp.x = 0;
                lp.y = 0;
            } else if ((gravity & Gravity.BOTTOM) == Gravity.BOTTOM) {
                lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                lp.x = 0;
                lp.y = y;
            } else {
                lp.gravity = Gravity.TOP | Gravity.START;
                lp.x = x;
                lp.y = y;
            }
            lp.width = widthPx;
            lp.height = heightPx;
            lp.dimAmount = 0f;
            lp.windowAnimations = 0;
            win.setAttributes(lp);
            boolean selfRendered = hasSelfRenderedGlassBackdrop(contentView);
            boolean useBlur = blurEnabled && !selfRendered && Build.VERSION.SDK_INT >= 31 && LauncherTheme.isLiquidGlass(context);
            UiMotion.applyFloatingDialogCornerBlur(win, cornerDp, useBlur);
            View decor = win.getDecorView();
            if (decor != null) {
                decor.setPadding(0, 0, 0, 0);
                final float radiusPx = cornerDp * context.getResources().getDisplayMetrics().density;
                decor.setClipToOutline(true);
                decor.setOutlineProvider(new android.view.ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, android.graphics.Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
                    }
                });
            }
            if (Build.VERSION.SDK_INT >= 22) {
                try {
                    win.setElevation(0f);
                } catch (Exception ignored) {}
            }
        }
        try {
            dialog.show();
            if (win != null) {
                win.setLayout(widthPx, heightPx);
                View decorAfter = win.getDecorView();
                if (decorAfter != null) {
                    decorAfter.setPadding(0, 0, 0, 0);
                    View cParent = decorAfter.findViewById(android.R.id.content);
                    if (cParent != null) cParent.setPadding(0, 0, 0, 0);
                }
                final boolean useBlurAfter = blurEnabled && !hasSelfRenderedGlassBackdrop(contentView)
                        && Build.VERSION.SDK_INT >= 31 && LauncherTheme.isLiquidGlass(context);
                UiMotion.syncFloatingDialogRoundedBlur(win, cornerDp, useBlurAfter);
            }
        } catch (Exception ignored) {}
    }

    public void dismiss() {
        handleInternalDismiss();
    }

    public void dismissImmediate() {
        clearWindowBlurImmediately();
        isShrinkingDismiss = false;
        realDismissPending = true;
        superDismiss();
    }

    protected void superDismiss() {
        try {
            UiMotion.clearFloatingDialogBlurListener(dialog.getWindow());
            dialog.dismissDirectly();
        } catch (Exception ignored) {}
        if (shrinkOnDismiss && contentView != null) {
            UiMotion.resetPopupScaleState(contentView);
        }
    }

    protected void handleInternalDismiss() {
        clearWindowBlurImmediately();
        if (!shrinkOnDismiss || realDismissPending || contentView == null || contentView.getWindowToken() == null) {
            superDismiss();
            return;
        }
        if (isShrinkingDismiss) return;
        isShrinkingDismiss = true;
        UiMotion.animateMenuShrinkOut(contentView, shrinkPivotFracX, shrinkPivotFracY, new Runnable() {
            @Override
            public void run() {
                realDismissPending = true;
                superDismiss();
            }
        });
    }
}
