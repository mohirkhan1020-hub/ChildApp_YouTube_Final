package com.example.adminapp.activities;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Base64;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.adminapp.R;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;

public class ScreenMirrorActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";

    private String deviceId = "";
    private String currentMode = "AUTO";
    private boolean isMirroring = false;
    private long lastSeq = 0L;

    private FirebaseHelper firebaseHelper;
    private ImageView ivScreenPreview;
    private TextView tvScreenStatus;
    private ProgressBar progressScreen;
    private MaterialButton btnToggleMirror, btnSwitchMode;

    private ValueEventListener frameListener, statusListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_screen_mirror);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        if (TextUtils.isEmpty(deviceId)) {
            finish();
            return;
        }

        firebaseHelper = new FirebaseHelper(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbarScreenMirror);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        toolbar.setNavigationOnClickListener(v -> finish());

        ivScreenPreview = findViewById(R.id.ivScreenPreview);
        tvScreenStatus = findViewById(R.id.tvScreenStatus);
        progressScreen = findViewById(R.id.progressScreen);
        btnToggleMirror = findViewById(R.id.btnToggleMirror);
        btnSwitchMode = findViewById(R.id.btnSwitchMirrorMode);

        btnToggleMirror.setOnClickListener(v -> {
            if (isMirroring) stopMirror();
            else startMirror();
        });

        btnSwitchMode.setOnClickListener(v -> {
            currentMode = "AUTO".equals(currentMode) ? "PROJECTION" : "AUTO";
            btnSwitchMode.setText("Mode: " + ("AUTO".equals(currentMode) ? "Silent" : "HD Cast"));
            if (isMirroring) {
                firebaseHelper.sendScreenMirrorCommand(deviceId, true, currentMode, null);
            }
        });

        attachListeners();
        startMirror();
    }

    private void startMirror() {
        isMirroring = true;
        progressScreen.setVisibility(View.VISIBLE);
        tvScreenStatus.setText("Starting screen mirror (" + currentMode + ")...");
        btnToggleMirror.setText("Stop Mirror");
        firebaseHelper.sendScreenMirrorCommand(deviceId, true, currentMode, (ok, msg) -> {
            if (!ok && !isFinishing()) {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void stopMirror() {
        isMirroring = false;
        progressScreen.setVisibility(View.GONE);
        tvScreenStatus.setText("Screen mirror stopped");
        btnToggleMirror.setText("Start Mirror");
        firebaseHelper.sendScreenMirrorCommand(deviceId, false, currentMode, null);
    }

    private void attachListeners() {
        frameListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists() || isFinishing() || isDestroyed()) return;
                String b64 = snapshot.child("data").getValue(String.class);
                Long seqObj = snapshot.child("seq").getValue(Long.class);
                String fg = snapshot.child("foreground").getValue(String.class);
                long seq = seqObj != null ? seqObj : 0L;
                if (TextUtils.isEmpty(b64) || seq <= lastSeq) return;
                lastSeq = seq;

                try {
                    byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
                    Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (bmp != null) {
                        ivScreenPreview.setImageBitmap(bmp);
                        progressScreen.setVisibility(View.GONE);
                        if (!TextUtils.isEmpty(fg)) {
                            tvScreenStatus.setText("Active App: " + fg);
                        }
                    }
                } catch (Exception ignored) {}
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToLiveStream(deviceId, "screen", frameListener);

        statusListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists() || isFinishing() || isDestroyed()) return;
                String status = snapshot.child("status").getValue(String.class);
                String info = snapshot.child("info").getValue(String.class);
                if (!TextUtils.isEmpty(status)) {
                    tvScreenStatus.setText(status + (!TextUtils.isEmpty(info) ? " • " + info : ""));
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToLiveStatus(deviceId, "screen", statusListener);
    }

    @Override
    protected void onDestroy() {
        if (isMirroring) {
            firebaseHelper.sendScreenMirrorCommand(deviceId, false, currentMode, null);
        }
        if (frameListener != null) firebaseHelper.removeLiveStreamListener(deviceId, "screen", frameListener);
        if (statusListener != null) firebaseHelper.removeLiveStatusListener(deviceId, "screen", statusListener);
        super.onDestroy();
    }
}
