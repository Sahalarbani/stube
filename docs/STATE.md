# STATE STube

- Bagian 1: fondasi + extractor + beranda/pencarian + player expanded.
- Bagian 2: miniplayer + background service + updater + rilis v0.1.0.
- Pelajaran SVIP: audit pola/API sebelum push, nama asset dinamis dari
  tag, kegagalan update dicatat ke logcat (STubeUpdate), delay ekstraksi
  dicatat (STubeExtract) dan ditampilkan di player.
- Bagian 1 CI 51247128641 success (commit a3d4748), hijau percobaan pertama.
- v0.1.1 CI merah pertama: Icons.Filled.Pause/Fullscreen tidak ada di
  material-icons-core (hanya extended). Diganti vector drawable sendiri;
  pola: jangan asumsi ikon core, periksa sebelum ganti dependensi ikon.
- v0.2.0 (2026-12-23): rombak UI desain B "glass modern" pilihan user
  (fake glass translucent+border+gradasi, tanpa realtime blur demi
  Helio G35). Token terpusat di Theme.kt (0 hardcoded dp/sp di luar
  token). Kartu kaca inset, search pill kaca, chips kategori
  (pencarian cepat), avatar channel asli dari extractor + fallback
  inisial, miniplayer pill melayang + progress tipis, player radius
  membulat + pill aksi (Kualitas/Background/Bagikan/Miniplayer) +
  daftar Berikutnya dari daftar saat ini.
- Akar cacat seek/durasi 0:00/0:00: exo.duration live =
  C.TIME_UNSET, dulu di-coerceAtLeast(0) lalu ditampilkan 0:00.
  Sekarang knownDurationMs() + isLive (extractor StreamType +
  player.isCurrentMediaItemLive) -> badge LIVE, slider hanya bila
  durasi diketahui, scrub lokal seek sekali saat jari dilepas.
- Asset rilis tetap STube-v<versi>.apk (updater prefix "STube-"),
  jangan diganti.
- v0.2.1 (2026-12-23): ikon launcher diganti memakai GAMBAR LOGO
  MILIK USER apa adanya (master design/logo-user-master-1024.png,
  crop border hitam luar saja, isi tidak diubah — jangan redesain,
  jangan buang teks STube, jangan gambar ulang versi sendiri).
  Legacy semua density downscale dari master, round = mask lingkaran,
  adaptive foreground PNG tile diskala 72% di tengah canvas 108dp
  (teks + swoosh utuh di mask circle/squircle, terverifikasi contact
  sheet), background hitam pekat, monochrome siluet threshold dari
  master (negative space slot glyph terjaga).
