package com.custom.pixellauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.text.InputType;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.TypedValue;
import android.util.Xml;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minus-one (-1) Discover Feed Surface & Swipe-Right Preview / Fallback.
 * Features:
 * - Pull-to-refresh (swipe up-to-down at top of feed) with damped header pill & spinner
 * - Session-aware source rotation & story diversification so content changes every open
 * - Google Account sign-in (AccountManager) with per-account personalized Discover topics
 * - Clean Google header + Glance strip + topic chips + hero-image RSS story cards
 */
public final class PixelFeedController {

    public interface Host {
        void onOpenGoogleDiscover();
        void onOpenGemini();
        void onOpenSearch();
        void onOpenWeather();
        void onOpenCalendar();
        void onLaunchApp(AppInfo app, View sourceView);
        void onRequestCloseFeed();
        void onFeedSwipeLeftProgress(float translationX);
        void onFeedSwipeLeftRelease(float velocityX, float translationX);
        void onRequestGoogleFeedSignIn();
    }

    private static final class StoryItem {
        final String title;
        final String source;
        final String link;
        final String pubDate;
        volatile String imageUrl;

        StoryItem(String title, String source, String link, String pubDate, String imageUrl) {
            this.title = title;
            this.source = source;
            this.link = link;
            this.pubDate = pubDate;
            this.imageUrl = imageUrl;
        }
    }

    private static final String PREFS_NAME = "PixelLauncherPrefs";
    private static final String PREF_KEY_DISCOVER_ACCOUNT = "pref_discover_google_account";
    private static final String PREF_KEY_TOPICS_PREFIX = "pref_discover_topics_";
    private static final String PREF_KEY_SAVED_STORIES = "pref_discover_saved_stories_json";
    private static final String PREF_KEY_HIDDEN_LINKS = "pref_discover_hidden_links";

    private static final String TOKEN_GNEWS_TOP = "__GNEWS_TOP__";
    private static final String TOKEN_GNEWS_TOPIC_BIZ = "__GNEWS_TOPIC__BUSINESS";
    private static final String TOKEN_GNEWS_TOPIC_SPORT = "__GNEWS_TOPIC__SPORTS";
    private static final String TOKEN_SAVED_TAB = "__SAVED_TAB__";

    // Expansive multi-source RSS pools (local/India + global visual feeds) with parallel fetching.
    private static final String[][] DISCOVER_CATEGORIES = {
            {"For You",
                    "https://www.thehindu.com/news/national/feeder/default.rss",
                    "https://www.theguardian.com/international/rss",
                    "https://feeds.bbci.co.uk/news/rss.xml",
                    "https://www.theverge.com/rss/index.xml",
                    "https://techcrunch.com/feed/",
                    "https://feeds.feedburner.com/ndtvnews-top-stories",
                    "https://www.nasa.gov/rss/dyn/breaking_news.rss",
                    TOKEN_GNEWS_TOP},
            {"Top News",
                    "https://feeds.feedburner.com/ndtvnews-top-stories",
                    "https://www.thehindu.com/news/national/feeder/default.rss",
                    "https://indianexpress.com/feed/",
                    "https://timesofindia.indiatimes.com/rssfeedstopstories.cms",
                    "https://feeds.bbci.co.uk/news/world/rss.xml",
                    "https://www.theguardian.com/world/rss",
                    TOKEN_GNEWS_TOP},
            {"Technology",
                    "https://www.theverge.com/rss/index.xml",
                    "https://techcrunch.com/feed/",
                    "https://feeds.arstechnica.com/arstechnica/technology-lab",
                    "https://www.theguardian.com/uk/technology/rss",
                    "https://feeds.bbci.co.uk/news/technology/rss.xml",
                    "https://www.wired.com/feed/rss"},
            {"Business",
                    "https://economictimes.indiatimes.com/rssfeedsdefault.cms",
                    "https://search.cnbc.com/rs/search/combinedcms/view.xml?partnerId=wrss01&id=10001147",
                    "https://feeds.bbci.co.uk/news/business/rss.xml",
                    "https://www.theguardian.com/uk/business/rss",
                    TOKEN_GNEWS_TOPIC_BIZ},
            {"Sports",
                    "https://www.espncricinfo.com/rss/content/story/feeds/0.xml",
                    "https://www.espn.com/espn/rss/news",
                    "https://feeds.bbci.co.uk/sport/rss.xml",
                    "https://www.theguardian.com/uk/sport/rss",
                    TOKEN_GNEWS_TOPIC_SPORT},
            {"Science",
                    "https://www.nasa.gov/rss/dyn/breaking_news.rss",
                    "https://www.sciencedaily.com/rss/top/science.xml",
                    "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml",
                    "https://www.theguardian.com/science/rss"},
            {"Entertainment",
                    "https://feeds.ign.com/ign/all",
                    "https://variety.com/feed/",
                    "https://www.polygon.com/rss/index.xml",
                    "https://feeds.bbci.co.uk/news/entertainment_and_arts/rss.xml",
                    "https://www.theguardian.com/uk/culture/rss"},
            {"Saved",
                    TOKEN_SAVED_TAB}
    };

    private static final String[][] PERSONALIZATION_TOPICS = {
            {"tech", "Technology", "https://feeds.bbci.co.uk/news/technology/rss.xml", "https://www.theguardian.com/uk/technology/rss"},
            {"ai", "AI & Gadgets", "https://www.theverge.com/rss/index.xml", "https://techcrunch.com/feed/"},
            {"world", "India & World", "https://www.thehindu.com/news/national/feeder/default.rss", "https://www.theguardian.com/world/rss"},
            {"science", "Science & Space", "https://www.nasa.gov/rss/dyn/breaking_news.rss", "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml"},
            {"business", "Business", "https://economictimes.indiatimes.com/rssfeedsdefault.cms", "https://feeds.bbci.co.uk/news/business/rss.xml"},
            {"sports", "Cricket & Sports", "https://www.espncricinfo.com/rss/content/story/feeds/0.xml", "https://www.espn.com/espn/rss/news"},
            {"gaming", "Gaming", "https://feeds.ign.com/ign/all", "https://www.polygon.com/rss/index.xml"},
            {"entertainment", "Entertainment", "https://variety.com/feed/", "https://feeds.bbci.co.uk/news/entertainment_and_arts/rss.xml"}
    };

    private static final long CACHE_TTL_MS = 2L * 60L * 1000L;
    private static final int MAX_STORY_IMAGE_CACHE_BYTES = 12 * 1024 * 1024;
    private static final int MAX_HERO_HISTORY = 72;
    private static final int INITIAL_RENDER_BATCH = 12;
    private static final int PAGINATION_STEP = 10;
    private static final Pattern IMG_SRC_PATTERN = Pattern.compile("<img[^>]+(?:data-src|src)=[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern OG_IMAGE_PATTERN = Pattern.compile(
            "<meta[^>]+(?:property=[\"']og:image[\"']|name=[\"']twitter:image[\"'])[^>]+content=[\"']([^\"']+)[\"']",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern OG_IMAGE_ALT_PATTERN = Pattern.compile(
            "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property=[\"']og:image[\"']|name=[\"']twitter:image[\"'])",
            Pattern.CASE_INSENSITIVE);

    private final Context context;
    private final WeakReference<Activity> hostActivityRef;
    private final Host host;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService feedExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService fetchPool = Executors.newFixedThreadPool(4);
    private final ExecutorService imageExecutor = Executors.newFixedThreadPool(3);
    private final Map<Integer, List<StoryItem>> storyCache = new HashMap<>();
    private final Map<Integer, Long> cacheTimestamps = new HashMap<>();
    private final Set<String> recentHeroLinks = new LinkedHashSet<>();
    private List<StoryItem> activeRenderedStories = new ArrayList<>();
    private int renderedUpToIndex = 0;
    private boolean isAppendingMore = false;
    private final LruCache<String, Bitmap> imageCache = new LruCache<String, Bitmap>(MAX_STORY_IMAGE_CACHE_BYTES) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value == null ? 0 : value.getByteCount();
        }
    };

    private FeedDragFrame feedContainer;
    private ScrollView feedScroll;
    private LinearLayout feedContent;
    private LinearLayout pullRefreshPill;
    private ImageView ivPullArrow;
    private ProgressBar pbPullRefresh;
    private TextView tvPullRefreshLabel;

    private FrameLayout btnAccountCircle;
    private ImageView ivAccountIcon;
    private TextView tvAccountInitial;
    private LinearLayout cardGoogleSignIn;
    private TextView tvSignedInStrip;

    private HorizontalScrollView hsvCategoryChips;
    private LinearLayout llCategoryChips;
    private LinearLayout llStoriesContainer;
    private TextView tvFeedGreeting;
    private TextView tvFeedWeatherTemp;
    private TextView tvFeedWeatherDesc;
    private ImageView ivFeedWeatherIcon;
    private TextView tvFeedBriefing;
    private LinearLayout llFeedFrequentApps;

    private int activeCategoryIdx = 0;
    private int loadSeq = 0;
    private int openSessionSeq = 0;
    private long lastStopOrPauseMs = 0L;
    private String lastRenderedTopLink = "";
    private boolean feedSessionActive = false;
    private boolean swipeDragActive = false;
    private boolean isRefreshingFeed = false;
    private boolean isPullRefreshing = false;
    private int screenWidthPx = 720;
    private String signedInAccountEmail = "";

    public PixelFeedController(Context context, Host host) {
        this.context = context.getApplicationContext();
        this.hostActivityRef = new WeakReference<>(context instanceof Activity ? (Activity) context : null);
        this.host = host;
        this.signedInAccountEmail = loadSavedAccountEmail();
    }

    private final class DiscoverScrollView extends ScrollView {
        private final int sTouchSlop;
        private float sDownX, sDownY;

        DiscoverScrollView(Context ctx) {
            super(ctx);
            sTouchSlop = ViewConfiguration.get(ctx).getScaledTouchSlop();
            setOverScrollMode(View.OVER_SCROLL_NEVER);
            setVerticalScrollBarEnabled(false);
        }

        @Override
        public void requestChildFocus(View child, View focused) {
            // Prevent removing/adding story cards during refresh from scrolling the feed unexpectedly
        }

        @Override
        protected void onScrollChanged(int l, int t, int oldl, int oldt) {
            super.onScrollChanged(l, t, oldl, oldt);
            if (!isAppendingMore && llStoriesContainer != null && activeRenderedStories != null
                    && renderedUpToIndex < activeRenderedStories.size()) {
                int contentH = feedContent != null ? feedContent.getHeight() : 0;
                int viewH = getHeight();
                if (contentH > 0 && (t + viewH) >= (contentH - Math.round(420 * context.getResources().getDisplayMetrics().density))) {
                    isAppendingMore = true;
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            appendNextStoriesBatch();
                            isAppendingMore = false;
                        }
                    });
                }
            }
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                sDownX = ev.getRawX();
                sDownY = ev.getRawY();
            } else if (act == MotionEvent.ACTION_MOVE) {
                float dy = ev.getRawY() - sDownY;
                float dx = Math.abs(ev.getRawX() - sDownX);
                if (getScrollY() <= 4 && dy > sTouchSlop * 0.5f && dy >= dx) {
                    return false;
                }
            }
            return super.onInterceptTouchEvent(ev);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_MOVE) {
                float dy = ev.getRawY() - sDownY;
                float dx = Math.abs(ev.getRawX() - sDownX);
                if (getScrollY() <= 4 && dy > sTouchSlop && dy >= dx) {
                    return false;
                }
            }
            return super.onTouchEvent(ev);
        }
    }

    private final class FeedDragFrame extends FrameLayout {
        private final int touchSlop;
        private final int maxFling;
        private final float density;
        private final float triggerPullPx;
        private final float maxPullPx;
        private float downX, downY, lastX;
        private boolean atTopAtDown = false;
        private boolean startedInCategoryBar = false;
        private boolean draggingLeft = false;
        private boolean pullingRefresh = false;
        private boolean pullThresholdCrossed = false;
        private float currentDampedPull = 0f;
        private VelocityTracker vt;

        FeedDragFrame(Context ctx) {
            super(ctx);
            ViewConfiguration vc = ViewConfiguration.get(ctx);
            touchSlop = vc.getScaledTouchSlop();
            maxFling = vc.getScaledMaximumFlingVelocity();
            density = ctx.getResources().getDisplayMetrics().density;
            triggerPullPx = 48f * density;
            maxPullPx = 96f * density;
        }

        private boolean isTouchInsideCategoryBar(MotionEvent ev) {
            if (hsvCategoryChips == null || hsvCategoryChips.getVisibility() != View.VISIBLE) return false;
            int[] loc = new int[2];
            hsvCategoryChips.getLocationOnScreen(loc);
            float rx = ev.getRawX();
            float ry = ev.getRawY();
            return rx >= loc[0] && rx <= loc[0] + hsvCategoryChips.getWidth()
                    && ry >= loc[1] && ry <= loc[1] + hsvCategoryChips.getHeight();
        }

        @Override
        public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
            // Allow category chip horizontal scroll to claim horizontal swipes,
            // but keep top pull-to-refresh interception active when at scrollY == 0.
            if (disallowIntercept && !startedInCategoryBar && (feedScroll == null || feedScroll.getScrollY() <= 4)) {
                return;
            }
            super.requestDisallowInterceptTouchEvent(disallowIntercept);
        }

        private void addScreenMovement(MotionEvent ev) {
            if (vt == null || ev == null) return;
            MotionEvent copy = MotionEvent.obtain(ev);
            copy.setLocation(ev.getRawX(), ev.getRawY());
            vt.addMovement(copy);
            copy.recycle();
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent ev) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = ev.getRawX();
                downY = ev.getRawY();
                lastX = downX;
                startedInCategoryBar = isTouchInsideCategoryBar(ev);
                atTopAtDown = (feedScroll == null || feedScroll.getScrollY() <= 4);
                draggingLeft = false;
                pullingRefresh = false;
                pullThresholdCrossed = false;
                currentDampedPull = 0f;
                if (vt != null) {
                    vt.recycle();
                }
                vt = VelocityTracker.obtain();
                addScreenMovement(ev);
            } else if (action == MotionEvent.ACTION_MOVE) {
                addScreenMovement(ev);
                float dx = ev.getRawX() - downX;
                float dy = ev.getRawY() - downY;
                if (!startedInCategoryBar
                        && !pullingRefresh
                        && dx < -touchSlop
                        && Math.abs(dx) > Math.abs(dy) * 1.15f) {
                    draggingLeft = true;
                    lastX = ev.getRawX();
                    return true;
                }
                if (!draggingLeft
                        && !isPullRefreshing
                        && atTopAtDown
                        && (feedScroll == null || feedScroll.getScrollY() <= 4)
                        && dy > touchSlop
                        && dy >= Math.abs(dx)) {
                    pullingRefresh = true;
                    return true;
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                draggingLeft = false;
                pullingRefresh = false;
                if (vt != null) {
                    vt.recycle();
                    vt = null;
                }
            }
            return super.onInterceptTouchEvent(ev);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            addScreenMovement(ev);
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_MOVE && draggingLeft) {
                float dx = ev.getRawX() - lastX;
                lastX = ev.getRawX();
                float maxW = Math.max(1f, getWidth());
                float newTx = Math.max(-maxW, Math.min(0f, getTranslationX() + dx));
                setTranslationX(newTx);
                host.onFeedSwipeLeftProgress(newTx);
                return true;
            } else if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) && draggingLeft) {
                float vx = 0f;
                if (vt != null) {
                    vt.computeCurrentVelocity(1000, maxFling);
                    vx = vt.getXVelocity();
                    vt.recycle();
                    vt = null;
                }
                draggingLeft = false;
                host.onFeedSwipeLeftRelease(vx, getTranslationX());
                return true;
            } else if (action == MotionEvent.ACTION_MOVE && pullingRefresh) {
                float dy = Math.max(0f, ev.getRawY() - downY);
                currentDampedPull = Math.min(maxPullPx, dy * 0.50f);
                boolean crossed = currentDampedPull >= triggerPullPx;
                if (crossed && !pullThresholdCrossed) {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
                pullThresholdCrossed = crossed;
                updatePullRefreshVisual(currentDampedPull, triggerPullPx, crossed);
                return true;
            } else if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) && pullingRefresh) {
                pullingRefresh = false;
                if (vt != null) {
                    vt.recycle();
                    vt = null;
                }
                boolean shouldTrigger = (action == MotionEvent.ACTION_UP) && (currentDampedPull >= triggerPullPx);
                if (shouldTrigger) {
                    triggerPullToRefresh();
                } else {
                    hidePullRefreshIndicator(true);
                }
                currentDampedPull = 0f;
                return true;
            }
            return super.onTouchEvent(ev);
        }
    }

    public FrameLayout buildFeedOverlay(int widthPx) {
        if (widthPx > 0) {
            this.screenWidthPx = widthPx;
        }
        final float density = context.getResources().getDisplayMetrics().density;
        boolean isNight = LauncherTheme.isNightMode(context);
        int statusBarPad = getStatusBarHeightPx();

        feedContainer = new FeedDragFrame(context);
        feedContainer.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        feedContainer.setTranslationX(-widthPx);
        feedContainer.setVisibility(View.GONE);
        feedContainer.setClickable(true);

        feedScroll = new DiscoverScrollView(context);
        feedScroll.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        feedContent = new LinearLayout(context);
        feedContent.setOrientation(LinearLayout.VERTICAL);
        int hPad = Math.round(16 * density);
        int topPad = Math.max(Math.round(42 * density), statusBarPad + Math.round(10 * density));
        feedContent.setPadding(0, topPad, 0, Math.round(48 * density));

        // 1. Pixel Launcher Google Discover Header ("Google" wordmark + right Account Avatar)
        LinearLayout topBar = new LinearLayout(context);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams topLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        topLp.bottomMargin = Math.round(14 * density);
        topBar.setLayoutParams(topLp);
        topBar.setPadding(hPad, Math.round(4 * density), hPad, 0);

        tvFeedGreeting = new TextView(context);
        tvFeedGreeting.setText("Google");
        tvFeedGreeting.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f);
        tvFeedGreeting.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvFeedGreeting.setLetterSpacing(-0.02f);
        tvFeedGreeting.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tvFeedGreeting.setTag("feed_wordmark");
        tvFeedGreeting.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.onOpenGoogleDiscover();
            }
        });
        topBar.addView(tvFeedGreeting);

        btnAccountCircle = createAccountCircleButton(density);
        topBar.addView(btnAccountCircle);
        feedContent.addView(topBar);

        // 2. Horizontal Outlined Glance Cards Strip (matching Pixel Discover Weather / Agenda / Feed)
        HorizontalScrollView hsvGlanceCards = new HorizontalScrollView(context);
        hsvGlanceCards.setHorizontalScrollBarEnabled(false);
        hsvGlanceCards.setClipToPadding(false);
        hsvGlanceCards.setPadding(hPad, 0, hPad, Math.round(14 * density));

        LinearLayout glanceRow = new LinearLayout(context);
        glanceRow.setOrientation(LinearLayout.HORIZONTAL);
        glanceRow.setGravity(Gravity.CENTER_VERTICAL);

        // Glance Card 1: Weather
        LinearLayout weatherCard = new LinearLayout(context);
        weatherCard.setOrientation(LinearLayout.VERTICAL);
        weatherCard.setTag("feed_outline_card");
        LinearLayout.LayoutParams wcLp = new LinearLayout.LayoutParams(
                Math.round(176 * density), Math.round(78 * density));
        wcLp.setMarginEnd(Math.round(10 * density));
        weatherCard.setLayoutParams(wcLp);
        weatherCard.setPadding(Math.round(14 * density), Math.round(10 * density),
                Math.round(14 * density), Math.round(10 * density));
        weatherCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.onOpenWeather();
            }
        });

        tvFeedWeatherDesc = new TextView(context);
        tvFeedWeatherDesc.setText("Weather");
        tvFeedWeatherDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvFeedWeatherDesc.setSingleLine(true);
        tvFeedWeatherDesc.setEllipsize(TextUtils.TruncateAt.END);
        tvFeedWeatherDesc.setTag("feed_title");
        weatherCard.addView(tvFeedWeatherDesc);

        LinearLayout wBottom = new LinearLayout(context);
        wBottom.setOrientation(LinearLayout.HORIZONTAL);
        wBottom.setGravity(Gravity.CENTER_VERTICAL);
        wBottom.setPadding(0, Math.round(6 * density), 0, 0);

        tvFeedWeatherTemp = new TextView(context);
        tvFeedWeatherTemp.setText("--°");
        tvFeedWeatherTemp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        tvFeedWeatherTemp.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        tvFeedWeatherTemp.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tvFeedWeatherTemp.setTag("feed_title");
        wBottom.addView(tvFeedWeatherTemp);

        ivFeedWeatherIcon = new ImageView(context);
        int wIconSize = Math.round(24 * density);
        ivFeedWeatherIcon.setLayoutParams(new LinearLayout.LayoutParams(wIconSize, wIconSize));
        ivFeedWeatherIcon.setImageResource(R.drawable.ic_glance_partly_cloudy_day);
        wBottom.addView(ivFeedWeatherIcon);
        weatherCard.addView(wBottom);
        glanceRow.addView(weatherCard);

        // Glance Card 2: Agenda / Context
        LinearLayout agendaCard = new LinearLayout(context);
        agendaCard.setOrientation(LinearLayout.VERTICAL);
        agendaCard.setTag("feed_outline_card");
        LinearLayout.LayoutParams acLp = new LinearLayout.LayoutParams(
                Math.round(176 * density), Math.round(78 * density));
        acLp.setMarginEnd(Math.round(10 * density));
        agendaCard.setLayoutParams(acLp);
        agendaCard.setPadding(Math.round(14 * density), Math.round(10 * density),
                Math.round(14 * density), Math.round(10 * density));
        agendaCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.onOpenCalendar();
            }
        });

        LinearLayout agTop = new LinearLayout(context);
        agTop.setOrientation(LinearLayout.HORIZONTAL);
        agTop.setGravity(Gravity.CENTER_VERTICAL);
        ImageView calIcon = new ImageView(context);
        int calSize = Math.round(14 * density);
        LinearLayout.LayoutParams calLp = new LinearLayout.LayoutParams(calSize, calSize);
        calLp.setMarginEnd(Math.round(6 * density));
        calIcon.setLayoutParams(calLp);
        calIcon.setImageResource(R.drawable.ic_calendar);
        calIcon.setTag("feed_accent_icon");
        agTop.addView(calIcon);
        TextView tvAgHdr = new TextView(context);
        tvAgHdr.setText("At a Glance");
        tvAgHdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvAgHdr.setTag("feed_subtext");
        agTop.addView(tvAgHdr);
        agendaCard.addView(agTop);

        tvFeedBriefing = new TextView(context);
        tvFeedBriefing.setText("All clear today");
        tvFeedBriefing.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tvFeedBriefing.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvFeedBriefing.setMaxLines(2);
        tvFeedBriefing.setEllipsize(TextUtils.TruncateAt.END);
        tvFeedBriefing.setPadding(0, Math.round(6 * density), 0, 0);
        tvFeedBriefing.setTag("feed_title");
        agendaCard.addView(tvFeedBriefing);
        glanceRow.addView(agendaCard);

        // Glance Card 3: Feed Topics / Saved quick jump
        LinearLayout feedModeCard = new LinearLayout(context);
        feedModeCard.setOrientation(LinearLayout.VERTICAL);
        feedModeCard.setTag("feed_outline_card");
        LinearLayout.LayoutParams fcLp = new LinearLayout.LayoutParams(
                Math.round(158 * density), Math.round(78 * density));
        feedModeCard.setLayoutParams(fcLp);
        feedModeCard.setPadding(Math.round(14 * density), Math.round(10 * density),
                Math.round(14 * density), Math.round(10 * density));
        feedModeCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDiscoverCategoryAndAccountSheet();
            }
        });
        TextView tvFeedTag = new TextView(context);
        tvFeedTag.setText("Discover");
        tvFeedTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvFeedTag.setTag("feed_subtext");
        feedModeCard.addView(tvFeedTag);
        TextView tvTopicsVal = new TextView(context);
        tvTopicsVal.setText("Topics & Saved");
        tvTopicsVal.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tvTopicsVal.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvTopicsVal.setPadding(0, Math.round(6 * density), 0, 0);
        tvTopicsVal.setTag("feed_title");
        feedModeCard.addView(tvTopicsVal);
        glanceRow.addView(feedModeCard);

        hsvGlanceCards.addView(glanceRow);
        feedContent.addView(hsvGlanceCards);

        // Hidden internal containers retained cleanly for state compatibility
        llFeedFrequentApps = new LinearLayout(context);
        llFeedFrequentApps.setVisibility(View.GONE);
        hsvCategoryChips = new HorizontalScrollView(context);
        hsvCategoryChips.setVisibility(View.GONE);
        llCategoryChips = new LinearLayout(context);
        hsvCategoryChips.addView(llCategoryChips);
        cardGoogleSignIn = new LinearLayout(context);
        cardGoogleSignIn.setVisibility(View.GONE);
        tvSignedInStrip = new TextView(context);
        tvSignedInStrip.setVisibility(View.GONE);

        // 3. Full-Bleed Discover Stories List
        llStoriesContainer = new LinearLayout(context);
        llStoriesContainer.setOrientation(LinearLayout.VERTICAL);
        feedContent.addView(llStoriesContainer);

        rebuildCategoryChips();
        feedScroll.addView(feedContent);
        feedContainer.addView(feedScroll);

        // 4. Floating Pull-to-Refresh Pill at top center
        pullRefreshPill = buildPullRefreshPill(density, statusBarPad);
        feedContainer.addView(pullRefreshPill);

        syncGoogleAccountUi();
        applyTheme(isNight);
        return feedContainer;
    }

    private FrameLayout createAccountCircleButton(float density) {
        int size = Math.round(34 * density);
        FrameLayout btn = new FrameLayout(context);
        btn.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        btn.setTag("feed_account_btn");

        ivAccountIcon = new ImageView(context);
        int iSize = Math.round(20 * density);
        FrameLayout.LayoutParams iLp = new FrameLayout.LayoutParams(iSize, iSize);
        iLp.gravity = Gravity.CENTER;
        ivAccountIcon.setLayoutParams(iLp);
        ivAccountIcon.setImageResource(R.drawable.ic_account_circle);
        ivAccountIcon.setTag("feed_icon_tint");
        btn.addView(ivAccountIcon);

        tvAccountInitial = new TextView(context);
        tvAccountInitial.setGravity(Gravity.CENTER);
        tvAccountInitial.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvAccountInitial.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tvAccountInitial.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tvAccountInitial.setVisibility(View.GONE);
        btn.addView(tvAccountInitial);

        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDiscoverCategoryAndAccountSheet();
            }
        });
        return btn;
    }

    private void showDiscoverCategoryAndAccountSheet() {
        final Activity act = hostActivityRef.get();
        if (act == null || act.isFinishing()) return;
        final List<String> opts = new ArrayList<>();
        for (String[] cat : DISCOVER_CATEGORIES) {
            opts.add("Feed: " + cat[0]);
        }
        opts.add(TextUtils.isEmpty(signedInAccountEmail) ? "Sign in with Google" : "Google Profile (" + signedInAccountEmail + ")");
        opts.add("Open Full Google App");

        new AlertDialog.Builder(act)
                .setTitle("Discover")
                .setItems(opts.toArray(new CharSequence[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which < DISCOVER_CATEGORIES.length) {
                            activeCategoryIdx = which;
                            openSessionSeq++;
                            loadStoriesForCategory(which, false, false, false);
                        } else if (which == DISCOVER_CATEGORIES.length) {
                            if (TextUtils.isEmpty(signedInAccountEmail)) {
                                host.onRequestGoogleFeedSignIn();
                            } else {
                                showGoogleAccountDialog();
                            }
                        } else {
                            host.onOpenGoogleDiscover();
                        }
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private LinearLayout buildGoogleSignInBannerCard(float density) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setTag("feed_card");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(12 * density);
        card.setLayoutParams(lp);
        card.setPadding(Math.round(14 * density), Math.round(12 * density),
                Math.round(14 * density), Math.round(12 * density));

        ImageView gIcon = new ImageView(context);
        int iconPx = Math.round(24 * density);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(iconPx, iconPx);
        gLp.setMarginEnd(Math.round(12 * density));
        gIcon.setLayoutParams(gLp);
        gIcon.setImageResource(R.drawable.ic_google_g);
        card.addView(gIcon);

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(context);
        tvTitle.setText("Sign in with Google");
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvTitle.setTag("feed_title");
        textCol.addView(tvTitle);

        TextView tvSub = new TextView(context);
        tvSub.setText("Sync topics & personalize your Discover feed");
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvSub.setTag("feed_subtext");
        textCol.addView(tvSub);
        card.addView(textCol);

        TextView btnSignIn = new TextView(context);
        btnSignIn.setText("Sign in");
        btnSignIn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btnSignIn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btnSignIn.setPadding(Math.round(14 * density), Math.round(7 * density),
                Math.round(14 * density), Math.round(7 * density));
        btnSignIn.setTag("feed_chip_active");
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.setMarginStart(Math.round(8 * density));
        btnSignIn.setLayoutParams(bLp);
        card.addView(btnSignIn);

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.onRequestGoogleFeedSignIn();
            }
        });
        return card;
    }

    private LinearLayout buildPullRefreshPill(float density, int statusBarPad) {
        LinearLayout pill = new LinearLayout(context);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(Math.round(14 * density), Math.round(8 * density),
                Math.round(16 * density), Math.round(8 * density));
        pill.setElevation(10f * density);
        pill.setTag("feed_pull_pill");
        pill.setContentDescription("discover_pull_refresh");

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        lp.topMargin = Math.max(Math.round(12 * density), statusBarPad + Math.round(8 * density));
        pill.setLayoutParams(lp);
        pill.setTranslationY(-72f * density);
        pill.setAlpha(0f);
        pill.setVisibility(View.GONE);

        ivPullArrow = new ImageView(context);
        int arrowSize = Math.round(18 * density);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(arrowSize, arrowSize);
        aLp.setMarginEnd(Math.round(8 * density));
        ivPullArrow.setLayoutParams(aLp);
        ivPullArrow.setImageResource(R.drawable.ic_arrow_down);
        ivPullArrow.setTag("feed_accent_icon");
        pill.addView(ivPullArrow);

        pbPullRefresh = new ProgressBar(context);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(arrowSize, arrowSize);
        pbLp.setMarginEnd(Math.round(8 * density));
        pbPullRefresh.setLayoutParams(pbLp);
        pbPullRefresh.setIndeterminate(true);
        pbPullRefresh.setVisibility(View.GONE);
        pill.addView(pbPullRefresh);

        tvPullRefreshLabel = new TextView(context);
        tvPullRefreshLabel.setText("Pull to refresh");
        tvPullRefreshLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvPullRefreshLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvPullRefreshLabel.setTag("feed_title");
        pill.addView(tvPullRefreshLabel);

        return pill;
    }

    private void updatePullRefreshVisual(float dampedPx, float thresholdPx, boolean crossed) {
        if (feedScroll == null || pullRefreshPill == null) return;
        final float density = context.getResources().getDisplayMetrics().density;
        float progress = Math.max(0f, Math.min(1f, dampedPx / Math.max(1f, thresholdPx)));
        feedScroll.setTranslationY(dampedPx * 0.35f);
        pullRefreshPill.setVisibility(View.VISIBLE);
        pullRefreshPill.setAlpha(Math.min(1f, progress * 1.35f));
        float hiddenOffset = -64f * density;
        pullRefreshPill.setTranslationY(hiddenOffset + (Math.abs(hiddenOffset) + dampedPx * 0.30f) * Math.min(1.1f, progress));
        if (ivPullArrow != null) {
            ivPullArrow.setVisibility(View.VISIBLE);
            ivPullArrow.setRotation(crossed ? 180f : progress * 160f);
        }
        if (pbPullRefresh != null) {
            pbPullRefresh.setVisibility(View.GONE);
        }
        if (tvPullRefreshLabel != null) {
            tvPullRefreshLabel.setText(crossed ? "Release to refresh" : "Pull to refresh");
        }
    }

    private void showRefreshPillSpinner(String label, boolean shiftScroll) {
        if (pullRefreshPill != null) {
            pullRefreshPill.setVisibility(View.VISIBLE);
            pullRefreshPill.animate().translationY(0f).alpha(1f).setDuration(150L).start();
        }
        if (shiftScroll && feedScroll != null) {
            final float density = context.getResources().getDisplayMetrics().density;
            feedScroll.animate().translationY(28f * density).setDuration(160L)
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
        if (ivPullArrow != null) ivPullArrow.setVisibility(View.GONE);
        if (pbPullRefresh != null) pbPullRefresh.setVisibility(View.VISIBLE);
        if (tvPullRefreshLabel != null) tvPullRefreshLabel.setText(label);
    }

    private void triggerPullToRefresh() {
        isPullRefreshing = true;
        showRefreshPillSpinner("Refreshing feed…", true);
        cacheTimestamps.remove(activeCategoryIdx);
        openSessionSeq++;
        loadStoriesForCategory(activeCategoryIdx, true, true, true);
    }

    private void hidePullRefreshIndicator(boolean fast) {
        final float density = context.getResources().getDisplayMetrics().density;
        long dur = fast ? 170L : 220L;
        if (feedScroll != null) {
            feedScroll.animate().translationY(0f).setDuration(dur)
                    .setInterpolator(new DecelerateInterpolator()).start();
        }
        if (pullRefreshPill != null && pullRefreshPill.getVisibility() == View.VISIBLE) {
            pullRefreshPill.animate()
                    .translationY(-68f * density)
                    .alpha(0f)
                    .setDuration(dur)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (!isRefreshingFeed && !isPullRefreshing && pullRefreshPill != null) {
                                pullRefreshPill.setVisibility(View.GONE);
                                if (ivPullArrow != null) ivPullArrow.setRotation(0f);
                            }
                        }
                    })
                    .start();
        }
    }

    private FrameLayout createHeaderCircleButton(int iconRes, float density, boolean isNight, View.OnClickListener l) {
        int size = Math.round(34 * density);
        FrameLayout btn = new FrameLayout(context);
        btn.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        btn.setTag("feed_circle_btn");
        btn.setOnClickListener(l);

        ImageView iv = new ImageView(context);
        int iSize = Math.round(18 * density);
        FrameLayout.LayoutParams iLp = new FrameLayout.LayoutParams(iSize, iSize);
        iLp.gravity = Gravity.CENTER;
        iv.setLayoutParams(iLp);
        iv.setImageResource(iconRes);
        iv.setColorFilter(LauncherTheme.iconSecondary(isNight));
        iv.setTag("feed_icon_tint");
        btn.addView(iv);
        return btn;
    }

    private int getStatusBarHeightPx() {
        try {
            int resId = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (resId > 0) {
                return context.getResources().getDimensionPixelSize(resId);
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    private void rebuildCategoryChips() {
        if (llCategoryChips == null) return;
        llCategoryChips.removeAllViews();
        final float density = context.getResources().getDisplayMetrics().density;
        boolean isNight = LauncherTheme.isNightMode(context);
        int activeFill = LauncherTheme.accentContainer(context, isNight);
        int activeText = LauncherTheme.onAccentContainer(context, isNight);
        int inactFill = LauncherTheme.cardSurfaceColor(context, isNight);
        int inactText = LauncherTheme.textSecondary(isNight);
        int inactStroke = LauncherTheme.cardStrokeColor(context, isNight);

        for (int i = 0; i < DISCOVER_CATEGORIES.length; i++) {
            final int idx = i;
            TextView pill = new TextView(context);
            pill.setText(DISCOVER_CATEGORIES[i][0]);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            pill.setPadding(Math.round(15 * density), Math.round(7.5f * density),
                    Math.round(15 * density), Math.round(7.5f * density));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(Math.round(8 * density));
            pill.setLayoutParams(lp);
            boolean sel = (i == activeCategoryIdx);
            pill.setTag(sel ? "feed_chip_active" : "feed_chip");
            pill.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    sel ? activeFill : inactFill,
                    sel ? Color.TRANSPARENT : inactStroke,
                    18f * density,
                    sel ? 0f : 1f * density));
            pill.setTextColor(sel ? activeText : inactText);
            pill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (activeCategoryIdx != idx) {
                        activeCategoryIdx = idx;
                        rebuildCategoryChips();
                        openSessionSeq++;
                        loadStoriesForCategory(idx, false, false, false);
                    } else {
                        triggerPullToRefresh();
                    }
                }
            });
            llCategoryChips.addView(pill);
        }
    }

    /**
     * Called once each time the Discover overlay transitions from closed -> open.
     * Immediately rotates & promotes fresh unseen cards, and runs an auto-refresh
     * across rotated RSS sources so content always changes when Discover opens.
     */
    public void prepareForPeekDrag() {
        swipeDragActive = true;
        if (!feedSessionActive) {
            feedSessionActive = true;
            openSessionSeq++;
            if (feedScroll != null) {
                feedScroll.scrollTo(0, 0);
                feedScroll.setTranslationY(0f);
            }
            syncGoogleAccountUi();
            List<StoryItem> cached = storyCache.get(activeCategoryIdx);
            if (cached != null && !cached.isEmpty()) {
                List<StoryItem> rotated = rotateAndDiversifyStories(cached, openSessionSeq);
                storyCache.put(activeCategoryIdx, rotated);
                recordShownTopHeroes(rotated, 3);
                renderStories(rotated);
            }
        }
    }

    public void setSwipeDragActive(boolean active) {
        this.swipeDragActive = active;
    }

    public void onFeedOpened() {
        swipeDragActive = false;
        if (feedSessionActive) {
            List<StoryItem> cached = storyCache.get(activeCategoryIdx);
            if (cached != null && !cached.isEmpty()) {
                showRefreshPillSpinner("Updating Discover…", false);
                loadStoriesForCategory(activeCategoryIdx, true, true, false);
            } else {
                loadStoriesForCategory(activeCategoryIdx, true, false, false);
            }
            return;
        }
        feedSessionActive = true;
        performOpenAutoRefresh();
    }

    /**
     * Also auto-refreshes when resuming directly onto an already-open Discover surface
     * (e.g. after returning from reading a story or unlocking the phone).
     */
    public void onFeedPaused() {
        lastStopOrPauseMs = System.currentTimeMillis();
    }

    public void onFeedResumedWhileOpen() {
        if (!feedSessionActive) return;
        if (lastStopOrPauseMs > 0L && (System.currentTimeMillis() - lastStopOrPauseMs) >= 3500L) {
            performOpenAutoRefresh();
        }
    }

    private void performOpenAutoRefresh() {
        openSessionSeq++;
        if (feedScroll != null) {
            feedScroll.scrollTo(0, 0);
            feedScroll.setTranslationY(0f);
        }
        syncGoogleAccountUi();

        List<StoryItem> cached = storyCache.get(activeCategoryIdx);
        if (cached != null && !cached.isEmpty()) {
            List<StoryItem> rotated = rotateAndDiversifyStories(cached, openSessionSeq);
            storyCache.put(activeCategoryIdx, rotated);
            recordShownTopHeroes(rotated, 3);
            renderStories(rotated);
            showRefreshPillSpinner("Updating Discover…", false);
            loadStoriesForCategory(activeCategoryIdx, true, true, false);
        } else {
            loadStoriesForCategory(activeCategoryIdx, true, false, false);
        }
    }

    public void onFeedClosed() {
        swipeDragActive = false;
        feedSessionActive = false;
        isRefreshingFeed = false;
        isPullRefreshing = false;
        hidePullRefreshIndicator(true);
    }

    public void loadStoriesIfNeeded() {
        loadStoriesForCategory(activeCategoryIdx, false, false, false);
    }

    private void loadStoriesForCategory(
            final int catIdx,
            boolean forceRefresh,
            final boolean silentMode,
            final boolean fromPullRefresh) {
        if (catIdx < 0 || catIdx >= DISCOVER_CATEGORIES.length) return;
        if (DISCOVER_CATEGORIES[catIdx].length > 1 && TOKEN_SAVED_TAB.equals(DISCOVER_CATEGORIES[catIdx][1])) {
            isRefreshingFeed = false;
            isPullRefreshing = false;
            hidePullRefreshIndicator(false);
            List<StoryItem> saved = loadSavedStoriesList();
            if (saved.isEmpty()) {
                renderSavedEmptyState();
            } else {
                renderStories(saved);
            }
            return;
        }
        Long ts = cacheTimestamps.get(catIdx);
        List<StoryItem> cached = storyCache.get(catIdx);
        if (!forceRefresh && cached != null && !cached.isEmpty() && ts != null
                && (System.currentTimeMillis() - ts) < CACHE_TTL_MS) {
            List<StoryItem> rotated = rotateAndDiversifyStories(cached, openSessionSeq);
            recordShownTopHeroes(rotated, 3);
            renderStories(rotated);
            return;
        }

        final int seq = ++loadSeq;
        final int sessionSnapshot = openSessionSeq;
        if (!silentMode) {
            renderLoadingStories();
        }
        isRefreshingFeed = true;

        final List<String> feedUrls = buildRotatedUrlsForCategory(catIdx, sessionSnapshot);
        final int safetyDelayMs = 8000;
        if (fromPullRefresh || silentMode) {
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (seq == loadSeq) {
                        isRefreshingFeed = false;
                        isPullRefreshing = false;
                        hidePullRefreshIndicator(false);
                    }
                }
            }, safetyDelayMs);
        }

        feedExecutor.execute(new Runnable() {
            @Override
            public void run() {
                List<String> resolvedBatch = new ArrayList<>();
                int targetSources = Math.min(feedUrls.size(), 5);
                for (String rawSpec : feedUrls) {
                    if (resolvedBatch.size() >= targetSources) break;
                    String resolved = resolveCategoryUrl(rawSpec);
                    if (!TextUtils.isEmpty(resolved) && !resolvedBatch.contains(resolved)) {
                        resolvedBatch.add(resolved);
                    }
                }

                List<StoryItem> combined = fetchFeedsConcurrently(resolvedBatch, 14);
                if (combined.size() < 8 && feedUrls.size() > resolvedBatch.size()) {
                    List<String> extra = new ArrayList<>();
                    for (String rawSpec : feedUrls) {
                        String resolved = resolveCategoryUrl(rawSpec);
                        if (!TextUtils.isEmpty(resolved) && !resolvedBatch.contains(resolved)) {
                            extra.add(resolved);
                        }
                    }
                    combined.addAll(fetchFeedsConcurrently(extra, 12));
                }
                if (combined.isEmpty()) {
                    combined = fetchRssStories(buildLocaleNewsUrl("https://news.google.com/rss"), 20);
                }

                final List<StoryItem> finalStories = rotateAndDiversifyStories(combined, sessionSnapshot);
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (seq != loadSeq) return;
                        isRefreshingFeed = false;
                        isPullRefreshing = false;
                        hidePullRefreshIndicator(false);
                        if (!finalStories.isEmpty()) {
                            List<StoryItem> prevCached = storyCache.get(catIdx);
                            boolean hasNewHeadline = false;
                            if (prevCached == null || prevCached.isEmpty()) {
                                hasNewHeadline = true;
                            } else {
                                Set<String> prevLinks = new HashSet<>();
                                for (StoryItem ps : prevCached) {
                                    if (!TextUtils.isEmpty(ps.link)) prevLinks.add(ps.link);
                                }
                                for (StoryItem ns : finalStories) {
                                    if (!TextUtils.isEmpty(ns.link) && !prevLinks.contains(ns.link)) {
                                        hasNewHeadline = true;
                                        break;
                                    }
                                }
                            }
                            storyCache.put(catIdx, finalStories);
                            cacheTimestamps.put(catIdx, System.currentTimeMillis());
                            boolean safeToReplace = !swipeDragActive && (!silentMode
                                    || fromPullRefresh
                                    || (hasNewHeadline && (feedScroll == null
                                            || feedScroll.getScrollY() < Math.round(96 * context.getResources().getDisplayMetrics().density))));
                            if (safeToReplace) {
                                recordShownTopHeroes(finalStories, 3);
                                renderStories(finalStories);
                                if (fromPullRefresh && feedScroll != null) {
                                    feedScroll.scrollTo(0, 0);
                                }
                            }
                        } else if (!silentMode) {
                            List<StoryItem> stale = storyCache.get(catIdx);
                            if (stale != null && !stale.isEmpty()) {
                                renderStories(rotateAndDiversifyStories(stale, sessionSnapshot));
                            } else {
                                renderStoriesError();
                            }
                        }
                    }
                });
            }
        });
    }

    private List<String> buildRotatedUrlsForCategory(int catIdx, int seed) {
        List<String> urls = new ArrayList<>();
        String[] base = DISCOVER_CATEGORIES[catIdx];
        int count = base.length - 1;
        if (count > 0) {
            int startOffset = Math.abs(seed) % count;
            for (int i = 0; i < count; i++) {
                urls.add(base[1 + ((startOffset + i) % count)]);
            }
        }
        if (catIdx == 0 && !TextUtils.isEmpty(signedInAccountEmail)) {
            Set<String> selected = loadSelectedTopicIds();
            List<String> topicUrls = new ArrayList<>();
            for (String[] topic : PERSONALIZATION_TOPICS) {
                if (selected.contains(topic[0])) {
                    for (int t = 2; t < topic.length; t++) {
                        topicUrls.add(topic[t]);
                    }
                }
            }
            if (!topicUrls.isEmpty()) {
                Collections.rotate(topicUrls, -(Math.abs(seed) % topicUrls.size()));
                List<String> merged = new ArrayList<>();
                int max = Math.max(topicUrls.size(), urls.size());
                for (int i = 0; i < max; i++) {
                    if (i < topicUrls.size() && !merged.contains(topicUrls.get(i))) merged.add(topicUrls.get(i));
                    if (i < urls.size() && !merged.contains(urls.get(i))) merged.add(urls.get(i));
                }
                return merged;
            }
        }
        return urls;
    }

    private String extractHeadlineStem(String title) {
        if (TextUtils.isEmpty(title)) return "";
        String[] words = title.toLowerCase(Locale.US).replaceAll("[^a-z0-9 ]", " ").trim().split("\\s+");
        if (words.length < 4) return "";
        return words[0] + "_" + words[1] + "_" + words[2] + "_" + words[3];
    }

    private List<StoryItem> fetchFeedsConcurrently(List<String> urls, final int perFeedMax) {
        List<StoryItem> combined = new ArrayList<>();
        if (urls == null || urls.isEmpty()) return combined;
        Set<String> hidden = loadHiddenLinks();
        Set<String> seenKeys = new HashSet<>();
        Set<String> seenStems = new HashSet<>();
        List<Future<List<StoryItem>>> futures = new ArrayList<>();
        for (final String url : urls) {
            futures.add(fetchPool.submit(new Callable<List<StoryItem>>() {
                @Override
                public List<StoryItem> call() {
                    return fetchRssStories(url, perFeedMax);
                }
            }));
        }
        for (Future<List<StoryItem>> f : futures) {
            try {
                List<StoryItem> batch = f.get(5500L, TimeUnit.MILLISECONDS);
                if (batch == null) continue;
                for (StoryItem s : batch) {
                    if (s.link != null && hidden.contains(s.link)) continue;
                    String key = s.title != null ? s.title.toLowerCase(Locale.US) : s.link;
                    String stem = extractHeadlineStem(s.title);
                    if (seenKeys.add(key) && (TextUtils.isEmpty(stem) || seenStems.add(stem))) {
                        combined.add(s);
                    }
                }
            } catch (Throwable ignored) {}
        }
        return combined;
    }

    private List<StoryItem> rotateAndDiversifyStories(List<StoryItem> input, int seed) {
        if (input == null || input.size() <= 1) return input == null ? new ArrayList<StoryItem>() : new ArrayList<>(input);
        List<StoryItem> unseen = new ArrayList<>();
        List<StoryItem> seen = new ArrayList<>();
        for (StoryItem s : input) {
            if (recentHeroLinks.contains(s.link) || TextUtils.equals(s.link, lastRenderedTopLink)) {
                seen.add(s);
            } else {
                unseen.add(s);
            }
        }
        if (unseen.size() > 1) {
            Collections.rotate(unseen, -(Math.abs(seed) % unseen.size()));
        }
        if (seen.size() > 1) {
            Collections.rotate(seen, -(Math.abs(seed + 1) % seen.size()));
        }
        List<StoryItem> combined = new ArrayList<>(unseen.size() + seen.size());
        combined.addAll(interleaveByPublisher(unseen));
        combined.addAll(interleaveByPublisher(seen));
        // Guarantee top hero card changes whenever at least 2 stories are available
        if (combined.size() > 1 && TextUtils.equals(combined.get(0).link, lastRenderedTopLink)) {
            Collections.rotate(combined, -1);
        }
        if (combined.size() > 60) {
            return new ArrayList<>(combined.subList(0, 60));
        }
        return combined;
    }

    private List<StoryItem> interleaveByPublisher(List<StoryItem> items) {
        if (items.size() <= 2) return items;
        Map<String, List<StoryItem>> buckets = new LinkedHashMap<>();
        for (StoryItem item : items) {
            String key = TextUtils.isEmpty(item.source) ? "Discover" : item.source;
            List<StoryItem> list = buckets.get(key);
            if (list == null) {
                list = new ArrayList<>();
                buckets.put(key, list);
            }
            list.add(item);
        }
        List<StoryItem> out = new ArrayList<>(items.size());
        boolean added;
        do {
            added = false;
            for (List<StoryItem> b : buckets.values()) {
                if (!b.isEmpty()) {
                    out.add(b.remove(0));
                    added = true;
                }
            }
        } while (added);
        return out;
    }

    private void recordShownTopHeroes(List<StoryItem> stories, int count) {
        int limit = Math.min(count, stories.size());
        for (int i = 0; i < limit; i++) {
            String link = stories.get(i).link;
            if (!TextUtils.isEmpty(link)) {
                recentHeroLinks.remove(link);
                recentHeroLinks.add(link);
            }
        }
        while (recentHeroLinks.size() > MAX_HERO_HISTORY) {
            String first = recentHeroLinks.iterator().next();
            recentHeroLinks.remove(first);
        }
    }

    private String resolveCategoryUrl(String spec) {
        if (TOKEN_GNEWS_TOP.equals(spec)) {
            return buildLocaleNewsUrl("https://news.google.com/rss");
        }
        if (TOKEN_GNEWS_TOPIC_BIZ.equals(spec)) {
            return buildLocaleNewsUrl("https://news.google.com/rss/headlines/section/topic/BUSINESS");
        }
        if (TOKEN_GNEWS_TOPIC_SPORT.equals(spec)) {
            return buildLocaleNewsUrl("https://news.google.com/rss/headlines/section/topic/SPORTS");
        }
        return spec;
    }

    // ---- Google Account Sign-In & Topic Personalization ----

    private String loadSavedAccountEmail() {
        try {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(PREF_KEY_DISCOVER_ACCOUNT, "");
        } catch (Throwable ignored) {
            return "";
        }
    }

    private String topicPrefsKeyForAccount(String email) {
        String key = TextUtils.isEmpty(email) ? "guest" : email.toLowerCase(Locale.US).replaceAll("[^a-z0-9._-]", "_");
        return PREF_KEY_TOPICS_PREFIX + key;
    }

    private Set<String> loadSelectedTopicIds() {
        Set<String> out = new LinkedHashSet<>();
        try {
            String raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(topicPrefsKeyForAccount(signedInAccountEmail), "tech,ai,world,science");
            if (!TextUtils.isEmpty(raw)) {
                for (String part : raw.split(",")) {
                    String trimmed = part.trim();
                    if (!trimmed.isEmpty()) out.add(trimmed);
                }
            }
        } catch (Throwable ignored) {}
        if (out.isEmpty()) {
            out.addAll(Arrays.asList("tech", "ai", "world", "science"));
        }
        return out;
    }

    private void saveSelectedTopicIds(Set<String> topics) {
        StringBuilder sb = new StringBuilder();
        for (String t : topics) {
            if (sb.length() > 0) sb.append(',');
            sb.append(t);
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(topicPrefsKeyForAccount(signedInAccountEmail), sb.toString())
                .apply();
    }

    public void onGoogleAccountSignedIn(String accountEmail) {
        signedInAccountEmail = accountEmail != null ? accountEmail.trim() : "";
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(PREF_KEY_DISCOVER_ACCOUNT, signedInAccountEmail)
                .apply();
        syncGoogleAccountUi();
        applyTheme(LauncherTheme.isNightMode(context));
        storyCache.clear();
        cacheTimestamps.clear();
        openSessionSeq++;
        activeCategoryIdx = 0;
        rebuildCategoryChips();
        loadStoriesForCategory(0, true, false, false);
    }

    public void signOutGoogleAccount() {
        signedInAccountEmail = "";
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(PREF_KEY_DISCOVER_ACCOUNT)
                .apply();
        syncGoogleAccountUi();
        applyTheme(LauncherTheme.isNightMode(context));
        storyCache.clear();
        cacheTimestamps.clear();
        openSessionSeq++;
        loadStoriesForCategory(activeCategoryIdx, true, false, false);
    }

    private void syncGoogleAccountUi() {
        boolean signedIn = !TextUtils.isEmpty(signedInAccountEmail);
        if (ivAccountIcon != null) {
            ivAccountIcon.setVisibility(signedIn ? View.GONE : View.VISIBLE);
        }
        if (tvAccountInitial != null) {
            if (signedIn) {
                String ch = signedInAccountEmail.substring(0, 1).toUpperCase(Locale.US);
                tvAccountInitial.setText(ch);
                tvAccountInitial.setVisibility(View.VISIBLE);
            } else {
                tvAccountInitial.setVisibility(View.GONE);
            }
        }
        if (btnAccountCircle != null) {
            btnAccountCircle.setContentDescription(signedIn
                    ? ("Google account " + signedInAccountEmail)
                    : "Sign in with Google");
        }
        if (cardGoogleSignIn != null) {
            cardGoogleSignIn.setVisibility(signedIn ? View.GONE : View.VISIBLE);
        }
        if (tvSignedInStrip != null) {
            if (signedIn) {
                tvSignedInStrip.setText("For you • " + signedInAccountEmail + "  •  Personalize");
                tvSignedInStrip.setVisibility(View.VISIBLE);
            } else {
                tvSignedInStrip.setVisibility(View.GONE);
            }
        }
    }

    private void showGoogleAccountDialog() {
        final Activity act = hostActivityRef.get();
        if (act == null || act.isFinishing()) return;
        final float density = act.getResources().getDisplayMetrics().density;
        final boolean isNight = LauncherTheme.isNightMode(act);

        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Math.round(20 * density), Math.round(14 * density),
                Math.round(20 * density), Math.round(8 * density));

        TextView tvAccount = new TextView(act);
        tvAccount.setText(signedInAccountEmail);
        tvAccount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvAccount.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tvAccount.setTextColor(LauncherTheme.accentPrimary(act, isNight));
        root.addView(tvAccount);

        TextView tvHint = new TextView(act);
        tvHint.setText("Select topics synced to your Google feed profile:");
        tvHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvHint.setPadding(0, Math.round(6 * density), 0, Math.round(10 * density));
        tvHint.setTextColor(LauncherTheme.textSecondary(isNight));
        root.addView(tvHint);

        final Set<String> chosen = new LinkedHashSet<>(loadSelectedTopicIds());
        LinearLayout grid = new LinearLayout(act);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < PERSONALIZATION_TOPICS.length; i += 2) {
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.bottomMargin = Math.round(8 * density);
            row.setLayoutParams(rLp);
            for (int c = 0; c < 2 && (i + c) < PERSONALIZATION_TOPICS.length; c++) {
                final String topicId = PERSONALIZATION_TOPICS[i + c][0];
                final String topicLabel = PERSONALIZATION_TOPICS[i + c][1];
                final TextView chip = new TextView(act);
                chip.setText(topicLabel);
                chip.setGravity(Gravity.CENTER);
                chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                chip.setPadding(Math.round(10 * density), Math.round(9 * density),
                        Math.round(10 * density), Math.round(9 * density));
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c == 0) cLp.setMarginEnd(Math.round(8 * density));
                chip.setLayoutParams(cLp);
                styleTopicChip(act, chip, chosen.contains(topicId), density, isNight);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (chosen.contains(topicId)) {
                            if (chosen.size() > 1) chosen.remove(topicId);
                        } else {
                            chosen.add(topicId);
                        }
                        styleTopicChip(act, chip, chosen.contains(topicId), density, isNight);
                    }
                });
                row.addView(chip);
            }
            grid.addView(row);
        }
        root.addView(grid);

        TextView tvActivityLink = new TextView(act);
        tvActivityLink.setText("Manage Google Account & Discover settings");
        tvActivityLink.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvActivityLink.setTextColor(LauncherTheme.accentPrimary(act, isNight));
        tvActivityLink.setPadding(0, Math.round(8 * density), 0, Math.round(4 * density));
        tvActivityLink.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/"));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    act.startActivity(i);
                } catch (Throwable ignored) {}
            }
        });
        root.addView(tvActivityLink);

        new AlertDialog.Builder(act)
                .setTitle("Google Discover Profile")
                .setView(root)
                .setPositiveButton("Apply & Refresh", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        saveSelectedTopicIds(chosen);
                        storyCache.remove(0);
                        cacheTimestamps.remove(0);
                        activeCategoryIdx = 0;
                        openSessionSeq++;
                        rebuildCategoryChips();
                        loadStoriesForCategory(0, true, false, false);
                    }
                })
                .setNeutralButton("Switch Account", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        host.onRequestGoogleFeedSignIn();
                    }
                })
                .setNegativeButton("Sign Out", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        signOutGoogleAccount();
                        Toast.makeText(act, "Signed out from Discover feed", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void styleTopicChip(Context ctx, TextView chip, boolean selected, float density, boolean isNight) {
        int activeFill = LauncherTheme.accentContainer(ctx, isNight);
        int onActive = LauncherTheme.onAccentContainer(ctx, isNight);
        int inactFill = isNight ? 0x22FFFFFF : 0x12000000;
        int inactStroke = isNight ? 0x33FFFFFF : 0x22000000;
        chip.setBackground(LauncherTheme.makeRoundedRectDrawable(
                selected ? activeFill : inactFill,
                selected ? Color.TRANSPARENT : inactStroke,
                14f * density,
                selected ? 0f : 1f * density));
        chip.setTextColor(selected ? onActive : LauncherTheme.textSecondary(isNight));
    }

    public void showManualGoogleLoginFallbackDialog(final Activity act) {
        if (act == null || act.isFinishing()) return;
        final EditText et = new EditText(act);
        et.setHint("example@gmail.com");
        et.setInputType(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        if (!TextUtils.isEmpty(signedInAccountEmail)) {
            et.setText(signedInAccountEmail);
        }
        int pad = Math.round(18 * act.getResources().getDisplayMetrics().density);
        LinearLayout wrap = new LinearLayout(act);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(pad, pad / 2, pad, 0);
        wrap.addView(et);

        new AlertDialog.Builder(act)
                .setTitle("Sign in with Google")
                .setMessage("Link a Google email to personalize Discover topics, or sign in via Google web.")
                .setView(wrap)
                .setPositiveButton("Continue", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String email = et.getText() != null ? et.getText().toString().trim() : "";
                        if (!email.contains("@")) {
                            Toast.makeText(act, "Enter a valid Google email address", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        onGoogleAccountSignedIn(email);
                    }
                })
                .setNeutralButton("Google Web Sign-In", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            Intent i = new Intent(Intent.ACTION_VIEW,
                                    Uri.parse("https://accounts.google.com/ServiceLogin?continue=https://news.google.com"));
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            act.startActivity(i);
                        } catch (Throwable ignored) {}
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String buildLocaleNewsUrl(String baseUrl) {
        Locale loc = Locale.getDefault();
        String lang = !TextUtils.isEmpty(loc.getLanguage()) ? loc.getLanguage() : "en";
        String country = !TextUtils.isEmpty(loc.getCountry()) ? loc.getCountry() : "US";
        String sep = baseUrl.contains("?") ? "&" : "?";
        return baseUrl + sep + "hl=" + lang + "-" + country + "&gl=" + country + "&ceid=" + country + ":" + lang;
    }

    private List<StoryItem> fetchRssStories(String urlStr, int maxItems) {
        List<StoryItem> out = new ArrayList<>();
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(6500);
            conn.setReadTimeout(7500);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36");
            if (conn.getResponseCode() >= 400) return out;
            try (InputStream is = conn.getInputStream()) {
                XmlPullParser p = Xml.newPullParser();
                p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
                p.setInput(is, "UTF-8");

                boolean inItem = false;
                String channelSource = derivePublisherFromUrl(urlStr);
                String title = "", link = "", pubDate = "", source = "", imageUrl = "";
                int bestImgWidth = -1;

                int evt = p.getEventType();
                while (evt != XmlPullParser.END_DOCUMENT && out.size() < maxItems) {
                    String tag = p.getName();
                    if (evt == XmlPullParser.START_TAG && tag != null) {
                        if ("item".equalsIgnoreCase(tag) || "entry".equalsIgnoreCase(tag)) {
                            inItem = true;
                            title = "";
                            link = "";
                            pubDate = "";
                            source = "";
                            imageUrl = "";
                            bestImgWidth = -1;
                        } else if (!inItem && "title".equalsIgnoreCase(tag)) {
                            String chTitle = cleanHtmlText(readSafeText(p));
                            if (!TextUtils.isEmpty(chTitle)) {
                                if (chTitle.contains("Guardian")) channelSource = "The Guardian";
                                else if (chTitle.contains("BBC")) channelSource = "BBC News";
                                else if (chTitle.contains("Verge")) channelSource = "The Verge";
                                else if (chTitle.contains("Ars")) channelSource = "Ars Technica";
                                else if (chTitle.contains("NASA")) channelSource = "NASA";
                                else if (chTitle.contains("IGN")) channelSource = "IGN";
                                else if (chTitle.length() <= 28) channelSource = chTitle;
                            }
                        } else if (inItem) {
                            String low = tag.toLowerCase(Locale.US);
                            if ("title".equals(low)) {
                                title = cleanHtmlText(readSafeText(p));
                            } else if ("link".equals(low)) {
                                String href = p.getAttributeValue(null, "href");
                                if (!TextUtils.isEmpty(href)) {
                                    link = href.trim();
                                } else {
                                    link = readSafeText(p).trim();
                                }
                            } else if ("pubdate".equals(low) || "updated".equals(low) || "published".equals(low)) {
                                pubDate = readSafeText(p);
                            } else if ("source".equals(low)) {
                                source = cleanHtmlText(readSafeText(p));
                            } else if ("media:content".equals(low) || "media:thumbnail".equals(low)
                                    || "enclosure".equals(low) || "itunes:image".equals(low)) {
                                String mediaUrl = p.getAttributeValue(null, "url");
                                if (TextUtils.isEmpty(mediaUrl)) mediaUrl = p.getAttributeValue(null, "href");
                                String mediaType = p.getAttributeValue(null, "type");
                                String widthStr = p.getAttributeValue(null, "width");
                                if (!TextUtils.isEmpty(mediaUrl)
                                        && (TextUtils.isEmpty(mediaType) || mediaType.startsWith("image") || !"enclosure".equals(low))) {
                                    int w = parseSafeInt(widthStr, 300);
                                    if (w > bestImgWidth || TextUtils.isEmpty(imageUrl)) {
                                        bestImgWidth = w;
                                        imageUrl = normalizeImageUrl(mediaUrl);
                                    }
                                }
                            } else if ("storyimage".equals(low) || "fullimage".equals(low)) {
                                String imgTagText = readSafeText(p);
                                if (TextUtils.isEmpty(imageUrl) && !TextUtils.isEmpty(imgTagText)) {
                                    imageUrl = normalizeImageUrl(imgTagText);
                                }
                            } else if ("description".equals(low) || "content:encoded".equals(low)
                                    || "summary".equals(low) || "content".equals(low)) {
                                String desc = readSafeText(p);
                                if (TextUtils.isEmpty(imageUrl) && !TextUtils.isEmpty(desc)) {
                                    Matcher m = IMG_SRC_PATTERN.matcher(desc);
                                    if (m.find()) {
                                        imageUrl = normalizeImageUrl(m.group(1));
                                    }
                                }
                            }
                        }
                    } else if (evt == XmlPullParser.END_TAG && tag != null
                            && ("item".equalsIgnoreCase(tag) || "entry".equalsIgnoreCase(tag)) && inItem) {
                        inItem = false;
                        if (!TextUtils.isEmpty(title) && !TextUtils.isEmpty(link)) {
                            int sep = title.lastIndexOf(" - ");
                            if (TextUtils.isEmpty(source) && sep > 12) {
                                source = title.substring(sep + 3).trim();
                                title = title.substring(0, sep).trim();
                            }
                            if (TextUtils.isEmpty(source)) {
                                source = channelSource;
                            }
                            out.add(new StoryItem(title, source, link, formatShortDate(pubDate), imageUrl));
                        }
                    }
                    evt = p.next();
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return out;
    }

    private String derivePublisherFromUrl(String urlStr) {
        if (urlStr == null) return "Discover";
        if (urlStr.contains("thehindu.com")) return "The Hindu";
        if (urlStr.contains("indianexpress.com")) return "Indian Express";
        if (urlStr.contains("ndtv")) return "NDTV";
        if (urlStr.contains("timesofindia")) return "Times of India";
        if (urlStr.contains("economictimes")) return "Economic Times";
        if (urlStr.contains("espncricinfo")) return "ESPNcricinfo";
        if (urlStr.contains("theguardian.com")) return "The Guardian";
        if (urlStr.contains("bbci.co.uk")) return "BBC News";
        if (urlStr.contains("theverge.com")) return "The Verge";
        if (urlStr.contains("techcrunch.com")) return "TechCrunch";
        if (urlStr.contains("wired.com")) return "Wired";
        if (urlStr.contains("arstechnica.com")) return "Ars Technica";
        if (urlStr.contains("nasa.gov")) return "NASA";
        if (urlStr.contains("sciencedaily.com")) return "ScienceDaily";
        if (urlStr.contains("cnbc.com")) return "CNBC";
        if (urlStr.contains("espn.com")) return "ESPN";
        if (urlStr.contains("ign.com")) return "IGN";
        if (urlStr.contains("polygon.com")) return "Polygon";
        if (urlStr.contains("variety.com")) return "Variety";
        if (urlStr.contains("news.google.com")) return "Google News";
        return "Discover";
    }

    private int parseSafeInt(String s, int def) {
        if (TextUtils.isEmpty(s)) return def;
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable ignored) {
            return def;
        }
    }

    private String normalizeImageUrl(String raw) {
        if (TextUtils.isEmpty(raw)) return "";
        String clean = raw.replace("&amp;", "&").trim();
        if (clean.contains("J6_coFbogxhRI9iM864NL_liGXvsQp2AupsKei7z0cNNfDvGUmWUy20nuUhkREQyrpY4bEeIBuc")) {
            return "";
        }
        return clean;
    }

    private String cleanHtmlText(String raw) {
        if (TextUtils.isEmpty(raw)) return "";
        try {
            return Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString().trim();
        } catch (Throwable ignored) {
            return raw.trim();
        }
    }

    private String readSafeText(XmlPullParser p) {
        String text = "";
        try {
            if (p.next() == XmlPullParser.TEXT) {
                text = p.getText();
                p.nextTag();
            }
        } catch (Throwable ignored) {}
        return text != null ? text.trim() : "";
    }

    private String formatShortDate(String raw) {
        if (TextUtils.isEmpty(raw)) return "Today";
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US);
            Date d = fmt.parse(raw);
            if (d != null) {
                long mins = Math.max(1, (System.currentTimeMillis() - d.getTime()) / 60000L);
                if (mins < 60) return mins + "m ago";
                long hrs = mins / 60L;
                if (hrs < 24) return hrs + "h ago";
                return (hrs / 24L) + "d ago";
            }
        } catch (Throwable ignored) {}
        return "Today";
    }

    private void renderLoadingStories() {
        if (llStoriesContainer == null) return;
        llStoriesContainer.removeAllViews();
        final float density = context.getResources().getDisplayMetrics().density;
        boolean isNight = LauncherTheme.isNightMode(context);

        for (int i = 0; i < 3; i++) {
            LinearLayout skeleton = new LinearLayout(context);
            skeleton.setOrientation(LinearLayout.VERTICAL);
            skeleton.setTag("feed_card");
            LinearLayout.LayoutParams skLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            skLp.setMargins(Math.round(16 * density), 0, Math.round(16 * density), Math.round(14 * density));
            skeleton.setLayoutParams(skLp);
            skeleton.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    LauncherTheme.cardSurfaceColor(context, isNight),
                    LauncherTheme.cardStrokeColor(context, isNight),
                    20f * density, 1f * density));

            View imgBox = new View(context);
            imgBox.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round(168 * density)));
            imgBox.setBackgroundColor(isNight ? 0x16FFFFFF : 0x10000000);
            skeleton.addView(imgBox);

            TextView tv = new TextView(context);
            tv.setText(i == 0 ? "Loading Discover feed…" : "");
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            tv.setPadding(Math.round(16 * density), Math.round(14 * density),
                    Math.round(16 * density), Math.round(16 * density));
            tv.setTextColor(LauncherTheme.textSecondary(isNight));
            tv.setTag("feed_subtext");
            skeleton.addView(tv);
            llStoriesContainer.addView(skeleton);
        }
    }

    private void renderStoriesError() {
        if (llStoriesContainer == null) return;
        llStoriesContainer.removeAllViews();
        final float density = context.getResources().getDisplayMetrics().density;
        boolean isNight = LauncherTheme.isNightMode(context);

        LinearLayout errCard = new LinearLayout(context);
        errCard.setOrientation(LinearLayout.VERTICAL);
        errCard.setTag("feed_card");
        LinearLayout.LayoutParams ecLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ecLp.setMargins(Math.round(16 * density), Math.round(8 * density), Math.round(16 * density), 0);
        errCard.setLayoutParams(ecLp);
        errCard.setPadding(Math.round(18 * density), Math.round(20 * density),
                Math.round(18 * density), Math.round(20 * density));
        errCard.setBackground(LauncherTheme.makeRoundedRectDrawable(
                LauncherTheme.cardSurfaceColor(context, isNight),
                LauncherTheme.cardStrokeColor(context, isNight),
                20f * density, 1f * density));

        TextView tv = new TextView(context);
        tv.setText("Pull down to retry, or tap here to open Google Discover.");
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTextColor(LauncherTheme.textSecondary(isNight));
        tv.setTag("feed_subtext");
        errCard.addView(tv);
        errCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.onOpenGoogleDiscover();
            }
        });
        llStoriesContainer.addView(errCard);
    }

    private void renderSavedEmptyState() {
        if (llStoriesContainer == null) return;
        activeRenderedStories = new ArrayList<>();
        renderedUpToIndex = 0;
        llStoriesContainer.removeAllViews();
        final float density = context.getResources().getDisplayMetrics().density;
        boolean isNight = LauncherTheme.isNightMode(context);

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setTag("feed_card");
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.setMargins(Math.round(16 * density), Math.round(8 * density), Math.round(16 * density), 0);
        card.setLayoutParams(scLp);
        card.setPadding(Math.round(18 * density), Math.round(22 * density),
                Math.round(18 * density), Math.round(22 * density));
        card.setBackground(LauncherTheme.makeRoundedRectDrawable(
                LauncherTheme.cardSurfaceColor(context, isNight),
                LauncherTheme.cardStrokeColor(context, isNight),
                20f * density, 1f * density));

        TextView tv = new TextView(context);
        tv.setText("No saved stories yet. Tap Save on any story card to keep it here for offline or later reading.");
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTextColor(LauncherTheme.textSecondary(isNight));
        tv.setTag("feed_subtext");
        card.addView(tv);
        llStoriesContainer.addView(card);
        applyTheme(isNight);
    }

    private void renderStories(List<StoryItem> stories) {
        if (llStoriesContainer == null) return;
        activeRenderedStories = stories != null ? new ArrayList<>(stories) : new ArrayList<StoryItem>();
        lastRenderedTopLink = (!activeRenderedStories.isEmpty() && activeRenderedStories.get(0).link != null)
                ? activeRenderedStories.get(0).link : "";
        renderedUpToIndex = 0;
        llStoriesContainer.removeAllViews();
        appendStoriesSlice(0, Math.min(INITIAL_RENDER_BATCH, activeRenderedStories.size()));
    }

    private void appendNextStoriesBatch() {
        if (activeRenderedStories == null || renderedUpToIndex >= activeRenderedStories.size()) return;
        int end = Math.min(activeRenderedStories.size(), renderedUpToIndex + PAGINATION_STEP);
        appendStoriesSlice(renderedUpToIndex, end);
    }

    private void appendStoriesSlice(int startIdx, int endIdx) {
        if (llStoriesContainer == null || startIdx >= endIdx) return;
        // Remove existing footer actions before appending next batch
        int childCount = llStoriesContainer.getChildCount();
        if (childCount > 0 && "feed_footer_actions".equals(llStoriesContainer.getChildAt(childCount - 1).getTag())) {
            llStoriesContainer.removeViewAt(childCount - 1);
        }

        final float density = context.getResources().getDisplayMetrics().density;
        final boolean isNight = LauncherTheme.isNightMode(context);
        final float cornerPx = 20f * density;
        final int hMargin = Math.round(16 * density);
        final int heroHeightPx = Math.max(Math.round(182 * density), Math.round((screenWidthPx - 32 * density) * 0.56f));
        Set<String> savedLinks = loadSavedLinkSet();

        for (int i = startIdx; i < endIdx; i++) {
            final StoryItem s = activeRenderedStories.get(i);
            final int index = i;

            final LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            card.setLayoutParams(cLp);

            final ImageView ivHero = new ImageView(context);
            LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, heroHeightPx);
            hLp.setMargins(hMargin, Math.round(14 * density), hMargin, 0);
            ivHero.setLayoutParams(hLp);
            ivHero.setScaleType(ImageView.ScaleType.CENTER_CROP);
            ivHero.setClipToOutline(true);
            ivHero.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), cornerPx);
                }
            });
            ivHero.setBackgroundColor(isNight ? 0x16FFFFFF : 0x0C000000);
            if (!TextUtils.isEmpty(s.imageUrl) || index < 20) {
                ivHero.setVisibility(View.VISIBLE);
                bindStoryHeroImage(ivHero, s, screenWidthPx);
            } else {
                ivHero.setVisibility(View.GONE);
            }
            card.addView(ivHero);

            LinearLayout body = new LinearLayout(context);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(hMargin, Math.round(12 * density), hMargin, Math.round(14 * density));

            TextView tvTitle = new TextView(context);
            tvTitle.setText(s.title);
            tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18.5f);
            tvTitle.setLineSpacing(0f, 1.22f);
            tvTitle.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            tvTitle.setTextColor(LauncherTheme.textPrimary(isNight));
            tvTitle.setMaxLines(3);
            tvTitle.setEllipsize(TextUtils.TruncateAt.END);
            tvTitle.setTag("feed_title");
            body.addView(tvTitle);

            LinearLayout footer = new LinearLayout(context);
            footer.setOrientation(LinearLayout.HORIZONTAL);
            footer.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            fLp.topMargin = Math.round(10 * density);
            footer.setLayoutParams(fLp);

            TextView pubBadge = new TextView(context);
            String badgeChar = TextUtils.isEmpty(s.source) ? "G" : s.source.substring(0, 1).toUpperCase(Locale.US);
            pubBadge.setText(badgeChar);
            pubBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            pubBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            pubBadge.setGravity(Gravity.CENTER);
            int badgeSize = Math.round(18 * density);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(badgeSize, badgeSize);
            bLp.setMarginEnd(Math.round(8 * density));
            pubBadge.setLayoutParams(bLp);
            pubBadge.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    LauncherTheme.accentContainer(context, isNight), Color.TRANSPARENT, badgeSize * 0.5f, 0f));
            pubBadge.setTextColor(LauncherTheme.onAccentContainer(context, isNight));
            pubBadge.setTag("feed_chip_active");
            footer.addView(pubBadge);

            TextView tvMeta = new TextView(context);
            tvMeta.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            String src = TextUtils.isEmpty(s.source) ? "Discover" : s.source;
            tvMeta.setText(src + " • " + s.pubDate);
            tvMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tvMeta.setTextColor(LauncherTheme.textSecondary(isNight));
            tvMeta.setSingleLine(true);
            tvMeta.setEllipsize(TextUtils.TruncateAt.END);
            tvMeta.setTag("feed_subtext");
            footer.addView(tvMeta);

            final int actBtnSz = Math.round(32 * density);
            final int actPad = Math.round(7 * density);
            final boolean[] savedState = new boolean[]{savedLinks.contains(s.link)};
            final ImageView btnSave = new ImageView(context);
            btnSave.setLayoutParams(new LinearLayout.LayoutParams(actBtnSz, actBtnSz));
            btnSave.setPadding(actPad, actPad, actPad, actPad);
            btnSave.setImageResource(R.drawable.ic_thumb_up);
            btnSave.setTag(savedState[0] ? "feed_accent_icon" : "feed_icon_tint");
            btnSave.setColorFilter(savedState[0]
                    ? LauncherTheme.accentPrimary(context, isNight)
                    : LauncherTheme.iconSecondary(isNight));
            btnSave.setBackgroundResource(R.drawable.popup_item_bg);
            btnSave.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean nowSaved = toggleSavedStory(s);
                    savedState[0] = nowSaved;
                    btnSave.setTag(nowSaved ? "feed_accent_icon" : "feed_icon_tint");
                    btnSave.setColorFilter(nowSaved
                            ? LauncherTheme.accentPrimary(context, isNight)
                            : LauncherTheme.iconSecondary(LauncherTheme.isNightMode(context)));
                    Toast.makeText(context, nowSaved ? "Saved to Discover" : "Removed from Saved", Toast.LENGTH_SHORT).show();
                }
            });
            footer.addView(btnSave);

            ImageView btnHide = new ImageView(context);
            btnHide.setLayoutParams(new LinearLayout.LayoutParams(actBtnSz, actBtnSz));
            btnHide.setPadding(actPad, actPad, actPad, actPad);
            btnHide.setImageResource(R.drawable.ic_thumb_down);
            btnHide.setTag("feed_icon_tint");
            btnHide.setColorFilter(LauncherTheme.iconSecondary(isNight));
            btnHide.setBackgroundResource(R.drawable.popup_item_bg);
            btnHide.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    hideStoryLink(s.link);
                    if (llStoriesContainer != null) {
                        llStoriesContainer.removeView(card);
                    }
                    activeRenderedStories.remove(s);
                }
            });
            footer.addView(btnHide);

            ImageView btnMore = new ImageView(context);
            btnMore.setLayoutParams(new LinearLayout.LayoutParams(actBtnSz, actBtnSz));
            btnMore.setPadding(actPad, actPad, actPad, actPad);
            btnMore.setImageResource(R.drawable.ic_more_vert);
            btnMore.setTag("feed_icon_tint");
            btnMore.setColorFilter(LauncherTheme.iconSecondary(isNight));
            btnMore.setBackgroundResource(R.drawable.popup_item_bg);
            btnMore.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Activity act = hostActivityRef.get();
                    if (act == null || act.isFinishing()) {
                        shareStory(s);
                        return;
                    }
                    String[] actions = new String[]{
                            savedState[0] ? "Unsave story" : "Save story",
                            "Share",
                            "Not interested",
                            "Discover settings"
                    };
                    new AlertDialog.Builder(act)
                            .setItems(actions, new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface d, int w) {
                                    if (w == 0) btnSave.performClick();
                                    else if (w == 1) shareStory(s);
                                    else if (w == 2) btnHide.performClick();
                                    else showDiscoverCategoryAndAccountSheet();
                                }
                            })
                            .show();
                }
            });
            footer.addView(btnMore);

            body.addView(footer);
            card.addView(body);

            View divider = new View(context);
            divider.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Math.round(0.75f * density))));
            divider.setTag("feed_divider");
            card.addView(divider);

            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        Intent viewIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(s.link));
                        viewIntent.putExtra("android.support.customtabs.extra.TOOLBAR_COLOR",
                                LauncherTheme.isNightMode(context) ? 0xFF131314 : 0xFFFFFFFF);
                        viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        context.startActivity(viewIntent);
                    } catch (Throwable ignored) {}
                }
            });
            llStoriesContainer.addView(card);
        }

        renderedUpToIndex = endIdx;
        addFeedFooterRow(density, isNight);
        applyTheme(isNight);
    }

    private void addFeedFooterRow(float density, boolean isNight) {
        if (llStoriesContainer == null) return;
        LinearLayout footerRow = new LinearLayout(context);
        footerRow.setOrientation(LinearLayout.HORIZONTAL);
        footerRow.setGravity(Gravity.CENTER);
        footerRow.setTag("feed_footer_actions");
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.setMargins(Math.round(16 * density), Math.round(14 * density),
                Math.round(16 * density), Math.round(12 * density));
        footerRow.setLayoutParams(fLp);

        boolean hasMore = renderedUpToIndex < activeRenderedStories.size();
        TextView btnMore = new TextView(context);
        btnMore.setText(hasMore ? "Load more stories" : "Refresh feed");
        btnMore.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        btnMore.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btnMore.setGravity(Gravity.CENTER);
        btnMore.setPadding(Math.round(16 * density), Math.round(10 * density),
                Math.round(16 * density), Math.round(10 * density));
        btnMore.setTag("feed_chip");
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mLp.setMarginEnd(Math.round(8 * density));
        btnMore.setLayoutParams(mLp);
        btnMore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (renderedUpToIndex < activeRenderedStories.size()) {
                    appendNextStoriesBatch();
                } else {
                    triggerPullToRefresh();
                }
            }
        });
        footerRow.addView(btnMore);

        TextView btnOrigGoogle = new TextView(context);
        btnOrigGoogle.setText("Full Google App");
        btnOrigGoogle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        btnOrigGoogle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btnOrigGoogle.setGravity(Gravity.CENTER);
        btnOrigGoogle.setPadding(Math.round(16 * density), Math.round(10 * density),
                Math.round(16 * density), Math.round(10 * density));
        btnOrigGoogle.setTag("feed_chip_active");
        btnOrigGoogle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btnOrigGoogle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                host.onOpenGoogleDiscover();
            }
        });
        footerRow.addView(btnOrigGoogle);
        llStoriesContainer.addView(footerRow);
    }

    private Set<String> loadHiddenLinks() {
        Set<String> out = new HashSet<>();
        try {
            Set<String> raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getStringSet(PREF_KEY_HIDDEN_LINKS, null);
            if (raw != null) out.addAll(raw);
        } catch (Throwable ignored) {}
        return out;
    }

    private void hideStoryLink(String link) {
        if (TextUtils.isEmpty(link)) return;
        Set<String> cur = new HashSet<>(loadHiddenLinks());
        cur.add(link);
        if (cur.size() > 200) {
            cur.remove(cur.iterator().next());
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putStringSet(PREF_KEY_HIDDEN_LINKS, cur)
                .apply();
    }

    private List<StoryItem> loadSavedStoriesList() {
        List<StoryItem> out = new ArrayList<>();
        try {
            String raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(PREF_KEY_SAVED_STORIES, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String title = o.optString("title", "");
                String link = o.optString("link", "");
                if (!TextUtils.isEmpty(title) && !TextUtils.isEmpty(link)) {
                    out.add(new StoryItem(title, o.optString("source", "Saved"), link,
                            o.optString("date", "Saved"), o.optString("img", "")));
                }
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private Set<String> loadSavedLinkSet() {
        Set<String> set = new HashSet<>();
        for (StoryItem s : loadSavedStoriesList()) {
            if (!TextUtils.isEmpty(s.link)) set.add(s.link);
        }
        return set;
    }

    private boolean toggleSavedStory(StoryItem item) {
        if (item == null || TextUtils.isEmpty(item.link)) return false;
        List<StoryItem> list = loadSavedStoriesList();
        boolean removed = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (item.link.equals(list.get(i).link)) {
                list.remove(i);
                removed = true;
            }
        }
        if (!removed) {
            list.add(0, item);
            if (list.size() > 40) {
                list = new ArrayList<>(list.subList(0, 40));
            }
        }
        try {
            JSONArray arr = new JSONArray();
            for (StoryItem s : list) {
                JSONObject o = new JSONObject();
                o.put("title", s.title);
                o.put("source", s.source);
                o.put("link", s.link);
                o.put("date", s.pubDate);
                o.put("img", s.imageUrl != null ? s.imageUrl : "");
                arr.put(o);
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(PREF_KEY_SAVED_STORIES, arr.toString())
                    .apply();
        } catch (Throwable ignored) {}
        return !removed;
    }

    private void bindStoryHeroImage(final ImageView target, final StoryItem story, final int maxWidthPx) {
        final String key = !TextUtils.isEmpty(story.imageUrl) ? story.imageUrl : ("og:" + story.link);
        target.setTag(key);
        Bitmap cached = !TextUtils.isEmpty(story.imageUrl) ? imageCache.get(story.imageUrl) : null;
        if (cached != null && !cached.isRecycled()) {
            target.setImageBitmap(cached);
            target.setAlpha(1f);
            return;
        }
        target.setImageDrawable(null);
        imageExecutor.execute(new Runnable() {
            @Override
            public void run() {
                String imgUrl = story.imageUrl;
                if (TextUtils.isEmpty(imgUrl) && !TextUtils.isEmpty(story.link)) {
                    imgUrl = fetchOpenGraphImageUrl(story.link);
                    if (!TextUtils.isEmpty(imgUrl)) {
                        story.imageUrl = imgUrl;
                    }
                }
                Bitmap bmp = null;
                if (!TextUtils.isEmpty(imgUrl)) {
                    bmp = imageCache.get(imgUrl);
                    if (bmp == null || bmp.isRecycled()) {
                        bmp = downloadScaledBitmap(imgUrl, Math.max(480, maxWidthPx));
                        if (bmp != null) {
                            imageCache.put(imgUrl, bmp);
                        }
                    }
                }
                final Bitmap finalBmp = bmp;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!key.equals(target.getTag())) return;
                        if (finalBmp != null && !finalBmp.isRecycled()) {
                            target.setVisibility(View.VISIBLE);
                            target.setAlpha(0f);
                            target.setImageBitmap(finalBmp);
                            target.animate().alpha(1f).setDuration(180L).start();
                        } else if (TextUtils.isEmpty(story.imageUrl)) {
                            target.setVisibility(View.GONE);
                        }
                    }
                });
            }
        });
    }

    private String fetchOpenGraphImageUrl(String articleUrl) {
        if (TextUtils.isEmpty(articleUrl) || articleUrl.contains("news.google.com/rss/articles")) {
            return "";
        }
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(articleUrl).openConnection();
            conn.setConnectTimeout(4000);
            conn.setReadTimeout(4500);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36");
            if (conn.getResponseCode() >= 400) return "";
            try (InputStream is = conn.getInputStream()) {
                byte[] buf = new byte[4096];
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                int read;
                while (baos.size() < 48 * 1024 && (read = is.read(buf)) != -1) {
                    baos.write(buf, 0, read);
                }
                String html = baos.toString("UTF-8");
                Matcher m1 = OG_IMAGE_PATTERN.matcher(html);
                if (m1.find()) return normalizeImageUrl(m1.group(1));
                Matcher m2 = OG_IMAGE_ALT_PATTERN.matcher(html);
                if (m2.find()) return normalizeImageUrl(m2.group(1));
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return "";
    }

    private Bitmap downloadScaledBitmap(String imageUrl, int targetWidth) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(imageUrl).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(6500);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36");
            if (conn.getResponseCode() >= 400) return null;
            byte[] data;
            try (InputStream is = conn.getInputStream()) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while (baos.size() < 2 * 1024 * 1024 && (n = is.read(buf)) != -1) {
                    baos.write(buf, 0, n);
                }
                data = baos.toByteArray();
            }
            if (data.length == 0) return null;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, opts);
            int sample = 1;
            if (opts.outWidth > targetWidth && targetWidth > 0) {
                while ((opts.outWidth / (sample * 2)) >= targetWidth) {
                    sample *= 2;
                }
            }
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private void shareStory(StoryItem s) {
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, s.title);
            send.putExtra(Intent.EXTRA_TEXT, s.title + "\n" + s.link);
            Intent chooser = Intent.createChooser(send, "Share story");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(chooser);
        } catch (Throwable ignored) {}
    }

    public FrameLayout getView() {
        return feedContainer;
    }

    public void shutdown() {
        mainHandler.removeCallbacksAndMessages(null);
        feedExecutor.shutdownNow();
        fetchPool.shutdownNow();
        imageExecutor.shutdownNow();
    }

    public void applyTheme(boolean isNight) {
        if (feedContainer == null) return;
        final float density = context.getResources().getDisplayMetrics().density;
        int style = LauncherTheme.getActiveSurfaceStyle(context);
        if (style == LauncherTheme.SURFACE_LIQUID_GLASS) {
            feedContainer.setBackgroundColor(LauncherTheme.withAlpha(
                    LauncherTheme.resolvePixelBlurBaseTone(context, isNight, false), isNight ? 0x62 : 0x7C));
        } else if (style == LauncherTheme.SURFACE_LIQUID_GLASS_IOS) {
            feedContainer.setBackgroundColor(isNight ? 0x22080E18 : 0x26EAF4FF);
        } else if (style == LauncherTheme.SURFACE_AMOLED_MINIMAL) {
            feedContainer.setBackgroundColor(isNight ? 0xFF000000 : 0xFFFFFFFF);
        } else {
            feedContainer.setBackgroundColor(isNight ? 0xFF131314 : 0xFFFFFFFF);
        }
        int cardFill;
        int cardStroke;
        if (style == LauncherTheme.SURFACE_PIXEL_CLEAN) {
            cardFill = isNight ? 0xFF1F1F21 : 0xFFFFFFFF;
            cardStroke = isNight ? 0x1EFFFFFF : 0x16000000;
        } else {
            cardFill = LauncherTheme.cardSurfaceColor(context, isNight);
            cardStroke = LauncherTheme.cardStrokeColor(context, isNight);
        }
        int accentFill = LauncherTheme.accentContainer(context, isNight);
        int onAccent = LauncherTheme.onAccentContainer(context, isNight);
        int accentPrimary = LauncherTheme.accentPrimary(context, isNight);

        if (pullRefreshPill != null) {
            if (LauncherTheme.isLiquidGlass(style)) {
                pullRefreshPill.setBackground(LauncherTheme.makeSurfaceCardDrawable(context, isNight, 22f));
            } else {
                pullRefreshPill.setBackground(LauncherTheme.makeRoundedRectDrawable(cardFill, cardStroke, 22f * density, 1f * density));
            }
            if (pbPullRefresh != null) {
                pbPullRefresh.setIndeterminateTintList(ColorStateList.valueOf(accentPrimary));
            }
        }

        if (btnAccountCircle != null) {
            boolean signedIn = !TextUtils.isEmpty(signedInAccountEmail);
            if (signedIn) {
                btnAccountCircle.setBackground(LauncherTheme.makeRoundedRectDrawable(
                        accentPrimary, Color.TRANSPARENT, 17f * density, 0f));
                if (tvAccountInitial != null) {
                    tvAccountInitial.setTextColor(Color.luminance(accentPrimary) < 0.45f ? Color.WHITE : 0xFF111318);
                }
            } else {
                btnAccountCircle.setBackground(LauncherTheme.makeRoundedRectDrawable(
                        cardFill, cardStroke, 17f * density, 1f * density));
            }
        }

        if (feedContent != null) {
            applyThemeRecursive(feedContent, style, isNight, cardFill, cardStroke, accentFill, onAccent, accentPrimary, density);
            LauncherTheme.applySystemFontToViewTree(context, feedContent);
        }
        if (pullRefreshPill != null) {
            applyThemeRecursive(pullRefreshPill, style, isNight, cardFill, cardStroke, accentFill, onAccent, accentPrimary, density);
            LauncherTheme.applySystemFontToViewTree(context, pullRefreshPill);
        }
    }

    private void applyThemeRecursive(View v, int style, boolean isNight, int cardFill, int cardStroke,
                                     int accentFill, int onAccent, int accentPrimary, float density) {
        Object tag = v.getTag();
        if ("feed_card".equals(tag)) {
            if (LauncherTheme.isLiquidGlass(style)) {
                v.setBackground(LauncherTheme.makeSurfaceCardDrawable(context, isNight, 20f));
            } else {
                v.setBackground(LauncherTheme.makeRoundedRectDrawable(cardFill, cardStroke, 20f * density, 1f * density));
            }
        } else if ("feed_outline_card".equals(tag)) {
            int outlineStroke = isNight ? 0x36FFFFFF : 0x20000000;
            v.setBackground(LauncherTheme.makeRoundedRectDrawable(
                    Color.TRANSPARENT, outlineStroke, 16f * density, 1f * density));
        } else if ("feed_divider".equals(tag)) {
            v.setBackgroundColor(isNight ? 0x1AFFFFFF : 0x12000000);
        } else if ("feed_wordmark".equals(tag) && v instanceof TextView) {
            ((TextView) v).setTextColor(isNight ? 0xFFE8EAED : 0xFF5F6368);
        } else if ("feed_circle_btn".equals(tag)) {
            v.setBackground(LauncherTheme.makeRoundedRectDrawable(cardFill, cardStroke, 17f * density, 1f * density));
        } else if ("feed_icon_tint".equals(tag) && v instanceof ImageView) {
            ((ImageView) v).setColorFilter(LauncherTheme.iconSecondary(isNight));
        } else if ("feed_accent_icon".equals(tag) && v instanceof ImageView) {
            ((ImageView) v).setColorFilter(accentPrimary);
        } else if ("feed_chip_active".equals(tag)) {
            v.setBackground(LauncherTheme.makeRoundedRectDrawable(accentFill, Color.TRANSPARENT, 18f * density, 0f));
            if (v instanceof TextView) ((TextView) v).setTextColor(onAccent);
        } else if ("feed_chip".equals(tag)) {
            v.setBackground(LauncherTheme.makeRoundedRectDrawable(cardFill, cardStroke, 18f * density, 1f * density));
            if (v instanceof TextView) ((TextView) v).setTextColor(LauncherTheme.textSecondary(isNight));
        } else if ("feed_title".equals(tag) && v instanceof TextView) {
            ((TextView) v).setTextColor(LauncherTheme.textPrimary(isNight));
        } else if ("feed_subtext".equals(tag) && v instanceof TextView) {
            ((TextView) v).setTextColor(LauncherTheme.textSecondary(isNight));
        } else if ("feed_share_text".equals(tag) && v instanceof TextView) {
            ((TextView) v).setTextColor(accentPrimary);
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyThemeRecursive(vg.getChildAt(i), style, isNight, cardFill, cardStroke,
                        accentFill, onAccent, accentPrimary, density);
            }
        }
    }

    public void updateData(LiveWeatherController weather, AtAGlanceEngine glanceEngine,
                           boolean calendarEnabled, List<AppInfo> frequentApps) {
        if (feedContainer == null) return;
        final float density = context.getResources().getDisplayMetrics().density;
        if (tvFeedWeatherTemp != null) {
            tvFeedWeatherTemp.setText(weather != null && weather.hasData() ? weather.getFormattedTemp() : "--°");
        }
        if (ivFeedWeatherIcon != null && weather != null) {
            ivFeedWeatherIcon.setImageResource(weather.getIconResId());
        }
        if (tvFeedWeatherDesc != null) {
            String dateStr = new SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(new Date());
            tvFeedWeatherDesc.setText(dateStr);
        }
        if (tvFeedBriefing != null) {
            AtAGlanceEngine.ContextChip chip = glanceEngine != null
                    ? glanceEngine.resolvePriorityChip(calendarEnabled) : null;
            tvFeedBriefing.setText(chip != null ? chip.text : "All clear today");
        }
        if (llFeedFrequentApps != null && frequentApps != null && !frequentApps.isEmpty()) {
            llFeedFrequentApps.setVisibility(View.VISIBLE);
            llFeedFrequentApps.removeAllViews();
            boolean isNight = LauncherTheme.isNightMode(context);
            int count = Math.min(5, frequentApps.size());
            for (int i = 0; i < count; i++) {
                final AppInfo app = frequentApps.get(i);
                LinearLayout cell = new LinearLayout(context);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                cell.setLayoutParams(clp);
                cell.setPadding(Math.round(4 * density), Math.round(2 * density),
                        Math.round(4 * density), Math.round(2 * density));

                final ImageView iv = new ImageView(context);
                int iconPx = Math.round(36 * density);
                iv.setLayoutParams(new LinearLayout.LayoutParams(iconPx, iconPx));
                if (app.icon != null) iv.setImageDrawable(app.icon);
                cell.addView(iv);

                TextView tv = new TextView(context);
                tv.setText(app.label);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                tv.setTextColor(LauncherTheme.textPrimary(isNight));
                tv.setSingleLine(true);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                tv.setGravity(Gravity.CENTER);
                tv.setPadding(0, Math.round(4 * density), 0, 0);
                tv.setTag("feed_title");
                cell.addView(tv);

                cell.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        host.onLaunchApp(app, iv);
                    }
                });
                llFeedFrequentApps.addView(cell);
            }
        } else if (llFeedFrequentApps != null) {
            llFeedFrequentApps.setVisibility(View.GONE);
        }
    }
}
