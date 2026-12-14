package com.example.adminapp.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.SmsLogItem;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SmsLogAdapter extends RecyclerView.Adapter<SmsLogAdapter.SmsVH> {

    private final List<SmsLogItem> smsList = new ArrayList<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("hh:mm a", Locale.getDefault());

    public void setSmsList(List<SmsLogItem> list) {
        smsList.clear();
        if (list != null) smsList.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public SmsVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_sms_log, parent, false);
        return new SmsVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull SmsVH holder, int position) {
        SmsLogItem item = smsList.get(position);
        holder.tvName.setText(item.getName());
        holder.tvNumber.setText(item.getNumber());
        holder.tvBody.setText(item.getBody());
        holder.tvTime.setText(item.getTimestamp() > 0 ? timeFormat.format(new Date(item.getTimestamp())) : "");

        boolean outgoing = "OUTGOING".equalsIgnoreCase(item.getDirection());
        holder.tvDirection.setText(outgoing ? "SENT" : "RECEIVED");
        holder.tvDirection.setTextColor(outgoing ? 0xFF2563EB : 0xFF059669);
    }

    @Override
    public int getItemCount() { return smsList.size(); }

    static class SmsVH extends RecyclerView.ViewHolder {
        final TextView tvName, tvNumber, tvDirection, tvBody, tvTime;
        SmsVH(@NonNull View v) {
            super(v);
            tvName = v.findViewById(R.id.tvSmsName);
            tvNumber = v.findViewById(R.id.tvSmsNumber);
            tvDirection = v.findViewById(R.id.tvSmsDirection);
            tvBody = v.findViewById(R.id.tvSmsBody);
            tvTime = v.findViewById(R.id.tvSmsTime);
        }
    }
}
