package com.example.childapp;

import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.Log;
import android.widget.Toast;

public class ChildAppApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            String stack = Log.getStackTraceString(throwable);
            String shortMsg = throwable.getClass().getSimpleName() + ": " + throwable.getMessage();
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("CrashLog", stack));
                }
            } catch (Throwable ignored) {}

            new Thread(() -> {
                Looper.prepare();
                Toast.makeText(getApplicationContext(), "Crash Copied: " + shortMsg, Toast.LENGTH_LONG).show();
                Looper.loop();
            }).start();

            try {
                Thread.sleep(2500);
            } catch (InterruptedException ignored) {}

            Process.killProcess(Process.myPid());
            System.exit(1);
        });
    }
}
