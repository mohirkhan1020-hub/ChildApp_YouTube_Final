package com.example.adminapp.activities;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.NotificationLogAdapter;
import com.example.adminapp.models.NotificationLogItem;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class NotificationsMonitorActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";

    private String deviceId = "";
    private String selectedDate = "";

    private TextView tvNotifDate, tvNoNotifs;
    private ProgressBar progressNotifs;
    private NotificationLogAdapter adapter;
    private FirebaseHelper firebaseHelper;
    private ValueEventListener notifListener;

    private final Calendar calendar = Calendar.getInstance();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notifications_monitor);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        if (TextUtils.isEmpty(deviceId)) {
            finish();
            return;
        }
        firebaseHelper = new FirebaseHelper(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbarNotifs);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        toolbar.setNavigationOnClickListener(v -> finish());

        tvNotifDate = findViewById(R.id.tvNotifDate);
        tvNoNotifs = findViewById(R.id.tvNoNotifs);
        progressNotifs = findViewById(R.id.progressNotifs);
        MaterialButton btnPickDate = findViewById(R.id.btnPickNotifDate);
        TextInputEditText etSearch = findViewById(R.id.etSearchNotifs);
        RecyclerView rvNotifs = findViewById(R.id.recyclerNotifs);

        adapter = new NotificationLogAdapter();
        rvNotifs.setLayoutManager(new LinearLayoutManager(this));
        rvNotifs.setAdapter(adapter);

        selectedDate = dateFormat.format(new Date());
        tvNotifDate.setText("Date: " + selectedDate);
        btnPickDate.setOnClickListener(v -> showDatePicker());

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.filter(s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        loadNotifications(selectedDate);
    }

    private void showDatePicker() {
        new DatePickerDialog(this, (view, y, m, d) -> {
            calendar.set(y, m, d);
            String newDate = dateFormat.format(calendar.getTime());
            if (!newDate.equals(selectedDate)) {
                detachListener();
                selectedDate = newDate;
                tvNotifDate.setText("Date: " + selectedDate);
                loadNotifications(selectedDate);
            }
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void loadNotifications(String date) {
        progressNotifs.setVisibility(View.VISIBLE);
        tvNoNotifs.setVisibility(View.GONE);
        notifListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (isFinishing() || isDestroyed()) return;
                progressNotifs.setVisibility(View.GONE);
                List<NotificationLogItem> list = new ArrayList<>();
                for (DataSnapshot c : snapshot.getChildren()) {
                    NotificationLogItem item = c.getValue(NotificationLogItem.class);
                    if (item != null) {
                        item.setId(c.getKey());
                        list.add(item);
                    }
                }
                Collections.sort(list, (a, b) -> Long.compare(b.getTimestamp(), a.getTimestamp()));
                tvNoNotifs.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                adapter.setNotifications(list);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                progressNotifs.setVisibility(View.GONE);
            }
        };
        firebaseHelper.listenToNotifications(deviceId, date, notifListener);
    }

    private void detachListener() {
        if (notifListener != null) {
            firebaseHelper.removeNotificationsListener(deviceId, selectedDate, notifListener);
            notifListener = null;
        }
    }

    @Override
    protected void onDestroy() {
        detachListener();
        super.onDestroy();
    }
}
