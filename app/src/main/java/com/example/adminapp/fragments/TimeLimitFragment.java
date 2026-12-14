package com.example.adminapp.fragments;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.adminapp.R;
import com.example.adminapp.models.ScheduleRule;
import com.example.adminapp.utils.CircularSliderView;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TimeLimitFragment extends Fragment {

    private static final String ARG_ID = "arg_id";
    private String deviceId = "";

    private CircularSliderView circularSlider;
    private TextView tvLimitMinutes, tvNoDowntimes;
    private MaterialButton btnSleepStart, btnSleepEnd;
    private SwitchMaterial switchGuardSettings, switchGuardPlayStore, switchAutoLockNew, switchMonitorAllNotifs;
    private LinearLayout layoutDowntimeList;

    private String sleepStart = "22:00";
    private String sleepEnd = "07:00";
    private List<ScheduleRule> existingSchedules = new ArrayList<>();
    private List<String> existingKeywords = new ArrayList<>();
    private FirebaseHelper firebaseHelper;

    public static TimeLimitFragment newInstance(String deviceId) {
        TimeLimitFragment f = new TimeLimitFragment();
        Bundle b = new Bundle();
        b.putString(ARG_ID, deviceId);
        f.setArguments(b);
        return f;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_time_limit, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getArguments() != null) deviceId = getArguments().getString(ARG_ID, "");

        firebaseHelper = new FirebaseHelper(requireContext());

        circularSlider = view.findViewById(R.id.circularSlider);
        tvLimitMinutes = view.findViewById(R.id.tvLimitMinutes);
        btnSleepStart = view.findViewById(R.id.btnSleepStart);
        btnSleepEnd = view.findViewById(R.id.btnSleepEnd);
        MaterialButton btnSave = view.findViewById(R.id.btnSaveTimeLimit);

        MaterialButton btnAddDowntime = view.findViewById(R.id.btnAddDowntime);
        tvNoDowntimes = view.findViewById(R.id.tvNoDowntimes);
        layoutDowntimeList = view.findViewById(R.id.layoutDowntimeList);

        switchGuardSettings = view.findViewById(R.id.switchGuardSettings);
        switchGuardPlayStore = view.findViewById(R.id.switchGuardPlayStore);
        switchAutoLockNew = view.findViewById(R.id.switchAutoLockNew);
        switchMonitorAllNotifs = view.findViewById(R.id.switchMonitorAllNotifs);
        MaterialButton btnSaveTamperGuard = view.findViewById(R.id.btnSaveTamperGuard);

        circularSlider.setOnProgressChangeListener(this::updateMinutesLabel);
        updateMinutesLabel(circularSlider.getMinutes());

        firebaseHelper.fetchSettings(deviceId, (limitMin, start, end, pin) -> {
            if (!isAdded()) return;
            circularSlider.setMinutes(limitMin);
            sleepStart = start;
            sleepEnd = end;
            btnSleepStart.setText(sleepStart);
            btnSleepEnd.setText(sleepEnd);
        });

        firebaseHelper.fetchProScheduleAndTamper(deviceId, (schedules, guardSettings, guardPlayStore, autoLockNew) -> {
            if (!isAdded()) return;
            existingSchedules = schedules != null ? new ArrayList<>(schedules) : new ArrayList<>();
            switchGuardSettings.setChecked(guardSettings);
            switchGuardPlayStore.setChecked(guardPlayStore);
            switchAutoLockNew.setChecked(autoLockNew);
            renderDowntimeList();
        });

        firebaseHelper.fetchMonitorPrefs(deviceId, (monAll, kws) -> {
            if (!isAdded()) return;
            switchMonitorAllNotifs.setChecked(monAll);
            existingKeywords = kws != null ? kws : new ArrayList<>();
        });

        btnSleepStart.setOnClickListener(v -> pickTime(sleepStart, picked -> {
            sleepStart = picked;
            btnSleepStart.setText(sleepStart);
        }));

        btnSleepEnd.setOnClickListener(v -> pickTime(sleepEnd, picked -> {
            sleepEnd = picked;
            btnSleepEnd.setText(sleepEnd);
        }));

        btnAddDowntime.setOnClickListener(v -> showAddDowntimeDialog());

        btnSave.setOnClickListener(v -> {
            int mins = circularSlider.getMinutes();
            firebaseHelper.saveTimeLimitAndSchedule(deviceId, mins, sleepStart, sleepEnd, (ok, msg) -> {
                if (isAdded()) {
                    Toast.makeText(requireContext(),
                            ok ? getString(R.string.msg_schedule_saved) : msg,
                            Toast.LENGTH_SHORT).show();
                }
            });
        });

        btnSaveTamperGuard.setOnClickListener(v -> saveAllSecurityAndDowntime());
    }

    private void saveAllSecurityAndDowntime() {
        firebaseHelper.saveSchedulesAndTamper(
                deviceId,
                existingSchedules,
                switchGuardSettings.isChecked(),
                switchGuardPlayStore.isChecked(),
                switchAutoLockNew.isChecked(),
                (ok, msg) -> {
                    firebaseHelper.saveMonitorPrefs(deviceId, switchMonitorAllNotifs.isChecked(), existingKeywords, (ok2, m2) -> {
                        if (isAdded()) {
                            Toast.makeText(requireContext(),
                                    ok ? "Downtime & security settings saved!" : msg,
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
                }
        );
    }

    private void renderDowntimeList() {
        layoutDowntimeList.removeAllViews();
        tvNoDowntimes.setVisibility(existingSchedules.isEmpty() ? View.VISIBLE : View.GONE);

        for (int i = 0; i < existingSchedules.size(); i++) {
            final int index = i;
            ScheduleRule rule = existingSchedules.get(i);

            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(8, 10, 8, 10);

            TextView tv = new TextView(requireContext());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tv.setLayoutParams(lp);
            tv.setText(String.format(Locale.US, "⏰ %s  (%s - %s) [%s]",
                    rule.getLabel(), rule.getStart(), rule.getEnd(), rule.getDays()));
            tv.setTextColor(0xFF0F172A);
            tv.setTextSize(13f);
            row.addView(tv);

            TextView btnDel = new TextView(requireContext());
            btnDel.setText("Remove");
            btnDel.setTextColor(0xFFDC2626);
            btnDel.setPadding(16, 4, 8, 4);
            btnDel.setOnClickListener(v -> {
                existingSchedules.remove(index);
                renderDowntimeList();
                saveAllSecurityAndDowntime();
            });
            row.addView(btnDel);

            layoutDowntimeList.addView(row);
        }
    }

    private void showAddDowntimeDialog() {
        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        EditText etLabel = new EditText(requireContext());
        etLabel.setHint("Label (e.g. School / Homework)");
        container.addView(etLabel);

        final String[] slotTimes = {"08:00", "14:00"};
        LinearLayout timeRow = new LinearLayout(requireContext());
        timeRow.setOrientation(LinearLayout.HORIZONTAL);

        MaterialButton btnStart = new MaterialButton(requireContext());
        btnStart.setText("Start: " + slotTimes[0]);
        btnStart.setOnClickListener(v -> pickTime(slotTimes[0], picked -> {
            slotTimes[0] = picked;
            btnStart.setText("Start: " + picked);
        }));

        MaterialButton btnEnd = new MaterialButton(requireContext());
        btnEnd.setText("End: " + slotTimes[1]);
        btnEnd.setOnClickListener(v -> pickTime(slotTimes[1], picked -> {
            slotTimes[1] = picked;
            btnEnd.setText("End: " + picked);
        }));

        timeRow.addView(btnStart);
        timeRow.addView(btnEnd);
        container.addView(timeRow);

        Spinner spDays = new Spinner(requireContext());
        String[] dayOptions = {"ALL", "MON,TUE,WED,THU,FRI", "SAT,SUN", "SUN,MON,TUE,WED,THU"};
        spDays.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, dayOptions));
        container.addView(spDays);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Add Downtime Schedule")
                .setView(container)
                .setPositiveButton("Add", (d, w) -> {
                    String label = etLabel.getText().toString().trim();
                    if (TextUtils.isEmpty(label)) label = "Downtime";
                    String days = spDays.getSelectedItem().toString();
                    existingSchedules.add(new ScheduleRule(label, slotTimes[0], slotTimes[1], days));
                    renderDowntimeList();
                    saveAllSecurityAndDowntime();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void updateMinutesLabel(int mins) {
        tvLimitMinutes.setText(mins == 0
                ? getString(R.string.unlimited_label)
                : getString(R.string.minutes_unit, mins));
    }

    private interface TimeCallback { void onPicked(String hhmm); }

    private void pickTime(String current, TimeCallback cb) {
        int h = 22, m = 0;
        try {
            String[] parts = current.split(":");
            h = Integer.parseInt(parts[0]);
            m = Integer.parseInt(parts[1]);
        } catch (Exception ignored) {}

        new TimePickerDialog(requireContext(), (tp, hourOfDay, minute) ->
                cb.onPicked(String.format(Locale.US, "%02d:%02d", hourOfDay, minute)),
                h, m, true).show();
    }
}
