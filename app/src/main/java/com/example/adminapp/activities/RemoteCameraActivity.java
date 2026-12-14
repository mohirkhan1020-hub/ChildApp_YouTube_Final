package com.example.adminapp.activities;

import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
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

import java.io.OutputStream;

public class RemoteCameraActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";

    private String deviceId = "";
    private String currentFacing = "BACK";
    private boolean isStreaming = false;
    private long lastSeq = 0L;
    private Bitmap latestBitmap = null;

    private FirebaseHelper firebaseHelper;
    private ImageView ivCameraPreview;
    private TextView tvCameraStatus;
    private ProgressBar progressCamera;
    private MaterialButton btnToggleCamera, btnSwitchFacing, btnSnapshot;

    private ValueEventListener frameListener, statusListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_remote_camera);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        if (TextUtils.isEmpty(deviceId)) {
            finish();
            return;
        }

        firebaseHelper = new FirebaseHelper(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbarRemoteCamera);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        toolbar.setNavigationOnClickListener(v -> finish());

        ivCameraPreview = findViewById(R.id.ivCameraPreview);
        tvCameraStatus = findViewById(R.id.tvCameraStatus);
        progressCamera = findViewById(R.id.progressCamera);
        btnToggleCamera = findViewById(R.id.btnToggleCamera);
        btnSwitchFacing = findViewById(R.id.btnSwitchFacing);
        btnSnapshot = findViewById(R.id.btnCameraSnapshot);

        btnToggleCamera.setOnClickListener(v -> {
            if (isStreaming) stopCamera();
            else startCamera();
        });

        btnSwitchFacing.setOnClickListener(v -> {
            currentFacing = "BACK".equals(currentFacing) ? "FRONT" : "BACK";
            btnSwitchFacing.setText("Switch (" + currentFacing + ")");
            if (isStreaming) {
                firebaseHelper.sendCameraCommand(deviceId, true, currentFacing, null);
            }
        });

        btnSnapshot.setOnClickListener(v -> saveSnapshot());

        attachListeners();
        startCamera();
    }

    private void startCamera() {
        isStreaming = true;
        progressCamera.setVisibility(View.VISIBLE);
        tvCameraStatus.setText("Connecting to child " + currentFacing + " camera...");
        btnToggleCamera.setText("Stop Camera");
        firebaseHelper.sendCameraCommand(deviceId, true, currentFacing, (ok, msg) -> {
            if (!ok && !isFinishing()) {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void stopCamera() {
        isStreaming = false;
        progressCamera.setVisibility(View.GONE);
        tvCameraStatus.setText("Camera stopped");
        btnToggleCamera.setText("Start Camera");
        firebaseHelper.sendCameraCommand(deviceId, false, currentFacing, null);
    }

    private void attachListeners() {
        frameListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists() || isFinishing() || isDestroyed()) return;
                String b64 = snapshot.child("data").getValue(String.class);
                Long seqObj = snapshot.child("seq").getValue(Long.class);
                long seq = seqObj != null ? seqObj : 0L;
                if (TextUtils.isEmpty(b64) || seq <= lastSeq) return;
                lastSeq = seq;

                try {
                    byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
                    Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    if (bmp != null) {
                        latestBitmap = bmp;
                        ivCameraPreview.setImageBitmap(bmp);
                        progressCamera.setVisibility(View.GONE);
                    }
                } catch (Exception ignored) {}
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToLiveStream(deviceId, "camera", frameListener);

        statusListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists() || isFinishing() || isDestroyed()) return;
                String status = snapshot.child("status").getValue(String.class);
                String info = snapshot.child("info").getValue(String.class);
                if (!TextUtils.isEmpty(status)) {
                    tvCameraStatus.setText(status + (!TextUtils.isEmpty(info) ? " • " + info : ""));
                    if ("ERROR".equalsIgnoreCase(status)) {
                        progressCamera.setVisibility(View.GONE);
                    }
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToLiveStatus(deviceId, "camera", statusListener);
    }

    private void saveSnapshot() {
        if (latestBitmap == null || latestBitmap.isRecycled()) {
            Toast.makeText(this, "No camera frame available yet", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, "ChildCam_" + System.currentTimeMillis() + ".jpg");
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AdminGuard");
            }
            Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri != null) {
                try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                    if (os != null) {
                        latestBitmap.compress(Bitmap.CompressFormat.JPEG, 90, os);
                        Toast.makeText(this, "Snapshot saved to Pictures/AdminGuard", Toast.LENGTH_SHORT).show();
                        return;
                    }
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Failed to save snapshot: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        if (isStreaming) {
            firebaseHelper.sendCameraCommand(deviceId, false, currentFacing, null);
        }
        if (frameListener != null) firebaseHelper.removeLiveStreamListener(deviceId, "camera", frameListener);
        if (statusListener != null) firebaseHelper.removeLiveStatusListener(deviceId, "camera", statusListener);
        super.onDestroy();
    }
}
