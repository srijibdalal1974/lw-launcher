package com.custom.pixellauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherApps;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.Settings;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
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
    private static final String KEY_SECURITY_PIN_HASH = "pref_security_pin_hash";
    private static final String KEY_SECURITY_PIN_SALT = "pref_security_pin_salt";

    private ProfileHelper() {}

    public static List<UserHandle> getAllProfiles(Context context) {
        LinkedHashSet<UserHandle> unique = new LinkedHashSet<>();
        UserHandle primary = Process.myUserHandle();
        unique.add(primary);
        if (context == null) return new ArrayList<>(unique);
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                LauncherApps la = (LauncherApps) context.getSystemService(Context.LAUNCHER_APPS_SERVICE);
                if (la != null) {
                    List<UserHandle> laProfiles = la.getProfiles();
                    if (laProfiles != null) {
                        for (UserHandle uh : laProfiles) {
                            if (uh != null) unique.add(uh);
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        try {
            UserManager um = (UserManager) context.getSystemService(Context.USER_SERVICE);
            if (um != null) {
                List<UserHandle> profiles = um.getUserProfiles();
                if (profiles != null) {
                    for (UserHandle uh : profiles) {
                        if (uh != null) unique.add(uh);
                    }
                }
            }
        } catch (Throwable ignored) {}
        return new ArrayList<>(unique);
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
                LauncherApps la = (LauncherApps) context.getSystemService(Context.LAUNCHER_APPS_SERVICE);
                if (la != null) {
                    Method getInfo = la.getClass().getMethod("getLauncherUserInfo", UserHandle.class);
                    Object info = getInfo.invoke(la, user);
                    if (info != null) {
                        Method getType = info.getClass().getMethod("getUserType");
                        Object typeObj = getType.invoke(info);
                        if (typeObj instanceof String && ((String) typeObj).contains("PRIVATE")) {
                            return true;
                        }
                    }
                }
            } catch (Throwable ignored) {}
            try {
                UserManager um = (UserManager) context.getSystemService(Context.USER_SERVICE);
                if (um != null) {
                    Method getProps = um.getClass().getMethod("getUserProperties", UserHandle.class);
                    Object props = getProps.invoke(um, user);
                    if (props != null) {
                        try {
                            Method mLauncher = props.getClass().getMethod("getShowInLauncher");
                            Object lv = mLauncher.invoke(props);
                            if (lv instanceof Integer && ((Integer) lv) == 1 /* SHOW_IN_LAUNCHER_SEPARATE */) {
                                return true;
                            }
                        } catch (Throwable ignored) {}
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

    public static UserHandle findPrivateProfile(Context context) {
        for (UserHandle uh : getAllProfiles(context)) {
            if (isPrivateProfile(context, uh)) {
                return uh;
            }
        }
        return null;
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

    public static boolean hasCustomPin(Context context) {
        if (context == null) return false;
        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return !sp.getString(KEY_SECURITY_PIN_HASH, "").isEmpty();
    }

    public static void clearCustomPin(Context context) {
        if (context == null) return;
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .remove(KEY_SECURITY_PIN_HASH)
                .remove(KEY_SECURITY_PIN_SALT)
                .apply();
    }

    public static boolean setCustomPin(Context context, String rawPin) {
        if (context == null || rawPin == null || rawPin.trim().length() < 4) return false;
        String pin = rawPin.trim();
        byte[] saltBytes = new byte[12];
        new SecureRandom().nextBytes(saltBytes);
        String saltHex = toHex(saltBytes);
        String digest = sha256Hex(saltHex + ":" + pin);
        if (digest.isEmpty()) return false;
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString(KEY_SECURITY_PIN_SALT, saltHex)
                .putString(KEY_SECURITY_PIN_HASH, digest)
                .apply();
        return true;
    }

    public static boolean verifyCustomPin(Context context, String candidate) {
        if (context == null || candidate == null) return false;
        SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String savedHash = sp.getString(KEY_SECURITY_PIN_HASH, "");
        String saltHex = sp.getString(KEY_SECURITY_PIN_SALT, "");
        if (savedHash.isEmpty() || saltHex.isEmpty()) return false;
        String attemptHash = sha256Hex(saltHex + ":" + candidate.trim());
        return savedHash.equals(attemptHash);
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return toHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            int v = b & 0xFF;
            if (v < 16) sb.append('0');
            sb.append(Integer.toHexString(v));
        }
        return sb.toString();
    }

    public static boolean launchSystemPrivateSpaceSetup(Activity activity) {
        if (activity == null) return false;
        String[] actions = new String[]{
                "android.settings.PRIVATE_SPACE_SETTINGS",
                "android.settings.action.PRIVATE_SPACE_SETTINGS",
                Settings.ACTION_PRIVACY_SETTINGS,
                Settings.ACTION_SECURITY_SETTINGS
        };
        for (String act : actions) {
            try {
                Intent i = new Intent(act);
                if (i.resolveActivity(activity.getPackageManager()) != null) {
                    activity.startActivity(i);
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        return false;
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

    public static boolean hasAnySecurityConfigured(Context context) {
        return isDeviceSecure(context) || hasCustomPin(context);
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
            final String title,
            final String subtitle,
            final Runnable onSuccess,
            final Runnable onCancel) {
        authenticateBiometricOrCredential(activity, title, subtitle, -1, onSuccess, onCancel);
    }

    public static void authenticateBiometricOrCredential(
            final Activity activity,
            final String title,
            final String subtitle,
            final int credentialFallbackRequestCode,
            final Runnable onSuccess,
            final Runnable onCancel) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        final String resolvedTitle = (title != null && !title.isEmpty()) ? title : "Unlock";
        final String resolvedSub = (subtitle != null && !subtitle.isEmpty()) ? subtitle : "Verify identity to continue";

        if (!isDeviceSecure(activity)) {
            if (hasCustomPin(activity)) {
                showEnterCustomPinDialog(activity, resolvedTitle, onSuccess, onCancel);
            } else {
                showCreateCustomPinDialog(activity, resolvedTitle, "Create a 4–8 digit Launcher PIN to protect Private space & locked apps.", onSuccess, onCancel);
            }
            return;
        }

        boolean canUseBiometricPrompt = true;
        try {
            BiometricManager bm = activity.getSystemService(BiometricManager.class);
            if (bm != null && Build.VERSION.SDK_INT >= 30) {
                int status = bm.canAuthenticate(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK
                                | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
                if (status != BiometricManager.BIOMETRIC_SUCCESS) {
                    canUseBiometricPrompt = false;
                }
            }
        } catch (Throwable ignored) {}

        if (canUseBiometricPrompt) {
            try {
                BiometricPrompt.Builder b = new BiometricPrompt.Builder(activity)
                        .setTitle(resolvedTitle)
                        .setSubtitle(resolvedSub);
                if (Build.VERSION.SDK_INT >= 29) {
                    b.setConfirmationRequired(true);
                }
                if (Build.VERSION.SDK_INT >= 30) {
                    b.setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_WEAK
                                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
                } else {
                    @SuppressWarnings("deprecation")
                    BiometricPrompt.Builder compat = b.setDeviceCredentialAllowed(true);
                    b = compat;
                }
                BiometricPrompt prompt = b.build();
                prompt.authenticate(new CancellationSignal(), activity.getMainExecutor(),
                        new BiometricPrompt.AuthenticationCallback() {
                            @Override
                            public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                                if (onSuccess != null) activity.runOnUiThread(onSuccess);
                            }

                            @Override
                            public void onAuthenticationError(final int errorCode, CharSequence errString) {
                                activity.runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        // Hardware/enrollment errors fall back to Keyguard or custom PIN; explicit user cancel stays locked.
                                        if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS
                                                || errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT
                                                || errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE
                                                || errorCode == 14 /* ERROR_NO_DEVICE_CREDENTIAL */
                                                || errorCode == 15 /* ERROR_SECURITY_UPDATE_REQUIRED */) {
                                            handleBiometricUnavailableFallback(activity, resolvedTitle, resolvedSub, credentialFallbackRequestCode, onSuccess, onCancel);
                                        } else {
                                            if (onCancel != null) onCancel.run();
                                        }
                                    }
                                });
                            }
                        });
                return;
            } catch (Throwable ignored) {}
        }

        handleBiometricUnavailableFallback(activity, resolvedTitle, resolvedSub, credentialFallbackRequestCode, onSuccess, onCancel);
    }

    private static void handleBiometricUnavailableFallback(
            Activity activity,
            String title,
            String subtitle,
            int credentialFallbackRequestCode,
            Runnable onSuccess,
            Runnable onCancel) {
        if (hasCustomPin(activity)) {
            showEnterCustomPinDialog(activity, title, onSuccess, onCancel);
            return;
        }
        if (credentialFallbackRequestCode > 0
                && launchDeviceCredentialAuth(activity, credentialFallbackRequestCode, title, subtitle)) {
            return;
        }
        showCreateCustomPinDialog(activity, title,
                "System biometric prompt unavailable here. Set a Launcher PIN to continue safely.",
                onSuccess, onCancel);
    }

    public static void showEnterCustomPinDialog(
            final Activity activity,
            String title,
            final Runnable onSuccess,
            final Runnable onCancel) {
        if (activity == null || activity.isFinishing()) return;
        float d = activity.getResources().getDisplayMetrics().density;
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(Math.round(22 * d), Math.round(12 * d), Math.round(22 * d), Math.round(4 * d));

        final EditText etPin = new EditText(activity);
        etPin.setHint("Enter Launcher PIN");
        etPin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        etPin.setTransformationMethod(PasswordTransformationMethod.getInstance());
        etPin.setSingleLine(true);
        wrap.addView(etPin);

        final boolean[] resolved = {false};
        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle(title != null ? title : "Enter PIN")
                .setView(wrap)
                .setPositiveButton("Unlock", null)
                .setNegativeButton("Cancel", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        resolved[0] = true;
                        if (onCancel != null) onCancel.run();
                    }
                })
                .create();
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface dialog) {
                if (!resolved[0] && onCancel != null) onCancel.run();
            }
        });
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                String entered = etPin.getText() != null ? etPin.getText().toString() : "";
                if (verifyCustomPin(activity, entered)) {
                    resolved[0] = true;
                    dlg.dismiss();
                    if (onSuccess != null) onSuccess.run();
                } else {
                    etPin.setError("Incorrect PIN");
                    etPin.setText("");
                }
            }
        });
    }

    public static void showCreateCustomPinDialog(
            final Activity activity,
            String title,
            String message,
            final Runnable onPinSavedSuccess,
            final Runnable onCancel) {
        if (activity == null || activity.isFinishing()) return;
        float d = activity.getResources().getDisplayMetrics().density;
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(Math.round(22 * d), Math.round(10 * d), Math.round(22 * d), Math.round(4 * d));

        if (message != null && !message.isEmpty()) {
            TextView tv = new TextView(activity);
            tv.setText(message);
            tv.setPadding(0, 0, 0, Math.round(10 * d));
            wrap.addView(tv);
        }

        final EditText etPin1 = new EditText(activity);
        etPin1.setHint("New PIN (4–8 digits)");
        etPin1.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        etPin1.setTransformationMethod(PasswordTransformationMethod.getInstance());
        etPin1.setSingleLine(true);
        wrap.addView(etPin1);

        final EditText etPin2 = new EditText(activity);
        etPin2.setHint("Confirm PIN");
        etPin2.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        etPin2.setTransformationMethod(PasswordTransformationMethod.getInstance());
        etPin2.setSingleLine(true);
        wrap.addView(etPin2);

        final boolean[] resolved = {false};
        AlertDialog dlg = new AlertDialog.Builder(activity)
                .setTitle(title != null ? title : "Set Launcher PIN")
                .setView(wrap)
                .setPositiveButton("Save PIN", null)
                .setNegativeButton("Cancel", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        resolved[0] = true;
                        if (onCancel != null) onCancel.run();
                    }
                })
                .create();
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface dialog) {
                if (!resolved[0] && onCancel != null) onCancel.run();
            }
        });
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                String p1 = etPin1.getText() != null ? etPin1.getText().toString().trim() : "";
                String p2 = etPin2.getText() != null ? etPin2.getText().toString().trim() : "";
                if (p1.length() < 4 || p1.length() > 8) {
                    etPin1.setError("Enter 4–8 digits");
                    return;
                }
                if (!p1.equals(p2)) {
                    etPin2.setError("PINs do not match");
                    return;
                }
                if (setCustomPin(activity, p1)) {
                    resolved[0] = true;
                    dlg.dismiss();
                    Toast.makeText(activity, "Launcher PIN saved", Toast.LENGTH_SHORT).show();
                    if (onPinSavedSuccess != null) onPinSavedSuccess.run();
                }
            }
        });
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
