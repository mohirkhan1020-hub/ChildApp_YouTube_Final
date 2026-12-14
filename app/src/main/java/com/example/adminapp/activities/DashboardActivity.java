package com.example.adminapp.activities;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

import com.example.adminapp.R;
import com.example.adminapp.fragments.AlertsFragment;
import com.example.adminapp.fragments.AppControlFragment;
import com.example.adminapp.fragments.HomeFragment;
import com.example.adminapp.fragments.ReportFragment;
import com.example.adminapp.fragments.TimeLimitFragment;
import com.example.adminapp.utils.PrefsHelper;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;

// [6] DashboardActivity: Single child dashboard with BottomNavigationView (4 tabs)
public class DashboardActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";
    public static final String EXTRA_DEVICE_NAME = "extra_device_name";

    private String deviceId = "";
    private String deviceName = "Child Device";
    private BottomNavigationView bottomNav;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        String name = getIntent().getStringExtra(EXTRA_DEVICE_NAME);
        if (!TextUtils.isEmpty(name)) {
            deviceName = name;
        }

        if (TextUtils.isEmpty(deviceId)) {
            finish();
            return;
        }
        new PrefsHelper(this).setLastDeviceId(deviceId);

        MaterialToolbar toolbar = findViewById(R.id.toolbarDashboard);
        toolbar.setTitle(deviceName);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        bottomNav = findViewById(R.id.bottomNav);
        bottomNav.setOnItemSelectedListener(item -> {
            Fragment selected;
            int id = item.getItemId();
            if (id == R.id.nav_apps) {
                selected = AppControlFragment.newInstance(deviceId);
            } else if (id == R.id.nav_reports) {
                selected = ReportFragment.newInstance(deviceId);
            } else if (id == R.id.nav_alerts) {
                selected = AlertsFragment.newInstance(deviceId);
            } else {
                selected = HomeFragment.newInstance(deviceId, deviceName);
            }
            loadFragment(selected, false);
            return true;
        });

        if (savedInstanceState == null) {
            loadFragment(HomeFragment.newInstance(deviceId, deviceName), false);
        }
    }

    public void switchTab(int menuItemId) {
        bottomNav.setSelectedItemId(menuItemId);
    }

    public void openTimeLimitScreen() {
        loadFragment(TimeLimitFragment.newInstance(deviceId), true);
    }

    private void loadFragment(Fragment fragment, boolean addToBackStack) {
        FragmentTransaction tx = getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainer, fragment);
        if (addToBackStack) {
            tx.addToBackStack(null);
        }
        tx.commit();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_dashboard_top, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_settings) {
            Intent intent = new Intent(this, SettingsActivity.class);
            intent.putExtra(EXTRA_DEVICE_ID, deviceId);
            startActivity(intent);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}