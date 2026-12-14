package com.example.adminapp.activities;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.SocialAlertAdapter;
import com.example.adminapp.models.SocialAlertItem;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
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

public class SocialAlertsActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";

    private String deviceId = "";
    private String selectedDate = "";
    private boolean monitorAllNotifs = true;
    private final List<String> customKeywords = new ArrayList<>();

    private TextView tvSocialDate, tvNoSocial;
    private ProgressBar progressSocial;
    private SocialAlertAdapter adapter;
    private FirebaseHelper firebaseHelper;
    private ValueEventListener socialListener;

    private final Calendar calendar = Calendar.getInstance();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_social_alerts);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        if (TextUtils.isEmpty(deviceId)) {
            finish();
            return;
        }
        firebaseHelper = new FirebaseHelper(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbarSocialAlerts);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        toolbar.setNavigationOnClickListener(v -> finish());

        tvSocialDate = findViewById(R.id.tvSocialDate);
        tvNoSocial = findViewById(R.id.tvNoSocialAlerts);
        progressSocial = findViewById(R.id.progressSocial);
        MaterialButton btnPickDate = findViewById(R.id.btnPickSocialDate);
        MaterialButton btnManageKeywords = findViewById(R.id.btnManageKeywords);
        RecyclerView rvSocial = findViewById(R.id.recyclerSocialAlerts);

        adapter = new SocialAlertAdapter();
        rvSocial.setLayoutManager(new LinearLayoutManager(this));
        rvSocial.setAdapter(adapter);

        selectedDate = dateFormat.format(new Date());
        tvSocialDate.setText("Date: " + selectedDate);
        btnPickDate.setOnClickListener(v -> showDatePicker());
        btnManageKeywords.setOnClickListener(v -> showKeywordManagerDialog());

        firebaseHelper.fetchMonitorPrefs(deviceId, (monAll, kws) -> {
            monitorAllNotifs = monAll;
            customKeywords.clear();
            if (kws != null) customKeywords.addAll(kws);
        });

        loadSocialAlerts(selectedDate);
    }

    private void showKeywordManagerDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);

        EditText etKw = new EditText(this);
        etKw.setHint("Add custom alert keyword...");
        layout.addView(etKw);

        ChipGroup chipGroup = new ChipGroup(this);
        chipGroup.setPadding(0, 16, 0, 0);
        for (String kw : customKeywords) {
            Chip chip = new Chip(this);
            chip.setText(kw);
            chip.setCloseIconVisible(true);
            chip.setOnCloseIconClickListener(v -> {
                customKeywords.remove(kw);
                chipGroup.removeView(chip);
            });
            chipGroup.addView(chip);
        }
        layout.addView(chipGroup);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Custom Alert Keywords")
                .setMessage("Default safety keywords are always active. Add extra words to watch for:")
                .setView(layout)
                .setPositiveButton("Save", (d, w) -> {
                    String extra = etKw.getText().toString().trim().toLowerCase(Locale.ROOT);
                    if (!TextUtils.isEmpty(extra) && !customKeywords.contains(extra)) {
                        customKeywords.add(extra);
                    }
                    firebaseHelper.saveMonitorPrefs(deviceId, monitorAllNotifs, customKeywords, (ok, msg) -> {
                        if (!isFinishing()) {
                            Toast.makeText(this, ok ? "Keywords updated!" : msg, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showDatePicker() {
        new DatePickerDialog(this, (view, y, m, d) -> {
            calendar.set(y, m, d);
            String newDate = dateFormat.format(calendar.getTime());
            if (!newDate.equals(selectedDate)) {
                detachListener();
                selectedDate = newDate;
                tvSocialDate.setText("Date: " + selectedDate);
                loadSocialAlerts(selectedDate);
            }
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void loadSocialAlerts(String date) {
        progressSocial.setVisibility(View.VISIBLE);
        tvNoSocial.setVisibility(View.GONE);
        socialListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (isFinishing() || isDestroyed()) return;
                progressSocial.setVisibility(View.GONE);
                List<SocialAlertItem> list = new ArrayList<>();
                for (DataSnapshot c : snapshot.getChildren()) {
                    SocialAlertItem item = c.getValue(SocialAlertItem.class);
                    if (item != null) {
                        item.setId(c.getKey());
                        list.add(item);
                    }
                }
                Collections.sort(list, (a, b) -> Long.compare(b.getTimestamp(), a.getTimestamp()));
                tvNoSocial.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                adapter.setAlerts(list);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                progressSocial.setVisibility(View.GONE);
            }
        };
        firebaseHelper.listenToSocialAlerts(deviceId, date, socialListener);
    }

    private void detachListener() {
        if (socialListener != null) {
            firebaseHelper.removeSocialAlertsListener(deviceId, selectedDate, socialListener);
            socialListener = null;
        }
    }

    @Override
    protected void onDestroy() {
        detachListener();
        super.onDestroy();
    }
}
