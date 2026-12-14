package com.example.adminapp.adapters;

import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.Alert;

import java.util.ArrayList;
import java.util.List;

public class AlertAdapter extends RecyclerView.Adapter<AlertAdapter.AlertVH> {

    private final List<Alert> alerts = new ArrayList<>();

    public void setAlerts(List<Alert> list) {
        alerts.clear();
        if (list != null) alerts.addAll(list);
        notifyDataSetChanged();
    }

    public Alert getAlertAt(int position) { return alerts.get(position); }

    public void removeAt(int position) {
        if (position >= 0 && position < alerts.size()) {
            alerts.remove(position);
            notifyItemRemoved(position);
        }
    }

    @NonNull
    @Override
    public AlertVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_alert, parent, false);
        return new AlertVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull AlertVH holder, int position) {
        Alert alert = alerts.get(position);
        String type = alert.getType();

        if (type.contains("SOS") || type.contains("STOPPED") || type.contains("DISABLED")
                || type.contains("FAILED") || type.contains("GEOFENCE_EXIT") || type.contains("TAMPER")) {
            holder.tvAlertIcon.setText("🔴");
        } else if (type.contains("NEW_APP") || type.contains("LIMIT")
                || type.contains("LOW_BATTERY") || type.contains("TIME_REQUEST")) {
            holder.tvAlertIcon.setText("🟡");
        } else {
            holder.tvAlertIcon.setText("🔵");
        }

        holder.tvAlertMessage.setText(alert.getMessage());
        if (alert.getTime() > 0) {
            CharSequence rel = DateUtils.getRelativeTimeSpanString(
                    alert.getTime(), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
            holder.tvAlertTime.setText(rel);
        } else {
            holder.tvAlertTime.setText(R.string.just_now);
        }
    }

    @Override
    public int getItemCount() { return alerts.size(); }

    static class AlertVH extends RecyclerView.ViewHolder {
        final TextView tvAlertIcon, tvAlertMessage, tvAlertTime;
        AlertVH(@NonNull View itemView) {
            super(itemView);
            tvAlertIcon = itemView.findViewById(R.id.tvAlertIcon);
            tvAlertMessage = itemView.findViewById(R.id.tvAlertMessage);
            tvAlertTime = itemView.findViewById(R.id.tvAlertTime);
        }
    }
}