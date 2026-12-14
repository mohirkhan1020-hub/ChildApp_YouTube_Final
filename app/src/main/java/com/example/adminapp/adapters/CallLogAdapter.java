package com.example.adminapp.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.CallLogItem;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class CallLogAdapter extends RecyclerView.Adapter<CallLogAdapter.CallVH> {

    private final List<CallLogItem> callList = new ArrayList<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("hh:mm a", Locale.getDefault());

    public void setCalls(List<CallLogItem> list) {
        callList.clear();
        if (list != null) callList.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public CallVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_call_log, parent, false);
        return new CallVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull CallVH holder, int position) {
        CallLogItem call = callList.get(position);
        holder.tvContactName.setText(call.getName());
        holder.tvPhoneNumber.setText(call.getNumber());
        holder.tvCallTime.setText(timeFormat.format(new Date(call.getTimestamp())));

        long sec = call.getDurationSeconds();
        if (sec > 0) {
            holder.tvDuration.setVisibility(View.VISIBLE);
            holder.tvDuration.setText(String.format(Locale.getDefault(), "%02dm %02ds", sec / 60, sec % 60));
        } else {
            holder.tvDuration.setVisibility(View.GONE);
        }

        String type = call.getType();
        if ("BLOCKED".equals(type)) {
            holder.tvCallTypeBadge.setText("BLOCKED");
            holder.tvCallTypeBadge.setTextColor(0xFFDC2626);
        } else if ("MISSED".equals(type)) {
            holder.tvCallTypeBadge.setText("MISSED");
            holder.tvCallTypeBadge.setTextColor(0xFFD97706);
        } else if ("OUTGOING".equals(type)) {
            holder.tvCallTypeBadge.setText("OUTGOING");
            holder.tvCallTypeBadge.setTextColor(0xFF2563EB);
        } else {
            holder.tvCallTypeBadge.setText("INCOMING");
            holder.tvCallTypeBadge.setTextColor(0xFF059669);
        }
    }

    @Override
    public int getItemCount() { return callList.size(); }

    static class CallVH extends RecyclerView.ViewHolder {
        final TextView tvContactName, tvPhoneNumber, tvCallTypeBadge, tvDuration, tvCallTime;
        CallVH(@NonNull View v) {
            super(v);
            tvContactName = v.findViewById(R.id.tvContactName);
            tvPhoneNumber = v.findViewById(R.id.tvPhoneNumber);
            tvCallTypeBadge = v.findViewById(R.id.tvCallTypeBadge);
            tvDuration = v.findViewById(R.id.tvCallDuration);
            tvCallTime = v.findViewById(R.id.tvCallTime);
        }
    }
}