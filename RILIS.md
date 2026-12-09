# Panduan rilis: signed APK + GitHub Releases

## 1. Buat keystore (sekali saja)

1. Android Studio → **Build → Generate Signed App Bundle / APK** → pilih **APK** → **Next**.
2. Klik **Create new…**:
   - Key store path: simpan di folder proyek dengan nama `bayyina-release.jks`
   - Isi password keystore, alias `bayyina`, password key, dan nama Anda di bagian *Certificate*
3. Klik **OK**, lalu **Cancel** (kita build lewat Gradle agar konsisten).

> Simpan file `.jks` dan password di tempat aman. Kehilangan keystore berarti tidak bisa memperbarui APK yang sudah terpasang. File `.jks` dan `keystore.properties` sudah masuk `.gitignore`, jadi tidak ikut ke GitHub.

## 2. Isi `keystore.properties`

Salin `keystore.properties.example` menjadi `keystore.properties`, lalu isi password yang tadi dibuat.

## 3. Build signed APK

```powershell
.\gradlew.bat assembleRelease
```

Hasil: `app\build\outputs\apk\release\app-release.apk`. Ganti namanya menjadi `Bayyina-2.0.0.apk`.

Cek tanda tangan (opsional, dari folder Android SDK `build-tools`):

```powershell
apksigner verify --print-certs Bayyina-2.0.0.apk
```

Bagian *Signer #1 certificate DN* harus berisi nama Anda, bukan `Android Debug`.

## 4. Unggah ke GitHub Releases

1. Push kode ke `github.com/ahmadfadhil/bayyina-mobile`.
2. Di halaman repo: **Releases → Draft a new release**.
3. Tag: `v2.0.0`, judul: `Bayyina 2.0.0`.
4. Lampirkan `Bayyina-2.0.0.apk`, lalu **Publish release**.
5. Link unduhan: `https://github.com/ahmadfadhil/bayyina-mobile/releases/latest`

## 5. Uji di HP lain

1. Buka link di HP, unduh APK, izinkan *Install unknown apps* untuk browser/file manager.
2. Pasang, buka, daftar akun, lalu coba alur demo di bawah.

## Alur demo (3–5 menit)

1. Registrasi → masuk otomatis → tutup & buka lagi aplikasi (sesi tersimpan).
2. Tab **Al-Qur’an**: cari “kahf” → buka surah → putar audio ayat → putar layar (audio tetap berjalan) → tandai bookmark.
3. Tab **Koleksi**: **Playlist baru** (coba simpan kosong untuk menunjukkan validasi) → isi → tambahkan ayat dari halaman surah → filter kategori & urutkan → buka detail → **Ubah** → **Hapus** (dialog konfirmasi).
4. **Jadwal salat**: aktifkan pengingat → dialog izin notifikasi → **Coba notifikasi**. Tolak izin di HP lain untuk menunjukkan aplikasi tetap berjalan.
5. **Ruang refleksi**: Kamera (izin runtime) → hasil ekspresi → rekomendasi ayat.
6. Matikan internet → buka jadwal salat (pesan error + data offline terakhir).
7. Tab **Akun**: ubah tema ke Gelap → keluar.
