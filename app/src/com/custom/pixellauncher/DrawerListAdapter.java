package com.custom.pixellauncher;

import android.content.Context;
import android.database.DataSetObserver;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;

/**
 * Row adapter wrapping AppAdapter so the App Drawer renders inside a ListView with
 * full-width header (predictions + hairline divider) and full-width bottom Private Space card,
 * matching stock Pixel Launcher's unified scrolling drawer.
 */
public class DrawerListAdapter extends BaseAdapter {

    public interface OnCellInteractionListener {
        void onAppClick(View cellView, AppInfo app);
        boolean onAppLongClick(View cellView, AppInfo app);
    }

    private final Context context;
    private final AppAdapter appAdapter;
    private int numColumns = 4;
    private OnCellInteractionListener cellListener;

    public DrawerListAdapter(Context context, AppAdapter appAdapter) {
        this.context = context;
        this.appAdapter = appAdapter;
        if (this.appAdapter != null) {
            this.appAdapter.registerDataSetObserver(new DataSetObserver() {
                @Override
                public void onChanged() {
                    notifyDataSetChanged();
                }

                @Override
                public void onInvalidated() {
                    notifyDataSetInvalidated();
                }
            });
        }
    }

    public void setNumColumns(int cols) {
        int clamped = Math.max(3, Math.min(5, cols));
        if (this.numColumns != clamped) {
            this.numColumns = clamped;
            if (appAdapter != null) {
                appAdapter.setNumColumns(clamped);
            }
            notifyDataSetChanged();
        } else if (appAdapter != null) {
            appAdapter.setNumColumns(clamped);
        }
    }

    public int getNumColumns() {
        return numColumns;
    }

    public void setOnCellInteractionListener(OnCellInteractionListener listener) {
        this.cellListener = listener;
    }

    @Override
    public int getCount() {
        int total = appAdapter != null ? appAdapter.getCount() : 0;
        if (total == 0) return 0;
        return (total + numColumns - 1) / numColumns;
    }

    @Override
    public Object getItem(int rowPos) {
        return rowPos;
    }

    @Override
    public long getItemId(int rowPos) {
        return rowPos;
    }

    @Override
    public boolean areAllItemsEnabled() {
        return false;
    }

    @Override
    public boolean isEnabled(int position) {
        return false;
    }

    @Override
    public View getView(int rowPos, View convertView, ViewGroup parent) {
        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout row;
        if (convertView instanceof LinearLayout && ((LinearLayout) convertView).getChildCount() == numColumns) {
            row = (LinearLayout) convertView;
        } else {
            row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(Math.round(14 * density), Math.round(6 * density),
                    Math.round(18 * density), Math.round(10 * density));
            for (int c = 0; c < numColumns; c++) {
                View slot = appAdapter.getView(0, null, row);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                row.addView(slot, lp);
            }
        }

        int total = appAdapter != null ? appAdapter.getCount() : 0;
        int startIdx = rowPos * numColumns;
        for (int c = 0; c < numColumns; c++) {
            int appIdx = startIdx + c;
            View existingCell = row.getChildAt(c);
            if (appIdx < total) {
                View boundCell = appAdapter.getView(appIdx, existingCell, row);
                boundCell.setVisibility(View.VISIBLE);
                final AppInfo app = appAdapter.getItem(appIdx);
                boundCell.setClickable(true);
                boundCell.setFocusable(true);
                boundCell.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (cellListener != null && app != null) {
                            cellListener.onAppClick(v, app);
                        }
                    }
                });
                boundCell.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        return cellListener != null && app != null && cellListener.onAppLongClick(v, app);
                    }
                });
            } else {
                existingCell.setVisibility(View.INVISIBLE);
                existingCell.setClickable(false);
                existingCell.setLongClickable(false);
                existingCell.setOnClickListener(null);
                existingCell.setOnLongClickListener(null);
            }
        }
        return row;
    }
}
