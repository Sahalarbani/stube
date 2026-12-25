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
- Arsitektur dikunci user 2026-12-23: HYBRID WEBVIEW (login opsional,
  hanya saran personal + history; tanpa login tetap jalan penuh).
  Tanpa Gecko/Firebase/token kode. Lapisan feed terpisah di
  WebFeed.kt agar kelak bisa diganti tanpa menyentuh player.
- v0.3.0 Bagian 1: chip "Saran" membuka WebView m.youtube.com
  (UA bersih tanpa "; wv", cookie pihak ketiga, popup OAuth di dalam,
  sesi persisten cookie flush, back = mundur di WebView dulu).
  Cegat watch 3 lapis: script penangkap klik (SPA dicegat sebelum
  navigasi, jembatan JS satu method ID tervalidasi), 
  shouldOverrideUrlLoading, fallback onPageStarted +
  doUpdateVisitedHistory (pushState SPA) dengan stopLoading+goBack.
  Video ID dilempar ke ExtractorRepo.resolve + PlayerController.play
  yang sudah ada; anti dobel WatchGate 3 detik + guard opening.
  Log tag STubeWeb hanya host+path / video ID, tanpa query/cookie.
  WebView pause saat player expanded, destroy saat layar ditinggal.
  Player/resolver/media service TIDAK diubah (Bagian 2-4).
- v0.3.1 (2026-12-23): perbaikan in-app update, keluhan user panel
  hilang setelah tap Update (dialog ditutup sebelum unduhan mulai,
  tanpa progres/cek izin install/verifikasi file). Sekarang panel
  adalah mesin tahap UpdateUiState di Updater.kt: Available ->
  Downloading (progres persen+MB asli dari stream, tidak bisa ditutup
  tidak sengaja, Batal membatalkan panggilan jaringan + hapus .part)
  -> Verifying (ukuran persis sizeBytes, APK terbaca PackageManager,
  package sama, versionCode lebih baru; gagal = pesan jelas + file
  rusak dihapus) -> NeedPermission (cek canRequestPackageInstalls,
  tombol ke pengaturan izin STube, kembali dari pengaturan langsung
  lanjut installer tanpa unduh ulang via onResume) -> Installing
  (panel tetap ada, bisa buka pemasang lagi). Failed di panel sama
  dengan sebab bahasa manusia + Coba lagi (file utuh dipakai lagi,
  tidak unduh ulang). Semua tahap ter-log tag STubeUpdate.
  Catatan: updater lama di HP user tidak sembuh sendiri; naik ke
  v0.3.1 mungkin perlu unduh manual sekali dari link rilis.
- v0.4.0 (2026-12-23): navbar bawah pill glass melayang mockup B
  pilihan user, 4 tab Beranda/Saran/Riwayat/Profil; chip Saran di
  kategori dihapus. Riwayat = m.youtube.com/feed/history, Profil =
  m.youtube.com/feed/you (pengganti Library: akun/login/history/
  playlist). SATU WebView bersama untuk 3 tab web (sesi login sama,
  RAM satu WebView Helio G35); WebView tetap hidup di belakang
  lapisan Beranda opak + di-pause saat tidak terlihat, pindah tab web
  memuat halaman tab tujuan (scroll tab sebelumnya tidak disimpan).
  Cegatan watch berlaku semua tab web. Navbar sembunyi saat
  fullscreen player / keyboard; miniplayer melayang di atas navbar.
  Tap tab aktif: Beranda scroll ke atas, tab web scroll atas + reload.
  Ikon navbar vector drawable sendiri (material-icons-core tidak
  diasumsikan punya ikon yang dibutuhkan). Rilis ini juga bukti
  panel update v0.3.1 di HP user (asset STube-v0.4.0.apk).
- v0.4.1 (2026-12-23): PERBAIKAN FREEZE SENTUHAN v0.4.0. Akar:
  Box root di MainActivity.onCreate diberi pointerInput consume
  semua perubahan sentuhan (anti-bocor ke WebView tersembunyi yang
  ditaruh di tempat salah) -> aplikasi tampil normal, proses hidup,
  tanpa ANR/crash, tapi tidak bisa disentuh sama sekali di HP user.
  Perbaikan: consume root dihapus total; WebView saat tab Beranda
  visibility GONE lewat AndroidView update di WebFeed.kt (tidak
  digambar, tidak menerima sentuhan); lapisan Beranda opak biasa.
  Audit pola consume lain: hanya detectTapGestures di kotak video
  player dan detectDragGestures+consume di miniplayer, keduanya
  terbatas area komponennya. CI guard: grep awaitPointerEvent di
  app/src/main/java = CI merah. User mungkin perlu unduh manual
  v0.4.1 karena v0.4.0 tidak bisa disentuh untuk tap popup update.
- v0.5.0 (2026-12-23): UI dobel dihilangkan + saran/riwayat pencarian.
  Bukti HP v0.4.1: LOGIN BERHASIL di Profil (hybrid WebView terbukti),
  tapi navbar web (Beranda/Shorts/Subscription/Anda) dobel di atas
  navbar STube, tab Profil mendarat di feed beranda (redirect login),
  pencarian native tanpa saran/riwayat. Perbaikan: suntik CSS
  sembunyikan ytm-pivot-bar-renderer + ytm-mobile-topbar-renderer
  (selector DOM m.youtube.com terdokumentasi; konten/chip web tetap,
  chip digeser top:0; MutationObserver + suntik ulang tiap halaman/
  URL SPA; fail-safe selector hilang = tampil apa adanya; halaman
  login Google tidak disentuh). Tab Profil/Riwayat yang mendarat di
  "/" (redirect login) dimuat ulang ke tujuannya sekali per pemilihan
  tab (guard anti-loop). Saran pencarian:
  ServiceList.YouTube.suggestionExtractor.suggestionList (v0.27.2),
  debounce 250ms, hasil basi dibuang, gagal = kosong diam. Riwayat
  pencarian lokal SharedPreferences (maks 20, duplikat naik atas,
  hapus per item/semua), dropdown glass saat kolom cari fokus.
- v0.6.0 Bagian 2 (2026-12-23): player overlay B pilihan user
  (YouTube + glass). Kontrol di atas video: tap tampil/hilang
  sendiri 3 detik saat memutar (tetap tampil pause/buffering/
  error/ended/scrub), tengah prev/play lingkaran merah/next, atas
  chevron + pill glass "720p + gear", bawah waktu + fullscreen +
  seek bar tipis merah custom (tap lompat, geser scrub pratinjau
  waktu, seek saat lepas), gradasi atas/bawah. Double-tap
  kiri/kanan -/+10 detik + indikator, geser video ke bawah =
  miniplayer (hanya area video, bukan fullscreen). Lembar
  pengaturan ModalBottomSheet: kualitas asli extractor (aktif
  ditandai) + kecepatan 0.5-2x (persisten selama sesi, dibawa ke
  video berikutnya). Pill bawah tinggal Background/Bagikan/
  Autoplay. Antrean nyata dari daftar yang dilihat: beranda/
  pencarian = daftar native; tab web = video web kepala antrean +
  daftar native terakhir. Autoplay DEFAULT NYALA, toggle persisten
  SharedPreferences stube_player; STATE_ENDED -> lanjut antrean
  (guard URL anti dobel), prefetch resolve berikutnya saat sisa
  <=30 detik (loop state terbaru, tidak restart tiap refresh),
  gagal berikutnya = banner sebab di player + Putar lagi.
  Autoplay mati + habis = overlay replay + next. Error putar di
  overlay video + Coba lagi (PlayerController.retry). Live tetap
  badge + "Siaran langsung" tanpa seek bar. Ikon prev/next/
  settings/replay vector drawable sendiri.
- v0.6.1 (2026-12-23): glass NETRAL pilihan user ("kok warna
  glasnya gak netral ya kek ke ungu unguan"). Akar: BackgroundBrush
  gradasi ungu 0xFF1A1030 -> 0xFF0B0B14 -> teal 0xFF06202A, glass
  putih translucent di atasnya ikut ungu; GlassFillStrong 0xFF282832
  dan TextSecondary 0xFFB8B8C4 kebiruan; colorScheme MainActivity
  background/surface hardcoded kebiruan. Sekarang semua permukaan
  abu netral R=G=B: gradasi #161616 -> #101010 -> #0A0A0A,
  GlassFillStrong #262626 alpha 0.88, TextSecondary #B8B8B8, token
  baru Background #0A0A0A / Surface #161616 dipakai colorScheme.
  Audit hex seluruh kt+res: warna non-netral tersisa hanya Accent
  merah 0xFFFF0033, Error merah muda, palet avatar channel.
  Layout/fitur/player tidak diubah.
- v0.7.0 (2026-12-23): keputusan user "lokal + firebase biar aman
  load cepet dan async pada beberapa hp mudah". Bagian 1 LOKAL
  rilis: SQLite stube.db (LocalDb.kt, SQLiteOpenHelper tanpa
  dependensi baru; API 29 SQLite 3.22 = tanpa UPSERT, pola
  baca-dulu-tulis CONFLICT_REPLACE) mencatat watch_history (id,
  judul, channel, thumbnail, durasi, posisi terakhir, total detik
  ditonton delta sesi, play/selesai/skip cepat, timestamp, dirty
  untuk sync) + search_log. Tracking di MainActivity: hitung detik
  benar-benar diputar, simpan tiap 5 detik + saat ganti video,
  <15 detik = skip, ended = selesai sekali per URL. Beranda
  personal (PersonalFeed.kt): profil selera channel/kata judul/
  pencarian, completion, decay half-life 14 hari; kandidat related
  3 benih terkuat + pencarian teratas + trending selingan tiap 6;
  sudah ditonton disaring; alasan jujur di kartu ("Sering kamu
  tonton: X"). Chip: Untukmu (personal, default) / Trending
  (jelajah lama tetap ada) / kategori lama. Cold start = trending
  (+pencarian). Seksi Lanjutkan menonton/Riwayat lokal di atas
  feed Untukmu: bar progres, tap resume posisi terakhir
  (PlayerController.play startPositionMs), hapus satu/semua.
  Login YouTube WebView TIDAK dihapus (menunggu lokal terbukti).
- Bagian 2 FIREBASE disiapkan, BELUM live: belum ada project
  Firebase STube/google-services.json (tidak pakai project Sboard).
  Di repo: docs/FIREBASE-SYNC.md (skema users/<uid>/watch|search,
  langkah console persis), firebase/database.rules.json (default
  tolak, per-uid ketat + validasi; belum diuji emulator karena
  project belum ada), SyncMerge.kt (merge terbesar/terbaru +
  payload, murni). Unit test PersonalFeedTest + CI
  testReleaseUnitTest sebelum assemble. google-services.json masuk
  .gitignore (pola Sboard: secret, tidak di-commit).
- CI 51273566439 merah: task unit test harus :app:testReleaseUnitTest
  (tanpa prefix modul = task tidak ditemukan di root project).
- CI 51273839889 merah: :app:testReleaseUnitTest juga tidak ada di
  AGP 9.1.1 proyek ini; dicoba :app:testDebugUnitTest + dump task.
- v0.7.1 (2026-12-23): permintaan user dari screenshot v0.7.0
  ("udah bisa tapi menu riwayat taroh di halaman riwayat aja
  soalnya masih pake history youtube"). Seksi Lanjutkan
  menonton/Riwayat lokal dipindah dari atas feed Beranda/Untukmu
  ke tab Riwayat sebagai halaman NATIVE (kartu vertikal, bar
  progres, tap resume, hapus satu/semua, keadaan kosong jujur);
  tab Riwayat BUKAN lagi WebView m.youtube.com/feed/history.
  Beranda bersih langsung feed personal. Saran + Profil tetap
  WebView login YouTube. Tap ulang tab Riwayat = refresh riwayat.
- WISHLIST / DITUNDA (keputusan user 2026-12-23): Firebase sync
  antar HP DITUNDA, "biar perubahan code gak komplek aja jadiin
  whitlist aja". Jangan dikerjakan, jangan buat project, jangan
  tambah dependensi Firebase sampai user bilang gas. Persiapan di
  repo (docs/FIREBASE-SYNC.md, firebase/database.rules.json,
  SyncMerge.kt) dibiarkan apa adanya sebagai wishlist.

- v0.8.0 (2026-12-23): sinyal lengkap + anti-bosan, pilihan user
  setelah diskusi konsep YouTube/TikTok (Rust DITOLAK: masalah
  data+rumus, bukan compute; tetap Kotlin). Bukti kegagalan:
  screenshot user saran + Berikutnya penuh varian "DJ SALAHKAH
  KITA". DB migrasi v1->v2 nyata (ALTER tambah kolom, history
  tidak di-drop): sumber putar per tontonan (manual/pencarian
  bobot penuh, autoplay 0.25, riwayat/web 0.8), skip detik
  persis, replay setelah selesai, jam + sesi, tabel watch_events
  (per putaran, prune 1000), impressions (sekali per muat daftar
  personal maks 30, prune 500; tampil berulang tanpa ketuk =
  penalti bosan), not_interested (tombol "Tidak tertarik" di
  kartu Beranda, video dibuang + topik turun kuat). Rumus:
  cap bobot per video 4 / kata 3 / channel 4, kata genre
  (dj/remix/viral/tiktok/dll) jadi stopword selera, profil sesi
  dipisah kecil, jam mirip boost 1.15, benih related beragam
  (inti judul/channel beda, maks 4) + pencarian + channel
  favorit + trending, penyusunan MMR penalti kemiripan inti
  judul/channel, dedup varian inti sama maks 2, batas channel
  maks 3, eksplorasi tiap 4. Berikutnya/autoplay antrean
  disusun diversifyQueue, bukan daftar mentah. Firebase tetap
  wishlist ditunda, login WebView tetap.

- v0.8.1 HOTFIX (2026-12-23): Beranda stuck skeleton (screenshot
  user 16:04, jaringan ~5-6 kB/d). Akar terverifikasi code:
  load() tanpa timeout, PersonalFeed menunggu SEMUA sumber
  (4 related + pencarian + channel + trending), OkHttp tanpa
  callTimeout sehingga jaringan merayap tidak memicu
  readTimeout 30 dtk. Perbaikan: callTimeout 12 dtk/connect 8/
  read 10; timeout per sumber 8 dtk, total personal 10 dtk
  dengan hasil parsial (collectPartial, berhenti bila kandidat
  >=24, scope lepas agar UI bebas dari panggilan memblokir);
  load() UI maks 12 dtk, muatan lama dibatalkan + guard generasi;
  fallback cache daftar terakhir per kunci (FeedCache, penanda
  jujur + Coba lagi), kosong = error + retry. Berlaku personal/
  trending/kategori/pencarian. Rumus saran/sinyal/DB tidak diubah.
  Tambahan ANR klik (bukti DevMCP/stack user 16:07, input
  dispatching timed out 30 dtk): diversifyQueue jalan sinkron di
  main thread + token judul dihitung ulang kuadratik. Perbaikan:
  antrean disusun Dispatchers.Default (openDiversified, semua
  jalur klik Beranda/web/Riwayat), token inti+channel dihitung
  sekali per video, Regex token dikompilasi sekali, antrean
  dibatasi 40. Audit: DB klik lain sudah Dispatchers.IO.
- v0.8.2 (2026-12-23): koreksi timeout v0.8.1 terlalu pendek
  (bukti HP user: 0.8.1 terinstall, Beranda error cepat, jaringan
  0 kB/d, cache kosong jalan pertama). Timeout dilonggarkan
  sumber 25/personal 30/UI 35 dtk, callTimeout 30 dtk; cache
  tampil segera sambil refresh belakang; hasil parsial sumber
  pertama langsung tampil; skeleton berindikator detik berjalan.
  ANR diversifyQueue tetap termasuk.
- v0.8.3 (2026-12-23): in-app update tidak fungsi (user di
  v0.8.1, rilis v0.8.2 ada, panel tidak muncul, logcat tanpa
  STubeUpdate). Akar rantai: Updater.check() sekali saat startup
  sesudah load Beranda dipicu, gagal apa pun = null senyap tanpa
  retry/tombol manual, OkHttp updater tanpa callTimeout
  (connect 30/read 60 dtk, jaringan merayap menggantung).
  Perbaikan: cek independen paralel (LaunchedEffect terpisah,
  tidak menunggu Beranda), retry 3x jeda 2/4 dtk untuk gagal
  jaringan/5xx/429, klien cek callTimeout 25 dtk (unduh tetap
  tanpa callTimeout, APK besar di jaringan lambat sah lama),
  hasil UpdateCheckResult Available/UpToDate/Failed tidak pernah
  null, log STubeUpdate selalu (mulai/percobaan/HTTP/exception
  class/hasil), tombol "Cek update" pill glass di header dengan
  dialog status jujur (memeriksa/sudah terbaru/gagal + Coba
  lagi). Panel Available lama tetap; nama asset STube-*.apk dan
  endpoint releases/latest TIDAK diubah agar updater v0.8.1 di
  HP user tetap bisa menerima v0.8.3. Unit test UpdaterTest
  (parse/asset prefix/isNewer; org.json testImplementation).
- v0.9.0 Bagian 1 (2026-12-23): Berikutnya antrean campuran
  (rancangan user+Pablo+roxmax). Ranker MURNI terpisah di
  QueueRanker.kt (tanpa Android/player, unit-test JVM), adapter
  tipis di MainActivity. Satu kolam kandidat related sekarang +
  related 2-3 video terakhir selesai + personal cache lokal
  (instan) + trending cache maks 3 jam, dinilai satu ranker:
  kedekatan video sekarang terbesar, selera personal, bonus
  kecil trending. Chip Nyambung/Campuran/Untukmu di header
  Berikutnya, default Campuran, pilihan persisten
  (stube_player.queue_mode), ganti chip = rerank tanpa beku.
  Aturan tampil (12): varian lagu sekarang tidak di 5 pertama +
  maks 1 seluruh antrean, maks 2 channel/artis/topik, sudah
  ditonton + Tidak tertarik dibuang (Tidak tertarik tidak
  pernah dilonggarkan termasuk reserve/frozen/manual).
  Reserve tersembunyi 20 untuk autoplay; pelonggaran bertingkat
  hanya reserve saat terdesak: channel -> artis/topik -> varian.
  Prefetch latar saat video mulai: provisional dari daftar/cache
  yang ada tampil dulu, sumber jaringan (timeout 25 dtk/sumber,
  total 30 dtk) memperbarui ekor saja, 2 teratas beku. Ranking
  Dispatchers.Default, DB IO (ANR v0.8.0 jangan terulang;
  benchmark test 300 kandidat < 100 ms). Sinyal sesi memori
  saja: skip <15 dtk negatif kuat cluster/channel sesi ini,
  tonton >80% positif + benih related; tidak ditulis ke DB
  permanen. Semua sumber gagal + kosong = pemberitahuan jujur
  + Coba lagi di header Berikutnya. Part 1 vs Part 2 bukan
  varian sama. Antrean manual/playlist di ranker tidak
  di-rerank (belum ada UI playlist manual). videoIdOf regex
  sekarang dikompilasi sekali. Firebase tetap wishlist ditunda,
  login WebView tetap, asset STube- tetap.
  Status bukti lama: Beranda jaringan lambat v0.8.2 + in-app
  update v0.8.3 tinggal dibuktikan di HP (user sudah update,
  player jalan di screenshot 16:38; belum bukti tuntas).
  CI 51303976263 merah: List<Set<String>> + Set<String> memilih
  overload plus(Iterable) -> List<Any> (2 instans SessionSignals).
  Perbaikan listOf(...) di kedua instans; pola: tambah elemen
  koleksi ke list koleksi selalu bungkus listOf.
  CI 51304311100 merah 2/37 test: (1) pelonggaran reserve jalan
  hanya karena reserve belum penuh 20 -> varian kedua lolos;
  sekarang pelonggaran hanya bila reserve ketat < 3. (2) Lagu
  beda artis sama kehitung varian (inti 2 kata, mirip 0,5);
  varian sekarang wajib >=2 kata inti bersama + mirip >=0,6.
- v0.9.1 (2026-12-23): koreksi HP user 17:02 sesudah v0.9.0
  terlanjur rilis, jadi rilis baru bukan ubah diam-diam.
  (1) Genre Berikutnya tidak nyambung (Neck Deep pop punk ->
  DJ funkot + Mariah + live ceramah): penanda konteks genre
  kuat (DJ/dangdut/ceramah/sholawat/game/berita) di ranker,
  kandidat berpenanda asing dihukum keras per chip (Nyambung
  14/Campuran 9/Untukmu 4,5), gerbang personal-saja tanpa
  bukti related (7/4/1), konteks berpenanda menghukum personal
  tanpa penanda sama. Provisional cache personal tidak lagi
  dibekukan; pembekuan 2 teratas baru sesudah related masuk.
  Test: pop punk tidak antrean DJ, DJ tidak diseret non-DJ.
  (2) Macet background: diagnosis code WAKE_LOCK ada di
  manifest tapi setWakeMode tidak pernah dipasang; sekarang
  WAKE_MODE_NETWORK + audio focus ditangani + buffer
  60-120 dtk + timeout HTTP 15/30 dtk + retry error stream
  maks 3 jeda naik (log STubePlayback). Akar paling mungkin,
  BELUM bukti HP; sisa media service Bagian 3 (track video
  tetap ditarik di background).
  (3) Pencarian halaman sendiri (SearchPage: riwayat + saran
  di sana, autofocus, back menutup), Beranda bersih, pill
  header hanya tombol buka pencarian.
  (4) Tombol Cek update dihapus dari header, pindah kartu
  Pengaturan di halaman Profil (fungsi manual v0.8.3 sama).
  Bukti HP 17:09: dumpsys media_session 0 sessions, STube
  tidak terdeteksi media player Android/panel status bar.
  Satu akar macet background: player tidak dimiliki
  MediaSessionService foreground yang benar. Keputusan
  koordinator: Bagian 2 = media service (naik prioritas),
  Bagian 3 = resolver anti-403. Ranker v0.9.x murni terpisah
  player + adapter tipis agar Bagian 2 tidak kerja dua kali.
  Perbaikan wake-mode/buffer/retry v0.9.1 BUKAN bukti macet
  beres; akar sesi media belum dikerjakan.
- v0.9.2 Bagian 2 (2026-12-23): media service benar. Akar
  0 sessions: player dimiliki singleton UI, service hanya
  startService tanpa MediaController terhubung, jadi service
  tidak pernah foreground/sesi tidak aktif dan bisa dibunuh
  sistem (onDestroy melepas player = macet latar). Sekarang
  PlaybackService (MediaSessionService) memiliki ExoPlayer +
  MediaSession (addSession, notifikasi DefaultMediaNotification
  Provider channel stube_playback, ikon headphones, session
  activity MainActivity); UI hanya MediaController
  (connect onCreate, disconnect onDestroy/stop, pending play/
  aksi bila belum terhubung, resync miniplayer dari metadata
  sesi saat kembali, stop notifikasi = UI ikut reset).
  MediaItem lewat controller: uri video + extras audio_url/
  page_url/thumbnail/live; STubeMediaSourceFactory di service
  menggabung MergingMediaSource seperti sebelumnya, tanpa
  audio terpisah = DefaultMediaSourceFactory. Tombol panel/
  notifikasi prev/next/stop = custom command (media button
  preferences ICON_PREVIOUS/NEXT/STOP, diizinkan onConnect);
  next/prev diteruskan ke handler antrean MainActivity
  (ranker/adapter tidak diubah), prev tanpa riwayat = seek 0,
  stop = stop+clear+stopForeground remove+stopSelf, sesi
  dilepas onDestroy. Retry error pindah service, batas sama
  maks 3 jeda 2/4/6 dtk (PlaybackPolicy murni + unit test),
  retry manual UI = custom command reset jatah, error final
  tampil jujur + log STubePlayback (state/controller/error/
  next/prev/stop/task-removed). Wake mode network + audio
  focus ExoPlayer (duck/pause/resume) + buffer 60-120 dtk +
  timeout HTTP dipertahankan. POST_NOTIFICATIONS: dicek dulu,
  diminta hanya bila belum granted (API 33+), hasil dicatat,
  ditolak = petunjuk jujur di player expanded, pemutaran
  tetap jalan. Manifest + action android.media.session.
  MediaSessionService. CI guard: ensurePlayer/currentPlayer
  terlarang, ExoPlayer.Builder hanya Playback.kt,
  MediaController.Builder wajib ada. DB/ranker/Firebase
  ditunda/login WebView/updater STube- tidak disentuh.
  CI 51306940599 merah: DefaultMediaNotificationProvider.
  Builder tidak punya setChannelNameResourceId/
  setSmallIconResourceId; yang benar setChannelName(resId) +
  provider.setSmallIcon(resId) sesudah build. Pola: nama
  method Builder Media3 jangan ditebak dari pola *ResourceId.
  CI 51307592472 merah: onRequestPermissionsResult signature
  Array<String> (bukan Array<out String>) +
  DefaultMediaSourceFactory final di Media3 1.11 tidak bisa
  di-subclass; sekarang implement MediaSource.Factory
  langsung, perilaku progressive/merging sama v0.9.1.
  Koreksi HP user 17:17 masuk v0.9.2: header global sembunyi
  saat halaman pencarian terbuka (satu search bar), kartu
  Pengaturan Profil jadi ikon gear kecil + dialog (versi +
  Cek update), baris riwayat/saran pencarian dipadatkan
  (tanpa IconButton/TextButton 48dp).
  ATURAN BARU user 2026-12-23: roxmax review code SEBELUM
  push GitHub. Dua push CI merah di atas terjadi sebelum
  aturan ini sampai; sesudahnya berhenti sebelum push
  sampai koordinator bilang review roxmax selesai.
  BELUM bukti HP: butuh dumpsys media_session ada sesi STube
  aktif saat memutar, panel status bar pause/play/next jalan,
  headset/media button, background + screen-off tidak macet,
  stop notifikasi membersihkan sesi. Bagian 3 resolver
  anti-403 sesudah ini.
- v0.9.2 VERDICT ROXMAX diterapkan LOKAL 2026-12-23, BELUM PUSH
  (menunggu vonis akhir roxmax; jangan push sebelum koordinator
  bilang review selesai). Dua CI merah sebelumnya karena API
  Media3 ditebak; sekarang signature diverifikasi dari source
  artefak resmi media3-*-1.11.2 (dl.google.com) + compile manual
  kotlinc 2.4.0 terhadap classes.jar resmi + android.jar 36:
  file playback baru hijau, 8 unit test policy+queue lulus.
  Gradle lokal belum hijau: wrapper minimal tidak membaca
  GRADLE_OPTS, truststore Java VM kosong, daemon gagal terhubung
  (persetujuan exec lanjutan belum dijawab) — compile penuh
  MainActivity/Compose + assemble BELUM terbukti lokal.
  Perubahan per penghalang: (1) antrean dimiliki service
  (PlaybackQueue murni: current/upcoming/history/autoplay,
  peek/commit), next/prev/stop = perintah standar Player lewat
  ForwardingPlayer (seekToNext/Previous/stop + varian
  MediaItem untuk notifikasi), resolve stream entri berikutnya
  di service + prefetch sisa <=30 dtk + recordPlayStart service;
  custom command next/prev/stop/retry + parse PlaybackPolicy +
  test-nya DIHAPUS. Satu-satunya custom command tersisa
  SYNC_QUEUE (tidak ada perintah standar untuk menyerahkan
  antrean halaman belum ter-resolve), hanya untuk package
  sendiri. (2) service->UI hanya MediaController + metadata +
  session extras (error final/retrying/hasNext/hasPrevious);
  handler singleton setQueueHandlers/requestNext/requestPrevious/
  onPlaybackRetrying/onPlaybackErrorFinal dihapus, grep
  PlayerController di PlaybackService = kosong. (3) pendingAction
  slot lambda dihapus, diganti niat terakhir sebagai state
  (desiredPlay/desiredQueue/desiredPlayWhenReady/desiredSeek/
  desiredNext/Previous) diterapkan berurutan saat terhubung.
  (4) stop eksplisit: batalkan retry/resolve/prefetch, exo.stop
  + clearMediaItems, antrean kosong, stopForeground REMOVE,
  removeSession+release, baru stopSelf. (5) retry maks 3 jeda
  2/4/6 hanya error transient (jaringan/timeout/HTTP
  408/429/5xx); 403/404/410 tidak diulang tanpa re-resolve,
  error final jujur; counter reset STATE_READY/ganti item/
  retry manual prepare sesudah error final; pause membatalkan
  retry menunggu; behind-live-window seek default sekali.
  (6) pemisahan logis: koreksi UI (header sembunyi saat
  SearchPage = satu search bar, gear Pengaturan Profil + dialog
  Cek update, baris riwayat/saran padat) seluruhnya di
  MainActivity bagian SearchPage/Profil/header; perubahan media
  di PlaybackService/PlaybackController/PlaybackQueue/
  MediaItems/PlaybackPolicy + hunk MainActivity antrean/autoplay.
  Repo lokal bukan git dan push dilarang, jadi pemisahan commit
  belum bisa dieksekusi: rencana commit 1 = koreksi UI saja,
  commit 2 = media service. Perampingan: Playback.kt 929 baris
  dipecah PlaybackService (service+antrean+retry),
  PlaybackController (UI MediaController+intent, nilai dibuktikan
  di KDoc), PlaybackQueue (murni), MediaItems (pengkodean),
  PlaybackPolicy hanya retry + stop task-removed
  (needsNotificationPermission di-inline MainActivity). Guard CI
  tersisa yang menangkap regresi nyata: awaitPointerEvent
  (freeze v0.4.0) + ExoPlayer.Builder hanya PlaybackService +
  MediaController.Builder wajib ada; grep ensurePlayer/
  currentPlayer dihapus.
  CACAT HP v0.9.1 17:26: autoplay nyala tapi tidak lanjut video
  berikutnya, antrean terbukti ada (STubeQueue provisional
  tampil=12 reserve=20, selesai total=32) = autoplay GAGAL
  terbukti HP untuk laporan kriteria roxmax. Rantai lama
  ENDED->LaunchedEffect UI->playNext->open bergantung activity
  hidup + guard opening/handledEndedUrl. Sekarang ENDED
  ditangani service pemilik antrean; lubang sekelas ditemukan
  dan ditutup: sinkron antrean provisional tiba sebelum service
  berpindah video dulu ditolak (antrean service kosong) —
  sekarang ditahan sebagai niat UI + pendingSync service
  diterapkan saat transisi, toggle autoplay selalu diterapkan.
  Log keputusan autoplay lengkap STubePlayback/STubeQueue:
  ended (autoplay/hasNext/upcoming), toggle, sinkron
  diterima/menunggu, next kosong, resolve gagal, transisi
  sukses. Smoke wajib sebelum layak: tiga transisi autoplay
  beruntun + panel next/prev/stop + dumpsys media_session ada
  sesi STube + background/screen-off tidak macet. Firebase
  tetap wishlist ditunda, logo user apa adanya, glass netral.
- v0.9.2 RONDE 2 vonis roxmax diterapkan LOKAL 2026-12-23,
  BELUM PUSH (menunggu vonis akhir). (1) QueuePlayer perintah
  next/prev/stop mengikuti isi antrean (availableCommands +
  isCommandAvailable + tombol panel enabled), perubahan
  diberitahukan listener sendiri (onAvailableCommandsChanged)
  + session extras + setMediaButtonPreferences tiap
  publishSessionExtras. seekToPrevious standar: >3 dtk ulang
  lagu, baru mulai lompat sebelumnya (PlaybackPolicy murni).
  (2) Stop panel tidak lagi melepas sesi/stopSelf: sesi+player
  dipertahankan, stopping direset, play lagi tersambung sesi
  sama tanpa bunuh aplikasi; mati lewat onTaskRemoved tidak
  memutar/onDestroy. (3) Retry Runnable disimpan, dibatalkan
  eksplisit; removeCallbacksAndMessages(null) hilang total.
  (4) schedulePrefetchCheck satu Runnable tunggal; prefetch
  berjalan untuk video sama ditunggu (join) resolveAndPlay,
  tidak resolve dobel. (5) recordPlayStart hanya sesudah
  STATE_READY (pendingRecord service, atribusi sumber/sesi dari
  extras item UI); 403 tidak tercatat. Resume dibaca saja
  (LocalDb.resumePositionMs); transisi antrean/autoplay mulai
  nol, resume hanya tap eksplisit user (Riwayat/Beranda).
  (6) PlaybackPolicy.pickQuality terbesar di bawah batas tanpa
  asumsi urutan, kosong = null error jujur (service+controller).
  (7) applySessionExtras buffering dari keadaan nyata (tidak
  latch true), EXTRA_SESSION_CURRENT_URL dihapus,
  sendCustomCommand SYNC_QUEUE hasil diperiksa + log + error UI.
  Perampingan: encode/decodeQueueSync satu ArrayList<Bundle>
  per entri; pendingNav antrean kronologis ketuk next/prev
  (dobel tidak hilang); buffer 30-60 dtk (dari 60-120, hemat
  data skip); UA Chrome satu konstanta STREAM_USER_AGENT
  extractor+pemutar; nama fully-qualified jadi import;
  getSupportedTypes CONTENT_TYPE_OTHER disengaja (tidak ada
  DASH/HLS, grep kosong); guard CI path PlaybackController.kt
  benar. Verifikasi lokal: compile manual kotlinc file playback
  + 10 unit test policy/queue lulus, validator sintaks lulus.
  Gradle penuh BELUM hijau lokal, MainActivity/Compose compile
  penuh belum terbukti. Paket review:
  ~/workspace/stube/review/stube-v092-mainactivity.txt.
- v0.9.2 temuan MainActivity roxmax diterapkan 2026-12-23,
  push BRANCH review/v0.9.2-media + dispatch CI Gradle penuh
  (belum merge main/rilis; syarat merge: CI hijau + temuan
  izin notifikasi & tombol next/prev satu sumber service
  beres + smoke HP). Izin notifikasi diminta sekali saja,
  dicek ulang onResume, onRequestPermissionsResult memperbarui
  state. Tombol next/prev UI hanya dari hasNext/hasPrevious
  service. Rekonsiliasi LaunchedEffect kunci (url, opening).
  recordImpressionClick sesudah isPlaying terbukti;
  CancellationException di open() di-rethrow. SearchPage
  LazyColumn, onFocusChange SearchPill + komentar mati
  PlaybackService dihapus.
- v0.9.2 RILIS LANGSUNG 2026-12-23 18:03 WIB atas keputusan
  user: smoke test panjang dibatalkan ("ngapain lu bikin tes
  smoke bikin flow kelamaan jadi buat jaga jaga kalau gw malas
  udah versi terbaru paham gak"). Ini mengesampingkan gerbang
  smoke roxmax. Tree sama dengan branch review/v0.9.2-media
  commit 6071cde, CI branch run 51315398012 hijau (Gradle
  penuh + unit test + APK signed). Rilis ke main supaya versi
  terbaru tersedia lewat in-app update sebagai jaga-jaga.
  JUJUR: phone-proof v0.9.2 BELUM, bukan lulus — panel
  notifikasi, dumpsys media_session, stop panel lalu play
  lagi, background layar mati, tiga transisi autoplay, genre
  Berikutnya, satu search bar, gear Pengaturan/Cek update
  belum terbukti di HP. Rilis v0.9.1 lama dipertahankan untuk
  rollback manual. Resolver anti-403 tetap antre sesudah ini.
- v0.9.3 Bagian 3 resolver anti-403 LOKAL 2026-12-23, BELUM
  PUSH (gerbang review roxmax sebelum push). Stream ditolak
  HTTP 403/404/410 tidak lagi mati total dan tidak diulang
  dengan URL basi: tangga terbatas maks 4 langkah per video
  (ResolverPolicy murni + unit test): re-resolve segar kualitas
  preferensi -> segar kualitas di bawah yang gagal -> segar
  progressive video+audio menyatu -> segar audio-only. Posisi
  putar dipertahankan (live = tepi siaran), preferensi kualitas
  user tidak ditimpa langkah pemulihan, jatah reset saat
  READY/ganti video/stop/retry manual; retry manual sesudah
  error final penolakan mulai tangga dari re-resolve segar,
  bukan prepare URL basi. Pause membatalkan pemulihan, next/
  stop/ganti video membatalkan pemulihan basi (generasi).
  Extractor mengekspos progressiveQualities + bestAudioUrl
  terpisah. Log STubeResolver tiap langkah/hasil/gagal.
  PoToken: TIDAK ada API/dependensi PoToken di code STube dan
  permukaan NewPipeExtractor v0.27.2 yang dipakai (StreamInfo)
  tidak memberi token; tidak diklaim didukung — tangga format
  adalah pemulihan yang terbukti bisa dibangun dari extractor
  yang ada. Audit diam playback: CancellationException tidak
  lagi tertelan catch Exception di PlaybackService (recovery/
  transisi antrean/prefetch); prefetch gagal tetap ter-log dan
  resolve saat play menampilkan error jujur. Error final +
  tombol Coba lagi player yang sudah ada dipakai. Verifikasi
  lokal: validator sintaks 23 file lulus (2 advisory lama
  collectAsState); unit test ResolverPolicyTest 5 test BELUM
  jalan lokal (tidak ada kotlinc/Gradle hijau lokal) — wajib
  branch CI sesudah vonis roxmax. Firebase wishlist ditunda,
  logo/glass netral tidak disentuh.
- v0.9.3 ronde review roxmax 2026-12-23: vonis lolos branch CI
  sesudah konfirmasi code. Cacat ditemukan+diperbaiki: tombol
  Coba lagi controller prepare() dulu mengubah state IDLE ->
  BUFFERING sehingga deteksi retry manual service tidak pernah
  jalan dan URL 403 lama di-prepare ulang; sekarang
  QueuePlayer.prepare() mencegat error final penolakan (item
  sama) masuk startRecovery jatah direset. applyingRecovery
  kini reset di READY/error/pause/stop/transisi antrean, bukan
  hanya transisi item. Baris mati playWhenReady dihapus,
  retryPending mati saat READY/error berikutnya, jeda antar
  re-resolve 400ms x langkah maks 1,2 dtk. Posisi pemulihan
  cadangan dari EXTRA_START_POSITION_MS (resume) bila
  currentPosition nol. Audio-only tampil "Audio" di UI
  (qualityOf + transisi URL sama memperbarui kualitas).
  ResolverPolicy dirampingkan (jatah = jumlah Step).
  Keputusan user: tanpa flow tes panjang; branch CI hijau ->
  langsung rilis main sebagai versi terbaru jaga-jaga in-app
  update. Phone-proof dicatat BELUM.
- v0.9.4 (2026-12-23): temuan HP v0.9.2 sesudah v0.9.3 rilis.
  Berikutnya Nyambung bocor podcast posisi 1: audit code —
  provisional pool tanpa related (personal/trending/daftar),
  podcast tanpa penanda genre, durasi diabaikan. Perbaikan
  generik tanpa blokir judul/channel: penanda TALK
  (podcast/ngobrol/wawancara), hukuman durasi timpang
  lagu vs >20 menit, gerbang Nyambung kandidat tanpa related
  + kedekatan rendah. Unit test kasus screenshot. Kualitas:
  preferensi Auto/manual tersimpan antar sesi (prefs
  stube_player), Auto cap dari kecepatan resolve maks 720p,
  manual dihormati, service tidak menimpa preferensi dari
  item/pemulihan. Panel status bar = media controls Android
  merender metadata kita (judul/artis/thumbnail terlebar dari
  extractor), bukan UI YouTube. Phone-proof BELUM.
- v0.9.5 gerbang keras provisional LOKAL 2026-12-23, BELUM PUSH
  (paket review roxmax wajib sebelum push:
  ~/workspace/stube/review/stube-v095-gate.txt). Vonis susulan
  roxmax atas v0.9.4: hukuman skor lunak (gerbang 7.0 + durasi
  10.0) masih bisa kalah personal/trending, provisional tampil
  + disinkronkan ke service sebelum related tiba sehingga
  autoplay/next bisa memutar tebakan asing; token TALK sempit
  (podcast tanpa token tetap lolos), hukuman durasi tebing
  (601 dtk / 19 menit / 15 menit dari lagu 3 menit tidak kena),
  closeness 0.15 bisa dilewati kata generik. Perbaikan akar:
  QueueContext.provisional + gerbang KERAS mode Nyambung —
  provisional hanya meloloskan kandidat berbukti related ATAU
  kedekatan bermakna tinggi (kata generik acoustic/love/songs/
  playlist tidak dihitung; artis/channel sama + 1 kata bermakna
  cukup) + durasi diketahui sepadan rasio <=2,5 + tanpa
  penanda asing + bukan varian. Sisanya heldReserve: tidak
  tampil, tidak masuk playbackOrder, tidak disinkronkan ke
  service, autoplay/next sebelum related tidak memutarnya.
  Tidak ada lolos = tampil kosong + notice "Menunggu related…"
  jujur; related gagal total = notice ditahan, tidak dilepas
  diam-diam saat timeout. Teratas beku pun kena gerbang saat
  provisional. Trending tiba duluan bukan related, gerbang
  tetap. Related tiba = susun ulang penuh menggantikan
  provisional. Campuran/Untukmu provisional tidak ditahan.
  Hukuman durasi diganti rasio log mulus
  (durationMismatchPenalty, koefisien per mode, tanpa tebing).
  Test baru: pool provisional tanpa related (podcast tanpa
  token TALK + playlist akustik + podcast Jepang + Joji),
  tanpa kandidat lolos (nextUp null), related tiba
  menggantikan, kata generik bukan bukti, durasi mulus kasus
  tebing, Campuran tidak ditahan. Tidak rollback v0.9.4.
  Phone-proof BELUM.

- v0.9.5 catatan roxmax sebelum merge: notice related gagal
  dibedakan eksplisit dari masih memuat (relatedFailed hanya
  dari job related selesai error/timeout/kosong; timeout total
  yang mendahului related menampilkan menunggu, bukan gagal).
  heldReserve hanya kandidat GAGAL gerbang (lolos gerbang tapi
  tidak terpilih tidak menggelembungkan held/notice/log).
  isVariantOf tidak lagi mengasumsikan artis sebelum hubung:
  format judul-artis terbalik dites (lagu sama varian, lagu
  beda artis multi-kata sama bukan varian, format silang
  varian); entryOf memakai isVariantOf yang sama.
  Risiko sisa dicatat apa adanya, tidak memblokir: bukti kuat
  gerbang masih bisa ditipu dua kata bermakna bersama yang
  kebetulan sama, dan daftar kata generik baru Inggris saja
  (judul generik Indonesia bisa terbaca bermakna).
- v0.9.5 temuan HP v0.9.4 18:31 WIB: Berikutnya tidak bocor
  lagi, tapi buffering ~21 dtk (state 2 18:31:20 -> state 3
  18:31:41, tanpa 403/timeout). Mode Auto sekarang turun
  kualitas nyata saat buffering >=10 dtk (satu tingkat per
  episode, cap monoton per video = hysteresis tidak naik-
  turun, lantai 240p, manual tidak disentuh), log
  STubePlayback durasi buffering + kualitas aktif dan
  STubeResolver auto turun/diterapkan. CI branch pertama
  51321655719 merah dari edit generik MainActivity sendiri
  (>>>> berlebih), diperbaiki.
- v0.9.6 Auto RILIS 2026-12-23 (review roxmax lolos branch
  CI 51324892810 hijau, commit branch 879b287; paket
  ~/workspace/stube/review/stube-v096-auto.txt).
  Vonis susulan roxmax atas Auto v0.9.5: R1 cacat nyata reset
  cap hanya jalur UI, cap lama menolak penurunan sah video
  antrean/autoplay; R3 cap dikunci sebelum format rendah
  terbukti; sesudah re-resolve tidak periksa pause/buffering
  dan posisi tangkap lama bisa memundurkan. R2 akumulasi
  buffering, R5 log alasan tinggi 0, R4 tukar-tambah sadar.
  Perbaikan: cap SESI jaringan (keputusan desain, bukan reset
  total tiap video): cap terbukti diterapkan tersimpan prefs,
  membatasi kualitas awal Auto jalur UI + transisi antrean,
  meluruh naik satu tingkat per 3 menit (480->720->tanpa
  batas, catatan merge roxmax + test decayed480); manual
  tidak disentuh. onNewVideoForAuto di commit transisi
  antrean service + item UI baru membuang akumulasi/timer/job
  lama. R3 cap dikunci hanya sesudah setMediaItem format
  rendah; resolve gagal/format rendah tidak ada = cap lama
  utuh + log. Sesudah resolve periksa ulang playWhenReady +
  STATE_BUFFERING + Auto, posisi segar saat menerapkan,
  playWhenReady tidak dipaksa. R2 akumulasi total buffering
  10 dtk dalam jendela geser 60 dtk (segmen selesai + berjalan;
  pause menutup segmen, waktu pause tidak dihitung), timer
  episode sama tidak di-restart, sisa jadwal dihitung dari
  akumulasi. R5 tinggi kualitas 0 label bukan Audio ter-log
  alasan tidak turun. R4 dicatat sadar: ganti format membuang
  buffer lama + buffering ulang sesaat ditukar bitrate rendah
  sanggup jaringan, mitigasi ambang akumulasi 10 dtk + satu
  tingkat per akumulasi; belum terbukti HP. Asumsi tidak
  diminta: peluruhan 3 menit/tingkat, jendela 60 dtk.
  Phone-proof BELUM.
- v0.9.7 LOKAL belum push (temuan HP user 2026-12-23 19:00):
  feed tidak bisa refresh + hasil pencarian harus scroll ke
  atas dulu baru muncul semuanya. Akar bug pencarian dari
  code: satu homeListState dipakai bersama semua daftar,
  posisi scroll daftar sebelumnya dipertahankan saat videos
  diganti hasil pencarian, jadi hasil tampil mulai tengah/
  bawah. Perbaikan: homeListEpoch, pencarian/kategori baru
  memakai LazyListState baru mulai atas; pull-to-refresh
  tidak mengganti epoch (posisi tidak direnggut), hasil
  parsial/cache dalam muatan sama tidak mereset scroll.
  Pull-to-refresh Material3 PullToRefreshBox di Beranda
  (tarik ke bawah di paling atas seperti YouTube, refresh
  sumber tampil: pencarian tetap pencarian sama, kategori
  tetap kategori; daftar lama tetap terlihat, indikator
  refreshing berhenti saat muatan selesai/gagal) dan Riwayat
  lokal (refreshHistory callback). Saran/Profil WebView tidak
  diberi gesture ini: scroll milik halaman web, re-tap tab
  sudah reload. Asumsi tidak diminta: indikator bawaan
  Material3, Riwayat ikut pull-to-refresh, tab web tidak.
  Test refreshSearchQuery ditambah, belum jalan lokal,
  branch CI sesudah vonis roxmax. Phone-proof BELUM.
  Syarat roxmax diterapkan: semua cabang refreshFeed
  meneruskan pullRefresh=true ke load (kategori/personal/
  trending/pencarian), indikator berhenti (feedRefreshing
  diset dari pullRefresh tiap load + dimatikan saat selesai),
  daftar lama tidak diganti skeleton saat refresh, refresh
  pencarian memakai submittedQuery tersimpan bukan query
  yang sedang diketik.

- v0.9.8 DASH TAHAP 1 LOKAL belum push (vonis roxmax layak
  bertahap): metadata adaptif hasil resolve disimpan di
  ResolvedVideo.adaptive, perilaku putar TIDAK berubah.
  Log STubeDash eligible (codec/container/fps/tinggi/bitrate
  audio) atau alasan tolak nyata tiap resolve. Builder MPD
  murni DashManifest.kt unit-testable: multi video+audio
  SegmentBase (indexRange + Initialization range), satu
  codec/container/fps (AVC/MP4 didahulukan, VP9/WebM
  cadangan, AV01 ditolak, fps<=30, tinggi<=1080 demi Helio
  G35), metadata tidak lengkap ditolak, manifest tidak
  di-cache (URL kedaluwarsa, dibuat segar dari metadata).
  VOD saja: live/post-live/OTF (xtags/manifestUrl) ditolak,
  jalur kini. API exact NewPipeExtractor v0.27.2 diverifikasi
  dari artefak JitPack sebelum code (Stream/ItagItem fields).
  Keputusan manual roxmax: pilihan manual = MAKSIMUM bukan
  kunci; manual 720 adaptif sampai 720 boleh turun bawah,
  label kualitas AKTUAL. Builder menerima maxHeight, tahap
  berikut menghubungkan player + label aktual. Test
  DashManifestTest belum jalan lokal, branch CI sesudah
  vonis roxmax. Phone-proof BELUM.
- v0.9.9 RELATED CEPAT LOKAL belum push (arah roxmax
  2026-12-23 19:02, bukti HP related timeout ~44 dtk):
  akar dari code resolve() dan related() sama-sama
  StreamInfo.getInfo URL sama = dua fetch berat berebut
  jaringan. Sekarang ResolvedVideo.relatedItems dari
  StreamInfo yang sama, open() resolve SEKALI paralel
  bangun antrean, related antrean menunggu resolve itu
  (maks 15 dtk) tanpa fetch kedua. Cache related per
  video memori (24 video, TTL 30 menit) diisi resolve +
  fetch related; autoplay/retry tidak fetch ulang.
  Cadangan fetch terpisah attempt 8 dtk retry SEKALI
  jeda 800ms (seed related sama), trending antrean
  10 dtk. Gagal total: fallback pencarian benih
  artis+inti judul (8 dtk) masuk pool ranker yang sama
  tapi BUKAN bukti related: gerbang keras provisional
  Nyambung tetap, notice jujur sticky + Coba lagi.
  Log STubeQueue related sumber=cache/resolve/network/
  search/failed waktuDariKlik=..ms jumlah percobaan.
  Syarat roxmax diterapkan sebelum push: fallback
  pencarian pool TERPISAH (QueueCandidate.searchRank,
  relatedRank tetap -1, tanpa bonus skor sumber, hanya
  kedekatan biasa; test fallbackPencarianBukanBuktiRelated
  membuktikan podcast asing dari pencarian tetap ditahan
  gerbang keras). Tenggat total 20 dtk dari klik
  (TOTAL_DEADLINE_MS): resolve tunggu maks 10 dtk,
  pencarian benih mulai sejajar sesudah 4 dtk bila
  resolve belum selesai (bukan menunggu attempt habis),
  attempt/retry/trending dibatasi sisa tenggat, sumber
  dibatalkan + hasil sesudah tenggat dibuang. Seed 2
  video terakhir CACHE SAJA, tidak fetch berebut related
  sekarang. Pembekuan teratas hanya sesudah related
  asli tiba, bukan hasil pencarian. Test tenggat retry
  ditambah. Phone-proof BELUM.
- v0.10.0 DASH TAHAP 2 (vonis roxmax lolos branch CI, 3 konfirmasi diterapkan) (paket review roxmax
  wajib sebelum push: ~/workspace/stube/review/
  stube-v0100-dash2.txt). media3-exoplayer-dash 1.11.2,
  DashMediaSource MPD segar sideloaded (DashManifestParser +
  createMediaSource(manifest,item), API exact source artefak
  resmi dl.google.com diverifikasi sebelum code), VOD eligible
  saja (adaptive tahap 1), live/post-live/OTF progressive kini.
  MPD semua rep, cap ditegakkan DefaultTrackSelector
  TrackSelectionParameters maxVideoSize: Auto adaptif cap
  resolve+cap sesi, manual MAKSIMUM bukan kunci (720 boleh
  turun bawah), ganti kualitas DASH tanpa setMediaItem/buffer
  reset, label pill kualitas AKTUAL dari track terpilih
  (onTracksChanged -> session extras). Auto buffering lama di
  DASH = turun cap selector saja + cap sesi, tanpa re-resolve.
  Fallback progressive/resolver SEKALI per video posisi
  dipertahankan tidak loop: 403/404/410 tangga resolver
  progressive, error non-transient lain fallback sekali
  (PlaybackPolicy.shouldFallbackFromDash + test), transient
  retry biasa DASH dipertahankan, parse MPD gagal fallback
  progressive di factory. DASH tidak menyembuhkan 403/
  PoToken/SABR. Test baru belum jalan lokal, branch CI
  sesudah vonis roxmax. Phone-proof BELUM: Auto turun tanpa
  buffer reset, manual 720-360-720 mulus, seek/pause/
  background/panel, 403 fallback sekali, segmen kecil di
  WiFi packet-loss tidak lebih buruk dari progressive.
  Konfirmasi roxmax: startRecovery semua langkah termasuk
  FRESH_SAME useDash=false eksplisit (recoveryUseDash +
  test, anti-loop DASH); dashFallbackDone reset URL
  berubah / item DASH baru eksplisit putar ulang video sama
  / stop (item progressive hasil fallback tidak mereset,
  shouldResetDashFallback + test); cap Auto satu rumus
  autoCapForResolve untuk UI/setAutoQuality/transisi
  antrean (cap resolve dibatasi cap sesi meluruh, kembali
  Auto tidak melampaui bukti jaringan).

- v0.10.1 PAUSE TIDAK MEMBATALKAN PEMULIHAN (lokal, belum
  push; paket review roxmax wajib sebelum push:
  ~/workspace/stube/review/stube-v0101-pause-recovery.txt).
  Bukti HP v0.10.0 19:54 WIB: error final "Pemutaran gagal,
  percobaan ulang dibatalkan" 0:00/0:00 walau user bilang
  internet kencang; akar dari code: onPlayWhenReadyChanged
  pause membatalkan retry/recoveryJob + finalError, dan
  ResolverPolicy.nextStep/shouldRetryError/
  shouldFallbackFromDash semuanya digerbang playWhenReady.
  Sekarang pause UI biasa tidak membatalkan/memblokir
  pemulihan sama sekali (tiga keputusan murni tidak lagi
  menerima playWhenReady); prepare hasil pemulihan
  menghormati playWhenReady=false (buffer termuat, tidak
  memutar sendiri); pembatal hanya stop/next/ganti video.
  onPlayWhenReadyChanged selalu log STubePlayback
  playWhenReady+reason mentah+nama (USER_REQUEST/
  AUDIO_FOCUS_LOSS/AUDIO_BECOMING_NOISY/REMOTE/
  END_OF_MEDIA_ITEM/SUPPRESSED_TOO_LONG/UNKNOWN)+state+
  retryPending+recoveryActive. Coba lagi saat pemulihan
  item sama jalan diabaikan di service (QueuePlayer.prepare
  via PlaybackPolicy.manualRetryAction) dan UI
  (PlayerController.retry): tangga tidak direset, prepare
  tidak diulang; item baru UI tetap PREPARE. Status
  pemulihan jelas: recoveryStatus service -> session extras
  EXTRA_SESSION_RECOVERY_STATUS -> PlayerUiState ->
  teks di bawah spinner ("Memulihkan stream… langkah
  n/4" / "Jaringan terganggu, mencoba lagi… (n/3)"),
  dibersihkan READY/error final/stop/item baru. Test baru
  cobaLagiSaatPemulihanJalanTidakResetTangga +
  namaAlasanPlayWhenReadyUntukLog, test lama pause
  dibalik. Belum jalan lokal, branch CI sesudah vonis
  roxmax. Phone-proof BELUM.
  Latch roxmax: return dini startRecovery (generation/
  stopping/URL basi, exception basi, CancellationException)
  membersihkan retryPending+recoveryStatus+publish lewat
  clearRecoveryLatchIfOwner, hanya bila generasi masih
  pemilik (shouldClearRecoveryLatch + test; generasi lama
  tidak menghapus latch pemulihan baru). Audit grep return
  startRecovery: entry null sebelum latch, basi dibersihkan,
  sukses diterapkan latch sengaja sampai READY/error,
  tangga habis/exception membersihkan. Item baru UI juga
  kini membersihkan retryPending (dulu hanya status).
  Dua call site shouldFallbackFromDash/shouldRetryError
  yang masih membawa playWhenReady lama diperbaiki.

- v0.11.0 CHANNEL B + PLAYLIST LOKAL belum push (pilihan user
  banner kecil + halaman playlist lengkap; verdict roxmax
  scope playlist 2026-12-23). uploaderUrl di VideoItem/
  ResolvedVideo semua jalur extractor (trending/search/related/
  personal copy/cache FeedLoad/riwayat DB v3 nullable+avatar/
  antrean service MediaItems+QueueEntry+PlayerUiState),
  identitas kanonis ID UC, handle cadangan, nama bukan
  identitas (ChannelIdentity murni + test). Kartu lama tanpa
  URL ditekan = resolve video sumber sekali + loading, gagal
  pesan jujur. Halaman channel native B: banner kecil asli
  (kosong = glass), avatar tumpang rata tengah, nama/
  subscriber/deskripsi 2 baris expand, Ikuti lokal putih
  (tabel followed_channels DB v3, label jujur bukan subscribe,
  tanpa bobot ranking), tab Video|Playlist, grid 2 kolom,
  pull-to-refresh, pagination satu request dedup URL/ID,
  error halaman berikut baris Coba lagi daftar utuh, cache
  halaman pertama memori TTL 10 menit, ChannelInfo gagal
  header tetap dari nama/avatar diketahui. API exact
  NewPipeExtractor v0.27.2 diverifikasi artefak JitPack resmi:
  ChannelInfo/ChannelTabInfo (tab dari contentFilters, bukan
  index)/PlaylistInfo/getMoreItems asimetri handler vs url,
  Page opaque, kosong+errors bukan bukti kosong. Detail
  playlist: header thumbnail/judul/channel/jumlah/deskripsi,
  daftar urutan asli bernomor, Putar semua + Acak (shuffle
  sekali tanpa ulang), antrean MANUAL tidak di-rerank,
  autoplay lanjut urutan sampai habis lalu berhenti, halaman
  berikut dimuat latar cap 300 ditambah ekor antrean.
  Miniplayer di atas channel/playlist, back playlist ->
  channel -> asal, tap channel player = minimize dulu.
  Test ChannelIdentityTest belum jalan lokal, branch CI
  sesudah vonis roxmax. Phone-proof BELUM.
  Vonis roxmax v0.11.0 BELUM push, cacat 1-4 diperbaiki:
  tab Playlist tidak macet (LaunchedEffect tab+detail, flag
  loading playlist terpisah pagination, detail gagal = error
  sama tab Video), back bertingkat berlapis (ChannelPage tetap
  ter-compose di bawah PlaylistPage, channel dari playlist di
  atasnya, key menjaga tab/scroll/pagination), grid/list state
  di-key URL channel/playlist, pagination berhenti halaman
  tanpa item baru + errors halaman berikut diperiksa + token
  generasi anti race pull-to-refresh + CancellationException
  rethrow, cap manual queue keras 300. DB_VERSION=3 terbukti,
  uploader_url/avatar ditulis recordPlayStart + dibaca riwayat,
  uploaderUrl semua jalur toItem extractor + cache FeedLoad.
  Race flag roxmax (wajib sebelum merge): flag loadingMore/
  loadingPlaylists (channel + playlist) kini dimiliki generasi
  request pemasangnya (loadingMoreOwner/loadingPlaylistsOwner);
  finally request lama tidak mematikan flag generasi baru, dan
  load() generasi baru melepas flag lama supaya pagination/tab
  Playlist tidak macet menunggu request basi (hasil basi tetap
  dibuang token generasi). Branch review/v0.11.0-channel-playlist
  CI dispatch sebelum merge main.
  Branch CI run 51347537775 commit 04a55dc HIJAU (unit test +
  build signed APK). Tambahan sebelum vonis merge roxmax:
  regex legacy canonicalChannelUrl /c/ + /user/ diperbaiki
  (raw string double-backslash tidak pernah match) + test;
  pagination lapisan tertutup dimatikan (active flag
  ChannelPage/PlaylistPage, state tetap dipertahankan).
  BATASAN DISENGAJA v0.11.0: tumpukan hanya dua lapisan
  channel+playlist; channel A -> playlist -> uploader B ->
  back ke playlist -> back pulang, A tidak dipertahankan
  (channelTarget tertimpa B). Stack sungguhan ditunda,
  bukan keluhan tersembunyi. Saran ditunda: ukuran
  thumbnail/banner/avatar terkecil-cukup, satu sumber
  daftar (detail.videos vs state), cache detail playlist,
  ekstrak test append/cap/guard kosong, semantik TalkBack
  lapisan bawah. Dikerjakan dari saran: verified mati
  dihapus, canonical persempit + test /watch /results /c/
  /user/, cache juga key detail.url, Ikuti anti double-tap.
  Phone-proof BELUM.
  Vonis merge roxmax bersyarat: run branch hijau + dua fix
  kecil ikut ter-CI: onDowngrade kosong (skema aditif,
  rollback APK tidak crash DB) dan guard rebuild antrean
  judul-kosong hanya non-manual (manualOrderArg == null).
- v0.11.1 (2026-12-23): koreksi urutan jujur — v0.11.0
  terlanjur rilis ke main (commit 9fbbecb, CI 51348596374
  hijau, asset 38.974.188 byte) SEBELUM vonis merge bersyarat
  roxmax tiba, jadi dua fix syaratnya TIDAK masuk rilis itu
  (terbukti grep main: onDowngrade 0, guard manual 0).
  v0.11.1 hanya dua fix itu + bump versi: onDowngrade kosong
  di LocalDb (skema v3 aditif, rollback APK ke v0.10.1 tidak
  crash membuka DB / tidak memaksa hapus data) dan rebuild
  antrean judul-kosong di open() hanya bila
  manualOrderArg == null (antrean playlist manual tidak
  di-rerank diam-diam). Review singkat roxmax sebelum push
  branch v0.11.1, branch CI Gradle penuh, baru rilis main.
  Phone-proof BELUM: channel/playlist/Ikuti/migrasi DB v3
  tetap menunggu bukti pemakaian user.
  Koreksi roxmax soal onDowngrade: yang menjalankannya APK
  tujuan turun, jadi v0.11.1 tidak melindungi rollback
  v0.11.0 -> v0.10.1 (APK lama tidak punya kode itu; DB v3
  bisa crash membuka DB, jalan keluar hapus data). Fungsinya
  asuransi ke depan: downgrade kembali ke v0.11.1 aman bila
  DB naik v4. Jangan tawarkan downgrade ke v0.10.1 sebagai
  jalur aman. Vonis roxmax v0.11.1: boleh push branch CI,
  merge/rilis setelah CI hijau.
  Branch review/v0.11.1-fixes commit 5cbd7cc CI dispatch
  51349672158 HIJAU (unit test + build signed APK), vonis
  roxmax boleh merge/rilis setelah hijau terpenuhi.
  Rilis main d87e057 CI 51350424490 HIJAU, asset
  STube-v0.11.1.apk 38.974.188 byte terverifikasi
  (https://github.com/Sahalarbani/stube/releases/tag/v0.11.1).
  Catatan jujur: worker paralel sempat push main 3533e45
  Release v0.11.1 CI 51350289611 hijau lebih dulu; commit
  d87e057 di atasnya hanya menambah catatan STATE branch CI,
  code sama, publish ulang sukses asset ukuran sama.
  Phone-proof BELUM, tidak diinstall ke HP.
- v0.12.0 RILIS A navbar+back LOKAL belum push (urutan roxmax
  disetujui user 2026-12-23 21:18: A navbar+matriks back,
  B guard bocor+refresh varian, C deskripsi, D komentar).
  Gejala HP: di halaman channel klik Profil navbar tidak bisa
  (navbar dirender di atas lapisan, tab berganti di bawahnya).
  Navbar sekarang sembunyi saat channel/playlist terbuka
  (BackPolicy.navbarVisible murni + test), miniplayer offset
  mengikuti showNavbar yang sama. Matriks back resmi satu
  tabel BackPolicy.decide + BackPolicyTest: dialog/sheet ->
  fullscreen -> sheet player -> expanded mini -> search ->
  channelResolving batal -> channelError tutup -> channel
  di atas playlist -> playlist -> channel -> WebFeed
  popup/goBack -> tab non-Beranda pulang Beranda (Riwayat
  tidak lagi keluar aplikasi) -> Beranda keluar. Satu
  BackHandler MainActivity mengikuti tabel; dialog/sheet
  komponen menangani back jendelanya sendiri; WebFeed hanya
  saat tanpa lapisan native. rememberSaveable tab/fullscreen/
  channel/playlist (saver field primitif). Predictive back
  opt-in manifest enableOnBackInvokedCallback (targetSdk 36,
  belum klaim terbukti LineageOS 21 HP user). Phone-proof
  BELUM: back channel mendarat tab asal sama.
- v0.13.0 RILIS B guard bocor+refresh varian LOKAL belum push
  (di atas v0.12.0 Rilis A lokal; urutan roxmax A navbar+back,
  B guard+refresh, C deskripsi, D komentar). Guard bocor
  Nyambung (QueueRanker.isExtremeDurationLeak, aturan umum
  bukan token topik): sekarang <10m, kandidat >20m dan >3x,
  tanpa kata bermakna bersama (generik tidak dihitung),
  bukan channel sama -> dilarang 5 pertama tampil Nyambung
  termasuk teratas beku, turun reserve/bawah; Campuran/
  Untukmu hukuman lunak skor saja. Related tiba tanpa syarat
  adalah akar, jadi relatedRank teratas tidak membatalkan
  guard. QueueResult.diagnostics + log STubeQueue judul+
  sumber+komponen skor (5 pertama + semua kena guard).
  Refresh varian (FeedVariant.kt murni): pool reserve cap 80
  vs tampil 20, refresh lokal instan dari pool, fetch hanya
  pool belum-tampil menipis (<8) / umur >30m, penalti
  baru-tampil (20 teratas sebelumnya dilarang 10 teratas
  berikut selama pool cukup, meluruh 2-3 refresh/~30m),
  jitter deterministik hash(videoId+refreshCount+sesi) pita
  +-3 peringkat, slot eksplorasi indeks 5+11 dari reserve,
  watched/tidak-tertarik buang keras, benih personal 2
  jangkar+2 rotasi (query benih ikut rotasi), trending/
  kategori rotasi sama, pencarian query sama urutan relevansi
  tidak dirotasi, refresh scroll atas. Cache jujur: awal
  cache segera, pull-refresh daftar sekarang tetap tukar
  sekali saat sukses (parsial tidak menukar), gagal penanda
  daftar sebelumnya + cache tidak ditimpa, cache hanya varian
  sukses + pool (#pool) + meta rotasi (#variant). Impresi
  hanya yang tampil (bukan reserve). Log STubeFeed overlap
  Top10 tiap varian. Test baru FeedVariantTest (11) +
  QueueLeakGuardTest (5, termasuk DJ slowed ~4m vs Secret
  Wars Bedah Lore 23:12 relatedRank 0 tidak 5 pertama).
  Validator sintaks app/src hijau (2 advisory collectAsState
  lama). BELUM: CI/unit test Gradle, phone-proof refresh
  varian + guard di HP, push (menunggu vonis roxmax B).
  Vonis roxmax v0.13.0: boleh branch CI; dua syarat merge
  diterapkan sebelum branch: (1) display 20 bukan regresi —
  sebelumnya Beranda tampil puluhan kandidat ranked, sekarang
  FeedVariantResult.reserve (sisa pool terurut) di-append 20
  tiap scroll mendekati bawah sampai pool habis, reserve
  dibersihkan saat daftar diganti non-varian, Tidak tertarik
  ikut membuang reserve; (2) impresi dibatasi sekali per
  video per sesi aplikasi (impressionRecordedIds), refresh
  berulang tidak meracuni penalti ignored; append reserve
  yang benar-benar di-scroll mencatat impresi sesi itu juga.
  Test reserve ditambah (20+40=60 tanpa duplikat).
  Vonis roxmax B: boleh branch CI. Dua syarat merge sudah
  ada di code (paket ringkasan melewatkannya): tampil awal
  20 + append reserve 20 saat scroll dekat bawah sampai
  pool habis (bukan regresi scroll), impresi sekali per
  video per sesi (recordImpressionsOncePerSession).
  CI branch pertama 51356646288 MERAH 2/114 test, audit pola:
  (1) guard bocor hanya fase tampil, display ketat <5 membuat
  bocor masuk reserve posisi putar <5 — guard kini 5 pertama
  urutan putar semua fase/pelonggaran, kecuali pool habis
  total selain bocor (ekor reserve daripada autoplay kosong);
  (2) test inti relevansi menuntut 10/10 inti di 20 pertama,
  mustahil bersama larangan 10 atas + 2 slot eksplorasi
  (maks 9), bukti simulasi 9/10 — test diluruskan >=8 + 5
  teratas inti tetap tampil.
  CI branch 51357329474 merah 1/114 (ekor bocor masuk tampil
  pool tipis) -> desperateLeakToReserve hanya fase reserve.
  Branch review/v0.13.0-guard-refresh commit affd142 CI
  51357842400 HIJAU (unit test + build signed APK). Dua syarat
  merge roxmax (append reserve scroll, impresi sekali per
  sesi) terpenuhi di code yang ter-CI. Rilis main v0.13.0.
  Phone-proof BELUM: overlap log antar-refresh, refresh
  terasa ganti komposisi, append scroll, Nyambung tidak
  bocor video panjang asing 5 pertama.
- v0.14.0 RILIS C deskripsi LOKAL belum push (urutan roxmax
  A navbar+back, B guard+refresh, C deskripsi, D komentar).
  API exact NewPipeExtractor v0.27.2 diverifikasi artefak
  JitPack resmi (review/stube-deskripsi-komentar-api.txt):
  StreamInfo.description objek Description? (HTML YouTube,
  wajib ?.content), likeCount -1 tak tersedia, uploadDate
  DateWrapper?, TIDAK ada comment count di StreamInfo.
  Nol request tambahan: description/likeCount/uploadDateMs
  dari StreamInfo resolve yang sama, ikut ResolvedVideo ->
  extras MediaItems -> QueueEntry -> PlayerUiState tiga jalur
  (play manual, transisi antrean service, resync) agar
  next/autoplay tidak tertinggal deskripsi lama. Cap 10.000
  char extras sesi. Description.kt murni: stripHtml bersama
  (ChannelRepo ikut, line break jaga, entitas, link teks
  biasa), timestamp parse, tanggal relatif Indonesia.
  UI blok glass bawah baris uploader: meta relatif + like
  (sembunyi bila -1), preview 2 baris ketuk expand/tutup,
  reset per URL, timestamp teks penuh aksen merah ketuk =
  seek, kosong total blok tidak tampil. Tombol komentar
  TIDAK dipasang mati di C; menyusul sheet D sesudah mockup
  visual user. Test DescriptionTest 4. Phone-proof BELUM.
  Audit lanjutan v0.14.0: @OptIn ExpandedPlayer yang tertimpa
  blok deskripsi dipulihkan (compile error ModalBottomSheet),
  timestamp menit>59 + guard luar-durasi + tolak abc1:23,
  stripHtml entitas numerik/blok div-li, cap ter-log, cabang
  error play() + transisi item-sama ikut segarkan field baru.
  Test 6, validator hijau. Tetap LOKAL belum push/phone-proof.
  Vonis roxmax v0.14.0: boleh branch CI. Syarat merge tap
  timestamp toggle eksplisit diterapkan: Column tidak lagi
  clickable; preview ketuk = expand, meta + baris
  selengkapnya/Tutup = toggle, teks penuh hanya timestamp
  seek (tap teks lain tidak toggle, tidak bergantung urutan
  konsumsi tap anak/induk). Konfirmasi recovery: bukti HP
  v0.11.0 2026-12-23 21:03 WIB 403 posisi 54,8 dtk, tangga
  langkah 1/4, pulih sesudah 1 langkah = recovery 403
  phone-proof parsial (satu kasus), bukan jaminan semua 403.
- v0.15.0 RILIS D komentar LOKAL belum push (user pilih
  kartu preview ketuk muncul semua seperti YouTube ori
  2026-12-23 22:16, bukan pill bottom sheet A). API exact
  v0.27.2 terverifikasi (review/stube-comments-api-v0272.txt):
  CommentsInfo.getInfo(url watch)/getMoreItems(info,page),
  isCommentsDisabled, getCommentsCount (-1 mati, 0 bisa
  gagal hitung -> label angka hanya >0), item id/teks
  Description/avatar/like/reply/pinned/hearted/owner/
  edited/tanggal teks/streamPosition. StreamInfo tanpa
  jumlah komentar: preview fetch halaman pertama di latar
  1,5 dtk sesudah player tampil (tidak menahan ekstraksi/
  playback), kartu preview bawah deskripsi (header jumlah
  sesudah fetch + komentar teratas 2 baris), ketuk = sheet
  overlay sendiri 82% video tetap terlihat di atas, back
  lewat matriks BackPolicy.playerSheetOpen sungguhan
  (CLOSE_PLAYER_SHEET handler utama), scrim/geser header/
  tombol tutup. Pagination scroll dekat bawah satu request,
  dedup id, kosong+errors baris Coba lagi daftar utuh,
  tanpa item baru berhenti (anti loop), cache per video
  10 mnt item terakumulasi. Balasan jumlah saja + tap
  komentator tahap 2. Timestamp komentar ketuk seek+tutup.
  Ganti video: sheet tutup + fetch batal (key URL).
  Test CommentsMergeTest 4. Phone-proof BELUM.
  Vonis roxmax v0.15.0: boleh branch CI; dua syarat merge
  diterapkan sebelum branch: (1) preview mengalah related —
  fetch latar menunggu queueBuilding selesai (poll 500ms,
  batas 20 dtk sejalan deadline related, log
  STubeComments preview mengalah related), ketuk kartu
  manual tetap fetch langsung; (2) cache batas item —
  CommentsMerge.MAX_ITEMS=300, append/first/store terpotong
  di batas, pagination berhenti di batas (shouldLoadMore
  itemCount), test cap ditambah (CommentsMergeTest 5).
  Branch review/v0.15.0-komentar commit 1781465 CI dispatch
  51367349436 HIJAU (guard + unit test + build signed APK).
  Dua syarat merge roxmax terpenuhi di code ter-CI.
  Rilis main v0.15.0. Phone-proof BELUM: preview terisi
  tanpa mengganggu related, ketuk sheet semua, scroll
  pagination, back tutup sheet bukan minimize, komentar
  mati pesan jujur.

- v0.16.0 IMMERSIVE + GESTURE PLAYER (screenshot user
  2026-12-25: status bar tidak hilang di fullscreen).
  Akar terverifikasi code: fullscreen lama hanya ganti
  orientasi (LaunchedEffect requestedOrientation) +
  layout weight/statusBarsPadding dilewati; tidak ada
  WindowInsetsController/systemUiVisibility di seluruh
  code, jadi system bars tidak pernah disembunyikan.
  Sekarang applyImmersive satu jalur: fullscreen +
  expanded + tanpa dialog/sheet = hide systemBars
  (status+nav) BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE +
  cutout SHORT_EDGES; keluar/back/minimize/stop/dialog
  kualitas-update-pengaturan = show lagi; onResume
  terapkan ulang; dispose komposisi show. Edge-to-edge
  setDecorFitsSystemWindows(false) di onCreate, padding
  inset Compose yang menjaga jarak non-fullscreen.
  Gesture satu detector transform di kotak video
  (PlayerGestures.kt murni + PlayerGesturesTest 7):
  pinch zoom 1-4x focal centroid + pan dibatasi tepi,
  pinch balik <=1,05 snap reset, indikator glass
  "Zoom N%"; geser vertikal kiri 30% kecerahan jendela
  aplikasi (bukan Settings.System, min 2% anti layar
  hitam, nilai asli dipulihkan saat player ditinggal),
  kanan 30% volume STREAM_MUSIC tanpa panel sistem,
  indikator glass persen+track hilang 900ms; tengah
  pan saat zoom, non-fullscreen geser turun melewati
  ambang = miniplayer langsung. Konflik dijaga: tap/
  double-tap seek detector terpisah tetap, drag
  horizontal diabaikan gesture ini, seek bar + tombol
  anak overlay mengonsumsi sentuhannya sendiri, zoom
  hanya permukaan video (kontrol normal), reset zoom
  per video baru. Geser turun dari tepi kiri/kanan kini
  kecerahan/volume, bukan miniplayer (tengah tetap).
  Reviewer roxmax DICABUT user 2026-12-24 permanen:
  tidak kirim review, branch CI langsung. Phone-proof
  BELUM: bar hilang fullscreen + swipe tepi sesaat,
  back/dialog bar kembali, pinch zoom/pan/reset,
  volume/kecerahan + indikator, double-tap seek +
  seek bar + swipe turun tengah tidak regresi.
  CI branch 51752708222 merah: RectangleShape salah
  package (foundation.shape, benar ui.graphics);
  satu-satunya unresolved, import lain lolos.
  Branch review/v0.16.0-immersive-gesture commit
  16c5e58 CI dispatch 51752988133 HIJAU (guard +
  unit test termasuk PlayerGesturesTest + build
  signed APK). Rilis main v0.16.0.

- v0.17.0 MODE LIVE TIKTOK + PiP (user 2026-12-25: sering
  live TikTok, STube background musik; koreksi PiP bisa
  off/on di Pengaturan DEFAULT NONAKTIF). Audit audio focus:
  lama setAudioAttributes(USAGE_MEDIA/MUSIC, handle=true) =
  duck transient-can-duck, pause transient/permanen, resume
  hanya transient; becoming-noisy nyala; WAKE_MODE_NETWORK;
  foreground MediaSessionService. Sekarang toggle "Mode
  live / background musik" (Pengaturan + pill player,
  persist live_mode, default mati): nyala =
  handleAudioFocus=false di service (custom command
  SET_LIVE_MODE package sendiri + pref dibaca service saat
  dibuat), aplikasi lain/mic tidak mem-pause permanen,
  STube tidak merebut fokus/mic, sisa duck dipulihkan
  volume 1. Becoming-noisy tetap nyala (headset cabut =
  pause). PiP sungguhan: toggle Pengaturan pip_enabled
  default MATI persist, mati = tidak pernah auto-PiP
  (background audio tetap). Nyala + player expanded +
  playWhenReady + belum ended: API31+ setAutoEnterEnabled,
  API29-30 onUserLeaveHint enterPictureInPictureMode;
  aspect ratio video asli dijepit 0,418-2,39 (PipPolicy
  murni + test), sourceRectHint rect permukaan video,
  RemoteAction play/pause + next (enabled ikut antrean),
  UI PiP hanya PlayerSurface (cabang render, bukan early
  return demi hook order), keluar PiP restore expanded/
  fullscreen/orientasi, tutup PiP (lifecycle CREATED) =
  stop jujur. Immersive lepas di PiP. Android 10-16:
  minSdk 29 targetSdk 36, PiP API26+; terbukti fisik baru
  Android 14 HP user. roxmax dicabut permanen, tanpa review.
  Phone-proof BELUM: PiP off default tidak melayang, on =
  home melayang + kontrol + tutup stop + expand restore,
  mode live berdampingan TikTok tidak pause/rebut mic,
  background/screen-off/panel tidak regresi.
  CI branch 51799256018 merah: onGloballyPositioned
  sourceRect nyangkut di sheet komentar (replace pola
  graphicsLayer pertama), context di sana bukan Context;
  dipindah ke kotak video ExpandedPlayer (graphicsLayer
  dragDown+alpha). Pola: edit generik wajib jangkar unik.
  Branch review/v0.17.0-live-pip commit dda86a1 CI
  dispatch 51799527349 HIJAU (guard + unit test termasuk
  PipPolicyTest + build signed APK). Rilis main v0.17.0.

- v0.17.1 FREEZE SEMU ERROR UNPLAYABLE (bukti HP user
  2026-12-25 22:10 screenshot + log DevMCP: v0.17.0 terpasang,
  TIDAK ada ANR/crash STube di log; user force-stop berulang
  22:09:51/22:10:49/22:11:10; error UNPLAYABLE tidak ter-log
  sama sekali). Akar dari code: open() gagal resolve menulis
  state error FEED, cabang Beranda mengganti seluruh daftar
  video dengan layar error penuh + Coba lagi refreshFeed,
  pesan extractor Inggris mentah; currentVideo/antrean sudah
  diganti video gagal sebelum resolve. Terasa freeze walau
  proses hidup, juga tanpa miniplayer (klarifikasi user).
  Perbaikan: VideoOpenError murni + test mengklasifikasi
  UNPLAYABLE/privat/umur/hak cipta/tanpa stream = permanen
  pesan Indonesia jujur, jaringan = bukan permanen. Error
  buka video selalu openError: dialog di atas daftar utuh di
  luar player (Tutup/back pilih lain, Coba lagi hanya bukan
  permanen), banner player expanded tetap. Daftar feed tidak
  disentuh; video permanen dibuang dari daftar tampil/reserve;
  antrean video gagal dibatalkan (generation+job), currentVideo
  dipulihkan ke player lama bila masih itu, tanpa player lama
  dikosongkan. Log STubeExtract gagal url+permanen+sebab.
  Autoplay antrean: entri permanen gagal di service dibuang
  (PlaybackQueue.dropNext + test) dan lanjut entri berikut
  maks 5 skip, sesudah itu error jujur; next manual error di
  tempat, entri permanen tetap dibuang dari kepala antrean.
  Anti-nyangkut: load feed/refresh lokal mati exception tidak
  lagi meninggalkan feedRefreshing=true abadi (invokeOnCompletion
  generasi sama) yang menolak Coba lagi selamanya.
  Phone-proof BELUM: video kartun UNPLAYABLE tampil dialog
  Indonesia daftar tetap bisa dipilih, tanpa miniplayer dan
  dengan miniplayer, autoplay melewati video mati.
  Tambahan bug kualitas manual (user 2026-12-25): pilih
  1080/720 tidak berubah. Bukti log HP 22:13:19 manual
  1080, reps DASH [144..1080], cap selector 1080, kualitas
  AKTUAL tetap 720. Akar: manual dulu hanya MAKSIMUM cap
  selector, adaptasi DASH bebas memilih di bawahnya.
  Sekarang manual = KUNCI persis (min+max selector sama)
  di switchQuality, play awal, dan transisi antrean service;
  kunci dipetakan ke rep yang ada di MPD
  (PlaybackPolicy.effectiveLockHeight + test, pilihan di
  luar grup codec turun rep terbesar di bawahnya, bukan
  tanpa track). Auto membersihkan kunci lalu cap adaptif;
  auto turun buffering tetap cap saja. Sheet kualitas
  menampilkan aktual + keterangan manual terkunci.
  Progressive manual tetap format persis setMediaItem.
  Phone-proof BELUM: manual 1080 aktual naik 1080, turun
  720 aktual 720, Auto lepas kunci.

- v0.18.0 FREEZE UI (analisis HP 2026-12-26: gfxinfo
  2315 frame 69,46% janky, median 32ms, slow UI thread
  729, GC 8-18MB berulang; musik jalan = service sehat,
  UI macet. Kronologi user 01:32: musik lama miniplayer,
  tap DJ BRAVY X IBOT13, indikator Membuka video macet).
  Akar tap: open() guard opening=true menolak SEMUA tap
  berikutnya, resolve await TANPA timeout, tanpa batal;
  extractor memang IO tapi opening mengunci UI. Sekarang
  tap lain membatalkan resolve lama (generation guard,
  hasil basi tidak diputar), timeout UI 25dtk pesan
  jaringan jujur + Coba lagi, tombol Batal di indikator,
  back = CANCEL_OPENING di BackPolicy+test, musik lama
  tetap jalan. Posisi player dipisah StateFlow sendiri:
  refresh 500ms tidak lagi copy PlayerUiState root
  (seek bar/miniplayer saja yang collect). Thumbnail:
  ImageCache memori LRU 24MB + disk 32MB + downsample
  maks 720px + Call.cancel saat item keluar komposisi.
  FeedCache tulis JSON thread latar berurutan, parse
  di-cache memori, load antrean di IO. Phone-proof
  BELUM: tap video saat musik jalan tidak macet, Batal/
  back membuka, scroll feed lebih ringan, gfxinfo ulang
  sesudah update (target janky turun dari 69%).
  Tambahan kartun UNPLAYABLE: pola user semua kartun
  gagal lagu bisa, dugaan kuat made-for-kids ditolak
  client extractor (log buffer HP tidak memuat URL
  kartun gagal terbaru, tidak diklaim per video).
  Fallback resmi: dialog error tombol Putar lewat web
  = WebFallbackScreen WebView sesi login sama, watch
  tidak dicegat khusus fallback, musik native di-pause,
  tombol Buka YouTube eksternal, back WebView lalu
  tutup. Bukan impersonasi Kids/bypass umur.

- v0.18.1 DIALOG ERROR MATI (bukti HP 2026-12-26 01:55
  screenshot + log DevMCP: v0.18.0 terpasang 01:52:56,
  UNPLAYABLE videoId=5aY_P4-xX00 01:55:02, dialog Video
  tidak bisa diputar tampil, tombol Putar lewat web/Tutup
  tidak merespons kata user, musik miniplayer jalan,
  playWhenReady toggle berulang 01:55:11-01:55:43 di log,
  TIDAK ada ANR/crash, user force-stop 01:56:39, gfxinfo
  proses baru janky 35,9% median 40ms). Sebab persis
  jendela AlertDialog tidak terbukti; yang terbukti
  sentuhan sampai activity tapi tombol dialog tidak
  bekerja. Perbaikan: error buka video jadi overlay SATU
  jendela (scrim ketuk tutup, kartu menelan ketuk, tombol
  besar, log STubeExtract tiap aksi), back ditutup
  BackHandler utama khusus overlay ini. Phone-proof
  BELUM: kartun gagal, Tutup/Putar lewat web/back/scrim
  merespons, miniplayer tidak kena sentuh di baliknya.

- v0.18.2 UPDATE PARALEL (keluhan user speed in-app update
  kadang lemot kadang kencang; audit: satu koneksi TCP ke
  GitHub Releases, batal/gagal menghapus .part). Sekarang
  probe Range 1 byte: 206 = 4 potongan paralel resume per
  potongan (meta versi+ukuran+URL, batal/gagal potongan
  disimpan, lanjut dari byte tersimpan), 200 = Range tidak
  didukung, badan probe jadi unduhan tunggal. Panel
  menampilkan speed MB/dtk-KB/dtk (EMA). Verifikasi ukuran
  + SHA-256 digest asset GitHub bila ada (download dan
  verify), hash tidak cocok = file dibuang pesan jujur.
  DownloadChunks.plan + digest ter-unit-test. Phone-proof
  BELUM: update dari v0.18.1 speed tampil, batal lalu
  lanjut resume, speed dibanding sebelumnya.

- v0.18.3 OVERLAY ERROR FREEZE LAGI (bukti HP 2026-12-26
  02:18 screenshot + log DevMCP: v0.18.2 terpasang 02:17:40,
  UNPLAYABLE Lvr7BPOeySM 02:18:05, tombol Tutup/Putar lewat
  web TER-LOG tertekan berulang 02:18:07-02:18:32 dan
  playWhenReady toggle tiap klik web, tapi overlay tidak
  hilang, fallback web tidak pernah buka (log fallback web
  buka kosong), user force-stop 02:18:37. Log: STubeApp
  method exceeds compiler instruction limit 16594 = root
  monolit tidak ter-JIT). Akar: openError dibaca root
  (immersive/BackPolicy/parameter ExpandedPlayer/overlay),
  klik menginvalidasi seluruh root, gambar baru tidak
  selesai. Perbaikan: OpenErrorState holder terpisah di
  OpenErrorOverlay.kt, root hanya menulis tidak membaca;
  overlay+fallback web composable kecil zIndex 10/11 di
  atas miniplayer (sentuh tidak tembus), BackHandler
  sendiri terdaftar sesudah handler utama. Putar lewat web
  TIDAK toggle musik: PlayerController.pauseIfPlaying
  eksplisit hanya sesudah onPageFinished pertama web
  (onPageReady sekali, AtomicBoolean); web gagal/lambat
  musik tetap jalan. Banner ExpandedPlayer membaca holder
  langsung. Phone-proof BELUM: kartun gagal Tutup langsung
  hilang, Putar lewat web halaman tampil musik pause
  sekali, klik berulang tidak toggle, back/scrim tutup,
  miniplayer tidak kena sentuh di balik overlay.

- v0.18.4 OPENING FREEZE (bukti HP 2026-12-26 03:56-03:58
  v0.18.3: kill app, buka lagi 03:56:17, klik Doraemon
  resolve gagal UNPLAYABLE 6BzpxvD-Y24 ter-log 03:56:29
  tapi screenshot indikator Membuka video+Batal tetap
  tampil tanpa dialog/miniplayer, force-stop user
  03:57:23; proses berikut gagal I081UhiiG1U 03:57:52,
  klik Putar lewat web ter-log 4x 03:57:54-55 dan Tutup
  5x 03:57:59-03:58:46, overlay tetap tampil, proses
  hidup tanpa ANR; gfxinfo janky 79-83% median 34-36ms
  p99 950-1250ms; ping 1.1.1.1 0% loss avg 33ms =
  bukan jaringan mati). Akar pola sama overlay: state
  opening dibaca root (BackPolicy/LaunchedEffect/
  indikator di Column feed) + antrean dibangun paralel
  sebelum resolve sukses sehingga video UNPLAYABLE
  tetap membayar ranking/related search/log saat dialog
  harus tampil + resolvedDeferred scope.async tidak ikut
  dibatalkan Batal/timeout/tap lain + sourceScope antrean
  lepas tidak dibatalkan saat queueJob mati. Perbaikan:
  OpeningState holder terpisah OpeningOverlay.kt (root
  hanya menulis, BackHandler sendiri, zIndex 9), antrean
  dibangun SESUDAH resolve sukses (related tetap cache
  StreamInfo sama), openingDeferred dibatalkan eksplisit,
  sourceScope ikut mati bersama queueJob, log membuka
  mulai/selesai/batal. Phone-proof BELUM: klik Doraemon
  indikator hilang dialog tampil, Tutup langsung hilang,
  Putar lewat web halaman tampil, Batal/back jalan.

- v0.19.0 FREEZE AKAR (2026-12-26): bukti HP v0.18.4
  terpasang 04:18:52, klik Upin&Ipin resolve UNPLAYABLE
  gagal 228ms 04:20:55 tapi UI freeze geser tidak mau;
  gfxinfo 38 frame janky 73,68% median 44ms p90 900ms
  p99 1700ms, GC 23MB. Akar pola: tap open() menulis
  currentVideo+queue+manual* state root monolit 6.653
  baris sebelum resolve -> recompose+draw feed penuh;
  feed tetap ter-compose di bawah search/channel/
  playlist/expanded; variantDisplay+merge pool di main;
  ticker loading menulis state root tiap detik; belasan
  thumbnail+avatar fetch/decode bersamaan avatar ikut
  720px; cek update berebut cold start. Perbaikan:
  state root hanya ditulis sesudah resolve SUKSES
  (gagal/batal root tidak berubah), loadJob feed
  dibatalkan saat opening, feed/riwayat tidak
  ter-compose saat lapisan atas aktif, variant di
  Dispatchers.Default, ticker milik SkeletonList,
  ImageCache semaphore 3 + avatar maks 128px/thumb
  640px, cek update tunda 8 dtk. R8/baseline profile
  TIDAK diaktifkan tanpa bukti HP (risiko extractor).
  Phone-proof BELUM.

- v0.20.0 REFACTOR STRUKTURAL (user 2026-12-26: buat ulang
  pakai standar skill android-compose-builder + referensi).
  Skill + 6 referensi dibaca penuh; PRD/STATE diaudit.
  MainActivity 6.644 -> 1.384 baris per bagian CI hijau:
  (1) komponen pisah SearchScreen/HistoryScreen/VideoCard/
  CommentsUi/PlayerScreen/MiniPlayerUi/Components;
  CI 51851347428 merah slice CommentsUi menyisakan @OptIn
  yatim, diperbaiki, 51851641371 hijau.
  (2) root tidak collect PlayerUiState penuh: hanya flow
  sempit mode/url/ended/playing/liveMode distinct;
  PlayerLayer collect sendiri; PiP params collect di efek;
  CI 51852087316 hijau.
  (3) STubeHolder (AppHolder.kt) state+logika feed/queue/
  opening/channel/update; saveable tab/fullscreen/channel/
  playlist tetap root diteruskan MutableState; opening satu
  aktif (tap lain batalkan lama, loadJob feed dibatalkan);
  CI merah pola import ganda/Categories private/homeListEpoch/
  playerMode/SearchHistoryStore.load, diperbaiki semua,
  51852966286 hijau.
  (4) HomeLayer (FeedScreen.kt) render feed/search/history/
  channel/playlist membaca holder langsung; CI merah named
  argument terprefix holder, diperbaiki, 51853709664 hijau.
  (5) DialogLayer (Dialogs.kt) pengaturan+update.
  Fitur/data/signing/update/logo user dipertahankan, tidak
  ada perubahan perilaku yang disengaja. Target gfxinfo:
  janky turun dari 69%, median mendekati 16ms, high input
  latency turun; BELUM terbukti HP, ukur sesudah update.
  Phone-proof BELUM.
- v0.21.0 (2026-12-26): pecah semuanya tanpa terkecuali atas
  perintah user. Semua file Kotlin main+test di bawah 600 baris
  (terbesar HolderQueueBuild 599), 82 file main. PlaybackService
  1983->583, PlayerScreen 1738->504, AppHolder 1724->372,
  MainActivity 1384->467, PlaybackController 1113->591,
  QueueRanker 1110->361, ChannelPage 1093->596, LocalDb 954->220,
  AppRoot 933->558, Updater 778->344, FeedScreen 729->477,
  WebFeed 709->439, CommentsUi 693->455, PersonalFeed 628->398,
  QueueRankerTest 971->532. Metode kelas raksasa jadi extension
  file per tanggung jawab, composable raksasa dipisah
  VideoBox/Overlay/Below/SettingsSheet, efek root dipisah
  AppEffects/AppPlayerEffects. Guard CI MediaController
  disesuaikan ke direktori. Fitur/data/signing/logo/update
  dipertahankan, tanpa perubahan perilaku disengaja.
  Phone-proof belum: update in-app, klik kartun, geser feed,
  player/miniplayer, gfxinfo janky vs 69%.
