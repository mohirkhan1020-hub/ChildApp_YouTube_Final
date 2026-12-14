package com.example.adminapp.activities;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Base64;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.adminapp.R;
import com.example.adminapp.utils.FirebaseHelper;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;

import java.util.Locale;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public class OneWayAudioActivity extends AppCompatActivity {

    public static final String EXTRA_DEVICE_ID = "extra_device_id";

    private String deviceId = "";
    private volatile boolean isListening = false;
    private volatile boolean isMuted = false;
    private long lastSeq = 0L;
    private long startTimeMs = 0L;

    private FirebaseHelper firebaseHelper;
    private TextView tvAudioStatus, tvAudioTimer, tvAudioChunks;
    private MaterialButton btnToggleAudio, btnMuteAudio;

    private AudioTrack audioTrack;
    private Thread playbackThread;
    private final LinkedBlockingQueue<byte[]> audioQueue = new LinkedBlockingQueue<>(30);
    private int chunkCount = 0;

    private ValueEventListener audioListener, statusListener;
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private final Runnable timerRunnable = new Runnable() {
        @Override
        public void run() {
            if (isListening && !isFinishing()) {
                long sec = (System.currentTimeMillis() - startTimeMs) / 1000L;
                tvAudioTimer.setText(String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60));
                timerHandler.postDelayed(this, 1000L);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_one_way_audio);

        deviceId = getIntent().getStringExtra(EXTRA_DEVICE_ID);
        if (TextUtils.isEmpty(deviceId)) {
            finish();
            return;
        }

        firebaseHelper = new FirebaseHelper(this);

        MaterialToolbar toolbar = findViewById(R.id.toolbarOneWayAudio);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        toolbar.setNavigationOnClickListener(v -> finish());

        tvAudioStatus = findViewById(R.id.tvAudioStatus);
        tvAudioTimer = findViewById(R.id.tvAudioTimer);
        tvAudioChunks = findViewById(R.id.tvAudioChunks);
        btnToggleAudio = findViewById(R.id.btnToggleAudio);
        btnMuteAudio = findViewById(R.id.btnMuteAudio);

        btnToggleAudio.setOnClickListener(v -> {
            if (isListening) stopAudio();
            else startAudio();
        });

        btnMuteAudio.setOnClickListener(v -> {
            isMuted = !isMuted;
            btnMuteAudio.setText(isMuted ? "Unmute Speaker" : "Mute Speaker");
        });

        attachListeners();
        startAudio();
    }

    private void startAudio() {
        isListening = true;
        chunkCount = 0;
        startTimeMs = System.currentTimeMillis();
        tvAudioStatus.setText("Connecting to child microphone...");
        btnToggleAudio.setText("Stop Listening");
        timerHandler.removeCallbacks(timerRunnable);
        timerHandler.post(timerRunnable);

        initAudioTrack();
        firebaseHelper.sendAudioCommand(deviceId, true, (ok, msg) -> {
            if (!ok && !isFinishing()) {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void stopAudio() {
        isListening = false;
        timerHandler.removeCallbacks(timerRunnable);
        tvAudioStatus.setText("Audio stopped");
        btnToggleAudio.setText("Start Listening");
        firebaseHelper.sendAudioCommand(deviceId, false, null);
        releaseAudioTrack();
    }

    private void initAudioTrack() {
        releaseAudioTrack();
        int sampleRate = 8000;
        int minBuf = AudioTrack.getMinBufferSize(sampleRate,
                AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);

        audioTrack = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                .setBufferSizeInBytes(Math.max(minBuf, 16000))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build();
        audioTrack.play();

        playbackThread = new Thread(() -> {
            while (isListening) {
                try {
                    byte[] pcm = audioQueue.poll(300, TimeUnit.MILLISECONDS);
                    if (pcm != null && audioTrack != null && !isMuted) {
                        audioTrack.write(pcm, 0, pcm.length);
                    }
                } catch (InterruptedException e) {
                    break;
                } catch (Exception ignored) {}
            }
        }, "AudioPlaybackThread");
        playbackThread.start();
    }

    private void releaseAudioTrack() {
        if (playbackThread != null) {
            playbackThread.interrupt();
            playbackThread = null;
        }
        audioQueue.clear();
        if (audioTrack != null) {
            try {
                audioTrack.stop();
                audioTrack.release();
            } catch (Exception ignored) {}
            audioTrack = null;
        }
    }

    private void attachListeners() {
        audioListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists() || !isListening || isFinishing()) return;
                String b64 = snapshot.child("data").getValue(String.class);
                Long seqObj = snapshot.child("seq").getValue(Long.class);
                long seq = seqObj != null ? seqObj : 0L;
                if (TextUtils.isEmpty(b64) || seq <= lastSeq) return;
                lastSeq = seq;

                try {
                    byte[] pcm = Base64.decode(b64, Base64.DEFAULT);
                    if (!audioQueue.offer(pcm)) {
                        audioQueue.poll();
                        audioQueue.offer(pcm);
                    }
                    chunkCount++;
                    tvAudioChunks.setText("Audio Packets Received: " + chunkCount);
                    tvAudioStatus.setText("Listening Live (8kHz PCM)");
                } catch (Exception ignored) {}
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToLiveStream(deviceId, "audio", audioListener);

        statusListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists() || isFinishing()) return;
                String status = snapshot.child("status").getValue(String.class);
                String info = snapshot.child("info").getValue(String.class);
                if (!TextUtils.isEmpty(status)) {
                    tvAudioStatus.setText(status + (!TextUtils.isEmpty(info) ? " • " + info : ""));
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        firebaseHelper.listenToLiveStatus(deviceId, "audio", statusListener);
    }

    @Override
    protected void onDestroy() {
        if (isListening) {
            firebaseHelper.sendAudioCommand(deviceId, false, null);
        }
        timerHandler.removeCallbacks(timerRunnable);
        releaseAudioTrack();
        if (audioListener != null) firebaseHelper.removeLiveStreamListener(deviceId, "audio", audioListener);
        if (statusListener != null) firebaseHelper.removeLiveStatusListener(deviceId, "audio", statusListener);
        super.onDestroy();
    }
}
