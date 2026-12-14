package com.example.adminapp.activities;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.CallLogAdapter;
import com.example.adminapp.adapters.SmsLogAdapter;
import com.example.adminapp.models.CallLogItem;
import com.example.adminapp.models.SmsLogItem;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.tabs.TabLayout;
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
import java.util.List;
import java.util.Locale;

public class CallMonitorActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";

    private String deviceId = "";
    private String selectedDate = "";
    private int currentTab = 0; // 0 = Calls, 1 = SMS

    private SwitchMaterial switchBlockUnknownCalls;
    private View cardUnknownCallToggle;
    private TextView tvCallSelectedDate, tvNoCalls;
    private ProgressBar progressCalls;
    private RecyclerView recyclerCalls, recyclerSms;

    private CallLogAdapter callAdapter;
    private SmsLogAdapter smsAdapter;

    private boolean callsEmpty = true;
    private boolean smsEmpty = true;

    private DatabaseReference settingsRef, callsRef, smsRef;
    private ValueEventListener settingsListener, callsListener, smsListener;
    private final Calendar calendar = Calendar.getInstance();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_call_monitor);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        if (deviceId == null) deviceId = "";

        MaterialToolbar toolbar = findViewById(R.id.toolbarCalls);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        TabLayout tabLayout = findViewById(R.id.tabLayoutCallsSms);
        cardUnknownCallToggle = findViewById(R.id.cardUnknownCallToggle);
        switchBlockUnknownCalls = findViewById(R.id.switchBlockUnknownCalls);
        tvCallSelectedDate = findViewById(R.id.tvCallSelectedDate);
        tvNoCalls = findViewById(R.id.tvNoCalls);
        progressCalls = findViewById(R.id.progressCalls);
        MaterialButton btnPickCallDate = findViewById(R.id.btnPickCallDate);
        recyclerCalls = findViewById(R.id.recyclerCalls);
        recyclerSms = findViewById(R.id.recyclerSms);

        callAdapter = new CallLogAdapter();
        recyclerCalls.setLayoutManager(new LinearLayoutManager(this));
        recyclerCalls.setAdapter(callAdapter);

        smsAdapter = new SmsLogAdapter();
        recyclerSms.setLayoutManager(new LinearLayoutManager(this));
        recyclerSms.setAdapter(smsAdapter);

        settingsRef = FirebaseDatabase.getInstance().getReference("settings")
                .child(deviceId).child("blockUnknownCalls");

        switchBlockUnknownCalls.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (buttonView.isPressed()) {
                settingsRef.setValue(isChecked);
                Toast.makeText(this,
                        isChecked ? "Unknown callers will be blocked" : "Unknown caller blocking disabled",
                        Toast.LENGTH_SHORT).show();
            }
        });

        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                currentTab = tab.getPosition();
                updateTabVisibility();
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });

        selectedDate = dateFormat.format(new Date());
        tvCallSelectedDate.setText("Date: " + selectedDate);
        btnPickCallDate.setOnClickListener(v -> showDatePicker());

        listenToSettings();
        loadDataForDate(selectedDate);
    }

    private void updateTabVisibility() {
        if (currentTab == 0) {
            cardUnknownCallToggle.setVisibility(View.VISIBLE);
            recyclerCalls.setVisibility(View.VISIBLE);
            recyclerSms.setVisibility(View.GONE);
            tvNoCalls.setVisibility(callsEmpty ? View.VISIBLE : View.GONE);
        } else {
            cardUnknownCallToggle.setVisibility(View.GONE);
            recyclerCalls.setVisibility(View.GONE);
            recyclerSms.setVisibility(View.VISIBLE);
            tvNoCalls.setVisibility(smsEmpty ? View.VISIBLE : View.GONE);
        }
    }

    private void listenToSettings() {
        settingsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Boolean enabled = snapshot.getValue(Boolean.class);
                switchBlockUnknownCalls.setChecked(Boolean.TRUE.equals(enabled));
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        settingsRef.addValueEventListener(settingsListener);
    }

    private void showDatePicker() {
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            calendar.set(year, month, dayOfMonth);
            selectedDate = dateFormat.format(calendar.getTime());
            tvCallSelectedDate.setText("Date: " + selectedDate);
            loadDataForDate(selectedDate);
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void loadDataForDate(String date) {
        if (callsRef != null && callsListener != null) callsRef.removeEventListener(callsListener);
        if (smsRef != null && smsListener != null) smsRef.removeEventListener(smsListener);

        progressCalls.setVisibility(View.VISIBLE);
        tvNoCalls.setVisibility(View.GONE);

        callsRef = FirebaseDatabase.getInstance().getReference("devices")
                .child(deviceId).child("callLogs").child(date);

        callsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                progressCalls.setVisibility(View.GONE);
                List<CallLogItem> list = new ArrayList<>();
                for (DataSnapshot c : snapshot.getChildren()) {
                    CallLogItem item = c.getValue(CallLogItem.class);
                    if (item != null) {
                        item.setId(c.getKey());
                        list.add(item);
                    }
                }
                Collections.sort(list, (a, b) -> Long.compare(b.getTimestamp(), a.getTimestamp()));
                callsEmpty = list.isEmpty();
                callAdapter.setCalls(list);
                updateTabVisibility();
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                progressCalls.setVisibility(View.GONE);
            }
        };
        callsRef.addValueEventListener(callsListener);

        smsRef = FirebaseDatabase.getInstance().getReference("devices")
                .child(deviceId).child("smsLogs").child(date);

        smsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                progressCalls.setVisibility(View.GONE);
                List<SmsLogItem> list = new ArrayList<>();
                for (DataSnapshot c : snapshot.getChildren()) {
                    SmsLogItem item = c.getValue(SmsLogItem.class);
                    if (item != null) {
                        item.setId(c.getKey());
                        list.add(item);
                    }
                }
                Collections.sort(list, (a, b) -> Long.compare(b.getTimestamp(), a.getTimestamp()));
                smsEmpty = list.isEmpty();
                smsAdapter.setSmsList(list);
                updateTabVisibility();
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                progressCalls.setVisibility(View.GONE);
            }
        };
        smsRef.addValueEventListener(smsListener);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (settingsRef != null && settingsListener != null) settingsRef.removeEventListener(settingsListener);
        if (callsRef != null && callsListener != null) callsRef.removeEventListener(callsListener);
        if (smsRef != null && smsListener != null) smsRef.removeEventListener(smsListener);
    }
}
