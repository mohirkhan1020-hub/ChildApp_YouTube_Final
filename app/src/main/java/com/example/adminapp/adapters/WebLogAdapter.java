package com.example.adminapp.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.WebLog;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class WebLogAdapter extends RecyclerView.Adapter<WebLogAdapter.WebLogViewHolder> {

    private final List<WebLog> logs = new ArrayList<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("hh:mm a", Locale.getDefault());

    public void setLogs(List<WebLog> list) {
        logs.clear();
        if (list != null) logs.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public WebLogViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_web_log, parent, false);
        return new WebLogViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull WebLogViewHolder holder, int position) {
        WebLog log = logs.get(position);
        holder.tvUrl.setText(log.getUrl());
        holder.tvTime.setText(timeFormat.format(new Date(log.getTimestamp())));

        if (log.isBlocked()) {
            holder.tvStatusBadge.setText("BLOCKED");
            holder.tvStatusBadge.setTextColor(0xFFDC2626);
            holder.tvReason.setVisibility(View.VISIBLE);
            holder.tvReason.setText("Reason: " + log.getReason());
        } else {
            holder.tvStatusBadge.setText("ALLOWED");
            holder.tvStatusBadge.setTextColor(0xFF059669);
            holder.tvReason.setVisibility(View.GONE);
        }
    }

    @Override
    public int getItemCount() { return logs.size(); }

    static class WebLogViewHolder extends RecyclerView.ViewHolder {
        final TextView tvUrl, tvTime, tvStatusBadge, tvReason;
        WebLogViewHolder(@NonNull View itemView) {
            super(itemView);
            tvUrl = itemView.findViewById(R.id.tvWebUrl);
            tvTime = itemView.findViewById(R.id.tvWebTime);
            tvStatusBadge = itemView.findViewById(R.id.tvWebStatus);
            tvReason = itemView.findViewById(R.id.tvWebReason);
        }
    }
}