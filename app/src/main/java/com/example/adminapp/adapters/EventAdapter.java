package com.example.adminapp.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.EventItem;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class EventAdapter extends RecyclerView.Adapter<EventAdapter.EventVH> {

    private final List<EventItem> items = new ArrayList<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("hh:mm a", Locale.getDefault());

    public void setEvents(List<EventItem> list) {
        items.clear();
        if (list != null) items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public EventVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_event, parent, false);
        return new EventVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull EventVH holder, int position) {
        EventItem item = items.get(position);
        String cat = item.getCategory().toUpperCase(Locale.US);

        String icon = "📌";
        int badgeColor = 0xFF2563EB;
        if (cat.contains("SOS") || cat.contains("TAMPER") || cat.contains("IMAGE") || cat.contains("SOCIAL")) {
            icon = "🚨";
            badgeColor = 0xFFDC2626;
        } else if (cat.contains("GEOFENCE")) {
            icon = "📍";
            badgeColor = 0xFF059669;
        } else if (cat.contains("WEB")) {
            icon = "🛡️";
            badgeColor = 0xFFD97706;
        } else if (cat.contains("APP") || cat.contains("BLOCK")) {
            icon = "📱";
            badgeColor = 0xFF7C3AED;
        } else if (cat.contains("LIMIT")) {
            icon = "⏱️";
            badgeColor = 0xFFEA580C;
        }

        holder.tvIcon.setText(icon);
        holder.tvTitle.setText(item.getTitle());
        holder.tvDetails.setText(item.getDetails());
        holder.tvCategory.setText(cat.replace("_", " "));
        holder.tvCategory.setTextColor(badgeColor);
        holder.tvTime.setText(item.getTimestamp() > 0 ? timeFormat.format(new Date(item.getTimestamp())) : "");
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class EventVH extends RecyclerView.ViewHolder {
        final TextView tvIcon, tvTitle, tvDetails, tvCategory, tvTime;
        EventVH(@NonNull View v) {
            super(v);
            tvIcon = v.findViewById(R.id.tvEventIcon);
            tvTitle = v.findViewById(R.id.tvEventTitle);
            tvDetails = v.findViewById(R.id.tvEventDetails);
            tvCategory = v.findViewById(R.id.tvEventCategory);
            tvTime = v.findViewById(R.id.tvEventTime);
        }
    }
}
