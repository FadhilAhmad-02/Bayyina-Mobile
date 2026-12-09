# Bayyina Mobile

Aplikasi Android pendamping ibadah harian: membaca Al-Qur’an (114 surah, terjemahan Indonesia) dan 9 kitab hadits, mendengarkan murattal per ayat, menyusun **playlist bacaan** (hafalan, muraja’ah, kajian) dengan target tanggal, melihat jadwal salat beserta pengingatnya, kuis ayat, dan ruang refleksi berbasis foto.

Proyek UAS Mobile Programming — Ahmad Fadhil Herlambang (NIM 230170169).

## Pemenuhan fitur wajib

| No | Fitur wajib | Implementasi |
|---|---|---|
| 1 | Autentikasi | Firebase Authentication (email/password): registrasi, login, sesi tersimpan otomatis, logout dengan konfirmasi, pesan error yang jelas. `ui/auth`, `data/repository/AuthRepository.kt` |
| 2 | CRUD + penyimpanan persisten | Entitas utama **Playlist** (nama, deskripsi, kategori, target tanggal, dibuat, diubah) di **Room**. Create/Update: `PlaylistFormActivity`; Read: RecyclerView di tab Koleksi; Delete dengan dialog konfirmasi di `PlaylistDetailActivity`. Data per pengguna (UID Firebase). |
| 3 | Pencarian/filter | SearchView surah (nama, arti, nomor), SearchView playlist + filter kategori (Chip) + pengurutan (terbaru, nama, target). Pesan “tidak ditemukan”. |
| 4 | Detail & navigasi | BottomNavigationView 5 tab; detail surah, detail playlist, daftar hadits. Tombol back wajar; data dipegang ViewModel/SavedStateHandle sehingga tidak hilang saat layar diputar (audio tetap berjalan). |
| 5 | Integrasi perangkat/layanan | REST API AlAdhan (jadwal salat), notifikasi lokal terjadwal (pengingat salat), kamera & galeri, WebView (model TensorFlow.js), audio streaming. Izin **POST_NOTIFICATIONS** dan **CAMERA** diminta saat runtime; bila ditolak aplikasi tetap berjalan (jadwal tetap tampil, galeri tetap bisa dipakai). |
| 6 | UI/UX | Material Design 3, ConstraintLayout, satuan dp/sp, **mode gelap**, loading/empty/error state (`view_state.xml`), seluruh teks di `strings.xml`. |
| 7 | Validasi & stabilitas | Semua form tervalidasi (`util/Validators.kt`, diuji unit test). Kegagalan jaringan menampilkan pesan + tombol coba lagi; jadwal salat terakhir disimpan untuk mode offline. |
| 8 | Deployment | Konfigurasi signed release (`keystore.properties`), panduan di [RILIS.md](RILIS.md). |

Bonus: lebih dari satu integrasi, Room, dark mode, notifikasi terjadwal.

## Arsitektur (MVVM sederhana)

```
ui/            Activity & Fragment (View) + ViewModel per layar
  auth/        Login, Register
  main/        MainActivity (BottomNavigationView)
  home/ quran/ hadith/ collection/ bookmark/ prayer/ reflection/ quiz/ profile/
data/
  content/     ContentRepository – Al-Qur’an & hadits dari SQLite bawaan (assets)
  local/       Room: Playlist, PlaylistItem, Bookmark, UserStats + DAO
  repository/  AuthRepository (Firebase), CollectionRepository (Room)
  prayer/      PrayerRepository (REST API), PrayerReminder (AlarmManager + notifikasi)
util/          UiState, Validators, ekstensi View
BayyinaApp.kt  Service locator sederhana (AppContainer)
```

Alur data: View → ViewModel (LiveData/Flow, coroutines) → Repository → Room / Firebase / REST API / SQLite.

### Struktur data (Room)

| Tabel | Kolom |
|---|---|
| `playlists` | id (PK), ownerUid, name, description, category, targetDate, createdAt, updatedAt |
| `playlist_items` | id (PK), playlistId (FK → playlists, cascade), type, reference, title, preview, createdAt |
| `bookmarks` | id (PK), ownerUid, surahNumber, surahName, arabicName, createdAt |
| `user_stats` | ownerUid (PK), points |

Akun pengguna dikelola Firebase Authentication; `ownerUid` adalah UID Firebase.

## Menjalankan di Android Studio

1. Buka folder yang berisi `settings.gradle.kts` (bukan folder `app`).
2. Gunakan Gradle JDK 17 (*Settings → Build, Execution, Deployment → Build Tools → Gradle*). Pasang Android SDK 35 bila diminta.
3. Tunggu Gradle Sync selesai (butuh internet pada sinkronisasi pertama), lalu **Run**.
4. Daftar akun baru di layar pertama. Firebase Authentication (Email/Password) sudah aktif di proyek `ahmad-fadhil-herlambang`.

Pembukaan pertama menyiapkan database bacaan (±92 MiB) — tunggu sampai daftar surah tampil.

## Pengujian

```powershell
.\gradlew.bat testDebugUnitTest
```

Unit test: validasi form, filter/pencarian, parsing jadwal salat, pengunduhan & pemutar audio.

## Catatan

- Audio murattal dan jadwal salat memerlukan internet; bacaan, playlist, bookmark, dan kuis berjalan offline.
- Pengingat salat memakai alarm tidak-eksak (tanpa izin alarm khusus), sehingga dapat terlambat beberapa menit saat HP dalam mode hemat daya.
- Sumber data dan lisensi: [THIRD_PARTY.md](THIRD_PARTY.md).
