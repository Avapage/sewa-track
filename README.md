<div align="center">

# 📦 SewaTrack

**Aplikasi Android universal untuk mencatat usaha persewaan barang.**
Inventory satuan dan paket, jadwal, customer, pembayaran, jaminan, reminder push, laporan keuangan, sinkron multi HP, dan update dalam aplikasi.

[![Build](https://github.com/Avapage/sewa-track/actions/workflows/build.yml/badge.svg)](https://github.com/Avapage/sewa-track/actions/workflows/build.yml)
[![Release](https://github.com/Avapage/sewa-track/actions/workflows/release.yml/badge.svg)](https://github.com/Avapage/sewa-track/actions/workflows/release.yml)
[![Latest release](https://img.shields.io/github/v/release/Avapage/sewa-track?label=latest&color=0E5B45)](https://github.com/Avapage/sewa-track/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/Avapage/sewa-track/total?color=B96A00)](https://github.com/Avapage/sewa-track/releases)
[![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)](#cara-install)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)](#teknologi)
[![License](https://img.shields.io/github/license/Avapage/sewa-track?color=1D4E89)](LICENSE)
[![Stars](https://img.shields.io/github/stars/Avapage/sewa-track?style=social)](https://github.com/Avapage/sewa-track/stargazers)

</div>

SewaTrack bersifat universal: nama usaha diisi sendiri saat pertama kali aplikasi dibuka, jadi aplikasi yang sama bisa dipakai usaha persewaan apa pun. Harga sewa dihitung per hari, data utama tersimpan lokal dan tetap bisa dipakai offline.

## ✨ Fitur

- **Hari Ini:** ringkasan operasional, barang keluar, barang kembali, yang telat, stok kritis, dan sisa pembayaran.
- **Jadwal:** kalender bulanan dengan penanda agenda, sisa stok satuan per tanggal, dan berapa paket yang masih bisa dibentuk.
- **Barang satuan dan paket:** paket adalah bundel komponen satuan. Menyewa paket memblokir komponennya, menyewa komponen bisa membuat paket tidak bisa dibentuk. Semua logic saling berkesinambungan di booking, kalender stok, stok kritis, tambah hari, dan pengembalian sebagian.
- **Keterangan kekurangan:** kalau paket sisa 0, aplikasi menyebut komponen apa saja yang kurang, butuh berapa, sisa berapa, kurang berapa.
- **Tambah tetap dengan peringatan:** stok tidak cukup tidak lagi mengunci simpan. Ada tombol "Tetap simpan" dengan dialog peringatan, dan transaksi yang stoknya kurang ditandai merah di daftar dan detail sampai stoknya cukup lagi.
- **Sewa lengkap:** banyak barang per transaksi, metode diantar, COD, atau ambil sendiri, ongkos, diskon, DP sudah dibayarkan, sisa otomatis, jaminan KTP, SIM, KTM, Deposit, atau lainnya. Deposit adalah uang titipan, tidak dihitung pemasukan.
- **Tambah hari:** perpanjang sewa dengan hitungan biaya tambahan, total baru, dan cek bentrok stok di tanggal tambahan.
- **Pengembalian sebagian:** qty kembali dicatat per barang, denda telat dan biaya rusak atau hilang bisa dicatat.
- **Owner dan Karyawan:** peran per HP dengan otorisasi berbeda. Owner bisa semua, termasuk laporan keuangan, harga barang, hapus data, backup, dan pengaturan usaha. Karyawan bisa operasional sewa, pembayaran, tambah hari, dan pengembalian, tanpa laporan. Gabung usaha sebagai Owner wajib PIN owner yang benar, PIN di-hash PBKDF2 dengan salt, 5 kali salah terkunci 5 menit, sesi owner terkunci lagi setelah 30 menit, dan kunci sinkron bisa diganti untuk memutus HP lama.
- **Struktur perusahaan:** daftar owner dan karyawan tersinkron antar HP, lengkap dengan jabatan, nomor, status aktif, dan terakhir aktif. Owner bisa mengubah peran dan jabatan atau menonaktifkan akses anggota.
- **Akun dan sign in:** Pengaturan menampilkan nama akun, peran, sign in with kode usaha atau mode offline lokal, dan sinkron terakhir.
- **Notifikasi push:** reminder H-1 jam 19.00, pagi hari H, hari kembali, dan telat, dengan tombol tes notifikasi dan status izin di Pengaturan.
- **Pengeluaran:** tab khusus mencatat biaya operasional per kategori, terpisah dari alur sewa, tersinkron antar HP, dan otomatis mengurangi laba bersih di laporan. Karyawan bisa mencatat, Owner bisa edit dan hapus.
- **Laporan keuangan:** ringkasan sederhana di aplikasi, pembagian uang ongkos perusahaan dan driver yang bisa diatur persennya, tabel per metode yang align, timestamp, preview PDF sebelum kirim, export Excel (Ringkasan, Transaksi, Pengeluaran) atau PDF. PDF-nya formal portrait, hitam putih, Times New Roman 12, tabel rincian gaya Word yang tidak tumpang tindih.
- **Sinkron terus:** perubahan terkirim sekitar 2 detik setelah edit, saat aplikasi dibuka, tiap menit saat terbuka, dan berkala di background. Update aplikasi juga dari dalam aplikasi, tanpa uninstall.
- **Motion:** transisi layar searah navigasi, kartu dan tombol dengan press feedback, daftar yang bergerak halus saat berubah, angka statistik yang berganti dengan animasi, dan panel customer yang membuka dengan expand.

## 📱 Cara install

1. Unduh APK dari [rilis terbaru](https://github.com/Avapage/sewa-track/releases/latest).
2. Buka file APK di HP Android 10 atau lebih baru. Izinkan install dari sumber ini kalau Android meminta.
3. Buka SewaTrack, isi nama usaha dan nama kamu, pilih peran Owner atau Karyawan, lalu buat kode usaha, gabung HP lain, atau offline dulu.

Update berikutnya datang lewat banner di dalam aplikasi. Install di atas versi lama, data dan kode usaha tetap utuh.

## 🔄 Sinkronisasi multi HP

1. Di HP owner, buat kode usaha. Aplikasi membuat kode usaha dan kunci sinkron rahasia sebagai satu teks yang bisa disalin.
2. Di HP lain, gabung memakai kode itu dan pilih peran Karyawan atau Owner.
3. Perubahan digabung per data berdasarkan waktu update terakhir, termasuk penghapusan, jadi tidak ada satu HP yang menimpa seluruh data HP lain.

Kode gabung adalah kunci akses data usaha. Jangan dibagikan ke orang di luar usaha.

## 🛠️ Teknologi

| Bagian | Teknologi |
| --- | --- |
| Aplikasi | Kotlin, Jetpack Compose, Material 3 |
| Data lokal | JSON di penyimpanan internal, offline-first |
| Sinkron dan update | Cloudflare Worker, D1, KV |
| Reminder | AlarmManager dan notifikasi Android |
| Export | Excel dua sheet dan PDF formal, dibuat di HP |
| CI dan rilis | GitHub Actions, APK bertanda tangan rilis |

## 🧪 Build dari source

Syarat: JDK 17 dan Android SDK platform 36.

```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

Penandatanganan rilis dibaca dari environment variable `SEWATRACK_KEYSTORE_PATH`, `SEWATRACK_KEYSTORE_PASSWORD`, `SEWATRACK_KEY_ALIAS`, dan `SEWATRACK_KEY_PASSWORD`. Tanpa itu, APK ditandatangani kunci debug untuk pengujian.

## 🔐 Privasi

Data utama tersimpan lokal di HP. Salinan sinkron tersimpan di server sinkronisasi dan hanya bisa diakses memakai kode usaha plus kunci sinkron rahasia. PIN owner hanya disimpan sebagai hash. Tidak ada akun pengguna dan tidak ada data yang dikirim ke pihak lain di luar server sinkronisasi itu.

## 📄 Lisensi

[MIT](LICENSE)
