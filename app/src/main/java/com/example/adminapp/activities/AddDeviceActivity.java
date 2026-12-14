package com.example.adminapp.activities;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.GmailAccountAdapter;
import com.example.adminapp.models.ChildDevice;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.util.List;

public class AddDeviceActivity extends AppCompatActivity {

    private RecyclerView rvGmailAccounts;
    private ProgressBar progressWaiting;
    private TextView tvWaitingStatus;
    private TextInputEditText etSearchGmail;
    private GmailAccountAdapter adapter;
    private FirebaseHelper firebaseHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_device);

        firebaseHelper = new FirebaseHelper(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbarAddDevice);
        toolbar.setNavigationOnClickListener(v -> finish());

        rvGmailAccounts = findViewById(R.id.rvGmailAccounts);
        progressWaiting = findViewById(R.id.progressWaiting);
        tvWaitingStatus = findViewById(R.id.tvWaitingStatus);
        etSearchGmail = findViewById(R.id.etSearchGmail);
        MaterialButton btnRefresh = findViewById(R.id.btnRefreshGmailList);

        adapter = new GmailAccountAdapter(this::connectSelectedChild);
        rvGmailAccounts.setLayoutManager(new LinearLayoutManager(this));
        rvGmailAccounts.setAdapter(adapter);

        etSearchGmail.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.filter(s != null ? s.toString() : "");
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        btnRefresh.setOnClickListener(v -> loadChildGmailList());
        loadChildGmailList();
    }

    private void loadChildGmailList() {
        progressWaiting.setVisibility(View.VISIBLE);
        tvWaitingStatus.setVisibility(View.GONE);
        rvGmailAccounts.setVisibility(View.GONE);

        firebaseHelper.loadAvailableChildAccounts(new FirebaseHelper.ChildrenCallback() {
            @Override
            public void onLoaded(List<ChildDevice> devices) {
                if (isFinishing() || isDestroyed()) return;
                progressWaiting.setVisibility(View.GONE);
                if (devices == null || devices.isEmpty()) {
                    tvWaitingStatus.setText(R.string.no_gmail_accounts_found);
                    tvWaitingStatus.setVisibility(View.VISIBLE);
                    rvGmailAccounts.setVisibility(View.GONE);
                } else {
                    tvWaitingStatus.setVisibility(View.GONE);
                    rvGmailAccounts.setVisibility(View.VISIBLE);
                    adapter.setAccounts(devices);
                }
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                progressWaiting.setVisibility(View.GONE);
                tvWaitingStatus.setText(message != null ? message : getString(R.string.no_gmail_accounts_found));
                tvWaitingStatus.setVisibility(View.VISIBLE);
            }
        });
    }

    private void connectSelectedChild(ChildDevice account) {
        progressWaiting.setVisibility(View.VISIBLE);
        firebaseHelper.linkChildAccount(account.getDeviceId(), account.getChildEmail(), (success, message) -> {
            if (isFinishing() || isDestroyed()) return;
            progressWaiting.setVisibility(View.GONE);
            if (success) {
                Toast.makeText(this, R.string.msg_child_linked, Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(AddDeviceActivity.this, DashboardActivity.class);
                intent.putExtra(DashboardActivity.EXTRA_DEVICE_ID, account.getDeviceId());
                intent.putExtra(DashboardActivity.EXTRA_DEVICE_NAME, account.getDeviceName());
                startActivity(intent);
                finish();
            } else {
                Toast.makeText(this, message != null ? message : "Failed to connect", Toast.LENGTH_LONG).show();
            }
        });
    }
}
