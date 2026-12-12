package com.rafa;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class MainActivity extends Activity implements TextToSpeech.OnInitListener {

    private enum ScreenMode {
        BOAT_CONTROL,
        RACE_MODE
    }

    private enum DestinationType {
        NONE("Belum Dipilih", 0f),
        RUMAH_POHON("Rumah Pohon", 1200f),
        BENGKEL_SERVIS("Bengkel Servis Perahu", 2200f),
        BENGKEL_MODIF("Bengkel Modif Perahu", 3400f),
        SPBU_PERAHU("Tempat Isi Bensin Perahu", 4500f),
        WARUNG_SUNGAI("Warung Pinggir Sungai", 5600f),
        TEMPAT_BALAP("Tempat Balap Perahu", 7000f),
        TURNAMEN_PERAHU("Turnamen Perahu", 9000f);

        final String title;
        final float targetDistanceMeters;

        DestinationType(String title, float dist) {
            this.title = title;
            this.targetDistanceMeters = dist;
        }
    }

    private static class Obstacle {
        float yWorld;
        float laneOffset;
        boolean isTree;
        float speedKmh;
        boolean announced;

        Obstacle(float yWorld, float laneOffset, boolean isTree, float speedKmh) {
            this.yWorld = yWorld;
            this.laneOffset = laneOffset;
            this.isTree = isTree;
            this.speedKmh = speedKmh;
            this.announced = false;
        }
    }

    private static class RivalsBoat {
        String name;
        float progressMeters;
        float laneOffset;
        float maxSpeed;
        int color;

        RivalsBoat(String name, float startPos, float lane, float maxSpeed, int color) {
            this.name = name;
            this.progressMeters = startPos;
            this.laneOffset = lane;
            this.maxSpeed = maxSpeed;
            this.color = color;
        }
    }

    private static final String[] RIVER_NAMES = {
        "Sungai Kapuas",
        "Sungai Mahakam",
        "Sungai Musi",
        "Sungai Barito",
        "Sungai Brantas",
        "Sungai Bengawan Solo",
        "Sungai Citarum",
        "Sungai Batanghari"
    };

    private static final String[] DAYS_ID = {
        "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu"
    };

    // --- Waktu Mulai Senin Tahun 2028 ---
    // 1 jam game = 10 menit nyata -> 1 detik nyata = 6 detik game (3600 detik game / 600 detik nyata)
    private int dayIndex = 0;
    private int yearValue = 2028;
    private float inGameSecondsToday = 8f * 3600f; // mulai jam 08:00 pagi

    // --- Ekonomi & Kondisi ---
    private long money = 2_000_000L;
    private float fuel = 100f;
    private float hullCondition = 100f;
    private float hunger = 100f;
    private float energy = 100f;
    private boolean engineOn = false;
    private boolean ttsEnabled = true;
    private boolean soundEnabled = true;
    private int riverSegmentKmStep = 1;

    // --- Modifikasi (Mesin sampai Level 10 -> max 300 km/jam) ---
    private int propellerLevel = 1;
    private int bowLevel = 1;
    private int engineLevel = 1;
    private int hullArmorLevel = 1;
    private int bodyColor = Color.parseColor("#FF7043");
    private final int[] availableColors = {
        Color.parseColor("#FF7043"),
        Color.parseColor("#29B6F6"),
        Color.parseColor("#FFEE58"),
        Color.parseColor("#66BB6A"),
        Color.parseColor("#AB47BC"),
        Color.parseColor("#EF5350")
    };
    private int colorIndex = 0;

    // --- Navigasi & Kecepatan ---
    private ScreenMode currentMode = ScreenMode.BOAT_CONTROL;
    private DestinationType activeDestination = DestinationType.NONE;
    private float distanceMeters = 0f;
    private float boatLane = 0f;
    private float speedKmh = 0f;
    private float targetSpeedKmh = 0f;
    private boolean headingReversed = false;
    private int lastRiverIndex = -1;

    private boolean leftHeld = false;
    private boolean rightHeld = false;

    // --- Balapan / Turnamen ---
    private boolean raceActive = false;
    private boolean isTournamentMatch = false;
    private float racePlayerMeters = 0f;
    private final float raceLengthMeters = 2000f;
    private final List<RivalsBoat> rivals = new ArrayList<>();

    // --- Rintangan & Loop ---
    private final List<Obstacle> obstacles = new ArrayList<>();
    private final Random random = new Random();
    private final Handler loopHandler = new Handler(Looper.getMainLooper());
    private long lastFrameTime = 0L;

    // --- Audio & TTS ---
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private MediaPlayer riverPlayer;
    private MediaPlayer nyalaPlayer;
    private MediaPlayer enginePlayer;
    private MediaPlayer sfxPlayer;
    private float currentEnginePitch = 1.0f;
    private float currentEngineAudioSpeed = 1.0f;
    private float engineStartupTimer = 0f;
    private float audioUpdateCooldown = 0f;

    // --- UI Programmatic ---
    private FrameLayout rootLayout;
    private RiverCanvasView gameCanvasView;
    private LinearLayout controlHudLayout;
    private LinearLayout raceHudLayout;
    private TextView hudInfoText;
    private TextView raceHudText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        tts = new TextToSpeech(this, this);
        initAudioPlayers();
        spawnInitialObstacles();

        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(Color.parseColor("#0B3C5D"));

        gameCanvasView = new RiverCanvasView(this);
        rootLayout.addView(gameCanvasView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        buildBoatControlHud();
        buildRaceHud();

        setContentView(rootLayout);
        switchMode(ScreenMode.BOAT_CONTROL);
        startGameLoop();
    }

    private void initAudioPlayers() {
        riverPlayer = createRawPlayer("sungai", true);
        if (riverPlayer != null) {
            riverPlayer.setVolume(0.75f, 0.75f);
            if (soundEnabled) {
                try { riverPlayer.start(); } catch (Exception ignored) {}
            }
        }

        enginePlayer = createRawPlayer("mesin", true);
        if (enginePlayer != null) {
            // Volume suara perahu 30%
            enginePlayer.setVolume(0.30f, 0.30f);
        }
    }

    private MediaPlayer createRawPlayer(String rawName, boolean looping) {
        try {
            int resId = getResources().getIdentifier(rawName, "raw", getPackageName());
            if (resId != 0) {
                MediaPlayer mp = MediaPlayer.create(this, resId);
                if (mp != null) {
                    mp.setLooping(looping);
                    return mp;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private void playNyalaThenMesin() {
        if (!soundEnabled) return;

        stopNyalaPlayer();
        MediaPlayer np = createRawPlayer("nyala", false);
        if (np != null) {
            nyalaPlayer = np;
            nyalaPlayer.setVolume(0.30f, 0.30f);
            nyalaPlayer.setOnCompletionListener(mp -> {
                stopNyalaPlayer();
                startEngineLoopSound();
            });
            try {
                nyalaPlayer.start();
            } catch (Exception ignored) {
                startEngineLoopSound();
            }
        } else {
            // Jika nyala.mp3 belum ada di res/raw, tetap jalankan mesin.mp3
            startEngineLoopSound();
        }
    }

    private void stopNyalaPlayer() {
        if (nyalaPlayer != null) {
            try {
                if (nyalaPlayer.isPlaying()) nyalaPlayer.stop();
                nyalaPlayer.release();
            } catch (Exception ignored) {}
            nyalaPlayer = null;
        }
    }

    private void startEngineLoopSound() {
        if (!soundEnabled || !engineOn) return;
        if (enginePlayer != null) {
            try {
                enginePlayer.setVolume(0.30f, 0.30f);
                enginePlayer.setLooping(true);
                applyEnginePlaybackParams(currentEnginePitch, currentEngineAudioSpeed);
                if (!enginePlayer.isPlaying()) {
                    enginePlayer.start();
                }
            } catch (Exception ignored) {}
        }
    }

    private void stopEngineSoundCompletely() {
        stopNyalaPlayer();
        if (enginePlayer != null) {
            try {
                if (enginePlayer.isPlaying()) {
                    enginePlayer.pause();
                }
            } catch (Exception ignored) {}
        }
    }

    private void playOneShotSound(String rawName, float vol) {
        if (!soundEnabled) return;
        try {
            int resId = getResources().getIdentifier(rawName, "raw", getPackageName());
            if (resId != 0) {
                if (sfxPlayer != null) {
                    sfxPlayer.release();
                    sfxPlayer = null;
                }
                sfxPlayer = MediaPlayer.create(this, resId);
                if (sfxPlayer != null) {
                    sfxPlayer.setVolume(vol, vol);
                    sfxPlayer.setLooping(false);
                    sfxPlayer.start();
                }
            }
        } catch (Exception ignored) {}
    }

    private void speak(String text) {
        if (ttsEnabled && ttsReady && tts != null && text != null && !text.isEmpty()) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "BOAT_TTS_" + System.currentTimeMillis());
        }
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            int langResult = tts.setLanguage(new Locale("id", "ID"));
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.getDefault());
            }
            ttsReady = true;
            speak("Kontrol perahu siap. Buka dashboard untuk menyalakan mesin perahu.");
        }
    }

    private String getCurrentDayName() {
        return DAYS_ID[dayIndex % DAYS_ID.length];
    }

    private String getFormattedClock() {
        int totalSec = ((int) inGameSecondsToday) % 86400;
        int hh = totalSec / 3600;
        int mm = (totalSec % 3600) / 60;
        return String.format(Locale.US, "%02d:%02d", hh, mm);
    }

    private boolean isTournamentOpenToday() {
        String d = getCurrentDayName();
        return d.equals("Sabtu") || d.equals("Minggu");
    }

    private String getCurrentRiverName() {
        float stepMeters = riverSegmentKmStep * 1000f;
        int idx = Math.max(0, (int) (Math.abs(distanceMeters) / stepMeters)) % RIVER_NAMES.length;
        return RIVER_NAMES[idx];
    }

    // Perahu lain agak jarang, pohon tumbang sangat jarang
    private void spawnInitialObstacles() {
        obstacles.clear();
        for (int i = 1; i <= 7; i++) {
            float yPos = distanceMeters + i * 240f;
            boolean tree = (i % 6 == 0) && (random.nextInt(100) < 25);
            float lane = (random.nextFloat() * 1.2f) - 0.6f;
            float rivalSpeedKmh = tree ? 0f : (35f + random.nextFloat() * 30f);
            obstacles.add(new Obstacle(yPos, lane, tree, rivalSpeedKmh));
        }
    }

    private Obstacle createNextObstacle(float baseMeters) {
        float spacing = 230f + random.nextFloat() * 170f;
        // Sangat jarang pohon tumbang (~12% peluang)
        boolean tree = random.nextInt(100) < 12;
        if (tree) {
            spacing += 260f;
        }
        float lane = (random.nextFloat() * 1.2f) - 0.6f;
        float rivalSpeedKmh = tree ? 0f : (35f + random.nextFloat() * 30f);
        return new Obstacle(baseMeters + spacing, lane, tree, rivalSpeedKmh);
    }

    // --- Susunan Tombol: GAS dan REM berdampingan (ketuk), lalu KIRI, KANAN, PUTAR BALIK, DASHBOARD, PILIH TUJUAN ---
    private void buildBoatControlHud() {
        controlHudLayout = new LinearLayout(this);
        controlHudLayout.setOrientation(LinearLayout.VERTICAL);
        controlHudLayout.setPadding(20, 20, 20, 20);

        hudInfoText = new TextView(this);
        hudInfoText.setTextColor(Color.WHITE);
        hudInfoText.setTextSize(13f);
        hudInfoText.setTypeface(Typeface.MONOSPACE);
        hudInfoText.setBackgroundColor(Color.parseColor("#B0072238"));
        hudInfoText.setPadding(16, 12, 16, 12);
        controlHudLayout.addView(hudInfoText);

        View flexSpacer = new View(this);
        controlHudLayout.addView(flexSpacer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        // 1. Baris GAS dan REM berdampingan (keduanya pakai ketuk)
        LinearLayout gasBrakeRow = new LinearLayout(this);
        gasBrakeRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams gbParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        gbParams.bottomMargin = 12;

        Button btnGasTap = makeButton("GAS (+10 KM/J)", "#2E7D32", v -> tapGas());
        Button btnBrakeTap = makeButton("REM (-10 KM/J)", "#D84315", v -> tapBrake());

        gasBrakeRow.addView(btnGasTap, new LinearLayout.LayoutParams(0, 115, 1f));
        gasBrakeRow.addView(spacer(10));
        gasBrakeRow.addView(btnBrakeTap, new LinearLayout.LayoutParams(0, 115, 1f));
        controlHudLayout.addView(gasBrakeRow, gbParams);

        // 2. Baris KIRI, KANAN, PUTAR BALIK
        LinearLayout steerRow = new LinearLayout(this);
        steerRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams steerRowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        steerRowParams.bottomMargin = 12;

        Button btnLeft = makeHoldButton("KIRI", "#0277BD",
                () -> leftHeld = true,
                () -> leftHeld = false);
        Button btnRight = makeHoldButton("KANAN", "#0277BD",
                () -> rightHeld = true,
                () -> rightHeld = false);
        Button btnUTurn = makeButton("PUTAR BALIK", "#6A1B9A", v -> doUTurn());

        steerRow.addView(btnLeft, new LinearLayout.LayoutParams(0, 110, 1f));
        steerRow.addView(spacer(10));
        steerRow.addView(btnRight, new LinearLayout.LayoutParams(0, 110, 1f));
        steerRow.addView(spacer(10));
        steerRow.addView(btnUTurn, new LinearLayout.LayoutParams(0, 110, 1f));
        controlHudLayout.addView(steerRow, steerRowParams);

        // 3. Setelah PUTAR BALIK: DASHBOARD & PILIH TUJUAN
        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);

        Button btnDashboard = makeButton("DASHBOARD", "#1565C0", v -> showDashboardDialog());
        Button btnDestination = makeButton("PILIH TUJUAN", "#00838F", v -> showDestinationDialog());

        bottomRow.addView(btnDashboard, new LinearLayout.LayoutParams(0, 115, 1f));
        bottomRow.addView(spacer(12));
        bottomRow.addView(btnDestination, new LinearLayout.LayoutParams(0, 115, 1f));
        controlHudLayout.addView(bottomRow);

        rootLayout.addView(controlHudLayout, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
    }

    private void buildRaceHud() {
        raceHudLayout = new LinearLayout(this);
        raceHudLayout.setOrientation(LinearLayout.VERTICAL);
        raceHudLayout.setPadding(20, 20, 20, 20);
        raceHudLayout.setVisibility(View.GONE);

        raceHudText = new TextView(this);
        raceHudText.setTextColor(Color.WHITE);
        raceHudText.setTextSize(14f);
        raceHudText.setTypeface(Typeface.MONOSPACE);
        raceHudText.setBackgroundColor(Color.parseColor("#CC3E1000"));
        raceHudText.setPadding(16, 12, 16, 12);
        raceHudLayout.addView(raceHudText);

        Button btnAbortRace = makeButton("Keluar Balapan", "#B71C1C", v -> finishRace(false));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        p.topMargin = 10;
        raceHudLayout.addView(btnAbortRace, p);

        View flexSpacer = new View(this);
        raceHudLayout.addView(flexSpacer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        LinearLayout rGasBrake = new LinearLayout(this);
        rGasBrake.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        gp.bottomMargin = 10;
        Button rGasTap = makeButton("GAS (+10 KM/J)", "#E65100", v -> tapGas());
        Button rBrakeTap = makeButton("REM (-10 KM/J)", "#D84315", v -> tapBrake());
        rGasBrake.addView(rGasTap, new LinearLayout.LayoutParams(0, 110, 1f));
        rGasBrake.addView(spacer(10));
        rGasBrake.addView(rBrakeTap, new LinearLayout.LayoutParams(0, 110, 1f));
        raceHudLayout.addView(rGasBrake, gp);

        LinearLayout raceSteer = new LinearLayout(this);
        raceSteer.setOrientation(LinearLayout.HORIZONTAL);
        Button rLeft = makeHoldButton("KIRI", "#0277BD", () -> leftHeld = true, () -> leftHeld = false);
        Button rRight = makeHoldButton("KANAN", "#0277BD", () -> rightHeld = true, () -> rightHeld = false);
        raceSteer.addView(rLeft, new LinearLayout.LayoutParams(0, 115, 1f));
        raceSteer.addView(spacer(10));
        raceSteer.addView(rRight, new LinearLayout.LayoutParams(0, 115, 1f));
        raceHudLayout.addView(raceSteer);

        rootLayout.addView(raceHudLayout, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
    }

    private void tapGas() {
        if (!engineOn) {
            Toast.makeText(this, "Nyalakan mesin perahu dulu di Dashboard!", Toast.LENGTH_SHORT).show();
            speak("Mesin perahu belum menyala. Buka dashboard untuk menyalakan mesin perahu.");
            return;
        }
        if (fuel <= 0f) {
            Toast.makeText(this, "Bensin habis!", Toast.LENGTH_SHORT).show();
            return;
        }
        float maxKmh = getMaxSpeedKmh();
        targetSpeedKmh = Math.min(maxKmh, targetSpeedKmh + 10f);
        Toast.makeText(this, String.format(Locale.US, "Target Gas: %.0f km/j", targetSpeedKmh), Toast.LENGTH_SHORT).show();
    }

    private void tapBrake() {
        targetSpeedKmh = Math.max(0f, targetSpeedKmh - 10f);
        Toast.makeText(this, String.format(Locale.US, "Target Rem: %.0f km/j", targetSpeedKmh), Toast.LENGTH_SHORT).show();
    }

    private View spacer(int widthDp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(widthDp, 1));
        return v;
    }

    private Button makeButton(String text, String hexColor, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(12f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackgroundColor(Color.parseColor(hexColor));
        b.setOnClickListener(listener);
        return b;
    }

    private Button makeHoldButton(String text, String hexColor, Runnable onDown, Runnable onUp) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(12f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackgroundColor(Color.parseColor(hexColor));
        b.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                v.setPressed(true);
                onDown.run();
                return true;
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                v.setPressed(false);
                onUp.run();
                return true;
            }
            return false;
        });
        return b;
    }

    private void switchMode(ScreenMode mode) {
        currentMode = mode;
        if (mode == ScreenMode.BOAT_CONTROL) {
            controlHudLayout.setVisibility(View.VISIBLE);
            raceHudLayout.setVisibility(View.GONE);
            raceActive = false;
        } else if (mode == ScreenMode.RACE_MODE) {
            controlHudLayout.setVisibility(View.GONE);
            raceHudLayout.setVisibility(View.VISIBLE);
            startBoatRace();
        }
    }

    private void toggleEngine() {
        if (!engineOn) {
            if (fuel <= 0f) {
                Toast.makeText(this, "Bensin habis! Isi bensin dulu.", Toast.LENGTH_SHORT).show();
                speak("Bensin habis. Silakan isi bensin terlebih dahulu.");
                return;
            }
            engineOn = true;
            targetSpeedKmh = 0f;
            engineStartupTimer = 1.4f;
            currentEnginePitch = 0.65f;
            currentEngineAudioSpeed = 0.75f;

            // Panggil nyala.mp3 dulu, lalu otomatis lanjut ke mesin.mp3
            playNyalaThenMesin();
            speak("Menyalakan mesin perahu.");
        } else {
            turnOffEngineSilent();
            speak("Mesin perahu dimatikan.");
        }
    }

    private void turnOffEngineSilent() {
        engineOn = false;
        targetSpeedKmh = 0f;
        speedKmh = 0f;
        stopEngineSoundCompletely();
    }

    private void updateEngineSoundPitchAndSpeed(float dt) {
        if (!soundEnabled || enginePlayer == null || !engineOn) return;
        // Jika nyala.mp3 masih diputar, tunggu sampai selesai lalu lanjut mesin.mp3
        if (nyalaPlayer != null && nyalaPlayer.isPlaying()) return;

        try {
            if (!enginePlayer.isPlaying()) {
                enginePlayer.setVolume(0.30f, 0.30f);
                enginePlayer.start();
            }
        } catch (Exception ignored) {}

        float maxKmh = getMaxSpeedKmh();
        float speedRatio = Math.max(0f, Math.min(1f, speedKmh / Math.max(1f, maxKmh)));

        float targetPitch;
        float targetAudioSpeed;

        if (engineStartupTimer > 0f) {
            engineStartupTimer -= dt;
            float progress = 1f - Math.max(0f, engineStartupTimer / 1.4f);
            targetPitch = 0.65f + progress * 0.35f;
            targetAudioSpeed = 0.75f + progress * 0.25f;
        } else {
            targetPitch = 0.92f + speedRatio * 0.48f;
            targetPitch = Math.max(0.88f, Math.min(1.45f, targetPitch));

            targetAudioSpeed = 0.95f + speedRatio * 0.25f;
            targetAudioSpeed = Math.max(0.92f, Math.min(1.20f, targetAudioSpeed));
        }

        float smoothRate = 2.2f;
        currentEnginePitch += (targetPitch - currentEnginePitch) * Math.min(1f, smoothRate * dt);
        currentEngineAudioSpeed += (targetAudioSpeed - currentEngineAudioSpeed) * Math.min(1f, smoothRate * dt);

        audioUpdateCooldown -= dt;
        if (audioUpdateCooldown <= 0f) {
            audioUpdateCooldown = 0.08f;
            applyEnginePlaybackParams(currentEnginePitch, currentEngineAudioSpeed);
        }
    }

    private void applyEnginePlaybackParams(float pitch, float speed) {
        if (enginePlayer == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PlaybackParams params = enginePlayer.getPlaybackParams();
                params.setPitch(pitch);
                params.setSpeed(speed);
                enginePlayer.setPlaybackParams(params);
            }
        } catch (Exception ignored) {}
    }

    private float getMaxSpeedKmh() {
        float levelProgress = (engineLevel - 1) / 9f;
        float baseMax = 80f + levelProgress * 220f;
        float propBonus = (propellerLevel - 1) * 4f;
        return Math.min(300f, baseMax + propBonus);
    }

    private float getAccelerationKmhPerSec() {
        float levelProgress = (engineLevel - 1) / 9f;
        return 11f + levelProgress * 34f;
    }

    private void doUTurn() {
        headingReversed = !headingReversed;
        speedKmh *= 0.3f;
        targetSpeedKmh = Math.min(targetSpeedKmh, speedKmh);
        String msg = headingReversed ? "Perahu putar balik menuju hulu." : "Perahu menghadap ke depan.";
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        speak(msg);
    }

    private void startGameLoop() {
        lastFrameTime = System.nanoTime();
        loopHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                long now = System.nanoTime();
                float dt = Math.min(0.1f, (now - lastFrameTime) / 1_000_000_000f);
                lastFrameTime = now;

                updateClock(dt);
                updateSimulation(dt);
                updateEngineSoundPitchAndSpeed(dt);
                gameCanvasView.invalidate();
                updateHudTexts();

                loopHandler.postDelayed(this, 16);
            }
        }, 16);
    }

    // 1 jam game = 10 menit nyata -> 1 detik nyata = 6 detik game
    private void updateClock(float dt) {
        inGameSecondsToday += dt * 6f;
        if (inGameSecondsToday >= 86400f) {
            inGameSecondsToday -= 86400f;
            dayIndex++;
            if (dayIndex % 7 == 0) {
                yearValue++;
            }
        }
    }

    private void updateSimulation(float dt) {
        if (currentMode == ScreenMode.RACE_MODE && raceActive) {
            updateRace(dt);
            return;
        }
        if (currentMode != ScreenMode.BOAT_CONTROL) {
            return;
        }

        float steerSpeed = 1.45f + (bowLevel - 1) * 0.14f;
        if (leftHeld) boatLane -= steerSpeed * dt;
        if (rightHeld) boatLane += steerSpeed * dt;
        boatLane = Math.max(-0.72f, Math.min(0.72f, boatLane));

        float maxKmh = getMaxSpeedKmh();
        float accelKmh = getAccelerationKmhPerSec();

        if (engineOn && fuel > 0f && hunger > 1f) {
            if (speedKmh < targetSpeedKmh) {
                speedKmh = Math.min(targetSpeedKmh, speedKmh + accelKmh * dt);
            } else if (speedKmh > targetSpeedKmh) {
                // Menurun perlahan-lahan sesuai target rem
                speedKmh = Math.max(targetSpeedKmh, speedKmh - 14f * dt);
            }

            if (speedKmh > 1f) {
                fuel = Math.max(0f, fuel - 0.32f * dt);
                hunger = Math.max(0f, hunger - 0.16f * dt);
            }
        } else {
            if (fuel <= 0f && engineOn) {
                turnOffEngineSilent();
                speak("Bensin habis, mesin mati.");
            }
            speedKmh -= 14f * dt;
        }

        speedKmh = Math.max(0f, Math.min(maxKmh, speedKmh));

        float speedMps = speedKmh / 3.6f;
        float dir = headingReversed ? -1f : 1f;
        distanceMeters += speedMps * dir * dt;
        if (distanceMeters < 0f) distanceMeters = 0f;

        float stepMeters = riverSegmentKmStep * 1000f;
        int riverIdx = (int) (distanceMeters / stepMeters) % RIVER_NAMES.length;
        if (riverIdx != lastRiverIndex) {
            lastRiverIndex = riverIdx;
            speak("Memasuki " + RIVER_NAMES[riverIdx]);
        }

        if (activeDestination != DestinationType.NONE) {
            float remaining = activeDestination.targetDistanceMeters - distanceMeters;
            if (Math.abs(remaining) <= 22f) {
                DestinationType reached = activeDestination;
                activeDestination = DestinationType.NONE;

                // Kecuali turnamen & balap, mesin otomatis dimatikan saat tiba di tujuan
                if (reached != DestinationType.TURNAMEN_PERAHU && reached != DestinationType.TEMPAT_BALAP) {
                    turnOffEngineSilent();
                } else {
                    speedKmh = 0f;
                    targetSpeedKmh = 0f;
                }

                speak("Anda tiba di " + reached.title);
                openDestinationArrivalScreen(reached);
            }
        }

        Iterator<Obstacle> it = obstacles.iterator();
        while (it.hasNext()) {
            Obstacle obs = it.next();
            if (!obs.isTree) {
                obs.yWorld += (obs.speedKmh / 3.6f) * dt;
            }

            float dy = obs.yWorld - distanceMeters;
            if (!obs.announced && dy > 15f && dy < 95f) {
                obs.announced = true;
                String sideAdvice = obs.laneOffset >= 0f
                        ? "Lewat sebelah kiri!"
                        : "Lewat sebelah kanan!";
                if (obs.isTree) {
                    speak("Ada pohon tumbang di depan. " + sideAdvice);
                } else {
                    speak("Ada perahu di depan. " + sideAdvice);
                }
            }

            if (Math.abs(dy) < 6f && Math.abs(obs.laneOffset - boatLane) < 0.34f) {
                float armorReduction = 1f - Math.min(0.65f, (hullArmorLevel - 1) * 0.08f);
                float damage = (obs.isTree ? 15f : 10f) * armorReduction;
                hullCondition = Math.max(0f, hullCondition - damage);
                speedKmh *= 0.5f;
                targetSpeedKmh = Math.min(targetSpeedKmh, speedKmh);
                playOneShotSound("tabrak", 0.60f);
                speak(obs.isTree ? "Menabrak pohon tumbang!" : "Menabrak perahu lain!");
                obs.yWorld = distanceMeters + 360f + random.nextFloat() * 200f;
                obs.isTree = random.nextInt(100) < 12;
                obs.laneOffset = (random.nextFloat() * 1.2f) - 0.6f;
                obs.announced = false;
            }

            if (dy < -40f) {
                Obstacle next = createNextObstacle(distanceMeters + 450f);
                obs.yWorld = next.yWorld;
                obs.laneOffset = next.laneOffset;
                obs.isTree = next.isTree;
                obs.speedKmh = next.speedKmh;
                obs.announced = false;
            }
        }
    }

    private void updateHudTexts() {
        String routeInfo = (activeDestination == DestinationType.NONE)
                ? "Peta: Belum ada tujuan"
                : String.format(Locale.US, "Peta -> %s (%.0f m)",
                        activeDestination.title,
                        Math.max(0f, activeDestination.targetDistanceMeters - distanceMeters));

        hudInfoText.setText(String.format(Locale.US,
                "%s | %s %s %d | %.0f m\n" +
                "Kecepatan: %.0f / Target %.0f km/j (Max %.0f)\n" +
                "Uang: Rp %,d | Bensin: %.0f%% | Kondisi: %.0f%%\n" +
                "%s",
                getCurrentRiverName(),
                getCurrentDayName(),
                getFormattedClock(),
                yearValue,
                distanceMeters,
                speedKmh,
                targetSpeedKmh,
                getMaxSpeedKmh(),
                money,
                fuel,
                hullCondition,
                routeInfo
        ));
    }

    private void showDashboardDialog() {
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(24, 16, 24, 16);
        sv.addView(box);

        TextView info = new TextView(this);
        info.setText(buildDashboardText());
        info.setPadding(0, 0, 0, 14);
        box.addView(info);

        box.addView(makeButton(engineOn ? "Matikan Mesin Perahu" : "Nyalakan Mesin Perahu", "#2E7D32", v -> {
            toggleEngine();
            info.setText(buildDashboardText());
        }));

        box.addView(makeButton("Pengaturan TTS (Aktif / Nonaktif)", "#1565C0", v -> {
            ttsEnabled = !ttsEnabled;
            Toast.makeText(this, "TTS: " + (ttsEnabled ? "Aktif" : "Nonaktif"), Toast.LENGTH_SHORT).show();
            info.setText(buildDashboardText());
        }));

        box.addView(makeButton("Pengaturan Suara MP3 (Aktif / Nonaktif)", "#00838F", v -> {
            soundEnabled = !soundEnabled;
            if (!soundEnabled) {
                if (riverPlayer != null && riverPlayer.isPlaying()) riverPlayer.pause();
                stopEngineSoundCompletely();
            } else {
                if (riverPlayer != null) {
                    riverPlayer.setVolume(0.75f, 0.75f);
                    riverPlayer.start();
                }
                if (engineOn) {
                    startEngineLoopSound();
                }
            }
            info.setText(buildDashboardText());
        }));

        box.addView(makeButton("Ganti Pergantian Nama Sungai (1 km / 5 km)", "#6A1B9A", v -> {
            riverSegmentKmStep = (riverSegmentKmStep == 1) ? 5 : 1;
            speak("Nama sungai berganti setiap " + riverSegmentKmStep + " kilometer.");
            info.setText(buildDashboardText());
        }));

        box.addView(makeButton("Keluar dari Game", "#C62828", v -> exitGame()));

        new AlertDialog.Builder(this)
                .setTitle("Dashboard Perahu")
                .setView(sv)
                .setPositiveButton("Tutup Dashboard", null)
                .show();
    }

    private String buildDashboardText() {
        return String.format(Locale.US,
                "Waktu Game: %s, %s %d (1 jam = 10 mnt nyata)\n" +
                "Uang: Rp %,d\n" +
                "Bensin Perahu: %.0f%%\n" +
                "Kondisi Perahu: %.0f%%\n" +
                "Kelaparan (Kenyang): %.0f%% | Energi: %.0f%%\n" +
                "Mesin Perahu: %s (Level %d/10, Max %.0f km/j)\n" +
                "Volume Perahu: 30%% | TTS: %s | Suara: %s",
                getCurrentDayName(),
                getFormattedClock(),
                yearValue,
                money,
                fuel,
                hullCondition,
                hunger,
                energy,
                engineOn ? "NYALA" : "MATI",
                engineLevel,
                getMaxSpeedKmh(),
                ttsEnabled ? "AKTIF" : "NONAKTIF",
                soundEnabled ? "AKTIF" : "NONAKTIF");
    }

    private void showDestinationDialog() {
        DestinationType[] options = {
                DestinationType.RUMAH_POHON,
                DestinationType.BENGKEL_SERVIS,
                DestinationType.BENGKEL_MODIF,
                DestinationType.SPBU_PERAHU,
                DestinationType.WARUNG_SUNGAI,
                DestinationType.TEMPAT_BALAP,
                DestinationType.TURNAMEN_PERAHU
        };
        String[] labels = new String[options.length];
        for (int i = 0; i < options.length; i++) {
            float diff = Math.abs(options[i].targetDistanceMeters - distanceMeters);
            String extra = (options[i] == DestinationType.TURNAMEN_PERAHU) ? " [Sabtu-Minggu]" : "";
            labels[i] = String.format(Locale.US, "%s (%.0f m)%s", options[i].title, diff, extra);
        }

        new AlertDialog.Builder(this)
                .setTitle("Peta Otomatis - Pilih Tujuan")
                .setItems(labels, (dialog, which) -> {
                    activeDestination = options[which];
                    if (!engineOn && fuel > 0f) {
                        toggleEngine();
                    }
                    if (targetSpeedKmh < 30f) {
                        targetSpeedKmh = Math.min(getMaxSpeedKmh(), 40f);
                    }
                    float diff = activeDestination.targetDistanceMeters - distanceMeters;
                    if (diff < 0f && !headingReversed) {
                        doUTurn();
                    }
                    String msg = "Peta otomatis aktif menuju " + activeDestination.title;
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                    speak(msg);
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void openDestinationArrivalScreen(DestinationType dest) {
        switch (dest) {
            case RUMAH_POHON:
                showRumahPohonDialog();
                break;
            case BENGKEL_SERVIS:
                showBengkelServisDialog();
                break;
            case BENGKEL_MODIF:
                showBengkelModifDialog();
                break;
            case SPBU_PERAHU:
                showSpbuDialog();
                break;
            case WARUNG_SUNGAI:
                showWarungDialog();
                break;
            case TEMPAT_BALAP:
                showRaceStartDialog(false);
                break;
            case TURNAMEN_PERAHU:
                showTournamentDialog();
                break;
            default:
                break;
        }
    }

    private void showRumahPohonDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(24, 16, 24, 16);

        TextView status = new TextView(this);
        status.setText(String.format(Locale.US, "Energi: %.0f%% | Kenyang: %.0f%% | Uang: Rp %,d",
                energy, hunger, money));
        box.addView(status);

        box.addView(makeButton("Tidur (Pulihkan Tenaga 100%)", "#3949AB", v -> {
            energy = 100f;
            speak("Tidur di rumah pohon, tenaga pulih.");
            status.setText(String.format(Locale.US, "Energi: %.0f%% | Kenyang: %.0f%% | Uang: Rp %,d",
                    energy, hunger, money));
        }));
        box.addView(makeButton("Minum Air Segar", "#0288D1", v -> {
            energy = Math.min(100f, energy + 20f);
            hunger = Math.min(100f, hunger + 10f);
            speak("Minum air segar.");
            status.setText(String.format(Locale.US, "Energi: %.0f%% | Kenyang: %.0f%% | Uang: Rp %,d",
                    energy, hunger, money));
        }));
        box.addView(makeButton("Makan (Rp 25.000)", "#2E7D32", v -> {
            if (buyItem(25_000L)) {
                hunger = Math.min(100f, hunger + 45f);
                energy = Math.min(100f, energy + 20f);
                speak("Makan di rumah pohon.");
                status.setText(String.format(Locale.US, "Energi: %.0f%% | Kenyang: %.0f%% | Uang: Rp %,d",
                        energy, hunger, money));
            }
        }));

        new AlertDialog.Builder(this)
                .setTitle("Rumah Pohon")
                .setView(box)
                .setCancelable(false)
                .setPositiveButton("Kembali ke Perahu", (d, w) -> switchMode(ScreenMode.BOAT_CONTROL))
                .show();
    }

    private void showBengkelServisDialog() {
        long cost = Math.max(15_000L, (long) ((100f - hullCondition) * 3_000L));
        new AlertDialog.Builder(this)
                .setTitle("Bengkel Servis Perahu")
                .setMessage(String.format(Locale.US, "Kondisi: %.0f%% | Biaya servis: Rp %,d | Uang: Rp %,d",
                        hullCondition, cost, money))
                .setCancelable(false)
                .setPositiveButton("Servis Perahu", (d, w) -> {
                    if (buyItem(cost)) {
                        hullCondition = 100f;
                        speak("Perahu sudah diservis.");
                    }
                    switchMode(ScreenMode.BOAT_CONTROL);
                })
                .setNegativeButton("Kembali ke Perahu", (d, w) -> switchMode(ScreenMode.BOAT_CONTROL))
                .show();
    }

    private void showBengkelModifDialog() {
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(24, 16, 24, 16);
        sv.addView(box);

        TextView info = new TextView(this);
        info.setText(String.format(Locale.US,
                "Uang: Rp %,d | Mesin: Lv.%d/10 (Max %.0f km/j)\nBaling-baling Lv.%d | Moncong Lv.%d | Armor Lv.%d",
                money, engineLevel, getMaxSpeedKmh(), propellerLevel, bowLevel, hullArmorLevel));
        box.addView(info);

        box.addView(makeButton("Upgrade Mesin Perahu (Max Lv.10) - Rp 350.000", "#2E7D32", v -> {
            if (engineLevel >= 10) {
                Toast.makeText(this, "Mesin sudah Level 10!", Toast.LENGTH_SHORT).show();
                return;
            }
            if (buyItem(350_000L)) {
                engineLevel++;
                speak("Mesin naik ke level " + engineLevel);
                info.setText(String.format(Locale.US,
                        "Uang: Rp %,d | Mesin: Lv.%d/10 (Max %.0f km/j)\nBaling-baling Lv.%d | Moncong Lv.%d | Armor Lv.%d",
                        money, engineLevel, getMaxSpeedKmh(), propellerLevel, bowLevel, hullArmorLevel));
            }
        }));
        box.addView(makeButton("Upgrade Baling-Baling - Rp 220.000", "#00838F", v -> {
            if (buyItem(220_000L)) {
                propellerLevel++;
                speak("Baling-baling diupgrade.");
            }
        }));
        box.addView(makeButton("Upgrade Moncong Perahu - Rp 200.000", "#0277BD", v -> {
            if (buyItem(200_000L)) {
                bowLevel++;
                speak("Moncong perahu diupgrade.");
            }
        }));
        box.addView(makeButton("Perkuat Body Perahu - Rp 280.000", "#5D4037", v -> {
            if (buyItem(280_000L)) {
                hullArmorLevel++;
                hullCondition = 100f;
                speak("Body perahu diperkuat.");
            }
        }));
        box.addView(makeButton("Ganti Cat Body Perahu - Rp 100.000", "#AD1457", v -> {
            if (buyItem(100_000L)) {
                colorIndex = (colorIndex + 1) % availableColors.length;
                bodyColor = availableColors[colorIndex];
                speak("Cat body perahu diganti.");
            }
        }));

        new AlertDialog.Builder(this)
                .setTitle("Bengkel Modif Perahu")
                .setView(sv)
                .setCancelable(false)
                .setPositiveButton("Kembali ke Perahu", (d, w) -> switchMode(ScreenMode.BOAT_CONTROL))
                .show();
    }

    private void showSpbuDialog() {
        long cost = Math.max(10_000L, (long) ((100f - fuel) * 2_000L));
        new AlertDialog.Builder(this)
                .setTitle("Tempat Isi Bensin Perahu")
                .setMessage(String.format(Locale.US, "Bensin: %.0f%% | Biaya penuh: Rp %,d | Uang: Rp %,d",
                        fuel, cost, money))
                .setCancelable(false)
                .setPositiveButton("Isi Bensin", (d, w) -> {
                    if (buyItem(cost)) {
                        fuel = 100f;
                        speak("Bensin penuh.");
                    }
                    switchMode(ScreenMode.BOAT_CONTROL);
                })
                .setNegativeButton("Kembali ke Perahu", (d, w) -> switchMode(ScreenMode.BOAT_CONTROL))
                .show();
    }

    private void showWarungDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(24, 16, 24, 16);

        box.addView(makeButton("Beli Mie Goreng - Rp 20.000", "#EF6C00", v -> {
            if (buyItem(20_000L)) {
                hunger = Math.min(100f, hunger + 40f);
                energy = Math.min(100f, energy + 20f);
                speak("Makan mie goreng di warung pinggir sungai.");
            }
        }));
        box.addView(makeButton("Beli Nasi Goreng - Rp 35.000", "#2E7D32", v -> {
            if (buyItem(35_000L)) {
                hunger = Math.min(100f, hunger + 60f);
                energy = Math.min(100f, energy + 35f);
                speak("Makan nasi goreng.");
            }
        }));

        new AlertDialog.Builder(this)
                .setTitle("Warung Pinggir Sungai")
                .setView(box)
                .setCancelable(false)
                .setPositiveButton("Kembali ke Perahu", (d, w) -> switchMode(ScreenMode.BOAT_CONTROL))
                .show();
    }

    private void showRaceStartDialog(boolean tournament) {
        isTournamentMatch = tournament;
        String title = tournament ? "Turnamen Perahu" : "Tempat Balap Perahu";
        String msg = tournament
                ? "Turnamen resmi dimulai! Hadiah juara Rp 1.500.000!"
                : "Balapan melawan NPC ngebut! Hadiah juara Rp 750.000!";

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(msg)
                .setCancelable(false)
                .setPositiveButton("Mulai Balapan", (d, w) -> switchMode(ScreenMode.RACE_MODE))
                .setNegativeButton("Kembali ke Perahu", (d, w) -> switchMode(ScreenMode.BOAT_CONTROL))
                .show();
    }

    private void showTournamentDialog() {
        String today = getCurrentDayName();
        if (!isTournamentOpenToday()) {
            speak("Turnamen perahu hanya buka hari Sabtu dan Minggu. Sekarang hari " + today);
            new AlertDialog.Builder(this)
                    .setTitle("Jadwal Turnamen Perahu")
                    .setMessage("Hari ini " + today + ", " + yearValue +
                            ".\nTurnamen Perahu buka pada hari Sabtu dan Minggu.")
                    .setCancelable(false)
                    .setPositiveButton("Kembali ke Perahu", (d, w) -> switchMode(ScreenMode.BOAT_CONTROL))
                    .show();
        } else {
            showRaceStartDialog(true);
        }
    }

    private void startBoatRace() {
        raceActive = true;
        racePlayerMeters = 0f;
        boatLane = 0f;
        speedKmh = 30f;
        targetSpeedKmh = 70f;
        if (!engineOn && fuel > 0f) {
            engineOn = true;
            playNyalaThenMesin();
        }

        float baseNpcSpeed = isTournamentMatch ? 145f : 110f;
        rivals.clear();
        rivals.add(new RivalsBoat("NPC Kilat", 0f, -0.45f, baseNpcSpeed + engineLevel * 12f, Color.RED));
        rivals.add(new RivalsBoat("NPC Badai", 0f, 0.0f, baseNpcSpeed + engineLevel * 10f, Color.YELLOW));
        rivals.add(new RivalsBoat("NPC Arus", 0f, 0.45f, baseNpcSpeed + engineLevel * 14f, Color.MAGENTA));

        speak(isTournamentMatch ? "Turnamen perahu dimulai!" : "Balapan dimulai!");
    }

    private void updateRace(float dt) {
        if (leftHeld) boatLane -= 1.6f * dt;
        if (rightHeld) boatLane += 1.6f * dt;
        boatLane = Math.max(-0.72f, Math.min(0.72f, boatLane));

        float maxKmh = getMaxSpeedKmh();
        float accelKmh = getAccelerationKmhPerSec() * 1.25f;

        if (engineOn && fuel > 0f) {
            if (speedKmh < targetSpeedKmh) {
                speedKmh = Math.min(targetSpeedKmh, speedKmh + accelKmh * dt);
            } else if (speedKmh > targetSpeedKmh) {
                speedKmh = Math.max(targetSpeedKmh, speedKmh - 14f * dt);
            }
            if (speedKmh > 1f) {
                fuel = Math.max(0f, fuel - 0.35f * dt);
            }
        } else {
            speedKmh -= 14f * dt;
        }

        speedKmh = Math.max(0f, Math.min(maxKmh, speedKmh));
        racePlayerMeters += (speedKmh / 3.6f) * dt;

        for (RivalsBoat r : rivals) {
            float surge = (random.nextFloat() - 0.35f) * 18f;
            float npcKmh = Math.max(40f, r.maxSpeed + surge);
            r.progressMeters += (npcKmh / 3.6f) * dt;
        }

        raceHudText.setText(String.format(Locale.US,
                "%s | %.0f / %.0f m | %.0f km/j",
                isTournamentMatch ? "TURNAMEN" : "BALAPAN",
                racePlayerMeters, raceLengthMeters, speedKmh));

        if (racePlayerMeters >= raceLengthMeters) {
            finishRace(true);
            return;
        }
        for (RivalsBoat r : rivals) {
            if (r.progressMeters >= raceLengthMeters) {
                finishRace(false);
                return;
            }
        }
    }

    private void finishRace(boolean playerWon) {
        raceActive = false;
        speedKmh = 0f;
        targetSpeedKmh = 0f;

        if (playerWon) {
            long prize = isTournamentMatch ? 1_500_000L : 750_000L;
            money += prize;
            playOneShotSound("beli", 0.70f);
            speak("Selamat, Anda menang! Hadiah masuk ke saldo.");
            new AlertDialog.Builder(this)
                    .setTitle("Menang!")
                    .setMessage(String.format(Locale.US, "Hadiah: +Rp %,d", prize))
                    .setCancelable(false)
                    .setPositiveButton("Kembali ke Perahu", (d, w) -> switchMode(ScreenMode.BOAT_CONTROL))
                    .show();
        } else {
            speak("Balapan berakhir, belum menang.");
            new AlertDialog.Builder(this)
                    .setTitle("Belum Menang")
                    .setMessage("Lawan melesat lebih cepat. Coba upgrade mesin atau atur strategi!")
                    .setCancelable(false)
                    .setPositiveButton("Kembali ke Perahu", (d, w) -> switchMode(ScreenMode.BOAT_CONTROL))
                    .show();
        }
    }

    private boolean buyItem(long price) {
        if (money < price) {
            Toast.makeText(this, "Uang tidak cukup!", Toast.LENGTH_SHORT).show();
            speak("Uang tidak cukup.");
            return false;
        }
        money -= price;
        playOneShotSound("beli", 0.70f);
        Toast.makeText(this, String.format(Locale.US, "Berhasil (-Rp %,d)", price), Toast.LENGTH_SHORT).show();
        return true;
    }

    private void exitGame() {
        speak("Keluar dari game.");
        finishAffinity();
    }

    @Override
    protected void onDestroy() {
        loopHandler.removeCallbacksAndMessages(null);
        stopNyalaPlayer();
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        if (riverPlayer != null) {
            riverPlayer.release();
            riverPlayer = null;
        }
        if (enginePlayer != null) {
            enginePlayer.release();
            enginePlayer = null;
        }
        if (sfxPlayer != null) {
            sfxPlayer.release();
            sfxPlayer = null;
        }
        super.onDestroy();
    }

    private class RiverCanvasView extends View {
        private final Paint waterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bankPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint boatPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint treePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        RiverCanvasView(Context context) {
            super(context);
            waterPaint.setColor(Color.parseColor("#0D47A1"));
            bankPaint.setColor(Color.parseColor("#1B5E20"));
            treePaint.setColor(Color.parseColor("#4E342E"));
            markerPaint.setColor(Color.parseColor("#FFD54F"));
            markerPaint.setTextSize(32f);
            markerPaint.setTypeface(Typeface.DEFAULT_BOLD);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            canvas.drawRect(0, 0, w, h, waterPaint);

            float posRef = (currentMode == ScreenMode.RACE_MODE) ? racePlayerMeters : distanceMeters;
            Path leftBank = new Path();
            Path rightBank = new Path();
            leftBank.moveTo(0, h);
            rightBank.moveTo(w, h);

            for (int y = h; y >= 0; y -= 40) {
                float worldOffset = (h - y) * 0.25f + posRef;
                float curveShift = (float) Math.sin(worldOffset * 0.015f) * (w * 0.14f);
                float riverHalfWidth = w * 0.34f;
                float centerX = w * 0.5f + curveShift;

                leftBank.lineTo(Math.max(20f, centerX - riverHalfWidth), y);
                rightBank.lineTo(Math.min(w - 20f, centerX + riverHalfWidth), y);
            }
            leftBank.lineTo(0, 0);
            rightBank.lineTo(w, 0);
            leftBank.close();
            rightBank.close();

            canvas.drawPath(leftBank, bankPaint);
            canvas.drawPath(rightBank, bankPaint);

            if (currentMode == ScreenMode.BOAT_CONTROL && activeDestination != DestinationType.NONE) {
                float dy = activeDestination.targetDistanceMeters - distanceMeters;
                if (dy > -50f && dy < 450f) {
                    float screenY = h * 0.72f - (dy * 1.4f);
                    canvas.drawText("TUJUAN: " + activeDestination.title, w * 0.20f, screenY, markerPaint);
                }
            }

            if (currentMode == ScreenMode.BOAT_CONTROL) {
                for (Obstacle obs : obstacles) {
                    float dy = obs.yWorld - distanceMeters;
                    if (dy > -40f && dy < 320f) {
                        float screenY = h * 0.72f - (dy * 2.2f);
                        float screenX = w * 0.5f + (obs.laneOffset * w * 0.28f);
                        if (obs.isTree) {
                            canvas.drawRoundRect(new RectF(screenX - 55, screenY - 14, screenX + 55, screenY + 14),
                                    10, 10, treePaint);
                        } else {
                            boatPaint.setColor(Color.LTGRAY);
                            drawBoatShape(canvas, screenX, screenY, 26f, 52f, false);
                        }
                    }
                }
            } else if (currentMode == ScreenMode.RACE_MODE) {
                for (RivalsBoat r : rivals) {
                    float dy = r.progressMeters - racePlayerMeters;
                    if (dy > -60f && dy < 320f) {
                        float screenY = h * 0.72f - (dy * 2.2f);
                        float screenX = w * 0.5f + (r.laneOffset * w * 0.28f);
                        boatPaint.setColor(r.color);
                        drawBoatShape(canvas, screenX, screenY, 26f, 52f, false);
                    }
                }
            }

            float playerX = w * 0.5f + (boatLane * w * 0.28f);
            float playerY = h * 0.72f;
            boatPaint.setColor(bodyColor);
            drawBoatShape(canvas, playerX, playerY, 30f, 60f, headingReversed);
        }

        private void drawBoatShape(Canvas canvas, float cx, float cy, float halfW, float halfH, boolean reversed) {
            Path p = new Path();
            if (!reversed) {
                p.moveTo(cx, cy - halfH);
                p.lineTo(cx + halfW, cy + halfH * 0.4f);
                p.lineTo(cx + halfW * 0.7f, cy + halfH);
                p.lineTo(cx - halfW * 0.7f, cy + halfH);
                p.lineTo(cx - halfW, cy + halfH * 0.4f);
            } else {
                p.moveTo(cx, cy + halfH);
                p.lineTo(cx + halfW, cy - halfH * 0.4f);
                p.lineTo(cx + halfW * 0.7f, cy - halfH);
                p.lineTo(cx - halfW * 0.7f, cy - halfH);
                p.lineTo(cx - halfW, cy - halfH * 0.4f);
            }
            p.close();
            canvas.drawPath(p, boatPaint);
        }
    }
}
