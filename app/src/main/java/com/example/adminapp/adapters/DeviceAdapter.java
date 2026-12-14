package com.example.adminapp.adapters;

import android.content.Context;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.ChildDevice;

import java.util.ArrayList;
import java.util.List;

public class DeviceAdapter extends RecyclerView.Adapter<DeviceAdapter.DeviceVH> {

    public interface OnDeviceClickListener {
        void onDeviceClick(ChildDevice device);
    }

    private final List<ChildDevice> devices = new ArrayList<>();
    private final OnDeviceClickListener listener;

    public DeviceAdapter(OnDeviceClickListener listener) {
        this.listener = listener;
    }

    public void setDevices(List<ChildDevice> list) {
        devices.clear();
        if (list != null) devices.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public DeviceVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_device, parent, false);
        return new DeviceVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull DeviceVH holder, int position) {
        ChildDevice device = devices.get(position);
        Context ctx = holder.itemView.getContext();

        holder.tvDeviceName.setText(device.getDeviceName());

        if (!TextUtils.isEmpty(device.getChildEmail())) {
            holder.tvChildEmail.setVisibility(View.VISIBLE);
            holder.tvChildEmail.setText(device.getChildEmail());
        } else {
            holder.tvChildEmail.setVisibility(View.GONE);
        }

        if (device.getLastSeen() > 0) {
            CharSequence rel = DateUtils.getRelativeTimeSpanString(
                    device.getLastSeen(), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
            holder.tvLastSeen.setText(ctx.getString(R.string.last_seen_prefix, rel));
        } else {
            holder.tvLastSeen.setText(ctx.getString(R.string.last_seen_prefix, ctx.getString(R.string.never_seen)));
        }

        if (device.isOnline()) {
            holder.tvStatusBadge.setText(R.string.status_online);
            holder.tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_online);
            holder.tvStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.colorAccent));
        } else {
            holder.tvStatusBadge.setText(R.string.status_offline);
            holder.tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_offline);
            holder.tvStatusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.colorOfflineGray));
        }

        holder.itemView.setOnClickListener(v -> listener.onDeviceClick(device));
    }

    @Override
    public int getItemCount() {
        return devices.size();
    }

    static class DeviceVH extends RecyclerView.ViewHolder {
        final TextView tvDeviceName, tvChildEmail, tvLastSeen, tvStatusBadge;

        DeviceVH(@NonNull View itemView) {
            super(itemView);
            tvDeviceName = itemView.findViewById(R.id.tvDeviceName);
            tvChildEmail = itemView.findViewById(R.id.tvChildEmail);
            tvLastSeen = itemView.findViewById(R.id.tvLastSeen);
            tvStatusBadge = itemView.findViewById(R.id.tvStatusBadge);
        }
    }
}
