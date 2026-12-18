package com.custom.pixellauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.Map;

/**
 * Serializes and restores complete LW Launcher workspace layouts, folders, dock,
 * and personalization preferences to/from a user-chosen JSON file via Storage Access Framework.
 */
public final class BackupRestoreHelper {

    private static final String PREFS_NAME = "PixelLauncherPrefs";

    private BackupRestoreHelper() {}

    public static boolean exportBackupToUri(Context context, Uri destinationUri) {
        if (context == null || destinationUri == null) return false;
        try {
            SharedPreferences sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            JSONObject root = new JSONObject();
            root.put("backup_version", 1);
            root.put("app_version", "6.0-beta");
            root.put("timestamp", System.currentTimeMillis());

            JSONObject prefsObj = new JSONObject();
            for (Map.Entry<String, ?> entry : sp.getAll().entrySet()) {
                Object val = entry.getValue();
                if (val instanceof String || val instanceof Integer || val instanceof Boolean
                        || val instanceof Long || val instanceof Float) {
                    prefsObj.put(entry.getKey(), val);
                }
            }
            root.put("prefs", prefsObj);

            byte[] bytes = root.toString(2).getBytes("UTF-8");
            try (OutputStream os = context.getContentResolver().openOutputStream(destinationUri)) {
                if (os == null) return false;
                os.write(bytes);
                os.flush();
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean importBackupFromUri(Context context, Uri sourceUri) {
        if (context == null || sourceUri == null) return false;
        try (InputStream is = context.getContentResolver().openInputStream(sourceUri)) {
            if (is == null) return false;
            BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
            JSONObject root = new JSONObject(sb.toString());
            JSONObject prefsObj = root.optJSONObject("prefs");
            if (prefsObj == null) return false;

            SharedPreferences.Editor ed = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit();
            JSONArray names = prefsObj.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    String k = names.optString(i);
                    if (k == null || k.isEmpty()) continue;
                    // Never overwrite bound OS widget IDs since IDs are host/session-scoped
                    if ("page_widgets_json".equals(k)) continue;
                    Object v = prefsObj.opt(k);
                    if (v instanceof Boolean) ed.putBoolean(k, (Boolean) v);
                    else if (v instanceof Integer) ed.putInt(k, (Integer) v);
                    else if (v instanceof Long) ed.putLong(k, (Long) v);
                    else if (v instanceof Double) ed.putFloat(k, ((Double) v).floatValue());
                    else if (v instanceof String) ed.putString(k, (String) v);
                }
            }
            ed.apply();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
