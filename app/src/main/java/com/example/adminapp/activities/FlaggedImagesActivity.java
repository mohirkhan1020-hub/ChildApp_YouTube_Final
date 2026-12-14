package com.example.adminapp.activities;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.FlaggedImageAdapter;
import com.example.adminapp.models.FlaggedImageItem;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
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

public class FlaggedImagesActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";

    private String deviceId = "";
    private String selectedDate = "";

    private TextView tvFlaggedDate, tvNoFlagged;
    private ProgressBar progressFlagged;
    private FlaggedImageAdapter adapter;
    private FirebaseHelper firebaseHelper;
    private ValueEventListener imagesListener;

    private final Calendar calendar = Calendar.getInstance();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_flagged_images);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        if (TextUtils.isEmpty(deviceId)) {
            finish();
            return;
        }
        firebaseHelper = new FirebaseHelper(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbarFlaggedImages);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        toolbar.setNavigationOnClickListener(v -> finish());

        tvFlaggedDate = findViewById(R.id.tvFlaggedDate);
        tvNoFlagged = findViewById(R.id.tvNoFlaggedImages);
        progressFlagged = findViewById(R.id.progressFlagged);
        MaterialButton btnPickDate = findViewById(R.id.btnPickFlaggedDate);
        RecyclerView rvFlagged = findViewById(R.id.recyclerFlaggedImages);

        adapter = new FlaggedImageAdapter(item -> {
            if (item.getId() != null) {
                firebaseHelper.deleteFlaggedImage(deviceId, selectedDate, item.getId());
                Toast.makeText(this, "Dismissed", Toast.LENGTH_SHORT).show();
            }
        });
        rvFlagged.setLayoutManager(new LinearLayoutManager(this));
        rvFlagged.setAdapter(adapter);

        selectedDate = dateFormat.format(new Date());
        tvFlaggedDate.setText("Date: " + selectedDate);
        btnPickDate.setOnClickListener(v -> showDatePicker());

        loadImages(selectedDate);
    }

    private void showDatePicker() {
        new DatePickerDialog(this, (view, y, m, d) -> {
            calendar.set(y, m, d);
            String newDate = dateFormat.format(calendar.getTime());
            if (!newDate.equals(selectedDate)) {
                detachListener();
                selectedDate = newDate;
                tvFlaggedDate.setText("Date: " + selectedDate);
                loadImages(selectedDate);
            }
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void loadImages(String date) {
        progressFlagged.setVisibility(View.VISIBLE);
        tvNoFlagged.setVisibility(View.GONE);
        imagesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (isFinishing() || isDestroyed()) return;
                progressFlagged.setVisibility(View.GONE);
                List<FlaggedImageItem> list = new ArrayList<>();
                for (DataSnapshot c : snapshot.getChildren()) {
                    FlaggedImageItem item = c.getValue(FlaggedImageItem.class);
                    if (item != null) {
                        item.setId(c.getKey());
                        list.add(item);
                    }
                }
                Collections.sort(list, (a, b) -> Long.compare(b.getTimestamp(), a.getTimestamp()));
                tvNoFlagged.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                adapter.setImages(list);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                progressFlagged.setVisibility(View.GONE);
            }
        };
        firebaseHelper.listenToFlaggedImages(deviceId, date, imagesListener);
    }

    private void detachListener() {
        if (imagesListener != null) {
            firebaseHelper.removeFlaggedImagesListener(deviceId, selectedDate, imagesListener);
            imagesListener = null;
        }
    }

    @Override
    protected void onDestroy() {
        detachListener();
        super.onDestroy();
    }
}
