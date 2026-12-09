# Pemeriksaan Bayyina 1.5.0

52 tes otomatis lulus; lint tanpa error. Build debug dan audioPreview berhasil.

Diuji: surah utuh tersimpan satu kali pada playlist, akses profil, ikon ayat berubah menjadi jeda/putar, pemutaran rentang, dan jadwal Lhokseumawe otomatis diminta saat halaman dibuka. Kuis tidak diubah.

Permintaan langsung jadwal tanggal 2 Desember 2026 menghasilkan HTTP 200, zona Asia/Jakarta, dengan enam waktu tersedia. Aplikasi menentukan tanggal berdasarkan WIB pada perangkat; internet tetap diperlukan.

Model.json, dua shard bobot, dan model_labels.json sama persis dengan Bayyina-main.zip web asal. Resize 96x96, pembagian 255, transpose kanal, serta keluaran Identity:0 cocok. Website yang sedang dipublikasikan belum dapat dibandingkan; repo GitHub asal memberikan 404. Hasil model tidak dijamin sama untuk foto/cahaya yang berbeda.

Belum diuji pada HP fisik pada revisi ini. APK uji memakai ID terpisah id.ac.unimal.bayyina.preview15 karena kunci build sebelumnya tidak tersedia; data aplikasi lama tidak dipindahkan/dihapus. Project utama tetap id.ac.unimal.bayyina.
