package com.custom.pixellauncher;

import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Process;
import android.os.UserHandle;

public class AppInfo implements Comparable<AppInfo> {
    public final String label;
    public final String packageName;
    public final String activityName;
    public Drawable icon;
    public Drawable themedIcon;
    public Drawable rawSourceIcon;
    public final int splashAccentColor;
    public final UserHandle userHandle;
    public final long userSerial;
    public final boolean isWorkProfile;
    public final boolean isPrivateProfile;
    public final boolean isSuspended;
    public int appCategory = ProfileHelper.CAT_TOOLS;

    public AppInfo(String label, String packageName, String activityName, Drawable icon) {
        this(label, packageName, activityName, icon, Color.TRANSPARENT);
    }

    public AppInfo(String label, String packageName, String activityName, Drawable icon, int splashAccentColor) {
        this(label, packageName, activityName, icon, null, splashAccentColor,
                Process.myUserHandle(), 0L, false, false, false);
    }

    public AppInfo(
            String label,
            String packageName,
            String activityName,
            Drawable icon,
            Drawable themedIcon,
            int splashAccentColor,
            UserHandle userHandle,
            long userSerial,
            boolean isWorkProfile,
            boolean isPrivateProfile,
            boolean isSuspended) {
        this.label = label != null ? label : "";
        this.packageName = packageName != null ? packageName : "";
        this.activityName = activityName != null ? activityName : "";
        this.icon = icon;
        this.themedIcon = themedIcon;
        this.splashAccentColor = splashAccentColor;
        this.userHandle = userHandle != null ? userHandle : Process.myUserHandle();
        this.userSerial = userSerial;
        this.isWorkProfile = isWorkProfile;
        this.isPrivateProfile = isPrivateProfile;
        this.isSuspended = isSuspended;
    }

    public Drawable getDisplayIcon(boolean useThemed) {
        if (useThemed && themedIcon != null) {
            return themedIcon;
        }
        return icon;
    }

    @Override
    public int compareTo(AppInfo other) {
        if (other == null) return 1;
        return this.label.compareToIgnoreCase(other.label);
    }
}
