package com.example.adminapp.adapters;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.models.ChatThread;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ChatInboxAdapter extends RecyclerView.Adapter<ChatInboxAdapter.ThreadVH> {

    public interface OnThreadClickListener {
        void onThreadClick(ChatThread thread);
    }

    private final List<ChatThread> threads = new ArrayList<>();
    private final OnThreadClickListener listener;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("hh:mm a", Locale.getDefault());

    public ChatInboxAdapter(OnThreadClickListener listener) {
        this.listener = listener;
    }

    public void setThreads(List<ChatThread> list) {
        threads.clear();
        if (list != null) threads.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ThreadVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_chat_thread, parent, false);
        return new ThreadVH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ThreadVH holder, int position) {
        ChatThread thread = threads.get(position);
        String name = thread.getChatPartner();

        holder.tvInitial.setText(!TextUtils.isEmpty(name) ? name.substring(0, 1).toUpperCase(Locale.US) : "C");
        holder.tvPartner.setText(name);
        holder.tvApp.setText(thread.getApp());
        holder.tvLastMsg.setText(thread.isHasDeleted() ? "⚠️ [Deleted msg] " + thread.getLastMessage() : thread.getLastMessage());
        holder.tvTime.setText(timeFormat.format(new Date(thread.getLastTimestamp())));
        holder.tvCount.setText(String.valueOf(thread.getMessageCount()));

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onThreadClick(thread);
        });
    }

    @Override
    public int getItemCount() {
        return threads.size();
    }

    static class ThreadVH extends RecyclerView.ViewHolder {
        final TextView tvInitial, tvPartner, tvApp, tvLastMsg, tvTime, tvCount;

        ThreadVH(@NonNull View v) {
            super(v);
            tvInitial = v.findViewById(R.id.tvThreadInitial);
            tvPartner = v.findViewById(R.id.tvThreadPartner);
            tvApp = v.findViewById(R.id.tvThreadApp);
            tvLastMsg = v.findViewById(R.id.tvThreadLastMsg);
            tvTime = v.findViewById(R.id.tvThreadTime);
            tvCount = v.findViewById(R.id.tvThreadCount);
        }
    }
}
