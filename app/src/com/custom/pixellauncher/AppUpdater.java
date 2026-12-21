package com.custom.pixellauncher;

import android.app.Activity;
import android.app.Dialog;
import android.app.PendingIntent;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.security.MessageDigest;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Checks LW Launcher's GitHub repository for the latest release, displays a
 * themed "What's New" dialog with Download & Cancel controls, streams the APK
 * with live progress and optional SHA-256 verification, and commits it via
 * Android's PackageInstaller session so no manual browser download is needed.
 */
public final class AppUpdater {

    private static final String RELEASES_LATEST_API =
            "https://api.github.com/repos/srijibdalal1974/lw-launcher/releases/latest";

    private static final String PREFS_NAME = "PixelLauncherPrefs";
    private static final String PREF_AUTO_CHECK_ENABLED = "pref_auto_update_enabled";
    private static final String PREF_LAST_CHECK_MS = "pref_auto_update_last_check_ms";
    private static final String PREF_DISMISSED_TAG = "pref_auto_update_dismissed_tag";
    private static final String PREF_DISMISSED_AT_MS = "pref_auto_update_dismissed_at_ms";

    private static final long AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L; // 6 hours
    private static final long DISMISS_COOLDOWN_MS = 24L * 60L * 60L * 1000L; // 24 hours
    private static final int MAX_REDIRECTS = 5;
    private static final int CONNECT_TIMEOUT_MS = 12000;
    private static final int API_READ_TIMEOUT_MS = 15000;
    private static final int DOWNLOAD_READ_TIMEOUT_MS = 30000;
    private static final int PENDING_INTENT_FLAG_MUTABLE = 0x02000000; // API 31+

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final AtomicBoolean CHECK_IN_FLIGHT = new AtomicBoolean(false);
    private static final AtomicBoolean DOWNLOAD_IN_FLIGHT = new AtomicBoolean(false);
    private static final AtomicBoolean DOWNLOAD_CANCELLED = new AtomicBoolean(false);

    private static WeakReference<Activity> foregroundActivityRef = new WeakReference<>(null);
    private static WeakReference<Dialog> activeDialogRef = new WeakReference<>(null);
    private static volatile File pendingInstallApk = null;
    private static volatile boolean awaitingInstallPermission = false;
    private static volatile UpdateUiHooks activeUiHooks = null;

    private AppUpdater() {}

    public static final class ReleaseInfo {
        public final String tagName;
        public final String title;
        public final String body;
        public final String apkName;
        public final String apkUrl;
        public final long apkSize;
        public final String expectedSha256;
        public final boolean prerelease;

        ReleaseInfo(String tagName, String title, String body, String apkName,
                    String apkUrl, long apkSize, String expectedSha256, boolean prerelease) {
            this.tagName = tagName;
            this.title = title;
            this.body = body;
            this.apkName = apkName;
            this.apkUrl = apkUrl;
            this.apkSize = apkSize;
            this.expectedSha256 = expectedSha256;
            this.prerelease = prerelease;
        }
    }

    private interface UpdateUiHooks {
        void onInstallerLaunched();
        void onInstallerFailed(String message);
    }

    public static void setForegroundActivity(Activity activity) {
        foregroundActivityRef = new WeakReference<>(activity);
    }

    public static void clearForegroundActivity(Activity activity) {
        Activity cur = foregroundActivityRef.get();
        if (cur == activity) {
            foregroundActivityRef = new WeakReference<>(null);
        }
    }

    public static void dismissIfOwnedBy(Activity activity) {
        clearForegroundActivity(activity);
        Dialog d = activeDialogRef.get();
        if (d != null && d.getContext() instanceof android.content.ContextWrapper) {
            Context base = d.getContext();
            while (base instanceof android.content.ContextWrapper && !(base instanceof Activity)) {
                base = ((android.content.ContextWrapper) base).getBaseContext();
            }
            if (base == activity) {
                dismissActiveDialog();
            }
        }
    }

    public static boolean isAutoCheckEnabled(Context context) {
        if (context == null) return true;
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(PREF_AUTO_CHECK_ENABLED, true);
    }

    public static void setAutoCheckEnabled(Context context, boolean enabled) {
        if (context == null) return;
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(PREF_AUTO_CHECK_ENABLED, enabled)
                .apply();
    }

    public static String describeLastChecked(Context context) {
        if (context == null) return "Checks GitHub Releases for the latest APK";
        long last = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getLong(PREF_LAST_CHECK_MS, 0L);
        if (last <= 0L) {
            return "Checks GitHub Releases for the latest APK";
        }
        String formatted = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(new Date(last));
        return "Last checked: " + formatted;
    }

    public static String getInstalledVersionName(Context context) {
        try {
            PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (!TextUtils.isEmpty(pi.versionName)) {
                return pi.versionName;
            }
        } catch (Throwable ignored) {}
        return "6.0-beta";
    }

    public static long getInstalledVersionCode(Context context) {
        try {
            PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 28) {
                return pi.getLongVersionCode();
            }
            return pi.versionCode;
        } catch (Throwable ignored) {}
        return 0L;
    }

    public static void cleanupStaleCache(Context context) {
        if (context == null || DOWNLOAD_IN_FLIGHT.get() || pendingInstallApk != null) return;
        try {
            File dir = getUpdatesDir(context);
            File[] files = dir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.isFile()) {
                        f.delete();
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Schedules a throttled background update check if auto-update checks are
     * enabled and the device has internet connectivity.
     */
    public static void checkIfDue(final Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (!isAutoCheckEnabled(activity)) return;
        SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        long last = prefs.getLong(PREF_LAST_CHECK_MS, 0L);
        long now = System.currentTimeMillis();
        if (last > 0L && (now - last) < AUTO_CHECK_INTERVAL_MS) {
            return;
        }
        if (!isNetworkAvailable(activity)) return;
        checkNow(activity, false);
    }

    /**
     * Runs a release check against GitHub. When {@code userInitiated} is true,
     * ignores cooldowns and shows feedback when already up to date or on error.
     */
    public static void checkNow(final Activity activity, final boolean userInitiated) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (!isNetworkAvailable(activity)) {
            if (userInitiated) {
                Toast.makeText(activity, "No internet connection", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (!CHECK_IN_FLIGHT.compareAndSet(false, true)) {
            if (userInitiated) {
                Toast.makeText(activity, "Checking for updates\u2026", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (userInitiated) {
            Toast.makeText(activity, "Checking GitHub for updates\u2026", Toast.LENGTH_SHORT).show();
        }
        final Context appCtx = activity.getApplicationContext();
        final String localVersion = getInstalledVersionName(appCtx);
        final WeakReference<Activity> activityRef = new WeakReference<>(activity);

        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final ReleaseInfo info = fetchLatestRelease(localVersion);
                    appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                            .edit()
                            .putLong(PREF_LAST_CHECK_MS, System.currentTimeMillis())
                            .apply();
                    final boolean newer = AppUpdateLogic.isUpdateNewer(
                            localVersion, info.tagName, info.title, info.prerelease);
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            CHECK_IN_FLIGHT.set(false);
                            Activity host = resolveLiveHost(activityRef, !userInitiated);
                            if (host == null) return;
                            if (!newer) {
                                if (userInitiated) {
                                    Toast.makeText(host,
                                            "You're up to date (v" + localVersion + ")",
                                            Toast.LENGTH_SHORT).show();
                                }
                                return;
                            }
                            if (!userInitiated && isTagDismissedRecently(appCtx, info.tagName)) {
                                return;
                            }
                            showUpdateDialog(host, localVersion, info);
                        }
                    });
                } catch (final Throwable t) {
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            CHECK_IN_FLIGHT.set(false);
                            if (userInitiated) {
                                Activity host = activityRef.get();
                                if (host != null && !host.isFinishing() && !host.isDestroyed()) {
                                    String msg = t.getMessage();
                                    if (TextUtils.isEmpty(msg)) msg = "Network error";
                                    Toast.makeText(host, "Update check failed: " + msg,
                                            Toast.LENGTH_LONG).show();
                                }
                            }
                        }
                    });
                }
            }
        });
    }

    /**
     * Resumes a pending install automatically after the user returns from the
     * system "Install unknown apps" permission screen.
     */
    public static void maybeResumePendingInstall(final Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (!awaitingInstallPermission) return;
        final File apk = pendingInstallApk;
        if (apk == null || !apk.isFile()) {
            awaitingInstallPermission = false;
            pendingInstallApk = null;
            return;
        }
        if (canRequestPackageInstalls(activity)) {
            awaitingInstallPermission = false;
            Toast.makeText(activity, "Starting update installer\u2026", Toast.LENGTH_SHORT).show();
            EXECUTOR.execute(new Runnable() {
                @Override
                public void run() {
                    commitPackageInstallerSession(activity.getApplicationContext(), apk);
                }
            });
        }
    }

    static void handleInstallStatus(final Context context, final Intent intent) {
        final int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        final String statusMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);

        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            final Intent confirmIntent = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirmIntent == null) {
                notifyInstallerFailed(context, "Installer prompt unavailable");
                return;
            }
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    Activity fg = foregroundActivityRef.get();
                    try {
                        if (fg != null && !fg.isFinishing() && !fg.isDestroyed()) {
                            fg.startActivity(confirmIntent);
                        } else {
                            confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            context.startActivity(confirmIntent);
                        }
                        UpdateUiHooks hooks = activeUiHooks;
                        if (hooks != null) {
                            hooks.onInstallerLaunched();
                        }
                    } catch (Throwable t) {
                        notifyInstallerFailed(context,
                                TextUtils.isEmpty(t.getMessage()) ? "Could not open installer" : t.getMessage());
                    }
                }
            });
            return;
        }

        if (status == PackageInstaller.STATUS_SUCCESS) {
            pendingInstallApk = null;
            awaitingInstallPermission = false;
            cleanupStaleCache(context);
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    dismissActiveDialog();
                }
            });
            return;
        }

        if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
            pendingInstallApk = null;
            awaitingInstallPermission = false;
            cleanupStaleCache(context);
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    Toast.makeText(context, "Update canceled", Toast.LENGTH_SHORT).show();
                    UpdateUiHooks hooks = activeUiHooks;
                    if (hooks != null) {
                        hooks.onInstallerFailed("Update canceled");
                    }
                }
            });
            return;
        }

        pendingInstallApk = null;
        awaitingInstallPermission = false;
        cleanupStaleCache(context);
        String msg = !TextUtils.isEmpty(statusMsg) ? statusMsg : "Install failed (code " + status + ")";
        notifyInstallerFailed(context, msg);
    }

    private static void notifyInstallerFailed(final Context context, final String message) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(context, message, Toast.LENGTH_LONG).show();
                UpdateUiHooks hooks = activeUiHooks;
                if (hooks != null) {
                    hooks.onInstallerFailed(message);
                }
            }
        });
    }

    private static Activity resolveLiveHost(WeakReference<Activity> fallbackRef, boolean requireForeground) {
        Activity fg = foregroundActivityRef.get();
        if (fg != null && !fg.isFinishing() && !fg.isDestroyed()) {
            return fg;
        }
        if (requireForeground) {
            return null;
        }
        Activity fallback = fallbackRef.get();
        if (fallback != null && !fallback.isFinishing() && !fallback.isDestroyed()) {
            return fallback;
        }
        return null;
    }

    private static boolean isTagDismissedRecently(Context context, String tagName) {
        if (TextUtils.isEmpty(tagName)) return false;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String dismissed = prefs.getString(PREF_DISMISSED_TAG, "");
        long at = prefs.getLong(PREF_DISMISSED_AT_MS, 0L);
        return tagName.equals(dismissed) && (System.currentTimeMillis() - at) < DISMISS_COOLDOWN_MS;
    }

    private static void recordDismissedTag(Context context, String tagName) {
        if (TextUtils.isEmpty(tagName)) return;
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(PREF_DISMISSED_TAG, tagName)
                .putLong(PREF_DISMISSED_AT_MS, System.currentTimeMillis())
                .apply();
    }

    private static boolean isNetworkAvailable(Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network active = cm.getActiveNetwork();
            if (active == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static boolean canRequestPackageInstalls(Context context) {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                return context.getPackageManager().canRequestPackageInstalls();
            } catch (Throwable ignored) {
                return false;
            }
        }
        return true;
    }

    private static File getUpdatesDir(Context context) {
        File dir = new File(context.getCacheDir(), "updates");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private static ReleaseInfo fetchLatestRelease(String localVersion) throws Exception {
        HttpURLConnection conn = openAllowedConnection(
                RELEASES_LATEST_API, "LW-Launcher-Updater/" + localVersion, true, API_READ_TIMEOUT_MS);
        try {
            int code = conn.getResponseCode();
            if (code == 403) {
                throw new IOException("GitHub rate limit reached. Try again later.");
            }
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code);
            }
            String jsonStr = readUtf8(conn.getInputStream());
            JSONObject obj = new JSONObject(jsonStr);
            String tag = obj.optString("tag_name", "").trim();
            String title = obj.optString("name", tag).trim();
            String body = obj.optString("body", "");
            boolean prerelease = obj.optBoolean("prerelease", false);

            JSONArray assets = obj.optJSONArray("assets");
            String bestName = null;
            String bestUrl = null;
            long bestSize = -1L;
            String bestSha = null;
            int bestScore = Integer.MAX_VALUE;
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.optJSONObject(i);
                    if (a == null) continue;
                    String name = a.optString("name", "");
                    int score = AppUpdateLogic.scoreApkAssetName(name);
                    if (score < 0) continue;
                    String url = a.optString("browser_download_url", "");
                    if (!AppUpdateLogic.isAllowedDownloadUrl(url)) continue;
                    if (score < bestScore) {
                        bestScore = score;
                        bestName = name;
                        bestUrl = url;
                        bestSize = a.optLong("size", -1L);
                        bestSha = AppUpdateLogic.extractExpectedSha256(a.optString("digest", ""));
                    }
                }
            }
            if (TextUtils.isEmpty(bestUrl)) {
                throw new IOException("No APK asset found in latest release.");
            }
            return new ReleaseInfo(tag, title, body, bestName, bestUrl, bestSize, bestSha, prerelease);
        } finally {
            conn.disconnect();
        }
    }

    private static HttpURLConnection openAllowedConnection(
            String urlStr,
            String userAgent,
            boolean isApiRequest,
            int readTimeoutMs) throws IOException {
        String current = urlStr;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            if (!AppUpdateLogic.isAllowedDownloadUrl(current)) {
                throw new IOException("Blocked untrusted download host.");
            }
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(readTimeoutMs);
            conn.setRequestProperty("User-Agent", userAgent);
            if (isApiRequest) {
                conn.setRequestProperty("Accept", "application/vnd.github+json");
            } else {
                conn.setRequestProperty("Accept", "application/octet-stream");
                conn.setRequestProperty("Accept-Encoding", "identity");
            }
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307
                    || code == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (TextUtils.isEmpty(location)) {
                    throw new IOException("Empty redirect location.");
                }
                try {
                    current = new URI(current).resolve(location).toString();
                } catch (Throwable t) {
                    throw new IOException("Invalid redirect URL.");
                }
                continue;
            }
            return conn;
        }
        throw new IOException("Too many redirects.");
    }

    private static String readUtf8(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        try {
            while ((n = in.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
        } finally {
            try { in.close(); } catch (Throwable ignored) {}
        }
        return bos.toString("UTF-8");
    }

    private static void dismissActiveDialog() {
        Dialog existing = activeDialogRef.get();
        activeDialogRef = new WeakReference<>(null);
        activeUiHooks = null;
        if (existing != null) {
            try {
                if (existing.isShowing()) existing.dismiss();
            } catch (Throwable ignored) {}
        }
    }

    private static void showUpdateDialog(
            final Activity activity,
            final String localVersion,
            final ReleaseInfo info) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        dismissActiveDialog();

        final float d = activity.getResources().getDisplayMetrics().density;
        final boolean isNight = LauncherTheme.isNightMode(activity);
        final int style = LauncherTheme.getActiveSurfaceStyle(activity);
        final boolean isAmoled = style == LauncherTheme.SURFACE_AMOLED_MINIMAL;

        final int bgCard = isAmoled
                ? (isNight ? 0xFF0A0A0A : 0xFFFFFFFF)
                : (isNight
                    ? LauncherTheme.resolveSystemColor(activity, "system_neutral1_900", 0xFF1F2229)
                    : LauncherTheme.resolveSystemColor(activity, "system_neutral1_10", 0xFFFCFDFE));
        final int strokeCard = isNight ? 0x26FFFFFF : 0x1A000000;
        final int textPrimary = isNight ? 0xFFF3F6FA : 0xFF1A1C20;
        final int textSecondary = isNight ? 0xB8C7D0DB : 0xFF565D68;
        final int accent = LauncherTheme.accentPrimary(activity, isNight);
        final int accentContainer = LauncherTheme.accentContainer(activity, isNight);
        final int onAccentContainer = LauncherTheme.onAccentContainer(activity, isNight);
        final int onAccent = isNight ? 0xFF062E6F : 0xFFFFFFFF;
        final int notesCardBg = isNight ? 0x1AFFFFFF : 0x0C000000;

        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(false);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(d, 22), dp(d, 22), dp(d, 22), dp(d, 18));
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setShape(GradientDrawable.RECTANGLE);
        cardBg.setColor(bgCard);
        cardBg.setCornerRadius(dp(d, 28));
        cardBg.setStroke(Math.max(1, dp(d, 1)), strokeCard);
        card.setBackground(cardBg);

        // Header row
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout iconWrap = new FrameLayout(activity);
        int iconBox = dp(d, 44);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconBox, iconBox);
        iconLp.setMarginEnd(dp(d, 14));
        iconWrap.setLayoutParams(iconLp);
        GradientDrawable iconBg = new GradientDrawable();
        iconBg.setShape(GradientDrawable.OVAL);
        iconBg.setColor(accentContainer);
        iconWrap.setBackground(iconBg);

        ImageView ivIcon = new ImageView(activity);
        int ivSize = dp(d, 24);
        ivIcon.setLayoutParams(new FrameLayout.LayoutParams(ivSize, ivSize, Gravity.CENTER));
        ivIcon.setImageResource(R.drawable.ic_arrow_down);
        ivIcon.setColorFilter(onAccentContainer);
        iconWrap.addView(ivIcon);
        header.addView(iconWrap);

        LinearLayout titleCol = new LinearLayout(activity);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("Update available");
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        tvTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tvTitle.setTextColor(textPrimary);
        titleCol.addView(tvTitle);

        String meta = "v" + localVersion + "  \u2192  " + info.tagName;
        if (info.apkSize > 0) {
            meta += "  \u2022  " + AppUpdateLogic.formatBytes(info.apkSize);
        }
        TextView tvMeta = new TextView(activity);
        tvMeta.setText(meta);
        tvMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvMeta.setTextColor(textSecondary);
        tvMeta.setPadding(0, dp(d, 2), 0, 0);
        titleCol.addView(tvMeta);
        header.addView(titleCol);
        card.addView(header);

        // Optional Beta / Caution banner
        AppUpdateLogic.CautionExtraction caution =
                AppUpdateLogic.extractCautionBanner(info.body, info.title, info.prerelease);
        if (!TextUtils.isEmpty(caution.bannerText)) {
            LinearLayout banner = new LinearLayout(activity);
            banner.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bLp.topMargin = dp(d, 14);
            banner.setLayoutParams(bLp);
            banner.setPadding(dp(d, 12), dp(d, 10), dp(d, 12), dp(d, 10));
            GradientDrawable bBg = new GradientDrawable();
            bBg.setColor(isNight ? 0x33EF5350 : 0x1FD93025);
            bBg.setCornerRadius(dp(d, 14));
            bBg.setStroke(Math.max(1, dp(d, 1)), isNight ? 0x80EF5350 : 0x66D93025);
            banner.setBackground(bBg);

            TextView tvBanner = new TextView(activity);
            tvBanner.setText(caution.bannerText);
            tvBanner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tvBanner.setLineSpacing(0f, 1.2f);
            tvBanner.setTextColor(isNight ? 0xFFFFB4AB : 0xFF8C1D18);
            banner.addView(tvBanner);
            card.addView(banner);
        }

        // "What's new" label
        TextView tvSection = new TextView(activity);
        tvSection.setText("What's new");
        tvSection.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tvSection.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tvSection.setTextColor(accent);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(d, 16);
        sLp.bottomMargin = dp(d, 6);
        tvSection.setLayoutParams(sLp);
        card.addView(tvSection);

        // Scrollable notes container
        ScrollView notesScroll = new ScrollView(activity);
        notesScroll.setVerticalScrollBarEnabled(true);
        GradientDrawable notesBg = new GradientDrawable();
        notesBg.setColor(notesCardBg);
        notesBg.setCornerRadius(dp(d, 16));
        notesScroll.setBackground(notesBg);
        notesScroll.setPadding(dp(d, 14), dp(d, 12), dp(d, 14), dp(d, 12));
        final int maxNotesHeight = dp(d, 230);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        notesScroll.setLayoutParams(scrollLp);

        TextView tvNotes = new TextView(activity);
        tvNotes.setText(renderNotesSpannable(caution.remainingMarkdown));
        tvNotes.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tvNotes.setLineSpacing(0f, 1.28f);
        tvNotes.setTextColor(textPrimary);
        notesScroll.addView(tvNotes);
        card.addView(notesScroll);

        // Clamp scroll height once measured
        notesScroll.post(new Runnable() {
            @Override
            public void run() {
                if (notesScroll.getHeight() > maxNotesHeight) {
                    ViewGroup.LayoutParams lp = notesScroll.getLayoutParams();
                    lp.height = maxNotesHeight;
                    notesScroll.setLayoutParams(lp);
                }
            }
        });

        // Progress section (shown when download starts or error occurs)
        final LinearLayout progressGroup = new LinearLayout(activity);
        progressGroup.setOrientation(LinearLayout.VERTICAL);
        progressGroup.setVisibility(View.GONE);
        LinearLayout.LayoutParams pgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pgLp.topMargin = dp(d, 14);
        progressGroup.setLayoutParams(pgLp);

        final TextView tvStatus = new TextView(activity);
        tvStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvStatus.setTextColor(textPrimary);
        progressGroup.addView(tvStatus);

        final ProgressBar progressBar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgress(0);
        progressBar.setIndeterminate(false);
        GradientDrawable track = new GradientDrawable();
        track.setColor(isNight ? 0x2BFFFFFF : 0x1F000000);
        track.setCornerRadius(dp(d, 6));
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(accent);
        fill.setCornerRadius(dp(d, 6));
        ClipDrawable clip = new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable barDrawable = new LayerDrawable(new Drawable[]{track, clip});
        barDrawable.setId(0, android.R.id.background);
        barDrawable.setId(1, android.R.id.progress);
        progressBar.setProgressDrawable(barDrawable);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(d, 8));
        pbLp.topMargin = dp(d, 8);
        progressBar.setLayoutParams(pbLp);
        progressGroup.addView(progressBar);

        final TextView tvProgressDetail = new TextView(activity);
        tvProgressDetail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvProgressDetail.setTextColor(textSecondary);
        tvProgressDetail.setPadding(0, dp(d, 5), 0, 0);
        progressGroup.addView(tvProgressDetail);
        card.addView(progressGroup);

        // Action buttons
        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = dp(d, 18);
        btnRow.setLayoutParams(brLp);

        final TextView btnCancel = makePillButton(
                activity, d, "Cancel", Color.TRANSPARENT, textSecondary, false);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(d, 42));
        cLp.setMarginEnd(dp(d, 8));
        btnCancel.setLayoutParams(cLp);
        btnRow.addView(btnCancel);

        final TextView btnAction = makePillButton(
                activity, d, "Download & Update", accent, onAccent, true);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(d, 42));
        btnAction.setLayoutParams(aLp);
        btnRow.addView(btnAction);
        card.addView(btnRow);

        LauncherTheme.applySystemFontToViewTree(activity, card);
        dialog.setContentView(card);

        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams wlp = win.getAttributes();
            wlp.dimAmount = isNight ? 0.56f : 0.42f;
            int screenW = activity.getResources().getDisplayMetrics().widthPixels;
            wlp.width = Math.min(screenW - dp(d, 40), dp(d, 420));
            wlp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            win.setAttributes(wlp);
        }

        final boolean[] needsPermissionMode = new boolean[]{false};
        final boolean[] downloadStarted = new boolean[]{false};

        activeUiHooks = new UpdateUiHooks() {
            @Override
            public void onInstallerLaunched() {
                dismissActiveDialog();
            }

            @Override
            public void onInstallerFailed(String message) {
                progressGroup.setVisibility(View.VISIBLE);
                progressBar.setIndeterminate(false);
                tvStatus.setText(message);
                tvStatus.setTextColor(isNight ? 0xFFFFB4AB : 0xFFB3261E);
                tvProgressDetail.setText("Tap Retry to download again.");
                btnAction.setEnabled(true);
                btnAction.setAlpha(1f);
                btnAction.setText("Retry");
                needsPermissionMode[0] = false;
                dialog.setCancelable(true);
            }
        };

        btnCancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (DOWNLOAD_IN_FLIGHT.get()) {
                    DOWNLOAD_CANCELLED.set(true);
                    tvStatus.setText("Canceling download\u2026");
                    return;
                }
                if (!downloadStarted[0]) {
                    recordDismissedTag(activity.getApplicationContext(), info.tagName);
                }
                awaitingInstallPermission = false;
                pendingInstallApk = null;
                cleanupStaleCache(activity.getApplicationContext());
                dismissActiveDialog();
            }
        });

        dialog.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override
            public void onCancel(DialogInterface dInt) {
                if (!DOWNLOAD_IN_FLIGHT.get() && !downloadStarted[0]) {
                    recordDismissedTag(activity.getApplicationContext(), info.tagName);
                }
                activeUiHooks = null;
                activeDialogRef = new WeakReference<>(null);
            }
        });

        btnAction.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (needsPermissionMode[0]) {
                    openUnknownSourcesSettings(activity);
                    return;
                }
                if (DOWNLOAD_IN_FLIGHT.get()) return;
                downloadStarted[0] = true;
                DOWNLOAD_CANCELLED.set(false);
                dialog.setCancelable(false);
                btnAction.setEnabled(false);
                btnAction.setAlpha(0.6f);
                btnAction.setText("Downloading\u2026");
                progressGroup.setVisibility(View.VISIBLE);
                tvStatus.setTextColor(textPrimary);
                tvStatus.setText("Connecting to GitHub\u2026");
                tvProgressDetail.setText("");
                progressBar.setIndeterminate(true);

                final Context appCtx = activity.getApplicationContext();
                final String localVer = localVersion;
                startDownloadAndInstall(appCtx, activity, info, localVer,
                        new DownloadCallback() {
                            @Override
                            public void onProgress(final long downloaded, final long total) {
                                MAIN.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (DOWNLOAD_CANCELLED.get()) return;
                                        tvStatus.setText("Downloading " + info.apkName + "\u2026");
                                        if (total > 0) {
                                            progressBar.setIndeterminate(false);
                                            int pct = (int) Math.min(100L, (downloaded * 100L) / total);
                                            progressBar.setProgress(pct);
                                            tvProgressDetail.setText(
                                                    AppUpdateLogic.formatBytes(downloaded) + " / "
                                                            + AppUpdateLogic.formatBytes(total)
                                                            + "  \u2022  " + pct + "%");
                                        } else {
                                            progressBar.setIndeterminate(true);
                                            tvProgressDetail.setText(AppUpdateLogic.formatBytes(downloaded));
                                        }
                                    }
                                });
                            }

                            @Override
                            public void onVerifying() {
                                MAIN.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        tvStatus.setText("Verifying update\u2026");
                                        progressBar.setIndeterminate(true);
                                    }
                                });
                            }

                            @Override
                            public void onNeedsPermission(final File apkFile) {
                                MAIN.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        pendingInstallApk = apkFile;
                                        awaitingInstallPermission = true;
                                        needsPermissionMode[0] = true;
                                        dialog.setCancelable(true);
                                        progressBar.setIndeterminate(false);
                                        progressBar.setProgress(100);
                                        tvStatus.setText("Allow LW Launcher to install updates");
                                        tvProgressDetail.setText(
                                                "Tap Allow & Install, turn on the permission, then return here.");
                                        btnAction.setEnabled(true);
                                        btnAction.setAlpha(1f);
                                        btnAction.setText("Allow & Install");
                                    }
                                });
                            }

                            @Override
                            public void onLaunchingInstaller() {
                                MAIN.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        progressBar.setIndeterminate(true);
                                        tvStatus.setText("Opening system updater\u2026");
                                        tvProgressDetail.setText("Confirm the update prompt to finish.");
                                    }
                                });
                            }

                            @Override
                            public void onCancelled() {
                                MAIN.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        dialog.setCancelable(true);
                                        progressBar.setIndeterminate(false);
                                        progressBar.setProgress(0);
                                        tvStatus.setText("Download canceled");
                                        tvProgressDetail.setText("");
                                        btnAction.setEnabled(true);
                                        btnAction.setAlpha(1f);
                                        btnAction.setText("Download & Update");
                                    }
                                });
                            }

                            @Override
                            public void onError(final String error) {
                                MAIN.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        dialog.setCancelable(true);
                                        progressBar.setIndeterminate(false);
                                        tvStatus.setTextColor(isNight ? 0xFFFFB4AB : 0xFFB3261E);
                                        tvStatus.setText("Download failed");
                                        tvProgressDetail.setText(error);
                                        btnAction.setEnabled(true);
                                        btnAction.setAlpha(1f);
                                        btnAction.setText("Retry");
                                    }
                                });
                            }
                        });
            }
        });

        activeDialogRef = new WeakReference<>(dialog);
        try {
            dialog.show();
        } catch (Throwable ignored) {
            activeDialogRef = new WeakReference<>(null);
            activeUiHooks = null;
        }
    }

    private interface DownloadCallback {
        void onProgress(long downloaded, long total);
        void onVerifying();
        void onNeedsPermission(File apkFile);
        void onLaunchingInstaller();
        void onCancelled();
        void onError(String error);
    }

    private static void startDownloadAndInstall(
            final Context appCtx,
            final Activity activity,
            final ReleaseInfo info,
            final String localVersion,
            final DownloadCallback cb) {
        if (!DOWNLOAD_IN_FLIGHT.compareAndSet(false, true)) return;
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                File dir = getUpdatesDir(appCtx);
                File partFile = new File(dir, "lw_update.apk.part");
                File finalFile = new File(dir, "lw_update.apk");
                if (partFile.exists()) partFile.delete();
                if (finalFile.exists()) finalFile.delete();
                HttpURLConnection conn = null;
                try {
                    conn = openAllowedConnection(
                            info.apkUrl, "LW-Launcher-Updater/" + localVersion, false, DOWNLOAD_READ_TIMEOUT_MS);
                    int code = conn.getResponseCode();
                    if (code < 200 || code >= 300) {
                        throw new IOException("Server returned HTTP " + code);
                    }
                    long total = conn.getContentLengthLong();
                    if (total <= 0L && info.apkSize > 0L) {
                        total = info.apkSize;
                    }
                    MessageDigest sha = null;
                    if (!TextUtils.isEmpty(info.expectedSha256)) {
                        sha = MessageDigest.getInstance("SHA-256");
                    }

                    long downloaded = 0L;
                    long lastUiMs = 0L;
                    byte[] buf = new byte[16384];
                    try (InputStream in = new BufferedInputStream(conn.getInputStream());
                         FileOutputStream out = new FileOutputStream(partFile)) {
                        int n;
                        while ((n = in.read(buf)) != -1) {
                            if (DOWNLOAD_CANCELLED.get()) {
                                try { out.close(); } catch (Throwable ignored) {}
                                partFile.delete();
                                DOWNLOAD_IN_FLIGHT.set(false);
                                cb.onCancelled();
                                return;
                            }
                            out.write(buf, 0, n);
                            if (sha != null) sha.update(buf, 0, n);
                            downloaded += n;
                            long now = System.currentTimeMillis();
                            if (now - lastUiMs >= 100L || (total > 0 && downloaded >= total)) {
                                lastUiMs = now;
                                cb.onProgress(downloaded, total);
                            }
                        }
                        out.flush();
                    }

                    if (downloaded <= 0L) {
                        throw new IOException("Downloaded file is empty.");
                    }

                    cb.onVerifying();
                    if (sha != null) {
                        String actualHex = toHexLower(sha.digest());
                        if (!info.expectedSha256.equalsIgnoreCase(actualHex)) {
                            partFile.delete();
                            throw new IOException("APK checksum verification failed.");
                        }
                    }

                    if (!partFile.renameTo(finalFile)) {
                        copyFile(partFile, finalFile);
                        partFile.delete();
                    }

                    DOWNLOAD_IN_FLIGHT.set(false);
                    if (!canRequestPackageInstalls(appCtx)) {
                        cb.onNeedsPermission(finalFile);
                        return;
                    }
                    pendingInstallApk = finalFile;
                    cb.onLaunchingInstaller();
                    commitPackageInstallerSession(appCtx, finalFile);
                } catch (Throwable t) {
                    DOWNLOAD_IN_FLIGHT.set(false);
                    if (partFile.exists()) partFile.delete();
                    if (DOWNLOAD_CANCELLED.get()) {
                        cb.onCancelled();
                    } else {
                        String msg = t.getMessage();
                        if (TextUtils.isEmpty(msg)) msg = "Unexpected download error.";
                        cb.onError(msg);
                    }
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
        });
    }

    private static void commitPackageInstallerSession(Context appCtx, File apkFile) {
        PackageInstaller installer = appCtx.getPackageManager().getPackageInstaller();
        int sessionId = -1;
        PackageInstaller.Session session = null;
        try {
            PackageInstaller.SessionParams params =
                    new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(appCtx.getPackageName());
            params.setSize(apkFile.length());
            sessionId = installer.createSession(params);
            session = installer.openSession(sessionId);

            try (InputStream in = new BufferedInputStream(new FileInputStream(apkFile));
                 OutputStream out = session.openWrite("lw_update.apk", 0, apkFile.length())) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                }
                session.fsync(out);
            }

            Intent intent = new Intent(appCtx, AppUpdateReceiver.class);
            intent.setAction(AppUpdateReceiver.ACTION_INSTALL_RESULT);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) {
                flags |= PENDING_INTENT_FLAG_MUTABLE;
            }
            PendingIntent pi = PendingIntent.getBroadcast(appCtx, sessionId, intent, flags);
            session.commit(pi.getIntentSender());
        } catch (Throwable t) {
            if (session != null) {
                try { session.abandon(); } catch (Throwable ignored) {}
            } else if (sessionId >= 0) {
                try { installer.abandonSession(sessionId); } catch (Throwable ignored) {}
            }
            pendingInstallApk = null;
            awaitingInstallPermission = false;
            String msg = TextUtils.isEmpty(t.getMessage()) ? "Could not start installer." : t.getMessage();
            notifyInstallerFailed(appCtx, msg);
        } finally {
            if (session != null) {
                try { session.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private static void openUnknownSourcesSettings(Activity activity) {
        try {
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName()));
            activity.startActivity(intent);
        } catch (Throwable t) {
            Toast.makeText(activity, "Open Settings \u2192 Apps \u2192 Install unknown apps",
                    Toast.LENGTH_LONG).show();
        }
    }

    private static CharSequence renderNotesSpannable(String markdown) {
        String normalized = (markdown == null ? "" : markdown)
                .replace("\r\n", "\n")
                .replace("\r", "\n");
        if (normalized.trim().isEmpty()) {
            return "No release notes provided.";
        }
        String[] lines = normalized.split("\n", -1);
        SpannableStringBuilder ssb = new SpannableStringBuilder();
        boolean lastBlank = true;
        for (String raw : lines) {
            String trimmed = raw.trim();
            if (trimmed.equals("---") || trimmed.equals("***")) continue;
            if (trimmed.isEmpty()) {
                if (!lastBlank && ssb.length() > 0) {
                    ssb.append('\n');
                    lastBlank = true;
                }
                continue;
            }
            boolean isHeading = false;
            String clean;
            if (trimmed.startsWith("#")) {
                isHeading = true;
                int h = 0;
                while (h < trimmed.length() && trimmed.charAt(h) == '#') h++;
                clean = AppUpdateLogic.stripInlineMarkdown(trimmed.substring(h).trim());
            } else if (trimmed.startsWith(">")) {
                clean = AppUpdateLogic.stripInlineMarkdown(trimmed.substring(1).trim());
            } else {
                clean = AppUpdateLogic.stripInlineMarkdown(trimmed);
            }
            if (clean.isEmpty()) continue;
            if (ssb.length() > 0) ssb.append('\n');
            int start = ssb.length();
            ssb.append(clean);
            if (isHeading) {
                ssb.setSpan(new StyleSpan(Typeface.BOLD), start, ssb.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            lastBlank = false;
        }
        return ssb.length() == 0 ? "No release notes provided." : ssb;
    }

    private static TextView makePillButton(
            Context context, float density, String label, int fillColor, int textColor, boolean bold) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        tv.setTextColor(textColor);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(density, 18), 0, dp(density, 18), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(fillColor);
        bg.setCornerRadius(dp(density, 21));
        tv.setBackground(bg);
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    private static String toHexLower(byte[] bytes) {
        char[] hexChars = "0123456789abcdef".toCharArray();
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = hexChars[v >>> 4];
            out[i * 2 + 1] = hexChars[v & 0x0F];
        }
        return new String(out);
    }

    private static void copyFile(File src, File dst) throws IOException {
        try (InputStream in = new FileInputStream(src);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
        }
    }

    private static int dp(float density, float value) {
        return Math.round(value * density);
    }
}
