package com.example.adminapp.adapters;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.NotificationLogItem;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class NotificationLogAdapter extends RecyclerView.Adapter<NotificationLogAdapter.NotifVH> {

    private final List<NotificationLogItem> allItems = new ArrayList<>();
    private final List<NotificationLogItem> filteredItems = new ArrayList<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("hh:mm a", Locale.getDefault());
    private String currentQuery = "";

    public void setNotifications(List<NotificationLogItem> list) {
        allItems.clear();
        if (list != null) allItems.addAll(list);
        filter(currentQuery);
    }

    public void filter(String query) {
        currentQuery = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";
        filteredItems.clear();
        for (NotificationLogItem item : allItems) {
            if (TextUtils.isEmpty(currentQuery)
                    || item.getAppName().toLowerCase(Locale.ROOT).contains(currentQuery)
                    || item.getTitle().toLowerCase(Locale.ROOT).contains(currentQuery)
                    || item.getText().toLowerCase(Locale.ROOT).contains(currentQuery)) {
                filteredItems.add(item);
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public NotifVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_notification_log, parent, false);
        return new NotifVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull NotifVH holder, int position) {
        NotificationLogItem item = filteredItems.get(position);
        holder.tvApp.setText(item.getAppName());
        holder.tvTitle.setText(item.getTitle());
        holder.tvText.setText(item.getText());
        holder.tvTime.setText(item.getTimestamp() > 0 ? timeFormat.format(new Date(item.getTimestamp())) : "");
    }

    @Override
    public int getItemCount() { return filteredItems.size(); }

    static class NotifVH extends RecyclerView.ViewHolder {
        final TextView tvApp, tvTitle, tvText, tvTime;
        NotifVH(@NonNull View v) {
            super(v);
            tvApp = v.findViewById(R.id.tvNotifApp);
            tvTitle = v.findViewById(R.id.tvNotifTitle);
            tvText = v.findViewById(R.id.tvNotifText);
            tvTime = v.findViewById(R.id.tvNotifTime);
        }
    }
}
