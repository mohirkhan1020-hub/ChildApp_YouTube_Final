package com.example.adminapp.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.UsageReport;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class UsageAdapter extends RecyclerView.Adapter<UsageAdapter.UsageVH> {

    private final List<UsageReport> items = new ArrayList<>();
    private long maxMinutes = 1L;

    public void setItems(List<UsageReport> list) {
        items.clear();
        maxMinutes = 1L;
        if (list != null) {
            items.addAll(list);
            for (UsageReport r : list) {
                if (r.getMinutes() > maxMinutes) maxMinutes = r.getMinutes();
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public UsageVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_usage_app, parent, false);
        return new UsageVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull UsageVH holder, int position) {
        UsageReport report = items.get(position);
        holder.tvUsageAppName.setText(report.getAppName());
        holder.tvUsageMinutes.setText(String.format(Locale.getDefault(), "%d min", report.getMinutes()));
        int pct = (int) ((report.getMinutes() * 100L) / maxMinutes);
        holder.progressAppUsage.setProgress(Math.max(4, pct));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class UsageVH extends RecyclerView.ViewHolder {
        final TextView tvUsageAppName, tvUsageMinutes;
        final LinearProgressIndicator progressAppUsage;

        UsageVH(@NonNull View itemView) {
            super(itemView);
            tvUsageAppName = itemView.findViewById(R.id.tvUsageAppName);
            tvUsageMinutes = itemView.findViewById(R.id.tvUsageMinutes);
            progressAppUsage = itemView.findViewById(R.id.progressAppUsage);
        }
    }
}
