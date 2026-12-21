package com.custom.pixellauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.DialogInterface;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Process;
import android.os.UserHandle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pixel Launcher Widgets Picker parity helper:
 * - Centered "Widgets" header & clean Search pill (back arrow / clear button when active)
 * - Floating bottom capsule toggle ("Featured" | "Browse") matching Android 15/16/17 Pixel Launcher
 * - Curated 2-column & full-width Featured previews + expandable tonal Browse app cards
 * - Supports instant tap-to-add and long-press drag-to-Home onto workspace grids
 */
public final class GlassWidgetPickerHelper {

    public interface PickerCallback {
        String getAppLabel(PackageManager pm, String pkg);
        void onPickSearchBar();
        void onPickAtAGlance();
        void onPickWidgetTap(AppWidgetProviderInfo info, int spanX, int spanY);
        void onPickWidgetDrag(AppWidgetProviderInfo info, int spanX, int spanY,
                              Drawable previewDrawable, float rawX, float rawY);
    }

    private static final class WidgetAppGroup {
        final String packageName;
        final String appLabel;
        final Drawable appIcon;
        final List<AppWidgetProviderInfo> widgets = new ArrayList<>();
        boolean expanded = false;

        WidgetAppGroup(String pkg, String label, Drawable icon) {
            this.packageName = pkg;
            this.appLabel = label;
            this.appIcon = icon;
        }
    }

    private static final String[] FEATURED_PKG_PRIORITY = new String[]{
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.google.android.googlequicksearchbox",
            "com.google.android.apps.weather",
            "com.google.android.calendar",
            "com.android.chrome",
            "com.google.android.apps.photos",
            "com.whatsapp",
            "com.google.android.keep",
            "com.spotify.music",
            "com.android.settings"
    };

    private GlassWidgetPickerHelper() {}

    public static int[] resolveWidgetGridSpan(Activity activity, AppWidgetProviderInfo info,
                                              int gridCols, int gridRows) {
        if (info == null) return new int[]{2, 2};
        float density = activity.getResources().getDisplayMetrics().density;
        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        int screenW = dm.widthPixels > 0 ? dm.widthPixels : Math.round(360 * density);
        int screenH = dm.heightPixels > 0 ? dm.heightPixels : Math.round(780 * density);
        float cellWPx = Math.max(40f * density, (screenW - 24f * density) / Math.max(1, gridCols));
        float cellHPx = Math.max(40f * density, (screenH * 0.65f) / Math.max(1, gridRows));

        int spanX = Math.max(1, Math.min(gridCols, Math.round((info.minWidth + cellWPx * 0.12f) / cellWPx)));
        int spanY = Math.max(1, Math.min(gridRows, Math.round((info.minHeight + cellHPx * 0.12f) / cellHPx)));
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                int targetCellsW = AppWidgetProviderInfo.class.getField("targetCellWidth").getInt(info);
                int targetCellsH = AppWidgetProviderInfo.class.getField("targetCellHeight").getInt(info);
                if (targetCellsW > 0) spanX = Math.max(1, Math.min(gridCols, targetCellsW));
                if (targetCellsH > 0) spanY = Math.max(1, Math.min(gridRows, targetCellsH));
            } catch (Throwable ignored) {}
        }
        if (info.provider != null && "com.google.android.googlequicksearchbox".equals(info.provider.getPackageName())) {
            String cls = info.provider.getClassName().toLowerCase(Locale.US);
            if (cls.contains("search")) {
                spanX = Math.max(Math.min(4, gridCols), spanX);
                spanY = 1;
            }
        }
        return new int[]{spanX, spanY};
    }

    public static void show(
            final Activity activity,
            final AppWidgetManager appWidgetManager,
            final String filterPkg,
            final int gridCols,
            final int gridRows,
            final PickerCallback callback) {
        if (activity == null || appWidgetManager == null) return;

        final float density = activity.getResources().getDisplayMetrics().density;
        final PackageManager pm = activity.getPackageManager();
        final boolean isNight = LauncherTheme.isNightMode(activity);

        View sheetRoot = LayoutInflater.from(activity).inflate(R.layout.dialog_widget_picker, null);
        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setView(sheetRoot)
                .create();

        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            win.setGravity(Gravity.BOTTOM);
            win.setWindowAnimations(0);
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        }

        DisplayRefreshHelper.requestInteractiveBoost(activity, true);
        dialog.show();
        if (win != null) {
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            int style = LauncherTheme.getActiveSurfaceStyle(activity);
            float blurDp = (style == LauncherTheme.SURFACE_LIQUID_GLASS_IOS) ? 18f
                    : (style == LauncherTheme.SURFACE_LIQUID_GLASS ? 14f : 8f);
            UiMotion.setDialogBlurBehindDp(win, blurDp);
            DisplayRefreshHelper.applyWindowRefreshPreference(win, activity, true);
        }
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface di) {
                DisplayRefreshHelper.applyWindowRefreshPreference(activity, false);
                DisplayRefreshHelper.requestInteractiveBoost(activity, false);
            }
        });

        final View sheetSurface = sheetRoot.findViewById(R.id.widget_picker_sheet_root);
        final View handleView = sheetRoot.findViewById(R.id.widget_sheet_handle);
        final View backdrop = sheetRoot.findViewById(R.id.widget_picker_backdrop);
        backdrop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        sheetSurface.setClickable(true);

        final android.graphics.Bitmap workspaceSnap = LauncherTheme.isLiquidGlassIos(activity)
                ? LiquidGlassEngine.captureWorkspaceBackdropSnapshot(activity, activity.findViewById(R.id.home_screen))
                : null;
        applyPickerSheetSurfaceTheme(activity, isNight, sheetSurface, handleView, workspaceSnap);
        UiMotion.animateSheetSlideIn(sheetSurface);

        // Collect providers across Personal & Work profiles (never Private)
        final List<AppWidgetProviderInfo> personalProviders = new ArrayList<>();
        final List<AppWidgetProviderInfo> workProviders = new ArrayList<>();
        try {
            UserHandle myProfile = Process.myUserHandle();
            List<UserHandle> profiles = ProfileHelper.getAllProfiles(activity);
            if (profiles.size() > 1) {
                for (UserHandle uh : profiles) {
                    if (ProfileHelper.isPrivateProfile(activity, uh)) continue;
                    List<AppWidgetProviderInfo> list = appWidgetManager.getInstalledProvidersForProfile(uh);
                    if (list == null) continue;
                    if (myProfile.equals(uh)) personalProviders.addAll(list);
                    else workProviders.addAll(list);
                }
            }
            if (personalProviders.isEmpty()) {
                List<AppWidgetProviderInfo> fallback = appWidgetManager.getInstalledProviders();
                if (fallback != null) personalProviders.addAll(fallback);
            }
        } catch (Throwable t) {
            List<AppWidgetProviderInfo> fallback = appWidgetManager.getInstalledProviders();
            if (fallback != null) personalProviders.addAll(fallback);
        }

        final Map<Integer, List<WidgetAppGroup>> groupedByTab = new HashMap<>();
        groupedByTab.put(ProfileHelper.TAB_PERSONAL, buildGroups(activity, pm, personalProviders));
        groupedByTab.put(ProfileHelper.TAB_WORK, buildGroups(activity, pm, workProviders));

        // Optional Personal | Work switcher
        final LinearLayout llProfileTabs = sheetRoot.findViewById(R.id.ll_widget_profile_tabs);
        final TextView btnTabPersonal = sheetRoot.findViewById(R.id.btn_w_tab_personal);
        final TextView btnTabWork = sheetRoot.findViewById(R.id.btn_w_tab_work);
        final boolean hasWork = !groupedByTab.get(ProfileHelper.TAB_WORK).isEmpty();
        final int[] activeProfileTab = new int[]{ProfileHelper.TAB_PERSONAL};
        if (llProfileTabs != null) {
            llProfileTabs.setVisibility(hasWork ? View.VISIBLE : View.GONE);
        }

        // Views for Featured vs Browse mode
        final LinearLayout llFeatured = sheetRoot.findViewById(R.id.ll_widgets_featured_container);
        final LinearLayout llBrowse = sheetRoot.findViewById(R.id.ll_widgets_browse_container);
        final ScrollView svScroll = sheetRoot.findViewById(R.id.sv_widget_picker);
        final LinearLayout llModePill = sheetRoot.findViewById(R.id.ll_widget_mode_pill);
        final LinearLayout btnFeatured = sheetRoot.findViewById(R.id.btn_widget_mode_featured);
        final LinearLayout btnBrowse = sheetRoot.findViewById(R.id.btn_widget_mode_browse);
        final ImageView ivFeatured = sheetRoot.findViewById(R.id.iv_mode_featured);
        final TextView tvFeatured = sheetRoot.findViewById(R.id.tv_mode_featured);
        final ImageView ivBrowse = sheetRoot.findViewById(R.id.iv_mode_browse);
        final TextView tvBrowse = sheetRoot.findViewById(R.id.tv_mode_browse);

        // Search pill views
        final LinearLayout searchContainer = sheetRoot.findViewById(R.id.ll_widget_search_bar);
        final ImageView ivSearchLeading = sheetRoot.findViewById(R.id.iv_widget_search_leading);
        final EditText etSearch = sheetRoot.findViewById(R.id.et_widget_search);
        final ImageView btnClearSearch = sheetRoot.findViewById(R.id.btn_widget_search_clear);
        final boolean[] pillLightBackdrop = new boolean[]{!isNight};
        final Drawable iosSearchLens = LauncherTheme.isLiquidGlassIos(activity)
                ? LauncherTheme.makeLiquidGlassIosLensDrawable(
                        activity, searchContainer, isNight, LiquidGlassEngine.ROLE_HOME_PILL,
                        26f * density, 26f * density)
                : null;
        if (searchContainer != null) {
            int style = LauncherTheme.getActiveSurfaceStyle(activity);
            if (style == LauncherTheme.SURFACE_LIQUID_GLASS_IOS && iosSearchLens != null) {
                if (workspaceSnap != null && iosSearchLens instanceof LiquidGlassEngine.OpticalGlassLensDrawable) {
                    ((LiquidGlassEngine.OpticalGlassLensDrawable) iosSearchLens).setOverrideSnapshot(workspaceSnap);
                }
                searchContainer.setBackground(iosSearchLens);
            } else if (style == LauncherTheme.SURFACE_LIQUID_GLASS) {
                searchContainer.setBackground(LauncherTheme.makeLiquidGlassDrawable(
                        activity, isNight, 26f * density, 26f * density, 0.9f * density, false));
                LiquidGlassEngine.attachTouchSpecular(searchContainer);
            } else {
                int searchFill = isNight ? 0xFF2B2E37 : 0xFFE9EEF7;
                searchContainer.setBackground(LauncherTheme.makeRoundedRectDrawable(
                        searchFill, Color.TRANSPARENT, 26f * density, 0f));
            }
        }

        final boolean[] isBrowseMode = new boolean[]{!TextUtils.isEmpty(filterPkg)};
        final float[] pillFraction = new float[]{isBrowseMode[0] ? 1f : 0f};
        final UiMotion.SpringHandle[] pillSpring = new UiMotion.SpringHandle[1];

        final Drawable iosModePillLens = (LauncherTheme.isLiquidGlassIos(activity) && llModePill != null)
                ? LauncherTheme.makeLiquidGlassIosLensDrawable(
                        activity, llModePill, isNight, LiquidGlassEngine.ROLE_SCROLL_PILL,
                        28f * density, 28f * density)
                : null;
        if (iosModePillLens instanceof LiquidGlassEngine.OpticalGlassLensDrawable && workspaceSnap != null) {
            ((LiquidGlassEngine.OpticalGlassLensDrawable) iosModePillLens).setOverrideSnapshot(workspaceSnap);
        }

        final Drawable modeTrackDrawable = new Drawable() {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Paint rimP = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.RectF r = new android.graphics.RectF();
            private Drawable cachedTrackBg = null;
            private int cachedStyle = -999;

            @Override
            public void draw(android.graphics.Canvas canvas) {
                if (llModePill == null) return;
                int styleNow = LauncherTheme.getActiveSurfaceStyle(activity);
                boolean isGlass = LauncherTheme.isLiquidGlass(styleNow);
                boolean isIos = (styleNow == LauncherTheme.SURFACE_LIQUID_GLASS_IOS);
                if (cachedTrackBg == null || cachedStyle != styleNow) {
                    cachedStyle = styleNow;
                    if (isIos && iosModePillLens != null) {
                        cachedTrackBg = iosModePillLens;
                    } else if (isGlass) {
                        cachedTrackBg = LauncherTheme.makeLiquidGlassDrawable(activity, isNight, 28f * density, 28f * density, 0.95f * density, false);
                    } else {
                        cachedTrackBg = LauncherTheme.makeRoundedRectDrawable(isNight ? 0xF7272933 : 0xFAFFFFFF, Color.TRANSPARENT, 28f * density, 0f);
                    }
                }
                cachedTrackBg.setBounds(getBounds());
                cachedTrackBg.draw(canvas);

                if (btnFeatured == null || btnBrowse == null) return;
                int fL = btnFeatured.getLeft();
                int fR = btnFeatured.getRight();
                int fT = btnFeatured.getTop();
                int fB = btnFeatured.getBottom();
                int bL = btnBrowse.getLeft();
                int bR = btnBrowse.getRight();
                int bT = btnBrowse.getTop();
                int bB = btnBrowse.getBottom();
                if (fR <= fL || bR <= bL) return;

                float t = Math.max(-0.15f, Math.min(1.15f, pillFraction[0]));
                float l = fL + (bL - fL) * t;
                float rr = fR + (bR - fR) * t;
                float top = fT + (bT - fT) * t;
                float bot = fB + (bB - fB) * t;
                r.set(l, top, rr, bot);
                p.setStyle(android.graphics.Paint.Style.FILL);
                int accentBase = LauncherTheme.accentContainer(activity, isNight);
                p.setColor(isIos
                        ? (pillLightBackdrop[0] ? LauncherTheme.withAlpha(accentBase, 0xCC) : 0x36FFFFFF)
                        : accentBase);
                float rad = 22f * density;
                canvas.drawRoundRect(r, rad, rad, p);
                if (isIos) {
                    rimP.setStyle(android.graphics.Paint.Style.STROKE);
                    rimP.setStrokeWidth(Math.max(1f, 0.7f * density));
                    rimP.setColor(pillLightBackdrop[0] ? 0x38FFFFFF : 0x52FFFFFF);
                    canvas.drawRoundRect(r, rad, rad, rimP);
                }
            }

            @Override
            public void setAlpha(int alpha) {}

            @Override
            public void setColorFilter(android.graphics.ColorFilter colorFilter) {}

            @Override
            public int getOpacity() {
                return android.graphics.PixelFormat.TRANSLUCENT;
            }
        };
        if (llModePill != null) {
            llModePill.setBackground(modeTrackDrawable);
        }

        final Runnable updateModePillVisuals = new Runnable() {
            @Override
            public void run() {
                int styleNow = LauncherTheme.getActiveSurfaceStyle(activity);
                boolean isIos = (styleNow == LauncherTheme.SURFACE_LIQUID_GLASS_IOS);
                boolean lightBg = pillLightBackdrop[0];
                int activeFg = isIos
                        ? (lightBg ? LauncherTheme.onAccentContainer(activity, isNight) : 0xFFFFFFFF)
                        : LauncherTheme.onAccentContainer(activity, isNight);
                int inactFg = isIos
                        ? (lightBg ? 0xCC111824 : 0xDCEAF2FF)
                        : (styleNow == LauncherTheme.SURFACE_LIQUID_GLASS
                                ? (isNight ? 0xE6EEF4FF : 0xD018202C)
                                : LauncherTheme.textSecondary(isNight));

                boolean featuredOn = !isBrowseMode[0];
                if (btnFeatured != null) {
                    btnFeatured.setBackground(null);
                    if (ivFeatured != null) ivFeatured.setColorFilter(featuredOn ? activeFg : inactFg);
                    if (tvFeatured != null) tvFeatured.setTextColor(featuredOn ? activeFg : inactFg);
                }
                if (btnBrowse != null) {
                    btnBrowse.setBackground(null);
                    if (ivBrowse != null) ivBrowse.setColorFilter(!featuredOn ? activeFg : inactFg);
                    if (tvBrowse != null) tvBrowse.setTextColor(!featuredOn ? activeFg : inactFg);
                }
                if (llModePill != null) {
                    llModePill.invalidate();
                }
            }
        };

        final LiquidGlassEngine.LiveRegionBackdrop modeLiveBackdrop =
                (LauncherTheme.isLiquidGlassIos(activity) && llModePill != null && svScroll != null)
                        ? new LiquidGlassEngine.LiveRegionBackdrop(
                                llModePill, svScroll, null,
                                isNight ? 0x1A0A1320 : 0x18EAF3FC,
                                new LiquidGlassEngine.InkPolarityListener() {
                                    @Override
                                    public void onPolarityChanged(boolean isLightBackdrop, float luminance01) {
                                        pillLightBackdrop[0] = isLightBackdrop;
                                        updateModePillVisuals.run();
                                    }
                                })
                        : null;
        if (llModePill != null && LauncherTheme.isLiquidGlass(activity)) {
            LiquidGlassEngine.attachTouchSpecular(llModePill);
        }
        if (modeLiveBackdrop != null && iosModePillLens instanceof LiquidGlassEngine.OpticalGlassLensDrawable) {
            ((LiquidGlassEngine.OpticalGlassLensDrawable) iosModePillLens).setLiveRegionBackdrop(modeLiveBackdrop);
        }

        final UiMotion.ScrollCondenseController modeCondense =
                (LauncherTheme.isLiquidGlassIos(activity) && llModePill != null)
                        ? new UiMotion.ScrollCondenseController(llModePill, 0.88f, 0.84f, 6f)
                        : null;
        if (svScroll != null && LauncherTheme.isLiquidGlassIos(activity)) {
            svScroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                private int accumDy = 0;

                @Override
                public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                    int dy = scrollY - oldScrollY;
                    boolean focused = etSearch != null && (etSearch.hasFocus() || etSearch.length() > 0);
                    if (scrollY <= Math.round(12 * density) || focused) {
                        accumDy = 0;
                        if (modeCondense != null) modeCondense.setCondensed(false);
                    } else {
                        accumDy = Math.max(-40, Math.min(40, accumDy + dy));
                        if (dy > 5 || accumDy > 18) {
                            if (modeCondense != null) modeCondense.setCondensed(true);
                        } else if (dy < -8 || accumDy < -18) {
                            if (modeCondense != null) modeCondense.setCondensed(false);
                        }
                    }
                    if (modeLiveBackdrop != null) {
                        modeLiveBackdrop.markDirty();
                    }
                }
            });
        }

        final boolean[] lastRenderedBrowse = new boolean[]{isBrowseMode[0]};

        final Runnable renderActiveView = new Runnable() {
            @Override
            public void run() {
                String q = etSearch != null && etSearch.getText() != null
                        ? etSearch.getText().toString().trim().toLowerCase(Locale.getDefault()) : "";
                boolean searching = !q.isEmpty();
                final boolean showBrowse = searching || isBrowseMode[0];
                final boolean switchedMode = (showBrowse != lastRenderedBrowse[0]);
                lastRenderedBrowse[0] = showBrowse;

                if (ivSearchLeading != null) {
                    ivSearchLeading.setImageResource(searching ? R.drawable.ic_back : R.drawable.ic_search);
                    ivSearchLeading.setColorFilter(LauncherTheme.iconSecondary(isNight));
                }
                if (btnClearSearch != null) {
                    btnClearSearch.setVisibility(searching ? View.VISIBLE : View.GONE);
                }

                List<WidgetAppGroup> groups = groupedByTab.get(activeProfileTab[0]);
                if (groups == null) groups = Collections.emptyList();

                final View enteringView;
                if (showBrowse) {
                    llFeatured.animate().cancel();
                    llFeatured.setVisibility(View.GONE);
                    llBrowse.animate().cancel();
                    llBrowse.setVisibility(View.VISIBLE);
                    renderBrowseGroups(activity, pm, dialog, llBrowse, groups, q, filterPkg,
                            gridCols, gridRows, isNight, density, callback);
                    enteringView = llBrowse;
                } else {
                    llBrowse.animate().cancel();
                    llBrowse.setVisibility(View.GONE);
                    llFeatured.animate().cancel();
                    llFeatured.setVisibility(View.VISIBLE);
                    renderFeaturedShowcase(activity, pm, dialog, llFeatured, groups,
                            gridCols, gridRows, isNight, density, callback);
                    enteringView = llFeatured;
                }
                LauncherTheme.applySystemFontToViewTree(activity, enteringView);

                float targetPillF = isBrowseMode[0] ? 1f : 0f;
                if (pillSpring[0] != null) pillSpring[0].cancel();
                pillSpring[0] = UiMotion.startSpring(
                        pillFraction[0], targetPillF, 0f, 540f, 0.86f, 0.004f,
                        new UiMotion.SpringListener() {
                            @Override
                            public void onUpdate(float value) {
                                pillFraction[0] = value;
                                if (llModePill != null) llModePill.invalidate();
                            }

                            @Override
                            public void onEnd(boolean canceled) {
                                if (!canceled) {
                                    pillFraction[0] = isBrowseMode[0] ? 1f : 0f;
                                    if (llModePill != null) llModePill.invalidate();
                                }
                            }
                        });

                if (switchedMode && enteringView != null) {
                    float slideOffset = (showBrowse ? 1f : -1f) * 30f * density;
                    enteringView.setAlpha(0f);
                    enteringView.setTranslationX(slideOffset);
                    enteringView.animate()
                            .alpha(1f)
                            .translationX(0f)
                            .setDuration(DisplayRefreshHelper.scaleDurationMs(220))
                            .setInterpolator(UiMotion.EMPHASIZED_DECEL)
                            .start();
                } else if (enteringView != null) {
                    enteringView.setAlpha(1f);
                    enteringView.setTranslationX(0f);
                }

                updateModePillVisuals.run();
                if (svScroll != null) svScroll.scrollTo(0, 0);
                if (modeCondense != null) modeCondense.resetImmediate();
                if (svScroll != null && modeLiveBackdrop != null) {
                    svScroll.post(new Runnable() {
                        @Override
                        public void run() {
                            if (modeLiveBackdrop != null) modeLiveBackdrop.requestCaptureNow(true);
                        }
                    });
                }
            }
        };

        if (ivSearchLeading != null) {
            ivSearchLeading.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (etSearch != null && etSearch.length() > 0) {
                        etSearch.setText("");
                    } else {
                        dialog.dismiss();
                    }
                }
            });
        }
        if (btnClearSearch != null && etSearch != null) {
            btnClearSearch.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    etSearch.setText("");
                }
            });
        }
        if (etSearch != null) {
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    renderActiveView.run();
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        if (btnFeatured != null) {
            btnFeatured.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (etSearch != null && etSearch.length() > 0) {
                        etSearch.setText("");
                    }
                    isBrowseMode[0] = false;
                    renderActiveView.run();
                }
            });
        }
        if (btnBrowse != null) {
            btnBrowse.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    isBrowseMode[0] = true;
                    renderActiveView.run();
                }
            });
        }

        final Runnable updateProfilePills = new Runnable() {
            @Override
            public void run() {
                int actFill = LauncherTheme.accentContainer(activity, isNight);
                int actText = LauncherTheme.onAccentContainer(activity, isNight);
                int inactFill = isNight ? 0x1AFFFFFF : 0x10000000;
                int inactText = LauncherTheme.textSecondary(isNight);
                if (btnTabPersonal != null) {
                    boolean sel = activeProfileTab[0] == ProfileHelper.TAB_PERSONAL;
                    btnTabPersonal.setBackground(LauncherTheme.makeRoundedRectDrawable(
                            sel ? actFill : inactFill, Color.TRANSPARENT, 18f * density, 0));
                    btnTabPersonal.setTextColor(sel ? actText : inactText);
                }
                if (btnTabWork != null) {
                    boolean sel = activeProfileTab[0] == ProfileHelper.TAB_WORK;
                    btnTabWork.setBackground(LauncherTheme.makeRoundedRectDrawable(
                            sel ? actFill : inactFill, Color.TRANSPARENT, 18f * density, 0));
                    btnTabWork.setTextColor(sel ? actText : inactText);
                }
            }
        };
        if (btnTabPersonal != null) {
            btnTabPersonal.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    activeProfileTab[0] = ProfileHelper.TAB_PERSONAL;
                    updateProfilePills.run();
                    renderActiveView.run();
                }
            });
        }
        if (btnTabWork != null) {
            btnTabWork.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    activeProfileTab[0] = ProfileHelper.TAB_WORK;
                    updateProfilePills.run();
                    renderActiveView.run();
                }
            });
        }

        if (!TextUtils.isEmpty(filterPkg)) {
            List<WidgetAppGroup> curGroups = groupedByTab.get(ProfileHelper.TAB_PERSONAL);
            if (curGroups != null) {
                for (WidgetAppGroup g : curGroups) {
                    if (filterPkg.equals(g.packageName)) {
                        g.expanded = true;
                    }
                }
            }
        }

        updateProfilePills.run();
        renderActiveView.run();
    }

    private static List<WidgetAppGroup> buildGroups(
            Activity activity, PackageManager pm, List<AppWidgetProviderInfo> providers) {
        Map<String, WidgetAppGroup> map = new HashMap<>();
        for (AppWidgetProviderInfo info : providers) {
            if (info == null || info.provider == null) continue;
            String pkg = info.provider.getPackageName();
            WidgetAppGroup group = map.get(pkg);
            if (group == null) {
                String label = resolveSafeAppLabel(pm, pkg);
                Drawable icon = null;
                try {
                    icon = IconNormalizer.normalizeWithShape(activity, pm.getApplicationIcon(pkg), IconNormalizer.SHAPE_CIRCLE);
                } catch (Throwable ignored) {}
                group = new WidgetAppGroup(pkg, label, icon);
                map.put(pkg, group);
            }
            group.widgets.add(info);
        }
        List<WidgetAppGroup> groups = new ArrayList<>(map.values());
        Collections.sort(groups, new Comparator<WidgetAppGroup>() {
            @Override
            public int compare(WidgetAppGroup a, WidgetAppGroup b) {
                return a.appLabel.compareToIgnoreCase(b.appLabel);
            }
        });
        return groups;
    }

    private static String resolveSafeAppLabel(PackageManager pm, String pkg) {
        try {
            CharSequence l = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
            if (l != null) return l.toString();
        } catch (Throwable ignored) {}
        return pkg;
    }

    // -------------------------------------------------------------------------
    // FEATURED TAB (2-col & full-width live showcase matching Pixel Launcher)
    // -------------------------------------------------------------------------

    private static void renderFeaturedShowcase(
            final Activity activity,
            final PackageManager pm,
            final AlertDialog dialog,
            LinearLayout container,
            List<WidgetAppGroup> groups,
            int gridCols,
            int gridRows,
            boolean isNight,
            float density,
            final PickerCallback callback) {
        container.removeAllViews();

        // Pick diverse curated widgets across priority apps
        final List<AppWidgetProviderInfo> pickedWide = new ArrayList<>();
        final List<AppWidgetProviderInfo> pickedCompact = new ArrayList<>();
        final Map<String, WidgetAppGroup> byPkg = new HashMap<>();
        for (WidgetAppGroup g : groups) {
            byPkg.put(g.packageName, g);
        }

        List<WidgetAppGroup> ordered = new ArrayList<>();
        for (String pPkg : FEATURED_PKG_PRIORITY) {
            WidgetAppGroup g = byPkg.get(pPkg);
            if (g != null) ordered.add(g);
        }
        for (WidgetAppGroup g : groups) {
            if (!ordered.contains(g)) ordered.add(g);
        }

        int totalAdded = 0;
        for (WidgetAppGroup g : ordered) {
            if (totalAdded >= 12) break;
            int perApp = 0;
            for (AppWidgetProviderInfo info : g.widgets) {
                if (perApp >= 2 || totalAdded >= 12) break;
                int[] span = resolveWidgetGridSpan(activity, info, gridCols, gridRows);
                if (span[0] >= 4 && pickedWide.size() < 4) {
                    pickedWide.add(info);
                    perApp++;
                    totalAdded++;
                } else if (span[0] < 4 && pickedCompact.size() < 8) {
                    pickedCompact.add(info);
                    perApp++;
                    totalAdded++;
                }
            }
        }

        // First render LW At a Glance + Compact pair if present, alternating compact 2-col pairs & full-width cards
        int cIdx = 0;
        int wIdx = 0;

        // Top 2-column compact row
        if (pickedCompact.size() >= 2) {
            addFeaturedCompactRow(activity, pm, dialog, container, byPkg,
                    pickedCompact.get(cIdx++), pickedCompact.get(cIdx++),
                    gridCols, gridRows, isNight, density, callback);
        }

        // Pixel Built-in Search + At a Glance quick card row
        addFeaturedBuiltinsRow(activity, dialog, container, isNight, density, callback);

        // Interleave wide + 2-column rows
        while (cIdx + 1 < pickedCompact.size() || wIdx < pickedWide.size()) {
            if (wIdx < pickedWide.size()) {
                AppWidgetProviderInfo wide = pickedWide.get(wIdx++);
                WidgetAppGroup wg = wide.provider != null ? byPkg.get(wide.provider.getPackageName()) : null;
                container.addView(buildFeaturedItemCard(activity, pm, dialog, wide, wg,
                        true, gridCols, gridRows, isNight, density, callback));
            }
            if (cIdx + 1 < pickedCompact.size()) {
                addFeaturedCompactRow(activity, pm, dialog, container, byPkg,
                        pickedCompact.get(cIdx++), pickedCompact.get(cIdx++),
                        gridCols, gridRows, isNight, density, callback);
            }
        }
        if (cIdx < pickedCompact.size()) {
            AppWidgetProviderInfo last = pickedCompact.get(cIdx);
            WidgetAppGroup wg = last.provider != null ? byPkg.get(last.provider.getPackageName()) : null;
            container.addView(buildFeaturedItemCard(activity, pm, dialog, last, wg,
                    true, gridCols, gridRows, isNight, density, callback));
        }
    }

    private static void addFeaturedBuiltinsRow(
            Activity activity, final AlertDialog dialog, LinearLayout parent,
            boolean isNight, float density, final PickerCallback callback) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.bottomMargin = Math.round(14 * density);
        row.setLayoutParams(rLp);

        row.addView(buildBuiltinFeaturedCard(activity, "At a Glance", "Calendar, weather & alerts",
                R.drawable.ic_glance_partly_cloudy_day, true, isNight, density, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        if (callback != null) callback.onPickAtAGlance();
                    }
                }));

        View gap = new View(activity);
        gap.setLayoutParams(new LinearLayout.LayoutParams(Math.round(10 * density), 1));
        row.addView(gap);

        row.addView(buildBuiltinFeaturedCard(activity, "Google Search Bar", "Quick voice & Lens bar",
                R.drawable.ic_google_g, false, isNight, density, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dialog.dismiss();
                        if (callback != null) callback.onPickSearchBar();
                    }
                }));

        parent.addView(row);
    }

    private static LinearLayout buildBuiltinFeaturedCard(
            Activity activity, String title, String subtitle, int iconRes, boolean showAccentBox,
            boolean isNight, float density, View.OnClickListener clickListener) {
        LinearLayout outer = new LinearLayout(activity);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.CENTER_HORIZONTAL);
        outer.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        outer.setClickable(true);
        outer.setFocusable(true);
        outer.setOnClickListener(clickListener);

        FrameLayout box = new FrameLayout(activity);
        int h = Math.round(92 * density);
        box.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        if (LauncherTheme.isLiquidGlass(activity)) {
            box.setBackground(LauncherTheme.makeSurfaceCardDrawable(
                    activity, box, isNight, 22f, LiquidGlassEngine.ROLE_SETTINGS_ROW));
        } else {
            int boxFill = isNight ? 0xFF24272F : 0xFFEAEFF8;
            box.setBackground(LauncherTheme.makeRoundedRectDrawable(boxFill, Color.TRANSPARENT, 22f * density, 0f));
        }

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER);
        inner.setPadding(Math.round(12 * density), Math.round(10 * density),
                Math.round(12 * density), Math.round(10 * density));

        ImageView iv = new ImageView(activity);
        int sz = Math.round(28 * density);
        iv.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
        iv.setImageResource(iconRes);
        inner.addView(iv);

        TextView sub = new TextView(activity);
        sub.setText(subtitle);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        sub.setTextColor(LauncherTheme.textSecondary(isNight));
        sub.setGravity(Gravity.CENTER);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setPadding(0, Math.round(6 * density), 0, 0);
        inner.addView(sub);

        box.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        outer.addView(box);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tvTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvTitle.setTextColor(LauncherTheme.textPrimary(isNight));
        tvTitle.setGravity(Gravity.CENTER);
        tvTitle.setSingleLine(true);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        tvTitle.setPadding(Math.round(4 * density), Math.round(7 * density), Math.round(4 * density), 0);
        outer.addView(tvTitle);
        return outer;
    }

    private static void addFeaturedCompactRow(
            Activity activity, PackageManager pm, AlertDialog dialog, LinearLayout parent,
            Map<String, WidgetAppGroup> byPkg,
            AppWidgetProviderInfo left, AppWidgetProviderInfo right,
            int gridCols, int gridRows, boolean isNight, float density, PickerCallback callback) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.bottomMargin = Math.round(14 * density);
        row.setLayoutParams(rLp);

        WidgetAppGroup lg = left.provider != null ? byPkg.get(left.provider.getPackageName()) : null;
        WidgetAppGroup rg = right.provider != null ? byPkg.get(right.provider.getPackageName()) : null;
        row.addView(buildFeaturedItemCard(activity, pm, dialog, left, lg, false, gridCols, gridRows, isNight, density, callback));
        View gap = new View(activity);
        gap.setLayoutParams(new LinearLayout.LayoutParams(Math.round(10 * density), 1));
        row.addView(gap);
        row.addView(buildFeaturedItemCard(activity, pm, dialog, right, rg, false, gridCols, gridRows, isNight, density, callback));
        parent.addView(row);
    }

    private static LinearLayout buildFeaturedItemCard(
            final Activity activity,
            final PackageManager pm,
            final AlertDialog dialog,
            final AppWidgetProviderInfo info,
            WidgetAppGroup group,
            boolean fullWidth,
            int gridCols,
            int gridRows,
            boolean isNight,
            float density,
            final PickerCallback callback) {
        final int[] span = resolveWidgetGridSpan(activity, info, gridCols, gridRows);
        final String wLabel = resolveWidgetLabel(pm, info);
        final Drawable appIcon = group != null ? group.appIcon : null;
        final Drawable preview = loadWidgetPreview(activity, info, appIcon);

        LinearLayout outer = new LinearLayout(activity);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setGravity(Gravity.CENTER_HORIZONTAL);
        if (fullWidth) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Math.round(14 * density);
            outer.setLayoutParams(lp);
        } else {
            outer.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        FrameLayout previewBox = new FrameLayout(activity);
        int boxH = fullWidth ? Math.round(122 * density) : Math.round(112 * density);
        previewBox.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, boxH));
        if (LauncherTheme.isLiquidGlass(activity)) {
            previewBox.setBackground(LauncherTheme.makeSurfaceCardDrawable(
                    activity, previewBox, isNight, 22f, LiquidGlassEngine.ROLE_SETTINGS_ROW));
        } else {
            int boxFill = isNight ? 0xFF24272F : 0xFFEAEFF8;
            previewBox.setBackground(LauncherTheme.makeRoundedRectDrawable(boxFill, Color.TRANSPARENT, 22f * density, 0f));
        }
        previewBox.setPadding(Math.round(10 * density), Math.round(10 * density),
                Math.round(10 * density), Math.round(10 * density));

        ImageView ivPrev = new ImageView(activity);
        ivPrev.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (preview != null) {
            ivPrev.setImageDrawable(preview);
            ivPrev.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        } else if (appIcon != null) {
            ivPrev.setImageDrawable(appIcon);
            int iconSz = Math.round(44 * density);
            ivPrev.setLayoutParams(new FrameLayout.LayoutParams(iconSz, iconSz, Gravity.CENTER));
        }
        previewBox.addView(ivPrev);
        outer.addView(previewBox);

        // Footer label row with tiny app badge + widget title
        LinearLayout lblRow = new LinearLayout(activity);
        lblRow.setOrientation(LinearLayout.HORIZONTAL);
        lblRow.setGravity(Gravity.CENTER);
        lblRow.setPadding(Math.round(4 * density), Math.round(7 * density), Math.round(4 * density), 0);

        if (appIcon != null) {
            ImageView tinyIcon = new ImageView(activity);
            int tiSz = Math.round(15 * density);
            LinearLayout.LayoutParams tiLp = new LinearLayout.LayoutParams(tiSz, tiSz);
            tiLp.setMarginEnd(Math.round(6 * density));
            tinyIcon.setLayoutParams(tiLp);
            tinyIcon.setImageDrawable(appIcon);
            lblRow.addView(tinyIcon);
        }

        TextView tvLabel = new TextView(activity);
        tvLabel.setText(wLabel);
        tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvLabel.setTextColor(LauncherTheme.textPrimary(isNight));
        tvLabel.setSingleLine(true);
        tvLabel.setEllipsize(TextUtils.TruncateAt.END);
        lblRow.addView(tvLabel);
        outer.addView(lblRow);

        attachWidgetPickAndDragTouch(activity, dialog, outer, info, span[0], span[1],
                preview != null ? preview : appIcon, callback);
        return outer;
    }

    // -------------------------------------------------------------------------
    // BROWSE TAB (Clean tonal expandable app rows matching Pixel Launcher)
    // -------------------------------------------------------------------------

    private static void renderBrowseGroups(
            final Activity activity,
            final PackageManager pm,
            final AlertDialog dialog,
            LinearLayout container,
            List<WidgetAppGroup> groups,
            String query,
            String filterPkg,
            final int gridCols,
            final int gridRows,
            final boolean isNight,
            final float density,
            final PickerCallback callback) {
        container.removeAllViews();

        List<WidgetAppGroup> filtered = new ArrayList<>();
        for (WidgetAppGroup g : groups) {
            if (TextUtils.isEmpty(query)) {
                filtered.add(g);
                continue;
            }
            if (g.appLabel.toLowerCase(Locale.getDefault()).contains(query)) {
                filtered.add(g);
                continue;
            }
            for (AppWidgetProviderInfo info : g.widgets) {
                if (resolveWidgetLabel(pm, info).toLowerCase(Locale.getDefault()).contains(query)) {
                    filtered.add(g);
                    break;
                }
            }
        }

        if (filtered.isEmpty()) {
            TextView tvEmpty = new TextView(activity);
            tvEmpty.setText("No widgets match \"" + query + "\"");
            tvEmpty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            tvEmpty.setTextColor(LauncherTheme.textSecondary(isNight));
            tvEmpty.setGravity(Gravity.CENTER);
            tvEmpty.setPadding(Math.round(16 * density), Math.round(36 * density),
                    Math.round(16 * density), Math.round(36 * density));
            container.addView(tvEmpty);
            return;
        }

        boolean isGlass = LauncherTheme.isLiquidGlass(activity);
        int cardFill = isNight ? 0xFF272933 : 0xFFF2F5FB;
        int circleFill = isGlass
                ? (isNight ? 0x3CFFFFFF : 0x70FFFFFF)
                : (isNight ? 0xFF343743 : 0xFFDCE2EF);
        int primaryText = LauncherTheme.textPrimary(isNight);
        int secondaryText = LauncherTheme.textSecondary(isNight);

        for (final WidgetAppGroup g : filtered) {
            final LinearLayout card = new LinearLayout(activity);
            card.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cLp.bottomMargin = Math.round(8 * density);
            card.setLayoutParams(cLp);
            card.setBackground(isGlass
                    ? LauncherTheme.makeSurfaceCardDrawable(activity, card, isNight, 24f, LiquidGlassEngine.ROLE_SETTINGS_ROW)
                    : LauncherTheme.makeRoundedRectDrawable(cardFill, Color.TRANSPARENT, 24f * density, 0f));

            // Header row
            LinearLayout header = new LinearLayout(activity);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setMinimumHeight(Math.round(68 * density));
            header.setPadding(Math.round(16 * density), Math.round(12 * density),
                    Math.round(16 * density), Math.round(12 * density));

            ImageView ivApp = new ImageView(activity);
            int iconSz = Math.round(40 * density);
            LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(iconSz, iconSz);
            aLp.setMarginEnd(Math.round(14 * density));
            ivApp.setLayoutParams(aLp);
            if (g.appIcon != null) ivApp.setImageDrawable(g.appIcon);
            header.addView(ivApp);

            LinearLayout col = new LinearLayout(activity);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvApp = new TextView(activity);
            tvApp.setText(g.appLabel);
            tvApp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            tvApp.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tvApp.setTextColor(primaryText);
            col.addView(tvApp);

            int cnt = g.widgets.size();
            TextView tvCount = new TextView(activity);
            tvCount.setText(cnt + (cnt == 1 ? " widget" : " widgets"));
            tvCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            tvCount.setTextColor(secondaryText);
            col.addView(tvCount);
            header.addView(col);

            final FrameLayout chevronBtn = new FrameLayout(activity);
            int chSize = Math.round(32 * density);
            chevronBtn.setLayoutParams(new LinearLayout.LayoutParams(chSize, chSize));
            chevronBtn.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    circleFill, Color.TRANSPARENT, chSize * 0.5f, 0f));

            final ImageView ivChevron = new ImageView(activity);
            int icSz = Math.round(18 * density);
            ivChevron.setLayoutParams(new FrameLayout.LayoutParams(icSz, icSz, Gravity.CENTER));
            ivChevron.setImageResource(R.drawable.ic_arrow_down);
            ivChevron.setColorFilter(primaryText);
            chevronBtn.addView(ivChevron);
            header.addView(chevronBtn);

            card.addView(header);

            // Expandable widgets drawer inside app card
            final LinearLayout expandBody = new LinearLayout(activity);
            expandBody.setOrientation(LinearLayout.VERTICAL);
            expandBody.setPadding(Math.round(14 * density), 0, Math.round(14 * density), Math.round(14 * density));

            final boolean startOpen = g.expanded || !TextUtils.isEmpty(query)
                    || (!TextUtils.isEmpty(filterPkg) && filterPkg.equals(g.packageName));
            g.expanded = startOpen;
            ivChevron.setRotation(startOpen ? 180f : 0f);
            expandBody.setVisibility(startOpen ? View.VISIBLE : View.GONE);
            if (startOpen) {
                populateExpandedAppWidgets(activity, pm, dialog, expandBody, g,
                        gridCols, gridRows, isNight, density, callback);
            }

            header.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    g.expanded = !g.expanded;
                    ivChevron.animate().cancel();
                    ivChevron.animate().rotation(g.expanded ? 180f : 0f)
                            .setDuration(DisplayRefreshHelper.scaleDurationMs(220))
                            .setInterpolator(UiMotion.EMPHASIZED_DECEL)
                            .start();
                    Object oldAnim = expandBody.getTag(0x7F0A1199);
                    if (oldAnim instanceof android.animation.ValueAnimator) {
                        ((android.animation.ValueAnimator) oldAnim).cancel();
                    }
                    if (g.expanded) {
                        if (expandBody.getChildCount() == 0) {
                            populateExpandedAppWidgets(activity, pm, dialog, expandBody, g,
                                    gridCols, gridRows, isNight, density, callback);
                            LauncherTheme.applySystemFontToViewTree(activity, expandBody);
                        }
                        int availW = card.getWidth() - card.getPaddingLeft() - card.getPaddingRight();
                        if (availW <= 0) {
                            availW = activity.getResources().getDisplayMetrics().widthPixels - Math.round(40f * density);
                        }
                        expandBody.measure(
                                View.MeasureSpec.makeMeasureSpec(availW, View.MeasureSpec.EXACTLY),
                                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                        final int targetH = Math.max(1, expandBody.getMeasuredHeight());
                        ViewGroup.LayoutParams lp = expandBody.getLayoutParams();
                        if (lp != null) {
                            lp.height = 0;
                            expandBody.setLayoutParams(lp);
                        }
                        expandBody.setAlpha(0f);
                        expandBody.setVisibility(View.VISIBLE);
                        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f);
                        va.setDuration(DisplayRefreshHelper.scaleDurationMs(240));
                        va.setInterpolator(UiMotion.EMPHASIZED_DECEL);
                        va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                            @Override
                            public void onAnimationUpdate(android.animation.ValueAnimator animation) {
                                float f = (Float) animation.getAnimatedValue();
                                ViewGroup.LayoutParams clp = expandBody.getLayoutParams();
                                if (clp != null) {
                                    clp.height = Math.round(targetH * f);
                                    expandBody.setLayoutParams(clp);
                                }
                                expandBody.setAlpha(Math.min(1f, f * 1.35f));
                            }
                        });
                        va.addListener(new android.animation.AnimatorListenerAdapter() {
                            @Override
                            public void onAnimationEnd(android.animation.Animator animation) {
                                expandBody.setTag(0x7F0A1199, null);
                                ViewGroup.LayoutParams clp = expandBody.getLayoutParams();
                                if (clp != null) {
                                    clp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                                    expandBody.setLayoutParams(clp);
                                }
                                expandBody.setAlpha(1f);
                            }
                        });
                        expandBody.setTag(0x7F0A1199, va);
                        va.start();
                    } else {
                        final int startH = expandBody.getHeight();
                        if (startH <= 0) {
                            expandBody.setVisibility(View.GONE);
                            return;
                        }
                        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(1f, 0f);
                        va.setDuration(DisplayRefreshHelper.scaleDurationMs(190));
                        va.setInterpolator(UiMotion.EMPHASIZED_DECEL);
                        va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                            @Override
                            public void onAnimationUpdate(android.animation.ValueAnimator animation) {
                                float f = (Float) animation.getAnimatedValue();
                                ViewGroup.LayoutParams clp = expandBody.getLayoutParams();
                                if (clp != null) {
                                    clp.height = Math.max(0, Math.round(startH * f));
                                    expandBody.setLayoutParams(clp);
                                }
                                expandBody.setAlpha(f);
                            }
                        });
                        va.addListener(new android.animation.AnimatorListenerAdapter() {
                            @Override
                            public void onAnimationEnd(android.animation.Animator animation) {
                                expandBody.setTag(0x7F0A1199, null);
                                expandBody.setVisibility(View.GONE);
                                expandBody.setAlpha(1f);
                                ViewGroup.LayoutParams clp = expandBody.getLayoutParams();
                                if (clp != null) {
                                    clp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                                    expandBody.setLayoutParams(clp);
                                }
                            }
                        });
                        expandBody.setTag(0x7F0A1199, va);
                        va.start();
                    }
                }
            });

            card.addView(expandBody);
            container.addView(card);
        }
    }

    private static void populateExpandedAppWidgets(
            Activity activity, PackageManager pm, AlertDialog dialog, LinearLayout body,
            WidgetAppGroup group, int gridCols, int gridRows,
            boolean isNight, float density, PickerCallback callback) {
        body.removeAllViews();
        boolean isGlass = LauncherTheme.isLiquidGlass(activity);
        int previewBg = isGlass
                ? (isNight ? 0x2A0F1826 : 0x4CFFFFFF)
                : (isNight ? 0xFF15171C : 0xFFE4E9F4);
        int primaryText = LauncherTheme.textPrimary(isNight);
        int secondaryText = LauncherTheme.textSecondary(isNight);

        for (AppWidgetProviderInfo info : group.widgets) {
            int[] span = resolveWidgetGridSpan(activity, info, gridCols, gridRows);
            String label = resolveWidgetLabel(pm, info);
            String desc = loadWidgetDescription(pm, info);
            Drawable preview = loadWidgetPreview(activity, info, group.appIcon);

            LinearLayout item = new LinearLayout(activity);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(Math.round(8 * density), Math.round(10 * density),
                    Math.round(8 * density), Math.round(12 * density));

            FrameLayout prevFrame = new FrameLayout(activity);
            int pH = span[1] >= 3 ? Math.round(160 * density) : Math.round(118 * density);
            prevFrame.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, pH));
            prevFrame.setBackground(LauncherTheme.makeRoundedRectDrawable(previewBg, Color.TRANSPARENT, 20f * density, 0f));
            prevFrame.setPadding(Math.round(12 * density), Math.round(12 * density),
                    Math.round(12 * density), Math.round(12 * density));

            ImageView iv = new ImageView(activity);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (preview != null) {
                iv.setImageDrawable(preview);
                iv.setLayoutParams(new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
            } else if (group.appIcon != null) {
                iv.setImageDrawable(group.appIcon);
                int iconSz = Math.round(48 * density);
                iv.setLayoutParams(new FrameLayout.LayoutParams(iconSz, iconSz, Gravity.CENTER));
            }
            prevFrame.addView(iv);
            item.addView(prevFrame);

            TextView tvTitle = new TextView(activity);
            tvTitle.setText(label + "  •  " + span[0] + " × " + span[1]);
            tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            tvTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tvTitle.setTextColor(primaryText);
            tvTitle.setGravity(Gravity.CENTER);
            tvTitle.setPadding(0, Math.round(8 * density), 0, 0);
            item.addView(tvTitle);

            if (!TextUtils.isEmpty(desc)) {
                TextView tvDesc = new TextView(activity);
                tvDesc.setText(desc);
                tvDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                tvDesc.setTextColor(secondaryText);
                tvDesc.setGravity(Gravity.CENTER);
                tvDesc.setMaxLines(2);
                tvDesc.setEllipsize(TextUtils.TruncateAt.END);
                tvDesc.setPadding(Math.round(12 * density), Math.round(2 * density), Math.round(12 * density), 0);
                item.addView(tvDesc);
            }

            attachWidgetPickAndDragTouch(activity, dialog, item, info, span[0], span[1],
                    preview != null ? preview : group.appIcon, callback);
            body.addView(item);
        }
    }

    private static void attachWidgetPickAndDragTouch(
            final Activity activity,
            final AlertDialog dialog,
            View target,
            final AppWidgetProviderInfo info,
            final int spanX,
            final int spanY,
            final Drawable previewDrawable,
            final PickerCallback callback) {
        final int touchSlop = ViewConfiguration.get(activity).getScaledTouchSlop();
        target.setClickable(true);
        target.setFocusable(true);
        target.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                if (callback != null) callback.onPickWidgetTap(info, spanX, spanY);
            }
        });
        target.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                final float[] lastRaw = new float[]{0f, 0f};
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                lastRaw[0] = loc[0] + v.getWidth() * 0.5f;
                lastRaw[1] = loc[1] + v.getHeight() * 0.5f;
                dialog.dismiss();
                if (callback != null) {
                    callback.onPickWidgetDrag(info, spanX, spanY, previewDrawable, lastRaw[0], lastRaw[1]);
                }
                return true;
            }
        });
        target.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            boolean dragging = false;
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                int act = event.getActionMasked();
                if (act == MotionEvent.ACTION_DOWN) {
                    downX = event.getRawX();
                    downY = event.getRawY();
                    dragging = false;
                } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                    if (!dragging && Math.hypot(event.getRawX() - downX, event.getRawY() - downY) < touchSlop) {
                        return false;
                    }
                }
                return false;
            }
        });
    }

    private static String resolveWidgetLabel(PackageManager pm, AppWidgetProviderInfo info) {
        try {
            String l = info.loadLabel(pm);
            if (!TextUtils.isEmpty(l)) return l;
        } catch (Throwable ignored) {}
        return "Widget";
    }

    private static String loadWidgetDescription(PackageManager pm, AppWidgetProviderInfo info) {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                Method m = AppWidgetProviderInfo.class.getMethod("loadDescription", PackageManager.class);
                Object res = m.invoke(info, pm);
                if (res instanceof CharSequence) {
                    return res.toString();
                }
            } catch (Throwable ignored) {}
        }
        return "";
    }

    private static Drawable loadWidgetPreview(Activity activity, AppWidgetProviderInfo info, Drawable fallback) {
        try {
            DisplayMetrics dm = activity.getResources().getDisplayMetrics();
            Drawable d = info.loadPreviewImage(activity, dm.densityDpi);
            if (d != null) return d;
        } catch (Throwable ignored) {}
        return fallback;
    }

    private static void applyPickerSheetSurfaceTheme(
            Activity activity, boolean isNight, View sheetSurface, View handleView, android.graphics.Bitmap workspaceSnap) {
        if (sheetSurface == null) return;
        final float density = activity.getResources().getDisplayMetrics().density;
        int style = LauncherTheme.getActiveSurfaceStyle(activity);
        final float radiusPx = 28f * density;
        if (style == LauncherTheme.SURFACE_LIQUID_GLASS) {
            sheetSurface.setBackground(LauncherTheme.makeLiquidGlassDrawable(activity, isNight, radiusPx, 0f, 0f, true));
        } else if (style == LauncherTheme.SURFACE_LIQUID_GLASS_IOS) {
            sheetSurface.setBackground(LauncherTheme.makeLiquidGlassIosDrawable(isNight, radiusPx, 0f, 0.9f * density, true));
        } else if (style == LauncherTheme.SURFACE_AMOLED_MINIMAL) {
            sheetSurface.setBackground(LauncherTheme.makeTopRoundedSheetDrawable(
                    isNight ? 0xFF000000 : 0xFFFFFFFF,
                    isNight ? 0x26FFFFFF : 0x16000000,
                    radiusPx, 0.8f * density));
        } else {
            int bg = isNight
                    ? LauncherTheme.resolveSystemColor(activity, "system_neutral1_900", 0xFF1D1F27)
                    : LauncherTheme.resolveSystemColor(activity, "system_neutral1_50", 0xFFF3F5FA);
            sheetSurface.setBackground(LauncherTheme.makeTopRoundedSheetDrawable(
                    Color.argb(0xFC, Color.red(bg), Color.green(bg), Color.blue(bg)),
                    Color.TRANSPARENT,
                    radiusPx, 0f));
        }
        sheetSurface.setClipToOutline(true);
        sheetSurface.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int r = Math.round(radiusPx);
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight() + r, r);
            }
        });
        if (handleView != null) {
            handleView.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    LauncherTheme.drawerHandleColor(isNight), Color.TRANSPARENT, 2.5f * density, 0f));
        }
        TextView tvTitle = sheetSurface.findViewById(R.id.tv_widget_picker_title);
        if (tvTitle != null) tvTitle.setTextColor(LauncherTheme.textPrimary(isNight));
    }
}
