# Phase 83 — Transfer Market, Free Agents, Player Sales, Squad Sync

## Included
- Search transfer-market players and list free agents.
- Sign a free agent without a transfer fee.
- Buy/transfer an owned player with budget and payroll validation.
- Sell a player from the active club with seller ownership validation.
- Update player ownership, contract end, wage, club budget/payroll, transfer-window counters, and transfer history in a cloned save transaction.
- Remove the transferred player's matching gameplayer card from squad `player_list`, keep the parallel `order` indexes aligned, and reset/adjust captain index when needed.
- Persist distinct history kinds (`transfer`, `player_sale`, `free_agent_signing`) and include all three in the transfer history screen.

## Checks performed
- Reviewed the native transfer screen and sale dialog wiring in `MainActivity`.
- Reviewed transaction validation and cloned-save commit path in `NativeTransferRepository`.
- Reviewed squad membership removal against the observed `squad_data.player_list[*].gameplayer_id.id` and `squad_gameplan.match_plan_settings.order` structure. The `order` array is optional; missing `order` no longer blocks removal from `player_list`.
- Added assertions that player-sale history is persisted and visible through `getTransferHistory`.
- ZIP archive integrity checked after packaging.

## Not yet verified
- Android Gradle build and JVM unit tests have not been run in this environment because Gradle/Gradle wrapper and Android SDK are unavailable here.
- Runtime behavior against a real imported `.Xsave` must still be checked in the GitHub Actions build and on-device.
- Sale commit revalidates the expected seller club against the cloned save at commit time; a stale-ownership regression test was added.


## v8 stale-state consistency audit
- Commit now compares the player's source club in the cloned save against the source club captured by the offer preview. A stale repository cannot complete a second transfer against changed ownership.
- Commit revalidates player availability and the free-agent-specific state on the cloned save immediately before mutation.
- Added a regression test for ownership changing after repository creation; the save must remain byte-for-byte unchanged when the stale transfer is rejected.
- Android Gradle/JUnit execution remains pending in GitHub Actions; ZIP integrity is not a substitute for those tests.


## v9 buyer-state and availability regression coverage
- Added regression coverage for a buyer budget being reduced after the transfer repository is created; commit must reject using the current cloned-save budget and leave the save unchanged.
- Added regression coverage for a player becoming unavailable after repository creation; commit must reject and leave the save unchanged.
- These tests are source-level additions only; JVM tests and Android build still require the project's CI environment.


## v10 — Validasi tanggal akhir jendela
- Audit menemukan bahwa transaksi sebelumnya belum menolak tanggal kalender yang melewati `w2.to`.
- Repository kini menolak preview/commit setelah tanggal akhir jika `cal.date` dan `w2.to` sama-sama berformat ISO `yyyy-MM-dd`.
- Transaksi pada tanggal akhir masih diperbolehkan.
- Tidak menambahkan validasi tanggal mulai karena schema yang teramati tidak menunjukkan field pembuka yang dapat dipastikan.
- Ditambahkan tes penolakan setelah tanggal akhir dan penerimaan tepat pada tanggal akhir.


## v11 — Validasi tanggal pada save terbaru
- Commit kini memeriksa ulang tanggal kalender dan tanggal akhir jendela dari salinan save terbaru sebelum transaksi mengubah data.
- Mencegah repository yang dibuat saat jendela masih aktif melakukan commit setelah kalender save berubah melewati tanggal akhir.
- Ditambahkan tes regresi untuk perubahan tanggal setelah repository dibuat; save harus tetap identik ketika transaksi ditolak.
- Menghapus penulisan ganda yang tidak diperlukan pada baris kontrak kartu pemain.
- JUnit dan Android build masih harus dijalankan di CI.


## v12 — Buyer payroll dan transaksi berulang
- Menambahkan tes regresi ketika payroll klub tujuan berubah setelah repository dibuat sehingga penawaran yang semula lolos harus ditolak jika batas payroll terbaru terlampaui.
- Menambahkan tes bahwa instance repository yang sama tidak dapat melakukan commit kedua atas pemain yang sudah berpindah pada commit pertama.
- Keduanya memeriksa bahwa data save tetap tidak berubah setelah percobaan yang ditolak.
- Ini tambahan cakupan tes; belum dieksekusi karena Gradle/Gradle wrapper dan Android SDK tidak tersedia di lingkungan ini.


## v13 — Filter pencarian pasar transfer
- Pencarian pasar sebelumnya dapat menampilkan pemain berstatus selain `active`, walaupun transaksi nantinya ditolak saat commit.
- Pencarian sekarang hanya menampilkan pemain `active` dan free agent `free` yang benar-benar tidak memiliki klub (club ID 0).
- Ditambahkan tes regresi: pemain retired dan status free yang masih terikat klub tidak muncul, sementara pemain aktif dan free agent sah tetap muncul.
- Tes belum dijalankan; build Gradle/JUnit masih memerlukan lingkungan Android/Gradle.


## v14 — Pemulihan file sumber aplikasi
- Memulihkan `app/src/main/java/com/keey/x/NativeTransferRepository.java` dari implementasi repository aplikasi yang benar (basis v12).
- Memastikan file di `app/src/main/java` berisi `public final class NativeTransferRepository`, bukan kelas tes.
- Memulihkan tes ke `app/src/test/java/com/keey/x/NativeTransferRepositoryTest.java`.
- Memperketat pencarian pasar agar hanya menampilkan pemain `active`; free agent tetap disediakan melalui `listFreeAgents()`.
- Menambahkan tes bahwa pemain `free` dan `retired` tidak muncul di pencarian pasar.
- Perlu verifikasi build/JUnit di lingkungan Android/Gradle; belum diklaim lulus.


## v15 — Validasi klub tujuan
- Audit menemukan bahwa preview belum secara eksplisit menolak ID klub tujuan `0`, padahal ID `0` dipakai sebagai penanda pemain free agent/tanpa klub.
- Preview kini menolak `buyingClubId <= 0`, sehingga pemain aktif tidak dapat dipindahkan ke status klub kosong melalui jalur transfer normal.
- Ditambahkan tes regresi yang memastikan percobaan ke klub ID 0 ditolak tanpa mengubah save.
- Belum menjalankan JUnit atau build Android; verifikasi ZIP hanya memastikan integritas arsip.


## v16 — Daftar pemain klub untuk penjualan
- `listClubPlayers()` sebelumnya mengembalikan semua pemain milik klub tanpa menyaring status, sehingga pemain retired/tidak tersedia bisa muncul pada daftar tombol jual meskipun commit akhirnya menolaknya.
- Daftar jual kini hanya mengembalikan pemain berstatus `active`.
- Ditambahkan tes regresi untuk pemain retired dan unavailable agar tidak muncul pada daftar jual.
- Belum menjalankan JUnit atau build Android.


## v17 — Jalur transaksi free agent
- Audit menemukan bahwa API commit transfer umum masih dapat menerima pemain free agent dan mencatatnya sebagai transfer biasa, meskipun UI menggunakan jalur rekrutmen khusus.
- Commit kini menolak pemain tanpa klub kecuali transaksi memakai jenis `free_agent_signing`; metode `signFreeAgent()` tetap menjadi jalur yang sah.
- Ditambahkan tes regresi yang memastikan jalur umum ditolak tanpa mengubah save, sedangkan tes perekrutan free agent khusus yang sudah ada tetap mencakup jalur sah.
- Belum menjalankan JUnit/build Android; ZIP hanya diverifikasi integritasnya.


## v18 — Status free-agent harus eksplisit
- Audit menemukan listFreeAgents memakai isAvailable(..., true), yang juga menerima status active. Akibatnya pemain club=0/status=active dapat terlihat sebagai free agent, tetapi signFreeAgent menolaknya karena status bukan free.
- Daftar free agent kini hanya menerima club=0 dan status=free secara eksplisit, sama dengan prasyarat fungsi signFreeAgent.
- Ditambahkan tes regresi agar pemain club=0/status=active tidak muncul dalam daftar free agent.
- Belum menjalankan JUnit atau build Android; pemeriksaan ZIP dilakukan terpisah.


## v19 — Tes positif untuk free agent
- Review test v18 menemukan tes sebelumnya hanya memastikan pemain active yang tidak terikat klub tidak ikut daftar free agent; tes itu belum memastikan pemain valid berstatus free tetap muncul.
- Ditambahkan tes positif yang menyiapkan satu pemain `club=0/status=free` dan satu pemain `club=0/status=active`, lalu memastikan hanya pemain free yang ditampilkan.
- Tidak mengubah perilaku runtime; ini menutup celah cakupan tes untuk daftar free agent.
- JUnit/build belum dijalankan karena Gradle wrapper tidak ada di proyek dan perintah Gradle tidak tersedia di lingkungan ini.


## v20 — Regresi penghitung jendela transfer
- Menelusuri struktur `world.w2`: implementasi menyimpan `buys` dan `sells` sebagai objek dengan key ID pemain, sedangkan layar status menghitung jumlah key pada masing-masing objek. Tidak ditemukan fixture save produksi atau dokumentasi tambahan yang membuktikan skema lain; karena itu struktur yang ada dipertahankan, bukan diganti menjadi angka total.
- Memperkuat tes transaksi transfer agar memeriksa nilai counter pemain (`buys[9]` dan `sells[9]`) serta jumlah counter yang ditampilkan `getWindowStatus()`.
- Ini mengunci konsistensi antara data transaksi dan ringkasan status tanpa mengasumsikan batas maksimum transfer yang belum didukung schema.
- JUnit dan Android build tetap belum dijalankan karena Gradle wrapper/Gradle dan Android SDK tidak tersedia di lingkungan ini.

## v21 — Perbaikan urutan hasil pasar dan free agent
- Audit menemukan comparator mengurutkan objek ringkasan pemain memakai key `ovr`, padahal `playerSummary()` mengekspos nilai rating sebagai `overall`. Akibatnya rating pemain terbaca 0 saat sorting; hasil bisa tampil tidak sesuai rating.
- Comparator daftar free agent kini memakai `overall` lalu `value`; pencarian pasar memakai `overall`.
- Ditambahkan tes urutan free agent (overall lalu value) dan hasil pencarian pasar (overall tertinggi lebih dulu).
- Ini memperbaiki pengurutan hasil, tidak mengubah data save maupun aturan transaksi. JUnit/build Android tetap belum dijalankan karena Gradle wrapper/Gradle dan Android SDK tidak tersedia.


## v22 — Sinkronisasi lintas skuad
- Menambahkan tes regresi yang menempatkan kartu pemain yang sama pada dua baris skuad, lalu melakukan transfer.
- Tes memeriksa kedua entri terhapus, pemain lain tetap berada di skuad, array `order` tetap sejajar, dan indeks kapten bergeser dengan benar.
- Tidak mengubah implementasi runtime karena fungsi penghapusan saat ini sudah menangani semua baris skuad; perubahan ini memperkuat bukti pengujian untuk kasus multi-skuad.
- JUnit dan build Android belum dijalankan; Gradle wrapper/Gradle dan Android SDK tidak tersedia di lingkungan ini.


## v23 — Akumulasi counter pada transfer berulang
- Menambahkan tes transaksi berurutan untuk pemain yang sama: transfer dari klub 1 ke klub 2, lalu penjualan kembali dari klub 2 ke klub 1 menggunakan repository baru dari save yang sudah diperbarui.
- Tes memeriksa counter `buys` dan `sells` masing-masing bertambah menjadi 2, dua entri riwayat tercatat, kepemilikan akhir kembali ke klub 1, dan ringkasan jendela menghitung dua pemain/entri counter sesuai struktur keyed-object yang diamati.
- Tidak mengubah implementasi runtime; pengujian ini menutup celah skenario transaksi berulang lintas instans repository.
- JUnit dan Android build belum dijalankan karena Gradle wrapper/Gradle dan Android SDK tidak tersedia di lingkungan ini.


## v24 — Round-trip .Xsave setelah transaksi
- Menambahkan tes integrasi repository transfer dengan codec .Xsave: transaksi dijalankan, dokumen diekspor terenkripsi menggunakan password khusus fixture tes, lalu dibuka kembali.
- Tes memeriksa kepemilikan pemain, riwayat, counter jendela, kontrak pada gameplayer card, serta penghapusan pemain dari daftar skuad dan urutan pertandingan tetap tersimpan setelah ekspor/impor.
- Password hanya nilai fixture pengujian, bukan kredensial pengguna atau konfigurasi aplikasi.
- Tes belum dieksekusi karena Gradle wrapper/Gradle tidak tersedia; pemeriksaan ZIP dilakukan terpisah.


## v25 — Round-trip .Xsave untuk transaksi penjualan
- Memperluas cakupan tes ekspor/impor terenkripsi dari transaksi pembelian ke transaksi penjualan pemain.
- Tes memeriksa klub pemilik baru, gaji dan akhir kontrak pada data pemain dunia, saldo dan payroll kedua klub, jenis riwayat `player_sale`, serta kontrak pada kartu pemain setelah save dibuka kembali.
- Tidak mengubah kode runtime; ini memastikan jalur penjualan juga diperiksa pada batas persistensi `.Xsave`.
- Tes belum dieksekusi karena lingkungan proyek belum menyediakan Gradle/Gradle wrapper dan Android SDK.


## v26 — Validasi klub yang hilang pada save terbaru
- Audit stale-state menemukan celah cakupan tes: kepemilikan pemain, budget, payroll, dan status pemain sudah diuji berubah setelah repository dibuat, tetapi belum ada tes ketika klub pembeli atau klub penjual dihapus dari save terbaru.
- Menambahkan dua tes regresi: transfer ditolak jika klub tujuan sudah tidak ada, dan transfer ditolak jika klub asal sudah tidak ada.
- Kedua tes memastikan dokumen save tidak berubah setelah transaksi ditolak. Implementasi runtime tidak diubah karena commit sudah memiliki validasi null untuk kedua klub.
- JUnit dan Android build belum dijalankan; Gradle wrapper/Gradle dan Android SDK tetap tidak tersedia di lingkungan ini.
