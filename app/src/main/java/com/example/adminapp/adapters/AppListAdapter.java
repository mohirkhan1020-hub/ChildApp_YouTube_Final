package com.example.adminapp.adapters;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.AppInfo;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AppListAdapter extends RecyclerView.Adapter<AppListAdapter.AppVH> {

    public interface OnAppOptionsClickListener {
        void onAppClick(AppInfo app, int position);
    }

    private final List<AppInfo> allApps = new ArrayList<>();
    private final List<AppInfo> filteredApps = new ArrayList<>();
    private String currentQuery = "";
    private OnAppOptionsClickListener optionsListener;

    public void setOnAppOptionsClickListener(OnAppOptionsClickListener listener) {
        this.optionsListener = listener;
    }

    public void setApps(List<AppInfo> apps) {
        allApps.clear();
        if (apps != null) allApps.addAll(apps);
        filter(currentQuery);
    }

    public List<AppInfo> getAllApps() {
        return new ArrayList<>(allApps);
    }

    public void filter(String query) {
        currentQuery = query != null ? query.trim().toLowerCase(Locale.US) : "";
        filteredApps.clear();
        for (AppInfo app : allApps) {
            if (TextUtils.isEmpty(currentQuery)
                    || app.getAppName().toLowerCase(Locale.US).contains(currentQuery)
                    || app.getPackageName().toLowerCase(Locale.US).contains(currentQuery)) {
                filteredApps.add(app);
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public AppVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_app_control, parent, false);
        return new AppVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull AppVH holder, int position) {
        AppInfo app = filteredApps.get(position);
        Context ctx = holder.itemView.getContext();

        String name = app.getAppName();
        holder.tvAppInitial.setText(!TextUtils.isEmpty(name) ? name.substring(0, 1).toUpperCase(Locale.US) : "A");
        holder.tvAppName.setText(name);
        holder.tvPackageName.setText(app.getPackageName());

        // Per-App Limit ও Study Reward মেটা টেক্সট
        StringBuilder meta = new StringBuilder();
        if (app.getDailyLimitMin() > 0) {
            meta.append("⏱ ").append(app.getDailyLimitMin()).append(" min/day");
        }
        if (app.isStudyApp()) {
            if (meta.length() > 0) meta.append("   ");
            meta.append("⭐ Study Bonus");
        }
        if (meta.length() > 0) {
            holder.tvAppMeta.setVisibility(View.VISIBLE);
            holder.tvAppMeta.setText(meta.toString());
        } else {
            holder.tvAppMeta.setVisibility(View.GONE);
        }

        holder.switchBlock.setOnCheckedChangeListener(null);
        holder.switchBlock.setChecked(app.isBlocked());
        applyCardHighlight(holder.cardAppItem, ctx, app.isBlocked());

        holder.switchBlock.setOnCheckedChangeListener((buttonView, isChecked) -> {
            app.setBlocked(isChecked);
            applyCardHighlight(holder.cardAppItem, ctx, isChecked);
        });

        holder.cardAppItem.setOnClickListener(v -> {
            if (optionsListener != null) {
                optionsListener.onAppClick(app, holder.getBindingAdapterPosition());
            }
        });
    }

    private void applyCardHighlight(MaterialCardView card, Context ctx, boolean blocked) {
        card.setCardBackgroundColor(ContextCompat.getColor(
                ctx, blocked ? R.color.colorWarningBg : R.color.colorSurface));
    }

    @Override
    public int getItemCount() { return filteredApps.size(); }

    static class AppVH extends RecyclerView.ViewHolder {
        final MaterialCardView cardAppItem;
        final TextView tvAppInitial, tvAppName, tvPackageName, tvAppMeta;
        final SwitchMaterial switchBlock;

        AppVH(@NonNull View itemView) {
            super(itemView);
            cardAppItem = itemView.findViewById(R.id.cardAppItem);
            tvAppInitial = itemView.findViewById(R.id.tvAppInitial);
            tvAppName = itemView.findViewById(R.id.tvAppName);
            tvPackageName = itemView.findViewById(R.id.tvPackageName);
            tvAppMeta = itemView.findViewById(R.id.tvAppMeta);
            switchBlock = itemView.findViewById(R.id.switchBlock);
        }
    }
}