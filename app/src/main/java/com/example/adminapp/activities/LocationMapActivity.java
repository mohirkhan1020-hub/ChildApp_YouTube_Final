package com.example.adminapp.activities;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.adminapp.R;
import com.example.adminapp.models.LocationPoint;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class LocationMapActivity extends AppCompatActivity {

    private WebView mapWebView;
    private TextView tvLocationInfo;
    private MaterialButton btnRefreshLocation, btnToggleMapLayer;
    private FirebaseHelper firebaseHelper;

    private String deviceId = "";
    private String deviceName = "Child Device";

    private double childLat = 0;
    private double childLng = 0;
    private double selectedZoneLat = 0;
    private double selectedZoneLng = 0;
    private boolean isMapLoaded = false;
    private boolean showingRoute = false;
    private boolean isSatellite = false;

    private String pendingLocationJs = null;
    private String pendingZoneJs = null;

    private ValueEventListener locationListener;
    private ValueEventListener safeZoneListener;

    // High-definition Leaflet Map with Google HD Tiles + Retina + Street/Satellite switching
    private static final String HD_LEAFLET_HTML = "<!DOCTYPE html>\n" +
            "<html>\n" +
            "<head>\n" +
            "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no\" />\n" +
            "  <link rel=\"stylesheet\" href=\"https://unpkg.com/leaflet@1.9.4/dist/leaflet.css\" />\n" +
            "  <script src=\"https://unpkg.com/leaflet@1.9.4/dist/leaflet.js\"></script>\n" +
            "  <style>\n" +
            "    body, html, #map { margin: 0; padding: 0; height: 100%; width: 100%; background: #e2e8f0; }\n" +
            "    .leaflet-control-attribution { font-size: 8px; }\n" +
            "    .child-pulse {\n" +
            "      background: #2563EB;\n" +
            "      border-radius: 50%;\n" +
            "      border: 3px solid #FFFFFF;\n" +
            "      box-shadow: 0 0 14px rgba(37,99,235,0.7);\n" +
            "    }\n" +
            "  </style>\n" +
            "</head>\n" +
            "<body>\n" +
            "  <div id=\"map\"></div>\n" +
            "  <script>\n" +
            "    var map = L.map('map', { zoomControl: false }).setView([23.8103, 90.4125], 15);\n" +
            "    L.control.zoom({ position: 'bottomright' }).addTo(map);\n" +
            "\n" +
            "    var streetLayer = L.tileLayer('https://mt1.google.com/vt/lyrs=m&x={x}&y={y}&z={z}&scale=2', {\n" +
            "      maxZoom: 21, tileSize: 512, zoomOffset: -1\n" +
            "    }).addTo(map);\n" +
            "\n" +
            "    var satLayer = L.tileLayer('https://mt1.google.com/vt/lyrs=y&x={x}&y={y}&z={z}&scale=2', {\n" +
            "      maxZoom: 21, tileSize: 512, zoomOffset: -1\n" +
            "    });\n" +
            "\n" +
            "    function setMapMode(sat) {\n" +
            "      if (sat) {\n" +
            "        map.removeLayer(streetLayer);\n" +
            "        satLayer.addTo(map);\n" +
            "      } else {\n" +
            "        map.removeLayer(satLayer);\n" +
            "        streetLayer.addTo(map);\n" +
            "      }\n" +
            "    }\n" +
            "\n" +
            "    var childMarker = null;\n" +
            "    var accCircle = null;\n" +
            "    var pinMarker = null;\n" +
            "    var safeZoneCircle = null;\n" +
            "    var routePolyline = null;\n" +
            "\n" +
            "    function updateChildLocation(lat, lng, acc, name) {\n" +
            "      var icon = L.divIcon({ className: 'child-pulse', iconSize: [18, 18], iconAnchor: [9, 9] });\n" +
            "      if (!childMarker) {\n" +
            "        childMarker = L.marker([lat, lng], { icon: icon }).addTo(map).bindPopup('<b>' + name + '</b>').openPopup();\n" +
            "        map.setView([lat, lng], 16);\n" +
            "      } else {\n" +
            "        childMarker.setLatLng([lat, lng]);\n" +
            "        childMarker.getPopup().setContent('<b>' + name + '</b>');\n" +
            "        map.panTo([lat, lng]);\n" +
            "      }\n" +
            "      if (acc && acc > 5) {\n" +
            "        if (!accCircle) {\n" +
            "          accCircle = L.circle([lat, lng], { radius: acc, color: '#3B82F6', fillColor: '#3B82F6', fillOpacity: 0.15, weight: 1 }).addTo(map);\n" +
            "        } else {\n" +
            "          accCircle.setLatLng([lat, lng]);\n" +
            "          accCircle.setRadius(acc);\n" +
            "        }\n" +
            "      }\n" +
            "    }\n" +
            "\n" +
            "    function updateSafeZone(lat, lng, radiusMeters, enabled) {\n" +
            "      if (safeZoneCircle) { map.removeLayer(safeZoneCircle); safeZoneCircle = null; }\n" +
            "      if (enabled && lat && lng) {\n" +
            "        safeZoneCircle = L.circle([lat, lng], {\n" +
            "          color: '#10B981',\n" +
            "          fillColor: '#10B981',\n" +
            "          fillOpacity: 0.22,\n" +
            "          radius: radiusMeters,\n" +
            "          weight: 2\n" +
            "        }).addTo(map);\n" +
            "      }\n" +
            "    }\n" +
            "\n" +
            "    function setRoute(pointsJson) {\n" +
            "      if (routePolyline) { map.removeLayer(routePolyline); routePolyline = null; }\n" +
            "      if (pointsJson && pointsJson.length > 0) {\n" +
            "        routePolyline = L.polyline(pointsJson, { color: '#6366F1', weight: 5, opacity: 0.85 }).addTo(map);\n" +
            "        map.fitBounds(routePolyline.getBounds(), { padding: [40, 40] });\n" +
            "      }\n" +
            "    }\n" +
            "\n" +
            "    map.on('click', function(e) {\n" +
            "      if (pinMarker) { map.removeLayer(pinMarker); }\n" +
            "      pinMarker = L.circleMarker([e.latlng.lat, e.latlng.lng], { radius: 8, color: '#4F46E5', fillColor: '#4F46E5', fillOpacity: 0.9 }).addTo(map);\n" +
            "      AndroidBridge.onMapClicked(e.latlng.lat, e.latlng.lng);\n" +
            "    });\n" +
            "  </script>\n" +
            "</body>\n" +
            "</html>";

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_location_map);

        deviceId = getIntent().getStringExtra(DashboardActivity.EXTRA_DEVICE_ID);
        String name = getIntent().getStringExtra(DashboardActivity.EXTRA_DEVICE_NAME);
        if (!TextUtils.isEmpty(name)) deviceName = name;
        if (TextUtils.isEmpty(deviceId)) {
            finish();
            return;
        }

        firebaseHelper = new FirebaseHelper(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbarMap);
        toolbar.setNavigationOnClickListener(v -> finish());

        tvLocationInfo = findViewById(R.id.tvLocationInfo);
        btnRefreshLocation = findViewById(R.id.btnRefreshLocation);
        btnToggleMapLayer = findViewById(R.id.btnToggleMapLayer);
        MaterialButton btnSetSafeZone = findViewById(R.id.btnSetSafeZone);
        MaterialButton btnToggleRoute = findViewById(R.id.btnToggleRoute);
        mapWebView = findViewById(R.id.mapWebView);

        WebSettings ws = mapWebView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);
        mapWebView.setWebChromeClient(new WebChromeClient());
        mapWebView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                isMapLoaded = true;
                if (pendingLocationJs != null) {
                    mapWebView.evaluateJavascript(pendingLocationJs, null);
                    pendingLocationJs = null;
                }
                if (pendingZoneJs != null) {
                    mapWebView.evaluateJavascript(pendingZoneJs, null);
                    pendingZoneJs = null;
                }
            }
        });

        mapWebView.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void onMapClicked(double lat, double lng) {
                runOnUiThread(() -> {
                    selectedZoneLat = lat;
                    selectedZoneLng = lng;
                    Toast.makeText(LocationMapActivity.this,
                            "Selected Safe Zone center on map", Toast.LENGTH_SHORT).show();
                });
            }
        }, "AndroidBridge");

        mapWebView.loadDataWithBaseURL("https://maps.google.com", HD_LEAFLET_HTML, "text/html", "UTF-8", null);

        tvLocationInfo.setOnClickListener(v -> openExternalMaps());

        btnRefreshLocation.setOnClickListener(v -> triggerInstantLocationRefresh());

        btnToggleMapLayer.setOnClickListener(v -> {
            isSatellite = !isSatellite;
            btnToggleMapLayer.setText(isSatellite ? "🗺️ Streets" : "🛰️ Satellite");
            if (isMapLoaded) {
                mapWebView.evaluateJavascript("setMapMode(" + isSatellite + ");", null);
            }
        });

        btnSetSafeZone.setOnClickListener(v -> showSafeZoneDialog());
        btnToggleRoute.setOnClickListener(v -> toggleHistoryRoute(btnToggleRoute));

        listenToChildLocation();
        listenToSafeZone();
    }

    private void triggerInstantLocationRefresh() {
        btnRefreshLocation.setEnabled(false);
        Toast.makeText(this, "Requesting fresh location from child phone...", Toast.LENGTH_SHORT).show();
        FirebaseDatabase.getInstance().getReference("commands")
                .child(deviceId).child("refreshLocation").setValue(ServerValue.TIMESTAMP);

        btnRefreshLocation.postDelayed(() -> {
            if (!isFinishing() && !isDestroyed()) btnRefreshLocation.setEnabled(true);
        }, 3500L);
    }

    private void openExternalMaps() {
        if (childLat == 0 && childLng == 0) return;
        try {
            Uri uri = Uri.parse(String.format(Locale.US, "geo:%f,%f?q=%f,%f(%s)",
                    childLat, childLng, childLat, childLng, Uri.encode(deviceName)));
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (Exception e) {
            try {
                Uri webUri = Uri.parse(String.format(Locale.US,
                        "https://www.google.com/maps/search/?api=1&query=%f,%f", childLat, childLng));
                startActivity(new Intent(Intent.ACTION_VIEW, webUri));
            } catch (Exception ex) {
                Toast.makeText(this, "No Maps or Browser app installed", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void runJsSafely(String js, boolean isLocation) {
        if (isMapLoaded) {
            mapWebView.evaluateJavascript(js, null);
        } else {
            if (isLocation) pendingLocationJs = js;
            else pendingZoneJs = js;
        }
    }

    private void listenToChildLocation() {
        locationListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists() || isFinishing() || isDestroyed()) return;
                Object latObj = snapshot.child("lat").getValue();
                Object lngObj = snapshot.child("lng").getValue();
                Object timeObj = snapshot.child("time").getValue();
                Object accObj = snapshot.child("accuracy").getValue();
                if (!(latObj instanceof Number) || !(lngObj instanceof Number)) return;

                childLat = ((Number) latObj).doubleValue();
                childLng = ((Number) lngObj).doubleValue();
                float acc = accObj instanceof Number ? ((Number) accObj).floatValue() : 10f;

                if (selectedZoneLat == 0 && selectedZoneLng == 0) {
                    selectedZoneLat = childLat;
                    selectedZoneLng = childLng;
                }

                long time = timeObj instanceof Number ? ((Number) timeObj).longValue() : System.currentTimeMillis();
                String safeName = deviceName.replace("'", "");
                String js = String.format(Locale.US, "updateChildLocation(%f, %f, %f, '%s');", childLat, childLng, acc, safeName);
                runJsSafely(js, true);

                CharSequence rel = DateUtils.getRelativeTimeSpanString(
                        time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
                tvLocationInfo.setText(String.format(Locale.US,
                        "📍 %.5f, %.5f (±%.0fm) • %s", childLat, childLng, acc, rel));
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToLocation(deviceId, locationListener);
    }

    private void listenToSafeZone() {
        safeZoneListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot s) {
                if (isFinishing() || isDestroyed()) return;
                boolean enabled = Boolean.TRUE.equals(s.child("enabled").getValue(Boolean.class));
                Object latObj = s.child("lat").getValue();
                Object lngObj = s.child("lng").getValue();
                Object radObj = s.child("radiusMeters").getValue();

                double lat = latObj instanceof Number ? ((Number) latObj).doubleValue() : 0;
                double lng = lngObj instanceof Number ? ((Number) lngObj).doubleValue() : 0;
                double rad = radObj instanceof Number ? ((Number) radObj).doubleValue() : 200;

                String js = String.format(Locale.US, "updateSafeZone(%f, %f, %f, %b);", lat, lng, rad, enabled);
                runJsSafely(js, false);
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToSafeZone(deviceId, safeZoneListener);
    }

    private void showSafeZoneDialog() {
        double targetLat = selectedZoneLat != 0 ? selectedZoneLat : childLat;
        double targetLng = selectedZoneLng != 0 ? selectedZoneLng : childLng;
        if (targetLat == 0 && targetLng == 0) {
            Toast.makeText(this, "Tap on the map first or wait for GPS location", Toast.LENGTH_SHORT).show();
            return;
        }

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(this);
        etName.setHint(R.string.hint_zone_name);
        etName.setText("Home");
        layout.addView(etName);

        EditText etRadius = new EditText(this);
        etRadius.setHint(R.string.hint_zone_radius);
        etRadius.setInputType(InputType.TYPE_CLASS_NUMBER);
        etRadius.setText("200");
        layout.addView(etRadius);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_safe_zone_title)
                .setView(layout)
                .setPositiveButton(R.string.btn_save, (d, w) -> {
                    String name = etName.getText().toString().trim();
                    if (name.isEmpty()) name = "Safe Zone";
                    float radius = 200f;
                    try {
                        radius = Math.max(50f, Float.parseFloat(etRadius.getText().toString().trim()));
                    } catch (Exception ignored) {}

                    firebaseHelper.saveSafeZone(deviceId, name, targetLat, targetLng,
                            radius, true, (ok, msg) -> Toast.makeText(this,
                                    ok ? getString(R.string.msg_safe_zone_saved) : msg,
                                    Toast.LENGTH_SHORT).show());
                })
                .setNeutralButton("Disable Zone", (d, w) ->
                        firebaseHelper.saveSafeZone(deviceId, "", 0, 0, 0, false, (ok, msg) -> {}))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void toggleHistoryRoute(MaterialButton btn) {
        if (showingRoute) {
            showingRoute = false;
            if (isMapLoaded) mapWebView.evaluateJavascript("setRoute([]);", null);
            btn.setText(R.string.btn_toggle_route);
            return;
        }

        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        firebaseHelper.fetchLocationHistory(deviceId, today, points -> {
            if (isFinishing() || isDestroyed()) return;
            if (points.isEmpty()) {
                Toast.makeText(this, "No route history for today yet", Toast.LENGTH_SHORT).show();
                return;
            }
            showingRoute = true;
            btn.setText("Hide Route");

            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < points.size(); i++) {
                LocationPoint p = points.get(i);
                if (i > 0) sb.append(",");
                sb.append(String.format(Locale.US, "[%f,%f]", p.getLat(), p.getLng()));
            }
            sb.append("]");

            if (isMapLoaded) {
                mapWebView.evaluateJavascript("setRoute(" + sb + ");", null);
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (locationListener != null) firebaseHelper.removeLocationListener(deviceId, locationListener);
        if (safeZoneListener != null) firebaseHelper.removeSafeZoneListener(deviceId, safeZoneListener);
        if (mapWebView != null) {
            mapWebView.destroy();
        }
        super.onDestroy();
    }
}