package com.custom.pixellauncher;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.SearchManager;
import android.app.WallpaperColors;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.os.UserHandle;
import android.provider.CalendarContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.DragEvent;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Filter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.CompoundButton;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

public class MainActivity extends Activity {

    private static final String PREFS_NAME = "PixelLauncherPrefs";
    private static final String KEY_PAGES_JSON = "home_pages_json";
    private static final String KEY_PAGE_WIDGETS_JSON = "page_widgets_json";
    private static final String PREF_KEY_GRID_MODE = "pref_grid_mode";
    public static final int GRID_MODE_4X5 = 0;  // 4 columns x 5 rows (Standard 60dp icons - Pixel Standard)
    public static final int GRID_MODE_5X5 = 1;  // 5 columns x 5 rows (Medium 54dp icons - Pixel Expressive)
    public static final int GRID_MODE_16X9 = 2; // 9 columns x 16 rows (Compact 36dp icons - Ultra Dense)
    public static final int GRID_MODE_2X2 = 3;  // 2 columns x 2 rows (Large Accessibility / Minimalist)
    public static final int GRID_MODE_3X3 = 4;  // 3 columns x 3 rows (Spacious Classic)
    public static final int GRID_MODE_4X4 = 5;  // 4 columns x 4 rows (Balanced Pixel)
    private int currentGridMode = GRID_MODE_4X5;

    private int getGridColumns() {
        if (currentGridMode == GRID_MODE_16X9) return 9;
        if (currentGridMode == GRID_MODE_5X5) return 5;
        if (currentGridMode == GRID_MODE_2X2) return 2;
        if (currentGridMode == GRID_MODE_3X3) return 3;
        return 4;
    }

    private int getGridRows() {
        if (currentGridMode == GRID_MODE_16X9) return 16;
        if (currentGridMode == GRID_MODE_2X2) return 2;
        if (currentGridMode == GRID_MODE_3X3) return 3;
        if (currentGridMode == GRID_MODE_4X4) return 4;
        return 5;
    }

    private int getPageSlots() {
        return getGridColumns() * getGridRows();
    }

    private List<LauncherItem> createEmptyPage() {
        int slots = getPageSlots();
        List<LauncherItem> page = new ArrayList<>(slots);
        for (int i = 0; i < slots; i++) {
            page.add(null);
        }
        return page;
    }

    private boolean isPageEmpty(List<LauncherItem> page) {
        if (page == null || page.isEmpty()) return true;
        for (LauncherItem item : page) {
            if (item != null) return false;
        }
        return true;
    }

    private boolean isPageEmpty(int pageIdx) {
        if (pageIdx < 0 || pageIdx >= pages.size()) return true;
        List<LauncherItem> page = pages.get(pageIdx);
        if (page != null) {
            for (LauncherItem item : page) {
                if (item != null) return false;
            }
        }
        List<PlacedWidget> widgets = getPlacedWidgetsForPage(pageIdx);
        if (widgets != null && !widgets.isEmpty()) {
            for (PlacedWidget w : widgets) {
                try {
                    for (int cid : w.stackIds) {
                        if (appWidgetManager != null && appWidgetManager.getAppWidgetInfo(cid) != null) {
                            return false;
                        }
                    }
                } catch (Exception ignored) {}
            }
        }
        if (isAtAGlanceVisible() && getAtAGlancePage() == pageIdx) return false;
        return true;
    }

    private void shiftWidgetPagesDown(int removedPageIdx) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String json = prefs.getString(KEY_PAGE_WIDGETS_JSON, null);
        if (json != null) {
            try {
                JSONArray arr = new JSONArray(json);
                JSONArray newArr = new JSONArray();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    int p = obj.optInt("page", -1);
                    int id = obj.optInt("id", -1);
                    if (p == removedPageIdx) {
                        try {
                            if (appWidgetHost != null) {
                                JSONArray sArr = obj.optJSONArray("stackIds");
                                if (sArr != null && sArr.length() > 0) {
                                    for (int s = 0; s < sArr.length(); s++) {
                                        appWidgetHost.deleteAppWidgetId(sArr.optInt(s, -1));
                                    }
                                } else {
                                    appWidgetHost.deleteAppWidgetId(id);
                                }
                            }
                        } catch (Exception ignored) {}
                    } else if (p > removedPageIdx) {
                        obj.put("page", p - 1);
                        newArr.put(obj);
                    } else {
                        newArr.put(obj);
                    }
                }
                prefs.edit().putString(KEY_PAGE_WIDGETS_JSON, newArr.toString()).apply();
            } catch (Exception ignored) {}
        }
        int glancePage = getAtAGlancePage();
        if (glancePage == removedPageIdx) {
            prefs.edit().putInt(PREF_KEY_AT_A_GLANCE_PAGE, Math.max(0, removedPageIdx - 1)).apply();
        } else if (glancePage > removedPageIdx) {
            prefs.edit().putInt(PREF_KEY_AT_A_GLANCE_PAGE, glancePage - 1).apply();
        }
    }

    private static class PlacedWidget {
        int id;
        final List<Integer> stackIds = new ArrayList<>();
        int activeStackIdx = 0;
        int page;
        int col;
        int row;
        int spanCols;
        int spanRows;

        int getActiveId() {
            if (stackIds.isEmpty()) return id;
            int idx = Math.max(0, Math.min(stackIds.size() - 1, activeStackIdx));
            return stackIds.get(idx);
        }
    }

    private static class WidgetDragTag {
        PlacedWidget pw;
        String label;
        WidgetDragTag(PlacedWidget pw, String label) {
            this.pw = pw;
            this.label = label;
        }
    }

    private int findFirstEmptySlot(int pageIdx) {
        if (pageIdx < 0 || pageIdx >= pages.size()) return -1;
        List<LauncherItem> list = pages.get(pageIdx);
        int cols = getGridColumns();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == null) {
                int col = i % cols;
                int row = i / cols;
                if (!isCellOccupiedByOverlay(pageIdx, col, row, -1, false)) {
                    return i;
                }
            }
        }
        return -1;
    }

    private int findFirstEmptySlotInList(List<LauncherItem> list) {
        if (list == null) return -1;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == null) return i;
        }
        return -1;
    }

    private View rootLayout;
    private View homeScreen;
    private View drawerBackdropScrim;
    private FrameLayout appDrawer;
    private LinearLayout drawerSearchOverlayHeader;
    private View drawerDragHandle;
    private View drawerSearchBar;
    private FrameLayout drawerGoogleWidgetContainer;
    private AppWidgetHostView drawerSearchWidgetHostView;
    private ImageView ivDrawerSearchIcon;
    private ImageView btnCloseDrawer;
    private ListView lvApps;
    private DrawerListAdapter drawerListAdapter;
    private DrawerFastScrollbarView drawerScrollbar;
    private EditText etDrawerSearch;
    private TextView tvDate;
    private boolean isDrawerVisiblyOpenForBars = false;
    private int currentStatusBarTopPx = 0;

    private SmoothHomePager hsvHomePages;
    private LinearLayout llHomePages;
    private LinearLayout layoutPageDots;

    private final List<List<LauncherItem>> pages = new ArrayList<>();
    private final List<GridView> pageGridViews = new ArrayList<>();
    private final List<HomeItemAdapter> pageAdapters = new ArrayList<>();
    private final List<FrameLayout> pageGridOverlays = new ArrayList<>();
    private final List<View> pageGhostPreviews = new ArrayList<>();
    private final Map<Integer, View> pageGlanceViews = new HashMap<>();
    private final Map<Integer, List<View>> pageWidgetWrappers = new HashMap<>();
    private int currentPage = 0;

    private static final String KEY_DOCK_JSON = "dock_apps_json";
    private final List<AppInfo> dockApps = new ArrayList<>(5);
    private final AppInfo[] dockSuggestedApps = new AppInfo[5];
    private final FrameLayout[] dockSlots = new FrameLayout[5];
    private final ImageView[] dockIcons = new ImageView[5];
    private final View[] dockDots = new View[5];

    private static final int APPWIDGET_HOST_ID = 2048;
    private static final int REQUEST_BIND_APPWIDGET = 7777;
    private static final int REQUEST_BIND_CUSTOM_APPWIDGET = 7778;
    private static final int REQUEST_BIND_DRAWER_APPWIDGET = 7779;
    private static final int REQUEST_LAUNCH_LENS = 7780;
    private static final int REQUEST_PICK_APPWIDGET = 102;
    private static final int REQUEST_CREATE_APPWIDGET = 103;
    private static final int REQUEST_COARSE_LOCATION = 1104;
    private static final int REQUEST_READ_CALENDAR = 1105;
    private static final int REQUEST_READ_CONTACTS = 1106;
    private static final int REQUEST_PRIVATE_AUTH = 1107;
    private static final int REQUEST_BACKUP_EXPORT = 1108;
    private static final int REQUEST_BACKUP_IMPORT = 1109;
    private static final int REQUEST_FEED_GOOGLE_SIGNIN = 1110;
    private static final int REQUEST_HOME_SETTINGS = 1111;
    private static final int REQUEST_APP_LOCK_AUTH = 1112;

    // v5 Prototype Preferences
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

    public static final int PAGE_TRANS_DEFAULT = 0;
    public static final int PAGE_TRANS_DEPTH = 1;
    public static final int PAGE_TRANS_CARD_STACK = 2;
    public static final int PAGE_TRANS_ACCORDION = 3;

    private static final int GESTURE_ACTION_NONE = 0;
    private static final int GESTURE_ACTION_NOTIF_SHADE = 1;
    private static final int GESTURE_ACTION_OPEN_SEARCH = 2;
    private static final int GESTURE_ACTION_APP_DRAWER = 3;
    private static final int GESTURE_ACTION_FOCUS_CYCLE = 4;
    private static final int GESTURE_ACTION_WIDGET_PICKER = 5;
    private static final int GESTURE_ACTION_HOME_SETTINGS = 6;
    private static final int GESTURE_ACTION_COUNT = 7;

    // Profile Tabs, Notification Dots, At a Glance Engine, Discover Feed, & Widget Stacks state
    private AtAGlanceEngine atAGlanceEngine;
    private PixelFeedController pixelFeedController;
    private FrameLayout pixelFeedOverlay;
    private boolean isDiscoverFeedOpen = false;
    private UiMotion.SpringHandle discoverFeedSpring;
    private float lastDiscoverDragPx = -1f;
    private boolean isDiscoverVisiblyOpenForBars = false;
    private LinearLayout llDrawerProfileTabs;
    private TextView btnTabPersonal;
    private TextView btnTabWork;
    private LinearLayout llWorkProfileBanner;
    private TextView tvWorkProfileStatus;
    private TextView btnToggleWorkPause;
    private int activeDrawerTab = ProfileHelper.TAB_PERSONAL;
    private boolean isPrivateVaultUnlocked = false;
    private View vDrawerPredictionsDivider;
    private FrameLayout drawerPrivateFooterRoot;
    private LinearLayout drawerPrivateCard;
    private FrameLayout btnPrivateAdd;
    private FrameLayout btnPrivateSettings;
    private LinearLayout btnPrivateToggle;
    private ImageView ivPrivateLockIcon;
    private TextView tvPrivateToggleLabel;
    private View vPrivateDivider;
    private LinearLayout llPrivateAppsBody;
    private android.animation.ValueAnimator privateCardAnimator;
    private Runnable privateUnlockPollRunnable;
    private Runnable pendingAppLockSuccessCallback;
    private final Set<String> sessionUnlockedAppPackages = new HashSet<>();
    private View.OnLayoutChangeListener privateExpandScrollListener;
    private BroadcastReceiver screenOffLockReceiver;
    private boolean isScreenOffLockRegistered = false;
    private BroadcastReceiver profileStateReceiver;
    private boolean isProfileStateReceiverRegistered = false;
    private HorizontalScrollView hsvDrawerCategories;
    private LinearLayout llDrawerCategories;
    private HorizontalScrollView hsvDrawerFolders;
    private LinearLayout llDrawerFolders;
    private int activeDrawerCategory = ProfileHelper.CAT_ALL;
    private ScaleGestureDetector workspaceScaleDetector;
    private int pendingStackTargetWidgetId = -1;
    private LauncherItem touchedSwipeUpItem = null;
    private View touchedSwipeUpView = null;
    private FolderInfo touchedCoverFolder = null;
    private int touchedSwipePageIdx = -1;
    private int touchedSwipePosIdx = -1;
    private boolean swipeUpActionTriggered = false;
    private Boolean lastAppliedDrawerBottomOrder = null;
    private final List<AppInfo> allLoadedApps = new ArrayList<>();
    private final List<AppInfo> personalAppsList = new ArrayList<>();
    private final List<AppInfo> workAppsList = new ArrayList<>();
    private final List<AppInfo> privateAppsList = new ArrayList<>();
    private UserHandle detectedWorkProfile = null;
    private final List<String> pendingAutoAddPackages = new ArrayList<>();
    private long lastHomeEmptyTapTimeMs = 0L;
    private float lastHomeEmptyTapX = 0f;
    private float lastHomeEmptyTapY = 0f;
    private boolean swipeDownGestureTriggered = false;
    private View activeWidgetResizeOverlay = null;
    private View activeWidgetResizeFrame = null;
    private View activeWidgetResizeActionBar = null;
    private int resizingWidgetId = -1;
    private final PixelNotificationListener.Listener notificationUpdateListener = new PixelNotificationListener.Listener() {
        @Override
        public void onNotificationsUpdated() {
            onNotificationsDataChanged();
        }
    };
    private static final String PREF_KEY_WEATHER_LOC_PROMPTED = "pref_weather_loc_prompted";
    private static final String PREF_KEY_DATA_SAVER_PROMPTED = "pref_weather_data_saver_prompted";
    private LiveWeatherController liveWeatherController;
    private DisplayManager.DisplayListener displayListener;
    private LinearLayout llDrawerHeaderOverlay;
    private TextView tvDrawerPredictionsHeader;
    private LinearLayout llDrawerPredictions;
    private TextView tvDrawerAllAppsHeader;
    private TextView tvDrawerTypeaheadHint;
    private ScrollView svDrawerSearchResults;
    private LinearLayout llDrawerSearchResultsContent;
    private ImageView btnDrawerGemini;
    private ImageView btnDrawerMic;
    private ImageView btnDrawerLens;
    private int drawerHeaderHeightPx = 0;
    private int drawerSearchSeq = 0;
    private Runnable pendingWebSuggestRunnable;
    private String lastDrawerSearchQuery = "";
    private final List<String> lastDrawerSuggestions = new ArrayList<>();
    private ValueAnimator drawerSearchMarginAnimator;
    private UiMotion.ScrollCondenseController drawerSearchCondenseController;
    private LiquidGlassEngine.LiveRegionBackdrop drawerSearchLiveBackdrop;
    private int lastDrawerScrollFirstPos = 0;
    private int lastDrawerScrollTopPx = 0;
    private int lastDrawerScrollDyAccum = 0;
    private static final String PREF_KEY_APP_LAUNCH_HISTORY = "pref_app_launch_history";
    private static final String PREF_GOOGLE_WIDGET_ID = "google_search_widget_id";
    private static final String PREF_DRAWER_GOOGLE_WIDGET_ID = "drawer_google_search_widget_id";
    private static final String PREF_KEY_DRAWER_USE_GOOGLE_WIDGET = "pref_drawer_use_google_widget";

    private static final int SPECIAL_ITEM_NONE = 0;
    private static final int SPECIAL_ITEM_SEARCH_BAR = 1;
    private static final int SPECIAL_ITEM_CALENDAR = 2;
    private static final int SPECIAL_ITEM_WIDGET = 3;
    private int draggedSpecialItem = SPECIAL_ITEM_NONE;
    private int draggedWidgetId = -1;
    private int draggedWidgetSourcePage = -1;
    private int draggedWidgetSpanCols = 2;
    private int draggedWidgetSpanRows = 2;
    private String draggedWidgetLabel = "";
    private static final int DRAG_SOURCE_DOCK = -2;

    private static final String PREF_KEY_SHOW_SEARCH_BAR = "pref_show_search_bar";
    private static final String PREF_KEY_SHOW_AT_A_GLANCE = "pref_show_at_a_glance";
    private static final String PREF_KEY_SEARCH_POS_TOP = "pref_search_bar_pos_top";
    private static final String PREF_KEY_AT_A_GLANCE_PAGE = "pref_at_a_glance_page";
    private static final String PREF_KEY_AT_A_GLANCE_ROW = "pref_at_a_glance_row";
    private static final String PREF_KEY_AT_A_GLANCE_COL = "pref_at_a_glance_col";
    private static final String PREF_KEY_V206_MIGRATED = "pref_v206_migrated_grid";
    private static final String PREF_KEY_V303_COMPACT_GLANCE_MIGRATED = "pref_v303_compact_glance_migrated";

    private android.graphics.Bitmap widgetDragSnapshotBmp = null;
    private AppWidgetProviderInfo pendingPickerWidgetInfo = null;
    private int pendingPickerWidgetDropPage = -1;
    private int pendingPickerWidgetDropCol = 0;
    private int pendingPickerWidgetDropRow = 0;
    private boolean hasPendingPickerDropSpot = false;

    private FloatingGlassPopup activeHoldPopup = null;
    private int lastHomeCellHeightPx = 0;

    private static final long LONG_PRESS_EMPTY_HOLD_MS = 440L;
    private static final long LONG_PRESS_ICON_HOLD_MS = 380L;
    private static final long LONG_PRESS_DRAWER_HOLD_MS = 380L;
    private static final long LONG_PRESS_SPECIAL_HOLD_MS = 480L;
    private static final long LONG_PRESS_WIDGET_HOLD_MS = 460L;
    private static final float DRAG_MOVE_THRESHOLD_ICON_DP = 18f;
    private static final float DRAG_MOVE_THRESHOLD_SPECIAL_DP = 30f;
    private static final float EDGE_SCROLL_MARGIN_DP = 28f;
    private static final long EDGE_SCROLL_HOLD_MS = 620L;
    private static final long EDGE_SCROLL_COOLDOWN_MS = 700L;
    private static final long NEW_PAGE_EDGE_COOLDOWN_MS = 1200L;

    private Runnable searchBarLongPressRunnable = null;
    private Runnable atAGlanceLongPressRunnable = null;
    private Runnable widgetLongPressRunnable = null;
    private Runnable emptyHomeLongPressRunnable = null;
    private Runnable pendingDragHoldRunnable = null;
    private float touchDownRawX = 0f;
    private float touchDownRawY = 0f;
    private long touchDownTimeMs = 0L;
    private int touchDownSeq = 0;
    private boolean touchMovedBeyondStillSlop = false;
    private boolean touchMovedBeyondTapSlop = false;
    private long lastSwipeEndTimeMs = 0L;
    private boolean isMultiTouchGesture = false;
    private boolean isPrimaryPointerDown = false;
    private int longPressTouchSlopPx = 14;
    private int tapMoveSlopPx = 21;
    private AppWidgetManager appWidgetManager;
    private AppWidgetHost appWidgetHost;
    private AppWidgetHostView searchWidgetHostView;

    private AppAdapter appAdapter;
    private final List<AppInfo> appList = new ArrayList<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private AppDrawerController drawerController;

    // Navigation bar insets & bottom dock
    private LinearLayout bottomDockContainer;
    private int currentNavBarHeight = 0;
    private int currentSysGestureEdgePx = 0;
    private float lastDrawerOpenFraction = 0f;
    private boolean isEdgeExclusionSuspendedForDrawer = false;
    private boolean pendingDrawerCollapseOnStop = false;
    private FloatingGlassPopup pendingFolderLaunchPopup = null;
    private LaunchTransitionView launchTransitionView;
    private static final long WARM_LAUNCH_WINDOW_MS = 30L * 60L * 1000L;
    private final Map<String, Long> recentlyLaunchedPackages = new HashMap<>();

    // Touch & Drag state (Lawnchair DragLayer)
    private FrameLayout dragOverlay;
    private ImageView ivFloatingDrag;
    private LinearLayout llDropTargetsBar;
    private LinearLayout dropTargetRemove;
    private LinearLayout dropTargetUninstall;
    private static final int DROP_ZONE_NONE = 0;
    private static final int DROP_ZONE_REMOVE = 1;
    private static final int DROP_ZONE_UNINSTALL = 2;
    private int activeDropZone = DROP_ZONE_NONE;
    private boolean isDragActive = false;
    private boolean dragMoved = false;
    private boolean dragStartedFromDrawer = false;
    private FloatingGlassPopup pendingFolderDragPopup = null;
    private View pendingFolderDragDialogView = null;
    private FolderInfo pendingDragFolder = null;
    private int pendingDragFolderPage = -1;
    private int pendingDragFolderItemIdx = -1;
    private int pendingDragFolderAppPos = -1;
    private float lastTouchRawX = 0f;
    private float lastTouchRawY = 0f;
    private float dragStartX = 0f;
    private float dragStartY = 0f;
    private LauncherItem draggedItem = null;
    private int dragSourcePage = -1;
    private int dragSourcePosition = -1;
    private View dragSourceView = null;
    private View currentHoverView = null;
    private long lastEdgeScrollTime = 0L;
    private long edgeHoldStartTime = 0L;
    private int pendingEdgeDirection = 0;
    private static final long REORDER_DWELL_DELAY_MS = 280L;
    private static final long REORDER_COOLDOWN_MS = 380L;
    private static final float FOLDER_CORE_MAX_RATIO = 0.42f;
    private boolean isLiveReorderActive = false;
    private int liveReorderPage = -1;
    private int liveReorderVacatedSlot = -1;
    private int pendingReorderTargetPos = -1;
    private long lastLiveReorderTimeMs = 0L;
    private Runnable pendingReorderRunnable = null;
    private List<List<LauncherItem>> preReorderPagesSnapshot = null;

    // Android 17 Customization Panel & Drag Window Mode
    private FrameLayout customizationPanelOverlay;
    private LinearLayout panelCustomizationCard;
    private FloatingGlassPopup panelCustomizationDialog = null;
    private boolean isCustomizationPanelOpeningOrShown = false;
    private final java.util.Set<FloatingGlassPopup> activeGlassPopups =
            Collections.newSetFromMap(new java.util.IdentityHashMap<FloatingGlassPopup, Boolean>());
    private LinearLayout llWallpaperCards;
    private View cardWallpaperCurrent;
    private ImageView ivWallpaperThumbCurrent;
    private View cardWallpaperTheme1;
    private ImageView ivWallpaperThumb1;
    private View cardWallpaperTheme2;
    private ImageView ivWallpaperThumb2;
    private View cardWallpaperTheme3;
    private ImageView ivWallpaperThumb3;
    private final List<View> extraWallpaperCards = new ArrayList<>();
    private int wallpaperPreviewGeneration = 0;
    private LinearLayout rowActionWallpaper;
    private LinearLayout rowActionWidgets;
    private LinearLayout rowActionApps;
    private LinearLayout rowActionSettings;

    private View dragBlurOverlay;
    private HorizontalScrollView hsvDragPageChips;
    private LinearLayout llDragPageChips;
    private final List<TextView> dragChipViews = new ArrayList<>();
    private TextView dragChipDotsView;
    private final List<TextView> pageCardBadges = new ArrayList<>();
    private final List<FrameLayout> pageContainers = new ArrayList<>();
    private boolean isWindowModeActive = false;
    private float windowScaleX = 0.94f;
    private float windowScaleY = 0.94f;
    private float lastDragTouchX = 0f;
    private Object onBackInvokedCallbackProxy = null;

    // Android 17 Grouped Widgets state
    private TextView tvBatteryDeviceName;
    private TextView tvBatteryStatus;
    private TextView tvBatteryPct;
    private ImageView ivBatteryBolt;
    private boolean isBatteryReceiverRegistered = false;

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);

            int pct = (int) ((level / (float) scale) * 100);
            boolean isCharging = (status == BatteryManager.BATTERY_STATUS_CHARGING ||
                                  status == BatteryManager.BATTERY_STATUS_FULL);

            if (tvBatteryPct != null) tvBatteryPct.setText(pct + "%");
            if (tvBatteryStatus != null) tvBatteryStatus.setText(isCharging ? "Charging" : "In use");
            if (ivBatteryBolt != null) ivBatteryBolt.setVisibility(isCharging ? View.VISIBLE : View.GONE);
        }
    };

    // Live package install/update/uninstall sync state
    private final ExecutorService appLoaderExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService searchSuggestExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService themedIconExecutor = Executors.newSingleThreadExecutor();
    private final AtomicInteger appLoadSeq = new AtomicInteger(0);
    private final AtomicInteger themedBuildSeq = new AtomicInteger(0);
    private final LruCache<String, AppInfo> appInfoCache = new LruCache<>(256);
    private volatile boolean loadedThemedIconsNight = false;
    private volatile int loadedThemedIconsShape = IconNormalizer.SHAPE_CIRCLE;
    private volatile int loadedThemedIconsSeed = 0;
    private volatile String loadedAppsSignature = "";
    private WallpaperManager.OnColorsChangedListener wallpaperColorsListener = null;
    private boolean hasLoadedInitialWorkspace = false;
    private Runnable pendingAppRefreshRunnable = null;
    private boolean isPackageReceiverRegistered = false;
    private LauncherApps launcherAppsService = null;
    private LauncherApps.Callback launcherAppsCallback = null;

    private final BroadcastReceiver packageChangeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (Intent.ACTION_PACKAGE_REMOVED.equals(action)
                    && intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) {
                return;
            }
            if ((Intent.ACTION_PACKAGE_REMOVED.equals(action) || Intent.ACTION_PACKAGE_FULLY_REMOVED.equals(action))
                    && intent.getData() != null) {
                recentlyLaunchedPackages.remove(intent.getData().getSchemeSpecificPart());
            }
            scheduleInstalledAppsRefresh(false, 180L);
        }
    };

    // Helper ArrayList to avoid typing issues
    private static class ListHelper {
        static List<HomeItemAdapter> newAdapterList() {
            return new ArrayList<>();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window w = getWindow();
        w.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);

        w.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        );

        setContentView(R.layout.activity_launcher);
        applyOneTimePixelParityDefaults();
        longPressTouchSlopPx = Math.max(8, ViewConfiguration.get(this).getScaledTouchSlop());
        tapMoveSlopPx = Math.max(longPressTouchSlopPx, Math.round(12f * getResources().getDisplayMetrics().density));

        appWidgetManager = AppWidgetManager.getInstance(this);
        appWidgetHost = new AppWidgetHost(this, APPWIDGET_HOST_ID);
        try {
            appWidgetHost.startListening();
        } catch (Exception ignored) {}

        currentGridMode = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREF_KEY_GRID_MODE, GRID_MODE_4X5);
        applyHomeRotationPreference();
        DisplayRefreshHelper.init(this);
        DisplayRefreshHelper.applyWindowRefreshPreference(this, false);
        displayListener = DisplayRefreshHelper.registerDisplayListener(this, new DisplayRefreshHelper.RefreshChangeListener() {
            @Override
            public void onRefreshRateChanged(float effectiveHz, float maxSupportedHz) {
                applyRefreshAdaptedScrollPhysics();
            }
        });

        initViews();
        LiquidGlassEngine.ensureWallpaperLoadedAsync(this);
        setupWindowInsets();
        setupDrawerController();
        setupAtAGlance();
        setupSearchPill();
        setupDock();
        setupDrawer();
        setupCustomizationPanel();
        setupPixelDiscoverFeed();
        registerPredictiveBackCallback();

        PixelNotificationListener.addListener(notificationUpdateListener);
        PixelNotificationListener.triggerRebindOrRefresh(this);

        atAGlanceEngine = new AtAGlanceEngine(this, new AtAGlanceEngine.Listener() {
            @Override
            public void onGlanceContextChanged() {
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        refreshGlanceDateText();
                    }
                });
            }
        });

        checkFirstRunRolePrompt();

        FocusModeHelper.ensureSchemaUpgraded(this);
        registerPackageListeners();
        registerWallpaperColorsListener();
        loadInstalledApps(false);

        liveWeatherController = new LiveWeatherController(this, new LiveWeatherController.Listener() {
            @Override
            public void onWeatherUpdated() {
                refreshGlanceDateText();
            }
        });
        liveWeatherController.refreshIfNeeded(true);
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                maybeRequestWeatherLocationPermission();
            }
        }, 700L);
        AppUpdater.cleanupStaleCache(this);
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                AppUpdater.checkIfDue(MainActivity.this);
            }
        }, 4500L);
    }

    private void maybeRequestWeatherLocationPermission() {
        if (liveWeatherController == null) {
            return;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (!liveWeatherController.hasLocationPermission()
                && !prefs.getBoolean(PREF_KEY_WEATHER_LOC_PROMPTED, false)) {
            prefs.edit().putBoolean(PREF_KEY_WEATHER_LOC_PROMPTED, true).apply();
            try {
                requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, REQUEST_COARSE_LOCATION);
                return;
            } catch (Exception ignored) {}
        }
        maybePromptBackgroundDataExemption();
    }

    private void maybePromptBackgroundDataExemption() {
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed() || liveWeatherController == null) {
                    return;
                }
                if (!liveWeatherController.isNetworkPolicyLikelyBlocked()) {
                    return;
                }
                SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                if (prefs.getBoolean(PREF_KEY_DATA_SAVER_PROMPTED, false)) {
                    return;
                }
                prefs.edit().putBoolean(PREF_KEY_DATA_SAVER_PROMPTED, true).apply();
                try {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("Allow Wi-Fi & Mobile Data")
                            .setMessage("Android is blocking network access for LW Launcher. Turn on Allow network access, Wi-Fi data, Mobile data, and Background data in App Data Usage settings for live At a Glance weather.")
                            .setPositiveButton("Open Settings", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    LiveWeatherController.openAppNetworkSettings(MainActivity.this);
                                }
                            })
                            .setNegativeButton("Not now", null)
                            .show();
                } catch (Exception ignored) {}
            }
        }, 3500L);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_COARSE_LOCATION && liveWeatherController != null) {
            if (grantResults != null && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                liveWeatherController.refreshIfNeeded(true);
            }
            maybePromptBackgroundDataExemption();
        } else if (requestCode == REQUEST_READ_CALENDAR) {
            boolean granted = (grantResults != null && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED);
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_GLANCE_CALENDAR, granted).apply();
            refreshGlanceDateText();
            if (!granted) {
                Toast.makeText(this, "Calendar permission denied", Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQUEST_READ_CONTACTS) {
            boolean granted = (grantResults != null && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED);
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_SEARCH_CONTACTS, granted).apply();
            if (!granted) {
                Toast.makeText(this, "Contacts permission denied", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void initViews() {
        rootLayout = findViewById(R.id.root_layout);
        homeScreen = findViewById(R.id.home_screen);
        drawerBackdropScrim = findViewById(R.id.drawer_backdrop_scrim);
        appDrawer = findViewById(R.id.app_drawer);
        drawerSearchOverlayHeader = findViewById(R.id.drawer_search_overlay_header);
        drawerDragHandle = findViewById(R.id.drawer_drag_handle);
        if (drawerSearchOverlayHeader != null) {
            drawerSearchOverlayHeader.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b,
                                           int ol, int ot, int or, int ob) {
                    if ((b - t) != (ob - ot)) {
                        syncDrawerListInsetsForFloatingHeader();
                    }
                }
            });
        }
        drawerSearchBar = findViewById(R.id.drawer_search_bar);
        drawerGoogleWidgetContainer = findViewById(R.id.drawer_google_widget_container);
        ivDrawerSearchIcon = findViewById(R.id.iv_drawer_search_icon);
        tvDrawerTypeaheadHint = findViewById(R.id.tv_drawer_typeahead_hint);
        svDrawerSearchResults = findViewById(R.id.sv_drawer_search_results);
        llDrawerSearchResultsContent = findViewById(R.id.ll_drawer_search_results_content);
        btnDrawerGemini = findViewById(R.id.btn_drawer_gemini);
        btnDrawerMic = findViewById(R.id.btn_drawer_mic);
        btnDrawerLens = findViewById(R.id.btn_drawer_lens);
        btnCloseDrawer = findViewById(R.id.btn_close_drawer);
        lvApps = findViewById(R.id.lv_apps);
        LayoutInflater drawerInflater = LayoutInflater.from(this);
        llDrawerHeaderOverlay = (LinearLayout) drawerInflater.inflate(R.layout.drawer_header, lvApps, false);
        lvApps.addHeaderView(llDrawerHeaderOverlay, null, false);
        drawerPrivateFooterRoot = (FrameLayout) drawerInflater.inflate(R.layout.drawer_private_footer, lvApps, false);
        lvApps.addFooterView(drawerPrivateFooterRoot, null, false);

        tvDrawerPredictionsHeader = llDrawerHeaderOverlay.findViewById(R.id.tv_drawer_predictions_header);
        llDrawerProfileTabs = llDrawerHeaderOverlay.findViewById(R.id.ll_drawer_profile_tabs);
        btnTabPersonal = llDrawerHeaderOverlay.findViewById(R.id.btn_tab_personal);
        btnTabWork = llDrawerHeaderOverlay.findViewById(R.id.btn_tab_work);
        llWorkProfileBanner = llDrawerHeaderOverlay.findViewById(R.id.ll_work_profile_banner);
        tvWorkProfileStatus = llDrawerHeaderOverlay.findViewById(R.id.tv_work_profile_status);
        btnToggleWorkPause = llDrawerHeaderOverlay.findViewById(R.id.btn_toggle_work_pause);
        hsvDrawerCategories = llDrawerHeaderOverlay.findViewById(R.id.hsv_drawer_categories);
        llDrawerCategories = llDrawerHeaderOverlay.findViewById(R.id.ll_drawer_categories);
        hsvDrawerFolders = llDrawerHeaderOverlay.findViewById(R.id.hsv_drawer_folders);
        llDrawerFolders = llDrawerHeaderOverlay.findViewById(R.id.ll_drawer_folders);
        llDrawerPredictions = llDrawerHeaderOverlay.findViewById(R.id.ll_drawer_predictions);
        vDrawerPredictionsDivider = llDrawerHeaderOverlay.findViewById(R.id.v_drawer_predictions_divider);
        tvDrawerAllAppsHeader = llDrawerHeaderOverlay.findViewById(R.id.tv_drawer_all_apps_header);

        drawerPrivateCard = drawerPrivateFooterRoot.findViewById(R.id.drawer_private_card);
        btnPrivateAdd = drawerPrivateFooterRoot.findViewById(R.id.btn_private_add);
        btnPrivateSettings = drawerPrivateFooterRoot.findViewById(R.id.btn_private_settings);
        btnPrivateToggle = drawerPrivateFooterRoot.findViewById(R.id.btn_private_toggle);
        ivPrivateLockIcon = drawerPrivateFooterRoot.findViewById(R.id.iv_private_lock_icon);
        tvPrivateToggleLabel = drawerPrivateFooterRoot.findViewById(R.id.tv_private_toggle_label);
        vPrivateDivider = drawerPrivateFooterRoot.findViewById(R.id.v_private_divider);
        llPrivateAppsBody = drawerPrivateFooterRoot.findViewById(R.id.ll_private_apps_body);
        setupPrivateSpaceFooterUi();

        workspaceScaleDetector = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            private boolean triggered = false;

            @Override
            public boolean onScaleBegin(ScaleGestureDetector detector) {
                triggered = false;
                return isPinchCustomizeEnabled()
                        && !isDragActive
                        && !isWindowModeActive
                        && !isDiscoverFeedOpen
                        && (drawerController == null || !drawerController.isVisibleOrAnimating());
            }

            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                if (!triggered && detector.getScaleFactor() < 0.85f) {
                    triggered = true;
                    cancelPendingLongPressRunnables();
                    dispatchWorkspaceTouchCancel();
                    showCustomizationPanel();
                    return true;
                }
                return false;
            }
        });
        drawerScrollbar = findViewById(R.id.drawer_scrollbar);
        etDrawerSearch = findViewById(R.id.et_drawer_search);
        tvDate = findViewById(R.id.tv_date);
        applyRefreshAdaptedScrollPhysics();
        applyDrawerLayoutOrder();
        if (Build.VERSION.SDK_INT < 31) {
            LauncherTheme.invalidateWallpaperCache();
        }
        applySystemTheme(getResources().getConfiguration());

        bottomDockContainer = findViewById(R.id.bottom_dock_container);

        dragOverlay = findViewById(R.id.drag_overlay);
        launchTransitionView = findViewById(R.id.launch_transition_view);
        ivFloatingDrag = findViewById(R.id.iv_floating_drag);
        llDropTargetsBar = findViewById(R.id.ll_drop_targets_bar);
        dropTargetRemove = findViewById(R.id.drop_target_remove);
        dropTargetUninstall = findViewById(R.id.drop_target_uninstall);

        hsvHomePages = findViewById(R.id.hsv_home_pages);
        llHomePages = findViewById(R.id.ll_home_pages);
        layoutPageDots = findViewById(R.id.layout_page_dots);

        hsvHomePages.setClipChildren(false);
        hsvHomePages.setClipToPadding(false);
        llHomePages.setClipChildren(false);
        llHomePages.setClipToPadding(false);

        hsvHomePages.setInfiniteScrollEnabled(LawnchairPrefsHelper.isInfiniteScrollEnabled(this));

        hsvHomePages.setPagingMetricsProvider(new SmoothHomePager.PagingMetricsProvider() {
            @Override
            public int getPageWidth() {
                return getScreenWidth();
            }

            @Override
            public int getPageCount() {
                return pages.size();
            }
        });

        hsvHomePages.setOnPageSnapListener(new SmoothHomePager.OnPageSnapListener() {
            @Override
            public void onSnapToPage(int targetPage, float velocityPxPerSec) {
                scrollToPageWithVelocity(targetPage, velocityPxPerSec);
            }
        });

        hsvHomePages.setOnLeftEdgeFeedListener(new SmoothHomePager.OnLeftEdgeFeedListener() {
            @Override
            public boolean isLeftFeedEnabled() {
                return isDiscoverFeedEnabled() && !isDragActive && !isWindowModeActive
                        && activeWidgetResizeOverlay == null && currentPage == 0;
            }

            @Override
            public void onLeftFeedDragProgress(float dragPx) {
                updateDiscoverFeedDragProgress(dragPx);
            }

            @Override
            public void onLeftFeedDragRelease(float velocityX, float dragPx) {
                finishDiscoverFeedDrag(velocityX, dragPx);
            }
        });

        hsvHomePages.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override
            public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                int width = getScreenWidth();
                if (width <= 0 || pages.isEmpty()) return;

                float pageProgress = (float) scrollX / width;
                applyPageScrollEffects(pageProgress);
                updatePageDotsContinuous(pageProgress);
                updateWallpaperParallax(pageProgress);

                if (hsvHomePages.isAnimatingSnap()) {
                    return;
                }
                int activePage = Math.max(0, Math.min(pages.size() - 1, Math.round(pageProgress)));
                if (activePage != currentPage) {
                    currentPage = activePage;
                    updatePageDots(activePage);
                    if (isWindowModeActive) {
                        updateActivePageWindow(activePage);
                    }
                }
            }
        });
    }

    private int getScreenWidth() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        return dm.widthPixels > 0 ? dm.widthPixels : 1080;
    }

    private int getScreenHeight() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        return dm.heightPixels > 0 ? dm.heightPixels : 2400;
    }

    private void setupWindowInsets() {
        if (rootLayout == null) return;

        currentNavBarHeight = getNavigationBarHeight();
        applyNavBarInsets(currentNavBarHeight);

        rootLayout.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int navBarHeight = 0;
                int statusBarTop = 0;
                int gestureEdgePx = 0;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    try {
                        navBarHeight = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
                        statusBarTop = insets.getInsets(WindowInsets.Type.statusBars()).top;
                        android.graphics.Insets sysGesture = insets.getInsets(WindowInsets.Type.systemGestures());
                        gestureEdgePx = Math.max(sysGesture.left, sysGesture.right);
                    } catch (Throwable t) {
                        navBarHeight = insets.getSystemWindowInsetBottom();
                        statusBarTop = insets.getSystemWindowInsetTop();
                    }
                } else {
                    navBarHeight = insets.getSystemWindowInsetBottom();
                    statusBarTop = insets.getSystemWindowInsetTop();
                    try {
                        android.graphics.Insets sysGesture = insets.getSystemGestureInsets();
                        gestureEdgePx = Math.max(sysGesture.left, sysGesture.right);
                    } catch (Throwable ignored) {}
                }

                if (statusBarTop > 0) {
                    currentStatusBarTopPx = statusBarTop;
                    if (homeScreen != null) {
                        float d = getResources().getDisplayMetrics().density;
                        int safeTop = Math.max(statusBarTop, Math.round(40f * d));
                        if (homeScreen.getPaddingTop() != safeTop) {
                            homeScreen.setPadding(
                                    homeScreen.getPaddingLeft(),
                                    safeTop,
                                    homeScreen.getPaddingRight(),
                                    homeScreen.getPaddingBottom()
                            );
                        }
                    }
                    applyDrawerLayoutOrder();
                }

                if (gestureEdgePx > 0) {
                    currentSysGestureEdgePx = gestureEdgePx;
                }
                if (navBarHeight > 0 || currentNavBarHeight != navBarHeight) {
                    currentNavBarHeight = navBarHeight;
                    applyNavBarInsets(currentNavBarHeight);
                }
                updateHomeSystemGestureExclusion();
                return insets;
            }
        });
        rootLayout.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                if ((right - left) != (oldRight - oldLeft) || (bottom - top) != (oldBottom - oldTop)) {
                    updateHomeSystemGestureExclusion();
                }
            }
        });
        rootLayout.requestApplyInsets();
    }

    private void updateHomeSystemGestureExclusion() {
        if (rootLayout == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return;
        int w = rootLayout.getWidth();
        int h = rootLayout.getHeight();
        if (w <= 0 || h <= 0) return;

        boolean drawerOpen = isEdgeExclusionSuspendedForDrawer
                || isDrawerVisiblyOpenForBars
                || (appDrawer != null && appDrawer.getVisibility() == View.VISIBLE && lastDrawerOpenFraction > 0.02f);
        boolean panelOpen = isCustomizationPanelShown();

        if (drawerOpen || panelOpen) {
            rootLayout.setSystemGestureExclusionRects(Collections.<Rect>emptyList());
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        int edgeW = Math.max((int) (44f * density), currentSysGestureEdgePx + (int) (8f * density));
        // Respect Android's 200dp per-edge cap, placed over the primary Home thumb swipe zone
        int maxExclH = Math.min((int) (198f * density), Math.max(1, h - (int) (140f * density)));
        int minTop = (int) (96f * density);
        int maxBottom = Math.max(minTop + 1, h - Math.max(currentNavBarHeight, (int) (48f * density)));
        int top = Math.max(minTop, Math.round(h * 0.54f - maxExclH / 2f));
        int bottom = Math.min(maxBottom, top + maxExclH);
        if (bottom <= top) {
            rootLayout.setSystemGestureExclusionRects(Collections.<Rect>emptyList());
            return;
        }

        rootLayout.setSystemGestureExclusionRects(Arrays.asList(
                new Rect(0, top, edgeW, bottom),
                new Rect(Math.max(0, w - edgeW), top, w, bottom)
        ));
    }

    private int getNavigationBarHeight() {
        int navBarHeight = 0;
        int resourceId = getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        if (resourceId > 0) {
            navBarHeight = getResources().getDimensionPixelSize(resourceId);
        }
        return navBarHeight;
    }

    private void applyRefreshAdaptedScrollPhysics() {
        if (lvApps != null) {
            lvApps.setFriction(DisplayRefreshHelper.getAdaptedScrollFriction());
        }
    }

    private boolean hasDrawerHeaderContent() {
        return (llDrawerPredictions != null && llDrawerPredictions.getChildCount() > 0)
                || (llDrawerProfileTabs != null && llDrawerProfileTabs.getVisibility() == View.VISIBLE)
                || (llWorkProfileBanner != null && llWorkProfileBanner.getVisibility() == View.VISIBLE)
                || (hsvDrawerCategories != null && hsvDrawerCategories.getVisibility() == View.VISIBLE)
                || (hsvDrawerFolders != null && hsvDrawerFolders.getVisibility() == View.VISIBLE)
                || (tvDrawerAllAppsHeader != null && tvDrawerAllAppsHeader.getVisibility() == View.VISIBLE);
    }

    private void measureAndUpdateDrawerHeaderHeight() {
        updateDrawerGridPadding();
    }

    private void updateDrawerGridPadding() {
        syncDrawerListInsetsForFloatingHeader();
    }

    private void applyNavBarInsets(int navBarHeight) {
        final float rawDensity = getResources().getDisplayMetrics().density;
        final int safeBottom = (navBarHeight > 0) ? navBarHeight : 0;

        // Lift bottom dock container above 3-button / gesture navigation bar
        if (bottomDockContainer != null) {
            int sidePad = Math.round(14f * rawDensity);
            bottomDockContainer.setPadding(
                sidePad,
                0,
                sidePad,
                safeBottom + Math.round(10f * rawDensity)
            );
        }
        applyDrawerLayoutOrder();

        updateDrawerGridPadding();
        if (drawerScrollbar != null) {
            drawerScrollbar.setBottomInsetPx(safeBottom + Math.round(18 * rawDensity));
        }

        // Re-adjust grid heights across home pages
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                recalculateHomeGridHeights();
            }
        });
    }

    private void recalculateHomeGridHeights() {
        final int density = (int) getResources().getDisplayMetrics().density;
        for (int i = 0; i < pageGridViews.size() && i < pageAdapters.size(); i++) {
            final GridView gv = pageGridViews.get(i);
            final HomeItemAdapter adapter = pageAdapters.get(i);
            if (gv != null && adapter != null) {
                int gvH = gv.getHeight() - gv.getPaddingTop() - gv.getPaddingBottom();
                int rows = getGridRows();
                int vSpacing = (int) ((currentGridMode == GRID_MODE_16X9 ? 2 : 8) * density);
                int availH = gvH - ((rows - 1) * vSpacing);
                if (availH > 0) {
                    adapter.setCellHeight(availH / rows);
                }
            }
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                renderAllSavedWidgets();
            }
        });
    }

    private int calculateCellHeight() {
        int screenH = getScreenHeight();
        float density = getResources().getDisplayMetrics().density;
        int navH = currentNavBarHeight > 0 ? currentNavBarHeight : getNavigationBarHeight();
        int glanceH = isAtAGlanceVisible() ? (int) (68 * density) : 0;
        int usedH = (int) ((44 + 144 + 16 + 24) * density) + glanceH + navH;
        int availH = screenH - usedH;
        int rows = getGridRows();
        int cellH = availH / rows;
        int minH = (rows > 10) ? (int) (36 * density) : (int) (84 * density);
        if (cellH < minH) {
            cellH = minH;
        }
        return cellH;
    }

    private void setupPagesLayout() {
        llHomePages.removeAllViews();
        pageGridViews.clear();
        pageAdapters.clear();
        pageContainers.clear();
        pageCardBadges.clear();
        pageGridOverlays.clear();
        pageGhostPreviews.clear();
        pageGlanceViews.clear();
        pageWidgetWrappers.clear();

        if (pages.isEmpty()) {
            pages.add(createEmptyPage());
        }

        int width = getScreenWidth();
        final int density = (int) getResources().getDisplayMetrics().density;
        final int estimatedCellH = calculateCellHeight();

        for (int i = 0; i < pages.size(); i++) {
            final int pageIdx = i;

            final FrameLayout pageContainer = new FrameLayout(this);
            LinearLayout.LayoutParams lpContainer = new LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.MATCH_PARENT);
            pageContainer.setLayoutParams(lpContainer);
            pageContainer.setPadding(8 * density, 2 * density, 8 * density, 4 * density);
            pageContainer.setClipToPadding(false);
            pageContainer.setClipChildren(false);

            final LinearLayout pageColumn = new LinearLayout(this);
            pageColumn.setOrientation(LinearLayout.VERTICAL);
            pageColumn.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            pageColumn.setClipChildren(false);
            pageColumn.setClipToPadding(false);

            if (isAtAGlanceVisible() && getAtAGlancePage() == pageIdx) {
                LinearLayout glanceView = createPageGlanceView();
                LinearLayout.LayoutParams lpGlance = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                glanceView.setLayoutParams(lpGlance);
                pageColumn.addView(glanceView);
                pageGlanceViews.put(pageIdx, glanceView);
            }

            final FrameLayout pageGridCanvas = new FrameLayout(this);
            LinearLayout.LayoutParams lpCanvas = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f);
            pageGridCanvas.setLayoutParams(lpCanvas);
            pageGridCanvas.setClipChildren(false);
            pageGridCanvas.setClipToPadding(false);

            final GridView gv = new GridView(this);
            FrameLayout.LayoutParams lpGv = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            gv.setLayoutParams(lpGv);
            gv.setNumColumns(getGridColumns());
            gv.setVerticalSpacing((int) ((currentGridMode == GRID_MODE_16X9 ? 2 : 8) * density));
            gv.setHorizontalSpacing((int) ((currentGridMode == GRID_MODE_16X9 ? 2 : 4) * density));
            gv.setPadding(4 * density, 2 * density, 4 * density, 2 * density);
            gv.setClipToPadding(false);
            gv.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
            gv.setGravity(Gravity.CENTER);
            gv.setSelector(new ColorDrawable(Color.TRANSPARENT));
            gv.setDrawSelectorOnTop(false);
            gv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            gv.setVerticalScrollBarEnabled(false);

            // Prevent GridView from scrolling vertically internally
            gv.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    return event.getActionMasked() == MotionEvent.ACTION_MOVE;
                }
            });

            final HomeItemAdapter adapter = new HomeItemAdapter(this, pages.get(pageIdx), estimatedCellH);
            adapter.setGridDensity(getGridColumns(), getGridRows());
            adapter.setShowNotificationDots(isNotificationDotsEnabled());
            adapter.setUseThemedIcons(isThemedIconsEnabled());
            adapter.setIconScale(getSavedIconScale());
            adapter.setHideLabels(isHideHomeLabelsEnabled());
            adapter.setLabelScale(LawnchairPrefsHelper.getLabelScale(this));
            adapter.setTwoLineLabels(LawnchairPrefsHelper.isTwoLineLabelsEnabled(this));
            adapter.setIconShadow(LawnchairPrefsHelper.isIconShadowEnabled(this));
            gv.setAdapter(adapter);

            final FrameLayout widgetOverlay = new FrameLayout(this);
            widgetOverlay.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            widgetOverlay.setClipChildren(false);
            widgetOverlay.setClipToPadding(false);

            final View ghostPreview = new View(this);
            ghostPreview.setBackgroundResource(R.drawable.drag_card_active_bg);
            ghostPreview.setAlpha(0.75f);
            ghostPreview.setElevation(4f * density);
            ghostPreview.setVisibility(View.GONE);
            ghostPreview.setLayoutParams(new FrameLayout.LayoutParams(0, 0));

            gv.post(new Runnable() {
                @Override
                public void run() {
                    int gvH = gv.getHeight() - gv.getPaddingTop() - gv.getPaddingBottom();
                    int rows = getGridRows();
                    int vSpacing = (int) ((currentGridMode == GRID_MODE_16X9 ? 2 : 8) * density);
                    int availH = gvH - ((rows - 1) * vSpacing);
                    if (availH > 0) {
                        int exactH = availH / rows;
                        lastHomeCellHeightPx = exactH;
                        adapter.setCellHeight(exactH);
                        renderDock();
                    }
                    renderWidgetsForPage(pageIdx);
                }
            });

            pageGridViews.add(gv);
            pageAdapters.add(adapter);
            pageContainers.add(pageContainer);
            pageGridOverlays.add(widgetOverlay);
            pageGhostPreviews.add(ghostPreview);

            gv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
                @Override
                public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                    if (!isGestureTapEligible()) return;
                    if (pageIdx < pageAdapters.size()) {
                        LauncherItem item = pageAdapters.get(pageIdx).getItem(position);
                        if (item != null) {
                            if (item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null) {
                                if (item.folderInfo.coverMode && !item.folderInfo.apps.isEmpty()) {
                                    View iconView = view != null ? view.findViewById(R.id.iv_app_icon) : null;
                                    launchApp(item.folderInfo.apps.get(0), iconView != null ? iconView : view);
                                } else {
                                    showFolderPopup(view, item.folderInfo, pageIdx, position);
                                }
                            } else if (item.type == LauncherItem.TYPE_SHORTCUT) {
                                final UserHandle shUser = ProfileHelper.resolveUserBySerial(MainActivity.this, item.shortcutUserSerial);
                                final View iconView = view != null ? view.findViewById(R.id.iv_app_icon) : null;
                                launchShortcutGuarded(
                                        item.shortcutPackage,
                                        item.shortcutId,
                                        shUser,
                                        iconView != null ? iconView : view,
                                        "Shortcut unavailable");
                            } else if (item.appInfo != null) {
                                View iconView = view != null ? view.findViewById(R.id.iv_app_icon) : null;
                                launchApp(item.appInfo, iconView != null ? iconView : view);
                            }
                        }
                    }
                }
            });

            gv.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
                @Override
                public boolean onItemLongClick(AdapterView<?> parent, final View view, final int position, long id) {
                    boolean drawerOpen = (drawerController != null && drawerController.isVisibleOrAnimating());
                    if (drawerOpen || !canStartGestureDragHold()) {
                        return false;
                    }
                    if (pageIdx < pages.size() && position < pages.get(pageIdx).size()) {
                        final LauncherItem item = pages.get(pageIdx).get(position);
                        boolean inBetweenSpace = (item == null)
                                || !isTouchInsideHomeCellContent(view, lastTouchRawX, lastTouchRawY);
                        if (!inBetweenSpace) {
                            scheduleDeferredDragHold(new Runnable() {
                                @Override
                                public void run() {
                                    if (drawerController == null || !drawerController.isVisibleOrAnimating()) {
                                        startDragItem(view, item, pageIdx, position);
                                    }
                                }
                            }, LONG_PRESS_ICON_HOLD_MS);
                            return true;
                        } else {
                            scheduleDeferredDragHold(new Runnable() {
                                @Override
                                public void run() {
                                    if (!isDragActive && !isWindowModeActive
                                            && (drawerController == null || !drawerController.isVisibleOrAnimating())) {
                                        cancelPendingLongPressRunnables();
                                        dispatchWorkspaceTouchCancel();
                                        if (rootLayout != null) {
                                            rootLayout.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                                        }
                                        showCustomizationPanel();
                                    }
                                }
                            }, LONG_PRESS_EMPTY_HOLD_MS);
                            return true;
                        }
                    }
                    return false;
                }
            });

            final TextView tvBadge = new TextView(this);
            FrameLayout.LayoutParams lpBadge = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpBadge.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lpBadge.topMargin = 12 * density;
            tvBadge.setLayoutParams(lpBadge);
            tvBadge.setText("Page " + (pageIdx + 1));
            tvBadge.setTextColor(Color.WHITE);
            tvBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            tvBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            tvBadge.setBackgroundResource(R.drawable.page_card_badge_bg);
            tvBadge.setPadding(14 * density, 4 * density, 14 * density, 4 * density);
            tvBadge.setVisibility(isWindowModeActive ? View.VISIBLE : View.GONE);
            pageCardBadges.add(tvBadge);

            pageGridCanvas.addView(gv);
            pageGridCanvas.addView(widgetOverlay);
            pageColumn.addView(pageGridCanvas);
            pageContainer.addView(pageColumn);
            pageContainer.addView(tvBadge);
            llHomePages.addView(pageContainer);
        }

        renderAllSavedWidgets();
        updatePageDots(currentPage);
    }

    private void refreshAllPages() {
        refreshGlanceDateText();
        for (HomeItemAdapter adapter : pageAdapters) {
            adapter.notifyDataSetChanged();
        }
        renderAllSavedWidgets();
        updatePageDots(currentPage);
    }

    private int addNewPage() {
        pages.add(createEmptyPage());
        setupPagesLayout();
        return pages.size() - 1;
    }

    private void pruneEmptyTrailingPages() {
        boolean changed = false;
        for (int i = pages.size() - 1; i > 0; i--) {
            if (isPageEmpty(i)) {
                pages.remove(i);
                shiftWidgetPagesDown(i);
                changed = true;
            }
        }
        if (pages.isEmpty()) {
            pages.add(createEmptyPage());
            changed = true;
        }
        if (changed) {
            if (currentPage >= pages.size()) {
                currentPage = pages.size() - 1;
            }
            savePages();
            setupPagesLayout();
            scrollToPage(currentPage);
        }
    }

    private void triggerPageSwitchVibration() {
        try {
            if (rootLayout != null) {
                rootLayout.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            }
            android.os.Vibrator v = (android.os.Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= 26) {
                    v.vibrate(android.os.VibrationEffect.createOneShot(35, android.os.VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    v.vibrate(35);
                }
            }
        } catch (Exception ignored) {}
    }

    private void updateWallpaperParallax(float pageProgress) {
        if (!LawnchairPrefsHelper.isWallpaperScrollEnabled(this)) return;
        if (rootLayout == null || rootLayout.getWindowToken() == null) return;
        try {
            WallpaperManager wm = WallpaperManager.getInstance(this);
            if (wm == null) return;
            int totalPages = Math.max(1, pages.size());
            if (totalPages <= 1) {
                wm.setWallpaperOffsetSteps(0.5f, 1.0f);
                wm.setWallpaperOffsets(rootLayout.getWindowToken(), 0.5f, 0.5f);
                LiquidGlassEngine.setHomeMotionState(0.5f, true, lastDrawerOpenFraction, 0f);
            } else {
                float step = 1.0f / (totalPages - 1);
                float offset = Math.max(0f, Math.min(1f, pageProgress / (totalPages - 1)));
                wm.setWallpaperOffsetSteps(step, 1.0f);
                wm.setWallpaperOffsets(rootLayout.getWindowToken(), offset, 0.5f);
                LiquidGlassEngine.setHomeMotionState(offset, true, lastDrawerOpenFraction, (pageProgress - currentPage) * 0.45f);
            }
        } catch (Throwable ignored) {}
    }

    private void scrollToPage(int pageIdx) {
        scrollToPageWithVelocity(pageIdx, 0f);
    }

    private void scrollToPageWithVelocity(int pageIdx, float velocityPxPerSec) {
        if (pageIdx < 0 || pageIdx >= pages.size()) return;
        boolean pageChanged = (currentPage != pageIdx);
        currentPage = pageIdx;
        if (hsvHomePages != null) {
            hsvHomePages.smoothScrollToPage(pageIdx, velocityPxPerSec);
        }

        updatePageDots(pageIdx);
        if (isWindowModeActive) {
            updateActivePageWindow(pageIdx);
        }
        if (isDragActive) {
            updateDragPageChips(pageIdx);
            if (pageChanged) {
                triggerPageSwitchVibration();
            }
        }
    }

    private void updatePageDots(int activePage) {
        if (layoutPageDots == null) return;
        int count = pages.size();
        if (count <= 1) {
            if (layoutPageDots.getVisibility() != View.GONE) {
                layoutPageDots.setVisibility(View.GONE);
            }
            return;
        }
        if (layoutPageDots.getVisibility() != View.VISIBLE) {
            layoutPageDots.setVisibility(View.VISIBLE);
        }

        float density = getResources().getDisplayMetrics().density;
        boolean dotMode = LawnchairPrefsHelper.isDotPaginationEnabled(this);
        int inactiveW = Math.max(4, Math.round((dotMode ? 6f : 5f) * density));
        int activeW = Math.max(6, Math.round((dotMode ? 6f : 16f) * density));
        int dotH = Math.max(4, Math.round((dotMode ? 6f : 5f) * density));
        int dotMargin = Math.max(2, Math.round(3.5f * density));

        if (layoutPageDots.getChildCount() != count) {
            layoutPageDots.removeAllViews();
            for (int i = 0; i < count; i++) {
                final int pageIdx = i;
                View dot = new View(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        i == activePage ? activeW : inactiveW, dotH);
                lp.setMargins(dotMargin, 0, dotMargin, 0);
                dot.setLayoutParams(lp);
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.RECTANGLE);
                bg.setCornerRadius(dotH * 0.5f);
                bg.setColor(Color.WHITE);
                dot.setBackground(bg);
                dot.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        scrollToPage(pageIdx);
                    }
                });
                layoutPageDots.addView(dot);
            }
        }
        updatePageDotsContinuous((float) activePage);
    }

    private void applyPageScrollEffects(float pageProgress) {
        if (isWindowModeActive || pageContainers.size() <= 1) return;
        int transMode = getSavedPageTransitionMode();
        boolean settled = Math.abs(pageProgress - Math.round(pageProgress)) < 0.005f;
        for (int i = 0; i < pageContainers.size(); i++) {
            FrameLayout page = pageContainers.get(i);
            if (page == null) continue;
            if (settled) {
                page.setPivotX(page.getWidth() * 0.5f);
                page.setPivotY(page.getHeight() * 0.5f);
                page.setScaleX(1.0f);
                page.setScaleY(1.0f);
                page.setRotationY(0f);
                page.setTranslationX(0f);
                page.setAlpha(1.0f);
            } else {
                float signed = i - pageProgress;
                float dist = Math.min(1.0f, Math.abs(signed));
                if (transMode == PAGE_TRANS_DEPTH) {
                    float scale = (signed < 0f) ? (1.0f - 0.16f * dist) : (1.0f - 0.04f * dist);
                    page.setScaleX(scale);
                    page.setScaleY(scale);
                    page.setRotationY(0f);
                    page.setTranslationX(0f);
                    page.setAlpha(1.0f - (signed < 0f ? 0.55f : 0.18f) * dist);
                } else if (transMode == PAGE_TRANS_CARD_STACK) {
                    page.setScaleX(1.0f - 0.08f * dist);
                    page.setScaleY(1.0f - 0.08f * dist);
                    page.setRotationY(Math.max(-12f, Math.min(12f, -signed * 9f)));
                    page.setTranslationX(0f);
                    page.setAlpha(1.0f - 0.25f * dist);
                } else if (transMode == PAGE_TRANS_ACCORDION) {
                    page.setPivotX(signed < 0f ? page.getWidth() : 0f);
                    page.setPivotY(page.getHeight() * 0.5f);
                    page.setScaleX(1.0f - 0.36f * dist);
                    page.setScaleY(1.0f);
                    page.setRotationY(0f);
                    page.setAlpha(1.0f - 0.15f * dist);
                } else {
                    float scale = 1.0f - (0.032f * dist);
                    page.setScaleX(scale);
                    page.setScaleY(scale);
                    page.setRotationY(0f);
                    page.setTranslationX(0f);
                    page.setAlpha(1.0f - (0.14f * dist));
                }
            }
        }
    }

    private void updatePageDotsContinuous(float pageProgress) {
        if (layoutPageDots == null || layoutPageDots.getVisibility() != View.VISIBLE) return;
        float density = getResources().getDisplayMetrics().density;
        boolean dotMode = LawnchairPrefsHelper.isDotPaginationEnabled(this);
        int inactiveW = Math.max(4, Math.round((dotMode ? 6f : 5f) * density));
        int activeW = Math.max(6, Math.round((dotMode ? 6f : 16f) * density));
        int count = layoutPageDots.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = layoutPageDots.getChildAt(i);
            if (child == null) continue;
            float proximity = Math.max(0f, 1.0f - Math.abs(i - pageProgress));
            int targetW = Math.round(inactiveW + (activeW - inactiveW) * proximity);
            ViewGroup.LayoutParams lp = child.getLayoutParams();
            if (lp != null && (lp.width != targetW || lp.height != inactiveW)) {
                lp.width = targetW;
                lp.height = Math.max(4, Math.round((dotMode ? 6f : 5f) * density));
                child.setLayoutParams(lp);
            }
            if (dotMode) {
                float sc = 1.0f + 0.35f * proximity;
                child.setScaleX(sc);
                child.setScaleY(sc);
            } else {
                child.setScaleX(1.0f);
                child.setScaleY(1.0f);
            }
            child.setAlpha(0.45f + (0.55f * proximity));
        }
    }

    private void updateDragPageChips(final int activePage) {
        if (llDragPageChips == null) return;
        llDragPageChips.removeAllViews();
        dragChipViews.clear();

        final int density = (int) getResources().getDisplayMetrics().density;
        int chipSize = 36 * density;
        int margin = 4 * density;

        for (int i = 0; i < pages.size(); i++) {
            final int pageIdx = i;
            final TextView tvChip = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(chipSize, chipSize);
            lp.setMargins(margin, 0, margin, 0);
            tvChip.setLayoutParams(lp);
            tvChip.setGravity(Gravity.CENTER);
            tvChip.setText(String.valueOf(i + 1));
            tvChip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

            if (i == activePage) {
                tvChip.setBackgroundResource(R.drawable.page_chip_active_bg);
                tvChip.setTextColor(Color.parseColor("#0A192F"));
                tvChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                tvChip.setScaleX(1.1f);
                tvChip.setScaleY(1.1f);
            } else {
                tvChip.setBackgroundResource(R.drawable.page_chip_inactive_bg);
                tvChip.setTextColor(Color.WHITE);
                tvChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                tvChip.setScaleX(1.0f);
                tvChip.setScaleY(1.0f);
            }

            tvChip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    scrollToPage(pageIdx);
                }
            });

            dragChipViews.add(tvChip);
            llDragPageChips.addView(tvChip);
        }

        // Add the "...." button (exact request: "1 2 3 4 5....")
        dragChipDotsView = new TextView(this);
        LinearLayout.LayoutParams lpDots = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, chipSize);
        lpDots.setMargins(margin, 0, margin, 0);
        dragChipDotsView.setLayoutParams(lpDots);
        dragChipDotsView.setPadding(10 * density, 0, 10 * density, 0);
        dragChipDotsView.setGravity(Gravity.CENTER);
        dragChipDotsView.setText("....");
        dragChipDotsView.setTextColor(Color.parseColor("#A8C7FA"));
        dragChipDotsView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        dragChipDotsView.setTypeface(Typeface.create("sans-serif-bold", Typeface.BOLD));
        dragChipDotsView.setBackgroundResource(R.drawable.page_chip_inactive_bg);
        dragChipDotsView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (pages.size() < 7) {
                    int np = addNewPage();
                    scrollToPage(np);
                }
            }
        });
        llDragPageChips.addView(dragChipDotsView);
    }

    private void triggerLongPressHaptic(View view) {
        boolean vibrated = false;
        try {
            android.os.Vibrator vib = (android.os.Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (vib != null && vib.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= 29) {
                    vib.vibrate(android.os.VibrationEffect.createPredefined(
                            android.os.VibrationEffect.EFFECT_HEAVY_CLICK));
                    vibrated = true;
                } else {
                    vib.vibrate(android.os.VibrationEffect.createOneShot(24L, 210));
                    vibrated = true;
                }
            }
        } catch (Throwable ignored) {}
        if (!vibrated && view != null) {
            try {
                view.performHapticFeedback(
                        HapticFeedbackConstants.LONG_PRESS,
                        HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
            } catch (Throwable ignored) {}
        }
    }

    private void dismissActiveHoldPopupImmediate() {
        FloatingGlassPopup p = activeHoldPopup;
        activeHoldPopup = null;
        if (p != null) {
            try {
                if (p.isShowing()) p.dismissImmediate();
            } catch (Throwable ignored) {}
        }
    }

    private void resetVisibleHomeIconScales() {
        for (GridView gv : pageGridViews) {
            if (gv == null) continue;
            for (int c = 0; c < gv.getChildCount(); c++) {
                View cell = gv.getChildAt(c);
                if (cell != null) resetIconScaleTarget(cell);
            }
        }
        for (ImageView iv : dockIcons) {
            if (iv != null) UiMotion.resetIconScaleImmediate(iv);
        }
    }

    private void startDragItem(View view, LauncherItem item, int pageIdx, int position) {
        startDragItemInternal(view, item, pageIdx, position, false, true);
    }

    private void startDragItemInternal(View view, LauncherItem item, int pageIdx, int position,
                                       boolean fromDrawer, boolean showPopupNow) {
        if (isDragActive) return;
        if (item != null && isLayoutLocked() && pageIdx >= 0) {
            triggerLongPressHaptic(view);
            if (item.type == LauncherItem.TYPE_APP && item.appInfo != null) {
                showPixelPopup(view, item.appInfo, pageIdx, position);
            } else if (item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null) {
                showFolderOptionsPopup(view, item.folderInfo, pageIdx, position);
            } else {
                Toast.makeText(this, "Home layout is locked", Toast.LENGTH_SHORT).show();
            }
            dispatchWorkspaceTouchCancel();
            return;
        }
        hideCustomizationPanel();
        dismissActiveHoldPopupImmediate();
        isDragActive = true;
        dragMoved = false;
        dragStartedFromDrawer = fromDrawer;
        resetLiveReorderTracking();
        clearPendingFolderDragState();
        activeDropZone = DROP_ZONE_NONE;
        edgeHoldStartTime = 0L;
        pendingEdgeDirection = 0;
        dragStartX = lastTouchRawX;
        dragStartY = lastTouchRawY;
        lastDragTouchX = lastTouchRawX;
        dragSourcePage = pageIdx;
        dragSourcePosition = position;
        dragSourceView = view;
        draggedItem = item;
        draggedSpecialItem = SPECIAL_ITEM_NONE;

        Log.d("PixelDrag", "startDragItem: item=" + item.getLabel() + " page=" + pageIdx + " pos=" + position);

        triggerLongPressHaptic(view);
        dispatchWorkspaceTouchCancel();
        resetIconScaleTarget(view);

        // Pixel Launcher behavior: show menu immediately while holding, then dismiss seamlessly if user drags.
        if (showPopupNow && item != null) {
            View anchor = (view != null && view.isAttachedToWindow()) ? view : rootLayout;
            if (fromDrawer && item.type == LauncherItem.TYPE_APP && item.appInfo != null) {
                activeHoldPopup = showPixelPopup(anchor, item.appInfo, -1, -1);
            } else if (item.type == LauncherItem.TYPE_APP && item.appInfo != null) {
                activeHoldPopup = showPixelPopup(anchor, item.appInfo, pageIdx, position);
            } else if (item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null) {
                activeHoldPopup = showFolderOptionsPopup(anchor, item.folderInfo, pageIdx, position);
            }
        }
    }

    private void startDragFromDrawer(View view, AppInfo app) {
        if (app == null || isDragActive) return;
        startDragItemInternal(view, new LauncherItem(app), -1, -1, true, true);
    }

    private void startDragFromFolderPopup(View view, AppInfo app, FolderInfo folder,
                                          int pageIdx, int itemIdx, int appPos,
                                          FloatingGlassPopup popupWindow, View dialogView) {
        if (app == null || isDragActive) return;
        if (isLayoutLocked()) {
            Toast.makeText(this, "Home layout is locked", Toast.LENGTH_SHORT).show();
            return;
        }
        hideCustomizationPanel();
        isDragActive = true;
        dragMoved = false;
        dragStartedFromDrawer = false;
        pendingFolderDragPopup = popupWindow;
        pendingFolderDragDialogView = dialogView;
        pendingDragFolder = folder;
        pendingDragFolderPage = pageIdx;
        pendingDragFolderItemIdx = itemIdx;
        pendingDragFolderAppPos = appPos;
        activeDropZone = DROP_ZONE_NONE;
        edgeHoldStartTime = 0L;
        pendingEdgeDirection = 0;
        dragStartX = lastTouchRawX;
        dragStartY = lastTouchRawY;
        lastDragTouchX = lastTouchRawX;
        dragSourcePage = -1;
        dragSourcePosition = -1;
        dragSourceView = view;
        draggedItem = new LauncherItem(app);
        draggedSpecialItem = SPECIAL_ITEM_NONE;

        Log.d("PixelDrag", "startDragFromFolderPopup: item=" + app.label + " folder=" + (folder != null ? folder.name : ""));

        if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
        resetIconScaleTarget(view);
    }

    private void clearPendingFolderDragState() {
        pendingFolderDragPopup = null;
        pendingFolderDragDialogView = null;
        pendingDragFolder = null;
        pendingDragFolderPage = -1;
        pendingDragFolderItemIdx = -1;
        pendingDragFolderAppPos = -1;
    }

    private void commitPendingFolderDragRemoval() {
        if (pendingFolderDragDialogView != null) {
            pendingFolderDragDialogView.animate().cancel();
            pendingFolderDragDialogView.setAlpha(0f);
        }
        if (pendingFolderDragPopup != null) {
            try {
                pendingFolderDragPopup.setElevation(0f);
            } catch (Throwable ignored) {}
        }
        if (pendingDragFolder != null) {
            AppInfo removedApp = (draggedItem != null) ? draggedItem.appInfo : null;
            if (pendingDragFolderAppPos >= 0 && pendingDragFolderAppPos < pendingDragFolder.apps.size()) {
                AppInfo candidate = pendingDragFolder.apps.get(pendingDragFolderAppPos);
                if (removedApp == null || (candidate != null && removedApp.packageName.equals(candidate.packageName))) {
                    pendingDragFolder.apps.remove(pendingDragFolderAppPos);
                } else {
                    pendingDragFolder.apps.remove(removedApp);
                }
            } else if (removedApp != null) {
                pendingDragFolder.apps.remove(removedApp);
            }
            if (pendingDragFolderPage >= 0 && pendingDragFolderPage < pages.size()
                    && pendingDragFolderItemIdx >= 0 && pendingDragFolderItemIdx < pages.get(pendingDragFolderPage).size()) {
                if (pendingDragFolder.apps.size() == 1) {
                    pages.get(pendingDragFolderPage).set(pendingDragFolderItemIdx, new LauncherItem(pendingDragFolder.apps.get(0)));
                } else if (pendingDragFolder.apps.isEmpty()) {
                    pages.get(pendingDragFolderPage).set(pendingDragFolderItemIdx, null);
                }
            }
            cleanupFoldersOnAllPages();
            savePages();
            for (HomeItemAdapter adapter : pageAdapters) {
                adapter.notifyDataSetChanged();
            }
            pendingDragFolder = null;
            pendingDragFolderPage = -1;
            pendingDragFolderItemIdx = -1;
            pendingDragFolderAppPos = -1;
        }
    }

    private void resetIconScaleTarget(View view) {
        if (view == null) return;
        View flContainer = view.findViewById(R.id.fl_icon_container);
        if (flContainer != null) UiMotion.resetIconScaleImmediate(flContainer);
        View iconTarget = view.findViewById(R.id.iv_app_icon);
        if (iconTarget != null) UiMotion.resetIconScaleImmediate(iconTarget);
        if (flContainer == null && iconTarget == null) {
            UiMotion.resetIconScaleImmediate(view);
        }
        view.setPressed(false);
    }

    private void dispatchWorkspaceTouchCancel() {
        long now = SystemClock.uptimeMillis();
        MotionEvent cancelEv = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, lastTouchRawX, lastTouchRawY, 0);
        try {
            MainActivity.super.dispatchTouchEvent(cancelEv);
        } catch (Throwable ignored) {}
        cancelEv.recycle();
    }

    private void cancelUnmovedDrag() {
        if (!isDragActive || dragMoved) return;
        dismissActiveHoldPopupImmediate();
        isDragActive = false;
        dragStartedFromDrawer = false;
        draggedSpecialItem = SPECIAL_ITEM_NONE;
        draggedWidgetId = -1;
        draggedWidgetSourcePage = -1;
        if (dragSourceView != null) {
            dragSourceView.setAlpha(1.0f);
            resetIconScaleTarget(dragSourceView);
            dragSourceView = null;
        }
        draggedItem = null;
        resetLiveReorderTracking();
        clearPendingFolderDragState();
    }

    private void startDragSpecialItem(int type, String label, View view) {
        if (isDragActive) return;
        if (isLayoutLocked()) {
            Toast.makeText(this, "Home layout is locked", Toast.LENGTH_SHORT).show();
            return;
        }
        hideCustomizationPanel();
        isDragActive = true;
        dragMoved = false;
        dragStartedFromDrawer = false;
        resetLiveReorderTracking();
        clearPendingFolderDragState();
        activeDropZone = DROP_ZONE_NONE;
        edgeHoldStartTime = 0L;
        pendingEdgeDirection = 0;
        dragStartX = lastTouchRawX;
        dragStartY = lastTouchRawY;
        lastDragTouchX = lastTouchRawX;
        dragSourcePage = -99;
        dragSourcePosition = -99;
        dragSourceView = view;
        draggedItem = null;
        draggedSpecialItem = type;

        Log.d("PixelDrag", "startDragSpecialItem: type=" + type + " label=" + label);

        if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
        dispatchWorkspaceTouchCancel();
    }

    private android.graphics.Bitmap captureWidgetBitmapSnapshot(View widgetView) {
        if (widgetView == null || widgetView.getWidth() <= 0 || widgetView.getHeight() <= 0) return null;
        try {
            int maxDim = Math.round(190 * getResources().getDisplayMetrics().density);
            float scale = Math.min(1f, maxDim / (float) Math.max(widgetView.getWidth(), widgetView.getHeight()));
            int w = Math.max(24, Math.round(widgetView.getWidth() * scale));
            int h = Math.max(24, Math.round(widgetView.getHeight() * scale));
            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(bmp);
            c.scale(scale, scale);
            widgetView.draw(c);
            return bmp;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void recycleWidgetDragSnapshot() {
        if (widgetDragSnapshotBmp != null) {
            if (!widgetDragSnapshotBmp.isRecycled()) {
                widgetDragSnapshotBmp.recycle();
            }
            widgetDragSnapshotBmp = null;
        }
    }

    private void startDragWidget(int sourcePage, int widgetId, String label, int spanCols, int spanRows, View view) {
        if (isDragActive) return;
        if (isLayoutLocked()) {
            Toast.makeText(this, "Home layout is locked", Toast.LENGTH_SHORT).show();
            dispatchWorkspaceTouchCancel();
            return;
        }
        hideCustomizationPanel();
        if (activeWidgetResizeOverlay != null) {
            exitWidgetResizeMode();
        }
        recycleWidgetDragSnapshot();
        widgetDragSnapshotBmp = captureWidgetBitmapSnapshot(view);
        pendingPickerWidgetInfo = null;
        isDragActive = true;
        dragMoved = false;
        dragStartedFromDrawer = false;
        resetLiveReorderTracking();
        clearPendingFolderDragState();
        activeDropZone = DROP_ZONE_NONE;
        edgeHoldStartTime = 0L;
        pendingEdgeDirection = 0;
        dragStartX = lastTouchRawX;
        dragStartY = lastTouchRawY;
        lastDragTouchX = lastTouchRawX;
        dragSourcePage = sourcePage;
        dragSourcePosition = -1;
        dragSourceView = view;
        draggedItem = null;
        draggedSpecialItem = SPECIAL_ITEM_WIDGET;
        draggedWidgetId = widgetId;
        draggedWidgetSourcePage = sourcePage;
        draggedWidgetSpanCols = spanCols;
        draggedWidgetSpanRows = spanRows;
        draggedWidgetLabel = (label != null) ? label : "Widget";

        Log.d("PixelDrag", "startDragWidget: id=" + widgetId + " page=" + sourcePage + " label=" + label);

        if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            view.animate().scaleX(1.03f).scaleY(1.03f).setDuration(120).start();
        }
        dispatchWorkspaceTouchCancel();
    }

    private void startPickerWidgetDrag(AppWidgetProviderInfo info, int spanCols, int spanRows,
                                       Drawable previewDrawable, float rawX, float rawY) {
        if (info == null || isDragActive) return;
        if (isLayoutLocked()) {
            Toast.makeText(this, "Home layout is locked", Toast.LENGTH_SHORT).show();
            return;
        }
        recycleWidgetDragSnapshot();
        pendingPickerWidgetInfo = info;
        hasPendingPickerDropSpot = false;
        lastTouchRawX = rawX;
        lastTouchRawY = rawY;
        isDragActive = true;
        dragMoved = true;
        dragStartedFromDrawer = false;
        resetLiveReorderTracking();
        clearPendingFolderDragState();
        activeDropZone = DROP_ZONE_NONE;
        edgeHoldStartTime = 0L;
        pendingEdgeDirection = 0;
        dragStartX = rawX;
        dragStartY = rawY;
        lastDragTouchX = rawX;
        dragSourcePage = -1;
        dragSourcePosition = -1;
        dragSourceView = null;
        draggedItem = null;
        draggedSpecialItem = SPECIAL_ITEM_WIDGET;
        draggedWidgetId = -999;
        draggedWidgetSourcePage = -1;
        draggedWidgetSpanCols = spanCols;
        draggedWidgetSpanRows = spanRows;
        draggedWidgetLabel = (info.label != null && !info.label.isEmpty()) ? info.label : "Widget";

        float density = getResources().getDisplayMetrics().density;
        if (ivFloatingDrag != null) {
            int pw = Math.round(136 * density);
            int ph = Math.round(104 * density);
            if (previewDrawable != null) {
                ivFloatingDrag.setImageDrawable(previewDrawable);
                ivFloatingDrag.setScaleType(ImageView.ScaleType.FIT_CENTER);
            } else {
                ivFloatingDrag.setImageResource(R.drawable.ic_widgets);
            }
            ViewGroup.LayoutParams lp = ivFloatingDrag.getLayoutParams();
            lp.width = pw;
            lp.height = ph;
            ivFloatingDrag.setLayoutParams(lp);
            ivFloatingDrag.setX(rawX - pw / 2f);
            ivFloatingDrag.setY(rawY - ph / 2f - 28 * density);
            ivFloatingDrag.setAlpha(0.88f);
            ivFloatingDrag.setScaleX(1.0f);
            ivFloatingDrag.setScaleY(1.0f);
        }
        if (dropTargetRemove != null) {
            dropTargetRemove.setVisibility(View.VISIBLE);
            TextView tvRemoveLabel = dropTargetRemove.findViewById(R.id.tv_drop_remove_label);
            if (tvRemoveLabel != null) tvRemoveLabel.setText("Cancel");
            unhighlightDropTarget(dropTargetRemove, R.drawable.drop_target_bg);
        }
        if (dropTargetUninstall != null) {
            dropTargetUninstall.setVisibility(View.GONE);
        }
        if (dragOverlay != null) {
            dragOverlay.setVisibility(View.VISIBLE);
        }
        if (llDropTargetsBar != null) {
            llDropTargetsBar.setVisibility(View.VISIBLE);
            llDropTargetsBar.setAlpha(1f);
            llDropTargetsBar.setTranslationY(0f);
        }
        enterPageWindowMode();
        updateOverlayGhostPreview(rawX, rawY, spanCols, spanRows, -1, false);
    }

    private void startDragDockApp(int slot, AppInfo app, View view) {
        if (isDragActive) return;
        if (isLayoutLocked()) {
            triggerLongPressHaptic(view);
            showDockOptionsPopup(view, slot, app);
            dispatchWorkspaceTouchCancel();
            return;
        }
        hideCustomizationPanel();
        dismissActiveHoldPopupImmediate();
        isDragActive = true;
        dragMoved = false;
        dragStartedFromDrawer = false;
        resetLiveReorderTracking();
        clearPendingFolderDragState();
        activeDropZone = DROP_ZONE_NONE;
        edgeHoldStartTime = 0L;
        pendingEdgeDirection = 0;
        dragStartX = lastTouchRawX;
        dragStartY = lastTouchRawY;
        lastDragTouchX = lastTouchRawX;
        dragSourcePage = DRAG_SOURCE_DOCK;
        dragSourcePosition = slot;
        dragSourceView = view;
        draggedItem = new LauncherItem(app);
        draggedSpecialItem = SPECIAL_ITEM_NONE;

        Log.d("PixelDrag", "startDragDockApp: slot=" + slot + " app=" + app.label);

        triggerLongPressHaptic(view);
        dispatchWorkspaceTouchCancel();
        resetIconScaleTarget(view);

        if (app != null) {
            activeHoldPopup = showDockOptionsPopup(view, slot, app);
        }
    }

    private boolean isTouchInsideView(View v, float rawX, float rawY) {
        return isTouchInsideView(v, rawX, rawY, 6f);
    }

    private boolean isTouchInsideView(View v, float rawX, float rawY, float slopDp) {
        if (v == null || v.getVisibility() != View.VISIBLE) return false;
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        int slop = (int) (slopDp * getResources().getDisplayMetrics().density);
        return (rawX >= loc[0] - slop && rawX <= loc[0] + v.getWidth() + slop &&
                rawY >= loc[1] - slop && rawY <= loc[1] + v.getHeight() + slop);
    }

    private boolean isDropTargetHit(View v, float rawX, float rawY, float density) {
        if (v == null || v.getVisibility() != View.VISIBLE) return false;
        return isTouchInsideView(v, rawX, rawY, 10f)
                || isTouchInsideView(v, rawX, rawY - (28f * density), 6f);
    }

    private void highlightDropTarget(View v, int bgRes) {
        if (v != null) {
            v.setBackgroundResource(bgRes);
            if (v == dropTargetUninstall) {
                updateDropUninstallContrast(true);
            }
            v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(120).start();
        }
    }

    private void unhighlightDropTarget(View v, int bgRes) {
        if (v != null) {
            v.setBackgroundResource(bgRes);
            if (v == dropTargetUninstall) {
                updateDropUninstallContrast(false);
            }
            v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start();
        }
    }

    private void updateDropUninstallContrast(boolean highlighted) {
        if (dropTargetUninstall == null) return;
        int fgColor = highlighted ? Color.WHITE : Color.parseColor("#FF5252");
        ImageView iv = dropTargetUninstall.findViewById(R.id.iv_drop_uninstall_icon);
        TextView tv = dropTargetUninstall.findViewById(R.id.tv_drop_uninstall_label);
        if (iv != null) iv.setColorFilter(fgColor);
        if (tv != null) tv.setTextColor(fgColor);
    }

    private void handleDragTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        float density = getResources().getDisplayMetrics().density;
        int iconSize = (int) (64 * density);
        int halfSize = iconSize / 2;
        int offsetY = (int) (36 * density);

        switch (action) {
            case MotionEvent.ACTION_POINTER_DOWN:
                if (!dragMoved) {
                    isMultiTouchGesture = true;
                    cancelUnmovedDrag();
                }
                break;

            case MotionEvent.ACTION_MOVE:
                float dx = ev.getRawX() - dragStartX;
                float dy = ev.getRawY() - dragStartY;
                float dist = (float) Math.hypot(dx, dy);
                float moveThresholdPx = ((draggedSpecialItem != SPECIAL_ITEM_NONE)
                        ? DRAG_MOVE_THRESHOLD_SPECIAL_DP
                        : DRAG_MOVE_THRESHOLD_ICON_DP) * density;

                if (!dragMoved && dist > moveThresholdPx) {
                    dragMoved = true;
                    lastDragTouchX = ev.getRawX();
                    dismissActiveHoldPopupImmediate();

                    if (dragStartedFromDrawer) {
                        closeAppDrawer();
                    }
                    if (pendingDragFolder != null || pendingFolderDragPopup != null) {
                        commitPendingFolderDragRemoval();
                    } else if (dragSourceView != null) {
                        dragSourceView.setAlpha(0.25f);
                    }

                    if (ivFloatingDrag != null) {
                        int dragW = iconSize;
                        int dragH = iconSize;
                        if (draggedSpecialItem == SPECIAL_ITEM_SEARCH_BAR) {
                            ivFloatingDrag.setImageResource(R.drawable.ic_google_g);
                        } else if (draggedSpecialItem == SPECIAL_ITEM_CALENDAR) {
                            ivFloatingDrag.setImageResource(R.drawable.ic_calendar);
                        } else if (draggedSpecialItem == SPECIAL_ITEM_WIDGET) {
                            if (widgetDragSnapshotBmp != null && !widgetDragSnapshotBmp.isRecycled()) {
                                ivFloatingDrag.setImageBitmap(widgetDragSnapshotBmp);
                                dragW = widgetDragSnapshotBmp.getWidth();
                                dragH = widgetDragSnapshotBmp.getHeight();
                            } else {
                                ivFloatingDrag.setImageResource(R.drawable.ic_widgets);
                            }
                        } else if (draggedItem != null) {
                            ivFloatingDrag.setImageDrawable(getThemedDragDrawable(draggedItem));
                        }
                        ViewGroup.LayoutParams lp = ivFloatingDrag.getLayoutParams();
                        lp.width = dragW;
                        lp.height = dragH;
                        ivFloatingDrag.setLayoutParams(lp);

                        ivFloatingDrag.setX(ev.getRawX() - dragW / 2f);
                        ivFloatingDrag.setY(ev.getRawY() - dragH / 2f - offsetY);
                        ivFloatingDrag.setScaleX(1.0f);
                        ivFloatingDrag.setScaleY(1.0f);
                        ivFloatingDrag.setAlpha(draggedSpecialItem == SPECIAL_ITEM_WIDGET ? 0.85f : 0.88f);
                        ivFloatingDrag.setRotation(0f);
                        ivFloatingDrag.animate()
                                .scaleX(draggedSpecialItem == SPECIAL_ITEM_WIDGET ? 1.04f : 1.16f)
                                .scaleY(draggedSpecialItem == SPECIAL_ITEM_WIDGET ? 1.04f : 1.16f)
                                .alpha(draggedSpecialItem == SPECIAL_ITEM_WIDGET ? 0.90f : 1.0f)
                                .setDuration(140)
                                .setInterpolator(new OvershootInterpolator(1.35f))
                                .start();
                    }

                    boolean canUninstall = (draggedSpecialItem == SPECIAL_ITEM_NONE)
                            && draggedItem != null
                            && draggedItem.type == LauncherItem.TYPE_APP
                            && draggedItem.appInfo != null
                            && isAppUninstallable(draggedItem.appInfo.packageName);
                    boolean isDrawerCancel = (draggedSpecialItem == SPECIAL_ITEM_NONE) && dragStartedFromDrawer;
                    boolean canRemoveOrCancel = (draggedSpecialItem != SPECIAL_ITEM_NONE) || !dragStartedFromDrawer || isDrawerCancel;

                    if (dropTargetRemove != null) {
                        dropTargetRemove.setVisibility(canRemoveOrCancel ? View.VISIBLE : View.GONE);
                        TextView tvRemoveLabel = dropTargetRemove.findViewById(R.id.tv_drop_remove_label);
                        if (tvRemoveLabel != null) {
                            tvRemoveLabel.setText(isDrawerCancel ? "Cancel" : "Remove");
                        }
                        unhighlightDropTarget(dropTargetRemove, R.drawable.drop_target_bg);
                    }
                    if (dropTargetUninstall != null) {
                        dropTargetUninstall.setVisibility(canUninstall ? View.VISIBLE : View.GONE);
                        unhighlightDropTarget(dropTargetUninstall, R.drawable.drop_target_bg);
                    }

                    if (dragOverlay != null) {
                        dragOverlay.setVisibility(View.VISIBLE);
                    }

                    if (llDropTargetsBar != null) {
                        if (canRemoveOrCancel || canUninstall) {
                            llDropTargetsBar.setVisibility(View.VISIBLE);
                            llDropTargetsBar.setAlpha(0f);
                            llDropTargetsBar.setTranslationY(-30f * density);
                            llDropTargetsBar.animate().alpha(1f).translationY(0f).setDuration(220).setInterpolator(new DecelerateInterpolator()).start();
                        } else {
                            llDropTargetsBar.setVisibility(View.GONE);
                        }
                    }

                    enterPageWindowMode();
                }

                if (dragMoved) {
                    if (ivFloatingDrag != null) {
                        float fw = Math.max(iconSize, ivFloatingDrag.getWidth());
                        float fh = Math.max(iconSize, ivFloatingDrag.getHeight());
                        ivFloatingDrag.setX(ev.getRawX() - fw / 2f);
                        ivFloatingDrag.setY(ev.getRawY() - fh / 2f - offsetY);

                        // Organic drag tilt physics based on drag velocity
                        float deltaX = ev.getRawX() - lastDragTouchX;
                        lastDragTouchX = ev.getRawX();
                        float maxTilt = (draggedSpecialItem == SPECIAL_ITEM_WIDGET) ? 5f : 14f;
                        float targetTilt = Math.max(-maxTilt, Math.min(maxTilt, deltaX * 1.4f));
                        float currentRot = ivFloatingDrag.getRotation();
                        float newRot = currentRot + (targetTilt - currentRot) * 0.35f;
                        ivFloatingDrag.setRotation(newRot);
                    }

                    boolean isOverRemove = isDropTargetHit(dropTargetRemove, ev.getRawX(), ev.getRawY(), density);
                    boolean isOverUninstall = isDropTargetHit(dropTargetUninstall, ev.getRawX(), ev.getRawY(), density);

                    if (isOverRemove) {
                        if (activeDropZone != DROP_ZONE_REMOVE) {
                            activeDropZone = DROP_ZONE_REMOVE;
                            highlightDropTarget(dropTargetRemove, R.drawable.drop_target_active_remove);
                            unhighlightDropTarget(dropTargetUninstall, R.drawable.drop_target_bg);
                            clearHoverHighlight();
                            UiMotion.performThresholdHaptic(dropTargetRemove, true);
                        }
                    } else if (isOverUninstall) {
                        if (activeDropZone != DROP_ZONE_UNINSTALL) {
                            activeDropZone = DROP_ZONE_UNINSTALL;
                            highlightDropTarget(dropTargetUninstall, R.drawable.drop_target_active_red);
                            unhighlightDropTarget(dropTargetRemove, R.drawable.drop_target_bg);
                            clearHoverHighlight();
                            UiMotion.performThresholdHaptic(dropTargetUninstall, true);
                        }
                    } else {
                        if (activeDropZone != DROP_ZONE_NONE) {
                            activeDropZone = DROP_ZONE_NONE;
                            unhighlightDropTarget(dropTargetRemove, R.drawable.drop_target_bg);
                            unhighlightDropTarget(dropTargetUninstall, R.drawable.drop_target_bg);
                        }

                        // Intentional, deliberate edge scrolling so icons dragged to outer columns don't flip pages accidentally
                        long now = System.currentTimeMillis();
                        int screenW = getScreenWidth();
                        float edgeThreshold = EDGE_SCROLL_MARGIN_DP * density;

                        int currentEdgeDir = 0;
                        if (ev.getRawX() > screenW - edgeThreshold) {
                            currentEdgeDir = 1;
                        } else if (ev.getRawX() < edgeThreshold) {
                            currentEdgeDir = -1;
                        }

                        if (currentEdgeDir != 0) {
                            if (pendingEdgeDirection != currentEdgeDir) {
                                pendingEdgeDirection = currentEdgeDir;
                                edgeHoldStartTime = now;
                            } else {
                                if (now - edgeHoldStartTime >= EDGE_SCROLL_HOLD_MS && now - lastEdgeScrollTime > EDGE_SCROLL_COOLDOWN_MS) {
                                    if (pendingEdgeDirection == 1) {
                                        if (currentPage < pages.size() - 1) {
                                            scrollToPage(currentPage + 1);
                                            lastEdgeScrollTime = now;
                                            edgeHoldStartTime = now;
                                        } else if (pages.size() < 7 && now - lastEdgeScrollTime > NEW_PAGE_EDGE_COOLDOWN_MS) {
                                            int newPageIdx = addNewPage();
                                            scrollToPage(newPageIdx);
                                            lastEdgeScrollTime = now;
                                            edgeHoldStartTime = now;
                                        }
                                    } else if (pendingEdgeDirection == -1) {
                                        if (currentPage > 0) {
                                            scrollToPage(currentPage - 1);
                                            lastEdgeScrollTime = now;
                                            edgeHoldStartTime = now;
                                        }
                                    }
                                }
                            }
                        } else {
                            pendingEdgeDirection = 0;
                            edgeHoldStartTime = 0L;
                        }

                        // Fast, snappy page chip hovering (180ms debounce)
                        int hoveredChipIdx = -1;
                        for (int c = 0; c < dragChipViews.size(); c++) {
                            TextView chip = dragChipViews.get(c);
                            if (isTouchInsideView(chip, ev.getRawX(), ev.getRawY(), 8f)) {
                                hoveredChipIdx = c;
                                break;
                            }
                        }

                        if (hoveredChipIdx >= 0 && hoveredChipIdx < pages.size()) {
                            if (hoveredChipIdx != currentPage && now - lastEdgeScrollTime > 180) {
                                scrollToPage(hoveredChipIdx);
                                lastEdgeScrollTime = now;
                            }
                        } else if (dragChipDotsView != null && isTouchInsideView(dragChipDotsView, ev.getRawX(), ev.getRawY(), 8f)) {
                            if (now - lastEdgeScrollTime > 400 && pages.size() < 7) {
                                int np = addNewPage();
                                scrollToPage(np);
                                lastEdgeScrollTime = now;
                            }
                        }

                        detectAndHighlightHoverTarget(ev.getRawX(), ev.getRawY());
                    }
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                endDrag(ev.getRawX(), ev.getRawY());
                break;
        }
    }

    private int findItemPositionAt(GridView gv, int localX, int localY, int itemCount) {
        if (gv == null || gv.getWidth() <= 0 || gv.getHeight() <= 0) {
            return AdapterView.INVALID_POSITION;
        }

        // 1. Try standard pointToPosition
        int pos = gv.pointToPosition(localX, localY);
        if (pos >= 0 && pos < itemCount) {
            return pos;
        }

        // 2. Proximity search: find child view whose center is closest to (localX, localY)
        int bestPos = AdapterView.INVALID_POSITION;
        float bestDistSq = Float.MAX_VALUE;

        for (int i = 0; i < gv.getChildCount(); i++) {
            View child = gv.getChildAt(i);
            if (child != null) {
                float childCenterX = child.getLeft() + child.getWidth() / 2f;
                float childCenterY = child.getTop() + child.getHeight() / 2f;
                float dx = localX - childCenterX;
                float dy = localY - childCenterY;
                float distSq = dx * dx + dy * dy;

                if (distSq < bestDistSq) {
                    bestDistSq = distSq;
                    int candidatePos = gv.getFirstVisiblePosition() + i;
                    if (candidatePos < itemCount) {
                        bestPos = candidatePos;
                    }
                }
            }
        }
        if (bestPos != AdapterView.INVALID_POSITION) {
            return bestPos;
        }

        // 3. Dynamic cols x rows mapping based on active grid mode (16*9 or 4*5)
        int innerW = gv.getWidth() - gv.getPaddingLeft() - gv.getPaddingRight();
        int innerH = gv.getHeight() - gv.getPaddingTop() - gv.getPaddingBottom();
        if (innerW <= 0 || innerH <= 0) return 0;

        int adjX = Math.max(0, Math.min(innerW - 1, localX - gv.getPaddingLeft()));
        int adjY = Math.max(0, Math.min(innerH - 1, localY - gv.getPaddingTop()));

        int cols = getGridColumns();
        int rows = getGridRows();
        int col = Math.max(0, Math.min(cols - 1, (adjX * cols) / innerW));
        int row = Math.max(0, Math.min(rows - 1, (adjY * rows) / innerH));
        int slot = row * cols + col;
        if (slot >= 0 && slot < itemCount) {
            return slot;
        }
        return 0;
    }

    private int[] computeDropGridOrigin(GridView gv, float rawX, float rawY, int spanCols, int spanRows) {
        int cols = getGridColumns();
        int rows = getGridRows();
        if (gv == null || gv.getWidth() <= 0 || gv.getHeight() <= 0) {
            return new int[]{0, 0};
        }
        float scaleX = isWindowModeActive ? windowScaleX : 1.0f;
        float scaleY = isWindowModeActive ? windowScaleY : 1.0f;
        int localX = getLocalX(gv, rawX, scaleX);
        int localY = getLocalY(gv, rawY, scaleY);

        int padL = gv.getPaddingLeft();
        int padT = gv.getPaddingTop();
        int innerW = Math.max(1, gv.getWidth() - padL - gv.getPaddingRight());
        int innerH = Math.max(1, gv.getHeight() - padT - gv.getPaddingBottom());

        float cellW = (float) innerW / cols;
        float cellH = (float) innerH / rows;

        int desiredCol = Math.round((localX - padL) / cellW - spanCols / 2.0f);
        int desiredRow = Math.round((localY - padT) / cellH - spanRows / 2.0f);
        desiredCol = Math.max(0, Math.min(cols - spanCols, desiredCol));
        desiredRow = Math.max(0, Math.min(rows - spanRows, desiredRow));
        return new int[]{desiredCol, desiredRow};
    }

    private int[] computeOverlayCellBounds(GridView gv, int col, int row, int spanCols, int spanRows) {
        int cols = getGridColumns();
        int rows = getGridRows();
        float density = getResources().getDisplayMetrics().density;
        int padL = gv.getPaddingLeft();
        int padT = gv.getPaddingTop();
        int innerW = Math.max(1, gv.getWidth() - padL - gv.getPaddingRight());
        int innerH = Math.max(1, gv.getHeight() - padT - gv.getPaddingBottom());
        int hSpacing = (int) ((currentGridMode == GRID_MODE_16X9 ? 2 : 4) * density);
        int vSpacing = (int) ((currentGridMode == GRID_MODE_16X9 ? 2 : 8) * density);

        float cellW = (innerW - (cols - 1) * hSpacing) / (float) cols;
        float cellH = (innerH - (rows - 1) * vSpacing) / (float) rows;

        int left = padL + Math.round(col * (cellW + hSpacing));
        int top = padT + Math.round(row * (cellH + vSpacing));
        int width = Math.max(1, Math.round(spanCols * cellW + (spanCols - 1) * hSpacing));
        int height = Math.max(1, Math.round(spanRows * cellH + (spanRows - 1) * vSpacing));
        return new int[]{left, top, width, height};
    }

    private void hideAllGhostPreviews() {
        for (View ghost : pageGhostPreviews) {
            if (ghost != null) {
                ghost.setVisibility(View.GONE);
            }
        }
    }

    private void updateOverlayGhostPreview(float rawX, float rawY, int spanCols, int spanRows, int ignoreWidgetId, boolean ignoreGlance) {
        hideAllGhostPreviews();
        if (currentPage < 0 || currentPage >= pageGridViews.size() || currentPage >= pageGhostPreviews.size()) return;
        GridView gv = pageGridViews.get(currentPage);
        View ghost = pageGhostPreviews.get(currentPage);
        if (gv == null || ghost == null || gv.getWidth() <= 0 || gv.getHeight() <= 0) return;

        int[] desired = computeDropGridOrigin(gv, rawX, rawY, spanCols, spanRows);
        int[] best = findBestOverlaySlot(currentPage, desired[0], desired[1], spanCols, spanRows, ignoreWidgetId, ignoreGlance);
        int[] bounds = computeOverlayCellBounds(gv, best[0], best[1], spanCols, spanRows);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(bounds[2], bounds[3]);
        lp.leftMargin = bounds[0];
        lp.topMargin = bounds[1];
        ghost.setLayoutParams(lp);
        ghost.setVisibility(View.VISIBLE);
    }

    private void detectAndHighlightHoverTarget(float rawX, float rawY) {
        if (draggedSpecialItem == SPECIAL_ITEM_SEARCH_BAR) {
            clearHoverHighlight();
            hideAllGhostPreviews();
            return;
        }
        if (draggedSpecialItem == SPECIAL_ITEM_CALENDAR) {
            clearHoverHighlight();
            hideAllGhostPreviews();
            if (currentPage >= 0 && currentPage < pageGhostPreviews.size() && currentPage != getAtAGlancePage()) {
                View ghost = pageGhostPreviews.get(currentPage);
                if (ghost != null) {
                    float density = getResources().getDisplayMetrics().density;
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, (int) (56 * density));
                    lp.leftMargin = (int) (8 * density);
                    lp.rightMargin = (int) (8 * density);
                    lp.topMargin = (int) (4 * density);
                    ghost.setLayoutParams(lp);
                    ghost.setVisibility(View.VISIBLE);
                }
            }
            return;
        }
        if (draggedSpecialItem == SPECIAL_ITEM_WIDGET) {
            clearHoverHighlight();
            updateOverlayGhostPreview(rawX, rawY, draggedWidgetSpanCols, draggedWidgetSpanRows, draggedWidgetId, false);
            return;
        }

        hideAllGhostPreviews();

        // Droplet Merge / Metaball highlight when hovering an app over the Dock
        View dockContainer = findViewById(R.id.dock_icons);
        if (draggedItem != null && draggedItem.type == LauncherItem.TYPE_APP
                && LawnchairPrefsHelper.isShowDock(this)
                && dockContainer != null
                && isTouchInsideView(dockContainer, rawX, rawY, 8f)) {
            if (currentHoverView != dockContainer) {
                clearHoverHighlight();
                currentHoverView = dockContainer;
                dockContainer.setTag(R.id.iv_app_icon, Boolean.FALSE);
                LiquidGlassEngine.setViewMergeTension(dockContainer, 1.0f);
                UiMotion.animateSpringScaleTo(dockContainer, 1.035f, 340f, 0.78f);
                UiMotion.performThresholdHaptic(dockContainer, false);
            }
            return;
        }

        if (currentPage < 0 || currentPage >= pageGridViews.size()) return;
        GridView gv = pageGridViews.get(currentPage);
        if (gv == null) return;

        float scaleX = isWindowModeActive ? windowScaleX : 1.0f;
        float scaleY = isWindowModeActive ? windowScaleY : 1.0f;
        int localX = getLocalX(gv, rawX, scaleX);
        int localY = getLocalY(gv, rawY, scaleY);

        List<LauncherItem> currPageList = pages.get(currentPage);
        int pos = findItemPositionAt(gv, localX, localY, currPageList.size());

        if (pos >= 0 && pos < currPageList.size()) {
            int cols = getGridColumns();
            boolean occupiedByWidget = isCellOccupiedByOverlay(currentPage, pos % cols, pos / cols, -1, false);
            boolean isSameItem = (!isLiveReorderActive && currentPage == dragSourcePage && pos == dragSourcePosition);
            if (!isSameItem && !occupiedByWidget) {
                int childIndex = pos - gv.getFirstVisiblePosition();
                View targetChild = gv.getChildAt(childIndex);
                if (targetChild != null) {
                    LauncherItem targetItem = currPageList.get(pos);
                    if (targetItem != null) {
                        boolean canFolder = canMergeIntoTarget(draggedItem, targetItem);
                        float cellW = Math.max(1f, targetChild.getWidth());
                        float cellH = Math.max(1f, targetChild.getHeight());
                        final float relX = (localX - targetChild.getLeft()) / cellW;
                        final float relY = (localY - targetChild.getTop()) / cellH;
                        float iconCenterY = isHideHomeLabelsEnabled() ? 0.50f : 0.43f;
                        float distNorm = (float) Math.hypot(relX - 0.50f, relY - iconCenterY);
                        boolean inFolderCore = canFolder && (distNorm <= FOLDER_CORE_MAX_RATIO);
                        boolean inEdgeStrip = !canFolder || isInReorderEdgeZone(relX, relY, distNorm);

                        if (inFolderCore) {
                            cancelPendingReorderHover();
                            if (targetChild != currentHoverView || !Boolean.TRUE.equals(targetChild.getTag(R.id.iv_app_icon))) {
                                clearHoverHighlight();
                                currentHoverView = targetChild;
                                currentHoverView.setTag(R.id.iv_app_icon, Boolean.TRUE);
                                float density = getResources().getDisplayMetrics().density;
                                GradientDrawable ring = new GradientDrawable();
                                ring.setShape(GradientDrawable.RECTANGLE);
                                ring.setCornerRadius(32f * density);
                                ring.setColor(0x30FFFFFF);
                                ring.setStroke(Math.max(2, Math.round(2.2f * density)), 0xD8FFFFFF);
                                currentHoverView.setBackground(ring);
                                LiquidGlassEngine.setViewMergeTension(currentHoverView, 1.0f);
                                UiMotion.animateSpringScaleTo(currentHoverView, 1.16f, 340f, 0.76f);
                                UiMotion.performThresholdHaptic(currentHoverView, false);
                            }
                        } else if (inEdgeStrip) {
                            // Outer edge gap or non-mergeable item: spring move-aside
                            if (targetChild != currentHoverView || Boolean.TRUE.equals(targetChild.getTag(R.id.iv_app_icon))) {
                                clearHoverHighlight();
                                currentHoverView = targetChild;
                                currentHoverView.setTag(R.id.iv_app_icon, Boolean.FALSE);
                                currentHoverView.setBackgroundResource(R.drawable.drop_target_bg);
                                UiMotion.animateSpringScaleTo(currentHoverView, 0.95f, 360f, 0.80f);
                            }
                            if ((SystemClock.uptimeMillis() - lastLiveReorderTimeMs) >= REORDER_COOLDOWN_MS) {
                                scheduleLiveReorderAt(currentPage, pos, relX);
                            }
                        } else {
                            cancelPendingReorderHover();
                        }
                    } else {
                        cancelPendingReorderHover();
                        if (targetChild != currentHoverView || Boolean.TRUE.equals(targetChild.getTag(R.id.iv_app_icon))) {
                            clearHoverHighlight();
                            currentHoverView = targetChild;
                            currentHoverView.setTag(R.id.iv_app_icon, Boolean.FALSE);
                            currentHoverView.setBackgroundResource(R.drawable.drop_target_bg);
                            UiMotion.animateSpringScaleTo(currentHoverView, 1.05f, 360f, 0.80f);
                        }
                    }
                    return;
                }
            }
        }
        cancelPendingReorderHover();
        clearHoverHighlight();
    }

    private void clearHoverHighlight() {
        if (currentHoverView != null) {
            boolean isDockHover = (currentHoverView.getId() == R.id.dock_icons);
            currentHoverView.setTag(R.id.iv_app_icon, null);
            LiquidGlassEngine.setViewMergeTension(currentHoverView, 0f);
            if (!isDockHover) {
                currentHoverView.setBackground(null);
            }
            UiMotion.animateSpringScaleTo(currentHoverView, 1.0f, 350f, 0.78f);
            currentHoverView = null;
        }
    }

    private void cancelPendingReorderHover() {
        pendingReorderTargetPos = -1;
        if (pendingReorderRunnable != null) {
            mainHandler.removeCallbacks(pendingReorderRunnable);
            pendingReorderRunnable = null;
        }
    }

    private void resetLiveReorderTracking() {
        cancelPendingReorderHover();
        isLiveReorderActive = false;
        liveReorderPage = -1;
        liveReorderVacatedSlot = -1;
        lastLiveReorderTimeMs = 0L;
        preReorderPagesSnapshot = null;
    }

    private boolean isInReorderEdgeZone(float relX, float relY, float distNorm) {
        return relX <= 0.22f || relX >= 0.78f || relY <= 0.14f || relY >= 0.78f || distNorm > FOLDER_CORE_MAX_RATIO;
    }

    private void ensureAppThemedIconReady(AppInfo app) {
        if (app == null || !isThemedIconsEnabled() || app.themedIcon != null) return;
        Drawable src = app.rawSourceIcon != null ? app.rawSourceIcon : app.icon;
        if (src == null && !app.packageName.isEmpty()) {
            try {
                src = getPackageManager().getApplicationIcon(app.packageName);
                app.rawSourceIcon = src;
            } catch (Throwable ignored) {}
        }
        if (src != null) {
            app.themedIcon = IconNormalizer.createThemedDrawable(
                    this, src, getSavedIconShapeMode(), LauncherTheme.isNightMode(this));
        }
    }

    private void ensureFolderAppsThemedReady(FolderInfo folder) {
        if (folder == null || !isThemedIconsEnabled()) return;
        boolean updated = false;
        for (AppInfo a : folder.apps) {
            if (a != null && a.themedIcon == null) {
                ensureAppThemedIconReady(a);
                updated = true;
            }
        }
        if (updated) {
            folder.invalidateIconCache();
        }
    }

    private Drawable getThemedDragDrawable(LauncherItem item) {
        if (item == null) return null;
        boolean themed = isThemedIconsEnabled();
        if (themed) {
            if (item.type == LauncherItem.TYPE_APP && item.appInfo != null) {
                ensureAppThemedIconReady(item.appInfo);
            } else if (item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null) {
                ensureFolderAppsThemedReady(item.folderInfo);
            }
        }
        return item.getIcon(this, themed);
    }

    private void capturePreReorderSnapshotIfNeeded() {
        if (preReorderPagesSnapshot != null) return;
        preReorderPagesSnapshot = new ArrayList<>(pages.size());
        for (List<LauncherItem> p : pages) {
            preReorderPagesSnapshot.add(new ArrayList<>(p));
        }
    }

    private void restorePreReorderSnapshot(boolean animate) {
        if (!isLiveReorderActive || preReorderPagesSnapshot == null) {
            resetLiveReorderTracking();
            return;
        }
        final int pageToRestore = liveReorderPage;
        final List<List<LauncherItem>> saved = preReorderPagesSnapshot;
        resetLiveReorderTracking();
        Runnable applyRestore = new Runnable() {
            @Override
            public void run() {
                for (int p = 0; p < pages.size() && p < saved.size(); p++) {
                    List<LauncherItem> target = pages.get(p);
                    List<LauncherItem> src = saved.get(p);
                    target.clear();
                    target.addAll(src);
                }
            }
        };
        if (animate && pageToRestore >= 0 && pageToRestore < pageGridViews.size()) {
            applyAnimatedGridMutation(pageToRestore, applyRestore, -1);
        } else {
            applyRestore.run();
            for (HomeItemAdapter adapter : pageAdapters) {
                adapter.notifyDataSetChanged();
            }
        }
    }

    private boolean canMergeIntoTarget(LauncherItem dragged, LauncherItem target) {
        if (dragged == null || target == null) return false;
        if (dragged.type != LauncherItem.TYPE_APP || dragged.appInfo == null) return false;
        if (target.type == LauncherItem.TYPE_FOLDER) return true;
        if (target.type == LauncherItem.TYPE_APP && target.appInfo != null) {
            return !dragged.appInfo.packageName.equals(target.appInfo.packageName);
        }
        return false;
    }

    private boolean isTouchInFolderCore(GridView gv, int pos, int localX, int localY) {
        if (gv == null || pos < 0) return false;
        int childIdx = pos - gv.getFirstVisiblePosition();
        View targetChild = (childIdx >= 0 && childIdx < gv.getChildCount()) ? gv.getChildAt(childIdx) : null;
        if (targetChild == null || targetChild.getWidth() <= 0 || targetChild.getHeight() <= 0) return false;
        float relX = (localX - targetChild.getLeft()) / (float) targetChild.getWidth();
        float relY = (localY - targetChild.getTop()) / (float) targetChild.getHeight();
        float iconCenterY = isHideHomeLabelsEnabled() ? 0.50f : 0.43f;
        float distNorm = (float) Math.hypot(relX - 0.50f, relY - iconCenterY);
        return distNorm <= FOLDER_CORE_MAX_RATIO;
    }

    private float getRelativeCellX(GridView gv, int pos, int localX) {
        if (gv == null || pos < 0) return 0.5f;
        int childIdx = pos - gv.getFirstVisiblePosition();
        View targetChild = (childIdx >= 0 && childIdx < gv.getChildCount()) ? gv.getChildAt(childIdx) : null;
        if (targetChild == null || targetChild.getWidth() <= 0) return 0.5f;
        return (localX - targetChild.getLeft()) / (float) targetChild.getWidth();
    }

    private void scheduleLiveReorderAt(final int pageIdx, final int targetPos, final float relX) {
        if (pendingReorderTargetPos == targetPos && pendingReorderRunnable != null) return;
        cancelPendingReorderHover();
        pendingReorderTargetPos = targetPos;
        pendingReorderRunnable = new Runnable() {
            @Override
            public void run() {
                pendingReorderRunnable = null;
                pendingReorderTargetPos = -1;
                if (!isDragActive || currentPage != pageIdx) return;
                if (activeDropZone != DROP_ZONE_NONE) return;
                performMoveAsideAt(pageIdx, targetPos, relX, false, -1);
            }
        };
        mainHandler.postDelayed(pendingReorderRunnable, REORDER_DWELL_DELAY_MS);
    }

    private String getItemAnimKey(LauncherItem item) {
        if (item == null) return null;
        if (item.type == LauncherItem.TYPE_APP && item.appInfo != null) {
            return "app:" + item.appInfo.packageName + "#" + System.identityHashCode(item);
        }
        if (item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null) {
            return "folder:" + item.folderInfo.id;
        }
        if (item.type == LauncherItem.TYPE_SHORTCUT && item.shortcutId != null) {
            return "shortcut:" + item.shortcutPackage + "/" + item.shortcutId + "#" + System.identityHashCode(item);
        }
        return "item:" + System.identityHashCode(item);
    }

    private void applyAnimatedGridMutation(final int pageIdx, final Runnable mutator, final int settledPos) {
        if (pageIdx < 0 || pageIdx >= pageGridViews.size() || pageIdx >= pageAdapters.size()) {
            mutator.run();
            return;
        }
        final GridView gv = pageGridViews.get(pageIdx);
        final HomeItemAdapter adapter = pageAdapters.get(pageIdx);
        if (gv == null || adapter == null) {
            mutator.run();
            return;
        }

        final java.util.Map<String, float[]> oldPositions = new java.util.HashMap<>();
        int firstVis = gv.getFirstVisiblePosition();
        for (int i = 0; i < gv.getChildCount(); i++) {
            View child = gv.getChildAt(i);
            LauncherItem item = adapter.getItem(firstVis + i);
            if (child != null && item != null) {
                String key = getItemAnimKey(item);
                if (key != null) {
                    oldPositions.put(key, new float[]{
                            child.getLeft() + child.getTranslationX(),
                            child.getTop() + child.getTranslationY()
                    });
                }
            }
        }

        mutator.run();
        adapter.notifyDataSetChanged();

        gv.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                gv.getViewTreeObserver().removeOnPreDrawListener(this);
                int fVis = gv.getFirstVisiblePosition();
                for (int i = 0; i < gv.getChildCount(); i++) {
                    View child = gv.getChildAt(i);
                    if (child == null) continue;
                    int pos = fVis + i;
                    LauncherItem item = adapter.getItem(pos);
                    if (pos == settledPos && item != null) {
                        UiMotion.animateSpringGridSettle(child, 0.76f, 0.55f);
                        continue;
                    }
                    if (item != null) {
                        String key = getItemAnimKey(item);
                        float[] oldCoords = key != null ? oldPositions.get(key) : null;
                        if (oldCoords != null) {
                            float dx = oldCoords[0] - child.getLeft();
                            float dy = oldCoords[1] - child.getTop();
                            if (Math.abs(dx) > 1f || Math.abs(dy) > 1f) {
                                UiMotion.animateSpringTranslationToZero(child, dx, dy);
                            }
                        }
                    } else if (isDragActive && isLiveReorderActive && pageIdx == liveReorderPage && pos == liveReorderVacatedSlot) {
                        child.setBackgroundResource(R.drawable.drop_target_bg);
                    }
                }
                return true;
            }
        });
    }

    private boolean performMoveAsideAt(
            final int pageIdx,
            final int targetPos,
            final float relX,
            final boolean commitOnDrop,
            final int droppedSettlePos) {
        if (pageIdx < 0 || pageIdx >= pages.size()) return false;
        final List<LauncherItem> pageList = pages.get(pageIdx);
        if (targetPos < 0 || targetPos >= pageList.size()) return false;

        if (!commitOnDrop) {
            capturePreReorderSnapshotIfNeeded();
            if (isLiveReorderActive && liveReorderPage != pageIdx) {
                restorePreReorderSnapshot(true);
            }
        }

        final boolean vacateOriginNow = !isLiveReorderActive
                && !dragStartedFromDrawer
                && dragSourcePage == pageIdx
                && dragSourcePosition >= 0
                && dragSourcePosition < pageList.size();

        int cols = getGridColumns();
        final List<Integer> usableSlots = new ArrayList<>();
        int targetUsableIdx = -1;
        for (int s = 0; s < pageList.size(); s++) {
            if (!isCellOccupiedByOverlay(pageIdx, s % cols, s / cols, -1, false)) {
                if (s == targetPos) {
                    targetUsableIdx = usableSlots.size();
                }
                usableSlots.add(s);
            }
        }
        if (targetUsableIdx < 0 || pageList.get(targetPos) == null) return false;

        // Treat dragged origin cell on this page as logically empty when scanning space
        int forwardEmptyU = -1;
        for (int u = targetUsableIdx + 1; u < usableSlots.size(); u++) {
            int slot = usableSlots.get(u);
            if (pageList.get(slot) == null || (vacateOriginNow && slot == dragSourcePosition)) {
                forwardEmptyU = u;
                break;
            }
        }
        int backwardEmptyU = -1;
        for (int u = targetUsableIdx - 1; u >= 0; u--) {
            int slot = usableSlots.get(u);
            if (pageList.get(slot) == null || (vacateOriginNow && slot == dragSourcePosition)) {
                backwardEmptyU = u;
                break;
            }
        }

        boolean shiftForward;
        if (forwardEmptyU < 0 && backwardEmptyU < 0) {
            if (!commitOnDrop) {
                // On live hover when page is 100% full, wait until drop to overflow last item to next page
                return false;
            }
            shiftForward = true;
        } else if (backwardEmptyU < 0) {
            shiftForward = true;
        } else if (forwardEmptyU < 0) {
            shiftForward = false;
        } else if (relX < 0.42f) {
            shiftForward = true;
        } else {
            int distFwd = forwardEmptyU - targetUsableIdx;
            int distBwd = targetUsableIdx - backwardEmptyU;
            shiftForward = (distFwd <= distBwd);
        }

        if (vacateOriginNow && dragSourceView != null) {
            dragSourceView.setAlpha(1.0f);
            resetIconScaleTarget(dragSourceView);
            dragSourceView = null;
        }

        final int fTargetU = targetUsableIdx;
        final int fForwardEmptyU = forwardEmptyU;
        final int fBackwardEmptyU = backwardEmptyU;
        final boolean fShiftForward = shiftForward;

        clearHoverHighlight();
        applyAnimatedGridMutation(pageIdx, new Runnable() {
            @Override
            public void run() {
                if (vacateOriginNow) {
                    pageList.set(dragSourcePosition, null);
                }
                if (fShiftForward) {
                    if (fForwardEmptyU < 0) {
                        // Entire page is full on drop: cascade full rows forward & spill last usable item to next page
                        int lastSlot = usableSlots.get(usableSlots.size() - 1);
                        LauncherItem overflowed = pageList.get(lastSlot);
                        for (int u = usableSlots.size() - 1; u > fTargetU; u--) {
                            pageList.set(usableSlots.get(u), pageList.get(usableSlots.get(u - 1)));
                        }
                        pageList.set(targetPos, null);
                        if (overflowed != null) {
                            placeOverflowedItemNextPage(pageIdx, overflowed);
                        }
                    } else {
                        for (int u = fForwardEmptyU; u > fTargetU; u--) {
                            pageList.set(usableSlots.get(u), pageList.get(usableSlots.get(u - 1)));
                        }
                        pageList.set(targetPos, null);
                    }
                } else {
                    for (int u = fBackwardEmptyU; u < fTargetU; u++) {
                        pageList.set(usableSlots.get(u), pageList.get(usableSlots.get(u + 1)));
                    }
                    pageList.set(targetPos, null);
                }

                if (commitOnDrop && draggedItem != null) {
                    pageList.set(targetPos, draggedItem);
                } else {
                    isLiveReorderActive = true;
                    liveReorderPage = pageIdx;
                    liveReorderVacatedSlot = targetPos;
                    lastLiveReorderTimeMs = SystemClock.uptimeMillis();
                }
            }
        }, droppedSettlePos);

        if (!commitOnDrop && rootLayout != null) {
            rootLayout.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        }
        return true;
    }

    private void placeOverflowedItemNextPage(int fromPageIdx, LauncherItem overflowed) {
        if (overflowed == null) return;
        int targetPage = fromPageIdx + 1;
        int freeSlot = (targetPage < pages.size()) ? findFirstEmptySlot(targetPage) : -1;
        if (targetPage >= pages.size() || freeSlot == -1) {
            targetPage = addNewPage();
            freeSlot = findFirstEmptySlot(targetPage);
            if (freeSlot == -1) freeSlot = 0;
        }
        pages.get(targetPage).set(freeSlot, overflowed);
    }

    private void endDrag(float rawX, float rawY) {
        clearHoverHighlight();
        hideAllGhostPreviews();
        isPrimaryPointerDown = false;
        cancelPendingLongPressRunnables();

        float dropDensity = getResources().getDisplayMetrics().density;
        boolean dropBarVisible = (llDropTargetsBar != null && llDropTargetsBar.getVisibility() == View.VISIBLE);
        boolean hitRemoveDrop = dropBarVisible && (activeDropZone == DROP_ZONE_REMOVE
                || isDropTargetHit(dropTargetRemove, rawX, rawY, dropDensity));
        boolean hitUninstallDrop = dropBarVisible && (activeDropZone == DROP_ZONE_UNINSTALL
                || isDropTargetHit(dropTargetUninstall, rawX, rawY, dropDensity));
        activeDropZone = DROP_ZONE_NONE;

        if (ivFloatingDrag != null) {
            ivFloatingDrag.animate().rotation(0f).scaleX(1.0f).scaleY(1.0f).setDuration(160).start();
        }

        if (llDropTargetsBar != null) {
            llDropTargetsBar.setVisibility(View.GONE);
        }
        if (dropTargetRemove != null) {
            dropTargetRemove.setVisibility(View.VISIBLE);
            unhighlightDropTarget(dropTargetRemove, R.drawable.drop_target_bg);
        }
        if (dropTargetUninstall != null) {
            dropTargetUninstall.setVisibility(View.VISIBLE);
            unhighlightDropTarget(dropTargetUninstall, R.drawable.drop_target_bg);
        }

        if (dragSourceView != null) {
            dragSourceView.setAlpha(1.0f);
            resetIconScaleTarget(dragSourceView);
            if (hitRemoveDrop || activeDropZone == DROP_ZONE_REMOVE) {
                UiMotion.animateReturnOvershoot(dragSourceView);
            }
        }
        if (dragOverlay != null) {
            dragOverlay.setVisibility(View.GONE);
        }

        isDragActive = false;
        edgeHoldStartTime = 0L;
        pendingEdgeDirection = 0;

        boolean fromDrawer = dragStartedFromDrawer;
        dragStartedFromDrawer = false;

        if (!dragMoved) {
            boolean wasPendingFolderPopup = (pendingFolderDragPopup != null || pendingDragFolder != null);
            clearPendingFolderDragState();
            recycleWidgetDragSnapshot();
            Log.d("PixelDrag", "endDrag without move: activating widget focus/popup if widget");
            if (draggedSpecialItem != SPECIAL_ITEM_NONE) {
                int sType = draggedSpecialItem;
                int wId = draggedWidgetId;
                draggedSpecialItem = SPECIAL_ITEM_NONE;
                draggedWidgetId = -1;
                draggedWidgetSourcePage = -1;
                if (dragSourceView != null) {
                    dragSourceView.setAlpha(1.0f);
                    resetIconScaleTarget(dragSourceView);
                }
                if (sType == SPECIAL_ITEM_WIDGET && wId != -1 && wId != -999) {
                    resizingWidgetId = wId;
                    renderAllSavedWidgets();
                }
                return;
            }
            if (wasPendingFolderPopup) {
                activeHoldPopup = null;
                return;
            }
            // If menu was already popped immediately during hold, leave it open cleanly on release.
            if (activeHoldPopup != null) {
                boolean alreadyOpen = false;
                try {
                    alreadyOpen = activeHoldPopup.isShowing();
                } catch (Throwable ignored) {}
                activeHoldPopup = null;
                if (alreadyOpen) {
                    return;
                }
            }
            if (fromDrawer && draggedItem != null && draggedItem.type == LauncherItem.TYPE_APP && draggedItem.appInfo != null) {
                View anchor = (dragSourceView != null && dragSourceView.isAttachedToWindow()) ? dragSourceView : rootLayout;
                showPixelPopup(anchor, draggedItem.appInfo, -1, -1);
                return;
            }
            if (dragSourcePage == -1 && draggedItem != null) {
                addItemToCurrentPage(draggedItem);
            }
            if (dragSourcePage == DRAG_SOURCE_DOCK) {
                if (dragSourceView != null) dragSourceView.setAlpha(1.0f);
                if (draggedItem != null && draggedItem.appInfo != null) {
                    showDockOptionsPopup(dragSourceView, dragSourcePosition, draggedItem.appInfo);
                }
                return;
            }
            if (draggedItem != null) {
                if (draggedItem.type == LauncherItem.TYPE_APP && draggedItem.appInfo != null) {
                    showPixelPopup(dragSourceView, draggedItem.appInfo, dragSourcePage, dragSourcePosition);
                } else if (draggedItem.type == LauncherItem.TYPE_FOLDER && draggedItem.folderInfo != null) {
                    showFolderOptionsPopup(dragSourceView, draggedItem.folderInfo, dragSourcePage, dragSourcePosition);
                }
            }
            return;
        }

        if (pendingFolderDragPopup != null) {
            FloatingGlassPopup popupToDismiss = pendingFolderDragPopup;
            clearPendingFolderDragState();
            try {
                popupToDismiss.dismiss();
            } catch (Exception ignored) {}
        } else {
            clearPendingFolderDragState();
        }

        float dragScaleX = isWindowModeActive ? windowScaleX : 1.0f;
        float dragScaleY = isWindowModeActive ? windowScaleY : 1.0f;
        exitPageWindowMode();

        // Check if dropped onto page chips
        int droppedChipIdx = -1;
        for (int c = 0; c < dragChipViews.size(); c++) {
            if (isTouchInsideView(dragChipViews.get(c), rawX, rawY, 8f)) {
                droppedChipIdx = c;
                break;
            }
        }
        int targetPage = (droppedChipIdx >= 0 && droppedChipIdx < pages.size()) ? droppedChipIdx : currentPage;

        if (draggedSpecialItem != SPECIAL_ITEM_NONE) {
            int specialType = draggedSpecialItem;
            int widgetId = draggedWidgetId;
            int widgetSrcPage = draggedWidgetSourcePage;
            int spanCols = draggedWidgetSpanCols;
            int spanRows = draggedWidgetSpanRows;
            String wLabel = draggedWidgetLabel;
            draggedSpecialItem = SPECIAL_ITEM_NONE;
            draggedWidgetId = -1;
            draggedWidgetSourcePage = -1;

            float screenH = getScreenHeight();

            if (specialType == SPECIAL_ITEM_SEARCH_BAR) {
                if (hitRemoveDrop) {
                    setSearchBarVisible(false);
                    Toast.makeText(this, "Removed Google Search Bar", Toast.LENGTH_SHORT).show();
                } else if (rawY < screenH * 0.5f) {
                    setSearchBarTop(true);
                    Toast.makeText(this, "Moved Google Search Bar Up", Toast.LENGTH_SHORT).show();
                } else {
                    setSearchBarTop(false);
                    Toast.makeText(this, "Moved Google Search Bar Down", Toast.LENGTH_SHORT).show();
                }
                return;
            } else if (specialType == SPECIAL_ITEM_CALENDAR) {
                if (hitRemoveDrop) {
                    setAtAGlanceVisible(false);
                    Toast.makeText(this, "Removed Calendar from Home screen", Toast.LENGTH_SHORT).show();
                } else {
                    setAtAGlancePlacement(targetPage, 0, 0);
                    Toast.makeText(this, "Placed At a Glance on Page " + (targetPage + 1), Toast.LENGTH_SHORT).show();
                }
                return;
            } else if (specialType == SPECIAL_ITEM_WIDGET) {
                recycleWidgetDragSnapshot();
                if (pendingPickerWidgetInfo != null) {
                    AppWidgetProviderInfo pickedInfo = pendingPickerWidgetInfo;
                    pendingPickerWidgetInfo = null;
                    if (!hitRemoveDrop) {
                        GridView targetGv = (targetPage >= 0 && targetPage < pageGridViews.size()) ? pageGridViews.get(targetPage) : null;
                        int[] desired = (droppedChipIdx >= 0 || targetGv == null)
                                ? new int[]{0, 0}
                                : computeDropGridOrigin(targetGv, rawX, rawY, spanCols, spanRows);
                        int[] best = findBestOverlaySlot(targetPage, desired[0], desired[1], spanCols, spanRows, -1, false);
                        pendingPickerWidgetDropPage = targetPage;
                        pendingPickerWidgetDropCol = best[0];
                        pendingPickerWidgetDropRow = best[1];
                        pendingPickerWidgetSpanC = spanCols;
                        pendingPickerWidgetSpanR = spanRows;
                        hasPendingPickerDropSpot = true;
                        if (droppedChipIdx >= 0) scrollToPage(targetPage);
                        pickSpecificWidget(pickedInfo);
                    }
                    return;
                }
                if (hitRemoveDrop) {
                    removeWidgetFromPage(widgetSrcPage, widgetId);
                    Toast.makeText(this, "Removed " + wLabel, Toast.LENGTH_SHORT).show();
                } else {
                    PlacedWidget stackTarget = (droppedChipIdx < 0)
                            ? findOverlapWidgetStackTarget(targetPage, rawX, rawY, widgetId)
                            : null;
                    if (stackTarget != null) {
                        mergeWidgetsIntoStack(widgetId, stackTarget);
                        pruneEmptyTrailingPages();
                        savePages();
                        refreshAllPages();
                        Toast.makeText(this, "Stacked " + wLabel + " (" + stackTarget.stackIds.size() + " widgets)", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    GridView targetGv = (targetPage >= 0 && targetPage < pageGridViews.size()) ? pageGridViews.get(targetPage) : null;
                    int[] desired = (droppedChipIdx >= 0 || targetGv == null)
                            ? new int[]{0, 0}
                            : computeDropGridOrigin(targetGv, rawX, rawY, spanCols, spanRows);
                    int[] best = findBestOverlaySlot(targetPage, desired[0], desired[1], spanCols, spanRows, widgetId, false);
                    pushAppsOutOfOverlayRect(targetPage, best[0], best[1], spanCols, spanRows);
                    updateWidgetPlacement(widgetId, targetPage, best[0], best[1], spanCols, spanRows);
                    pruneEmptyTrailingPages();
                    savePages();
                    refreshAllPages();
                    if (droppedChipIdx >= 0) scrollToPage(targetPage);
                    Toast.makeText(this, "Placed " + wLabel + " on Page " + (targetPage + 1) + " (Row " + (best[1] + 1) + ")", Toast.LENGTH_SHORT).show();
                }
                return;
            }
        }

        if (draggedItem == null) return;

        // Check if dropped onto Remove / Cancel target (does not uninstall the app)
        if (hitRemoveDrop) {
            restorePreReorderSnapshot(false);
            if (fromDrawer) {
                if (dragSourceView != null) UiMotion.animateReturnOvershoot(dragSourceView);
                Toast.makeText(this, "Cancelled", Toast.LENGTH_SHORT).show();
                return;
            }
            if (dragSourcePage == DRAG_SOURCE_DOCK) {
                setDockApp(dragSourcePosition, null);
                Toast.makeText(this, "Removed " + draggedItem.getLabel() + " from Dock", Toast.LENGTH_SHORT).show();
            } else if (dragSourcePage >= 0 && dragSourcePosition >= 0 && dragSourcePage < pages.size()) {
                pages.get(dragSourcePage).set(dragSourcePosition, null);
                pruneEmptyTrailingPages();
                savePages();
                refreshAllPages();
                Toast.makeText(this, "Removed " + draggedItem.getLabel() + " from Home screen", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, draggedItem.getLabel() + " is not on Home screen", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        // Check if dropped onto Uninstall target: prompt system uninstaller first; only remove shortcuts when Android confirms removal
        if (hitUninstallDrop) {
            restorePreReorderSnapshot(false);
            if (draggedItem.type == LauncherItem.TYPE_APP && draggedItem.appInfo != null) {
                requestAppUninstall(draggedItem.appInfo);
            } else if (draggedItem.type == LauncherItem.TYPE_FOLDER) {
                Toast.makeText(this, "Cannot uninstall a folder", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        // Check if dropped onto dock
        View dockContainer = findViewById(R.id.dock_icons);
        if (LawnchairPrefsHelper.isShowDock(this) && dockContainer != null && isTouchInsideView(dockContainer, rawX, rawY, 8f)) {
            restorePreReorderSnapshot(false);
            if (draggedItem.type == LauncherItem.TYPE_APP && draggedItem.appInfo != null) {
                int dockCount = LawnchairPrefsHelper.getDockIconCount(this);
                int[] dockLoc = new int[2];
                dockContainer.getLocationOnScreen(dockLoc);
                float relX = rawX - dockLoc[0];
                int slot = (int) (relX / (dockContainer.getWidth() / (float) dockCount));
                slot = Math.max(0, Math.min(dockCount - 1, slot));

                AppInfo existingDockApp = (slot < dockApps.size()) ? dockApps.get(slot) : null;

                if (dragSourcePage == DRAG_SOURCE_DOCK) {
                    int srcSlot = dragSourcePosition;
                    if (srcSlot >= 0 && srcSlot < 5 && srcSlot != slot) {
                        dockApps.set(srcSlot, existingDockApp);
                        dockApps.set(slot, draggedItem.appInfo);
                        saveDockApps();
                        renderDock();
                        Toast.makeText(this, "Reordered dock", Toast.LENGTH_SHORT).show();
                    }
                } else {
                    if (dragSourcePage >= 0 && dragSourcePosition >= 0 && dragSourcePage < pages.size()) {
                        pages.get(dragSourcePage).set(dragSourcePosition, existingDockApp != null ? new LauncherItem(existingDockApp) : null);
                        savePages();
                        refreshAllPages();
                    }
                    setDockApp(slot, draggedItem.appInfo);
                    Toast.makeText(this, "Placed " + draggedItem.getLabel() + " in Dock slot " + (slot + 1), Toast.LENGTH_SHORT).show();
                }
            } else if (draggedItem.type == LauncherItem.TYPE_FOLDER) {
                Toast.makeText(this, "Dock slots only support apps", Toast.LENGTH_SHORT).show();
            }
            pruneEmptyTrailingPages();
            savePages();
            refreshAllPages();
            return;
        }

        // Check if dropped onto page chips
        if (droppedChipIdx >= 0 && droppedChipIdx < pages.size()) {
            restorePreReorderSnapshot(false);
            int targetSlot = findFirstEmptySlot(droppedChipIdx);
            if (targetSlot != -1) {
                if (dragSourcePage == DRAG_SOURCE_DOCK) {
                    setDockApp(dragSourcePosition, null);
                } else if (dragSourcePage >= 0 && dragSourcePosition >= 0 && dragSourcePage < pages.size()) {
                    pages.get(dragSourcePage).set(dragSourcePosition, null);
                }
                pages.get(droppedChipIdx).set(targetSlot, draggedItem);
                pruneEmptyTrailingPages();
                savePages();
                refreshAllPages();
                scrollToPage(droppedChipIdx);
                Toast.makeText(this, "Moved " + draggedItem.getLabel() + " to Page " + (droppedChipIdx + 1), Toast.LENGTH_SHORT).show();
                return;
            }
        } else if (dragChipDotsView != null && isTouchInsideView(dragChipDotsView, rawX, rawY, 8f)) {
            restorePreReorderSnapshot(false);
            int np = addNewPage();
            if (dragSourcePage == DRAG_SOURCE_DOCK) {
                setDockApp(dragSourcePosition, null);
            } else if (dragSourcePage >= 0 && dragSourcePosition >= 0 && dragSourcePage < pages.size()) {
                pages.get(dragSourcePage).set(dragSourcePosition, null);
            }
            pages.get(np).set(0, draggedItem);
            pruneEmptyTrailingPages();
            savePages();
            refreshAllPages();
            scrollToPage(np);
            Toast.makeText(this, "Moved " + draggedItem.getLabel() + " to new Page " + (np + 1), Toast.LENGTH_SHORT).show();
            return;
        }

        if (currentPage < 0 || currentPage >= pageGridViews.size()) return;
        GridView gv = pageGridViews.get(currentPage);
        if (gv == null) return;

        int localX = getLocalX(gv, rawX, dragScaleX);
        int localY = getLocalY(gv, rawY, dragScaleY);

        List<LauncherItem> currPageList = pages.get(currentPage);
        int dropPos = findItemPositionAt(gv, localX, localY, currPageList.size());
        int gridCols = getGridColumns();

        if (dropPos < 0 || dropPos >= currPageList.size()
                || isCellOccupiedByOverlay(currentPage, dropPos % gridCols, dropPos / gridCols, -1, false)) {
            dropPos = findFirstEmptySlot(currentPage);
            if (dropPos == -1) {
                int np = addNewPage();
                currentPage = np;
                dropPos = findFirstEmptySlot(currentPage);
                if (dropPos == -1) dropPos = 0;
                currPageList = pages.get(currentPage);
            }
        }

        if (isLiveReorderActive && liveReorderPage != currentPage) {
            restorePreReorderSnapshot(false);
        }

        LauncherItem targetItem = currPageList.get(dropPos);
        boolean isSame = (!isLiveReorderActive && currentPage == dragSourcePage && dropPos == dragSourcePosition);

        Log.d("PixelDrag", "endDrag drop: dropPos=" + dropPos + " page=" + currentPage + " item=" + draggedItem.getLabel());

        if (isSame) {
            resetLiveReorderTracking();
            pruneEmptyTrailingPages();
            savePages();
            refreshAllPages();
            return;
        }

        if (targetItem != null) {
            boolean canFolder = canMergeIntoTarget(draggedItem, targetItem);
            boolean inFolderCore = canFolder && isTouchInFolderCore(gv, dropPos, localX, localY);
            if (inFolderCore) {
                resetLiveReorderTracking();
                if (dragSourcePage == DRAG_SOURCE_DOCK) {
                    setDockApp(dragSourcePosition, null);
                }
                if (targetItem.type == LauncherItem.TYPE_FOLDER) {
                    addAppToFolder(currentPage, dropPos, targetItem, draggedItem);
                    return;
                } else if (targetItem.type == LauncherItem.TYPE_APP && draggedItem.type == LauncherItem.TYPE_APP) {
                    createFolderWithItems(currentPage, dropPos, targetItem, draggedItem);
                    return;
                }
            }

            // Reorder / move aside across rows (including folder-onto-item and edge-zone drops)
            float relX = getRelativeCellX(gv, dropPos, localX);
            if (dragSourcePage == DRAG_SOURCE_DOCK) {
                setDockApp(dragSourcePosition, null);
            } else if (dragSourcePage >= 0 && dragSourcePage < pages.size() && dragSourcePage != currentPage) {
                List<LauncherItem> srcList = pages.get(dragSourcePage);
                if (dragSourcePosition >= 0 && dragSourcePosition < srcList.size()) {
                    srcList.set(dragSourcePosition, null);
                }
            }
            if (performMoveAsideAt(currentPage, dropPos, relX, true, dropPos)) {
                resetLiveReorderTracking();
                pruneEmptyTrailingPages();
                savePages();
                refreshGlanceDateText();
                renderAllSavedWidgets();
                updatePageDots(currentPage);
                int row = (dropPos / getGridColumns()) + 1;
                int col = (dropPos % getGridColumns()) + 1;
                Toast.makeText(this, "Placed " + draggedItem.getLabel() + " (Row " + row + ", Col " + col + ")", Toast.LENGTH_SHORT).show();
                return;
            }

            dropPos = findFirstEmptySlot(currentPage);
            if (dropPos == -1) {
                int np = addNewPage();
                currentPage = np;
                currPageList = pages.get(currentPage);
                dropPos = 0;
            }
        }

        // Dropped on empty slot (or slot vacated during live move-aside)
        final boolean wasLiveReorderedHere = isLiveReorderActive && liveReorderPage == currentPage;
        if (dragSourcePage == DRAG_SOURCE_DOCK) {
            setDockApp(dragSourcePosition, null);
        } else if (dragSourcePage >= 0 && dragSourcePage < pages.size() && !wasLiveReorderedHere) {
            List<LauncherItem> srcList = pages.get(dragSourcePage);
            if (dragSourcePosition >= 0 && dragSourcePosition < srcList.size()) {
                srcList.set(dragSourcePosition, null);
            }
        }

        if (!wasLiveReorderedHere) {
            if (draggedItem.type == LauncherItem.TYPE_APP && draggedItem.appInfo != null) {
                removeAppFromAllPages(draggedItem.appInfo.packageName);
            } else if (draggedItem.type == LauncherItem.TYPE_FOLDER && draggedItem.folderInfo != null) {
                removeFolderFromAllPages(draggedItem.folderInfo.id);
            }
        } else {
            // Ensure no leftover duplicate exists on other pages
            for (int p = 0; p < pages.size(); p++) {
                if (p == currentPage) continue;
                List<LauncherItem> other = pages.get(p);
                for (int i = 0; i < other.size(); i++) {
                    LauncherItem it = other.get(i);
                    if (it == draggedItem
                            || (it != null && draggedItem.type == LauncherItem.TYPE_APP && it.type == LauncherItem.TYPE_APP
                                && it.appInfo != null && draggedItem.appInfo != null
                                && it.appInfo.packageName.equals(draggedItem.appInfo.packageName))
                            || (it != null && draggedItem.type == LauncherItem.TYPE_FOLDER && it.type == LauncherItem.TYPE_FOLDER
                                && it.folderInfo != null && draggedItem.folderInfo != null
                                && it.folderInfo.id.equals(draggedItem.folderInfo.id))) {
                        other.set(i, null);
                    }
                }
            }
        }

        resetLiveReorderTracking();
        final int finalDropPos = dropPos;
        final List<LauncherItem> finalPageList = currPageList;
        applyAnimatedGridMutation(currentPage, new Runnable() {
            @Override
            public void run() {
                finalPageList.set(finalDropPos, draggedItem);
            }
        }, finalDropPos);
        pruneEmptyTrailingPages();
        savePages();
        refreshGlanceDateText();
        renderAllSavedWidgets();
        updatePageDots(currentPage);

        int row = (dropPos / getGridColumns()) + 1;
        int col = (dropPos % getGridColumns()) + 1;
        Toast.makeText(this, "Placed " + draggedItem.getLabel() + " (Row " + row + ", Col " + col + ")", Toast.LENGTH_SHORT).show();
    }

    private void cleanupFoldersOnAllPages() {
        for (int p = 0; p < pages.size(); p++) {
            List<LauncherItem> list = pages.get(p);
            for (int i = 0; i < list.size(); i++) {
                LauncherItem item = list.get(i);
                if (item != null && item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null) {
                    if (item.folderInfo.apps.isEmpty()) {
                        list.set(i, null);
                    } else if (item.folderInfo.apps.size() == 1) {
                        list.set(i, new LauncherItem(item.folderInfo.apps.get(0)));
                    }
                }
            }
        }
    }

    private void removeAppFromAllPages(String packageName) {
        removeAppFromAllPagesExcept(packageName, null);
    }

    private void removeAppFromAllPagesExcept(String packageName, String preserveFolderId) {
        if (packageName == null) return;
        for (int p = 0; p < pages.size(); p++) {
            List<LauncherItem> list = pages.get(p);
            for (int i = 0; i < list.size(); i++) {
                LauncherItem item = list.get(i);
                if (item != null) {
                    if (item.type == LauncherItem.TYPE_APP && item.appInfo != null &&
                            packageName.equals(item.appInfo.packageName)) {
                        list.set(i, null);
                    } else if (item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null) {
                        if (preserveFolderId != null && preserveFolderId.equals(item.folderInfo.id)) {
                            continue;
                        }
                        for (int a = item.folderInfo.apps.size() - 1; a >= 0; a--) {
                            if (packageName.equals(item.folderInfo.apps.get(a).packageName)) {
                                item.folderInfo.apps.remove(a);
                                item.folderInfo.invalidateIconCache();
                            }
                        }
                    }
                }
            }
        }
        cleanupFoldersOnAllPages();
    }

    private void removeFolderFromAllPages(String folderId) {
        if (folderId == null) return;
        for (int p = 0; p < pages.size(); p++) {
            List<LauncherItem> list = pages.get(p);
            for (int i = 0; i < list.size(); i++) {
                LauncherItem item = list.get(i);
                if (item != null && item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null &&
                        folderId.equals(item.folderInfo.id)) {
                    list.set(i, null);
                }
            }
        }
    }

    private void createFolderWithItems(int pageIdx, int dropPos, LauncherItem targetItem, LauncherItem draggedItem) {
        if (targetItem == null || draggedItem == null) return;
        if (targetItem.appInfo == null || draggedItem.appInfo == null) return;
        if (targetItem.appInfo.packageName.equals(draggedItem.appInfo.packageName)) return;

        ensureAppThemedIconReady(targetItem.appInfo);
        ensureAppThemedIconReady(draggedItem.appInfo);
        List<AppInfo> pair = new ArrayList<>(2);
        pair.add(targetItem.appInfo);
        pair.add(draggedItem.appInfo);
        String smartName = ProfileHelper.suggestPixelFolderName(this, pair);

        FolderInfo folder = new FolderInfo(UUID.randomUUID().toString(), smartName);
        folder.apps.add(targetItem.appInfo);
        folder.apps.add(draggedItem.appInfo);

        if (dragSourcePage >= 0 && dragSourcePage < pages.size()) {
            List<LauncherItem> srcList = pages.get(dragSourcePage);
            if (dragSourcePosition >= 0 && dragSourcePosition < srcList.size()
                    && srcList.get(dragSourcePosition) == draggedItem) {
                srcList.set(dragSourcePosition, null);
            }
        }

        // Remove both items from all other pages/folders to guarantee ZERO DUPLICATES
        removeAppFromAllPagesExcept(draggedItem.appInfo.packageName, folder.id);
        removeAppFromAllPagesExcept(targetItem.appInfo.packageName, folder.id);

        // Place new folder at dropPos
        if (pageIdx >= 0 && pageIdx < pages.size()) {
            List<LauncherItem> pageList = pages.get(pageIdx);
            if (dropPos >= 0 && dropPos < pageList.size()) {
                pageList.set(dropPos, new LauncherItem(folder));
            }
        }

        pruneEmptyTrailingPages();
        savePages();
        refreshAllPages();
        Toast.makeText(this, "Created folder with " + targetItem.getLabel() + " & " + draggedItem.getLabel(), Toast.LENGTH_SHORT).show();
    }

    private void addAppToFolder(int pageIdx, int dropPos, LauncherItem folderItem, LauncherItem draggedItem) {
        if (folderItem == null || folderItem.folderInfo == null || draggedItem == null || draggedItem.appInfo == null) return;

        if (dragSourcePage >= 0 && dragSourcePage < pages.size()) {
            List<LauncherItem> srcList = pages.get(dragSourcePage);
            if (dragSourcePosition >= 0 && dragSourcePosition < srcList.size()
                    && srcList.get(dragSourcePosition) == draggedItem) {
                srcList.set(dragSourcePosition, null);
            }
        }

        // Remove from all other pages/folders while preserving the target folder itself
        removeAppFromAllPagesExcept(draggedItem.appInfo.packageName, folderItem.folderInfo.id);

        boolean exists = false;
        for (AppInfo a : folderItem.folderInfo.apps) {
            if (a != null && a.packageName.equals(draggedItem.appInfo.packageName)
                    && a.userSerial == draggedItem.appInfo.userSerial) {
                exists = true;
                break;
            }
        }
        if (!exists) {
            ensureAppThemedIconReady(draggedItem.appInfo);
            folderItem.folderInfo.apps.add(draggedItem.appInfo);
            if (LawnchairPrefsHelper.isFolderAutoNameEnabled(this)
                    && (folderItem.folderInfo.name == null
                    || folderItem.folderInfo.name.trim().isEmpty()
                    || "Folder".equals(folderItem.folderInfo.name.trim()))) {
                folderItem.folderInfo.name = ProfileHelper.suggestPixelFolderName(this, folderItem.folderInfo.apps);
            }
            folderItem.folderInfo.invalidateIconCache();
        }

        pruneEmptyTrailingPages();
        savePages();
        refreshAllPages();
        Toast.makeText(this, "Added to " + folderItem.folderInfo.name, Toast.LENGTH_SHORT).show();
    }

    private void removeItemFromPage(int pageIdx, int itemIdx) {
        if (pageIdx >= 0 && pageIdx < pages.size()) {
            List<LauncherItem> list = pages.get(pageIdx);
            if (itemIdx >= 0 && itemIdx < list.size()) {
                LauncherItem removed = list.get(itemIdx);
                list.set(itemIdx, null);
                pruneEmptyTrailingPages();
                savePages();
                refreshAllPages();
                if (removed != null) {
                    Toast.makeText(this, "Removed " + removed.getLabel(), Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    private void addItemToCurrentPage(LauncherItem item) {
        if (item.appInfo != null) {
            removeAppFromAllPages(item.appInfo.packageName);
        }
        if (currentPage >= pages.size()) {
            currentPage = pages.size() - 1;
        }
        int emptySlot = findFirstEmptySlot(currentPage);
        if (emptySlot == -1) {
            int newPage = addNewPage();
            pages.get(newPage).set(0, item);
            currentPage = newPage;
        } else {
            pages.get(currentPage).set(emptySlot, item);
        }
        savePages();
        refreshAllPages();
        scrollToPage(currentPage);
        Toast.makeText(this, "Added to Page " + (currentPage + 1), Toast.LENGTH_SHORT).show();
    }

    private void moveAppToPage(AppInfo app, int fromPage, int fromIdx, int toPage) {
        if (fromPage >= 0 && fromPage < pages.size() && fromIdx >= 0 && fromIdx < pages.get(fromPage).size()) {
            pages.get(fromPage).set(fromIdx, null);
        }
        removeAppFromAllPages(app.packageName);
        if (toPage >= pages.size()) {
            addNewPage();
            toPage = pages.size() - 1;
        }
        int slot = findFirstEmptySlot(toPage);
        if (slot == -1) {
            int newPage = addNewPage();
            toPage = newPage;
            slot = 0;
        }
        pages.get(toPage).set(slot, new LauncherItem(app));
        pruneEmptyTrailingPages();
        savePages();
        refreshAllPages();
        scrollToPage(toPage);
        Toast.makeText(this, "Moved " + app.label + " to Page " + (toPage + 1), Toast.LENGTH_SHORT).show();
    }

    private void registerPopupGlassBlur(FloatingGlassPopup popupWindow) {
        if (popupWindow == null) return;
        activeGlassPopups.add(popupWindow);
        refreshLongPressGlassBlur();
    }

    private void onPixelPopupDismissed(FloatingGlassPopup popupWindow) {
        if (popupWindow != null) {
            activeGlassPopups.remove(popupWindow);
        }
        refreshLongPressGlassBlur();
    }

    private void clearAllPopupGlassBlurs() {
        activeGlassPopups.clear();
        isCustomizationPanelOpeningOrShown = false;
        refreshLongPressGlassBlur();
    }

    private void refreshLongPressGlassBlur() {
        if (Build.VERSION.SDK_INT < 31) return;
        float density = getResources().getDisplayMetrics().density;
        float drawerBlurDp = LauncherTheme.getDrawerBlurRadiusDp(this) * lastDrawerOpenFraction;
        UiMotion.setViewBlurOnlyDp(appDrawer, 0f);
        UiMotion.setViewBlurOnlyDp(homeScreen, 26f * lastDrawerOpenFraction);
        UiMotion.setWindowBackgroundBlurRadius(getWindow(), Math.round(drawerBlurDp * density));
    }

    private void preparePixelPopupWindow(final FloatingGlassPopup popupWindow, float elevationPx) {
        if (popupWindow == null) return;
        float cornerDp = (popupWindow.getWidth() > Math.round(280 * getResources().getDisplayMetrics().density)) ? 28f : 24f;
        popupWindow.setCornerDp(cornerDp);
        popupWindow.setElevation(elevationPx);
        popupWindow.setAnimationStyle(0);
        DisplayRefreshHelper.requestInteractiveBoost(this, true);
        registerPopupGlassBlur(popupWindow);
        popupWindow.setOnDismissListener(new PopupWindow.OnDismissListener() {
            @Override
            public void onDismiss() {
                onPixelPopupDismissed(popupWindow);
            }
        });
    }

    private void bindWorkspaceLensBackdrop(View glassCard) {
        if (glassCard == null) return;
        Drawable bg = glassCard.getBackground();
        if (bg instanceof LiquidGlassEngine.OpticalGlassLensDrawable) {
            if (((LiquidGlassEngine.OpticalGlassLensDrawable) bg).hasOverrideSnapshot()) return;
        } else if (bg instanceof LiquidGlassEngine.PixelBlurSurfaceDrawable) {
            if (((LiquidGlassEngine.PixelBlurSurfaceDrawable) bg).hasOverrideSnapshot()) return;
        } else {
            return;
        }
        View activeDrawer = (drawerController != null && drawerController.isVisibleOrAnimating()) ? appDrawer : null;
        android.graphics.Bitmap snap = LiquidGlassEngine.captureWorkspaceBackdropSnapshot(this, homeScreen, activeDrawer);
        if (snap != null) {
            if (bg instanceof LiquidGlassEngine.OpticalGlassLensDrawable) {
                ((LiquidGlassEngine.OpticalGlassLensDrawable) bg).setOverrideSnapshot(snap);
            } else {
                ((LiquidGlassEngine.PixelBlurSurfaceDrawable) bg).setOverrideSnapshot(glassCard, snap);
            }
        }
    }

    private void bindDrawerSearchLensBackdrop() {
        if (drawerSearchBar == null || drawerSearchLiveBackdrop == null) return;
        Drawable bg = drawerSearchBar.getBackground();
        if (bg instanceof LiquidGlassEngine.OpticalGlassLensDrawable) {
            ((LiquidGlassEngine.OpticalGlassLensDrawable) bg).setLiveRegionBackdrop(drawerSearchLiveBackdrop);
        }
    }

    private void animateAnchoredPopupIn(View popupView, View anchor, int popupX, int popupY, int popupW) {
        animateAnchoredPopupIn(popupView, anchor, popupX, popupY, popupW, null);
    }

    private void animateAnchoredPopupIn(
            View popupView, View anchor, int popupX, int popupY, int popupW, FloatingGlassPopup popupWindow) {
        bindWorkspaceLensBackdrop(popupView);
        float pivotFracX = 0.5f;
        float pivotFracY = 0.88f;
        float startOffsetYDp = 10f;
        if (anchor != null && popupW > 0) {
            int[] pos = new int[2];
            anchor.getLocationOnScreen(pos);
            float anchorCenterX = pos[0] + anchor.getWidth() * 0.5f;
            float anchorCenterY = pos[1] + anchor.getHeight() * 0.5f;
            pivotFracX = Math.max(0.12f, Math.min(0.88f, (anchorCenterX - popupX) / (float) popupW));
            boolean opensBelow = popupY >= anchorCenterY;
            pivotFracY = opensBelow ? 0.08f : 0.92f;
            startOffsetYDp = opensBelow ? -10f : 10f;
        }
        if (popupWindow != null && LauncherTheme.isLiquidGlassIos(this)) {
            popupWindow.enableShrinkOnDismiss(pivotFracX, pivotFracY);
        }
        UiMotion.animatePopIn(popupView, pivotFracX, pivotFracY, startOffsetYDp);
    }

    private FloatingGlassPopup showPixelPopup(final View anchor, final AppInfo app, final int pageIndex, final int itemIndex) {
        LayoutInflater inflater = LayoutInflater.from(this);
        final View popupView = inflater.inflate(R.layout.popup_app_menu, null);

        final FloatingGlassPopup popupWindow = new FloatingGlassPopup(this, popupView,
                (int) (252 * getResources().getDisplayMetrics().density),
                ViewGroup.LayoutParams.WRAP_CONTENT, true);

        preparePixelPopupWindow(popupWindow, 24f);
        LauncherTheme.applyPopupMenuTheme(this, LauncherTheme.isNightMode(this), popupView);
        bindWorkspaceLensBackdrop(popupView);

        populatePopupNotificationsAndShortcuts(
                popupView,
                R.id.ll_popup_notification,
                R.id.ll_popup_shortcuts,
                app,
                anchor,
                popupWindow);

        // App Widgets shortcut (1:1 Pixel)
        View vWidgets = popupView.findViewById(R.id.popup_item_widgets);
        if (vWidgets != null) {
            if (hasWidgetsForPackage(app.packageName)) {
                vWidgets.setVisibility(View.VISIBLE);
                vWidgets.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        popupWindow.dismiss();
                        if (pageIndex < 0) closeAppDrawer();
                        showGroupedWidgetPicker(app.packageName);
                    }
                });
            } else {
                vWidgets.setVisibility(View.GONE);
            }
        }

        // Hide / Unhide in Private Vault
        View vVault = popupView.findViewById(R.id.popup_item_hide_vault);
        TextView tvVault = popupView.findViewById(R.id.popup_tv_hide_vault_label);
        if (vVault != null && tvVault != null) {
            if (!app.isWorkProfile && !app.isPrivateProfile && !getPackageName().equals(app.packageName)) {
                final boolean currentlyInVault = ProfileHelper.getVaultHiddenPackages(this).contains(app.packageName);
                tvVault.setText(currentlyInVault ? "Remove from Private" : "Install in Private");
                vVault.setVisibility(View.VISIBLE);
                vVault.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        popupWindow.dismiss();
                        Runnable toggleVaultAction = new Runnable() {
                            @Override
                            public void run() {
                                ProfileHelper.setPackageHiddenInVault(MainActivity.this, app.packageName, !currentlyInVault);
                                rebuildDrawerProfilePartitions();
                                if (!currentlyInVault && drawerController != null && !drawerController.isVisibleOrAnimating()) {
                                    refreshPrivateSpaceCardUi(false);
                                }
                                Toast.makeText(MainActivity.this,
                                        !currentlyInVault ? "Moved " + app.label + " to Private space" : "Removed " + app.label + " from Private space",
                                        Toast.LENGTH_SHORT).show();
                            }
                        };
                        if (currentlyInVault) {
                            runWithSecurityConfirmation(
                                    "Remove " + app.label + " from Private",
                                    "Verify identity to unhide this app",
                                    toggleVaultAction,
                                    null);
                        } else if (!ProfileHelper.hasAnySecurityConfigured(MainActivity.this)) {
                            ProfileHelper.showCreateCustomPinDialog(
                                    MainActivity.this,
                                    "Protect Private space",
                                    "Set a 4–8 digit Launcher PIN before hiding " + app.label + ".",
                                    toggleVaultAction,
                                    null);
                        } else {
                            toggleVaultAction.run();
                        }
                    }
                });
            } else {
                vVault.setVisibility(View.GONE);
            }
        }

        // Quick App Lock toggle
        View vAppLock = popupView.findViewById(R.id.popup_item_app_lock);
        TextView tvAppLock = popupView.findViewById(R.id.popup_tv_app_lock_label);
        ImageView ivAppLock = popupView.findViewById(R.id.popup_iv_app_lock_icon);
        if (vAppLock != null && tvAppLock != null) {
            if (!getPackageName().equals(app.packageName)) {
                final boolean currentlyLocked = IconPackHelper.isAppLocked(this, app.packageName, app.activityName);
                tvAppLock.setText(currentlyLocked ? "Unlock app" : "Lock app");
                if (ivAppLock != null) {
                    ivAppLock.setColorFilter(currentlyLocked
                            ? LauncherTheme.accentPrimary(this, LauncherTheme.isNightMode(this))
                            : LauncherTheme.textPrimary(LauncherTheme.isNightMode(this)));
                }
                vAppLock.setVisibility(View.VISIBLE);
                vAppLock.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        popupWindow.dismiss();
                        final Runnable toggleLock = new Runnable() {
                            @Override
                            public void run() {
                                boolean nextLocked = !currentlyLocked;
                                IconPackHelper.setAppLocked(MainActivity.this, app.packageName, app.activityName, nextLocked);
                                if (!nextLocked) {
                                    sessionUnlockedAppPackages.remove(app.packageName);
                                }
                                if (appAdapter != null) appAdapter.notifyDataSetChanged();
                                refreshAllPages();
                                renderDock();
                                refreshPrivateSpaceCardUi(false);
                                Toast.makeText(MainActivity.this,
                                        nextLocked ? (app.label + " locked") : (app.label + " unlocked"),
                                        Toast.LENGTH_SHORT).show();
                            }
                        };
                        if (currentlyLocked) {
                            runWithSecurityConfirmation(
                                    "Remove lock for " + app.label,
                                    "Confirm biometric, screen lock, or Launcher PIN",
                                    toggleLock,
                                    null);
                        } else if (!ProfileHelper.hasAnySecurityConfigured(MainActivity.this)) {
                            ProfileHelper.showCreateCustomPinDialog(
                                    MainActivity.this,
                                    "Protect " + app.label,
                                    "Create a 4–8 digit Launcher PIN to lock apps.",
                                    toggleLock,
                                    null);
                        } else {
                            toggleLock.run();
                        }
                    }
                });
            } else {
                vAppLock.setVisibility(View.GONE);
            }
        }

        // Customize, Swipe-up gesture & Biometric lock
        View vCustomize = popupView.findViewById(R.id.popup_item_customize);
        if (vCustomize != null) {
            vCustomize.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    popupWindow.dismiss();
                    showCustomizeAppDialog(app);
                }
            });
        }

        // App Info
        popupView.findViewById(R.id.popup_item_info).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                popupWindow.dismiss();
                try {
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    intent.setData(Uri.parse("package:" + app.packageName));
                    startActivity(intent);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Could not open app settings", Toast.LENGTH_SHORT).show();
                }
            }
        });

        // Dynamic Page Chips (Home multi-page only, keep Drawer popups pure Pixel style)
        View movePagesBlock = popupView.findViewById(R.id.popup_layout_move_pages);
        LinearLayout llChips = popupView.findViewById(R.id.popup_ll_page_chips);
        llChips.removeAllViews();
        if (pageIndex < 0 || pages.size() <= 1) {
            if (movePagesBlock != null) movePagesBlock.setVisibility(View.GONE);
        } else {
            if (movePagesBlock != null) movePagesBlock.setVisibility(View.VISIBLE);
        int density = (int) getResources().getDisplayMetrics().density;

        final boolean isNight = LauncherTheme.isNightMode(this);
        for (int p = 0; p < pages.size(); p++) {
            final int targetPage = p;
            TextView chip = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(32 * density, 32 * density);
            lp.setMargins(3 * density, 0, 3 * density, 0);
            chip.setLayoutParams(lp);
            chip.setGravity(Gravity.CENTER);
            chip.setText(String.valueOf(p + 1));
            chip.setTextColor(pageIndex == targetPage ? Color.WHITE : LauncherTheme.textPrimary(isNight));
            chip.setTextSize(13);
            chip.setBackgroundResource(pageIndex == targetPage ? R.drawable.chip_page_active_bg : R.drawable.chip_page_bg);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    popupWindow.dismiss();
                    moveAppToPage(app, pageIndex, itemIndex, targetPage);
                }
            });
            llChips.addView(chip);
        }

        // Chip [+] to add to a new page
        if (pages.size() < 7) {
            TextView addChip = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(32 * density, 32 * density);
            lp.setMargins(3 * density, 0, 3 * density, 0);
            addChip.setLayoutParams(lp);
            addChip.setGravity(Gravity.CENTER);
            addChip.setText("+");
            addChip.setTextColor(LauncherTheme.textPrimary(isNight));
            addChip.setTextSize(14);
            addChip.setBackgroundResource(R.drawable.chip_page_bg);
            addChip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    popupWindow.dismiss();
                    int newPage = addNewPage();
                    moveAppToPage(app, pageIndex, itemIndex, newPage);
                }
            });
            llChips.addView(addChip);
        }
        }

        // Drag & Drop / Folder mode
        popupView.findViewById(R.id.popup_item_drag).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                popupWindow.dismiss();
                if (pageIndex < 0) {
                    closeAppDrawer();
                }
                ClipData.Item clipItem = new ClipData.Item(app.packageName + "::" + app.activityName);
                ClipData dragData = new ClipData(app.label, new String[]{ClipDescription.MIMETYPE_TEXT_PLAIN}, clipItem);
                View anchorView = anchor != null ? anchor : rootLayout;
                View.DragShadowBuilder shadow = new View.DragShadowBuilder(anchorView);
                LauncherItem itemToDrag = (pageIndex >= 0 && itemIndex >= 0 && itemIndex < pages.get(pageIndex).size())
                        ? pages.get(pageIndex).get(itemIndex)
                        : new LauncherItem(app);
                anchorView.startDragAndDrop(dragData, shadow, itemToDrag, 0);
                Toast.makeText(MainActivity.this, "Drop onto another app to make a folder, or on any page", Toast.LENGTH_SHORT).show();
            }
        });

        // Pin / Remove
        TextView tvPin = popupView.findViewById(R.id.popup_tv_pin_label);
        ImageView ivPin = popupView.findViewById(R.id.popup_iv_pin_icon);
        if (pageIndex >= 0) {
            tvPin.setText("Remove from Home");
            ivPin.setImageResource(R.drawable.ic_remove);
            popupView.findViewById(R.id.popup_item_pin).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    popupWindow.dismiss();
                    removeItemFromPage(pageIndex, itemIndex);
                }
            });
        } else {
            tvPin.setText("Add to Home");
            ivPin.setImageResource(R.drawable.ic_pin);
            popupView.findViewById(R.id.popup_item_pin).setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    popupWindow.dismiss();
                    addItemToCurrentPage(new LauncherItem(app));
                    closeAppDrawer();
                }
            });
        }

        // Uninstall (hidden for system apps to match Pixel Launcher)
        View uninstallRow = popupView.findViewById(R.id.popup_item_uninstall);
        if (uninstallRow != null) {
            if (isAppUninstallable(app.packageName)) {
                uninstallRow.setVisibility(View.VISIBLE);
                uninstallRow.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        popupWindow.dismiss();
                        requestAppUninstall(app);
                    }
                });
            } else {
                uninstallRow.setVisibility(View.GONE);
            }
        }

        int anchorX = (int) lastTouchRawX;
        int anchorY = (int) lastTouchRawY;
        if (anchor != null) {
            int[] screenPos = new int[2];
            anchor.getLocationOnScreen(screenPos);
            anchorX = screenPos[0];
            anchorY = screenPos[1];
        }
        float density = getResources().getDisplayMetrics().density;
        int popupW = (int) (252 * density);

        int x = Math.max(20, Math.min(anchorX, getScreenWidth() - popupW - 20));
        int y = Math.max(100, anchorY - (int) (210 * density));
        if (y < 120 && anchor != null) {
            y = anchorY + anchor.getHeight() + 10;
        }

        popupWindow.showAtLocation(rootLayout, Gravity.NO_GRAVITY, x, y);
        animateAnchoredPopupIn(popupView, anchor, x, y, popupW, popupWindow);
        return popupWindow;
    }

    private boolean isAppUninstallable(String packageName) {
        if (packageName == null || packageName.isEmpty() || packageName.equals(getPackageName())) {
            return false;
        }
        try {
            ApplicationInfo ai = getPackageManager().getApplicationInfo(packageName, 0);
            return (ai.flags & ApplicationInfo.FLAG_SYSTEM) == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private void requestAppUninstall(AppInfo app) {
        if (app == null || app.packageName == null || app.packageName.isEmpty()) return;
        if (!isAppUninstallable(app.packageName)) {
            Toast.makeText(this, app.label + " is a system app and cannot be uninstalled", Toast.LENGTH_SHORT).show();
            return;
        }
        Uri pkgUri = Uri.fromParts("package", app.packageName, null);
        try {
            Intent intent = new Intent(Intent.ACTION_DELETE, pkgUri);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
            startActivity(intent);
        } catch (Exception firstErr) {
            try {
                Intent fallback = new Intent(Intent.ACTION_UNINSTALL_PACKAGE, pkgUri);
                fallback.putExtra(Intent.EXTRA_RETURN_RESULT, false);
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
                startActivity(fallback);
            } catch (Exception e) {
                Toast.makeText(this, "Could not start uninstallation", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private FloatingGlassPopup showFolderOptionsPopup(final View anchor, final FolderInfo folder, final int pageIndex, final int itemIndex) {
        LayoutInflater inflater = LayoutInflater.from(this);
        final View popupView = inflater.inflate(R.layout.popup_folder_options, null);

        final FloatingGlassPopup popupWindow = new FloatingGlassPopup(this, popupView,
                (int) (230 * getResources().getDisplayMetrics().density),
                ViewGroup.LayoutParams.WRAP_CONTENT, true);

        preparePixelPopupWindow(popupWindow, 24f);
        LauncherTheme.applyPopupMenuTheme(this, LauncherTheme.isNightMode(this), popupView);
        bindWorkspaceLensBackdrop(popupView);

        // Rename Folder
        View vRename = popupView.findViewById(R.id.folder_item_rename);
        if (vRename != null) {
            vRename.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    popupWindow.dismiss();
                    final EditText input = new EditText(MainActivity.this);
                    input.setText(folder.name);
                    input.setSingleLine(true);
                    input.setSelection(input.getText().length());
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("Rename Folder")
                            .setView(input)
                            .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    String nn = input.getText().toString().trim();
                                    if (!nn.isEmpty()) {
                                        folder.name = nn;
                                        folder.invalidateIconCache();
                                        savePages();
                                        refreshAllPages();
                                    }
                                }
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                }
            });
        }

        // Cover Folder Mode toggle
        View vCover = popupView.findViewById(R.id.folder_item_cover);
        TextView tvCoverLbl = popupView.findViewById(R.id.folder_tv_cover_label);
        if (tvCoverLbl != null) {
            tvCoverLbl.setText(folder.coverMode ? "Cover Mode: ON (Tap = 1st App)" : "Cover Mode (Tap = 1st App)");
        }
        if (vCover != null) {
            vCover.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    popupWindow.dismiss();
                    folder.coverMode = !folder.coverMode;
                    folder.invalidateIconCache();
                    savePages();
                    refreshAllPages();
                    Toast.makeText(MainActivity.this,
                            folder.coverMode ? "Cover Mode enabled — Swipe up on folder to open grid" : "Standard Folder Mode enabled",
                            Toast.LENGTH_SHORT).show();
                }
            });
        }

        // Dynamic Page Chips
        LinearLayout llChips = popupView.findViewById(R.id.folder_ll_page_chips);
        llChips.removeAllViews();
        int density = (int) getResources().getDisplayMetrics().density;

        final boolean isNight = LauncherTheme.isNightMode(this);
        for (int p = 0; p < pages.size(); p++) {
            final int targetPage = p;
            TextView chip = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(32 * density, 32 * density);
            lp.setMargins(3 * density, 0, 3 * density, 0);
            chip.setLayoutParams(lp);
            chip.setGravity(Gravity.CENTER);
            chip.setText(String.valueOf(p + 1));
            chip.setTextColor(pageIndex == targetPage ? Color.WHITE : LauncherTheme.textPrimary(isNight));
            chip.setTextSize(13);
            chip.setBackgroundResource(pageIndex == targetPage ? R.drawable.chip_page_active_bg : R.drawable.chip_page_bg);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    popupWindow.dismiss();
                    if (pageIndex != targetPage) {
                        LauncherItem item = pages.get(pageIndex).get(itemIndex);
                        pages.get(pageIndex).set(itemIndex, null);
                        int destPage = targetPage;
                        int slot = findFirstEmptySlot(destPage);
                        if (slot == -1) {
                            int np = addNewPage();
                            pages.get(np).set(0, item);
                            destPage = np;
                        } else {
                            pages.get(destPage).set(slot, item);
                        }
                        pruneEmptyTrailingPages();
                        savePages();
                        refreshAllPages();
                        scrollToPage(destPage);
                        Toast.makeText(MainActivity.this, "Moved " + folder.name + " to Page " + (destPage + 1), Toast.LENGTH_SHORT).show();
                    }
                }
            });
            llChips.addView(chip);
        }

        // Dissolve folder
        popupView.findViewById(R.id.folder_item_dissolve).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                popupWindow.dismiss();
                pages.get(pageIndex).set(itemIndex, null);
                for (AppInfo a : folder.apps) {
                    int slot = findFirstEmptySlot(pageIndex);
                    if (slot == -1) {
                        int np = addNewPage();
                        pages.get(np).set(0, new LauncherItem(a));
                    } else {
                        pages.get(pageIndex).set(slot, new LauncherItem(a));
                    }
                }
                pruneEmptyTrailingPages();
                savePages();
                refreshAllPages();
                Toast.makeText(MainActivity.this, "Dissolved folder " + folder.name, Toast.LENGTH_SHORT).show();
            }
        });

        // Remove folder
        popupView.findViewById(R.id.folder_item_remove).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                popupWindow.dismiss();
                removeItemFromPage(pageIndex, itemIndex);
            }
        });

        int anchorX = (int) lastTouchRawX;
        int anchorY = (int) lastTouchRawY;
        if (anchor != null) {
            int[] screenPos = new int[2];
            anchor.getLocationOnScreen(screenPos);
            anchorX = screenPos[0];
            anchorY = screenPos[1];
        }
        int popupW = (int) (252 * density);

        int x = Math.max(20, Math.min(anchorX, getScreenWidth() - popupW - 20));
        int y = Math.max(100, anchorY - (int) (140 * density));
        if (y < 120 && anchor != null) {
            y = anchorY + anchor.getHeight() + 10;
        }

        popupWindow.showAtLocation(rootLayout, Gravity.NO_GRAVITY, x, y);
        animateAnchoredPopupIn(popupView, anchor, x, y, popupW, popupWindow);
        return popupWindow;
    }

    private void showFolderPopup(final View anchorView, final FolderInfo folder, final int pageIdx, final int itemIdx) {
        LayoutInflater inflater = LayoutInflater.from(this);
        final View dialogView = inflater.inflate(R.layout.popup_folder_view, null);

        final EditText etTitle = dialogView.findViewById(R.id.et_folder_title);
        etTitle.setText(folder.name);

        final SmoothHomePager folderPager = dialogView.findViewById(R.id.pager_folder_apps);
        final LinearLayout llFolderPages = dialogView.findViewById(R.id.ll_folder_pages);
        final LinearLayout llFolderDots = dialogView.findViewById(R.id.ll_folder_dots);

        final float density = getResources().getDisplayMetrics().density;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int screenWidth = dm.widthPixels;
        int screenHeight = dm.heightPixels;

        final int popupWidth = Math.round(310 * density);
        final int pageInnerW = popupWidth - Math.round(32 * density);

        final int folderCols = LawnchairPrefsHelper.getFolderOpenCols(this);
        final int APPS_PER_PAGE = folderCols * 3;
        final int totalApps = folder.apps.size();
        final int folderPageCount = Math.max(1, (int) Math.ceil(totalApps / (double) APPS_PER_PAGE));

        final float[] closePivot = new float[]{popupWidth / 2f, 0f};
        final boolean[] isClosingFolderAnim = new boolean[]{false};
        final boolean[] realFolderDismissPending = new boolean[]{false};
        final FloatingGlassPopup popupWindow = new FloatingGlassPopup(this, dialogView,
                popupWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT, true) {
            @Override
            protected void handleInternalDismiss() {
                if (realFolderDismissPending[0]) {
                    superDismiss();
                    return;
                }
                if (isClosingFolderAnim[0]) {
                    return;
                }
                if (pendingFolderLaunchPopup == this
                        || pendingFolderDragPopup == this
                        || isDestroyed()
                        || isFinishing()
                        || dialogView.getWindowToken() == null) {
                    realFolderDismissPending[0] = true;
                    superDismiss();
                    return;
                }
                isClosingFolderAnim[0] = true;
                hideKeyboard(etTitle);
                clearWindowBlurImmediately();
                final FloatingGlassPopup self = this;
                UiMotion.animateFolderPopOut(dialogView, closePivot[0], closePivot[1], new Runnable() {
                    @Override
                    public void run() {
                        realFolderDismissPending[0] = true;
                        try {
                            if (self.isShowing()) {
                                self.dismiss();
                            }
                        } catch (Throwable ignored) {}
                    }
                });
            }
        };
        preparePixelPopupWindow(popupWindow, 28f * density);
        LauncherTheme.applyPopupMenuTheme(this, LauncherTheme.isNightMode(this), dialogView);
        bindWorkspaceLensBackdrop(dialogView);

        // Compute uniform cell row height (~88dp for 56dp icon + label + spacing) when paged
        int rowHeightPx = Math.round(86 * density);
        int vSpacingPx = Math.round(10 * density);
        int visibleRows = (folderPageCount > 1)
                ? 3
                : Math.max(1, (int) Math.ceil(totalApps / 3.0));
        int fixedGridHeight = visibleRows * rowHeightPx + Math.max(0, visibleRows - 1) * vSpacingPx;

        final List<AppAdapter> folderPageAdapters = new ArrayList<>();
        final boolean showDots = isNotificationDotsEnabled();
        final boolean useThemed = isThemedIconsEnabled();
        ensureFolderAppsThemedReady(folder);

        for (int fp = 0; fp < folderPageCount; fp++) {
            final int fPageIdx = fp;
            int from = fp * APPS_PER_PAGE;
            int to = Math.min(totalApps, from + APPS_PER_PAGE);
            List<AppInfo> pageApps = new ArrayList<>(folder.apps.subList(from, to));

            final GridView pageGv = new GridView(this);
            pageGv.setLayoutParams(new LinearLayout.LayoutParams(pageInnerW, fixedGridHeight));
            pageGv.setNumColumns(folderCols);
            pageGv.setVerticalSpacing(vSpacingPx);
            pageGv.setHorizontalSpacing(Math.round(8 * density));
            pageGv.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            pageGv.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
            pageGv.setSelector(new ColorDrawable(Color.TRANSPARENT));
            pageGv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            pageGv.setVerticalScrollBarEnabled(false);

            final AppAdapter pageAdapter = new AppAdapter(this, pageApps, folderCols >= 4 ? 48 : 56, 12.0f);
            pageAdapter.setShowNotificationDots(showDots);
            pageAdapter.setUseThemedIcons(useThemed);
            pageAdapter.setIconScale(getSavedIconScale());
            pageAdapter.setLabelScale(LawnchairPrefsHelper.getLabelScale(this));
            pageAdapter.setShowLabels(LawnchairPrefsHelper.isFolderShowLabels(this));
            pageAdapter.setTwoLineLabels(LawnchairPrefsHelper.isTwoLineLabelsEnabled(this));
            pageGv.setAdapter(pageAdapter);
            folderPageAdapters.add(pageAdapter);

            pageGv.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    lastTouchRawX = event.getRawX();
                    lastTouchRawY = event.getRawY();
                    if (isDragActive) {
                        handleDragTouchEvent(event);
                        return true;
                    }
                    int action = event.getActionMasked();
                    if (action == MotionEvent.ACTION_DOWN) {
                        touchDownSeq++;
                        touchDownTimeMs = SystemClock.uptimeMillis();
                        touchDownRawX = event.getRawX();
                        touchDownRawY = event.getRawY();
                        touchMovedBeyondStillSlop = false;
                        touchMovedBeyondTapSlop = false;
                        isMultiTouchGesture = false;
                        isPrimaryPointerDown = true;
                        cancelPendingLongPressRunnables();
                    } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
                        isMultiTouchGesture = true;
                        touchMovedBeyondTapSlop = true;
                        cancelPendingLongPressRunnables();
                    } else if (action == MotionEvent.ACTION_MOVE) {
                        float moveDist = (float) Math.hypot(event.getRawX() - touchDownRawX, event.getRawY() - touchDownRawY);
                        if (moveDist > longPressTouchSlopPx) {
                            touchMovedBeyondStillSlop = true;
                            cancelPendingLongPressRunnables();
                        }
                        if (moveDist > tapMoveSlopPx) {
                            touchMovedBeyondTapSlop = true;
                        }
                        // Return false so SmoothHomePager can intercept horizontal page swipes smoothly
                        return false;
                    } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                        if (action == MotionEvent.ACTION_UP
                                && Math.hypot(event.getRawX() - touchDownRawX, event.getRawY() - touchDownRawY) > tapMoveSlopPx) {
                            touchMovedBeyondTapSlop = true;
                        }
                        if (touchMovedBeyondTapSlop || isMultiTouchGesture) {
                            lastSwipeEndTimeMs = SystemClock.uptimeMillis();
                        }
                        isPrimaryPointerDown = false;
                        cancelPendingLongPressRunnables();
                    }
                    return false;
                }
            });

            pageGv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
                @Override
                public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                    if (!isGestureTapEligible()) return;
                    AppInfo app = pageAdapter.getItem(position);
                    if (app != null) {
                        View iconView = view != null ? view.findViewById(R.id.iv_app_icon) : null;
                        pendingFolderLaunchPopup = popupWindow;
                        popupWindow.clearWindowBlurImmediately();
                        dialogView.animate().alpha(0f).scaleX(0.93f).scaleY(0.93f)
                                .setDuration(DisplayRefreshHelper.scaleDurationMs(155))
                                .setInterpolator(new DecelerateInterpolator())
                                .start();
                        launchApp(app, iconView != null ? iconView : view);
                        mainHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                if (pendingFolderLaunchPopup == popupWindow) {
                                    pendingFolderLaunchPopup = null;
                                    try {
                                        if (popupWindow.isShowing()) {
                                            popupWindow.dismiss();
                                        }
                                    } catch (Exception ignored) {}
                                }
                            }
                        }, 650L);
                    }
                }
            });

            pageGv.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
                @Override
                public boolean onItemLongClick(AdapterView<?> parent, final View view, final int position, long id) {
                    if (!canStartGestureDragHold()) {
                        return false;
                    }
                    final AppInfo app = pageAdapter.getItem(position);
                    if (app == null) return false;
                    final int globalPos = fPageIdx * APPS_PER_PAGE + position;
                    if (pageIdx < 0 && folder.id != null) {
                        scheduleDeferredDragHold(new Runnable() {
                            @Override
                            public void run() {
                                if (popupWindow.isShowing()) {
                                    showDrawerFolderAppActionDialog(app, folder, anchorView, popupWindow);
                                }
                            }
                        }, LONG_PRESS_DRAWER_HOLD_MS);
                        return true;
                    }
                    scheduleDeferredDragHold(new Runnable() {
                        @Override
                        public void run() {
                            if (popupWindow.isShowing()) {
                                startDragFromFolderPopup(view, app, folder, pageIdx, itemIdx, globalPos, popupWindow, dialogView);
                            }
                        }
                    }, LONG_PRESS_DRAWER_HOLD_MS);
                    return true;
                }
            });

            llFolderPages.addView(pageGv);
        }

        // Folder Page Dots UI (shown cleanly when folder spans >= 2 pages)
        final List<View> folderDotViews = new ArrayList<>();
        final boolean isNight = LauncherTheme.isNightMode(this);
        final Runnable updateFolderDots = new Runnable() {
            int activeIdx = 0;
            @Override
            public void run() {
                if (llFolderDots == null || folderPageCount <= 1) return;
                float prog = pageInnerW > 0 ? (float) folderPager.getScrollX() / pageInnerW : 0f;
                int nextIdx = Math.max(0, Math.min(folderPageCount - 1, Math.round(prog)));
                activeIdx = nextIdx;
                int actColor = LauncherTheme.accentPrimary(MainActivity.this, isNight);
                int inactColor = isNight ? 0x4DFFFFFF : 0x44000000;
                for (int d = 0; d < folderDotViews.size(); d++) {
                    View dot = folderDotViews.get(d);
                    boolean on = (d == activeIdx);
                    LinearLayout.LayoutParams dlp = (LinearLayout.LayoutParams) dot.getLayoutParams();
                    int w = Math.round((on ? 18 : 7) * density);
                    if (dlp.width != w) {
                        dlp.width = w;
                        dot.setLayoutParams(dlp);
                    }
                    dot.setBackground(LauncherTheme.makeRoundedRectDrawable(on ? actColor : inactColor, Color.TRANSPARENT, 4f * density, 0));
                }
            }
        };
        if (folderPageCount > 1 && llFolderDots != null) {
            llFolderDots.setVisibility(View.VISIBLE);
            for (int d = 0; d < folderPageCount; d++) {
                final int targetFp = d;
                View dot = new View(this);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        Math.round((d == 0 ? 18 : 7) * density), Math.round(7 * density));
                dlp.setMargins(Math.round(3 * density), 0, Math.round(3 * density), 0);
                dot.setLayoutParams(dlp);
                dot.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        folderPager.smoothScrollToPage(targetFp, 0f);
                    }
                });
                llFolderDots.addView(dot);
                folderDotViews.add(dot);
            }
            updateFolderDots.run();
        } else if (llFolderDots != null) {
            llFolderDots.setVisibility(View.GONE);
        }

        folderPager.setPagingMetricsProvider(new SmoothHomePager.PagingMetricsProvider() {
            @Override
            public int getPageWidth() {
                return pageInnerW;
            }

            @Override
            public int getPageCount() {
                return folderPageCount;
            }
        });
        folderPager.setOnPageSnapListener(new SmoothHomePager.OnPageSnapListener() {
            @Override
            public void onSnapToPage(int targetPage, float velocityPxPerSec) {
                folderPager.smoothScrollToPage(targetPage, velocityPxPerSec);
            }
        });
        folderPager.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override
            public void onScrollChange(View v, int scrollX, int scrollY, int oldScrollX, int oldScrollY) {
                updateFolderDots.run();
            }
        });

        dialogView.measure(
                View.MeasureSpec.makeMeasureSpec(popupWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        );
        int popupHeight = dialogView.getMeasuredHeight();

        // Position folder directly near the folder icon (Android 17 style)
        int targetX;
        int targetY;
        float pivotX;
        float pivotY;

        int margin = (int) (14 * density);
        int topMargin = (int) (48 * density);
        int bottomMargin = (int) (70 * density);

        if (anchorView != null) {
            int[] loc = new int[2];
            anchorView.getLocationOnScreen(loc);
            float iconCenterX = loc[0] + anchorView.getWidth() / 2f;
            float iconCenterY = loc[1] + anchorView.getHeight() / 2f;

            targetX = (int) (iconCenterX - popupWidth / 2f);
            if (targetX < margin) targetX = margin;
            if (targetX + popupWidth > screenWidth - margin) {
                targetX = screenWidth - margin - popupWidth;
            }

            targetY = (int) (iconCenterY - popupHeight / 2f);
            if (targetY < topMargin) {
                targetY = topMargin;
            }
            if (targetY + popupHeight > screenHeight - bottomMargin) {
                targetY = screenHeight - bottomMargin - popupHeight;
            }

            pivotX = iconCenterX - targetX;
            pivotY = iconCenterY - targetY;
        } else {
            targetX = (screenWidth - popupWidth) / 2;
            targetY = (screenHeight - popupHeight) / 2;
            pivotX = popupWidth / 2f;
            pivotY = popupHeight / 2f;
        }

        closePivot[0] = pivotX;
        closePivot[1] = pivotY;

        dialogView.setPivotX(pivotX);
        dialogView.setPivotY(pivotY);
        dialogView.setScaleX(0.18f);
        dialogView.setScaleY(0.18f);
        dialogView.setAlpha(0f);

        popupWindow.setOnDismissListener(new PopupWindow.OnDismissListener() {
            @Override
            public void onDismiss() {
                onPixelPopupDismissed(popupWindow);
                cancelPendingLongPressRunnables();
                if (pendingFolderDragPopup == popupWindow) {
                    clearPendingFolderDragState();
                }
            }
        });

        etTitle.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                folder.name = s.toString();
                folder.invalidateIconCache();
                if (pageIdx >= 0 && pageIdx < pageAdapters.size()) {
                    savePages();
                    pageAdapters.get(pageIdx).notifyDataSetChanged();
                } else if (pageIdx < 0 && folder.id != null) {
                    String trimmed = folder.name.trim();
                    if (!trimmed.isEmpty()) {
                        List<IconPackHelper.DrawerFolderSpec> specs = IconPackHelper.loadDrawerFolders(MainActivity.this);
                        for (IconPackHelper.DrawerFolderSpec sp : specs) {
                            if (folder.id.equals(sp.id)) {
                                sp.name = trimmed;
                                break;
                            }
                        }
                        IconPackHelper.saveDrawerFolders(MainActivity.this, specs);
                        rebuildDrawerFoldersBar();
                    }
                }
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        popupWindow.showAtLocation(rootLayout, Gravity.NO_GRAVITY, targetX, targetY);
        UiMotion.animateFolderPopIn(dialogView, pivotX, pivotY);
    }

    private void savePages() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        try {
            JSONArray pagesArr = new JSONArray();
            for (int p = 0; p < pages.size(); p++) {
                JSONArray pageArr = new JSONArray();
                List<LauncherItem> pList = pages.get(p);
                for (int slot = 0; slot < pList.size(); slot++) {
                    LauncherItem item = pList.get(slot);
                    if (item == null) continue;
                    JSONObject obj = new JSONObject();
                    obj.put("slot", slot);
                    obj.put("type", item.type);
                    if (item.type == LauncherItem.TYPE_APP && item.appInfo != null) {
                        obj.put("pkg", item.appInfo.packageName);
                        obj.put("act", item.appInfo.activityName);
                        obj.put("user", item.appInfo.userSerial);
                    } else if (item.type == LauncherItem.TYPE_SHORTCUT) {
                        obj.put("sPkg", item.shortcutPackage);
                        obj.put("sId", item.shortcutId);
                        obj.put("sLabel", item.shortcutLabel);
                        obj.put("sUser", item.shortcutUserSerial);
                    } else if (item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null) {
                        obj.put("id", item.folderInfo.id);
                        obj.put("name", item.folderInfo.name);
                        obj.put("coverMode", item.folderInfo.coverMode);
                        JSONArray appsArr = new JSONArray();
                        for (AppInfo a : item.folderInfo.apps) {
                            JSONObject appObj = new JSONObject();
                            appObj.put("pkg", a.packageName);
                            appObj.put("act", a.activityName);
                            appsArr.put(appObj);
                        }
                        obj.put("apps", appsArr);
                    }
                    pageArr.put(obj);
                }
                pagesArr.put(pageArr);
            }
            prefs.edit().putString(KEY_PAGES_JSON, pagesArr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void loadPages() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String json = prefs.getString(KEY_PAGES_JSON, null);

        pages.clear();
        Set<String> hiddenPkgs = ProfileHelper.getVaultHiddenPackages(this);

        if (json != null && !json.isEmpty()) {
            try {
                JSONArray pagesArr = new JSONArray(json);
                for (int p = 0; p < pagesArr.length(); p++) {
                    JSONArray pageArr = pagesArr.getJSONArray(p);
                    List<LauncherItem> pageList = createEmptyPage();
                    for (int i = 0; i < pageArr.length(); i++) {
                        JSONObject obj = pageArr.getJSONObject(i);
                        int slot = obj.optInt("slot", i);
                        if (slot < 0 || slot >= getPageSlots()) {
                            slot = findFirstEmptySlotInList(pageList);
                            if (slot == -1) continue;
                        }
                        int type = obj.optInt("type", LauncherItem.TYPE_APP);
                        if (type == LauncherItem.TYPE_APP) {
                            String pkg = obj.optString("pkg");
                            String act = obj.optString("act");
                            if (hiddenPkgs.contains(pkg)) continue;
                            AppInfo app = findApp(pkg, act);
                            if (app != null && !app.isPrivateProfile) {
                                pageList.set(slot, new LauncherItem(app));
                            }
                        } else if (type == LauncherItem.TYPE_SHORTCUT) {
                            String sPkg = obj.optString("sPkg");
                            String sId = obj.optString("sId");
                            String sLabel = obj.optString("sLabel");
                            long sUser = obj.optLong("sUser", 0L);
                            if (hiddenPkgs.contains(sPkg)) continue;
                            Drawable sIcon = resolvePinnedShortcutDrawable(sPkg, sId, sUser);
                            if (!sPkg.isEmpty() && !sId.isEmpty()) {
                                pageList.set(slot, new LauncherItem(sPkg, sId, sLabel, sUser, sIcon));
                            }
                        } else if (type == LauncherItem.TYPE_FOLDER) {
                            FolderInfo folder = new FolderInfo(obj.optString("id"), obj.optString("name"));
                            folder.coverMode = obj.optBoolean("coverMode", false);
                            JSONArray appsArr = obj.optJSONArray("apps");
                            if (appsArr != null) {
                                for (int a = 0; a < appsArr.length(); a++) {
                                    JSONObject aObj = appsArr.getJSONObject(a);
                                    String aPkg = aObj.optString("pkg");
                                    if (hiddenPkgs.contains(aPkg)) continue;
                                    AppInfo app = findApp(aPkg, aObj.optString("act"));
                                    if (app != null && !app.isPrivateProfile) {
                                        folder.apps.add(app);
                                    }
                                }
                            }
                            if (folder.apps.size() > 1) {
                                pageList.set(slot, new LauncherItem(folder));
                            } else if (folder.apps.size() == 1) {
                                pageList.set(slot, new LauncherItem(folder.apps.get(0)));
                            }
                        }
                    }
                    if (!isPageEmpty(pageList) || pages.isEmpty()) {
                        pages.add(pageList);
                    }
                }
            } catch (Exception ignored) {}
        }

        if (pages.isEmpty()) {
            List<LauncherItem> page0 = createEmptyPage();
            String[] defaultApps = new String[]{
                    "com.android.chrome",
                    "com.google.android.youtube",
                    "app.revanced.android.youtube",
                    "com.google.android.apps.photos",
                    "com.google.android.gm",
                    "com.android.vending",
                    "com.whatsapp",
                    "com.android.settings"
            };

            int slotIdx = 0;
            int maxSlots = getPageSlots();
            for (String pkg : defaultApps) {
                AppInfo app = findAppByPkg(pkg);
                if (app != null && slotIdx < maxSlots) {
                    page0.set(slotIdx++, new LauncherItem(app));
                }
            }

            FolderInfo googleFolder = new FolderInfo(UUID.randomUUID().toString(), "Google");
            String[] gApps = new String[]{"com.google.android.gm", "com.google.android.apps.docs", "com.google.android.apps.maps"};
            for (String gPkg : gApps) {
                AppInfo a = findAppByPkg(gPkg);
                if (a != null) {
                    googleFolder.apps.add(a);
                }
            }
            if (googleFolder.apps.size() >= 2 && slotIdx < maxSlots) {
                page0.set(slotIdx++, new LauncherItem(googleFolder));
            }

            pages.add(page0);
            savePages();
        }

        cleanupFoldersOnAllPages();
        migrateToUnifiedGridIfNeeded();
        migrateCompactAtAGlanceIfNeeded();
        pruneEmptyTrailingPages();
        if (pages.isEmpty()) {
            pages.add(createEmptyPage());
        }
        savePages();
        setupPagesLayout();
    }

    private AppInfo findAppInCatalog(String pkg, String act) {
        if (pkg == null) return null;
        List<List<AppInfo>> pools = new ArrayList<>();
        pools.add(personalAppsList);
        pools.add(workAppsList);
        pools.add(privateAppsList);
        pools.add(appList);
        if (act != null && !act.isEmpty()) {
            for (List<AppInfo> pool : pools) {
                for (AppInfo a : pool) {
                    if (a.packageName.equals(pkg) && a.activityName.equals(act)) {
                        return a;
                    }
                }
            }
        }
        for (List<AppInfo> pool : pools) {
            for (AppInfo a : pool) {
                if (a.packageName.equals(pkg)) {
                    return a;
                }
            }
        }
        return null;
    }

    private AppInfo findApp(String pkg, String act) {
        return findAppInCatalog(pkg, act);
    }

    private AppInfo findAppByPkg(String pkg) {
        return findAppInCatalog(pkg, null);
    }

    private void setupDrawerController() {
        drawerController = new AppDrawerController(
                this,
                homeScreen,
                appDrawer,
                lvApps,
                etDrawerSearch,
                new AppDrawerController.Host() {
                    @Override
                    public boolean canStartOpeningDrawer() {
                        return !isDragActive
                                && !isWindowModeActive
                                && activeWidgetResizeOverlay == null
                                && resizingWidgetId == -1
                                && touchedSwipeUpItem == null
                                && !isCustomizationPanelShown()
                                && (hsvHomePages == null || !hsvHomePages.isPaging());
                    }

                    @Override
                    public boolean isTouchInScrollbar(float rawX, float rawY) {
                        return drawerScrollbar != null && drawerScrollbar.isInTouchZone(rawX, rawY);
                    }

                    private boolean wasSettledOpenForSearch = false;

                    @Override
                    public void onDrawerOpenFractionChanged(float openFraction) {
                        View activeDrawerCapsule = getActiveDrawerSearchView();
                        if (activeDrawerCapsule != null) {
                            float inv = 1f - openFraction;
                            float density = getResources().getDisplayMetrics().density;
                            activeDrawerCapsule.setTranslationY(inv * 14f * density);
                            float barScale = 0.96f + 0.04f * openFraction;
                            activeDrawerCapsule.setScaleX(barScale);
                            activeDrawerCapsule.setScaleY(barScale);
                        }
                        if (openFraction >= 0.99f && !wasSettledOpenForSearch) {
                            wasSettledOpenForSearch = true;
                            if (isSwipeUpStartSearchEnabled() && etDrawerSearch != null) {
                                focusDrawerSearchInput();
                            }
                        } else if (openFraction <= 0.02f && wasSettledOpenForSearch) {
                            wasSettledOpenForSearch = false;
                            if (isPrivateVaultUnlocked
                                    && LawnchairPrefsHelper.getPrivateAutoLockMode(MainActivity.this)
                                    == LawnchairPrefsHelper.PRIVATE_AUTOLOCK_DRAWER_CLOSE) {
                                lockPrivateSpace(false);
                            }
                        }
                        lastDrawerOpenFraction = openFraction;
                        int pageCountSafe = Math.max(1, pages.size());
                        float wallOff = pageCountSafe <= 1 ? 0.5f : Math.max(0f, Math.min(1f, currentPage / (float) (pageCountSafe - 1)));
                        LiquidGlassEngine.setHomeMotionState(
                                wallOff, LawnchairPrefsHelper.isWallpaperScrollEnabled(MainActivity.this),
                                openFraction, 0f);
                        if (openFraction <= 0.02f && drawerSearchCondenseController != null) {
                            drawerSearchCondenseController.resetImmediate();
                        } else if (openFraction >= 0.65f && drawerSearchLiveBackdrop != null
                                && LauncherTheme.isLiquidGlassIos(MainActivity.this)) {
                            drawerSearchLiveBackdrop.requestCaptureNow(false);
                        }
                        if (drawerBackdropScrim != null) {
                            if (openFraction <= 0.01f) {
                                if (drawerBackdropScrim.getVisibility() != View.GONE) {
                                    drawerBackdropScrim.setVisibility(View.GONE);
                                }
                            } else {
                                if (drawerBackdropScrim.getVisibility() != View.VISIBLE) {
                                    drawerBackdropScrim.setVisibility(View.VISIBLE);
                                }
                                drawerBackdropScrim.setBackgroundColor(
                                        LauncherTheme.drawerBackdropScrimColor(
                                                MainActivity.this, LauncherTheme.isNightMode(MainActivity.this)));
                                drawerBackdropScrim.setAlpha(openFraction);
                            }
                        }
                        if (drawerDragHandle != null) {
                            float handleAlpha = Math.max(0f, Math.min(0.85f, 0.35f + (0.50f * openFraction)));
                            drawerDragHandle.setAlpha(handleAlpha);
                        }
                        float blurDensity = getResources().getDisplayMetrics().density;
                        float targetBlurDp = Build.VERSION.SDK_INT >= 31
                                ? LauncherTheme.getDrawerBlurRadiusDp(MainActivity.this)
                                : 30f;
                        UiMotion.setWindowBackgroundBlurRadius(getWindow(), Math.round(targetBlurDp * blurDensity * openFraction));
                        boolean suspendForDrawer = openFraction > 0.02f;
                        if (isEdgeExclusionSuspendedForDrawer != suspendForDrawer) {
                            isEdgeExclusionSuspendedForDrawer = suspendForDrawer;
                            updateHomeSystemGestureExclusion();
                        }
                        boolean visiblyOpen = openFraction >= 0.45f;
                        if (isDrawerVisiblyOpenForBars != visiblyOpen) {
                            isDrawerVisiblyOpenForBars = visiblyOpen;
                            LauncherTheme.updateSystemBarsForDrawer(
                                    getWindow(),
                                    LauncherTheme.isNightMode(MainActivity.this),
                                    isDrawerVisiblyOpenForBars
                            );
                        }
                    }

                    @Override
                    public void onDrawerDragStarted() {
                        cancelPendingLongPressRunnables();
                        if (hsvHomePages != null) {
                            hsvHomePages.setDragBlocked(true);
                        }
                    }

                    @Override
                    public void onDrawerDragEnded() {
                        if (hsvHomePages != null) {
                            hsvHomePages.setDragBlocked(false);
                        }
                    }

                    @Override
                    public void dispatchCancelToChildren(MotionEvent cancelEvent) {
                        MainActivity.super.dispatchTouchEvent(cancelEvent);
                    }

                    @Override
                    public void hideKeyboard() {
                        MainActivity.this.hideKeyboard(etDrawerSearch);
                    }

                    @Override
                    public int getScreenHeight() {
                        return MainActivity.this.getScreenHeight();
                    }
                }
        );
    }

    private void cancelPendingDragHoldRunnable() {
        if (pendingDragHoldRunnable != null) {
            mainHandler.removeCallbacks(pendingDragHoldRunnable);
            pendingDragHoldRunnable = null;
        }
    }

    private void cancelPendingLongPressRunnables() {
        if (searchBarLongPressRunnable != null) {
            mainHandler.removeCallbacks(searchBarLongPressRunnable);
            searchBarLongPressRunnable = null;
        }
        if (atAGlanceLongPressRunnable != null) {
            mainHandler.removeCallbacks(atAGlanceLongPressRunnable);
            atAGlanceLongPressRunnable = null;
        }
        if (widgetLongPressRunnable != null) {
            mainHandler.removeCallbacks(widgetLongPressRunnable);
            widgetLongPressRunnable = null;
        }
        if (emptyHomeLongPressRunnable != null) {
            mainHandler.removeCallbacks(emptyHomeLongPressRunnable);
            emptyHomeLongPressRunnable = null;
        }
        cancelPendingDragHoldRunnable();
    }

    private boolean isGestureTapEligible() {
        if (isDragActive
                || (hsvHomePages != null && hsvHomePages.isPaging())
                || (drawerController != null && drawerController.isDragging())
                || (drawerScrollbar != null && drawerScrollbar.isDragging())) {
            return false;
        }
        if (touchMovedBeyondTapSlop || isMultiTouchGesture) {
            if (isPrimaryPointerDown || (SystemClock.uptimeMillis() - lastSwipeEndTimeMs) < 350L) {
                return false;
            }
        }
        return true;
    }

    private boolean canStartGestureDragHold() {
        return !isDragActive
                && !isWindowModeActive
                && isPrimaryPointerDown
                && !touchMovedBeyondStillSlop
                && !isMultiTouchGesture
                && (hsvHomePages == null || !hsvHomePages.isPaging())
                && (drawerController == null || !drawerController.isDragging())
                && (drawerScrollbar == null || !drawerScrollbar.isDragging());
    }

    private void scheduleDeferredDragHold(final Runnable triggerAction, long requiredHoldMs) {
        if (!canStartGestureDragHold()) return;
        cancelPendingDragHoldRunnable();
        final int expectedSeq = touchDownSeq;
        long elapsed = Math.max(0L, SystemClock.uptimeMillis() - touchDownTimeMs);
        long remaining = Math.max(0L, requiredHoldMs - elapsed);
        pendingDragHoldRunnable = new Runnable() {
            @Override
            public void run() {
                pendingDragHoldRunnable = null;
                if (expectedSeq == touchDownSeq && canStartGestureDragHold()) {
                    triggerAction.run();
                }
            }
        };
        mainHandler.postDelayed(pendingDragHoldRunnable, remaining);
    }

    private void handleDeferredViewLongClick(final Runnable dragStarter, boolean alreadyScheduled, long requiredHoldMs) {
        boolean drawerOpen = (drawerController != null && drawerController.isVisibleOrAnimating());
        if (drawerOpen || !canStartGestureDragHold()) return;
        if (alreadyScheduled) {
            // Let the dispatchTouchEvent timer complete the full intentional hold duration
            return;
        }
        scheduleDeferredDragHold(dragStarter, requiredHoldMs);
    }

    private void updateTouchGestureState(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touchDownSeq++;
                touchDownTimeMs = SystemClock.uptimeMillis();
                touchDownRawX = ev.getRawX();
                touchDownRawY = ev.getRawY();
                touchMovedBeyondStillSlop = false;
                touchMovedBeyondTapSlop = false;
                isMultiTouchGesture = false;
                isPrimaryPointerDown = true;
                cancelPendingLongPressRunnables();
                break;

            case MotionEvent.ACTION_POINTER_DOWN:
                isMultiTouchGesture = true;
                touchMovedBeyondTapSlop = true;
                cancelPendingLongPressRunnables();
                break;

            case MotionEvent.ACTION_MOVE:
                float moveDist = (float) Math.hypot(ev.getRawX() - touchDownRawX, ev.getRawY() - touchDownRawY);
                if (moveDist > longPressTouchSlopPx) {
                    touchMovedBeyondStillSlop = true;
                }
                if (moveDist > tapMoveSlopPx) {
                    touchMovedBeyondTapSlop = true;
                }
                boolean controllerDragging = (hsvHomePages != null && hsvHomePages.isPaging())
                        || (drawerController != null && drawerController.isDragging())
                        || (drawerScrollbar != null && drawerScrollbar.isDragging());
                if (controllerDragging) {
                    touchMovedBeyondTapSlop = true;
                }
                if (controllerDragging || touchMovedBeyondStillSlop) {
                    cancelPendingLongPressRunnables();
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (ev.getActionMasked() == MotionEvent.ACTION_UP
                        && Math.hypot(ev.getRawX() - touchDownRawX, ev.getRawY() - touchDownRawY) > tapMoveSlopPx) {
                    touchMovedBeyondTapSlop = true;
                }
                if (touchMovedBeyondTapSlop || isMultiTouchGesture
                        || (hsvHomePages != null && hsvHomePages.isPaging())
                        || (drawerController != null && drawerController.isDragging())
                        || (drawerScrollbar != null && drawerScrollbar.isDragging())) {
                    lastSwipeEndTimeMs = SystemClock.uptimeMillis();
                }
                isPrimaryPointerDown = false;
                cancelPendingLongPressRunnables();
                break;
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        lastTouchRawX = ev.getRawX();
        lastTouchRawY = ev.getRawY();

        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            DisplayRefreshHelper.requestInteractiveBoost(this, true);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            DisplayRefreshHelper.requestInteractiveBoost(this, false);
        }

        if (isDragActive) {
            handleDragTouchEvent(ev);
            return true;
        }

        // Block all home-screen touch handling while the Discover feed overlay is open.
        // The pixelFeedOverlay handles its own swipe-left close gesture; nothing underneath
        // (pager, icons, long-press handlers) should receive input in this state.
        if (isDiscoverFeedOpen && pixelFeedOverlay != null
                && pixelFeedOverlay.getVisibility() == View.VISIBLE) {
            // Cancel any in-progress home interactions on first touch-down in this state.
            if (action == MotionEvent.ACTION_DOWN) {
                cancelPendingLongPressRunnables();
            }
            // Let the feed overlay consume the event; do not fall through to home logic.
            return pixelFeedOverlay.dispatchTouchEvent(ev);
        }

        if (activeWidgetResizeOverlay != null && action == MotionEvent.ACTION_DOWN) {
            View hitFrame = (activeWidgetResizeFrame != null) ? activeWidgetResizeFrame : activeWidgetResizeOverlay;
            boolean insideFrame = isTouchInsideView(hitFrame, ev.getRawX(), ev.getRawY(), 26f);
            boolean insideBar = (activeWidgetResizeActionBar != null)
                    && isTouchInsideView(activeWidgetResizeActionBar, ev.getRawX(), ev.getRawY(), 10f);
            if (!insideFrame && !insideBar) {
                exitWidgetResizeMode();
            }
        }

        updateTouchGestureState(ev);

        boolean canRunHomeGestures = (drawerController == null || !drawerController.isVisibleOrAnimating())
                && !isDiscoverFeedOpen
                && !isCustomizationPanelShown()
                && !isWindowModeActive
                && activeWidgetResizeOverlay == null
                && !isDragActive;

        if (canRunHomeGestures && workspaceScaleDetector != null) {
            workspaceScaleDetector.onTouchEvent(ev);
        }

        if (canRunHomeGestures) {
            if (action == MotionEvent.ACTION_DOWN) {
                swipeDownGestureTriggered = false;
                captureTouchedSwipeUpTarget(ev.getRawX(), ev.getRawY());
            } else if (action == MotionEvent.ACTION_MOVE && touchedSwipeUpItem != null && !swipeUpActionTriggered) {
                float dx = Math.abs(ev.getRawX() - touchDownRawX);
                float dy = ev.getRawY() - touchDownRawY;
                float density = getResources().getDisplayMetrics().density;
                if (dy < -(24f * density) && Math.abs(dy) > dx * 1.35f
                        && (hsvHomePages == null || !hsvHomePages.isPaging())) {
                    swipeUpActionTriggered = true;
                    cancelPendingLongPressRunnables();
                    dispatchWorkspaceTouchCancel();
                    executeTouchedSwipeUpAction();
                    return true;
                }
            } else if (action == MotionEvent.ACTION_MOVE && !swipeDownGestureTriggered) {
                float dx = Math.abs(ev.getRawX() - touchDownRawX);
                float dy = ev.getRawY() - touchDownRawY;
                float density = getResources().getDisplayMetrics().density;
                if (dy > (36f * density) && dy > dx * 1.45f
                        && (hsvHomePages == null || !hsvHomePages.isPaging())
                        && getSwipeDownGestureAction() != GESTURE_ACTION_NONE
                        && touchDownRawY < getScreenHeight() * 0.85f) {
                    swipeDownGestureTriggered = true;
                    cancelPendingLongPressRunnables();
                    dispatchWorkspaceTouchCancel();
                    executeGestureAction(getSwipeDownGestureAction());
                    return true;
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (action == MotionEvent.ACTION_UP && !touchMovedBeyondTapSlop && !isMultiTouchGesture) {
                    if (getDoubleTapGestureAction() != GESTURE_ACTION_NONE && isTouchInsideEmptyHomeArea(ev.getRawX(), ev.getRawY())) {
                        long now = SystemClock.uptimeMillis();
                        float dist = (float) Math.hypot(ev.getRawX() - lastHomeEmptyTapX, ev.getRawY() - lastHomeEmptyTapY);
                        if (now - lastHomeEmptyTapTimeMs <= 340L && dist < 80f * getResources().getDisplayMetrics().density) {
                            lastHomeEmptyTapTimeMs = 0L;
                            executeGestureAction(getDoubleTapGestureAction());
                            clearTouchedSwipeUpTarget();
                            return true;
                        }
                        lastHomeEmptyTapTimeMs = now;
                        lastHomeEmptyTapX = ev.getRawX();
                        lastHomeEmptyTapY = ev.getRawY();
                    }
                }
                clearTouchedSwipeUpTarget();
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            clearTouchedSwipeUpTarget();
        }

        boolean drawerInterceptAllowed = (drawerController != null)
                && (drawerController.isVisibleOrAnimating() || (activeWidgetResizeOverlay == null && resizingWidgetId == -1));
        if (drawerInterceptAllowed && drawerController.onDispatchTouchEvent(ev)) {
            return true;
        }

        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            boolean drawerClosed = (drawerController == null || !drawerController.isVisibleOrAnimating());
            boolean panelClosed = (customizationPanelOverlay == null || customizationPanelOverlay.getVisibility() != View.VISIBLE);
            boolean resizeInactive = (activeWidgetResizeOverlay == null && resizingWidgetId == -1);
            if (drawerClosed && panelClosed && resizeInactive && !isWindowModeActive && !isDiscoverFeedOpen) {
                final int downSeq = touchDownSeq;
                // 1. Long press detector for Original Google Search Bar (require deliberate stillness + hold)
                final View topSearchContainer = findViewById(R.id.search_bar_top_container);
                final View bottomSearchContainer = findViewById(R.id.search_bar_container);
                final View activeSearchContainer = (topSearchContainer != null && topSearchContainer.getVisibility() == View.VISIBLE)
                        ? topSearchContainer
                        : ((bottomSearchContainer != null && bottomSearchContainer.getVisibility() == View.VISIBLE) ? bottomSearchContainer : null);

                if (activeSearchContainer != null && isTouchInsideView(activeSearchContainer, ev.getRawX(), ev.getRawY(), 0f)) {
                    searchBarLongPressRunnable = new Runnable() {
                        @Override
                        public void run() {
                            searchBarLongPressRunnable = null;
                            if (downSeq == touchDownSeq && canStartGestureDragHold()
                                    && (drawerController == null || !drawerController.isVisibleOrAnimating())
                                    && activeSearchContainer.getVisibility() == View.VISIBLE) {
                                startDragSpecialItem(SPECIAL_ITEM_SEARCH_BAR, "Google Search Bar", activeSearchContainer);
                            }
                        }
                    };
                    mainHandler.postDelayed(searchBarLongPressRunnable, LONG_PRESS_SPECIAL_HOLD_MS);
                }

                // 2. Long press detector for Calendar on current page
                final View currGlanceView = pageGlanceViews.get(currentPage);
                if (currGlanceView != null && currGlanceView.getVisibility() == View.VISIBLE
                        && isTouchInsideView(currGlanceView, ev.getRawX(), ev.getRawY(), 0f)) {
                    atAGlanceLongPressRunnable = new Runnable() {
                        @Override
                        public void run() {
                            atAGlanceLongPressRunnable = null;
                            if (downSeq == touchDownSeq && canStartGestureDragHold()
                                    && (drawerController == null || !drawerController.isVisibleOrAnimating())
                                    && currGlanceView.isAttachedToWindow()) {
                                startDragSpecialItem(SPECIAL_ITEM_CALENDAR, "At a Glance (Calendar)", currGlanceView);
                            }
                        }
                    };
                    mainHandler.postDelayed(atAGlanceLongPressRunnable, LONG_PRESS_SPECIAL_HOLD_MS);
                }

                // 3. Long press detector for placed AppWidgets on current page
                List<View> currWidgets = pageWidgetWrappers.get(currentPage);
                if (currWidgets != null) {
                    for (final View wWrapper : currWidgets) {
                        if (wWrapper != null && wWrapper.getVisibility() == View.VISIBLE
                                && isTouchInsideView(wWrapper, ev.getRawX(), ev.getRawY(), 0f)) {
                            Object tagObj = wWrapper.getTag();
                            if (tagObj instanceof WidgetDragTag) {
                                final WidgetDragTag dTag = (WidgetDragTag) tagObj;
                                widgetLongPressRunnable = new Runnable() {
                                    @Override
                                    public void run() {
                                        widgetLongPressRunnable = null;
                                        if (downSeq == touchDownSeq && canStartGestureDragHold()
                                                && (drawerController == null || !drawerController.isVisibleOrAnimating())
                                                && wWrapper.isAttachedToWindow()) {
                                            startDragWidget(dTag.pw.page, dTag.pw.id, dTag.label, dTag.pw.spanCols, dTag.pw.spanRows, wWrapper);
                                        }
                                    }
                                };
                                mainHandler.postDelayed(widgetLongPressRunnable, LONG_PRESS_WIDGET_HOLD_MS);
                            }
                            break;
                        }
                    }
                }
                // 4. Long press detector for empty Home space & gaps between app icons / rows / dock
                if (searchBarLongPressRunnable == null
                        && atAGlanceLongPressRunnable == null
                        && widgetLongPressRunnable == null
                        && isTouchInsideEmptyHomeArea(ev.getRawX(), ev.getRawY())) {
                    emptyHomeLongPressRunnable = new Runnable() {
                        @Override
                        public void run() {
                            emptyHomeLongPressRunnable = null;
                            if (downSeq == touchDownSeq
                                    && canStartGestureDragHold()
                                    && !isDiscoverFeedOpen
                                    && activeWidgetResizeOverlay == null
                                    && (customizationPanelOverlay == null
                                            || customizationPanelOverlay.getVisibility() != View.VISIBLE)
                                    && (drawerController == null || !drawerController.isVisibleOrAnimating())) {
                                cancelPendingLongPressRunnables();
                                dispatchWorkspaceTouchCancel();
                                if (rootLayout != null) {
                                    rootLayout.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                                }
                                showCustomizationPanel();
                            }
                        }
                    };
                    mainHandler.postDelayed(emptyHomeLongPressRunnable, LONG_PRESS_EMPTY_HOLD_MS);
                }
            }
        }

        return super.dispatchTouchEvent(ev);
    }

    private void setupAtAGlance() {
        SimpleDateFormat sdf = new SimpleDateFormat("EEE, d MMM", Locale.getDefault());
        String currentDate = sdf.format(new Date());
        if (tvDate != null) {
            tvDate.setText(currentDate);
        }
        refreshGlanceDateText();

        View atAGlance = findViewById(R.id.at_a_glance);
        if (atAGlance != null) {
            atAGlance.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isGestureTapEligible()) return;
                    openCalendar();
                }
            });
            atAGlance.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(final View v) {
                    handleDeferredViewLongClick(new Runnable() {
                        @Override
                        public void run() {
                            startDragSpecialItem(SPECIAL_ITEM_CALENDAR, "At a Glance (Calendar)", v);
                        }
                    }, atAGlanceLongPressRunnable != null, LONG_PRESS_SPECIAL_HOLD_MS);
                    return true;
                }
            });
        }
        updateAtAGlanceVisibility();
    }

    private void openCalendar() {
        try {
            Uri.Builder builder = CalendarContract.CONTENT_URI.buildUpon();
            builder.appendPath("time");
            builder.appendPath(Long.toString(System.currentTimeMillis()));
            Intent intent = new Intent(Intent.ACTION_VIEW, builder.build());
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            try {
                Intent intent = getPackageManager().getLaunchIntentForPackage("com.google.android.calendar");
                if (intent != null) {
                    startActivity(intent);
                } else {
                    Toast.makeText(this, "Calendar app not found", Toast.LENGTH_SHORT).show();
                }
            } catch (Exception ignored) {}
        }
    }

    private void setupCustomizationPanel() {
        customizationPanelOverlay = findViewById(R.id.customization_panel_overlay);
        panelCustomizationCard = findViewById(R.id.panel_customization_card);
        llWallpaperCards = findViewById(R.id.ll_wallpaper_cards);
        cardWallpaperCurrent = findViewById(R.id.card_wallpaper_current);
        ivWallpaperThumbCurrent = findViewById(R.id.iv_wallpaper_thumb_current);
        cardWallpaperTheme1 = findViewById(R.id.card_wallpaper_theme1);
        ivWallpaperThumb1 = findViewById(R.id.iv_wallpaper_thumb_1);
        cardWallpaperTheme2 = findViewById(R.id.card_wallpaper_theme2);
        ivWallpaperThumb2 = findViewById(R.id.iv_wallpaper_thumb_2);
        cardWallpaperTheme3 = findViewById(R.id.card_wallpaper_theme3);
        ivWallpaperThumb3 = findViewById(R.id.iv_wallpaper_thumb_3);
        rowActionWallpaper = findViewById(R.id.row_action_wallpaper);
        rowActionWidgets = findViewById(R.id.row_action_widgets);
        rowActionApps = findViewById(R.id.row_action_apps);
        rowActionSettings = findViewById(R.id.row_action_settings);
        dragBlurOverlay = findViewById(R.id.drag_blur_overlay);
        hsvDragPageChips = findViewById(R.id.hsv_drag_page_chips);
        llDragPageChips = findViewById(R.id.ll_drag_page_chips);

        float density = getResources().getDisplayMetrics().density;
        applyRoundedCardOutline(cardWallpaperCurrent, 18f * density);
        applyRoundedCardOutline(ivWallpaperThumbCurrent, 15f * density);
        applyRoundedCardOutline(cardWallpaperTheme1, 18f * density);
        applyRoundedCardOutline(ivWallpaperThumb1, 17f * density);
        applyRoundedCardOutline(cardWallpaperTheme2, 18f * density);
        applyRoundedCardOutline(ivWallpaperThumb2, 17f * density);
        applyRoundedCardOutline(cardWallpaperTheme3, 18f * density);
        applyRoundedCardOutline(ivWallpaperThumb3, 17f * density);

        if (customizationPanelOverlay != null) {
            customizationPanelOverlay.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    hideCustomizationPanel();
                }
            });
        }

        View.OnClickListener wpClickListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideCustomizationPanel();
                openWallpaperAndStyle();
            }
        };

        if (cardWallpaperCurrent != null) {
            cardWallpaperCurrent.setOnClickListener(wpClickListener);
        }
        if (cardWallpaperTheme1 != null) {
            cardWallpaperTheme1.setOnClickListener(wpClickListener);
        }
        if (cardWallpaperTheme2 != null) {
            cardWallpaperTheme2.setOnClickListener(wpClickListener);
        }
        if (cardWallpaperTheme3 != null) {
            cardWallpaperTheme3.setOnClickListener(wpClickListener);
        }
        if (rowActionWallpaper != null) rowActionWallpaper.setOnClickListener(wpClickListener);

        if (rowActionWidgets != null) {
            rowActionWidgets.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    hideCustomizationPanel();
                    showGroupedWidgetPicker();
                }
            });
        }

        if (rowActionApps != null) {
            rowActionApps.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    hideCustomizationPanel();
                    openAppDrawer();
                }
            });
        }

        if (rowActionSettings != null) {
            rowActionSettings.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    hideCustomizationPanel();
                    showModernHomeSettings();
                }
            });
        }

        int[] panelModeIds = {R.id.panel_mode_standard, R.id.panel_mode_work, R.id.panel_mode_evening, R.id.panel_mode_travel};
        for (int i = 0; i < panelModeIds.length; i++) {
            final int modeIdx = i;
            View mv = findViewById(panelModeIds[i]);
            if (mv != null) {
                mv.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        switchHomeFocusMode(modeIdx);
                        updateCustomizationPanelModePills();
                    }
                });
            }
        }
        updateCustomizationPanelModePills();
    }

    private void updateCustomizationPanelModePills() {
        int activeMode = FocusModeHelper.getActiveMode(this);
        View focusContainer = findViewById(R.id.ll_panel_focus_modes);
        if (focusContainer != null) {
            focusContainer.setVisibility(activeMode != FocusModeHelper.MODE_STANDARD ? View.VISIBLE : View.GONE);
        }
        boolean isNight = LauncherTheme.isNightMode(this);
        int[] ids = {R.id.panel_mode_standard, R.id.panel_mode_work, R.id.panel_mode_evening, R.id.panel_mode_travel};
        int actFill = LauncherTheme.accentPrimary(this, isNight);
        int inactFill = isNight ? 0x24FFFFFF : 0x14000000;
        int inactText = LauncherTheme.textPrimary(isNight);
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < ids.length; i++) {
            TextView tv = findViewById(ids[i]);
            if (tv == null) continue;
            boolean on = (activeMode == i);
            tv.setBackground(LauncherTheme.makeRoundedRectDrawable(on ? actFill : inactFill, Color.TRANSPARENT, 16f * density, 0));
            tv.setTextColor(on ? Color.WHITE : inactText);
        }
    }

    private boolean isCustomizationPanelShown() {
        return (customizationPanelOverlay != null && customizationPanelOverlay.getVisibility() == View.VISIBLE)
                || (panelCustomizationDialog != null && panelCustomizationDialog.isShowing());
    }

    private void showCustomizationPanel() {
        final boolean useGlassDialog = LauncherTheme.isLiquidGlass(this) && Build.VERSION.SDK_INT >= 31;
        if (!useGlassDialog && (customizationPanelOverlay == null || customizationPanelOverlay.getVisibility() == View.VISIBLE)) {
            return;
        }
        if (isCustomizationPanelShown() || isCustomizationPanelOpeningOrShown) return;
        if (appDrawer != null && appDrawer.getVisibility() == View.VISIBLE) return;
        if (panelCustomizationCard == null) return;

        loadCustomizationWallpaperPreviewsAsync();
        updateCustomizationPanelModePills();

        final float density = getResources().getDisplayMetrics().density;
        final float startOffsetY = 80f * density;
        if (customizationPanelOverlay != null) {
            Object oldAnim = customizationPanelOverlay.getTag();
            if (oldAnim instanceof ValueAnimator) {
                ((ValueAnimator) oldAnim).cancel();
            }
        }
        DisplayRefreshHelper.requestInteractiveBoost(this, true);
        isCustomizationPanelOpeningOrShown = true;
        boolean nightNow = LauncherTheme.isNightMode(this);
        LauncherTheme.applyCustomizationPanelTheme(this, nightNow, panelCustomizationCard);

        if (useGlassDialog) {
            if (panelCustomizationCard.getParent() instanceof ViewGroup) {
                ((ViewGroup) panelCustomizationCard.getParent()).removeView(panelCustomizationCard);
            }
            FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            panelCustomizationCard.setLayoutParams(cardLp);
            int cardWidth = Math.max(Math.round(280 * density), getScreenWidth() - Math.round(32 * density));
            final FloatingGlassPopup dlg = new FloatingGlassPopup(
                    this, panelCustomizationCard, cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT, true);
            dlg.setCornerDp(28f);
            dlg.setOnDismissListener(new PopupWindow.OnDismissListener() {
                @Override
                public void onDismiss() {
                    if (panelCustomizationDialog == dlg) {
                        panelCustomizationDialog = null;
                    }
                    isCustomizationPanelOpeningOrShown = false;
                    if (panelCustomizationCard != null && customizationPanelOverlay != null) {
                        if (panelCustomizationCard.getParent() instanceof ViewGroup) {
                            ((ViewGroup) panelCustomizationCard.getParent()).removeView(panelCustomizationCard);
                        }
                        FrameLayout.LayoutParams restoreLp = new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        restoreLp.gravity = Gravity.BOTTOM;
                        restoreLp.leftMargin = Math.round(16 * density);
                        restoreLp.rightMargin = Math.round(16 * density);
                        restoreLp.bottomMargin = Math.round(160 * density);
                        panelCustomizationCard.setLayoutParams(restoreLp);
                        UiMotion.resetPopupScaleState(panelCustomizationCard);
                        customizationPanelOverlay.addView(panelCustomizationCard);
                    }
                    onPixelPopupDismissed(dlg);
                    updateHomeSystemGestureExclusion();
                }
            });
            panelCustomizationDialog = dlg;
            registerPopupGlassBlur(dlg);
            if (LauncherTheme.isLiquidGlassIos(this)) {
                dlg.enableShrinkOnDismiss(0.5f, 0.90f);
            }
            bindWorkspaceLensBackdrop(panelCustomizationCard);
            dlg.showAtLocation(rootLayout, Gravity.BOTTOM, 0, Math.round(160 * density));
            UiMotion.animatePopIn(panelCustomizationCard, 0.5f, 0.85f, 18f);
            updateHomeSystemGestureExclusion();
            DisplayRefreshHelper.requestInteractiveBoost(this, false);
            return;
        }

        if (panelCustomizationCard.getParent() != customizationPanelOverlay) {
            if (panelCustomizationCard.getParent() instanceof ViewGroup) {
                ((ViewGroup) panelCustomizationCard.getParent()).removeView(panelCustomizationCard);
            }
            FrameLayout.LayoutParams restoreLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            restoreLp.gravity = Gravity.BOTTOM;
            restoreLp.leftMargin = Math.round(16 * density);
            restoreLp.rightMargin = Math.round(16 * density);
            restoreLp.bottomMargin = Math.round(160 * density);
            panelCustomizationCard.setLayoutParams(restoreLp);
            customizationPanelOverlay.addView(panelCustomizationCard);
        }
        customizationPanelOverlay.setBackgroundColor(0x4D000000);
        customizationPanelOverlay.setVisibility(View.VISIBLE);
        refreshLongPressGlassBlur();
        updateHomeSystemGestureExclusion();
        customizationPanelOverlay.setAlpha(0f);
        UiMotion.resetPopupScaleState(panelCustomizationCard);
        panelCustomizationCard.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        panelCustomizationCard.setTranslationY(startOffsetY);
        DisplayRefreshHelper.setFrameContentVelocity(panelCustomizationCard, 2800f);

        final DisplayRefreshHelper.FramePacer pacer = new DisplayRefreshHelper.FramePacer();
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(DisplayRefreshHelper.scaleDurationMs(220L));
        va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                if (!pacer.shouldRender(animation)) return;
                float raw = (float) animation.getAnimatedValue();
                float ease = UiMotion.EMPHASIZED_DECEL.getInterpolation(raw);
                if (customizationPanelOverlay != null) {
                    customizationPanelOverlay.setAlpha(Math.min(1f, raw * 1.4f));
                }
                if (panelCustomizationCard != null) {
                    panelCustomizationCard.setTranslationY(startOffsetY * (1f - ease));
                }
            }
        });
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (customizationPanelOverlay != null) {
                    customizationPanelOverlay.setTag(null);
                    customizationPanelOverlay.setAlpha(1f);
                }
                if (panelCustomizationCard != null) {
                    panelCustomizationCard.setLayerType(View.LAYER_TYPE_NONE, null);
                    panelCustomizationCard.setTranslationY(0f);
                }
                DisplayRefreshHelper.requestInteractiveBoost(MainActivity.this, false);
            }
        });
        customizationPanelOverlay.setTag(va);
        va.start();
    }

    private void hideCustomizationPanel() {
        if (panelCustomizationDialog != null) {
            FloatingGlassPopup dlg = panelCustomizationDialog;
            panelCustomizationDialog = null;
            isCustomizationPanelOpeningOrShown = false;
            try {
                if (dlg.isShowing()) dlg.dismiss();
            } catch (Throwable ignored) {}
            return;
        }
        if (customizationPanelOverlay == null || customizationPanelOverlay.getVisibility() != View.VISIBLE) return;

        isCustomizationPanelOpeningOrShown = false;
        refreshLongPressGlassBlur();
        Object oldAnim = customizationPanelOverlay.getTag();
        if (oldAnim instanceof ValueAnimator) {
            ((ValueAnimator) oldAnim).cancel();
        }
        DisplayRefreshHelper.requestInteractiveBoost(this, true);
        final float targetOffsetY = 80f * getResources().getDisplayMetrics().density;
        final float startAlpha = customizationPanelOverlay.getAlpha();
        final float startY = panelCustomizationCard != null ? panelCustomizationCard.getTranslationY() : 0f;
        if (panelCustomizationCard != null) {
            panelCustomizationCard.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            DisplayRefreshHelper.setFrameContentVelocity(panelCustomizationCard, 2800f);
        }
        final DisplayRefreshHelper.FramePacer pacer = new DisplayRefreshHelper.FramePacer();
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(DisplayRefreshHelper.scaleDurationMs(180L));
        va.setInterpolator(new AccelerateInterpolator(1.4f));
        va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                if (!pacer.shouldRender(animation)) return;
                float t = (float) animation.getAnimatedValue();
                if (customizationPanelOverlay != null) {
                    customizationPanelOverlay.setAlpha(startAlpha * (1f - t));
                }
                if (panelCustomizationCard != null) {
                    panelCustomizationCard.setTranslationY(startY + (targetOffsetY - startY) * t);
                }
            }
        });
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean canceled = false;

            @Override
            public void onAnimationCancel(android.animation.Animator animation) {
                canceled = true;
            }

            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (panelCustomizationCard != null) {
                    panelCustomizationCard.setLayerType(View.LAYER_TYPE_NONE, null);
                    if (!canceled) {
                        panelCustomizationCard.setTranslationY(0f);
                    }
                }
                if (customizationPanelOverlay != null) {
                    customizationPanelOverlay.setTag(null);
                    if (!canceled) {
                        customizationPanelOverlay.setVisibility(View.GONE);
                        customizationPanelOverlay.setAlpha(1f);
                        refreshLongPressGlassBlur();
                        updateHomeSystemGestureExclusion();
                    }
                }
                DisplayRefreshHelper.requestInteractiveBoost(MainActivity.this, false);
            }
        });
        customizationPanelOverlay.setTag(va);
        va.start();
    }

    private void applyRoundedCardOutline(View v, final float radiusPx) {
        if (v == null) return;
        v.setClipToOutline(true);
        v.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
            }
        });
    }

    private void loadCustomizationWallpaperPreviewsAsync() {
        final float density = getResources().getDisplayMetrics().density;
        final int curW = Math.max(96, Math.round(94f * density));
        final int curH = Math.max(104, Math.round(102f * density));
        final int cardW = Math.max(64, Math.round(58f * density));
        final int cardH = Math.max(108, Math.round(108f * density));
        final boolean isNight = LauncherTheme.isNightMode(this);

        Bitmap fastCurrent = DeviceWallpaperHelper.getCachedCurrentThumb(this);
        if (fastCurrent != null && ivWallpaperThumbCurrent != null) {
            ivWallpaperThumbCurrent.setImageBitmap(fastCurrent);
        }
        List<DeviceWallpaperHelper.WallpaperOption> fastOptions =
                DeviceWallpaperHelper.getCachedOptions(this, isNight);
        if (fastOptions != null) {
            bindSuggestedWallpaperCards(fastOptions, density);
        }

        final int gen = ++wallpaperPreviewGeneration;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Bitmap currentBmp = DeviceWallpaperHelper.loadCurrentWallpaperThumbnail(MainActivity.this, curW, curH);
                final List<DeviceWallpaperHelper.WallpaperOption> options =
                        DeviceWallpaperHelper.loadAvailableDeviceWallpapers(
                                MainActivity.this, 8, cardW, cardH, isNight);
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (gen != wallpaperPreviewGeneration || isDestroyed() || isFinishing()) return;
                        if (currentBmp != null && ivWallpaperThumbCurrent != null) {
                            ivWallpaperThumbCurrent.setImageBitmap(currentBmp);
                        }
                        bindSuggestedWallpaperCards(options, density);
                    }
                });
            }
        }).start();
    }

    private void bindSuggestedWallpaperCards(List<DeviceWallpaperHelper.WallpaperOption> options, float density) {
        View[] fixedCards = new View[]{cardWallpaperTheme1, cardWallpaperTheme2, cardWallpaperTheme3};
        ImageView[] fixedThumbs = new ImageView[]{ivWallpaperThumb1, ivWallpaperThumb2, ivWallpaperThumb3};

        if (llWallpaperCards != null && !extraWallpaperCards.isEmpty()) {
            for (View extra : extraWallpaperCards) {
                llWallpaperCards.removeView(extra);
            }
            extraWallpaperCards.clear();
        }

        int count = options != null ? options.size() : 0;
        for (int i = 0; i < fixedCards.length; i++) {
            View card = fixedCards[i];
            ImageView iv = fixedThumbs[i];
            if (card == null) continue;
            if (i < count) {
                final DeviceWallpaperHelper.WallpaperOption opt = options.get(i);
                card.setVisibility(View.VISIBLE);
                if (iv != null && opt.thumbnailBitmap != null && !opt.thumbnailBitmap.isRecycled()) {
                    iv.setImageBitmap(opt.thumbnailBitmap);
                }
                card.setContentDescription(opt.title);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        onSuggestedWallpaperCardClicked(opt);
                    }
                });
            } else {
                card.setVisibility(View.GONE);
            }
        }

        if (llWallpaperCards != null && count > fixedCards.length) {
            int widthPx = Math.round(58f * density);
            int heightPx = Math.round(108f * density);
            int gapPx = Math.round(10f * density);
            int endGapPx = Math.round(4f * density);
            int padPx = Math.round(1f * density);
            if (cardWallpaperTheme3 != null && cardWallpaperTheme3.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                ((LinearLayout.LayoutParams) cardWallpaperTheme3.getLayoutParams()).setMarginEnd(gapPx);
            }
            for (int i = fixedCards.length; i < count; i++) {
                final DeviceWallpaperHelper.WallpaperOption opt = options.get(i);
                FrameLayout card = new FrameLayout(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(widthPx, heightPx);
                lp.setMarginEnd(i == count - 1 ? endGapPx : gapPx);
                card.setLayoutParams(lp);
                card.setBackgroundResource(R.drawable.wallpaper_card_selected);
                card.setPadding(padPx, padPx, padPx, padPx);
                card.setClickable(true);
                card.setFocusable(true);
                card.setContentDescription(opt.title);
                applyRoundedCardOutline(card, 18f * density);

                ImageView iv = new ImageView(this);
                iv.setLayoutParams(new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                applyRoundedCardOutline(iv, 17f * density);
                if (opt.thumbnailBitmap != null && !opt.thumbnailBitmap.isRecycled()) {
                    iv.setImageBitmap(opt.thumbnailBitmap);
                }
                card.addView(iv);
                card.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        onSuggestedWallpaperCardClicked(opt);
                    }
                });
                llWallpaperCards.addView(card);
                extraWallpaperCards.add(card);
            }
        } else if (cardWallpaperTheme3 != null
                && cardWallpaperTheme3.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            ((LinearLayout.LayoutParams) cardWallpaperTheme3.getLayoutParams()).setMarginEnd(Math.round(4f * density));
        }
    }

    private void onSuggestedWallpaperCardClicked(final DeviceWallpaperHelper.WallpaperOption opt) {
        if (opt == null) {
            hideCustomizationPanel();
            openWallpaperAndStyle();
            return;
        }
        if (opt.isLive && opt.liveComponent != null) {
            hideCustomizationPanel();
            try {
                Intent liveIntent = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
                liveIntent.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, opt.liveComponent);
                startActivity(liveIntent);
                return;
            } catch (Exception ignored) {
                openWallpaperAndStyle();
                return;
            }
        }

        final String[] choices = new String[]{"Home screen", "Lock screen", "Home and lock screens"};
        new AlertDialog.Builder(this)
                .setTitle(opt.title != null && !opt.title.isEmpty() ? opt.title : "Set wallpaper")
                .setItems(choices, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        int flags = WallpaperManager.FLAG_SYSTEM;
                        if (which == 1) {
                            flags = WallpaperManager.FLAG_LOCK;
                        } else if (which == 2) {
                            flags = WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK;
                        }
                        Toast.makeText(MainActivity.this, "Applying wallpaper...", Toast.LENGTH_SHORT).show();
                        DeviceWallpaperHelper.applyStaticWallpaperAsync(
                                MainActivity.this,
                                opt,
                                flags,
                                new Runnable() {
                                    @Override
                                    public void run() {
                                        Configuration cfg = getResources().getConfiguration();
                                        applySystemTheme(cfg);
                                        if (isThemedIconsEnabled()) {
                                            ensureThemedIconsReadyAsync();
                                        }
                                        if (isCustomizationPanelShown()) {
                                            loadCustomizationWallpaperPreviewsAsync();
                                        }
                                        Toast.makeText(MainActivity.this, "Wallpaper updated", Toast.LENGTH_SHORT).show();
                                    }
                                },
                                new Runnable() {
                                    @Override
                                    public void run() {
                                        Toast.makeText(MainActivity.this, "Could not apply wallpaper", Toast.LENGTH_SHORT).show();
                                    }
                                });
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void openWallpaperAndStyle() {
        try {
            Intent customPicker = new Intent();
            customPicker.setComponent(new ComponentName(
                    "com.google.android.apps.wallpaper",
                    "com.android.customization.picker.CustomizationPickerActivity"));
            if (customPicker.resolveActivity(getPackageManager()) != null) {
                startActivity(customPicker);
                return;
            }
        } catch (Exception ignored) {}
        try {
            Intent intent = new Intent(Intent.ACTION_SET_WALLPAPER);
            startActivity(Intent.createChooser(intent, "Wallpaper and style"));
        } catch (Exception e) {
            try {
                Intent fallback = getPackageManager().getLaunchIntentForPackage("com.google.android.apps.wallpaper");
                if (fallback != null) startActivity(fallback);
            } catch (Exception ignored) {}
        }
    }

    private void openWidgetsPicker() {
        try {
            int appWidgetId = appWidgetHost.allocateAppWidgetId();
            Intent pickIntent = new Intent(AppWidgetManager.ACTION_APPWIDGET_PICK);
            pickIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
            startActivityForResult(pickIntent, REQUEST_PICK_APPWIDGET);
        } catch (Exception e) {
            Toast.makeText(this, "Could not open widget picker: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private static final int REQUEST_CODE_ROLE_HOME = 1099;

    public boolean isDefaultHome() {
        try {
            Intent homeIntent = new Intent(Intent.ACTION_MAIN);
            homeIntent.addCategory(Intent.CATEGORY_HOME);
            ResolveInfo resolveInfo = getPackageManager().resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY);
            if (resolveInfo != null && resolveInfo.activityInfo != null) {
                return getPackageName().equals(resolveInfo.activityInfo.packageName);
            }
        } catch (Exception ignored) {}
        return false;
    }

    public void requestDefaultHomeRole() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                android.app.role.RoleManager roleManager = (android.app.role.RoleManager) getSystemService(Context.ROLE_SERVICE);
                if (roleManager != null && roleManager.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) {
                    if (!roleManager.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
                        Intent roleIntent = roleManager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME);
                        startActivityForResult(roleIntent, REQUEST_CODE_ROLE_HOME);
                        return;
                    } else {
                        Toast.makeText(this, "LW Launcher is already your default launcher!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                }
            }
            Intent intent = new Intent(Settings.ACTION_HOME_SETTINGS);
            startActivity(intent);
        } catch (Exception e) {
            try {
                Intent fallback = new Intent(Settings.ACTION_SETTINGS);
                startActivity(fallback);
            } catch (Exception ignored) {}
        }
    }

    private void applyOneTimePixelParityDefaults() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (prefs.getBoolean("pref_px52_pixel_parity_v1", false)) return;
        LauncherTheme.setActiveSurfaceStyle(this, LauncherTheme.SURFACE_PIXEL_CLEAN);
        prefs.edit()
                .putBoolean(PREF_KEY_DRAWER_CATEGORIES, false)
                .putBoolean("pref_px52_pixel_parity_v1", true)
                .apply();
        LawnchairPrefsHelper.setHomeButtonAction(this, LawnchairPrefsHelper.HOME_BTN_DEFAULT);
    }

    private void checkFirstRunRolePrompt() {
        try {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            boolean prompted = prefs.getBoolean("pref_prompted_default_home", false);
            if (!prompted && !isDefaultHome()) {
                prefs.edit().putBoolean("pref_prompted_default_home", true).apply();
                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (!isFinishing() && !isDefaultHome()) {
                            requestDefaultHomeRole();
                        }
                    }
                }, 1000);
            }
        } catch (Exception ignored) {}
    }

    private int lastAppliedIconShape = -1;
    private int lastAppliedIconRoundness = -1;
    private String lastAppliedIconPack = "";
    private String lastAppliedSystemFontSig = "";

    private void showHomeSettingsDialog() {
        openHomeSettingsScreen(HomeSettingsActivity.SCREEN_ROOT);
    }

    private void showModernHomeSettings() {
        openHomeSettingsScreen(HomeSettingsActivity.SCREEN_ROOT);
    }

    private void openHomeSettingsScreen(String screenId) {
        try {
            Intent intent = new Intent(this, HomeSettingsActivity.class);
            if (!TextUtils.isEmpty(screenId)) {
                intent.putExtra(HomeSettingsActivity.EXTRA_INITIAL_SCREEN, screenId);
                if (HomeSettingsActivity.SCREEN_PRIVATE_SPACE.equals(screenId) && isPrivateVaultUnlocked) {
                    intent.putExtra(HomeSettingsActivity.EXTRA_PRIVATE_VERIFIED, true);
                }
            }
            startActivityForResult(intent, REQUEST_HOME_SETTINGS);
            overridePendingTransition(android.R.anim.fade_in, 0);
        } catch (Throwable t) {
            Toast.makeText(this, "Could not open Home settings", Toast.LENGTH_SHORT).show();
        }
    }

    private void applyAllHomeSettingsFromPrefs() {
        applyHomeRotationPreference();
        if (hsvHomePages != null) {
            hsvHomePages.setInfiniteScrollEnabled(LawnchairPrefsHelper.isInfiniteScrollEnabled(this));
        }
        applyHomeStatusBarSettings();
        attachOriginalSearchWidgetToActiveContainer();
        updateAtAGlanceVisibility();
        refreshGlanceDateText();
        applyIconScaleAndLabelSettings();
        boolean themedHome = isThemedIconsEnabled();
        for (HomeItemAdapter a : pageAdapters) {
            a.setUseThemedIcons(themedHome);
        }
        if (themedHome) {
            ensureThemedIconsReadyAsync();
        }
        if (appAdapter != null) {
            appAdapter.setUseThemedIcons(LawnchairPrefsHelper.isThemedDrawerIconsEnabled(this));
        }
        if (drawerListAdapter != null) {
            drawerListAdapter.setNumColumns(LawnchairPrefsHelper.getDrawerColumns(this));
        }
        if (drawerScrollbar != null) {
            drawerScrollbar.setVisibility(LawnchairPrefsHelper.isDrawerShowScrollbar(this)
                    ? View.VISIBLE : View.GONE);
        }
        lastAppliedDrawerBottomOrder = null;
        applyDrawerLayoutOrder();
        syncDrawerSearchCapsuleMode(isDrawerGoogleWidgetEnabled());
        syncSearchBarProviderHint();
        invalidateAllHomeFolderCaches();
        for (HomeItemAdapter a : pageAdapters) {
            a.notifyDataSetChanged();
        }
        renderDock();
        updatePageDots(currentPage);
        renderAllSavedWidgets();
        applySystemTheme(getResources().getConfiguration());
        if (!isDiscoverFeedEnabled() && isDiscoverFeedOpen) {
            closeDiscoverFeed();
        }
        if (hasLoadedInitialWorkspace) {
            rebuildDrawerProfilePartitions();
        }
        int curShape = getSavedIconShapeMode();
        int curRoundness = LawnchairPrefsHelper.getIconCornerRoundnessPct(this);
        String curPack = IconPackHelper.getActiveIconPackPackage(this);
        if ((lastAppliedIconShape != -1 && lastAppliedIconShape != curShape)
                || (lastAppliedIconRoundness != -1 && lastAppliedIconRoundness != curRoundness)
                || !TextUtils.equals(lastAppliedIconPack, curPack)) {
            lastAppliedIconShape = curShape;
            lastAppliedIconRoundness = curRoundness;
            lastAppliedIconPack = curPack != null ? curPack : "";
            appInfoCache.evictAll();
            IconPackHelper.clearCache();
            if (hasLoadedInitialWorkspace) {
                scheduleInstalledAppsRefresh(false, 20L);
            }
        } else {
            lastAppliedIconShape = curShape;
            lastAppliedIconRoundness = curRoundness;
            lastAppliedIconPack = curPack != null ? curPack : "";
        }
    }

    private void unusedLegacyShowModernHomeSettings() {
        View sheetView = LayoutInflater.from(this).inflate(R.layout.dialog_home_settings, null);
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(sheetView)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setGravity(Gravity.BOTTOM);
            dialog.getWindow().setWindowAnimations(0);
        }
        DisplayRefreshHelper.requestInteractiveBoost(this, true);
        dialog.show();
        DisplayRefreshHelper.applyWindowRefreshPreference(dialog.getWindow(), MainActivity.this, true);
        UiMotion.animateSheetSlideIn(sheetView);

        View btnClose = dialog.findViewById(R.id.btn_close_settings);
        if (btnClose != null) {
            btnClose.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                }
            });
        }

        // Default Launcher
        TextView tvStatus = dialog.findViewById(R.id.tv_default_home_status);
        TextView btnDefault = dialog.findViewById(R.id.btn_action_default_home);
        View cardDefault = dialog.findViewById(R.id.card_default_launcher);
        boolean isDef = isDefaultHome();
        if (tvStatus != null) {
            tvStatus.setText(isDef ? "Active as Default Launcher" : "Not default launcher");
        }
        final boolean isNight = LauncherTheme.isNightMode(this);
        LauncherTheme.applySettingsSheetTheme(this, isNight, sheetView.findViewById(R.id.settings_sheet_root));
        final LinearLayout settingsCardsContainer = dialog.findViewById(R.id.settings_cards_container);
        final Runnable refreshSettingsSurfaceStyling = new Runnable() {
            @Override
            public void run() {
                LauncherTheme.applySettingsSheetTheme(MainActivity.this, isNight, sheetView.findViewById(R.id.settings_sheet_root));
                boolean isGlassStyle = LauncherTheme.isLiquidGlass(MainActivity.this);
                UiMotion.setDialogBlurBehindDp(dialog.getWindow(), isGlassStyle ? 24f : 0f);
                if (settingsCardsContainer == null) return;
                for (int i = 0; i < settingsCardsContainer.getChildCount(); i++) {
                    View card = settingsCardsContainer.getChildAt(i);
                    if (card != null && card.getId() != R.id.card_refresh_rate && card.getVisibility() == View.VISIBLE) {
                        card.setBackground(LauncherTheme.makeSurfaceCardDrawable(MainActivity.this, isNight, 18f));
                    }
                }
            }
        };
        refreshSettingsSurfaceStyling.run();

        // Visual Surface Style Card (STRICTLY Android 12-17 Only; hidden on Android 11)
        View cardSurfaceStyle = dialog.findViewById(R.id.card_surface_style);
        if (cardSurfaceStyle != null) {
            if (LauncherTheme.isSurfaceStyleSupported()) {
                cardSurfaceStyle.setVisibility(View.VISIBLE);
                final TextView btnSurfPixel = dialog.findViewById(R.id.btn_surface_pixel);
                final TextView btnSurfGlass = dialog.findViewById(R.id.btn_surface_glass);
                final TextView btnSurfAmoled = dialog.findViewById(R.id.btn_surface_amoled);
                if (btnSurfGlass != null) {
                    btnSurfGlass.setText("Pixel Blur");
                }
                final TextView[] surfViews = {btnSurfPixel, btnSurfGlass, btnSurfAmoled};
                final int[] surfModes = {
                        LauncherTheme.SURFACE_PIXEL_CLEAN,
                        LauncherTheme.SURFACE_LIQUID_GLASS,
                        LauncherTheme.SURFACE_AMOLED_MINIMAL
                };
                final Runnable updateSurfPills = new Runnable() {
                    @Override
                    public void run() {
                        int active = LauncherTheme.getActiveSurfaceStyle(MainActivity.this);
                        int inact = LauncherTheme.textPrimary(isNight);
                        for (int i = 0; i < surfViews.length; i++) {
                            if (surfViews[i] == null) continue;
                            boolean on = (active == surfModes[i]);
                            surfViews[i].setBackgroundResource(on ? R.drawable.pill_active_bg : R.drawable.pill_inactive_bg);
                            surfViews[i].setTextColor(on ? Color.WHITE : inact);
                        }
                    }
                };
                updateSurfPills.run();
                for (int i = 0; i < surfViews.length; i++) {
                    final int targetStyle = surfModes[i];
                    if (surfViews[i] != null) {
                        surfViews[i].setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                LauncherTheme.setActiveSurfaceStyle(MainActivity.this, targetStyle);
                                updateSurfPills.run();
                                refreshSettingsSurfaceStyling.run();
                                applySystemTheme(getResources().getConfiguration());
                                if (pixelFeedController != null) {
                                    pixelFeedController.applyTheme(isNight);
                                }
                                refreshAllPages();
                            }
                        });
                    }
                }
            } else {
                cardSurfaceStyle.setVisibility(View.GONE);
            }
        }

        // Focus Home Profiles
        final TextView btnModeStd = dialog.findViewById(R.id.btn_mode_standard);
        final TextView btnModeWork = dialog.findViewById(R.id.btn_mode_work);
        final TextView btnModeEvening = dialog.findViewById(R.id.btn_mode_evening);
        final TextView btnModeTravel = dialog.findViewById(R.id.btn_mode_travel);
        final TextView[] focusViews = {btnModeStd, btnModeWork, btnModeEvening, btnModeTravel};
        final Runnable updateFocusPills = new Runnable() {
            @Override
            public void run() {
                int actMode = FocusModeHelper.getActiveMode(MainActivity.this);
                int inact = LauncherTheme.textPrimary(isNight);
                for (int i = 0; i < focusViews.length; i++) {
                    if (focusViews[i] == null) continue;
                    boolean on = (actMode == i);
                    focusViews[i].setBackgroundResource(on ? R.drawable.pill_active_bg : R.drawable.pill_inactive_bg);
                    focusViews[i].setTextColor(on ? Color.WHITE : inact);
                }
            }
        };
        updateFocusPills.run();
        for (int i = 0; i < focusViews.length; i++) {
            final int modeIdx = i;
            if (focusViews[i] != null) {
                focusViews[i].setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        switchHomeFocusMode(modeIdx);
                        updateFocusPills.run();
                    }
                });
            }
        }

        if (btnDefault != null) {
            btnDefault.setText(isDef ? "Active" : "Set Default");
            btnDefault.setBackgroundResource(isDef ? R.drawable.pill_active_bg : R.drawable.pill_inactive_bg);
            btnDefault.setTextColor(isDef ? Color.WHITE : LauncherTheme.textPrimary(isNight));
        }
        View.OnClickListener defaultClick = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestDefaultHomeRole();
            }
        };
        if (cardDefault != null) cardDefault.setOnClickListener(defaultClick);
        if (btnDefault != null) btnDefault.setOnClickListener(defaultClick);

        // Switches
        final Switch swNotifDots = dialog.findViewById(R.id.sw_toggle_notif_dots);
        final TextView tvNotifDotsStatus = dialog.findViewById(R.id.tv_notif_dots_status);
        View rowNotifDots = dialog.findViewById(R.id.row_notification_dots);
        if (swNotifDots != null) {
            boolean hasPerm = PixelNotificationListener.isAccessGranted(this);
            swNotifDots.setChecked(hasPerm && isNotificationDotsEnabled());
            if (tvNotifDotsStatus != null) {
                tvNotifDotsStatus.setText(hasPerm
                        ? "Badge dots & previews active"
                        : "Tap to grant Notification Access");
            }
            swNotifDots.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    if (isChecked && !PixelNotificationListener.isAccessGranted(MainActivity.this)) {
                        buttonView.setChecked(false);
                        PixelNotificationListener.openNotificationAccessSettings(MainActivity.this);
                        Toast.makeText(MainActivity.this, "Enable LW Launcher Notification Dots access", Toast.LENGTH_LONG).show();
                        return;
                    }
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_NOTIF_DOTS, isChecked).apply();
                    onNotificationsDataChanged();
                }
            });
            if (rowNotifDots != null) {
                rowNotifDots.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (!PixelNotificationListener.isAccessGranted(MainActivity.this)) {
                            PixelNotificationListener.openNotificationAccessSettings(MainActivity.this);
                        } else {
                            swNotifDots.toggle();
                        }
                    }
                });
            }
        }

        Switch swSearchBar = dialog.findViewById(R.id.sw_toggle_search_bar);
        if (swSearchBar != null) {
            swSearchBar.setChecked(isSearchBarVisible());
            swSearchBar.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    setSearchBarVisible(isChecked);
                }
            });
        }

        Switch swAtAGlance = dialog.findViewById(R.id.sw_toggle_at_a_glance);
        if (swAtAGlance != null) {
            swAtAGlance.setChecked(isAtAGlanceVisible());
            swAtAGlance.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    setAtAGlanceVisible(isChecked);
                }
            });
        }

        Switch swDockSuggestions = dialog.findViewById(R.id.sw_toggle_dock_suggestions);
        if (swDockSuggestions != null) {
            swDockSuggestions.setChecked(isDockSuggestionsEnabled());
            swDockSuggestions.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_DOCK_SUGGESTIONS, isChecked).apply();
                    renderDock();
                }
            });
        }

        Switch swAutoAddApps = dialog.findViewById(R.id.sw_toggle_auto_add_apps);
        if (swAutoAddApps != null) {
            swAutoAddApps.setChecked(isAutoAddAppsEnabled());
            swAutoAddApps.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_AUTO_ADD_APPS, isChecked).apply();
                }
            });
        }

        Switch swDiscoverFeed = dialog.findViewById(R.id.sw_toggle_discover_feed);
        if (swDiscoverFeed != null) {
            swDiscoverFeed.setChecked(isDiscoverFeedEnabled());
            swDiscoverFeed.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_DISCOVER_FEED, isChecked).apply();
                    if (!isChecked && isDiscoverFeedOpen) {
                        closeDiscoverFeed();
                    }
                }
            });
        }

        Switch swDrawerGoogleWidget = dialog.findViewById(R.id.sw_toggle_drawer_google_widget);
        if (swDrawerGoogleWidget != null) {
            swDrawerGoogleWidget.setChecked(isDrawerGoogleWidgetEnabled());
            swDrawerGoogleWidget.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    setDrawerGoogleWidgetEnabled(isChecked);
                }
            });
        }

        // Themed Icons & Icon Shape
        Switch swThemedIcons = dialog.findViewById(R.id.sw_toggle_themed_icons);
        if (swThemedIcons != null) {
            swThemedIcons.setChecked(isThemedIconsEnabled());
            swThemedIcons.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_THEMED_ICONS, isChecked).apply();
                    for (HomeItemAdapter a : pageAdapters) {
                        a.setUseThemedIcons(isChecked);
                    }
                    renderDock();
                    rebuildDrawerFoldersBar();
                    if (isChecked) {
                        ensureThemedIconsReadyAsync();
                    }
                }
            });
        }

        final TextView btnShapeCircle = dialog.findViewById(R.id.btn_shape_circle);
        final TextView btnShapeSquircle = dialog.findViewById(R.id.btn_shape_squircle);
        final TextView btnShapeRounded = dialog.findViewById(R.id.btn_shape_rounded);
        final TextView btnShapeTeardrop = dialog.findViewById(R.id.btn_shape_teardrop);
        final Runnable updateShapePills = new Runnable() {
            @Override
            public void run() {
                int activeShape = getSavedIconShapeMode();
                TextView[] arr = {btnShapeCircle, btnShapeSquircle, btnShapeRounded, btnShapeTeardrop};
                int[] ids = {IconNormalizer.SHAPE_CIRCLE, IconNormalizer.SHAPE_SQUIRCLE, IconNormalizer.SHAPE_ROUNDED_SQUARE, IconNormalizer.SHAPE_TEARDROP};
                int inact = LauncherTheme.textPrimary(isNight);
                for (int i = 0; i < arr.length; i++) {
                    if (arr[i] == null) continue;
                    boolean on = (activeShape == ids[i]);
                    arr[i].setBackgroundResource(on ? R.drawable.pill_active_bg : R.drawable.pill_inactive_bg);
                    arr[i].setTextColor(on ? Color.WHITE : inact);
                }
            }
        };
        updateShapePills.run();
        TextView[] shapeViews = {btnShapeCircle, btnShapeSquircle, btnShapeRounded, btnShapeTeardrop};
        final int[] shapeModes = {IconNormalizer.SHAPE_CIRCLE, IconNormalizer.SHAPE_SQUIRCLE, IconNormalizer.SHAPE_ROUNDED_SQUARE, IconNormalizer.SHAPE_TEARDROP};
        for (int i = 0; i < shapeViews.length; i++) {
            final TextView bv = shapeViews[i];
            final int sm = shapeModes[i];
            if (bv != null) {
                bv.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putInt(PREF_KEY_ICON_SHAPE, sm).apply();
                        if (sm == IconNormalizer.SHAPE_CIRCLE) {
                            LawnchairPrefsHelper.setIconCornerRoundnessPct(MainActivity.this, 100);
                        } else if (sm == IconNormalizer.SHAPE_ROUNDED_SQUARE) {
                            LawnchairPrefsHelper.setIconCornerRoundnessPct(MainActivity.this, 48);
                        } else if (sm == IconNormalizer.SHAPE_SQUIRCLE) {
                            LawnchairPrefsHelper.setIconCornerRoundnessPct(MainActivity.this, 68);
                        } else if (sm == IconNormalizer.SHAPE_TEARDROP) {
                            LawnchairPrefsHelper.setIconCornerRoundnessPct(MainActivity.this, 80);
                        }
                        updateShapePills.run();
                        appInfoCache.evictAll();
                        scheduleInstalledAppsRefresh(false, 20L);
                    }
                });
            }
        }

        // Icon Pack Picker Row
        View rowIconPack = dialog.findViewById(R.id.row_icon_pack);
        final TextView tvIconPackVal = dialog.findViewById(R.id.tv_icon_pack_val);
        updateIconPackSummaryLabel(tvIconPackVal);
        if (rowIconPack != null) {
            rowIconPack.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showIconPackPickerDialog(tvIconPackVal);
                }
            });
        }

        // Icon Scale Pills (85%, 100%, 115%)
        final TextView btnScale85 = dialog.findViewById(R.id.btn_scale_85);
        final TextView btnScale100 = dialog.findViewById(R.id.btn_scale_100);
        final TextView btnScale115 = dialog.findViewById(R.id.btn_scale_115);
        final TextView[] scaleViews = {btnScale85, btnScale100, btnScale115};
        final float[] scaleVals = {0.85f, 1.0f, 1.15f};
        final Runnable updateScalePills = new Runnable() {
            @Override
            public void run() {
                float cur = getSavedIconScale();
                int inact = LauncherTheme.textPrimary(isNight);
                for (int i = 0; i < scaleViews.length; i++) {
                    if (scaleViews[i] == null) continue;
                    boolean on = Math.abs(cur - scaleVals[i]) < 0.04f;
                    scaleViews[i].setBackgroundResource(on ? R.drawable.pill_active_bg : R.drawable.pill_inactive_bg);
                    scaleViews[i].setTextColor(on ? Color.WHITE : inact);
                }
            }
        };
        updateScalePills.run();
        for (int i = 0; i < scaleViews.length; i++) {
            final float scVal = scaleVals[i];
            if (scaleViews[i] != null) {
                scaleViews[i].setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putFloat(PREF_KEY_ICON_SCALE, scVal).apply();
                        updateScalePills.run();
                        applyIconScaleAndLabelSettings();
                    }
                });
            }
        }

        // Hide Home Labels Switch
        Switch swHideLabels = dialog.findViewById(R.id.sw_toggle_hide_labels);
        if (swHideLabels != null) {
            swHideLabels.setChecked(isHideHomeLabelsEnabled());
            swHideLabels.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_HIDE_HOME_LABELS, isChecked).apply();
                    applyIconScaleAndLabelSettings();
                }
            });
        }

        // Grid Mode Pills (6 presets: 2x2, 3x3, 4x4, 4x5, 5x5, 16x9)
        final TextView btn2x2 = dialog.findViewById(R.id.btn_grid_mode_2x2);
        final TextView btn3x3 = dialog.findViewById(R.id.btn_grid_mode_3x3);
        final TextView btn4x4 = dialog.findViewById(R.id.btn_grid_mode_4x4);
        final TextView btn4x5 = dialog.findViewById(R.id.btn_grid_mode_4x5);
        final TextView btn5x5 = dialog.findViewById(R.id.btn_grid_mode_5x5);
        final TextView btn16x9 = dialog.findViewById(R.id.btn_grid_mode_16x9);

        final Runnable updateGridPills = new Runnable() {
            @Override
            public void run() {
                int inactiveText = LauncherTheme.textPrimary(isNight);
                TextView[] views = {btn2x2, btn3x3, btn4x4, btn4x5, btn5x5, btn16x9};
                int[] modes = {GRID_MODE_2X2, GRID_MODE_3X3, GRID_MODE_4X4, GRID_MODE_4X5, GRID_MODE_5X5, GRID_MODE_16X9};
                for (int i = 0; i < views.length; i++) {
                    if (views[i] == null) continue;
                    boolean active = currentGridMode == modes[i];
                    views[i].setBackgroundResource(active ? R.drawable.pill_active_bg : R.drawable.pill_inactive_bg);
                    views[i].setTextColor(active ? Color.WHITE : inactiveText);
                }
            }
        };
        updateGridPills.run();
        TextView[] gridViews = {btn2x2, btn3x3, btn4x4, btn4x5, btn5x5, btn16x9};
        final int[] gridModes = {GRID_MODE_2X2, GRID_MODE_3X3, GRID_MODE_4X4, GRID_MODE_4X5, GRID_MODE_5X5, GRID_MODE_16X9};
        for (int i = 0; i < gridViews.length; i++) {
            final TextView gvBtn = gridViews[i];
            final int gm = gridModes[i];
            if (gvBtn != null) {
                gvBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setGridMode(gm);
                        updateGridPills.run();
                    }
                });
            }
        }

        // Workspace Page Transition Effects
        final TextView btnTransDef = dialog.findViewById(R.id.btn_trans_default);
        final TextView btnTransDepth = dialog.findViewById(R.id.btn_trans_depth);
        final TextView btnTransStack = dialog.findViewById(R.id.btn_trans_stack);
        final TextView btnTransAcc = dialog.findViewById(R.id.btn_trans_accordion);
        final TextView[] transViews = {btnTransDef, btnTransDepth, btnTransStack, btnTransAcc};
        final Runnable updateTransPills = new Runnable() {
            @Override
            public void run() {
                int actT = getSavedPageTransitionMode();
                int inact = LauncherTheme.textPrimary(isNight);
                for (int i = 0; i < transViews.length; i++) {
                    if (transViews[i] == null) continue;
                    boolean on = (actT == i);
                    transViews[i].setBackgroundResource(on ? R.drawable.pill_active_bg : R.drawable.pill_inactive_bg);
                    transViews[i].setTextColor(on ? Color.WHITE : inact);
                }
            }
        };
        updateTransPills.run();
        for (int i = 0; i < transViews.length; i++) {
            final int tMode = i;
            if (transViews[i] != null) {
                transViews[i].setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putInt(PREF_KEY_PAGE_TRANSITION, tMode).apply();
                        updateTransPills.run();
                    }
                });
            }
        }

        // Gestures & Preferences
        View rowSwipeDown = dialog.findViewById(R.id.row_gesture_swipe_down);
        final TextView tvSwipeDownVal = dialog.findViewById(R.id.tv_gesture_swipe_down_val);
        if (tvSwipeDownVal != null) tvSwipeDownVal.setText(getGestureActionLabel(getSwipeDownGestureAction()));
        if (rowSwipeDown != null) {
            rowSwipeDown.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int next = (getSwipeDownGestureAction() + 1) % GESTURE_ACTION_COUNT;
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putInt(PREF_KEY_GESTURE_SWIPE_DOWN, next).apply();
                    if (tvSwipeDownVal != null) tvSwipeDownVal.setText(getGestureActionLabel(next));
                }
            });
        }

        View rowDoubleTap = dialog.findViewById(R.id.row_gesture_double_tap);
        final TextView tvDoubleTapVal = dialog.findViewById(R.id.tv_gesture_double_tap_val);
        if (tvDoubleTapVal != null) tvDoubleTapVal.setText(getGestureActionLabel(getDoubleTapGestureAction()));
        if (rowDoubleTap != null) {
            rowDoubleTap.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int next = (getDoubleTapGestureAction() + 1) % GESTURE_ACTION_COUNT;
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putInt(PREF_KEY_GESTURE_DOUBLE_TAP, next).apply();
                    if (tvDoubleTapVal != null) tvDoubleTapVal.setText(getGestureActionLabel(next));
                }
            });
        }

        Switch swSwipeSearch = dialog.findViewById(R.id.sw_toggle_swipe_search);
        if (swSwipeSearch != null) {
            swSwipeSearch.setChecked(isSwipeUpStartSearchEnabled());
            swSwipeSearch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_SWIPE_SEARCH, isChecked).apply();
                }
            });
        }

        Switch swGlanceCal = dialog.findViewById(R.id.sw_toggle_glance_calendar);
        if (swGlanceCal != null) {
            boolean calEnabled = isGlanceCalendarEnabled()
                    && checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
            swGlanceCal.setChecked(calEnabled);
            swGlanceCal.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    if (isChecked && checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, REQUEST_READ_CALENDAR);
                        return;
                    }
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_GLANCE_CALENDAR, isChecked).apply();
                    refreshGlanceDateText();
                }
            });
        }

        Switch swContacts = dialog.findViewById(R.id.sw_toggle_search_contacts);
        if (swContacts != null) {
            boolean cEnabled = isSearchContactsEnabled()
                    && checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED;
            swContacts.setChecked(cEnabled);
            swContacts.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    if (isChecked && checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, REQUEST_READ_CONTACTS);
                        return;
                    }
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_SEARCH_CONTACTS, isChecked).apply();
                }
            });
        }

        Switch swHomeRot = dialog.findViewById(R.id.sw_toggle_home_rotation);
        if (swHomeRot != null) {
            swHomeRot.setChecked(isHomeRotationEnabled());
            swHomeRot.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_HOME_ROTATION, isChecked).apply();
                    applyHomeRotationPreference();
                }
            });
        }

        Switch swLockLayout = dialog.findViewById(R.id.sw_toggle_lock_layout);
        if (swLockLayout != null) {
            swLockLayout.setChecked(isLayoutLocked());
            swLockLayout.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_LOCK_LAYOUT, isChecked).apply();
                }
            });
        }

        Switch swDrawerCats = dialog.findViewById(R.id.sw_toggle_drawer_categories);
        if (swDrawerCats != null) {
            swDrawerCats.setChecked(isDrawerCategoriesEnabled());
            swDrawerCats.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_DRAWER_CATEGORIES, isChecked).apply();
                    if (!isChecked) activeDrawerCategory = ProfileHelper.CAT_ALL;
                    rebuildDrawerProfilePartitions();
                }
            });
        }

        Switch swDrawerBottom = dialog.findViewById(R.id.sw_toggle_drawer_bottom_search);
        if (swDrawerBottom != null) {
            swDrawerBottom.setChecked(isDrawerBottomSearchEnabled());
            swDrawerBottom.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_DRAWER_BOTTOM_SEARCH, isChecked).apply();
                    applyDrawerLayoutOrder();
                }
            });
        }

        Switch swPinchOverview = dialog.findViewById(R.id.sw_toggle_pinch_overview);
        if (swPinchOverview != null) {
            swPinchOverview.setChecked(isPinchCustomizeEnabled());
            swPinchOverview.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_PINCH_CUSTOMIZE, isChecked).apply();
                }
            });
        }

        View rowSearchProvider = dialog.findViewById(R.id.row_search_provider);
        final TextView tvSearchProviderVal = dialog.findViewById(R.id.tv_search_provider_val);
        if (tvSearchProviderVal != null) {
            tvSearchProviderVal.setText(UniversalSearchEngine.getSearchProviderLabel(
                    UniversalSearchEngine.getActiveSearchProvider(this)));
        }
        if (rowSearchProvider != null) {
            rowSearchProvider.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    int next = (UniversalSearchEngine.getActiveSearchProvider(MainActivity.this) + 1) % 6;
                    UniversalSearchEngine.setActiveSearchProvider(MainActivity.this, next);
                    if (tvSearchProviderVal != null) {
                        tvSearchProviderVal.setText(UniversalSearchEngine.getSearchProviderLabel(next));
                    }
                    syncSearchBarProviderHint();
                }
            });
        }

        // Backup & Restore buttons
        View btnExport = dialog.findViewById(R.id.btn_backup_export);
        if (btnExport != null) {
            btnExport.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/json");
                        intent.putExtra(Intent.EXTRA_TITLE, "LW_Launcher_backup.json");
                        startActivityForResult(intent, REQUEST_BACKUP_EXPORT);
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "Could not launch file picker", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }
        View btnImport = dialog.findViewById(R.id.btn_backup_import);
        if (btnImport != null) {
            btnImport.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("application/json");
                        startActivityForResult(intent, REQUEST_BACKUP_IMPORT);
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "Could not open file picker", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        // Animation frame rate auto-adapts to maximum display refresh rate (switcher hidden cleanly)
        View cardRefreshRate = dialog.findViewById(R.id.card_refresh_rate);
        if (cardRefreshRate != null) {
            cardRefreshRate.setVisibility(View.GONE);
        }
        DisplayRefreshHelper.applyWindowRefreshPreference(dialog.getWindow(), MainActivity.this, true);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface di) {
                DisplayRefreshHelper.applyWindowRefreshPreference(MainActivity.this, false);
            }
        });

        // Lawnchair-Parity Controls (Home Screen, Status Bar, Widgets, At a Glance, Dock, Drawer, Search, Folders, Maintenance)
        LawnchairSettingsBinder.bind(this, dialog, sheetView, isNight, new LawnchairSettingsBinder.HostCallbacks() {
            @Override
            public void onInfiniteScrollChanged(boolean enabled) {
                if (hsvHomePages != null) hsvHomePages.setInfiniteScrollEnabled(enabled);
            }

            @Override
            public void onPaginationStyleChanged() {
                updatePageDots(currentPage);
            }

            @Override
            public void onStatusBarChanged() {
                applyHomeStatusBarSettings();
            }

            @Override
            public void onLabelsOrShadowsChanged() {
                applyIconScaleAndLabelSettings();
            }

            @Override
            public void onWidgetsBehaviorChanged() {
                renderAllSavedWidgets();
            }

            @Override
            public void onAtAGlanceOptionsChanged() {
                refreshGlanceDateText();
            }

            @Override
            public void onDockOptionsChanged() {
                renderDock();
            }

            @Override
            public void onDrawerOptionsChanged() {
                if (drawerListAdapter != null) {
                    drawerListAdapter.setNumColumns(LawnchairPrefsHelper.getDrawerColumns(MainActivity.this));
                }
                if (drawerScrollbar != null) {
                    drawerScrollbar.setVisibility(LawnchairPrefsHelper.isDrawerShowScrollbar(MainActivity.this)
                            ? View.VISIBLE : View.GONE);
                }
                applySystemTheme(getResources().getConfiguration());
                refreshDrawerPredictions();
            }

            @Override
            public void onFoldersOptionsChanged() {
                invalidateAllHomeFolderCaches();
                for (HomeItemAdapter a : pageAdapters) a.notifyDataSetChanged();
                rebuildDrawerFoldersBar();
            }

            @Override
            public void onSearchOptionsChanged() {
                syncSearchBarProviderHint();
            }

            @Override
            public void onClearHomeRequested() {
                clearHomeScreenLayout();
            }

            @Override
            public List<AppInfo> getAllManageableApps() {
                List<AppInfo> out = new ArrayList<>();
                List<AppInfo> source = !allLoadedApps.isEmpty() ? allLoadedApps : appList;
                for (AppInfo a : source) {
                    if (a != null && !a.isWorkProfile && !a.isPrivateProfile) {
                        out.add(a);
                    }
                }
                return out;
            }

            @Override
            public void onHiddenAppsChanged() {
                rebuildDrawerProfilePartitions();
            }
        });

        // System Settings
        View cardSystem = dialog.findViewById(R.id.card_system_settings);
        if (cardSystem != null) {
            cardSystem.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        Intent intent = new Intent(Settings.ACTION_SETTINGS);
                        startActivity(intent);
                    } catch (Exception ignored) {}
                }
            });
        }
    }

    private void showWidgetMenu() {
        showGroupedWidgetPicker(null);
    }

    private void showGroupedWidgetPicker() {
        showGroupedWidgetPicker(null);
    }

    private int pendingPickerWidgetSpanC = 2;
    private int pendingPickerWidgetSpanR = 2;

    private void showGroupedWidgetPicker(final String filterPkg) {
        if (appWidgetManager == null) return;
        GlassWidgetPickerHelper.show(
                this,
                appWidgetManager,
                filterPkg,
                getGridColumns(),
                getGridRows(),
                new GlassWidgetPickerHelper.PickerCallback() {
                    @Override
                    public String getAppLabel(PackageManager pm, String pkg) {
                        return MainActivity.this.getAppLabel(pm, pkg);
                    }

                    @Override
                    public void onPickSearchBar() {
                        setSearchBarVisible(true);
                        Toast.makeText(MainActivity.this, "Google Search Bar added", Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onPickAtAGlance() {
                        setAtAGlancePlacement(currentPage, 0, 0);
                        Toast.makeText(MainActivity.this, "Added At a Glance to Page " + (currentPage + 1), Toast.LENGTH_SHORT).show();
                    }

                    @Override
                    public void onPickWidgetTap(AppWidgetProviderInfo info, int spanX, int spanY) {
                        hasPendingPickerDropSpot = false;
                        pendingPickerWidgetSpanC = spanX;
                        pendingPickerWidgetSpanR = spanY;
                        pickSpecificWidget(info);
                    }

                    @Override
                    public void onPickWidgetDrag(AppWidgetProviderInfo info, int spanX, int spanY,
                                                 Drawable previewDrawable, float rawX, float rawY) {
                        startPickerWidgetDrag(info, spanX, spanY, previewDrawable, rawX, rawY);
                    }
                });
    }

    private void pickSpecificWidget(AppWidgetProviderInfo info) {
        if (info == null || info.provider == null) return;
        try {
            int appWidgetId = appWidgetHost.allocateAppWidgetId();
            boolean allowed = appWidgetManager.bindAppWidgetIdIfAllowed(appWidgetId, info.provider);
            if (allowed) {
                configureOrAddWidget(appWidgetId);
            } else {
                Intent intent = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
                intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
                intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider);
                startActivityForResult(intent, REQUEST_BIND_CUSTOM_APPWIDGET);
            }
        } catch (Exception e) {
            Toast.makeText(this, "Could not add widget: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private String getAppLabel(PackageManager pm, String packageName) {
        try {
            ApplicationInfo ai = pm.getApplicationInfo(packageName, 0);
            CharSequence label = pm.getApplicationLabel(ai);
            if (label != null) return label.toString();
        } catch (Exception ignored) {}
        return packageName;
    }

    private boolean isSearchBarVisible() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_SHOW_SEARCH_BAR, true);
    }

    private void setSearchBarVisible(boolean visible) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_SHOW_SEARCH_BAR, visible).apply();
        updateSearchBarVisibility();
    }

    private boolean isSearchBarTop() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_SEARCH_POS_TOP, false);
    }

    private void setSearchBarTop(boolean top) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putBoolean(PREF_KEY_SEARCH_POS_TOP, top)
                .putBoolean(PREF_KEY_SHOW_SEARCH_BAR, true)
                .apply();
        updateSearchBarVisibility();
    }

    private void updateSearchBarVisibility() {
        attachOriginalSearchWidgetToActiveContainer();
    }

    private void attachOriginalSearchWidgetToActiveContainer() {
        FrameLayout topContainer = findViewById(R.id.search_bar_top_container);
        FrameLayout bottomContainer = findViewById(R.id.search_bar_container);
        if (topContainer == null && bottomContainer == null) return;

        boolean visible = isSearchBarVisible();
        boolean topPos = isSearchBarTop();

        if (!visible) {
            if (topContainer != null) topContainer.setVisibility(View.GONE);
            if (bottomContainer != null) bottomContainer.setVisibility(View.GONE);
            recalculateHomeGridHeights();
            return;
        }

        FrameLayout target = topPos ? topContainer : bottomContainer;
        FrameLayout other = topPos ? bottomContainer : topContainer;
        if (other != null) other.setVisibility(View.GONE);
        if (target == null) return;

        boolean glassReplaceSearchWidget = LauncherTheme.isLiquidGlass(this);
        View fallbackPill = findViewById(R.id.pixel_search_bar);
        if (searchWidgetHostView != null && !glassReplaceSearchWidget) {
            if (fallbackPill != null) {
                fallbackPill.setVisibility(View.GONE);
            }
            searchWidgetHostView.setVisibility(View.VISIBLE);
            target.setClipChildren(false);
            target.setClipToPadding(false);
            if (searchWidgetHostView.getParent() instanceof ViewGroup && searchWidgetHostView.getParent() != target) {
                ((ViewGroup) searchWidgetHostView.getParent()).removeView(searchWidgetHostView);
            }
            if (searchWidgetHostView.getParent() == null) {
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.CENTER_VERTICAL
                );
                searchWidgetHostView.setLayoutParams(lp);
                target.addView(searchWidgetHostView);
            }
            searchWidgetHostView.setClipToPadding(false);
            updateGoogleWidgetSizing(searchWidgetHostView, topPos ? 32f : 40f, 56, 64);
        } else {
            if (searchWidgetHostView != null) {
                searchWidgetHostView.setVisibility(View.GONE);
            }
            if (fallbackPill != null) {
                fallbackPill.setVisibility(View.VISIBLE);
                if (fallbackPill.getParent() instanceof ViewGroup && fallbackPill.getParent() != target) {
                    ((ViewGroup) fallbackPill.getParent()).removeView(fallbackPill);
                    target.addView(fallbackPill);
                }
            }
        }

        target.setVisibility(View.VISIBLE);
        recalculateHomeGridHeights();
    }

    private boolean isAtAGlanceVisible() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_SHOW_AT_A_GLANCE, true);
    }

    private void setAtAGlanceVisible(boolean visible) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(PREF_KEY_SHOW_AT_A_GLANCE, visible).apply();
        updateAtAGlanceVisibility();
        final int savedPage = Math.max(0, Math.min(pages.size() - 1, currentPage));
        setupPagesLayout();
        refreshAllPages();
        restorePageAfterRebuild(savedPage);
    }

    private void restorePageAfterRebuild(final int targetPage) {
        if (pages.isEmpty()) return;
        final int clamped = Math.max(0, Math.min(pages.size() - 1, targetPage));
        currentPage = clamped;
        updatePageDots(clamped);
        if (hsvHomePages != null) {
            hsvHomePages.post(new Runnable() {
                @Override
                public void run() {
                    int w = getScreenWidth();
                    if (hsvHomePages != null && w > 0) {
                        hsvHomePages.scrollTo(clamped * w, 0);
                    }
                    updatePageDots(clamped);
                }
            });
        }
    }

    private int getAtAGlancePage() {
        int p = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREF_KEY_AT_A_GLANCE_PAGE, 0);
        return Math.max(0, p);
    }

    private int getAtAGlanceCol() {
        return Math.max(0, getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREF_KEY_AT_A_GLANCE_COL, 0));
    }

    private int getAtAGlanceRow() {
        return Math.max(0, getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREF_KEY_AT_A_GLANCE_ROW, 0));
    }

    private int getGlanceSpanCols() {
        int cols = getGridColumns();
        if (cols >= 9) return 5;
        return Math.min(3, cols);
    }

    private int getGlanceSpanRows() {
        int rows = getGridRows();
        return (rows >= 10) ? 2 : 1;
    }

    private void setAtAGlancePlacement(int page, int col, int row) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                .putBoolean(PREF_KEY_SHOW_AT_A_GLANCE, true)
                .putInt(PREF_KEY_AT_A_GLANCE_PAGE, page)
                .putInt(PREF_KEY_AT_A_GLANCE_COL, col)
                .putInt(PREF_KEY_AT_A_GLANCE_ROW, row)
                .apply();
        updateAtAGlanceVisibility();
        pruneEmptyTrailingPages();
        savePages();
        setupPagesLayout();
        refreshAllPages();
        restorePageAfterRebuild(page);
    }

    private void updateAtAGlanceVisibility() {
        // Legacy header stays gone; Calendar now lives directly on the unified home page grid
        View atAGlance = findViewById(R.id.at_a_glance);
        if (atAGlance != null) {
            atAGlance.setVisibility(View.GONE);
        }
    }

    private void migrateToUnifiedGridIfNeeded() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (prefs.getBoolean(PREF_KEY_V206_MIGRATED, false)) {
            return;
        }

        // 1. Migrate Search Bar strictly to Up or Down (never middle or custom page widget)
        int oldSearchPos = prefs.getInt("pref_search_bar_pos", 2);
        int oldSearchPage = prefs.getInt("pref_search_bar_page", -1);
        boolean wasTop = (oldSearchPage >= 0 && oldSearchPos == 0);
        prefs.edit()
                .putBoolean(PREF_KEY_SEARCH_POS_TOP, wasTop)
                .remove("pref_search_bar_page")
                .remove("pref_search_bar_pos")
                .apply();

        // 2. Ensure Calendar (At a Glance) header page index is valid; header sits cleanly above GridView
        int oldGlancePage = prefs.getInt(PREF_KEY_AT_A_GLANCE_PAGE, -1);
        int gPage = (oldGlancePage >= 0 && oldGlancePage < pages.size()) ? oldGlancePage : 0;
        prefs.edit()
                .putInt(PREF_KEY_AT_A_GLANCE_PAGE, gPage)
                .putInt(PREF_KEY_AT_A_GLANCE_COL, 0)
                .putInt(PREF_KEY_AT_A_GLANCE_ROW, 0)
                .remove("pref_at_a_glance_pos")
                .apply();

        prefs.edit().putBoolean(PREF_KEY_V206_MIGRATED, true).apply();
        savePages();
        updateSearchBarVisibility();
        updateAtAGlanceVisibility();
    }

    private void migrateCompactAtAGlanceIfNeeded() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (prefs.getBoolean(PREF_KEY_V303_COMPACT_GLANCE_MIGRATED, false)) {
            return;
        }
        int gPage = getAtAGlancePage();
        if (isAtAGlanceVisible() && getAtAGlanceRow() == 0 && gPage >= 0 && gPage < pages.size()) {
            List<LauncherItem> pageList = pages.get(gPage);
            int cols = getGridColumns();
            int totalSlots = pageList.size();
            boolean row0Empty = true;
            for (int c = 0; c < Math.min(cols, totalSlots); c++) {
                if (pageList.get(c) != null) {
                    row0Empty = false;
                    break;
                }
            }
            List<PlacedWidget> widgets = getPlacedWidgetsForPage(gPage);
            boolean row0HasWidget = false;
            boolean hasLowerWidget = false;
            for (PlacedWidget w : widgets) {
                if (w.row == 0) {
                    row0HasWidget = true;
                } else {
                    hasLowerWidget = true;
                }
            }
            boolean hasLowerApps = false;
            for (int s = cols; s < totalSlots; s++) {
                if (pageList.get(s) != null) {
                    hasLowerApps = true;
                    break;
                }
            }
            if (row0Empty && !row0HasWidget && (hasLowerApps || hasLowerWidget) && totalSlots > cols) {
                for (int s = 0; s < totalSlots - cols; s++) {
                    pageList.set(s, pageList.get(s + cols));
                }
                for (int s = Math.max(0, totalSlots - cols); s < totalSlots; s++) {
                    pageList.set(s, null);
                }
                for (PlacedWidget w : widgets) {
                    if (w.row > 0) {
                        updateWidgetPlacement(w.id, gPage, w.col, w.row - 1, w.spanCols, w.spanRows);
                    }
                }
                savePages();
            }
        }
        prefs.edit().putBoolean(PREF_KEY_V303_COMPACT_GLANCE_MIGRATED, true).apply();
    }

    private void refreshGlanceDateText() {
        String dateFmt = LawnchairPrefsHelper.isGlanceShowTime(this) ? "EEE, d MMM  •  h:mm a" : "EEE, d MMM";
        SimpleDateFormat sdf = new SimpleDateFormat(dateFmt, Locale.getDefault());
        String formatted = sdf.format(new Date());
        boolean showWeather = LawnchairPrefsHelper.isGlanceWeatherEnabled(this);
        boolean showBattery = LawnchairPrefsHelper.isGlanceBatteryEnabled(this);
        boolean showNowPlaying = LawnchairPrefsHelper.isGlanceNowPlayingEnabled(this);
        int wIcon = (liveWeatherController != null)
                ? liveWeatherController.getIconResId()
                : R.drawable.ic_glance_partly_cloudy_day;
        String wText = (liveWeatherController != null)
                ? liveWeatherController.getFormattedTemp()
                : "Weather";
        AtAGlanceEngine.ContextChip resolvedChip = (atAGlanceEngine != null)
                ? atAGlanceEngine.resolvePriorityChip(isGlanceCalendarEnabled())
                : null;
        if (resolvedChip != null && resolvedChip.actionType == AtAGlanceEngine.ContextChip.ACTION_OPEN_BATTERY && !showBattery) {
            resolvedChip = null;
        }
        final AtAGlanceEngine.ContextChip chip = resolvedChip;

        for (View v : pageGlanceViews.values()) {
            if (v == null) continue;
            View tv = v.findViewWithTag("glance_date_text");
            if (tv instanceof TextView) {
                ((TextView) tv).setText(formatted);
            }
            View ivW = v.findViewWithTag("glance_weather_icon");
            if (ivW instanceof ImageView) {
                ((ImageView) ivW).setImageResource(wIcon);
                ivW.setVisibility(showWeather ? View.VISIBLE : View.GONE);
            }
            View tvW = v.findViewWithTag("glance_weather_text");
            if (tvW instanceof TextView) {
                ((TextView) tvW).setText(wText);
                tvW.setVisibility(showWeather ? View.VISIBLE : View.GONE);
            }
            final View chipRow = v.findViewWithTag("glance_context_row");
            if (chipRow != null) {
                float dChip = getResources().getDisplayMetrics().density;
                if (LauncherTheme.isLiquidGlassIos(this)) {
                    if (!(chipRow.getBackground() instanceof LiquidGlassEngine.OpticalGlassLensDrawable)) {
                        chipRow.setBackground(LauncherTheme.makeLiquidGlassIosLensDrawable(
                                this, chipRow, LauncherTheme.isNightMode(this),
                                LiquidGlassEngine.ROLE_HOME_PILL, 14f * dChip, 14f * dChip));
                    }
                } else if (LauncherTheme.isLiquidGlass(this)) {
                    chipRow.setBackground(LauncherTheme.makeLiquidGlassDrawable(this, LauncherTheme.isNightMode(this), 14f * dChip, 14f * dChip, 0.9f * dChip, false));
                    LiquidGlassEngine.attachTouchSpecular(chipRow);
                } else {
                    chipRow.setBackground(LauncherTheme.makeRoundedRectDrawable(0x44000000, 0x33FFFFFF, 14f * dChip, 0.7f * dChip));
                }
                final String focusBadge = FocusModeHelper.getFocusBadgeText(this);
                if (chip != null) {
                    chipRow.setVisibility(View.VISIBLE);
                    View ivC = v.findViewWithTag("glance_context_icon");
                    View tvC = v.findViewWithTag("glance_context_text");
                    if (ivC instanceof ImageView) ((ImageView) ivC).setImageResource(chip.iconResId);
                    String labelText = !focusBadge.isEmpty() ? (chip.text + " • " + focusBadge) : chip.text;
                    if (tvC instanceof TextView) ((TextView) tvC).setText(labelText);
                    chipRow.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View clicked) {
                            if (!isGestureTapEligible() || atAGlanceEngine == null) return;
                            atAGlanceEngine.executeChipAction(MainActivity.this, chip);
                            refreshGlanceDateText();
                        }
                    });
                } else if (!focusBadge.isEmpty()) {
                    chipRow.setVisibility(View.VISIBLE);
                    View ivC = v.findViewWithTag("glance_context_icon");
                    View tvC = v.findViewWithTag("glance_context_text");
                    if (ivC instanceof ImageView) ((ImageView) ivC).setImageResource(R.drawable.ic_lock);
                    if (tvC instanceof TextView) ((TextView) tvC).setText(focusBadge + " • Tap to switch");
                    chipRow.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View clicked) {
                            if (!isGestureTapEligible()) return;
                            showCustomizationPanel();
                        }
                    });
                } else {
                    chipRow.setVisibility(View.GONE);
                }
            }

            // Live Media Player Pill inside At a Glance (NotificationListener MediaSession)
            View mediaCard = v.findViewWithTag("glance_media_card");
            if (mediaCard != null) {
                final PixelNotificationListener.MediaNowPlaying media = PixelNotificationListener.getActiveMedia();
                if (media != null && isNotificationDotsEnabled() && showNowPlaying) {
                    boolean isNight = LauncherTheme.isNightMode(this);
                    mediaCard.setVisibility(View.VISIBLE);
                    mediaCard.setBackground(LauncherTheme.makeSurfaceCardDrawable(
                            this, mediaCard, isNight, 16f, LiquidGlassEngine.ROLE_HOME_PILL));
                    View ivArt = v.findViewWithTag("glance_media_art");
                    if (ivArt instanceof ImageView) {
                        if (media.albumArt != null) {
                            ((ImageView) ivArt).setImageBitmap(media.albumArt);
                            ivArt.setVisibility(View.VISIBLE);
                        } else {
                            ((ImageView) ivArt).setImageResource(R.drawable.ic_waveform);
                            ivArt.setVisibility(View.VISIBLE);
                        }
                    }
                    View tvTitle = v.findViewWithTag("glance_media_title");
                    if (tvTitle instanceof TextView) {
                        ((TextView) tvTitle).setText(media.title);
                        ((TextView) tvTitle).setTextColor(LauncherTheme.textPrimary(isNight));
                    }
                    View tvArtist = v.findViewWithTag("glance_media_artist");
                    if (tvArtist instanceof TextView) {
                        ((TextView) tvArtist).setText(media.artist.isEmpty() ? (media.isPlaying ? "Playing now" : "Paused") : media.artist);
                        ((TextView) tvArtist).setTextColor(LauncherTheme.textSecondary(isNight));
                    }
                    View ivPrev = v.findViewWithTag("glance_media_prev");
                    View ivPlay = v.findViewWithTag("glance_media_play_pause");
                    View ivNext = v.findViewWithTag("glance_media_next");
                    int btnTint = LauncherTheme.textPrimary(isNight);
                    if (ivPrev instanceof ImageView) {
                        ((ImageView) ivPrev).setColorFilter(btnTint);
                        ivPrev.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View btn) {
                                PixelNotificationListener.skipMediaPrev();
                            }
                        });
                    }
                    if (ivPlay instanceof ImageView) {
                        ((ImageView) ivPlay).setImageResource(media.isPlaying ? R.drawable.ic_media_pause : R.drawable.ic_media_play);
                        ((ImageView) ivPlay).setColorFilter(btnTint);
                        ivPlay.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View btn) {
                                PixelNotificationListener.toggleMediaPlayPause();
                            }
                        });
                    }
                    if (ivNext instanceof ImageView) {
                        ((ImageView) ivNext).setColorFilter(btnTint);
                        ivNext.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View btn) {
                                PixelNotificationListener.skipMediaNext();
                            }
                        });
                    }
                    mediaCard.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View mc) {
                            if (!isGestureTapEligible()) return;
                            if (media.contentIntent != null) {
                                try {
                                    media.contentIntent.send();
                                    return;
                                } catch (Throwable ignored) {}
                            }
                            AppInfo mediaApp = findAppByPkg(media.packageName);
                            if (mediaApp != null) launchApp(mediaApp, mc);
                        }
                    });
                } else {
                    mediaCard.setVisibility(View.GONE);
                }
            }
        }
        if (pixelFeedController != null) {
            pixelFeedController.updateData(liveWeatherController, atAGlanceEngine, isGlanceCalendarEnabled(), computeTopApps(4));
        }
    }

    private LinearLayout createPageGlanceView() {
        float density = getResources().getDisplayMetrics().density;
        boolean dense = (currentGridMode == GRID_MODE_16X9);
        final LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setGravity(Gravity.TOP | Gravity.START);
        int padStart = Math.round(18 * density);
        int padEnd = Math.round(16 * density);
        int padTop = Math.round((dense ? 6 : 13) * density);
        int padBottom = Math.round((dense ? 5 : 10) * density);
        wrapper.setPadding(padStart, padTop, padEnd, padBottom);

        View.OnLongClickListener glanceLongClickListener = new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                handleDeferredViewLongClick(new Runnable() {
                    @Override
                    public void run() {
                        startDragSpecialItem(SPECIAL_ITEM_CALENDAR, "At a Glance", wrapper);
                    }
                }, atAGlanceLongPressRunnable != null, LONG_PRESS_SPECIAL_HOLD_MS);
                return true;
            }
        };

        TextView tvD = new TextView(this);
        tvD.setTag("glance_date_text");
        SimpleDateFormat sdf = new SimpleDateFormat("EEE, d MMM", Locale.getDefault());
        tvD.setText(sdf.format(new Date()));
        tvD.setTextSize(TypedValue.COMPLEX_UNIT_SP, dense ? 16 : 19);
        tvD.setTextColor(Color.WHITE);
        tvD.setIncludeFontPadding(false);
        tvD.setLetterSpacing(-0.01f);
        tvD.setMaxLines(1);
        tvD.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tvD.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tvD.setShadowLayer(3f, 0f, 1.5f, Color.parseColor("#88000000"));
        tvD.setPadding(0, 0, Math.round(14 * density), Math.round(2 * density));
        tvD.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        tvD.setClickable(true);
        tvD.setFocusable(true);
        tvD.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!isGestureTapEligible()) return;
                openCalendar();
            }
        });
        tvD.setOnLongClickListener(glanceLongClickListener);
        wrapper.addView(tvD);

        LinearLayout weatherRow = new LinearLayout(this);
        weatherRow.setOrientation(LinearLayout.HORIZONTAL);
        weatherRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lpWeatherRow = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpWeatherRow.topMargin = Math.round((dense ? 2 : 3) * density);
        weatherRow.setLayoutParams(lpWeatherRow);
        weatherRow.setPadding(0, Math.round(2 * density), Math.round(16 * density), Math.round(2 * density));
        weatherRow.setClickable(true);
        weatherRow.setFocusable(true);

        ImageView ivWeather = new ImageView(this);
        ivWeather.setTag("glance_weather_icon");
        int iconSize = Math.round((dense ? 14 : 18) * density);
        LinearLayout.LayoutParams lpIcon = new LinearLayout.LayoutParams(iconSize, iconSize);
        lpIcon.setMarginEnd(Math.round((dense ? 5 : 6) * density));
        ivWeather.setLayoutParams(lpIcon);
        ivWeather.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ivWeather.setImageResource(liveWeatherController != null
                ? liveWeatherController.getIconResId()
                : R.drawable.ic_glance_partly_cloudy_day);
        weatherRow.addView(ivWeather);

        TextView tvWeather = new TextView(this);
        tvWeather.setTag("glance_weather_text");
        tvWeather.setText(liveWeatherController != null
                ? liveWeatherController.getFormattedTemp()
                : "Weather");
        tvWeather.setTextSize(TypedValue.COMPLEX_UNIT_SP, dense ? 11.5f : 14f);
        tvWeather.setTextColor(Color.parseColor("#F2FFFFFF"));
        tvWeather.setIncludeFontPadding(false);
        tvWeather.setMaxLines(1);
        tvWeather.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvWeather.setShadowLayer(2.5f, 0f, 1f, Color.parseColor("#88000000"));
        weatherRow.addView(tvWeather);

        weatherRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!isGestureTapEligible()) return;
                launchWeather();
            }
        });
        weatherRow.setOnLongClickListener(glanceLongClickListener);
        wrapper.addView(weatherRow);

        // Rich Smartspace Context Chip (Flashlight / Calendar Event / Alarm / Charging / DND)
        LinearLayout contextRow = new LinearLayout(this);
        contextRow.setTag("glance_context_row");
        contextRow.setOrientation(LinearLayout.HORIZONTAL);
        contextRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lpCtx = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpCtx.topMargin = Math.round(3 * density);
        contextRow.setLayoutParams(lpCtx);
        contextRow.setPadding(Math.round(8 * density), Math.round(3 * density), Math.round(10 * density), Math.round(3 * density));
        boolean glassCtx = LauncherTheme.isLiquidGlass(this);
        if (LauncherTheme.isLiquidGlassIos(this)) {
            contextRow.setBackground(LauncherTheme.makeLiquidGlassIosLensDrawable(
                    this, contextRow, LauncherTheme.isNightMode(this),
                    LiquidGlassEngine.ROLE_HOME_PILL, 14f * density, 14f * density));
        } else if (glassCtx) {
            contextRow.setBackground(LauncherTheme.makeLiquidGlassDrawable(this, LauncherTheme.isNightMode(this), 14f * density, 14f * density, 0.9f * density, false));
            LiquidGlassEngine.attachTouchSpecular(contextRow);
        } else {
            contextRow.setBackground(LauncherTheme.makeRoundedRectDrawable(0x44000000, 0x33FFFFFF, 14f * density, 0.7f * density));
        }
        contextRow.setVisibility(View.GONE);
        contextRow.setClickable(true);
        contextRow.setFocusable(true);

        ImageView ivCtx = new ImageView(this);
        ivCtx.setTag("glance_context_icon");
        int ctxIconPx = Math.round(14 * density);
        LinearLayout.LayoutParams lpCtxIc = new LinearLayout.LayoutParams(ctxIconPx, ctxIconPx);
        lpCtxIc.setMarginEnd(Math.round(5 * density));
        ivCtx.setLayoutParams(lpCtxIc);
        ivCtx.setColorFilter(Color.WHITE);
        contextRow.addView(ivCtx);

        TextView tvCtx = new TextView(this);
        tvCtx.setTag("glance_context_text");
        tvCtx.setTextSize(TypedValue.COMPLEX_UNIT_SP, dense ? 10.5f : 12f);
        tvCtx.setTextColor(Color.WHITE);
        tvCtx.setMaxLines(1);
        tvCtx.setEllipsize(android.text.TextUtils.TruncateAt.END);
        contextRow.addView(tvCtx);
        wrapper.addView(contextRow);

        // Live Media Now Playing Card (MediaSession album art + inline transport controls)
        LinearLayout mediaCard = new LinearLayout(this);
        mediaCard.setTag("glance_media_card");
        mediaCard.setOrientation(LinearLayout.HORIZONTAL);
        mediaCard.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lpMedia = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpMedia.topMargin = Math.round(6 * density);
        mediaCard.setLayoutParams(lpMedia);
        mediaCard.setPadding(Math.round(10 * density), Math.round(7 * density), Math.round(8 * density), Math.round(7 * density));
        mediaCard.setVisibility(View.GONE);
        mediaCard.setClickable(true);
        mediaCard.setFocusable(true);

        ImageView ivArt = new ImageView(this);
        ivArt.setTag("glance_media_art");
        int artPx = Math.round(34 * density);
        LinearLayout.LayoutParams lpArt = new LinearLayout.LayoutParams(artPx, artPx);
        lpArt.setMarginEnd(Math.round(9 * density));
        ivArt.setLayoutParams(lpArt);
        ivArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        mediaCard.addView(ivArt);

        LinearLayout metaCol = new LinearLayout(this);
        metaCol.setOrientation(LinearLayout.VERTICAL);
        metaCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView tvMediaTitle = new TextView(this);
        tvMediaTitle.setTag("glance_media_title");
        tvMediaTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvMediaTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tvMediaTitle.setMaxLines(1);
        tvMediaTitle.setEllipsize(TextUtils.TruncateAt.END);
        TextView tvMediaArtist = new TextView(this);
        tvMediaArtist.setTag("glance_media_artist");
        tvMediaArtist.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tvMediaArtist.setMaxLines(1);
        tvMediaArtist.setEllipsize(TextUtils.TruncateAt.END);
        metaCol.addView(tvMediaTitle);
        metaCol.addView(tvMediaArtist);
        mediaCard.addView(metaCol);

        int ctrlPx = Math.round(30 * density);
        int ctrlPad = Math.round(6 * density);
        String[] ctrlTags = {"glance_media_prev", "glance_media_play_pause", "glance_media_next"};
        int[] ctrlRes = {R.drawable.ic_media_prev, R.drawable.ic_media_play, R.drawable.ic_media_next};
        for (int c = 0; c < 3; c++) {
            ImageView btn = new ImageView(this);
            btn.setTag(ctrlTags[c]);
            btn.setLayoutParams(new LinearLayout.LayoutParams(ctrlPx, ctrlPx));
            btn.setPadding(ctrlPad, ctrlPad, ctrlPad, ctrlPad);
            btn.setImageResource(ctrlRes[c]);
            btn.setBackgroundResource(R.drawable.popup_item_bg);
            btn.setClickable(true);
            btn.setFocusable(true);
            mediaCard.addView(btn);
        }
        wrapper.addView(mediaCard);

        wrapper.setOnLongClickListener(glanceLongClickListener);

        return wrapper;
    }

    private void setGridMode(int mode) {
        currentGridMode = mode;
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putInt(PREF_KEY_GRID_MODE, currentGridMode).apply();
        loadPages();
        setupPagesLayout();
        refreshAllPages();
        String name;
        if (mode == GRID_MODE_2X2) name = "2 x 2";
        else if (mode == GRID_MODE_3X3) name = "3 x 3";
        else if (mode == GRID_MODE_4X4) name = "4 x 4";
        else if (mode == GRID_MODE_5X5) name = "5 x 5 (Medium)";
        else if (mode == GRID_MODE_16X9) name = "16 x 9 (Dense)";
        else name = "4 x 5 (Pixel Standard)";
        Toast.makeText(this, "Grid set to " + name, Toast.LENGTH_SHORT).show();
    }

    private void configureOrAddWidget(int appWidgetId) {
        AppWidgetProviderInfo info = appWidgetManager.getAppWidgetInfo(appWidgetId);
        if (info == null) return;
        if (info.configure != null) {
            try {
                appWidgetHost.startAppWidgetConfigureActivityForResult(this, appWidgetId, 0, REQUEST_CREATE_APPWIDGET, null);
            } catch (Exception e) {
                completeAddWidget(appWidgetId);
            }
        } else {
            completeAddWidget(appWidgetId);
        }
    }

    private int[] computeWidgetSpan(AppWidgetProviderInfo info) {
        return GlassWidgetPickerHelper.resolveWidgetGridSpan(this, info, getGridColumns(), getGridRows());
    }

    private void completeAddWidget(int appWidgetId) {
        if (pendingStackTargetWidgetId != -1) {
            int hostTargetId = pendingStackTargetWidgetId;
            pendingStackTargetWidgetId = -1;
            hasPendingPickerDropSpot = false;
            if (appendWidgetIdToStack(hostTargetId, appWidgetId)) {
                renderAllSavedWidgets();
                refreshAllPages();
                Toast.makeText(this, "Widget added to stack", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        AppWidgetProviderInfo info = appWidgetManager.getAppWidgetInfo(appWidgetId);
        int[] span = hasPendingPickerDropSpot
                ? new int[]{pendingPickerWidgetSpanC, pendingPickerWidgetSpanR}
                : computeWidgetSpan(info);
        int targetPage = hasPendingPickerDropSpot ? pendingPickerWidgetDropPage : currentPage;
        if (targetPage < 0 || targetPage >= pages.size()) targetPage = currentPage;
        int[] pos;
        if (hasPendingPickerDropSpot) {
            pos = findBestOverlaySlot(targetPage, pendingPickerWidgetDropCol, pendingPickerWidgetDropRow, span[0], span[1], -1, false);
        } else {
            pos = findFirstFreeSpotAvoidingAll(targetPage, span[0], span[1], -1, false);
            if (pos[0] < 0) {
                pos = findBestOverlaySlot(targetPage, 0, 0, span[0], span[1], -1, false);
            }
        }
        hasPendingPickerDropSpot = false;
        if (!LawnchairPrefsHelper.isWidgetOverlapAllowed(this)) {
            pushAppsOutOfOverlayRect(targetPage, pos[0], pos[1], span[0], span[1]);
        }
        savePlacedWidget(targetPage, appWidgetId, pos[0], pos[1], span[0], span[1]);
        pruneEmptyTrailingPages();
        savePages();
        renderAllSavedWidgets();
        refreshAllPages();
        Toast.makeText(this, "Widget added to Page " + (targetPage + 1), Toast.LENGTH_SHORT).show();
    }

    private List<PlacedWidget> getPlacedWidgetsForPage(int pageIdx) {
        List<PlacedWidget> list = new ArrayList<>();
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String json = prefs.getString(KEY_PAGE_WIDGETS_JSON, null);
        int cols = getGridColumns();
        int rows = getGridRows();
        if (json != null) {
            try {
                JSONArray arr = new JSONArray(json);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    if (obj.optInt("page", -1) == pageIdx) {
                        PlacedWidget pw = new PlacedWidget();
                        pw.id = obj.optInt("id");
                        JSONArray stackArr = obj.optJSONArray("stackIds");
                        if (stackArr != null && stackArr.length() > 0) {
                            for (int s = 0; s < stackArr.length(); s++) {
                                int cid = stackArr.optInt(s, -1);
                                if (cid != -1 && !pw.stackIds.contains(cid)) {
                                    pw.stackIds.add(cid);
                                }
                            }
                        }
                        if (pw.stackIds.isEmpty()) {
                            pw.stackIds.add(pw.id);
                        }
                        pw.activeStackIdx = Math.max(0, Math.min(pw.stackIds.size() - 1, obj.optInt("stackIdx", 0)));
                        pw.page = pageIdx;
                        int defaultSpanC = 2;
                        int defaultSpanR = 2;
                        try {
                            AppWidgetProviderInfo info = (appWidgetManager != null)
                                    ? appWidgetManager.getAppWidgetInfo(pw.getActiveId()) : null;
                            if (info != null) {
                                int[] s = computeWidgetSpan(info);
                                defaultSpanC = s[0];
                                defaultSpanR = s[1];
                            }
                        } catch (Exception ignored) {}
                        pw.spanCols = Math.max(1, Math.min(cols, obj.optInt("spanCols", defaultSpanC)));
                        pw.spanRows = Math.max(1, Math.min(rows, obj.optInt("spanRows", defaultSpanR)));
                        pw.col = Math.max(0, Math.min(cols - pw.spanCols, obj.optInt("col", 0)));
                        pw.row = Math.max(0, Math.min(rows - pw.spanRows, obj.optInt("row", Math.min(rows - pw.spanRows, 1))));
                        list.add(pw);
                    }
                }
            } catch (Exception ignored) {}
        }
        return list;
    }

    private void savePlacedWidget(int pageIdx, int widgetId, int col, int row, int spanCols, int spanRows) {
        List<Integer> single = new ArrayList<>();
        single.add(widgetId);
        savePlacedWidgetStack(pageIdx, widgetId, single, 0, col, row, spanCols, spanRows);
    }

    private void savePlacedWidgetStack(int pageIdx, int primaryId, List<Integer> stackIds, int activeIdx,
                                       int col, int row, int spanCols, int spanRows) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String json = prefs.getString(KEY_PAGE_WIDGETS_JSON, null);
        JSONArray arr = new JSONArray();
        try {
            if (json != null) arr = new JSONArray(json);
            JSONObject obj = new JSONObject();
            obj.put("page", pageIdx);
            obj.put("id", primaryId);
            obj.put("stackIdx", activeIdx);
            JSONArray sArr = new JSONArray();
            for (Integer cid : stackIds) {
                if (cid != null) sArr.put(cid.intValue());
            }
            obj.put("stackIds", sArr);
            obj.put("col", col);
            obj.put("row", row);
            obj.put("spanCols", spanCols);
            obj.put("spanRows", spanRows);
            arr.put(obj);
            prefs.edit().putString(KEY_PAGE_WIDGETS_JSON, arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void updateWidgetPlacement(int widgetId, int targetPage, int col, int row, int spanCols, int spanRows) {
        List<Integer> preservedStack = null;
        int preservedIdx = 0;
        for (int p = 0; p < pages.size(); p++) {
            for (PlacedWidget w : getPlacedWidgetsForPage(p)) {
                if (w.id == widgetId || w.stackIds.contains(widgetId)) {
                    preservedStack = new ArrayList<>(w.stackIds);
                    preservedIdx = w.activeStackIdx;
                    break;
                }
            }
            if (preservedStack != null) break;
        }
        deleteWidgetById(widgetId);
        if (preservedStack != null && !preservedStack.isEmpty()) {
            savePlacedWidgetStack(targetPage, widgetId, preservedStack, preservedIdx, col, row, spanCols, spanRows);
        } else {
            savePlacedWidget(targetPage, widgetId, col, row, spanCols, spanRows);
        }
    }

    private void deleteWidgetById(int widgetId) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String json = prefs.getString(KEY_PAGE_WIDGETS_JSON, null);
        if (json != null) {
            try {
                JSONArray arr = new JSONArray(json);
                JSONArray newArr = new JSONArray();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    boolean match = (obj.optInt("id", -1) == widgetId);
                    if (!match) {
                        JSONArray sArr = obj.optJSONArray("stackIds");
                        if (sArr != null) {
                            for (int s = 0; s < sArr.length(); s++) {
                                if (sArr.optInt(s, -1) == widgetId) {
                                    match = true;
                                    break;
                                }
                            }
                        }
                    }
                    if (!match) {
                        newArr.put(obj);
                    }
                }
                prefs.edit().putString(KEY_PAGE_WIDGETS_JSON, newArr.toString()).apply();
            } catch (Exception ignored) {}
        }
    }

    private boolean isCellOccupiedByOverlay(int pageIdx, int col, int row, int ignoreWidgetId, boolean ignoreGlance) {
        if (LawnchairPrefsHelper.isWidgetOverlapAllowed(this)) {
            return false;
        }
        List<PlacedWidget> widgets = getPlacedWidgetsForPage(pageIdx);
        for (PlacedWidget w : widgets) {
            if (w.id == ignoreWidgetId) continue;
            if (col >= w.col && col < w.col + w.spanCols && row >= w.row && row < w.row + w.spanRows) {
                return true;
            }
        }
        return false;
    }

    private boolean isRectOccupiedByOverlay(int pageIdx, int col, int row, int spanCols, int spanRows, int ignoreWidgetId, boolean ignoreGlance) {
        for (int r = row; r < row + spanRows; r++) {
            for (int c = col; c < col + spanCols; c++) {
                if (isCellOccupiedByOverlay(pageIdx, c, r, ignoreWidgetId, ignoreGlance)) {
                    return true;
                }
            }
        }
        return false;
    }

    private int[] findFirstFreeSpotAvoidingAll(int pageIdx, int spanCols, int spanRows, int ignoreWidgetId, boolean ignoreGlance) {
        int cols = getGridColumns();
        int rows = getGridRows();
        List<LauncherItem> pageList = (pageIdx >= 0 && pageIdx < pages.size()) ? pages.get(pageIdx) : null;
        for (int r = 0; r <= rows - spanRows; r++) {
            for (int c = 0; c <= cols - spanCols; c++) {
                if (isRectOccupiedByOverlay(pageIdx, c, r, spanCols, spanRows, ignoreWidgetId, ignoreGlance)) {
                    continue;
                }
                boolean hasApp = false;
                if (pageList != null) {
                    for (int rr = r; rr < r + spanRows && !hasApp; rr++) {
                        for (int cc = c; cc < c + spanCols; cc++) {
                            int slot = rr * cols + cc;
                            if (slot < pageList.size() && pageList.get(slot) != null) {
                                hasApp = true;
                                break;
                            }
                        }
                    }
                }
                if (!hasApp) {
                    return new int[]{c, r};
                }
            }
        }
        return new int[]{-1, -1};
    }

    private int[] findBestOverlaySlot(int pageIdx, int desiredCol, int desiredRow, int spanCols, int spanRows, int ignoreWidgetId, boolean ignoreGlance) {
        int cols = getGridColumns();
        int rows = getGridRows();
        int c0 = Math.max(0, Math.min(cols - spanCols, desiredCol));
        int r0 = Math.max(0, Math.min(rows - spanRows, desiredRow));
        if (!isRectOccupiedByOverlay(pageIdx, c0, r0, spanCols, spanRows, ignoreWidgetId, ignoreGlance)) {
            return new int[]{c0, r0};
        }
        int bestC = c0;
        int bestR = r0;
        int bestDistSq = Integer.MAX_VALUE;
        for (int r = 0; r <= rows - spanRows; r++) {
            for (int c = 0; c <= cols - spanCols; c++) {
                if (!isRectOccupiedByOverlay(pageIdx, c, r, spanCols, spanRows, ignoreWidgetId, ignoreGlance)) {
                    int distSq = (c - c0) * (c - c0) + (r - r0) * (r - r0);
                    if (distSq < bestDistSq) {
                        bestDistSq = distSq;
                        bestC = c;
                        bestR = r;
                    }
                }
            }
        }
        return new int[]{bestC, bestR};
    }

    private void pushAppsOutOfOverlayRect(int pageIdx, int col, int row, int spanCols, int spanRows) {
        if (pageIdx < 0 || pageIdx >= pages.size()) return;
        List<LauncherItem> pageList = pages.get(pageIdx);
        int cols = getGridColumns();
        List<LauncherItem> displaced = new ArrayList<>();
        for (int r = row; r < row + spanRows; r++) {
            for (int c = col; c < col + spanCols; c++) {
                int slot = r * cols + c;
                if (slot >= 0 && slot < pageList.size() && pageList.get(slot) != null) {
                    displaced.add(pageList.get(slot));
                    pageList.set(slot, null);
                }
            }
        }
        if (displaced.isEmpty()) return;

        boolean addedAnyPage = false;
        for (LauncherItem item : displaced) {
            boolean placed = false;
            // First try free non-widget slots on the same page, then pack sequentially onto subsequent existing pages
            for (int targetPage = pageIdx; targetPage < pages.size() && !placed; targetPage++) {
                List<LauncherItem> targetList = pages.get(targetPage);
                for (int s = 0; s < targetList.size(); s++) {
                    if (targetList.get(s) != null) continue;
                    int cc = s % cols;
                    int rr = s / cols;
                    boolean inNewRect = (targetPage == pageIdx)
                            && (cc >= col && cc < col + spanCols && rr >= row && rr < row + spanRows);
                    if (!inNewRect && !isCellOccupiedByOverlay(targetPage, cc, rr, -1, false)) {
                        targetList.set(s, item);
                        placed = true;
                        break;
                    }
                }
            }
            if (!placed) {
                // Only allocate a brand-new page when all existing pages from pageIdx onward are full;
                // subsequent displaced items will pack into this same new page before allocating another.
                List<LauncherItem> newPage = createEmptyPage();
                newPage.set(0, item);
                pages.add(newPage);
                addedAnyPage = true;
            }
        }
        savePages();
        if (addedAnyPage) {
            setupPagesLayout();
        }
    }

    private Bundle buildWidgetOptionsBundle(int wDp, int hDp) {
        Bundle options = new Bundle();
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wDp);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, wDp);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, hDp);
        options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, hDp);
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                @SuppressWarnings({"unchecked", "rawtypes"})
                ArrayList rawSizes = new ArrayList();
                rawSizes.add(new android.util.SizeF(wDp, hDp));
                options.putParcelableArrayList("appWidgetSizes", rawSizes);
            } catch (Throwable ignored) {}
        }
        return options;
    }

    private void updateHostedWidgetViewSizes(WidgetStackHelper.WidgetStackFrame stackFrame, int wDp, int hDp) {
        if (stackFrame == null) return;
        Bundle options = buildWidgetOptionsBundle(wDp, hDp);
        for (int i = 0; i < stackFrame.getChildCount(); i++) {
            View child = stackFrame.getChildAt(i);
            if (child instanceof AppWidgetHostView) {
                AppWidgetHostView hv = (AppWidgetHostView) child;
                try {
                    hv.updateAppWidgetSize(options, wDp, hDp, wDp, hDp);
                    if (appWidgetManager != null) {
                        appWidgetManager.updateAppWidgetOptions(hv.getAppWidgetId(), options);
                    }
                } catch (Throwable ignored) {}
            }
        }
    }

    private void renderWidgetsForPage(final int pageIdx) {
        if (pageIdx < 0 || pageIdx >= pageGridOverlays.size() || pageIdx >= pageGridViews.size()) return;
        final FrameLayout overlay = pageGridOverlays.get(pageIdx);
        final GridView gv = pageGridViews.get(pageIdx);
        if (overlay == null || gv == null) return;

        View ghost = (pageIdx < pageGhostPreviews.size()) ? pageGhostPreviews.get(pageIdx) : null;
        overlay.removeAllViews();
        List<View> wrappers = new ArrayList<>();
        pageWidgetWrappers.put(pageIdx, wrappers);

        if (gv.getWidth() <= 0 || gv.getHeight() <= 0) {
            if (ghost != null) {
                if (ghost.getParent() instanceof ViewGroup) {
                    ((ViewGroup) ghost.getParent()).removeView(ghost);
                }
                overlay.addView(ghost);
            }
            gv.post(new Runnable() {
                @Override
                public void run() {
                    if (!isDestroyed() && !isFinishing() && gv.getWidth() > 0 && gv.getHeight() > 0) {
                        renderWidgetsForPage(pageIdx);
                    }
                }
            });
            return;
        }

        final float density = getResources().getDisplayMetrics().density;
        final boolean roundedWidgets = LawnchairPrefsHelper.isWidgetRoundedCorners(this);

        // Android AppWidgets rendered natively at their exact grid cells with zero 6-dot overlay clutter
        List<PlacedWidget> widgets = getPlacedWidgetsForPage(pageIdx);
        for (final PlacedWidget pw : widgets) {
            try {
                int[] bounds = computeOverlayCellBounds(gv, pw.col, pw.row, pw.spanCols, pw.spanRows);
                int wPx = bounds[2];
                int hPx = bounds[3];
                int wDp = Math.max(40, Math.round(wPx / density));
                int hDp = Math.max(40, Math.round(hPx / density));
                Bundle options = buildWidgetOptionsBundle(wDp, hDp);

                List<View> childHostViews = new ArrayList<>();
                AppWidgetProviderInfo primaryInfo = null;
                for (int sIdx = 0; sIdx < pw.stackIds.size(); sIdx++) {
                    int cid = pw.stackIds.get(sIdx);
                    AppWidgetProviderInfo cInfo = appWidgetManager.getAppWidgetInfo(cid);
                    if (cInfo == null) continue;
                    if (sIdx == pw.activeStackIdx || primaryInfo == null) {
                        primaryInfo = cInfo;
                    }
                    AppWidgetHostView hv = appWidgetHost.createView(this, cid, cInfo);
                    hv.setAppWidget(cid, cInfo);
                    hv.updateAppWidgetSize(options, wDp, hDp, wDp, hDp);
                    FrameLayout.LayoutParams hostLp = new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
                    hostLp.gravity = Gravity.CENTER;
                    hv.setLayoutParams(hostLp);
                    childHostViews.add(hv);
                }
                if (childHostViews.isEmpty() || primaryInfo == null) continue;

                final WidgetStackHelper.WidgetStackFrame wrapper = new WidgetStackHelper.WidgetStackFrame(this);
                wrapper.setRoundedCornersEnabled(roundedWidgets, 22f);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(wPx, hPx);
                lp.leftMargin = bounds[0];
                lp.topMargin = bounds[1];
                wrapper.setLayoutParams(lp);
                wrapper.setStackedChildren(childHostViews, pw.activeStackIdx);
                wrapper.bringStackDotsToFront();
                wrapper.setStackPageChangeListener(new WidgetStackHelper.StackPageChangeListener() {
                    @Override
                    public void onStackIndexChanged(int newIndex) {
                        pw.activeStackIdx = newIndex;
                        updateWidgetStackActiveIndex(pw.id, newIndex);
                    }
                });

                final String label = (primaryInfo.label != null && !primaryInfo.label.isEmpty())
                        ? (pw.stackIds.size() > 1 ? primaryInfo.label + " (" + pw.stackIds.size() + " Stack)" : primaryInfo.label)
                        : "Widget";
                wrapper.setTag(new WidgetDragTag(pw, label));
                wrappers.add(wrapper);
                overlay.addView(wrapper);

                if (resizingWidgetId == pw.id) {
                    attachWidgetResizeOverlay(overlay, gv, wrapper, pw, primaryInfo);
                }
            } catch (Exception ignored) {}
        }

        if (ghost != null) {
            if (ghost.getParent() instanceof ViewGroup) {
                ((ViewGroup) ghost.getParent()).removeView(ghost);
            }
            overlay.addView(ghost);
        }
    }

    private void renderAllSavedWidgets() {
        for (int i = 0; i < pageGridOverlays.size(); i++) {
            renderWidgetsForPage(i);
        }
    }

    private void showWidgetRemoveDialog(final int pageIdx, final int widgetId, final String widgetLabel) {
        showWidgetRemoveDialog(pageIdx, widgetId, widgetLabel, null);
    }

    private void showWidgetRemoveDialog(final int pageIdx, final int widgetId, final String widgetLabel,
                                        final WidgetStackHelper.WidgetStackFrame stackFrame) {
        if (isLayoutLocked()) {
            Toast.makeText(this, "Home layout is locked", Toast.LENGTH_SHORT).show();
            return;
        }
        PlacedWidget foundPw = null;
        for (PlacedWidget w : getPlacedWidgetsForPage(pageIdx)) {
            if (w.id == widgetId) {
                foundPw = w;
                break;
            }
        }
        final PlacedWidget pwRef = foundPw;
        final boolean isStacked = (pwRef != null && pwRef.stackIds.size() > 1);
        final int activeChildId = (pwRef != null) ? pwRef.getActiveId() : widgetId;

        AppWidgetProviderInfo info = null;
        try {
            info = (appWidgetManager != null) ? appWidgetManager.getAppWidgetInfo(activeChildId) : null;
        } catch (Exception ignored) {}
        final boolean canResizeWidget = (info != null && info.resizeMode != AppWidgetProviderInfo.RESIZE_NONE);
        final boolean hasConfigure = (info != null && info.configure != null);

        final List<String> opts = new ArrayList<>();
        if (canResizeWidget) {
            opts.add("Resize Widget");
        }
        opts.add("Add Widget to Stack");
        if (isStacked) {
            opts.add("Next Widget in Stack");
            opts.add("Remove Current Widget from Stack");
        }
        if (hasConfigure) {
            opts.add("Configure Widget");
        }
        opts.add(isStacked ? "Remove Entire Stack" : "Remove Widget");

        AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        b.setTitle(widgetLabel);
        b.setItems(opts.toArray(new CharSequence[0]), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                String choice = opts.get(which);
                if ("Resize Widget".equals(choice)) {
                    resizingWidgetId = widgetId;
                    renderAllSavedWidgets();
                    Toast.makeText(MainActivity.this, "Drag edges to resize • Tap Done when finished", Toast.LENGTH_SHORT).show();
                } else if ("Add Widget to Stack".equals(choice)) {
                    pendingStackTargetWidgetId = widgetId;
                    showGroupedWidgetPicker();
                } else if ("Next Widget in Stack".equals(choice)) {
                    if (stackFrame != null && pwRef != null) {
                        stackFrame.showStackPage(pwRef.activeStackIdx + 1, 1);
                    }
                } else if ("Remove Current Widget from Stack".equals(choice)) {
                    removeWidgetChildFromStack(widgetId, activeChildId);
                } else if ("Configure Widget".equals(choice)) {
                    try {
                        appWidgetHost.startAppWidgetConfigureActivityForResult(
                                MainActivity.this, activeChildId, 0, REQUEST_CREATE_APPWIDGET, null);
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "Could not open widget settings", Toast.LENGTH_SHORT).show();
                    }
                } else {
                    removeWidgetFromPage(pageIdx, widgetId);
                }
            }
        });
        b.setNegativeButton("Cancel", null);
        b.show();
    }

    private void exitWidgetResizeMode() {
        if (resizingWidgetId != -1 || activeWidgetResizeOverlay != null) {
            resizingWidgetId = -1;
            activeWidgetResizeOverlay = null;
            activeWidgetResizeFrame = null;
            activeWidgetResizeActionBar = null;
            renderAllSavedWidgets();
        }
    }

    private void attachWidgetResizeOverlay(
            final FrameLayout overlay,
            final GridView gv,
            final FrameLayout wrapper,
            final PlacedWidget pw,
            final AppWidgetProviderInfo info) {
        final float density = getResources().getDisplayMetrics().density;
        final FrameLayout hostContainer = new FrameLayout(this);
        hostContainer.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        hostContainer.setClipChildren(false);
        hostContainer.setClipToPadding(false);

        final FrameLayout frame = new FrameLayout(this);
        FrameLayout.LayoutParams srcLp = (FrameLayout.LayoutParams) wrapper.getLayoutParams();
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(srcLp.width, srcLp.height);
        flp.leftMargin = srcLp.leftMargin;
        flp.topMargin = srcLp.topMargin;
        frame.setLayoutParams(flp);
        frame.setClipChildren(false);
        frame.setClipToPadding(false);

        final boolean isNight = LauncherTheme.isNightMode(this);
        final int accent = LauncherTheme.accentPrimary(this, isNight);
        frame.setBackground(LauncherTheme.makeRoundedRectDrawable(
                Color.argb(0x16, Color.red(accent), Color.green(accent), Color.blue(accent)),
                accent,
                22f * density,
                2.4f * density));
        frame.setElevation(24f);

        // Floating Pixel Launcher Quick-Action Pill Bar outside widget bounds
        final LinearLayout actionBar = new LinearLayout(this);
        actionBar.setOrientation(LinearLayout.HORIZONTAL);
        actionBar.setGravity(Gravity.CENTER_VERTICAL);
        int styleNow = LauncherTheme.getActiveSurfaceStyle(this);
        if (LauncherTheme.isLiquidGlass(styleNow)) {
            actionBar.setBackground(LauncherTheme.makeSurfaceCardDrawable(this, isNight, 24f));
        } else {
            int barFill = isNight ? 0xF714151B : 0xFCFFFFFF;
            actionBar.setBackground(LauncherTheme.makeRoundedRectDrawable(barFill, Color.TRANSPARENT, 24f * density, 0f));
        }
        actionBar.setPadding(Math.round(8 * density), Math.round(4 * density), Math.round(8 * density), Math.round(4 * density));
        actionBar.setElevation(32f);

        final boolean isStacked = (pw.stackIds.size() > 1);
        final int activeChildId = pw.getActiveId();
        AppWidgetProviderInfo activeInfo = info;
        try {
            if (appWidgetManager != null) {
                AppWidgetProviderInfo a = appWidgetManager.getAppWidgetInfo(activeChildId);
                if (a != null) activeInfo = a;
            }
        } catch (Throwable ignored) {}
        final boolean hasConfigure = (activeInfo != null && activeInfo.configure != null);
        final int resizeMode = (activeInfo != null) ? activeInfo.resizeMode : AppWidgetProviderInfo.RESIZE_NONE;
        final boolean allowHorizontal = (resizeMode & AppWidgetProviderInfo.RESIZE_HORIZONTAL) != 0;
        final boolean allowVertical = (resizeMode & AppWidgetProviderInfo.RESIZE_VERTICAL) != 0;
        final boolean supportsResize = allowHorizontal || allowVertical;

        // Primary "✕ Remove" pill (Pixel Launcher parity)
        LinearLayout pillRemoveRow = new LinearLayout(this);
        pillRemoveRow.setOrientation(LinearLayout.HORIZONTAL);
        pillRemoveRow.setGravity(Gravity.CENTER_VERTICAL);
        pillRemoveRow.setBackgroundResource(R.drawable.popup_item_bg);
        pillRemoveRow.setPadding(Math.round(10 * density), Math.round(6 * density),
                Math.round(12 * density), Math.round(6 * density));
        ImageView ivRem = new ImageView(this);
        int remSz = Math.round(16 * density);
        LinearLayout.LayoutParams rIvLp = new LinearLayout.LayoutParams(remSz, remSz);
        rIvLp.setMarginEnd(Math.round(6 * density));
        ivRem.setLayoutParams(rIvLp);
        ivRem.setImageResource(R.drawable.ic_remove);
        ivRem.setColorFilter(LauncherTheme.textPrimary(isNight));
        pillRemoveRow.addView(ivRem);
        TextView tvRem = new TextView(this);
        tvRem.setText("Remove");
        tvRem.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tvRem.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvRem.setTextColor(LauncherTheme.textPrimary(isNight));
        pillRemoveRow.addView(tvRem);
        pillRemoveRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exitWidgetResizeMode();
                removeWidgetFromPage(pw.page, pw.id);
            }
        });
        actionBar.addView(pillRemoveRow);

        if (hasConfigure) {
            ImageView ivCfg = new ImageView(this);
            int cfgSz = Math.round(32 * density);
            ivCfg.setLayoutParams(new LinearLayout.LayoutParams(cfgSz, cfgSz));
            ivCfg.setPadding(Math.round(7 * density), Math.round(7 * density),
                    Math.round(7 * density), Math.round(7 * density));
            ivCfg.setImageResource(R.drawable.ic_settings);
            ivCfg.setColorFilter(LauncherTheme.textPrimary(isNight));
            ivCfg.setBackgroundResource(R.drawable.popup_item_bg);
            ivCfg.setContentDescription("Widget settings");
            ivCfg.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    exitWidgetResizeMode();
                    try {
                        appWidgetHost.startAppWidgetConfigureActivityForResult(
                                MainActivity.this, activeChildId, 0, REQUEST_CREATE_APPWIDGET, null);
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "Could not open widget settings", Toast.LENGTH_SHORT).show();
                    }
                }
            });
            actionBar.addView(ivCfg);
        }

        if (isStacked && wrapper instanceof WidgetStackHelper.WidgetStackFrame) {
            TextView pillNext = createWidgetActionChip("Next", LauncherTheme.textPrimary(isNight), density);
            pillNext.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ((WidgetStackHelper.WidgetStackFrame) wrapper).showStackPage(pw.activeStackIdx + 1, 1);
                }
            });
            actionBar.addView(pillNext);
        }

        final TextView pillSpanDone = new TextView(this);
        pillSpanDone.setText("Done");
        pillSpanDone.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        pillSpanDone.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        pillSpanDone.setTextColor(LauncherTheme.onAccentContainer(this, isNight));
        pillSpanDone.setBackground(LauncherTheme.makeRoundedRectDrawable(
                LauncherTheme.accentContainer(this, isNight), Color.TRANSPARENT, 16f * density, 0));
        pillSpanDone.setPadding(Math.round(12 * density), Math.round(5 * density), Math.round(12 * density), Math.round(5 * density));
        LinearLayout.LayoutParams doneLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        doneLp.setMarginStart(Math.round(4 * density));
        pillSpanDone.setLayoutParams(doneLp);
        pillSpanDone.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exitWidgetResizeMode();
            }
        });
        actionBar.addView(pillSpanDone);

        actionBar.measure(View.MeasureSpec.makeMeasureSpec(Math.max(1, overlay.getWidth()), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        final int barW = actionBar.getMeasuredWidth();
        final int barH = actionBar.getMeasuredHeight();
        positionWidgetActionBar(actionBar, overlay, srcLp.leftMargin, srcLp.topMargin, srcLp.width, srcLp.height, barW, barH, density);

        hostContainer.addView(frame);

        if (supportsResize) {
            // Compute allowed cell spans using pixel cell size (AppWidgetProviderInfo dimensions are in px)
            int cols = getGridColumns();
            int rows = getGridRows();
            float cellWPx = Math.max(40f * density, (float) gv.getWidth() / cols);
            float cellHPx = Math.max(40f * density, (float) gv.getHeight() / rows);
            int calcMinSpanC = 1;
            int calcMinSpanR = 1;
            int calcMaxSpanC = cols;
            int calcMaxSpanR = rows;
            if (!LawnchairPrefsHelper.isWidgetSizeUnconstrained(this) && activeInfo != null) {
                if (activeInfo.minResizeWidth > 0) {
                    calcMinSpanC = Math.max(1, Math.min(cols, (int) Math.ceil((activeInfo.minResizeWidth - cellWPx * 0.15f) / cellWPx)));
                }
                if (activeInfo.minResizeHeight > 0) {
                    calcMinSpanR = Math.max(1, Math.min(rows, (int) Math.ceil((activeInfo.minResizeHeight - cellHPx * 0.15f) / cellHPx)));
                }
                if (Build.VERSION.SDK_INT >= 31) {
                    try {
                        int maxW = AppWidgetProviderInfo.class.getField("maxResizeWidth").getInt(activeInfo);
                        int maxH = AppWidgetProviderInfo.class.getField("maxResizeHeight").getInt(activeInfo);
                        if (maxW > 0) {
                            calcMaxSpanC = Math.max(calcMinSpanC, Math.max(pw.spanCols,
                                    Math.min(cols, (int) Math.ceil((maxW + cellWPx * 0.2f) / cellWPx))));
                        }
                        if (maxH > 0) {
                            calcMaxSpanR = Math.max(calcMinSpanR, Math.max(pw.spanRows,
                                    Math.min(rows, (int) Math.ceil((maxH + cellHPx * 0.2f) / cellHPx))));
                        }
                    } catch (Throwable ignored) {}
                }
            }
            calcMinSpanC = Math.min(calcMinSpanC, Math.max(1, pw.spanCols));
            calcMinSpanR = Math.min(calcMinSpanR, Math.max(1, pw.spanRows));
            final int minSpanC = calcMinSpanC;
            final int minSpanR = calcMinSpanR;
            final int maxSpanC = calcMaxSpanC;
            final int maxSpanR = calcMaxSpanR;

            final int touchPx = Math.round(38 * density);
            final int dotPx = Math.round(14 * density);
            final View[] edgeKnobs = new View[4];
            for (int dir = 0; dir < 4; dir++) {
                boolean isHorizDir = (dir == 0 || dir == 2);
                boolean isVertDir = (dir == 1 || dir == 3);
                if ((isHorizDir && !allowHorizontal) || (isVertDir && !allowVertical)) {
                    continue;
                }
                final int edgeDir = dir;
                FrameLayout knobTarget = new FrameLayout(this);
                knobTarget.setClipChildren(false);
                knobTarget.setClipToPadding(false);
                knobTarget.setClickable(true);
                View knobDot = new View(this);
                knobDot.setBackground(LauncherTheme.makeRoundedRectDrawable(Color.WHITE, accent, dotPx * 0.5f, 2.5f * density));
                knobDot.setElevation(28f);
                knobTarget.addView(knobDot, new FrameLayout.LayoutParams(dotPx, dotPx, Gravity.CENTER));
                positionResizeKnob(knobTarget, dir, srcLp.leftMargin, srcLp.topMargin, srcLp.width, srcLp.height, touchPx);
                knobTarget.setElevation(30f);

                knobTarget.setOnTouchListener(new View.OnTouchListener() {
                    float downRawX, downRawY;
                    int startCol = pw.col, startRow = pw.row, startSpanC = pw.spanCols, startSpanR = pw.spanRows;
                    @Override
                    public boolean onTouch(View v, MotionEvent ev) {
                        if (hsvHomePages != null) hsvHomePages.setDragBlocked(true);
                        if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                        cancelPendingLongPressRunnables();
                        int gCols = getGridColumns();
                        int gRows = getGridRows();
                        float gCellW = Math.max(40f, (float) gv.getWidth() / gCols);
                        float gCellH = Math.max(40f, (float) gv.getHeight() / gRows);
                        int act = ev.getActionMasked();
                        if (act == MotionEvent.ACTION_DOWN) {
                            downRawX = ev.getRawX();
                            downRawY = ev.getRawY();
                            startCol = pw.col;
                            startRow = pw.row;
                            startSpanC = pw.spanCols;
                            startSpanR = pw.spanRows;
                            return true;
                        } else if (act == MotionEvent.ACTION_CANCEL) {
                            if (hsvHomePages != null) hsvHomePages.setDragBlocked(false);
                            if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(false);
                            pw.col = startCol;
                            pw.row = startRow;
                            pw.spanCols = startSpanC;
                            pw.spanRows = startSpanR;
                            int[] rb = computeOverlayCellBounds(gv, pw.col, pw.row, pw.spanCols, pw.spanRows);
                            FrameLayout.LayoutParams wlp = new FrameLayout.LayoutParams(rb[2], rb[3]);
                            wlp.leftMargin = rb[0];
                            wlp.topMargin = rb[1];
                            wrapper.setLayoutParams(wlp);
                            FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(rb[2], rb[3]);
                            rlp.leftMargin = rb[0];
                            rlp.topMargin = rb[1];
                            frame.setLayoutParams(rlp);
                            for (int k = 0; k < edgeKnobs.length; k++) {
                                if (edgeKnobs[k] != null) {
                                    positionResizeKnob(edgeKnobs[k], k, rb[0], rb[1], rb[2], rb[3], touchPx);
                                }
                            }
                            positionWidgetActionBar(actionBar, overlay, rb[0], rb[1], rb[2], rb[3], barW, barH, density);
                            pillSpanDone.setText("Done (" + pw.spanCols + "×" + pw.spanRows + ")");
                            if (wrapper instanceof WidgetStackHelper.WidgetStackFrame) {
                                int wDp = Math.max(40, Math.round(rb[2] / density));
                                int hDp = Math.max(40, Math.round(rb[3] / density));
                                updateHostedWidgetViewSizes((WidgetStackHelper.WidgetStackFrame) wrapper, wDp, hDp);
                            }
                            return true;
                        } else if (act == MotionEvent.ACTION_MOVE || act == MotionEvent.ACTION_UP) {
                            int dCols = Math.round((ev.getRawX() - downRawX) / gCellW);
                            int dRows = Math.round((ev.getRawY() - downRawY) / gCellH);
                            int newCol = startCol, newRow = startRow, newSpanC = startSpanC, newSpanR = startSpanR;
                            if (edgeDir == 0 && allowHorizontal) {
                                int minShift = Math.max(-startCol, startSpanC - maxSpanC);
                                int maxShift = startSpanC - minSpanC;
                                int shift = Math.min(maxShift, Math.max(minShift, dCols));
                                newCol = startCol + shift;
                                newSpanC = startSpanC - shift;
                            } else if (edgeDir == 1 && allowVertical) {
                                int minShift = Math.max(-startRow, startSpanR - maxSpanR);
                                int maxShift = startSpanR - minSpanR;
                                int shift = Math.min(maxShift, Math.max(minShift, dRows));
                                newRow = startRow + shift;
                                newSpanR = startSpanR - shift;
                            } else if (edgeDir == 2 && allowHorizontal) {
                                newSpanC = Math.max(minSpanC, Math.min(Math.min(maxSpanC, gCols - startCol), startSpanC + dCols));
                            } else if (edgeDir == 3 && allowVertical) {
                                newSpanR = Math.max(minSpanR, Math.min(Math.min(maxSpanR, gRows - startRow), startSpanR + dRows));
                            }
                            if ((newCol != pw.col || newRow != pw.row || newSpanC != pw.spanCols || newSpanR != pw.spanRows)
                                    && !isRectOccupiedByOverlay(pw.page, newCol, newRow, newSpanC, newSpanR, pw.id, false)) {
                                pw.col = newCol;
                                pw.row = newRow;
                                pw.spanCols = newSpanC;
                                pw.spanRows = newSpanR;
                                int[] b = computeOverlayCellBounds(gv, pw.col, pw.row, pw.spanCols, pw.spanRows);
                                FrameLayout.LayoutParams wlp = new FrameLayout.LayoutParams(b[2], b[3]);
                                wlp.leftMargin = b[0];
                                wlp.topMargin = b[1];
                                wrapper.setLayoutParams(wlp);
                                FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(b[2], b[3]);
                                rlp.leftMargin = b[0];
                                rlp.topMargin = b[1];
                                frame.setLayoutParams(rlp);
                                for (int k = 0; k < edgeKnobs.length; k++) {
                                    if (edgeKnobs[k] != null) {
                                        positionResizeKnob(edgeKnobs[k], k, b[0], b[1], b[2], b[3], touchPx);
                                    }
                                }
                                positionWidgetActionBar(actionBar, overlay, b[0], b[1], b[2], b[3], barW, barH, density);
                                pillSpanDone.setText("Done (" + pw.spanCols + "×" + pw.spanRows + ")");
                                frame.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);

                                if (wrapper instanceof WidgetStackHelper.WidgetStackFrame) {
                                    int wDp = Math.max(40, Math.round(b[2] / density));
                                    int hDp = Math.max(40, Math.round(b[3] / density));
                                    updateHostedWidgetViewSizes((WidgetStackHelper.WidgetStackFrame) wrapper, wDp, hDp);
                                }
                            }
                            if (act == MotionEvent.ACTION_UP) {
                                if (hsvHomePages != null) hsvHomePages.setDragBlocked(false);
                                if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(false);
                                updateWidgetPlacement(pw.id, pw.page, pw.col, pw.row, pw.spanCols, pw.spanRows);
                                int pagesBefore = pages.size();
                                if (!LawnchairPrefsHelper.isWidgetOverlapAllowed(MainActivity.this)) {
                                    pushAppsOutOfOverlayRect(pw.page, pw.col, pw.row, pw.spanCols, pw.spanRows);
                                }
                                savePages();
                                for (HomeItemAdapter adapter : pageAdapters) {
                                    adapter.notifyDataSetChanged();
                                }
                                updatePageDots(currentPage);
                                if (pages.size() != pagesBefore) {
                                    scrollToPage(currentPage);
                                }
                            }
                            return true;
                        }
                        return false;
                    }
                });
                edgeKnobs[dir] = knobTarget;
                hostContainer.addView(knobTarget);
            }
        }

        hostContainer.addView(actionBar);
        Log.d("WidgetResize", "attach id=" + pw.id + " mode=" + resizeMode
                + " allowH=" + allowHorizontal + " allowV=" + allowVertical
                + " span=" + pw.spanCols + "x" + pw.spanRows);
        overlay.addView(hostContainer);
        activeWidgetResizeOverlay = hostContainer;
        activeWidgetResizeFrame = frame;
        activeWidgetResizeActionBar = actionBar;
    }

    private void positionResizeKnob(View knob, int dir, int fLeft, int fTop, int fW, int fH, int touchPx) {
        if (knob == null) return;
        int half = touchPx / 2;
        int left;
        int top;
        if (dir == 0) {
            left = fLeft - half;
            top = fTop + (fH / 2) - half;
        } else if (dir == 1) {
            left = fLeft + (fW / 2) - half;
            top = fTop - half;
        } else if (dir == 2) {
            left = fLeft + fW - half;
            top = fTop + (fH / 2) - half;
        } else {
            left = fLeft + (fW / 2) - half;
            top = fTop + fH - half;
        }
        FrameLayout.LayoutParams klp = new FrameLayout.LayoutParams(touchPx, touchPx);
        klp.leftMargin = left;
        klp.topMargin = top;
        knob.setLayoutParams(klp);
    }

    private void positionWidgetActionBar(
            LinearLayout actionBar,
            FrameLayout overlay,
            int widgetLeft,
            int widgetTop,
            int widgetWidth,
            int widgetHeight,
            int barW,
            int barH,
            float density) {
        if (actionBar == null || overlay == null) return;
        int overlayW = Math.max(1, overlay.getWidth());
        int overlayH = Math.max(1, overlay.getHeight());
        int barLeft = Math.max(Math.round(8 * density),
                Math.min(Math.max(Math.round(8 * density), overlayW - barW - Math.round(8 * density)),
                        widgetLeft + (widgetWidth - barW) / 2));
        int barGap = Math.round(14 * density);
        int barTopAbove = widgetTop - barH - barGap;
        int barTopBelow = widgetTop + widgetHeight + barGap;
        int barTop = (barTopAbove >= Math.round(6 * density))
                ? barTopAbove
                : Math.min(Math.max(0, overlayH - barH - Math.round(4 * density)), barTopBelow);
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.leftMargin = barLeft;
        barLp.topMargin = barTop;
        actionBar.setLayoutParams(barLp);
    }

    private TextView createWidgetActionChip(String title, int textColor, float density) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setTextColor(textColor);
        tv.setBackgroundResource(R.drawable.popup_item_bg);
        tv.setPadding(Math.round(10 * density), Math.round(6 * density), Math.round(10 * density), Math.round(6 * density));
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    private void removeWidgetFromPage(int pageIdx, int widgetId) {
        for (PlacedWidget w : getPlacedWidgetsForPage(pageIdx)) {
            if (w.id == widgetId) {
                for (int cid : w.stackIds) {
                    try { appWidgetHost.deleteAppWidgetId(cid); } catch (Exception ignored) {}
                }
                break;
            }
        }
        try {
            appWidgetHost.deleteAppWidgetId(widgetId);
        } catch (Exception ignored) {}
        deleteWidgetById(widgetId);
        renderAllSavedWidgets();
        pruneEmptyTrailingPages();
        savePages();
        refreshAllPages();
        Toast.makeText(this, "Widget removed", Toast.LENGTH_SHORT).show();
    }

    private void enterPageWindowMode() {
        isWindowModeActive = true;
        float density = getResources().getDisplayMetrics().density;
        windowScaleX = 0.94f;
        windowScaleY = 0.94f;

        if (dragBlurOverlay != null) {
            dragBlurOverlay.setVisibility(View.GONE);
        }

        if (hsvDragPageChips != null) {
            hsvDragPageChips.setVisibility(View.GONE);
        }

        for (TextView badge : pageCardBadges) {
            badge.setVisibility(View.GONE);
        }

        applyBackgroundBlur(false);

        for (int i = 0; i < pageContainers.size(); i++) {
            FrameLayout container = pageContainers.get(i);
            boolean isActive = (i == currentPage);
            container.setBackgroundResource(isActive ? R.drawable.drag_card_active_bg : R.drawable.drag_card_inactive_bg);
            float targetScale = isActive ? 0.94f : 0.88f;
            float targetAlpha = isActive ? 1.0f : 0.80f;
            container.setElevation((isActive ? 10f : 2f) * density);
            container.animate()
                    .scaleX(targetScale)
                    .scaleY(targetScale)
                    .alpha(targetAlpha)
                    .setDuration(260)
                    .setInterpolator(new DecelerateInterpolator(1.5f))
                    .start();
        }
    }

    private void updateActivePageWindow(int activeIndex) {
        if (!isWindowModeActive) return;
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < pageContainers.size(); i++) {
            FrameLayout container = pageContainers.get(i);
            boolean isActive = (i == activeIndex);
            container.setBackgroundResource(isActive ? R.drawable.drag_card_active_bg : R.drawable.drag_card_inactive_bg);
            float targetScale = isActive ? 0.94f : 0.88f;
            float targetAlpha = isActive ? 1.0f : 0.80f;
            container.setElevation((isActive ? 10f : 2f) * density);
            container.animate()
                    .scaleX(targetScale)
                    .scaleY(targetScale)
                    .alpha(targetAlpha)
                    .setDuration(260)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .start();
        }
    }

    private void exitPageWindowMode() {
        if (!isWindowModeActive) return;
        isWindowModeActive = false;
        windowScaleX = 1.0f;
        windowScaleY = 1.0f;
        applyBackgroundBlur(false);

        if (dragBlurOverlay != null) {
            dragBlurOverlay.setVisibility(View.GONE);
        }

        if (hsvDragPageChips != null) {
            hsvDragPageChips.setVisibility(View.GONE);
        }

        for (final TextView badge : pageCardBadges) {
            badge.setVisibility(View.GONE);
        }

        for (int i = 0; i < pageContainers.size(); i++) {
            final FrameLayout container = pageContainers.get(i);
            container.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .alpha(1.0f)
                    .setDuration(240)
                    .setInterpolator(new DecelerateInterpolator(1.5f))
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            container.setBackground(null);
                            container.setElevation(0f);
                        }
                    })
                    .start();
        }
    }

    private void applyBackgroundBlur(boolean enable) {
        // Disabled: Pixel Launcher keeps workspace unblurred during icon drag
        if (homeScreen != null) {
            if (Build.VERSION.SDK_INT >= 31) {
                try {
                    Method setRenderEffectMethod = View.class.getMethod("setRenderEffect", Class.forName("android.graphics.RenderEffect"));
                    setRenderEffectMethod.invoke(homeScreen, (Object) null);
                } catch (Throwable ignored) {}
            }
            UiMotion.clearSoftwareBlur();
        }
    }

    private int getLocalX(View v, float rawX, float scaleX) {
        if (v == null) return (int) rawX;
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        float centerX = loc[0] + (v.getWidth() * scaleX) / 2f;
        return (int) ((rawX - centerX) / scaleX + v.getWidth() / 2f);
    }

    private int getLocalY(View v, float rawY, float scaleY) {
        if (v == null) return (int) rawY;
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        float centerY = loc[1] + (v.getHeight() * scaleY) / 2f;
        return (int) ((rawY - centerY) / scaleY + v.getHeight() / 2f);
    }

    private void setupGroupedWidgets(View v) {
        if (v == null) return;
        View widgetWeather = v.findViewById(R.id.widget_weather);
        View btnGeminiAsk = v.findViewById(R.id.btn_gemini_ask);
        View btnGeminiVideo = v.findViewById(R.id.btn_gemini_video);
        View btnGeminiLive = v.findViewById(R.id.btn_gemini_live);
        View widgetBattery = v.findViewById(R.id.widget_battery);

        tvBatteryDeviceName = v.findViewById(R.id.tv_battery_device_name);
        tvBatteryStatus = v.findViewById(R.id.tv_battery_status);
        tvBatteryPct = v.findViewById(R.id.tv_battery_pct);
        ivBatteryBolt = v.findViewById(R.id.iv_battery_bolt);

        if (tvBatteryDeviceName != null) {
            tvBatteryDeviceName.setText(Build.MODEL);
        }

        if (widgetWeather != null) {
            widgetWeather.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    launchWeather();
                }
            });
        }

        if (btnGeminiAsk != null) {
            btnGeminiAsk.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    launchGemini();
                }
            });
        }

        if (btnGeminiVideo != null) {
            btnGeminiVideo.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    launchGeminiVideo();
                }
            });
        }

        if (btnGeminiLive != null) {
            btnGeminiLive.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    launchGeminiLive();
                }
            });
        }

        if (widgetBattery != null) {
            widgetBattery.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    launchBatterySettings();
                }
            });
        }

        registerBatteryMonitor();
    }

    private void registerBatteryMonitor() {
        if (!isBatteryReceiverRegistered) {
            try {
                IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
                Intent batteryStatus = registerReceiver(batteryReceiver, filter);
                if (batteryStatus != null) {
                    batteryReceiver.onReceive(this, batteryStatus);
                }
                isBatteryReceiverRegistered = true;
            } catch (Exception ignored) {}
        }
    }

    private void launchWeather() {
        LiveWeatherController.openPixelWeather(this);
    }

    private static final String GEMINI_PACKAGE = "com.google.android.apps.bard";

    private void launchGemini() {
        PackageManager pm = getPackageManager();
        try {
            Intent geminiIntent = pm.getLaunchIntentForPackage(GEMINI_PACKAGE);
            if (geminiIntent != null) {
                geminiIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(geminiIntent);
                recordAppLaunchForPredictions(GEMINI_PACKAGE);
                return;
            }
        } catch (Throwable ignored) {}

        try {
            Intent q = new Intent(Intent.ACTION_MAIN);
            q.addCategory(Intent.CATEGORY_LAUNCHER);
            q.setPackage(GEMINI_PACKAGE);
            List<ResolveInfo> resolved = pm.queryIntentActivities(q, 0);
            if (resolved != null && !resolved.isEmpty() && resolved.get(0).activityInfo != null) {
                Intent explicit = new Intent(Intent.ACTION_MAIN);
                explicit.addCategory(Intent.CATEGORY_LAUNCHER);
                explicit.setComponent(new ComponentName(
                        resolved.get(0).activityInfo.packageName,
                        resolved.get(0).activityInfo.name));
                explicit.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(explicit);
                recordAppLaunchForPredictions(GEMINI_PACKAGE);
                return;
            }
        } catch (Throwable ignored) {}

        // Gemini app not installed -> open its Play Store page
        openPlayStoreApp(GEMINI_PACKAGE);
    }

    private void openPlayStoreApp(String packageName) {
        if (packageName == null || packageName.isEmpty()) return;
        String encoded = Uri.encode(packageName.trim());
        try {
            Intent market = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + encoded));
            market.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(market);
        } catch (Throwable e) {
            try {
                Intent web = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/apps/details?id=" + encoded));
                web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(web);
            } catch (Throwable ignored) {
                Toast.makeText(this, "Play Store not available", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void launchGeminiVideo() {
        try {
            Intent intent = new Intent(MediaStore.ACTION_VIDEO_CAPTURE);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception ignored) {}
    }

    private void launchGeminiLive() {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_VOICE_SEARCH_HANDS_FREE);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            try {
                Intent fallback = new Intent(Intent.ACTION_VOICE_COMMAND);
                fallback.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(fallback);
            } catch (Exception ignored) {}
        }
    }

    private void launchBatterySettings() {
        try {
            Intent intent = new Intent(Intent.ACTION_POWER_USAGE_SUMMARY);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            try {
                Intent fallback = new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS);
                fallback.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(fallback);
            } catch (Exception ignored) {}
        }
    }

    private void setupSearchPill() {
        setupFallbackSearchPill();
        setupOriginalGoogleSearchWidget();
    }

    private void setupFallbackSearchPill() {
        View searchBar = findViewById(R.id.pixel_search_bar);
        if (searchBar != null) {
            searchBar.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openGoogleWebSearch();
                }
            });
            searchBar.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(final View v) {
                    handleDeferredViewLongClick(new Runnable() {
                        @Override
                        public void run() {
                            startDragSpecialItem(SPECIAL_ITEM_SEARCH_BAR, "Google Search Bar", v);
                        }
                    }, searchBarLongPressRunnable != null, LONG_PRESS_SPECIAL_HOLD_MS);
                    return true;
                }
            });
        }

        View searchContainer = findViewById(R.id.search_bar_container);
        if (searchContainer != null) {
            searchContainer.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(final View v) {
                    handleDeferredViewLongClick(new Runnable() {
                        @Override
                        public void run() {
                            startDragSpecialItem(SPECIAL_ITEM_SEARCH_BAR, "Google Search Bar", v);
                        }
                    }, searchBarLongPressRunnable != null, LONG_PRESS_SPECIAL_HOLD_MS);
                    return true;
                }
            });
        }

        View btnGoogle = findViewById(R.id.btn_google_g);
        if (btnGoogle != null) {
            btnGoogle.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchActiveSearchProviderRoot(false);
                }
            });
        }

        View btnAiMode = findViewById(R.id.btn_ai_mode);
        if (btnAiMode != null) {
            btnAiMode.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    launchGemini();
                }
            });
        }

        View btnMic = findViewById(R.id.btn_voice_search);
        if (btnMic != null) {
            btnMic.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openGoogleVoiceSearch();
                }
            });
        }

        View btnLens = findViewById(R.id.btn_lens);
        if (btnLens != null) {
            btnLens.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openGoogleLens();
                }
            });
        }
    }

    private ComponentName findGoogleSearchWidgetProvider() {
        if (appWidgetManager == null) return null;
        String[] candidates = new String[]{
                "com.google.android.apps.gsa.staticplugins.searchwidget.GoogleSearchWidgetProvider",
                "com.google.android.googlequicksearchbox.SearchWidgetProvider",
                "com.google.android.apps.gsa.staticplugins.searchwidget.PremiumSearchWidgetProvider"
        };
        try {
            List<AppWidgetProviderInfo> providers = appWidgetManager.getInstalledProviders();
            for (String cls : candidates) {
                ComponentName cn = new ComponentName("com.google.android.googlequicksearchbox", cls);
                for (AppWidgetProviderInfo info : providers) {
                    if (info.provider != null && info.provider.equals(cn)) {
                        return cn;
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private AppWidgetHostView obtainGoogleSearchWidgetHostView(
            String prefKeyWidgetId,
            int bindRequestCode,
            boolean promptPermissionIfNeeded) {
        if (appWidgetManager == null || appWidgetHost == null) return null;
        ComponentName selectedProvider = findGoogleSearchWidgetProvider();
        if (selectedProvider == null) {
            Log.d("PixelLauncher", "Google Search Widget provider not found, keeping fallback");
            return null;
        }

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        int widgetId = prefs.getInt(prefKeyWidgetId, AppWidgetManager.INVALID_APPWIDGET_ID);
        AppWidgetProviderInfo widgetInfo = widgetId != AppWidgetManager.INVALID_APPWIDGET_ID
                ? appWidgetManager.getAppWidgetInfo(widgetId)
                : null;

        if (widgetInfo == null) {
            try {
                widgetId = appWidgetHost.allocateAppWidgetId();
                boolean bound = appWidgetManager.bindAppWidgetIdIfAllowed(widgetId, selectedProvider);
                if (!bound) {
                    if (promptPermissionIfNeeded) {
                        Intent bindIntent = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND);
                        bindIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
                        bindIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, selectedProvider);
                        startActivityForResult(bindIntent, bindRequestCode);
                    } else {
                        try { appWidgetHost.deleteAppWidgetId(widgetId); } catch (Exception ignored) {}
                    }
                    return null;
                }
                prefs.edit().putInt(prefKeyWidgetId, widgetId).apply();
                widgetInfo = appWidgetManager.getAppWidgetInfo(widgetId);
            } catch (Exception e) {
                Log.e("PixelLauncher", "Error allocating/binding widget: " + e.getMessage());
                return null;
            }
        }

        if (widgetInfo == null) return null;
        try {
            AppWidgetHostView hostView = appWidgetHost.createView(this, widgetId, widgetInfo);
            hostView.setAppWidget(widgetId, widgetInfo);
            hostView.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER_VERTICAL
            ));
            hostView.setClipToPadding(false);
            return hostView;
        } catch (Exception e) {
            Log.e("PixelLauncher", "Error creating hostView: " + e.getMessage());
            return null;
        }
    }

    private void updateGoogleWidgetSizing(AppWidgetHostView hostView, float sideInsetDp, int minHeightDp, int maxHeightDp) {
        if (hostView == null) return;
        float density = getResources().getDisplayMetrics().density;
        int wDp = Math.max(200, Math.round((getScreenWidth() / density) - sideInsetDp));
        Bundle opts = new Bundle();
        opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wDp);
        opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, wDp);
        opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, minHeightDp);
        opts.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, maxHeightDp);
        hostView.updateAppWidgetSize(opts, wDp, minHeightDp, wDp, maxHeightDp);
    }

    private boolean isDrawerGoogleWidgetEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getBoolean(PREF_KEY_DRAWER_USE_GOOGLE_WIDGET, false);
    }

    private void setDrawerGoogleWidgetEnabled(boolean enabled) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putBoolean(PREF_KEY_DRAWER_USE_GOOGLE_WIDGET, enabled)
                .apply();
        syncDrawerSearchCapsuleMode(enabled);
    }

    private View getActiveDrawerSearchView() {
        if (drawerGoogleWidgetContainer != null
                && drawerGoogleWidgetContainer.getVisibility() == View.VISIBLE) {
            return drawerGoogleWidgetContainer;
        }
        return drawerSearchBar;
    }

    private void syncDrawerSearchCapsuleMode(boolean promptPermissionIfNeeded) {
        boolean useOriginalWidget = isDrawerGoogleWidgetEnabled()
                && UniversalSearchEngine.getActiveSearchProvider(this) == UniversalSearchEngine.PROVIDER_GOOGLE;
        if (!useOriginalWidget || drawerGoogleWidgetContainer == null) {
            if (drawerGoogleWidgetContainer != null) {
                drawerGoogleWidgetContainer.setVisibility(View.GONE);
            }
            if (drawerSearchBar != null) {
                drawerSearchBar.setVisibility(View.VISIBLE);
            }
            return;
        }

        if (drawerSearchWidgetHostView == null) {
            drawerSearchWidgetHostView = obtainGoogleSearchWidgetHostView(
                    PREF_DRAWER_GOOGLE_WIDGET_ID,
                    REQUEST_BIND_DRAWER_APPWIDGET,
                    promptPermissionIfNeeded
            );
        }
        if (drawerSearchWidgetHostView == null) {
            drawerGoogleWidgetContainer.setVisibility(View.GONE);
            if (drawerSearchBar != null) drawerSearchBar.setVisibility(View.VISIBLE);
            return;
        }

        if (drawerSearchWidgetHostView.getParent() instanceof ViewGroup
                && drawerSearchWidgetHostView.getParent() != drawerGoogleWidgetContainer) {
            ((ViewGroup) drawerSearchWidgetHostView.getParent()).removeView(drawerSearchWidgetHostView);
        }
        if (drawerSearchWidgetHostView.getParent() == null) {
            drawerGoogleWidgetContainer.addView(drawerSearchWidgetHostView);
        }
        updateGoogleWidgetSizing(drawerSearchWidgetHostView, 32f, 54, 62);
        hideKeyboard(etDrawerSearch);
        if (etDrawerSearch != null && etDrawerSearch.length() > 0) {
            etDrawerSearch.setText("");
        }
        if (drawerSearchBar != null) {
            drawerSearchBar.setVisibility(View.GONE);
        }
        drawerGoogleWidgetContainer.setVisibility(View.VISIBLE);
        if (drawerController == null || !drawerController.isVisibleOrAnimating()) {
            drawerGoogleWidgetContainer.setTranslationY(0f);
            drawerGoogleWidgetContainer.setScaleX(1f);
            drawerGoogleWidgetContainer.setScaleY(1f);
        }
    }

    private void setupOriginalGoogleSearchWidget() {
        updateSearchBarVisibility();
        final FrameLayout container = findViewById(R.id.search_bar_container);
        if (container == null) return;

        AppWidgetHostView newHostView = obtainGoogleSearchWidgetHostView(
                PREF_GOOGLE_WIDGET_ID,
                REQUEST_BIND_APPWIDGET,
                true
        );
        if (newHostView == null) return;

        if (searchWidgetHostView != null && searchWidgetHostView.getParent() instanceof ViewGroup) {
            ((ViewGroup) searchWidgetHostView.getParent()).removeView(searchWidgetHostView);
        }
        searchWidgetHostView = newHostView;
        searchWidgetHostView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(final View v) {
                final View activeParent = (v.getParent() instanceof View) ? (View) v.getParent() : container;
                handleDeferredViewLongClick(new Runnable() {
                    @Override
                    public void run() {
                        startDragSpecialItem(SPECIAL_ITEM_SEARCH_BAR, "Google Search Bar", activeParent);
                    }
                }, searchBarLongPressRunnable != null, LONG_PRESS_SPECIAL_HOLD_MS);
                return true;
            }
        });

        View fallbackPill = findViewById(R.id.pixel_search_bar);
        if (fallbackPill != null) {
            fallbackPill.setVisibility(View.GONE);
        }
        attachOriginalSearchWidgetToActiveContainer();
        Log.d("PixelLauncher", "Original Google search bar widget attached successfully!");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_BIND_APPWIDGET) {
            if (resultCode == RESULT_OK) {
                int widgetId = data != null ? data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) : -1;
                if (widgetId != -1) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putInt(PREF_GOOGLE_WIDGET_ID, widgetId).apply();
                }
                setupOriginalGoogleSearchWidget();
            }
        } else if (requestCode == REQUEST_BIND_DRAWER_APPWIDGET) {
            if (resultCode == RESULT_OK) {
                int widgetId = data != null ? data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) : -1;
                if (widgetId != -1) {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putInt(PREF_DRAWER_GOOGLE_WIDGET_ID, widgetId).apply();
                }
                syncDrawerSearchCapsuleMode(false);
            } else if (resultCode == RESULT_CANCELED) {
                setDrawerGoogleWidgetEnabled(false);
            }
        } else if (requestCode == REQUEST_LAUNCH_LENS) {
            // Handled via startActivityForResult so LensExportedActivity receives non-empty callingPackage.
        } else if (requestCode == REQUEST_PICK_APPWIDGET) {
            if (resultCode == RESULT_OK) {
                int widgetId = data != null ? data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) : -1;
                if (widgetId != -1) {
                    configureOrAddWidget(widgetId);
                }
            } else if (resultCode == RESULT_CANCELED) {
                if (data != null) {
                    int widgetId = data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1);
                    if (widgetId != -1) {
                        try {
                            appWidgetHost.deleteAppWidgetId(widgetId);
                        } catch (Exception ignored) {}
                    }
                }
            }
        } else if (requestCode == REQUEST_CREATE_APPWIDGET) {
            if (resultCode == RESULT_OK) {
                int widgetId = data != null ? data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) : -1;
                if (widgetId != -1) {
                    completeAddWidget(widgetId);
                }
            } else if (resultCode == RESULT_CANCELED) {
                if (data != null) {
                    int widgetId = data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1);
                    if (widgetId != -1) {
                        try {
                            appWidgetHost.deleteAppWidgetId(widgetId);
                        } catch (Exception ignored) {}
                    }
                }
            }
        } else if (requestCode == REQUEST_BIND_CUSTOM_APPWIDGET) {
            if (resultCode == RESULT_OK) {
                int widgetId = data != null ? data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) : -1;
                if (widgetId != -1) {
                    configureOrAddWidget(widgetId);
                }
            } else if (resultCode == RESULT_CANCELED) {
                if (data != null) {
                    int widgetId = data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1);
                    if (widgetId != -1) {
                        try {
                            appWidgetHost.deleteAppWidgetId(widgetId);
                        } catch (Exception ignored) {}
                    }
                }
            }
        } else if (requestCode == REQUEST_PRIVATE_AUTH) {
            if (resultCode == RESULT_OK) {
                isPrivateVaultUnlocked = true;
                UserHandle pUser = ProfileHelper.findPrivateProfile(this);
                if (pUser != null) {
                    ProfileHelper.requestQuietMode(this, pUser, false);
                }
                refreshPrivateSpaceCardUi(true);
                scheduleInstalledAppsRefresh(false, 80L);
                Toast.makeText(this, "Private space unlocked", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Authentication canceled", Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQUEST_APP_LOCK_AUTH) {
            Runnable cb = pendingAppLockSuccessCallback;
            pendingAppLockSuccessCallback = null;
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
                    currentGridMode = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREF_KEY_GRID_MODE, GRID_MODE_4X5);
                    applyHomeRotationPreference();
                    if (Build.VERSION.SDK_INT < 31) {
                        LauncherTheme.invalidateWallpaperCache();
                    }
                    applySystemTheme(getResources().getConfiguration());
                    applyIconScaleAndLabelSettings();
                    lastAppliedDrawerBottomOrder = null;
                    applyDrawerLayoutOrder();
                    syncSearchBarProviderHint();
                    loadPages();
                    loadDockApps();
                    renderDock();
                    scheduleInstalledAppsRefresh(false, 20L);
                    Toast.makeText(this, "Layout & settings restored!", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, "Invalid backup file", Toast.LENGTH_SHORT).show();
                }
            }
        } else if (requestCode == REQUEST_FEED_GOOGLE_SIGNIN) {
            if (resultCode == RESULT_OK && data != null) {
                String accountName = data.getStringExtra(android.accounts.AccountManager.KEY_ACCOUNT_NAME);
                if (!TextUtils.isEmpty(accountName) && pixelFeedController != null) {
                    pixelFeedController.onGoogleAccountSignedIn(accountName);
                    Toast.makeText(this, "Discover synced with " + accountName, Toast.LENGTH_SHORT).show();
                }
            }
        } else if (requestCode == REQUEST_HOME_SETTINGS) {
            if (data != null) {
                if (data.getBooleanExtra(HomeSettingsActivity.RESULT_BACKUP_RESTORED, false)) {
                    currentGridMode = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREF_KEY_GRID_MODE, GRID_MODE_4X5);
                    loadPages();
                    loadDockApps();
                    setupPagesLayout();
                    refreshAllPages();
                } else if (data.getBooleanExtra(HomeSettingsActivity.RESULT_RELOAD_GRID, false)) {
                    int gm = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREF_KEY_GRID_MODE, GRID_MODE_4X5);
                    if (gm != currentGridMode) {
                        setGridMode(gm);
                    }
                }
                int reqFocus = data.getIntExtra(HomeSettingsActivity.RESULT_SWITCH_FOCUS_MODE, -1);
                if (reqFocus >= 0 && reqFocus != FocusModeHelper.getActiveMode(this)) {
                    switchHomeFocusMode(reqFocus);
                }
                if (data.getBooleanExtra(HomeSettingsActivity.RESULT_CLEAR_HOME, false)) {
                    clearHomeScreenLayout();
                }
            }
            applyAllHomeSettingsFromPrefs();
        }
    }

    private void openGoogleWebSearch() {
        openGoogleWebSearch("");
    }

    private void openGoogleWebSearch(String query) {
        String cleanQuery = query != null ? query.trim() : "";
        int provider = UniversalSearchEngine.getActiveSearchProvider(this);
        if (provider == UniversalSearchEngine.PROVIDER_LOCAL_ONLY) {
            Toast.makeText(this, "On-Device search mode active", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent intent = UniversalSearchEngine.buildWebSearchIntent(provider, cleanQuery);
            startActivity(intent);
        } catch (Exception e) {
            try {
                String url = cleanQuery.isEmpty()
                        ? "https://www.google.com"
                        : "https://www.google.com/search?q=" + Uri.encode(cleanQuery);
                Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                browserIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(browserIntent);
            } catch (Exception ex) {
                Toast.makeText(this, "Could not launch search engine", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void openGoogleApp() {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage("com.google.android.googlequicksearchbox");
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(launch);
                recordAppLaunchForPredictions("com.google.android.googlequicksearchbox");
                return;
            }
        } catch (Exception ignored) {}
        try {
            Intent cmp = new Intent(Intent.ACTION_MAIN);
            cmp.addCategory(Intent.CATEGORY_LAUNCHER);
            cmp.setComponent(new ComponentName("com.google.android.googlequicksearchbox",
                    "com.google.android.googlequicksearchbox.SearchActivity"));
            cmp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(cmp);
            recordAppLaunchForPredictions("com.google.android.googlequicksearchbox");
            return;
        } catch (Exception ignored) {}
        openGoogleWebSearch("");
    }

    private void openGoogleVoiceSearch() {
        String[] actions = new String[]{
                "android.intent.action.VOICE_ASSIST",
                "com.google.android.googlequicksearchbox.action.CLASSIC_GSA_VOICE_SEARCH",
                "android.speech.action.WEB_SEARCH",
                RecognizerIntent.ACTION_RECOGNIZE_SPEECH
        };
        for (String act : actions) {
            try {
                Intent intent = new Intent(act);
                intent.setPackage("com.google.android.googlequicksearchbox");
                if (RecognizerIntent.ACTION_RECOGNIZE_SPEECH.equals(act)) {
                    intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                }
                if (intent.resolveActivity(getPackageManager()) == null) continue;
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                return;
            } catch (Exception ignored) {}
        }
        try {
            Intent generic = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            generic.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            generic.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(generic);
        } catch (Exception ex) {
            Toast.makeText(this, "Google Voice Search not available", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean tryStartLensForResult(Intent intent) {
        if (intent == null || intent.resolveActivity(getPackageManager()) == null) return false;
        try {
            // LensExportedActivity rejects launches whose getCallingPackage() is null (FLAG_ACTIVITY_NEW_TASK).
            startActivityForResult(intent, REQUEST_LAUNCH_LENS);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void openGoogleLens() {
        try {
            Intent deeplink = new Intent(Intent.ACTION_VIEW, Uri.parse("https://search.google/ways-to-search/lens/try"));
            deeplink.setPackage("com.google.android.googlequicksearchbox");
            if (deeplink.resolveActivity(getPackageManager()) != null) {
                deeplink.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(deeplink);
                return;
            }
        } catch (Exception ignored) {}

        Intent lensUri = new Intent(Intent.ACTION_VIEW, Uri.parse("google://lens"));
        lensUri.setPackage("com.google.android.googlequicksearchbox");
        if (tryStartLensForResult(lensUri)) return;

        String[] lensActivities = new String[]{
                "com.google.android.apps.search.lens.LensExportedActivity",
                "com.google.android.apps.lens.MainActivity"
        };
        for (String cls : lensActivities) {
            Intent cmp = new Intent();
            cmp.setComponent(new ComponentName("com.google.android.googlequicksearchbox", cls));
            if (tryStartLensForResult(cmp)) return;
        }

        try {
            Intent intent = getPackageManager().getLaunchIntentForPackage("com.google.ar.lens");
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                return;
            }
        } catch (Exception ignored) {}

        Toast.makeText(this, "Google Lens is not installed", Toast.LENGTH_SHORT).show();
    }

    private void setupDock() {
        dockSlots[0] = findViewById(R.id.dock_slot_0);
        dockSlots[1] = findViewById(R.id.dock_slot_1);
        dockSlots[2] = findViewById(R.id.dock_slot_2);
        dockSlots[3] = findViewById(R.id.dock_slot_3);
        dockSlots[4] = findViewById(R.id.dock_slot_4);

        dockIcons[0] = findViewById(R.id.dock_iv_0);
        dockIcons[1] = findViewById(R.id.dock_iv_1);
        dockIcons[2] = findViewById(R.id.dock_iv_2);
        dockIcons[3] = findViewById(R.id.dock_iv_3);
        dockIcons[4] = findViewById(R.id.dock_iv_4);

        dockDots[0] = findViewById(R.id.dock_dot_0);
        dockDots[1] = findViewById(R.id.dock_dot_1);
        dockDots[2] = findViewById(R.id.dock_dot_2);
        dockDots[3] = findViewById(R.id.dock_dot_3);
        dockDots[4] = findViewById(R.id.dock_dot_4);

        for (int i = 0; i < 5; i++) {
            final int slot = i;
            final ImageView iv = dockIcons[i];
            if (iv == null) continue;

            iv.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    if (event.getAction() == MotionEvent.ACTION_DOWN) {
                        lastTouchRawX = event.getRawX();
                        lastTouchRawY = event.getRawY();
                    }
                    AppInfo activeApp = getEffectiveDockApp(slot);
                    if (activeApp != null) {
                        UiMotion.handleIconPressMotion(v, event);
                    }
                    return false;
                }
            });

            iv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isGestureTapEligible()) return;
                    AppInfo activeApp = getEffectiveDockApp(slot);
                    if (activeApp != null) {
                        launchApp(activeApp, v);
                    } else {
                        Toast.makeText(MainActivity.this, "Drag an app here to place on dock", Toast.LENGTH_SHORT).show();
                    }
                }
            });

            iv.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(final View v) {
                    boolean drawerOpen = (drawerController != null && drawerController.isVisibleOrAnimating());
                    if (drawerOpen || !canStartGestureDragHold()) {
                        return false;
                    }
                    final AppInfo pinnedApp = (slot < dockApps.size()) ? dockApps.get(slot) : null;
                    final AppInfo effectiveApp = getEffectiveDockApp(slot);
                    if (pinnedApp != null) {
                        scheduleDeferredDragHold(new Runnable() {
                            @Override
                            public void run() {
                                if (drawerController == null || !drawerController.isVisibleOrAnimating()) {
                                    startDragDockApp(slot, pinnedApp, v);
                                }
                            }
                        }, LONG_PRESS_ICON_HOLD_MS);
                        return true;
                    } else if (effectiveApp != null) {
                        scheduleDeferredDragHold(new Runnable() {
                            @Override
                            public void run() {
                                showDockOptionsPopup(v, slot, effectiveApp);
                            }
                        }, LONG_PRESS_ICON_HOLD_MS);
                        return true;
                    }
                    return false;
                }
            });
        }

        renderDock();
    }

    private AppInfo getEffectiveDockApp(int slot) {
        if (slot < 0 || slot >= 5) return null;
        AppInfo pinned = (slot < dockApps.size()) ? dockApps.get(slot) : null;
        return pinned != null ? pinned : dockSuggestedApps[slot];
    }

    private void setDockApp(int slot, AppInfo app) {
        while (dockApps.size() <= slot) {
            dockApps.add(null);
        }
        dockApps.set(slot, app);
        saveDockApps();
        renderDock();
    }

    private void renderDock() {
        boolean useThemed = isThemedIconsEnabled();
        boolean showDots = isNotificationDotsEnabled();
        boolean isNight = LauncherTheme.isNightMode(this);
        float density = getResources().getDisplayMetrics().density;

        boolean showDock = LawnchairPrefsHelper.isShowDock(this);
        int dockCount = LawnchairPrefsHelper.getDockIconCount(this);
        boolean dockBg = LawnchairPrefsHelper.isDockBackgroundEnabled(this);
        LinearLayout llDockIcons = findViewById(R.id.dock_icons);
        if (llDockIcons != null) {
            llDockIcons.setVisibility(showDock ? View.VISIBLE : View.GONE);
            llDockIcons.setWeightSum((float) dockCount);
            if (dockBg && showDock) {
                // Pass hostView=null so adaptive ink polarity never tints dock app icon ImageViews
                llDockIcons.setBackground(LauncherTheme.makeSurfaceCardDrawable(
                        this, null, isNight, 24f, LiquidGlassEngine.ROLE_HOME_PILL));
                LiquidGlassEngine.registerWallpaperObserverView(llDockIcons);
                LiquidGlassEngine.attachTouchSpecular(llDockIcons);
                llDockIcons.setPadding(Math.round(6 * density), Math.round(4 * density), Math.round(6 * density), Math.round(4 * density));
            } else {
                llDockIcons.setBackground(null);
                llDockIcons.setPadding(0, 0, 0, 0);
            }
        }
        if (dockSlots[4] != null) {
            dockSlots[4].setVisibility(dockCount >= 5 ? View.VISIBLE : View.GONE);
        }

        // Recompute Smart Dock suggestions for empty slots
        for (int i = 0; i < 5; i++) dockSuggestedApps[i] = null;
        if (isDockSuggestionsEnabled() && !appList.isEmpty()) {
            List<String> excludedPkgs = new ArrayList<>();
            for (int i = 0; i < Math.min(dockCount, dockApps.size()); i++) {
                AppInfo a = dockApps.get(i);
                if (a != null) excludedPkgs.add(a.packageName);
            }
            List<AppInfo> candidates = computeTopApps(12);
            int cIdx = 0;
            for (int i = 0; i < dockCount; i++) {
                AppInfo pinned = (i < dockApps.size()) ? dockApps.get(i) : null;
                if (pinned == null) {
                    while (cIdx < candidates.size()
                            && (excludedPkgs.contains(candidates.get(cIdx).packageName)
                            || FocusModeHelper.isAppDistractingInActiveMode(this, candidates.get(cIdx)))) {
                        cIdx++;
                    }
                    if (cIdx < candidates.size()) {
                        dockSuggestedApps[i] = candidates.get(cIdx);
                        excludedPkgs.add(candidates.get(cIdx).packageName);
                        cIdx++;
                    }
                }
            }
        }

        int dockIconSize = HomeItemAdapter.computeHomeIconSizePx(
                this, getGridColumns(), lastHomeCellHeightPx, isHideHomeLabelsEnabled(), getSavedIconScale());
        int maxDockPx = Math.round(62 * density);
        if (llDockIcons != null && llDockIcons.getHeight() > Math.round(32 * density)) {
            maxDockPx = Math.min(maxDockPx, llDockIcons.getHeight() - Math.round(8 * density));
        }
        dockIconSize = Math.max(Math.round(32 * density), Math.min(maxDockPx, dockIconSize));

        for (int i = 0; i < 5; i++) {
            ImageView iv = dockIcons[i];
            View dot = dockDots[i];
            if (iv == null) continue;
            UiMotion.resetIconScaleImmediate(iv);
            if (iv.getParent() instanceof FrameLayout) {
                View iconBox = (View) iv.getParent();
                ViewGroup.LayoutParams boxLp = iconBox.getLayoutParams();
                if (boxLp != null && (boxLp.width != dockIconSize || boxLp.height != dockIconSize)) {
                    boxLp.width = dockIconSize;
                    boxLp.height = dockIconSize;
                    iconBox.setLayoutParams(boxLp);
                }
            }

            AppInfo pinned = (i < dockApps.size()) ? dockApps.get(i) : null;
            AppInfo app = pinned != null ? pinned : dockSuggestedApps[i];
            boolean isSuggested = (pinned == null && app != null);
            if (app != null) {
                Drawable d = app.getDisplayIcon(useThemed);
                if (d == null) {
                    try {
                        d = getPackageManager().getApplicationIcon(app.packageName);
                    } catch (Exception ignored) {}
                }
                if (d != null) {
                    iv.setImageDrawable(d);
                }
                if (isSuggested) {
                    int accent = LauncherTheme.accentPrimary(this, isNight);
                    iv.setBackground(LauncherTheme.makeRoundedRectDrawable(
                            Color.argb(0x1E, Color.red(accent), Color.green(accent), Color.blue(accent)),
                            Color.argb(0xCC, Color.red(accent), Color.green(accent), Color.blue(accent)),
                            30f * density, 1.5f * density));
                    iv.setPadding(Math.round(3 * density), Math.round(3 * density), Math.round(3 * density), Math.round(3 * density));
                } else {
                    iv.setBackground(null);
                    iv.setPadding(0, 0, 0, 0);
                }
                iv.setAlpha(app.isSuspended ? 0.55f : 1.0f);
                iv.setContentDescription(isSuggested ? ("Suggested: " + app.label) : app.label);

                if (dot != null) {
                    int nCount = (showDots && PixelNotificationListener.isConnected())
                            ? PixelNotificationListener.getNotificationCount(this, app.packageName, app.userHandle)
                            : 0;
                    if (nCount > 0) {
                        GradientDrawable gd = new GradientDrawable();
                        gd.setShape(GradientDrawable.OVAL);
                        gd.setColor(LauncherTheme.notificationDotColor(this, isNight));
                        gd.setStroke(Math.max(1, Math.round(1.5f * density)), isNight ? 0xDD111316 : 0xEEFFFFFF);
                        dot.setBackground(gd);
                        dot.setVisibility(View.VISIBLE);
                    } else {
                        dot.setVisibility(View.GONE);
                    }
                }
            } else {
                iv.setImageDrawable(null);
                iv.setPadding(0, 0, 0, 0);
                iv.setBackgroundResource(R.drawable.page_chip_inactive_bg);
                iv.setAlpha(0.35f);
                iv.setContentDescription("Empty dock slot");
                if (dot != null) dot.setVisibility(View.GONE);
            }
        }
    }

    private void saveDockApps() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray();
            for (int i = 0; i < 5; i++) {
                JSONObject obj = new JSONObject();
                if (i < dockApps.size() && dockApps.get(i) != null) {
                    AppInfo a = dockApps.get(i);
                    obj.put("pkg", a.packageName);
                    obj.put("act", a.activityName);
                    obj.put("label", a.label);
                    obj.put("user", a.userSerial);
                }
                arr.put(obj);
            }
            prefs.edit().putString(KEY_DOCK_JSON, arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void loadDockApps() {
        dockApps.clear();
        for (int i = 0; i < 5; i++) {
            dockApps.add(null);
        }
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String json = prefs.getString(KEY_DOCK_JSON, null);
        Set<String> hiddenPkgs = ProfileHelper.getVaultHiddenPackages(this);
        boolean hasSaved = false;
        if (json != null && !json.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(json);
                for (int i = 0; i < arr.length() && i < 5; i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    String pkg = obj.optString("pkg", null);
                    String act = obj.optString("act", null);
                    if (pkg != null && !pkg.isEmpty()) {
                        if (hiddenPkgs.contains(pkg)) {
                            hasSaved = true;
                            continue;
                        }
                        AppInfo a = findApp(pkg, act);
                        if (a == null) {
                            try {
                                PackageManager pm = getPackageManager();
                                Intent launch = pm.getLaunchIntentForPackage(pkg);
                                if (launch != null) {
                                    String label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
                                    Drawable icon = pm.getApplicationIcon(pkg);
                                    String actName = launch.getComponent() != null ? launch.getComponent().getClassName() : "";
                                    a = new AppInfo(label, pkg, actName, icon);
                                }
                            } catch (Exception ignored) {}
                        }
                        if (a != null && !a.isPrivateProfile) {
                            dockApps.set(i, a);
                            hasSaved = true;
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        if (!hasSaved) {
            AppInfo phone = findAppForIntent(new Intent(Intent.ACTION_DIAL));
            AppInfo msg = findAppForIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING));
            if (msg == null) {
                msg = findAppForIntent(new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")));
            }
            AppInfo browser = findAppForIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")));
            if (browser == null) {
                browser = findAppByPkg("com.android.chrome");
            }
            AppInfo extra = null;
            String[] preferred = new String[]{
                    "app.revanced.android.youtube",
                    "com.google.android.youtube",
                    "com.google.android.gm",
                    "com.whatsapp",
                    "com.android.settings"
            };
            for (String p : preferred) {
                extra = findAppByPkg(p);
                if (extra != null) break;
            }
            AppInfo camera = findAppForIntent(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));

            dockApps.set(0, phone);
            dockApps.set(1, msg);
            dockApps.set(2, browser);
            dockApps.set(3, extra);
            dockApps.set(4, camera);
            saveDockApps();
        }
    }

    private AppInfo findAppForIntent(Intent intent) {
        try {
            PackageManager pm = getPackageManager();
            ResolveInfo ri = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null) {
                String pkg = ri.activityInfo.packageName;
                String act = ri.activityInfo.name;
                AppInfo matched = findApp(pkg, act);
                if (matched != null) return matched;
                String label = ri.loadLabel(pm).toString();
                Drawable icon = ri.loadIcon(pm);
                return new AppInfo(label, pkg, act, icon);
            }
        } catch (Exception ignored) {}
        return null;
    }

    private FloatingGlassPopup showDockOptionsPopup(final View anchor, final int slot, final AppInfo currentApp) {
        LayoutInflater inflater = LayoutInflater.from(this);
        final View popupView = inflater.inflate(R.layout.popup_dock_menu, null);

        final FloatingGlassPopup popupWindow = new FloatingGlassPopup(this, popupView,
                (int) (252 * getResources().getDisplayMetrics().density),
                ViewGroup.LayoutParams.WRAP_CONTENT, true);

        preparePixelPopupWindow(popupWindow, 24f);
        LauncherTheme.applyPopupMenuTheme(this, LauncherTheme.isNightMode(this), popupView);
        bindWorkspaceLensBackdrop(popupView);

        if (currentApp != null) {
            populatePopupNotificationsAndShortcuts(
                    popupView,
                    R.id.dock_popup_notification,
                    R.id.dock_popup_shortcuts,
                    currentApp,
                    anchor,
                    popupWindow);
        }

        TextView tvTitle = popupView.findViewById(R.id.dock_popup_title);
        final boolean isSuggested = (slot < dockApps.size() ? dockApps.get(slot) : null) == null && currentApp != null;
        if (tvTitle != null) {
            tvTitle.setText(currentApp != null
                    ? (isSuggested ? currentApp.label + " (Suggested)" : currentApp.label)
                    : "Empty Slot (" + (slot + 1) + ")");
        }

        // Change App
        popupView.findViewById(R.id.dock_item_change).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                popupWindow.dismiss();
                showAppPickerDialog(slot);
            }
        });

        // Drag to Move
        View vDrag = popupView.findViewById(R.id.dock_item_drag);
        if (currentApp != null) {
            vDrag.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    popupWindow.dismiss();
                    startDragItemInternal(anchor, new LauncherItem(currentApp), -1, -1, false, false);
                }
            });
        } else {
            vDrag.setVisibility(View.GONE);
        }

        // App Info
        View vInfo = popupView.findViewById(R.id.dock_item_info);
        if (currentApp != null) {
            vInfo.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    popupWindow.dismiss();
                    try {
                        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                        intent.setData(Uri.parse("package:" + currentApp.packageName));
                        startActivity(intent);
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, "Could not open app settings", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        } else {
            vInfo.setVisibility(View.GONE);
        }

        // Remove from Dock (or Pin if suggested)
        View vRemove = popupView.findViewById(R.id.dock_item_remove);
        if (currentApp != null) {
            if (isSuggested) {
                TextView tvRemoveLabel = findFirstTextView(vRemove);
                if (tvRemoveLabel != null) tvRemoveLabel.setText("Pin to Dock");
                vRemove.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        popupWindow.dismiss();
                        setDockApp(slot, currentApp);
                        Toast.makeText(MainActivity.this, "Pinned " + currentApp.label + " to Dock", Toast.LENGTH_SHORT).show();
                    }
                });
            } else {
                vRemove.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        popupWindow.dismiss();
                        setDockApp(slot, null);
                        Toast.makeText(MainActivity.this, "Removed " + currentApp.label + " from Dock", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        } else {
            vRemove.setVisibility(View.GONE);
        }

        // Uninstall (only for user-installed / removable apps)
        View vUninstall = popupView.findViewById(R.id.dock_item_uninstall);
        boolean dockCanUninstall = (currentApp != null && isAppUninstallable(currentApp.packageName));
        if (vUninstall != null) {
            if (dockCanUninstall) {
                vUninstall.setVisibility(View.VISIBLE);
                vUninstall.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        popupWindow.dismiss();
                        requestAppUninstall(currentApp);
                    }
                });
            } else {
                vUninstall.setVisibility(View.GONE);
            }
        }

        int[] screenPos = new int[2];
        anchor.getLocationOnScreen(screenPos);
        int density = (int) getResources().getDisplayMetrics().density;
        int popupW = (int) (236 * density);
        int x = screenPos[0] + (anchor.getWidth() / 2) - (popupW / 2);
        x = Math.max(20, Math.min(x, getScreenWidth() - popupW - 20));
        int liftDp = dockCanUninstall ? 255 : 210;
        int y = screenPos[1] - (int) (liftDp * density);
        if (y < 60) {
            y = screenPos[1] - (int) (160 * density);
        }

        popupWindow.showAtLocation(rootLayout, Gravity.NO_GRAVITY, x, y);
        animateAnchoredPopupIn(popupView, anchor, x, y, popupW, popupWindow);
        return popupWindow;
    }

    private void showAppPickerDialog(final int slot) {
        if (appList.isEmpty()) {
            Toast.makeText(this, "Apps are still loading...", Toast.LENGTH_SHORT).show();
            return;
        }

        LayoutInflater inflater = LayoutInflater.from(this);
        View dialogView = inflater.inflate(R.layout.dialog_app_picker, null);

        TextView tvTitle = dialogView.findViewById(R.id.picker_title);
        tvTitle.setText("Choose Dock App (" + (slot + 1) + ")");

        EditText etSearch = dialogView.findViewById(R.id.picker_search);
        GridView gv = dialogView.findViewById(R.id.picker_grid);

        final AppAdapter pickerAdapter = new AppAdapter(this, appList, 50, 11.5f);
        gv.setAdapter(pickerAdapter);

        int width = (int) (320 * getResources().getDisplayMetrics().density);
        int height = (int) (460 * getResources().getDisplayMetrics().density);
        final FloatingGlassPopup pickerPopup = new FloatingGlassPopup(this, dialogView, width, height, true);
        preparePixelPopupWindow(pickerPopup, 28f);
        LauncherTheme.applyPopupMenuTheme(this, LauncherTheme.isNightMode(this), dialogView);
        bindWorkspaceLensBackdrop(dialogView);

        gv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                AppInfo selected = pickerAdapter.getItem(position);
                if (selected != null) {
                    pickerPopup.dismiss();
                    setDockApp(slot, selected);
                    Toast.makeText(MainActivity.this, "Set " + selected.label + " to Dock slot " + (slot + 1), Toast.LENGTH_SHORT).show();
                }
            }
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                pickerAdapter.getFilter().filter(s);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        pickerPopup.showAtLocation(rootLayout, Gravity.CENTER, 0, 0);
        UiMotion.animatePopIn(dialogView, 0.5f, 0.5f, 12f);
    }

    private void setupDrawer() {
        appAdapter = new AppAdapter(this, appList);
        int drawerCols = LawnchairPrefsHelper.getDrawerColumns(this);
        appAdapter.setNumColumns(drawerCols);
        appAdapter.setShowNotificationDots(isNotificationDotsEnabled());
        appAdapter.setIconScale(LawnchairPrefsHelper.getDrawerIconScale(this));
        appAdapter.setLabelScale(LawnchairPrefsHelper.getLabelScale(this));
        appAdapter.setTwoLineLabels(LawnchairPrefsHelper.isShowLongAppNamesEnabled(this));
        appAdapter.setUseThemedIcons(LawnchairPrefsHelper.isThemedDrawerIconsEnabled(this));
        drawerListAdapter = new DrawerListAdapter(this, appAdapter);
        drawerListAdapter.setNumColumns(drawerCols);
        drawerListAdapter.setOnCellInteractionListener(new DrawerListAdapter.OnCellInteractionListener() {
            @Override
            public void onAppClick(View cellView, AppInfo app) {
                if (!isGestureTapEligible()) return;
                View iconView = cellView != null ? cellView.findViewById(R.id.iv_app_icon) : null;
                launchApp(app, iconView != null ? iconView : cellView);
            }

            @Override
            public boolean onAppLongClick(final View cellView, final AppInfo app) {
                if (!canStartGestureDragHold() || app == null) return false;
                scheduleDeferredDragHold(new Runnable() {
                    @Override
                    public void run() {
                        if (drawerController != null && drawerController.isVisibleOrAnimating() && !drawerController.isDragging()) {
                            startDragFromDrawer(cellView, app);
                        }
                    }
                }, LONG_PRESS_DRAWER_HOLD_MS);
                return true;
            }
        });
        lvApps.setAdapter(drawerListAdapter);
        applyRefreshAdaptedScrollPhysics();
        setupDrawerProfileTabUi();
        syncSearchBarProviderHint();
        if (drawerScrollbar != null && lvApps != null) {
            drawerScrollbar.attachToListView(lvApps, drawerListAdapter, appAdapter);
            drawerScrollbar.setVisibility(LawnchairPrefsHelper.isDrawerShowScrollbar(this) ? View.VISIBLE : View.GONE);
            drawerSearchCondenseController = new UiMotion.ScrollCondenseController(
                    drawerSearchBar, 0.90f, 0.85f, isDrawerBottomSearchEnabled() ? 4f : -4f);
            drawerSearchLiveBackdrop = new LiquidGlassEngine.LiveRegionBackdrop(
                    drawerSearchBar,
                    lvApps,
                    null,
                    LauncherTheme.isNightMode(this) ? 0x1E08121E : 0x1CEAF3FC,
                    new LiquidGlassEngine.InkPolarityListener() {
                        @Override
                        public void onPolarityChanged(boolean isLightBackdrop, float luminance01) {
                            if (LauncherTheme.isLiquidGlassIos(MainActivity.this) && drawerSearchBar != null) {
                                LauncherTheme.applyAdaptiveInkPolarity(
                                        MainActivity.this, drawerSearchBar, isLightBackdrop);
                            }
                        }
                    });
            bindDrawerSearchLensBackdrop();
            drawerScrollbar.setOnExternalScrollListener(new AbsListView.OnScrollListener() {
                @Override
                public void onScrollStateChanged(AbsListView view, int scrollState) {
                    if (scrollState == SCROLL_STATE_IDLE && LauncherTheme.isLiquidGlassIos(MainActivity.this)) {
                        LiquidGlassEngine.setHomeMotionState(0.5f, true, lastDrawerOpenFraction, 0f);
                        if (drawerSearchLiveBackdrop != null) {
                            drawerSearchLiveBackdrop.requestCaptureNow(true);
                        }
                    }
                }

                @Override
                public void onScroll(AbsListView view, int firstVisibleItem, int visibleItemCount, int totalItemCount) {
                    if (lvApps == null || !LauncherTheme.isLiquidGlassIos(MainActivity.this)) return;
                    if (appDrawer == null || appDrawer.getVisibility() != View.VISIBLE) return;
                    View firstChild = lvApps.getChildAt(0);
                    int curTop = (firstChild != null) ? firstChild.getTop() : 0;
                    int deltaY = 0;
                    if (firstVisibleItem == lastDrawerScrollFirstPos) {
                        deltaY = curTop - lastDrawerScrollTopPx;
                    } else if (firstVisibleItem > lastDrawerScrollFirstPos) {
                        deltaY = -40;
                    } else {
                        deltaY = 40;
                    }
                    lastDrawerScrollFirstPos = firstVisibleItem;
                    lastDrawerScrollTopPx = curTop;

                    boolean isAtVeryTop = (firstVisibleItem == 0 && curTop >= lvApps.getPaddingTop() - Math.round(10f * getResources().getDisplayMetrics().density));
                    boolean isFocused = etDrawerSearch != null && (etDrawerSearch.hasFocus() || etDrawerSearch.length() > 0);
                    if (drawerSearchCondenseController != null) {
                        if (isAtVeryTop || isFocused) {
                            lastDrawerScrollDyAccum = 0;
                            drawerSearchCondenseController.setCondensed(false);
                        } else {
                            lastDrawerScrollDyAccum = Math.max(-60, Math.min(60, lastDrawerScrollDyAccum + deltaY));
                            if (deltaY < -4) {
                                drawerSearchCondenseController.setCondensed(true);
                            } else if (deltaY > 10 || lastDrawerScrollDyAccum > 24) {
                                drawerSearchCondenseController.setCondensed(false);
                            }
                        }
                    }
                    float scrollTilt = Math.max(-0.55f, Math.min(0.55f, deltaY * 0.015f));
                    int pageCountSafe = Math.max(1, pages.size());
                    float wallOff = pageCountSafe <= 1 ? 0.5f : Math.max(0f, Math.min(1f, currentPage / (float) (pageCountSafe - 1)));
                    LiquidGlassEngine.setHomeMotionState(
                            wallOff, LawnchairPrefsHelper.isWallpaperScrollEnabled(MainActivity.this),
                            lastDrawerOpenFraction, scrollTilt);
                    if (drawerSearchLiveBackdrop != null) {
                        drawerSearchLiveBackdrop.markDirty();
                    }
                }
            });
        }

        if (btnDrawerGemini != null) {
            btnDrawerGemini.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isGestureTapEligible()) return;
                    hideKeyboard(etDrawerSearch);
                    launchGemini();
                }
            });
        }
        if (btnDrawerMic != null) {
            btnDrawerMic.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isGestureTapEligible()) return;
                    hideKeyboard(etDrawerSearch);
                    openGoogleVoiceSearch();
                }
            });
        }
        if (btnDrawerLens != null) {
            btnDrawerLens.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isGestureTapEligible()) return;
                    hideKeyboard(etDrawerSearch);
                    openGoogleLens();
                }
            });
        }
        if (drawerSearchBar != null) {
            drawerSearchBar.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isGestureTapEligible()) return;
                    focusDrawerSearchInput();
                }
            });
        }
        if (ivDrawerSearchIcon != null) {
            ivDrawerSearchIcon.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isGestureTapEligible()) return;
                    hideKeyboard(etDrawerSearch);
                    launchActiveSearchProviderRoot(true);
                }
            });
        }
        syncDrawerSearchCapsuleMode(false);

        etDrawerSearch.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                boolean expanded = hasFocus || (etDrawerSearch != null && etDrawerSearch.length() > 0);
                if (expanded && drawerSearchCondenseController != null) {
                    drawerSearchCondenseController.setCondensed(false);
                }
                animateDrawerSearchBarExpand(expanded);
            }
        });

        etDrawerSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                handleDrawerSearchQueryChanged(s);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        etDrawerSearch.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH
                        || actionId == EditorInfo.IME_ACTION_GO
                        || actionId == EditorInfo.IME_ACTION_DONE) {
                    return submitDrawerSearch();
                }
                return false;
            }
        });

        etDrawerSearch.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (keyCode == KeyEvent.KEYCODE_ENTER && event != null && event.getAction() == KeyEvent.ACTION_DOWN) {
                    return submitDrawerSearch();
                }
                return false;
            }
        });

        if (btnCloseDrawer != null) {
            btnCloseDrawer.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (etDrawerSearch != null && etDrawerSearch.length() > 0) {
                        etDrawerSearch.setText("");
                        focusDrawerSearchInput();
                    } else {
                        closeAppDrawer();
                    }
                }
            });
        }
    }

    private void focusDrawerSearchInput() {
        if (etDrawerSearch == null) return;
        etDrawerSearch.requestFocus();
        if (etDrawerSearch.getText() != null) {
            etDrawerSearch.setSelection(etDrawerSearch.getText().length());
        }
        showKeyboard(etDrawerSearch);
    }

    private void animateDrawerSearchBarExpand(boolean expanded) {
        if (drawerSearchBar == null) return;
        ViewGroup.LayoutParams rawLp = drawerSearchBar.getLayoutParams();
        if (!(rawLp instanceof ViewGroup.MarginLayoutParams)) return;
        final ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) rawLp;
        float density = getResources().getDisplayMetrics().density;
        final int targetMargin = Math.round((expanded ? 10f : 22f) * density);
        final int startMargin = lp.leftMargin;
        if (drawerSearchMarginAnimator != null) {
            drawerSearchMarginAnimator.cancel();
            drawerSearchMarginAnimator = null;
        }
        if (startMargin == targetMargin) return;
        final DisplayRefreshHelper.FramePacer pacer = new DisplayRefreshHelper.FramePacer();
        drawerSearchMarginAnimator = ValueAnimator.ofInt(startMargin, targetMargin);
        drawerSearchMarginAnimator.setDuration(DisplayRefreshHelper.scaleDurationMs(160L));
        drawerSearchMarginAnimator.setInterpolator(new DecelerateInterpolator(1.8f));
        drawerSearchMarginAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                if (drawerSearchBar == null) return;
                if (!pacer.shouldRender(animation)) return;
                int m = (Integer) animation.getAnimatedValue();
                lp.leftMargin = m;
                lp.rightMargin = m;
                lp.setMarginStart(m);
                lp.setMarginEnd(m);
                drawerSearchBar.setLayoutParams(lp);
            }
        });
        drawerSearchMarginAnimator.start();
    }

    private boolean submitDrawerSearch() {
        String q = etDrawerSearch != null ? etDrawerSearch.getText().toString().trim() : "";
        if (q.isEmpty()) return false;
        hideKeyboard(etDrawerSearch);
        UniversalSearchEngine.QuickCommand cmd = UniversalSearchEngine.evaluateQuickCommand(q);
        if (cmd != null) {
            executeQuickCommand(cmd);
            return true;
        }
        List<AppInfo> matches = AppAdapter.rankMatches(appList, q);
        if (!matches.isEmpty()) {
            launchApp(matches.get(0), null);
            return true;
        }
        openGoogleWebSearch(q);
        return true;
    }

    private void handleDrawerSearchQueryChanged(CharSequence s) {
        final int seq = ++drawerSearchSeq;
        if (pendingWebSuggestRunnable != null) {
            mainHandler.removeCallbacks(pendingWebSuggestRunnable);
            pendingWebSuggestRunnable = null;
        }

        String raw = s != null ? s.toString() : "";
        final String trimmed = raw.trim();
        boolean hasQuery = !trimmed.isEmpty();
        lastDrawerSearchQuery = trimmed;

        if (btnDrawerGemini != null) {
            btnDrawerGemini.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isGestureTapEligible()) return;
                    hideKeyboard(etDrawerSearch);
                    launchGemini();
                }
            });
        }
        syncDrawerActionButtonsVisibility(hasQuery);

        boolean focusedOrHasText = hasQuery || (etDrawerSearch != null && etDrawerSearch.hasFocus());
        animateDrawerSearchBarExpand(focusedOrHasText);

        if (!hasQuery) {
            lastDrawerSuggestions.clear();
            if (tvDrawerTypeaheadHint != null) {
                tvDrawerTypeaheadHint.setText("");
                tvDrawerTypeaheadHint.setVisibility(View.GONE);
            }
            if (svDrawerSearchResults != null) {
                svDrawerSearchResults.setVisibility(View.GONE);
            }
            if (lvApps != null) {
                lvApps.setVisibility(View.VISIBLE);
            }
            if (drawerScrollbar != null) {
                drawerScrollbar.setVisibility(LawnchairPrefsHelper.isDrawerShowScrollbar(this) ? View.VISIBLE : View.GONE);
            }
            if (appAdapter != null) {
                appAdapter.filterSync("");
            }
            if (drawerScrollbar != null) {
                drawerScrollbar.notifyListChanged();
            }
            measureAndUpdateDrawerHeaderHeight();
            return;
        }

        if (lvApps != null) lvApps.setVisibility(View.GONE);
        if (drawerScrollbar != null) drawerScrollbar.setVisibility(View.GONE);
        if (svDrawerSearchResults != null) {
            svDrawerSearchResults.setVisibility(View.VISIBLE);
            svDrawerSearchResults.scrollTo(0, 0);
        }

        final List<AppInfo> matches = computeDrawerSearchAppMatches(trimmed);
        if (appAdapter != null) {
            appAdapter.filterSync(trimmed);
        }
        updateDrawerTypeaheadHint(raw, matches);
        renderDrawerSearchResults(trimmed, matches, Collections.<String>emptyList());
        scheduleLiveWebSuggestions(trimmed, seq, matches);
    }

    private List<AppInfo> computeDrawerSearchAppMatches(String query) {
        List<AppInfo> primaryMatches = AppAdapter.rankMatches(appList, query);
        if (!isPrivateVaultUnlocked || privateAppsList.isEmpty()) {
            return primaryMatches;
        }
        List<AppInfo> privMatches = AppAdapter.rankMatches(privateAppsList, query);
        if (privMatches.isEmpty()) {
            return primaryMatches;
        }
        List<AppInfo> merged = new ArrayList<>(primaryMatches);
        Set<String> seen = new HashSet<>();
        for (AppInfo a : merged) {
            if (a != null) seen.add(a.packageName + "/" + a.activityName);
        }
        for (AppInfo p : privMatches) {
            if (p != null && seen.add(p.packageName + "/" + p.activityName)) {
                merged.add(p);
            }
        }
        return merged;
    }

    private void updateDrawerTypeaheadHint(String rawInput, List<AppInfo> matches) {
        if (tvDrawerTypeaheadHint == null) return;
        if (rawInput == null || rawInput.isEmpty() || matches == null || matches.isEmpty()) {
            tvDrawerTypeaheadHint.setText("");
            tvDrawerTypeaheadHint.setVisibility(View.GONE);
            return;
        }
        String label = matches.get(0).label;
        if (label == null || label.length() <= rawInput.length()) {
            tvDrawerTypeaheadHint.setText("");
            tvDrawerTypeaheadHint.setVisibility(View.GONE);
            return;
        }
        if (!label.toLowerCase(Locale.ROOT).startsWith(rawInput.toLowerCase(Locale.ROOT))) {
            tvDrawerTypeaheadHint.setText("");
            tvDrawerTypeaheadHint.setVisibility(View.GONE);
            return;
        }

        boolean isNight = LauncherTheme.isNightMode(this);
        String completion = label.substring(rawInput.length());
        if (Character.isLowerCase(rawInput.charAt(0))) {
            completion = completion.toLowerCase(Locale.getDefault());
        }
        String full = rawInput + completion + " - open";
        SpannableString span = new SpannableString(full);
        int prefixLen = rawInput.length();
        int completionEnd = prefixLen + completion.length();
        span.setSpan(new ForegroundColorSpan(Color.TRANSPARENT), 0, prefixLen, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int hintColor = LauncherTheme.textSecondary(isNight);
        span.setSpan(new ForegroundColorSpan(hintColor), prefixLen, full.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int highlightBg = isNight ? 0x28FFFFFF : 0x1A000000;
        span.setSpan(new BackgroundColorSpan(highlightBg), prefixLen, completionEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        tvDrawerTypeaheadHint.setText(span);
        tvDrawerTypeaheadHint.setVisibility(View.VISIBLE);
    }

    private void scheduleLiveWebSuggestions(final String query, final int seq, final List<AppInfo> matches) {
        if (!LawnchairPrefsHelper.isSearchWebSuggestionsEnabled(this)
                || UniversalSearchEngine.getActiveSearchProvider(this) == UniversalSearchEngine.PROVIDER_LOCAL_ONLY) {
            return;
        }
        pendingWebSuggestRunnable = new Runnable() {
            @Override
            public void run() {
                searchSuggestExecutor.execute(new Runnable() {
                    @Override
                    public void run() {
                        if (seq != drawerSearchSeq) return;
                        final List<String> fetched = fetchGoogleSuggestSync(query);
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (seq != drawerSearchSeq) return;
                                if (svDrawerSearchResults == null || svDrawerSearchResults.getVisibility() != View.VISIBLE) return;
                                lastDrawerSuggestions.clear();
                                lastDrawerSuggestions.addAll(fetched);
                                renderDrawerSearchResults(query, matches, fetched);
                            }
                        });
                    }
                });
            }
        };
        mainHandler.postDelayed(pendingWebSuggestRunnable, 110L);
    }

    private List<String> fetchGoogleSuggestSync(String query) {
        List<String> out = new ArrayList<>();
        HttpURLConnection conn = null;
        try {
            URL url = new URL("https://suggestqueries.google.com/complete/search?client=firefox&q=" + Uri.encode(query));
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(2500);
            conn.setReadTimeout(2500);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            if (conn.getResponseCode() == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line);
                }
                br.close();
                JSONArray root = new JSONArray(sb.toString());
                JSONArray arr = root.optJSONArray(1);
                if (arr != null) {
                    for (int i = 0; i < arr.length() && out.size() < 4; i++) {
                        String s = arr.optString(i, "").trim();
                        if (s.isEmpty()) continue;
                        boolean dup = false;
                        for (String existing : out) {
                            if (existing.equalsIgnoreCase(s)) {
                                dup = true;
                                break;
                            }
                        }
                        if (!dup) out.add(s);
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return out;
    }

    private void renderDrawerSearchResults(final String query, List<AppInfo> matches, List<String> suggestions) {
        if (llDrawerSearchResultsContent == null) return;
        llDrawerSearchResultsContent.removeAllViews();
        if (query == null || query.isEmpty()) return;

        boolean isNight = LauncherTheme.isNightMode(this);
        float density = getResources().getDisplayMetrics().density;
        int primaryText = LauncherTheme.textPrimary(isNight);
        int secondaryIcon = LauncherTheme.iconSecondary(isNight);

        // 0. Private space search shortcut ("private" / "private space")
        String qLower = query.trim().toLowerCase(Locale.getDefault());
        if ("private space".contains(qLower) || qLower.contains("private")) {
            LinearLayout privRow = new LinearLayout(this);
            privRow.setOrientation(LinearLayout.HORIZONTAL);
            privRow.setGravity(Gravity.CENTER_VERTICAL);
            int cardBg = isNight ? 0xFF1F2229 : 0xFFE9EDF5;
            privRow.setBackground(LauncherTheme.makeRoundedRectDrawable(cardBg, Color.TRANSPARENT, 20f * density, 0f));
            privRow.setPadding(Math.round(16 * density), Math.round(12 * density), Math.round(16 * density), Math.round(12 * density));
            LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            prLp.bottomMargin = Math.round(10 * density);
            privRow.setLayoutParams(prLp);

            ImageView lockIv = new ImageView(this);
            int lSz = Math.round(20 * density);
            LinearLayout.LayoutParams liLp = new LinearLayout.LayoutParams(lSz, lSz);
            liLp.setMarginEnd(Math.round(12 * density));
            lockIv.setLayoutParams(liLp);
            lockIv.setImageResource(R.drawable.ic_lock);
            lockIv.setColorFilter(LauncherTheme.accentPrimary(this, isNight));
            privRow.addView(lockIv);

            TextView privTv = new TextView(this);
            privTv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            privTv.setText(isPrivateVaultUnlocked ? "View Private space" : "Unlock Private space");
            privTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            privTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            privTv.setTextColor(primaryText);
            privRow.addView(privTv);

            privRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (etDrawerSearch != null) etDrawerSearch.setText("");
                    hideKeyboard(etDrawerSearch);
                    if (!isPrivateVaultUnlocked) {
                        unlockPrivateSpaceFlow();
                    } else if (lvApps != null) {
                        lvApps.smoothScrollToPosition(Math.max(0, lvApps.getCount() - 1));
                    }
                }
            });
            llDrawerSearchResultsContent.addView(privRow);
        }

        // 0b. Inline Quick Command (Timer / Alarm / Flashlight / Focus Mode)
        UniversalSearchEngine.QuickCommand quickCmd = UniversalSearchEngine.evaluateQuickCommand(query);
        if (quickCmd != null) {
            llDrawerSearchResultsContent.addView(createQuickCommandRow(quickCmd, isNight, density, primaryText));
        }

        // 1. Instant Calculator / Unit Conversion Answer
        final String quickAnswer = UniversalSearchEngine.evaluateQuickAnswer(query);
        if (quickAnswer != null && !quickAnswer.isEmpty()) {
            llDrawerSearchResultsContent.addView(createQuickAnswerRow(query, quickAnswer, isNight, density, primaryText));
        }

        // 2. Matched Apps + Inline App Shortcuts for top match
        if (matches != null && !matches.isEmpty()) {
            int maxApps = Math.min(8, matches.size());
            for (int start = 0; start < maxApps; start += 4) {
                int end = Math.min(start + 4, maxApps);
                llDrawerSearchResultsContent.addView(
                        createSearchMatchedAppsRow(matches, start, end, start == 0, isNight, density, primaryText));
            }
            if (LawnchairPrefsHelper.isSearchShowShortcuts(this)) {
                AppInfo topMatch = matches.get(0);
                if (!isAppLockedByPolicy(topMatch.packageName, topMatch.activityName)) {
                    List<AppShortcutHelper.ShortcutEntry> topShortcuts = AppShortcutHelper.loadAppShortcuts(
                            this, topMatch.packageName, topMatch.userHandle, 3);
                    if (!topShortcuts.isEmpty()) {
                        for (AppShortcutHelper.ShortcutEntry sc : topShortcuts) {
                            llDrawerSearchResultsContent.addView(
                                    createInlineSearchShortcutRow(sc, isNight, density, primaryText));
                        }
                    }
                }
            }
            View appSpacer = new View(this);
            appSpacer.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round(10f * density)));
            llDrawerSearchResultsContent.addView(appSpacer);
        }

        // 3. System Settings Quick Jumps
        if (LawnchairPrefsHelper.isSearchShowSettingsResults(this)) {
            List<UniversalSearchEngine.SettingShortcut> settingMatches = UniversalSearchEngine.findMatchingSettings(query, 3);
            if (!settingMatches.isEmpty()) {
                llDrawerSearchResultsContent.addView(
                        createSearchSectionHeader("Settings", density, primaryText, secondaryIcon, new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                try { startActivity(new Intent(Settings.ACTION_SETTINGS)); } catch (Exception ignored) {}
                            }
                        }));
                for (UniversalSearchEngine.SettingShortcut st : settingMatches) {
                    llDrawerSearchResultsContent.addView(
                            createSettingJumpRow(st, isNight, density, primaryText));
                }
                View sSpacer = new View(this);
                sSpacer.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.round(10f * density)));
                llDrawerSearchResultsContent.addView(sSpacer);
            }
        }

        // 4. Device Contacts Search (when enabled & permitted)
        if (isSearchContactsEnabled()) {
            List<UniversalSearchEngine.ContactMatch> contacts = UniversalSearchEngine.searchContacts(this, query, 3);
            if (!contacts.isEmpty()) {
                llDrawerSearchResultsContent.addView(
                        createSearchSectionHeader("Contacts", density, primaryText, secondaryIcon, null));
                for (UniversalSearchEngine.ContactMatch cm : contacts) {
                    llDrawerSearchResultsContent.addView(
                            createContactMatchRow(cm, isNight, density, primaryText));
                }
                View cSpacer = new View(this);
                cSpacer.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.round(10f * density)));
                llDrawerSearchResultsContent.addView(cSpacer);
            }
        }

        int activeProvider = UniversalSearchEngine.getActiveSearchProvider(this);
        if (activeProvider != UniversalSearchEngine.PROVIDER_LOCAL_ONLY) {
            String searchHeader = UniversalSearchEngine.getSearchProviderLabel(activeProvider) + " search";
            llDrawerSearchResultsContent.addView(
                    createSearchSectionHeader(searchHeader, density, primaryText, secondaryIcon, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            hideKeyboard(etDrawerSearch);
                            openGoogleWebSearch(query);
                        }
                    }));

            List<String> rows = new ArrayList<>();
            if (suggestions != null && !suggestions.isEmpty()) {
                rows.addAll(suggestions);
            } else {
                rows.add(query);
            }
            int totalRows = rows.size();
            for (int i = 0; i < totalRows; i++) {
                llDrawerSearchResultsContent.addView(
                        createSearchSuggestionRow(rows.get(i), i, totalRows, isNight, density, primaryText, secondaryIcon));
            }
        }

        if (LawnchairPrefsHelper.isSearchShowPlayStore(this)) {
            View storeSpacer = new View(this);
            storeSpacer.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round(12f * density)));
            llDrawerSearchResultsContent.addView(storeSpacer);

            llDrawerSearchResultsContent.addView(
                    createSearchSectionHeader("Play Store", density, primaryText, secondaryIcon, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            openPlayStoreSearch(query);
                        }
                    }));
            llDrawerSearchResultsContent.addView(
                    createPlayStoreSearchRow(query, isNight, density, primaryText, secondaryIcon));
        }
    }

    private LinearLayout createSearchMatchedAppsRow(
            List<AppInfo> matches,
            int start,
            int end,
            boolean highlightFirst,
            boolean isNight,
            float density,
            int primaryText) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setWeightSum(4f);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setPadding(0, Math.round(4f * density), 0, Math.round(4f * density));

        LayoutInflater inflater = LayoutInflater.from(this);
        int iconPx = Math.round(54f * density);
        int padH = Math.round(4f * density);
        int padV = Math.round(10f * density);

        for (int i = 0; i < 4; i++) {
            int idx = start + i;
            if (idx >= end) {
                View spacer = new View(this);
                spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                row.addView(spacer);
                continue;
            }
            final AppInfo app = matches.get(idx);
            final View slotView = inflater.inflate(R.layout.item_app_grid, row, false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            slotView.setLayoutParams(lp);
            slotView.setPadding(padH, padV, padH, padV);
            if (highlightFirst && i == 0) {
                int hlFill = isNight ? 0x26FFFFFF : 0x1E000000;
                slotView.setBackground(LauncherTheme.makeRoundedRectDrawable(
                        hlFill, Color.TRANSPARENT, 20f * density, 0));
            }
            bindDrawerGridSlot(slotView, app, iconPx, primaryText, isNight, isNotificationDotsEnabled(), density, true);
            row.addView(slotView);
        }
        return row;
    }

    private void bindDrawerGridSlot(
            final View slotView,
            final AppInfo app,
            int iconPx,
            int primaryText,
            boolean isNight,
            boolean showDots,
            float density,
            final boolean hideKbOnAction) {
        final View flIcon = slotView.findViewById(R.id.fl_icon_container);
        final ImageView iv = slotView.findViewById(R.id.iv_app_icon);
        final View vDot = slotView.findViewById(R.id.v_notification_dot);
        TextView tv = slotView.findViewById(R.id.tv_app_label);
        View sizeTarget = (flIcon != null) ? flIcon : iv;
        if (sizeTarget != null) {
            ViewGroup.LayoutParams ilp = sizeTarget.getLayoutParams();
            if (ilp != null) {
                ilp.width = iconPx;
                ilp.height = iconPx;
                sizeTarget.setLayoutParams(ilp);
            }
            UiMotion.attachIconTouchSpring(slotView, sizeTarget);
        }
        if (iv != null && app.icon != null) {
            iv.setImageDrawable(app.icon);
        }
        if (vDot != null) {
            int nCount = (showDots && PixelNotificationListener.isConnected())
                    ? PixelNotificationListener.getNotificationCount(this, app.packageName, app.userHandle)
                    : 0;
            if (nCount > 0) {
                GradientDrawable gd = new GradientDrawable();
                gd.setShape(GradientDrawable.OVAL);
                gd.setColor(LauncherTheme.notificationDotColor(this, isNight));
                gd.setStroke(Math.max(1, Math.round(1.5f * density)), isNight ? 0xDD181A1C : 0xEEF0F4FA);
                vDot.setBackground(gd);
                vDot.setVisibility(View.VISIBLE);
            } else {
                vDot.setVisibility(View.GONE);
            }
        }
        if (tv != null) {
            tv.setText(app.label);
            tv.setTypeface(LauncherTheme.resolveSystemTypeface(this, false, false, false));
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * LawnchairPrefsHelper.getLabelScale(this));
            tv.setTextColor(primaryText);
            LauncherTheme.applyAdaptiveLabelContrast(this, tv, LauncherTheme.isLiquidGlass(this), isNight);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
        }
        LauncherTheme.syncAppLockBadge(this, flIcon, app.packageName, app.activityName);
        slotView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!isGestureTapEligible()) return;
                if (hideKbOnAction) hideKeyboard(etDrawerSearch);
                launchApp(app, iv != null ? iv : slotView);
            }
        });
        slotView.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (!canStartGestureDragHold()) return false;
                scheduleDeferredDragHold(new Runnable() {
                    @Override
                    public void run() {
                        if (drawerController != null && drawerController.isVisibleOrAnimating() && !drawerController.isDragging()) {
                            if (hideKbOnAction) hideKeyboard(etDrawerSearch);
                            startDragFromDrawer(slotView, app);
                        }
                    }
                }, LONG_PRESS_DRAWER_HOLD_MS);
                return true;
            }
        });
    }

    private LinearLayout createSearchSectionHeader(
            String title,
            float density,
            int primaryText,
            int secondaryIcon,
            View.OnClickListener listener) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(42f * density)));
        header.setPadding(Math.round(8f * density), 0, Math.round(8f * density), 0);
        header.setBackgroundResource(R.drawable.popup_item_bg);
        header.setClickable(true);
        header.setFocusable(true);
        header.setOnClickListener(listener);

        TextView tv = new TextView(this);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tv.setLayoutParams(tlp);
        tv.setText(title);
        tv.setTextColor(primaryText);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        header.addView(tv);

        ImageView chevron = new ImageView(this);
        int cSize = Math.round(18f * density);
        chevron.setLayoutParams(new LinearLayout.LayoutParams(cSize, cSize));
        chevron.setImageResource(R.drawable.ic_arrow_up);
        chevron.setRotation(90f);
        chevron.setColorFilter(secondaryIcon);
        header.addView(chevron);
        return header;
    }

    private LinearLayout createSearchSuggestionRow(
            final String suggestionText,
            int index,
            int totalCount,
            boolean isNight,
            float density,
            int primaryText,
            int secondaryIcon) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(54f * density));
        if (index < totalCount - 1) {
            rowLp.bottomMargin = Math.round(2f * density);
        }
        row.setLayoutParams(rowLp);
        row.setPadding(Math.round(14f * density), 0, Math.round(12f * density), 0);

        float topR = (index == 0) ? 20f * density : 6f * density;
        float botR = (index == totalCount - 1) ? 20f * density : 6f * density;
        if (LauncherTheme.isLiquidGlassIos(this)) {
            row.setBackground(LauncherTheme.makeLiquidGlassIosDrawable(isNight, topR, botR, 1.3f * density, false));
        } else if (LauncherTheme.isLiquidGlass(this)) {
            row.setBackground(LauncherTheme.makeLiquidGlassDrawable(this, isNight, topR, botR, 0.9f * density, false));
            LiquidGlassEngine.attachTouchSpecular(row);
        } else {
            int cardFill = isNight ? 0x22FFFFFF : 0xCCFFFFFF;
            row.setBackground(LauncherTheme.makeSegmentedRowDrawable(cardFill, Color.TRANSPARENT, topR, botR, 0));
        }
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideKeyboard(etDrawerSearch);
                openGoogleWebSearch(suggestionText);
            }
        });

        FrameLayout badge = new FrameLayout(this);
        int badgeSize = Math.round(32f * density);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(badgeSize, badgeSize);
        blp.rightMargin = Math.round(14f * density);
        badge.setLayoutParams(blp);
        badge.setBackground(LauncherTheme.makeRoundedRectDrawable(
                isNight ? 0x2C000000 : 0x12000000, Color.TRANSPARENT, badgeSize * 0.5f, 0));

        ImageView icon = new ImageView(this);
        int iconSize = Math.round(16f * density);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER);
        icon.setLayoutParams(ilp);
        icon.setImageResource(R.drawable.ic_search);
        icon.setColorFilter(secondaryIcon);
        badge.addView(icon);
        row.addView(badge);

        TextView tv = new TextView(this);
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tv.setText(suggestionText);
        tv.setTextColor(primaryText);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(tv);

        ImageView fillBtn = new ImageView(this);
        int fillSize = Math.round(34f * density);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(fillSize, fillSize);
        flp.leftMargin = Math.round(4f * density);
        fillBtn.setLayoutParams(flp);
        int pad = Math.round(8f * density);
        fillBtn.setPadding(pad, pad, pad, pad);
        fillBtn.setImageResource(R.drawable.ic_arrow_up);
        fillBtn.setRotation(-45f);
        fillBtn.setColorFilter(secondaryIcon);
        fillBtn.setBackgroundResource(R.drawable.popup_item_bg);
        fillBtn.setClickable(true);
        fillBtn.setFocusable(true);
        fillBtn.setContentDescription("Fill search query");
        fillBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (etDrawerSearch != null) {
                    etDrawerSearch.setText(suggestionText);
                    etDrawerSearch.setSelection(suggestionText.length());
                }
            }
        });
        row.addView(fillBtn);
        return row;
    }

    private LinearLayout createPlayStoreSearchRow(
            final String query,
            boolean isNight,
            float density,
            int primaryText,
            int secondaryIcon) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(52f * density)));
        row.setPadding(Math.round(14f * density), 0, Math.round(14f * density), 0);
        if (LauncherTheme.isLiquidGlass(this)) {
            row.setBackground(LauncherTheme.makeSurfaceCardDrawable(this, isNight, 20f));
        } else {
            int cardFill = isNight ? 0x22FFFFFF : 0xCCFFFFFF;
            row.setBackground(LauncherTheme.makeSegmentedRowDrawable(
                    cardFill, Color.TRANSPARENT, 20f * density, 20f * density, 0));
        }
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPlayStoreSearch(query);
            }
        });

        FrameLayout badge = new FrameLayout(this);
        int badgeSize = Math.round(32f * density);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(badgeSize, badgeSize);
        blp.rightMargin = Math.round(14f * density);
        badge.setLayoutParams(blp);
        badge.setBackground(LauncherTheme.makeRoundedRectDrawable(
                isNight ? 0x2C000000 : 0x12000000, Color.TRANSPARENT, badgeSize * 0.5f, 0));

        ImageView icon = new ImageView(this);
        int iconSize = Math.round(16f * density);
        icon.setLayoutParams(new FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER));
        icon.setImageResource(R.drawable.ic_search);
        icon.setColorFilter(secondaryIcon);
        badge.addView(icon);
        row.addView(badge);

        TextView tv = new TextView(this);
        tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tv.setText("Search \"" + query + "\" in Play Store");
        tv.setTextColor(primaryText);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(tv);
        return row;
    }

    private void openPlayStoreSearch(String query) {
        hideKeyboard(etDrawerSearch);
        String encoded = Uri.encode(query != null ? query.trim() : "");
        try {
            Intent market = new Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + encoded + "&c=apps"));
            market.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(market);
        } catch (Exception e) {
            try {
                Intent web = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/search?q=" + encoded + "&c=apps"));
                web.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(web);
            } catch (Exception ignored) {
                Toast.makeText(this, "Play Store not available", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void syncDrawerHeaderScroll() {
        updateDrawerGridPadding();
    }

    private void recordAppLaunchForPredictions(String packageName) {
        if (packageName == null || packageName.isEmpty() || getPackageName().equals(packageName)) return;
        try {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            JSONObject obj = new JSONObject(prefs.getString(PREF_KEY_APP_LAUNCH_HISTORY, "{}"));
            JSONObject entry = obj.optJSONObject(packageName);
            if (entry == null) entry = new JSONObject();
            int count = entry.optInt("c", 0) + 1;
            entry.put("c", count);
            entry.put("t", System.currentTimeMillis());
            obj.put(packageName, entry);
            prefs.edit().putString(PREF_KEY_APP_LAUNCH_HISTORY, obj.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void refreshPredictionsAndDockUi() {
        refreshDrawerPredictions();
        renderDock();
    }

    private void refreshDrawerPredictions() {
        if (llDrawerPredictions == null) return;
        llDrawerPredictions.removeAllViews();

        if (!LawnchairPrefsHelper.isDrawerShowSuggestions(this)) {
            if (tvDrawerPredictionsHeader != null) tvDrawerPredictionsHeader.setVisibility(View.GONE);
            if (vDrawerPredictionsDivider != null) vDrawerPredictionsDivider.setVisibility(View.GONE);
            llDrawerPredictions.setVisibility(View.GONE);
            measureAndUpdateDrawerHeaderHeight();
            return;
        }
        llDrawerPredictions.setVisibility(View.VISIBLE);

        List<AppInfo> tabSource = (activeDrawerTab == ProfileHelper.TAB_WORK)
                ? workAppsList
                : (!personalAppsList.isEmpty() ? personalAppsList : appList);
        List<AppInfo> candidates = (tabSource != null && !tabSource.isEmpty())
                ? computeTopApps(4, tabSource)
                : Collections.<AppInfo>emptyList();

        boolean isNight = LauncherTheme.isNightMode(this);
        boolean showSectionHdrs = LawnchairPrefsHelper.isDrawerShowSectionHeaders(this);
        if (tvDrawerPredictionsHeader != null) {
            tvDrawerPredictionsHeader.setVisibility((!candidates.isEmpty() && showSectionHdrs) ? View.VISIBLE : View.GONE);
            tvDrawerPredictionsHeader.setTextColor(LauncherTheme.textSecondary(isNight));
        }
        if (vDrawerPredictionsDivider != null) {
            boolean catsActive = isDrawerCategoriesEnabled() && activeDrawerTab == ProfileHelper.TAB_PERSONAL;
            vDrawerPredictionsDivider.setVisibility((!candidates.isEmpty() && !catsActive) ? View.VISIBLE : View.GONE);
            vDrawerPredictionsDivider.setBackgroundColor(isNight ? 0x16FFFFFF : 0x0E000000);
        }

        if (!candidates.isEmpty()) {
            boolean showDots = isNotificationDotsEnabled();
            float density = getResources().getDisplayMetrics().density;
            int cols = LawnchairPrefsHelper.getDrawerColumns(this);
            int baseDp = cols <= 3 ? 66 : (cols == 4 ? 60 : 54);
            int iconPx = Math.round(baseDp * LawnchairPrefsHelper.getDrawerIconScale(this) * density);
            int padPx = Math.round(4f * density);
            int primaryText = LauncherTheme.textPrimary(isNight);
            LayoutInflater inflater = LayoutInflater.from(this);
            for (final AppInfo app : candidates) {
                final View slotView = inflater.inflate(R.layout.item_app_grid, llDrawerPredictions, false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                slotView.setLayoutParams(lp);
                slotView.setPadding(padPx, padPx, padPx, padPx);
                bindDrawerGridSlot(slotView, app, iconPx, primaryText, isNight, showDots, density, false);
                llDrawerPredictions.addView(slotView);
            }
        }

        measureAndUpdateDrawerHeaderHeight();
        if (llDrawerHeaderOverlay != null) {
            llDrawerHeaderOverlay.post(new Runnable() {
                @Override
                public void run() {
                    measureAndUpdateDrawerHeaderHeight();
                }
            });
        }
    }

    private void launchApp(AppInfo app) {
        launchApp(app, null);
    }

    private void launchApp(final AppInfo app, final View sourceView) {
        if (app == null) return;
        if (launchTransitionView != null && launchTransitionView.isAnimating()) {
            return;
        }
        if (app.isSuspended) {
            Toast.makeText(this, app.label + " is paused", Toast.LENGTH_SHORT).show();
            return;
        }
        if (FocusModeHelper.isAppDistractingInActiveMode(this, app)) {
            int activeMode = FocusModeHelper.getActiveMode(this);
            String modeLabel = FocusModeHelper.getModeLabel(activeMode);
            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle(modeLabel + " Focus Mode Active")
                    .setMessage(app.label + " is muted during " + modeLabel + " Focus to reduce distractions.\n\nStay focused or open briefly?")
                    .setPositiveButton("Stay Focused", null)
                    .setNegativeButton("Open Anyway", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            proceedAfterDistractionCheck(app, sourceView);
                        }
                    })
                    .setNeutralButton("Standard Mode", new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            switchHomeFocusMode(FocusModeHelper.MODE_STANDARD);
                        }
                    })
                    .show();
            return;
        }
        proceedAfterDistractionCheck(app, sourceView);
    }

    private boolean isAppLockedByPolicy(String packageName, String activityName) {
        if (packageName == null || packageName.isEmpty() || getPackageName().equals(packageName)) {
            return false;
        }
        boolean explicitLock = IconPackHelper.isAppLocked(this, packageName, activityName);
        boolean vaultLocked = !isPrivateVaultUnlocked
                && ProfileHelper.getVaultHiddenPackages(this).contains(packageName);
        if (!explicitLock && !vaultLocked) {
            return false;
        }
        if (explicitLock && !vaultLocked
                && LawnchairPrefsHelper.getAppLockRelockMode(this) == LawnchairPrefsHelper.APP_LOCK_RELOCK_SCREEN_OFF
                && sessionUnlockedAppPackages.contains(packageName)) {
            return false;
        }
        return true;
    }

    private void runWithSecurityConfirmation(
            String title,
            String subtitle,
            final Runnable onAuthorized,
            final Runnable onDenied) {
        if (onAuthorized == null) return;
        if (ProfileHelper.hasAnySecurityConfigured(this)) {
            final Runnable wrapped = new Runnable() {
                @Override
                public void run() {
                    pendingAppLockSuccessCallback = null;
                    onAuthorized.run();
                }
            };
            final Runnable wrappedCancel = new Runnable() {
                @Override
                public void run() {
                    pendingAppLockSuccessCallback = null;
                    if (onDenied != null) onDenied.run();
                }
            };
            pendingAppLockSuccessCallback = wrapped;
            ProfileHelper.authenticateBiometricOrCredential(
                    this, title, subtitle, REQUEST_APP_LOCK_AUTH, wrapped, wrappedCancel);
        } else {
            ProfileHelper.showCreateCustomPinDialog(
                    this,
                    "Set Launcher PIN",
                    "Create a 4–8 digit Launcher PIN to protect locked apps and Private space.",
                    onAuthorized,
                    onDenied);
        }
    }

    private void guardLockedPackageAction(
            final String packageName,
            final String activityName,
            String appLabel,
            final Runnable onUnlocked) {
        if (onUnlocked == null) return;
        if (!isAppLockedByPolicy(packageName, activityName)) {
            onUnlocked.run();
            return;
        }
        String label = !TextUtils.isEmpty(appLabel) ? appLabel : "app";
        final Runnable wrappedSuccess = new Runnable() {
            @Override
            public void run() {
                pendingAppLockSuccessCallback = null;
                if (packageName != null && !packageName.isEmpty()) {
                    sessionUnlockedAppPackages.add(packageName);
                }
                onUnlocked.run();
            }
        };
        pendingAppLockSuccessCallback = wrappedSuccess;
        if (!ProfileHelper.hasAnySecurityConfigured(this)) {
            ProfileHelper.showCreateCustomPinDialog(
                    this,
                    "Set Launcher PIN",
                    "Set a 4–8 digit PIN to protect " + label + " before unlocking.",
                    wrappedSuccess,
                    new Runnable() {
                        @Override
                        public void run() {
                            pendingAppLockSuccessCallback = null;
                        }
                    });
            return;
        }
        ProfileHelper.authenticateBiometricOrCredential(
                this,
                "Unlock " + label,
                "Confirm biometric, screen lock, or Launcher PIN to open",
                REQUEST_APP_LOCK_AUTH,
                wrappedSuccess,
                new Runnable() {
                    @Override
                    public void run() {
                        pendingAppLockSuccessCallback = null;
                    }
                });
    }

    private void launchShortcutGuarded(
            final String packageName,
            final String shortcutId,
            final UserHandle userHandle,
            final View anchor,
            final String unavailableMsg) {
        String label = packageName;
        if (packageName != null) {
            for (AppInfo a : allLoadedApps) {
                if (a != null && packageName.equals(a.packageName)) {
                    label = a.label;
                    break;
                }
            }
        }
        guardLockedPackageAction(packageName, "", label, new Runnable() {
            @Override
            public void run() {
                if (!AppShortcutHelper.launchShortcut(MainActivity.this, packageName, shortcutId, userHandle, anchor)) {
                    Toast.makeText(MainActivity.this,
                            !TextUtils.isEmpty(unavailableMsg) ? unavailableMsg : "Shortcut unavailable",
                            Toast.LENGTH_SHORT).show();
                } else if (packageName != null && !packageName.isEmpty()) {
                    recordAppLaunchForPredictions(packageName);
                }
            }
        });
    }

    private void proceedAfterDistractionCheck(final AppInfo app, final View sourceView) {
        guardLockedPackageAction(app.packageName, app.activityName, app.label, new Runnable() {
            @Override
            public void run() {
                performActualAppLaunch(app, sourceView);
            }
        });
    }

    private void performActualAppLaunch(final AppInfo app, final View sourceView) {
        final boolean fromDrawer = (drawerController != null && drawerController.isVisibleOrAnimating());
        pendingDrawerCollapseOnStop = fromDrawer;

        // Work / Private profile apps must launch through LauncherApps.startMainActivity for cross-profile isolation
        if (app.userHandle != null && !ProfileHelper.isPrimaryProfile(app.userHandle)) {
            try {
                LauncherApps la = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
                if (la != null) {
                    Rect sb = UiMotion.measureScreenBounds(sourceView);
                    Bundle b = UiMotion.buildClipRevealBundle(sourceView);
                    la.startMainActivity(new ComponentName(app.packageName, app.activityName), app.userHandle, sb, b);
                    recordAppLaunchForPredictions(app.packageName);
                    refreshPredictionsAndDockUi();
                    return;
                }
            } catch (Exception e) {
                Toast.makeText(this, "Could not open " + app.label, Toast.LENGTH_SHORT).show();
                return;
            }
        }
        final Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        intent.setComponent(new ComponentName(app.packageName, app.activityName));
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);

        Long prevLaunchTime = recentlyLaunchedPackages.get(app.packageName);
        final boolean isWarmLaunch = (prevLaunchTime != null && (SystemClock.uptimeMillis() - prevLaunchTime) < WARM_LAUNCH_WINDOW_MS);

        Rect startBounds = UiMotion.measureScreenBounds(sourceView);
        if (startBounds != null && launchTransitionView != null) {
            View bgTarget = fromDrawer ? appDrawer : homeScreen;
            Drawable baseIcon = app.getDisplayIcon(!fromDrawer && isThemedIconsEnabled());
            Drawable iconDrawable = (baseIcon != null)
                    ? baseIcon
                    : ((sourceView instanceof ImageView) ? ((ImageView) sourceView).getDrawable() : null);
            ComponentName launchComponent = new ComponentName(app.packageName, app.activityName);

            launchTransitionView.playLaunchExpansion(startBounds, launchComponent, iconDrawable, app.splashAccentColor, sourceView, bgTarget, isWarmLaunch, new Runnable() {
                @Override
                public void run() {
                    try {
                        recordAppLaunchForPredictions(app.packageName);
                        UiMotion.launchWithClipReveal(MainActivity.this, intent, sourceView, true);
                        recentlyLaunchedPackages.put(app.packageName, SystemClock.uptimeMillis());
                        mainHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                refreshPredictionsAndDockUi();
                            }
                        }, 460L);
                    } catch (Exception e) {
                        pendingDrawerCollapseOnStop = false;
                        pendingFolderLaunchPopup = null;
                        if (launchTransitionView != null) {
                            launchTransitionView.resetImmediately();
                        }
                        Toast.makeText(MainActivity.this, "Could not open " + app.label, Toast.LENGTH_SHORT).show();
                    }
                }
            });
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (launchTransitionView != null && launchTransitionView.getVisibility() == View.VISIBLE && hasWindowFocus()) {
                        launchTransitionView.resetImmediately();
                        pendingDrawerCollapseOnStop = false;
                    }
                }
            }, 900L);
            return;
        }

        try {
            recordAppLaunchForPredictions(app.packageName);
            UiMotion.launchWithClipReveal(this, intent, sourceView);
            recentlyLaunchedPackages.put(app.packageName, SystemClock.uptimeMillis());
            refreshPredictionsAndDockUi();
        } catch (Exception e) {
            pendingDrawerCollapseOnStop = false;
            pendingFolderLaunchPopup = null;
            Toast.makeText(this, "Could not open " + app.label, Toast.LENGTH_SHORT).show();
        }
    }

    private void registerSafeBroadcastReceiver(BroadcastReceiver receiver, IntentFilter filter, boolean exported) {
        if (receiver == null || filter == null) return;
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                // Context.RECEIVER_EXPORTED = 2, Context.RECEIVER_NOT_EXPORTED = 4 (compileSdk 30)
                Method regMethod = Context.class.getMethod(
                        "registerReceiver", BroadcastReceiver.class, IntentFilter.class, int.class);
                regMethod.invoke(this, receiver, filter, exported ? 2 : 4);
                return;
            } catch (Throwable ignored) {}
        }
        registerReceiver(receiver, filter);
    }

    private void registerPackageListeners() {
        if (!isPackageReceiverRegistered) {
            try {
                IntentFilter filter = new IntentFilter();
                filter.addAction(Intent.ACTION_PACKAGE_ADDED);
                filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
                filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
                filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
                filter.addAction(Intent.ACTION_PACKAGE_FULLY_REMOVED);
                filter.addDataScheme("package");
                registerSafeBroadcastReceiver(packageChangeReceiver, filter, true);
                isPackageReceiverRegistered = true;
            } catch (Throwable t) {
                try {
                    IntentFilter fallback = new IntentFilter();
                    fallback.addAction(Intent.ACTION_PACKAGE_ADDED);
                    fallback.addAction(Intent.ACTION_PACKAGE_REMOVED);
                    fallback.addAction(Intent.ACTION_PACKAGE_CHANGED);
                    fallback.addAction(Intent.ACTION_PACKAGE_REPLACED);
                    fallback.addDataScheme("package");
                    registerReceiver(packageChangeReceiver, fallback);
                    isPackageReceiverRegistered = true;
                } catch (Throwable ignored) {}
            }
        }

        if (!isProfileStateReceiverRegistered) {
            try {
                profileStateReceiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context context, Intent intent) {
                        syncPrivateProfileStateWithSystem(true);
                        scheduleInstalledAppsRefresh(false, 120L);
                    }
                };
                IntentFilter pf = new IntentFilter();
                pf.addAction("android.intent.action.PROFILE_AVAILABLE");
                pf.addAction("android.intent.action.PROFILE_UNAVAILABLE");
                pf.addAction("android.intent.action.MANAGED_PROFILE_AVAILABLE");
                pf.addAction("android.intent.action.MANAGED_PROFILE_UNAVAILABLE");
                pf.addAction("android.intent.action.MANAGED_PROFILE_UNLOCKED");
                registerSafeBroadcastReceiver(profileStateReceiver, pf, true);
                isProfileStateReceiverRegistered = true;
            } catch (Throwable ignored) {}
        }

        if (launcherAppsCallback == null) {
            try {
                launcherAppsService = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
                if (launcherAppsService != null) {
                    launcherAppsCallback = new LauncherApps.Callback() {
                        @Override
                        public void onPackageRemoved(String packageName, UserHandle user) {
                            scheduleInstalledAppsRefresh(false, 160L);
                        }

                        @Override
                        public void onPackageAdded(String packageName, UserHandle user) {
                            if (packageName != null && !packageName.isEmpty()
                                    && ProfileHelper.isPrimaryProfile(user)
                                    && isAutoAddAppsEnabled()
                                    && !pendingAutoAddPackages.contains(packageName)) {
                                pendingAutoAddPackages.add(packageName);
                            }
                            scheduleInstalledAppsRefresh(false, 160L);
                        }

                        @Override
                        public void onPackageChanged(String packageName, UserHandle user) {
                            scheduleInstalledAppsRefresh(false, 160L);
                        }

                        @Override
                        public void onPackagesAvailable(String[] packageNames, UserHandle user, boolean replacing) {
                            scheduleInstalledAppsRefresh(false, 160L);
                        }

                        @Override
                        public void onPackagesUnavailable(String[] packageNames, UserHandle user, boolean replacing) {
                            if (!replacing) {
                                scheduleInstalledAppsRefresh(false, 160L);
                            }
                        }

                        @Override
                        public void onPackagesSuspended(String[] packageNames, UserHandle user) {
                            scheduleInstalledAppsRefresh(false, 160L);
                        }

                        @Override
                        public void onPackagesUnsuspended(String[] packageNames, UserHandle user) {
                            scheduleInstalledAppsRefresh(false, 160L);
                        }
                    };
                    launcherAppsService.registerCallback(launcherAppsCallback, mainHandler);
                }
            } catch (Throwable t) {
                Log.w("PixelLauncher", "LauncherApps callback registration failed: " + t.getMessage());
            }
        }
    }

    private void unregisterPackageListeners() {
        if (pendingAppRefreshRunnable != null) {
            mainHandler.removeCallbacks(pendingAppRefreshRunnable);
            pendingAppRefreshRunnable = null;
        }
        if (privateUnlockPollRunnable != null) {
            mainHandler.removeCallbacks(privateUnlockPollRunnable);
            privateUnlockPollRunnable = null;
        }
        if (isProfileStateReceiverRegistered && profileStateReceiver != null) {
            try {
                unregisterReceiver(profileStateReceiver);
            } catch (Throwable ignored) {}
            isProfileStateReceiverRegistered = false;
        }
        if (isPackageReceiverRegistered) {
            try {
                unregisterReceiver(packageChangeReceiver);
            } catch (Throwable ignored) {}
            isPackageReceiverRegistered = false;
        }
        if (launcherAppsService != null && launcherAppsCallback != null) {
            try {
                launcherAppsService.unregisterCallback(launcherAppsCallback);
            } catch (Throwable ignored) {}
            launcherAppsCallback = null;
        }
    }

    private void scheduleInstalledAppsRefresh(final boolean onlyIfChanged, long delayMs) {
        if (pendingAppRefreshRunnable != null) {
            mainHandler.removeCallbacks(pendingAppRefreshRunnable);
        }
        pendingAppRefreshRunnable = new Runnable() {
            @Override
            public void run() {
                pendingAppRefreshRunnable = null;
                loadInstalledApps(onlyIfChanged);
            }
        };
        mainHandler.postDelayed(pendingAppRefreshRunnable, Math.max(0L, delayMs));
    }

    private void loadInstalledApps(final boolean onlyIfChanged) {
        final int requestSeq = appLoadSeq.incrementAndGet();
        appLoaderExecutor.execute(new Runnable() {
            @Override
            public void run() {
                if (requestSeq != appLoadSeq.get()) return;

                PackageManager pm = getPackageManager();
                LauncherApps la = launcherAppsService;
                if (la == null) {
                    try {
                        la = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
                    } catch (Throwable ignored) {}
                }

                // Collect launchable components from both LauncherApps and PackageManager
                final class CandidateApp {
                    final String pkg;
                    final String act;
                    final String sourceDir;
                    final LauncherActivityInfo laInfo;
                    final ResolveInfo riInfo;
                    final ApplicationInfo appInfo;
                    final UserHandle userHandle;
                    final long userSerial;
                    final boolean isWork;
                    final boolean isPrivate;
                    final boolean isSuspended;

                    CandidateApp(String pkg, String act, String sourceDir,
                                 LauncherActivityInfo laInfo, ResolveInfo riInfo,
                                 ApplicationInfo appInfo,
                                 UserHandle userHandle, long userSerial,
                                 boolean isWork, boolean isPrivate, boolean isSuspended) {
                        this.pkg = pkg;
                        this.act = act;
                        this.sourceDir = sourceDir != null ? sourceDir : "";
                        this.laInfo = laInfo;
                        this.riInfo = riInfo;
                        this.appInfo = appInfo;
                        this.userHandle = userHandle;
                        this.userSerial = userSerial;
                        this.isWork = isWork;
                        this.isPrivate = isPrivate;
                        this.isSuspended = isSuspended;
                    }
                }

                Map<String, CandidateApp> unique = new LinkedHashMap<>();
                String selfPkg = getPackageName();
                UserHandle primaryUser = Process.myUserHandle();
                List<UserHandle> allProfiles = ProfileHelper.getAllProfiles(MainActivity.this);
                UserHandle foundWork = null;

                if (la != null) {
                    for (UserHandle uh : allProfiles) {
                        try {
                            boolean isPrimary = ProfileHelper.isPrimaryProfile(uh);
                            boolean isPriv = ProfileHelper.isPrivateProfile(MainActivity.this, uh);
                            boolean isWork = !isPrimary && !isPriv && ProfileHelper.isWorkProfile(MainActivity.this, uh);
                            if (isWork && foundWork == null) foundWork = uh;
                            long uSerial = ProfileHelper.getUserSerial(MainActivity.this, uh);
                            List<LauncherActivityInfo> laList = la.getActivityList(null, uh);
                            if (laList != null) {
                                for (LauncherActivityInfo info : laList) {
                                    ComponentName cn = info.getComponentName();
                                    if (cn == null) continue;
                                    String pkg = cn.getPackageName();
                                    if (isPrimary && selfPkg.equals(pkg)) continue;
                                    String act = cn.getClassName();
                                    ApplicationInfo ai = info.getApplicationInfo();
                                    String srcDir = (ai != null && ai.sourceDir != null) ? ai.sourceDir : "";
                                    boolean susp = (ai != null && (ai.flags & ApplicationInfo.FLAG_SUSPENDED) != 0);
                                    unique.put(pkg + "/" + act + "|" + uSerial,
                                            new CandidateApp(pkg, act, srcDir, info, null, ai, uh, uSerial, isWork, isPriv, susp));
                                }
                            }
                        } catch (Throwable ignored) {}
                    }
                }

                final long primarySerial = ProfileHelper.getUserSerial(MainActivity.this, primaryUser);
                try {
                    Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
                    mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
                    List<ResolveInfo> activities = pm.queryIntentActivities(mainIntent, 0);
                    if (activities != null) {
                        for (ResolveInfo ri : activities) {
                            if (ri.activityInfo == null) continue;
                            String pkg = ri.activityInfo.packageName;
                            if (selfPkg.equals(pkg)) continue;
                            String act = ri.activityInfo.name;
                            String compKey = pkg + "/" + act + "|" + primarySerial;
                            if (!unique.containsKey(compKey)) {
                                ApplicationInfo ai = ri.activityInfo.applicationInfo;
                                String srcDir = (ai != null && ai.sourceDir != null) ? ai.sourceDir : "";
                                boolean susp = (ai != null && (ai.flags & ApplicationInfo.FLAG_SUSPENDED) != 0);
                                unique.put(compKey, new CandidateApp(pkg, act, srcDir, null, ri, ai, primaryUser, primarySerial, false, false, susp));
                            }
                        }
                    }
                } catch (Throwable ignored) {}

                final int shapeMode = getSavedIconShapeMode();
                final boolean isNightNow = LauncherTheme.isNightMode(MainActivity.this);
                final boolean buildThemedNow = isThemedIconsEnabled();
                final String activePackPkg = IconPackHelper.getActiveIconPackPackage(MainActivity.this);
                final IconPackHelper.LoadedPack activePack = IconPackHelper.loadIconPack(MainActivity.this, activePackPkg);
                final Map<String, IconPackHelper.AppCustomOverride> customOverrides = IconPackHelper.getAllCustomOverrides(MainActivity.this);
                final String customRawSig = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString("pref_app_custom_overrides_json", "");
                List<String> sigKeys = new ArrayList<>(unique.size());
                for (CandidateApp c : unique.values()) {
                    sigKeys.add(c.pkg + "/" + c.act + "|" + c.userSerial + "|" + c.sourceDir + "|" + c.isSuspended + "|" + shapeMode + "|" + isNightNow + "|" + buildThemedNow + "|" + activePackPkg);
                }
                Collections.sort(sigKeys);
                StringBuilder sigBuilder = new StringBuilder(sigKeys.size() * 48 + customRawSig.length() + 16);
                sigBuilder.append(customRawSig).append('\n');
                for (String s : sigKeys) {
                    sigBuilder.append(s).append('\n');
                }
                final String signature = sigBuilder.toString();

                if (onlyIfChanged && hasLoadedInitialWorkspace && signature.equals(loadedAppsSignature)) {
                    return;
                }

                final List<AppInfo> apps = new ArrayList<>(unique.size());
                for (CandidateApp c : unique.values()) {
                    if (requestSeq != appLoadSeq.get()) return;
                    try {
                        String label = null;
                        if (c.laInfo != null) {
                            CharSequence cs = c.laInfo.getLabel();
                            if (cs != null) label = cs.toString();
                        } else if (c.riInfo != null) {
                            CharSequence cs = c.riInfo.loadLabel(pm);
                            if (cs != null) label = cs.toString();
                        }
                        if (label == null || label.isEmpty()) label = c.pkg;

                        IconPackHelper.AppCustomOverride ov = customOverrides.get(IconPackHelper.makeComponentKey(c.pkg, c.act));
                        if (ov != null && !ov.customLabel.isEmpty()) {
                            label = ov.customLabel;
                        }
                        String ovSig = ov != null ? (ov.customIconPack + ":" + ov.customIconDrawable + ":" + ov.customLabel) : "";

                        String cacheKey = c.pkg + "/" + c.act + "|" + c.userSerial + "|" + c.sourceDir + "|" + label
                                + "|" + shapeMode + "|" + LawnchairPrefsHelper.getIconCornerRoundnessPct(MainActivity.this)
                                + "|" + isNightNow + "|" + buildThemedNow + "|" + c.isSuspended + "|" + activePackPkg + "|" + ovSig;
                        AppInfo cached = appInfoCache.get(cacheKey);
                        if (cached != null) {
                            apps.add(cached);
                            continue;
                        }

                        Drawable rawIcon = null;
                        if (c.laInfo != null) {
                            rawIcon = c.laInfo.getBadgedIcon(0);
                        } else if (c.riInfo != null) {
                            rawIcon = c.riInfo.loadIcon(pm);
                        }
                        int splashTint = IconNormalizer.extractSplashTintColor(rawIcon);
                        Drawable normIcon = IconPackHelper.resolvePackOrHybridIcon(
                                MainActivity.this, activePack, c.pkg, c.act, rawIcon, shapeMode, ov);
                        Drawable themedIcon = buildThemedNow
                                ? IconNormalizer.createThemedDrawable(MainActivity.this, rawIcon, shapeMode, isNightNow)
                                : null;
                        AppInfo entry = new AppInfo(label, c.pkg, c.act, normIcon, themedIcon, splashTint,
                                c.userHandle, c.userSerial, c.isWork, c.isPrivate, c.isSuspended);
                        entry.rawSourceIcon = rawIcon;
                        entry.appCategory = ProfileHelper.resolveAppCategory(c.appInfo, c.pkg);
                        appInfoCache.put(cacheKey, entry);
                        apps.add(entry);
                    } catch (Throwable ignored) {}
                }

                Collections.sort(apps);

                final UserHandle finalWorkUser = foundWork;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (requestSeq != appLoadSeq.get()) return;
                        loadedAppsSignature = signature;
                        loadedThemedIconsNight = isNightNow;
                        loadedThemedIconsShape = shapeMode;
                        detectedWorkProfile = finalWorkUser;
                        allLoadedApps.clear();
                        allLoadedApps.addAll(apps);
                        rebuildDrawerProfilePartitions();
                        if (!hasLoadedInitialWorkspace) {
                            hasLoadedInitialWorkspace = true;
                            loadPages();
                            loadDockApps();
                            renderDock();
                            int rasterPx = Math.max(144, Math.round(108f * getResources().getDisplayMetrics().density));
                            java.util.List<AppInfo> warmupApps = new java.util.ArrayList<>(dockApps);
                            if (!pages.isEmpty() && pages.get(0) != null) {
                                for (LauncherItem it : pages.get(0)) {
                                    if (it != null && it.appInfo != null) {
                                        warmupApps.add(it.appInfo);
                                    }
                                }
                            }
                            IconNormalizer.prewarmLaunchLayers(MainActivity.this, warmupApps, rasterPx);
                        } else {
                            reconcileWorkspaceWithApps(apps);
                            processPendingAutoAddApps();
                        }
                    }
                });
            }
        });
    }

    private boolean isPackageStillInstalled(PackageManager pm, String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        try {
            pm.getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static AppInfo findFreshReconcileApp(
            AppInfo oldApp,
            Map<String, AppInfo> byUserComp,
            Map<String, AppInfo> byPersonalComp,
            Map<String, AppInfo> byPersonalPkg,
            Map<String, AppInfo> byAnyComp,
            Map<String, AppInfo> byAnyPkg) {
        if (oldApp == null) return null;
        String compKey = oldApp.packageName + "/" + oldApp.activityName;
        AppInfo exactUser = byUserComp.get(compKey + "|" + oldApp.userSerial);
        if (exactUser != null) return exactUser;
        if (!oldApp.isWorkProfile && !oldApp.isPrivateProfile) {
            AppInfo pComp = byPersonalComp.get(compKey);
            if (pComp != null) return pComp;
            AppInfo pPkg = byPersonalPkg.get(oldApp.packageName);
            if (pPkg != null) return pPkg;
            return null;
        }
        AppInfo aComp = byAnyComp.get(compKey);
        return (aComp != null) ? aComp : byAnyPkg.get(oldApp.packageName);
    }

    private void reconcileWorkspaceWithApps(List<AppInfo> freshApps) {
        if (isDragActive || isWindowModeActive) {
            scheduleInstalledAppsRefresh(false, 400L);
            return;
        }
        Map<String, AppInfo> byUserComp = new HashMap<>(freshApps.size());
        Map<String, AppInfo> byPersonalComp = new HashMap<>(freshApps.size());
        Map<String, AppInfo> byPersonalPkg = new HashMap<>(freshApps.size());
        Map<String, AppInfo> byAnyComp = new HashMap<>(freshApps.size());
        Map<String, AppInfo> byAnyPkg = new HashMap<>(freshApps.size());
        for (AppInfo a : freshApps) {
            String compKey = a.packageName + "/" + a.activityName;
            byUserComp.put(compKey + "|" + a.userSerial, a);
            if (!a.isWorkProfile && !a.isPrivateProfile) {
                byPersonalComp.put(compKey, a);
                if (!byPersonalPkg.containsKey(a.packageName)) {
                    byPersonalPkg.put(a.packageName, a);
                }
            }
            if (!byAnyComp.containsKey(compKey)) {
                byAnyComp.put(compKey, a);
            }
            if (!byAnyPkg.containsKey(a.packageName)) {
                byAnyPkg.put(a.packageName, a);
            }
        }

        PackageManager pm = getPackageManager();
        boolean pagesRemoved = false;
        int prevPageCount = pages.size();

        for (int p = 0; p < pages.size(); p++) {
            List<LauncherItem> page = pages.get(p);
            for (int i = 0; i < page.size(); i++) {
                LauncherItem item = page.get(i);
                if (item == null) continue;
                if (item.type == LauncherItem.TYPE_APP && item.appInfo != null) {
                    AppInfo fresh = findFreshReconcileApp(item.appInfo, byUserComp, byPersonalComp, byPersonalPkg, byAnyComp, byAnyPkg);
                    if (fresh != null) {
                        page.set(i, new LauncherItem(fresh));
                    } else if (!isPackageStillInstalled(pm, item.appInfo.packageName)) {
                        page.set(i, null);
                        pagesRemoved = true;
                    }
                } else if (item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null) {
                    for (int aIdx = item.folderInfo.apps.size() - 1; aIdx >= 0; aIdx--) {
                        AppInfo sub = item.folderInfo.apps.get(aIdx);
                        if (sub == null) continue;
                        AppInfo fresh = findFreshReconcileApp(sub, byUserComp, byPersonalComp, byPersonalPkg, byAnyComp, byAnyPkg);
                        if (fresh != null) {
                            item.folderInfo.apps.set(aIdx, fresh);
                        } else if (!isPackageStillInstalled(pm, sub.packageName)) {
                            item.folderInfo.apps.remove(aIdx);
                            pagesRemoved = true;
                        }
                    }
                }
            }
        }

        cleanupFoldersOnAllPages();
        if (pagesRemoved) {
            pruneEmptyTrailingPages();
            savePages();
        }
        if (pages.size() != prevPageCount) {
            setupPagesLayout();
        } else {
            for (HomeItemAdapter adapter : pageAdapters) {
                adapter.notifyDataSetChanged();
            }
        }

        boolean dockRemoved = false;
        for (int d = 0; d < dockApps.size(); d++) {
            AppInfo dApp = dockApps.get(d);
            if (dApp == null) continue;
            AppInfo fresh = findFreshReconcileApp(dApp, byUserComp, byPersonalComp, byPersonalPkg, byAnyComp, byAnyPkg);
            if (fresh != null) {
                dockApps.set(d, fresh);
            } else if (!isPackageStillInstalled(pm, dApp.packageName)) {
                dockApps.set(d, null);
                dockRemoved = true;
            }
        }
        if (dockRemoved) {
            saveDockApps();
        }
        renderDock();
    }

    private void registerWallpaperColorsListener() {
        if (Build.VERSION.SDK_INT < 27 || wallpaperColorsListener != null) return;
        try {
            WallpaperManager wm = WallpaperManager.getInstance(this);
            if (wm == null) return;
            wallpaperColorsListener = new WallpaperManager.OnColorsChangedListener() {
                @Override
                public void onColorsChanged(WallpaperColors colors, int which) {
                    if ((which & WallpaperManager.FLAG_SYSTEM) == 0) return;
                    DeviceWallpaperHelper.invalidateCache();
                    LauncherTheme.invalidateWallpaperCache();
                    Configuration cfg = getResources().getConfiguration();
                    applySystemTheme(cfg);
                    if (pixelFeedController != null) {
                        pixelFeedController.applyTheme(LauncherTheme.isNightMode(cfg));
                    }
                    if (isThemedIconsEnabled()) {
                        ensureThemedIconsReadyAsync();
                    }
                }
            };
            wm.addOnColorsChangedListener(wallpaperColorsListener, mainHandler);
        } catch (Throwable ignored) {}
    }

    private void ensureThemedIconsReadyAsync() {
        if (!isThemedIconsEnabled()) return;
        final boolean isNight = LauncherTheme.isNightMode(this);
        final int shapeMode = getSavedIconShapeMode();
        final int wallSeed = LauncherTheme.getApi30WallpaperSeed(this);
        final boolean paramsChanged = (loadedThemedIconsNight != isNight
                || loadedThemedIconsShape != shapeMode
                || loadedThemedIconsSeed != wallSeed);

        // Collect priority home & dock apps first so visible icons update in a single fast pass (<30ms)
        final List<AppInfo> priority = new ArrayList<>();
        final Set<AppInfo> seen = new HashSet<>();
        for (AppInfo d : dockApps) {
            if (d != null && (paramsChanged || d.themedIcon == null) && seen.add(d)) priority.add(d);
        }
        for (AppInfo ds : dockSuggestedApps) {
            if (ds != null && (paramsChanged || ds.themedIcon == null) && seen.add(ds)) priority.add(ds);
        }
        for (List<LauncherItem> page : pages) {
            if (page == null) continue;
            for (LauncherItem item : page) {
                if (item == null) continue;
                if (item.type == LauncherItem.TYPE_APP && item.appInfo != null) {
                    if ((paramsChanged || item.appInfo.themedIcon == null) && seen.add(item.appInfo)) {
                        priority.add(item.appInfo);
                    }
                } else if (item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null) {
                    for (AppInfo sub : item.folderInfo.apps) {
                        if (sub != null && (paramsChanged || sub.themedIcon == null) && seen.add(sub)) {
                            priority.add(sub);
                        }
                    }
                }
            }
        }
        final List<AppInfo> remaining = new ArrayList<>();
        for (AppInfo a : allLoadedApps) {
            if (a != null && (paramsChanged || a.themedIcon == null) && seen.add(a)) {
                remaining.add(a);
            }
        }

        if (priority.isEmpty() && remaining.isEmpty()) return;
        final int seq = themedBuildSeq.incrementAndGet();
        themedIconExecutor.execute(new Runnable() {
            @Override
            public void run() {
                buildThemedBatch(priority, isNight, shapeMode, seq);
                if (seq != themedBuildSeq.get()) return;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (seq != themedBuildSeq.get()) return;
                        loadedThemedIconsNight = isNight;
                        loadedThemedIconsShape = shapeMode;
                        loadedThemedIconsSeed = wallSeed;
                        invalidateAllHomeFolderCaches();
                        for (HomeItemAdapter a : pageAdapters) a.notifyDataSetChanged();
                        renderDock();
                        rebuildDrawerFoldersBar();
                    }
                });
                if (!remaining.isEmpty()) {
                    buildThemedBatch(remaining, isNight, shapeMode, seq);
                    if (seq != themedBuildSeq.get()) return;
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (seq != themedBuildSeq.get()) return;
                            invalidateAllHomeFolderCaches();
                            renderDock();
                            rebuildDrawerFoldersBar();
                        }
                    });
                }
            }
        });
    }

    private void buildThemedBatch(List<AppInfo> list, boolean isNight, int shapeMode, int seq) {
        PackageManager pm = getPackageManager();
        for (AppInfo a : list) {
            if (seq != themedBuildSeq.get()) return;
            if (a == null) continue;
            try {
                Drawable raw = a.rawSourceIcon;
                if (raw == null && !a.packageName.isEmpty()) {
                    if (!a.activityName.isEmpty()) {
                        try {
                            raw = pm.getActivityIcon(new ComponentName(a.packageName, a.activityName));
                        } catch (Throwable ignored) {}
                    }
                    if (raw == null) {
                        try {
                            raw = pm.getApplicationIcon(a.packageName);
                        } catch (Throwable ignored) {}
                    }
                    a.rawSourceIcon = raw;
                }
                if (raw != null) {
                    a.themedIcon = IconNormalizer.createThemedDrawable(MainActivity.this, raw, shapeMode, isNight);
                }
            } catch (Throwable ignored) {}
        }
    }

    private void invalidateAllHomeFolderCaches() {
        for (List<LauncherItem> page : pages) {
            if (page == null) continue;
            for (LauncherItem item : page) {
                if (item != null && item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null) {
                    item.folderInfo.invalidateIconCache();
                }
            }
        }
    }

    private void openAppDrawer() {
        refreshDrawerPredictions();
        if (drawerController != null) {
            drawerController.open();
        }
    }

    private void closeAppDrawer() {
        if (drawerController != null) {
            drawerController.close();
        }
    }

    private void showKeyboard(View view) {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void hideKeyboard(View view) {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.hasCategory(Intent.CATEGORY_HOME)) {
            boolean wasAnyOverlay = activeWidgetResizeOverlay != null
                    || isDiscoverFeedOpen
                    || isCustomizationPanelShown()
                    || (drawerController != null && drawerController.isVisibleOrAnimating());
            if (activeWidgetResizeOverlay != null) {
                exitWidgetResizeMode();
            }
            if (isDiscoverFeedOpen) {
                closeDiscoverFeed();
            }
            if (isCustomizationPanelShown()) {
                hideCustomizationPanel();
            }
            if (drawerController != null && drawerController.isVisibleOrAnimating()) {
                closeAppDrawer();
            }
            if (currentPage > 0) {
                scrollToPage(0);
            } else if (!wasAnyOverlay) {
                int homeBtnAction = LawnchairPrefsHelper.getHomeButtonAction(this);
                if (homeBtnAction == LawnchairPrefsHelper.HOME_BTN_SEARCH_ON_HOME) {
                    executeGestureAction(GESTURE_ACTION_OPEN_SEARCH);
                } else if (homeBtnAction == LawnchairPrefsHelper.HOME_BTN_DRAWER_ON_HOME) {
                    executeGestureAction(GESTURE_ACTION_APP_DRAWER);
                }
            }
            if (hasLoadedInitialWorkspace) {
                refreshPredictionsAndDockUi();
            }
        }
    }

    private void registerPredictiveBackCallback() {
        if (Build.VERSION.SDK_INT < 33 || onBackInvokedCallbackProxy != null) return;
        try {
            Class<?> dispatcherCls = Class.forName("android.window.OnBackInvokedDispatcher");
            Class<?> callbackCls = Class.forName("android.window.OnBackInvokedCallback");
            Method getDispatcher = Activity.class.getMethod("getOnBackInvokedDispatcher");
            Object dispatcher = getDispatcher.invoke(this);
            if (dispatcher == null) return;

            final Object proxy = Proxy.newProxyInstance(
                    callbackCls.getClassLoader(),
                    new Class<?>[]{callbackCls},
                    new InvocationHandler() {
                        @Override
                        public Object invoke(Object p, Method method, Object[] args) {
                            String name = method.getName();
                            if ("onBackInvoked".equals(name)) {
                                if (Looper.myLooper() == Looper.getMainLooper()) {
                                    handleBackNavigation();
                                } else {
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            handleBackNavigation();
                                        }
                                    });
                                }
                                return null;
                            }
                            if ("equals".equals(name)) {
                                return p == (args != null && args.length > 0 ? args[0] : null);
                            }
                            if ("hashCode".equals(name)) {
                                return System.identityHashCode(p);
                            }
                            if ("toString".equals(name)) {
                                return "LWLauncherBackCallback";
                            }
                            return null;
                        }
                    }
            );
            Method registerMethod = dispatcherCls.getMethod("registerOnBackInvokedCallback", int.class, callbackCls);
            registerMethod.invoke(dispatcher, 0, proxy);
            onBackInvokedCallbackProxy = proxy;
        } catch (Throwable t) {
            Log.w("PixelLauncher", "Failed to register OnBackInvokedCallback: " + t.getMessage());
        }
    }

    private void unregisterPredictiveBackCallback() {
        if (Build.VERSION.SDK_INT < 33 || onBackInvokedCallbackProxy == null) return;
        try {
            Class<?> dispatcherCls = Class.forName("android.window.OnBackInvokedDispatcher");
            Class<?> callbackCls = Class.forName("android.window.OnBackInvokedCallback");
            Method getDispatcher = Activity.class.getMethod("getOnBackInvokedDispatcher");
            Object dispatcher = getDispatcher.invoke(this);
            if (dispatcher != null) {
                Method unregisterMethod = dispatcherCls.getMethod("unregisterOnBackInvokedCallback", callbackCls);
                unregisterMethod.invoke(dispatcher, onBackInvokedCallbackProxy);
            }
        } catch (Throwable ignored) {}
        onBackInvokedCallbackProxy = null;
    }

    private void handleBackNavigation() {
        if (isDragActive) {
            if (!dragMoved) {
                cancelUnmovedDrag();
            } else {
                endDrag(dragStartX, dragStartY);
            }
            return;
        }
        if (activeWidgetResizeOverlay != null) {
            exitWidgetResizeMode();
            return;
        }
        if (isDiscoverFeedOpen) {
            closeDiscoverFeed();
            return;
        }
        if (isCustomizationPanelShown()) {
            hideCustomizationPanel();
            return;
        }
        if (drawerController != null && drawerController.isVisibleOrAnimating()) {
            if (etDrawerSearch != null && (etDrawerSearch.length() > 0 || etDrawerSearch.hasFocus())) {
                hideKeyboard(etDrawerSearch);
                etDrawerSearch.clearFocus();
                if (etDrawerSearch.length() > 0) {
                    etDrawerSearch.setText("");
                }
                return;
            }
            closeAppDrawer();
            return;
        }
        if (currentPage > 0) {
            scrollToPage(0);
            if (homeScreen != null) {
                UiMotion.animateReturnOvershoot(homeScreen);
            }
        }
    }

    @Override
    public void onBackPressed() {
        handleBackNavigation();
    }

    private void applySystemTheme(Configuration config) {
        LauncherTheme.invalidateSystemFontCache();
        boolean isNight = LauncherTheme.isNightMode(config);
        LauncherTheme.applyAppDrawerTheme(
                this,
                isNight,
                appDrawer,
                drawerDragHandle,
                drawerSearchBar,
                ivDrawerSearchIcon,
                etDrawerSearch,
                btnCloseDrawer,
                drawerScrollbar
        );
        LauncherTheme.applyHomeFallbackSearchTheme(this, isNight, findViewById(R.id.pixel_search_bar));
        LauncherTheme.applyCustomizationPanelTheme(this, isNight, panelCustomizationCard);
        refreshLongPressGlassBlur();
        boolean isPixelClean = LauncherTheme.getActiveSurfaceStyle(this) == LauncherTheme.SURFACE_PIXEL_CLEAN;
        if (isPixelClean) {
            int mono = isNight ? 0xFFE3E3E3 : 0xFF444746;
            if (btnDrawerGemini != null) btnDrawerGemini.setColorFilter(mono);
            if (btnDrawerMic != null) btnDrawerMic.setColorFilter(mono);
            if (btnDrawerLens != null) btnDrawerLens.setColorFilter(mono);
        } else {
            if (btnDrawerGemini != null) btnDrawerGemini.setColorFilter(LauncherTheme.iconSecondary(isNight));
            if (btnDrawerMic != null) btnDrawerMic.clearColorFilter();
            if (btnDrawerLens != null) btnDrawerLens.clearColorFilter();
        }
        if (drawerSearchOverlayHeader != null) {
            drawerSearchOverlayHeader.setBackground(
                    LauncherTheme.makeDrawerHeaderScrimDrawable(this, isNight, isDrawerBottomSearchEnabled()));
        }
        if (lvApps != null) {
            int curStyle = LauncherTheme.getActiveSurfaceStyle(this);
            boolean isPixelBlur = (curStyle == LauncherTheme.SURFACE_LIQUID_GLASS);
            boolean isIosGlass = (curStyle == LauncherTheme.SURFACE_LIQUID_GLASS_IOS);
            lvApps.setVerticalFadingEdgeEnabled(isPixelBlur || isIosGlass);
            if (isPixelBlur) {
                float density = getResources().getDisplayMetrics().density;
                lvApps.setFadingEdgeLength(Math.round(118f * density));
            } else if (isIosGlass) {
                float density = getResources().getDisplayMetrics().density;
                lvApps.setFadingEdgeLength(Math.round(14f * density));
            }
        }
        LiquidGlassEngine.ensureWallpaperLoadedAsync(this);
        if (drawerSearchBar != null && LauncherTheme.isLiquidGlassIos(this) && drawerSearchLiveBackdrop != null) {
            drawerSearchLiveBackdrop.detach();
            drawerSearchLiveBackdrop = new LiquidGlassEngine.LiveRegionBackdrop(
                    drawerSearchBar,
                    lvApps,
                    null,
                    isNight ? 0x1E08121E : 0x1CEAF3FC,
                    new LiquidGlassEngine.InkPolarityListener() {
                        @Override
                        public void onPolarityChanged(boolean isLightBackdrop, float luminance01) {
                            if (LauncherTheme.isLiquidGlassIos(MainActivity.this) && drawerSearchBar != null) {
                                LauncherTheme.applyAdaptiveInkPolarity(
                                        MainActivity.this, drawerSearchBar, isLightBackdrop);
                            }
                        }
                    });
            bindDrawerSearchLensBackdrop();
        }
        if (drawerSearchCondenseController != null) {
            drawerSearchCondenseController.resetImmediate();
        }
        if (tvDrawerPredictionsHeader != null) tvDrawerPredictionsHeader.setTextColor(LauncherTheme.textSecondary(isNight));
        if (tvDrawerAllAppsHeader != null) tvDrawerAllAppsHeader.setTextColor(LauncherTheme.textPrimary(isNight));
        if (llDrawerPredictions != null) {
            int predColor = LauncherTheme.textPrimary(isNight);
            for (int i = 0; i < llDrawerPredictions.getChildCount(); i++) {
                View slot = llDrawerPredictions.getChildAt(i);
                TextView tv = slot != null ? (TextView) slot.findViewById(R.id.tv_app_label) : null;
                if (tv != null) tv.setTextColor(predColor);
            }
        }
        if (svDrawerSearchResults != null
                && svDrawerSearchResults.getVisibility() == View.VISIBLE
                && !lastDrawerSearchQuery.isEmpty()) {
            List<AppInfo> matches = computeDrawerSearchAppMatches(lastDrawerSearchQuery);
            String raw = etDrawerSearch != null && etDrawerSearch.getText() != null
                    ? etDrawerSearch.getText().toString()
                    : lastDrawerSearchQuery;
            updateDrawerTypeaheadHint(raw, matches);
            renderDrawerSearchResults(lastDrawerSearchQuery, matches, lastDrawerSuggestions);
        }
        if (appAdapter != null) {
            appAdapter.notifyDataSetChanged();
        }
        if (drawerBackdropScrim != null && drawerBackdropScrim.getVisibility() == View.VISIBLE) {
            drawerBackdropScrim.setBackgroundColor(LauncherTheme.drawerBackdropScrimColor(this, isNight));
        }
        if (vDrawerPredictionsDivider != null) {
            vDrawerPredictionsDivider.setBackgroundColor(isNight ? 0x16FFFFFF : 0x0E000000);
        }
        themePrivateSpaceCard(isNight);
        LauncherTheme.applySystemFontToViewTree(this, rootLayout);
        if (pixelFeedController != null) {
            pixelFeedController.applyTheme(isNight);
        }
        rebuildDrawerCategoriesBar();
        rebuildDrawerFoldersBar();
        syncSearchBarProviderHint();
        applyHomeStatusBarSettings();
        LauncherTheme.updateSystemBarsForDrawer(getWindow(), isNight, isDrawerVisiblyOpenForBars);
    }

    private void applyHomeStatusBarSettings() {
        Window win = getWindow();
        if (win == null) return;
        boolean showSb = LawnchairPrefsHelper.isShowStatusBar(this);
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                android.view.WindowInsetsController wic = win.getDecorView().getWindowInsetsController();
                if (wic != null) {
                    if (showSb) {
                        wic.show(android.view.WindowInsets.Type.statusBars());
                    } else {
                        wic.hide(android.view.WindowInsets.Type.statusBars());
                        wic.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (showSb) {
            win.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        } else {
            win.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
        LauncherTheme.updateSystemBarsForDrawer(win, LauncherTheme.isNightMode(this), isDrawerVisiblyOpenForBars);
    }

    private void clearHomeScreenLayout() {
        pages.clear();
        pages.add(createEmptyPage());
        dockApps.clear();
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().remove(KEY_PAGE_WIDGETS_JSON).apply();
        currentPage = 0;
        if (hsvHomePages != null) hsvHomePages.scrollTo(0, 0);
        savePages();
        saveDockApps();
        setupPagesLayout();
        renderDock();
        Toast.makeText(this, "Home screen cleared", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        LauncherTheme.invalidateSystemFontCache();
        applySystemTheme(newConfig);
        if (pixelFeedController != null) {
            pixelFeedController.applyTheme(LauncherTheme.isNightMode(newConfig));
        }
        if (hasLoadedInitialWorkspace) {
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    setupPagesLayout();
                    if (isDiscoverFeedOpen && pixelFeedOverlay != null) {
                        pixelFeedOverlay.setTranslationX(0f);
                    } else if (pixelFeedOverlay != null) {
                        pixelFeedOverlay.setTranslationX(-getScreenWidth());
                    }
                }
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppUpdater.setForegroundActivity(this);
        AppUpdater.maybeResumePendingInstall(this);
        pendingDrawerCollapseOnStop = false;
        if (pendingDiscoverCollapseOnStop) {
            pendingDiscoverCollapseOnStop = false;
            resetDiscoverFeedImmediate();
        } else if (isDiscoverFeedOpen && pixelFeedOverlay != null
                && pixelFeedOverlay.getVisibility() == View.VISIBLE
                && pixelFeedController != null) {
            pixelFeedController.onFeedResumedWhileOpen();
        }
        PixelNotificationListener.triggerRebindOrRefresh(this);
        onNotificationsDataChanged();
        DisplayRefreshHelper.refreshCapabilities(this);
        DisplayRefreshHelper.applyWindowRefreshPreference(this, false);
        applyRefreshAdaptedScrollPhysics();
        if (pendingFolderLaunchPopup != null) {
            FloatingGlassPopup p = pendingFolderLaunchPopup;
            pendingFolderLaunchPopup = null;
            try {
                if (p.isShowing()) p.dismiss();
            } catch (Exception ignored) {}
        }
        if (launchTransitionView != null) {
            launchTransitionView.resetImmediately();
        }
        if (Build.VERSION.SDK_INT < 31) {
            LauncherTheme.invalidateWallpaperCache();
        }
        applySystemTheme(getResources().getConfiguration());
        LiquidGlassEngine.startGyroscopeListening(this);
        setupAtAGlance();
        if (liveWeatherController != null) {
            liveWeatherController.refreshIfNeeded(!liveWeatherController.hasData());
        }
        if (rootLayout != null) {
            rootLayout.requestApplyInsets();
        }
        if (hasLoadedInitialWorkspace) {
            resetVisibleHomeIconScales();
            applyAllHomeSettingsFromPrefs();
            syncPrivateProfileStateWithSystem(false);
            refreshPredictionsAndDockUi();
            if (isThemedIconsEnabled()) {
                ensureThemedIconsReadyAsync();
            }
            scheduleInstalledAppsRefresh(true, 100L);
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    AppUpdater.checkIfDue(MainActivity.this);
                }
            }, 1500L);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (appWidgetHost != null) {
            try {
                appWidgetHost.startListening();
            } catch (Exception ignored) {}
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        AppUpdater.clearForegroundActivity(this);
        LiquidGlassEngine.stopGyroscopeListening(this);
    }

    @Override
    protected void onStop() {
        super.onStop();
        isPrimaryPointerDown = false;
        cancelPendingLongPressRunnables();
        if (isDragActive && !dragMoved) {
            cancelUnmovedDrag();
        }
        if (pendingFolderLaunchPopup != null) {
            FloatingGlassPopup p = pendingFolderLaunchPopup;
            pendingFolderLaunchPopup = null;
            try {
                if (p.isShowing()) p.dismiss();
            } catch (Exception ignored) {}
        }
        if (pendingDrawerCollapseOnStop && drawerController != null) {
            pendingDrawerCollapseOnStop = false;
            drawerController.collapseImmediately();
        }
        if (pendingDiscoverCollapseOnStop) {
            pendingDiscoverCollapseOnStop = false;
            resetDiscoverFeedImmediate();
        } else if (isDiscoverFeedOpen && pixelFeedController != null) {
            pixelFeedController.onFeedPaused();
        }
        if (!activeGlassPopups.isEmpty()) {
            for (FloatingGlassPopup p : new ArrayList<>(activeGlassPopups)) {
                try {
                    if (p != null && p.isShowing()) p.dismiss();
                } catch (Exception ignored) {}
            }
        }
        clearAllPopupGlassBlurs();
        if (launchTransitionView != null) {
            launchTransitionView.resetImmediately();
        }
        if (appWidgetHost != null) {
            try {
                appWidgetHost.stopListening();
            } catch (Exception ignored) {}
        }
    }

    @Override
    protected void onDestroy() {
        AppUpdater.dismissIfOwnedBy(this);
        PixelNotificationListener.removeListener(notificationUpdateListener);
        if (atAGlanceEngine != null) {
            atAGlanceEngine.release();
            atAGlanceEngine = null;
        }
        unregisterPredictiveBackCallback();
        unregisterPackageListeners();
        if (Build.VERSION.SDK_INT >= 27 && wallpaperColorsListener != null) {
            try {
                WallpaperManager wm = WallpaperManager.getInstance(this);
                if (wm != null) wm.removeOnColorsChangedListener(wallpaperColorsListener);
            } catch (Throwable ignored) {}
            wallpaperColorsListener = null;
        }
        DisplayRefreshHelper.unregisterDisplayListener(this, displayListener);
        displayListener = null;
        if (pendingWebSuggestRunnable != null) {
            mainHandler.removeCallbacks(pendingWebSuggestRunnable);
            pendingWebSuggestRunnable = null;
        }
        if (drawerSearchMarginAnimator != null) {
            drawerSearchMarginAnimator.cancel();
            drawerSearchMarginAnimator = null;
        }
        if (liveWeatherController != null) {
            liveWeatherController.shutdown();
        }
        if (pixelFeedController != null) {
            pixelFeedController.shutdown();
        }
        try {
            appLoaderExecutor.shutdownNow();
        } catch (Throwable ignored) {}
        try {
            searchSuggestExecutor.shutdownNow();
        } catch (Throwable ignored) {}
        try {
            themedIconExecutor.shutdownNow();
        } catch (Throwable ignored) {}
        super.onDestroy();
        if (isBatteryReceiverRegistered) {
            try {
                unregisterReceiver(batteryReceiver);
                isBatteryReceiverRegistered = false;
            } catch (Exception ignored) {}
        }
        if (isScreenOffLockRegistered && screenOffLockReceiver != null) {
            try {
                unregisterReceiver(screenOffLockReceiver);
                isScreenOffLockRegistered = false;
            } catch (Exception ignored) {}
        }
        if (appWidgetHost != null) {
            try {
                appWidgetHost.stopListening();
            } catch (Exception ignored) {}
        }
    }

    // =========================================================================
    // v5 PROTOTYPE FEATURES: PREFS, NOTIF DOTS, SHORTCUTS, PROFILES, FEED & SEARCH
    // =========================================================================

    private boolean isNotificationDotsEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_NOTIF_DOTS, true);
    }

    private boolean isThemedIconsEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_THEMED_ICONS, false);
    }

    private int getSavedIconShapeMode() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREF_KEY_ICON_SHAPE, IconNormalizer.SHAPE_CIRCLE);
    }

    private boolean isDockSuggestionsEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_DOCK_SUGGESTIONS, true);
    }

    private boolean isAutoAddAppsEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_AUTO_ADD_APPS, true);
    }

    private boolean isSwipeUpStartSearchEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_SWIPE_SEARCH, false);
    }

    private boolean isDiscoverFeedEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_DISCOVER_FEED, true);
    }

    private Intent createGoogleMinusOneIntent() {
        Intent i = new Intent("com.android.launcher3.WINDOW_OVERLAY");
        i.addCategory(Intent.CATEGORY_DEFAULT);
        i.setPackage("com.google.android.googlequicksearchbox");
        i.setComponent(new ComponentName(
                "com.google.android.googlequicksearchbox",
                "com.google.android.apps.search.googleapp.launcher.minusone.activity.MinusOneActivity"));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return i;
    }

    private int getSwipeDownGestureAction() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREF_KEY_GESTURE_SWIPE_DOWN, GESTURE_ACTION_NOTIF_SHADE);
    }

    private int getDoubleTapGestureAction() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREF_KEY_GESTURE_DOUBLE_TAP, GESTURE_ACTION_OPEN_SEARCH);
    }

    private boolean isGlanceCalendarEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_GLANCE_CALENDAR, true);
    }

    private boolean isSearchContactsEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_SEARCH_CONTACTS, true);
    }

    private boolean isHomeRotationEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_HOME_ROTATION, false);
    }

    private boolean isLayoutLocked() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_LOCK_LAYOUT, false);
    }

    private float getSavedIconScale() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getFloat(PREF_KEY_ICON_SCALE, 1.0f);
    }

    private boolean isHideHomeLabelsEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_HIDE_HOME_LABELS, false);
    }

    private int getSavedPageTransitionMode() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(PREF_KEY_PAGE_TRANSITION, PAGE_TRANS_DEFAULT);
    }

    private boolean isDrawerCategoriesEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_DRAWER_CATEGORIES, false);
    }

    private boolean isDrawerBottomSearchEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_DRAWER_BOTTOM_SEARCH, false);
    }

    private boolean isPinchCustomizeEnabled() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_KEY_PINCH_CUSTOMIZE, true);
    }

    private void applyHomeRotationPreference() {
        setRequestedOrientation(isHomeRotationEnabled()
                ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    private String getGestureActionLabel(int action) {
        if (action == GESTURE_ACTION_NOTIF_SHADE) return "Notification Shade";
        if (action == GESTURE_ACTION_OPEN_SEARCH) return "Open Search";
        if (action == GESTURE_ACTION_APP_DRAWER) return "Open App Drawer";
        if (action == GESTURE_ACTION_FOCUS_CYCLE) return "Switch Focus Mode";
        if (action == GESTURE_ACTION_WIDGET_PICKER) return "Open Widgets";
        if (action == GESTURE_ACTION_HOME_SETTINGS) return "Home Settings";
        return "Off";
    }

    private void executeGestureAction(int action) {
        if (action == GESTURE_ACTION_NOTIF_SHADE) {
            expandNotificationShade();
        } else if (action == GESTURE_ACTION_OPEN_SEARCH) {
            openAppDrawer();
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    focusDrawerSearchInput();
                }
            }, 180L);
        } else if (action == GESTURE_ACTION_APP_DRAWER) {
            openAppDrawer();
        } else if (action == GESTURE_ACTION_FOCUS_CYCLE) {
            int nextMode = (FocusModeHelper.getActiveMode(this) + 1) % 4;
            switchHomeFocusMode(nextMode);
        } else if (action == GESTURE_ACTION_WIDGET_PICKER) {
            showGroupedWidgetPicker();
        } else if (action == GESTURE_ACTION_HOME_SETTINGS) {
            showModernHomeSettings();
        }
    }

    private void expandNotificationShade() {
        try {
            Object statusBar = getSystemService("statusbar");
            if (statusBar != null) {
                Method expand = statusBar.getClass().getMethod("expandNotificationsPanel");
                expand.invoke(statusBar);
            }
        } catch (Throwable ignored) {}
    }

    private boolean isTouchInsideHomeCellContent(View cell, float rawX, float rawY) {
        if (cell == null) return false;
        View iconContainer = cell.findViewById(R.id.fl_icon_container);
        if (iconContainer == null) {
            iconContainer = cell.findViewById(R.id.iv_app_icon);
        }
        if (iconContainer != null && iconContainer.getVisibility() == View.VISIBLE
                && isTouchInsideView(iconContainer, rawX, rawY, 3f)) {
            return true;
        }
        View labelView = cell.findViewById(R.id.tv_app_label);
        if (labelView != null && labelView.getVisibility() == View.VISIBLE
                && labelView.getWidth() > 0 && labelView.getHeight() > 0
                && isTouchInsideView(labelView, rawX, rawY, 2f)) {
            return true;
        }
        return false;
    }

    private boolean isTouchInsideEmptyHomeArea(float rawX, float rawY) {
        View searchBar = findViewById(R.id.search_bar_container);
        if (searchBar != null && isTouchInsideView(searchBar, rawX, rawY, 0f)) return false;
        View topSearch = findViewById(R.id.search_bar_top_container);
        if (topSearch != null && topSearch.getVisibility() == View.VISIBLE
                && isTouchInsideView(topSearch, rawX, rawY, 0f)) return false;

        boolean checkedDockSlot = false;
        if (dockIcons != null) {
            for (int i = 0; i < dockIcons.length; i++) {
                View iv = dockIcons[i];
                if (iv != null) {
                    checkedDockSlot = true;
                    if (getEffectiveDockApp(i) != null && isTouchInsideView(iv, rawX, rawY, 4f)) {
                        return false;
                    }
                }
            }
        }
        if (!checkedDockSlot) {
            View dockBar = findViewById(R.id.dock_icons);
            if (dockBar != null && isTouchInsideView(dockBar, rawX, rawY, 0f)) return false;
        }

        View glance = pageGlanceViews.get(currentPage);
        if (glance != null && glance.getVisibility() == View.VISIBLE
                && isTouchInsideView(glance, rawX, rawY, 0f)) return false;
        List<View> wrappers = pageWidgetWrappers.get(currentPage);
        if (wrappers != null) {
            for (View w : wrappers) {
                if (w != null && isTouchInsideView(w, rawX, rawY, 0f)) return false;
            }
        }
        if (currentPage >= 0 && currentPage < pageGridViews.size()) {
            GridView gv = pageGridViews.get(currentPage);
            if (gv != null && currentPage < pages.size()) {
                int pos = gv.pointToPosition(getLocalX(gv, rawX, 1f), getLocalY(gv, rawY, 1f));
                if (pos >= 0 && pos < pages.get(currentPage).size() && pages.get(currentPage).get(pos) != null) {
                    int childIdx = pos - gv.getFirstVisiblePosition();
                    View cell = (childIdx >= 0 && childIdx < gv.getChildCount())
                            ? gv.getChildAt(childIdx) : null;
                    if (cell == null || isTouchInsideHomeCellContent(cell, rawX, rawY)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private void onNotificationsDataChanged() {
        boolean show = isNotificationDotsEnabled();
        for (HomeItemAdapter adapter : pageAdapters) {
            adapter.setShowNotificationDots(show);
            adapter.notifyDataSetChanged();
        }
        if (appAdapter != null) {
            appAdapter.setShowNotificationDots(show);
            appAdapter.notifyDataSetChanged();
        }
        renderDock();
        refreshGlanceDateText();
    }

    private boolean hasWidgetsForPackage(String packageName) {
        if (appWidgetManager == null || packageName == null || packageName.isEmpty()) return false;
        try {
            for (AppWidgetProviderInfo info : appWidgetManager.getInstalledProviders()) {
                if (info != null && info.provider != null && packageName.equals(info.provider.getPackageName())) {
                    return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private Drawable resolvePinnedShortcutDrawable(String pkg, String id, long userSerial) {
        if (pkg == null || id == null || pkg.isEmpty() || id.isEmpty()) return null;
        UserHandle uh = ProfileHelper.resolveUserBySerial(this, userSerial);
        List<AppShortcutHelper.ShortcutEntry> list = AppShortcutHelper.loadAppShortcuts(this, pkg, uh, 12);
        for (AppShortcutHelper.ShortcutEntry e : list) {
            if (id.equals(e.id) && e.icon != null) {
                return IconNormalizer.normalizeWithShape(this, e.icon, getSavedIconShapeMode());
            }
        }
        AppInfo fallback = findAppByPkg(pkg);
        return fallback != null ? fallback.icon : null;
    }

    private void populatePopupNotificationsAndShortcuts(
            View popupView,
            int notifContainerId,
            int shortcutsContainerId,
            final AppInfo app,
            final View anchor,
            final FloatingGlassPopup popupWindow) {
        if (popupView == null || app == null) return;
        float density = getResources().getDisplayMetrics().density;
        boolean isNight = LauncherTheme.isNightMode(this);

        // 1. Live Notification Preview
        LinearLayout notifContainer = popupView.findViewById(notifContainerId);
        if (notifContainer != null) {
            notifContainer.removeAllViews();
            final PixelNotificationListener.NotificationSummary summary = isNotificationDotsEnabled()
                    ? PixelNotificationListener.getNotificationSummary(this, app.packageName, app.userHandle)
                    : null;
            if (summary != null) {
                notifContainer.setVisibility(View.VISIBLE);
                LinearLayout topRow = new LinearLayout(this);
                topRow.setOrientation(LinearLayout.HORIZONTAL);
                topRow.setGravity(Gravity.CENTER_VERTICAL);

                TextView tvHdr = new TextView(this);
                LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tvHdr.setLayoutParams(hlp);
                tvHdr.setText(summary.count + (summary.count == 1 ? " notification" : " notifications"));
                tvHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                tvHdr.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                tvHdr.setTextColor(LauncherTheme.accentPrimary(this, isNight));
                topRow.addView(tvHdr);

                TextView btnDismiss = new TextView(this);
                btnDismiss.setText("Clear");
                btnDismiss.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                btnDismiss.setTextColor(LauncherTheme.textSecondary(isNight));
                btnDismiss.setPadding(Math.round(6 * density), 0, Math.round(2 * density), 0);
                btnDismiss.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        PixelNotificationListener.cancelLatestNotification(summary);
                        popupWindow.dismiss();
                    }
                });
                topRow.addView(btnDismiss);
                notifContainer.addView(topRow);

                if (!summary.title.isEmpty() || !summary.text.isEmpty()) {
                    TextView tvBody = new TextView(this);
                    tvBody.setText(!summary.title.isEmpty()
                            ? (summary.title + (!summary.text.isEmpty() ? ": " + summary.text : ""))
                            : summary.text);
                    tvBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                    tvBody.setMaxLines(2);
                    tvBody.setEllipsize(TextUtils.TruncateAt.END);
                    tvBody.setTextColor(LauncherTheme.textPrimary(isNight));
                    tvBody.setPadding(0, Math.round(4 * density), 0, 0);
                    notifContainer.addView(tvBody);
                }

                notifContainer.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        popupWindow.dismiss();
                        guardLockedPackageAction(app.packageName, app.activityName, app.label, new Runnable() {
                            @Override
                            public void run() {
                                if (summary.contentIntent != null) {
                                    try {
                                        summary.contentIntent.send();
                                        return;
                                    } catch (Throwable ignored) {}
                                }
                                launchApp(app, anchor);
                            }
                        });
                    }
                });
            } else {
                notifContainer.setVisibility(View.GONE);
            }
        }

        // 2. Dynamic / Manifest App Shortcuts (Tap to launch, tap +Pin badge to place shortcut on Home)
        LinearLayout scContainer = popupView.findViewById(shortcutsContainerId);
        if (scContainer != null) {
            scContainer.removeAllViews();
            List<AppShortcutHelper.ShortcutEntry> shortcuts = AppShortcutHelper.loadAppShortcuts(
                    this, app.packageName, app.userHandle, 4);
            if (!shortcuts.isEmpty()) {
                scContainer.setVisibility(View.VISIBLE);
                for (final AppShortcutHelper.ShortcutEntry entry : shortcuts) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setLayoutParams(new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, Math.round(42 * density)));
                    row.setPadding(Math.round(12 * density), 0, Math.round(8 * density), 0);
                    row.setBackgroundResource(R.drawable.popup_item_bg);

                    ImageView ivSc = new ImageView(this);
                    int sPx = Math.round(22 * density);
                    ivSc.setLayoutParams(new LinearLayout.LayoutParams(sPx, sPx));
                    if (entry.icon != null) ivSc.setImageDrawable(entry.icon);
                    else if (app.icon != null) ivSc.setImageDrawable(app.icon);
                    row.addView(ivSc);

                    TextView tvSc = new TextView(this);
                    LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    tlp.setMarginStart(Math.round(12 * density));
                    tvSc.setLayoutParams(tlp);
                    tvSc.setText(entry.label);
                    tvSc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                    tvSc.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    tvSc.setTextColor(LauncherTheme.textPrimary(isNight));
                    tvSc.setSingleLine(true);
                    tvSc.setEllipsize(TextUtils.TruncateAt.END);
                    row.addView(tvSc);

                    ImageView btnPin = new ImageView(this);
                    int pPx = Math.round(28 * density);
                    btnPin.setLayoutParams(new LinearLayout.LayoutParams(pPx, pPx));
                    btnPin.setPadding(Math.round(6 * density), Math.round(6 * density), Math.round(6 * density), Math.round(6 * density));
                    btnPin.setImageResource(R.drawable.ic_add);
                    btnPin.setColorFilter(LauncherTheme.textPrimary(isNight));
                    btnPin.setBackground(LauncherTheme.makeRoundedRectDrawable(
                            isNight ? 0x26FFFFFF : 0x12000000, Color.TRANSPARENT, pPx * 0.5f, 0f));
                    btnPin.setContentDescription("Pin shortcut to Home");
                    btnPin.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            popupWindow.dismiss();
                            if (isLayoutLocked()) {
                                Toast.makeText(MainActivity.this, "Home layout is locked", Toast.LENGTH_SHORT).show();
                                return;
                            }
                            Drawable iconNorm = entry.icon != null
                                    ? IconNormalizer.normalizeWithShape(MainActivity.this, entry.icon, getSavedIconShapeMode())
                                    : app.icon;
                            long uSer = ProfileHelper.getUserSerial(MainActivity.this, entry.userHandle);
                            addItemToCurrentPage(new LauncherItem(entry.packageName, entry.id, entry.label, uSer, iconNorm));
                            if (drawerController != null && drawerController.isVisibleOrAnimating()) {
                                closeAppDrawer();
                            }
                        }
                    });
                    row.addView(btnPin);

                    row.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            popupWindow.dismiss();
                            launchShortcutGuarded(
                                    entry.packageName, entry.id, entry.userHandle, anchor, "Could not open shortcut");
                        }
                    });
                    scContainer.addView(row);
                }
            } else {
                scContainer.setVisibility(View.GONE);
            }
        }
    }

    private TextView findFirstTextView(View v) {
        if (v instanceof TextView) return (TextView) v;
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                TextView found = findFirstTextView(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    // ---- Discover (-1 Leftmost Page) Controller Integration ----

    private void setupPixelDiscoverFeed() {
        if (!(rootLayout instanceof FrameLayout)) return;
        pixelFeedController = new PixelFeedController(this, new PixelFeedController.Host() {
            @Override
            public void onOpenGoogleDiscover() {
                openGoogleDiscoverFeed();
            }

            @Override
            public void onOpenGemini() {
                launchGemini();
            }

            @Override
            public void onOpenSearch() {
                closeDiscoverFeed();
                openAppDrawer();
                mainHandler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        focusDrawerSearchInput();
                    }
                }, 180L);
            }

            @Override
            public void onOpenWeather() {
                launchWeather();
            }

            @Override
            public void onOpenCalendar() {
                openCalendar();
            }

            @Override
            public void onLaunchApp(AppInfo app, View sourceView) {
                launchApp(app, sourceView);
            }

            @Override
            public void onRequestCloseFeed() {
                closeDiscoverFeed();
            }

            @Override
            public void onRequestGoogleFeedSignIn() {
                launchFeedGoogleSignIn();
            }

            @Override
            public void onFeedSwipeLeftProgress(float translationX) {
                if (pixelFeedOverlay == null) return;
                int w = Math.max(1, getScreenWidth());
                pixelFeedOverlay.setTranslationX(translationX);
                float frac = Math.max(0f, Math.min(1f, 1f + (translationX / w)));
                applyDiscoverFeedVisualProgress(frac, w, true);
            }

            @Override
            public void onFeedSwipeLeftRelease(float velocityX, float translationX) {
                int w = Math.max(1, getScreenWidth());
                float shownFrac = Math.max(0f, Math.min(1f, 1f + (translationX / w)));
                boolean keepOpen = (velocityX > 400f) || (shownFrac > 0.72f && velocityX > -350f);
                animateDiscoverFeedTo(keepOpen);
            }
        });
        pixelFeedOverlay = pixelFeedController.buildFeedOverlay(getScreenWidth());
        // Ensure the overlay fully intercepts all touches so they cannot leak through
        // to home-screen views (pager, icons) when the feed is visible.
        pixelFeedOverlay.setClickable(true);
        pixelFeedOverlay.setFocusable(true);
        ((FrameLayout) rootLayout).addView(pixelFeedOverlay);
    }

    private boolean pendingDiscoverCollapseOnStop = false;

    private boolean launchOriginalGoogleDiscover() {
        android.os.Bundle animOpts = null;
        try {
            animOpts = android.app.ActivityOptions.makeCustomAnimation(
                    this, R.anim.discover_slide_in_left, R.anim.discover_slide_out_right).toBundle();
        } catch (Throwable ignored) {}
        try {
            Intent minusOne = createGoogleMinusOneIntent();
            if (minusOne.resolveActivity(getPackageManager()) != null) {
                startActivity(minusOne, animOpts);
                return true;
            }
        } catch (Throwable ignored) {}
        try {
            Intent genericOverlay = new Intent("com.android.launcher3.WINDOW_OVERLAY");
            genericOverlay.addCategory(Intent.CATEGORY_DEFAULT);
            genericOverlay.setPackage("com.google.android.googlequicksearchbox");
            genericOverlay.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if (genericOverlay.resolveActivity(getPackageManager()) != null) {
                startActivity(genericOverlay, animOpts);
                return true;
            }
        } catch (Throwable ignored) {}
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage("com.google.android.googlequicksearchbox");
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(launch, animOpts);
                return true;
            }
        } catch (Throwable ignored) {}
        try {
            Intent cmp = new Intent(Intent.ACTION_MAIN);
            cmp.addCategory(Intent.CATEGORY_LAUNCHER);
            cmp.setComponent(new ComponentName("com.google.android.googlequicksearchbox",
                    "com.google.android.googlequicksearchbox.SearchActivity"));
            cmp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if (cmp.resolveActivity(getPackageManager()) != null) {
                startActivity(cmp, animOpts);
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private void launchFeedGoogleSignIn() {
        try {
            Intent pickIntent = android.accounts.AccountManager.newChooseAccountIntent(
                    null,
                    null,
                    new String[]{"com.google"},
                    "Sign in with Google for Discover content feed",
                    null,
                    null,
                    null);
            if (pickIntent.resolveActivity(getPackageManager()) != null) {
                startActivityForResult(pickIntent, REQUEST_FEED_GOOGLE_SIGNIN);
                return;
            }
        } catch (Throwable ignored) {}
        try {
            Intent gmsPicker = new Intent("com.google.android.gms.common.account.CHOOSE_ACCOUNT");
            gmsPicker.putExtra("allowableAccountTypes", new String[]{"com.google"});
            if (gmsPicker.resolveActivity(getPackageManager()) != null) {
                startActivityForResult(gmsPicker, REQUEST_FEED_GOOGLE_SIGNIN);
                return;
            }
        } catch (Throwable ignored) {}
        if (pixelFeedController != null) {
            pixelFeedController.showManualGoogleLoginFallbackDialog(this);
        }
    }

    private void openGoogleDiscoverFeed() {
        if (launchOriginalGoogleDiscover()) {
            return;
        }
        openGoogleApp();
    }

    private void setDiscoverHardwareLayers(boolean enabled) {
        int layer = enabled ? View.LAYER_TYPE_HARDWARE : View.LAYER_TYPE_NONE;
        if (homeScreen != null && homeScreen.getLayerType() != layer) {
            homeScreen.setLayerType(layer, null);
        }
        if (pixelFeedOverlay != null && pixelFeedOverlay.getLayerType() != layer) {
            pixelFeedOverlay.setLayerType(layer, null);
        }
    }

    private void applyDiscoverFeedVisualProgress(float frac, int screenW, boolean activelyDragging) {
        float clamped = Math.max(0f, Math.min(1f, frac));
        if (pixelFeedOverlay != null) {
            pixelFeedOverlay.setAlpha(1f);
        }
        if (homeScreen != null) {
            homeScreen.setAlpha(Math.max(0.22f, 1.0f - clamped * 0.68f));
            homeScreen.setTranslationX(screenW * clamped);
            float blurDp = activelyDragging
                    ? (Math.round((26f * clamped) / 2f) * 2f)
                    : (26f * clamped);
            UiMotion.setBackdropBlurDp(homeScreen, blurDp);
        }
        if (drawerController == null || !drawerController.isVisibleOrAnimating()) {
            float blurDensity = getResources().getDisplayMetrics().density;
            int style = LauncherTheme.getActiveSurfaceStyle(MainActivity.this);
            float mult = Math.max(0.5f, Math.min(1.6f, LawnchairPrefsHelper.getGlassBlurStrengthPct(MainActivity.this) / 100f));
            float targetBlurDp = Build.VERSION.SDK_INT >= 31
                    ? (style == LauncherTheme.SURFACE_LIQUID_GLASS_IOS ? 48f * mult
                            : (style == LauncherTheme.SURFACE_LIQUID_GLASS ? 36f * mult : 12f))
                    : 0f;
            int blurPx = activelyDragging
                    ? Math.round((targetBlurDp * blurDensity * clamped) / 4f) * 4
                    : Math.round(targetBlurDp * blurDensity * clamped);
            UiMotion.setWindowBackgroundBlurRadius(getWindow(), blurPx);
            if (pixelFeedOverlay != null && Build.VERSION.SDK_INT < 31) {
                pixelFeedOverlay.setAlpha(Math.max(0.1f, Math.min(1f, 0.35f + 0.65f * clamped)));
            }
            boolean visiblyOpen = clamped >= 0.45f;
            if (isDiscoverVisiblyOpenForBars != visiblyOpen) {
                isDiscoverVisiblyOpenForBars = visiblyOpen;
                LauncherTheme.updateSystemBarsForDrawer(
                        getWindow(),
                        LauncherTheme.isNightMode(MainActivity.this),
                        isDiscoverVisiblyOpenForBars
                );
            }
        }
    }

    private void updateDiscoverFeedDragProgress(float dragPx) {
        if (pixelFeedOverlay == null) return;
        if (discoverFeedSpring != null) {
            discoverFeedSpring.cancel();
            discoverFeedSpring = null;
        }
        int w = getScreenWidth();
        float clampedPx = Math.max(0f, Math.min(w, dragPx));
        if (pixelFeedOverlay.getVisibility() == View.VISIBLE
                && Math.abs(clampedPx - lastDiscoverDragPx) < 0.25f) {
            return;
        }
        lastDiscoverDragPx = clampedPx;
        if (pixelFeedOverlay.getVisibility() != View.VISIBLE) {
            if (pixelFeedController != null) {
                pixelFeedController.updateData(liveWeatherController, atAGlanceEngine, isGlanceCalendarEnabled(), computeTopApps(4));
                pixelFeedController.prepareForPeekDrag();
            }
            pixelFeedOverlay.setVisibility(View.VISIBLE);
        }
        setDiscoverHardwareLayers(true);
        float frac = Math.max(0f, Math.min(1f, clampedPx / Math.max(1f, w)));
        pixelFeedOverlay.setTranslationX(-w * (1f - frac));
        applyDiscoverFeedVisualProgress(frac, w, true);
    }

    private void finishDiscoverFeedDrag(float velocityX, float dragPx) {
        lastDiscoverDragPx = -1f;
        if (pixelFeedController != null) {
            pixelFeedController.setSwipeDragActive(false);
        }
        int w = getScreenWidth();
        boolean open = (velocityX > 400f) || (dragPx > w * 0.22f && velocityX >= -250f);
        if (open && LawnchairPrefsHelper.getFeedProviderMode(this) == LawnchairPrefsHelper.FEED_MODE_GOOGLE_APP) {
            resetDiscoverFeedImmediate();
            openGoogleDiscoverFeed();
            return;
        }
        animateDiscoverFeedTo(open, velocityX);
    }

    private void resetDiscoverFeedImmediate() {
        if (discoverFeedSpring != null) {
            discoverFeedSpring.cancel();
            discoverFeedSpring = null;
        }
        lastDiscoverDragPx = -1f;
        setDiscoverHardwareLayers(false);
        isDiscoverFeedOpen = false;
        if (pixelFeedOverlay != null) {
            int w = getScreenWidth();
            pixelFeedOverlay.setVisibility(View.GONE);
            pixelFeedOverlay.setTranslationX(-w);
            applyDiscoverFeedVisualProgress(0f, w, false);
            if (pixelFeedController != null) {
                pixelFeedController.onFeedClosed();
            }
        }
    }

    private void closeDiscoverFeed() {
        animateDiscoverFeedTo(false, 0f);
    }

    private void animateDiscoverFeedTo(final boolean open) {
        animateDiscoverFeedTo(open, 0f);
    }

    private void animateDiscoverFeedTo(final boolean open, float velocityX) {
        if (pixelFeedOverlay == null) return;
        if (discoverFeedSpring != null) {
            discoverFeedSpring.cancel();
            discoverFeedSpring = null;
        }
        lastDiscoverDragPx = -1f;
        setDiscoverHardwareLayers(true);
        final int w = getScreenWidth();
        final float startTx = pixelFeedOverlay.getTranslationX();
        final float targetTx = open ? 0f : -w;
        isDiscoverFeedOpen = open;
        if (open && pixelFeedOverlay.getVisibility() != View.VISIBLE) {
            if (pixelFeedController != null) {
                pixelFeedController.updateData(liveWeatherController, atAGlanceEngine, isGlanceCalendarEnabled(), computeTopApps(4));
                pixelFeedController.prepareForPeekDrag();
            }
            pixelFeedOverlay.setVisibility(View.VISIBLE);
        }
        float clampedVel = Math.max(-7200f, Math.min(7200f, velocityX));
        final UiMotion.SpringHandle[] holder = new UiMotion.SpringHandle[1];
        holder[0] = UiMotion.startSpring(
                startTx, targetTx, clampedVel, 430f, 0.96f, 0.9f,
                new UiMotion.SpringListener() {
                    @Override
                    public void onUpdate(float tx) {
                        float clampedTx = Math.max(-w, Math.min(0f, tx));
                        pixelFeedOverlay.setTranslationX(clampedTx);
                        float frac = Math.max(0f, Math.min(1f, 1f + (clampedTx / Math.max(1f, w))));
                        applyDiscoverFeedVisualProgress(frac, w, true);
                    }

                    @Override
                    public void onEnd(boolean canceled) {
                        if (discoverFeedSpring == holder[0]) {
                            discoverFeedSpring = null;
                        }
                        if (canceled) return;
                        setDiscoverHardwareLayers(false);
                        if (!open) {
                            pixelFeedOverlay.setVisibility(View.GONE);
                            applyDiscoverFeedVisualProgress(0f, w, false);
                            if (pixelFeedController != null) {
                                pixelFeedController.onFeedClosed();
                            }
                        } else {
                            pixelFeedOverlay.setTranslationX(0f);
                            applyDiscoverFeedVisualProgress(1f, w, false);
                            if (pixelFeedController != null) {
                                pixelFeedController.onFeedOpened();
                            }
                        }
                    }
                });
        discoverFeedSpring = holder[0];
    }

    // ---- Multi-Profile Drawer Tabs (Personal / Work / Private Vault) & Top Apps ----

    private void setupDrawerProfileTabUi() {
        if (btnTabPersonal != null) {
            btnTabPersonal.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isGestureTapEligible()) return;
                    switchDrawerTab(ProfileHelper.TAB_PERSONAL);
                }
            });
        }
        if (btnTabWork != null) {
            btnTabWork.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isGestureTapEligible()) return;
                    switchDrawerTab(ProfileHelper.TAB_WORK);
                }
            });
        }
        if (btnToggleWorkPause != null) {
            btnToggleWorkPause.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (detectedWorkProfile == null) return;
                    boolean currentlyQuiet = ProfileHelper.isQuietModeEnabled(MainActivity.this, detectedWorkProfile);
                    ProfileHelper.requestQuietMode(MainActivity.this, detectedWorkProfile, !currentlyQuiet);
                    mainHandler.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            updateWorkProfileBannerUi();
                            scheduleInstalledAppsRefresh(false, 80L);
                        }
                    }, 120L);
                }
            });
        }
        registerScreenOffLockReceiver();
    }

    private void registerScreenOffLockReceiver() {
        if (isScreenOffLockRegistered) return;
        try {
            screenOffLockReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    sessionUnlockedAppPackages.clear();
                    if (isPrivateVaultUnlocked
                            && LawnchairPrefsHelper.getPrivateAutoLockMode(MainActivity.this)
                            == LawnchairPrefsHelper.PRIVATE_AUTOLOCK_SCREEN_OFF) {
                        lockPrivateSpace(false);
                    }
                }
            };
            IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_OFF);
            registerSafeBroadcastReceiver(screenOffLockReceiver, filter, true);
            isScreenOffLockRegistered = true;
        } catch (Throwable ignored) {}
    }

    private void setupPrivateSpaceFooterUi() {
        if (drawerPrivateFooterRoot == null) return;
        if (btnPrivateSettings != null) {
            btnPrivateSettings.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isGestureTapEligible()) return;
                    if (!isPrivateVaultUnlocked && ProfileHelper.hasAnySecurityConfigured(MainActivity.this)) {
                        runWithSecurityConfirmation(
                                "Unlock Private space settings",
                                "Verify fingerprint, screen lock, or Launcher PIN",
                                new Runnable() {
                                    @Override
                                    public void run() {
                                        isPrivateVaultUnlocked = true;
                                        refreshPrivateSpaceCardUi(true);
                                        openHomeSettingsScreen(HomeSettingsActivity.SCREEN_PRIVATE_SPACE);
                                    }
                                },
                                null);
                        return;
                    }
                    openHomeSettingsScreen(HomeSettingsActivity.SCREEN_PRIVATE_SPACE);
                }
            });
        }
        if (btnPrivateAdd != null) {
            btnPrivateAdd.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isGestureTapEligible()) return;
                    showManagePrivateVaultAppsDialog();
                }
            });
        }
        if (btnPrivateToggle != null) {
            btnPrivateToggle.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isGestureTapEligible()) return;
                    if (isPrivateVaultUnlocked) {
                        lockPrivateSpace(true);
                    } else {
                        unlockPrivateSpaceFlow();
                    }
                }
            });
        }
        if (drawerPrivateCard != null) {
            drawerPrivateCard.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!isGestureTapEligible()) return;
                    if (!isPrivateVaultUnlocked) {
                        unlockPrivateSpaceFlow();
                    }
                }
            });
        }
        UserHandle sysPrivate = ProfileHelper.findPrivateProfile(this);
        if (sysPrivate != null && !ProfileHelper.isQuietModeEnabled(this, sysPrivate)) {
            isPrivateVaultUnlocked = true;
        }
        themePrivateSpaceCard(LauncherTheme.isNightMode(this));
    }

    private void syncPrivateProfileStateWithSystem(boolean animate) {
        UserHandle pUser = ProfileHelper.findPrivateProfile(this);
        if (pUser == null) return;
        boolean sysUnlocked = !ProfileHelper.isQuietModeEnabled(this, pUser);
        if (sysUnlocked && privateUnlockPollRunnable != null) {
            mainHandler.removeCallbacks(privateUnlockPollRunnable);
            privateUnlockPollRunnable = null;
        }
        if (sysUnlocked != isPrivateVaultUnlocked) {
            isPrivateVaultUnlocked = sysUnlocked;
            refreshPrivateSpaceCardUi(animate && sysUnlocked);
            if (sysUnlocked) {
                scheduleInstalledAppsRefresh(false, 40L);
            } else {
                rebuildDrawerProfilePartitions();
            }
        }
    }

    private void startPrivateUnlockPoll() {
        if (privateUnlockPollRunnable != null) {
            mainHandler.removeCallbacks(privateUnlockPollRunnable);
            privateUnlockPollRunnable = null;
        }
        final int[] remaining = {45};
        privateUnlockPollRunnable = new Runnable() {
            @Override
            public void run() {
                syncPrivateProfileStateWithSystem(true);
                if (!isPrivateVaultUnlocked && remaining[0]-- > 0) {
                    mainHandler.postDelayed(this, 180L);
                } else {
                    privateUnlockPollRunnable = null;
                }
            }
        };
        mainHandler.postDelayed(privateUnlockPollRunnable, 160L);
    }

    private void unlockPrivateSpaceFlow() {
        if (isPrivateVaultUnlocked) return;
        UserHandle pUser = ProfileHelper.findPrivateProfile(this);
        if (pUser != null && ProfileHelper.isQuietModeEnabled(this, pUser)) {
            ProfileHelper.requestQuietMode(this, pUser, false);
            startPrivateUnlockPoll();
            return;
        }
        Runnable performUnlock = new Runnable() {
            @Override
            public void run() {
                isPrivateVaultUnlocked = true;
                refreshPrivateSpaceCardUi(true);
                scheduleInstalledAppsRefresh(false, 80L);
            }
        };
        if (ProfileHelper.hasAnySecurityConfigured(this)) {
            ProfileHelper.authenticateBiometricOrCredential(
                    this,
                    "Unlock Private space",
                    "Use biometrics, screen lock, or Launcher PIN",
                    REQUEST_PRIVATE_AUTH,
                    performUnlock,
                    null);
            return;
        }
        ProfileHelper.showCreateCustomPinDialog(
                this,
                "Protect Private space",
                "Create a 4–8 digit Launcher PIN so your Private apps stay locked.",
                performUnlock,
                null);
    }

    private void lockPrivateSpace(boolean notify) {
        if (privateUnlockPollRunnable != null) {
            mainHandler.removeCallbacks(privateUnlockPollRunnable);
            privateUnlockPollRunnable = null;
        }
        isPrivateVaultUnlocked = false;
        UserHandle pUser = ProfileHelper.findPrivateProfile(this);
        if (pUser != null) {
            ProfileHelper.requestQuietMode(this, pUser, true);
        }
        refreshPrivateSpaceCardUi(false);
        if (notify) {
            Toast.makeText(this, "Private space locked", Toast.LENGTH_SHORT).show();
        }
    }

    private void showManagePrivateVaultAppsDialog() {
        final List<AppInfo> candidates = new ArrayList<>();
        List<AppInfo> source = !allLoadedApps.isEmpty() ? allLoadedApps : personalAppsList;
        Set<String> seen = new HashSet<>();
        for (AppInfo a : source) {
            if (a != null && !a.isWorkProfile && !a.isPrivateProfile
                    && !getPackageName().equals(a.packageName) && seen.add(a.packageName)) {
                candidates.add(a);
            }
        }
        if (candidates.isEmpty()) return;
        Collections.sort(candidates);
        final Set<String> hidden = ProfileHelper.getVaultHiddenPackages(this);
        final String[] labels = new String[candidates.size()];
        final boolean[] checked = new boolean[candidates.size()];
        for (int i = 0; i < candidates.size(); i++) {
            labels[i] = candidates.get(i).label;
            checked[i] = hidden.contains(candidates.get(i).packageName);
        }
        new AlertDialog.Builder(this)
                .setTitle("Add apps to Private space")
                .setMultiChoiceItems(labels, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        checked[which] = isChecked;
                    }
                })
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        for (int i = 0; i < candidates.size(); i++) {
                            ProfileHelper.setPackageHiddenInVault(
                                    MainActivity.this, candidates.get(i).packageName, checked[i]);
                        }
                        rebuildDrawerProfilePartitions();
                        refreshPrivateSpaceCardUi(false);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void themePrivateSpaceCard(boolean isNight) {
        if (drawerPrivateCard == null) return;
        float density = getResources().getDisplayMetrics().density;
        int style = LauncherTheme.getActiveSurfaceStyle(this);
        boolean isPixelClean = (style == LauncherTheme.SURFACE_PIXEL_CLEAN);
        boolean isGlass = LauncherTheme.isLiquidGlass(style);
        boolean isIos = (style == LauncherTheme.SURFACE_LIQUID_GLASS_IOS);
        if (isGlass) {
            drawerPrivateCard.setBackground(LauncherTheme.makeSurfaceCardDrawable(
                    this, drawerPrivateCard, isNight, 28f, LiquidGlassEngine.ROLE_SETTINGS_ROW));
        } else {
            int cardFill;
            int cardStroke;
            if (style == LauncherTheme.SURFACE_AMOLED_MINIMAL) {
                cardFill = isNight ? 0xFF0A0A0D : 0xFFEDEFF4;
                cardStroke = isNight ? 0x26FFFFFF : 0x16000000;
            } else {
                cardFill = isNight ? 0xFF131317 : 0xFFE3E7EE;
                cardStroke = Color.TRANSPARENT;
            }
            drawerPrivateCard.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    cardFill, cardStroke, 28f * density, isPixelClean ? 0f : 0.8f * density));
        }

        int primary = LauncherTheme.textPrimary(isNight);
        int circleFill = isGlass
                ? (isIos ? (isNight ? 0x24FFFFFF : 0x36FFFFFF) : (isNight ? 0x36FFFFFF : 0x62FFFFFF))
                : (isNight ? 0xFF282B33 : 0xFFD4DBE8);
        int circleStroke = isIos
                ? Color.TRANSPARENT
                : (isGlass ? (isNight ? 0x22FFFFFF : 0x48FFFFFF) : Color.TRANSPARENT);
        float circleStrokeW = isIos ? 0f : (isGlass ? 0.55f * density : 0f);
        TextView tvTitle = drawerPrivateCard.findViewById(R.id.tv_private_title);
        if (tvTitle != null) tvTitle.setTextColor(primary);

        ImageView ivAdd = drawerPrivateCard.findViewById(R.id.iv_private_add);
        if (btnPrivateAdd != null) {
            btnPrivateAdd.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    circleFill, circleStroke, 20f * density, circleStrokeW));
        }
        if (ivAdd != null) ivAdd.setColorFilter(primary);

        ImageView ivSettings = drawerPrivateCard.findViewById(R.id.iv_private_settings);
        if (btnPrivateSettings != null) {
            btnPrivateSettings.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    circleFill, circleStroke, 20f * density, circleStrokeW));
            btnPrivateSettings.setVisibility(isPrivateVaultUnlocked ? View.VISIBLE : View.GONE);
        }
        if (ivSettings != null) ivSettings.setColorFilter(primary);

        if (btnPrivateToggle != null) {
            int pillBg = circleFill;
            int pillFg = primary;
            btnPrivateToggle.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    pillBg, circleStroke, 20f * density, circleStrokeW));
            int hPad = Math.round((isPrivateVaultUnlocked ? 14f : 10f) * density);
            btnPrivateToggle.setPadding(hPad, 0, hPad, 0);
            if (ivPrivateLockIcon != null) ivPrivateLockIcon.setColorFilter(pillFg);
            if (tvPrivateToggleLabel != null) {
                tvPrivateToggleLabel.setTextColor(pillFg);
                tvPrivateToggleLabel.setText("Lock");
                tvPrivateToggleLabel.setVisibility(isPrivateVaultUnlocked ? View.VISIBLE : View.GONE);
            }
        }
        if (vPrivateDivider != null) {
            vPrivateDivider.setBackgroundColor(isNight ? 0x16FFFFFF : 0x10000000);
        }
    }

    private void animatePrivateSpaceBody(final boolean expand, final boolean scrollToReveal) {
        if (llPrivateAppsBody == null) return;
        if (privateCardAnimator != null) {
            privateCardAnimator.cancel();
            privateCardAnimator = null;
        }
        if (!expand) {
            if (llPrivateAppsBody.getVisibility() != View.VISIBLE || llPrivateAppsBody.getHeight() <= 0) {
                llPrivateAppsBody.setVisibility(View.GONE);
                llPrivateAppsBody.setAlpha(1f);
                ViewGroup.LayoutParams lp = llPrivateAppsBody.getLayoutParams();
                if (lp != null) {
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    llPrivateAppsBody.setLayoutParams(lp);
                }
                llPrivateAppsBody.removeAllViews();
                return;
            }
            final int startH = llPrivateAppsBody.getHeight();
            final float startA = llPrivateAppsBody.getAlpha();
            final boolean[] cancelled = {false};
            ValueAnimator va = android.animation.ValueAnimator.ofFloat(1f, 0f);
            va.setDuration(DisplayRefreshHelper.scaleDurationMs(220));
            va.setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f));
            va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(android.animation.ValueAnimator animation) {
                    if (llPrivateAppsBody == null) return;
                    float f = (Float) animation.getAnimatedValue();
                    ViewGroup.LayoutParams lp = llPrivateAppsBody.getLayoutParams();
                    if (lp != null) {
                        lp.height = Math.max(0, Math.round(startH * f));
                        llPrivateAppsBody.setLayoutParams(lp);
                    }
                    llPrivateAppsBody.setAlpha(startA * f);
                }
            });
            va.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationCancel(android.animation.Animator animation) {
                    cancelled[0] = true;
                }

                @Override
                public void onAnimationEnd(android.animation.Animator animation) {
                    privateCardAnimator = null;
                    if (llPrivateAppsBody == null || cancelled[0]) return;
                    llPrivateAppsBody.setVisibility(View.GONE);
                    llPrivateAppsBody.setAlpha(1f);
                    ViewGroup.LayoutParams lp = llPrivateAppsBody.getLayoutParams();
                    if (lp != null) {
                        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                        llPrivateAppsBody.setLayoutParams(lp);
                    }
                    llPrivateAppsBody.removeAllViews();
                }
            });
            privateCardAnimator = va;
            va.start();
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        int availW = 0;
        if (drawerPrivateCard != null) {
            availW = drawerPrivateCard.getWidth()
                    - drawerPrivateCard.getPaddingLeft()
                    - drawerPrivateCard.getPaddingRight();
        }
        if (availW <= 0) {
            availW = getResources().getDisplayMetrics().widthPixels - Math.round(36f * density);
        }
        llPrivateAppsBody.measure(
                View.MeasureSpec.makeMeasureSpec(availW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        final int targetH = Math.max(1, llPrivateAppsBody.getMeasuredHeight());
        ViewGroup.LayoutParams initLp = llPrivateAppsBody.getLayoutParams();
        if (initLp != null) {
            initLp.height = 0;
            llPrivateAppsBody.setLayoutParams(initLp);
        }
        llPrivateAppsBody.setAlpha(0f);
        llPrivateAppsBody.setVisibility(View.VISIBLE);

        final int[] lastH = {0};
        final boolean[] cancelled = {false};
        if (privateExpandScrollListener != null && drawerPrivateFooterRoot != null) {
            drawerPrivateFooterRoot.removeOnLayoutChangeListener(privateExpandScrollListener);
            privateExpandScrollListener = null;
        }
        if (scrollToReveal && lvApps != null && drawerPrivateFooterRoot != null) {
            privateExpandScrollListener = new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                           int oldLeft, int oldTop, int oldRight, int oldBottom) {
                    if (lvApps == null || drawerPrivateFooterRoot == null) return;
                    int listBottom = lvApps.getHeight() - lvApps.getPaddingBottom();
                    int overflow = drawerPrivateFooterRoot.getBottom() - listBottom;
                    if (overflow > 0) {
                        try {
                            lvApps.scrollListBy(overflow);
                        } catch (Throwable ignored) {}
                    }
                }
            };
            drawerPrivateFooterRoot.addOnLayoutChangeListener(privateExpandScrollListener);
        }
        ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(DisplayRefreshHelper.scaleDurationMs(260));
        va.setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f));
        va.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(android.animation.ValueAnimator animation) {
                if (llPrivateAppsBody == null) return;
                float f = (Float) animation.getAnimatedValue();
                int curH = Math.round(targetH * f);
                int delta = curH - lastH[0];
                lastH[0] = curH;
                ViewGroup.LayoutParams lp = llPrivateAppsBody.getLayoutParams();
                if (lp != null) {
                    lp.height = curH;
                    llPrivateAppsBody.setLayoutParams(lp);
                }
                llPrivateAppsBody.setAlpha(Math.min(1f, f * 1.25f));
                if (scrollToReveal && lvApps != null && delta > 0) {
                    try {
                        lvApps.scrollListBy(delta);
                    } catch (Throwable ignored) {}
                }
            }
        });
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationCancel(android.animation.Animator animation) {
                cancelled[0] = true;
                if (privateExpandScrollListener != null && drawerPrivateFooterRoot != null) {
                    drawerPrivateFooterRoot.removeOnLayoutChangeListener(privateExpandScrollListener);
                    privateExpandScrollListener = null;
                }
            }

            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                privateCardAnimator = null;
                if (privateExpandScrollListener != null && drawerPrivateFooterRoot != null) {
                    drawerPrivateFooterRoot.removeOnLayoutChangeListener(privateExpandScrollListener);
                    privateExpandScrollListener = null;
                }
                if (llPrivateAppsBody == null || cancelled[0]) return;
                ViewGroup.LayoutParams lp = llPrivateAppsBody.getLayoutParams();
                if (lp != null) {
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    llPrivateAppsBody.setLayoutParams(lp);
                }
                llPrivateAppsBody.setAlpha(1f);
                if (scrollToReveal && lvApps != null && drawerPrivateFooterRoot != null) {
                    lvApps.post(new Runnable() {
                        @Override
                        public void run() {
                            if (lvApps == null || drawerPrivateFooterRoot == null) return;
                            int listBottom = lvApps.getHeight() - lvApps.getPaddingBottom();
                            int overflow = drawerPrivateFooterRoot.getBottom() - listBottom;
                            if (overflow > 0) {
                                try {
                                    lvApps.scrollListBy(overflow);
                                } catch (Throwable ignored) {}
                            }
                        }
                    });
                }
            }
        });
        privateCardAnimator = va;
        va.start();
    }

    private void refreshPrivateSpaceCardUi(final boolean scrollToReveal) {
        if (drawerPrivateFooterRoot == null || drawerPrivateCard == null) return;
        boolean hideInWorkTab = (activeDrawerTab == ProfileHelper.TAB_WORK);
        boolean hideWhenLocked = !isPrivateVaultUnlocked && LawnchairPrefsHelper.isPrivateHideWhenLocked(this);
        if (hideInWorkTab || hideWhenLocked) {
            if (privateCardAnimator != null) {
                privateCardAnimator.cancel();
                privateCardAnimator = null;
            }
            drawerPrivateCard.setVisibility(View.GONE);
            return;
        }
        drawerPrivateCard.setVisibility(View.VISIBLE);
        boolean isNight = LauncherTheme.isNightMode(this);
        themePrivateSpaceCard(isNight);

        if (btnPrivateAdd != null) {
            boolean showVaultAdd = isPrivateVaultUnlocked && ProfileHelper.findPrivateProfile(this) == null;
            btnPrivateAdd.setVisibility(showVaultAdd ? View.VISIBLE : View.GONE);
        }
        if (vPrivateDivider != null) {
            vPrivateDivider.setVisibility(isPrivateVaultUnlocked ? View.VISIBLE : View.GONE);
        }
        if (llPrivateAppsBody == null) return;

        if (!isPrivateVaultUnlocked) {
            animatePrivateSpaceBody(false, false);
            return;
        }

        boolean wasBodyVisible = (llPrivateAppsBody.getVisibility() == View.VISIBLE);
        llPrivateAppsBody.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        int cols = LawnchairPrefsHelper.getDrawerColumns(this);
        if (privateAppsList.isEmpty()) {
            TextView tvEmpty = new TextView(this);
            tvEmpty.setText(ProfileHelper.findPrivateProfile(this) == null
                    ? "Tap + above to add apps to Private space"
                    : "No apps installed in Private space");
            tvEmpty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            tvEmpty.setTextColor(LauncherTheme.textSecondary(isNight));
            tvEmpty.setGravity(Gravity.CENTER);
            tvEmpty.setPadding(Math.round(12 * density), Math.round(16 * density),
                    Math.round(12 * density), Math.round(16 * density));
            llPrivateAppsBody.addView(tvEmpty);
        } else {
            int baseDp = cols <= 3 ? 66 : (cols == 4 ? 60 : 54);
            int iconPx = Math.round(baseDp * LawnchairPrefsHelper.getDrawerIconScale(this) * density);
            int primaryText = LauncherTheme.textPrimary(isNight);
            boolean showDots = isNotificationDotsEnabled();
            LayoutInflater inflater = LayoutInflater.from(this);
            int total = privateAppsList.size();
            for (int start = 0; start < total; start += cols) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(Math.round(4 * density), Math.round(4 * density),
                        Math.round(4 * density), Math.round(8 * density));
                for (int c = 0; c < cols; c++) {
                    int idx = start + c;
                    if (idx < total) {
                        final AppInfo app = privateAppsList.get(idx);
                        final View slotView = inflater.inflate(R.layout.item_app_grid, row, false);
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                        slotView.setLayoutParams(lp);
                        slotView.setPadding(Math.round(4 * density), Math.round(4 * density),
                                Math.round(4 * density), Math.round(4 * density));
                        bindDrawerGridSlot(slotView, app, iconPx, primaryText, isNight, showDots, density, false);
                        row.addView(slotView);
                    } else {
                        View spacer = new View(this);
                        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                        row.addView(spacer);
                    }
                }
                llPrivateAppsBody.addView(row);
            }
        }
        if (wasBodyVisible) {
            if (privateCardAnimator != null) {
                privateCardAnimator.cancel();
                privateCardAnimator = null;
            }
            ViewGroup.LayoutParams lp = llPrivateAppsBody.getLayoutParams();
            if (lp != null && lp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                llPrivateAppsBody.setLayoutParams(lp);
            }
            llPrivateAppsBody.setAlpha(1f);
            llPrivateAppsBody.setVisibility(View.VISIBLE);
            if (scrollToReveal && lvApps != null) {
                lvApps.post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            int target = Math.max(0, lvApps.getCount() - 1);
                            lvApps.smoothScrollToPosition(target);
                        } catch (Throwable ignored) {}
                    }
                });
            }
        } else {
            animatePrivateSpaceBody(true, scrollToReveal);
        }
    }

    private void pruneVaultHiddenAppsFromWorkspace(Set<String> hiddenPkgs) {
        if (!hasLoadedInitialWorkspace) return;
        boolean pagesChanged = false;
        for (int p = 0; p < pages.size(); p++) {
            List<LauncherItem> list = pages.get(p);
            if (list == null) continue;
            for (int i = 0; i < list.size(); i++) {
                LauncherItem item = list.get(i);
                if (item == null) continue;
                if (item.type == LauncherItem.TYPE_APP && item.appInfo != null) {
                    if (item.appInfo.isPrivateProfile
                            || (hiddenPkgs != null && hiddenPkgs.contains(item.appInfo.packageName))) {
                        list.set(i, null);
                        pagesChanged = true;
                    }
                } else if (item.type == LauncherItem.TYPE_SHORTCUT && item.shortcutPackage != null) {
                    if (hiddenPkgs != null && hiddenPkgs.contains(item.shortcutPackage)) {
                        list.set(i, null);
                        pagesChanged = true;
                    }
                } else if (item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null) {
                    boolean folderDirty = false;
                    for (int a = item.folderInfo.apps.size() - 1; a >= 0; a--) {
                        AppInfo fApp = item.folderInfo.apps.get(a);
                        if (fApp != null && (fApp.isPrivateProfile
                                || (hiddenPkgs != null && hiddenPkgs.contains(fApp.packageName)))) {
                            item.folderInfo.apps.remove(a);
                            folderDirty = true;
                        }
                    }
                    if (folderDirty) {
                        item.folderInfo.invalidateIconCache();
                        pagesChanged = true;
                    }
                }
            }
        }
        if (pagesChanged) {
            cleanupFoldersOnAllPages();
            pruneEmptyTrailingPages();
            savePages();
            refreshAllPages();
        }
        boolean dockChanged = false;
        for (int i = 0; i < dockApps.size(); i++) {
            AppInfo dApp = dockApps.get(i);
            if (dApp != null && (dApp.isPrivateProfile
                    || (hiddenPkgs != null && hiddenPkgs.contains(dApp.packageName)))) {
                dockApps.set(i, null);
                dockChanged = true;
            }
        }
        if (dockChanged) {
            saveDockApps();
            renderDock();
        }
    }

    private void rebuildDrawerProfilePartitions() {
        personalAppsList.clear();
        workAppsList.clear();
        privateAppsList.clear();
        java.util.Set<String> hiddenPkgs = ProfileHelper.getVaultHiddenPackages(this);
        for (AppInfo a : allLoadedApps) {
            if (a.isPrivateProfile || hiddenPkgs.contains(a.packageName)) {
                privateAppsList.add(a);
            } else if (a.isWorkProfile) {
                workAppsList.add(a);
            } else {
                personalAppsList.add(a);
            }
        }
        pruneVaultHiddenAppsFromWorkspace(hiddenPkgs);
        updateProfileTabVisibilityAndStyle();
        applyActiveDrawerTabList();
        refreshPrivateSpaceCardUi(false);
    }

    private void switchDrawerTab(int tab) {
        activeDrawerTab = tab;
        updateProfileTabVisibilityAndStyle();
        applyActiveDrawerTabList();
        refreshPrivateSpaceCardUi(false);
    }

    private void updateProfileTabVisibilityAndStyle() {
        if (llDrawerProfileTabs == null) return;
        boolean hasWork = !workAppsList.isEmpty() || detectedWorkProfile != null;
        llDrawerProfileTabs.setVisibility(hasWork ? View.VISIBLE : View.GONE);
        if (!hasWork && activeDrawerTab != ProfileHelper.TAB_PERSONAL) {
            activeDrawerTab = ProfileHelper.TAB_PERSONAL;
        }
        if (btnTabWork != null) {
            btnTabWork.setVisibility(hasWork ? View.VISIBLE : View.GONE);
        }
        boolean isNight = LauncherTheme.isNightMode(this);
        float density = getResources().getDisplayMetrics().density;
        int activeFill = LauncherTheme.accentContainer(this, isNight);
        int activeText = LauncherTheme.onAccentContainer(this, isNight);
        int inactFill = isNight ? 0x1AFFFFFF : 0x14000000;
        int inactText = LauncherTheme.textSecondary(isNight);

        TextView[] tabs = {btnTabPersonal, btnTabWork};
        int[] ids = {ProfileHelper.TAB_PERSONAL, ProfileHelper.TAB_WORK};
        for (int i = 0; i < tabs.length; i++) {
            if (tabs[i] == null) continue;
            boolean sel = (activeDrawerTab == ids[i]);
            tabs[i].setBackground(LauncherTheme.makeRoundedRectDrawable(
                    sel ? activeFill : inactFill, Color.TRANSPARENT, 18f * density, 0));
            tabs[i].setTextColor(sel ? activeText : inactText);
        }
        updateWorkProfileBannerUi();
    }

    private void updateWorkProfileBannerUi() {
        if (llWorkProfileBanner == null) return;
        boolean showBanner = (activeDrawerTab == ProfileHelper.TAB_WORK && detectedWorkProfile != null);
        llWorkProfileBanner.setVisibility(showBanner ? View.VISIBLE : View.GONE);
        if (!showBanner) return;
        boolean quiet = ProfileHelper.isQuietModeEnabled(this, detectedWorkProfile);
        boolean isNight = LauncherTheme.isNightMode(this);
        float density = getResources().getDisplayMetrics().density;
        if (tvWorkProfileStatus != null) {
            tvWorkProfileStatus.setText(quiet ? "Work apps paused" : "Work profile active");
            tvWorkProfileStatus.setTextColor(LauncherTheme.textPrimary(isNight));
        }
        if (btnToggleWorkPause != null) {
            btnToggleWorkPause.setText(quiet ? "Turn on" : "Pause");
            btnToggleWorkPause.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    LauncherTheme.accentPrimary(this, isNight), Color.TRANSPARENT, 14f * density, 0));
            btnToggleWorkPause.setTextColor(Color.WHITE);
        }
    }

    private void applyActiveDrawerTabList() {
        appList.clear();
        List<AppInfo> sourceList = (activeDrawerTab == ProfileHelper.TAB_WORK) ? workAppsList : personalAppsList;
        if (isDrawerCategoriesEnabled() && activeDrawerCategory != ProfileHelper.CAT_ALL) {
            for (AppInfo a : sourceList) {
                if (a.appCategory == activeDrawerCategory) {
                    appList.add(a);
                }
            }
            if (appList.isEmpty()) {
                activeDrawerCategory = ProfileHelper.CAT_ALL;
                appList.addAll(sourceList);
            }
        } else {
            appList.addAll(sourceList);
        }
        rebuildDrawerCategoriesBar();
        rebuildDrawerFoldersBar();
        if (tvDrawerAllAppsHeader != null) {
            boolean showHdrs = LawnchairPrefsHelper.isDrawerShowSectionHeaders(this);
            String focusTag = FocusModeHelper.getFocusBadgeText(this);
            String focusSuffix = !focusTag.isEmpty() ? (" • " + focusTag) : "";
            if (isDrawerCategoriesEnabled() && activeDrawerCategory != ProfileHelper.CAT_ALL) {
                tvDrawerAllAppsHeader.setText(ProfileHelper.getCategoryLabel(activeDrawerCategory) + focusSuffix);
                tvDrawerAllAppsHeader.setVisibility(View.VISIBLE);
            } else if (activeDrawerTab == ProfileHelper.TAB_WORK) {
                tvDrawerAllAppsHeader.setText("Work apps" + focusSuffix);
                tvDrawerAllAppsHeader.setVisibility(showHdrs ? View.VISIBLE : View.GONE);
            } else {
                tvDrawerAllAppsHeader.setText("All apps" + focusSuffix);
                tvDrawerAllAppsHeader.setVisibility(showHdrs ? View.VISIBLE : View.GONE);
            }
        }
        if (appAdapter != null) {
            appAdapter.updateList(appList);
            if (etDrawerSearch != null && etDrawerSearch.length() > 0) {
                handleDrawerSearchQueryChanged(etDrawerSearch.getText());
            }
        }
        if (lvApps != null && (etDrawerSearch == null || etDrawerSearch.length() == 0)) {
            lvApps.setSelection(0);
        }
        refreshDrawerPredictions();
        if (drawerScrollbar != null) {
            drawerScrollbar.notifyListChanged();
        }
        refreshPrivateSpaceCardUi(false);
        measureAndUpdateDrawerHeaderHeight();
    }

    private List<AppInfo> computeTopApps(int maxCount) {
        List<AppInfo> source = !personalAppsList.isEmpty() ? personalAppsList : appList;
        return computeTopApps(maxCount, source);
    }

    private List<AppInfo> computeTopApps(int maxCount, List<AppInfo> customSource) {
        List<AppInfo> source = (customSource != null && !customSource.isEmpty())
                ? customSource
                : (!personalAppsList.isEmpty() ? personalAppsList : appList);
        List<AppInfo> candidates = new ArrayList<>();
        if (source == null || source.isEmpty() || maxCount <= 0) return candidates;

        final Map<String, Double> scores = new HashMap<>();
        final Map<String, Long> launchTimes = new HashMap<>();
        try {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            JSONObject obj = new JSONObject(prefs.getString(PREF_KEY_APP_LAUNCH_HISTORY, "{}"));
            long now = System.currentTimeMillis();
            for (AppInfo app : source) {
                if (app == null || app.isSuspended) continue;
                JSONObject e = obj.optJSONObject(app.packageName);
                if (e != null) {
                    int cnt = e.optInt("c", 0);
                    long t = e.optLong("t", 0L);
                    if (t > 0L) {
                        double secondsAgo = Math.max(0.0, (now - t) / 1000.0);
                        // Sub-second recency weighting keeps most recently opened user apps strictly first
                        double score = (1000000.0 / (5.0 + secondsAgo)) + Math.min(cnt, 50);
                        scores.put(app.packageName, score);
                        launchTimes.put(app.packageName, t);
                    }
                }
            }
        } catch (Exception ignored) {}

        final String[] fallbackOrder = new String[]{
                "com.whatsapp", "com.facebook.katana", "com.spotify.music",
                "com.google.android.youtube", "com.android.chrome",
                "com.google.android.apps.photos", "com.android.settings"
        };

        final Set<String> blockedPkgs = LawnchairPrefsHelper.getBlockedSuggestionPackages(this);
        final Set<String> vaultPkgs = ProfileHelper.getVaultHiddenPackages(this);
        Set<String> addedPkgs = new HashSet<>();
        List<AppInfo> sorted = new ArrayList<>(source);
        Collections.sort(sorted, new Comparator<AppInfo>() {
            @Override
            public int compare(AppInfo a, AppInfo b) {
                Double sa = scores.get(a.packageName);
                Double sb = scores.get(b.packageName);
                double va = sa != null ? sa : -1.0;
                double vb = sb != null ? sb : -1.0;
                int scoreCmp = Double.compare(vb, va);
                if (scoreCmp != 0) return scoreCmp;
                long ta = launchTimes.containsKey(a.packageName) ? launchTimes.get(a.packageName) : 0L;
                long tb = launchTimes.containsKey(b.packageName) ? launchTimes.get(b.packageName) : 0L;
                int timeCmp = Long.compare(tb, ta);
                if (timeCmp != 0) return timeCmp;
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        for (AppInfo a : sorted) {
            if (a != null && !a.isSuspended && !a.isPrivateProfile
                    && !blockedPkgs.contains(a.packageName) && !vaultPkgs.contains(a.packageName)
                    && scores.containsKey(a.packageName) && !addedPkgs.contains(a.packageName)) {
                candidates.add(a);
                addedPkgs.add(a.packageName);
                if (candidates.size() >= maxCount) return candidates;
            }
        }
        for (String pkg : fallbackOrder) {
            if (blockedPkgs.contains(pkg) || vaultPkgs.contains(pkg)) continue;
            for (AppInfo match : source) {
                if (match != null && !match.isSuspended && !match.isPrivateProfile
                        && pkg.equals(match.packageName) && !addedPkgs.contains(match.packageName)) {
                    candidates.add(match);
                    addedPkgs.add(match.packageName);
                    if (candidates.size() >= maxCount) return candidates;
                    break;
                }
            }
        }
        for (AppInfo a : source) {
            if (candidates.size() >= maxCount) break;
            if (a != null && !a.isSuspended && !a.isPrivateProfile
                    && !blockedPkgs.contains(a.packageName) && !vaultPkgs.contains(a.packageName)
                    && !addedPkgs.contains(a.packageName)) {
                candidates.add(a);
                addedPkgs.add(a.packageName);
            }
        }
        return candidates;
    }

    private void processPendingAutoAddApps() {
        if (pendingAutoAddPackages.isEmpty() || !isAutoAddAppsEnabled() || isLayoutLocked()) {
            pendingAutoAddPackages.clear();
            return;
        }
        List<String> queue = new ArrayList<>(pendingAutoAddPackages);
        pendingAutoAddPackages.clear();
        boolean anyAdded = false;
        for (String pkg : queue) {
            AppInfo match = findAppByPkg(pkg);
            if (match == null || isAppAlreadyOnWorkspace(pkg)) continue;
            int targetPage = -1;
            int targetSlot = -1;
            for (int p = 0; p < pages.size(); p++) {
                int slot = findFirstEmptySlot(p);
                if (slot != -1) {
                    targetPage = p;
                    targetSlot = slot;
                    break;
                }
            }
            if (targetPage == -1 && pages.size() < 7) {
                targetPage = addNewPage();
                targetSlot = findFirstEmptySlot(targetPage);
            }
            if (targetPage >= 0 && targetSlot >= 0) {
                pages.get(targetPage).set(targetSlot, new LauncherItem(match));
                anyAdded = true;
            }
        }
        if (anyAdded) {
            savePages();
            refreshAllPages();
        }
    }

    private boolean isAppAlreadyOnWorkspace(String pkg) {
        if (pkg == null) return false;
        for (AppInfo d : dockApps) {
            if (d != null && pkg.equals(d.packageName)) return true;
        }
        for (List<LauncherItem> page : pages) {
            for (LauncherItem it : page) {
                if (it == null) continue;
                if (it.type == LauncherItem.TYPE_APP && it.appInfo != null && pkg.equals(it.appInfo.packageName)) return true;
                if (it.type == LauncherItem.TYPE_FOLDER && it.folderInfo != null) {
                    for (AppInfo child : it.folderInfo.apps) {
                        if (child != null && pkg.equals(child.packageName)) return true;
                    }
                }
            }
        }
        return false;
    }

    // ---- Universal Search Helper Rows (Calculator, Inline Shortcuts, Settings, Contacts) ----

    private LinearLayout createQuickAnswerRow(final String expr, final String answer,
                                              boolean isNight, float density, int primaryText) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(10 * density);
        card.setLayoutParams(lp);
        card.setPadding(Math.round(16 * density), Math.round(12 * density), Math.round(16 * density), Math.round(12 * density));
        card.setBackground(LauncherTheme.makeRoundedRectDrawable(
                LauncherTheme.accentContainer(this, isNight), Color.TRANSPARENT, 22f * density, 0));

        TextView tvAns = new TextView(this);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tvAns.setLayoutParams(tlp);
        tvAns.setText(answer);
        tvAns.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        tvAns.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tvAns.setTextColor(LauncherTheme.onAccentContainer(this, isNight));
        card.addView(tvAns);

        TextView tvCopy = new TextView(this);
        tvCopy.setText("Copy");
        tvCopy.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvCopy.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tvCopy.setTextColor(LauncherTheme.onAccentContainer(this, isNight));
        card.addView(tvCopy);

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("Answer", answer.replace("= ", "")));
                    Toast.makeText(MainActivity.this, "Copied " + answer, Toast.LENGTH_SHORT).show();
                }
            }
        });
        return card;
    }

    private LinearLayout createInlineSearchShortcutRow(final AppShortcutHelper.ShortcutEntry sc,
                                                       boolean isNight, float density, int primaryText) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(46 * density));
        lp.topMargin = Math.round(3 * density);
        row.setLayoutParams(lp);
        row.setPadding(Math.round(14 * density), 0, Math.round(14 * density), 0);
        row.setBackground(LauncherTheme.makeRoundedRectDrawable(
                isNight ? 0x1EFFFFFF : 0x10000000, Color.TRANSPARENT, 18f * density, 0));

        ImageView iv = new ImageView(this);
        int px = Math.round(24 * density);
        iv.setLayoutParams(new LinearLayout.LayoutParams(px, px));
        if (sc.icon != null) iv.setImageDrawable(sc.icon);
        row.addView(iv);

        TextView tv = new TextView(this);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMarginStart(Math.round(12 * density));
        tv.setLayoutParams(tlp);
        tv.setText(sc.label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tv.setTextColor(primaryText);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(tv);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideKeyboard(etDrawerSearch);
                launchShortcutGuarded(sc.packageName, sc.id, sc.userHandle, v, "Shortcut unavailable");
            }
        });
        return row;
    }

    private LinearLayout createSettingJumpRow(final UniversalSearchEngine.SettingShortcut st,
                                              boolean isNight, float density, int primaryText) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(52 * density));
        lp.bottomMargin = Math.round(4 * density);
        row.setLayoutParams(lp);
        row.setPadding(Math.round(14 * density), 0, Math.round(14 * density), 0);
        row.setBackground(LauncherTheme.makeRoundedRectDrawable(
                isNight ? 0xFF202226 : 0xFFF5F8FD, Color.TRANSPARENT, 20f * density, 0));

        ImageView iv = new ImageView(this);
        int px = Math.round(22 * density);
        iv.setLayoutParams(new LinearLayout.LayoutParams(px, px));
        iv.setImageResource(R.drawable.ic_settings);
        iv.setColorFilter(LauncherTheme.accentPrimary(this, isNight));
        row.addView(iv);

        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.setMarginStart(Math.round(12 * density));
        cols.setLayoutParams(clp);
        TextView tvTitle = new TextView(this);
        tvTitle.setText(st.title);
        tvTitle.setTextColor(primaryText);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        tvTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        TextView tvSub = new TextView(this);
        tvSub.setText(st.subtitle);
        tvSub.setTextColor(LauncherTheme.textSecondary(isNight));
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        cols.addView(tvTitle);
        cols.addView(tvSub);
        row.addView(cols);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideKeyboard(etDrawerSearch);
                try {
                    Intent stIntent = st.buildIntent();
                    stIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(stIntent);
                } catch (Throwable e) {
                    Toast.makeText(MainActivity.this, "Setting unavailable", Toast.LENGTH_SHORT).show();
                }
            }
        });
        return row;
    }

    private LinearLayout createContactMatchRow(final UniversalSearchEngine.ContactMatch cm,
                                               boolean isNight, float density, int primaryText) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(54 * density));
        lp.bottomMargin = Math.round(4 * density);
        row.setLayoutParams(lp);
        row.setPadding(Math.round(14 * density), 0, Math.round(10 * density), 0);
        row.setBackground(LauncherTheme.makeRoundedRectDrawable(
                isNight ? 0xFF202226 : 0xFFF5F8FD, Color.TRANSPARENT, 20f * density, 0));

        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.VERTICAL);
        cols.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView tvName = new TextView(this);
        tvName.setText(cm.displayName);
        tvName.setTextColor(primaryText);
        tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        tvName.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        TextView tvNum = new TextView(this);
        tvNum.setText(cm.phoneNumber);
        tvNum.setTextColor(LauncherTheme.textSecondary(isNight));
        tvNum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        cols.addView(tvName);
        cols.addView(tvNum);
        row.addView(cols);

        TextView btnCall = new TextView(this);
        btnCall.setText("Call");
        btnCall.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        btnCall.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btnCall.setTextColor(Color.WHITE);
        btnCall.setBackground(LauncherTheme.makeRoundedRectDrawable(
                LauncherTheme.accentPrimary(this, isNight), Color.TRANSPARENT, 14f * density, 0));
        btnCall.setPadding(Math.round(12 * density), Math.round(5 * density), Math.round(12 * density), Math.round(5 * density));
        btnCall.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideKeyboard(etDrawerSearch);
                try {
                    Intent call = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(cm.phoneNumber)));
                    call.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(call);
                } catch (Throwable ignored) {}
            }
        });
        row.addView(btnCall);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hideKeyboard(etDrawerSearch);
                if (cm.lookupUri != null) {
                    try {
                        Intent viewC = new Intent(Intent.ACTION_VIEW, Uri.parse(cm.lookupUri));
                        viewC.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(viewC);
                        return;
                    } catch (Throwable ignored) {}
                }
                try {
                    Intent sms = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(cm.phoneNumber)));
                    sms.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(sms);
                } catch (Throwable ignored) {}
            }
        });
        return row;
    }

    // =========================================================================
    // STANDOUT POWER FEATURES: FOCUS MODES, WIDGET STACKS, ICON PACKS,
    // PER-APP CUSTOMIZER, COVER/SWIPE-UP GESTURES, DRAWER CATEGORIES & FOLDERS
    // =========================================================================

    private void switchHomeFocusMode(int mode) {
        savePages();
        saveDockApps();
        List<AppInfo> fullCatalog = !personalAppsList.isEmpty() ? personalAppsList : appList;
        if (FocusModeHelper.switchFocusMode(this, mode, fullCatalog, getPageSlots())) {
            currentPage = 0;
            if (hsvHomePages != null) {
                hsvHomePages.scrollTo(0, 0);
            }
            loadPages();
            loadDockApps();
            renderDock();
            applyActiveDrawerTabList();
            refreshGlanceDateText();
            updateCustomizationPanelModePills();
            String msg = (mode == FocusModeHelper.MODE_WORK)
                    ? "Work Focus active • distractions muted"
                    : (FocusModeHelper.getModeLabel(mode) + " Focus Mode active");
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        }
    }

    private void applyIconScaleAndLabelSettings() {
        float homeScale = getSavedIconScale();
        float drawerScale = LawnchairPrefsHelper.getDrawerIconScale(this);
        int drawerCols = LawnchairPrefsHelper.getDrawerColumns(this);
        boolean hide = isHideHomeLabelsEnabled();
        float lScale = LawnchairPrefsHelper.getLabelScale(this);
        boolean twoLines = LawnchairPrefsHelper.isShowLongAppNamesEnabled(this);
        boolean iconShadow = LawnchairPrefsHelper.isIconShadowEnabled(this);
        for (HomeItemAdapter a : pageAdapters) {
            a.setIconScale(homeScale);
            a.setHideLabels(hide);
            a.setLabelScale(lScale);
            a.setTwoLineLabels(twoLines);
            a.setIconShadow(iconShadow);
        }
        renderDock();
        if (appAdapter != null) {
            appAdapter.setNumColumns(drawerCols);
            appAdapter.setIconScale(drawerScale);
            appAdapter.setLabelScale(lScale);
            appAdapter.setTwoLineLabels(twoLines);
        }
    }

    private void applyDrawerLayoutOrder() {
        if (appDrawer == null) return;
        View gridFrame = findViewById(R.id.drawer_grid_frame);
        if (drawerDragHandle == null || drawerSearchBar == null || gridFrame == null) return;
        boolean bottom = isDrawerBottomSearchEnabled();
        float density = getResources().getDisplayMetrics().density;
        int topSheetMargin = Math.max(Math.round(28 * density), currentStatusBarTopPx);
        if (appDrawer.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) appDrawer.getLayoutParams();
            if (flp.topMargin != topSheetMargin) {
                flp.topMargin = topSheetMargin;
                appDrawer.setLayoutParams(flp);
            }
        }
        appDrawer.setPadding(0, 0, 0, 0);

        if (drawerSearchOverlayHeader != null) {
            if (drawerSearchOverlayHeader.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams hlp = (FrameLayout.LayoutParams) drawerSearchOverlayHeader.getLayoutParams();
                int wantGravity = bottom ? Gravity.BOTTOM : Gravity.TOP;
                if (hlp.gravity != wantGravity) {
                    hlp.gravity = wantGravity;
                    drawerSearchOverlayHeader.setLayoutParams(hlp);
                }
            }
            if (bottom) {
                drawerSearchOverlayHeader.setPadding(
                        0, Math.round(14 * density), 0, Math.max(0, currentNavBarHeight) + Math.round(8 * density));
            } else {
                drawerSearchOverlayHeader.setPadding(
                        0, Math.round(4 * density), 0, Math.round(14 * density));
            }
            drawerSearchOverlayHeader.setBackground(
                    LauncherTheme.makeDrawerHeaderScrimDrawable(this, LauncherTheme.isNightMode(this), bottom));

            if (lastAppliedDrawerBottomOrder == null || lastAppliedDrawerBottomOrder != bottom) {
                lastAppliedDrawerBottomOrder = bottom;
                drawerSearchOverlayHeader.removeAllViews();
                if (bottom) {
                    if (drawerGoogleWidgetContainer != null) drawerSearchOverlayHeader.addView(drawerGoogleWidgetContainer);
                    drawerSearchOverlayHeader.addView(drawerSearchBar);
                    drawerSearchOverlayHeader.addView(drawerDragHandle);
                } else {
                    drawerSearchOverlayHeader.addView(drawerDragHandle);
                    drawerSearchOverlayHeader.addView(drawerSearchBar);
                    if (drawerGoogleWidgetContainer != null) drawerSearchOverlayHeader.addView(drawerGoogleWidgetContainer);
                }
            }
        }
        syncDrawerListInsetsForFloatingHeader();
    }

    private void syncDrawerListInsetsForFloatingHeader() {
        float density = getResources().getDisplayMetrics().density;
        boolean bottom = isDrawerBottomSearchEnabled();
        int safeBottom = Math.max(0, currentNavBarHeight);
        int overlayH = 0;
        if (drawerSearchOverlayHeader != null) {
            overlayH = drawerSearchOverlayHeader.getHeight();
            if (overlayH <= 0) {
                overlayH = drawerSearchOverlayHeader.getMeasuredHeight();
            }
        }
        int topPad;
        int botPad;
        if (bottom) {
            topPad = Math.round(14 * density);
            botPad = (overlayH > 0)
                    ? overlayH + Math.round(4 * density)
                    : safeBottom + Math.round(90 * density);
        } else {
            topPad = (overlayH > 0)
                    ? Math.max(Math.round(88 * density), overlayH - Math.round(6 * density))
                    : Math.round(92 * density);
            botPad = safeBottom + Math.round(16 * density);
        }
        if (lvApps != null && (lvApps.getPaddingTop() != topPad || lvApps.getPaddingBottom() != botPad
                || lvApps.getPaddingLeft() != 0 || lvApps.getPaddingRight() != 0)) {
            lvApps.setPadding(0, topPad, 0, botPad);
            lvApps.setClipToPadding(false);
        }
        if (svDrawerSearchResults != null && (svDrawerSearchResults.getPaddingTop() != topPad
                || svDrawerSearchResults.getPaddingBottom() != botPad)) {
            svDrawerSearchResults.setPadding(
                    svDrawerSearchResults.getPaddingLeft(),
                    topPad,
                    svDrawerSearchResults.getPaddingRight(),
                    botPad);
            svDrawerSearchResults.setClipToPadding(false);
        }
        if (drawerScrollbar != null) {
            drawerScrollbar.setTopInsetPx(topPad + Math.round(4 * density));
            drawerScrollbar.setBottomInsetPx(botPad);
        }
    }

    private void launchActiveSearchProviderRoot(boolean fromDrawer) {
        int p = UniversalSearchEngine.getActiveSearchProvider(this);
        if (p == UniversalSearchEngine.PROVIDER_GOOGLE) {
            openGoogleApp();
        } else if (p == UniversalSearchEngine.PROVIDER_LOCAL_ONLY) {
            if (fromDrawer) {
                focusDrawerSearchInput();
            } else {
                executeGestureAction(GESTURE_ACTION_OPEN_SEARCH);
            }
        } else {
            openGoogleWebSearch("");
        }
    }

    private void syncDrawerActionButtonsVisibility(boolean hasQuery) {
        int p = UniversalSearchEngine.getActiveSearchProvider(this);
        boolean isGoogle = (p == UniversalSearchEngine.PROVIDER_GOOGLE);
        boolean isLocalOnly = (p == UniversalSearchEngine.PROVIDER_LOCAL_ONLY);
        boolean showGeminiDrawer = LawnchairPrefsHelper.isDrawerShowGemini(this);
        boolean showVoice = LawnchairPrefsHelper.isSearchShowVoice(this);
        boolean showLens = LawnchairPrefsHelper.isSearchShowLens(this);
        if (btnDrawerGemini != null) {
            btnDrawerGemini.setVisibility((hasQuery || !isGoogle || !showGeminiDrawer) ? View.GONE : View.VISIBLE);
        }
        if (btnDrawerMic != null) {
            btnDrawerMic.setVisibility((hasQuery || isLocalOnly || !showVoice) ? View.GONE : View.VISIBLE);
        }
        if (btnDrawerLens != null) {
            btnDrawerLens.setVisibility((hasQuery || !isGoogle || !showLens) ? View.GONE : View.VISIBLE);
        }
        if (btnCloseDrawer != null) {
            btnCloseDrawer.setVisibility(hasQuery ? View.VISIBLE : View.GONE);
            btnCloseDrawer.setImageResource(R.drawable.ic_close);
            btnCloseDrawer.setContentDescription("Clear search");
        }
    }

    private void applyProviderIconStyle(ImageView iv, int iconRes, String desc, boolean tintMuted, int mutedTint) {
        if (iv == null) return;
        iv.setImageResource(iconRes);
        iv.setContentDescription(desc);
        if (tintMuted) {
            iv.setColorFilter(mutedTint);
        } else {
            iv.clearColorFilter();
        }
    }

    private void syncSearchBarProviderHint() {
        int p = UniversalSearchEngine.getActiveSearchProvider(this);
        String pName = UniversalSearchEngine.getSearchProviderLabel(p);
        int iconRes = UniversalSearchEngine.getSearchProviderIconRes(p);
        boolean isGoogle = (p == UniversalSearchEngine.PROVIDER_GOOGLE);
        boolean isLocalOnly = (p == UniversalSearchEngine.PROVIDER_LOCAL_ONLY);
        boolean isNightNow = LauncherTheme.isNightMode(this);
        boolean pixelClean = LauncherTheme.getActiveSurfaceStyle(this) == LauncherTheme.SURFACE_PIXEL_CLEAN;
        int mutedTint = LauncherTheme.iconSecondary(isNightNow);
        int pixelCleanTint = isNightNow ? 0xFFE3E3E3 : 0xFF444746;

        String hint = isLocalOnly
                ? "Search apps, math & commands"
                : (isGoogle ? "Search web and more" : "Search " + pName + " & more");
        if (etDrawerSearch != null) {
            etDrawerSearch.setHint(hint);
        }
        applyProviderIconStyle(ivDrawerSearchIcon, iconRes, pName, isLocalOnly || pixelClean,
                pixelClean ? pixelCleanTint : mutedTint);
        if (btnDrawerMic != null) {
            if (isGoogle && !pixelClean) btnDrawerMic.clearColorFilter();
            else btnDrawerMic.setColorFilter(pixelClean ? pixelCleanTint : mutedTint);
        }
        if (btnDrawerLens != null) {
            if (isGoogle && !pixelClean) btnDrawerLens.clearColorFilter();
            else btnDrawerLens.setColorFilter(pixelClean ? pixelCleanTint : mutedTint);
        }
        if (btnDrawerGemini != null && pixelClean) {
            btnDrawerGemini.setColorFilter(pixelCleanTint);
        }
        syncDrawerActionButtonsVisibility(etDrawerSearch != null && etDrawerSearch.length() > 0);
        syncDrawerSearchCapsuleMode(false);

        boolean homeGlass = LauncherTheme.isLiquidGlass(this);
        int homeGlassTint = isNightNow ? 0xFFF7FAFF : 0xFF202834;
        applyProviderIconStyle((ImageView) findViewById(R.id.btn_google_g), iconRes, pName, isLocalOnly,
                homeGlass ? homeGlassTint : mutedTint);
        View ivHomeAi = findViewById(R.id.btn_ai_mode);
        if (ivHomeAi != null) {
            ivHomeAi.setVisibility((isGoogle && LawnchairPrefsHelper.isSearchShowGemini(this)) ? View.VISIBLE : View.GONE);
        }
        ImageView ivHomeMic = findViewById(R.id.btn_voice_search);
        if (ivHomeMic != null) {
            ivHomeMic.setVisibility((!isLocalOnly && LawnchairPrefsHelper.isSearchShowVoice(this)) ? View.VISIBLE : View.GONE);
            if (homeGlass) ivHomeMic.setColorFilter(homeGlassTint);
            else if (isGoogle) ivHomeMic.clearColorFilter();
            else ivHomeMic.setColorFilter(mutedTint);
        }
        ImageView ivHomeLens = findViewById(R.id.btn_lens);
        if (ivHomeLens != null) {
            ivHomeLens.setVisibility((isGoogle && LawnchairPrefsHelper.isSearchShowLens(this)) ? View.VISIBLE : View.GONE);
            if (homeGlass) ivHomeLens.setColorFilter(homeGlassTint);
            else ivHomeLens.clearColorFilter();
        }
        TextView tvHomeHint = findViewById(R.id.tv_search_hint);
        if (tvHomeHint != null) {
            tvHomeHint.setText(isGoogle ? "" : pName);
        }
    }

    private LinearLayout createQuickCommandRow(final UniversalSearchEngine.QuickCommand cmd,
                                               boolean isNight, float density, int primaryText) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(8 * density);
        card.setLayoutParams(lp);
        card.setPadding(Math.round(14 * density), Math.round(11 * density), Math.round(14 * density), Math.round(11 * density));
        card.setBackground(LauncherTheme.makeRoundedRectDrawable(
                LauncherTheme.accentContainer(this, isNight), Color.TRANSPARENT, 20f * density, 0));

        ImageView iv = new ImageView(this);
        int icPx = Math.round(22 * density);
        iv.setLayoutParams(new LinearLayout.LayoutParams(icPx, icPx));
        iv.setImageResource(R.drawable.ic_bolt);
        iv.setColorFilter(LauncherTheme.onAccentContainer(this, isNight));
        card.addView(iv);

        LinearLayout cols = new LinearLayout(this);
        cols.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.setMarginStart(Math.round(12 * density));
        cols.setLayoutParams(clp);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(cmd.title);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        tvTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tvTitle.setTextColor(LauncherTheme.onAccentContainer(this, isNight));

        TextView tvSub = new TextView(this);
        tvSub.setText(cmd.subtitle);
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvSub.setTextColor(LauncherTheme.onAccentContainer(this, isNight));
        cols.addView(tvTitle);
        cols.addView(tvSub);
        card.addView(cols);

        TextView badge = new TextView(this);
        badge.setText("Run");
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        badge.setTextColor(Color.WHITE);
        badge.setBackground(LauncherTheme.makeRoundedRectDrawable(
                LauncherTheme.accentPrimary(this, isNight), Color.TRANSPARENT, 14f * density, 0));
        badge.setPadding(Math.round(12 * density), Math.round(5 * density), Math.round(12 * density), Math.round(5 * density));
        card.addView(badge);

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                executeQuickCommand(cmd);
            }
        });
        return card;
    }

    private void executeQuickCommand(UniversalSearchEngine.QuickCommand cmd) {
        if (cmd == null) return;
        hideKeyboard(etDrawerSearch);
        if (cmd.type == UniversalSearchEngine.QuickCommand.CMD_TOGGLE_TORCH) {
            if (atAGlanceEngine != null) {
                boolean ok = atAGlanceEngine.toggleTorch();
                refreshGlanceDateText();
                Toast.makeText(this, ok
                        ? (atAGlanceEngine.isTorchActive() ? "Flashlight ON" : "Flashlight OFF")
                        : "Flashlight unavailable", Toast.LENGTH_SHORT).show();
            }
        } else if (cmd.type == UniversalSearchEngine.QuickCommand.CMD_SET_TIMER) {
            try {
                startActivity(UniversalSearchEngine.buildTimerIntent(cmd.arg1));
            } catch (Throwable t) {
                Toast.makeText(this, "No Clock timer app available", Toast.LENGTH_SHORT).show();
            }
        } else if (cmd.type == UniversalSearchEngine.QuickCommand.CMD_SET_ALARM) {
            try {
                startActivity(UniversalSearchEngine.buildAlarmIntent(cmd.arg1, cmd.arg2));
            } catch (Throwable t) {
                Toast.makeText(this, "No Clock alarm app available", Toast.LENGTH_SHORT).show();
            }
        } else if (cmd.type == UniversalSearchEngine.QuickCommand.CMD_SWITCH_FOCUS_MODE) {
            switchHomeFocusMode(cmd.arg1);
            closeAppDrawer();
        }
    }

    // ---- Smart Categories & App Drawer Folders ----

    private void rebuildDrawerCategoriesBar() {
        if (hsvDrawerCategories == null || llDrawerCategories == null) return;
        if (!isDrawerCategoriesEnabled()) {
            hsvDrawerCategories.setVisibility(View.GONE);
            measureAndUpdateDrawerHeaderHeight();
            return;
        }
        List<AppInfo> baseList = (activeDrawerTab == ProfileHelper.TAB_WORK)
                ? workAppsList
                : personalAppsList;

        int[] counts = new int[7];
        for (AppInfo a : baseList) {
            counts[ProfileHelper.CAT_ALL]++;
            if (a.appCategory >= 1 && a.appCategory < counts.length) {
                counts[a.appCategory]++;
            }
        }
        llDrawerCategories.removeAllViews();
        boolean isNight = LauncherTheme.isNightMode(this);
        float density = getResources().getDisplayMetrics().density;
        int actFill = LauncherTheme.accentPrimary(this, isNight);
        int inactFill = isNight ? 0x26FFFFFF : 0x16000000;
        int inactText = LauncherTheme.textPrimary(isNight);
        int pillH = Math.round(32 * density);

        int[] cats = {
                ProfileHelper.CAT_ALL, ProfileHelper.CAT_SOCIAL, ProfileHelper.CAT_MEDIA,
                ProfileHelper.CAT_PRODUCTIVITY, ProfileHelper.CAT_GAMES, ProfileHelper.CAT_FINANCE, ProfileHelper.CAT_TOOLS
        };
        int chipAdded = 0;
        for (int cat : cats) {
            if (cat != ProfileHelper.CAT_ALL && counts[cat] < 1) continue;
            final int targetCat = cat;
            TextView tv = new TextView(this);
            boolean on = (activeDrawerCategory == cat);
            String text = ProfileHelper.getCategoryLabel(cat) + (cat == ProfileHelper.CAT_ALL ? "" : " (" + counts[cat] + ")");
            tv.setText(text);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tv.setTypeface(Typeface.create("sans-serif-medium", on ? Typeface.BOLD : Typeface.NORMAL));
            tv.setTextColor(on ? Color.WHITE : inactText);
            tv.setGravity(Gravity.CENTER);
            if (!on && LauncherTheme.isLiquidGlass(this)) {
                tv.setBackground(LauncherTheme.makeSurfaceCardDrawable(this, isNight, 16f));
            } else {
                tv.setBackground(LauncherTheme.makeRoundedRectDrawable(on ? actFill : inactFill, Color.TRANSPARENT, 16f * density, 0));
            }
            tv.setPadding(Math.round(12 * density), 0, Math.round(12 * density), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, pillH);
            lp.setMarginEnd(Math.round(6 * density));
            tv.setLayoutParams(lp);
            tv.setClickable(true);
            tv.setFocusable(true);
            tv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    activeDrawerCategory = targetCat;
                    applyActiveDrawerTabList();
                }
            });
            llDrawerCategories.addView(tv);
            chipAdded++;
        }
        if (activeDrawerTab == ProfileHelper.TAB_PERSONAL) {
            TextView inlineAddFolder = new TextView(this);
            inlineAddFolder.setText("+ Folder");
            inlineAddFolder.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            inlineAddFolder.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            inlineAddFolder.setTextColor(LauncherTheme.accentPrimary(this, isNight));
            inlineAddFolder.setGravity(Gravity.CENTER);
            inlineAddFolder.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    LauncherTheme.accentContainer(this, isNight), Color.TRANSPARENT, 16f * density, 0));
            inlineAddFolder.setPadding(Math.round(11 * density), 0, Math.round(11 * density), 0);
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, pillH);
            flp.setMarginStart(Math.round(2 * density));
            inlineAddFolder.setLayoutParams(flp);
            inlineAddFolder.setClickable(true);
            inlineAddFolder.setFocusable(true);
            inlineAddFolder.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showCreateDrawerFolderDialog();
                }
            });
            llDrawerCategories.addView(inlineAddFolder);
            chipAdded++;
        }
        hsvDrawerCategories.setVisibility(chipAdded > 1 ? View.VISIBLE : View.GONE);
        measureAndUpdateDrawerHeaderHeight();
    }

    private void rebuildDrawerFoldersBar() {
        if (hsvDrawerFolders == null || llDrawerFolders == null) return;
        if (!isDrawerCategoriesEnabled() || activeDrawerTab != ProfileHelper.TAB_PERSONAL) {
            hsvDrawerFolders.setVisibility(View.GONE);
            measureAndUpdateDrawerHeaderHeight();
            return;
        }
        List<IconPackHelper.DrawerFolderSpec> specs = IconPackHelper.loadDrawerFolders(this);
        llDrawerFolders.removeAllViews();
        if (specs.isEmpty()) {
            hsvDrawerFolders.setVisibility(View.GONE);
            measureAndUpdateDrawerHeaderHeight();
            return;
        }
        boolean isNight = LauncherTheme.isNightMode(this);
        float density = getResources().getDisplayMetrics().density;
        int pillFill = LauncherTheme.cardSurfaceColor(this, isNight);
        int pillStroke = LauncherTheme.cardStrokeColor(this, isNight);
        int textCol = LauncherTheme.textPrimary(isNight);
        int pillH = Math.round(34 * density);

        boolean prunedAny = false;
        List<IconPackHelper.DrawerFolderSpec> cleanedSpecs = new ArrayList<>();
        for (final IconPackHelper.DrawerFolderSpec spec : specs) {
            final FolderInfo fi = new FolderInfo(spec.id, spec.name);
            List<String> validKeys = new ArrayList<>();
            Set<String> seenApps = new HashSet<>();
            for (String ck : spec.componentKeys) {
                if (ck == null || ck.isEmpty() || seenApps.contains(ck)) {
                    prunedAny = true;
                    continue;
                }
                int slash = ck.indexOf('/');
                String p = slash > 0 ? ck.substring(0, slash) : ck;
                String a = (slash > 0 && slash + 1 < ck.length()) ? ck.substring(slash + 1) : "";
                AppInfo match = findApp(p, a);
                if (match == null) match = findAppByPkg(p);
                if (match != null) {
                    String canonKey = IconPackHelper.makeComponentKey(match.packageName, match.activityName);
                    if (seenApps.add(canonKey)) {
                        fi.apps.add(match);
                        validKeys.add(canonKey);
                    }
                    if (!canonKey.equals(ck)) prunedAny = true;
                } else if (!hasLoadedInitialWorkspace) {
                    validKeys.add(ck);
                    seenApps.add(ck);
                } else {
                    prunedAny = true;
                }
            }
            if (fi.apps.isEmpty()) {
                if (hasLoadedInitialWorkspace) {
                    prunedAny = true;
                    continue;
                } else {
                    cleanedSpecs.add(spec);
                    continue;
                }
            }
            spec.componentKeys.clear();
            spec.componentKeys.addAll(validKeys);
            cleanedSpecs.add(spec);

            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            if (LauncherTheme.isLiquidGlass(this)) {
                chip.setBackground(LauncherTheme.makeSurfaceCardDrawable(this, isNight, 17f));
            } else {
                chip.setBackground(LauncherTheme.makeRoundedRectDrawable(pillFill, pillStroke, 17f * density, 0.8f * density));
            }
            chip.setPadding(Math.round(7 * density), 0, Math.round(12 * density), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, pillH);
            lp.setMarginEnd(Math.round(8 * density));
            chip.setLayoutParams(lp);
            chip.setClickable(true);
            chip.setFocusable(true);

            ImageView iv = new ImageView(this);
            int icPx = Math.round(22 * density);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(icPx, icPx);
            ilp.setMarginEnd(Math.round(6 * density));
            iv.setLayoutParams(ilp);
            iv.setImageDrawable(fi.createIcon(this, isThemedIconsEnabled()));
            chip.addView(iv);

            TextView tv = new TextView(this);
            tv.setText(fi.name + " (" + fi.apps.size() + ")");
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tv.setTextColor(textCol);
            tv.setSingleLine(true);
            chip.addView(tv);

            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showFolderPopup(v, fi, -1, -1);
                }
            });
            chip.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    showDrawerFolderOptionsDialog(spec);
                    return true;
                }
            });
            llDrawerFolders.addView(chip);
        }

        if (prunedAny && hasLoadedInitialWorkspace) {
            IconPackHelper.saveDrawerFolders(this, cleanedSpecs);
        }
        hsvDrawerFolders.setVisibility(View.VISIBLE);
        measureAndUpdateDrawerHeaderHeight();
    }

    private void showDrawerFolderOptionsDialog(final IconPackHelper.DrawerFolderSpec spec) {
        if (spec == null) return;
        final List<IconPackHelper.DrawerFolderSpec> list = IconPackHelper.loadDrawerFolders(this);
        int foundIdx = -1;
        for (int i = 0; i < list.size(); i++) {
            if (spec.id.equals(list.get(i).id)) {
                foundIdx = i;
                break;
            }
        }
        if (foundIdx < 0) return;
        final int idx = foundIdx;
        final List<String> opts = new ArrayList<>();
        opts.add("Edit Apps (Add / Remove)");
        opts.add("Rename Folder");
        opts.add("Sort Apps A\u2013Z");
        if (idx > 0) opts.add("Move Left");
        if (idx < list.size() - 1) opts.add("Move Right");
        opts.add("Add Folder to Home");
        opts.add("Delete Drawer Folder");

        new AlertDialog.Builder(this)
                .setTitle(spec.name)
                .setItems(opts.toArray(new CharSequence[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String chosen = opts.get(which);
                        if ("Edit Apps (Add / Remove)".equals(chosen)) {
                            showEditDrawerFolderAppsDialog(list.get(idx));
                        } else if ("Rename Folder".equals(chosen)) {
                            final EditText et = new EditText(MainActivity.this);
                            et.setSingleLine(true);
                            et.setText(spec.name);
                            et.setSelection(et.getText().length());
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle("Rename Drawer Folder")
                                    .setView(et)
                                    .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(DialogInterface d, int w) {
                                            String nn = et.getText().toString().trim();
                                            if (!nn.isEmpty()) {
                                                list.get(idx).name = nn;
                                                IconPackHelper.saveDrawerFolders(MainActivity.this, list);
                                                rebuildDrawerFoldersBar();
                                            }
                                        }
                                    })
                                    .setNegativeButton("Cancel", null)
                                    .show();
                        } else if ("Sort Apps A\u2013Z".equals(chosen)) {
                            IconPackHelper.DrawerFolderSpec target = list.get(idx);
                            Collections.sort(target.componentKeys, new Comparator<String>() {
                                @Override
                                public int compare(String k1, String k2) {
                                    AppInfo a1 = resolveComponentKey(k1);
                                    AppInfo a2 = resolveComponentKey(k2);
                                    String l1 = a1 != null ? a1.label : k1;
                                    String l2 = a2 != null ? a2.label : k2;
                                    return l1.compareToIgnoreCase(l2);
                                }
                            });
                            IconPackHelper.saveDrawerFolders(MainActivity.this, list);
                            rebuildDrawerFoldersBar();
                            Toast.makeText(MainActivity.this, "Sorted " + spec.name + " A\u2013Z", Toast.LENGTH_SHORT).show();
                        } else if ("Move Left".equals(chosen) && idx > 0) {
                            Collections.swap(list, idx, idx - 1);
                            IconPackHelper.saveDrawerFolders(MainActivity.this, list);
                            rebuildDrawerFoldersBar();
                        } else if ("Move Right".equals(chosen) && idx < list.size() - 1) {
                            Collections.swap(list, idx, idx + 1);
                            IconPackHelper.saveDrawerFolders(MainActivity.this, list);
                            rebuildDrawerFoldersBar();
                        } else if ("Add Folder to Home".equals(chosen)) {
                            FolderInfo homeFolder = new FolderInfo(UUID.randomUUID().toString(), spec.name);
                            for (String ck : spec.componentKeys) {
                                AppInfo app = resolveComponentKey(ck);
                                if (app != null) homeFolder.apps.add(app);
                            }
                            if (!homeFolder.apps.isEmpty()) {
                                int slot = findFirstEmptySlot(currentPage);
                                if (slot == -1) {
                                    int np = addNewPage();
                                    currentPage = np;
                                    slot = 0;
                                }
                                pages.get(currentPage).set(slot, new LauncherItem(homeFolder));
                                savePages();
                                refreshAllPages();
                                closeAppDrawer();
                                Toast.makeText(MainActivity.this, "Added folder \"" + spec.name + "\" to Home", Toast.LENGTH_SHORT).show();
                            }
                        } else if ("Delete Drawer Folder".equals(chosen)) {
                            list.remove(idx);
                            IconPackHelper.saveDrawerFolders(MainActivity.this, list);
                            rebuildDrawerFoldersBar();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private AppInfo resolveComponentKey(String ck) {
        if (ck == null || ck.isEmpty()) return null;
        int slash = ck.indexOf('/');
        String p = slash > 0 ? ck.substring(0, slash) : ck;
        String a = (slash > 0 && slash + 1 < ck.length()) ? ck.substring(slash + 1) : "";
        AppInfo match = findApp(p, a);
        return match != null ? match : findAppByPkg(p);
    }

    private void showEditDrawerFolderAppsDialog(final IconPackHelper.DrawerFolderSpec targetSpec) {
        final List<AppInfo> source = new ArrayList<>(personalAppsList);
        if (source.isEmpty()) return;
        Collections.sort(source);
        final Set<String> currentSet = new HashSet<>(targetSpec.componentKeys);
        final String[] names = new String[source.size()];
        final boolean[] checked = new boolean[source.size()];
        for (int i = 0; i < source.size(); i++) {
            names[i] = source.get(i).label;
            String key = IconPackHelper.makeComponentKey(source.get(i).packageName, source.get(i).activityName);
            checked[i] = currentSet.contains(key);
        }
        new AlertDialog.Builder(this)
                .setTitle("Organize Apps in " + targetSpec.name)
                .setMultiChoiceItems(names, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        checked[which] = isChecked;
                    }
                })
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        List<String> updatedKeys = new ArrayList<>();
                        Set<String> checkedKeySet = new HashSet<>();
                        for (int i = 0; i < checked.length; i++) {
                            if (checked[i]) {
                                checkedKeySet.add(IconPackHelper.makeComponentKey(source.get(i).packageName, source.get(i).activityName));
                            }
                        }
                        // Keep existing ordering for already-present apps, then append newly added apps A-Z
                        for (String existingKey : targetSpec.componentKeys) {
                            if (checkedKeySet.remove(existingKey)) {
                                updatedKeys.add(existingKey);
                            }
                        }
                        for (int i = 0; i < checked.length; i++) {
                            if (checked[i]) {
                                String k = IconPackHelper.makeComponentKey(source.get(i).packageName, source.get(i).activityName);
                                if (checkedKeySet.remove(k)) {
                                    updatedKeys.add(k);
                                }
                            }
                        }
                        List<IconPackHelper.DrawerFolderSpec> all = IconPackHelper.loadDrawerFolders(MainActivity.this);
                        for (int k = all.size() - 1; k >= 0; k--) {
                            if (targetSpec.id.equals(all.get(k).id)) {
                                if (updatedKeys.isEmpty()) {
                                    all.remove(k);
                                } else {
                                    all.get(k).componentKeys.clear();
                                    all.get(k).componentKeys.addAll(updatedKeys);
                                }
                                break;
                            }
                        }
                        IconPackHelper.saveDrawerFolders(MainActivity.this, all);
                        rebuildDrawerFoldersBar();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showDrawerFolderAppActionDialog(
            final AppInfo app, final FolderInfo folder, final View anchorView, final FloatingGlassPopup folderPopup) {
        if (app == null || folder == null || folder.id == null) return;
        final String[] actions = new String[]{"Move to First", "Remove from Folder", "Add to Home", "App Info"};
        new AlertDialog.Builder(this)
                .setTitle(app.label)
                .setItems(actions, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String key = IconPackHelper.makeComponentKey(app.packageName, app.activityName);
                        if (which == 0 || which == 1) {
                            List<IconPackHelper.DrawerFolderSpec> specs = IconPackHelper.loadDrawerFolders(MainActivity.this);
                            FolderInfo updatedFolder = null;
                            for (int i = specs.size() - 1; i >= 0; i--) {
                                IconPackHelper.DrawerFolderSpec sp = specs.get(i);
                                if (!folder.id.equals(sp.id)) continue;
                                sp.componentKeys.remove(key);
                                if (which == 0) {
                                    sp.componentKeys.add(0, key);
                                }
                                if (sp.componentKeys.isEmpty()) {
                                    specs.remove(i);
                                } else {
                                    updatedFolder = new FolderInfo(sp.id, sp.name);
                                    for (String ck : sp.componentKeys) {
                                        AppInfo resolved = resolveComponentKey(ck);
                                        if (resolved != null) updatedFolder.apps.add(resolved);
                                    }
                                }
                                break;
                            }
                            IconPackHelper.saveDrawerFolders(MainActivity.this, specs);
                            rebuildDrawerFoldersBar();
                            try {
                                if (folderPopup != null && folderPopup.isShowing()) folderPopup.dismiss();
                            } catch (Exception ignored) {}
                            if (updatedFolder != null && !updatedFolder.apps.isEmpty()) {
                                showFolderPopup(anchorView, updatedFolder, -1, -1);
                            }
                        } else if (which == 2) {
                            try {
                                if (folderPopup != null && folderPopup.isShowing()) folderPopup.dismiss();
                            } catch (Exception ignored) {}
                            addItemToCurrentPage(new LauncherItem(app));
                            closeAppDrawer();
                        } else if (which == 3) {
                            try {
                                if (folderPopup != null && folderPopup.isShowing()) folderPopup.dismiss();
                            } catch (Exception ignored) {}
                            try {
                                Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                                intent.setData(Uri.parse("package:" + app.packageName));
                                startActivity(intent);
                            } catch (Exception ignored) {}
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showCreateDrawerFolderDialog() {
        final List<AppInfo> source = new ArrayList<>(personalAppsList);
        if (source.isEmpty()) return;
        Collections.sort(source);
        final String[] names = new String[source.size()];
        final boolean[] checked = new boolean[source.size()];
        for (int i = 0; i < source.size(); i++) names[i] = source.get(i).label;

        new AlertDialog.Builder(this)
                .setTitle("Pick Apps for Drawer Folder")
                .setMultiChoiceItems(names, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        checked[which] = isChecked;
                    }
                })
                .setPositiveButton("Next", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        final List<String> keys = new ArrayList<>();
                        Set<String> seen = new HashSet<>();
                        for (int i = 0; i < checked.length; i++) {
                            if (checked[i]) {
                                String ck = IconPackHelper.makeComponentKey(source.get(i).packageName, source.get(i).activityName);
                                if (seen.add(ck)) keys.add(ck);
                            }
                        }
                        if (keys.isEmpty()) {
                            Toast.makeText(MainActivity.this, "Select at least 1 app", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        final EditText et = new EditText(MainActivity.this);
                        et.setHint("Folder name");
                        et.setSingleLine(true);
                        et.setText("Favorites");
                        et.setSelection(et.getText().length());
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("Name Drawer Folder")
                                .setView(et)
                                .setPositiveButton("Create", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d2, int w2) {
                                        String fname = et.getText().toString().trim();
                                        if (fname.isEmpty()) fname = "Folder";
                                        List<IconPackHelper.DrawerFolderSpec> cur = IconPackHelper.loadDrawerFolders(MainActivity.this);
                                        IconPackHelper.DrawerFolderSpec spec = new IconPackHelper.DrawerFolderSpec(
                                                UUID.randomUUID().toString(), fname);
                                        spec.componentKeys.addAll(keys);
                                        cur.add(spec);
                                        IconPackHelper.saveDrawerFolders(MainActivity.this, cur);
                                        rebuildDrawerFoldersBar();
                                    }
                                })
                                .setNegativeButton("Cancel", null)
                                .show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---- 3rd-Party APK Icon Pack Picker & Per-App Customization ----

    private void updateIconPackSummaryLabel(TextView tv) {
        if (tv == null) return;
        String activePkg = IconPackHelper.getActiveIconPackPackage(this);
        if (activePkg.isEmpty()) {
            tv.setText("System Default • Adaptive Shapes");
        } else {
            tv.setText(getAppLabel(getPackageManager(), activePkg) + " (Smart Hybrid Mask)");
        }
    }

    private void showIconPackPickerDialog(final TextView statusLabel) {
        final List<IconPackHelper.IconPackInfo> packs = IconPackHelper.queryInstalledIconPacks(this);
        final List<String> labels = new ArrayList<>();
        final List<String> pkgNames = new ArrayList<>();
        labels.add("System Default (Pixel Adaptive)");
        pkgNames.add("");
        for (IconPackHelper.IconPackInfo p : packs) {
            labels.add(p.label + " (" + p.packageName + ")");
            pkgNames.add(p.packageName);
        }
        String current = IconPackHelper.getActiveIconPackPackage(this);
        int checkedIdx = Math.max(0, pkgNames.indexOf(current));
        new AlertDialog.Builder(this)
                .setTitle(packs.isEmpty() ? "Icon Packs (Install any Play Store pack)" : "Choose Icon Pack")
                .setSingleChoiceItems(labels.toArray(new CharSequence[0]), checkedIdx, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        IconPackHelper.setActiveIconPackPackage(MainActivity.this, pkgNames.get(which));
                        IconPackHelper.clearCache();
                        updateIconPackSummaryLabel(statusLabel);
                        appInfoCache.evictAll();
                        scheduleInstalledAppsRefresh(false, 20L);
                        Toast.makeText(MainActivity.this, "Applied " + labels.get(which), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showCustomizeAppDialog(final AppInfo app) {
        if (app == null) return;
        IconPackHelper.AppCustomOverride existing = IconPackHelper.getOverride(this, app.packageName, app.activityName);
        final IconPackHelper.AppCustomOverride draft = new IconPackHelper.AppCustomOverride();
        if (existing != null) {
            draft.customLabel = existing.customLabel;
            draft.customIconPack = existing.customIconPack;
            draft.customIconDrawable = existing.customIconDrawable;
            draft.swipeUpPkg = existing.swipeUpPkg;
            draft.swipeUpAct = existing.swipeUpAct;
            draft.swipeUpLabel = existing.swipeUpLabel;
            draft.locked = existing.locked;
        }

        float density = getResources().getDisplayMetrics().density;
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(18 * density);
        container.setPadding(pad, Math.round(10 * density), pad, Math.round(8 * density));

        TextView tvLblHdr = new TextView(this);
        tvLblHdr.setText("Display Label (Home & Drawer)");
        tvLblHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        container.addView(tvLblHdr);

        final EditText etLabel = new EditText(this);
        etLabel.setSingleLine(true);
        etLabel.setHint(app.label);
        etLabel.setText(draft.customLabel);
        container.addView(etLabel);

        final TextView btnIconOverride = new TextView(this);
        btnIconOverride.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        btnIconOverride.setPadding(0, Math.round(12 * density), 0, Math.round(10 * density));
        btnIconOverride.setText(draft.customIconDrawable.isEmpty()
                ? "Custom Icon: Use active theme (Tap to change)"
                : "Custom Icon: " + draft.customIconDrawable + " (Tap to change)");
        btnIconOverride.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPackDrawablePickerDialog(draft, btnIconOverride);
            }
        });
        container.addView(btnIconOverride);

        final TextView btnSwipeUp = new TextView(this);
        btnSwipeUp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        btnSwipeUp.setPadding(0, Math.round(8 * density), 0, Math.round(12 * density));
        btnSwipeUp.setText(draft.swipeUpPkg.isEmpty()
                ? "Swipe-Up Gesture (Home icon): None (Tap to pick app)"
                : "Swipe-Up Opens: " + draft.swipeUpLabel + " (Tap to change)");
        btnSwipeUp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSwipeUpAppPickerDialog(draft, btnSwipeUp);
            }
        });
        container.addView(btnSwipeUp);

        final Switch swLock = new Switch(this);
        swLock.setText("Require Fingerprint / Screen Lock to Open");
        swLock.setChecked(draft.locked);
        container.addView(swLock);

        new AlertDialog.Builder(this)
                .setTitle("Customize " + app.label)
                .setView(container)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        draft.customLabel = etLabel.getText().toString().trim();
                        draft.locked = swLock.isChecked();
                        IconPackHelper.saveOverride(MainActivity.this, app.packageName, app.activityName, draft);
                        appInfoCache.evictAll();
                        scheduleInstalledAppsRefresh(false, 20L);
                    }
                })
                .setNeutralButton("Reset App", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        IconPackHelper.saveOverride(MainActivity.this, app.packageName, app.activityName, null);
                        appInfoCache.evictAll();
                        scheduleInstalledAppsRefresh(false, 20L);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showPackDrawablePickerDialog(final IconPackHelper.AppCustomOverride draft, final TextView previewLabel) {
        final List<IconPackHelper.IconPackInfo> packs = IconPackHelper.queryInstalledIconPacks(this);
        if (packs.isEmpty()) {
            Toast.makeText(this, "No 3rd-party icon packs installed", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] packTitles = new String[packs.size() + 1];
        packTitles[0] = "Reset to Default Icon";
        for (int i = 0; i < packs.size(); i++) packTitles[i + 1] = packs.get(i).label;
        new AlertDialog.Builder(this)
                .setTitle("Pick Icon From Pack")
                .setItems(packTitles, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            draft.customIconPack = "";
                            draft.customIconDrawable = "";
                            previewLabel.setText("Custom Icon: Use active theme (Tap to change)");
                            return;
                        }
                        IconPackHelper.IconPackInfo chosen = packs.get(which - 1);
                        final IconPackHelper.LoadedPack lp = IconPackHelper.loadIconPack(MainActivity.this, chosen.packageName);
                        if (lp == null || lp.allDrawableNames.isEmpty()) {
                            Toast.makeText(MainActivity.this, "No icons found in pack", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        final int limit = Math.min(200, lp.allDrawableNames.size());
                        String[] drawNames = new String[limit];
                        for (int k = 0; k < limit; k++) drawNames[k] = lp.allDrawableNames.get(k);
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle(chosen.label + " Icons")
                                .setItems(drawNames, new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d2, int idx) {
                                        draft.customIconPack = lp.packageName;
                                        draft.customIconDrawable = lp.allDrawableNames.get(idx);
                                        previewLabel.setText("Custom Icon: " + draft.customIconDrawable + " (Tap to save)");
                                    }
                                })
                                .show();
                    }
                })
                .show();
    }

    private void showSwipeUpAppPickerDialog(final IconPackHelper.AppCustomOverride draft, final TextView previewLabel) {
        final List<AppInfo> candidates = new ArrayList<>(personalAppsList);
        String[] names = new String[candidates.size() + 1];
        names[0] = "None (Disable Icon Swipe-Up)";
        for (int i = 0; i < candidates.size(); i++) names[i + 1] = candidates.get(i).label;
        new AlertDialog.Builder(this)
                .setTitle("Launch on Swipe-Up")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            draft.swipeUpPkg = "";
                            draft.swipeUpAct = "";
                            draft.swipeUpLabel = "";
                            previewLabel.setText("Swipe-Up Gesture (Home icon): None");
                        } else {
                            AppInfo picked = candidates.get(which - 1);
                            draft.swipeUpPkg = picked.packageName;
                            draft.swipeUpAct = picked.activityName;
                            draft.swipeUpLabel = picked.label;
                            previewLabel.setText("Swipe-Up Opens: " + picked.label);
                        }
                    }
                })
                .show();
    }

    // ---- Per-Icon Swipe-Up & Cover Folder Gesture Handlers ----

    private void clearTouchedSwipeUpTarget() {
        touchedSwipeUpItem = null;
        touchedSwipeUpView = null;
        touchedCoverFolder = null;
        touchedSwipePageIdx = -1;
        touchedSwipePosIdx = -1;
        swipeUpActionTriggered = false;
    }

    private void captureTouchedSwipeUpTarget(float rawX, float rawY) {
        clearTouchedSwipeUpTarget();
        if (currentPage < 0 || currentPage >= pageGridViews.size() || currentPage >= pages.size()) return;
        GridView gv = pageGridViews.get(currentPage);
        if (gv == null || !isTouchInsideView(gv, rawX, rawY, 0f)) return;
        int pos = gv.pointToPosition(getLocalX(gv, rawX, 1f), getLocalY(gv, rawY, 1f));
        List<LauncherItem> pageList = pages.get(currentPage);
        if (pos < 0 || pos >= pageList.size()) return;
        LauncherItem item = pageList.get(pos);
        if (item == null) return;
        int childIdx = pos - gv.getFirstVisiblePosition();
        View itemView = (childIdx >= 0 && childIdx < gv.getChildCount()) ? gv.getChildAt(childIdx) : null;

        if (item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null && item.folderInfo.coverMode) {
            touchedSwipeUpItem = item;
            touchedCoverFolder = item.folderInfo;
            touchedSwipeUpView = itemView;
            touchedSwipePageIdx = currentPage;
            touchedSwipePosIdx = pos;
        } else if (item.type == LauncherItem.TYPE_APP && item.appInfo != null) {
            IconPackHelper.AppCustomOverride ov = IconPackHelper.getOverride(
                    this, item.appInfo.packageName, item.appInfo.activityName);
            if (ov != null && !ov.swipeUpPkg.isEmpty()) {
                touchedSwipeUpItem = item;
                touchedSwipeUpView = itemView;
                touchedSwipePageIdx = currentPage;
                touchedSwipePosIdx = pos;
            }
        }
    }

    private void executeTouchedSwipeUpAction() {
        if (touchedCoverFolder != null) {
            FolderInfo fi = touchedCoverFolder;
            View v = touchedSwipeUpView;
            int pIdx = touchedSwipePageIdx;
            int pos = touchedSwipePosIdx;
            clearTouchedSwipeUpTarget();
            showFolderPopup(v, fi, pIdx, pos);
            return;
        }
        if (touchedSwipeUpItem != null && touchedSwipeUpItem.appInfo != null) {
            AppInfo src = touchedSwipeUpItem.appInfo;
            View srcView = touchedSwipeUpView;
            clearTouchedSwipeUpTarget();
            IconPackHelper.AppCustomOverride ov = IconPackHelper.getOverride(this, src.packageName, src.activityName);
            if (ov != null && !ov.swipeUpPkg.isEmpty()) {
                AppInfo target = findApp(ov.swipeUpPkg, ov.swipeUpAct);
                if (target != null) {
                    launchApp(target, srcView);
                }
            }
        }
    }

    // ---- Zero-Root Widget Stack Helpers ----

    private PlacedWidget findOverlapWidgetStackTarget(int pageIdx, float rawX, float rawY, int draggedId) {
        List<View> wrappers = pageWidgetWrappers.get(pageIdx);
        if (wrappers == null) return null;
        for (View wv : wrappers) {
            if (wv == null || wv.getVisibility() != View.VISIBLE) continue;
            if (!isTouchInsideView(wv, rawX, rawY, 0f)) continue;
            Object tag = wv.getTag();
            if (tag instanceof WidgetDragTag) {
                PlacedWidget candidate = ((WidgetDragTag) tag).pw;
                if (candidate != null && candidate.id != draggedId && !candidate.stackIds.contains(draggedId)) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private void mergeWidgetsIntoStack(int draggedId, PlacedWidget target) {
        List<Integer> incomingIds = new ArrayList<>();
        for (int p = 0; p < pages.size(); p++) {
            for (PlacedWidget w : getPlacedWidgetsForPage(p)) {
                if (w.id == draggedId || w.stackIds.contains(draggedId)) {
                    incomingIds.addAll(w.stackIds);
                    break;
                }
            }
        }
        if (incomingIds.isEmpty()) incomingIds.add(draggedId);
        deleteWidgetById(draggedId);
        for (int cid : incomingIds) {
            if (!target.stackIds.contains(cid)) {
                target.stackIds.add(cid);
            }
        }
        target.activeStackIdx = Math.max(0, target.stackIds.size() - 1);
        deleteWidgetById(target.id);
        savePlacedWidgetStack(target.page, target.id, target.stackIds, target.activeStackIdx,
                target.col, target.row, target.spanCols, target.spanRows);
    }

    private boolean appendWidgetIdToStack(int hostPrimaryId, int newChildWidgetId) {
        for (int p = 0; p < pages.size(); p++) {
            for (PlacedWidget w : getPlacedWidgetsForPage(p)) {
                if (w.id == hostPrimaryId || w.stackIds.contains(hostPrimaryId)) {
                    if (!w.stackIds.contains(newChildWidgetId)) {
                        w.stackIds.add(newChildWidgetId);
                    }
                    w.activeStackIdx = w.stackIds.size() - 1;
                    deleteWidgetById(w.id);
                    savePlacedWidgetStack(w.page, w.id, w.stackIds, w.activeStackIdx,
                            w.col, w.row, w.spanCols, w.spanRows);
                    return true;
                }
            }
        }
        return false;
    }

    private void updateWidgetStackActiveIndex(int primaryId, int newIndex) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String json = prefs.getString(KEY_PAGE_WIDGETS_JSON, null);
        if (json == null) return;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                if (o.optInt("id", -1) == primaryId) {
                    o.put("stackIdx", newIndex);
                    prefs.edit().putString(KEY_PAGE_WIDGETS_JSON, arr.toString()).apply();
                    return;
                }
            }
        } catch (Throwable ignored) {}
    }

    private void removeWidgetChildFromStack(int hostPrimaryId, int childToRemoveId) {
        for (int p = 0; p < pages.size(); p++) {
            for (PlacedWidget w : getPlacedWidgetsForPage(p)) {
                if (w.id == hostPrimaryId || w.stackIds.contains(hostPrimaryId)) {
                    w.stackIds.remove(Integer.valueOf(childToRemoveId));
                    try { appWidgetHost.deleteAppWidgetId(childToRemoveId); } catch (Exception ignored) {}
                    deleteWidgetById(w.id);
                    if (!w.stackIds.isEmpty()) {
                        int newPrimary = w.stackIds.get(0);
                        int newActive = Math.min(w.activeStackIdx, w.stackIds.size() - 1);
                        savePlacedWidgetStack(w.page, newPrimary, w.stackIds, Math.max(0, newActive),
                                w.col, w.row, w.spanCols, w.spanRows);
                    }
                    renderAllSavedWidgets();
                    refreshAllPages();
                    return;
                }
            }
        }
    }
}
