package com.contoh.aplikasiku;

import android.Manifest;
import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.IBinder;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    public static final String ACTION_START = "ACTION_START";
    public static final String ACTION_STOP = "ACTION_STOP";
    public static final String ACTION_PAUSE_RESUME = "ACTION_PAUSE_RESUME";

    private static boolean isRecording = false;
    private static boolean isPaused = false;
    private static File lastSavedFile = null;

    private TextView tvStatus;
    private Button btnRecordStop;
    private Button btnPauseResume;
    private Button btnFolder;
    private Button btnShare;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean audioGranted = result.getOrDefault(Manifest.permission.RECORD_AUDIO, false);
                if (Boolean.TRUE.equals(audioGranted)) {
                    showControlDialog();
                } else {
                    Toast.makeText(this, "Izin mikrofon diperlukan untuk merekam suara", Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        checkPermissionsAndShowDialog();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateUiState();
    }

    private void checkPermissionsAndShowDialog() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissionLauncher.launch(new String[]{
                        Manifest.permission.RECORD_AUDIO,
                        Manifest.permission.POST_NOTIFICATIONS
                });
            } else {
                showControlDialog();
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionLauncher.launch(new String[]{
                        Manifest.permission.RECORD_AUDIO,
                        Manifest.permission.POST_NOTIFICATIONS
                });
            } else {
                permissionLauncher.launch(new String[]{Manifest.permission.RECORD_AUDIO});
            }
        }
    }

    private void showControlDialog() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        tvStatus = new TextView(this);
        tvStatus.setText("Status: Siap merekam (Audio Jernih PCM 44.1kHz)");
        tvStatus.setPadding(0, 0, 0, pad);
        root.addView(tvStatus);

        // Baris 1: Mulai/Hentikan Perekaman & Jeda/Lanjutkan Perekaman
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);

        btnRecordStop = new Button(this);
        btnRecordStop.setText("Mulai Rekam");
        btnRecordStop.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        btnPauseResume = new Button(this);
        btnPauseResume.setText("Jeda");
        btnPauseResume.setEnabled(false);
        btnPauseResume.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        row1.addView(btnRecordStop);
        row1.addView(btnPauseResume);
        root.addView(row1);

        // Baris 2: Folder Audio & Bagikan Audio
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(0, pad / 2, 0, 0);

        btnFolder = new Button(this);
        btnFolder.setText("Folder Audio");
        btnFolder.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        btnShare = new Button(this);
        btnShare.setText("Bagikan");
        btnShare.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        row2.addView(btnFolder);
        row2.addView(btnShare);
        root.addView(row2);

        btnRecordStop.setOnClickListener(v -> {
            if (!isRecording) {
                sendServiceCommand(ACTION_START);
                isRecording = true;
                isPaused = false;
                Toast.makeText(this, "Perekaman dimulai. Kamu bisa keluar ke game/aplikasi lain.", Toast.LENGTH_SHORT).show();
            } else {
                sendServiceCommand(ACTION_STOP);
                isRecording = false;
                isPaused = false;
                Toast.makeText(this, "Perekaman dihentikan & disimpan", Toast.LENGTH_SHORT).show();
            }
            updateUiState();
        });

        btnPauseResume.setOnClickListener(v -> {
            if (isRecording) {
                sendServiceCommand(ACTION_PAUSE_RESUME);
                isPaused = !isPaused;
                updateUiState();
            }
        });

        btnFolder.setOnClickListener(v -> openAudioFolderDialog());

        btnShare.setOnClickListener(v -> shareLastAudio());

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Perekam Suara & Review")
                .setView(root)
                .setNeutralButton("Keluar ke Aplikasi/Game", (d, w) -> {
                    Intent homeIntent = new Intent(Intent.ACTION_MAIN);
                    homeIntent.addCategory(Intent.CATEGORY_HOME);
                    homeIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(homeIntent);
                })
                .setPositiveButton("Tutup Dialog", (d, w) -> d.dismiss())
                .setCancelable(false)
                .create();

        updateUiState();
        dialog.show();
    }

    private void updateUiState() {
        if (tvStatus == null || btnRecordStop == null || btnPauseResume == null) return;
        if (!isRecording) {
            tvStatus.setText("Status: Siap merekam (WAV 44.1kHz Mono Jernih)");
            btnRecordStop.setText("Mulai Rekam");
            btnPauseResume.setText("Jeda");
            btnPauseResume.setEnabled(false);
        } else if (!isPaused) {
            tvStatus.setText("Status: SEDANG MEREKAM (aktif di latar belakang)");
            btnRecordStop.setText("Hentikan");
            btnPauseResume.setText("Jeda");
            btnPauseResume.setEnabled(true);
        } else {
            tvStatus.setText("Status: DIJEDA");
            btnRecordStop.setText("Hentikan");
            btnPauseResume.setText("Lanjutkan");
            btnPauseResume.setEnabled(true);
        }
    }

    private File getAudioDirectory() {
        File dir = new File(getExternalFilesDir(Environment.DIRECTORY_MUSIC), "RekamanReview");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private void openAudioFolderDialog() {
        File dir = getAudioDirectory();
        File[] files = dir.listFiles((d, name) -> name.endsWith(".wav"));
        if (files == null || files.length == 0) {
            new AlertDialog.Builder(this)
                    .setTitle("Folder Audio")
                    .setMessage("Belum ada file rekaman.\nLokasi folder:\n" + dir.getAbsolutePath())
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        String[] names = new String[files.length];
        for (int i = 0; i < files.length; i++) {
            names[i] = files[i].getName();
        }

        new AlertDialog.Builder(this)
                .setTitle("Folder Audio (" + files.length + " file)")
                .setItems(names, (dialog, which) -> {
                    lastSavedFile = files[which];
                    shareFile(lastSavedFile);
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void shareLastAudio() {
        if (lastSavedFile != null && lastSavedFile.exists()) {
            shareFile(lastSavedFile);
            return;
        }
        File dir = getAudioDirectory();
        File[] files = dir.listFiles((d, name) -> name.endsWith(".wav"));
        if (files != null && files.length > 0) {
            File newest = files[0];
            for (File f : files) {
                if (f.lastModified() > newest.lastModified()) newest = f;
            }
            shareFile(newest);
        } else {
            Toast.makeText(this, "Belum ada audio untuk dibagikan", Toast.LENGTH_SHORT).show();
        }
    }

    private void shareFile(File file) {
        try {
            var uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("audio/wav");
            shareIntent.putExtra(Intent.EXTRA_STREAM, uri);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(shareIntent, "Bagikan File Audio"));
        } catch (Exception e) {
            Toast.makeText(this, "Gagal membagikan file: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void sendServiceCommand(String action) {
        Intent intent = new Intent(this, AudioRecordService.class);
        intent.setAction(action);
        ContextCompat.startForegroundService(this, intent);
    }

    // =========================================================================
    // FOREGROUND SERVICE UNTUK PEREKAMAN JERNIH DI LATAR BELAKANG
    // =========================================================================
    public static class AudioRecordService extends Service {

        private static final String CHANNEL_ID = "audio_record_channel";
        private static final int NOTIF_ID = 101;
        private static final int SAMPLE_RATE = 44100;

        private AudioRecord audioRecord;
        private Thread recordingThread;
        private volatile boolean running = false;
        private volatile boolean paused = false;
        private File currentWavFile;
        private long pcmDataBytes = 0;

        @Override
        public void onCreate() {
            super.onCreate();
            createNotificationChannel();
        }

        @Override
        public int onStartCommand(Intent intent, int flags, int startId) {
            if (intent == null || intent.getAction() == null) return START_NOT_STICKY;

            String action = intent.getAction();
            if (ACTION_START.equals(action)) {
                startForeground(NOTIF_ID, buildNotification("Sedang merekam audio jernih..."));
                startPcmRecording();
            } else if (ACTION_PAUSE_RESUME.equals(action)) {
                paused = !paused;
                MainActivity.isPaused = paused;
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                nm.notify(NOTIF_ID, buildNotification(paused ? "Perekaman dijeda" : "Melanjutkan perekaman..."));
            } else if (ACTION_STOP.equals(action)) {
                stopPcmRecording();
                MainActivity.isRecording = false;
                MainActivity.isPaused = false;
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }
            return START_STICKY;
        }

        private void startPcmRecording() {
            if (running) return;
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                return;
            }

            int channelConfig = AudioFormat.CHANNEL_IN_MONO;
            int audioFormat = AudioFormat.ENCODING_PCM_16BIT;
            int minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, channelConfig, audioFormat);
            int bufferSize = Math.max(minBuffer * 2, 4096);

            // VOICE_RECOGNITION sering mengaktifkan pemrosesan input suara yang lebih bersih pada banyak perangkat
            audioRecord = new AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    channelConfig,
                    audioFormat,
                    bufferSize
            );

            if (audioRecord.getState() != AudioRecord.STATE_INITIALIZED) {
                Toast.makeText(this, "Gagal menginisialisasi mikrofon", Toast.LENGTH_SHORT).show();
                return;
            }

            File dir = new File(getExternalFilesDir(Environment.DIRECTORY_MUSIC), "RekamanReview");
            if (!dir.exists()) dir.mkdirs();

            String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
            currentWavFile = new File(dir, "Review_" + stamp + ".wav");
            MainActivity.lastSavedFile = currentWavFile;
            pcmDataBytes = 0;
            paused = false;
            running = true;

            audioRecord.startRecording();

            recordingThread = new Thread(() -> {
                byte[] buffer = new byte[bufferSize];
                try (FileOutputStream fos = new FileOutputStream(currentWavFile)) {
                    // Tulis 44 byte header WAV sementara
                    fos.write(new byte[44]);

                    while (running) {
                        if (paused) {
                            Thread.sleep(80);
                            continue;
                        }
                        int read = audioRecord.read(buffer, 0, buffer.length);
                        if (read > 0) {
                            fos.write(buffer, 0, read);
                            pcmDataBytes += read;
                        }
                    }
                } catch (IOException | InterruptedException ignored) {
                } finally {
                    writeWavHeader(currentWavFile, pcmDataBytes, SAMPLE_RATE, 1, 16);
                }
            }, "AudioRecorderThread");

            recordingThread.start();
        }

        private void stopPcmRecording() {
            running = false;
            paused = false;
            if (recordingThread != null) {
                try {
                    recordingThread.join(1500);
                } catch (InterruptedException ignored) {
                }
                recordingThread = null;
            }
            if (audioRecord != null) {
                try {
                    if (audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
                        audioRecord.stop();
                    }
                    audioRecord.release();
                } catch (Exception ignored) {
                }
                audioRecord = null;
            }
        }

        private void writeWavHeader(File wavFile, long totalAudioLen, int sampleRate, int channels, int bitsPerSample) {
            if (wavFile == null || !wavFile.exists()) return;
            long totalDataLen = totalAudioLen + 36;
            long byteRate = sampleRate * channels * bitsPerSample / 8L;

            byte[] header = new byte[44];
            header[0] = 'R'; header[1] = 'I'; header[2] = 'F'; header[3] = 'F';
            writeIntLE(header, 4, (int) totalDataLen);
            header[8] = 'W'; header[9] = 'A'; header[10] = 'V'; header[11] = 'E';
            header[12] = 'f'; header[13] = 'm'; header[14] = 't'; header[15] = ' ';
            writeIntLE(header, 16, 16);
            writeShortLE(header, 20, (short) 1); // PCM
            writeShortLE(header, 22, (short) channels);
            writeIntLE(header, 24, sampleRate);
            writeIntLE(header, 28, (int) byteRate);
            writeShortLE(header, 32, (short) (channels * bitsPerSample / 8));
            writeShortLE(header, 34, (short) bitsPerSample);
            header[36] = 'd'; header[37] = 'a'; header[38] = 't'; header[39] = 'a';
            writeIntLE(header, 40, (int) totalAudioLen);

            try (RandomAccessFile raf = new RandomAccessFile(wavFile, "rw")) {
                raf.seek(0);
                raf.write(header);
            } catch (IOException ignored) {
            }
        }

        private void writeIntLE(byte[] b, int offset, int val) {
            ByteBuffer bb = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(val);
            System.arraycopy(bb.array(), 0, b, offset, 4);
        }

        private void writeShortLE(byte[] b, int offset, short val) {
            ByteBuffer bb = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(val);
            System.arraycopy(bb.array(), 0, b, offset, 2);
        }

        private Notification buildNotification(String contentText) {
            Intent openIntent = new Intent(this, MainActivity.class);
            PendingIntent pi = PendingIntent.getActivity(
                    this, 0, openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new Notification.Builder(this, CHANNEL_ID)
                    : new Notification.Builder(this);

            return builder
                    .setContentTitle("Perekam Audio Aktif")
                    .setContentText(contentText)
                    .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                    .setContentIntent(pi)
                    .setOngoing(true)
                    .build();
        }

        private void createNotificationChannel() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        "Perekaman Suara Latar Belakang",
                        NotificationManager.IMPORTANCE_LOW
                );
                NotificationManager nm = getSystemService(NotificationManager.class);
                if (nm != null) nm.createNotificationChannel(channel);
            }
        }

        @Nullable
        @Override
        public IBinder onBind(Intent intent) {
            return null;
        }

        @Override
        public void onDestroy() {
            stopPcmRecording();
            super.onDestroy();
        }
    }
}