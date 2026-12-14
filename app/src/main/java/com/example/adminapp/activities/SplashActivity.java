package com.example.adminapp.activities;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;

import com.example.adminapp.R;
import com.example.adminapp.utils.FirebaseHelper;

// [1] SplashActivity: 2-second splash -> Login or DeviceList
public class SplashActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        FirebaseHelper firebaseHelper = new FirebaseHelper(this);

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            Class<?> next = firebaseHelper.getCurrentUser() != null
                    ? DeviceListActivity.class
                    : LoginActivity.class;
            startActivity(new Intent(SplashActivity.this, next));
            finish();
        }, 2000L);
    }
}
