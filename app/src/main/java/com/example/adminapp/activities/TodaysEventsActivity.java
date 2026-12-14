package com.example.adminapp.activities;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.EventAdapter;
import com.example.adminapp.models.EventItem;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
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

public class TodaysEventsActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";

    private String deviceId = "";
    private String selectedDate = "";
    private String filterMode = "ALL";

    private TextView tvEventDate, tvNoEvents;
    private ProgressBar progressEvents;
    private EventAdapter adapter;
    private FirebaseHelper firebaseHelper;
    private ValueEventListener eventsListener;

    private final List<EventItem> allEvents = new ArrayList<>();
    private final Calendar calendar = Calendar.getInstance();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_todays_events);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        if (TextUtils.isEmpty(deviceId)) {
            finish();
            return;
        }
        firebaseHelper = new FirebaseHelper(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbarEvents);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        toolbar.setNavigationOnClickListener(v -> finish());

        tvEventDate = findViewById(R.id.tvEventDate);
        tvNoEvents = findViewById(R.id.tvNoEvents);
        progressEvents = findViewById(R.id.progressEvents);
        MaterialButton btnPickDate = findViewById(R.id.btnPickEventDate);
        ChipGroup chipGroup = findViewById(R.id.chipGroupEventFilter);
        RecyclerView rvEvents = findViewById(R.id.recyclerEvents);

        adapter = new EventAdapter();
        rvEvents.setLayoutManager(new LinearLayoutManager(this));
        rvEvents.setAdapter(adapter);

        selectedDate = dateFormat.format(new Date());
        tvEventDate.setText("Events: " + selectedDate);
        btnPickDate.setOnClickListener(v -> showDatePicker());

        chipGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.chipEvSecurity) filterMode = "SECURITY";
            else if (checkedId == R.id.chipEvWeb) filterMode = "WEB";
            else if (checkedId == R.id.chipEvApps) filterMode = "APPS";
            else if (checkedId == R.id.chipEvLocation) filterMode = "LOCATION";
            else filterMode = "ALL";
            applyFilter();
        });

        loadEvents(selectedDate);
    }

    private void showDatePicker() {
        new DatePickerDialog(this, (view, y, m, d) -> {
            calendar.set(y, m, d);
            String newDate = dateFormat.format(calendar.getTime());
            if (!newDate.equals(selectedDate)) {
                detachListener();
                selectedDate = newDate;
                tvEventDate.setText("Events: " + selectedDate);
                loadEvents(selectedDate);
            }
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void loadEvents(String date) {
        progressEvents.setVisibility(View.VISIBLE);
        tvNoEvents.setVisibility(View.GONE);
        eventsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (isFinishing() || isDestroyed()) return;
                progressEvents.setVisibility(View.GONE);
                allEvents.clear();
                for (DataSnapshot c : snapshot.getChildren()) {
                    EventItem item = c.getValue(EventItem.class);
                    if (item != null) {
                        item.setId(c.getKey());
                        allEvents.add(item);
                    }
                }
                Collections.sort(allEvents, (a, b) -> Long.compare(b.getTimestamp(), a.getTimestamp()));
                applyFilter();
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                progressEvents.setVisibility(View.GONE);
            }
        };
        firebaseHelper.listenToEvents(deviceId, date, eventsListener);
    }

    private void applyFilter() {
        List<EventItem> filtered = new ArrayList<>();
        for (EventItem item : allEvents) {
            String cat = item.getCategory().toUpperCase(Locale.US);
            if ("ALL".equals(filterMode)) {
                filtered.add(item);
            } else if ("SECURITY".equals(filterMode) && (cat.contains("SOS") || cat.contains("TAMPER") || cat.contains("SOCIAL") || cat.contains("IMAGE") || cat.contains("BLOCK"))) {
                filtered.add(item);
            } else if ("WEB".equals(filterMode) && cat.contains("WEB")) {
                filtered.add(item);
            } else if ("APPS".equals(filterMode) && (cat.contains("APP") || cat.contains("LIMIT"))) {
                filtered.add(item);
            } else if ("LOCATION".equals(filterMode) && cat.contains("GEOFENCE")) {
                filtered.add(item);
            }
        }
        tvNoEvents.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.setEvents(filtered);
    }

    private void detachListener() {
        if (eventsListener != null) {
            firebaseHelper.removeEventsListener(deviceId, selectedDate, eventsListener);
            eventsListener = null;
        }
    }

    @Override
    protected void onDestroy() {
        detachListener();
        super.onDestroy();
    }
}
