package com.example.adminapp.activities;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.adminapp.R;
import com.example.adminapp.utils.FirebaseHelper;
import com.example.adminapp.utils.PinHelper;
import com.example.adminapp.utils.PrefsHelper;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

// [11] SettingsActivity: Change 4-digit PIN, Account info, Logout, About
public class SettingsActivity extends AppCompatActivity {

    private TextInputEditText etNewPin;
    private FirebaseHelper firebaseHelper;
    private PrefsHelper prefsHelper;
    private String deviceId = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        firebaseHelper = new FirebaseHelper(this);
        prefsHelper = new PrefsHelper(this);
        deviceId = getIntent().getStringExtra(DashboardActivity.EXTRA_DEVICE_ID);
        if (deviceId == null) deviceId = "";

        MaterialToolbar toolbar = findViewById(R.id.toolbarSettings);
        toolbar.setNavigationOnClickListener(v -> finish());

        etNewPin = findViewById(R.id.etNewPin);
        MaterialButton btnUpdatePin = findViewById(R.id.btnUpdatePin);
        TextView tvAccountEmail = findViewById(R.id.tvAccountEmail);
        MaterialButton btnLogout = findViewById(R.id.btnLogout);

        etNewPin.setText(prefsHelper.getDefaultPin());
        if (firebaseHelper.getCurrentUser() != null) {
            tvAccountEmail.setText(firebaseHelper.getCurrentUser().getEmail());
        }

        btnUpdatePin.setOnClickListener(v -> {
            String pin = etNewPin.getText() != null ? etNewPin.getText().toString().trim() : "";
            if (!PinHelper.isValidPin(pin)) {
                etNewPin.setError(getString(R.string.err_invalid_pin));
                return;
            }
            firebaseHelper.savePin(deviceId, pin, (success, msg) -> {
                if (success) {
                    prefsHelper.setDefaultPin(pin);
                    Toast.makeText(this, R.string.msg_pin_updated, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                }
            });
        });

        btnLogout.setOnClickListener(v -> {
            firebaseHelper.logout();
            prefsHelper.clearAll();
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
    }
}
