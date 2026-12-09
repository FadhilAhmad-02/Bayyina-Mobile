# Bayyina Mobile

Versi 1.5.0 berjalan langsung di Android. Tidak perlu PHP, Laravel, Laragon, atau server laptop. Tampilan dan navigasi tetap seperti versi sebelumnya.

## Cara menjalankan di Android Studio

1. Ekstrak ZIP ke folder baru, misalnya `D:\Bayyina-Standalone`. Jangan menimpa folder project lama.
2. Buka Android Studio, pilih **Open**, lalu pilih folder yang berisi `settings.gradle.kts`. Jangan memilih folder `app` saja.
3. Tunggu Gradle Sync selesai. Koneksi internet dibutuhkan untuk mengunduh SDK dan dependensi saat pertama kali menyiapkan project.
4. Gunakan Gradle JDK 17 pada **Settings > Build, Execution, Deployment > Build Tools > Gradle**. Project memakai Android SDK 35; pasang jika diminta Android Studio.
5. Pilih emulator atau sambungkan HP dengan USB debugging aktif, lalu tekan **Run**.

Aplikasi mendukung Android 8.0 ke atas. Tidak ada alamat API yang perlu diisi dan tidak ada perintah `php artisan serve` yang perlu dijalankan.

Untuk build lewat PowerShell dari folder project:

```powershell
.\gradlew.bat assembleDebug
```

APK hasil build ada di `app\build\outputs\apk\debug\app-debug.apk`. Android SDK dan JDK harus sudah terpasang; Android Studio biasanya menyiapkan `local.properties` secara otomatis.

## Memasang APK tanpa Android Studio

Pasang file `Bayyina-1.5.0-Uji.apk` pada HP. APK unduhan ini memakai nama **Bayyina 1.5** dan ID `id.ac.unimal.bayyina.preview15`, sehingga dapat dipasang berdampingan dengan Bayyina lama. Buat profil lokal untuk mencoba audio; akun dan koleksi aplikasi lama tetap berada pada aplikasi lama. Izinkan pemasangan dari aplikasi pengelola file bila Android memintanya. APK ini merupakan build debug untuk uji coba/tugas akhir, bukan paket rilis Play Store.

Untuk memperbarui Bayyina utama dan mempertahankan akun/koleksi, buka project ini di Android Studio, gunakan varian **debug** dan kunci penandatanganan yang sama dengan instalasi sebelumnya, lalu Run. APK uji terpisah dibuat karena tanda tangan build unduhan kali ini berbeda dari APK 1.3.0. Jangan menghapus aplikasi utama hanya untuk mengatasi konflik tanda tangan. Varian **audioPreview** menghasilkan APK uji terpisah; varian **debug/release** tetap memakai ID aplikasi utama.

## Akun dan penggunaan

Al-Qur’an langsung terbuka tanpa login. Tekan tombol audio untuk masuk atau membuat profil lokal. Isi nama, email, dan password minimal 8 karakter. Email hanya menjadi identitas profil di HP ini; tidak ada verifikasi email atau pemulihan password melalui email.

Profil baru ini terpisah dari akun Bayyina versi web. Akun, bookmark, playlist, foto, dan poin dari server lama tidak otomatis dipindahkan. Beberapa profil dapat dibuat pada satu HP, masing-masing memiliki koleksi sendiri.

| Fitur | Koneksi internet |
| --- | --- |
| Membaca 114 surah, 6.236 ayat, dan terjemahan Indonesia | Tidak diperlukan |
| Membaca 9 kitab hadis, total 38.102 hadis | Tidak diperlukan |
| Daftar/masuk profil lokal, edit nama dan foto | Tidak diperlukan |
| Bookmark, playlist, riwayat bacaan, dan kuis | Tidak diperlukan |
| Analisis ekspresi dan rekomendasi bacaan | Tidak diperlukan |
| Mendengarkan audio Al-Qur’an | Diperlukan, setelah masuk |
| Jadwal salat berdasarkan kota | Diperlukan |

Audio diambil langsung dari AlQuran Cloud/CDN, dengan EveryAyah sebagai sumber cadangan untuk qari yang sama (Mishary Rashid Alafasy), dan jadwal salat dari AlAdhan. Saat tidak ada internet, bacaan dan fitur lokal tetap dapat digunakan. Pembatasan audio diterapkan oleh aplikasi pada profil lokal; ini bukan layanan autentikasi online.

Pada pembukaan pertama, aplikasi menyiapkan database bacaan. Tunggu sampai daftar surah muncul. Database bacaan yang telah dibuka berukuran sekitar 92 MiB, terutama karena seluruh teks hadis ikut disertakan. Profil dan koleksi jauh lebih kecil; playlist menyimpan referensi bacaan, bukan menyalin seluruh kitab. Audio disiapkan per ayat pada cache sementara maksimal sekitar 32 MiB; ini bukan fitur unduh surah untuk penggunaan offline. Android dapat menghapus cache tersebut.

Data lokal tidak tersinkron ke HP lain dan pencadangan otomatis dimatikan. Data profil serta koleksi akan hilang bila penyimpanan aplikasi dihapus atau aplikasi dicopot. Simpan password profil karena belum ada fitur reset password. Mengganti HP tidak memindahkan profil secara otomatis.

## Memutar audio Al-Qur’an

1. Masuk atau daftar profil lokal, lalu pastikan internet aktif.
2. Buka surah dan tekan **Putar surah penuh** untuk mendengarkan dari ayat pertama hingga ayat terakhir, berurutan. Aplikasi berhenti pada akhir surah tersebut.
3. Untuk pilihan lain, tekan **Pilih surah & ayat**, atau **Putar audio · pilih surah & ayat** dari daftar surah.
4. Pilih surah, kemudian mode **Surah penuh**, **Rentang ayat**, atau **Satu ayat**. Pada mode rentang, pilih ayat awal dan akhir. Misalnya Al-Baqarah ayat 255–257, atau ayat 255–286 untuk melanjutkan sampai akhir surah.
5. Tekan **Putar pilihan**. Panel di bawah menampilkan ayat yang sedang disiapkan/diputar, urutan dalam pilihan, serta **Sebelum**, **Jeda/Lanjut**, **Berikut**, dan **Stop**. Saat gagal, gunakan **Coba lagi**.

Tombol putar di samping masing-masing ayat tetap memutar satu ayat saja. Ayat yang gagal diunduh tidak dilewati otomatis. Pembacaan Al-Qur’an tetap bebas login.

Naikkan **volume media** dengan tombol volume HP saat aplikasi terbuka. Jika indikator sudah “Memutar” tetapi belum terdengar, periksa apakah keluaran suara menuju headset atau Bluetooth. Aplikasi tidak menaikkan volume HP secara paksa.

Layar tetap menyala selama pemutaran. Ketika aplikasi ditinggalkan atau layar dikunci, audio dijeda; buka kembali dan tekan **Lanjut**. Berpindah halaman aplikasi menghentikan antrean. Versi ini belum menyediakan pemutaran latar belakang/layar terkunci atau sambungan ayat yang tanpa jeda.

## Isi project

- `app/src/main/java/id/ac/unimal/bayyina/MainActivity.kt`: layar dan navigasi.
- `ApiClient.kt`: penghubung layar dengan database lokal dan pengambilan jadwal salat.
- `QuranAudioPlayer.kt`: antrean ayat, jeda/lanjut, audio focus, dan pembatalan pemutaran.
- `AudioFileStore.kt`: unduhan HTTPS, sumber cadangan, validasi MP3, dan cache terbatas.
- `EmotionEngine.kt`: analisis ekspresi di perangkat.
- `app/src/main/assets/content/content.sqlite.bin`: Al-Qur’an dan hadis bawaan.
- `app/src/main/assets`: model ekspresi dan TensorFlow.js.
- `app/src/test`: pengujian bacaan, profil, koleksi, kuis, dan navigasi.

Nama `ApiClient` dipertahankan agar layar lama tetap kompatibel. Class ini tidak lagi menghubungi API Laravel. Profil disimpan dalam SQLite privat aplikasi, dengan password berupa hash PBKDF2 dan salt acak.

Untuk menjalankan pengujian:

```powershell
.\gradlew.bat testDebugUnitTest lintDebug
```

## Jika mengalami kendala

- **Directory does not contain a Gradle build:** buka folder yang berisi `settings.gradle.kts`.
- **Audio gagal dimuat:** pastikan sudah masuk dan internet aktif, lalu tekan Coba lagi. Sumber cadangan dicoba otomatis jika unduhan utama gagal. Jika tertulis Memutar tetapi senyap, naikkan volume media dan periksa headset/Bluetooth.
- **Jadwal tidak muncul:** periksa internet dan penulisan nama kota. Gunakan nama kota di Indonesia.
- **Akun lama tidak bisa masuk:** buat profil lokal baru. Versi ini tidak menghubungi akun Laravel.
- **Data gagal disiapkan:** periksa sisa penyimpanan HP. Hindari menghapus data aplikasi jika ingin mempertahankan koleksi.

Sumber data dan lisensi dicatat dalam `THIRD_PARTY.md`.

## Pembaruan 1.5.0

- Buka surah, tekan **Tambah surah ke playlist**, lalu pilih atau buat playlist. Pada halaman hadis, gunakan **Tambah hadis ke playlist**. Surah yang disimpan dapat dibuka kembali dari playlist; koleksi tetap milik profil aktif.
- Tombol ayat aktif berubah menjadi jeda saat diputar; tekan lagi untuk melanjutkan. Tombol surah penuh dan pilihan audio juga menampilkan status jeda/lanjut.
- Jadwal salat otomatis dimuat untuk Lhokseumawe dengan tanggal WIB, zona Asia/Jakarta, dan metode 20 AlAdhan. Internet diperlukan; tombol Perbarui jadwal tersedia untuk mencoba lagi.
- Model refleksi, dua berkas bobot, dan label identik dengan ZIP web asal Bayyina-main.zip. Resize 96×96, normalisasi /255, dan susunan kanal input mengikuti skrip web. Ini tidak membuktikan akurasi pada semua foto atau kesamaan dengan versi website yang mungkin sudah berubah.
- Kuis tidak diubah.

APK 1.5 bernama **Bayyina 1.5**, dipasang terpisah dari versi uji sebelumnya karena kunci penandatanganan sebelumnya tidak tersedia di sesi ini. Akun dan koleksi lama tidak dipindahkan otomatis. Untuk memperbarui aplikasi utama tanpa mengganti identitas, gunakan project di Android Studio dan kunci yang sama dengan instalasi sebelumnya. Jangan menghapus aplikasi lama yang masih menyimpan koleksi.
