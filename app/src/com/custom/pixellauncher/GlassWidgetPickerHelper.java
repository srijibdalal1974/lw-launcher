package com.custom.pixellauncher;

import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.UserHandle;
import android.os.UserManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RemoteViews;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pixel / Lawnchair 15 style Grouped Widget Picker rendered in LW Launcher's Liquid Glass theme.
 * Displays real widget previews (Android 12+ previewLayout or loadPreviewImage), accurate cell spans,
 * Work/Personal tabs when applicable, search filtering, tap-to-place, and hold-to-drag placement.
 */
public final class GlassWidgetPickerHelper {

    public interface PickerCallback {
        String getAppLabel(PackageManager pm, String pkg);
        void onPickSearchBar();
        void onPickAtAGlance();
        void onPickWidgetTap(AppWidgetProviderInfo info, int spanX, int spanY);
        void onPickWidgetDrag(AppWidgetProviderInfo info, int spanX, int spanY, Drawable previewDrawable, float rawX, float rawY);
    }

    private GlassWidgetPickerHelper() {}

    public static int[] resolveWidgetGridSpan(Context context, AppWidgetProviderInfo info, int gridCols, int gridRows) {
        float density = context.getResources().getDisplayMetrics().density;
        if (density <= 0f) density = 1f;
        int cols = Math.max(2, gridCols);
        int rows = Math.max(2, gridRows);

        int spanC = -1;
        int spanR = -1;
        if (info != null && Build.VERSION.SDK_INT >= 31) {
            try {
                Field fW = AppWidgetProviderInfo.class.getField("targetCellWidth");
                Field fH = AppWidgetProviderInfo.class.getField("targetCellHeight");
                int tcW = fW.getInt(info);
                int tcH = fH.getInt(info);
                if (tcW > 0) spanC = tcW;
                if (tcH > 0) spanR = tcH;
            } catch (Throwable ignored) {}
        }

        if (spanC <= 0 || spanR <= 0) {
            int minWDp = (info != null) ? Math.round(info.minWidth / density) : 140;
            int minHDp = (info != null) ? Math.round(info.minHeight / density) : 110;
            if (spanC <= 0) spanC = Math.max(1, Math.min(4, (minWDp + 30) / 70));
            if (spanR <= 0) spanR = Math.max(1, Math.min(4, (minHDp + 30) / 70));
        }

        if (cols >= 9) {
            spanC = Math.min(cols, spanC * 2);
            spanR = Math.min(rows, spanR * 2);
        } else {
            spanC = Math.min(cols, spanC);
            spanR = Math.min(rows, spanR);
        }
        return new int[]{Math.max(1, spanC), Math.max(1, spanR)};
    }

    private static View buildLivePreviewView(Context context, AppWidgetProviderInfo info) {
        if (info == null || info.provider == null) return null;
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                Field fPreviewLayout = AppWidgetProviderInfo.class.getField("previewLayout");
                int layoutId = fPreviewLayout.getInt(info);
                if (layoutId != 0) {
                    RemoteViews rv = new RemoteViews(info.provider.getPackageName(), layoutId);
                    Context hostCtx = context.getApplicationContext();
                    View inflated = rv.apply(hostCtx, new FrameLayout(context) {
                        @Override
                        public boolean onInterceptTouchEvent(MotionEvent ev) {
                            return true;
                        }
                    });
                    if (inflated != null) {
                        return inflated;
                    }
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static CharSequence loadWidgetDescription(Context context, AppWidgetProviderInfo info) {
        if (info == null || Build.VERSION.SDK_INT < 31) return null;
        try {
            Method m = AppWidgetProviderInfo.class.getMethod("loadDescription", Context.class);
            Object res = m.invoke(info, context);
            return (res instanceof CharSequence) ? (CharSequence) res : null;
        } catch (Throwable ignored) {}
        return null;
    }

    private static boolean isWorkProfileProvider(Context context, AppWidgetProviderInfo info) {
        if (info == null || Build.VERSION.SDK_INT < 21) return false;
        try {
            UserHandle profile = info.getProfile();
            if (profile == null) return false;
            return !profile.equals(android.os.Process.myUserHandle());
        } catch (Throwable ignored) {}
        return false;
    }

    public static void show(
            final MainActivity activity,
            final AppWidgetManager appWidgetManager,
            final String filterPkg,
            final int gridCols,
            final int gridRows,
            final PickerCallback callback) {
        if (activity == null || appWidgetManager == null || callback == null) return;

        final boolean isNight = LauncherTheme.isNightMode(activity);
        final float density = activity.getResources().getDisplayMetrics().density;
        final LayoutInflater inflater = LayoutInflater.from(activity);
        final View sheetView = inflater.inflate(R.layout.dialog_widget_picker, null);

        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setView(sheetView)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setGravity(Gravity.BOTTOM);
            dialog.getWindow().setWindowAnimations(0);
        }

        DisplayRefreshHelper.requestInteractiveBoost(activity, true);
        dialog.show();
        DisplayRefreshHelper.applyWindowRefreshPreference(dialog.getWindow(), activity, true);
        UiMotion.animateSheetSlideIn(sheetView);

        // Apply LW Launcher's Liquid Glass / active surface style seamlessly
        View sheetRoot = sheetView.findViewById(R.id.widget_picker_root);
        LauncherTheme.applySettingsSheetTheme(activity, isNight, sheetRoot);
        boolean isGlass = (LauncherTheme.getActiveSurfaceStyle(activity) == LauncherTheme.SURFACE_LIQUID_GLASS);
        UiMotion.setDialogBlurBehindDp(dialog.getWindow(), isGlass ? 26f : 12f);

        View dragHandle = sheetView.findViewById(R.id.v_widget_picker_handle);
        if (dragHandle != null) {
            dragHandle.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    LauncherTheme.drawerHandleColor(isNight), Color.TRANSPARENT, 3f * density, 0));
        }

        TextView tvTitle = sheetView.findViewById(R.id.tv_widget_picker_title);
        TextView tvSub = sheetView.findViewById(R.id.tv_widget_picker_subtitle);
        if (tvTitle != null) tvTitle.setTextColor(LauncherTheme.textPrimary(isNight));
        if (tvSub != null) tvSub.setTextColor(LauncherTheme.textSecondary(isNight));

        TextView btnClose = sheetView.findViewById(R.id.btn_close_widget_picker);
        if (btnClose != null) {
            btnClose.setTextColor(LauncherTheme.textPrimary(isNight));
            btnClose.setBackground(LauncherTheme.makeSurfaceCardDrawable(activity, isNight, 16f));
            btnClose.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                }
            });
        }

        View searchContainer = sheetView.findViewById(R.id.widget_picker_search_box);
        if (searchContainer != null) {
            searchContainer.setBackground(LauncherTheme.makeSurfaceCardDrawable(activity, isNight, 24f));
        }
        ImageView ivSearchIcon = sheetView.findViewById(R.id.iv_widget_picker_search_icon);
        if (ivSearchIcon != null) {
            ivSearchIcon.setColorFilter(LauncherTheme.iconSecondary(isNight));
        }
        final EditText etSearch = sheetView.findViewById(R.id.et_widget_picker_search);
        if (etSearch != null) {
            etSearch.setTextColor(LauncherTheme.textPrimary(isNight));
            etSearch.setHintTextColor(LauncherTheme.textSecondary(isNight));
        }

        // Essentials quick actions (styled in Liquid Glass cards)
        View essentialsCard = sheetView.findViewById(R.id.card_widget_essentials);
        if (essentialsCard != null) {
            essentialsCard.setBackground(LauncherTheme.makeSurfaceCardDrawable(activity, isNight, 18f));
        }
        View btnSearchWidget = sheetView.findViewById(R.id.btn_add_search_bar_widget);
        if (btnSearchWidget != null) {
            btnSearchWidget.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    LauncherTheme.accentContainer(activity, isNight), Color.TRANSPARENT, 14f * density, 0));
            btnSearchWidget.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    callback.onPickSearchBar();
                }
            });
        }
        View btnGlanceWidget = sheetView.findViewById(R.id.btn_add_calendar_widget);
        if (btnGlanceWidget != null) {
            btnGlanceWidget.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    LauncherTheme.accentContainer(activity, isNight), Color.TRANSPARENT, 14f * density, 0));
            btnGlanceWidget.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    callback.onPickAtAGlance();
                }
            });
        }

        final PackageManager pm = activity.getPackageManager();
        List<AppWidgetProviderInfo> allProviders = appWidgetManager.getInstalledProviders();
        if (allProviders == null) allProviders = new ArrayList<>();

        final List<AppWidgetProviderInfo> personalProviders = new ArrayList<>();
        final List<AppWidgetProviderInfo> workProviders = new ArrayList<>();
        for (AppWidgetProviderInfo info : allProviders) {
            if (info == null || info.provider == null) continue;
            if (isWorkProfileProvider(activity, info)) {
                workProviders.add(info);
            } else {
                personalProviders.add(info);
            }
        }

        // Personal / Work segmented tabs (only visible if Work widgets exist, just like Pixel/Lawnchair)
        View profileTabsRow = sheetView.findViewById(R.id.ll_widget_profile_tabs);
        final TextView tabPersonal = sheetView.findViewById(R.id.btn_widget_tab_personal);
        final TextView tabWork = sheetView.findViewById(R.id.btn_widget_tab_work);
        final int[] activeTab = {0}; // 0=Personal, 1=Work
        final android.widget.ScrollView svPicker = sheetView.findViewById(R.id.sv_widget_picker);
        final LinearLayout llAccordion = sheetView.findViewById(R.id.ll_widgets_apps_accordion);
        if (llAccordion == null) return;

        final List<View> renderedGroups = new ArrayList<>();

        final Runnable updateTabStyles = new Runnable() {
            @Override
            public void run() {
                if (tabPersonal == null || tabWork == null) return;
                boolean pOn = (activeTab[0] == 0);
                int accentFill = LauncherTheme.accentPrimary(activity, isNight);
                int inactFill = LauncherTheme.cardSurfaceColor(activity, isNight);
                int inactStroke = LauncherTheme.cardStrokeColor(activity, isNight);
                tabPersonal.setBackground(pOn
                        ? LauncherTheme.makeRoundedRectDrawable(accentFill, Color.TRANSPARENT, 18f * density, 0)
                        : LauncherTheme.makeRoundedRectDrawable(inactFill, inactStroke, 18f * density, 0.8f * density));
                tabPersonal.setTextColor(pOn ? Color.WHITE : LauncherTheme.textPrimary(isNight));
                tabWork.setBackground(!pOn
                        ? LauncherTheme.makeRoundedRectDrawable(accentFill, Color.TRANSPARENT, 18f * density, 0)
                        : LauncherTheme.makeRoundedRectDrawable(inactFill, inactStroke, 18f * density, 0.8f * density));
                tabWork.setTextColor(!pOn ? Color.WHITE : LauncherTheme.textPrimary(isNight));
            }
        };

        final Runnable[] rebuildList = new Runnable[1];
        rebuildList[0] = new Runnable() {
            @Override
            public void run() {
                llAccordion.removeAllViews();
                renderedGroups.clear();

                List<AppWidgetProviderInfo> srcList = (activeTab[0] == 1 && !workProviders.isEmpty())
                        ? workProviders : personalProviders;

                Map<String, List<AppWidgetProviderInfo>> grouped = new HashMap<>();
                for (AppWidgetProviderInfo info : srcList) {
                    String pkg = info.provider.getPackageName();
                    List<AppWidgetProviderInfo> bucket = grouped.get(pkg);
                    if (bucket == null) {
                        bucket = new ArrayList<>();
                        grouped.put(pkg, bucket);
                    }
                    bucket.add(info);
                }

                List<String> sortedPkgs = new ArrayList<>(grouped.keySet());
                Collections.sort(sortedPkgs, new Comparator<String>() {
                    @Override
                    public int compare(String p1, String p2) {
                        return callback.getAppLabel(pm, p1).compareToIgnoreCase(callback.getAppLabel(pm, p2));
                    }
                });

                String initialQuery = (etSearch != null && etSearch.getText() != null)
                        ? etSearch.getText().toString().trim().toLowerCase(Locale.getDefault()) : "";

                for (final String pkg : sortedPkgs) {
                    final List<AppWidgetProviderInfo> widgetList = grouped.get(pkg);
                    if (widgetList == null || widgetList.isEmpty()) continue;

                    // Sort widgets smallest to largest cleanly
                    Collections.sort(widgetList, new Comparator<AppWidgetProviderInfo>() {
                        @Override
                        public int compare(AppWidgetProviderInfo a, AppWidgetProviderInfo b) {
                            long areaA = (long) Math.max(1, a.minWidth) * Math.max(1, a.minHeight);
                            long areaB = (long) Math.max(1, b.minWidth) * Math.max(1, b.minHeight);
                            return Long.compare(areaA, areaB);
                        }
                    });

                    final String appLabel = callback.getAppLabel(pm, pkg);
                    final View groupView = inflater.inflate(R.layout.item_widget_app_group, llAccordion, false);
                    View headerRow = groupView.findViewById(R.id.row_app_header);
                    ImageView ivIcon = groupView.findViewById(R.id.iv_app_group_icon);
                    TextView tvName = groupView.findViewById(R.id.tv_app_group_name);
                    TextView tvCount = groupView.findViewById(R.id.tv_app_widget_count);
                    final ImageView ivChevron = groupView.findViewById(R.id.iv_app_group_chevron);
                    final LinearLayout llWidgetsList = groupView.findViewById(R.id.ll_app_widgets_list);

                    if (headerRow != null) {
                        headerRow.setBackground(LauncherTheme.makeSurfaceCardDrawable(activity, isNight, 18f));
                    }
                    tvName.setText(appLabel);
                    tvName.setTextColor(LauncherTheme.textPrimary(isNight));
                    tvCount.setText(widgetList.size() + (widgetList.size() == 1 ? " widget" : " widgets"));
                    tvCount.setTextColor(LauncherTheme.textSecondary(isNight));
                    ivChevron.setColorFilter(LauncherTheme.iconSecondary(isNight));

                    Drawable appIcon = null;
                    try {
                        appIcon = pm.getApplicationIcon(pkg);
                    } catch (Exception ignored) {}
                    if (appIcon != null) {
                        ivIcon.setImageDrawable(appIcon);
                    } else {
                        ivIcon.setImageResource(R.drawable.ic_widgets);
                    }

                    final StringBuilder searchTags = new StringBuilder(appLabel.toLowerCase(Locale.getDefault()));
                    final boolean[] previewsBuilt = {false};
                    final Drawable cachedAppIcon = appIcon;

                    final Runnable ensureWidgetPreviewsPopulated = new Runnable() {
                        @Override
                        public void run() {
                            if (previewsBuilt[0]) return;
                            previewsBuilt[0] = true;
                            for (final AppWidgetProviderInfo wInfo : widgetList) {
                                final View entryView = inflater.inflate(R.layout.item_widget_entry, llWidgetsList, false);
                                entryView.setBackground(LauncherTheme.makeSurfaceCardDrawable(activity, isNight, 20f));

                                FrameLayout flPreviewHost = entryView.findViewById(R.id.fl_widget_preview_host);
                                ImageView ivPreview = entryView.findViewById(R.id.iv_widget_entry_preview);
                                TextView tvLabel = entryView.findViewById(R.id.tv_widget_entry_label);
                                TextView tvDims = entryView.findViewById(R.id.tv_widget_entry_dimensions);
                                TextView tvDesc = entryView.findViewById(R.id.tv_widget_entry_desc);

                                String wLabel = (wInfo.label != null && !wInfo.label.isEmpty()) ? wInfo.label : appLabel;
                                tvLabel.setText(wLabel);
                                tvLabel.setTextColor(LauncherTheme.textPrimary(isNight));

                                final int[] span = resolveWidgetGridSpan(activity, wInfo, gridCols, gridRows);
                                tvDims.setText(span[0] + " × " + span[1]);
                                tvDims.setTextColor(LauncherTheme.onAccentContainer(activity, isNight));
                                tvDims.setBackground(LauncherTheme.makeRoundedRectDrawable(
                                        LauncherTheme.accentContainer(activity, isNight), Color.TRANSPARENT, 12f * density, 0));

                                CharSequence desc = loadWidgetDescription(activity, wInfo);
                                if (tvDesc != null) {
                                    if (desc != null && desc.length() > 0) {
                                        tvDesc.setText(desc);
                                        tvDesc.setTextColor(LauncherTheme.textSecondary(isNight));
                                        tvDesc.setVisibility(View.VISIBLE);
                                    } else {
                                        tvDesc.setVisibility(View.GONE);
                                    }
                                }

                                // Real widget visual preview: 1) API 31+ previewLayout RemoteViews, 2) loadPreviewImage, 3) app icon fallback
                                View liveView = buildLivePreviewView(activity, wInfo);
                                Drawable loadedPreviewDrawable = null;
                                if (liveView != null && flPreviewHost != null) {
                                    if (ivPreview != null) ivPreview.setVisibility(View.GONE);
                                    int previewW = Math.round(230 * density);
                                    int previewH = Math.round(Math.max(82, Math.min(160, span[1] * 56)) * density);
                                    FrameLayout.LayoutParams rvp = new FrameLayout.LayoutParams(previewW, previewH, Gravity.CENTER);
                                    liveView.setLayoutParams(rvp);
                                    liveView.setClickable(false);
                                    liveView.setFocusable(false);
                                    flPreviewHost.addView(liveView);
                                } else {
                                    try {
                                        loadedPreviewDrawable = wInfo.loadPreviewImage(activity, 0);
                                    } catch (Throwable ignored) {}
                                    if (loadedPreviewDrawable != null && ivPreview != null) {
                                        ivPreview.setVisibility(View.VISIBLE);
                                        ivPreview.setImageDrawable(loadedPreviewDrawable);
                                        ViewGroup.LayoutParams pLp = ivPreview.getLayoutParams();
                                        pLp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                                        pLp.height = Math.round(Math.max(84, Math.min(156, span[1] * 54)) * density);
                                        ivPreview.setLayoutParams(pLp);
                                        ivPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
                                    } else if (ivPreview != null) {
                                        ivPreview.setVisibility(View.VISIBLE);
                                        ivPreview.setImageDrawable(cachedAppIcon != null ? cachedAppIcon : activity.getDrawable(R.drawable.ic_widgets));
                                        ViewGroup.LayoutParams pLp = ivPreview.getLayoutParams();
                                        pLp.width = Math.round(62 * density);
                                        pLp.height = Math.round(62 * density);
                                        ivPreview.setLayoutParams(pLp);
                                        ivPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
                                    }
                                }

                                if (flPreviewHost != null) {
                                    int slotTint = isNight ? 0x26FFFFFF : 0x16000000;
                                    flPreviewHost.setBackground(LauncherTheme.makeRoundedRectDrawable(
                                            slotTint, Color.TRANSPARENT, 16f * density, 0));
                                }

                                final Drawable finalDragPreview = (loadedPreviewDrawable != null) ? loadedPreviewDrawable : cachedAppIcon;
                                final int touchSlop = ViewConfiguration.get(activity).getScaledTouchSlop();
                                final float[] downPt = new float[2];
                                final boolean[] dragTriggered = {false};

                                entryView.setOnClickListener(new View.OnClickListener() {
                                    @Override
                                    public void onClick(View v) {
                                        if (dragTriggered[0]) return;
                                        dialog.dismiss();
                                        callback.onPickWidgetTap(wInfo, span[0], span[1]);
                                    }
                                });
                                entryView.setOnLongClickListener(new View.OnLongClickListener() {
                                    @Override
                                    public boolean onLongClick(View v) {
                                        dragTriggered[0] = true;
                                        v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                                        dialog.dismiss();
                                        callback.onPickWidgetDrag(wInfo, span[0], span[1], finalDragPreview, downPt[0], downPt[1]);
                                        return true;
                                    }
                                });
                                entryView.setOnTouchListener(new View.OnTouchListener() {
                                    @Override
                                    public boolean onTouch(View v, MotionEvent ev) {
                                        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                                            downPt[0] = ev.getRawX();
                                            downPt[1] = ev.getRawY();
                                            dragTriggered[0] = false;
                                        } else if (ev.getActionMasked() == MotionEvent.ACTION_MOVE) {
                                            if (Math.hypot(ev.getRawX() - downPt[0], ev.getRawY() - downPt[1]) > touchSlop) {
                                                downPt[0] = ev.getRawX();
                                                downPt[1] = ev.getRawY();
                                            }
                                        }
                                        return false;
                                    }
                                });

                                llWidgetsList.addView(entryView);
                            }
                        }
                    };

                    for (AppWidgetProviderInfo wInfo : widgetList) {
                        if (wInfo.label != null) {
                            searchTags.append(" ").append(wInfo.label.toLowerCase(Locale.getDefault()));
                        }
                    }
                    groupView.setTag(searchTags.toString());

                    boolean shouldExpandInitially = (filterPkg != null && filterPkg.equals(pkg))
                            || (!initialQuery.isEmpty() && searchTags.toString().contains(initialQuery));
                    if (shouldExpandInitially) {
                        ensureWidgetPreviewsPopulated.run();
                        llWidgetsList.setVisibility(View.VISIBLE);
                        ivChevron.setRotation(180f);
                    }

                    headerRow.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            boolean isExpanded = (llWidgetsList.getVisibility() == View.VISIBLE);
                            if (isExpanded) {
                                llWidgetsList.setVisibility(View.GONE);
                                ivChevron.animate().rotation(0f).setDuration(180).start();
                            } else {
                                ensureWidgetPreviewsPopulated.run();
                                llWidgetsList.setVisibility(View.VISIBLE);
                                llWidgetsList.setAlpha(0f);
                                llWidgetsList.animate().alpha(1f).setDuration(180).start();
                                ivChevron.animate().rotation(180f).setDuration(180).start();
                                if (svPicker != null) {
                                    svPicker.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            int bottom = groupView.getBottom();
                                            int visibleBottom = svPicker.getScrollY() + svPicker.getHeight();
                                            if (bottom > visibleBottom) {
                                                int delta = Math.min(groupView.getTop() - svPicker.getScrollY(), bottom - visibleBottom + Math.round(16 * density));
                                                if (delta > 0) svPicker.smoothScrollBy(0, delta);
                                            }
                                        }
                                    });
                                }
                            }
                        }
                    });

                    boolean matchesFilter = initialQuery.isEmpty() || searchTags.toString().contains(initialQuery);
                    groupView.setVisibility(matchesFilter ? View.VISIBLE : View.GONE);
                    llAccordion.addView(groupView);
                    renderedGroups.add(groupView);
                }
            }
        };

        if (profileTabsRow != null) {
            if (!workProviders.isEmpty()) {
                profileTabsRow.setVisibility(View.VISIBLE);
                updateTabStyles.run();
                if (tabPersonal != null) {
                    tabPersonal.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            activeTab[0] = 0;
                            updateTabStyles.run();
                            rebuildList[0].run();
                        }
                    });
                }
                if (tabWork != null) {
                    tabWork.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            activeTab[0] = 1;
                            updateTabStyles.run();
                            rebuildList[0].run();
                        }
                    });
                }
            } else {
                profileTabsRow.setVisibility(View.GONE);
            }
        }

        if (etSearch != null) {
            if (filterPkg != null && !filterPkg.isEmpty()) {
                String lbl = callback.getAppLabel(pm, filterPkg);
                etSearch.setText(lbl);
                etSearch.setSelection(lbl.length());
            }
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    String q = s == null ? "" : s.toString().trim().toLowerCase(Locale.getDefault());
                    for (View g : renderedGroups) {
                        String tag = (String) g.getTag();
                        boolean show = (tag == null || q.isEmpty() || tag.contains(q));
                        g.setVisibility(show ? View.VISIBLE : View.GONE);
                    }
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        rebuildList[0].run();
    }
}
