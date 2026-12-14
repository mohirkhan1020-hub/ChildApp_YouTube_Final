package com.example.adminapp.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.AlertAdapter;
import com.example.adminapp.models.Alert;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// [10] AlertsFragment: Real-time child alerts + swipe-to-dismiss + empty state
public class AlertsFragment extends Fragment {

    private static final String ARG_ID = "arg_id";
    private String deviceId = "";

    private RecyclerView rvAlerts;
    private LinearLayout emptyAlertsLayout;
    private AlertAdapter adapter;
    private FirebaseHelper firebaseHelper;
    private ValueEventListener alertsListener;

    public static AlertsFragment newInstance(String deviceId) {
        AlertsFragment f = new AlertsFragment();
        Bundle b = new Bundle();
        b.putString(ARG_ID, deviceId);
        f.setArguments(b);
        return f;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_alerts, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getArguments() != null) deviceId = getArguments().getString(ARG_ID, "");

        firebaseHelper = new FirebaseHelper(requireContext());
        rvAlerts = view.findViewById(R.id.rvAlerts);
        emptyAlertsLayout = view.findViewById(R.id.emptyAlertsLayout);

        adapter = new AlertAdapter();
        rvAlerts.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvAlerts.setAdapter(adapter);

        // Swipe-to-dismiss
        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT) {
            @Override
            public boolean onMove(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder vh,
                                  @NonNull RecyclerView.ViewHolder target) {
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder vh, int direction) {
                int pos = vh.getBindingAdapterPosition();
                Alert alert = adapter.getAlertAt(pos);
                adapter.removeAt(pos);
                firebaseHelper.dismissAlert(deviceId, alert.getAlertId());
                Toast.makeText(requireContext(), R.string.msg_alert_dismissed, Toast.LENGTH_SHORT).show();
            }
        }).attachToRecyclerView(rvAlerts);

        listenAlerts();
    }

    private void listenAlerts() {
        alertsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded()) return;
                List<Alert> list = new ArrayList<>();
                for (DataSnapshot c : snapshot.getChildren()) {
                    Alert alert = c.getValue(Alert.class);
                    if (alert != null) {
                        alert.setAlertId(c.getKey());
                        list.add(alert);
                    }
                }
                Collections.sort(list, (a, b) -> Long.compare(b.getTime(), a.getTime()));
                adapter.setAlerts(list);

                boolean empty = list.isEmpty();
                emptyAlertsLayout.setVisibility(empty ? View.VISIBLE : View.GONE);
                rvAlerts.setVisibility(empty ? View.GONE : View.VISIBLE);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToAlerts(deviceId, alertsListener);
    }

    @Override
    public void onDestroyView() {
        if (alertsListener != null) {
            firebaseHelper.removeAlertsListener(deviceId, alertsListener);
            alertsListener = null;
        }
        super.onDestroyView();
    }
}
