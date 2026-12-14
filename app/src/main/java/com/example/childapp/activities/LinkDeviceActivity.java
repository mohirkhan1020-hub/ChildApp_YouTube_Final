package com.example.childapp.activities;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.example.childapp.R;
import com.example.childapp.receivers.HeartbeatReceiver;
import com.example.childapp.services.FirebaseCommandService;
import com.example.childapp.utils.*;
import com.example.childapp.workers.*;
import com.google.android.gms.auth.api.signin.*;
import com.google.android.gms.common.api.ApiException;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.*;
import com.google.firebase.auth.*;

public class LinkDeviceActivity extends AppCompatActivity {
    public static final String ACTION_DEVICE_LINKED = "com.example.childapp.ACTION_DEVICE_LINKED";
    private TextInputLayout tilGmail; private TextInputEditText etGmail;
    private MaterialButton btnGoogle, btnManual; private ProgressBar progress;
    private PrefsHelper prefs; private FirebaseHelper fh; private GoogleSignInClient gClient;

    private final ActivityResultLauncher<Intent> gLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), res -> {
        try {
            GoogleSignInAccount acc = GoogleSignIn.getSignedInAccountFromIntent(res.getData()).getResult(ApiException.class);
            if (acc != null && !TextUtils.isEmpty(acc.getEmail())) completeLogin(acc.getEmail(), acc.getDisplayName(), acc.getIdToken());
            else { setLoading(false); Toast.makeText(this, "Could not read Gmail", Toast.LENGTH_SHORT).show(); }
        } catch (ApiException e) {
            setLoading(false);
            Toast.makeText(this, "Google Sign-In cancelled (" + e.getStatusCode() + "). Enter Gmail below.", Toast.LENGTH_LONG).show();
        }
    });

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_link_device);
        prefs = new PrefsHelper(this); fh = new FirebaseHelper(this);
        if (prefs.isDeviceLinked()) { openDash(); return; }

        tilGmail = findViewById(R.id.tilGmailInput); etGmail = findViewById(R.id.etChildGmail);
        btnGoogle = findViewById(R.id.btnGoogleSignIn); btnManual = findViewById(R.id.btnManualGmailContinue);
        progress = findViewById(R.id.progressLinking);

        GoogleSignInOptions.Builder gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).requestEmail();
        int webId = getResources().getIdentifier("default_web_client_id", "string", getPackageName());
        if (webId != 0) gso.requestIdToken(getString(webId));
        gClient = GoogleSignIn.getClient(this, gso.build());

        btnGoogle.setOnClickListener(v -> {
            setLoading(true);
            try { gClient.signOut().addOnCompleteListener(t -> gLauncher.launch(gClient.getSignInIntent())); }
            catch (Exception e) { gLauncher.launch(gClient.getSignInIntent()); }
        });

        btnManual.setOnClickListener(v -> {
            tilGmail.setError(null);
            String email = etGmail.getText() != null ? etGmail.getText().toString().trim() : "";
            if (TextUtils.isEmpty(email) || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                tilGmail.setError("Please enter a valid Gmail address"); return;
            }
            setLoading(true); completeLogin(email, null, null);
        });
    }

    private void completeLogin(String email, String name, String token) {
        if (!TextUtils.isEmpty(token)) {
            FirebaseAuth.getInstance().signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                    .addOnSuccessListener(r -> registerDevice(email, name))
                    .addOnFailureListener(e -> anonAndRegister(email, name));
        } else anonAndRegister(email, name);
    }

    private void anonAndRegister(String email, String name) {
        fh.ensureSignedIn(ok -> {
            if (isFinishing() || isDestroyed()) return;
            if (!ok) { setLoading(false); Toast.makeText(this, R.string.error_auth_failed, Toast.LENGTH_LONG).show(); return; }
            registerDevice(email, name);
        });
    }

    private void registerDevice(String email, String name) {
        fh.linkWithGmailAccount(email, name, AppInfoHelper.getDeviceName(), new FirebaseHelper.LinkCallback() {
            @Override public void onSuccess(String devId) {
                prefs.setDeviceId(devId); prefs.setChildEmail(email);
                prefs.setChildName(!TextUtils.isEmpty(name) ? name : email.split("@")[0]);
                prefs.setOnboardingDone(true); prefs.setSetupComplete(true); prefs.setLastSyncTime(System.currentTimeMillis());
                new Thread(() -> fh.uploadInstalledApps(devId, AppInfoHelper.getInstalledApps(getApplicationContext()))).start();
                sendBroadcast(new Intent(ACTION_DEVICE_LINKED).setPackage(getPackageName()));
                FirebaseCommandService.startService(getApplicationContext());
                HeartbeatReceiver.scheduleNext(getApplicationContext());
                TimeLimitWorker.schedule(getApplicationContext());
                ReportUploadWorker.schedule(getApplicationContext());
                if (!isFinishing() && !isDestroyed()) { setLoading(false); openDash(); }
            }
            @Override public void onFailure(String err) { if (!isFinishing() && !isDestroyed()) { setLoading(false); Toast.makeText(LinkDeviceActivity.this, err, Toast.LENGTH_LONG).show(); } }
        });
    }

    private void openDash() { startActivity(new Intent(this, DashboardActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)); finish(); }
    private void setLoading(boolean l) { progress.setVisibility(l ? View.VISIBLE : View.GONE); btnGoogle.setEnabled(!l); btnManual.setEnabled(!l); etGmail.setEnabled(!l); }
}
