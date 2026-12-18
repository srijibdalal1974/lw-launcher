package com.custom.pixellauncher;

import android.content.Context;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Filter;
import android.widget.Filterable;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AppAdapter extends BaseAdapter implements Filterable {
    private final Context context;
    private final List<AppInfo> originalList;
    private List<AppInfo> filteredList;
    private final LayoutInflater inflater;
    private int iconSizeDp;
    private float textSizeSp;
    private int numColumns = 4;
    private final boolean customSizePinned;
    private String highlightedLetter = null;
    private boolean showNotificationDots = true;
    private boolean useThemedIcons = false;
    private float iconScale = 1.0f;
    private float labelScale = 1.0f;
    private boolean showLabels = true;
    private boolean twoLineLabels = false;
    private ColorMatrixColorFilter suspendedFilter;

    public void setLabelScale(float scale) {
        float clamped = Math.max(0.8f, Math.min(1.25f, scale));
        if (Math.abs(this.labelScale - clamped) > 0.01f) {
            this.labelScale = clamped;
            notifyDataSetChanged();
        }
    }

    public void setShowLabels(boolean show) {
        if (this.showLabels != show) {
            this.showLabels = show;
            notifyDataSetChanged();
        }
    }

    public void setTwoLineLabels(boolean twoLines) {
        if (this.twoLineLabels != twoLines) {
            this.twoLineLabels = twoLines;
            notifyDataSetChanged();
        }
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

    public void setNumColumns(int cols) {
        int clamped = Math.max(3, Math.min(5, cols));
        this.numColumns = clamped;
        if (!customSizePinned) {
            int targetDp = clamped <= 3 ? 66 : (clamped == 4 ? 60 : 54);
            float targetSp = clamped <= 3 ? 13.5f : (clamped == 4 ? 13.0f : 12.0f);
            if (this.iconSizeDp != targetDp || Math.abs(this.textSizeSp - targetSp) > 0.05f) {
                this.iconSizeDp = targetDp;
                this.textSizeSp = targetSp;
                notifyDataSetChanged();
            }
        }
    }

    public void setIconScale(float scale) {
        float clamped = Math.max(0.70f, Math.min(1.35f, scale));
        if (Math.abs(this.iconScale - clamped) > 0.01f) {
            this.iconScale = clamped;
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

    public AppAdapter(Context context, List<AppInfo> apps) {
        this(context, apps, 60, 13.0f, false);
    }

    public AppAdapter(Context context, List<AppInfo> apps, int iconSizeDp, float textSizeSp) {
        this(context, apps, iconSizeDp, textSizeSp, true);
    }

    private AppAdapter(Context context, List<AppInfo> apps, int iconSizeDp, float textSizeSp, boolean customSizePinned) {
        this.context = context;
        this.originalList = new ArrayList<>(apps);
        this.filteredList = new ArrayList<>(apps);
        this.inflater = LayoutInflater.from(context);
        this.iconSizeDp = iconSizeDp;
        this.textSizeSp = textSizeSp;
        this.customSizePinned = customSizePinned;
    }

    public void updateList(List<AppInfo> apps) {
        originalList.clear();
        originalList.addAll(apps);
        filteredList.clear();
        filteredList.addAll(apps);
        notifyDataSetChanged();
    }

    public static String getSectionLetter(AppInfo app) {
        if (app == null || app.label == null || app.label.isEmpty()) {
            return "#";
        }
        char c = Character.toUpperCase(app.label.charAt(0));
        return Character.isLetterOrDigit(c) ? String.valueOf(c) : "#";
    }

    public void setHighlightedLetter(AbsListView gv, String letter) {
        String normalized = (letter != null && !letter.isEmpty()) ? letter.toUpperCase(Locale.getDefault()) : null;
        if (normalized == null ? highlightedLetter == null : normalized.equals(highlightedLetter)) {
            return;
        }
        highlightedLetter = normalized;
        if (gv == null) return;

        int first = gv.getFirstVisiblePosition();
        int childCount = gv.getChildCount();
        int headerCount = (gv instanceof ListView) ? ((ListView) gv).getHeaderViewsCount() : 0;
        boolean isNight = LauncherTheme.isNightMode(context);
        for (int i = 0; i < childCount; i++) {
            View child = gv.getChildAt(i);
            Object tag = child != null ? child.getTag() : null;
            if (tag instanceof ViewHolder) {
                AppInfo app = getItem(first + i);
                applyHighlightState(child, (ViewHolder) tag, app, isNight);
            } else if (child instanceof ViewGroup && (gv instanceof ListView)) {
                ViewGroup row = (ViewGroup) child;
                int rowIdx = (first + i) - headerCount;
                int cols = row.getChildCount();
                if (rowIdx >= 0 && cols > 0) {
                    for (int c = 0; c < cols; c++) {
                        View cell = row.getChildAt(c);
                        Object cTag = cell != null ? cell.getTag() : null;
                        if (cTag instanceof ViewHolder) {
                            AppInfo app = getItem(rowIdx * cols + c);
                            applyHighlightState(cell, (ViewHolder) cTag, app, isNight);
                        }
                    }
                }
            }
        }
    }

    private void applyHighlightState(View itemView, ViewHolder holder, AppInfo app, boolean isNight) {
        holder.tvLabel.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
        if (highlightedLetter == null || app == null) {
            itemView.setAlpha(1.0f);
            itemView.setBackgroundResource(R.drawable.popup_item_bg);
            holder.ivIcon.setScaleX(1.0f);
            holder.ivIcon.setScaleY(1.0f);
            holder.tvLabel.setTextColor(LauncherTheme.textPrimary(isNight));
            holder.tvLabel.setTypeface(LauncherTheme.resolveSystemTypeface(context, false, false, false));
            return;
        }

        boolean matches = highlightedLetter.equals(getSectionLetter(app));
        if (matches) {
            float density = context.getResources().getDisplayMetrics().density;
            int accent = LauncherTheme.accentPrimary(context, isNight);
            int accentBg = LauncherTheme.accentContainer(context, isNight);
            int fill = Color.argb(isNight ? 0x6E : 0xB8, Color.red(accentBg), Color.green(accentBg), Color.blue(accentBg));
            int stroke = Color.argb(isNight ? 0xB0 : 0x99, Color.red(accent), Color.green(accent), Color.blue(accent));
            Drawable cardBg = LauncherTheme.makeRoundedRectDrawable(fill, stroke, 20f * density, 1.2f * density);
            itemView.setBackground(cardBg);
            itemView.setAlpha(1.0f);
            holder.ivIcon.setScaleX(1.07f);
            holder.ivIcon.setScaleY(1.07f);
            holder.tvLabel.setTextColor(LauncherTheme.onAccentContainer(context, isNight));
            holder.tvLabel.setTypeface(LauncherTheme.resolveSystemTypeface(context, true, true, false));
        } else {
            itemView.setBackgroundResource(R.drawable.popup_item_bg);
            itemView.setAlpha(0.36f);
            holder.ivIcon.setScaleX(0.95f);
            holder.ivIcon.setScaleY(0.95f);
            holder.tvLabel.setTextColor(LauncherTheme.textSecondary(isNight));
            holder.tvLabel.setTypeface(LauncherTheme.resolveSystemTypeface(context, false, false, false));
        }
    }

    @Override
    public int getCount() {
        return filteredList.size();
    }

    @Override
    public AppInfo getItem(int position) {
        if (position >= 0 && position < filteredList.size()) {
            return filteredList.get(position);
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

        float density = context.getResources().getDisplayMetrics().density;
        int iconSizePx = Math.round(iconSizeDp * iconScale * density);
        View sizeTarget = holder.flIconContainer != null ? holder.flIconContainer : holder.ivIcon;
        ViewGroup.LayoutParams iconLp = sizeTarget.getLayoutParams();
        if (iconLp != null && (iconLp.width != iconSizePx || iconLp.height != iconSizePx)) {
            iconLp.width = iconSizePx;
            iconLp.height = iconSizePx;
            sizeTarget.setLayoutParams(iconLp);
        }
        int vPad = customSizePinned ? (iconSizeDp >= 54 ? Math.round(4 * density) : 0) : Math.round(2 * density);
        int hPad = customSizePinned ? vPad : Math.round(2 * density);
        if (convertView.getPaddingLeft() != hPad || convertView.getPaddingTop() != vPad) {
            convertView.setPadding(hPad, vPad, hPad, vPad);
        }
        holder.tvLabel.setTypeface(LauncherTheme.resolveSystemTypeface(context, false, false, false));
        holder.tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp * labelScale);
        holder.tvLabel.setVisibility(showLabels ? View.VISIBLE : View.GONE);
        holder.tvLabel.setMaxLines(twoLineLabels ? 2 : 1);
        holder.tvLabel.setSingleLine(!twoLineLabels);
        boolean isNight = LauncherTheme.isNightMode(context);
        LauncherTheme.applyAdaptiveLabelContrast(context, holder.tvLabel, LauncherTheme.isLiquidGlass(context), isNight);

        AppInfo app = getItem(position);
        if (app != null) {
            holder.tvLabel.setText(app.label);
            Drawable displayIcon = app.getDisplayIcon(useThemedIcons);
            if (displayIcon != null) {
                holder.ivIcon.setImageDrawable(displayIcon);
            }
            boolean mutedByFocus = !app.isSuspended && FocusModeHelper.isAppDistractingInActiveMode(context, app);
            holder.ivIcon.setColorFilter((app.isSuspended || mutedByFocus) ? getSuspendedFilter() : null);
            holder.ivIcon.setAlpha(app.isSuspended ? 0.55f : (mutedByFocus ? 0.38f : 1.0f));
            holder.tvLabel.setAlpha(mutedByFocus ? 0.52f : 1.0f);
            if (holder.vDot != null) {
                int count = (showNotificationDots && PixelNotificationListener.isConnected())
                        ? PixelNotificationListener.getNotificationCount(context, app.packageName, app.userHandle)
                        : 0;
                if (count > 0) {
                    GradientDrawable d = new GradientDrawable();
                    d.setShape(GradientDrawable.OVAL);
                    d.setColor(LauncherTheme.notificationDotColor(context, isNight));
                    d.setStroke(Math.max(1, Math.round(1.5f * density)), isNight ? 0xDD181A1C : 0xEEF0F4FA);
                    holder.vDot.setBackground(d);
                    holder.vDot.setVisibility(View.VISIBLE);
                } else {
                    holder.vDot.setVisibility(View.GONE);
                }
            }
            LauncherTheme.syncAppLockBadge(context, holder.flIconContainer, app.packageName, app.activityName);
            UiMotion.attachIconTouchSpring(convertView, sizeTarget);
        } else {
            if (holder.vDot != null) holder.vDot.setVisibility(View.GONE);
            UiMotion.attachIconTouchSpring(convertView, null);
        }
        applyHighlightState(convertView, holder, app, LauncherTheme.isNightMode(context));

        return convertView;
    }

    static class ViewHolder {
        View flIconContainer;
        ImageView ivIcon;
        View vDot;
        TextView tvLabel;
    }

    public static List<AppInfo> rankMatches(List<AppInfo> source, CharSequence constraint) {
        if (source == null || source.isEmpty()) return new ArrayList<>();
        if (constraint == null) return new ArrayList<>(source);
        String query = constraint.toString().toLowerCase(Locale.getDefault()).trim();
        if (query.isEmpty()) return new ArrayList<>(source);

        List<AppInfo> prefixMatches = new ArrayList<>();
        List<AppInfo> wordMatches = new ArrayList<>();
        List<AppInfo> acronymMatches = new ArrayList<>();
        List<AppInfo> containsMatches = new ArrayList<>();

        for (AppInfo app : source) {
            if (app == null || app.label == null) continue;
            String lower = app.label.toLowerCase(Locale.getDefault());
            if (lower.startsWith(query)) {
                prefixMatches.add(app);
            } else if (matchesWordStart(lower, query)) {
                wordMatches.add(app);
            } else if (query.length() >= 2 && matchesAcronym(lower, query)) {
                acronymMatches.add(app);
            } else if (lower.contains(query)) {
                containsMatches.add(app);
            }
        }

        List<AppInfo> combined = new ArrayList<>(
                prefixMatches.size() + wordMatches.size() + acronymMatches.size() + containsMatches.size());
        combined.addAll(prefixMatches);
        combined.addAll(wordMatches);
        combined.addAll(acronymMatches);
        combined.addAll(containsMatches);
        return combined;
    }

    private static boolean matchesWordStart(String labelLower, String query) {
        String[] parts = labelLower.split("[\\s\\-_:\\.]+");
        for (String p : parts) {
            if (p.startsWith(query)) return true;
        }
        return false;
    }

    private static boolean matchesAcronym(String labelLower, String query) {
        String[] parts = labelLower.split("[\\s\\-_:\\.]+");
        StringBuilder initials = new StringBuilder();
        for (String p : parts) {
            if (!p.isEmpty()) initials.append(p.charAt(0));
        }
        if (initials.toString().startsWith(query)) return true;
        // Also match camelCase / packed chars sequentially within query
        int qi = 0;
        for (int i = 0; i < labelLower.length() && qi < query.length(); i++) {
            if (labelLower.charAt(i) == query.charAt(qi)) {
                qi++;
            }
        }
        return qi == query.length() && parts.length >= 2;
    }

    public void filterSync(CharSequence constraint) {
        filteredList = rankMatches(originalList, constraint);
        notifyDataSetChanged();
    }

    @Override
    public Filter getFilter() {
        return new Filter() {
            @Override
            protected FilterResults performFiltering(CharSequence constraint) {
                FilterResults results = new FilterResults();
                List<AppInfo> matched = rankMatches(originalList, constraint);
                results.values = matched;
                results.count = matched.size();
                return results;
            }

            @SuppressWarnings("unchecked")
            @Override
            protected void publishResults(CharSequence constraint, FilterResults results) {
                if (results.values != null) {
                    filteredList = (List<AppInfo>) results.values;
                    notifyDataSetChanged();
                }
            }
        };
    }
}
