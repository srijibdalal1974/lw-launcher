package com.custom.pixellauncher;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;

import org.json.JSONArray;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Manages Personal / Work Profile / Android 15+ Private Space detection, Work Quiet Mode
 * pausing, and LW Launcher's device-credential-protected Private App Vault.
 */
public final class ProfileHelper {

    public static final int TAB_PERSONAL = 0;
    public static final int TAB_WORK = 1;
    public static final int TAB_PRIVATE = 2;

    public static final int CAT_ALL = 0;
    public static final int CAT_SOCIAL = 1;
    public static final int CAT_MEDIA = 2;
    public static final int CAT_GAMES = 3;
    public static final int CAT_PRODUCTIVITY = 4;
    public static final int CAT_FINANCE = 5;
    public static final int CAT_TOOLS = 6;

    private static final String PREFS_NAME = "PixelLauncherPrefs";
    private static final String KEY_VAULT_HIDDEN_JSON = "pref_private_vault_pkgs_json";

    private ProfileHelper() {}

    public static List<UserHandle> getAllProfiles(Context context) {
        List<UserHandle> out = new ArrayList<>();
        UserHandle primary = Process.myUserHandle();
        out.add(primary);
        if (context == null) return out;
        try {
            UserManager um = (UserManager) context.getSystemService(Context.USER_SERVICE);
            if (um != null) {
                List<UserHandle> profiles = um.getUserProfiles();
                if (profiles != null) {
                    for (UserHandle uh : profiles) {
                        if (uh != null && !uh.equals(primary)) {
                            out.add(uh);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public static long getUserSerial(Context context, UserHandle user) {
        UserHandle u = user != null ? user : Process.myUserHandle();
        if (context == null) return 0L;
        try {
            UserManager um = (UserManager) context.getSystemService(Context.USER_SERVICE);
            if (um != null) {
                return um.getSerialNumberForUser(u);
            }
        } catch (Throwable ignored) {}
        return 0L;
    }

    public static UserHandle resolveUserBySerial(Context context, long serial) {
        List<UserHandle> all = getAllProfiles(context);
        for (UserHandle uh : all) {
            if (getUserSerial(context, uh) == serial) {
                return uh;
            }
        }
        return Process.myUserHandle();
    }

    public static boolean isPrimaryProfile(UserHandle user) {
        return user == null || Process.myUserHandle().equals(user);
    }

    public static boolean isPrivateProfile(Context context, UserHandle user) {
        if (context == null || user == null || isPrimaryProfile(user)) return false;
        if (Build.VERSION.SDK_INT >= 35) {
            try {
                UserManager um = (UserManager) context.getSystemService(Context.USER_SERVICE);
                if (um != null) {
                    Method getProps = um.getClass().getMethod("getUserProperties", UserHandle.class);
                    Object props = getProps.invoke(um, user);
                    if (props != null) {
                        // Private profile on Android 15 hides badge/always-quiet or has getShowInLauncher/Sharing
                        try {
                            Method mHidden = props.getClass().getMethod("getShowInQuietMode");
                            Object v = mHidden.invoke(props);
                            if (v instanceof Integer && ((Integer) v) == 2 /* SHOW_IN_QUIET_MODE_HIDDEN */) {
                                return true;
                            }
                        } catch (Throwable ignored) {}
                    }
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    public static boolean isWorkProfile(Context context, UserHandle user) {
        if (context == null || user == null || isPrimaryProfile(user)) return false;
        if (isPrivateProfile(context, user)) return false;
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                UserManager um = (UserManager) context.getSystemService(Context.USER_SERVICE);
                if (um != null) {
                    Method isManaged = UserManager.class.getMethod("isManagedProfile", int.class);
                    int userId = extractUserId(user);
                    if (userId > 0) {
                        Object res = isManaged.invoke(um, userId);
                        if (res instanceof Boolean) {
                            return (Boolean) res;
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        // Any secondary non-private profile on standard Android devices is a Work/Managed profile
        return true;
    }

    private static int extractUserId(UserHandle user) {
        try {
            Method getId = UserHandle.class.getMethod("getIdentifier");
            Object v = getId.invoke(user);
            if (v instanceof Integer) return (Integer) v;
        } catch (Throwable ignored) {}
        return -1;
    }

    public static boolean isQuietModeEnabled(Context context, UserHandle user) {
        if (context == null || user == null) return false;
        try {
            UserManager um = (UserManager) context.getSystemService(Context.USER_SERVICE);
            if (um != null) {
                return um.isQuietModeEnabled(user);
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public static boolean requestQuietMode(Context context, UserHandle user, boolean enableQuietMode) {
        if (context == null || user == null) return false;
        try {
            UserManager um = (UserManager) context.getSystemService(Context.USER_SERVICE);
            if (um != null && Build.VERSION.SDK_INT >= 28) {
                return um.requestQuietModeEnabled(enableQuietMode, user);
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public static Set<String> getVaultHiddenPackages(Context context) {
        Set<String> set = new HashSet<>();
        if (context == null) return set;
        try {
            SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            JSONArray arr = new JSONArray(sp.getString(KEY_VAULT_HIDDEN_JSON, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String p = arr.optString(i, "");
                if (!p.isEmpty()) set.add(p);
            }
        } catch (Throwable ignored) {}
        return set;
    }

    public static void setPackageHiddenInVault(Context context, String pkg, boolean hide) {
        if (context == null || pkg == null || pkg.isEmpty()) return;
        Set<String> set = getVaultHiddenPackages(context);
        if (hide) {
            set.add(pkg);
        } else {
            set.remove(pkg);
        }
        JSONArray arr = new JSONArray();
        for (String p : set) arr.put(p);
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_VAULT_HIDDEN_JSON, arr.toString()).apply();
    }

    public static boolean isDeviceSecure(Context context) {
        if (context == null) return false;
        try {
            KeyguardManager km = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
            return km != null && km.isDeviceSecure();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean launchDeviceCredentialAuth(Activity activity, int requestCode,
                                                     String title, String description) {
        if (activity == null) return false;
        try {
            KeyguardManager km = (KeyguardManager) activity.getSystemService(Context.KEYGUARD_SERVICE);
            if (km == null || !km.isDeviceSecure()) return false;
            @SuppressWarnings("deprecation")
            Intent intent = km.createConfirmDeviceCredentialIntent(title, description);
            if (intent != null) {
                activity.startActivityForResult(intent, requestCode);
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public static void authenticateBiometricOrCredential(
            final Activity activity,
            String title,
            String subtitle,
            final Runnable onSuccess,
            final Runnable onCancel) {
        if (activity == null) return;
        if (!isDeviceSecure(activity)) {
            if (onSuccess != null) onSuccess.run();
            return;
        }
        try {
            BiometricPrompt.Builder b = new BiometricPrompt.Builder(activity)
                    .setTitle(title != null && !title.isEmpty() ? title : "Unlock App")
                    .setSubtitle(subtitle != null && !subtitle.isEmpty() ? subtitle : "Verify identity to open");
            if (Build.VERSION.SDK_INT >= 30) {
                b.setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK
                                | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
            } else {
                b.setDeviceCredentialAllowed(true);
            }
            BiometricPrompt prompt = b.build();
            prompt.authenticate(new CancellationSignal(), activity.getMainExecutor(),
                    new BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                            if (onSuccess != null) activity.runOnUiThread(onSuccess);
                        }

                        @Override
                        public void onAuthenticationError(int errorCode, CharSequence errString) {
                            if (onCancel != null) activity.runOnUiThread(onCancel);
                        }
                    });
        } catch (Throwable t) {
            if (onSuccess != null) onSuccess.run();
        }
    }

    public static String getCategoryLabel(int cat) {
        switch (cat) {
            case CAT_SOCIAL: return "Social";
            case CAT_MEDIA: return "Media";
            case CAT_GAMES: return "Games";
            case CAT_PRODUCTIVITY: return "Work";
            case CAT_FINANCE: return "Finance";
            case CAT_TOOLS: return "Tools";
            default: return "All";
        }
    }

    public static int resolveAppCategory(ApplicationInfo ai, String pkg) {
        String p = pkg != null ? pkg.toLowerCase(java.util.Locale.ROOT) : "";
        if (p.contains("bank") || p.contains("pay") || p.contains("wallet") || p.contains("upi")
                || p.contains("gpay") || p.contains("paisa") || p.contains("phonepe") || p.contains("finance")) {
            return CAT_FINANCE;
        }
        if (ai != null && Build.VERSION.SDK_INT >= 26) {
            int c = ai.category;
            if (c == ApplicationInfo.CATEGORY_GAME) return CAT_GAMES;
            if (c == ApplicationInfo.CATEGORY_SOCIAL) return CAT_SOCIAL;
            if (c == ApplicationInfo.CATEGORY_AUDIO || c == ApplicationInfo.CATEGORY_VIDEO
                    || c == ApplicationInfo.CATEGORY_IMAGE) {
                return CAT_MEDIA;
            }
            if (c == ApplicationInfo.CATEGORY_PRODUCTIVITY) return CAT_PRODUCTIVITY;
        }
        if (p.contains("whatsapp") || p.contains("telegram") || p.contains("instagram")
                || p.contains("facebook") || p.contains("discord") || p.contains("snapchat")
                || p.contains("twitter") || p.contains("reddit") || p.contains("messaging")) {
            return CAT_SOCIAL;
        }
        if (p.contains("spotify") || p.contains("youtube") || p.contains("music")
                || p.contains("netflix") || p.contains("photos") || p.contains("gallery") || p.contains("camera")) {
            return CAT_MEDIA;
        }
        if (p.contains("game") || p.contains("pubg") || p.contains("minecraft") || p.contains("clash")) {
            return CAT_GAMES;
        }
        if (p.contains("docs") || p.contains("drive") || p.contains("mail") || p.contains("gmail")
                || p.contains("calendar") || p.contains("keep") || p.contains("notes")
                || p.contains("slack") || p.contains("teams") || p.contains("office")) {
            return CAT_PRODUCTIVITY;
        }
        return CAT_TOOLS;
    }

    public static String suggestPixelFolderName(Context context, List<AppInfo> apps) {
        if (apps == null || apps.size() < 2) return "Folder";
        android.content.pm.PackageManager pm = context != null ? context.getPackageManager() : null;

        int n = apps.size();
        int browsers = 0;
        int music = 0;
        int video = 0;
        int games = 0;
        int social = 0;
        int photo = 0;
        int finance = 0;
        int shopping = 0;
        int navigation = 0;
        int productivity = 0;
        int googleApps = 0;

        for (AppInfo app : apps) {
            if (app == null) continue;
            String pkg = app.packageName != null ? app.packageName.toLowerCase(java.util.Locale.ROOT) : "";
            String lbl = app.label != null ? app.label.toLowerCase(java.util.Locale.ROOT) : "";

            boolean isGoogle = pkg.startsWith("com.google.android.")
                    || "com.android.chrome".equals(pkg)
                    || "com.android.vending".equals(pkg);
            if (isGoogle) googleApps++;

            if (isBrowserApp(pkg, lbl)) browsers++;

            int sysCat = -1;
            if (pm != null && !pkg.isEmpty() && Build.VERSION.SDK_INT >= 26) {
                try {
                    ApplicationInfo ai = pm.getApplicationInfo(app.packageName, 0);
                    if (ai != null) sysCat = ai.category;
                } catch (Throwable ignored) {}
            }

            if (sysCat == ApplicationInfo.CATEGORY_GAME || app.appCategory == CAT_GAMES || isGameApp(pkg, lbl)) {
                games++;
            }
            if (sysCat == ApplicationInfo.CATEGORY_AUDIO || isMusicApp(pkg, lbl)) {
                music++;
            }
            if (sysCat == ApplicationInfo.CATEGORY_VIDEO || isVideoEntertainmentApp(pkg, lbl)) {
                video++;
            }
            if (sysCat == ApplicationInfo.CATEGORY_SOCIAL || app.appCategory == CAT_SOCIAL || isSocialApp(pkg, lbl)) {
                social++;
            }
            if (sysCat == ApplicationInfo.CATEGORY_IMAGE || isPhotoApp(pkg, lbl)) {
                photo++;
            }
            if (app.appCategory == CAT_FINANCE || isFinanceApp(pkg, lbl)) {
                finance++;
            }
            if (isShoppingApp(pkg, lbl)) {
                shopping++;
            }
            if (sysCat == ApplicationInfo.CATEGORY_MAPS || isNavigationApp(pkg, lbl)) {
                navigation++;
            }
            if (sysCat == ApplicationInfo.CATEGORY_PRODUCTIVITY || app.appCategory == CAT_PRODUCTIVITY
                    || isProductivityApp(pkg, lbl)) {
                productivity++;
            }
        }

        if (browsers == n) return "Browsers";
        if (games == n) return "Games";
        if (music == n) return "Music";
        if (video == n || (video > 0 && (music + video) == n)) return "Entertainment";
        if (social == n) return "Social";
        if (photo == n) return "Photography";
        if (finance == n) return "Finance";
        if (shopping == n) return "Shopping";
        if (navigation == n) return "Navigation";
        if (googleApps == n) return "Google";
        if (productivity == n) return "Productivity";

        // Secondary majority match for mixed folders of >= 3 apps
        int majority = Math.max(2, (n + 1) / 2);
        if (games >= majority && games >= music && games >= video) return "Games";
        if (browsers >= majority) return "Browsers";
        if (music >= majority && video == 0) return "Music";
        if ((video + music) >= majority) return "Entertainment";
        if (social >= majority) return "Social";
        if (googleApps == n - 1 && googleApps >= 2) return "Google";
        if (finance >= majority) return "Finance";
        if (shopping >= majority) return "Shopping";
        if (productivity >= majority) return "Productivity";
        return "Folder";
    }

    private static boolean isBrowserApp(String p, String l) {
        return p.contains("chrome") || p.contains("brave") || p.contains("firefox") || p.contains("mozilla")
                || p.contains("opera") || p.contains("emmx") || p.contains("duckduckgo") || p.contains("sbrowser")
                || p.contains("kiwi") || p.contains("via") || p.contains("ucmobile") || l.contains("browser");
    }

    private static boolean isMusicApp(String p, String l) {
        return p.contains("spotify") || p.contains("music") || p.contains("saavn") || p.contains("gaana")
                || p.contains("wynk") || p.contains("tidal") || p.contains("deezer") || p.contains("soundcloud")
                || p.contains("boat") || p.contains("jbl") || p.contains("dolby") || p.contains("podcast")
                || p.contains("audio") || p.contains("radio")
                || l.contains("music") || l.contains("hearables") || l.contains("portable");
    }

    private static boolean isVideoEntertainmentApp(String p, String l) {
        return p.contains("youtube") || p.contains("netflix") || p.contains("avod") || p.contains("primevideo")
                || p.contains("hotstar") || p.contains("disney") || p.contains("jiocinema") || p.contains("sonyliv")
                || p.contains("zee5") || p.contains("mxplayer") || p.contains("vlc") || p.contains("twitch")
                || p.contains("crunchyroll") || p.contains("plex") || l.contains("video");
    }

    private static boolean isGameApp(String p, String l) {
        return p.contains("game") || p.contains("freefire") || p.contains("pubg") || p.contains("bgmi")
                || p.contains("ludo") || p.contains("candycrush") || p.contains("king.") || p.contains("poppy")
                || p.contains("mobgames") || p.contains("supercell") || p.contains("roblox") || p.contains("minecraft")
                || p.contains("clash") || p.contains("krafton") || l.contains("playtime");
    }

    private static boolean isSocialApp(String p, String l) {
        return p.contains("whatsapp") || p.contains("telegram") || p.contains("instagram") || p.contains("facebook")
                || p.contains("katana") || p.contains("orca") || p.contains("twitter") || p.contains("discord")
                || p.contains("snapchat") || p.contains("reddit") || p.contains("threads") || p.contains("linkedin")
                || p.contains("messaging") || p.contains("contacts") || p.contains("dialer")
                || l.contains("messages") || l.contains("whatsapp");
    }

    private static boolean isPhotoApp(String p, String l) {
        return p.contains("camera") || p.contains("photos") || p.contains("gallery")
                || p.contains("snapseed") || p.contains("lightroom") || p.contains("picsart") || p.contains("vsco");
    }

    private static boolean isFinanceApp(String p, String l) {
        return p.contains("bank") || p.contains("pay") || p.contains("wallet") || p.contains("upi")
                || p.contains("gpay") || p.contains("paisa") || p.contains("phonepe") || p.contains("paytm")
                || p.contains("cred") || p.contains("zerodha") || p.contains("groww") || p.contains("finance");
    }

    private static boolean isShoppingApp(String p, String l) {
        return p.contains("amazon.mshop") || p.contains("in.amazon") || p.contains("flipkart")
                || p.contains("myntra") || p.contains("meesho") || p.contains("nykaa") || p.contains("ajio")
                || p.contains("swiggy") || p.contains("zomato") || p.contains("blinkit") || p.contains("zepto")
                || p.contains("bigbasket") || p.contains("ebay") || p.contains("aliexpress");
    }

    private static boolean isNavigationApp(String p, String l) {
        return p.contains("maps") || p.contains("waze") || p.contains("uber") || p.contains("olacabs")
                || p.contains("rapido") || p.contains("irctc") || p.contains("moovit") || p.contains("earth");
    }

    private static boolean isProductivityApp(String p, String l) {
        return p.contains("docs") || p.contains("sheets") || p.contains("slides") || p.contains("drive")
                || p.contains("gmail") || p.contains("outlook") || p.contains("keep") || p.contains("calendar")
                || p.contains("notes") || p.contains("notion") || p.contains("slack") || p.contains("teams")
                || p.contains("zoom") || p.contains("office") || p.contains("calculator") || p.contains("files")
                || p.contains("automation") || l.contains("notes");
    }
}
