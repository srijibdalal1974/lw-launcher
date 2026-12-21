package com.custom.pixellauncher;

import android.content.Context;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.List;

public class HomeItemAdapter extends BaseAdapter {
    private final Context context;
    private final List<LauncherItem> items;
    private final LayoutInflater inflater;
    private int cellHeight = 0;
    private int gridColumns = 4;
    private int gridRows = 5;
    private boolean showNotificationDots = true;
    private boolean useThemedIcons = false;
    private float iconScale = 1.0f;
    private float labelScale = 1.0f;
    private boolean hideLabels = false;
    private boolean twoLineLabels = false;
    private boolean iconShadow = true;
    private ColorMatrixColorFilter suspendedFilter;

    public HomeItemAdapter(Context context, List<LauncherItem> items) {
        this(context, items, 0);
    }

    public HomeItemAdapter(Context context, List<LauncherItem> items, int cellHeight) {
        this.context = context;
        this.items = items;
        this.inflater = LayoutInflater.from(context);
        this.cellHeight = cellHeight;
    }

    public void setShowNotificationDots(boolean show) {
        if (this.showNotificationDots != show) {
            this.showNotificationDots = show;
            notifyDataSetChanged();
        }
    }

    public void setUseThemedIcons(boolean useThemed) {
        if (this.useThemedIcons != useThemed) {
            this.useThemedIcons = useThemed;
            notifyDataSetChanged();
        }
    }

    public void setIconScale(float scale) {
        float clamped = Math.max(0.70f, Math.min(1.30f, scale));
        if (Math.abs(this.iconScale - clamped) > 0.01f) {
            this.iconScale = clamped;
            notifyDataSetChanged();
        }
    }

    public static int computeHomeIconSizePx(
            Context context, int gridColumns, int cellHeight, boolean hideLabels, float iconScale) {
        float density = context.getResources().getDisplayMetrics().density;
        int iconSize;
        if (gridColumns <= 3) {
            iconSize = Math.round(66 * density);
        } else if (gridColumns == 4) {
            iconSize = Math.round(60 * density);
        } else if (gridColumns == 5) {
            iconSize = Math.round(54 * density);
        } else {
            iconSize = Math.round(36 * density);
        }
        if (cellHeight > 0 && gridColumns <= 5) {
            int maxIcon = Math.round(cellHeight * (hideLabels ? 0.78f : 0.66f));
            if (maxIcon > 0 && iconSize > maxIcon) {
                iconSize = maxIcon;
            }
        }
        float clampedScale = Math.max(0.70f, Math.min(1.30f, iconScale));
        iconSize = Math.max(Math.round(24 * density), Math.round(iconSize * clampedScale));
        if (cellHeight > 0 && iconSize > cellHeight - Math.round(4 * density)) {
            iconSize = Math.max(Math.round(24 * density), cellHeight - Math.round(4 * density));
        }
        return iconSize;
    }

    public void setHideLabels(boolean hide) {
        if (this.hideLabels != hide) {
            this.hideLabels = hide;
            notifyDataSetChanged();
        }
    }

    public void setLabelScale(float scale) {
        float clamped = Math.max(0.8f, Math.min(1.25f, scale));
        if (Math.abs(this.labelScale - clamped) > 0.01f) {
            this.labelScale = clamped;
            notifyDataSetChanged();
        }
    }

    public void setTwoLineLabels(boolean twoLines) {
        if (this.twoLineLabels != twoLines) {
            this.twoLineLabels = twoLines;
            notifyDataSetChanged();
        }
    }

    public void setIconShadow(boolean shadow) {
        if (this.iconShadow != shadow) {
            this.iconShadow = shadow;
            notifyDataSetChanged();
        }
    }

    private ColorMatrixColorFilter getSuspendedFilter() {
        if (suspendedFilter == null) {
            ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(0f);
            suspendedFilter = new ColorMatrixColorFilter(cm);
        }
        return suspendedFilter;
    }

    public void setCellHeight(int cellHeight) {
        if (this.cellHeight != cellHeight && cellHeight > 0) {
            this.cellHeight = cellHeight;
            notifyDataSetChanged();
        }
    }

    public void setGridDensity(int cols, int rows) {
        this.gridColumns = cols;
        this.gridRows = rows;
        notifyDataSetChanged();
    }

    public void updateList(List<LauncherItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public LauncherItem getItem(int position) {
        if (position >= 0 && position < items.size()) {
            return items.get(position);
        }
        return null;
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_app_grid, parent, false);
            holder = new ViewHolder();
            holder.flIconContainer = convertView.findViewById(R.id.fl_icon_container);
            holder.ivIcon = convertView.findViewById(R.id.iv_app_icon);
            holder.vDot = convertView.findViewById(R.id.v_notification_dot);
            holder.tvLabel = convertView.findViewById(R.id.tv_app_label);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        if (cellHeight > 0) {
            ViewGroup.LayoutParams lp = convertView.getLayoutParams();
            if (lp == null) {
                lp = new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, cellHeight);
                convertView.setLayoutParams(lp);
            } else if (lp.height != cellHeight) {
                lp.height = cellHeight;
                convertView.setLayoutParams(lp);
            }
        }

        float density = context.getResources().getDisplayMetrics().density;
        float textSize;
        if (gridColumns <= 3) {
            textSize = 13f;
        } else if (gridColumns == 4) {
            textSize = 12.5f;
        } else if (gridColumns == 5) {
            textSize = 11.5f;
        } else {
            textSize = 8.5f;
        }
        int iconSize = computeHomeIconSizePx(context, gridColumns, cellHeight, hideLabels, iconScale);

        View sizeTarget = holder.flIconContainer != null ? holder.flIconContainer : holder.ivIcon;
        ViewGroup.LayoutParams iconLp = sizeTarget.getLayoutParams();
        if (iconLp != null && (iconLp.width != iconSize || iconLp.height != iconSize)) {
            iconLp.width = iconSize;
            iconLp.height = iconSize;
            sizeTarget.setLayoutParams(iconLp);
        }
        holder.tvLabel.setTypeface(LauncherTheme.resolveSystemTypeface(context, false, false, false));
        holder.tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize * labelScale);
        holder.tvLabel.setMaxLines((twoLineLabels && gridColumns <= 5) ? 2 : 1);
        holder.tvLabel.setSingleLine(!twoLineLabels || gridColumns > 5);
        boolean isNight = LauncherTheme.isNightMode(context);
        LauncherTheme.applyAdaptiveLabelContrast(context, holder.tvLabel, iconShadow, isNight);
        sizeTarget.setElevation((iconShadow && LauncherTheme.getActiveSurfaceStyle(context) == LauncherTheme.SURFACE_PIXEL_CLEAN) ? 2f * density : 0f);

        LauncherItem item = getItem(position);
        convertView.animate().cancel();
        convertView.setVisibility(View.VISIBLE);
        convertView.setAlpha(1.0f);
        convertView.setScaleX(1.0f);
        convertView.setScaleY(1.0f);
        convertView.setTranslationX(0f);
        convertView.setTranslationY(0f);
        convertView.setBackground(null);
        // Prevent recycled GridView cells from staying stuck at the 0.90f press-down spring scale.
        UiMotion.resetIconScaleImmediate(sizeTarget);
        if (holder.ivIcon != sizeTarget) {
            UiMotion.resetIconScaleImmediate(holder.ivIcon);
        }
        if (item != null) {
            holder.tvLabel.setVisibility(hideLabels ? View.GONE : View.VISIBLE);
            if (holder.flIconContainer != null) holder.flIconContainer.setVisibility(View.VISIBLE);
            holder.ivIcon.setVisibility(View.VISIBLE);
            holder.tvLabel.setText(item.getLabel());
            holder.ivIcon.setImageDrawable(item.getIcon(context, useThemedIcons));
            boolean paused = (item.type == LauncherItem.TYPE_APP && item.appInfo != null && item.appInfo.isSuspended);
            holder.ivIcon.setColorFilter(paused ? getSuspendedFilter() : null);
            holder.ivIcon.setAlpha(paused ? 0.55f : 1.0f);
            bindNotificationDot(holder.vDot, item, density);
            String lockPkg = item.type == LauncherItem.TYPE_APP && item.appInfo != null
                    ? item.appInfo.packageName
                    : (item.type == LauncherItem.TYPE_SHORTCUT ? item.shortcutPackage : "");
            String lockAct = item.type == LauncherItem.TYPE_APP && item.appInfo != null ? item.appInfo.activityName : "";
            LauncherTheme.syncAppLockBadge(context, holder.flIconContainer, lockPkg, lockAct);
            UiMotion.attachIconTouchSpring(convertView, sizeTarget);
        } else {
            holder.tvLabel.setVisibility(View.INVISIBLE);
            if (holder.flIconContainer != null) holder.flIconContainer.setVisibility(View.INVISIBLE);
            holder.ivIcon.setVisibility(View.INVISIBLE);
            holder.ivIcon.clearColorFilter();
            holder.ivIcon.setAlpha(1.0f);
            if (holder.vDot != null) holder.vDot.setVisibility(View.GONE);
            LauncherTheme.syncAppLockBadge(context, holder.flIconContainer, "", "");
            sizeTarget.setScaleX(1.0f);
            sizeTarget.setScaleY(1.0f);
            UiMotion.attachIconTouchSpring(convertView, null);
        }

        return convertView;
    }

    private void bindNotificationDot(View dot, LauncherItem item, float density) {
        if (dot == null) return;
        int notifCount = 0;
        if (showNotificationDots && PixelNotificationListener.isConnected()) {
            if (item.type == LauncherItem.TYPE_APP && item.appInfo != null) {
                notifCount = PixelNotificationListener.getNotificationCount(
                        context, item.appInfo.packageName, item.appInfo.userHandle);
            } else if (item.type == LauncherItem.TYPE_FOLDER && item.folderInfo != null) {
                for (AppInfo child : item.folderInfo.apps) {
                    notifCount += PixelNotificationListener.getNotificationCount(
                            context, child.packageName, child.userHandle);
                }
            } else if (item.type == LauncherItem.TYPE_SHORTCUT && item.shortcutPackage != null) {
                notifCount = PixelNotificationListener.getNotificationCount(context, item.shortcutPackage, null);
            }
        }
        if (notifCount > 0) {
            boolean isNight = LauncherTheme.isNightMode(context);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(LauncherTheme.notificationDotColor(context, isNight));
            d.setStroke(Math.max(1, Math.round(1.5f * density)), isNight ? 0xDD111316 : 0xEEFFFFFF);
            dot.setBackground(d);
            dot.setVisibility(View.VISIBLE);
        } else {
            dot.setVisibility(View.GONE);
        }
    }

    static class ViewHolder {
        View flIconContainer;
        ImageView ivIcon;
        View vDot;
        TextView tvLabel;
    }
}
