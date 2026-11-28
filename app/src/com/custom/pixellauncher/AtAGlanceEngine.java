package com.custom.pixellauncher;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.Settings;
import android.text.format.DateFormat;

import java.util.Date;

/**
 * Rich Pixel "At a Glance" (Smartspace) status engine:
 * surfacing Flashlight active pill, Upcoming Calendar Event countdown,
 * Next Alarm chip, Do Not Disturb indicator, and Battery status.
 */
public final class AtAGlanceEngine {

    public interface Listener {
        void onGlanceContextChanged();
    }

    public static final class ContextChip {
        public static final int ACTION_NONE = 0;
        public static final int ACTION_TORCH_OFF = 1;
        public static final int ACTION_OPEN_CALENDAR_EVENT = 2;
        public static final int ACTION_OPEN_ALARM = 3;
        public static final int ACTION_OPEN_BATTERY = 4;
        public static final int ACTION_OPEN_DND = 5;
        public static final int ACTION_OPEN_TIMER = 6;

        public final String text;
        public final int actionType;
        public final long eventId;
        public final long eventStartMs;
        public final int iconResId;

        ContextChip(String text, int actionType, long eventId, long eventStartMs, int iconResId) {
            this.text = text;
            this.actionType = actionType;
            this.eventId = eventId;
            this.eventStartMs = eventStartMs;
            this.iconResId = iconResId;
        }
    }

    private final Context appContext;
    private final Listener listener;
    private CameraManager cameraManager;
    private CameraManager.TorchCallback torchCallback;
    private String activeTorchCameraId = null;
    private volatile boolean isTorchOn = false;

    public AtAGlanceEngine(Context context, Listener listener) {
        this.appContext = context.getApplicationContext();
        this.listener = listener;
        registerTorchMonitor();
    }

    private void registerTorchMonitor() {
        try {
            cameraManager = (CameraManager) appContext.getSystemService(Context.CAMERA_SERVICE);
            if (cameraManager != null) {
                torchCallback = new CameraManager.TorchCallback() {
                    @Override
                    public void onTorchModeChanged(String cameraId, boolean enabled) {
                        if (enabled) {
                            activeTorchCameraId = cameraId;
                            isTorchOn = true;
                        } else if (activeTorchCameraId == null || activeTorchCameraId.equals(cameraId)) {
                            isTorchOn = false;
                        }
                        if (listener != null) {
                            listener.onGlanceContextChanged();
                        }
                    }
                };
                cameraManager.registerTorchCallback(torchCallback, new Handler(Looper.getMainLooper()));
            }
        } catch (Throwable ignored) {}
    }

    public void release() {
        if (cameraManager != null && torchCallback != null) {
            try {
                cameraManager.unregisterTorchCallback(torchCallback);
            } catch (Throwable ignored) {}
        }
    }

    public boolean turnOffTorch() {
        if (cameraManager == null) return false;
        try {
            if (activeTorchCameraId != null) {
                cameraManager.setTorchMode(activeTorchCameraId, false);
                isTorchOn = false;
                return true;
            }
            for (String id : cameraManager.getCameraIdList()) {
                CameraCharacteristics cc = cameraManager.getCameraCharacteristics(id);
                Boolean hasFlash = cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(hasFlash)) {
                    cameraManager.setTorchMode(id, false);
                    isTorchOn = false;
                    return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public boolean toggleTorch() {
        if (isTorchOn) {
            return turnOffTorch();
        }
        if (cameraManager == null) return false;
        try {
            if (activeTorchCameraId != null) {
                cameraManager.setTorchMode(activeTorchCameraId, true);
                isTorchOn = true;
                return true;
            }
            for (String id : cameraManager.getCameraIdList()) {
                CameraCharacteristics cc = cameraManager.getCameraCharacteristics(id);
                Boolean hasFlash = cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(hasFlash)) {
                    cameraManager.setTorchMode(id, true);
                    activeTorchCameraId = id;
                    isTorchOn = true;
                    return true;
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public boolean isTorchActive() {
        return isTorchOn;
    }

    public ContextChip resolvePriorityChip(boolean calendarEventsEnabled) {
        // 1. Live Flashlight active alert (highest urgency, matches Pixel At a Glance)
        if (isTorchOn) {
            return new ContextChip("Flashlight is on • Tap to turn off",
                    ContextChip.ACTION_TORCH_OFF, 0L, 0L, R.drawable.ic_bolt);
        }

        // 2. Ongoing Timer / Stopwatch alert from NotificationListener
        PixelNotificationListener.OngoingTimerInfo timer = PixelNotificationListener.getActiveTimer();
        if (timer != null) {
            return new ContextChip("Timer running • " + (timer.title.isEmpty() ? "Tap to view" : timer.title),
                    ContextChip.ACTION_OPEN_TIMER, 0L, timer.whenMs, R.drawable.ic_waveform);
        }

        // 3. Upcoming Calendar Event (next 3 hours or currently in progress)
        if (calendarEventsEnabled && hasCalendarPermission()) {
            ContextChip cal = queryNextCalendarEvent();
            if (cal != null) return cal;
        }

        // 3. Upcoming Alarm (next 12 hours)
        ContextChip alarm = queryNextAlarm();
        if (alarm != null) return alarm;

        // 4. Charging / Low battery chip
        ContextChip bat = queryBatteryAlert();
        if (bat != null) return bat;

        // 5. Do Not Disturb indicator
        try {
            NotificationManager nm = (NotificationManager) appContext.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                int filter = nm.getCurrentInterruptionFilter();
                if (filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY
                        || filter == NotificationManager.INTERRUPTION_FILTER_NONE
                        || filter == NotificationManager.INTERRUPTION_FILTER_ALARMS) {
                    return new ContextChip("Do Not Disturb is on",
                            ContextChip.ACTION_OPEN_DND, 0L, 0L, R.drawable.ic_glance_moon);
                }
            }
        } catch (Throwable ignored) {}

        return null;
    }

    private boolean hasCalendarPermission() {
        return appContext.checkSelfPermission(android.Manifest.permission.READ_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
    }

    private ContextChip queryNextCalendarEvent() {
        Cursor c = null;
        try {
            long now = System.currentTimeMillis();
            long windowEnd = now + 3L * 60L * 60L * 1000L;
            Uri.Builder builder = CalendarContract.Instances.CONTENT_URI.buildUpon();
            ContentUris.appendId(builder, now - 10L * 60L * 1000L);
            ContentUris.appendId(builder, windowEnd);

            String[] proj = new String[]{
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.ALL_DAY
            };
            c = appContext.getContentResolver().query(
                    builder.build(), proj,
                    CalendarContract.Instances.ALL_DAY + "=0",
                    null, CalendarContract.Instances.BEGIN + " ASC");
            if (c != null) {
                while (c.moveToNext()) {
                    long id = c.getLong(0);
                    String title = c.getString(1);
                    long begin = c.getLong(2);
                    if (title == null || title.trim().isEmpty()) continue;
                    long diffMin = (begin - now) / 60000L;
                    String prefix;
                    if (diffMin <= 0) {
                        prefix = "Now";
                    } else if (diffMin < 60) {
                        prefix = "In " + diffMin + "m";
                    } else {
                        prefix = DateFormat.getTimeFormat(appContext).format(new Date(begin));
                    }
                    return new ContextChip(
                            prefix + " • " + title.trim(),
                            ContextChip.ACTION_OPEN_CALENDAR_EVENT,
                            id,
                            begin,
                            R.drawable.ic_calendar);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) {
                try { c.close(); } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    private ContextChip queryNextAlarm() {
        try {
            AlarmManager am = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return null;
            AlarmManager.AlarmClockInfo info = am.getNextAlarmClock();
            if (info == null) return null;
            long trigger = info.getTriggerTime();
            long now = System.currentTimeMillis();
            if (trigger > now && (trigger - now) <= 12L * 60L * 60L * 1000L) {
                String t = DateFormat.getTimeFormat(appContext).format(new Date(trigger));
                return new ContextChip("Alarm " + t,
                        ContextChip.ACTION_OPEN_ALARM, 0L, trigger, R.drawable.ic_settings);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private ContextChip queryBatteryAlert() {
        try {
            Intent bat = appContext.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bat == null) return null;
            int level = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = bat.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int status = bat.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            if (level < 0 || scale <= 0) return null;
            int pct = Math.round((level * 100f) / scale);
            boolean charging = (status == BatteryManager.BATTERY_STATUS_CHARGING);
            if (charging) {
                return new ContextChip("Charging • " + pct + "%",
                        ContextChip.ACTION_OPEN_BATTERY, 0L, 0L, R.drawable.ic_bolt);
            } else if (pct <= 18) {
                return new ContextChip("Low battery • " + pct + "%",
                        ContextChip.ACTION_OPEN_BATTERY, 0L, 0L, R.drawable.ic_bolt);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public void executeChipAction(Context context, ContextChip chip) {
        if (context == null || chip == null) return;
        try {
            switch (chip.actionType) {
                case ContextChip.ACTION_TORCH_OFF:
                    turnOffTorch();
                    break;
                case ContextChip.ACTION_OPEN_CALENDAR_EVENT: {
                    Uri uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, chip.eventId);
                    Intent i = new Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(i);
                    break;
                }
                case ContextChip.ACTION_OPEN_ALARM: {
                    Intent i = new Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(i);
                    break;
                }
                case ContextChip.ACTION_OPEN_BATTERY: {
                    Intent i = new Intent(Intent.ACTION_POWER_USAGE_SUMMARY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(i);
                    break;
                }
                case ContextChip.ACTION_OPEN_DND: {
                    Intent i = new Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(i);
                    break;
                }
                case ContextChip.ACTION_OPEN_TIMER: {
                    PixelNotificationListener.OngoingTimerInfo timer = PixelNotificationListener.getActiveTimer();
                    if (timer != null && timer.contentIntent != null) {
                        timer.contentIntent.send();
                        break;
                    }
                    Intent i = new Intent(AlarmClock.ACTION_SHOW_TIMERS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(i);
                    break;
                }
                default:
                    break;
            }
        } catch (Throwable ignored) {}
    }
}
