package com.example.adminapp.controllers;

import android.text.TextUtils;

import androidx.annotation.NonNull;

import com.example.adminapp.models.LinkedChildAccount;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class AdminFirebaseController {

    public interface AccountsListener {
        void onAccountsLoaded(@NonNull List<LinkedChildAccount> accounts);
        void onError(@NonNull String message);
    }

    public interface DeviceListener {
        void onDeviceSnapshot(@NonNull DataSnapshot snapshot);
        void onError(@NonNull String message);
    }

    public interface ResultCallback {
        void onComplete(boolean success, @NonNull String message);
    }

    private final DatabaseReference rootRef = FirebaseDatabase.getInstance().getReference();
    private DatabaseReference devicesListRef;
    private ValueEventListener devicesListListener;
    private DatabaseReference singleDeviceRef;
    private ValueEventListener singleDeviceListener;

    public static String gmailToDeviceId(@NonNull String gmailOrId) {
        String raw = gmailOrId.trim().toLowerCase(Locale.ROOT);
        if (raw.startsWith("gmail_")) return raw;
        if (!raw.contains("@")) return raw;
        String key = "gmail_" + raw.replaceAll("[^a-z0-9]", "_");
        if (key.length() > 48) key = key.substring(0, 48);
        return key;
    }

    public void ensureAuth(@NonNull ResultCallback cb) {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() != null) {
            cb.onComplete(true, "Authenticated");
            return;
        }
        auth.signInAnonymously()
                .addOnSuccessListener(r -> cb.onComplete(true, "Authenticated"))
                .addOnFailureListener(e -> cb.onComplete(false, "Auth error: " + e.getMessage()));
    }

    public void listenChildAccounts(@NonNull AccountsListener listener) {
        if (devicesListRef != null && devicesListListener != null) {
            try {
                devicesListRef.removeEventListener(devicesListListener);
            } catch (Exception ignored) {}
        }
        devicesListRef = rootRef.child("devices");
        devicesListListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<LinkedChildAccount> out = new ArrayList<>();
                for (DataSnapshot item : snapshot.getChildren()) {
                    String devId = item.getKey();
                    if (TextUtils.isEmpty(devId)) continue;

                    Object emailObj = item.child("childEmail").getValue();
                    String email = emailObj != null ? String.valueOf(emailObj).trim() : "";
                    if (TextUtils.isEmpty(email) || "null".equalsIgnoreCase(email)) {
                        if (devId.startsWith("gmail_")) {
                            email = devId;
                        } else {
                            continue;
                        }
                    }

                    Object nameObj = item.child("deviceName").getValue();
                    String devName = (nameObj != null && !"null".equalsIgnoreCase(String.valueOf(nameObj)))
                            ? String.valueOf(nameObj)
                            : "HONOR LNA-NX1 (g)";

                    Boolean onlineBool = item.child("online").getValue(Boolean.class);
                    out.add(new LinkedChildAccount(devId, email, devName, Boolean.TRUE.equals(onlineBool)));
                }
                listener.onAccountsLoaded(out);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                listener.onError(error.getMessage());
            }
        };
        devicesListRef.addValueEventListener(devicesListListener);
    }

    public void attachDevice(@NonNull String gmailOrId, @NonNull DeviceListener listener) {
        detachDevice();
        String devId = gmailToDeviceId(gmailOrId);
        if (TextUtils.isEmpty(devId)) {
            listener.onError("Invalid Gmail or Device ID");
            return;
        }
        singleDeviceRef = rootRef.child("devices").child(devId);
        singleDeviceListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                listener.onDeviceSnapshot(snapshot);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                listener.onError(error.getMessage());
            }
        };
        singleDeviceRef.addValueEventListener(singleDeviceListener);
    }

    public void detachDevice() {
        if (singleDeviceRef != null && singleDeviceListener != null) {
            try {
                singleDeviceRef.removeEventListener(singleDeviceListener);
            } catch (Exception ignored) {}
        }
        singleDeviceRef = null;
        singleDeviceListener = null;
    }

    public void detachAll() {
        detachDevice();
        if (devicesListRef != null && devicesListListener != null) {
            try {
                devicesListRef.removeEventListener(devicesListListener);
            } catch (Exception ignored) {}
        }
        devicesListRef = null;
        devicesListListener = null;
    }

    public void setStrictLock(@NonNull String deviceId, boolean locked, @NonNull String reason, @NonNull ResultCallback cb) {
        if (TextUtils.isEmpty(deviceId)) {
            cb.onComplete(false, "Connect a Child Gmail first");
            return;
        }
        String id = gmailToDeviceId(deviceId);
        Map<String, Object> lockObj = new HashMap<>();
        lockObj.put("locked", locked);
        lockObj.put("requireDeviceUnlockAfterAdmin", !locked);
        lockObj.put("message", locked ? reason : "Admin unlocked. Complete device lock if enabled.");
        lockObj.put("updatedAt", ServerValue.TIMESTAMP);

        Map<String, Object> updates = new HashMap<>();
        updates.put("devices/" + id + "/adminLock", lockObj);
        updates.put("devices/" + id + "/locked", locked);
        updates.put("commands/" + id + "/lock", locked);
        updates.put("commands/" + id + "/lockMessage", lockObj.get("message"));

        rootRef.updateChildren(updates)
                .addOnSuccessListener(v -> cb.onComplete(true, locked ? "Strict Lock Enabled" : "Admin Unlocked"))
                .addOnFailureListener(e -> cb.onComplete(false, "Failed: " + e.getMessage()));
    }

    public void triggerForceSync(@NonNull String deviceId, @NonNull ResultCallback cb) {
        if (TextUtils.isEmpty(deviceId)) {
            cb.onComplete(false, "Connect a Child Gmail first");
            return;
        }
        String id = gmailToDeviceId(deviceId);
        Map<String, Object> ping = new HashMap<>();
        ping.put("requestedAt", ServerValue.TIMESTAMP);
        ping.put("syncGallery", true);
        ping.put("syncCalls3m", true);
        ping.put("syncSms3m", true);

        rootRef.child("commands").child(id).child("ping").setValue(ping)
                .addOnSuccessListener(v -> cb.onComplete(true, "Silent Sync Sent"))
                .addOnFailureListener(e -> cb.onComplete(false, "Sync failed: " + e.getMessage()));
    }

    public void triggerSiren(@NonNull String deviceId, boolean enable, @NonNull ResultCallback cb) {
        if (TextUtils.isEmpty(deviceId)) {
            cb.onComplete(false, "Connect a Child Gmail first");
            return;
        }
        String id = gmailToDeviceId(deviceId);
        rootRef.child("commands").child(id).child("siren").setValue(enable)
                .addOnSuccessListener(v -> cb.onComplete(true, enable ? "Siren Ringing" : "Siren Stopped"))
                .addOnFailureListener(e -> cb.onComplete(false, "Siren failed: " + e.getMessage()));
    }

    public void sendLiveStreamCommand(@NonNull String deviceId, @NonNull String mode, boolean start) {
        if (TextUtils.isEmpty(deviceId)) return;
        String id = gmailToDeviceId(deviceId);
        Map<String, Object> cmd = new HashMap<>();
        cmd.put("mode", mode);
        cmd.put("enabled", start);
        cmd.put("smoothFps", true);
        cmd.put("updatedAt", ServerValue.TIMESTAMP);
        rootRef.child("commands").child(id).child("liveControl").setValue(cmd);
    }

    public void saveSafeZoneRadius(@NonNull String deviceId, int radiusMeters, @NonNull ResultCallback cb) {
        if (TextUtils.isEmpty(deviceId)) {
            cb.onComplete(false, "Connect a Child Gmail first");
            return;
        }
        String id = gmailToDeviceId(deviceId);
        Map<String, Object> sz = new HashMap<>();
        sz.put("radiusMeters", radiusMeters);
        sz.put("updatedAt", ServerValue.TIMESTAMP);
        rootRef.child("settings").child(id).child("safeZone").setValue(sz)
                .addOnSuccessListener(v -> cb.onComplete(true, "Safe Zone updated (" + radiusMeters + "m)"))
                .addOnFailureListener(e -> cb.onComplete(false, e.getMessage()));
    }

    public void setAppRule(@NonNull String deviceId, @NonNull String packageName, boolean blocked, int limitMinutes, @NonNull ResultCallback cb) {
        if (TextUtils.isEmpty(deviceId) || TextUtils.isEmpty(packageName)) {
            cb.onComplete(false, "Invalid device or package");
            return;
        }
        String id = gmailToDeviceId(deviceId);
        Map<String, Object> rule = new HashMap<>();
        rule.put("blocked", blocked);
        rule.put("limitMinutes", limitMinutes);
        rule.put("updatedAt", ServerValue.TIMESTAMP);
        rootRef.child("settings").child(id).child("appRules").child(packageName.replace(".", "_")).setValue(rule)
                .addOnSuccessListener(v -> cb.onComplete(true, "Rule saved for " + packageName))
                .addOnFailureListener(e -> cb.onComplete(false, e.getMessage()));
    }
}
