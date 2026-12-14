package com.example.adminapp.activities;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.WebLogAdapter;
import com.example.adminapp.models.WebLog;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.switchmaterial.SwitchMaterial;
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

public class WebSafetyActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";

    private String deviceId = "";
    private String selectedDate = "";
    private boolean isUpdatingUi = false;

    private SwitchMaterial switchAdultBlock, switchWhitelistMode;
    private Chip chipCatGambling, chipCatSocial, chipCatGaming;
    private EditText etDomainInput, etAllowedDomainInput, etWebTimeLimit;
    private TextView tvNoDomains, tvWebSelectedDate, tvNoWebLogs;
    private ChipGroup chipGroupBlockedDomains, chipGroupAllowedDomains;
    private WebLogAdapter webLogAdapter;

    private DatabaseReference settingsRef, webLimitRef, webHistoryRef;
    private ValueEventListener settingsListener, webLimitListener, historyListener;

    private final List<String> currentBlockedDomains = new ArrayList<>();
    private final List<String> currentAllowedDomains = new ArrayList<>();
    private final Calendar calendar = Calendar.getInstance();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_web_safety);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        if (deviceId == null) deviceId = "";

        MaterialToolbar toolbar = findViewById(R.id.toolbarWeb);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        etWebTimeLimit = findViewById(R.id.etWebTimeLimit);
        MaterialButton btnSaveWebTimeLimit = findViewById(R.id.btnSaveWebTimeLimit);

        switchAdultBlock = findViewById(R.id.switchAdultBlock);
        switchWhitelistMode = findViewById(R.id.switchWhitelistMode);
        chipCatGambling = findViewById(R.id.chipCatGambling);
        chipCatSocial = findViewById(R.id.chipCatSocial);
        chipCatGaming = findViewById(R.id.chipCatGaming);

        etDomainInput = findViewById(R.id.etDomainInput);
        MaterialButton btnAddDomain = findViewById(R.id.btnAddDomain);
        tvNoDomains = findViewById(R.id.tvNoDomains);
        chipGroupBlockedDomains = findViewById(R.id.chipGroupBlockedDomains);

        etAllowedDomainInput = findViewById(R.id.etAllowedDomainInput);
        MaterialButton btnAddAllowedDomain = findViewById(R.id.btnAddAllowedDomain);
        chipGroupAllowedDomains = findViewById(R.id.chipGroupAllowedDomains);

        tvWebSelectedDate = findViewById(R.id.tvWebSelectedDate);
        MaterialButton btnPickWebDate = findViewById(R.id.btnPickWebDate);
        tvNoWebLogs = findViewById(R.id.tvNoWebLogs);
        RecyclerView recyclerWebLogs = findViewById(R.id.recyclerWebLogs);

        webLogAdapter = new WebLogAdapter();
        recyclerWebLogs.setLayoutManager(new LinearLayoutManager(this));
        recyclerWebLogs.setAdapter(webLogAdapter);

        settingsRef = FirebaseDatabase.getInstance().getReference("settings")
                .child(deviceId).child("webSafety");
        webLimitRef = FirebaseDatabase.getInstance().getReference("settings")
                .child(deviceId).child("webTimeLimitMin");

        btnSaveWebTimeLimit.setOnClickListener(v -> {
            String val = etWebTimeLimit.getText().toString().trim();
            int mins = 0;
            if (!TextUtils.isEmpty(val)) {
                try { mins = Math.max(0, Integer.parseInt(val)); } catch (NumberFormatException ignored) {}
            }
            webLimitRef.setValue(mins);
            Toast.makeText(this,
                    mins == 0 ? "Web time limit set to unlimited" : "Web limit set to " + mins + " min/day",
                    Toast.LENGTH_SHORT).show();
        });

        switchAdultBlock.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!isUpdatingUi) {
                settingsRef.child("blockAdultSites").setValue(isChecked);
                Toast.makeText(this, isChecked ? "Adult protection enabled" : "Adult protection disabled", Toast.LENGTH_SHORT).show();
            }
        });

        switchWhitelistMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!isUpdatingUi) {
                settingsRef.child("whitelistMode").setValue(isChecked);
                Toast.makeText(this, isChecked ? "Whitelist Mode Enabled" : "Whitelist Mode Disabled", Toast.LENGTH_SHORT).show();
            }
        });

        View.OnClickListener catListener = v -> saveCategories();
        chipCatGambling.setOnClickListener(catListener);
        chipCatSocial.setOnClickListener(catListener);
        chipCatGaming.setOnClickListener(catListener);

        btnAddDomain.setOnClickListener(v -> {
            String domain = cleanDomain(etDomainInput.getText().toString());
            if (!TextUtils.isEmpty(domain) && !currentBlockedDomains.contains(domain)) {
                currentBlockedDomains.add(domain);
                settingsRef.child("blockedDomains").setValue(currentBlockedDomains);
                etDomainInput.setText("");
                Toast.makeText(this, "Domain blocked!", Toast.LENGTH_SHORT).show();
            }
        });

        btnAddAllowedDomain.setOnClickListener(v -> {
            String domain = cleanDomain(etAllowedDomainInput.getText().toString());
            if (!TextUtils.isEmpty(domain) && !currentAllowedDomains.contains(domain)) {
                currentAllowedDomains.add(domain);
                settingsRef.child("allowedDomains").setValue(currentAllowedDomains);
                etAllowedDomainInput.setText("");
                Toast.makeText(this, "Domain added to whitelist!", Toast.LENGTH_SHORT).show();
            }
        });

        selectedDate = dateFormat.format(new Date());
        tvWebSelectedDate.setText("Browsing History: " + selectedDate);
        btnPickWebDate.setOnClickListener(v -> showDatePicker());

        listenToWebSettings();
        listenToWebHistory(selectedDate);
    }

    private String cleanDomain(String raw) {
        if (raw == null) return "";
        return raw.trim().toLowerCase(Locale.ROOT)
                .replace("https://", "")
                .replace("http://", "")
                .replace("www.", "");
    }

    private void saveCategories() {
        if (isUpdatingUi) return;
        List<String> cats = new ArrayList<>();
        if (chipCatGambling.isChecked()) cats.add("GAMBLING");
        if (chipCatSocial.isChecked()) cats.add("SOCIAL");
        if (chipCatGaming.isChecked()) cats.add("GAMING");
        settingsRef.child("categories").setValue(cats);
    }

    private void showDatePicker() {
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            calendar.set(year, month, dayOfMonth);
            selectedDate = dateFormat.format(calendar.getTime());
            tvWebSelectedDate.setText("Browsing History: " + selectedDate);
            listenToWebHistory(selectedDate);
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void listenToWebSettings() {
        webLimitListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Object val = snapshot.getValue();
                etWebTimeLimit.setText(val instanceof Number ? String.valueOf(((Number) val).intValue()) : "0");
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        webLimitRef.addValueEventListener(webLimitListener);

        settingsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                isUpdatingUi = true;
                Boolean adultBlock = snapshot.child("blockAdultSites").getValue(Boolean.class);
                switchAdultBlock.setChecked(adultBlock == null || adultBlock);

                Boolean wlMode = snapshot.child("whitelistMode").getValue(Boolean.class);
                switchWhitelistMode.setChecked(Boolean.TRUE.equals(wlMode));

                List<String> cats = new ArrayList<>();
                for (DataSnapshot c : snapshot.child("categories").getChildren()) {
                    Object v = c.getValue();
                    if (v instanceof String) cats.add(((String) v).toUpperCase(Locale.US));
                }
                chipCatGambling.setChecked(cats.contains("GAMBLING"));
                chipCatSocial.setChecked(cats.contains("SOCIAL"));
                chipCatGaming.setChecked(cats.contains("GAMING"));

                currentBlockedDomains.clear();
                for (DataSnapshot d : snapshot.child("blockedDomains").getChildren()) {
                    Object val = d.getValue();
                    if (val instanceof String) currentBlockedDomains.add((String) val);
                }
                renderDomainChips(chipGroupBlockedDomains, currentBlockedDomains, "blockedDomains", true);

                currentAllowedDomains.clear();
                for (DataSnapshot d : snapshot.child("allowedDomains").getChildren()) {
                    Object val = d.getValue();
                    if (val instanceof String) currentAllowedDomains.add((String) val);
                }
                renderDomainChips(chipGroupAllowedDomains, currentAllowedDomains, "allowedDomains", false);
                isUpdatingUi = false;
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        settingsRef.addValueEventListener(settingsListener);
    }

    private void renderDomainChips(ChipGroup group, List<String> list, String key, boolean updateEmptyLabel) {
        group.removeAllViews();
        if (updateEmptyLabel) {
            tvNoDomains.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        }
        for (final String domain : list) {
            Chip chip = new Chip(this);
            chip.setText(domain);
            chip.setCloseIconVisible(true);
            chip.setOnCloseIconClickListener(v -> {
                list.remove(domain);
                settingsRef.child(key).setValue(list);
                Toast.makeText(this, "Removed " + domain, Toast.LENGTH_SHORT).show();
            });
            group.addView(chip);
        }
    }

    private void listenToWebHistory(String date) {
        if (webHistoryRef != null && historyListener != null) {
            webHistoryRef.removeEventListener(historyListener);
        }
        webHistoryRef = FirebaseDatabase.getInstance().getReference("devices")
                .child(deviceId).child("webHistory").child(date);

        historyListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<WebLog> logs = new ArrayList<>();
                for (DataSnapshot c : snapshot.getChildren()) {
                    WebLog log = c.getValue(WebLog.class);
                    if (log != null) {
                        log.setId(c.getKey());
                        logs.add(log);
                    }
                }
                Collections.sort(logs, (a, b) -> Long.compare(b.getTimestamp(), a.getTimestamp()));
                tvNoWebLogs.setVisibility(logs.isEmpty() ? View.VISIBLE : View.GONE);
                webLogAdapter.setLogs(logs);
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        webHistoryRef.addValueEventListener(historyListener);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (settingsRef != null && settingsListener != null) settingsRef.removeEventListener(settingsListener);
        if (webLimitRef != null && webLimitListener != null) webLimitRef.removeEventListener(webLimitListener);
        if (webHistoryRef != null && historyListener != null) webHistoryRef.removeEventListener(historyListener);
    }
}
