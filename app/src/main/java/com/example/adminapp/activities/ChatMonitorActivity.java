package com.example.adminapp.activities;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.ChatInboxAdapter;
import com.example.adminapp.models.ChatMessage;
import com.example.adminapp.models.ChatThread;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ChatMonitorActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";

    private String deviceId = "";
    private String selectedDate = "";
    private String selectedAppFilter = "ALL";

    private TextView tvSelectedDate, tvNoChats;
    private ProgressBar progressChat;
    private ChatInboxAdapter inboxAdapter;

    private final List<ChatMessage> allMessagesForDate = new ArrayList<>();
    private DatabaseReference chatRef;
    private ValueEventListener chatListener;
    private final Calendar calendar = Calendar.getInstance();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_monitor);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        if (deviceId == null) deviceId = "";

        MaterialToolbar toolbar = findViewById(R.id.toolbarChat);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        tvSelectedDate = findViewById(R.id.tvSelectedDate);
        tvNoChats = findViewById(R.id.tvNoChats);
        progressChat = findViewById(R.id.progressChat);
        MaterialButton btnPickDate = findViewById(R.id.btnPickDate);
        ChipGroup chipGroupApps = findViewById(R.id.chipGroupApps);
        RecyclerView recyclerThreads = findViewById(R.id.recyclerChatThreads);

        inboxAdapter = new ChatInboxAdapter(thread -> {
            Intent intent = new Intent(ChatMonitorActivity.this, ChatDetailActivity.class);
            intent.putExtra(ChatDetailActivity.EXTRA_DEVICE_ID, deviceId);
            intent.putExtra(ChatDetailActivity.EXTRA_DATE, selectedDate);
            intent.putExtra(ChatDetailActivity.EXTRA_PARTNER, thread.getChatPartner());
            intent.putExtra(ChatDetailActivity.EXTRA_APP, thread.getApp());
            startActivity(intent);
        });

        recyclerThreads.setLayoutManager(new LinearLayoutManager(this));
        recyclerThreads.setAdapter(inboxAdapter);

        selectedDate = dateFormat.format(new Date());
        tvSelectedDate.setText("Date: " + selectedDate);
        btnPickDate.setOnClickListener(v -> showDatePicker());

        chipGroupApps.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.chipWhatsApp) selectedAppFilter = "WhatsApp";
            else if (checkedId == R.id.chipMessenger) selectedAppFilter = "Messenger";
            else if (checkedId == R.id.chipTelegram) selectedAppFilter = "Telegram";
            else if (checkedId == R.id.chipSMS) selectedAppFilter = "SMS";
            else selectedAppFilter = "ALL";
            buildAndDisplayThreads();
        });

        loadChatsForDate(selectedDate);
    }

    private void showDatePicker() {
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            calendar.set(year, month, dayOfMonth);
            selectedDate = dateFormat.format(calendar.getTime());
            tvSelectedDate.setText("Date: " + selectedDate);
            loadChatsForDate(selectedDate);
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void loadChatsForDate(String date) {
        if (chatRef != null && chatListener != null) {
            chatRef.removeEventListener(chatListener);
        }
        progressChat.setVisibility(View.VISIBLE);
        tvNoChats.setVisibility(View.GONE);

        chatRef = FirebaseDatabase.getInstance().getReference("devices")
                .child(deviceId).child("chats").child(date);

        chatListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                progressChat.setVisibility(View.GONE);
                allMessagesForDate.clear();
                for (DataSnapshot c : snapshot.getChildren()) {
                    ChatMessage msg = c.getValue(ChatMessage.class);
                    if (msg != null) {
                        msg.setId(c.getKey());
                        allMessagesForDate.add(msg);
                    }
                }
                Collections.sort(allMessagesForDate, (a, b) -> Long.compare(a.getTimestamp(), b.getTimestamp()));
                buildAndDisplayThreads();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                progressChat.setVisibility(View.GONE);
            }
        };
        chatRef.addValueEventListener(chatListener);
    }

    private void buildAndDisplayThreads() {
        Map<String, List<ChatMessage>> grouped = new LinkedHashMap<>();

        for (ChatMessage msg : allMessagesForDate) {
            if (!"ALL".equals(selectedAppFilter) && !msg.getApp().equalsIgnoreCase(selectedAppFilter)) {
                continue;
            }
            String key = msg.getApp() + "|" + msg.getChatPartner();
            List<ChatMessage> bucket = grouped.get(key);
            if (bucket == null) {
                bucket = new ArrayList<>();
                grouped.put(key, bucket);
            }
            bucket.add(msg);
        }

        List<ChatThread> threads = new ArrayList<>();
        for (Map.Entry<String, List<ChatMessage>> entry : grouped.entrySet()) {
            List<ChatMessage> msgs = entry.getValue();
            if (msgs.isEmpty()) continue;

            ChatMessage latest = msgs.get(msgs.size() - 1);
            boolean hasDeleted = false;
            for (ChatMessage m : msgs) {
                if (m.isWasDeleted()) {
                    hasDeleted = true;
                    break;
                }
            }
            threads.add(new ChatThread(
                    entry.getKey(),
                    latest.getChatPartner(),
                    latest.getApp(),
                    latest.getMessage(),
                    latest.getTimestamp(),
                    msgs.size(),
                    hasDeleted
            ));
        }

        // সর্বশেষ কথা হওয়া চ্যাট সবার উপরে থাকবে
        Collections.sort(threads, (a, b) -> Long.compare(b.getLastTimestamp(), a.getLastTimestamp()));
        tvNoChats.setVisibility(threads.isEmpty() ? View.VISIBLE : View.GONE);
        inboxAdapter.setThreads(threads);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (chatRef != null && chatListener != null) {
            chatRef.removeEventListener(chatListener);
        }
    }
}