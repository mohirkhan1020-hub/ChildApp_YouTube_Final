package com.example.adminapp.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.YoutubeLogItem;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class YoutubeLogAdapter extends RecyclerView.Adapter<YoutubeLogAdapter.YoutubeVH> {

    private final List<YoutubeLogItem> list = new ArrayList<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("hh:mm a", Locale.getDefault());

    public void setLogs(List<YoutubeLogItem> items) {
        list.clear();
        if (items != null) list.addAll(items);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public YoutubeVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_youtube_log, parent, false);
        return new YoutubeVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull YoutubeVH holder, int position) {
        YoutubeLogItem item = list.get(position);
        holder.tvTitle.setText(item.getTitle());
        holder.tvChannelOrQuery.setText(item.getChannelOrQuery());
        holder.tvTime.setText(timeFormat.format(new Date(item.getTimestamp())));

        if ("SEARCHED".equals(item.getType())) {
            holder.tvTypeBadge.setText("SEARCH");
            holder.tvTypeBadge.setTextColor(0xFF2563EB);
        } else {
            holder.tvTypeBadge.setText("WATCHED");
            holder.tvTypeBadge.setTextColor(0xFFDC2626);
        }
    }

    @Override
    public int getItemCount() { return list.size(); }

    static class YoutubeVH extends RecyclerView.ViewHolder {
        final TextView tvTitle, tvChannelOrQuery, tvTypeBadge, tvTime;
        YoutubeVH(@NonNull View v) {
            super(v);
            tvTitle = v.findViewById(R.id.tvYtTitle);
            tvChannelOrQuery = v.findViewById(R.id.tvYtChannelOrQuery);
            tvTypeBadge = v.findViewById(R.id.tvYtTypeBadge);
            tvTime = v.findViewById(R.id.tvYtTime);
        }
    }
}