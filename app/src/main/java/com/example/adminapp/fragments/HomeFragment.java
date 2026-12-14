package com.example.adminapp.fragments;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.adminapp.R;
import com.example.adminapp.activities.CallMonitorActivity;
import com.example.adminapp.activities.ChatMonitorActivity;
import com.example.adminapp.activities.DashboardActivity;
import com.example.adminapp.activities.FlaggedImagesActivity;
import com.example.adminapp.activities.LocationMapActivity;
import com.example.adminapp.activities.NotificationsMonitorActivity;
import com.example.adminapp.activities.OneWayAudioActivity;
import com.example.adminapp.activities.RemoteCameraActivity;
import com.example.adminapp.activities.ScreenMirrorActivity;
import com.example.adminapp.activities.SocialAlertsActivity;
import com.example.adminapp.activities.TodaysEventsActivity;
import com.example.adminapp.activities.WebSafetyActivity;
import com.example.adminapp.activities.YoutubeMonitorActivity;
import com.example.adminapp.models.UnlockRequest;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class HomeFragment extends Fragment {

    private static final String ARG_ID = "arg_id";
    private static final String ARG_NAME = "arg_name";

    private String deviceId = "";
    private String deviceName = "Child Device";
    private TextView tvChildNameHeader, tvChildStatusBadge, tvCurrentLimitSummary;
    private TextView tvTelemetryStatus, tvTodayScreenTime, tvLiveLocPreview, tvRequestTitle;
    private TextView tvInstantBlockStatus;
    private MaterialCardView cardTimeRequest, cardInstantBlock;
    private FirebaseHelper firebaseHelper;
    private ValueEventListener deviceListener, requestListener, instantBlockListener;
    private UnlockRequest pendingRequest = null;
    private boolean instantBlockEnabled = false;

    private MaterialCardView cardAppApproval;
    private TextView tvAppApprovalTitle;
    private DatabaseReference appApprovalsRef;
    private ValueEventListener appApprovalsListener;
    private String pendingAppKey = "";
    private String pendingAppPackage = "";
    private String pendingAppName = "";

    public static HomeFragment newInstance(String deviceId, String deviceName) {
        HomeFragment f = new HomeFragment();
        Bundle b = new Bundle();
        b.putString(ARG_ID, deviceId);
        b.putString(ARG_NAME, deviceName);
        f.setArguments(b);
        return f;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getArguments() != null) {
            deviceId = getArguments().getString(ARG_ID, "");
            deviceName = getArguments().getString(ARG_NAME, "Child Device");
        }

        firebaseHelper = new FirebaseHelper(requireContext());
        tvChildNameHeader = view.findViewById(R.id.tvChildNameHeader);
        tvChildStatusBadge = view.findViewById(R.id.tvChildStatusBadge);
        tvCurrentLimitSummary = view.findViewById(R.id.tvCurrentLimitSummary);
        tvTelemetryStatus = view.findViewById(R.id.tvTelemetryStatus);
        tvTodayScreenTime = view.findViewById(R.id.tvTodayScreenTime);
        tvLiveLocPreview = view.findViewById(R.id.tvLiveLocPreview);
        cardTimeRequest = view.findViewById(R.id.cardTimeRequest);
        tvRequestTitle = view.findViewById(R.id.tvRequestTitle);
        MaterialButton btnApproveRequest = view.findViewById(R.id.btnApproveRequest);
        MaterialButton btnRejectRequest = view.findViewById(R.id.btnRejectRequest);

        cardAppApproval = view.findViewById(R.id.cardAppApproval);
        tvAppApprovalTitle = view.findViewById(R.id.tvAppApprovalTitle);
        MaterialButton btnApproveApp = view.findViewById(R.id.btnApproveApp);
        MaterialButton btnRejectApp = view.findViewById(R.id.btnRejectApp);

        tvChildNameHeader.setText(deviceName);

        MaterialCardView cardLockNow = view.findViewById(R.id.cardLockNow);
        MaterialCardView cardTimeLimit = view.findViewById(R.id.cardTimeLimit);
        MaterialCardView cardBlockApps = view.findViewById(R.id.cardBlockApps);
        MaterialCardView cardViewReport = view.findViewById(R.id.cardViewReport);
        MaterialCardView cardRingSiren = view.findViewById(R.id.cardRingSiren);
        MaterialCardView cardLiveLocation = view.findViewById(R.id.cardLiveLocation);
        MaterialCardView cardChatMonitor = view.findViewById(R.id.cardChatMonitor);
        MaterialCardView cardWebSafety = view.findViewById(R.id.cardWebSafety);
        MaterialCardView cardCallMonitor = view.findViewById(R.id.cardCallMonitor);
        MaterialCardView cardYoutubeMonitor = view.findViewById(R.id.cardYoutubeMonitor);

        // New cards injected in fragment_home.xml
        cardInstantBlock = view.findViewById(R.id.cardInstantBlock);
        tvInstantBlockStatus = view.findViewById(R.id.tvInstantBlockStatus);
        MaterialCardView cardTodaysEvents = view.findViewById(R.id.cardTodaysEvents);
        MaterialCardView cardRemoteCamera = view.findViewById(R.id.cardRemoteCamera);
        MaterialCardView cardScreenMirror = view.findViewById(R.id.cardScreenMirror);
        MaterialCardView cardOneWayAudio = view.findViewById(R.id.cardOneWayAudio);
        MaterialCardView cardNotifications = view.findViewById(R.id.cardNotifications);
        MaterialCardView cardSocialAlerts = view.findViewById(R.id.cardSocialAlerts);
        MaterialCardView cardFlaggedImages = view.findViewById(R.id.cardFlaggedImages);

        cardLockNow.setOnClickListener(v -> confirmRemoteLock());
        cardTimeLimit.setOnClickListener(v -> {
            if (getActivity() instanceof DashboardActivity) ((DashboardActivity) getActivity()).openTimeLimitScreen();
        });
        cardBlockApps.setOnClickListener(v -> {
            if (getActivity() instanceof DashboardActivity) ((DashboardActivity) getActivity()).switchTab(R.id.nav_apps);
        });
        cardViewReport.setOnClickListener(v -> {
            if (getActivity() instanceof DashboardActivity) ((DashboardActivity) getActivity()).switchTab(R.id.nav_reports);
        });

        cardRingSiren.setOnClickListener(v ->
                firebaseHelper.sendRemoteSiren(deviceId, (ok, msg) -> {
                    if (isAdded()) {
                        Toast.makeText(requireContext(),
                                ok ? getString(R.string.msg_siren_sent) : msg, Toast.LENGTH_SHORT).show();
                    }
                }));

        cardLiveLocation.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), LocationMapActivity.class);
            intent.putExtra(DashboardActivity.EXTRA_DEVICE_ID, deviceId);
            intent.putExtra(DashboardActivity.EXTRA_DEVICE_NAME, deviceName);
            startActivity(intent);
        });

        cardChatMonitor.setOnClickListener(v -> openActivity(ChatMonitorActivity.class, ChatMonitorActivity.EXTRA_DEVICE_ID));
        cardWebSafety.setOnClickListener(v -> openActivity(WebSafetyActivity.class, WebSafetyActivity.EXTRA_DEVICE_ID));
        cardCallMonitor.setOnClickListener(v -> openActivity(CallMonitorActivity.class, CallMonitorActivity.EXTRA_DEVICE_ID));
        cardYoutubeMonitor.setOnClickListener(v -> openActivity(YoutubeMonitorActivity.class, YoutubeMonitorActivity.EXTRA_DEVICE_ID));

        if (cardInstantBlock != null) {
            cardInstantBlock.setOnClickListener(v -> toggleInstantBlock());
        }
        if (cardTodaysEvents != null) {
            cardTodaysEvents.setOnClickListener(v -> openActivity(TodaysEventsActivity.class, TodaysEventsActivity.EXTRA_DEVICE_ID));
        }
        if (cardRemoteCamera != null) {
            cardRemoteCamera.setOnClickListener(v -> openActivity(RemoteCameraActivity.class, RemoteCameraActivity.EXTRA_DEVICE_ID));
        }
        if (cardScreenMirror != null) {
            cardScreenMirror.setOnClickListener(v -> openActivity(ScreenMirrorActivity.class, ScreenMirrorActivity.EXTRA_DEVICE_ID));
        }
        if (cardOneWayAudio != null) {
            cardOneWayAudio.setOnClickListener(v -> openActivity(OneWayAudioActivity.class, OneWayAudioActivity.EXTRA_DEVICE_ID));
        }
        if (cardNotifications != null) {
            cardNotifications.setOnClickListener(v -> openActivity(NotificationsMonitorActivity.class, NotificationsMonitorActivity.EXTRA_DEVICE_ID));
        }
        if (cardSocialAlerts != null) {
            cardSocialAlerts.setOnClickListener(v -> openActivity(SocialAlertsActivity.class, SocialAlertsActivity.EXTRA_DEVICE_ID));
        }
        if (cardFlaggedImages != null) {
            cardFlaggedImages.setOnClickListener(v -> openActivity(FlaggedImagesActivity.class, FlaggedImagesActivity.EXTRA_DEVICE_ID));
        }

        btnApproveRequest.setOnClickListener(v -> handlePendingRequest(true));
        btnRejectRequest.setOnClickListener(v -> handlePendingRequest(false));
        btnApproveApp.setOnClickListener(v -> handleAppApproval(true));
        btnRejectApp.setOnClickListener(v -> handleAppApproval(false));

        loadSummaryAndStatus();
        listenForPendingRequests();
        listenForPendingAppApprovals();
        listenToInstantBlock();
    }

    private void openActivity(Class<?> cls, String extraKey) {
        if (!isAdded() || getContext() == null) return;
        Intent intent = new Intent(requireContext(), cls);
        intent.putExtra(extraKey, deviceId);
        startActivity(intent);
    }

    private void toggleInstantBlock() {
        boolean nextState = !instantBlockEnabled;
        firebaseHelper.sendInstantBlock(deviceId, nextState, (ok, msg) -> {
            if (isAdded()) {
                Toast.makeText(requireContext(),
                        ok ? (nextState ? "Device Instant Blocked!" : "Instant Block Lifted") : msg,
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void listenToInstantBlock() {
        instantBlockListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                instantBlockEnabled = Boolean.TRUE.equals(snapshot.getValue(Boolean.class));
                if (tvInstantBlockStatus != null && cardInstantBlock != null) {
                    if (instantBlockEnabled) {
                        tvInstantBlockStatus.setText("🔒 INSTANT BLOCK ACTIVE (Tap to Unblock)");
                        cardInstantBlock.setCardBackgroundColor(0xFFFEE2E2);
                    } else {
                        tvInstantBlockStatus.setText("⚡ Instant Block All Apps (Tap to Freeze Phone)");
                        cardInstantBlock.setCardBackgroundColor(0xFFFFFFFF);
                    }
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToInstantBlock(deviceId, instantBlockListener);
    }

    private void listenForPendingAppApprovals() {
        if (TextUtils.isEmpty(deviceId)) return;
        appApprovalsRef = FirebaseDatabase.getInstance().getReference("requests")
                .child(deviceId).child("appApprovals");

        appApprovalsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                String foundKey = "";
                String foundPkg = "";
                String foundName = "";

                for (DataSnapshot c : snapshot.getChildren()) {
                    String status = c.child("status").getValue(String.class);
                    if ("PENDING".equals(status) && c.getKey() != null) {
                        foundKey = c.getKey();
                        foundPkg = c.child("packageName").getValue(String.class);
                        foundName = c.child("appName").getValue(String.class);
                        break;
                    }
                }

                pendingAppKey = foundKey;
                pendingAppPackage = foundPkg != null ? foundPkg : "";
                pendingAppName = foundName != null ? foundName : pendingAppPackage;

                if (!TextUtils.isEmpty(pendingAppKey)) {
                    cardAppApproval.setVisibility(View.VISIBLE);
                    tvAppApprovalTitle.setText("New App Installed: " + pendingAppName);
                } else {
                    cardAppApproval.setVisibility(View.GONE);
                }
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        appApprovalsRef.addValueEventListener(appApprovalsListener);
    }

    private void handleAppApproval(boolean allow) {
        if (TextUtils.isEmpty(pendingAppKey)) return;

        final String targetPkg = pendingAppPackage;
        final String targetName = pendingAppName;

        DatabaseReference blockedRef = FirebaseDatabase.getInstance().getReference("settings")
                .child(deviceId).child("blockedApps");

        if (allow) {
            appApprovalsRef.child(pendingAppKey).child("status").setValue("APPROVED");
            blockedRef.addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    Set<String> set = FirebaseHelper.parseStringSet(snapshot);
                    set.remove(targetPkg);
                    blockedRef.setValue(new ArrayList<>(set));
                }
                @Override public void onCancelled(@NonNull DatabaseError error) {}
            });
            Toast.makeText(requireContext(), targetName + " allowed!", Toast.LENGTH_SHORT).show();
        } else {
            appApprovalsRef.child(pendingAppKey).child("status").setValue("REJECTED");
            blockedRef.addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    Set<String> set = FirebaseHelper.parseStringSet(snapshot);
                    if (!TextUtils.isEmpty(targetPkg)) {
                        set.add(targetPkg);
                        blockedRef.setValue(new ArrayList<>(set));
                    }
                }
                @Override public void onCancelled(@NonNull DatabaseError error) {}
            });
            Toast.makeText(requireContext(), targetName + " blocked!", Toast.LENGTH_SHORT).show();
        }
    }

    private void handlePendingRequest(boolean approve) {
        if (pendingRequest == null) return;
        firebaseHelper.respondToTimeRequest(deviceId, pendingRequest.getRequestId(), approve, (ok, msg) -> {
            if (isAdded() && ok) {
                Toast.makeText(requireContext(),
                        approve ? R.string.msg_request_approved : R.string.msg_request_rejected,
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void listenForPendingRequests() {
        requestListener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                UnlockRequest found = null;
                for (DataSnapshot c : snapshot.getChildren()) {
                    if ("appApprovals".equals(c.getKey())) continue;
                    UnlockRequest r = c.getValue(UnlockRequest.class);
                    if (r != null && "PENDING".equals(r.getStatus())) {
                        r.setRequestId(c.getKey());
                        found = r;
                    }
                }
                pendingRequest = found;
                if (found != null) {
                    cardTimeRequest.setVisibility(View.VISIBLE);
                    tvRequestTitle.setText(getString(R.string.request_pending_title, found.getAppName()));
                } else {
                    cardTimeRequest.setVisibility(View.GONE);
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToTimeRequests(deviceId, requestListener);
    }

    private void loadSummaryAndStatus() {
        firebaseHelper.sendWakeUpPing(deviceId);
        firebaseHelper.fetchSettings(deviceId, (limitMin, start, end, pin) -> {
            if (!isAdded()) return;
            tvCurrentLimitSummary.setText("Limit: " + limitMin + "m • " + start + "-" + end);
        });

        deviceListener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                String name = snapshot.child("deviceName").getValue(String.class);
                if (name != null) {
                    deviceName = name;
                    tvChildNameHeader.setText(name);
                }
                Boolean onlineFlag = snapshot.child("online").getValue(Boolean.class);
                Long lastSeen = snapshot.child("lastSeen").getValue(Long.class);
                boolean online = Boolean.TRUE.equals(onlineFlag)
                        || (lastSeen != null && (System.currentTimeMillis() - lastSeen) < 15 * 60 * 1000L);

                tvChildStatusBadge.setText(online ? R.string.status_online : R.string.status_offline);
                tvChildStatusBadge.setBackgroundResource(online ? R.drawable.bg_badge_online : R.drawable.bg_badge_offline);
                tvChildStatusBadge.setTextColor(ContextCompat.getColor(
                        requireContext(), online ? R.color.colorAccent : R.color.colorOfflineGray));

                DataSnapshot tel = snapshot.child("telemetry");
                if (tel.exists()) {
                    Object batObj = tel.child("battery").getValue();
                    int bat = batObj instanceof Number ? ((Number) batObj).intValue() : -1;
                    boolean charging = Boolean.TRUE.equals(tel.child("charging").getValue(Boolean.class));
                    String net = tel.child("network").getValue(String.class);
                    if (bat >= 0) {
                        tvTelemetryStatus.setText(getString(R.string.telemetry_format,
                                bat, charging ? "⚡" : "", net != null ? net : "Online"));
                    }
                }

                String todayKey = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                DataSnapshot usageSnap = snapshot.child("usage").child(todayKey);
                long totalMins = 0L;
                for (DataSnapshot u : usageSnap.getChildren()) {
                    Object val = u.getValue();
                    if (val instanceof Number) {
                        totalMins += ((Number) val).longValue();
                    }
                }
                tvTodayScreenTime.setText(String.format(Locale.getDefault(), "%dh %02dm", totalMins / 60, totalMins % 60));

                DataSnapshot locSnap = snapshot.child("location");
                if (locSnap.exists()) {
                    Object latObj = locSnap.child("lat").getValue();
                    Object lngObj = locSnap.child("lng").getValue();
                    if (latObj instanceof Number && lngObj instanceof Number) {
                        double lat = ((Number) latObj).doubleValue();
                        double lng = ((Number) lngObj).doubleValue();
                        tvLiveLocPreview.setText(String.format(Locale.US, "GPS: %.4f, %.4f • Tap for map", lat, lng));
                    }
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToDevice(deviceId, deviceListener);
    }

    private void confirmRemoteLock() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.confirm_lock_title)
                .setMessage(getString(R.string.confirm_lock_msg, deviceName))
                .setPositiveButton(android.R.string.ok, (d, w) ->
                        firebaseHelper.sendRemoteLock(deviceId, (ok, msg) -> {
                            if (isAdded()) {
                                Toast.makeText(requireContext(),
                                        ok ? getString(R.string.msg_lock_sent) : msg,
                                        Toast.LENGTH_SHORT).show();
                            }
                        }))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override
    public void onDestroyView() {
        if (deviceListener != null) {
            firebaseHelper.removeDeviceListener(deviceId, deviceListener);
            deviceListener = null;
        }
        if (requestListener != null) {
            firebaseHelper.removeTimeRequestsListener(deviceId, requestListener);
            requestListener = null;
        }
        if (instantBlockListener != null) {
            firebaseHelper.removeInstantBlockListener(deviceId, instantBlockListener);
            instantBlockListener = null;
        }
        if (appApprovalsRef != null && appApprovalsListener != null) {
            appApprovalsRef.removeEventListener(appApprovalsListener);
            appApprovalsListener = null;
        }
        super.onDestroyView();
    }
}
