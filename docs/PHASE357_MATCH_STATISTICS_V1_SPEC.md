# PHASE357 — KeeyX Match Statistics v1

**Status:** Core snapshot persistence, archive UI, season aggregation, and provenance safeguards are integrated on `KeeyX-Update`; final CI verification for the latest audit fixes is pending.  
**Branch:** `KeeyX-Update`  
**Scope:** Native Android Java match report and match-statistics persistence. No changes to `main`.

## 1. Product goals

- Present a complete, readable post-match report for X LEGACY and any other mode only where its own match engine/data contract supports it.
- Keep match facts traceable to the match simulation or live-play engine.
- Persist a versioned snapshot for completed matches so a report can be reopened consistently.
- Never mix Offline save statistics with server-authoritative Online League or All Rank statistics.
- Preserve existing match flow, results, career records, and `.Xsave` compatibility.

## 2. Report navigation

Use five native tabs:

1. **Overview** — score, teams, result, possession, shots, shots on target, passes/accuracy, corners, and Man of the Match.
2. **Attack** — goals, total shots, on-target/off-target/blocked shots, xG, corners, offsides, fouls won, free kicks, penalties, and shot map where event coordinates exist.
3. **Passing** — attempted/accurate passes, pass accuracy, key passes, through balls, long balls, crosses and successful crosses.
4. **Defense** — tackles/successful tackles, interceptions, clearances, blocks, recoveries, duels, possession lost, and goalkeeper statistics.
5. **Players** — player rating, minutes, goals, assists, shots, passing, defensive contributions, fouls/cards, and goalkeeper actions where tracked.

The Overview tab must remain useful when advanced event data is unavailable. Tabs/rows with no supported data should be hidden or explicitly marked unavailable, not populated with estimates.

## 3. Metric catalogue and provenance

### Match overview
- Possession percentage
- Total shots; shots on target; shots off target; blocked shots
- Goals; corners
- xG (only if a documented chance-quality model exists)
- Offsides, fouls, yellow/red cards, free kicks and penalties (only when match events are recorded)

### Passing
- Pass attempts, completed passes, pass accuracy
- Key passes, through balls, long balls, crosses, successful crosses
- Derived accuracy = completed passes / pass attempts × 100; show unavailable when attempts are zero or data is missing.

### Defense
- Tackles and successful tackles
- Interceptions, clearances, blocks, ball recoveries
- Aerial/ground duels won (only if attempts and wins are recorded)
- Possession lost

### Goalkeepers
- Saves, goals conceded, clean sheet
- Save percentage (only with a valid shots-on-target-against denominator)
- Punches, high claims and penalties saved only when explicitly tracked.

### Player report
- Rating, minutes played, goals, assists, shots, shots on target
- Passes attempted/completed, key passes
- Tackles, interceptions, recoveries, duels won, possession lost
- Fouls and cards; goalkeeper saves/conceded where applicable
- Distance covered only if the engine records player movement over time.

### Analysis visuals
- Shot map requires recorded shot coordinates.
- Heat map requires recorded player positions over time.
- Passing map requires recorded pass start/end coordinates.
- Match momentum requires timestamped events or periodic match-state samples.
- First/second-half splits require event timestamps or reliable period counters.

## 4. Data rules

Every displayed metric must have one provenance class:
- **ACTUAL:** directly counted by the match engine/event stream.
- **DERIVED:** deterministic formula over actual persisted values; document the formula and denominator.
- **UNAVAILABLE:** not recorded, invalid, or not supported by that match version.

Do not use zero as a substitute for missing data. Preserve a distinction between a real zero and unavailable/null. Do not backfill historical matches with invented or inferred values. Historical reports without a statistics snapshot show “Statistik tidak tersedia untuk pertandingan ini.”

## 5. Persistence contract

Introduce a versioned match-statistics snapshot associated with a stable match/game ID:
- schema/version
- match ID, mode, season/competition and round identifiers where available
- home/away team IDs and final score
- capture timestamp and engine/statistics source version
- team-level metrics
- player-level metrics keyed by stable player ID
- event/coordinate data only when actually emitted by the engine
- explicit availability/provenance metadata for each metric group

Write the snapshot atomically with the completed match result, or use a recoverable transaction/outbox pattern so result and stats cannot silently diverge. A failed stats write must be visible and recoverable; it must not fabricate a successful report. Keep Online data server-authoritative and separate from Offline `.Xsave` data. Do not store Online competitive results as trusted client-authored facts.

## 6. Existing-source audit baseline

The current audit found:
- `MatchStats` already counts possession, shots, on-target shots, passes/completions, tackles, saves, corners, goals, and several player counters.
- `PlayMatch` and `LiveMatchSim` expose in-memory `MatchStats` for the current report.
- `MatchDay.playNextRound` persists the result and limited user/CPU player data, but the audit did not find a persisted complete team/player MatchStats snapshot in the played-match ledger.
- `SeasonData` reads existing played-match and player records; no complete persisted match-statistics ledger was verified.
- Therefore, the current report can display in-session counters, but reopening a historical match with the full report is not yet proven.

This is an audit baseline, not a claim that every field above is implemented.

## 7. Implementation order

1. Re-audit all match result paths: live play, skip/simulation, CPU fixtures, abandoned/interrupted matches, and match completion.
2. Define and test the versioned statistics snapshot and stable match ID.
3. Persist only metrics actually emitted by each path; distinguish unavailable from zero.
4. Add backward-compatible loading for old matches with no snapshot.
5. Build the five-tab native UI using the same snapshot model.
6. Add tests for formulas, missing data, duplicate writes, atomicity/recovery, old-save compatibility, and mode isolation.
7. Verify Gradle build, unit tests, and portrait/landscape device rendering before marking complete.

## 8. Acceptance criteria

- A completed match can be reopened with exactly the statistics captured at completion.
- Live-play and simulation paths never silently report different definitions for the same metric.
- Missing/unsupported data is labelled unavailable, never fabricated.
- Historical matches without snapshots remain readable and are not assigned fake stats.
- Offline `.Xsave`, Online League, and All Rank data remain isolated.
- Existing match results, career totals, player identities and save compatibility are preserved.
- UI is native Android Java; no WebView/HTML/JavaScript UI is introduced.

## 9. Current status

Specification approved and recorded. No match-statistics implementation or test result is claimed by this document.
## 10. Jalur pertandingan — audit lanjutan

### A. Skip / simulasi hasil
- `MatchDay.playNextRound(repo, null, tactics)` menghitung seluruh fixture pekan dengan `MatchEngine.play(...)` dan menyimpan skor, daftar gol/assist terbatas, `cpu_player_stats`, dan `user_match` ke `my_league_state_v1.played[round]`.
- `MatchEngine.Result` membawa `homeXg` dan `awayXg`; nilainya adalah expected goals dari model `keeyx-poisson-v1`, bukan jumlah tembakan atau xG berbasis lokasi peluang. Dokumentasikan sebagai model-estimated xG jika dipakai.
- Tidak ditemukan penyimpanan snapshot `MatchStats` lengkap pada ledger pertandingan. Tidak ada data operan, tekel, penyelamatan, possession, atau event coordinates dari `MatchEngine.Result`.

### B. Tonton laga
- `LiveMatchView` menjalankan `LiveMatchSim` dari `MatchEngine.Result`; `showSkipResult` membuat simulasi yang sama dan mengambil `sim.stats`.
- `LiveMatchSim` memerankan hasil gol yang sudah ditentukan, termasuk adegan umpan/tembakan/rebut bola untuk visual. Penghitungan possession, pass, tackle, shot, save, dan corner pada jalur ini berasal dari simulasi visual, bukan event yang dihitung oleh `MatchEngine.play`.
- Karena itu, statistik `LiveMatchSim.stats` saat ini tidak boleh diperlakukan sebagai statistik faktual mesin hasil liga atau disimpan sebagai statistik resmi tanpa perubahan desain/label. Gol/assist tetap dicocokkan dengan hasil `MatchEngine.Result`.

### C. Main sendiri (live play)
- `PlayMatch` menghitung possession ticks, operan, operan selesai, tembakan, tembakan tepat sasaran, tekel/rebut bola, penyelamatan, corner, gol, assist, serta counter pemain saat gameplay berlangsung.
- Saat laga selesai, `PlayMatch.toResult()` membuat `MatchEngine.Result` dari skor dan `GoalLog`, tetapi mengisi `homeXg=0` dan `awayXg=0`. Nilai nol ini bukan xG hasil perhitungan; xG jalur live harus dianggap UNAVAILABLE sampai model peluang live tersedia.
- `GameScreens.saveLive()` mengirim hasil ke `MatchDay.playNextRound()`, lalu menampilkan `g.stats` pada report saat itu. Snapshot statistik live tersebut tidak ditemukan tersimpan untuk dibuka kembali.
- Tombol keluar/quit tidak menyimpan statistik parsial. Callback menyelesaikan pekan dengan `played=null`, sehingga hasil klub dihitung melalui `MatchEngine`; ini perlu dipertahankan sebagai kebijakan yang eksplisit atau ditinjau terpisah, bukan dianggap hasil live parsial.

### D. Batas implementasi yang ditemukan
- Laporan UI saat ini hanya menampilkan possession, shots, shots on target, passes, pass accuracy, tackles, saves, corners, rating, dan MOTM.
- `MatchStats.possessionPct()` mengembalikan 50 ketika belum ada possession tick; untuk statistik yang benar, kasus tanpa denominator harus menjadi UNAVAILABLE, bukan otomatis 50%.
- `MatchStats.passPct()` mengembalikan 0 ketika percobaan operan nol; tampilan v1 harus membedakan 0 percobaan dari 0% akurasi.
- `MatchStats.manOfTheMatch()` menilai semua 22 slot, termasuk slot kosong bila line-up kurang dari 11; perlu validasi slot pemain aktif sebelum rating/MOTM dipakai.
- Rating saat ini adalah formula heuristik lokal berbasis counter yang tersedia, bukan rating resmi/otoritatif. Tampilkan sebagai rating KeeyX (formula) atau jangan tampilkan sebagai rating pertandingan resmi sebelum formula dan kriteria menit bermain disepakati.

### E. Keputusan teknis untuk implementasi
1. Statistik dari `PlayMatch` boleh menjadi ACTUAL untuk event yang memang dihitung di gameplay, dengan definisi counter dan waktu bermain yang jelas.
2. Statistik dari `LiveMatchSim` harus diberi label simulasi visual / tidak tersedia sebagai statistik faktual, kecuali metrik berasal langsung dari `MatchEngine.Result` atau sumber aktual lain.
3. Statistik `MatchEngine` yang tersedia saat ini: skor dan gol/assist per pemain; expected goals model dapat disimpan dengan provenance MODEL_ESTIMATE terpisah, bukan disamakan dengan xG event-based.
4. Jangan menampilkan xG 0.0 untuk hasil `PlayMatch.toResult()`; simpan null/unavailable.
5. Perbaiki semantik denominator dan roster-validity sebelum menambah visualisasi atau mengklaim laporan lengkap.


## 11. Audit tes & rancangan penyimpanan final

### Audit test yang sudah ada
- `MatchDayResultIntegrityTest`: memvalidasi jumlah fixture, klub duplikat, skor tidak valid, dan keberadaan fixture user.
- `PlayMatchTest`: memvalidasi simulasi gameplay selesai, batas koordinat bola, total gol sama dengan GoalLog, dan pemetaan skor home/away.
- `LiveMatchSimTest`: memvalidasi skor hasil visual sama dengan `MatchEngine.Result` pada banyak seed dan gerakan deterministik.
- `MatchEngineTest`: memvalidasi determinisme, konsistensi jumlah gol dengan event gol, dan kecenderungan tim lebih kuat.
- Belum ditemukan test khusus untuk serialisasi/deserialisasi `MatchStats`, snapshot statistik per pertandingan, null/unavailable, duplicate match ID, atau round-trip melalui `.Xsave`.

### Rancangan penyimpanan yang dipilih
Gunakan satu objek snapshot **di dalam entri pertandingan yang sudah ada**, bukan tabel global baru:
- Lokasi: `my_league_state_v1.played[round].match_stats_v1`.
- Ini membuat skor, event gol, dan statistik pertandingan berada dalam satu objek state yang sama dan ditulis lewat `repo.commitMeta("my_league_state_v1")`.
- Pertahankan data `matches`, `cpu_player_stats`, dan `user_match` yang lama tanpa rename atau penghapusan.
- Snapshot wajib menyertakan `schema_version`, `match_id`, `mode`, `engine_model`, `captured_at`, `home_team_id`, `away_team_id`, `score`, `team_stats`, `player_stats`, dan metadata `availability`/provenance.
- Player stats harus di-key dengan identitas pemain stabil (ID kartu internal atau ID pemain server), bukan indeks slot 0..21 yang dapat berubah karena pergantian.
- Simpan nilai unavailable sebagai JSON null atau status unavailable eksplisit; jangan serialisasi nilai default 0/50 sebagai fakta.
- Tambahkan snapshot hanya untuk jalur yang punya data valid. MatchEngine skip path dapat menyimpan skor/gol dan xG model sebagai MODEL_ESTIMATE, sedangkan counter operan/tekel/possession tetap unavailable. LiveMatchSim tidak menjadi sumber statistik faktual.
- Jalur PlayMatch dapat menyimpan counter ACTUAL hanya setelah pemetaan slot ke stable player ID, menit bermain, dan validasi counter selesai.
- Online League/All Rank tidak boleh memakai snapshot yang ditulis klien sebagai sumber otoritatif. Snapshot kompetitif harus berasal dari backend atau diberi label lokal/non-authoritative dan tidak mempengaruhi ranking/reward.
- Riwayat lama tanpa `match_stats_v1` dibaca sebagai unavailable tanpa migrasi angka.

### Risiko & syarat sebelum implementasi
1. `MatchDay.playNextRound` saat ini menyimpan pekan dalam satu meta string; nested snapshot akan menambah ukuran save. Terapkan batas ukuran/retensi yang disepakati dan jangan memangkas data lama diam-diam.
2. Hindari identitas berbasis round saja karena musim baru dapat memakai nomor round yang sama. Match ID harus menyertakan season/competition + fixture identity atau seed yang stabil, dengan validasi collision.
3. Waktu capture harus disuntikkan dari pemanggil atau clock abstraction agar unit test deterministik.
4. Kegagalan serialisasi snapshot tidak boleh menghasilkan laporan sukses yang mengaku persisten. Commit meta harus menjadi satu-satunya titik commit.
5. Uji round-trip: SaveDocument -> export gzip .Xsave -> readXsave -> baca snapshot, sambil memastikan save lama tetap terbuka dan data legacy tidak berubah.
6. Tambahkan test untuk null vs zero, denominator nol, pemain pengganti, lineup invalid, ID duplicate, skor/event mismatch, mode isolation, serta snapshot terlalu besar.

### Keputusan implementasi
Tahap berikutnya adalah membuat model serializer/parser murni Java dan test terlebih dahulu. Setelah test model lulus di CI, integrasikan ke `MatchDay` dan `PlayMatch`, kemudian UI. Belum ada perubahan kode produksi pada audit ini.

## 12. Implementasi model snapshot (fondasi)

File baru `MatchStatsSnapshot.java` menyediakan serializer/parser murni Java untuk format snapshot versi 1. Model mewajibkan match ID, mode, engine model, ID dua tim, timestamp epoch milidetik, skor, objek statistik tim/pemain, dan provenance. Snapshot dibatasi maksimum 64 KiB JSON agar satu catatan pertandingan tidak tumbuh tanpa batas.

Validasi model:
- schema version harus dikenal;
- ID tim harus positif dan berbeda;
- timestamp harus tersedia;
- skor dibatasi 0–30;
- key pemain wajib berbentuk `teamId:stablePlayerId` dan teamId harus salah satu dari dua tim pertandingan;
- statistik pemain harus berupa objek;
- null tetap berbeda dari angka nol;
- snapshot yang melebihi batas ukuran ditolak.

Unit test baru `MatchStatsSnapshotTest` mencakup null-vs-zero, penolakan indeks slot sebagai ID pemain, versi schema tidak dikenal, ID tim/score invalid, dan batas ukuran. Timestamp dibuat eksplisit agar test deterministik.

**Batas tahap ini:** model belum dipasang ke `MatchDay` atau `PlayMatch`; belum ada perubahan UI, migrasi data lama, atau round-trip end-to-end `.Xsave`. Status kelulusan unit test/CI belum diverifikasi.

## 13. Integrasi awal ke hasil pekan

`MatchDay.playNextRound` kini menulis `match_stats_v1` di entri `played[round]` sebelum satu kali `commitMeta`, sehingga snapshot dan hasil pekan masuk dalam transaksi meta yang sama.

Data yang disimpan pada tahap integrasi ini sengaja dibatasi:
- Skor akhir pertandingan.
- Event gol dan assist per pemain dengan key stabil `teamId:normalizedPlayerId`.
- xG model dari `MatchEngine` untuk jalur simulasi, diberi provenance `model_estimate`.
- Pada jalur override hasil pertandingan yang dimainkan, event gol/assist diberi provenance `actual`, sedangkan xG ditulis null/unavailable karena `PlayMatch.toResult` belum menghitung xG.

Statistik possession, tembakan, operan, tekel, penyelamatan, menit bermain, heatmap, dan rating belum disimpan dalam snapshot ini. Data itu tidak boleh ditampilkan seolah-olah tersedia. `LiveMatchSim` tidak digunakan sebagai sumber counter statistik. Snapshot menggunakan match ID yang menggabungkan season, competition, round, dan pasangan ID tim.

Unit test baru `MatchDayStatisticsSnapshotTest` memeriksa label provenance xG, identitas pemain stabil, dan identitas pertandingan. CI untuk commit integrasi belum diverifikasi; workflow sebelumnya dibatalkan saat commit lanjutan masuk antrean.

## 14. Statistik aktual PlayMatch dan pergantian pemain

Jalur laga langsung kini mengirim snapshot statistik dari `PlayMatch` ke `MatchDay.playNextRound` sebelum hasil pekan disimpan. Snapshot mencatat possession ticks, shots, shots on target, passes, completed passes, tackles, saves, corners, goals, serta statistik pemain yang tersedia.

Identitas statistik pemain memakai pasangan ID tim dan ID pemain stabil, bukan indeks slot. Saat pergantian, menit bermain pemain yang keluar dikunci pada identitas lamanya; pemain pengganti mulai mencatat statistik dengan identitasnya sendiri. Snapshot menghitung menit pemain yang masih berada di lapangan tanpa mengubah counter sumber, sehingga pembacaan snapshot berulang tidak menggandakan menit.

Provenance statistik tim dan pemain jalur PlayMatch ditandai `actual`; xG tetap `unavailable`. xG tidak diturunkan dari tembakan karena model saat ini belum menyediakan perhitungan xG berbasis lokasi/karakteristik tembakan. Statistik `LiveMatchSim` tetap tidak dipakai sebagai statistik aktual.

Test tambahan `PlayMatchTest.liveSnapshotKeepsStatsSeparateAcrossSubstitution` memverifikasi bahwa statistik dan menit pemain yang keluar tidak tercampur dengan pemain pengganti. Belum ada klaim CI/build lulus sampai workflow untuk commit terbaru selesai.

## 15. Uji round-trip statistik melalui .Xsave

Ditambahkan test `SaveFileCodecTest.matchStatisticsSnapshotSurvivesXsaveExportAndStrictImport`. Test menempatkan snapshot statistik pada `meta.my_league_state_v1.played[round].match_stats_v1`, mengekspor melalui codec .Xsave, membuka kembali dengan strict `readXsave`, lalu memvalidasi ulang snapshot. Test memeriksa skor, counter tim, menit pemain, dan provenance xG unavailable. Ini menguji preservasi payload JSON oleh codec, bukan mengklaim integrasi perangkat atau validasi cloud server.

## 16. UI laporan pertandingan bertab

Laporan laga native kini dibagi menjadi lima tab: Overview, Attack, Passing, Defense, dan Players. Overview menampilkan penguasaan bola, tembakan, tepat sasaran, serta pemain terbaik; Attack menampilkan tembakan, tepat sasaran, sepak pojok, dan gol; Passing menampilkan operan dan akurasi; Defense menampilkan tekel dan penyelamatan; Players mempertahankan daftar rating kedua tim beserta gol/asist. Nilai penguasaan bola dan akurasi operan ditampilkan sebagai em dash bila denominator tidak tersedia, bukan dipaksakan menjadi 50% atau 0%. Tampilan ini memakai MatchStats yang tersedia pada laporan laga; arsip snapshot historis tetap bergantung pada ketersediaan `match_stats_v1`.

## 17. Membuka snapshot dari jadwal dan arsip musim

Layar Jadwal kini menampilkan bagian "Arsip Statistik Pertandingan" yang membaca snapshot valid dari `my_league_state_v1.played` serta meta arsip `my_league_history_<season>`. Hanya laga yang memiliki `match_stats_v1` dan melibatkan klub karier yang ditampilkan. Laga lama tanpa snapshot tidak diberi statistik hasil rekonstruksi.

Detail snapshot menampilkan skor, statistik tim yang benar-benar tersimpan, statistik pemain yang ada, dan provenance sumber. Penguasaan bola dihitung dari possession ticks hanya bila kedua counter tersedia dan totalnya lebih dari nol; selain itu ditampilkan sebagai —. Identitas pemain diselesaikan dari roster save/world bila cocok, dan stable key tetap ditampilkan agar identitas tidak ditebak. Snapshot yang gagal validasi dilewati, bukan ditampilkan sebagai data tepercaya.

## 18. Rekap performa pemain sepanjang musim

Layar Statistik musim menambahkan panel Performa Pemain dari snapshot `match_stats_v1` pada musim aktif. Rekap hanya menggabungkan snapshot yang lolos parser dan memiliki provenance `player_stats=actual`; simulasi engine, visual simulation, snapshot rusak, serta pertandingan lama tanpa snapshot tidak dicampur. Statistik numerik dijumlahkan per stable player key (teamId:playerId), lalu ditampilkan bersama identitas tim, gol, assist, menit, tembakan, operan sukses, tekel, penyelamatan, dan jumlah laga tempat pemain memiliki catatan snapshot. Jumlah catatan ini bukan klaim jumlah penampilan resmi karena snapshot saat ini hanya menyimpan pemain yang memiliki counter.

## 19. Tren performa individual per pertandingan

Setiap baris pemain pada rekap performa musim dapat dibuka untuk melihat kronologi laga. Detail menyaring snapshot musim aktif yang valid dan memiliki provenance statistik pemain aktual, lalu mengurutkan berdasarkan waktu capture (round sebagai tie-breaker). Setiap entri menampilkan pekan, tanggal capture, mode, status kandang/tandang, lawan, skor, statistik individu, serta akumulasi gol/assist sepanjang entri yang tersedia. Jumlah entri disebut catatan pertandingan, bukan jumlah penampilan resmi. Data simulasi dan snapshot historis yang tidak tersedia tetap dikecualikan.

## 20. Rekap performa klub dan perbandingan antar-laga

Panel Performa Klub pada Statistik musim hanya memakai snapshot yang lolos validasi, melibatkan klub karier, dan memiliki provenance `team_stats=actual`. Rekap menghitung menang/seri/kalah, gol memasukkan-kebobolan, rata-rata counter tim yang benar-benar tersedia, serta penguasaan bola berbobot dari possession ticks. Penyebut dan jumlah laga sumber ditampilkan agar cakupan data transparan. Daftar per laga menampilkan pekan, kandang/tandang, lawan, hasil/skor, penguasaan, tembakan, tepat sasaran, operan sukses, dan tekel. Field yang tidak ada ditampilkan sebagai em dash; statistik simulasi atau riwayat tanpa snapshot tidak dicampurkan.


## 21. Perbandingan performa klub antarmusim

Layar Statistik musim menambahkan riwayat performa klub lintas musim. Data diambil dari state musim aktif dan meta arsip `my_league_history_<season>` yang ditandai archived. Setiap musim hanya dihitung dari snapshot `match_stats_v1` yang lolos validasi, melibatkan ID klub yang tercatat pada state musim tersebut, dan memiliki provenance `team_stats=actual`. Ringkasan menampilkan jumlah laga bersnapshot, menang/seri/kalah, serta gol memasukkan dan kebobolan. Musim tanpa snapshot aktual tidak ditampilkan; hasil simulasi dan skor historis tanpa snapshot tidak direkonstruksi. Data arsip dibaca saja dan tidak mengubah isi .Xsave.


## 22. Agregasi performa klub antarmusim yang dapat diuji

Logika agregasi riwayat klub dipisahkan ke `ClubSeasonStats` agar dapat diuji tanpa membuat Activity/UI. Agregasi hanya menghitung snapshot valid dengan provenance `team_stats=actual`, ID klub yang cocok dengan identitas musim, dan skor yang valid. Ringkasan juga menghitung poin turunan 3/1/0 serta selisih gol dari skor snapshot; angka ini adalah ringkasan hasil snapshot, bukan pengganti tabel klasemen resmi. Test mencakup laga kandang/tandang, pengecualian simulasi, snapshot rusak, klub lain, dan identitas musim tidak valid.


## 23. Validasi identitas arsip dan laju performa antarmusim

Agregator menolak arsip bila field `season` atau `team` yang tertanam tidak cocok dengan identitas yang diminta pemanggil. Panel antarmusim menampilkan poin per laga serta rata-rata gol memasukkan dan kebobolan per laga, dihitung dari jumlah snapshot aktual yang valid saja. Pembulatan dua desimal hanya untuk presentasi; total hasil dan poin tetap bersumber dari nilai agregat.


## 24. Form lima pertandingan terakhir

Riwayat antarmusim menampilkan lima hasil terbaru per musim dengan urutan pekan menaik (kronologis), memakai kode M/S/K untuk menang/seri/kalah. Form dibentuk hanya dari snapshot statistik tim aktual yang lolos validasi; snapshot simulasi, rusak, atau round key tidak valid tidak masuk. Jika kurang dari lima laga aktual, seluruh hasil yang tersedia ditampilkan.


## 25. Nama klub historis pada riwayat antarmusim
- Riwayat musim arsip memakai nama klub yang tersimpan dalam career_summary.team_name pada saat musim diarsipkan.
- Jika nama historis tidak tersedia pada arsip lama, tampilan memakai fallback nama klub dari data dunia yang tersedia.
- Nama klub musim aktif tetap memakai identitas klub aktif.
- Snapshot arsip tetap read-only; tidak mengubah struktur hasil pertandingan atau statistik.


## 26. Validasi identitas ringkasan arsip
- Saat membentuk arsip musim, identitas season/team pada career_summary yang tersedia harus sama dengan identitas arsip.
- Tampilan nama klub historis hanya menerima career_summary.team_name jika identitas season dan team di ringkasan cocok dengan arsip.
- Metadata ringkasan yang tidak cocok ditolak saat arsip dibuat; pada data arsip lama yang tidak cocok, nama klub memakai fallback data dunia.

## 27. Audit integritas rating dan Man of the Match

- `MatchStats.manOfTheMatch()` tidak lagi memilih pemain secara otomatis bila tidak ada kontribusi pemain yang tercatat.
- Bila dua atau lebih pemain memiliki rating tertinggi yang sama, hasil MOTM dinyatakan tidak tersedia; sistem tidak memilih pemain hanya karena urutan slot.
- Hasil seri tidak memberikan bonus rating kepada tim tuan rumah.
- Rating pada slot yang mengalami pergantian disembunyikan karena counter lama masih diindeks berdasarkan slot dan tidak boleh dianggap sebagai rating pemain pengganti.
- Daftar rating hanya menampilkan pemain dengan kontribusi yang benar-benar tercatat; slot tanpa bukti tidak diberi nilai default 6,0.
- Tes mencakup tidak ada event pemain, kontribusi terukur, slot setelah pergantian, dan nilai tertinggi yang seri.
- Test rollover diperluas untuk memastikan `match_stats_v1` tetap terbawa ke arsip musim beserta match ID dan nilai snapshot. Arsip dibuat sebagai salinan dan state musim aktif tidak diubah.
- Perubahan tetap berada di `KeeyX-Update`; `main` tidak diubah.