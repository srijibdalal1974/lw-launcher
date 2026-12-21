package com.custom.pixellauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.UserHandle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Full-screen Material 3 Home Settings Activity providing complete feature parity with
 * stock Pixel Launcher settings and Lawnchair menus, plus LW Launcher extras under "Other".
 */
public class HomeSettingsActivity extends Activity {

    public static final String EXTRA_INITIAL_SCREEN = "extra_initial_screen";
    public static final String EXTRA_PRIVATE_VERIFIED = "extra_private_verified";
    public static final String RESULT_RELOAD_GRID = "result_reload_grid";
    public static final String RESULT_SWITCH_FOCUS_MODE = "result_switch_focus_mode";
    public static final String RESULT_CLEAR_HOME = "result_clear_home";
    public static final String RESULT_BACKUP_RESTORED = "result_backup_restored";

    public static final String SCREEN_ROOT = "root";
    public static final String SCREEN_AT_A_GLANCE = "at_a_glance";
    public static final String SCREEN_SUGGESTIONS = "suggestions";
    public static final String SCREEN_SEARCH = "search";
    public static final String SCREEN_APPS_LIST = "apps_list";
    public static final String SCREEN_PRIVATE_SPACE = "private_space";
    public static final String SCREEN_GENERAL = "general";
    public static final String SCREEN_HOME_SCREEN = "home_screen";
    public static final String SCREEN_DOCK = "dock";
    public static final String SCREEN_APP_DRAWER = "app_drawer";
    public static final String SCREEN_FOLDERS = "folders";
    public static final String SCREEN_GESTURES = "gestures";
    public static final String SCREEN_ABOUT = "about";
    public static final String SCREEN_OTHER = "other";

    private static final int REQUEST_BACKUP_EXPORT = 4101;
    private static final int REQUEST_BACKUP_IMPORT = 4102;
    private static final int REQUEST_DEFAULT_HOME = 4103;
    private static final int REQUEST_PRIVATE_AUTH = 4104;
    private static final int REQUEST_SECURITY_ACTION = 4105;

    private boolean privateSpaceSessionVerified = false;
    private Runnable pendingSecurityCallback = null;
    private String pendingNavigateScreen = null;

    private static final String PREFS_NAME = "PixelLauncherPrefs";
    private static final String PREF_KEY_GRID_MODE = "pref_grid_mode";
    private static final String PREF_KEY_NOTIF_DOTS = "pref_notif_dots_enabled";
    private static final String PREF_KEY_THEMED_ICONS = "pref_themed_icons_enabled";
    private static final String PREF_KEY_ICON_SHAPE = "pref_icon_shape";
    private static final String PREF_KEY_DOCK_SUGGESTIONS = "pref_dock_suggestions";
    private static final String PREF_KEY_AUTO_ADD_APPS = "pref_auto_add_new_apps";
    private static final String PREF_KEY_SWIPE_SEARCH = "pref_swipe_up_start_search";
    private static final String PREF_KEY_DISCOVER_FEED = "pref_discover_feed_enabled";
    private static final String PREF_KEY_GESTURE_SWIPE_DOWN = "pref_gesture_swipe_down";
    private static final String PREF_KEY_GESTURE_DOUBLE_TAP = "pref_gesture_double_tap";
    private static final String PREF_KEY_GLANCE_CALENDAR = "pref_glance_calendar_events";
    private static final String PREF_KEY_SEARCH_CONTACTS = "pref_search_contacts";
    private static final String PREF_KEY_HOME_ROTATION = "pref_home_rotation";
    private static final String PREF_KEY_LOCK_LAYOUT = "pref_lock_home_layout";
    private static final String PREF_KEY_ICON_SCALE = "pref_icon_scale";
    private static final String PREF_KEY_HIDE_HOME_LABELS = "pref_hide_home_labels";
    private static final String PREF_KEY_PAGE_TRANSITION = "pref_page_transition";
    private static final String PREF_KEY_DRAWER_CATEGORIES = "pref_drawer_categories";
    private static final String PREF_KEY_DRAWER_BOTTOM_SEARCH = "pref_drawer_bottom_search";
    private static final String PREF_KEY_PINCH_CUSTOMIZE = "pref_pinch_customize";
    private static final String PREF_KEY_SHOW_SEARCH_BAR = "pref_show_search_bar";
    private static final String PREF_KEY_SHOW_AT_A_GLANCE = "pref_show_at_a_glance";
    private static final String PREF_KEY_SEARCH_POS_TOP = "pref_search_bar_pos_top";
    private static final String PREF_KEY_DRAWER_USE_GOOGLE_WIDGET = "pref_drawer_use_google_widget";

    private static final class SimpleAppEntry {
        final String label;
        final String packageName;
        SimpleAppEntry(String label, String packageName) {
            this.label = label;
            this.packageName = packageName;
        }
    }

    private final Deque<String> backStack = new ArrayDeque<>();
    private final Intent resultData = new Intent();

    private LinearLayout rootContainer;
    private LinearLayout topBar;
    private ImageView btnBack;
    private TextView tvToolbarTitle;
    private ScrollView scrollView;
    private LinearLayout scrollContent;
    private TextView tvLargeHeader;
    private LinearLayout itemsHost;

    private float density;
    private boolean isNight;
    private int bgPage;
    private int bgCard;
    private int strokeCard;
    private int textPrimary;
    private int textSecondary;
    private int accentColor;
    private int accentContainer;
    private int onAccentContainer;

    private int topInsetPx = 0;
    private int bottomInsetPx = 0;

    private final List<View> groupBuffer = new ArrayList<>();
    private UiMotion.ScrollCondenseController topBarCondense;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        density = getResources().getDisplayMetrics().density;
        LiquidGlassEngine.ensureWallpaperLoadedAsync(this);
        DisplayRefreshHelper.applyWindowRefreshPreference(this, false);
        configureSystemBars();
        buildRootUi();
        setContentView(rootContainer);

        String initialScreen = getIntent() != null ? getIntent().getStringExtra(EXTRA_INITIAL_SCREEN) : null;
        if (TextUtils.isEmpty(initialScreen)) {
            initialScreen = SCREEN_ROOT;
        }
        privateSpaceSessionVerified = getIntent() != null
                && getIntent().getBooleanExtra(EXTRA_PRIVATE_VERIFIED, false);
        backStack.clear();
        if (SCREEN_PRIVATE_SPACE.equals(initialScreen)
                && !privateSpaceSessionVerified
                && ProfileHelper.hasAnySecurityConfigured(this)) {
            backStack.push(SCREEN_ROOT);
            renderCurrentScreen(false);
            openPrivateSpaceSettingsGuarded();
        } else {
            backStack.push(initialScreen);
            renderCurrentScreen(false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppUpdater.setForegroundActivity(this);
        AppUpdater.maybeResumePendingInstall(this);
        LauncherTheme.invalidateSystemFontCache();
        refreshPalette();
        applyRootColors();
        renderCurrentScreen(false);
        LiquidGlassEngine.startGyroscopeListening(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        AppUpdater.clearForegroundActivity(this);
        LiquidGlassEngine.stopGyroscopeListening(this);
    }

    @Override
    protected void onDestroy() {
        AppUpdater.dismissIfOwnedBy(this);
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        LauncherTheme.invalidateSystemFontCache();
        configureSystemBars();
        renderCurrentScreen(false);
    }

    private int pendingNavDirection = 0;

    @Override
    public void onBackPressed() {
        if (backStack.size() > 1) {
            backStack.pop();
            pendingNavDirection = -1;
            renderCurrentScreen(true);
            return;
        }
        setResult(RESULT_OK, resultData);
        super.onBackPressed();
        overridePendingTransition(0, android.R.anim.fade_out);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_PRIVATE_AUTH) {
            String target = pendingNavigateScreen;
            pendingNavigateScreen = null;
            if (resultCode == RESULT_OK) {
                privateSpaceSessionVerified = true;
                if (target != null && !target.equals(backStack.peek())) {
                    navigateTo(target);
                } else {
                    renderCurrentScreen(false);
                }
            } else {
                Toast.makeText(this, "Authentication canceled", Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQUEST_SECURITY_ACTION) {
            Runnable cb = pendingSecurityCallback;
            pendingSecurityCallback = null;
            if (resultCode == RESULT_OK && cb != null) {
                cb.run();
            } else if (cb != null) {
                Toast.makeText(this, "Authentication canceled", Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQUEST_BACKUP_EXPORT) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                boolean ok = BackupRestoreHelper.exportBackupToUri(this, data.getData());
                Toast.makeText(this, ok ? "Backup exported successfully" : "Export failed", Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQUEST_BACKUP_IMPORT) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                boolean ok = BackupRestoreHelper.importBackupFromUri(this, data.getData());
                if (ok) {
                    resultData.putExtra(RESULT_BACKUP_RESTORED, true);
                    setResult(RESULT_OK, resultData);
                    Toast.makeText(this, "Layout & settings restored!", Toast.LENGTH_SHORT).show();
                    renderCurrentScreen(false);
                } else {
                    Toast.makeText(this, "Invalid backup file", Toast.LENGTH_SHORT).show();
                }
            }
        } else if (requestCode == REQUEST_DEFAULT_HOME) {
            renderCurrentScreen(false);
        }
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
    }

    private void refreshPalette() {
        isNight = LauncherTheme.isNightMode(this);
        int style = LauncherTheme.getActiveSurfaceStyle(this);
        if (style == LauncherTheme.SURFACE_AMOLED_MINIMAL && isNight) {
            bgPage = 0xFF000000;
            bgCard = 0xFF101013;
            strokeCard = 0x22FFFFFF;
        } else if (style == LauncherTheme.SURFACE_LIQUID_GLASS_IOS) {
            int wallDark = LauncherTheme.resolveSystemColor(this, "system_accent1_900", 0xFF0A1424);
            int wallLight = LauncherTheme.resolveSystemColor(this, "system_accent1_50", 0xFFEAF4FF);
            bgPage = isNight ? LauncherTheme.withAlpha(wallDark, 0x38) : LauncherTheme.withAlpha(wallLight, 0x46);
            bgCard = isNight ? 0x260E1828 : 0x34F4FAFF;
            strokeCard = Color.TRANSPARENT;
        } else if (style == LauncherTheme.SURFACE_LIQUID_GLASS) {
            int sheetTone = LauncherTheme.resolvePixelBlurBaseTone(this, isNight, false);
            bgPage = LauncherTheme.withAlpha(sheetTone, isNight ? 0x72 : 0x8C);
            bgCard = LauncherTheme.cardSurfaceColor(this, isNight);
            strokeCard = LauncherTheme.cardStrokeColor(this, isNight);
        } else if (isNight) {
            bgPage = LauncherTheme.resolveSystemColor(this, "system_neutral1_900", 0xFF121316);
            bgCard = LauncherTheme.resolveSystemColor(this, "system_neutral2_800", 0xFF1E2025);
            strokeCard = 0x16FFFFFF;
        } else {
            bgPage = LauncherTheme.resolveSystemColor(this, "system_neutral1_50", 0xFFF3F5FA);
            bgCard = 0xFFFFFFFF;
            strokeCard = 0x0E000000;
        }
        textPrimary = isNight ? 0xFFF3F6FB : 0xFF1B1C1F;
        textSecondary = isNight
                ? (LauncherTheme.isLiquidGlass(style) ? 0xFFC8D2E0 : 0xFFAAB0BC)
                : (LauncherTheme.isLiquidGlass(style) ? 0xFF3E4652 : 0xFF5E636B);
        accentColor = LauncherTheme.accentPrimary(this, isNight);
        accentContainer = LauncherTheme.accentContainer(this, isNight);
        onAccentContainer = LauncherTheme.onAccentContainer(this, isNight);
    }

    private void configureSystemBars() {
        refreshPalette();
        Window w = getWindow();
        if (w == null) return;
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        View decor = w.getDecorView();
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (Build.VERSION.SDK_INT >= 26 && !isNight) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    private void buildRootUi() {
        refreshPalette();
        rootContainer = new LinearLayout(this);
        rootContainer.setOrientation(LinearLayout.VERTICAL);
        rootContainer.setFitsSystemWindows(false);

        rootContainer.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                topInsetPx = insets.getSystemWindowInsetTop();
                bottomInsetPx = insets.getSystemWindowInsetBottom();
                applyInsetsPadding();
                return insets;
            }
        });

        // Top App Bar
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(12), dp(8), dp(16), dp(4));

        btnBack = new ImageView(this);
        int backSize = dp(44);
        btnBack.setLayoutParams(new LinearLayout.LayoutParams(backSize, backSize));
        int backPad = dp(10);
        btnBack.setPadding(backPad, backPad, backPad, backPad);
        btnBack.setImageResource(R.drawable.ic_back);
        btnBack.setBackgroundResource(R.drawable.popup_item_bg);
        btnBack.setContentDescription("Back");
        btnBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onBackPressed();
            }
        });
        topBar.addView(btnBack);

        tvToolbarTitle = new TextView(this);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(dp(8));
        tvToolbarTitle.setLayoutParams(tLp);
        tvToolbarTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        tvToolbarTitle.setTypeface(LauncherTheme.resolveSystemTypeface(this, true, false, false));
        tvToolbarTitle.setAlpha(0f);
        topBar.addView(tvToolbarTitle);
        rootContainer.addView(topBar);

        // Scrollable Settings Body
        scrollView = new ScrollView(this);
        scrollView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scrollView.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        scrollView.setVerticalScrollBarEnabled(false);

        scrollContent = new LinearLayout(this);
        scrollContent.setOrientation(LinearLayout.VERTICAL);
        scrollContent.setPadding(dp(16), dp(4), dp(16), dp(36));

        tvLargeHeader = new TextView(this);
        tvLargeHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f);
        tvLargeHeader.setTypeface(LauncherTheme.resolveSystemTypeface(this, true, false, false));
        LinearLayout.LayoutParams lhLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lhLp.setMargins(dp(8), dp(6), dp(8), dp(18));
        tvLargeHeader.setLayoutParams(lhLp);
        scrollContent.addView(tvLargeHeader);

        itemsHost = new LinearLayout(this);
        itemsHost.setOrientation(LinearLayout.VERTICAL);
        scrollContent.addView(itemsHost);

        scrollView.addView(scrollContent);
        rootContainer.addView(scrollView);
        topBarCondense = new UiMotion.ScrollCondenseController(topBar, 0.96f, 0.90f, -2f);
        scrollView.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            private int accumDy = 0;

            @Override
            public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                float threshold = dp(42);
                float alpha = Math.max(0f, Math.min(1f, (scrollY - dp(12)) / Math.max(1f, threshold)));
                tvToolbarTitle.setAlpha(alpha);
                tvLargeHeader.setAlpha(1f - Math.min(0.85f, alpha));
                if (LauncherTheme.isLiquidGlassIos(HomeSettingsActivity.this) && topBarCondense != null) {
                    int dy = scrollY - oldScrollY;
                    if (scrollY <= dp(18)) {
                        accumDy = 0;
                        topBarCondense.setCondensed(false);
                    } else {
                        accumDy = Math.max(-36, Math.min(36, accumDy + dy));
                        if (dy > 5 || accumDy > 16) {
                            topBarCondense.setCondensed(true);
                        } else if (dy < -8 || accumDy < -16) {
                            topBarCondense.setCondensed(false);
                        }
                    }
                }
            }
        });
        applyRootColors();
        applyInsetsPadding();
    }

    private void applyInsetsPadding() {
        if (rootContainer == null) return;
        int fallbackTop = topInsetPx > 0 ? topInsetPx : getStatusBarFallbackPx();
        rootContainer.setPadding(0, fallbackTop, 0, 0);
        if (scrollContent != null) {
            scrollContent.setPadding(dp(16), dp(4), dp(16), Math.max(dp(36), bottomInsetPx + dp(24)));
        }
    }

    private int getStatusBarFallbackPx() {
        try {
            int resId = getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (resId > 0) return getResources().getDimensionPixelSize(resId);
        } catch (Throwable ignored) {}
        return dp(28);
    }

    private void applyRootColors() {
        if (rootContainer == null) return;
        rootContainer.setBackgroundColor(bgPage);
        btnBack.setColorFilter(textPrimary);
        tvToolbarTitle.setTextColor(textPrimary);
        tvLargeHeader.setTextColor(textPrimary);
        int style = LauncherTheme.getActiveSurfaceStyle(this);
        int blurPx = LauncherTheme.isLiquidGlass(style)
                ? Math.round(LauncherTheme.getDrawerBlurRadiusDp(this) * density)
                : 0;
        UiMotion.setWindowBackgroundBlurRadius(getWindow(), blurPx);
    }

    private void navigateTo(String screenId) {
        if (screenId == null || screenId.equals(backStack.peek())) return;
        backStack.push(screenId);
        pendingNavDirection = 1;
        renderCurrentScreen(true);
    }

    private void renderCurrentScreen(boolean animate) {
        refreshPalette();
        applyRootColors();
        String screen = backStack.isEmpty() ? SCREEN_ROOT : backStack.peek();
        String title = getScreenTitle(screen);
        if (topBarCondense != null) {
            topBarCondense.resetImmediate();
        }
        LiquidGlassEngine.ensureWallpaperLoadedAsync(this);
        tvToolbarTitle.setTypeface(LauncherTheme.resolveSystemTypeface(this, true, false, false));
        tvLargeHeader.setTypeface(LauncherTheme.resolveSystemTypeface(this, true, false, false));
        tvToolbarTitle.setText(title);
        tvLargeHeader.setText(title);
        tvToolbarTitle.setAlpha(0f);
        tvLargeHeader.setAlpha(1f);

        itemsHost.removeAllViews();
        groupBuffer.clear();

        if (SCREEN_ROOT.equals(screen)) {
            buildRootScreen();
        } else if (SCREEN_AT_A_GLANCE.equals(screen)) {
            buildAtAGlanceScreen();
        } else if (SCREEN_SUGGESTIONS.equals(screen)) {
            buildSuggestionsScreen();
        } else if (SCREEN_SEARCH.equals(screen)) {
            buildSearchSettingsScreen();
        } else if (SCREEN_APPS_LIST.equals(screen)) {
            buildAppsListSettingsScreen();
        } else if (SCREEN_PRIVATE_SPACE.equals(screen)) {
            buildPrivateSpaceScreen();
        } else if (SCREEN_GENERAL.equals(screen)) {
            buildGeneralScreen();
        } else if (SCREEN_HOME_SCREEN.equals(screen)) {
            buildHomeScreenSettings();
        } else if (SCREEN_DOCK.equals(screen)) {
            buildDockScreen();
        } else if (SCREEN_APP_DRAWER.equals(screen)) {
            buildAppDrawerScreen();
        } else if (SCREEN_FOLDERS.equals(screen)) {
            buildFoldersScreen();
        } else if (SCREEN_GESTURES.equals(screen)) {
            buildGesturesScreen();
        } else if (SCREEN_ABOUT.equals(screen)) {
            buildAboutScreen();
        } else if (SCREEN_OTHER.equals(screen)) {
            buildOtherScreen();
        }
        flushGroup();
        LauncherTheme.applySystemFontToViewTree(this, rootContainer);

        int dir = pendingNavDirection;
        pendingNavDirection = 0;
        scrollView.scrollTo(0, 0);
        if (animate) {
            scrollContent.animate().cancel();
            scrollContent.setAlpha(0f);
            float startTx = dir != 0 ? (dir * dp(28)) : 0f;
            float startTy = dir == 0 ? dp(10) : 0f;
            scrollContent.setTranslationX(startTx);
            scrollContent.setTranslationY(startTy);
            scrollContent.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .translationY(0f)
                    .setDuration(DisplayRefreshHelper.scaleDurationMs(dir != 0 ? 220 : 170))
                    .setInterpolator(UiMotion.EMPHASIZED_DECEL)
                    .start();
        } else {
            scrollContent.setAlpha(1f);
            scrollContent.setTranslationX(0f);
            scrollContent.setTranslationY(0f);
        }
        setResult(RESULT_OK, resultData);
    }

    private String getScreenTitle(String screen) {
        if (SCREEN_AT_A_GLANCE.equals(screen)) return "At a Glance";
        if (SCREEN_SUGGESTIONS.equals(screen)) return "Suggestions";
        if (SCREEN_SEARCH.equals(screen)) return "Search settings";
        if (SCREEN_APPS_LIST.equals(screen)) return "Apps list settings";
        if (SCREEN_PRIVATE_SPACE.equals(screen)) return "Private space";
        if (SCREEN_GENERAL.equals(screen)) return "General";
        if (SCREEN_HOME_SCREEN.equals(screen)) return "Home screen";
        if (SCREEN_DOCK.equals(screen)) return "Dock";
        if (SCREEN_APP_DRAWER.equals(screen)) return "App drawer";
        if (SCREEN_FOLDERS.equals(screen)) return "Folders";
        if (SCREEN_GESTURES.equals(screen)) return "Gestures";
        if (SCREEN_ABOUT.equals(screen)) return "About";
        if (SCREEN_OTHER.equals(screen)) return "Other";
        return "Home settings";
    }

    // -------------------------------------------------------------------------
    // 1. ROOT SCREEN (Exact Pixel Launcher Settings + Lawnchair + Other)
    // -------------------------------------------------------------------------

    private void buildRootScreen() {
        // Subtle default-launcher prompt pill if not default yet
        if (!isDefaultHome()) {
            addNavRow(R.drawable.ic_settings, "Set LW Launcher as Default Home",
                    "Tap to switch system Home app", new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            requestDefaultHomeRole();
                        }
                    });
            flushGroup();
        }

        // Exact Pixel Launcher Home Settings
        addSwitchRow("Notification dots",
                PixelNotificationListener.isAccessGranted(this)
                        ? (prefs().getBoolean(PREF_KEY_NOTIF_DOTS, true) ? "On" : "Off")
                        : "Tap to grant Notification Access",
                PixelNotificationListener.isAccessGranted(this) && prefs().getBoolean(PREF_KEY_NOTIF_DOTS, true),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        if (isChecked && !PixelNotificationListener.isAccessGranted(HomeSettingsActivity.this)) {
                            buttonView.setChecked(false);
                            PixelNotificationListener.openNotificationAccessSettings(HomeSettingsActivity.this);
                            return;
                        }
                        prefs().edit().putBoolean(PREF_KEY_NOTIF_DOTS, isChecked).apply();
                    }
                });

        addSplitSwitchSubpageRow("At a Glance",
                "Shows relevant info on your Home screen",
                prefs().getBoolean(PREF_KEY_SHOW_AT_A_GLANCE, true),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        prefs().edit().putBoolean(PREF_KEY_SHOW_AT_A_GLANCE, isChecked).apply();
                    }
                },
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        navigateTo(SCREEN_AT_A_GLANCE);
                    }
                });

        addPrefSwitchRow(PREF_KEY_AUTO_ADD_APPS, true,
                "Add app icons to home screen", "For new apps");

        addPrefSwitchRow(PREF_KEY_DISCOVER_FEED, true,
                "Swipe to access Google app", "From home screen, swipe right to open Google app");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_OVERVIEW_SUGGESTIONS, true,
                "Overview suggestions", null);

        addNavRow(0, "Suggestions", null, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                navigateTo(SCREEN_SUGGESTIONS);
            }
        });

        addNavRow(0, "Search settings", null, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                navigateTo(SCREEN_SEARCH);
            }
        });

        addNavRow(0, "Apps list settings", null, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                navigateTo(SCREEN_APPS_LIST);
            }
        });

        addPrefSwitchRow(PREF_KEY_HOME_ROTATION, false,
                "Allow Home screen rotation", null);
        flushGroup();

        // Lawnchair Customization Menu Section
        addSectionTitle("Customization");

        addNavRow(R.drawable.ic_settings, "General",
                "Icons, icon shape, fonts, accent & rotation", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        navigateTo(SCREEN_GENERAL);
                    }
                });

        addNavRow(R.drawable.ic_widgets, "Home screen",
                "Grid density, status bar, labels, pagination & animations", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        navigateTo(SCREEN_HOME_SCREEN);
                    }
                });

        addNavRow(R.drawable.ic_weather_cloud, "At a Glance",
                "Weather, calendar, alerts, battery & Now Playing", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        navigateTo(SCREEN_AT_A_GLANCE);
                    }
                });

        addNavRow(R.drawable.ic_pin, "Dock",
                "Dock visibility, search bar, icon count & labels", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        navigateTo(SCREEN_DOCK);
                    }
                });

        addNavRow(R.drawable.ic_apps_list, "App drawer",
                "Columns, background opacity, scrollbar, search & hidden apps", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        navigateTo(SCREEN_APP_DRAWER);
                    }
                });

        addNavRow(R.drawable.ic_widgets, "Folders",
                "Preview grid, open columns, transparency & naming", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        navigateTo(SCREEN_FOLDERS);
                    }
                });

        addNavRow(R.drawable.ic_search, "Search bar",
                "Search engine, quick actions & result filters", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        navigateTo(SCREEN_SEARCH);
                    }
                });

        addNavRow(R.drawable.ic_move, "Gestures",
                "Swipe down, double tap, swipe up & home button", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        navigateTo(SCREEN_GESTURES);
                    }
                });

        addNavRow(R.drawable.ic_info, "About",
                "LW Launcher " + AppUpdater.getInstalledVersionName(this) + " \u2022 Updates, refresh & app info", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        navigateTo(SCREEN_ABOUT);
                    }
                });
        flushGroup();

        // Extra LW Launcher Features -> Other
        addSectionTitle("Other");

        addNavRow(R.drawable.ic_tune, "Other",
                "Focus profiles, surface style, widgets, backup & maintenance", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        navigateTo(SCREEN_OTHER);
                    }
                });
        flushGroup();
    }

    // -------------------------------------------------------------------------
    // 2. PIXEL LAUNCHER SUBPAGES
    // -------------------------------------------------------------------------

    private void buildSuggestionsScreen() {
        addPrefSwitchRow(LawnchairPrefsHelper.KEY_DRAWER_SHOW_SUGGESTIONS, true,
                "Suggestions in all apps list",
                "Suggested apps displayed at the top of the all apps list");

        addPrefSwitchRow(PREF_KEY_DOCK_SUGGESTIONS, true,
                "Suggestions on Home screen",
                "Suggested apps displayed on the bottom row of your Home screen");

        Set<String> blocked = LawnchairPrefsHelper.getBlockedSuggestionPackages(this);
        String blockedSummary = blocked.isEmpty()
                ? "Prevent specific apps from being suggested"
                : blocked.size() + (blocked.size() == 1 ? " app blocked" : " apps blocked");
        addNavRow(0, "Blocked apps", blockedSummary, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showBlockedSuggestionAppsDialog();
            }
        });
        flushGroup();
    }

    private void buildSearchSettingsScreen() {
        addPrefSwitchRow(PREF_KEY_SWIPE_SEARCH, false,
                "Always show keyboard",
                "Keyboard opens automatically when you go to the all apps list");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_SEARCH_WEB_SUGGESTIONS, true,
                "Web search",
                "Show suggested search queries from web");

        int curProvider = UniversalSearchEngine.getActiveSearchProvider(this);
        addNavRow(0, "Web search preferences",
                "Engine: " + UniversalSearchEngine.getSearchProviderLabel(curProvider),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showSearchProviderDialog();
                    }
                });

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_SHOW_BROWSER_TABS, false,
                "Show browser tab tiles",
                "Show open tabs when searching");
        flushGroup();

        addSectionTitle("Control search results");

        addPrefSwitchRow(PREF_KEY_SEARCH_CONTACTS, true,
                "Contacts",
                "Show quick call and message matches in Search");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_SEARCH_SHOW_SHORTCUTS, true,
                "App shortcuts",
                "Include dynamic actions and shortcuts in Search");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_SEARCH_SHOW_SETTINGS_RESULTS, true,
                "Device settings",
                "Match system toggles, Wi-Fi, Bluetooth and quick commands");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_SEARCH_SHOW_PLAY_STORE, true,
                "Google Play Store",
                "Show quick Play Store search row");
        flushGroup();

        addSectionTitle("Search bar customization");

        addPrefSwitchRow(PREF_KEY_SHOW_SEARCH_BAR, true,
                "Show search bar on Home screen",
                "Display Google search pill in dock area");

        addPrefSwitchRow(PREF_KEY_SEARCH_POS_TOP, false,
                "Top search bar placement",
                "Place Home search bar at top instead of Dock bottom");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_SEARCH_SHOW_GEMINI, true,
                "Gemini shortcut in Home search bar", null);

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_SEARCH_SHOW_VOICE, true,
                "Voice search microphone icon", null);

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_SEARCH_SHOW_LENS, true,
                "Google Lens camera icon", null);

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_DRAWER_SHOW_GEMINI, false,
                "Show Gemini icon inside Drawer search bar", null);

        addPrefSwitchRow(PREF_KEY_DRAWER_USE_GOOGLE_WIDGET, false,
                "Original Google Search widget in Drawer",
                "Replace LW Drawer search bar with host Google widget");
        flushGroup();
    }

    private void buildAppsListSettingsScreen() {
        addPrefSwitchRow(PREF_KEY_SWIPE_SEARCH, false,
                "Always show keyboard",
                "Keyboard opens automatically when you go to the all apps list");

        addSwitchRow("Show long app names",
                "Wrap long app labels across two lines cleanly",
                LawnchairPrefsHelper.isShowLongAppNamesEnabled(this),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        LawnchairPrefsHelper.setShowLongAppNamesEnabled(HomeSettingsActivity.this, isChecked);
                    }
                });

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_SHOW_BROWSER_TABS, false,
                "Show browser tab tiles", null);

        addNavRow(R.drawable.ic_lock, "Private space & App lock",
                "Manage Private Space lock, locked apps & Launcher PIN", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openPrivateSpaceSettingsGuarded();
                    }
                });
        flushGroup();
    }

    private void openPrivateSpaceSettingsGuarded() {
        if (privateSpaceSessionVerified || !ProfileHelper.hasAnySecurityConfigured(this)) {
            navigateTo(SCREEN_PRIVATE_SPACE);
            return;
        }
        pendingNavigateScreen = SCREEN_PRIVATE_SPACE;
        ProfileHelper.authenticateBiometricOrCredential(
                this,
                "Unlock Private space",
                "Verify biometric, screen lock, or Launcher PIN",
                REQUEST_PRIVATE_AUTH,
                new Runnable() {
                    @Override
                    public void run() {
                        pendingNavigateScreen = null;
                        privateSpaceSessionVerified = true;
                        navigateTo(SCREEN_PRIVATE_SPACE);
                    }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        pendingNavigateScreen = null;
                    }
                });
    }

    private void runWithSettingsSecurity(String title, String subtitle, final Runnable onAuthorized) {
        if (onAuthorized == null) return;
        if (!ProfileHelper.hasAnySecurityConfigured(this)) {
            ProfileHelper.showCreateCustomPinDialog(
                    this,
                    "Set Launcher PIN",
                    "Create a 4–8 digit Launcher PIN to protect locked apps and Private space.",
                    onAuthorized,
                    null);
            return;
        }
        pendingSecurityCallback = onAuthorized;
        ProfileHelper.authenticateBiometricOrCredential(
                this,
                title,
                subtitle,
                REQUEST_SECURITY_ACTION,
                new Runnable() {
                    @Override
                    public void run() {
                        pendingSecurityCallback = null;
                        onAuthorized.run();
                    }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        pendingSecurityCallback = null;
                    }
                });
    }

    private void buildAtAGlanceScreen() {
        addPrefSwitchRow(PREF_KEY_SHOW_AT_A_GLANCE, true,
                "Use At a Glance",
                "Show relevant info on your Home screen");
        flushGroup();

        addSectionTitle("Features");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_GLANCE_WEATHER, true,
                "Weather",
                "Live conditions and temperature");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_GLANCE_ALERTS, true,
                "Severe weather & air quality alerts", null);

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_GLANCE_TIMERS_ALARMS, true,
                "Timers, alarms & flashlight",
                "Time-sensitive countdowns and flashlight status");

        addPrefSwitchRow(PREF_KEY_GLANCE_CALENDAR, true,
                "Upcoming calendar & work events",
                "Upcoming calendar reminders at top of Home");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_GLANCE_BATTERY, true,
                "Connected devices & battery alerts",
                "Show charging percentage & device status");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_GLANCE_NOW_PLAYING, true,
                "Media & Now Playing",
                "Show active music or podcast playback controls");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_GLANCE_SHOW_TIME, false,
                "Show time beside date",
                "Display clock readout inside At a Glance");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_GLANCE_SENSITIVE_LOCKSCREEN, false,
                "Sensitive content visibility",
                "Allow upcoming event details when unlocked");
        flushGroup();
    }

    private void buildPrivateSpaceScreen() {
        addSectionTitle("Private space in App drawer");

        int autoMode = LawnchairPrefsHelper.getPrivateAutoLockMode(this);
        addNavRow(R.drawable.ic_lock, "Lock Private space automatically",
                LawnchairPrefsHelper.getPrivateAutoLockLabel(autoMode), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showPrivateAutoLockDialog();
                    }
                });

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_PRIVATE_HIDE_WHEN_LOCKED, false,
                "Hide Private space container when locked",
                "Open anytime by searching \"private space\" in Drawer");

        Set<String> hidden = ProfileHelper.getVaultHiddenPackages(this);
        addNavRow(R.drawable.ic_add, "Manage apps in Private space",
                hidden.size() + (hidden.size() == 1 ? " app selected" : " apps selected"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showPrivateVaultAppsDialog();
                    }
                });
        flushGroup();

        addSectionTitle("App lock protection");

        Set<String> lockedApps = IconPackHelper.getLockedPackages(this);
        addNavRow(R.drawable.ic_lock, "App lock — choose locked apps",
                lockedApps.isEmpty()
                        ? "Tap to lock individual apps with PIN or biometric"
                        : lockedApps.size() + (lockedApps.size() == 1 ? " app locked" : " apps locked"),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showLockedAppsDialog();
                    }
                });

        final int relockMode = LawnchairPrefsHelper.getAppLockRelockMode(this);
        addSegmentedRow("Re-lock unlocked apps",
                new String[]{"Every launch", "Screen off"},
                new int[]{LawnchairPrefsHelper.APP_LOCK_RELOCK_EVERY_LAUNCH, LawnchairPrefsHelper.APP_LOCK_RELOCK_SCREEN_OFF},
                relockMode,
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        LawnchairPrefsHelper.setAppLockRelockMode(HomeSettingsActivity.this, val);
                    }
                });

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_APP_LOCK_SHOW_BADGE, true,
                "Show lock badge on locked icons",
                "Display a subtle lock badge on protected Home & Drawer apps");
        flushGroup();

        addSectionTitle("Security & system Private space");

        final boolean hasPin = ProfileHelper.hasCustomPin(this);
        addNavRow(R.drawable.ic_lock,
                hasPin ? "Change Launcher PIN" : "Set Launcher PIN",
                hasPin ? "Custom 4–8 digit PIN active for Private space & App lock"
                        : "Use as backup or primary lock when system screen lock is off",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (hasPin) {
                            runWithSettingsSecurity(
                                    "Verify current security",
                                    "Confirm before changing your Launcher PIN",
                                    new Runnable() {
                                        @Override
                                        public void run() {
                                            ProfileHelper.showCreateCustomPinDialog(
                                                    HomeSettingsActivity.this,
                                                    "Change Launcher PIN",
                                                    "Enter a new 4–8 digit PIN.",
                                                    new Runnable() {
                                                        @Override
                                                        public void run() {
                                                            Toast.makeText(HomeSettingsActivity.this, "Launcher PIN updated", Toast.LENGTH_SHORT).show();
                                                            renderCurrentScreen(false);
                                                        }
                                                    },
                                                    null);
                                        }
                                    });
                        } else {
                            ProfileHelper.showCreateCustomPinDialog(
                                    HomeSettingsActivity.this,
                                    "Create Launcher PIN",
                                    "Enter a 4–8 digit PIN for Private space & App lock.",
                                    new Runnable() {
                                        @Override
                                        public void run() {
                                            Toast.makeText(HomeSettingsActivity.this, "Launcher PIN saved", Toast.LENGTH_SHORT).show();
                                            renderCurrentScreen(false);
                                        }
                                    },
                                    null);
                        }
                    }
                });

        if (hasPin) {
            addNavRow(0, "Remove Launcher PIN",
                    ProfileHelper.isDeviceSecure(this)
                            ? "Fall back to system biometrics & screen lock only"
                            : "Warning: disables standalone PIN protection",
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            runWithSettingsSecurity(
                                    "Remove Launcher PIN",
                                    "Confirm before clearing your Launcher PIN",
                                    new Runnable() {
                                        @Override
                                        public void run() {
                                            ProfileHelper.clearCustomPin(HomeSettingsActivity.this);
                                            Toast.makeText(HomeSettingsActivity.this, "Launcher PIN removed", Toast.LENGTH_SHORT).show();
                                            renderCurrentScreen(false);
                                        }
                                    });
                        }
                    });
        }

        boolean hasSysPrivate = ProfileHelper.findPrivateProfile(this) != null;
        addNavRow(R.drawable.ic_settings, "System Private space & Security",
                hasSysPrivate
                        ? "Android Private Space profile active — open system settings"
                        : "Open Android Private Space / security settings",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        ProfileHelper.launchSystemPrivateSpaceSetup(HomeSettingsActivity.this);
                    }
                });
        flushGroup();
    }

    // -------------------------------------------------------------------------
    // 3. LAWNCHAIR PARITY CATEGORIES
    // -------------------------------------------------------------------------

    private void buildGeneralScreen() {
        addPrefSwitchRow(PREF_KEY_HOME_ROTATION, false,
                "Allow Home screen rotation",
                "Rotate launcher workspace in landscape");

        addPrefSwitchRow(PREF_KEY_NOTIF_DOTS, true,
                "Notification dots",
                "Badge dots & previews on icon long-press");

        int shape = prefs().getInt(PREF_KEY_ICON_SHAPE, IconNormalizer.SHAPE_CIRCLE);
        addSegmentedRow("Icon shape",
                new String[]{"Circle", "Squircle", "Rounded", "Teardrop", "Custom"},
                new int[]{IconNormalizer.SHAPE_CIRCLE, IconNormalizer.SHAPE_SQUIRCLE,
                        IconNormalizer.SHAPE_ROUNDED_SQUARE, IconNormalizer.SHAPE_TEARDROP,
                        IconNormalizer.SHAPE_CUSTOM},
                shape,
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        prefs().edit().putInt(PREF_KEY_ICON_SHAPE, val).apply();
                        if (val == IconNormalizer.SHAPE_CIRCLE) {
                            LawnchairPrefsHelper.setIconCornerRoundnessPct(HomeSettingsActivity.this, 100);
                        } else if (val == IconNormalizer.SHAPE_ROUNDED_SQUARE) {
                            LawnchairPrefsHelper.setIconCornerRoundnessPct(HomeSettingsActivity.this, 48);
                        } else if (val == IconNormalizer.SHAPE_SQUIRCLE) {
                            LawnchairPrefsHelper.setIconCornerRoundnessPct(HomeSettingsActivity.this, 68);
                        } else if (val == IconNormalizer.SHAPE_TEARDROP) {
                            LawnchairPrefsHelper.setIconCornerRoundnessPct(HomeSettingsActivity.this, 80);
                        }
                        renderCurrentScreen(false);
                    }
                });

        int roundPct = LawnchairPrefsHelper.getIconCornerRoundnessPct(this);
        addSliderRow("Icon corner roundness",
                "Continuously morph icon corners from crisp square to full circle",
                8, 100, 2, roundPct,
                new ValueFormatter() {
                    @Override
                    public String format(int val) {
                        return val >= 99 ? "Circle (100%)" : (val + "%");
                    }
                },
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        LawnchairPrefsHelper.setIconCornerRoundnessPct(HomeSettingsActivity.this, val);
                        prefs().edit().putInt(PREF_KEY_ICON_SHAPE, IconNormalizer.SHAPE_CUSTOM).apply();
                        renderCurrentScreen(false);
                    }
                });

        String packPkg = IconPackHelper.getActiveIconPackPackage(this);
        String packLabel = TextUtils.isEmpty(packPkg) ? "System Default" : resolveAppLabel(packPkg);
        addNavRow(0, "Icon pack", packLabel, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showIconPackPickerDialog();
            }
        });

        addPrefSwitchRow(PREF_KEY_THEMED_ICONS, false,
                "Themed icons (Material You)",
                "Apply wallpaper color palette to Home icons");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_THEMED_DRAWER_ICONS, false,
                "Themed icons in App drawer",
                "Also tint icons inside the App drawer list");

        int curScalePct = Math.round(prefs().getFloat(PREF_KEY_ICON_SCALE, 1.0f) * 100f);
        addSliderRow("Home icon size",
                "Scale icons uniformly on Home pages & dock (default 100%)",
                70, 130, 5, curScalePct,
                new ValueFormatter() {
                    @Override
                    public String format(int val) {
                        return val + "%";
                    }
                },
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        prefs().edit().putFloat(PREF_KEY_ICON_SCALE, val / 100f).apply();
                    }
                });

        int labelPct = Math.round(LawnchairPrefsHelper.getLabelScale(this) * 100f);
        if (labelPct != 85 && labelPct != 115) labelPct = 100;
        addSegmentedRow("App label font size",
                new String[]{"Small 85%", "Normal 100%", "Large 115%"},
                new int[]{85, 100, 115},
                labelPct,
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        LawnchairPrefsHelper.setLabelScale(HomeSettingsActivity.this, val / 100f);
                    }
                });

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_ICON_SHADOW, true,
                "Icon drop shadow",
                "Subtle contrast shadow behind icons and labels");
        flushGroup();
    }

    private void buildHomeScreenSettings() {
        int curGrid = prefs().getInt(PREF_KEY_GRID_MODE, MainActivity.GRID_MODE_4X5);
        addNavRow(0, "Desktop grid", getGridModeLabel(curGrid), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showGridModeDialog();
            }
        });

        int curTrans = prefs().getInt(PREF_KEY_PAGE_TRANSITION, MainActivity.PAGE_TRANS_DEFAULT);
        addSegmentedRow("Home page transition",
                new String[]{"Pixel", "Depth", "Card", "Accordion"},
                new int[]{0, 1, 2, 3},
                curTrans,
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        prefs().edit().putInt(PREF_KEY_PAGE_TRANSITION, val).apply();
                    }
                });

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_INFINITE_SCROLL, false,
                "Infinite scrolling",
                "Loop smoothly between last and first Home pages");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_WALLPAPER_SCROLL, true,
                "Wallpaper parallax scrolling",
                "Shift wallpaper horizontally as you swipe pages");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_WALLPAPER_ZOOM, true,
                "Wallpaper zooming animation",
                "Subtle depth scale when opening drawer or overview");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_TOP_SHADOW, false,
                "Top shadow gradient",
                "Add subtle scrim behind status bar for bright wallpapers");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_DOT_PAGINATION, false,
                "Dot page indicator",
                "Show classic dots instead of Material active pill");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_SHOW_STATUS_BAR, true,
                "Show status bar", null);

        int sbTheme = LawnchairPrefsHelper.getStatusBarTheme(this);
        addNavRow(0, "Status bar icon contrast",
                LawnchairPrefsHelper.getStatusBarThemeLabel(sbTheme), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        int next = (LawnchairPrefsHelper.getStatusBarTheme(HomeSettingsActivity.this) + 1) % 3;
                        LawnchairPrefsHelper.setStatusBarTheme(HomeSettingsActivity.this, next);
                        renderCurrentScreen(false);
                    }
                });

        addPrefSwitchRow(PREF_KEY_HIDE_HOME_LABELS, false,
                "Hide home screen labels",
                "Clean icon-only desktop while keeping drawer labels");

        addSwitchRow("Two-line app labels",
                "Allow app names to wrap across two lines",
                LawnchairPrefsHelper.isShowLongAppNamesEnabled(this),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        LawnchairPrefsHelper.setShowLongAppNamesEnabled(HomeSettingsActivity.this, isChecked);
                    }
                });

        addPrefSwitchRow(PREF_KEY_LOCK_LAYOUT, false,
                "Lock home layout",
                "Prevent accidental icon or widget moves");

        addPrefSwitchRow(PREF_KEY_AUTO_ADD_APPS, true,
                "Add app icons to home screen",
                "For newly installed apps");

        addPrefSwitchRow(PREF_KEY_DISCOVER_FEED, true,
                "Swipe right for Google Discover", null);

        addNavRow(R.drawable.ic_remove, "Clear home screen",
                "Reset icons & widgets on desktop pages", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        confirmClearHome();
                    }
                });
        flushGroup();
    }

    private void buildDockScreen() {
        addPrefSwitchRow(LawnchairPrefsHelper.KEY_SHOW_DOCK, true,
                "Show Dock",
                "Display favorite hotseat icons at bottom of Home");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_DOCK_BACKGROUND, false,
                "Dock background",
                "Subtle tonal/glass dock bar behind Dock icons");

        int count = LawnchairPrefsHelper.getDockIconCount(this);
        addSegmentedRow("Dock icon slots",
                new String[]{"4 icons", "5 icons"},
                new int[]{4, 5},
                count,
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        LawnchairPrefsHelper.setDockIconCount(HomeSettingsActivity.this, val);
                    }
                });

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_DOCK_SHOW_LABELS, false,
                "Show labels in Dock", null);

        addPrefSwitchRow(PREF_KEY_DOCK_SUGGESTIONS, true,
                "Suggestions on Home screen",
                "Predict apps in empty Dock slots");

        addPrefSwitchRow(PREF_KEY_SHOW_SEARCH_BAR, true,
                "Show search bar in Dock", null);

        addPrefSwitchRow(PREF_KEY_SEARCH_POS_TOP, false,
                "Move Home search bar to top", null);
        flushGroup();
    }

    private void buildAppDrawerScreen() {
        int cols = LawnchairPrefsHelper.getDrawerColumns(this);
        addSegmentedRow("Number of columns",
                new String[]{"3 col", "4 col", "5 col"},
                new int[]{3, 4, 5},
                cols,
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        LawnchairPrefsHelper.setDrawerColumns(HomeSettingsActivity.this, val);
                    }
                });

        int drawerScalePct = Math.round(LawnchairPrefsHelper.getDrawerIconScale(this) * 100f);
        addSliderRow("Drawer icon size",
                "Default 100% matches Pixel Launcher (" + (cols == 3 ? "66dp" : (cols == 5 ? "54dp" : "60dp")) + ")",
                70, 130, 5, drawerScalePct,
                new ValueFormatter() {
                    @Override
                    public String format(int val) {
                        return val + "%";
                    }
                },
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        LawnchairPrefsHelper.setDrawerIconScale(HomeSettingsActivity.this, val / 100f);
                    }
                });

        int shape = prefs().getInt(PREF_KEY_ICON_SHAPE, IconNormalizer.SHAPE_CIRCLE);
        addSegmentedRow("Icon shape",
                new String[]{"Circle", "Squircle", "Rounded", "Teardrop", "Custom"},
                new int[]{IconNormalizer.SHAPE_CIRCLE, IconNormalizer.SHAPE_SQUIRCLE,
                        IconNormalizer.SHAPE_ROUNDED_SQUARE, IconNormalizer.SHAPE_TEARDROP,
                        IconNormalizer.SHAPE_CUSTOM},
                shape,
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        prefs().edit().putInt(PREF_KEY_ICON_SHAPE, val).apply();
                        if (val == IconNormalizer.SHAPE_CIRCLE) {
                            LawnchairPrefsHelper.setIconCornerRoundnessPct(HomeSettingsActivity.this, 100);
                        } else if (val == IconNormalizer.SHAPE_ROUNDED_SQUARE) {
                            LawnchairPrefsHelper.setIconCornerRoundnessPct(HomeSettingsActivity.this, 48);
                        } else if (val == IconNormalizer.SHAPE_SQUIRCLE) {
                            LawnchairPrefsHelper.setIconCornerRoundnessPct(HomeSettingsActivity.this, 68);
                        } else if (val == IconNormalizer.SHAPE_TEARDROP) {
                            LawnchairPrefsHelper.setIconCornerRoundnessPct(HomeSettingsActivity.this, 80);
                        }
                        renderCurrentScreen(false);
                    }
                });

        int roundPct = LawnchairPrefsHelper.getIconCornerRoundnessPct(this);
        addSliderRow("Icon corner shape radius",
                "Adjust corner roundness across App drawer & Home icons",
                8, 100, 2, roundPct,
                new ValueFormatter() {
                    @Override
                    public String format(int val) {
                        return val >= 99 ? "Circle (100%)" : (val + "%");
                    }
                },
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        LawnchairPrefsHelper.setIconCornerRoundnessPct(HomeSettingsActivity.this, val);
                        prefs().edit().putInt(PREF_KEY_ICON_SHAPE, IconNormalizer.SHAPE_CUSTOM).apply();
                        renderCurrentScreen(false);
                    }
                });

        int alpha = LawnchairPrefsHelper.getDrawerOpacityPct(this);
        addSegmentedRow("Background opacity",
                new String[]{"60%", "80%", "100%"},
                new int[]{60, 80, 100},
                alpha,
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        LawnchairPrefsHelper.setDrawerOpacityPct(HomeSettingsActivity.this, val);
                    }
                });

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_DRAWER_SHOW_SUGGESTIONS, true,
                "App suggestions row",
                "Show top predicted apps below drawer search bar");

        addPrefSwitchRow(PREF_KEY_SWIPE_SEARCH, false,
                "Always show keyboard",
                "Open keyboard when opening the app drawer");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_DRAWER_REMEMBER_POS, false,
                "Remember scroll position",
                "Keep scroll offset when reopening the app drawer");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_DRAWER_SHOW_SCROLLBAR, true,
                "Show A–Z fast scrollbar", null);

        addSwitchRow("Show long app names",
                "Multi-line labels for long titles",
                LawnchairPrefsHelper.isShowLongAppNamesEnabled(this),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        LawnchairPrefsHelper.setShowLongAppNamesEnabled(HomeSettingsActivity.this, isChecked);
                    }
                });

        addPrefSwitchRow(PREF_KEY_DRAWER_BOTTOM_SEARCH, false,
                "Bottom search bar in App drawer",
                "Move drawer search pill to bottom for one-handed reach");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_DRAWER_SHOW_SECTION_HEADERS, false,
                "Show section headers",
                "Display 'Recent & suggested' and 'All apps' titles");

        addNavRow(R.drawable.ic_lock, "Hidden apps & Private space",
                "Configure Private Space container at bottom of Drawer",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openPrivateSpaceSettingsGuarded();
                    }
                });
        flushGroup();
    }

    private void buildFoldersScreen() {
        int prev = LawnchairPrefsHelper.getFolderPreviewGrid(this);
        addSegmentedRow("Folder icon preview grid",
                new String[]{"2 × 2", "3 × 3"},
                new int[]{2, 3},
                prev,
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        LawnchairPrefsHelper.setFolderPreviewGrid(HomeSettingsActivity.this, val);
                    }
                });

        int openCols = LawnchairPrefsHelper.getFolderOpenCols(this);
        addSegmentedRow("Opened folder columns",
                new String[]{"3 columns", "4 columns"},
                new int[]{3, 4},
                openCols,
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        LawnchairPrefsHelper.setFolderOpenCols(HomeSettingsActivity.this, val);
                    }
                });

        int bgPct = LawnchairPrefsHelper.getFolderBgOpacityPct(this);
        addSegmentedRow("Folder background opacity",
                new String[]{"55%", "80%", "100%"},
                new int[]{55, 80, 100},
                bgPct,
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        LawnchairPrefsHelper.setFolderBgOpacityPct(HomeSettingsActivity.this, val);
                    }
                });

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_FOLDER_AUTO_NAME, true,
                "Auto-name new folders",
                "Suggest category names automatically");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_FOLDER_SHOW_LABELS, true,
                "Show labels inside folders", null);
        flushGroup();
    }

    private void buildGesturesScreen() {
        int swipeDown = prefs().getInt(PREF_KEY_GESTURE_SWIPE_DOWN, 1);
        addNavRow(0, "Swipe down on Home", getGestureLabel(swipeDown), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showGesturePickerDialog("Swipe down on Home", PREF_KEY_GESTURE_SWIPE_DOWN, 1);
            }
        });

        int doubleTap = prefs().getInt(PREF_KEY_GESTURE_DOUBLE_TAP, 2);
        addNavRow(0, "Double tap Home", getGestureLabel(doubleTap), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showGesturePickerDialog("Double tap Home", PREF_KEY_GESTURE_DOUBLE_TAP, 2);
            }
        });

        addPrefSwitchRow(PREF_KEY_SWIPE_SEARCH, false,
                "Swipe up to start search",
                "Focus Drawer Search automatically when swiping up");

        addPrefSwitchRow(PREF_KEY_PINCH_CUSTOMIZE, true,
                "Pinch Home to customize",
                "Two-finger pinch opens Wallpaper, Widgets & Settings menu");

        int homeBtn = LawnchairPrefsHelper.getHomeButtonAction(this);
        addNavRow(0, "Home button action", LawnchairPrefsHelper.getHomeButtonActionLabel(homeBtn),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        int next = (LawnchairPrefsHelper.getHomeButtonAction(HomeSettingsActivity.this) + 1) % 3;
                        LawnchairPrefsHelper.setHomeButtonAction(HomeSettingsActivity.this, next);
                        renderCurrentScreen(false);
                    }
                });
        flushGroup();
    }

    private void buildAboutScreen() {
        addInfoRow("LW Launcher", "Version " + AppUpdater.getInstalledVersionName(this)
                + " (build " + AppUpdater.getInstalledVersionCode(this) + ")");
        addInfoRow("Target Platform", "Android 11 \u2013 Android 17 (API 30 \u2013 36+)");
        addInfoRow("Display Refresh Rate", DisplayRefreshHelper.describeCurrentMode(this));
        addInfoRow("Package ID", getPackageName());
        flushGroup();

        addSectionTitle("Updates");
        addNavRow(R.drawable.ic_arrow_down, "Check for updates",
                AppUpdater.describeLastChecked(this), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        AppUpdater.checkNow(HomeSettingsActivity.this, true);
                    }
                });
        addSwitchRow("Auto-check for updates",
                "Automatically check GitHub Releases every 6 hours",
                AppUpdater.isAutoCheckEnabled(this),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        AppUpdater.setAutoCheckEnabled(HomeSettingsActivity.this, isChecked);
                    }
                });
        flushGroup();

        addSectionTitle("Actions");
        addNavRow(R.drawable.ic_info, "System App Info",
                "Permissions, storage, battery & default settings", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        try {
                            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", getPackageName(), null));
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(i);
                        } catch (Throwable ignored) {}
                    }
                });

        addNavRow(R.drawable.ic_settings, "Restart LW Launcher",
                "Reload Home surfaces and apply deep changes cleanly", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Toast.makeText(HomeSettingsActivity.this, "Restarting LW Launcher…", Toast.LENGTH_SHORT).show();
                        LawnchairPrefsHelper.restartLauncher(HomeSettingsActivity.this);
                    }
                });
        flushGroup();
    }

    // -------------------------------------------------------------------------
    // 4. OTHER (Extra LW Launcher features beyond Pixel & Lawnchair)
    // -------------------------------------------------------------------------

    private void buildOtherScreen() {
        if (LauncherTheme.isSurfaceStyleSupported()) {
            addSectionTitle("Visual Surface Style");
            int curStyle = LauncherTheme.getActiveSurfaceStyle(this);
            addSegmentedRow("Material Surface Theme",
                    new String[]{"Pixel\nClean", "Pixel\nBlur", "Liquid\nGlass iOS", "AMOLED"},
                    new int[]{
                            LauncherTheme.SURFACE_PIXEL_CLEAN,
                            LauncherTheme.SURFACE_LIQUID_GLASS,
                            LauncherTheme.SURFACE_LIQUID_GLASS_IOS,
                            LauncherTheme.SURFACE_AMOLED_MINIMAL
                    },
                    curStyle,
                    new IntSelectedListener() {
                        @Override
                        public void onSelected(int val) {
                            LauncherTheme.setActiveSurfaceStyle(HomeSettingsActivity.this, val);
                            renderCurrentScreen(false);
                        }
                    });
            if (LauncherTheme.isLiquidGlass(curStyle)) {
                int blurPct = LawnchairPrefsHelper.getGlassBlurStrengthPct(this);
                addSliderRow("Glass & blur density",
                        "Adjust frost & lens intensity behind drawer, menus, & settings",
                        60, 150, 10, blurPct,
                        new ValueFormatter() {
                            @Override
                            public String format(int val) {
                                return val + "%";
                            }
                        },
                        new IntSelectedListener() {
                            @Override
                            public void onSelected(int val) {
                                LawnchairPrefsHelper.setGlassBlurStrengthPct(HomeSettingsActivity.this, val);
                                refreshPalette();
                                applyRootColors();
                            }
                        });
            }
            flushGroup();
        }

        addSectionTitle("Focus Home Profiles");
        int activeFocus = FocusModeHelper.getActiveMode(this);
        addSegmentedRow("Active Workspace Profile",
                new String[]{"Standard", "Work", "Evening", "Travel"},
                new int[]{0, 1, 2, 3},
                activeFocus,
                new IntSelectedListener() {
                    @Override
                    public void onSelected(int val) {
                        resultData.putExtra(RESULT_SWITCH_FOCUS_MODE, val);
                        Toast.makeText(HomeSettingsActivity.this,
                                FocusModeHelper.getModeLabel(val) + " profile will activate on return",
                                Toast.LENGTH_SHORT).show();
                    }
                });
        flushGroup();

        addSectionTitle("Drawer & Feed Extras");
        addPrefSwitchRow(PREF_KEY_DRAWER_CATEGORIES, false,
                "Smart App Drawer Categories & Folders",
                "Show category filter chips and custom folders bar in Drawer");

        int feedMode = LawnchairPrefsHelper.getFeedProviderMode(this);
        addNavRow(0, "Google Discover swipe behavior",
                LawnchairPrefsHelper.getFeedProviderLabel(feedMode), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        int next = (LawnchairPrefsHelper.getFeedProviderMode(HomeSettingsActivity.this) + 1) % 2;
                        LawnchairPrefsHelper.setFeedProviderMode(HomeSettingsActivity.this, next);
                        renderCurrentScreen(false);
                    }
                });
        flushGroup();

        addSectionTitle("Advanced Widget Behavior");
        addPrefSwitchRow(LawnchairPrefsHelper.KEY_WIDGET_ROUNDED, true,
                "Rounded widget corners",
                "Uniform 22dp Material You clip on all Home widgets");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_WIDGET_OVERLAP, false,
                "Allow widget overlap",
                "Place or resize widgets overlapping nearby cells");

        addPrefSwitchRow(LawnchairPrefsHelper.KEY_WIDGET_REMOVE_CONSTRAINTS, true,
                "Free widget resizing",
                "Ignore minimum and maximum provider bounds when resizing");
        flushGroup();

        addSectionTitle("Backup, System & Maintenance");
        addNavRow(R.drawable.ic_pin, "Export Layout Backup (JSON)",
                "Save Home pages, folders, dock and settings", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        try {
                            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                            i.addCategory(Intent.CATEGORY_OPENABLE);
                            i.setType("application/json");
                            i.putExtra(Intent.EXTRA_TITLE, "LW_Launcher_backup.json");
                            startActivityForResult(i, REQUEST_BACKUP_EXPORT);
                        } catch (Throwable t) {
                            Toast.makeText(HomeSettingsActivity.this, "Could not open file picker", Toast.LENGTH_SHORT).show();
                        }
                    }
                });

        addNavRow(R.drawable.ic_add, "Restore Layout Backup (JSON)",
                "Import previously exported layout & settings", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        try {
                            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                            i.addCategory(Intent.CATEGORY_OPENABLE);
                            i.setType("application/json");
                            startActivityForResult(i, REQUEST_BACKUP_IMPORT);
                        } catch (Throwable t) {
                            Toast.makeText(HomeSettingsActivity.this, "Could not open file picker", Toast.LENGTH_SHORT).show();
                        }
                    }
                });

        addNavRow(R.drawable.ic_settings, "Default Home App",
                isDefaultHome() ? "Active as Default Launcher" : "Tap to choose Default Home App",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        requestDefaultHomeRole();
                    }
                });

        addNavRow(R.drawable.ic_settings, "Android System Settings",
                "Display, Wallpaper, Sounds & System Security", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        try {
                            Intent i = new Intent(Settings.ACTION_SETTINGS);
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(i);
                        } catch (Throwable ignored) {}
                    }
                });
        flushGroup();
    }

    // -------------------------------------------------------------------------
    // UI ROW BUILDERS (Material 3 Pixel Expressive Segmented Cards)
    // -------------------------------------------------------------------------

    private void addSectionTitle(String title) {
        flushGroup();
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setTextColor(accentColor);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(10), dp(14), dp(10), dp(8));
        tv.setLayoutParams(lp);
        itemsHost.addView(tv);
    }

    private void flushGroup() {
        if (groupBuffer.isEmpty()) return;
        int n = groupBuffer.size();
        float outerR = dp(22);
        float innerR = dp(4);
        for (int i = 0; i < n; i++) {
            View row = groupBuffer.get(i);
            float topR = (i == 0) ? outerR : innerR;
            float botR = (i == n - 1) ? outerR : innerR;
            int style = LauncherTheme.getActiveSurfaceStyle(this);
            if (style == LauncherTheme.SURFACE_LIQUID_GLASS_IOS) {
                row.setBackground(LauncherTheme.makeLiquidGlassIosLensDrawable(
                        this, row, isNight, LiquidGlassEngine.ROLE_SETTINGS_ROW, topR, botR));
                LiquidGlassEngine.attachTouchSpecular(row);
            } else if (style == LauncherTheme.SURFACE_LIQUID_GLASS) {
                row.setBackground(LauncherTheme.makeLiquidGlassDrawable(this, isNight, topR, botR, 0.9f * density, false));
                LiquidGlassEngine.attachTouchSpecular(row);
            } else {
                row.setBackground(makeSegmentedBg(bgCard, strokeCard, topR, botR));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = (i == n - 1) ? dp(10) : dp(2);
            row.setLayoutParams(lp);
            itemsHost.addView(row);
        }
        groupBuffer.clear();
    }

    private GradientDrawable makeSegmentedBg(int fill, int stroke, float topR, float botR) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadii(new float[]{topR, topR, topR, topR, botR, botR, botR, botR});
        if (stroke != Color.TRANSPARENT) {
            d.setStroke(Math.max(1, Math.round(0.6f * density)), stroke);
        }
        return d;
    }

    private LinearLayout createBaseRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(60));
        row.setPadding(dp(18), dp(13), dp(16), dp(13));
        return row;
    }

    private LinearLayout createTextColumn(String title, String subtitle) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        tvTitle.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        tvTitle.setTextColor(textPrimary);
        col.addView(tvTitle);

        if (!TextUtils.isEmpty(subtitle)) {
            TextView tvSub = new TextView(this);
            tvSub.setTag("text_secondary");
            tvSub.setText(subtitle);
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            tvSub.setTextColor(textSecondary);
            tvSub.setPadding(0, dp(2), 0, 0);
            col.addView(tvSub);
        }
        return col;
    }

    private Switch createStyledSwitch(boolean checked, CompoundButton.OnCheckedChangeListener l) {
        Switch sw = new Switch(this);
        sw.setChecked(checked);
        try {
            int trackW = dp(52);
            int trackH = dp(30);
            float trackR = trackH * 0.5f;

            GradientDrawable trackOn = new GradientDrawable();
            trackOn.setShape(GradientDrawable.RECTANGLE);
            trackOn.setSize(trackW, trackH);
            trackOn.setCornerRadius(trackR);
            trackOn.setColor(accentColor);

            GradientDrawable trackOff = new GradientDrawable();
            trackOff.setShape(GradientDrawable.RECTANGLE);
            trackOff.setSize(trackW, trackH);
            trackOff.setCornerRadius(trackR);
            trackOff.setColor(isNight ? 0xFF2E3138 : 0xFFE3E7EE);
            trackOff.setStroke(dp(1), isNight ? 0xFF7B818E : 0xFF797F8A);

            StateListDrawable trackStates = new StateListDrawable();
            trackStates.addState(new int[]{android.R.attr.state_checked}, trackOn);
            trackStates.addState(new int[]{}, trackOff);
            sw.setTrackDrawable(trackStates);

            int thumbSz = dp(24);
            GradientDrawable thumbOn = new GradientDrawable();
            thumbOn.setShape(GradientDrawable.OVAL);
            thumbOn.setSize(thumbSz, thumbSz);
            thumbOn.setColor(isNight ? 0xFF0A142E : Color.WHITE);
            thumbOn.setStroke(dp(3), Color.TRANSPARENT);

            GradientDrawable thumbOff = new GradientDrawable();
            thumbOff.setShape(GradientDrawable.OVAL);
            thumbOff.setSize(thumbSz, thumbSz);
            thumbOff.setColor(isNight ? 0xFF9399A6 : 0xFF74777F);
            thumbOff.setStroke(dp(4), Color.TRANSPARENT);

            StateListDrawable thumbStates = new StateListDrawable();
            thumbStates.addState(new int[]{android.R.attr.state_checked}, thumbOn);
            thumbStates.addState(new int[]{}, thumbOff);
            sw.setThumbDrawable(thumbStates);
            sw.setTrackTintList(null);
            sw.setThumbTintList(null);
            sw.setSplitTrack(false);
        } catch (Throwable ignored) {}
        sw.setOnCheckedChangeListener(l);
        return sw;
    }

    private void addPrefSwitchRow(final String key, boolean defVal, String title, String subtitle) {
        addSwitchRow(title, subtitle, prefs().getBoolean(key, defVal),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        prefs().edit().putBoolean(key, isChecked).apply();
                    }
                });
    }

    private void addSwitchRow(String title, String subtitle, boolean checked,
                              final CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = createBaseRow();
        row.setClickable(true);
        row.setFocusable(true);
        LinearLayout col = createTextColumn(title, subtitle);
        row.addView(col);

        final Switch sw = createStyledSwitch(checked, listener);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        swLp.setMarginStart(dp(12));
        sw.setLayoutParams(swLp);
        row.addView(sw);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.toggle();
            }
        });
        groupBuffer.add(row);
    }

    private void addSplitSwitchSubpageRow(String title, String subtitle, boolean checked,
                                          CompoundButton.OnCheckedChangeListener toggleListener,
                                          View.OnClickListener subpageClick) {
        LinearLayout row = createBaseRow();

        LinearLayout left = createTextColumn(title, subtitle);
        left.setClickable(true);
        left.setFocusable(true);
        left.setOnClickListener(subpageClick);
        row.addView(left);

        View divider = new View(this);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dp(1), dp(26));
        dLp.setMargins(dp(12), 0, dp(12), 0);
        divider.setLayoutParams(dLp);
        divider.setBackgroundColor(isNight ? 0x26FFFFFF : 0x1F000000);
        row.addView(divider);

        Switch sw = createStyledSwitch(checked, toggleListener);
        row.addView(sw);

        row.setOnClickListener(subpageClick);
        groupBuffer.add(row);
    }

    private void addNavRow(int iconRes, String title, String subtitle, View.OnClickListener clickListener) {
        LinearLayout row = createBaseRow();
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(clickListener);

        if (iconRes != 0) {
            FrameLayout badge = new FrameLayout(this);
            int bSize = dp(38);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(bSize, bSize);
            bLp.setMarginEnd(dp(14));
            badge.setLayoutParams(bLp);
            badge.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    accentContainer, Color.TRANSPARENT, bSize * 0.5f, 0f));

            ImageView iv = new ImageView(this);
            int iSize = dp(20);
            iv.setLayoutParams(new FrameLayout.LayoutParams(iSize, iSize, Gravity.CENTER));
            iv.setImageResource(iconRes);
            iv.setColorFilter(onAccentContainer);
            badge.addView(iv);
            row.addView(badge);
        }

        row.addView(createTextColumn(title, subtitle));
        groupBuffer.add(row);
    }

    private void addInfoRow(String title, String value) {
        LinearLayout row = createBaseRow();
        row.addView(createTextColumn(title, value));
        groupBuffer.add(row);
    }

    private interface IntSelectedListener {
        void onSelected(int val);
    }

    private interface ValueFormatter {
        String format(int val);
    }

    private void addSliderRow(
            String title,
            String subtitle,
            final int minVal,
            final int maxVal,
            final int step,
            int initialVal,
            final ValueFormatter formatter,
            final IntSelectedListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(18), dp(14), dp(18), dp(12));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        tvTitle.setTextColor(textPrimary);
        texts.addView(tvTitle);

        if (!TextUtils.isEmpty(subtitle)) {
            TextView tvSub = new TextView(this);
            tvSub.setTag("text_secondary");
            tvSub.setText(subtitle);
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tvSub.setTextColor(textSecondary);
            tvSub.setPadding(0, dp(2), 0, 0);
            texts.addView(tvSub);
        }
        header.addView(texts);

        int clamped = Math.max(minVal, Math.min(maxVal, initialVal));
        final int snappedInit = minVal + (Math.round((float) (clamped - minVal) / Math.max(1, step)) * Math.max(1, step));
        final TextView tvBadge = new TextView(this);
        tvBadge.setTag("preserve_tint");
        tvBadge.setText(formatter != null ? formatter.format(snappedInit) : String.valueOf(snappedInit));
        tvBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvBadge.setTypeface(LauncherTheme.resolveSystemTypeface(this, true, false, false));
        tvBadge.setTextColor(onAccentContainer);
        tvBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        tvBadge.setBackground(LauncherTheme.makeRoundedRectDrawable(
                accentContainer, accentColor, dp(12), 1f * density));
        header.addView(tvBadge);
        row.addView(header);

        android.widget.SeekBar sb = new android.widget.SeekBar(this);
        int maxProgress = Math.max(1, (maxVal - minVal) / Math.max(1, step));
        sb.setMax(maxProgress);
        sb.setProgress(Math.max(0, Math.min(maxProgress, (snappedInit - minVal) / Math.max(1, step))));
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = dp(8);
        sb.setLayoutParams(sbLp);
        sb.setProgressTintList(ColorStateList.valueOf(accentColor));
        sb.setThumbTintList(ColorStateList.valueOf(accentColor));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(isNight ? 0x33FFFFFF : 0x22000000));
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            int latestVal = snappedInit;

            @Override
            public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                latestVal = Math.min(maxVal, minVal + progress * Math.max(1, step));
                tvBadge.setText(formatter != null ? formatter.format(latestVal) : String.valueOf(latestVal));
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar seekBar) {
                if (listener != null) {
                    listener.onSelected(latestVal);
                }
            }
        });
        row.addView(sb);
        groupBuffer.add(row);
    }

    private void addSegmentedRow(String title, final String[] labels, final int[] values,
                                 int initialVal, final IntSelectedListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(18), dp(14), dp(18), dp(14));

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        tvTitle.setTextColor(textPrimary);
        tvTitle.setPadding(0, 0, 0, dp(10));
        row.addView(tvTitle);

        LinearLayout pillsRow = new LinearLayout(this);
        pillsRow.setTag("preserve_tint");
        pillsRow.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] pillViews = new TextView[labels.length];
        final int[] selected = new int[]{initialVal};

        final Runnable refreshPills = new Runnable() {
            @Override
            public void run() {
                int inactBg = isNight ? 0x1AFFFFFF : 0x0F000000;
                for (int i = 0; i < pillViews.length; i++) {
                    boolean active = (selected[0] == values[i]);
                    pillViews[i].setBackground(LauncherTheme.makeRoundedRectDrawable(
                            active ? accentContainer : inactBg,
                            active ? accentColor : Color.TRANSPARENT,
                            dp(14),
                            active ? 1f * density : 0f));
                    pillViews[i].setTextColor(active ? onAccentContainer : textPrimary);
                }
            }
        };

        boolean multiLine = false;
        for (String lbl : labels) {
            if (lbl != null && lbl.contains("\n")) {
                multiLine = true;
                break;
            }
        }
        for (int i = 0; i < labels.length; i++) {
            final int val = values[i];
            TextView tv = new TextView(this);
            tv.setText(labels[i]);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, multiLine ? 11.5f : 12.5f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine(!multiLine);
            if (multiLine) {
                tv.setMaxLines(2);
                tv.setLineSpacing(0f, 0.92f);
            }
            tv.setPadding(dp(multiLine ? 4 : 8), dp(multiLine ? 7 : 9), dp(multiLine ? 4 : 8), dp(multiLine ? 7 : 9));
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                    0, multiLine ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < labels.length - 1) pLp.setMarginEnd(dp(6));
            tv.setLayoutParams(pLp);
            tv.setClickable(true);
            tv.setFocusable(true);
            tv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selected[0] = val;
                    refreshPills.run();
                    listener.onSelected(val);
                }
            });
            pillViews[i] = tv;
            pillsRow.addView(tv);
        }
        refreshPills.run();
        row.addView(pillsRow);
        groupBuffer.add(row);
    }

    // -------------------------------------------------------------------------
    // PICKERS & DIALOGS
    // -------------------------------------------------------------------------

    private List<SimpleAppEntry> queryInstalledApps() {
        List<SimpleAppEntry> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        try {
            LauncherApps la = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (la != null) {
                for (UserHandle uh : ProfileHelper.getAllProfiles(this)) {
                    if (!ProfileHelper.isPrimaryProfile(uh)) continue;
                    List<LauncherActivityInfo> list = la.getActivityList(null, uh);
                    if (list != null) {
                        for (LauncherActivityInfo info : list) {
                            String pkg = info.getComponentName().getPackageName();
                            if (!getPackageName().equals(pkg) && seen.add(pkg)) {
                                out.add(new SimpleAppEntry(info.getLabel().toString(), pkg));
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        if (out.isEmpty()) {
            Intent main = new Intent(Intent.ACTION_MAIN);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            PackageManager pm = getPackageManager();
            for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
                String pkg = ri.activityInfo.packageName;
                if (!getPackageName().equals(pkg) && seen.add(pkg)) {
                    out.add(new SimpleAppEntry(ri.loadLabel(pm).toString(), pkg));
                }
            }
        }
        Collections.sort(out, new Comparator<SimpleAppEntry>() {
            @Override
            public int compare(SimpleAppEntry a, SimpleAppEntry b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return out;
    }

    private void showBlockedSuggestionAppsDialog() {
        final List<SimpleAppEntry> apps = queryInstalledApps();
        if (apps.isEmpty()) return;
        final Set<String> current = LawnchairPrefsHelper.getBlockedSuggestionPackages(this);
        final String[] labels = new String[apps.size()];
        final boolean[] checked = new boolean[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            labels[i] = apps.get(i).label;
            checked[i] = current.contains(apps.get(i).packageName);
        }
        new AlertDialog.Builder(this)
                .setTitle("Blocked suggestion apps")
                .setMultiChoiceItems(labels, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        checked[which] = isChecked;
                    }
                })
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        Set<String> updated = new HashSet<>();
                        for (int i = 0; i < apps.size(); i++) {
                            if (checked[i]) updated.add(apps.get(i).packageName);
                        }
                        LawnchairPrefsHelper.setBlockedSuggestionPackages(HomeSettingsActivity.this, updated);
                        renderCurrentScreen(false);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showPrivateVaultAppsDialog() {
        final List<SimpleAppEntry> apps = queryInstalledApps();
        if (apps.isEmpty()) return;
        final Set<String> hidden = ProfileHelper.getVaultHiddenPackages(this);
        final String[] labels = new String[apps.size()];
        final boolean[] checked = new boolean[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            labels[i] = apps.get(i).label;
            checked[i] = hidden.contains(apps.get(i).packageName);
        }
        new AlertDialog.Builder(this)
                .setTitle("Manage Private space apps")
                .setMultiChoiceItems(labels, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        checked[which] = isChecked;
                    }
                })
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        for (int i = 0; i < apps.size(); i++) {
                            ProfileHelper.setPackageHiddenInVault(
                                    HomeSettingsActivity.this, apps.get(i).packageName, checked[i]);
                        }
                        renderCurrentScreen(false);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showLockedAppsDialog() {
        final List<SimpleAppEntry> apps = queryInstalledApps();
        if (apps.isEmpty()) return;
        final Set<String> locked = IconPackHelper.getLockedPackages(this);
        final String[] labels = new String[apps.size()];
        final boolean[] checked = new boolean[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            labels[i] = apps.get(i).label;
            checked[i] = locked.contains(apps.get(i).packageName);
        }
        new AlertDialog.Builder(this)
                .setTitle("Locked apps")
                .setMultiChoiceItems(labels, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        checked[which] = isChecked;
                    }
                })
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        boolean anyLocked = false;
                        for (boolean c : checked) {
                            if (c) {
                                anyLocked = true;
                                break;
                            }
                        }
                        Runnable applyLocks = new Runnable() {
                            @Override
                            public void run() {
                                for (int i = 0; i < apps.size(); i++) {
                                    IconPackHelper.setAppLocked(
                                            HomeSettingsActivity.this, apps.get(i).packageName, "", checked[i]);
                                }
                                renderCurrentScreen(false);
                            }
                        };
                        if (anyLocked && !ProfileHelper.hasAnySecurityConfigured(HomeSettingsActivity.this)) {
                            ProfileHelper.showCreateCustomPinDialog(
                                    HomeSettingsActivity.this,
                                    "Set Launcher PIN",
                                    "Create a 4–8 digit Launcher PIN to protect locked apps.",
                                    applyLocks,
                                    null);
                        } else {
                            applyLocks.run();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showPrivateAutoLockDialog() {
        final int[] modes = new int[]{
                LawnchairPrefsHelper.PRIVATE_AUTOLOCK_SCREEN_OFF,
                LawnchairPrefsHelper.PRIVATE_AUTOLOCK_DRAWER_CLOSE,
                LawnchairPrefsHelper.PRIVATE_AUTOLOCK_MANUAL
        };
        final String[] labels = new String[]{
                LawnchairPrefsHelper.getPrivateAutoLockLabel(modes[0]),
                LawnchairPrefsHelper.getPrivateAutoLockLabel(modes[1]),
                LawnchairPrefsHelper.getPrivateAutoLockLabel(modes[2])
        };
        int cur = LawnchairPrefsHelper.getPrivateAutoLockMode(this);
        new AlertDialog.Builder(this)
                .setTitle("Lock Private space automatically")
                .setSingleChoiceItems(labels, cur, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        LawnchairPrefsHelper.setPrivateAutoLockMode(HomeSettingsActivity.this, modes[which]);
                        dialog.dismiss();
                        renderCurrentScreen(false);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showSearchProviderDialog() {
        final int[] ids = new int[]{
                UniversalSearchEngine.PROVIDER_GOOGLE,
                UniversalSearchEngine.PROVIDER_DUCKDUCKGO,
                UniversalSearchEngine.PROVIDER_BRAVE,
                UniversalSearchEngine.PROVIDER_PERPLEXITY,
                UniversalSearchEngine.PROVIDER_CHATGPT,
                UniversalSearchEngine.PROVIDER_LOCAL_ONLY
        };
        String[] labels = new String[ids.length];
        int cur = UniversalSearchEngine.getActiveSearchProvider(this);
        int curIdx = 0;
        for (int i = 0; i < ids.length; i++) {
            labels[i] = UniversalSearchEngine.getSearchProviderLabel(ids[i]);
            if (ids[i] == cur) curIdx = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("Web search preferences")
                .setSingleChoiceItems(labels, curIdx, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        UniversalSearchEngine.setActiveSearchProvider(HomeSettingsActivity.this, ids[which]);
                        dialog.dismiss();
                        renderCurrentScreen(false);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showIconPackPickerDialog() {
        final List<IconPackHelper.IconPackInfo> packs = IconPackHelper.queryInstalledIconPacks(this);
        String curPkg = IconPackHelper.getActiveIconPackPackage(this);
        List<String> labels = new ArrayList<>();
        final List<String> pkgs = new ArrayList<>();
        labels.add("System Default");
        pkgs.add("");
        int curIdx = 0;
        for (IconPackHelper.IconPackInfo p : packs) {
            labels.add(p.label);
            pkgs.add(p.packageName);
            if (p.packageName.equals(curPkg)) {
                curIdx = pkgs.size() - 1;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("Icon pack")
                .setSingleChoiceItems(labels.toArray(new String[0]), curIdx, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        IconPackHelper.setActiveIconPackPackage(HomeSettingsActivity.this, pkgs.get(which));
                        IconPackHelper.clearCache();
                        dialog.dismiss();
                        renderCurrentScreen(false);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showGridModeDialog() {
        final int[] modes = new int[]{
                MainActivity.GRID_MODE_4X5,
                MainActivity.GRID_MODE_5X5,
                MainActivity.GRID_MODE_4X4,
                MainActivity.GRID_MODE_3X3,
                MainActivity.GRID_MODE_2X2,
                MainActivity.GRID_MODE_16X9
        };
        String[] labels = new String[modes.length];
        int cur = prefs().getInt(PREF_KEY_GRID_MODE, MainActivity.GRID_MODE_4X5);
        int curIdx = 0;
        for (int i = 0; i < modes.length; i++) {
            labels[i] = getGridModeLabel(modes[i]);
            if (modes[i] == cur) curIdx = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("Desktop grid")
                .setSingleChoiceItems(labels, curIdx, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        prefs().edit().putInt(PREF_KEY_GRID_MODE, modes[which]).apply();
                        resultData.putExtra(RESULT_RELOAD_GRID, true);
                        setResult(RESULT_OK, resultData);
                        dialog.dismiss();
                        renderCurrentScreen(false);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showGesturePickerDialog(String title, final String key, int defVal) {
        final String[] labels = new String[]{
                "Off", "Notification Shade", "Open Search",
                "Open App Drawer", "Switch Focus Mode", "Open Widgets", "Home Settings"
        };
        int cur = Math.max(0, Math.min(labels.length - 1, prefs().getInt(key, defVal)));
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(labels, cur, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        prefs().edit().putInt(key, which).apply();
                        dialog.dismiss();
                        renderCurrentScreen(false);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmClearHome() {
        new AlertDialog.Builder(this)
                .setTitle("Clear home screen?")
                .setMessage("This removes desktop icons and widgets on your current Focus mode profile. Installed apps remain in the drawer.")
                .setPositiveButton("Clear", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        resultData.putExtra(RESULT_CLEAR_HOME, true);
                        setResult(RESULT_OK, resultData);
                        Toast.makeText(HomeSettingsActivity.this, "Home screen will clear on return", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String getGridModeLabel(int mode) {
        if (mode == MainActivity.GRID_MODE_5X5) return "5 × 5 (Pixel Expressive)";
        if (mode == MainActivity.GRID_MODE_4X4) return "4 × 4 (Balanced)";
        if (mode == MainActivity.GRID_MODE_3X3) return "3 × 3 (Classic)";
        if (mode == MainActivity.GRID_MODE_2X2) return "2 × 2 (Large Accessibility)";
        if (mode == MainActivity.GRID_MODE_16X9) return "9 × 16 (Dense Canvas)";
        return "4 × 5 (Pixel Standard)";
    }

    private String getGestureLabel(int action) {
        if (action == 1) return "Notification Shade";
        if (action == 2) return "Open Search";
        if (action == 3) return "Open App Drawer";
        if (action == 4) return "Switch Focus Mode";
        if (action == 5) return "Open Widgets";
        if (action == 6) return "Home Settings";
        return "Off";
    }

    private String resolveAppLabel(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (Throwable ignored) {
            return pkg;
        }
    }

    private boolean isDefaultHome() {
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            return ri != null && ri.activityInfo != null && getPackageName().equals(ri.activityInfo.packageName);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void requestDefaultHomeRole() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                Object rm = getSystemService("role");
                if (rm != null) {
                    Method isHeld = rm.getClass().getMethod("isRoleHeld", String.class);
                    Object held = isHeld.invoke(rm, "android.app.role.HOME");
                    if (Boolean.FALSE.equals(held)) {
                        Method createReq = rm.getClass().getMethod("createRequestRoleIntent", String.class);
                        Intent req = (Intent) createReq.invoke(rm, "android.app.role.HOME");
                        if (req != null) {
                            startActivityForResult(req, REQUEST_DEFAULT_HOME);
                            return;
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        try {
            startActivityForResult(new Intent(Settings.ACTION_HOME_SETTINGS), REQUEST_DEFAULT_HOME);
        } catch (Throwable ignored) {}
    }

    private int dp(int v) {
        return Math.round(v * density);
    }
}
