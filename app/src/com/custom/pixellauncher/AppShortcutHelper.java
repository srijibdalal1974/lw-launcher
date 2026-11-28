package com.custom.pixellauncher;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Process;
import android.os.UserHandle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Queries and launches Android app shortcuts (dynamic, manifest, and pinned) via LauncherApps,
 * matching Pixel Launcher's long-press popup shortcuts and shortcut pinning.
 */
public final class AppShortcutHelper {

    public static final class ShortcutEntry {
        public final String packageName;
        public final String id;
        public final String label;
        public final UserHandle userHandle;
        public final Drawable icon;
        public final int rank;
        public final boolean isDynamic;

        ShortcutEntry(String packageName, String id, String label, UserHandle userHandle,
                      Drawable icon, int rank, boolean isDynamic) {
            this.packageName = packageName;
            this.id = id;
            this.label = label;
            this.userHandle = userHandle;
            this.icon = icon;
            this.rank = rank;
            this.isDynamic = isDynamic;
        }
    }

    private AppShortcutHelper() {}

    public static boolean hasShortcutHostPermission(Context context) {
        if (context == null) return false;
        try {
            LauncherApps la = (LauncherApps) context.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            return la != null && la.hasShortcutHostPermission();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static List<ShortcutEntry> loadAppShortcuts(Context context, String packageName, UserHandle user, int maxCount) {
        List<ShortcutEntry> result = new ArrayList<>();
        if (context == null || packageName == null || packageName.isEmpty()) return result;
        try {
            LauncherApps la = (LauncherApps) context.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (la == null || !la.hasShortcutHostPermission()) return result;

            UserHandle targetUser = (user != null) ? user : Process.myUserHandle();
            LauncherApps.ShortcutQuery query = new LauncherApps.ShortcutQuery();
            query.setPackage(packageName);
            query.setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                    | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                    | LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);

            List<ShortcutInfo> raw = la.getShortcuts(query, targetUser);
            if (raw == null || raw.isEmpty()) return result;

            List<ShortcutInfo> valid = new ArrayList<>();
            for (ShortcutInfo si : raw) {
                if (si == null || !si.isEnabled()) continue;
                CharSequence lbl = si.getShortLabel();
                if (lbl == null || lbl.length() == 0) lbl = si.getLongLabel();
                if (lbl == null || lbl.length() == 0) continue;
                valid.add(si);
            }

            Collections.sort(valid, new Comparator<ShortcutInfo>() {
                @Override
                public int compare(ShortcutInfo a, ShortcutInfo b) {
                    if (a.isDeclaredInManifest() != b.isDeclaredInManifest()) {
                        return a.isDeclaredInManifest() ? 1 : -1;
                    }
                    return Integer.compare(a.getRank(), b.getRank());
                }
            });

            int densityDpi = context.getResources().getDisplayMetrics().densityDpi;
            for (ShortcutInfo si : valid) {
                if (result.size() >= maxCount) break;
                CharSequence lbl = si.getShortLabel();
                if (lbl == null || lbl.length() == 0) lbl = si.getLongLabel();
                Drawable icon = null;
                try {
                    icon = la.getShortcutBadgedIconDrawable(si, densityDpi);
                } catch (Throwable ignored) {}
                if (icon == null) {
                    try {
                        icon = la.getShortcutIconDrawable(si, densityDpi);
                    } catch (Throwable ignored) {}
                }
                result.add(new ShortcutEntry(
                        packageName,
                        si.getId(),
                        lbl != null ? lbl.toString() : si.getId(),
                        targetUser,
                        icon,
                        si.getRank(),
                        si.isDynamic()));
            }
        } catch (SecurityException ignored) {
            // Only granted while launcher is active default home / shortcut host
        } catch (Throwable ignored) {}
        return result;
    }

    public static boolean launchShortcut(Context context, String packageName, String shortcutId,
                                         UserHandle user, android.view.View sourceView) {
        if (context == null || packageName == null || shortcutId == null) return false;
        try {
            LauncherApps la = (LauncherApps) context.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (la == null) return false;
            UserHandle targetUser = (user != null) ? user : Process.myUserHandle();
            Rect bounds = UiMotion.measureScreenBounds(sourceView);
            Bundle opts = UiMotion.buildClipRevealBundle(sourceView);
            la.startShortcut(packageName, shortcutId, bounds, opts, targetUser);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
