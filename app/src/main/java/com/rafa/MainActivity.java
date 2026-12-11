package com.rafa;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.media.MediaPlayer;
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
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;
import java.util.Random;

public class MainActivity extends AppCompatActivity {

    private enum ModeLayar {
        KONTROL_PERAHU,
        DASBOR_PERAHU,
        PILIH_TUJUAN,
        MENU_BENGKEL_SERVIS,
        MENU_BENGKEL_MODIF,
        MENU_POM_BENSIN,
        MENU_WARUNG_MAKAN
    }

    private enum Tujuan {
        TIDAK_ADA("Belum ada tujuan"),
        ARENA_BALAPAN("Arena Sungai Balapan"),
        BENGKEL_SERVIS("Bengkel Perahu"),
        BENGKEL_MODIF("Bengkel Modif Perahu"),
        POM_BENSIN("Lokasi Beli Bensin Perahu"),
        WARUNG_MAKAN("Warung Makan");

        final String label;

        Tujuan(String label) {
            this.label = label;
        }
    }

    private ModeLayar modeSaatIni = ModeLayar.KONTROL_PERAHU;
    private Tujuan tujuanAktif = Tujuan.TIDAK_ADA;

    // Status Perahu & Pemain
    private double kecepatanKmh = 0.0;      // 0 s/d maxSpeed
    private double bensinPersen = 100.0;    // 0 s/d 100
    private double kondisiPersen = 100.0;   // 0 s/d 100 (kesehatan perahu)
    private double kenyangPersen = 80.0;    // 0 s/d 100 (efek warung makan)
    private long uang = 10_000_000L;        // Modal awal Rp 10.000.000 agar mudah coba upgrade
    private double jarakKeTujuan = 0.0;     // dalam meter
    private int arahSungai = 0;             // -1 = kiri, 0 = lurus, 1 = kanan

    // Level Upgrade (Level 1 s/d 5)
    private int levelMoncong = 1;
    private int levelMesin = 1;
    private int levelBaling = 1;

    // Status Balapan
    private boolean sedangMenungguMulaiBalap = false;
    private boolean sedangBalapan = false;
    private double jarakBalapanDitempuh = 0.0;
    private static final double TARGET_JARAK_BALAP = 1500.0;

    // Input Tekan & Tahan
    private boolean gasDitekan = false;
    private boolean remDitekan = false;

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

        ucap("Pesawat awal di dalam perahu. Gunakan tombol gas, rem, belok kiri, belok kanan, putar balik, dasbor perahu, atau pilih tujuan.", true);
    }

    private void initTextToSpeech() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int res = tts.setLanguage(new Locale("id", "ID"));
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts.setLanguage(Locale.getDefault());
                }
                ttsSiap = true;
            }
        });
    }

    private void initMediaPlayers() {
        mpMesin = createLoopingPlayer(R.raw.mesin);
        mpSungai = createLoopingPlayer(R.raw.sungai);
        if (mpSungai != null && !mpSungai.isPlaying()) {
            mpSungai.start();
        }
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

    private void mainkanEfekSekali(int resId) {
        try {
            if (mpEfek != null) {
                mpEfek.release();
                mpEfek = null;
            }
            mpEfek = MediaPlayer.create(this, resId);
            if (mpEfek != null) {
                mpEfek.setOnCompletionListener(MediaPlayer::release);
                mpEfek.start();
            }
        } catch (Exception ignored) {
        }
    }

    private void ucap(String teks, boolean potongAntrean) {
        if (tvStatusRingkas != null) {
            tvStatusRingkas.setText(teks);
            tvStatusRingkas.announceForAccessibility(teks);
        }
        if (ttsSiap && tts != null) {
            int mode = potongAntrean ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD;
            tts.speak(teks, mode, null, "audio_game_utterance");
        }
    }

    // Kecepatan maksimal: Level 1 = 80 km/jam, Level 5 = 200 km/jam
    private double hitungKecepatanMaksKmh() {
        int totalBonusLevel = (levelMesin - 1) + (levelMoncong - 1) + (levelBaling - 1);
        // Max bonus level = 12 -> 80 + 12 * 10 = 200 km/jam
        double maxSpeed = 80.0 + (totalBonusLevel * 10.0);
        return Math.min(200.0, maxSpeed);
    }

    private long hitungBiayaUpgrade(String bagian, int levelSaatIni) {
        if (levelSaatIni >= 5) return 0L;
        long dasar = "mesin".equals(bagian) ? 3_000_000L : 2_000_000L;
        return dasar + ((long) (levelSaatIni - 1) * 1_000_000L);
    }

    private void updateSimulasi(double dt) {
        tickCounter++;
        double maxKmh = hitungKecepatanMaksKmh();

        if (sedangMenungguMulaiBalap) {
            kecepatanKmh = 0.0;
            updateSuaraMesin();
            return;
        }

        if (bensinPersen > 0.0) {
            if (gasDitekan) {
                double akselerasi = 28.0 + (levelMesin * 5.0) + (levelBaling * 3.0);
                kecepatanKmh = Math.min(maxKmh, kecepatanKmh + akselerasi * dt);
                bensinPersen = Math.max(0.0, bensinPersen - (0.35 * dt));
            } else if (remDitekan) {
                kecepatanKmh = Math.max(0.0, kecepatanKmh - 55.0 * dt);
            } else {
                // Hambatan air/sungai saat gas dilepas
                double hambatanAir = Math.max(6.0, 16.0 - (levelMoncong * 1.8));
                kecepatanKmh = Math.max(0.0, kecepatanKmh - hambatanAir * dt);
            }
        } else {
            kecepatanKmh = Math.max(0.0, kecepatanKmh - 40.0 * dt);
            if (tickCounter % 50 == 0) {
                ucap("Bensin habis! Perahu melambat. Pilih tujuan ke lokasi beli bensin perahu.", false);
            }
        }

        // Konversi km/jam ke meter/detik (skala game agar terasa responsif)
        double meterPerDetik = (kecepatanKmh / 3.6) * 2.5;
        double deltaJarak = meterPerDetik * dt;

        // Navigasi otomatis ke tujuan (jika bukan di arena balapan)
        if (!sedangBalapan && tujuanAktif != Tujuan.TIDAK_ADA && deltaJarak > 0.0) {
            jarakKeTujuan = Math.max(0.0, jarakKeTujuan - deltaJarak);

            // Simulasi kelokan sungai
            if (tickCounter % 35 == 0) {
                arahSungai = random.nextInt(3) - 1; // -1 kiri, 0 lurus, 1 kanan
                String arahKata = arahSungai == -1 ? "belok kiri" : (arahSungai == 1 ? "belok kanan" : "lurus");
                ucap("Map otomatis: sungai " + arahKata + ", jarak ke " + tujuanAktif.label + " " + (int) jarakKeTujuan + " meter.", false);
            }

            if (jarakKeTujuan <= 5.0) {
                sampaiDiTujuan();
                return;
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

        // Rintangan perahu lain & batang pohon saat perahu melaju
        if (kecepatanKmh > 15.0 && tickCounter % 40 == 0) {
            int peluang = random.nextInt(100);
            if (peluang < 22) {
                boolean perahuLain = random.nextBoolean();
                String rintangan = perahuLain ? "perahu lain di depan" : "batang pohon mengambang di depan";
                // Jika tidak segera belok/menyalip, ada peluang tabrakan
                if (random.nextInt(100) < 45) {
                    terjadiTabrakan(rintangan);
                } else {
                    ucap("Waspada, ada " + rintangan + "! Segera belok kiri atau belok kanan untuk menyalip dan menghindar.", false);
                }
            }
        }

        updateSuaraMesin();
    }

    private void updateSuaraMesin() {
        if (mpMesin == null) return;
        float rasio = (float) Math.min(1.0, kecepatanKmh / 140.0);
        float volume = (kecepatanKmh > 0.5 || gasDitekan) ? (0.25f + 0.75f * rasio) : 0.05f;
        mpMesin.setVolume(volume, volume);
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
        kondisiPersen = Math.max(0.0, kondisiPersen - 15.0);
        ucap("Tabrakan dengan " + jenisRintangan + "! Kondisi perahu turun menjadi " + (int) kondisiPersen + " persen.", true);
    }

    private void sampaiDiTujuan() {
        kecepatanKmh = 0.0;
        gasDitekan = false;
        remDitekan = false;
        updateSuaraMesin();

        Tujuan tiba = tujuanAktif;
        tujuanAktif = Tujuan.TIDAK_ADA;
        jarakKeTujuan = 0.0;

        switch (tiba) {
            case ARENA_BALAPAN:
                mulaiHitunganMundurBalapan();
                break;
            case BENGKEL_SERVIS:
                modeSaatIni = ModeLayar.MENU_BENGKEL_SERVIS;
                renderLayar();
                ucap("Kamu sudah sampai di bengkel perahu. Pilih tombol perbaiki perahu untuk memperbaiki kondisi perahu.", true);
                break;
            case BENGKEL_MODIF:
                modeSaatIni = ModeLayar.MENU_BENGKEL_MODIF;
                renderLayar();
                ucap("Kamu sudah sampai di bengkel modif perahu. Pilih bagian moncong, mesin, atau baling-baling untuk di-upgrade sampai level 5.", true);
                break;
            case POM_BENSIN:
                modeSaatIni = ModeLayar.MENU_POM_BENSIN;
                renderLayar();
                ucap("Kamu sudah sampai di lokasi beli bensin perahu. Silakan pilih paket bensin.", true);
                break;
            case WARUNG_MAKAN:
                modeSaatIni = ModeLayar.MENU_WARUNG_MAKAN;
                renderLayar();
                ucap("Kamu sudah sampai di warung makan. Silakan pilih menu makanan untuk mengisi tenaga.", true);
                break;
            default:
                modeSaatIni = ModeLayar.KONTROL_PERAHU;
                renderLayar();
                break;
        }
    }

    private void mulaiHitunganMundurBalapan() {
        modeSaatIni = ModeLayar.KONTROL_PERAHU;
        renderLayar();
        sedangMenungguMulaiBalap = true;
        sedangBalapan = false;
        jarakBalapanDitempuh = 0.0;

        ucap("Kamu tiba di arena sungai balapan. Pembawa layar berkata: Siap, mulai. Satu, dua, tiga.", true);

        handler.postDelayed(() -> {
            if (sedangMenungguMulaiBalap) {
                ucap("Siap, mulai.", true);
            }
        }, 800);

        handler.postDelayed(() -> {
            if (sedangMenungguMulaiBalap) {
                ucap("Satu.", true);
            }
        }, 1700);

        handler.postDelayed(() -> {
            if (sedangMenungguMulaiBalap) {
                ucap("Dua.", true);
            }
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
        updateSuaraMesin();
        long hadiah = 5_000_000L;
        uang += hadiah;
        mainkanEfekSekali(R.raw.beli);
        ucap("Selamat, kamu menang balapan! Hadiah 5 juta rupiah masuk ke saldo. Uang kamu sekarang " + uang + " rupiah.", true);
    }

    // ==================== PEMBANGUNAN UI TANPA XML ====================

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

        TextView tvInfo = new TextView(this);
        tvInfo.setTextSize(14f);
        tvInfo.setPadding(0, 0, 0, dp(12));
        tvInfo.setText("Kecepatan maks: " + (int) hitungKecepatanMaksKmh() + " km/jam | Tujuan: " + tujuanAktif.label);
        rootLayout.addView(tvInfo);

        switch (modeSaatIni) {
            case KONTROL_PERAHU:
                renderKontrolPerahu();
                break;
            case DASBOR_PERAHU:
                renderDasborPerahu();
                break;
            case PILIH_TUJUAN:
                renderPilihTujuan();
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
            case MENU_WARUNG_MAKAN:
                renderMenuWarungMakan();
                break;
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void renderKontrolPerahu() {
        // 1. Tombol Gas (tekan dan tahan)
        Button btnGas = buatTombol("Gas (Tekan dan Tahan)");
        btnGas.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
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

        // 2. Tombol Rem (tekan dan tahan)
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

        // 3. Tombol Belok Kiri (ketuk saja)
        Button btnKiri = buatTombol("Belok Kiri");
        btnKiri.setOnClickListener(v -> {
            arahSungai = -1;
            ucap("Belok kiri. Kecepatan sekarang " + (int) kecepatanKmh + " km per jam.", true);
        });
        rootLayout.addView(btnKiri);

        // 4. Tombol Belok Kanan (ketuk saja)
        Button btnKanan = buatTombol("Belok Kanan");
        btnKanan.setOnClickListener(v -> {
            arahSungai = 1;
            ucap("Belok kanan. Kecepatan sekarang " + (int) kecepatanKmh + " km per jam.", true);
        });
        rootLayout.addView(btnKanan);

        // 5. Tombol Putar Balik (ketuk saja)
        Button btnPutarBalik = buatTombol("Putar Balik");
        btnPutarBalik.setOnClickListener(v -> {
            arahSungai = -arahSungai;
            kecepatanKmh = Math.max(0.0, kecepatanKmh * 0.5);
            ucap("Putar balik dilakukan. Perahu menghadap ke arah berlawanan.", true);
        });
        rootLayout.addView(btnPutarBalik);

        // 6. Tombol Dasbor Perahu
        Button btnDasbor = buatTombol("Dasbor Perahu");
        btnDasbor.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.DASBOR_PERAHU;
            renderLayar();
            ucap("Masuk ke dasbor perahu.", true);
        });
        rootLayout.addView(btnDasbor);

        // 7. Tombol Pilih Tujuan
        Button btnTujuan = buatTombol("Pilih Tujuan");
        btnTujuan.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.PILIH_TUJUAN;
            renderLayar();
            ucap("Pilih tujuan perjalanan perahu.", true);
        });
        rootLayout.addView(btnTujuan);
    }

    private void renderDasborPerahu() {
        TextView tvDetail = new TextView(this);
        tvDetail.setTextSize(15f);
        tvDetail.setPadding(0, 0, 0, dp(12));
        tvDetail.setText(
                "Kondisi Perahu: " + (int) kondisiPersen + "%\n" +
                "Sisa Bensin: " + (int) bensinPersen + "%\n" +
                "Kenyang: " + (int) kenyangPersen + "%\n" +
                "Uang: Rp " + uang + "\n" +
                "Level Moncong: " + levelMoncong + "/5\n" +
                "Level Mesin: " + levelMesin + "/5\n" +
                "Level Baling-Baling: " + levelBaling + "/5"
        );
        rootLayout.addView(tvDetail);

        Button btnBacaStatus = buatTombol("Bacakan Status Dasbor");
        btnBacaStatus.setOnClickListener(v -> ucap(
                "Kondisi perahu " + (int) kondisiPersen + " persen. " +
                "Sisa bensin " + (int) bensinPersen + " persen. " +
                "Uang kamu " + uang + " rupiah. " +
                "Level moncong " + levelMoncong + ", level mesin " + levelMesin + ", level baling-baling " + levelBaling + ".",
                true
        ));
        rootLayout.addView(btnBacaStatus);

        Button btnKembali = buatTombol("Kembali ke Kontrol Perahu");
        btnKembali.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.KONTROL_PERAHU;
            renderLayar();
            ucap("Kembali ke kontrol perahu.", true);
        });
        rootLayout.addView(btnKembali);

        // Tombol Keluar dari Game diletakkan di Dasbor Perahu sesuai permintaan
        Button btnKeluar = buatTombol("Keluar dari Game");
        btnKeluar.setOnClickListener(v -> {
            ucap("Keluar dari game balap perahu. Sampai jumpa.", true);
            finishAffinity();
        });
        rootLayout.addView(btnKeluar);
    }

    private void renderPilihTujuan() {
        rootLayout.addView(buatTombolTujuan(Tujuan.ARENA_BALAPAN, 600.0));
        rootLayout.addView(buatTombolTujuan(Tujuan.BENGKEL_SERVIS, 350.0));
        rootLayout.addView(buatTombolTujuan(Tujuan.BENGKEL_MODIF, 450.0));
        rootLayout.addView(buatTombolTujuan(Tujuan.POM_BENSIN, 250.0));
        rootLayout.addView(buatTombolTujuan(Tujuan.WARUNG_MAKAN, 300.0));

        Button btnBatal = buatTombol("Kembali ke Kontrol Perahu");
        btnBatal.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.KONTROL_PERAHU;
            renderLayar();
            ucap("Kembali ke kontrol perahu.", true);
        });
        rootLayout.addView(btnBatal);
    }

    private Button buatTombolTujuan(Tujuan tujuan, double jarakMeter) {
        Button btn = buatTombol(tujuan.label + " (" + (int) jarakMeter + " m)");
        btn.setOnClickListener(v -> {
            tujuanAktif = tujuan;
            jarakKeTujuan = jarakMeter;
            sedangBalapan = false;
            sedangMenungguMulaiBalap = false;
            modeSaatIni = ModeLayar.KONTROL_PERAHU;
            renderLayar();
            ucap("Tujuan diatur ke " + tujuan.label + ", jarak " + (int) jarakKeTujuan + " meter. Map otomatis aktif, silakan tekan dan tahan tombol gas.", true);
        });
        return btn;
    }

    private void renderMenuBengkelServis() {
        Button btnPerbaiki = buatTombol("Perbaiki Perahu (Rp 1.500.000)");
        btnPerbaiki.setOnClickListener(v -> {
            long biaya = 1_500_000L;
            if (kondisiPersen >= 100.0) {
                ucap("Kondisi perahu sudah 100 persen.", true);
                return;
            }
            if (uang < biaya) {
                ucap("Uang tidak cukup untuk memperbaiki perahu.", true);
                return;
            }
            uang -= biaya;
            kondisiPersen = 100.0;
            mainkanEfekSekali(R.raw.beli);
            renderLayar();
            ucap("Perahu berhasil diperbaiki hingga 100 persen. Sisa uang " + uang + " rupiah.", true);
        });
        rootLayout.addView(btnPerbaiki);

        rootLayout.addView(buatTombolKembaliKeKontrol());
    }

    private void renderMenuBengkelModif() {
        rootLayout.addView(buatTombolUpgrade("moncong", "Upgrade Moncong Perahu", levelMoncong));
        rootLayout.addView(buatTombolUpgrade("mesin", "Upgrade Mesin Perahu", levelMesin));
        rootLayout.addView(buatTombolUpgrade("baling", "Upgrade Baling-Baling Perahu", levelBaling));
        rootLayout.addView(buatTombolKembaliKeKontrol());
    }

    private Button buatTombolUpgrade(String kodeBagian, String namaBagian, int levelSekarang) {
        String label = levelSekarang >= 5
                ? namaBagian + " (Level Maksimal 5)"
                : namaBagian + " ke Level " + (levelSekarang + 1) + " (Rp " + hitungBiayaUpgrade(kodeBagian, levelSekarang) + ")";

        Button btn = buatTombol(label);
        btn.setOnClickListener(v -> {
            if (levelSekarang >= 5) {
                ucap(namaBagian + " sudah mencapai level maksimal 5.", true);
                return;
            }
            long biaya = hitungBiayaUpgrade(kodeBagian, levelSekarang);
            if (uang < biaya) {
                ucap("Uang tidak cukup untuk " + namaBagian + ". Biaya " + biaya + " rupiah.", true);
                return;
            }
            uang -= biaya;
            int levelBaru = levelSekarang + 1;
            if ("moncong".equals(kodeBagian)) {
                levelMoncong = levelBaru;
            } else if ("mesin".equals(kodeBagian)) {
                levelMesin = levelBaru;
            } else {
                levelBaling = levelBaru;
            }
            mainkanEfekSekali(R.raw.beli);
            renderLayar();
            ucap(namaBagian + " naik ke level " + levelBaru + ". Kecepatan maksimal perahu sekarang " + (int) hitungKecepatanMaksKmh() + " kilometer per jam.", true);
        });
        return btn;
    }

    private void renderMenuPomBensin() {
        Button btnIsiPenuh = buatTombol("Beli Bensin Penuh 100% (Rp 1.000.000)");
        btnIsiPenuh.setOnClickListener(v -> {
            long biaya = 1_000_000L;
            if (uang < biaya) {
                ucap("Uang tidak cukup untuk membeli bensin.", true);
                return;
            }
            uang -= biaya;
            bensinPersen = 100.0;
            mainkanEfekSekali(R.raw.beli);
            renderLayar();
            ucap("Bensin perahu penuh 100 persen. Sisa uang " + uang + " rupiah.", true);
        });
        rootLayout.addView(btnIsiPenuh);

        rootLayout.addView(buatTombolKembaliKeKontrol());
    }

    private void renderMenuWarungMakan() {
        Button btnMakan = buatTombol("Makan Hidangan Sungai (Rp 500.000)");
        btnMakan.setOnClickListener(v -> {
            long biaya = 500_000L;
            if (uang < biaya) {
                ucap("Uang tidak cukup untuk makan di warung makan.", true);
                return;
            }
            uang -= biaya;
            kenyangPersen = 100.0;
            kondisiPersen = Math.min(100.0, kondisiPersen + 10.0);
            mainkanEfekSekali(R.raw.beli);
            renderLayar();
            ucap("Kamu selesai makan di warung makan. Energi penuh dan kondisi perahu " + (int) kondisiPersen + " persen.", true);
        });
        rootLayout.addView(btnMakan);

        rootLayout.addView(buatTombolKembaliKeKontrol());
    }

    private Button buatTombolKembaliKeKontrol() {
        Button btn = buatTombol("Kembali ke Kontrol Perahu");
        btn.setOnClickListener(v -> {
            modeSaatIni = ModeLayar.KONTROL_PERAHU;
            renderLayar();
            ucap("Kembali ke kontrol perahu.", true);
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
