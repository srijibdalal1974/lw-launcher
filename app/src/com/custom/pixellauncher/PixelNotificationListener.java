package com.custom.pixellauncher;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Tracks active notifications across Personal, Work, and Private profiles for
 * Pixel-style Notification Dots, inline long-press notification previews,
 * Live MediaSession controls (album art / track / Play-Pause-Skip), and ongoing Timers.
 */
public class PixelNotificationListener extends NotificationListenerService {

    public interface Listener {
        void onNotificationsUpdated();
    }

    public static final class NotificationSummary {
        public final String packageName;
        public final long userSerial;
        public final int count;
        public final String latestKey;
        public final String title;
        public final String text;
        public final long postTime;
        public final PendingIntent contentIntent;

        NotificationSummary(String packageName, long userSerial, int count,
                            String latestKey, String title, String text,
                            long postTime, PendingIntent contentIntent) {
            this.packageName = packageName;
            this.userSerial = userSerial;
            this.count = count;
            this.latestKey = latestKey;
            this.title = title;
            this.text = text;
            this.postTime = postTime;
            this.contentIntent = contentIntent;
        }
    }

    public static final class MediaNowPlaying {
        public final String packageName;
        public final String title;
        public final String artist;
        public final boolean isPlaying;
        public final Bitmap albumArt;
        public final PendingIntent contentIntent;

        MediaNowPlaying(String packageName, String title, String artist,
                        boolean isPlaying, Bitmap albumArt, PendingIntent contentIntent) {
            this.packageName = packageName;
            this.title = title != null ? title : "";
            this.artist = artist != null ? artist : "";
            this.isPlaying = isPlaying;
            this.albumArt = albumArt;
            this.contentIntent = contentIntent;
        }
    }

    public static final class OngoingTimerInfo {
        public final String packageName;
        public final String title;
        public final long whenMs;
        public final PendingIntent contentIntent;

        OngoingTimerInfo(String packageName, String title, long whenMs, PendingIntent contentIntent) {
            this.packageName = packageName;
            this.title = title != null ? title : "";
            this.whenMs = whenMs;
            this.contentIntent = contentIntent;
        }
    }

    private static final ConcurrentHashMap<String, NotificationSummary> SUMMARY_MAP = new ConcurrentHashMap<>();
    private static final CopyOnWriteArrayList<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static volatile PixelNotificationListener activeInstance = null;
    private static volatile boolean connected = false;
    private static volatile MediaNowPlaying activeMedia = null;
    private static volatile OngoingTimerInfo activeTimer = null;
    private static volatile MediaController activeMediaController = null;
    private static final MediaController.Callback MEDIA_CALLBACK = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            refreshMediaFromController();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            refreshMediaFromController();
        }

        @Override
        public void onSessionDestroyed() {
            clearMediaSession();
        }
    };

    public static void addListener(Listener l) {
        if (l != null && !LISTENERS.contains(l)) {
            LISTENERS.add(l);
        }
    }

    public static void removeListener(Listener l) {
        if (l != null) {
            LISTENERS.remove(l);
        }
    }

    public static boolean isConnected() {
        return connected && activeInstance != null;
    }

    public static boolean isAccessGranted(Context context) {
        if (context == null) return false;
        try {
            String flat = Settings.Secure.getString(context.getContentResolver(), "enabled_notification_listeners");
            if (TextUtils.isEmpty(flat)) return false;
            ComponentName self = new ComponentName(context, PixelNotificationListener.class);
            return flat.contains(self.flattenToString()) || flat.contains(self.flattenToShortString());
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void openNotificationAccessSettings(Context context) {
        if (context == null) return;
        try {
            Intent intent = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Throwable ignored) {
            try {
                Intent fallback = new Intent(Settings.ACTION_SETTINGS);
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(fallback);
            } catch (Throwable ignored2) {}
        }
    }

    public static void triggerRebindOrRefresh(Context context) {
        if (activeInstance != null && connected) {
            activeInstance.rebuildSnapshot();
        } else if (context != null && Build.VERSION.SDK_INT >= 24 && isAccessGranted(context)) {
            try {
                requestRebind(new ComponentName(context, PixelNotificationListener.class));
            } catch (Throwable ignored) {}
        }
    }

    private static String makeKey(String pkg, long userSerial) {
        return (pkg != null ? pkg : "") + "|" + userSerial;
    }

    public static int getNotificationCount(Context context, String packageName, UserHandle user) {
        NotificationSummary s = getNotificationSummary(context, packageName, user);
        return s != null ? s.count : 0;
    }

    public static NotificationSummary getNotificationSummary(Context context, String packageName, UserHandle user) {
        if (packageName == null || packageName.isEmpty()) return null;
        if (SUMMARY_MAP.isEmpty()) return null;
        long serial = resolveUserSerial(context, user);
        NotificationSummary exact = SUMMARY_MAP.get(makeKey(packageName, serial));
        if (exact != null) return exact;
        if (user == null) {
            for (Map.Entry<String, NotificationSummary> e : SUMMARY_MAP.entrySet()) {
                NotificationSummary s = e.getValue();
                if (s != null && packageName.equals(s.packageName)) {
                    return s;
                }
            }
        }
        return null;
    }

    public static boolean cancelLatestNotification(NotificationSummary summary) {
        if (summary == null || summary.latestKey == null || activeInstance == null) return false;
        try {
            activeInstance.cancelNotification(summary.latestKey);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static MediaNowPlaying getActiveMedia() {
        return activeMedia;
    }

    public static OngoingTimerInfo getActiveTimer() {
        return activeTimer;
    }

    public static boolean toggleMediaPlayPause() {
        MediaController mc = activeMediaController;
        if (mc == null) return false;
        try {
            PlaybackState ps = mc.getPlaybackState();
            boolean playing = (ps != null && ps.getState() == PlaybackState.STATE_PLAYING);
            if (playing) {
                mc.getTransportControls().pause();
            } else {
                mc.getTransportControls().play();
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean skipMediaNext() {
        MediaController mc = activeMediaController;
        if (mc == null) return false;
        try {
            mc.getTransportControls().skipToNext();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean skipMediaPrev() {
        MediaController mc = activeMediaController;
        if (mc == null) return false;
        try {
            mc.getTransportControls().skipToPrevious();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void clearMediaSession() {
        MediaController prev = activeMediaController;
        activeMediaController = null;
        if (prev != null) {
            try { prev.unregisterCallback(MEDIA_CALLBACK); } catch (Throwable ignored) {}
        }
        activeMedia = null;
        dispatchListeners();
    }

    private static void refreshMediaFromController() {
        MediaController mc = activeMediaController;
        if (mc == null) {
            activeMedia = null;
            dispatchListeners();
            return;
        }
        try {
            PlaybackState ps = mc.getPlaybackState();
            int st = ps != null ? ps.getState() : PlaybackState.STATE_NONE;
            if (st == PlaybackState.STATE_NONE || st == PlaybackState.STATE_STOPPED) {
                activeMedia = null;
                dispatchListeners();
                return;
            }
            boolean playing = (st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING);
            MediaMetadata md = mc.getMetadata();
            String title = "";
            String artist = "";
            Bitmap art = null;
            if (md != null) {
                title = safeStr(md.getString(MediaMetadata.METADATA_KEY_TITLE));
                if (title.isEmpty()) title = safeStr(md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE));
                artist = safeStr(md.getString(MediaMetadata.METADATA_KEY_ARTIST));
                if (artist.isEmpty()) artist = safeStr(md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST));
                Bitmap raw = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (raw == null) raw = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
                if (raw == null) raw = md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
                if (raw != null && !raw.isRecycled()) {
                    int maxPx = 96;
                    if (raw.getWidth() > maxPx || raw.getHeight() > maxPx) {
                        art = Bitmap.createScaledBitmap(raw, maxPx, maxPx, true);
                    } else {
                        art = raw.copy(Bitmap.Config.ARGB_8888, false);
                    }
                }
            }
            if (title.isEmpty()) title = "Playing Audio";
            activeMedia = new MediaNowPlaying(mc.getPackageName(), title, artist, playing, art, mc.getSessionActivity());
            dispatchListeners();
        } catch (Throwable ignored) {}
    }

    private static String safeStr(String s) {
        return s != null ? s.trim() : "";
    }

    private static void dispatchListeners() {
        MAIN_HANDLER.post(new Runnable() {
            @Override
            public void run() {
                List<Listener> snapshot = new ArrayList<>(LISTENERS);
                for (Listener l : snapshot) {
                    try {
                        l.onNotificationsUpdated();
                    } catch (Throwable ignored) {}
                }
            }
        });
    }

    private static long resolveUserSerial(Context context, UserHandle user) {
        UserHandle resolved = user != null ? user : Process.myUserHandle();
        if (context != null) {
            try {
                UserManager um = (UserManager) context.getSystemService(Context.USER_SERVICE);
                if (um != null) {
                    return um.getSerialNumberForUser(resolved);
                }
            } catch (Throwable ignored) {}
        }
        return 0L;
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        activeInstance = this;
        connected = true;
        rebuildSnapshot();
    }

    @Override
    public void onListenerDisconnected() {
        connected = false;
        if (activeInstance == this) {
            activeInstance = null;
        }
        SUMMARY_MAP.clear();
        activeTimer = null;
        clearMediaSession();
        super.onListenerDisconnected();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        rebuildSnapshot();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        rebuildSnapshot();
    }

    private void rebuildSnapshot() {
        try {
            StatusBarNotification[] active = getActiveNotifications();
            ConcurrentHashMap<String, NotificationSummary> next = new ConcurrentHashMap<>();
            MediaSession.Token foundToken = null;
            PendingIntent mediaFallbackIntent = null;
            String mediaFallbackPkg = "";
            String mediaFallbackTitle = "";
            String mediaFallbackArtist = "";
            OngoingTimerInfo foundTimer = null;

            if (active != null) {
                String selfPkg = getPackageName();
                UserManager um = (UserManager) getSystemService(Context.USER_SERVICE);
                for (StatusBarNotification sbn : active) {
                    if (sbn == null) continue;
                    String pkg = sbn.getPackageName();
                    if (pkg == null || pkg.equals(selfPkg) || "android".equals(pkg)) continue;
                    Notification n = sbn.getNotification();
                    if (n == null) continue;
                    Bundle extras = n.extras;

                    // Detect live MediaSession notifications
                    if (extras != null && extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) {
                        Object tokObj = extras.getParcelable(Notification.EXTRA_MEDIA_SESSION);
                        if (tokObj instanceof MediaSession.Token && foundToken == null) {
                            foundToken = (MediaSession.Token) tokObj;
                            mediaFallbackIntent = n.contentIntent;
                            mediaFallbackPkg = pkg;
                            CharSequence mt = extras.getCharSequence(Notification.EXTRA_TITLE);
                            CharSequence ma = extras.getCharSequence(Notification.EXTRA_TEXT);
                            mediaFallbackTitle = mt != null ? mt.toString().trim() : "";
                            mediaFallbackArtist = ma != null ? ma.toString().trim() : "";
                        }
                    }

                    // Detect ongoing Timer / Alarm countdown notifications
                    if (foundTimer == null && extras != null && extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
                            && n.when > 0L && (Notification.CATEGORY_ALARM.equals(n.category) || pkg.contains("deskclock") || pkg.contains("clock"))) {
                        CharSequence tt = extras.getCharSequence(Notification.EXTRA_TITLE);
                        String timerTitle = tt != null ? tt.toString().trim() : "Timer";
                        foundTimer = new OngoingTimerInfo(pkg, timerTitle, n.when, n.contentIntent);
                    }

                    if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
                    if ((n.flags & Notification.FLAG_ONGOING_EVENT) != 0) continue;

                    UserHandle uh = sbn.getUser();
                    long serial = (um != null && uh != null) ? um.getSerialNumberForUser(uh) : 0L;
                    String mapKey = makeKey(pkg, serial);

                    CharSequence titleCs = extras != null ? extras.getCharSequence(Notification.EXTRA_TITLE) : null;
                    CharSequence textCs = extras != null ? extras.getCharSequence(Notification.EXTRA_TEXT) : null;
                    String title = titleCs != null ? titleCs.toString().trim() : "";
                    String text = textCs != null ? textCs.toString().trim() : "";
                    if (text.isEmpty() && extras != null) {
                        CharSequence big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
                        if (big != null) text = big.toString().trim();
                    }

                    NotificationSummary prev = next.get(mapKey);
                    int nextCount = (prev != null ? prev.count : 0) + 1;
                    if (prev == null || sbn.getPostTime() >= prev.postTime) {
                        next.put(mapKey, new NotificationSummary(
                                pkg, serial, nextCount, sbn.getKey(),
                                title, text, sbn.getPostTime(), n.contentIntent));
                    } else {
                        next.put(mapKey, new NotificationSummary(
                                prev.packageName, prev.userSerial, nextCount,
                                prev.latestKey, prev.title, prev.text, prev.postTime, prev.contentIntent));
                    }
                }
            }

            activeTimer = foundTimer;
            syncActiveMediaController(foundToken, mediaFallbackPkg, mediaFallbackTitle, mediaFallbackArtist, mediaFallbackIntent);
            SUMMARY_MAP.clear();
            SUMMARY_MAP.putAll(next);
            notifyListeners();
        } catch (Throwable ignored) {}
    }

    private void syncActiveMediaController(
            MediaSession.Token token, String pkg, String title, String artist, PendingIntent intent) {
        if (token == null) {
            if (activeMediaController != null || activeMedia != null) {
                MediaController old = activeMediaController;
                activeMediaController = null;
                if (old != null) {
                    try { old.unregisterCallback(MEDIA_CALLBACK); } catch (Throwable ignored) {}
                }
                activeMedia = null;
            }
            return;
        }
        try {
            MediaController current = activeMediaController;
            if (current == null || !token.equals(current.getSessionToken())) {
                if (current != null) {
                    try { current.unregisterCallback(MEDIA_CALLBACK); } catch (Throwable ignored) {}
                }
                MediaController nextMc = new MediaController(getApplicationContext(), token);
                nextMc.registerCallback(MEDIA_CALLBACK, MAIN_HANDLER);
                activeMediaController = nextMc;
            }
            refreshMediaFromController();
            if (activeMedia == null && !title.isEmpty()) {
                activeMedia = new MediaNowPlaying(pkg, title, artist, true, null, intent);
            }
        } catch (Throwable ignored) {}
    }

    private void notifyListeners() {
        dispatchListeners();
    }
}
