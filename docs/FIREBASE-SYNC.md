# STube Firebase Sync — WISHLIST, DITUNDA (belum live)

> Status 2026-12-23: DITUNDA atas keputusan user ("yang firebase
> tunda dulu biar perubahan code gak komplek aja jadiin whitlist
> aja"). Jangan dikerjakan, jangan buat project Firebase, jangan
> tambah dependensi sampai user bilang gas. Dokumen + rules +
> SyncMerge.kt di repo adalah persiapan wishlist saja.

Keputusan user 2026-12-23: **lokal + Firebase**. Database lokal
(SQLite, `LocalDb.kt`) adalah sumber kebenaran: load cepat, offline
jalan, Beranda personal + riwayat + resume bekerja tanpa akun.
Firebase hanya lapisan sync async antar HP: history + sinyal selera
+ posisi terakhir. Sync tidak pernah memblokir UI/player; baris
berubah ditandai `dirty=1` di lokal dan diunggah di latar saat
jaringan + login sync tersedia.

## Status 2026-12-23 (v0.7.0)

- Bagian 1 (lokal) rilis dan jalan tanpa Firebase.
- Bagian 2 disiapkan di repo: skema (dokumen ini), Security Rules
  ketat per-uid (`firebase/database.rules.json`), logika merge +
  bentuk payload murni ter-unit-test (`SyncMerge.kt`).
- **Belum ada project Firebase STube / google-services.json**, jadi
  sync belum jalan dan belum diklaim jalan. Project Sboard TIDAK
  dipakai untuk data STube.
- `google-services.json` masuk `.gitignore` mengikuti pola Sboard
  (secret, tidak di-commit); CI nanti menerimanya sebagai secret
  seperti keystore.

## Skema RTDB

```
users/<uid>/watch/<videoId>   = WatchRecord.toSyncMap()
users/<uid>/search/<queryKey> = SearchRecord.toSyncMap()
```

- `<uid>` = Firebase Auth uid. Identitas sync yang direncanakan:
  Google Sign-In opsional (ini BUKAN login YouTube; login YouTube
  WebView untuk tab Saran tetap terpisah dan tidak dihapus).
- `<queryKey>` = base64url(query) karena RTDB melarang `. $ # [ ] /`
  di kunci (`syncQueryKey`).
- Rules: default tolak semua; hanya pemilik (`auth.uid == $uid`)
  boleh baca/tulis subtree-nya; validasi bentuk + batas panjang.
  Tidak ada rules terbuka, tidak ada baca data pengguna lain.

## Merge (sudah teruji unit)

Lihat `SyncMerge.kt`: total tonton/play/selesai/skip ambil terbesar
(anti hitung dobel), posisi + metadata dari `updatedAt` terbaru,
`dirty` hasil merge = masih ada beda terhadap remote.

## Yang dibutuhkan untuk menghidupkan (console, oleh parent + user)

1. Buat project Firebase baru khusus STube (Spark, tanpa kartu),
   mis. nama "STube Sync", akun Google user.
2. Tambahkan aplikasi Android `com.arbdevai.stube` (+ SHA-1 sertifikat
   rilis dari keystore `~/workspace/stube/signing/` untuk Google
   Sign-In), unduh `google-services.json`.
3. Aktifkan Authentication > Google. Aktifkan Realtime Database
   (region asia-southeast1, mulai locked mode), lalu publish rules
   dari `firebase/database.rules.json` persis.
4. Simpan `google-services.json` sebagai secret CI (base64) +
   salinan lokal di luar repo; jangan commit.
5. Baru setelah itu: tambah dependensi Firebase Auth + RTDB,
   UI login sync opsional (di Profil/pengaturan, bukan gerbang),
   mesin sync latar (unggah dirty, unduh + merge, antrean offline
   bawaan RTDB persistence), uji rules di emulator + dua HP.
