# Phase 219a — Equalizer & kartu Sedang diputar
- `EqPresets` (logika murni, ada `EqPresetsTest`): 7 preset + Kustom, 5 pita, ±12 dB, pemetaan ke pita perangkat.
- `MusicEqualizer`: Equalizer + BassBoost bawaan Android di sesi audio MediaPlayer; pengaturan di prefs `kx_eq`.
- `MusicPlaybackService`: `ACTION_EQ`, `isRunning()`, efek dipasang di `playCurrent()` dan dilepas di `releasePlayer()`.
- `GameScreens.musicScreen()`: kartu "Sedang diputar" + kartu Equalizer; potret = tumpuk, lanskap = 2 kolom (flag `land`).
- Belum: panel Audius, overlay musik mengambang (cek potret/lanskap), belum dikompilasi/dites di HP.

## 219b — KeeyX.Musik & Audius
- `KxMusikLogo` (+ `LogoFx` murni, `LogoFxTest`): wordmark "KeeyX.Musik", X mengikuti warna tema (`ui.ACCENT`), disambar petir tiap 3,8 dtk (kilat berkedip, kilau, percikan). Mode hemat (`KxPerf.lite`) = statis.
- Header: tab Pengaturan > Musik memakai logo itu (potret: ganti nama klub + kicker "PEMUTAR MUSIK"; lanskap: ganti lambang di bilah atas).
- `AudiusApi` (+ `AudiusApiTest`): cari / trending lewat `https://api.audius.co/v1`, `app_name=KeeyX`; lagu digembok/tak bisa di-stream dilewati. Antrean memakai `.../tracks/{id}/stream` dengan judul di fragment URI.
- `MusicPlaybackService`: hanya URI https host `audius.co` yang boleh masuk antrean; fragment dibuang sebelum `setDataSource`.
- `GameScreens.audiusCard()`: kotak cari, tombol Cari/Trending, daftar hasil, ketuk = putar semua hasil mulai dari lagu itu.
- Belum dites: jaringan Audius (lingkungan tanpa internet), belum dikompilasi.

## 219c — Sampul album, kaset, lirik (offline + Audius)
- `MusicNow`: satu sumber "lagu sekarang" (judul, artis, sampul, lirik). Offline: `MediaMetadataRetriever` (tag + gambar tertanam). Audius: judul/artis/URL sampul dibawa di fragment URI antrean (`judul~artis~urlSampul`), sampul diunduh https (maks 4 MB).
- Lirik: LRCLIB (`lrclib.net/api/get`, lalu `/api/search`); LRC bertanda waktu dipakai bila ada, jika tidak teks biasa. `Lrc` murni + `LrcTest`.
- `MusicPlaybackService.positionMs()` untuk menyinkronkan baris lirik.
- `KxCassetteView`: kaset dengan label berisi sampul album (cadangan: X tema), reel berputar saat diputar (statis di mode hemat).
- `NowPlayingPanel`: kaset + judul + lirik 5 baris; potret = tumpuk, lanskap = 2 kolom. Dipakai kartu "Sedang diputar".
- Popup overlay (`MainActivity`): sampul dari `MusicNow` (offline + Audius), judul "artis – judul", baris lirik aktif.
- Catatan privasi: judul/artis dikirim ke lrclib.net untuk mencari lirik.
- Belum dikompilasi/dites di HP; jaringan (Audius, LRCLIB) belum dicoba.
