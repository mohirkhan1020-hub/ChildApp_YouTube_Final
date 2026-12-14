package com.example.adminapp.activities;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.adminapp.R;
import com.example.adminapp.adapters.DeviceAdapter;
import com.example.adminapp.utils.AdminViewModel;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.messaging.FirebaseMessaging;

// [4] DeviceListActivity: List of linked child devices + Pull-to-refresh + Add Device
public class DeviceListActivity extends AppCompatActivity {

    private SwipeRefreshLayout swipeRefresh;
    private RecyclerView rvDevices;
    private LinearLayout emptyLayout;
    private DeviceAdapter adapter;
    private AdminViewModel viewModel;

    private final ActivityResultLauncher<String> notifLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {});

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_device_list);

        swipeRefresh = findViewById(R.id.swipeRefreshDevices);
        rvDevices = findViewById(R.id.rvDevices);
        emptyLayout = findViewById(R.id.emptyDevicesLayout);
        MaterialButton btnAdd = findViewById(R.id.btnAddDevice);
        MaterialButton btnAddEmpty = findViewById(R.id.btnAddDeviceEmpty);
        ImageButton btnSettings = findViewById(R.id.btnGlobalSettings);

        adapter = new DeviceAdapter(device -> {
            Intent intent = new Intent(this, DashboardActivity.class);
            intent.putExtra(DashboardActivity.EXTRA_DEVICE_ID, device.getDeviceId());
            intent.putExtra(DashboardActivity.EXTRA_DEVICE_NAME, device.getDeviceName());
            startActivity(intent);
        });

        rvDevices.setLayoutManager(new LinearLayoutManager(this));
        rvDevices.setAdapter(adapter);

        viewModel = new ViewModelProvider(this).get(AdminViewModel.class);
        viewModel.getDevices().observe(this, devices -> {
            swipeRefresh.setRefreshing(false);
            if (devices == null || devices.isEmpty()) {
                emptyLayout.setVisibility(View.VISIBLE);
                rvDevices.setVisibility(View.GONE);
            } else {
                emptyLayout.setVisibility(View.GONE);
                rvDevices.setVisibility(View.VISIBLE);
                adapter.setDevices(devices);
            }
        });

        swipeRefresh.setOnRefreshListener(() -> viewModel.refreshDevices());
        btnAdd.setOnClickListener(v -> startActivity(new Intent(this, AddDeviceActivity.class)));
        btnAddEmpty.setOnClickListener(v -> startActivity(new Intent(this, AddDeviceActivity.class)));
        btnSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

        requestNotifAndSyncFcm();
    }

    @Override
    protected void onResume() {
        super.onResume();
        swipeRefresh.setRefreshing(true);
        viewModel.refreshDevices();
    }

    private void requestNotifAndSyncFcm() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(
                token -> new FirebaseHelper(this).saveFcmToken(token));
    }
}
