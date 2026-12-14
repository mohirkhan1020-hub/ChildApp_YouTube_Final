package com.example.childapp.services;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.childapp.utils.PrefsHelper;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class StrictAdminLockService extends Service {

    private WindowManager windowManager;
    private View overlayView;
    private TextView tvLockMessage;
    private DatabaseReference lockRef;
    private ValueEventListener lockListener;
    private boolean isLocked = false;

    public static void startOrUpdate(@NonNull Context context) {
        try {
            Context appCtx = context.getApplicationContext();
            appCtx.startService(new Intent(appCtx, StrictAdminLockService.class));
        } catch (Throwable ignored) {}
    }

    @Override
    public void onCreate() {
        super.onCreate();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        PrefsHelper prefs = new PrefsHelper(this);
        String devId = prefs.getDeviceId();
        if (!TextUtils.isEmpty(devId)) {
            lockRef = FirebaseDatabase.getInstance()
                    .getReference("devices")
                    .child(devId)
                    .child("adminLock");
            lockListener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot s) {
                    Boolean lockedVal = s.child("locked").getValue(Boolean.class);
                    Object msgObj = s.child("message").getValue();
                    String msg = msgObj != null ? String.valueOf(msgObj) : "Locked by Admin.";
                    updateLockState(Boolean.TRUE.equals(lockedVal), msg);
                }

                @Override
                public void onCancelled(@NonNull DatabaseError e) {}
            };
            lockRef.addValueEventListener(lockListener);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    private synchronized void updateLockState(boolean locked, String message) {
        this.isLocked = locked;
        if (!locked) {
            removeOverlay();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            return;
        }
        if (overlayView == null && windowManager != null) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setBackgroundColor(Color.parseColor("#E60B0B0F"));
            box.setPadding(36, 36, 36, 36);

            TextView title = new TextView(this);
            title.setText("Device Locked by Admin");
            title.setTextColor(Color.WHITE);
            title.setTextSize(20f);
            title.setGravity(Gravity.CENTER);
            box.addView(title);

            tvLockMessage = new TextView(this);
            tvLockMessage.setText(message);
            tvLockMessage.setTextColor(Color.parseColor("#E5E7EB"));
            tvLockMessage.setTextSize(14f);
            tvLockMessage.setGravity(Gravity.CENTER);
            tvLockMessage.setPadding(0, 16, 0, 0);
            box.addView(tvLockMessage);

            int typeFlag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;

            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    typeFlag,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                    PixelFormat.TRANSLUCENT
            );
            params.gravity = Gravity.CENTER;

            overlayView = box;
            try {
                windowManager.addView(overlayView, params);
            } catch (Throwable ignored) {
                overlayView = null;
            }
        } else if (tvLockMessage != null) {
            tvLockMessage.setText(message);
        }
    }

    private synchronized void removeOverlay() {
        if (overlayView != null && windowManager != null) {
            try {
                windowManager.removeView(overlayView);
            } catch (Throwable ignored) {}
            overlayView = null;
            tvLockMessage = null;
        }
    }

    @Override
    public void onDestroy() {
        removeOverlay();
        if (lockRef != null && lockListener != null) {
            try {
                lockRef.removeEventListener(lockListener);
            } catch (Throwable ignored) {}
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
