package com.custom.pixellauncher;

import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.AlarmClock;
import android.provider.ContactsContract;
import android.provider.Settings;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pixel Universal Search engine supporting instant offline math & unit conversion,
 * inline quick commands (timers, alarms, flashlight, focus modes), custom search providers,
 * 24+ Android System Settings deep jumps, and optional Device Contacts search.
 */
public final class UniversalSearchEngine {

    public static final int PROVIDER_GOOGLE = 0;
    public static final int PROVIDER_DUCKDUCKGO = 1;
    public static final int PROVIDER_BRAVE = 2;
    public static final int PROVIDER_PERPLEXITY = 3;
    public static final int PROVIDER_CHATGPT = 4;
    public static final int PROVIDER_LOCAL_ONLY = 5;

    private static final String PREFS_NAME = "PixelLauncherPrefs";
    private static final String PREF_KEY_SEARCH_PROVIDER = "pref_web_search_provider";

    public static final class QuickCommand {
        public static final int CMD_SET_TIMER = 1;
        public static final int CMD_SET_ALARM = 2;
        public static final int CMD_TOGGLE_TORCH = 3;
        public static final int CMD_SWITCH_FOCUS_MODE = 4;

        public final int type;
        public final String title;
        public final String subtitle;
        public final int arg1;
        public final int arg2;

        QuickCommand(int type, String title, String subtitle, int arg1, int arg2) {
            this.type = type;
            this.title = title;
            this.subtitle = subtitle;
            this.arg1 = arg1;
            this.arg2 = arg2;
        }
    }

    public static final class SettingShortcut {
        public final String title;
        public final String subtitle;
        public final String keywords;
        public final String action;

        SettingShortcut(String title, String subtitle, String keywords, String action) {
            this.title = title;
            this.subtitle = subtitle;
            this.keywords = keywords.toLowerCase(Locale.ROOT);
            this.action = action;
        }

        public Intent buildIntent() {
            return new Intent(action);
        }
    }

    public static final class ContactMatch {
        public final String displayName;
        public final String phoneNumber;
        public final String lookupUri;

        ContactMatch(String displayName, String phoneNumber, String lookupUri) {
            this.displayName = displayName;
            this.phoneNumber = phoneNumber;
            this.lookupUri = lookupUri;
        }
    }

    private static final List<SettingShortcut> SETTINGS_INDEX = new ArrayList<>();

    static {
        addSetting("Wi-Fi", "Internet & wireless networks", "wifi wi-fi wireless network internet", Settings.ACTION_WIFI_SETTINGS);
        addSetting("Bluetooth", "Pair & manage connected devices", "bluetooth bt headphones buds speaker", Settings.ACTION_BLUETOOTH_SETTINGS);
        addSetting("Network & Internet", "SIM, mobile data, airplane mode", "network internet mobile data sim carrier 5g", Settings.ACTION_WIRELESS_SETTINGS);
        addSetting("Airplane Mode", "Disable wireless radios", "airplane flight offline mode", Settings.ACTION_AIRPLANE_MODE_SETTINGS);
        addSetting("Display", "Brightness, refresh rate, screen timeout", "display brightness screen refresh rate hz dark", Settings.ACTION_DISPLAY_SETTINGS);
        addSetting("Sound & Vibration", "Volume, ringtone, Do Not Disturb", "sound volume ringtone vibrate dnd mute audio", Settings.ACTION_SOUND_SETTINGS);
        addSetting("Battery", "Usage, Saver & charging info", "battery power saver charging percentage", Intent.ACTION_POWER_USAGE_SUMMARY);
        addSetting("Storage", "Free up space & files", "storage disk space memory cache cleanup", Settings.ACTION_INTERNAL_STORAGE_SETTINGS);
        addSetting("Apps", "Default apps, permissions & app info", "apps applications uninstall permissions default", Settings.ACTION_APPLICATION_SETTINGS);
        addSetting("Default Home App", "Change active launcher", "home launcher default app", Settings.ACTION_HOME_SETTINGS);
        addSetting("Notifications", "Notification dots, history & channels", "notifications alerts dots badges bubble", "android.settings.NOTIFICATION_SETTINGS");
        addSetting("Notification Access", "Allow apps to read notification badges", "notification listener access dots", Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
        addSetting("Privacy", "Permission manager & telemetry", "privacy permissions camera mic dashboard", Settings.ACTION_PRIVACY_SETTINGS);
        addSetting("Security & Lock Screen", "PIN, fingerprint, face unlock", "security lock screen pin pattern password fingerprint", Settings.ACTION_SECURITY_SETTINGS);
        addSetting("Location", "GPS & app location access", "location gps weather accuracy", Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        addSetting("Date & Time", "Timezone & 24-hour clock format", "date time clock timezone alarm", Settings.ACTION_DATE_SETTINGS);
        addSetting("Languages & Input", "System language & keyboard", "language input keyboard gboard locale", Settings.ACTION_INPUT_METHOD_SETTINGS);
        addSetting("Accessibility", "Text size, contrast & extra dim", "accessibility font talkback magnification", Settings.ACTION_ACCESSIBILITY_SETTINGS);
        addSetting("NFC & Contactless", "Tap to pay & NFC tags", "nfc wallet pay contactless", Settings.ACTION_NFC_SETTINGS);
        addSetting("Cast & Screen Mirroring", "Cast screen to TV", "cast mirror chromecast tv display", Settings.ACTION_CAST_SETTINGS);
        addSetting("Data Usage", "Wi-Fi & mobile background data limits", "data usage saver wifi mobile restriction", "android.settings.DATA_USAGE_SETTINGS");
        addSetting("Developer Options", "USB debugging & animation scales", "developer usb adb animation debug", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
        addSetting("About Phone", "Android version, model & build number", "about phone device android version build model", Settings.ACTION_DEVICE_INFO_SETTINGS);
        addSetting("Wallpaper & Style", "Theme colors & lock screen clock", "wallpaper style theme material color", Intent.ACTION_SET_WALLPAPER);
    }

    private static void addSetting(String title, String subtitle, String keywords, String action) {
        SETTINGS_INDEX.add(new SettingShortcut(title, subtitle, title + " " + keywords, action));
    }

    private UniversalSearchEngine() {}

    public static int getActiveSearchProvider(Context context) {
        if (context == null) return PROVIDER_GOOGLE;
        int p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(PREF_KEY_SEARCH_PROVIDER, PROVIDER_GOOGLE);
        if (p < PROVIDER_GOOGLE || p > PROVIDER_LOCAL_ONLY) return PROVIDER_GOOGLE;
        return p;
    }

    public static void setActiveSearchProvider(Context context, int provider) {
        if (context == null) return;
        int p = (provider < PROVIDER_GOOGLE || provider > PROVIDER_LOCAL_ONLY) ? PROVIDER_GOOGLE : provider;
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putInt(PREF_KEY_SEARCH_PROVIDER, p).apply();
    }

    public static String getSearchProviderLabel(int provider) {
        switch (provider) {
            case PROVIDER_DUCKDUCKGO: return "DuckDuckGo";
            case PROVIDER_BRAVE: return "Brave Search";
            case PROVIDER_PERPLEXITY: return "Perplexity AI";
            case PROVIDER_CHATGPT: return "ChatGPT";
            case PROVIDER_LOCAL_ONLY: return "On-Device Only";
            default: return "Google";
        }
    }

    public static int getSearchProviderIconRes(int provider) {
        switch (provider) {
            case PROVIDER_DUCKDUCKGO: return R.drawable.ic_search_ddg;
            case PROVIDER_BRAVE: return R.drawable.ic_search_brave;
            case PROVIDER_PERPLEXITY: return R.drawable.ic_search_perplexity;
            case PROVIDER_CHATGPT: return R.drawable.ic_search_chatgpt;
            case PROVIDER_LOCAL_ONLY: return R.drawable.ic_search;
            default: return R.drawable.ic_google_g;
        }
    }

    public static Intent buildWebSearchIntent(int provider, String query) {
        String clean = query != null ? query.trim() : "";
        if (provider == PROVIDER_GOOGLE) {
            Intent i = new Intent(Intent.ACTION_WEB_SEARCH);
            i.setPackage("com.google.android.googlequicksearchbox");
            i.putExtra(SearchManager.QUERY, clean);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            return i;
        }
        String base;
        switch (provider) {
            case PROVIDER_DUCKDUCKGO: base = "https://duckduckgo.com/?q="; break;
            case PROVIDER_BRAVE: base = "https://search.brave.com/search?q="; break;
            case PROVIDER_PERPLEXITY: base = "https://www.perplexity.ai/search?q="; break;
            case PROVIDER_CHATGPT: base = "https://chatgpt.com/?q="; break;
            default: base = "https://www.google.com/search?q="; break;
        }
        String url = clean.isEmpty() ? base.replace("?q=", "") : (base + Uri.encode(clean));
        return new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    public static QuickCommand evaluateQuickCommand(String query) {
        if (query == null) return null;
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (q.length() < 3) return null;

        if (q.equals("torch") || q.equals("flashlight") || q.startsWith("flash ")) {
            return new QuickCommand(QuickCommand.CMD_TOGGLE_TORCH,
                    "Toggle Flashlight", "Turn camera torch ON / OFF immediately", 0, 0);
        }
        if (q.startsWith("timer ")) {
            String rest = q.substring(6).trim();
            int seconds = parseTimerSeconds(rest);
            if (seconds > 0) {
                return new QuickCommand(QuickCommand.CMD_SET_TIMER,
                        "Start " + rest + " timer", "Creates system Clock timer (" + seconds + "s)", seconds, 0);
            }
        }
        if (q.startsWith("alarm ")) {
            String rest = q.substring(6).trim();
            int[] hm = parseHourMinute(rest);
            if (hm != null) {
                String label = String.format(Locale.ROOT, "%02d:%02d", hm[0], hm[1]);
                return new QuickCommand(QuickCommand.CMD_SET_ALARM,
                        "Set alarm for " + label, "Creates system alarm", hm[0], hm[1]);
            }
        }
        if (q.startsWith("mode ")) {
            String rest = q.substring(5).trim();
            if ("work".startsWith(rest)) {
                return new QuickCommand(QuickCommand.CMD_SWITCH_FOCUS_MODE,
                        "Switch to Work Mode", "Loads Work Home layout snapshot", FocusModeHelper.MODE_WORK, 0);
            } else if ("evening".startsWith(rest) || "chill".startsWith(rest)) {
                return new QuickCommand(QuickCommand.CMD_SWITCH_FOCUS_MODE,
                        "Switch to Evening Mode", "Loads Evening Home layout snapshot", FocusModeHelper.MODE_EVENING, 0);
            } else if ("travel".startsWith(rest)) {
                return new QuickCommand(QuickCommand.CMD_SWITCH_FOCUS_MODE,
                        "Switch to Travel Mode", "Loads Travel Home layout snapshot", FocusModeHelper.MODE_TRAVEL, 0);
            } else if ("standard".startsWith(rest) || "personal".startsWith(rest)) {
                return new QuickCommand(QuickCommand.CMD_SWITCH_FOCUS_MODE,
                        "Switch to Standard Mode", "Restores Standard Home layout", FocusModeHelper.MODE_STANDARD, 0);
            }
        }
        return null;
    }

    private static int parseTimerSeconds(String raw) {
        if (raw == null || raw.isEmpty()) return 0;
        try {
            int mult = 60;
            String num = raw;
            if (raw.endsWith("h") || raw.endsWith("hr") || raw.endsWith("hrs")) {
                mult = 3600;
                num = raw.replaceAll("[^0-9]", "");
            } else if (raw.endsWith("s") || raw.endsWith("sec")) {
                mult = 1;
                num = raw.replaceAll("[^0-9]", "");
            } else if (raw.endsWith("m") || raw.endsWith("min")) {
                mult = 60;
                num = raw.replaceAll("[^0-9]", "");
            }
            if (num.isEmpty()) return 0;
            int v = Integer.parseInt(num);
            return (v > 0 && v <= 86400) ? v * mult : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static int[] parseHourMinute(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        try {
            String[] parts = raw.replace(".", ":").split(":");
            int h = Integer.parseInt(parts[0].replaceAll("[^0-9]", ""));
            int m = parts.length > 1 ? Integer.parseInt(parts[1].replaceAll("[^0-9]", "")) : 0;
            if (raw.contains("pm") && h < 12) h += 12;
            if (raw.contains("am") && h == 12) h = 0;
            if (h >= 0 && h <= 23 && m >= 0 && m <= 59) {
                return new int[]{h, m};
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static Intent buildTimerIntent(int seconds) {
        return new Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    public static Intent buildAlarmIntent(int hour, int minute) {
        return new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    public static List<SettingShortcut> findMatchingSettings(String query, int maxResults) {
        List<SettingShortcut> out = new ArrayList<>();
        if (query == null) return out;
        String q = query.toLowerCase(Locale.ROOT).trim();
        if (q.length() < 2) return out;
        for (SettingShortcut s : SETTINGS_INDEX) {
            if (s.title.toLowerCase(Locale.ROOT).startsWith(q)) {
                out.add(s);
                if (out.size() >= maxResults) return out;
            }
        }
        for (SettingShortcut s : SETTINGS_INDEX) {
            if (!s.title.toLowerCase(Locale.ROOT).startsWith(q) && s.keywords.contains(q)) {
                out.add(s);
                if (out.size() >= maxResults) return out;
            }
        }
        return out;
    }

    public static String evaluateQuickAnswer(String query) {
        if (query == null) return null;
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return null;

        // Unit conversions first (e.g., "100 km to mi", "30 c to f", "70 kg to lb")
        String conv = evaluateUnitConversion(q);
        if (conv != null) return conv;

        // Percentage shortcut: "15% of 200"
        if (q.contains("% of ")) {
            try {
                String[] parts = q.split("% of ");
                if (parts.length == 2) {
                    double pct = Double.parseDouble(parts[0].trim());
                    double base = Double.parseDouble(parts[1].trim());
                    return formatNum((pct / 100.0) * base);
                }
            } catch (Throwable ignored) {}
        }

        // Standard math expression (requires at least one operator)
        if (q.matches(".*[+\\-*/^].*") && q.matches("[0-9.+\\-*/^()\\s]+")) {
            try {
                double val = new ExprParser(q).parse();
                if (!Double.isNaN(val) && !Double.isInfinite(val)) {
                    return "= " + formatNum(val);
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static String evaluateUnitConversion(String q) {
        try {
            String normalized = q.replace(" to ", " in ");
            String[] parts = normalized.split(" in ");
            if (parts.length != 2) return null;
            String left = parts[0].trim();
            String dstUnit = parts[1].trim();
            int split = 0;
            while (split < left.length() && (Character.isDigit(left.charAt(split))
                    || left.charAt(split) == '.' || left.charAt(split) == '-')) {
                split++;
            }
            if (split == 0 || split >= left.length()) return null;
            double v = Double.parseDouble(left.substring(0, split));
            String srcUnit = left.substring(split).trim();

            if ((srcUnit.equals("c") || srcUnit.equals("celsius")) && (dstUnit.equals("f") || dstUnit.equals("fahrenheit"))) {
                return formatNum(v * 9.0 / 5.0 + 32.0) + " °F";
            }
            if ((srcUnit.equals("f") || srcUnit.equals("fahrenheit")) && (dstUnit.equals("c") || dstUnit.equals("celsius"))) {
                return formatNum((v - 32.0) * 5.0 / 9.0) + " °C";
            }
            if ((srcUnit.equals("km")) && (dstUnit.equals("mi") || dstUnit.equals("miles"))) {
                return formatNum(v * 0.621371) + " mi";
            }
            if ((srcUnit.equals("mi") || srcUnit.equals("miles")) && dstUnit.equals("km")) {
                return formatNum(v / 0.621371) + " km";
            }
            if ((srcUnit.equals("kg")) && (dstUnit.equals("lb") || dstUnit.equals("lbs"))) {
                return formatNum(v * 2.20462) + " lb";
            }
            if ((srcUnit.equals("lb") || srcUnit.equals("lbs")) && dstUnit.equals("kg")) {
                return formatNum(v / 2.20462) + " kg";
            }
            if ((srcUnit.equals("cm")) && (dstUnit.equals("in") || dstUnit.equals("inch") || dstUnit.equals("inches"))) {
                return formatNum(v / 2.54) + " in";
            }
            if ((srcUnit.equals("in") || srcUnit.equals("inch") || srcUnit.equals("inches")) && dstUnit.equals("cm")) {
                return formatNum(v * 2.54) + " cm";
            }
            if ((srcUnit.equals("gb")) && (dstUnit.equals("mb"))) {
                return formatNum(v * 1024.0) + " MB";
            }
            if ((srcUnit.equals("mb")) && (dstUnit.equals("gb"))) {
                return formatNum(v / 1024.0) + " GB";
            }
            if ((srcUnit.equals("ft") || srcUnit.equals("feet")) && (dstUnit.equals("m") || dstUnit.equals("meters"))) {
                return formatNum(v * 0.3048) + " m";
            }
            if ((srcUnit.equals("m") || srcUnit.equals("meters")) && (dstUnit.equals("ft") || dstUnit.equals("feet"))) {
                return formatNum(v / 0.3048) + " ft";
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static String formatNum(double d) {
        if (Math.abs(d - Math.rint(d)) < 1e-9) {
            return Long.toString(Math.round(d));
        }
        DecimalFormat df = new DecimalFormat("#.####");
        return df.format(d);
    }

    public static List<ContactMatch> searchContacts(Context context, String query, int maxResults) {
        List<ContactMatch> out = new ArrayList<>();
        if (context == null || query == null || query.trim().length() < 2) return out;
        if (context.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return out;
        }
        Cursor cursor = null;
        try {
            Uri uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI;
            String[] proj = new String[]{
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID
            };
            String sel = ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ? OR "
                    + ContactsContract.CommonDataKinds.Phone.NUMBER + " LIKE ?";
            String like = "%" + query.trim() + "%";
            cursor = context.getContentResolver().query(uri, proj, sel, new String[]{like, like},
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC");
            if (cursor != null) {
                while (cursor.moveToNext() && out.size() < maxResults) {
                    String name = cursor.getString(0);
                    String num = cursor.getString(1);
                    String lookup = cursor.getString(2);
                    long cid = cursor.getLong(3);
                    if (name == null || num == null) continue;
                    boolean dup = false;
                    for (ContactMatch m : out) {
                        if (m.displayName.equalsIgnoreCase(name)) {
                            dup = true;
                            break;
                        }
                    }
                    if (!dup) {
                        Uri contactUri = (lookup != null)
                                ? ContactsContract.Contacts.getLookupUri(cid, lookup)
                                : Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, String.valueOf(cid));
                        out.add(new ContactMatch(name, num, contactUri != null ? contactUri.toString() : null));
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (cursor != null) {
                try { cursor.close(); } catch (Throwable ignored) {}
            }
        }
        return out;
    }

    private static final class ExprParser {
        private final String s;
        private int pos = -1;
        private int ch;

        ExprParser(String s) {
            this.s = s;
        }

        private void nextChar() {
            ch = (++pos < s.length()) ? s.charAt(pos) : -1;
        }

        private boolean eat(int charToEat) {
            while (ch == ' ') nextChar();
            if (ch == charToEat) {
                nextChar();
                return true;
            }
            return false;
        }

        double parse() {
            nextChar();
            double x = parseExpression();
            if (pos < s.length()) throw new RuntimeException("Unexpected char");
            return x;
        }

        private double parseExpression() {
            double x = parseTerm();
            while (true) {
                if (eat('+')) x += parseTerm();
                else if (eat('-')) x -= parseTerm();
                else return x;
            }
        }

        private double parseTerm() {
            double x = parseFactor();
            while (true) {
                if (eat('*')) x *= parseFactor();
                else if (eat('/')) x /= parseFactor();
                else return x;
            }
        }

        private double parseFactor() {
            if (eat('+')) return parseFactor();
            if (eat('-')) return -parseFactor();
            double x;
            int startPos = this.pos;
            if (eat('(')) {
                x = parseExpression();
                eat(')');
            } else if ((ch >= '0' && ch <= '9') || ch == '.') {
                while ((ch >= '0' && ch <= '9') || ch == '.') nextChar();
                x = Double.parseDouble(s.substring(startPos, this.pos));
            } else {
                throw new RuntimeException("Unexpected token");
            }
            if (eat('^')) x = Math.pow(x, parseFactor());
            return x;
        }
    }
}
