package com.rafa;

import android.annotation.SuppressLint;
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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;
import java.util.Random;

public class MainActivity extends AppCompatActivity {

    private enum ModeLayar {
        RUMAH,
        KAMAR,
        RUANG_SANTAI,
        PASANG_BUBU,
        KONTROL_PERAHU,
        DASBOR_PERAHU,
        PENGATURAN,
        PILIH_TUJUAN,
        KERJA_SAMPINGAN_PENUMPANG,
        MENU_BENGKEL_SERVIS,
        MENU_BENGKEL_MODIF,
        MENU_POM_BENSIN,
        MENU_WARUNG_PINGGIR_SUNGAI
    }

    private enum PangkalanSungai {
        SUNGAI_KAPUAS("Pangkalan Sungai Kapuas", 750.0),
        SUNGAI_MAHAKAM("Pangkalan Sungai Mahakam", 850.0),
        SUNGAI_MUSI("Pangkalan Sungai Musi", 650.0),
        SUNGAI_BARITO("Pangkalan Sungai Barito", 700.0),
        SUNGAI_BENGAWAN_SOLO("Pangkalan Sungai Bengawan Solo", 550.0),
        SUNGAI_BRANTAS("Pangkalan Sungai Brantas", 600.0),
        SUNGAI_SIAK("Pangkalan Sungai Siak", 500.0);

        final String namaPangkalan;
        final double jarakDefault;

        PangkalanSungai(String namaPangkalan, double jarakDefault) {
            this.namaPangkalan = namaPangkalan;
            this.jarakDefault = jarakDefault;
        }
    }

    private ModeLayar modeSaatIni = ModeLayar.RUMAH;
    private PangkalanSungai lokasiSungaiSaatIni = PangkalanSungai.SUNGAI_KAPUAS;
    private PangkalanSungai tujuanPangkalanAktif = null;
    private boolean modeArenaBalapAktif = false;

    // Status Perahu, Rumah & Pemain
    private boolean mesinHidup = false;
    private double kecepatanKmh = 0.0;
    private double bensinPersen = 100.0;
    private double kondisiPersen = 100.0;
    private boolean perahuBocor = false;
    private double energiPersen = 85.0;
    private long uang = 12_000_000L;
    private double jarakKeTujuan = 0.0;
    private int arahSungai = 0; // -1 kiri, 0 lurus, 1 kanan
    private int jumlahBubuTerpasang = 0;

    // Kerja Sampingan Angkut Orang
    private int penumpangDiangkut = 0;
    private long ongkosPenumpang = 0L;

    // Level Upgrade (Level 1 s/d 5)
    private int levelMoncong = 1;
    private int levelMesin = 1;
    private int levelBaling = 1;
    private int levelKursi = 1;
    private int levelBody = 1;

    // Status Balapan
    private boolean sedangMenungguMulaiBalap = false;
    private boolean sedangBalapan = false;
    private double jarakBalapanDitempuh = 0.0;
    private static final double TARGET_JARAK_BALAP = 1500.0;

    // Input Tekan & Tahan
    private boolean gasDitekan = false;
    private boolean remDitekan = false;

    // Pengaturan Audio & TTS
    private float kecepatanTts = 1.0f;
    private float volumeEfek = 1.0f;
    private float nadaSuara = 1.0f;
    private float speedMesinSaatIni = 1.0f;

    // Audio & TTS
    private MediaPlayer mpMesin;
    private MediaPlayer mpSungai;
    private MediaPlayer mpEfek;
    private TextToSpeech tts;
    private boolean ttsSiap = false;

    // Loop Game
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private long waktuTerakhirMs = 0L;
    private int tickCounter = 0;

    // UI Dinamis tanpa XML
    private LinearLayout rootLayout;
    private TextView tvStatusRingkas;

    private final Runnable gameLoop = new Runnable() {
        @Override
        public void run() {
            long sekarang = System.currentTimeMillis();
            if (waktuTerakhirMs == 0L) {
                waktuTerakhirMs = sekarang;
            }
            double dt = (sekarang - waktuTerakhirMs) / 1000.0;
            waktuTerakhirMs = sekarang;
            if (dt > 0.25) dt = 0.25;

            updateSimulasi(dt);
            handler.postDelayed(this, 100);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        initTextToSpeech();
        initMediaPlayers();
        bangunUiDasar();
        renderLayar();

        waktuTerakhirMs = System.currentTimeMillis();
        handler.post(gameLoop);

        ucap("Kamu berada di dalam rumah. Ada kamar, ruang santai, pasang bubu, masuk ke perahu, dan keluar dari game.", true);
    }

    private void initTextToSpeech() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int res = tts.setLanguage(new Locale("id", "ID"));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.getDefault());
                }
                tts.setSpeechRate(kecepatanTts);
                tts.setPitch(nadaSuara);
                ttsSiap = true;
            }
        });
    }

    private void initMediaPlayers() {
        mpMesin = createLoopingPlayer(R.raw.mesin);
        panggilSuaraSungai(modeSaatIni == ModeLayar.RUMAH);
    }

    private MediaPlayer createLoopingPlayer(int resId) {
        try {
            MediaPlayer mp = MediaPlayer.create(this, resId);
            if (mp != null) {
                mp.setLooping(true);
                mp.setVolume(0.0f, 0.0f);
            }
            return mp;
        } catch (Exception e) {
            return null;
        }
    }

    // Suara sungai normal (speed & pitch normal 1.0f), pelan saat di rumah, normal saat di perahu/pasang bubu
    private void panggilSuaraSungai(boolean suaraJauhDiRumah) {
        try {
            if (mpSungai == null) {
                mpSungai = MediaPlayer.create(this, R.raw.sungai);
                if (mpSungai != null) {
                    mpSungai.setLooping(true);
                }
            }
            if (mpSungai == null) return;

            float vol = suaraJauhDiRumah ? (0.12f * volumeEfek) : (0.80f * volumeEfek);
            mpSungai.setVolume(vol, vol);
            terapkanSpeedDanPitch(mpSungai, 1.0f, 1.0f);

            if (!mpSungai.isPlaying()) {
                mpSungai.start();
            }
        } catch (Exception ignored) {
        }
    }

    private void mainkanEfekSekali(int resId) {
        try {
            if (mpEfek != null) {
                mpEfek.release();
                mpEfek = null;
            }
            mpEfek = MediaPlayer.create(this, resId);
            if (mpEfek != null) {
                mpEfek.setVolume(volumeEfek, volumeEfek);
                terapkanSpeedDanPitch(mpEfek, 1.0f, 1.0f);
                mpEfek.setOnCompletionListener(mp -> {
                    try {
                        mp.release();
                    } catch (Exception ignored) {
                    }
                    if (mp == mpEfek) {
                        mpEfek = null;
                    }
                });
                mpEfek.start();
            }
        } catch (Exception ignored) {
        }
    }

    private void terapkanSpeedDanPitch(MediaPlayer mp, float speed, float pitch) {
        if (mp == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                PlaybackParams params = new PlaybackParams();
                params.setSpeed(Math.max(0.25f, Math.min(2.5f, speed)));
                params.setPitch(Math.max(0.5f, Math.min(2.0f, pitch)));
                mp.setPlaybackParams(params);
            } catch (Exception ignored) {
            }
        }
    }

    private void ucap(String teks, boolean potongAntrean) {
        if (tvStatusRingkas != null) {
            tvStatusRingkas.setText(teks);
            tvStatusRingkas.announceForAccessibility(teks);
        }
        if (ttsSiap && tts != null) {
            try {
                tts.setSpeechRate(kecepatanTts);
                tts.setPitch(nadaSuara);
                int mode = potongAntrean ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD;
                tts.speak(teks, mode, null, "audio_game_v2");
            } catch (Exception ignored) {
            }
        }
    }

    // Kecepatan maksimal: 80 km/jam hingga 200 km/jam
    private double hitungKecepatanMaksKmh() {
        int bonus = (levelMesin - 1) + (levelMoncong - 1) + (levelBaling - 1) + (levelBody - 1);
        return Math.min(200.0, 80.0 + (bonus * 7.5));
    }

    private int hitungKapasitasKursi() {
        return 1 + levelKursi;
    }

    private long hitungBiayaUpgrade(String bagian, int levelSaatIni) {
        if (levelSaatIni >= 5) return 0L;
        long dasar = "mesin".equals(bagian) ? 3_000_000L : 2_000_000L;
        return dasar + ((long) (levelSaatIni - 1) * 1_000_000L);
    }

    private void updateSimulasi(double dt) {
        tickCounter++;
        boolean sedangDiRumah = (modeSaatIni == ModeLayar.RUMAH
                || modeSaatIni == ModeLayar.KAMAR
                || modeSaatIni == ModeLayar.RUANG_SANTAI
                || modeSaatIni == ModeLayar.PASANG_BUBU);

        if (sedangDiRumah) {
            kecepatanKmh = 0.0;
            speedMesinSaatIni = 1.0f;
            if (mpMesin != null) {
                try {
                    if (mpMesin.isPlaying()) {
                        mpMesin.pause();
                    }
                } catch (Exception ignored) {
                }
            }
            panggilSuaraSungai(modeSaatIni != ModeLayar.PASANG_BUBU);
            return;
        }

        if (sedangMenungguMulaiBalap || perahuBocor || !mesinHidup) {
            kecepatanKmh = Math.max(0.0, kecepatanKmh - 45.0 * dt);
            updateSuaraMesin(dt);
            panggilSuaraSungai(false);
            return;
        }

        double maxKmh = hitungKecepatanMaksKmh();

        if (bensinPersen > 0.0) {
            if (gasDitekan) {
                double akselerasi = 28.0 + (levelMesin * 5.0) + (levelBaling * 3.0);
                kecepatanKmh = Math.min(maxKmh, kecepatanKmh + akselerasi * dt);
                bensinPersen = Math.max(0.0, bensinPersen - (0.30 * dt));
            } else if (remDitekan) {
                kecepatanKmh = Math.max(0.0, kecepatanKmh - 50.0 * dt);
            } else {
                double hambatanAir = Math.max(5.0, 15.0 - (levelMoncong * 1.6));
                kecepatanKmh = Math.max(0.0, kecepatanKmh - hambatanAir * dt);
            }
        } else {
            kecepatanKmh = Math.max(0.0, kecepatanKmh - 40.0 * dt);
            if (tickCounter % 50 == 0) {
                ucap("Bensin habis! Perahu melambat. Pilih tujuan ke lokasi beli bensin perahu.", false);
            }
        }

        double meterPerDetik = (kecepatanKmh / 3.6) * 2.5;
        double deltaJarak = meterPerDetik * dt;

        if (!sedangBalapan && deltaJarak > 0.0) {
            if (tujuanPangkalanAktif != null) {
                jarakKeTujuan = Math.max(0.0, jarakKeTujuan - deltaJarak);
                if (tickCounter % 35 == 0) {
                    arahSungai = random.nextInt(3) - 1;
                    String arahKata = arahSungai == -1 ? "belok kiri" : (arahSungai == 1 ? "belok kanan" : "lurus");
                    ucap("Map otomatis aktif: menuju " + tujuanPangkalanAktif.namaPangkalan + ", sungai " + arahKata + ", sisa " + (int) jarakKeTujuan + " meter.", false);
                }
                if (jarakKeTujuan <= 5.0) {
                    sampaiDiPangkalanTujuan();
                    return;
                }
            } else if (modeArenaBalapAktif && jarakKeTujuan > 0.0) {
                jarakKeTujuan = Math.max(0.0, jarakKeTujuan - deltaJarak);
                if (jarakKeTujuan <= 5.0) {
                    jarakKeTujuan = 0.0;
                    modeArenaBalapAktif = false;
                    mulaiHitunganMundurBalapan();
                    return;
                }
            }
        }

        if (sedangBalapan && deltaJarak > 0.0) {
            jarakBalapanDitempuh += deltaJarak;
            if (tickCounter % 45 == 0) {
                int sisa = Math.max(0, (int) (TARGET_JARAK_BALAP - jarakBalapanDitempuh));
                ucap("Balapan berjalan! Kecepatan " + (int) kecepatanKmh + " km per jam. Sisa jarak " + sisa + " meter.", false);
            }
            if (jarakBalapanDitempuh >= TARGET_JARAK_BALAP) {
                selesaiBalapanMenang();
                return;
            }
        }

        if (kecepatanKmh > 15.0 && tickCounter % 42 == 0) {
            if (random.nextInt(100) < 22) {
                boolean perahuLain = random.nextBoolean();
                String rintangan = perahuLain ? "perahu lain di depan" : "batang pohon di depan";
                if (random.nextInt(100) < 42) {
                    terjadiTabrakan(rintangan);
                } else {
                    ucap("Hati-hati ada " + rintangan + "! Segera belok kiri atau belok kanan untuk menyalip dan menghindar.", false);
                }
            }
        }

        updateSuaraMesin(dt);
        panggilSuaraSungai(false);
    }

    // Mengubah speed & pitch suara mesin sesuai gas dan rem
    private void updateSuaraMesin(double dt) {
        if (mpMesin == null) return;

        if (!mesinHidup) {
            speedMesinSaatIni = Math.max(0.5f, speedMesinSaatIni - (float) (1.2f * dt));
            terapkanSpeedDanPitch(mpMesin, speedMesinSaatIni, nadaSuara);
            mpMesin.setVolume(0.0f, 0.0f);
            try {
                if (mpMesin.isPlaying()) {
                    mpMesin.pause();
                }
            } catch (Exception ignored) {
            }
            return;
        }

        float targetSpeed;
        if (gasDitekan) {
            float rasioGas = (float) Math.min(1.0, kecepatanKmh / 180.0);
            targetSpeed = 1.15f + (rasioGas * 0.95f);
        } else if (remDitekan) {
            targetSpeed = 0.85f;
