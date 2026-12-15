# SewaTrack

Aplikasi Android untuk mencatat usaha persewaan barang. SewaTrack bersifat
universal: nama usaha diisi sendiri saat pertama kali aplikasi dibuka, jadi
aplikasi yang sama bisa dipakai usaha persewaan apa pun. Harga sewa dihitung
per hari.

Versi: 1.0.0
Syarat perangkat: Android 10 atau lebih baru.

## Fitur

- **Hari Ini:** ringkasan operasional hari ini, siapa yang harus diantar atau
  mengambil barang, siapa yang harus mengembalikan, siapa yang telat, dan
  berapa sisa pembayaran yang belum masuk.
- **Jadwal:** kalender bulanan dengan penanda kepadatan sewa, plus detail
  per tanggal untuk melihat barang yang keluar, kembali, dan sisa stok yang
  masih bisa disewa pada tanggal tersebut.
- **Barang:** inventaris dengan kategori, harga per hari, jumlah total,
  jumlah yang sedang perawatan atau rusak, dan catatan. Ketersediaan
  dihitung per tanggal, dan pemesanan yang melebihi stok ditolak dengan
  keterangan kekurangan qty per barang, jadi tidak ada double booking.
- **Sewa:** transaksi lengkap per customer, bisa berisi beberapa barang
  sekaligus dengan qty masing masing. Metode serah terima: diantar, COD,
  atau ambil sendiri, lengkap dengan ongkosnya. Ada diskon, denda telat,
  dan biaya kerusakan.
- **Pembayaran dan jaminan:** opsi DP dengan penanda "DP sudah dibayarkan",
  jumlah yang sudah dibayar, dan sisa yang otomatis terhitung. Pilihan
  jaminan: KTP, SIM, KTM, Deposit, atau lainnya, dengan catatan jaminan dan
  jumlah deposit. Deposit adalah uang titipan, tidak dihitung sebagai
  pemasukan.
- **Pengembalian sebagian:** qty yang sudah kembali dicatat per barang,
  status tetap berjalan sampai semua barang kembali, baru transaksi selesai.
  Transaksi yang melewati tanggal dan jam kembali otomatis terlihat telat.
- **Customer:** nama, nomor telepon atau WhatsApp, alamat, catatan, dan
  riwayat sewanya.
- **Pengingat:** notifikasi di HP untuk jadwal antar, ambil, dan kembali,
  plus tombol WhatsApp yang membuka chat ke nomor pemilik sendiri dengan
  teks pengingat sudah terisi, tinggal satu ketukan untuk mengirim.
  WhatsApp tidak bisa dikirim otomatis tanpa WhatsApp Business API, jadi
  pengiriman tetap lewat ketukan pemilik.
- **Laporan keuangan:** ringkasan pemasukan dari sewa, ongkos, denda, dan
  biaya kerusakan, plus sisa pembayaran yang belum lunas. Laporan bisa
  diekspor, pengguna memilih format Excel atau PDF. Pengeluaran tidak
  dicatat di aplikasi ini.
- **Offline:** semua data tersimpan di HP dan aplikasi tetap bisa dipakai
  tanpa internet.

## Sinkronisasi multi HP

Satu usaha bisa memakai beberapa HP dengan data yang sama:

1. Di HP pertama, isi nama usaha lalu buat ruang usaha. Aplikasi membuat
   kode usaha dan kunci sinkron rahasia, ditampilkan sebagai satu teks yang
   bisa disalin.
2. Di HP lain, masukkan kode usaha dan kunci sinkron tersebut untuk
   bergabung ke ruang usaha yang sama.
3. Perubahan dari tiap HP digabung per data berdasarkan waktu update
   terakhir, termasuk data yang dihapus, jadi tidak ada satu HP yang
   menimpa seluruh data HP lain.

Kode usaha dan kunci sinkron adalah kunci akses ke data usaha. Simpan baik
baik dan jangan dibagikan ke orang di luar usaha. Kalau kunci ini hilang
dan tidak ada HP yang masih terhubung, ruang usaha tidak bisa dibuka lagi
dari HP baru.

## Cara install APK

1. Buka halaman Releases di repo GitHub ini, lalu unduh file
   `SewaTrack-<versi>.apk` dari rilis terbaru. Repo ini private, jadi harus
   login dengan akun GitHub yang punya akses.
2. Buka file APK di HP. Kalau Android meminta izin install dari sumber ini,
   izinkan untuk aplikasi yang dipakai membuka file tersebut.
3. Install, lalu buka SewaTrack dan isi nama usaha serta nomor WhatsApp
   pemilik.

Update berikutnya cukup install APK rilis yang lebih baru di atas yang
lama, data tidak hilang, selama APK ditandatangani kunci rilis yang sama.

## Cara build dari source

Syarat: JDK 17 dan Android SDK dengan platform Android 36.

```bash
./gradlew :app:assembleRelease
```

APK hasil build ada di `app/build/outputs/apk/release/`.

Penandatanganan rilis dibaca dari environment variable berikut:

| Variable | Isi |
| --- | --- |
| `SEWATRACK_KEYSTORE_PATH` | Path file keystore rilis |
| `SEWATRACK_KEYSTORE_PASSWORD` | Password keystore |
| `SEWATRACK_KEY_ALIAS` | Alias kunci di dalam keystore |
| `SEWATRACK_KEY_PASSWORD` | Password kunci |

Kalau variable tersebut tidak diisi, build tetap jalan dan APK
ditandatangani kunci debug. APK debug hanya untuk pengujian, jangan
dibagikan sebagai rilis, karena tidak bisa mengupdate install dari APK
rilis dan sebaliknya.

Di GitHub Actions, keystore disimpan sebagai secret repo bernama
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, dan `KEY_PASSWORD`.
Workflow `build.yml` membangun APK pada push ke `main`, pull request, dan
menjalankan manual, lalu mengunggahnya sebagai artifact `SewaTrack-apk`.
Workflow `release.yml` berjalan saat tag versi seperti `v1.0.0` dipush,
membangun APK bertanda tangan rilis, dan menerbitkannya sebagai GitHub
Release.

## Privasi data

Data utama tersimpan lokal di penyimpanan internal HP. Untuk sinkronisasi
multi HP, salinan data usaha disimpan di server sinkronisasi (Cloudflare
Worker dengan database D1) dan hanya bisa diakses memakai kode usaha plus
kunci sinkron rahasia milik usaha tersebut. Tidak ada akun pengguna dan
tidak ada data yang dikirim ke pihak lain di luar server sinkronisasi itu.
Menghapus aplikasi dari HP menghapus data lokal di HP tersebut, data di
ruang usaha tetap ada selama masih tersimpan di server sinkronisasi atau
di HP lain yang terhubung.
