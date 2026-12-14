package com.example.adminapp;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.adminapp.controllers.AdminFirebaseController;
import com.example.adminapp.models.LinkedChildAccount;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_ADMIN = "admin_command_prefs";
    private static final String KEY_GMAIL = "saved_child_gmail";

    private View layoutGmailDrawer;
    private EditText etSearchGmail;
    private LinearLayout layoutGmailChips;
    private TextView tvTopTitle, tvHeroDevice, tvHeroOnline, tvHeroTelemetry, tvScreenTime, tvScreenLimit, tvGpsCoords, tvLockSubtitle, tvSirenSubtitle, tvInspector;

    private AdminFirebaseController controller;
    private DataSnapshot snap;
    private final List<LinkedChildAccount> accounts = new ArrayList<>();
    private final Map<String, String> savedAppRuleMap = new HashMap<>();
    private String currentDeviceId = "";
    private boolean sirenOn = false;
    private boolean strictLocked = false;
    private boolean camStreamOn = false;
    private boolean screenStreamOn = false;
    private boolean audioStreamOn = false;
    private double lastLat = 29.2764;
    private double lastLng = 47.9572;
    private int safeRadiusMeters = 300;

    private ValueEventListener appRulesListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_full);

        controller = new AdminFirebaseController();
        bindViews();
        setupListeners();

        SharedPreferences sp = getSharedPreferences(PREFS_ADMIN, Context.MODE_PRIVATE);
        String saved = sp.getString(KEY_GMAIL, "");
        if (!TextUtils.isEmpty(saved)) {
            etSearchGmail.setText(saved);
        }

        controller.ensureAuth((ok, msg) -> {
            if (!ok) {
                tvInspector.setText("Firebase Auth issue: " + msg + "\nEnable Anonymous Sign-In in Firebase Console.");
            }
            controller.listenChildAccounts(new AdminFirebaseController.AccountsListener() {
                @Override
                public void onAccountsLoaded(@NonNull List<LinkedChildAccount> list) {
                    accounts.clear();
                    accounts.addAll(list);
                    rebuildGmailButtons(etSearchGmail.getText() != null ? etSearchGmail.getText().toString().trim() : "");
                }

                @Override
                public void onError(@NonNull String message) {
                    tvInspector.setText("Database Error: " + message);
                }
            });

            if (!TextUtils.isEmpty(saved)) {
                connectGmail(saved, false);
            } else {
                layoutGmailDrawer.setVisibility(View.VISIBLE);
            }
        });
    }

    private void bindViews() {
        layoutGmailDrawer = findViewById(R.id.layoutGmailDrawer);
        etSearchGmail = findViewById(R.id.etSearchChildGmail);
        layoutGmailChips = findViewById(R.id.layoutChildGmailChips);
        tvTopTitle = findViewById(R.id.tvTopHeaderTitle);
        tvHeroDevice = findViewById(R.id.tvHeroDeviceName);
        tvHeroOnline = findViewById(R.id.tvHeroOnlineBadge);
        tvHeroTelemetry = findViewById(R.id.tvHeroTelemetry);
        tvScreenTime = findViewById(R.id.tvScreenTimeValue);
        tvScreenLimit = findViewById(R.id.tvScreenLimitPill);
        tvGpsCoords = findViewById(R.id.tvGpsCoords);
        tvLockSubtitle = findViewById(R.id.tvLockSubtitle);
        tvSirenSubtitle = findViewById(R.id.tvSirenSubtitle);
        tvInspector = findViewById(R.id.tvInspectorBox);
    }

    private String sVal(@NonNull DataSnapshot p, @NonNull String k, @NonNull String fb) {
        Object v = p.child(k).getValue();
        if (v == null) return fb;
        String str = String.valueOf(v);
        return TextUtils.isEmpty(str) || "null".equalsIgnoreCase(str) ? fb : str;
    }

    private void rebuildGmailButtons(@NonNull String q) {
        layoutGmailChips.removeAllViews();
        String lower = q.toLowerCase(Locale.ROOT);
        int count = 0;

        for (LinkedChildAccount acc : accounts) {
            boolean match = TextUtils.isEmpty(lower)
                    || acc.gmail.toLowerCase(Locale.ROOT).contains(lower)
                    || acc.deviceName.toLowerCase(Locale.ROOT).contains(lower);
            if (!match) continue;
            count++;

            Button b = new Button(this);
            b.setAllCaps(false);
            b.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            b.setTextColor(Color.parseColor("#111827"));
            b.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#EEF2FF")));
            b.setText(acc.gmail + "  •  " + acc.deviceName + (acc.online ? " (Online)" : " (Offline)"));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(0, 0, 0, 6);
            b.setLayoutParams(lp);

            final String targetMail = acc.gmail;
            b.setOnClickListener(v -> {
                etSearchGmail.setText(targetMail);
                getSharedPreferences(PREFS_ADMIN, Context.MODE_PRIVATE).edit().putString(KEY_GMAIL, targetMail).apply();
                connectGmail(targetMail, true);
                layoutGmailDrawer.setVisibility(View.GONE);
            });
            layoutGmailChips.addView(b);
        }

        if (count == 0) {
            TextView tv = new TextView(this);
            tv.setText("No Child Gmail accounts found yet. Sign in with Gmail on ChildApp first.");
            tv.setTextColor(Color.parseColor("#6B7280"));
            tv.setTextSize(12f);
            layoutGmailChips.addView(tv);
        }
    }

    private void connectGmail(String mailOrId, boolean toast) {
        currentDeviceId = AdminFirebaseController.gmailToDeviceId(mailOrId);
        controller.attachDevice(currentDeviceId, new AdminFirebaseController.DeviceListener() {
            @Override
            public void onDeviceSnapshot(@NonNull DataSnapshot snapshot) {
                snap = snapshot;
                renderHeader(snapshot);
                if (toast) {
                    Toast.makeText(MainActivity.this, "Connected: " + mailOrId, Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onError(@NonNull String message) {
                tvInspector.setText("Firebase Error: " + message);
            }
        });
        attachAppRulesListener(currentDeviceId);
    }

    private void attachAppRulesListener(@NonNull String devId) {
        if (TextUtils.isEmpty(devId)) return;
        if (appRulesListener != null) {
            try {
                FirebaseDatabase.getInstance().getReference("settings").removeEventListener(appRulesListener);
            } catch (Exception ignored) {}
        }
        appRulesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                savedAppRuleMap.clear();
                for (DataSnapshot ruleSnap : snapshot.child("appRules").getChildren()) {
                    String k = ruleSnap.getKey();
                    if (TextUtils.isEmpty(k)) continue;
                    Boolean blk = ruleSnap.child("blocked").getValue(Boolean.class);
                    Object limObj = ruleSnap.child("limitMinutes").getValue();
                    int lim = (limObj instanceof Number) ? ((Number) limObj).intValue() : 0;
                    String state = Boolean.TRUE.equals(blk)
                            ? "[BLOCKED]"
                            : (lim > 0 ? "[" + lim + "m/day]" : "[Allowed]");
                    savedAppRuleMap.put(k, state);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        FirebaseDatabase.getInstance().getReference("settings").child(devId).addValueEventListener(appRulesListener);
    }

    private void renderHeader(DataSnapshot d) {
        if (d == null || !d.exists()) return;
        String devName = sVal(d, "deviceName", "HONOR LNA-NX1 (g)");
        boolean online = Boolean.TRUE.equals(d.child("online").getValue(Boolean.class));
        Object bat = d.child("batteryPercent").getValue();
        String net = sVal(d, "networkType", "Mobile Data");
        Object stMin = d.child("todayScreenTimeMin").getValue();

        tvTopTitle.setText(devName);
        tvHeroDevice.setText(devName);
        tvHeroOnline.setText(online ? "Online" : "Offline");
        tvHeroOnline.setTextColor(Color.parseColor(online ? "#15803D" : "#DC2626"));
        tvHeroTelemetry.setText((bat != null ? bat + "%" : "68%") + " • " + net);

        if (stMin instanceof Number) {
            long mins = ((Number) stMin).longValue();
            tvScreenTime.setText((mins / 60) + "h " + (mins % 60) + "m");
        }

        Object latObj = d.child("location").child("lat").getValue();
        Object lngObj = d.child("location").child("lng").getValue();
        if (latObj instanceof Number && lngObj instanceof Number) {
            lastLat = ((Number) latObj).doubleValue();
            lastLng = ((Number) lngObj).doubleValue();
            tvGpsCoords.setText(String.format(Locale.US, "GPS: %.4f, %.4f • Tap for map", lastLat, lastLng));
        }

        Object lockObj = d.child("adminLock").child("locked").getValue();
        if (lockObj instanceof Boolean) {
            strictLocked = (Boolean) lockObj;
            tvLockSubtitle.setText(strictLocked ? "Locked (Tap to unlock)" : "Instant remote lock");
        }
    }

    private void setupListeners() {
        findViewById(R.id.btnBackOrGmail).setOnClickListener(v ->
                layoutGmailDrawer.setVisibility(layoutGmailDrawer.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE)
        );

        etSearchGmail.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                rebuildGmailButtons(s != null ? s.toString().trim() : "");
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        findViewById(R.id.btnConnectGmail).setOnClickListener(v -> {
            String m = etSearchGmail.getText() != null ? etSearchGmail.getText().toString().trim() : "";
            if (TextUtils.isEmpty(m)) {
                Toast.makeText(this, "Enter Child Gmail", Toast.LENGTH_SHORT).show();
                return;
            }
            getSharedPreferences(PREFS_ADMIN, Context.MODE_PRIVATE).edit().putString(KEY_GMAIL, m).apply();
            connectGmail(m, true);
            layoutGmailDrawer.setVisibility(View.GONE);
        });

        findViewById(R.id.btnTopSyncNow).setOnClickListener(v -> controller.triggerForceSync(
                currentDeviceId, (ok, msg) -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        ));

        findViewById(R.id.cardLiveGps).setOnClickListener(v -> showSafeZoneDialog());
        findViewById(R.id.tvOpenExternalMap).setOnClickListener(v -> {
            try {
                Uri uri = Uri.parse("geo:" + lastLat + "," + lastLng + "?q=" + lastLat + "," + lastLng + "(Child+Location)");
                startActivity(new Intent(Intent.ACTION_VIEW, uri));
            } catch (Throwable e) {
                showSafeZoneDialog();
            }
        });

        findViewById(R.id.cardLockScreen).setOnClickListener(v -> {
            strictLocked = !strictLocked;
            tvLockSubtitle.setText(strictLocked ? "Locked (Tap to unlock)" : "Instant remote lock");
            controller.setStrictLock(
                    currentDeviceId,
                    strictLocked,
                    strictLocked ? "Locked by Admin. Unlock from Admin App first." : "Admin unlocked.",
                    (ok, msg) -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            );
        });

        findViewById(R.id.cardRingSiren).setOnClickListener(v -> {
            sirenOn = !sirenOn;
            tvSirenSubtitle.setText(sirenOn ? "Siren ringing..." : "Find lost phone");
            controller.triggerSiren(currentDeviceId, sirenOn, (ok, msg) -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
        });

        findViewById(R.id.cardLimitsGuard).setOnClickListener(v ->
                tvInspector.setText("Limits & Guard\n" + tvScreenLimit.getText()
                        + "\nSafe Zone Radius: " + safeRadiusMeters + "m"
                        + "\nStrict Lock: " + (strictLocked ? "ON" : "OFF"))
        );

        findViewById(R.id.cardAppBlocker).setOnClickListener(v -> showAppRuleDialog());
        findViewById(R.id.cardWeeklyReports).setOnClickListener(v -> showTelemetryReport());
        findViewById(R.id.cardChatMedia).setOnClickListener(v -> showChatAndGallery());
        findViewById(R.id.cardWebSafety).setOnClickListener(v ->
                tvInspector.setText("Web Safety\nSafe search & restricted URL protection active.")
        );
        findViewById(R.id.cardCallMonitor).setOnClickListener(v -> showCallsAndSms());
        findViewById(R.id.cardYtReels).setOnClickListener(v -> showYouTubeLogs());

        findViewById(R.id.btnFreezeAllApps).setOnClickListener(v -> {
            strictLocked = true;
            tvLockSubtitle.setText("Locked (Tap to unlock)");
            controller.setStrictLock(currentDeviceId, true, "All apps frozen by Admin.",
                    (ok, msg) -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
        });

        findViewById(R.id.btnTodayEvents).setOnClickListener(v -> showTelemetryReport());
        findViewById(R.id.btnNotifications).setOnClickListener(v -> showChatAndGallery());

        findViewById(R.id.btnRemoteCamera).setOnClickListener(v -> {
            camStreamOn = !camStreamOn;
            if (camStreamOn) screenStreamOn = false;
            controller.sendLiveStreamCommand(currentDeviceId, "camera", camStreamOn);
            tvInspector.setText("Remote Camera: " + (camStreamOn ? "LIVE (Smooth Throttled)" : "Stopped"));
            Toast.makeText(this, "Remote Camera " + (camStreamOn ? "Started" : "Stopped"), Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnScreenMirror).setOnClickListener(v -> {
            screenStreamOn = !screenStreamOn;
            if (screenStreamOn) camStreamOn = false;
            controller.sendLiveStreamCommand(currentDeviceId, "screen", screenStreamOn);
            tvInspector.setText("Screen Mirror: " + (screenStreamOn ? "LIVE (Smooth Throttled)" : "Stopped"));
            Toast.makeText(this, "Screen Mirror " + (screenStreamOn ? "Started" : "Stopped"), Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnOneWayAudio).setOnClickListener(v -> {
            audioStreamOn = !audioStreamOn;
            controller.sendLiveStreamCommand(currentDeviceId, "audio", audioStreamOn);
            showOneWayVoiceLogs();
        });

        findViewById(R.id.btnSocialContent).setOnClickListener(v -> showChatAndGallery());
        findViewById(R.id.btnInappropriateAlerts).setOnClickListener(v -> showInappropriateAlerts());

        findViewById(R.id.navHome).setOnClickListener(v -> renderHeader(snap));
        findViewById(R.id.navApps).setOnClickListener(v -> showAppRuleDialog());
        findViewById(R.id.navReports).setOnClickListener(v -> showTelemetryReport());
        findViewById(R.id.navAlerts).setOnClickListener(v -> showInappropriateAlerts());
    }

    private void showSafeZoneDialog() {
        final String[] radii = {"150m Safe Zone", "300m Safe Zone", "500m Safe Zone", "1000m Safe Zone"};
        final int[] vals = {150, 300, 500, 1000};
        new AlertDialog.Builder(this)
                .setTitle("Live GPS & Safe Zone Radius")
                .setItems(radii, (d, w) -> {
                    safeRadiusMeters = vals[w];
                    controller.saveSafeZoneRadius(currentDeviceId, vals[w],
                            (ok, m) -> Toast.makeText(this, m, Toast.LENGTH_SHORT).show());
                })
                .show();
    }

    private void showAppRuleDialog() {
        List<String> appNames = new ArrayList<>();
        List<String> pkgs = new ArrayList<>();
        if (snap != null && snap.exists()) {
            for (DataSnapshot app : snap.child("installedApps").getChildren()) {
                String pName = app.getKey();
                String label = sVal(app, "name", pName != null ? pName : "App");
                if (!TextUtils.isEmpty(pName)) {
                    String badge = savedAppRuleMap.getOrDefault(pName.replace(".", "_"), "[Allowed]");
                    appNames.add(badge + " " + label + " (" + pName + ")");
                    pkgs.add(pName);
                }
            }
        }
        if (pkgs.isEmpty()) {
            pkgs.add("com.zhiliaoapp.musically");
            pkgs.add("com.google.android.youtube");
            pkgs.add("com.whatsapp");
            appNames.add(savedAppRuleMap.getOrDefault("com_zhiliaoapp_musically", "[Allowed]") + " TikTok / Reels");
            appNames.add(savedAppRuleMap.getOrDefault("com_google_android_youtube", "[Allowed]") + " YouTube");
            appNames.add(savedAppRuleMap.getOrDefault("com_whatsapp", "[Allowed]") + " WhatsApp");
        }

        new AlertDialog.Builder(this)
                .setTitle("App Blocker & Per-App Timer")
                .setItems(appNames.toArray(new String[0]), (d, idx) -> {
                    String targetPkg = pkgs.get(idx);
                    String[] actions = {"Block App Immediately", "Set 30m Daily Timer", "Set 60m Daily Timer", "Unblock App"};
                    new AlertDialog.Builder(this)
                            .setTitle(targetPkg)
                            .setItems(actions, (d2, act) -> {
                                boolean block = (act == 0);
                                int mins = (act == 1) ? 30 : ((act == 2) ? 60 : 0);
                                controller.setAppRule(currentDeviceId, targetPkg, block, mins,
                                        (ok, m) -> Toast.makeText(this, m, Toast.LENGTH_SHORT).show());
                            })
                            .show();
                })
                .show();
    }

    private void showOneWayVoiceLogs() {
        if (snap == null || !snap.exists()) return;
        StringBuilder sb = new StringBuilder("=== ONE-WAY VOICE / AUDIO LOGS ===\n\n");
        int n = 0;
        for (DataSnapshot v : snap.child("oneWayVoiceLogs").getChildren()) {
            n++;
            sb.append(n).append(". ").append(sVal(v, "title", "Voice Clip"))
                    .append(" — ").append(sVal(v, "detail", "")).append("\n");
        }
        if (n == 0) sb.append("No voice clips synced yet. Offline voice records auto-sync when online.");
        tvInspector.setText(sb.toString());
    }

    private void showInappropriateAlerts() {
        if (snap == null || !snap.exists()) return;
        StringBuilder sb = new StringBuilder("=== INAPPROPRIATE IMAGE & SAFETY ALERTS ===\n\n");
        int n = 0;
        for (DataSnapshot a : snap.child("alerts").getChildren()) {
            n++;
            sb.append(n).append(". ").append(String.valueOf(a.getValue())).append("\n");
        }
        if (n == 0) sb.append("No inappropriate image alerts recorded.");
        tvInspector.setText(sb.toString());
    }

    private void showChatAndGallery() {
        if (snap == null || !snap.exists()) return;
        StringBuilder sb = new StringBuilder("=== WHATSAPP / MESSAGES & GALLERY ===\n\n");
        DataSnapshot wa = snap.child("whatsappMessages").exists() ? snap.child("whatsappMessages") : snap.child("messages");
        int mCount = 0;
        for (DataSnapshot m : wa.getChildren()) {
            mCount++;
            String sender = sVal(m, "sender", "Chat");
            String msg = sVal(m, "message", "");
            Long tsV = m.child("timestamp").getValue(Long.class);
            String dt = (tsV != null && tsV > 0) ? DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.getDefault()).format(new Date(tsV)) : "";
            sb.append(mCount).append(". ").append(sender).append(" (").append(dt).append("): ").append(msg).append("\n");
        }
        if (mCount == 0) sb.append("No WhatsApp/message logs yet.\n");

        sb.append("\n--- Gallery Media ---\n");
        int gCount = 0;
        for (DataSnapshot g : snap.child("gallery").getChildren()) {
            gCount++;
            sb.append(gCount).append(". ").append(sVal(g, "name", "Image"))
                    .append(" [").append(sVal(g, "folder", "Gallery")).append("]\n");
        }
        if (gCount == 0) sb.append("No gallery items synced yet.\n");
        tvInspector.setText(sb.toString());
    }

    private void showCallsAndSms() {
        if (snap == null || !snap.exists()) return;
        StringBuilder sb = new StringBuilder("=== 3-MONTH CALL LOGS & SMS ===\n\n");
        int cCount = 0;
        for (DataSnapshot c : snap.child("callLogs3Months").getChildren()) {
            cCount++;
            sb.append(cCount).append(". [").append(sVal(c, "type", "CALL")).append("] ")
                    .append(sVal(c, "number", "")).append(" (").append(sVal(c, "durationSec", "0")).append("s)\n");
        }
        if (cCount == 0) sb.append("No 3-month call logs yet.\n");

        sb.append("\n--- 3-Month SMS ---\n");
        int sCount = 0;
        for (DataSnapshot s : snap.child("smsLogs3Months").getChildren()) {
            sCount++;
            sb.append(sCount).append(". [").append(sVal(s, "box", "SMS")).append("] ")
                    .append(sVal(s, "address", "")).append(": ").append(sVal(s, "body", "")).append("\n");
        }
        if (sCount == 0) sb.append("No 3-month SMS logs yet.\n");
        tvInspector.setText(sb.toString());
    }

    private void showYouTubeLogs() {
        if (snap == null || !snap.exists()) return;
        StringBuilder sb = new StringBuilder("=== YOUTUBE & REELS LOGS ===\n\n");
        int yCount = 0;
        for (DataSnapshot y : snap.child("youtubeLogs").getChildren()) {
            yCount++;
            sb.append(yCount).append(". ").append(String.valueOf(y.getValue())).append("\n");
        }
        if (yCount == 0) sb.append("No YouTube logs synced yet.");
        tvInspector.setText(sb.toString());
    }

    private void showTelemetryReport() {
        if (snap == null || !snap.exists()) return;
        tvInspector.setText("Device: " + tvHeroDevice.getText()
                + "\nStatus: " + tvHeroTelemetry.getText()
                + "\nToday Screen Time: " + tvScreenTime.getText()
                + "\nInstalled Apps: " + snap.child("installedApps").getChildrenCount());
    }

    @Override
    protected void onDestroy() {
        if (controller != null) controller.detachAll();
        if (appRulesListener != null) {
            try {
                FirebaseDatabase.getInstance().getReference("settings").removeEventListener(appRulesListener);
            } catch (Exception ignored) {}
        }
        super.onDestroy();
    }
}
