package com.custom.pixellauncher;

import android.content.Context;
import android.graphics.drawable.Drawable;

public class LauncherItem {
    public static final int TYPE_APP = 1;
    public static final int TYPE_FOLDER = 2;
    public static final int TYPE_SHORTCUT = 3;

    public int type;
    public AppInfo appInfo;
    public FolderInfo folderInfo;

    // Pinned app shortcut fields (TYPE_SHORTCUT)
    public String shortcutPackage;
    public String shortcutId;
    public String shortcutLabel;
    public long shortcutUserSerial;
    public Drawable shortcutIcon;

    public LauncherItem(AppInfo appInfo) {
        this.type = TYPE_APP;
        this.appInfo = appInfo;
    }

    public LauncherItem(FolderInfo folderInfo) {
        this.type = TYPE_FOLDER;
        this.folderInfo = folderInfo;
    }

    public LauncherItem(String shortcutPackage, String shortcutId, String shortcutLabel,
                        long shortcutUserSerial, Drawable shortcutIcon) {
        this.type = TYPE_SHORTCUT;
        this.shortcutPackage = shortcutPackage != null ? shortcutPackage : "";
        this.shortcutId = shortcutId != null ? shortcutId : "";
        this.shortcutLabel = shortcutLabel != null ? shortcutLabel : "";
        this.shortcutUserSerial = shortcutUserSerial;
        this.shortcutIcon = shortcutIcon;
    }

    public String getLabel() {
        if (type == TYPE_FOLDER && folderInfo != null) {
            return folderInfo.name;
        }
        if (type == TYPE_SHORTCUT) {
            return shortcutLabel != null ? shortcutLabel : "";
        }
        return appInfo != null ? appInfo.label : "";
    }

    public Drawable getIcon(Context context) {
        return getIcon(context, false);
    }

    public Drawable getIcon(Context context, boolean useThemedIcons) {
        if (type == TYPE_FOLDER && folderInfo != null) {
            return folderInfo.createIcon(context, useThemedIcons);
        }
        if (type == TYPE_SHORTCUT) {
            return shortcutIcon;
        }
        return appInfo != null ? appInfo.getDisplayIcon(useThemedIcons) : null;
    }
}
