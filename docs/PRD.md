# PRD STube (prototipe)

Alasan: navigasi SVIP Gecko terasa tidak bebas, tidak seperti YouTube
native. Syarat inti: kembali saat video jalan menyusut jadi miniplayer,
bebas jelajah, tap miniplayer membesar, geser/tutup berhenti.
Janji tetap: tanpa iklan, background + layar mati, sat-set (delay
ekstraksi diukur dan ditampilkan jujur), logo B, Android 10+, tanpa
menu ribet, update diam-diam popup hanya bila ada versi baru, terdaftar
sebagai media player Android.
Scope: beranda/trending + pencarian, player native gesture seek +
kualitas nyata di atas 360p, miniplayer, background, MediaSession.
Bukan scope: login akun Google (extractor umumnya tanpa login).

Pembaruan 2026-12-23: login YouTube opsional via WebView hanya
untuk Saran/Profil akun (terbukti login), tanpa login tetap jalan
penuh. Beranda personal dari database lokal perilaku (sumber
kebenaran, offline); tab Riwayat = riwayat lokal native STube
(v0.7.1), bukan history akun YouTube.

## Wishlist (ditunda, jangan dikerjakan tanpa perintah user)
- Firebase sync async antar HP (history + selera + posisi).
  Ditunda user 2026-12-23 agar perubahan code tidak kompleks.
  Persiapan: docs/FIREBASE-SYNC.md, firebase/database.rules.json,
  SyncMerge.kt. Belum ada project Firebase STube.

Pembaruan 2026-12-23 (v0.9.0): Berikutnya = antrean campuran
satu ranker (related + personal lokal + trending cache), chip
Nyambung/Campuran/Untukmu persisten, daftar tampil pendek
bersih + reserve autoplay, varian lagu sekarang dijauhi dari
5 pertama (maks 1), Tidak tertarik tidak pernah muncul lagi.

Pembaruan 2026-12-26 (v0.20.0): arsitektur UI standar skill
android-compose-builder. MainActivity hanya activity +
navigasi/render tipis; state+logika di STubeHolder; layar
terpisah Feed/Search/History/Player/Comments/Channel/
Playlist/Dialog/Opening/Error; root tidak collect
PlayerUiState penuh. Fitur existing dipertahankan.
