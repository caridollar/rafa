package com.rafaalkuran;

// GANTI SESUAI PACKAGE PROYEK ANDA

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private LinearLayout rootLayout;
    private MediaPlayer mediaPlayer;
    private List<Surah> daftarSurah;

    // Variabel pelacak untuk Mode Murotal
    private int currentSurahIndex = 0;
    private boolean isPlayingMurotal = false;
    private AlertDialog activeDialog;

    // Model Data Surah Sederhana
    private static class Surah {
        int nomor;
        String nama;
        int jumlahAyat;

        Surah(int nomor, String nama, int jumlahAyat) {
            this.nomor = nomor;
            this.nama = nama;
            this.jumlahAyat = jumlahAyat;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Inisialisasi data surah
        initDataSurah();

        // Setup layout utama tanpa XML
        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setBackgroundColor(Color.parseColor("#F4F7F5"));
        rootLayout.setPadding(dpToPx(20), dpToPx(24), dpToPx(20), dpToPx(20));

        setContentView(rootLayout);

        // Tampilkan Menu Utama pertama kali
        tampilkanMenuUtama();
    }

    /**
     * Mengisi daftar surah. Anda dapat menambahkan hingga 114 surah di sini.
     */
    private void initDataSurah() {
        daftarSurah = new ArrayList<>();
        daftarSurah.add(new Surah(1, "1. Al-Fatihah (Pembukaan)", 7));
        daftarSurah.add(new Surah(108, "108. Al-Kautsar (Nikmat Berlimpah)", 3));
        daftarSurah.add(new Surah(109, "109. Al-Kafirun (Orang-Orang Kafir)", 6));
        daftarSurah.add(new Surah(110, "110. An-Nasr (Pertolongan)", 3));
        daftarSurah.add(new Surah(111, "111. Al-Lahab (Gejolak Api)", 5));
        daftarSurah.add(new Surah(112, "112. Al-Ikhlas (Ikhlas)", 4));
        daftarSurah.add(new Surah(113, "113. Al-Falaq (Waktu Subuh)", 5));
        daftarSurah.add(new Surah(114, "114. An-Nas (Manusia)", 6));
    }

    // =========================================================================
    // 1. HALAMAN MENU UTAMA
    // =========================================================================
    private void tampilkanMenuUtama() {
        hentikanAudio();
        rootLayout.removeAllViews();
        rootLayout.setGravity(Gravity.CENTER);

        // Header Judul Aplikasi
        TextView tvTitle = new TextView(this);
        tvTitle.setText("AL-QUR'AN INDONESIA");
        tvTitle.setTextSize(26);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(Color.parseColor("#1B5E20"));
        tvTitle.setGravity(Gravity.CENTER);
        tvTitle.setPadding(0, 0, 0, dpToPx(8));
        rootLayout.addView(tvTitle);

        TextView tvSubtitle = new TextView(this);
        tvSubtitle.setText("Murotal Streaming & Hafalan Per Ayat");
        tvSubtitle.setTextSize(14);
        tvSubtitle.setTextColor(Color.parseColor("#555555"));
        tvSubtitle.setGravity(Gravity.CENTER);
        tvSubtitle.setPadding(0, 0, 0, dpToPx(36));
        rootLayout.addView(tvSubtitle);

        // Tombol 1: Murotal
        Button btnMurotal = buatTombolUtama("MODE MUROTAL", "#2E7D32");
        btnMurotal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tampilkanMenuMurotal();
            }
        });
        rootLayout.addView(btnMurotal);

        // Tombol 2: Hafalan
        Button btnHafalan = buatTombolUtama("MODE HAFALAN", "#00695C");
        btnHafalan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tampilkanMenuHafalanPilihSurah();
            }
        });
        rootLayout.addView(btnHafalan);

        // Tombol 3: Keluar Aplikasi
        Button btnKeluar = buatTombolUtama("KELUAR APLIKASI", "#C62828");
        btnKeluar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                konfirmasiKeluar();
            }
        });
        rootLayout.addView(btnKeluar);
    }

    // =========================================================================
    // 2. HALAMAN MODE MUROTAL (PILIH SURAH -> DIALOG PUTAR/JEDA, PREV, NEXT)
    // =========================================================================
    private void tampilkanMenuMurotal() {
        hentikanAudio();
        rootLayout.removeAllViews();
        rootLayout.setGravity(Gravity.TOP);

        // Header Halaman
        rootLayout.addView(buatHeaderHalaman("Mode Murotal (Per Surah)", "Pilih surah untuk memutar audio streaming"));

        // Daftar Surah dengan ScrollView
        ScrollView scrollView = new ScrollView(this);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f);
        scrollView.setLayoutParams(scrollParams);

        LinearLayout listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);

        for (int i = 0; i < daftarSurah.size(); i++) {
            final int index = i;
            Surah surah = daftarSurah.get(i);

            Button btnSurah = buatTombolDaftar(surah.nama + "  (" + surah.jumlahAyat + " Ayat)");
            btnSurah.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    currentSurahIndex = index;
                    bukaDialogPemutarMurotal();
                }
            });
            listContainer.addView(btnSurah);
        }

        scrollView.addView(listContainer);
        rootLayout.addView(scrollView);

        // Tombol Kembali ke Menu Utama
        rootLayout.addView(buatTombolKembaliMenuUtama());
    }

    private void bukaDialogPemutarMurotal() {
        hentikanAudio();
        if (activeDialog != null && activeDialog.isShowing()) {
            activeDialog.dismiss();
        }

        final Surah surah = daftarSurah.get(currentSurahIndex);
        // URL Streaming Full Surah (Format 3 digit nomor surah, Qari: Mishary Rashid Alafasy)
        String nomorSurahFormatted = String.format(Locale.US, "%03d", surah.nomor);
        String streamUrl = "https://download.quranicaudio.com/quran/mishaari_raashid_al_afaasee/" + nomorSurahFormatted + ".mp3";

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Murotal: " + surah.nama);
        builder.setMessage("Memuat audio streaming...\nQari: Mishary Rashid Alafasy");
        builder.setCancelable(false);

        // Tombol 1 (Positive): Putar / Jeda
        builder.setPositiveButton("Jeda", null); // Listener di-override setelah show() agar dialog tidak tertutup

        // Tombol 2 (Neutral): Sebelumnya
        builder.setNeutralButton("Sebelumnya", null);

        // Tombol 3 (Negative): Berikutnya
        builder.setNegativeButton("Berikutnya", null);

        // Tombol Tutup Dialog di bagian bawah
        LinearLayout customFooter = new LinearLayout(this);
        customFooter.setOrientation(LinearLayout.VERTICAL);
        customFooter.setPadding(dpToPx(20), dpToPx(8), dpToPx(20), dpToPx(8));

        Button btnTutup = new Button(this);
        btnTutup.setText("Tutup Pemutar");
        btnTutup.setBackgroundColor(Color.parseColor("#E0E0E0"));
        btnTutup.setTextColor(Color.BLACK);
        customFooter.addView(btnTutup);
        builder.setView(customFooter);

        activeDialog = builder.create();
        activeDialog.show();

        final Button btnPlayPause = activeDialog.getButton(AlertDialog.BUTTON_POSITIVE);
        final Button btnPrev = activeDialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        final Button btnNext = activeDialog.getButton(AlertDialog.BUTTON_NEGATIVE);

        // Mulai Streaming Audio Surah
        putarStreamingAudio(streamUrl, false, new Runnable() {
            @Override
            public void run() {
                isPlayingMurotal = true;
                btnPlayPause.setText("Jeda");
                if (activeDialog != null && activeDialog.isShowing()) {
                    activeDialog.setMessage("Sedang memutar: " + surah.nama + "\nStatus: Aktif");
                }
            }
        });

        // Aksi Tombol Putar / Jeda
        btnPlayPause.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mediaPlayer != null) {
                    if (isPlayingMurotal) {
                        mediaPlayer.pause();
                        isPlayingMurotal = false;
                        btnPlayPause.setText("Putar");
                        activeDialog.setMessage("Dijeda: " + surah.nama);
                    } else {
                        mediaPlayer.start();
                        isPlayingMurotal = true;
                        btnPlayPause.setText("Jeda");
                        activeDialog.setMessage("Sedang memutar: " + surah.nama + "\nStatus: Aktif");
                    }
                }
            }
        });

        // Aksi Tombol Sebelumnya
        btnPrev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (currentSurahIndex > 0) {
                    currentSurahIndex--;
                    bukaDialogPemutarMurotal();
                } else {
                    Toast.makeText(MainActivity.this, "Ini adalah surah pertama dalam daftar", Toast.LENGTH_SHORT).show();
                }
            }
        });

        // Aksi Tombol Berikutnya
        btnNext.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (currentSurahIndex < daftarSurah.size() - 1) {
                    currentSurahIndex++;
                    bukaDialogPemutarMurotal();
                } else {
                    Toast.makeText(MainActivity.this, "Ini adalah surah terakhir dalam daftar", Toast.LENGTH_SHORT).show();
                }
            }
        });

        // Aksi Tutup Dialog Pemutar
        btnTutup.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                hentikanAudio();
                activeDialog.dismiss();
            }
        });
    }

    // =========================================================================
    // 3. HALAMAN MODE HAFALAN (PILIH SURAH -> PILIH AYAT -> LOOPING TERUS)
    // =========================================================================
    private void tampilkanMenuHafalanPilihSurah() {
        hentikanAudio();
        rootLayout.removeAllViews();
        rootLayout.setGravity(Gravity.TOP);

        rootLayout.addView(buatHeaderHalaman("Mode Hafalan - Pilih Surah", "Pilih surah yang ingin dihafalkan per ayat"));

        ScrollView scrollView = new ScrollView(this);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f);
        scrollView.setLayoutParams(scrollParams);

        LinearLayout listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);

        for (final Surah surah : daftarSurah) {
            Button btnSurah = buatTombolDaftar(surah.nama);
            btnSurah.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    tampilkanMenuHafalanPilihAyat(surah);
                }
            });
            listContainer.addView(btnSurah);
        }

        scrollView.addView(listContainer);
        rootLayout.addView(scrollView);

        // Tombol Kembali ke Menu Utama
        rootLayout.addView(buatTombolKembaliMenuUtama());
    }

    private void tampilkanMenuHafalanPilihAyat(final Surah surah) {
        hentikanAudio();
        rootLayout.removeAllViews();
        rootLayout.setGravity(Gravity.TOP);

        rootLayout.addView(buatHeaderHalaman(
                "Hafalan: " + surah.nama,
                "Ketuk ayat untuk memutar berulang-ulang tanpa henti"
        ));

        ScrollView scrollView = new ScrollView(this);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f);
        scrollView.setLayoutParams(scrollParams);

        LinearLayout listAyatContainer = new LinearLayout(this);
        listAyatContainer.setOrientation(LinearLayout.VERTICAL);

        // Generate tombol untuk setiap ayat di dalam surah tersebut
        for (int ayat = 1; ayat <= surah.jumlahAyat; ayat++) {
            final int nomorAyat = ayat;
            Button btnAyat = buatTombolDaftar("Ayat ke-" + nomorAyat + "  (Ulang Terus)");
            btnAyat.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    bukaDialogHafalanLoopAyat(surah, nomorAyat);
                }
            });
            listAyatContainer.addView(btnAyat);
        }

        scrollView.addView(listAyatContainer);
        rootLayout.addView(scrollView);

        // Tombol Kembali ke Daftar Surah Hafalan
        Button btnKembaliSurah = new Button(this);
        btnKembaliSurah.setText("Pilih Surah Lain");
        btnKembaliSurah.setBackgroundColor(Color.parseColor("#00796B"));
        btnKembaliSurah
