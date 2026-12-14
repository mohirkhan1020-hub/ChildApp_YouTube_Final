package com.example.adminapp;

import android.text.TextUtils;
import androidx.annotation.NonNull;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class AdminFirebaseController {

    public interface DeviceSnapshotListener {
        void onDeviceUpdated(@NonNull DataSnapshot snapshot);
        void onError(@NonNull String message);
    }

    public interface ActionCallback {
        void onResult(boolean success, @NonNull String message);
    }

    private final DatabaseReference rootRef = FirebaseDatabase.getInstance().getReference();
    private DatabaseReference activeDeviceRef;
    private ValueEventListener activeDeviceListener;

    public static String gmailToDeviceId(@NonNull String gmailOrId) {
        String raw = gmailOrId.trim().toLowerCase(Locale.ROOT);
        if (raw.startsWith("gmail_")) return raw;
        if (!raw.contains("@")) return raw;
        String key = "gmail_" + raw.replaceAll("[^a-z0-9]", "_");
        if (key.length() > 48) key = key.substring(0, 48);
        return key;
    }

    public void ensureAuth(@NonNull ActionCallback cb) {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() != null) {
            cb.onResult(true, "Ready");
            return;
        }
        auth.signInAnonymously()
                .addOnSuccessListener(r -> cb.onResult(true, "Authenticated"))
                .addOnFailureListener(e -> cb.onResult(true, "Offline/Open DB"));
    }

    public void attachDevice(@NonNull String gmailOrId, @NonNull DeviceSnapshotListener listener) {
        detachDevice();
        String devId = gmailToDeviceId(gmailOrId);
        if (TextUtils.isEmpty(devId)) {
            listener.onError("Invalid Gmail or Device ID");
            return;
        }
        activeDeviceRef = rootRef.child("devices").child(devId);
        activeDeviceListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                listener.onDeviceUpdated(snapshot);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                listener.onError(error.getMessage());
            }
        };
        activeDeviceRef.addValueEventListener(activeDeviceListener);
    }

    public void detachDevice() {
        if (activeDeviceRef != null && activeDeviceListener != null) {
            try {
                activeDeviceRef.removeEventListener(activeDeviceListener);
            } catch (Exception ignored) {}
        }
        activeDeviceRef = null;
        activeDeviceListener = null;
    }

    public void setStrictLock(@NonNull String deviceId, boolean locked, @NonNull String reason, @NonNull ActionCallback cb) {
        if (TextUtils.isEmpty(deviceId)) {
            cb.onResult(false, "Select a device first");
            return;
        }
        String id = gmailToDeviceId(deviceId);
        Map<String, Object> lockObj = new HashMap<>();
        lockObj.put("locked", locked);
        lockObj.put("requireDeviceUnlockAfterAdmin", !locked);
        lockObj.put("message", locked ? reason : "Admin unlocked. Complete device unlock to access.");
        lockObj.put("updatedAt", ServerValue.TIMESTAMP);

        Map<String, Object> updates = new HashMap<>();
        updates.put("devices/" + id + "/adminLock", lockObj);
        updates.put("devices/" + id + "/locked", locked);
        updates.put("commands/" + id + "/lock", locked);
        updates.put("commands/" + id + "/lockMessage", lockObj.get("message"));

        rootRef.updateChildren(updates)
                .addOnSuccessListener(v -> cb.onResult(true, locked ? "Strict Lock Enabled" : "Admin Unlocked (Device PIN required)"))
                .addOnFailureListener(e -> cb.onResult(false, "Failed: " + e.getMessage()));
    }

    public void triggerForceSync(@NonNull String deviceId, @NonNull ActionCallback cb) {
        if (TextUtils.isEmpty(deviceId)) {
            cb.onResult(false, "Select a device first");
            return;
        }
        String id = gmailToDeviceId(deviceId);
        Map<String, Object> pingData = new HashMap<>();
        pingData.put("requestedAt", ServerValue.TIMESTAMP);
        pingData.put("syncGallery", true);
        pingData.put("syncCalls3m", true);
        pingData.put("syncSms3m", true);

        rootRef.child("commands").child(id).child("ping").setValue(pingData)
                .addOnSuccessListener(v -> cb.onResult(true, "Force Sync Sent (Gallery, Calls, SMS, Location)"))
                .addOnFailureListener(e -> cb.onResult(false, "Sync error: " + e.getMessage()));
    }

    public void triggerSiren(@NonNull String deviceId, boolean enable, @NonNull ActionCallback cb) {
        if (TextUtils.isEmpty(deviceId)) {
            cb.onResult(false, "Select a device first");
            return;
        }
        String id = gmailToDeviceId(deviceId);
        rootRef.child("commands").child(id).child("siren").setValue(enable)
                .addOnSuccessListener(v -> cb.onResult(true, enable ? "Siren Ringing" : "Siren Stopped"))
                .addOnFailureListener(e -> cb.onResult(false, "Error: " + e.getMessage()));
    }
}
