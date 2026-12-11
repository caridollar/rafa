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
    private int levelKursi = 1; // menentukan kapasitas penumpang
    private int levelBody = 1;  // ketahanan body perahu

    // Status Balapan
    private boolean sedangMenungguMulaiBalap = false;
    private boolean sedangBalapan = false;
    private double jarakBalapanDitempuh = 0.0;
    private static final double TARGET_JARAK_BALAP = 1500.0;

    // Input Tekan & Tahan
    private boolean gasDitekan = false;
    private boolean remDitekan = false;

    // Pengaturan Audio & TTS (bisa diubah lewat SeekBar)
    private float kecepatanTts = 1.0f;    // 0.6f s/d 2.0f
    private float volumeEfek = 1.0f;      // 0.0f s/d 1.0f
    private float nadaSuara = 1.0f;       // 0.7f s/d 1.5f (pitch)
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
        mpSungai = createLoopingPlayer(R.raw.sungai);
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

    // Pemanggilan suara sungai sesuai permintaan: panggil sungai.mp3
    // di rumah terdengar kecil/jauh, di perahu atau saat pasang bubu terdengar jelas
    private void panggilSuaraSungai(boolean suaraJauhDiRumah) {
        if (mpSungai == null) return;
        float vol = suaraJauhDiRumah ? (0.08f * volumeEfek) : (0.75f * volumeEfek);
        mpSungai.setVolume(vol, vol);
        terapkanSpeedDanPitch(mpSungai, suaraJauhDiRumah ? 0.9f : 1.0f, nadaSuara);
        if (!mpSungai.isPlaying()) {
            try {
                mpSungai.start();
            } catch (IllegalStateException ignored) {
            }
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
                terapkanSpeedDanPitch(mpEfek, 1.0f, nadaSuara);
                mpEfek.setOnCompletionListener(MediaPlayer::release);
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
            tts.setSpeechRate(kecepatanTts);
            tts.setPitch(nadaSuara);
            int mode = potongAntrean ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD;
            tts.speak(teks, mode, null, "audio_game_v2");
        }
    }

    // Kecepatan maksimal: 80 km/jam hingga 200 km/jam
    private double hitungKecepatanMaksKmh() {
        int bonus = (levelMesin - 1) + (levelMoncong - 1) + (levelBaling - 1) + (levelBody - 1);
        // Max bonus = 16 -> 80 + 16 * 7.5 = 200 km/jam
        return Math.min(200.0, 80.0 + (bonus * 7.5));
    }

    private int hitungKapasitasKursi() {
        return 1 + levelKursi; // Level 1 = 2 penumpang, Level 5 = 6 penumpang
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
            speedMesinSaatIni = 0.8f;
            if (mpMesin != null && mpMesin.isPlaying()) {
                mpMesin.pause();
            }
            panggilSuaraSungai(true);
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

        // Map otomatis menuju pangkalan sungai tujuan atau arena balapan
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

        // Simulasi balapan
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

        // Rintangan perahu lain & batang pohon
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

    // Mengubah speed & pitch suara mesin sesuai gas dan rem (bukan sekadar volume)
    private void updateSuaraMesin(double dt) {
        if (mpMesin == null) return;

        if (!mesinHidup) {
            speedMesinSaatIni = Math.max(0.5f, speedMesinSaatIni - (float) (1.2f * dt));
            terapkanSpeedDanPitch(mpMesin, speedMesinSaatIni, nadaSuara);
            mpMesin.setVolume(0.0f, 0.0f);
            if (mpMesin.isPlaying()) {
                try {
                    mpMesin.pause();
                } catch (IllegalStateException ignored) {
                }
            }
            return;
        }

        float targetSpeed;
        if (gasDitekan) {
            float rasioGas = (float) Math.min(1.0, kecepatanKmh / 180.0);
            targetSpeed = 1.15f + (rasioGas * 0.95f); // naik sampai ~2.1x saat digas kencang
        } else if (remDitekan) {
            targetSpeed = 0.85f; // melambat saat ngerem
        } else {
            float rasioIdle = (float) Math.min(0.6, kecepatanKmh / 200.0);
            targetSpeed = 1.0f + rasioIdle; // kembali normal ke 1.0f saat berhenti/normal
        }

        float lajuPerubahan = remDitekan ? 1.8f : 1.2f;
        if (speedMesinSaatIni < targetSpeed) {
            speedMesinSaatIni = Math.min(targetSpeed, speedMesinSaatIni + lajuPerubahan * (float) dt);
        } else if (speedMesinSaatIni > targetSpeed) {
            speedMesinSaatIni = Math.max(targetSpeed, speedMesinSaatIni - lajuPerubahan * (float) dt);
        }

        float vol = (0.35f + 0.65f * Math.min(1.0f, (speedMesinSaatIni - 0.7f) / 1.4f)) * volumeEfek;
        mpMesin.setVolume(Math.max(0.05f, vol), Math.max(0.05f, vol));
        terapkanSpeedDanPitch(mpMesin, speedMesinSaatIni, nadaSuara);

        if (!mpMesin.isPlaying()) {
            try {
                mpMesin.start();
            } catch (IllegalStateException ignored) {
            }
        }
    }

    private void terjadiTabrakan(String jenisRintangan) {
        mainkanEfekSekali(R.raw.tabrak);
        kecepatanKmh = Math.max(0.0, kecepatanKmh * 0.35);
        double pengurangan = Math.max(8.0, 20.0 - (levelBody * 2.0));
        kondisiPersen = Math.max(0.0, kondisiPersen - pengurangan);

        if (kondisiPersen <= 0.0) {
            perahuBocor = true;
            gasDitekan = false;
            kecepatanKmh = 0.0;
            renderLayar();
            ucap("Perahu Anda bocor! Kondisi perahu nol persen. Segera panggil bengkel perahu untuk menambal dan memperbaiki.", true);
        } else {
            ucap("Tabrakan dengan " + jenisRintangan + "! Kondisi perahu " + (int) kondisiPersen + " persen.", true);
        }
    }

    private void sampaiDiPangkalanTujuan() {
        kecepatanKmh = 0.0;
        gasDitekan = false;
        remDitekan = false;
        lokasiSungaiSaatIni = tujuanPangkalanAktif;
        tujuanPangkalanAktif = null;
        jarakKeTujuan = 0.0;

        String infoPenumpang = "";
        if (penumpangDiangkut > 0) {
            uang += ongkosPenumpang;
            mainkanEfekSekali(R.raw.beli);
            infoPenumpang = " " + penumpangDiangkut + " penumpang berhasil diantar, ongkos " + ongkosPenumpang + " rupiah diterima.";
            penumpangDiangkut = 0;
            ongkosPenumpang = 0L;
        }

        renderLayar();
        ucap("Kamu sudah tiba di " + lokasiSungaiSaatIni.namaPangkalan + "." + infoPenumpang, true);
    }

    private void mulaiHitunganMundurBalapan() {
        sedangMenungguMulaiBalap = true;
        sedangBalapan = false;
        jarakBalapanDitempuh = 0.0;
        kecepatanKmh = 0.0;
        gasDitekan = false;

        ucap("Siap, mulai. Satu, dua, tiga.", true);

        handler.postDelayed(() -> {
            if (sedangMenungguMulaiBalap) ucap("Siap, mulai.", true);
        }, 800);

        handler.postDelayed(() -> {
            if (sedangMenungguMulaiBalap) ucap("Satu.", true);
        }, 1700);

        handler.postDelayed(() -> {
            if (sedangMenungguMulaiBalap) ucap("Dua.", true);
        }, 2500);

        handler.postDelayed(() -> {
            if (sedangMenungguMulaiBalap) {
                ucap("Tiga! Gas sekarang!", true);
                sedangMenungguMulaiBalap = false;
                sedangBalapan = true;
            }
        }, 3300);
    }

    private void selesaiBalapanMenang() {
        sedangBalapan = false;
        kecepatanKmh = 0.0;
        long hadiah = 6_000_000L;
        uang += hadiah;
        mainkanEfekSekali(R.raw.beli);
        ucap("Selamat, kamu menang balapan! Hadiah 6 juta rupiah masuk ke saldo. Uang kamu sekarang " + uang + " rupiah.", true);
    }

    // ==================== UI TANPA LAYOUT XML ====================

    private void bangunUiDasar() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        rootLayout.setPadding(pad, pad, pad, pad);

        tvStatusRingkas = new TextView(this);
        tvStatusRingkas.setTextSize(16f);
        tvStatusRingkas.setPadding(0, 0, 0, dp(12));
        tvStatusRingkas.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);

        scrollView.addView(rootLayout);
        setContentView(scrollView);
    }

    private void renderLayar() {
        rootLayout.removeAllViews();
        rootLayout.addView(tvStatusRingkas);

        TextView tvHeader = new TextView(this);
        tvHeader.setTextSize(14f);
        tvHeader.setPadding(0, 0, 0, dp(10));
        tvHeader.setText(
                "Lokasi: " + lokasiSungaiSaatIni.namaPangkalan +
                " | Uang: Rp " + uang +
                " | Kondisi: " + (int) kondisiPersen + "%" +
                " | Bensin: " + (int) bensinPersen + "%"
        );
        rootLayout.addView(tvHeader);

        // Jika perahu bocor atau kondisi sangat kritis (<= 40%, <= 20%, <= 10%), sediakan tombol panggil bengkel
        if (perahuBocor || kondisiPersen <= 40.0) {
            if (perahuBocor) {
                TextView tvBocor = new TextView(this);
                tvBocor.setTextSize(15f);
                tvBocor.setPadding(0, 0, 0, dp(8));
                tvBocor.setText("PERINGATAN: Perahu Anda bocor!");
                rootLayout.addView(tvBocor);
            }
            Button btnPanggilBengkel = buatTombol("Panggil Bengkel Perahu (Tambal & Perbaiki - Rp 1.500.000)");
            btnPanggilBengkel.setOnClickListener(v -> {
                long biaya = 1_500_000L;
                if (uang < biaya) {
                    ucap("Uang tidak cukup untuk memanggil bengkel perahu.", true);
                    return;
                }
                uang -= biaya;
                kondisiPersen = 100.0;
                perahuBocor = false;
                mainkanEfekSekali(R.raw.beli);
                renderLayar();
                ucap("Bengkel perahu datang menambal kebocoran. Kondisi perahu kembali 100 persen.", true);
            });
            rootLayout.addView(btnPanggilBengkel);
        }

        switch (modeSaatIni) {
            case RUMAH:
                renderRumah();
                break;
            case KAMAR:
                renderKamar();
                break;
            case RUANG_SANTAI:
                renderRuangSantai();
                break;
            case PASANG_BUBU:
                renderPasangBubu();
                break;
            case KONTROL_PERAHU:
                renderKontrolPerahu();
                break;
            case DASBOR_PERAHU:
                renderDasborPerahu();
                break;
            case PENGATURAN:
                renderPengaturan();
                break;
            case PILIH_TUJUAN:
                renderPilihTujuan();
                break;
            case KERJA_SAMPINGAN_PENUMPANG:
                renderKerjaSampinganPenumpang();
                break;
            case MENU_BENGKEL_SERVIS:
                renderMenuBengkelServis();
                break;
            case MENU_BENGKEL_MODIF:
                renderMenuBengkelModif();
                break;
            case MENU_POM_BENSIN:
                renderMenuPomBensin();
                break;
            case MENU_WARUNG_PINGGIR_SUNGAI:
                renderMenuWarungPinggirSungai();
                break;
        }
    }

    private void renderRumah() {
        panggilSuaraSungai(true);

        Button btnKamar = buatTombol("Kamar");
        btnKamar.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.KAMAR;
            renderLayar();
            ucap("Kamu masuk ke kamar. Kamu bisa tidur di sini.", true);
        });
        rootLayout.addView(btnKamar);

        Button btnRuangSantai = buatTombol("Ruang Santai");
        btnRuangSantai.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.RUANG_SANTAI;
            renderLayar();
            ucap("Kamu berada di ruang santai. Suara sungai terdengar pelan dari kejauhan.", true);
        });
        rootLayout.addView(btnRuangSantai);

        Button btnPasangBubu = buatTombol("Pasang Bubu (Jebakan Ikan)");
        btnPasangBubu.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.PASANG_BUBU;
            panggilSuaraSungai(false);
            renderLayar();
            ucap("Kamu menuju tepian untuk memasang bubu atau jebakan ikan. Suara sungai terdengar jelas.", true);
        });
        rootLayout.addView(btnPasangBubu);

        Button btnMasukPerahu = buatTombol("Masuk ke Perahu");
        btnMasukPerahu.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.KONTROL_PERAHU;
            panggilSuaraSungai(false);
            renderLayar();
            ucap("Kamu sudah masuk ke dalam perahu. Suara sungai aktif.", true);
        });
        rootLayout.addView(btnMasukPerahu);

        Button btnKeluarGame = buatTombol("Keluar dari Game");
        btnKeluarGame.setOnClickListener(v -> {
            ucap("Keluar dari game. Sampai jumpa.", true);
            finishAffinity();
        });
        rootLayout.addView(btnKeluarGame);
    }

    private void renderKamar() {
        Button btnTidur = buatTombol("Tidur");
        btnTidur.setOnClickListener(v -> {
            energiPersen = 100.0;
            kondisiPersen = Math.min(100.0, kondisiPersen + 10.0);
            renderLayar();
            ucap("Kamu tidur nyenyak di kamar. Energi penuh 100 persen.", true);
        });
        rootLayout.addView(btnTidur);

        rootLayout.addView(buatTombolKembali(ModeLayar.RUMAH, "Kembali ke Rumah"));
    }

    private void renderRuangSantai() {
        TextView tvSantai = new TextView(this);
        tvSantai.setTextSize(15f);
        tvSantai.setPadding(0, 0, 0, dp(10));
        tvSantai.setText("Ruang santai rumah. Energi: " + (int) energiPersen + "% | Bubu terpasang: " + jumlahBubuTerpasang);
        rootLayout.addView(tvSantai);

        Button btnIstirahat = buatTombol("Bersantai Menenangkan Pikiran");
        btnIstirahat.setOnClickListener(v -> {
            energiPersen = Math.min(100.0, energiPersen + 15.0);
            renderLayar();
            ucap("Kamu bersantai sejenak. Energi sekarang " + (int) energiPersen + " persen.", true);
        });
        rootLayout.addView(btnIstirahat);

        rootLayout.addView(buatTombolKembali(ModeLayar.RUMAH, "Kembali ke Rumah"));
    }

    private void renderPasangBubu() {
        panggilSuaraSungai(false);

        Button btnPasang = buatTombol("Pasang Bubu Sekarang");
        btnPasang.setOnClickListener(v -> {
            panggilSuaraSungai(false);
            jumlahBubuTerpasang++;
            renderLayar();
            ucap("Bubu atau jebakan ikan berhasil dipasang di sungai. Total bubu terpasang " + jumlahBubuTerpasang + ".", true);
        });
        rootLayout.addView(btnPasang);

        Button btnAngkatHasil = buatTombol("Angkat Hasil Bubu");
        btnAngkatHasil.setOnClickListener(v -> {
            panggilSuaraSungai(false);
            if (jumlahBubuTerpasang <= 0) {
                ucap("Belum ada bubu yang terpasang.", true);
                return;
            }
            long hasil = (long) jumlahBubuTerpasang * 750_000L;
            uang += hasil;
            jumlahBubuTerpasang = 0;
            mainkanEfekSekali(R.raw.beli);
            renderLayar();
            ucap("Hasil tangkapan bubu terjual sebesar " + hasil + " rupiah. Uang kamu sekarang " + uang + " rupiah.", true);
        });
        rootLayout.addView(btnAngkatHasil);

        rootLayout.addView(buatTombolKembali(ModeLayar.RUMAH, "Kembali ke Rumah"));
    }

    @SuppressLint("ClickableViewAccessibility")
    private void renderKontrolPerahu() {
        panggilSuaraSungai(false);

        Button btnGas = buatTombol("Gas (Tekan dan Tahan)");
        btnGas.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                if (!mesinHidup) {
                    ucap("Mesin perahu masih mati. Hidupkan mesin di dasbor perahu terlebih dahulu.", true);
                    return true;
                }
                if (perahuBocor) {
                    ucap("Perahu bocor, tidak bisa digas sebelum ditambal bengkel.", true);
                    return true;
                }
                gasDitekan = true;
                ucap("Gas ditekan.", true);
                return true;
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                gasDitekan = false;
                v.performClick();
                return true;
            }
            return false;
        });
        rootLayout.addView(btnGas);

        Button btnRem = buatTombol("Rem (Tekan dan Tahan)");
        btnRem.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                remDitekan = true;
                ucap("Rem ditekan.", true);
                return true;
            } else if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
                remDitekan = false;
                v.performClick();
                return true;
            }
            return false;
        });
        rootLayout.addView(btnRem);

        Button btnKiri = buatTombol("Belok Kiri");
        btnKiri.setOnClickListener(v -> {
            arahSungai = -1;
            ucap("Belok kiri.", true);
        });
        rootLayout.addView(btnKiri);

        Button btnKanan = buatTombol("Belok Kanan");
        btnKanan.setOnClickListener(v -> {
            arahSungai = 1;
            ucap("Belok kanan.", true);
        });
        rootLayout.addView(btnKanan);

        Button btnPutarBalik = buatTombol("Putar Balik");
        btnPutarBalik.setOnClickListener(v -> {
            arahSungai = -arahSungai;
            kecepatanKmh = Math.max(0.0, kecepatanKmh * 0.5);
            ucap("Putar balik dilakukan.", true);
        });
        rootLayout.addView(btnPutarBalik);

        Button btnDasbor = buatTombol("Dasbor Perahu");
        btnDasbor.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.DASBOR_PERAHU;
            renderLayar();
            ucap("Masuk ke dasbor perahu.", true);
        });
        rootLayout.addView(btnDasbor);

        Button btnTujuan = buatTombol("Pilih Tujuan");
        btnTujuan.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.PILIH_TUJUAN;
            renderLayar();
            ucap("Pilih tujuan pangkalan sungai, balapan, bengkel, pom bensin, atau warung di pinggir sungai.", true);
        });
        rootLayout.addView(btnTujuan);

        Button btnKerjaSampingan = buatTombol("Kerja Sampingan Angkut Penumpang");
        btnKerjaSampingan.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.KERJA_SAMPINGAN_PENUMPANG;
            renderLayar();
            ucap("Menu kerja sampingan mengangkut penumpang antar pangkalan sungai.", true);
        });
        rootLayout.addView(btnKerjaSampingan);

        Button btnKeRumah = buatTombol("Pulang ke Rumah");
        btnKeRumah.setOnClickListener(v -> {
            gasDitekan = false;
            remDitekan = false;
            kecepatanKmh = 0.0;
            modeSaatIni = ModeLayar.RUMAH;
            panggilSuaraSungai(true);
            renderLayar();
            ucap("Kamu kembali ke dalam rumah.", true);
        });
        rootLayout.addView(btnKeRumah);
    }

    private void renderDasborPerahu() {
        TextView tvDasbor = new TextView(this);
        tvDasbor.setTextSize(15f);
        tvDasbor.setPadding(0, 0, 0, dp(10));
        tvDasbor.setText(
                "Status Mesin: " + (mesinHidup ? "Hidup" : "Mati") + "\n" +
                "Kecepatan: " + (int) kecepatanKmh + " / " + (int) hitungKecepatanMaksKmh() + " km/jam\n" +
                "Kondisi Perahu: " + (int) kondisiPersen + "%\n" +
                "Sisa Bensin: " + (int) bensinPersen + "%\n" +
                "Uang: Rp " + uang + "\n" +
                "Kapasitas Kursi: " + hitungKapasitasKursi() + " penumpang (Terangkut: " + penumpangDiangkut + ")\n" +
                "Level Moncong: " + levelMoncong + "/5 | Mesin: " + levelMesin + "/5 | Baling: " + levelBaling + "/5 | Kursi: " + levelKursi + "/5 | Body: " + levelBody + "/5"
        );
        rootLayout.addView(tvDasbor);

        Button btnHidupkanMesin = buatTombol(mesinHidup ? "Matikan Mesin" : "Hidupkan Mesin");
        btnHidupkanMesin.setOnClickListener(v -> {
            mesinHidup = !mesinHidup;
            if (!mesinHidup) {
                gasDitekan = false;
            }
            renderLayar();
            ucap(mesinHidup ? "Mesin perahu dihidupkan." : "Mesin perahu dimatikan.", true);
        });
        rootLayout.addView(btnHidupkanMesin);

        Button btnPengaturan = buatTombol("Pengaturan");
        btnPengaturan.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.PENGATURAN;
            renderLayar();
            ucap("Masuk ke pengaturan kecepatan TTS, sound effect, dan nada suara.", true);
        });
        rootLayout.addView(btnPengaturan);

        rootLayout.addView(buatTombolKembali(ModeLayar.KONTROL_PERAHU, "Kembali ke Kontrol Perahu"));

        // Tombol keluar dari game hanya di dasbor & rumah sesuai aturan
        Button btnKeluar = buatTombol("Keluar dari Game");
        btnKeluar.setOnClickListener(v -> {
            ucap("Keluar dari game. Sampai jumpa.", true);
            finishAffinity();
        });
        rootLayout.addView(btnKeluar);
    }

    // Pengaturan memakai kontrol geser / scroll (SeekBar) untuk TTS, sound effect, dan nada suara
    private void renderPengaturan() {
        TextView tvTts = new TextView(this);
        tvTts.setTextSize(15f);
        tvTts.setText("Kecepatan TTS: " + String.format(Locale.US, "%.1fx", kecepatanTts));
        rootLayout.addView(tvTts);

        SeekBar sbTts = new SeekBar(this);
        sbTts.setMax(14); // 0.6f + step * 0.1f -> 0.6f s/d 2.0f
        sbTts.setProgress(Math.round((kecepatanTts - 0.6f) / 0.1f));
        sbTts.setContentDescription("Geser Kecepatan TTS");
        sbTts.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                kecepatanTts = 0.6f + (progress * 0.1f);
                tvTts.setText("Kecepatan TTS: " + String.format(Locale.US, "%.1fx", kecepatanTts));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                ucap("Kecepatan TTS diatur ke " + String.format(Locale.US, "%.1f", kecepatanTts), true);
            }
        });
        rootLayout.addView(sbTts);

        TextView tvVol = new TextView(this);
        tvVol.setTextSize(15f);
        tvVol.setPadding(0, dp(12), 0, 0);
        tvVol.setText("Volume Sound Effect: " + (int) (volumeEfek * 100) + "%");
        rootLayout.addView(tvVol);

        SeekBar sbVol = new SeekBar(this);
        sbVol.setMax(100);
        sbVol.setProgress(Math.round(volumeEfek * 100));
        sbVol.setContentDescription("Geser Volume Sound Effect");
        sbVol.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                volumeEfek = progress / 100.0f;
                tvVol.setText("Volume Sound Effect: " + progress + "%");
                panggilSuaraSungai(false);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                ucap("Volume sound effect " + (int) (volumeEfek * 100) + " persen.", true);
            }
        });
        rootLayout.addView(sbVol);

        TextView tvNada = new TextView(this);
        tvNada.setTextSize(15f);
        tvNada.setPadding(0, dp(12), 0, 0);
        tvNada.setText("Nada Suara (Pitch): " + String.format(Locale.US, "%.1fx", nadaSuara));
        rootLayout.addView(tvNada);

        SeekBar sbNada = new SeekBar(this);
        sbNada.setMax(8); // 0.7f + step * 0.1f -> 0.7f s/d 1.5f
        sbNada.setProgress(Math.round((nadaSuara - 0.7f) / 0.1f));
        sbNada.setContentDescription("Geser Nada Suara");
        sbNada.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                nadaSuara = 0.7f + (progress * 0.1f);
                tvNada.setText("Nada Suara: " + String.format(Locale.US, "%.1fx", nadaSuara));
                panggilSuaraSungai(false);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                ucap("Nada suara diatur ke " + String.format(Locale.US, "%.1f", nadaSuara), true);
            }
        });
        rootLayout.addView(sbNada);

        rootLayout.addView(buatTombolKembali(ModeLayar.DASBOR_PERAHU, "Kembali ke Dasbor Perahu"));
    }

    private void renderPilihTujuan() {
        // 7 Pangkalan Sungai di Indonesia
        for (PangkalanSungai p : PangkalanSungai.values()) {
            Button btnPangkalan = buatTombol("Tujuan: " + p.namaPangkalan + " (" + (int) p.jarakDefault + " m)");
            btnPangkalan.setOnClickListener(v -> {
                tujuanPangkalanAktif = p;
                modeArenaBalapAktif = false;
                sedangBalapan = false;
                sedangMenungguMulaiBalap = false;
                jarakKeTujuan = p.jarakDefault;
                modeSaatIni = ModeLayar.KONTROL_PERAHU;
                renderLayar();
                ucap("Map otomatis aktif menuju " + p.namaPangkalan + ", jarak " + (int) jarakKeTujuan + " meter.", true);
            });
            rootLayout.addView(btnPangkalan);
        }

        Button btnArenaBalap = buatTombol("Arena Sungai Balapan (600 m)");
        btnArenaBalap.setOnClickListener(v -> {
            tujuanPangkalanAktif = null;
            modeArenaBalapAktif = true;
            sedangBalapan = false;
            sedangMenungguMulaiBalap = false;
            jarakKeTujuan = 600.0;
            modeSaatIni = ModeLayar.KONTROL_PERAHU;
            renderLayar();
            ucap("Map otomatis aktif menuju arena sungai balapan, jarak 600 meter.", true);
        });
        rootLayout.addView(btnArenaBalap);

        Button btnBengkelServis = buatTombol("Bengkel Perahu");
        btnBengkelServis.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.MENU_BENGKEL_SERVIS;
            renderLayar();
            ucap("Masuk ke bengkel perahu.", true);
        });
        rootLayout.addView(btnBengkelServis);

        Button btnBengkelModif = buatTombol("Bengkel Modif Perahu");
        btnBengkelModif.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.MENU_BENGKEL_MODIF;
            renderLayar();
            ucap("Masuk ke bengkel modif perahu.", true);
        });
        rootLayout.addView(btnBengkelModif);

        Button btnPomBensin = buatTombol("Lokasi Beli Bensin Perahu");
        btnPomBensin.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.MENU_POM_BENSIN;
            renderLayar();
            ucap("Masuk ke lokasi beli bensin perahu.", true);
        });
        rootLayout.addView(btnPomBensin);

        Button btnWarung = buatTombol("Warung di Pinggir Sungai");
        btnWarung.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.MENU_WARUNG_PINGGIR_SUNGAI;
            renderLayar();
            ucap("Masuk ke warung di pinggir sungai.", true);
        });
        rootLayout.addView(btnWarung);

        rootLayout.addView(buatTombolKembali(ModeLayar.KONTROL_PERAHU, "Kembali ke Kontrol Perahu"));
    }

    private void renderKerjaSampinganPenumpang() {
        TextView tvInfo = new TextView(this);
        tvInfo.setTextSize(15f);
        tvInfo.setPadding(0, 0, 0, dp(10));
        tvInfo.setText(
                "Kapasitas kursi perahu: " + hitungKapasitasKursi() + " orang\n" +
                "Penumpang naik saat ini: " + penumpangDiangkut + " orang\n" +
                "Estimasi ongkos saat sampai: Rp " + ongkosPenumpang
        );
        rootLayout.addView(tvInfo);

        for (PangkalanSungai tujuan : PangkalanSungai.values()) {
            if (tujuan == lokasiSungaiSaatIni) continue;
            Button btnAmbil = buatTombol("Angkut Penumpang ke " + tujuan.namaPangkalan);
            btnAmbil.setOnClickListener(v -> {
                int kapasitas = hitungKapasitasKursi();
                penumpangDiangkut = kapasitas;
                ongkosPenumpang = kapasitas * 1_500_000L;
                tujuanPangkalanAktif = tujuan;
                jarakKeTujuan = tujuan.jarakDefault;
                modeSaatIni = ModeLayar.KONTROL_PERAHU;
                renderLayar();
                ucap(penumpangDiangkut + " penumpang naik. Map otomatis aktif menuju " + tujuan.namaPangkalan + ".", true);
            });
            rootLayout.addView(btnAmbil);
        }

        rootLayout.addView(buatTombolKembali(ModeLayar.KONTROL_PERAHU, "Kembali ke Kontrol Perahu"));
    }

    private void renderMenuBengkelServis() {
        Button btnPerbaiki = buatTombol("Perbaiki Perahu Penuh 100% (Rp 1.500.000)");
        btnPerbaiki.setOnClickListener(v -> {
            long biaya = 1_500_000L;
            if (uang < biaya) {
                ucap("Uang tidak cukup untuk memperbaiki perahu.", true);
                return;
            }
            uang -= biaya;
            kondisiPersen = 100.0;
            perahuBocor = false;
            mainkanEfekSekali(R.raw.beli);
            renderLayar();
            ucap("Perahu sudah diperbaiki hingga 100 persen.", true);
        });
        rootLayout.addView(btnPerbaiki);

        rootLayout.addView(buatTombolKembali(ModeLayar.PILIH_TUJUAN, "Kembali"));
    }

    private void renderMenuBengkelModif() {
        rootLayout.addView(buatTombolUpgrade("moncong", "Upgrade Moncong Perahu", levelMoncong));
        rootLayout.addView(buatTombolUpgrade("mesin", "Upgrade Mesin Perahu", levelMesin));
        rootLayout.addView(buatTombolUpgrade("baling", "Upgrade Baling-Baling Perahu", levelBaling));
        rootLayout.addView(buatTombolUpgrade("kursi", "Upgrade Kursi Perahu", levelKursi));
        rootLayout.addView(buatTombolUpgrade("body", "Upgrade Body Perahu", levelBody));
        rootLayout.addView(buatTombolKembali(ModeLayar.PILIH_TUJUAN, "Kembali"));
    }

    private Button buatTombolUpgrade(String kode, String nama, int levelSaatIni) {
        String label = levelSaatIni >= 5
                ? nama + " (Level Maksimal 5)"
                : nama + " ke Level " + (levelSaatIni + 1) + " (Rp " + hitungBiayaUpgrade(kode, levelSaatIni) + ")";

        Button btn = buatTombol(label);
        btn.setOnClickListener(v -> {
            if (levelSaatIni >= 5) {
                ucap(nama + " sudah level maksimal 5.", true);
                return;
            }
            long biaya = hitungBiayaUpgrade(kode, levelSaatIni);
            if (uang < biaya) {
                ucap("Uang tidak cukup. Biaya " + biaya + " rupiah.", true);
                return;
            }
            uang -= biaya;
            int levelBaru = levelSaatIni + 1;
            switch (kode) {
                case "moncong":
                    levelMoncong = levelBaru;
                    break;
                case "mesin":
                    levelMesin = levelBaru;
                    break;
                case "baling":
                    levelBaling = levelBaru;
                    break;
                case "kursi":
                    levelKursi = levelBaru;
                    break;
                case "body":
                    levelBody = levelBaru;
                    break;
            }
            mainkanEfekSekali(R.raw.beli);
            renderLayar();
            ucap(nama + " naik ke level " + levelBaru + ". Kecepatan maksimal sekarang " + (int) hitungKecepatanMaksKmh() + " km per jam, kapasitas kursi " + hitungKapasitasKursi() + " orang.", true);
        });
        return btn;
    }

    private void renderMenuPomBensin() {
        Button btnBeli = buatTombol("Beli Bensin Perahu Penuh 100% (Rp 1.000.000)");
        btnBeli.setOnClickListener(v -> {
            long biaya = 1_000_000L;
            if (uang < biaya) {
                ucap("Uang tidak cukup untuk membeli bensin.", true);
                return;
            }
            uang -= biaya;
            bensinPersen = 100.0;
            mainkanEfekSekali(R.raw.beli);
            renderLayar();
            ucap("Bensin perahu penuh 100 persen.", true);
        });
        rootLayout.addView(btnBeli);

        rootLayout.addView(buatTombolKembali(ModeLayar.PILIH_TUJUAN, "Kembali"));
    }

    private void renderMenuWarungPinggirSungai() {
        rootLayout.addView(buatTombolMakanan("Ayam Goreng", 350_000L, 25.0, 5.0));
        rootLayout.addView(buatTombolMakanan("Mi Rebus", 250_000L, 20.0, 3.0));
        rootLayout.addView(buatTombolMakanan("Gorengan", 150_000L, 12.0, 2.0));
        rootLayout.addView(buatTombolMakanan("Kopi", 150_000L, 10.0, 5.0));
        rootLayout.addView(buatTombolKembali(ModeLayar.PILIH_TUJUAN, "Kembali"));
    }

    private Button buatTombolMakanan(String namaMenu, long harga, double tambahEnergi, double tambahKondisi) {
        Button btn = buatTombol("Pesan " + namaMenu + " (Rp " + harga + ")");
        btn.setOnClickListener(v -> {
            if (uang < harga) {
                ucap("Uang tidak cukup untuk memesan " + namaMenu + ".", true);
                return;
            }
            uang -= harga;
            energiPersen = Math.min(100.0, energiPersen + tambahEnergi);
            kondisiPersen = Math.min(100.0, kondisiPersen + tambahKondisi);
            mainkanEfekSekali(R.raw.beli);
            renderLayar();
            ucap("Kamu menikmati " + namaMenu + " di warung di pinggir sungai. Energi sekarang " + (int) energiPersen + " persen.", true);
        });
        return btn;
    }

    private Button buatTombolKembali(ModeLayar tujuanLayar, String label) {
        Button btn = buatTombol(label);
        btn.setOnClickListener(v -> {
            modeSaatIni = tujuanLayar;
            renderLayar();
            ucap(label + ".", true);
        });
        return btn;
    }

    private Button buatTombol(String teks) {
        Button btn = new Button(this);
        btn.setText(teks);
        btn.setContentDescription(teks);
        btn.setTextSize(16f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.setMargins(0, 0, 0, dp(10));
        btn.setLayoutParams(params);
        btn.setMinHeight(dp(56));
        return btn;
    }

    private int dp(int nilai) {
        return Math.round(nilai * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(gameLoop);
        if (mpMesin != null) {
            mpMesin.release();
            mpMesin = null;
        }
        if (mpSungai != null) {
            mpSungai.release();
            mpSungai = null;
        }
        if (mpEfek != null) {
            mpEfek.release();
            mpEfek = null;
        }
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
    }
}
