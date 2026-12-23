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
