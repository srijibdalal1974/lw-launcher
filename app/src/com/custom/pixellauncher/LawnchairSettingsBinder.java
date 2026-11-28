package com.custom.pixellauncher;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Set;

/**
 * Cleanly binds all Lawnchair 15 parity controls inside Home Settings to LawnchairPrefsHelper
 * using reusable pill & switch helpers with LW Launcher's Liquid Glass theme.
 */
public final class LawnchairSettingsBinder {

    public interface HostCallbacks {
        void onInfiniteScrollChanged(boolean enabled);
        void onPaginationStyleChanged();
        void onStatusBarChanged();
        void onLabelsOrShadowsChanged();
        void onWidgetsBehaviorChanged();
        void onAtAGlanceOptionsChanged();
        void onDockOptionsChanged();
        void onDrawerOptionsChanged();
        void onFoldersOptionsChanged();
        void onSearchOptionsChanged();
        void onClearHomeRequested();
        List<AppInfo> getAllManageableApps();
        void onHiddenAppsChanged();
    }

    private LawnchairSettingsBinder() {}

    public static void bind(
            final MainActivity activity,
            final AlertDialog dialog,
            final View sheetView,
            final boolean isNight,
            final HostCallbacks cb) {
        if (activity == null || dialog == null || sheetView == null || cb == null) return;

        // 1. Home screen switches
        bindSwitch(sheetView, R.id.sw_lc_infinite_scroll,
                LawnchairPrefsHelper.isInfiniteScrollEnabled(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setInfiniteScrollEnabled(activity, checked);
                        cb.onInfiniteScrollChanged(checked);
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_wallpaper_scroll,
                LawnchairPrefsHelper.isWallpaperScrollEnabled(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setWallpaperScrollEnabled(activity, checked);
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_dot_pagination,
                LawnchairPrefsHelper.isDotPaginationEnabled(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setDotPaginationEnabled(activity, checked);
                        cb.onPaginationStyleChanged();
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_show_status_bar,
                LawnchairPrefsHelper.isShowStatusBar(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setShowStatusBar(activity, checked);
                        cb.onStatusBarChanged();
                    }
                });

        View rowSbTheme = sheetView.findViewById(R.id.row_lc_status_bar_theme);
        final TextView tvSbThemeVal = sheetView.findViewById(R.id.tv_lc_status_bar_theme_val);
        if (tvSbThemeVal != null) {
            tvSbThemeVal.setText(LawnchairPrefsHelper.getStatusBarThemeLabel(LawnchairPrefsHelper.getStatusBarTheme(activity)));
        }
        if (rowSbTheme != null) {
            rowSbTheme.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int next = (LawnchairPrefsHelper.getStatusBarTheme(activity) + 1) % 3;
                    LawnchairPrefsHelper.setStatusBarTheme(activity, next);
                    if (tvSbThemeVal != null) tvSbThemeVal.setText(LawnchairPrefsHelper.getStatusBarThemeLabel(next));
                    cb.onStatusBarChanged();
                }
            });
        }

        // Label scale pills (85%, 100%, 115%)
        bindIntOrFloatPillGroup(
                new TextView[]{
                        sheetView.findViewById(R.id.btn_lc_label_85),
                        sheetView.findViewById(R.id.btn_lc_label_100),
                        sheetView.findViewById(R.id.btn_lc_label_115)
                },
                new int[]{85, 100, 115},
                Math.round(LawnchairPrefsHelper.getLabelScale(activity) * 100f),
                isNight,
                new IntConsumer() {
                    @Override
                    public void onSelected(int value) {
                        LawnchairPrefsHelper.setLabelScale(activity, value / 100f);
                        cb.onLabelsOrShadowsChanged();
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_two_line_labels,
                LawnchairPrefsHelper.isTwoLineLabelsEnabled(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setTwoLineLabelsEnabled(activity, checked);
                        cb.onLabelsOrShadowsChanged();
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_icon_shadow,
                LawnchairPrefsHelper.isIconShadowEnabled(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setIconShadowEnabled(activity, checked);
                        cb.onLabelsOrShadowsChanged();
                    }
                });

        // 2. Widgets & At a Glance
        bindSwitch(sheetView, R.id.sw_lc_widget_rounded,
                LawnchairPrefsHelper.isWidgetRoundedCorners(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setWidgetRoundedCorners(activity, checked);
                        cb.onWidgetsBehaviorChanged();
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_widget_overlap,
                LawnchairPrefsHelper.isWidgetOverlapAllowed(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setWidgetOverlapAllowed(activity, checked);
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_widget_unconstrained,
                LawnchairPrefsHelper.isWidgetSizeUnconstrained(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setWidgetSizeUnconstrained(activity, checked);
                        cb.onWidgetsBehaviorChanged();
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_glance_weather,
                LawnchairPrefsHelper.isGlanceWeatherEnabled(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setGlanceWeatherEnabled(activity, checked);
                        cb.onAtAGlanceOptionsChanged();
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_glance_battery,
                LawnchairPrefsHelper.isGlanceBatteryEnabled(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setGlanceBatteryEnabled(activity, checked);
                        cb.onAtAGlanceOptionsChanged();
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_glance_now_playing,
                LawnchairPrefsHelper.isGlanceNowPlayingEnabled(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setGlanceNowPlayingEnabled(activity, checked);
                        cb.onAtAGlanceOptionsChanged();
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_glance_time,
                LawnchairPrefsHelper.isGlanceShowTime(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setGlanceShowTime(activity, checked);
                        cb.onAtAGlanceOptionsChanged();
                    }
                });

        // 3. Dock
        bindSwitch(sheetView, R.id.sw_lc_show_dock,
                LawnchairPrefsHelper.isShowDock(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setShowDock(activity, checked);
                        cb.onDockOptionsChanged();
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_dock_background,
                LawnchairPrefsHelper.isDockBackgroundEnabled(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setDockBackgroundEnabled(activity, checked);
                        cb.onDockOptionsChanged();
                    }
                });

        bindIntOrFloatPillGroup(
                new TextView[]{
                        sheetView.findViewById(R.id.btn_lc_dock_4),
                        sheetView.findViewById(R.id.btn_lc_dock_5)
                },
                new int[]{4, 5},
                LawnchairPrefsHelper.getDockIconCount(activity),
                isNight,
                new IntConsumer() {
                    @Override
                    public void onSelected(int value) {
                        LawnchairPrefsHelper.setDockIconCount(activity, value);
                        cb.onDockOptionsChanged();
                    }
                });

        // 4. App Drawer & Search
        bindIntOrFloatPillGroup(
                new TextView[]{
                        sheetView.findViewById(R.id.btn_lc_drawer_col_3),
                        sheetView.findViewById(R.id.btn_lc_drawer_col_4),
                        sheetView.findViewById(R.id.btn_lc_drawer_col_5)
                },
                new int[]{3, 4, 5},
                LawnchairPrefsHelper.getDrawerColumns(activity),
                isNight,
                new IntConsumer() {
                    @Override
                    public void onSelected(int value) {
                        LawnchairPrefsHelper.setDrawerColumns(activity, value);
                        cb.onDrawerOptionsChanged();
                    }
                });

        bindIntOrFloatPillGroup(
                new TextView[]{
                        sheetView.findViewById(R.id.btn_lc_drawer_alpha_60),
                        sheetView.findViewById(R.id.btn_lc_drawer_alpha_80),
                        sheetView.findViewById(R.id.btn_lc_drawer_alpha_100)
                },
                new int[]{60, 80, 100},
                LawnchairPrefsHelper.getDrawerOpacityPct(activity),
                isNight,
                new IntConsumer() {
                    @Override
                    public void onSelected(int value) {
                        LawnchairPrefsHelper.setDrawerOpacityPct(activity, value);
                        cb.onDrawerOptionsChanged();
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_drawer_remember,
                LawnchairPrefsHelper.isDrawerRememberPosition(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setDrawerRememberPosition(activity, checked);
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_drawer_suggestions,
                LawnchairPrefsHelper.isDrawerShowSuggestions(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setDrawerShowSuggestions(activity, checked);
                        cb.onDrawerOptionsChanged();
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_drawer_scrollbar,
                LawnchairPrefsHelper.isDrawerShowScrollbar(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setDrawerShowScrollbar(activity, checked);
                        cb.onDrawerOptionsChanged();
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_search_web_suggest,
                LawnchairPrefsHelper.isSearchWebSuggestionsEnabled(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setSearchWebSuggestionsEnabled(activity, checked);
                    }
                });

        bindTogglePill(sheetView.findViewById(R.id.btn_lc_toggle_gemini),
                LawnchairPrefsHelper.isSearchShowGemini(activity), isNight,
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setSearchShowGemini(activity, checked);
                        cb.onSearchOptionsChanged();
                    }
                });
        bindTogglePill(sheetView.findViewById(R.id.btn_lc_toggle_voice),
                LawnchairPrefsHelper.isSearchShowVoice(activity), isNight,
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setSearchShowVoice(activity, checked);
                        cb.onSearchOptionsChanged();
                    }
                });
        bindTogglePill(sheetView.findViewById(R.id.btn_lc_toggle_lens),
                LawnchairPrefsHelper.isSearchShowLens(activity), isNight,
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setSearchShowLens(activity, checked);
                        cb.onSearchOptionsChanged();
                    }
                });

        // Hidden Apps Manager Row
        View rowHiddenApps = sheetView.findViewById(R.id.row_lc_hidden_apps);
        final TextView tvHiddenCount = sheetView.findViewById(R.id.tv_lc_hidden_apps_count);
        updateHiddenCountLabel(activity, tvHiddenCount);
        if (rowHiddenApps != null) {
            rowHiddenApps.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showHiddenAppsDialog(activity, cb, tvHiddenCount);
                }
            });
        }

        // 5. Folders
        bindIntOrFloatPillGroup(
                new TextView[]{
                        sheetView.findViewById(R.id.btn_lc_folder_prev_2x2),
                        sheetView.findViewById(R.id.btn_lc_folder_prev_3x3)
                },
                new int[]{2, 3},
                LawnchairPrefsHelper.getFolderPreviewGrid(activity),
                isNight,
                new IntConsumer() {
                    @Override
                    public void onSelected(int value) {
                        LawnchairPrefsHelper.setFolderPreviewGrid(activity, value);
                        cb.onFoldersOptionsChanged();
                    }
                });

        bindIntOrFloatPillGroup(
                new TextView[]{
                        sheetView.findViewById(R.id.btn_lc_folder_cols_3),
                        sheetView.findViewById(R.id.btn_lc_folder_cols_4)
                },
                new int[]{3, 4},
                LawnchairPrefsHelper.getFolderOpenCols(activity),
                isNight,
                new IntConsumer() {
                    @Override
                    public void onSelected(int value) {
                        LawnchairPrefsHelper.setFolderOpenCols(activity, value);
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_folder_auto_name,
                LawnchairPrefsHelper.isFolderAutoNameEnabled(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setFolderAutoNameEnabled(activity, checked);
                    }
                });

        bindSwitch(sheetView, R.id.sw_lc_folder_labels,
                LawnchairPrefsHelper.isFolderShowLabels(activity),
                new SwitchConsumer() {
                    @Override
                    public void onChanged(boolean checked) {
                        LawnchairPrefsHelper.setFolderShowLabels(activity, checked);
                    }
                });

        // 6. Home button gesture & Maintenance
        View rowHomeBtn = sheetView.findViewById(R.id.row_lc_home_button);
        final TextView tvHomeBtnVal = sheetView.findViewById(R.id.tv_lc_home_btn_val);
        if (tvHomeBtnVal != null) {
            tvHomeBtnVal.setText(LawnchairPrefsHelper.getHomeButtonActionLabel(LawnchairPrefsHelper.getHomeButtonAction(activity)));
        }
        if (rowHomeBtn != null) {
            rowHomeBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int next = (LawnchairPrefsHelper.getHomeButtonAction(activity) + 1) % 3;
                    LawnchairPrefsHelper.setHomeButtonAction(activity, next);
                    if (tvHomeBtnVal != null) tvHomeBtnVal.setText(LawnchairPrefsHelper.getHomeButtonActionLabel(next));
                }
            });
        }

        TextView btnRestart = sheetView.findViewById(R.id.btn_lc_restart_launcher);
        if (btnRestart != null) {
            btnRestart.setBackgroundResource(R.drawable.pill_active_bg);
            btnRestart.setTextColor(Color.WHITE);
            btnRestart.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    Toast.makeText(activity, "Restarting LW Launcher…", Toast.LENGTH_SHORT).show();
                    LawnchairPrefsHelper.restartLauncher(activity);
                }
            });
        }

        TextView btnAppInfo = sheetView.findViewById(R.id.btn_lc_app_info);
        if (btnAppInfo != null) {
            btnAppInfo.setBackgroundResource(R.drawable.pill_inactive_bg);
            btnAppInfo.setTextColor(LauncherTheme.textPrimary(isNight));
            btnAppInfo.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                        intent.setData(Uri.parse("package:" + activity.getPackageName()));
                        activity.startActivity(intent);
                    } catch (Throwable ignored) {}
                }
            });
        }

        TextView btnClearHome = sheetView.findViewById(R.id.btn_lc_clear_home);
        if (btnClearHome != null) {
            btnClearHome.setBackgroundResource(R.drawable.pill_inactive_bg);
            btnClearHome.setTextColor(0xFFFF6B6B);
            btnClearHome.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                            .setTitle("Clear Home screen?")
                            .setMessage("Remove all placed app shortcuts, folders, and widgets from your Home pages? Apps stay installed in App Drawer.")
                            .setPositiveButton("Clear", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d, int w) {
                                    dialog.dismiss();
                                    cb.onClearHomeRequested();
                                }
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                }
            });
        }
    }

    private static void updateHiddenCountLabel(MainActivity activity, TextView tv) {
        if (tv == null) return;
        int count = ProfileHelper.getVaultHiddenPackages(activity).size();
        tv.setText(count == 1 ? "1 app hidden" : (count + " apps hidden"));
    }

    private static void showHiddenAppsDialog(final MainActivity activity, final HostCallbacks cb, final TextView tvCounter) {
        final List<AppInfo> apps = cb.getAllManageableApps();
        if (apps == null || apps.isEmpty()) {
            Toast.makeText(activity, "No apps loaded yet", Toast.LENGTH_SHORT).show();
            return;
        }
        final Set<String> hidden = ProfileHelper.getVaultHiddenPackages(activity);
        final String[] names = new String[apps.size()];
        final boolean[] checked = new boolean[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            names[i] = apps.get(i).label;
            checked[i] = hidden.contains(apps.get(i).packageName);
        }
        new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Hidden / Private Vault Apps")
                .setMultiChoiceItems(names, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        checked[which] = isChecked;
                    }
                })
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        for (int i = 0; i < apps.size(); i++) {
                            ProfileHelper.setPackageHiddenInVault(activity, apps.get(i).packageName, checked[i]);
                        }
                        updateHiddenCountLabel(activity, tvCounter);
                        cb.onHiddenAppsChanged();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private interface SwitchConsumer {
        void onChanged(boolean checked);
    }

    private interface IntConsumer {
        void onSelected(int value);
    }

    private static void bindSwitch(View root, int id, boolean initial, final SwitchConsumer consumer) {
        Switch sw = root.findViewById(id);
        if (sw == null) return;
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                consumer.onChanged(isChecked);
            }
        });
    }

    private static void bindTogglePill(final TextView btn, final boolean initialState, final boolean isNight, final SwitchConsumer consumer) {
        if (btn == null) return;
        final boolean[] state = {initialState};
        final Runnable refresh = new Runnable() {
            @Override
            public void run() {
                btn.setBackgroundResource(state[0] ? R.drawable.pill_active_bg : R.drawable.pill_inactive_bg);
                btn.setTextColor(state[0] ? Color.WHITE : LauncherTheme.textPrimary(isNight));
            }
        };
        refresh.run();
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                state[0] = !state[0];
                refresh.run();
                consumer.onChanged(state[0]);
            }
        });
    }

    private static void bindIntOrFloatPillGroup(
            final TextView[] views,
            final int[] values,
            final int initialVal,
            final boolean isNight,
            final IntConsumer consumer) {
        final int[] current = {initialVal};
        final Runnable refresh = new Runnable() {
            @Override
            public void run() {
                int inactText = LauncherTheme.textPrimary(isNight);
                for (int i = 0; i < views.length; i++) {
                    if (views[i] == null) continue;
                    boolean active = (current[0] == values[i]);
                    views[i].setBackgroundResource(active ? R.drawable.pill_active_bg : R.drawable.pill_inactive_bg);
                    views[i].setTextColor(active ? Color.WHITE : inactText);
                }
            }
        };
        refresh.run();
        for (int i = 0; i < views.length; i++) {
            final int val = values[i];
            if (views[i] != null) {
                views[i].setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        current[0] = val;
                        refresh.run();
                        consumer.onSelected(val);
                    }
                });
            }
        }
    }
}
