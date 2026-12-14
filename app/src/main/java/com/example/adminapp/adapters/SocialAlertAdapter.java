package com.example.adminapp.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.SocialAlertItem;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SocialAlertAdapter extends RecyclerView.Adapter<SocialAlertAdapter.SocialVH> {

    private final List<SocialAlertItem> items = new ArrayList<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("hh:mm a", Locale.getDefault());

    public void setAlerts(List<SocialAlertItem> list) {
        items.clear();
        if (list != null) items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public SocialVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_social_alert, parent, false);
        return new SocialVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull SocialVH holder, int position) {
        SocialAlertItem item = items.get(position);
        holder.tvApp.setText(item.getApp() + " • " + item.getSource().replace("_", " "));
        holder.tvKeyword.setText("Keyword: " + item.getKeyword());
        holder.tvPartner.setText("Contact / Context: " + item.getPartner());
        holder.tvContent.setText(item.getContent());
        holder.tvTime.setText(item.getTimestamp() > 0 ? timeFormat.format(new Date(item.getTimestamp())) : "");
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class SocialVH extends RecyclerView.ViewHolder {
        final TextView tvApp, tvKeyword, tvPartner, tvContent, tvTime;
        SocialVH(@NonNull View v) {
            super(v);
            tvApp = v.findViewById(R.id.tvSocialApp);
            tvKeyword = v.findViewById(R.id.tvSocialKeyword);
            tvPartner = v.findViewById(R.id.tvSocialPartner);
            tvContent = v.findViewById(R.id.tvSocialContent);
            tvTime = v.findViewById(R.id.tvSocialTime);
        }
    }
}
