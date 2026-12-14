package com.example.adminapp.fragments;

import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.AppListAdapter;
import com.example.adminapp.models.AppInfo;
import com.example.adminapp.utils.AdminViewModel;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;

public class AppControlFragment extends Fragment {

    private static final String ARG_ID = "arg_id";
    private String deviceId = "";
    private AppListAdapter adapter;
    private ProgressBar progressApps;
    private TextView tvNoApps;

    public static AppControlFragment newInstance(String deviceId) {
        AppControlFragment f = new AppControlFragment();
        Bundle b = new Bundle();
        b.putString(ARG_ID, deviceId);
        f.setArguments(b);
        return f;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_app_control, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getArguments() != null) deviceId = getArguments().getString(ARG_ID, "");

        TextInputEditText etSearch = view.findViewById(R.id.etSearchApps);
        RecyclerView rvApps = view.findViewById(R.id.rvApps);
        progressApps = view.findViewById(R.id.progressApps);
        tvNoApps = view.findViewById(R.id.tvNoApps);
        ExtendedFloatingActionButton fabSave = view.findViewById(R.id.fabSaveBlocklist);

        adapter = new AppListAdapter();
        adapter.setOnAppOptionsClickListener(this::showAppOptionsDialog);
        rvApps.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvApps.setAdapter(adapter);

        AdminViewModel vm = new ViewModelProvider(this).get(AdminViewModel.class);
        vm.getApps().observe(getViewLifecycleOwner(), apps -> {
            progressApps.setVisibility(View.GONE);
            if (apps == null || apps.isEmpty()) {
                tvNoApps.setVisibility(View.VISIBLE);
            } else {
                tvNoApps.setVisibility(View.GONE);
                adapter.setApps(apps);
            }
        });
        vm.loadApps(deviceId);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.filter(s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        FirebaseHelper firebaseHelper = new FirebaseHelper(requireContext());
        fabSave.setOnClickListener(v ->
                firebaseHelper.saveAppControlSettings(deviceId, adapter.getAllApps(), (ok, msg) -> {
                    if (isAdded()) {
                        Toast.makeText(requireContext(),
                                ok ? getString(R.string.msg_blocklist_saved) : msg,
                                Toast.LENGTH_SHORT).show();
                    }
                }));
    }

    private void showAppOptionsDialog(AppInfo app, int position) {
        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        TextView lbl = new TextView(requireContext());
        lbl.setText(R.string.label_daily_app_limit);
        container.addView(lbl);

        EditText etLimit = new EditText(requireContext());
        etLimit.setInputType(InputType.TYPE_CLASS_NUMBER);
        etLimit.setText(String.valueOf(app.getDailyLimitMin()));
        container.addView(etLimit);

        CheckBox cbStudy = new CheckBox(requireContext());
        cbStudy.setText(R.string.cb_mark_study_app);
        cbStudy.setChecked(app.isStudyApp());
        container.addView(cbStudy);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.dialog_app_options_title, app.getAppName()))
                .setView(container)
                .setPositiveButton("Apply", (d, w) -> {
                    String val = etLimit.getText().toString().trim();
                    int mins = 0;
                    if (!TextUtils.isEmpty(val)) {
                        try { mins = Integer.parseInt(val); } catch (NumberFormatException ignored) {}
                    }
                    app.setDailyLimitMin(Math.max(0, mins));
                    app.setStudyApp(cbStudy.isChecked());
                    adapter.notifyItemChanged(position);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}