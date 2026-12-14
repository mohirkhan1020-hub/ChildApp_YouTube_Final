package com.example.adminapp.fragments;

import android.app.DatePickerDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.adminapp.R;
import com.example.adminapp.adapters.UsageAdapter;
import com.example.adminapp.models.UsageReport;
import com.example.adminapp.utils.AdminViewModel;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.utils.ColorTemplate;
import com.google.android.material.chip.Chip;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// [9] ReportFragment: Date Picker + PieChart + 7-day BarChart + App Usage List
public class ReportFragment extends Fragment {

    private static final String ARG_ID = "arg_id";
    private String deviceId = "";

    private PieChart pieChart;
    private BarChart barChart;
    private TextView tvNoUsage;
    private UsageAdapter usageAdapter;
    private AdminViewModel viewModel;
    private final List<String> last7Dates = new ArrayList<>();
    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    public static ReportFragment newInstance(String deviceId) {
        ReportFragment f = new ReportFragment();
        Bundle b = new Bundle();
        b.putString(ARG_ID, deviceId);
        f.setArguments(b);
        return f;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_report, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getArguments() != null) deviceId = getArguments().getString(ARG_ID, "");

        pieChart = view.findViewById(R.id.pieChartUsage);
        barChart = view.findViewById(R.id.barChartWeekly);
        tvNoUsage = view.findViewById(R.id.tvNoUsage);
        RecyclerView rvUsageApps = view.findViewById(R.id.rvUsageApps);
        Chip chipToday = view.findViewById(R.id.chipToday);
        Chip chipYesterday = view.findViewById(R.id.chipYesterday);
        Chip chipCustom = view.findViewById(R.id.chipCustom);

        usageAdapter = new UsageAdapter();
        rvUsageApps.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvUsageApps.setAdapter(usageAdapter);

        viewModel = new ViewModelProvider(this).get(AdminViewModel.class);
        viewModel.getUsage().observe(getViewLifecycleOwner(), this::renderPieAndList);
        viewModel.getWeeklyUsage().observe(getViewLifecycleOwner(), this::renderWeeklyBarChart);

        // Prepare last 7 date keys
        last7Dates.clear();
        for (int i = 6; i >= 0; i--) {
            Calendar c = Calendar.getInstance();
            c.add(Calendar.DAY_OF_YEAR, -i);
            last7Dates.add(sdf.format(c.getTime()));
        }

        viewModel.loadUsageForDate(deviceId, getDateOffset(0));
        viewModel.loadWeeklyTotals(deviceId, last7Dates);

        chipToday.setOnClickListener(v -> viewModel.loadUsageForDate(deviceId, getDateOffset(0)));
        chipYesterday.setOnClickListener(v -> viewModel.loadUsageForDate(deviceId, getDateOffset(-1)));
        chipCustom.setOnClickListener(v -> openCustomDatePicker());
    }

    private String getDateOffset(int days) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, days);
        return sdf.format(c.getTime());
    }

    private void openCustomDatePicker() {
        Calendar c = Calendar.getInstance();
        new DatePickerDialog(requireContext(), (dp, y, m, d) -> {
            Calendar picked = Calendar.getInstance();
            picked.set(y, m, d);
            viewModel.loadUsageForDate(deviceId, sdf.format(picked.getTime()));
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void renderPieAndList(List<UsageReport> list) {
        usageAdapter.setItems(list);
        if (list == null || list.isEmpty()) {
            pieChart.setVisibility(View.GONE);
            tvNoUsage.setVisibility(View.VISIBLE);
            return;
        }
        pieChart.setVisibility(View.VISIBLE);
        tvNoUsage.setVisibility(View.GONE);

        List<PieEntry> entries = new ArrayList<>();
        int count = Math.min(5, list.size());
        for (int i = 0; i < count; i++) {
            entries.add(new PieEntry(list.get(i).getMinutes(), list.get(i).getAppName()));
        }

        PieDataSet dataSet = new PieDataSet(entries, "");
        dataSet.setColors(ColorTemplate.MATERIAL_COLORS);
        dataSet.setValueTextColor(Color.WHITE);
        dataSet.setValueTextSize(12f);

        pieChart.setData(new PieData(dataSet));
        pieChart.getDescription().setEnabled(false);
        pieChart.setCenterText("Minutes");
        pieChart.animateY(600);
        pieChart.invalidate();
    }

    private void renderWeeklyBarChart(Map<String, Long> totals) {
        if (totals == null) return;
        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        for (int i = 0; i < last7Dates.size(); i++) {
            String date = last7Dates.get(i);
            long val = totals.containsKey(date) ? totals.get(date) : 0L;
            entries.add(new BarEntry(i, val));
            labels.add(date.substring(5)); // MM-dd
        }

        BarDataSet dataSet = new BarDataSet(entries, "Screen Time (min)");
        dataSet.setColor(Color.parseColor("#3F51B5"));
        dataSet.setValueTextSize(10f);

        barChart.setData(new BarData(dataSet));
        barChart.getDescription().setEnabled(false);
        XAxis xAxis = barChart.getXAxis();
        xAxis.setValueFormatter(new IndexAxisValueFormatter(labels));
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setGranularity(1f);
        barChart.getAxisRight().setEnabled(false);
        barChart.animateY(600);
        barChart.invalidate();
    }
}
