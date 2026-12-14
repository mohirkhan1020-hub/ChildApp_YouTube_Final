package com.example.adminapp.activities;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.ChatAdapter;
import com.example.adminapp.models.ChatMessage;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ChatDetailActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";
    public static final String EXTRA_DATE = "extra_date";
    public static final String EXTRA_PARTNER = "extra_partner";
    public static final String EXTRA_APP = "extra_app";

    private String deviceId = "";
    private String date = "";
    private String partner = "";
    private String app = "";

    private RecyclerView recyclerDetail;
    private TextView tvNoMessages;
    private ChatAdapter chatAdapter;
    private DatabaseReference chatRef;
    private ValueEventListener chatListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_detail);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        date = getIntent().getStringExtra(EXTRA_DATE);
        partner = getIntent().getStringExtra(EXTRA_PARTNER);
        app = getIntent().getStringExtra(EXTRA_APP);

        if (deviceId == null) deviceId = "";
        if (date == null) date = "";
        if (partner == null) partner = "Chat";
        if (app == null) app = "";

        MaterialToolbar toolbar = findViewById(R.id.toolbarChatDetail);
        toolbar.setTitle(partner);
        toolbar.setSubtitle(app + " • " + date);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        tvNoMessages = findViewById(R.id.tvNoMessagesDetail);
        recyclerDetail = findViewById(R.id.recyclerChatDetail);

        chatAdapter = new ChatAdapter();
        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(true);
        recyclerDetail.setLayoutManager(lm);
        recyclerDetail.setAdapter(chatAdapter);

        loadConversation();
    }

    private void loadConversation() {
        chatRef = FirebaseDatabase.getInstance().getReference("devices")
                .child(deviceId).child("chats").child(date);

        chatListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<ChatMessage> filtered = new ArrayList<>();
                for (DataSnapshot c : snapshot.getChildren()) {
                    ChatMessage msg = c.getValue(ChatMessage.class);
                    if (msg != null) {
                        msg.setId(c.getKey());
                        if (partner.equals(msg.getChatPartner()) && app.equalsIgnoreCase(msg.getApp())) {
                            filtered.add(msg);
                        }
                    }
                }
                Collections.sort(filtered, (a, b) -> Long.compare(a.getTimestamp(), b.getTimestamp()));
                tvNoMessages.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
                chatAdapter.setMessages(filtered);
                if (!filtered.isEmpty()) {
                    recyclerDetail.scrollToPosition(filtered.size() - 1);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        chatRef.addValueEventListener(chatListener);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (chatAdapter != null) chatAdapter.releasePlayer();
        if (chatRef != null && chatListener != null) chatRef.removeEventListener(chatListener);
    }
}
