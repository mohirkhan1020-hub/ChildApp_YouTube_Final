package com.example.adminapp.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.ChildDevice;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class GmailAccountAdapter extends RecyclerView.Adapter<GmailAccountAdapter.GmailVH> {

    public interface OnGmailConnectListener {
        void onConnectClick(ChildDevice account);
    }

    private final List<ChildDevice> allAccounts = new ArrayList<>();
    private final List<ChildDevice> filteredAccounts = new ArrayList<>();
    private final OnGmailConnectListener listener;
    private String currentQuery = "";

    public GmailAccountAdapter(OnGmailConnectListener listener) {
        this.listener = listener;
    }

    public void setAccounts(List<ChildDevice> list) {
        allAccounts.clear();
        if (list != null) allAccounts.addAll(list);
        applyFilter(currentQuery);
    }

    public void filter(String query) {
        currentQuery = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";
        applyFilter(currentQuery);
    }

    private void applyFilter(String q) {
        filteredAccounts.clear();
        if (q.isEmpty()) {
            filteredAccounts.addAll(allAccounts);
        } else {
            for (ChildDevice d : allAccounts) {
                if (d.getChildEmail().toLowerCase(Locale.ROOT).contains(q)
                        || d.getDeviceName().toLowerCase(Locale.ROOT).contains(q)) {
                    filteredAccounts.add(d);
                }
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public GmailVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_gmail_account, parent, false);
        return new GmailVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull GmailVH holder, int position) {
        ChildDevice item = filteredAccounts.get(position);
        Context ctx = holder.itemView.getContext();

        holder.tvGmailAddress.setText(item.getChildEmail());
        String statusText = item.isOnline() ? ctx.getString(R.string.status_online) : ctx.getString(R.string.status_offline);
        holder.tvGmailDeviceInfo.setText(item.getDeviceName() + " • " + statusText);

        holder.btnConnectGmail.setText(R.string.btn_connect_gmail);
        holder.btnConnectGmail.setOnClickListener(v -> listener.onConnectClick(item));
        holder.itemView.setOnClickListener(v -> listener.onConnectClick(item));
    }

    @Override
    public int getItemCount() {
        return filteredAccounts.size();
    }

    static class GmailVH extends RecyclerView.ViewHolder {
        final TextView tvGmailAddress, tvGmailDeviceInfo;
        final MaterialButton btnConnectGmail;

        GmailVH(@NonNull View itemView) {
            super(itemView);
            tvGmailAddress = itemView.findViewById(R.id.tvGmailAddress);
            tvGmailDeviceInfo = itemView.findViewById(R.id.tvGmailDeviceInfo);
            btnConnectGmail = itemView.findViewById(R.id.btnConnectGmail);
        }
    }
}
