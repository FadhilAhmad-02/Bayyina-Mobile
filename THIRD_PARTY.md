# Sumber dan komponen

- Model ekspresi (`model.json`, shard bobot, dan label) berasal dari project Bayyina pengguna. Preprocessing mengikuti implementasi project asal. Hasil model merupakan perkiraan ekspresi, bukan diagnosis perasaan.
- TensorFlow.js 4.22.0, Apache-2.0. Header lisensi tetap ada dalam distribusi di assets. Sumber: https://github.com/tensorflow/tfjs.
- Gradle Wrapper 8.11.1, Apache-2.0: https://github.com/gradle/gradle/tree/v8.11.1.
- Kotlin Android plugin 2.1.20 dan Android Gradle Plugin 8.9.2 diunduh melalui Gradle; JDK dan Android SDK tidak disertakan.
- Hadis berasal dari gadingnst/hadith-api, commit `8e15b4f9e7585822426a0d470e8dfec27e2a1707`, lisensi MIT. Salinan lisensi ada di `app/src/main/assets/content/HADITH-LICENSE.txt`. Sumber: https://github.com/gadingnst/hadith-api.
- Al-Qur’an dan terjemahan Indonesia menggunakan data AlQuran Cloud yang telah disertakan pada versi sebelumnya, diunduh 18 November 2026, edisi `ar.alafasy` dan `id.indonesian`. Rujukan: https://alquran.cloud/api dan https://alquran.cloud/terms-and-conditions. Audio tidak dibundel, melainkan diputar dari URL HTTPS penyedia.
- Metadata dan checksum arsip sumber sebelum konversi SQLite ada dalam `app/src/main/assets/content/source-manifest.json`. Metadata tersebut mendeskripsikan arsip sumber, bukan checksum file SQLite hasil konversi.
- Jadwal salat diambil langsung dari https://api.aladhan.com/v1/timingsByCity dengan negara Indonesia dan metode 20 (Kementerian Agama RI). Dokumentasi: https://aladhan.com/prayer-times-api.

Teks bacaan menggunakan dataset asli; tidak diganti dengan teks contoh atau hasil generatif. Periksa ketentuan sumber sebelum mendistribusikan aplikasi secara komersial.

## Sumber cadangan audio (1.4.0)

EveryAyah: https://everyayah.com/ — audio per ayat Mishary Rashid Alafasy, direktori `Alafasy_128kbps`. Dipakai sebagai sumber cadangan untuk ayat yang sama ketika unduhan CDN utama gagal. Berkas diunduh saat diminta pengguna dan disimpan sementara pada cache, tidak disertakan dalam APK.

## Pustaka Android (2.0.0)

- AndroidX (AppCompat, Core, Activity, Fragment, Lifecycle, RecyclerView, ConstraintLayout, Room), Apache-2.0: https://developer.android.com/jetpack/androidx
- Material Components for Android 1.12.0, Apache-2.0: https://github.com/material-components/material-components-android
- Firebase Authentication (Firebase BoM 33.7.0): https://firebase.google.com/docs/auth — tunduk pada Ketentuan Layanan Firebase.
- Ikon antarmuka mengikuti Material Icons (Apache-2.0): https://fonts.google.com/icons
