# KEEYX — FINAL DEVELOPMENT & RELEASE DIRECTIVE

**Versi dokumen:** 1.1  
**Repository:** `keeyx666/Native-Project`  
**Branch integrasi:** `keeyx-gptx`  
**Versi aplikasi target:** `1.0.0`  
**Target:** 10.000 akun terdaftar; 300–500 pengguna bersamaan; uji lanjutan 1.000 VU.

Dokumen ini menjadi standar bersama untuk pekerjaan UI, gameplay, aset PES2018, backend, keamanan, VIP, integrasi, dan persiapan rilis.

---

## 1. REBUILD TOTAL UI/UX

- Bangun ulang dan rapikan UI berdasarkan referensi desain/screenshot yang diberikan.
- Gabungkan komponen menjadi sistem visual konsisten; pertahankan seluruh fitur lama.
- Poles layout, navigasi, hierarki informasi, ikon, tombol, animasi, transisi, panel, dan overlay.
- Identitas visual: navy blue, hitam, aksen cyan/blue neon; hindari ungu. Glassmorphism digunakan secara terukur.
- Pastikan portrait dan landscape responsif; landscape memanfaatkan lebar layar.
- Hilangkan overflow, elemen bertumpuk, tombol terpotong, halaman kosong, dan placeholder.
- Jangan mengorbankan fungsi lama demi tampilan baru.

**Selesai jika:** seluruh layar dan interaksi diuji pada perangkat Android, fungsi lama tetap tersedia, dan tidak ada regresi UI.

## 2. AUDIT SELURUH FITUR

Uji registrasi, login, OTP, resend OTP, logout, pemulihan akun, dashboard, profil, pengaturan, navigasi, Player Editor, VIP, pembayaran, online, chat, leaderboard, sinkronisasi, semua mode permainan, seluruh tombol/tab/dialog/overlay, penyimpanan, dan pemulihan progres.

Setiap kontrol harus mempunyai fungsi nyata. Kode yang ada bukan bukti bahwa fitur berfungsi. Catat bukti pengujian untuk setiap fitur.

## 3. PERBAIKAN TOTAL ONLINE DAN BACKEND

Audit dan perbaiki:
- OTP email, resend OTP, registrasi, autentikasi, session, dan token.
- PostgreSQL, seluruh migrasi, API, error handling.
- Global Chat, Indonesia Chat, All Rank, leaderboard, Online League.
- Cloud save, sinkronisasi, report, block, moderation.
- Rate limiting, anti-spam, admin dashboard, monitoring, backup, dan recovery.

Uji koneksi buruk, request bersamaan/berulang, session kedaluwarsa, kegagalan server, dan pemulihan koneksi. Target 300–500 pengguna bersamaan harus dibuktikan dengan mixed-load test. Laporkan p50, p95, p99, throughput, dan error rate. Uji 1.000 VU sebagai tahap lanjutan; jangan mengklaim kapasitas lulus sebelum hasilnya terbukti.

## 4. PEMETAAN DAN INTEGRASI ASET PES2018

Petakan dan validasi:
- Database pemain/tim, Player ID, Team ID, crosswalk, nama, posisi, atribut, identitas model.
- Face, hair, body, skeleton, bone mapping, skinning, vertex weights.
- Face/body/hair animation.
- Jersey/kit, shorts, socks, boots, tattoos, accessories.
- Stadium, pitch, grass, goalpost, ball, lighting, environment, crowd, material, shader.

Pipeline wajib: **PESDB → Mapping → Validation → Release Data Pack → Synchronization.**

Setiap aset yang diklaim terintegrasi wajib memiliki sumber, identitas/mapping benar, format dan integritas tervalidasi, dapat dimuat aplikasi, dan tampil/berfungsi pada editor atau gameplay. Buat manifest, checksum, serta laporan aset hilang, duplikat, dan mapping yang belum valid. Jangan menganggap file yang hanya tersimpan sebagai aset yang sudah terintegrasi.

## 5. APP SECURITY, ANTI-TAMPER, DAN DATA PROTECTION

- APK release ditandatangani dengan signing key resmi; lindungi signing key dan kredensial server.
- Terapkan integrity/signature verification, pemeriksaan versi client, obfuscation, dan deteksi modifikasi.
- Root/hooking/environment checks menjadi sinyal risiko, bukan satu-satunya dasar hukuman.
- Client yang gagal pemeriksaan integritas dapat ditolak dari layanan online dengan pesan yang jelas.
- Jangan simpan API secret atau kredensial server di APK.
- Gunakan HTTPS/TLS, Android Keystore atau pengelolaan kunci server yang tepat, serta enkripsi data sensitif.
- Validasi integritas save data; gunakan checksum/signature sesuai kebutuhan.
- Simpan data dan hak akses penting secara authoritative di server.
- Cegah manipulasi VIP, transaksi, saldo, statistik, ranking, inventaris, progres, dan hasil pertandingan.
- Terapkan audit log, proteksi replay/request abuse, backup, dan recovery.

**Kebijakan:** data tidak sah ditolak; perubahan mencurigakan dicatat dan diperiksa. Tidak ada aplikasi Android yang dapat dijamin 100% mustahil dimodifikasi. Tujuannya adalah membuat manipulasi sulit, terdeteksi, tidak memberi keuntungan, dan tidak dapat mengubah data resmi server.

## 6. ANTI-CHEAT, BAN, DAN MODERATION

Tangani cheat, client mod untuk keuntungan ilegal, manipulasi statistik/ranking/skor, API exploit, spam, penyalahgunaan chat/transaksi/akun, serta pelanggaran komunitas.

Sanksi bertingkat: warning → temporary restriction → temporary suspension → permanent ban. Device/session restriction hanya jika dasar valid dan proporsional.

Sediakan report, block, bukti pelanggaran, admin review, ban history, alasan/durasi, appeal/banding, dan audit log admin. Jangan menjatuhkan permanent ban hanya dari satu sinyal teknis yang belum terverifikasi. Terapkan proses yang konsisten dan dapat diaudit.

## 7. VIP PROTECTION DAN FITUR VIP

VIP harus ditentukan dan diverifikasi server-side. Validasi receipt/transaksi, masa aktif/kedaluwarsa, cegah replay/pemakaian transaksi berulang, sinkronkan lintas perangkat, dukung revocation/pemulihan, dan audit semua perubahan. Jangan percaya flag VIP dari client.

**Rekomendasi VIP:**
- **Personalization:** tema dashboard, badge, avatar frame, efek profil, tema visual stadion/menu.
- **Player Editor:** kosmetik tambahan, gaya rambut, tato, aksesori, variasi perlengkapan, preset dan slot penampilan.
- **Football Experience:** kamera/replay tambahan, statistik dan analisis performa lebih lengkap, presentasi pertandingan premium.
- **Convenience:** slot cloud save/preset formasi tambahan, pengelolaan squad yang lebih lengkap.
- **Community:** badge, personalisasi profil, ruang komunitas khusus jika moderasi siap.

Utamakan kosmetik, personalisasi, analisis, dan kenyamanan. Jangan menjual keunggulan kompetitif atau statistik pemain yang tidak adil. Semua benefit harus memiliki batas, harga, masa aktif, dan ketentuan yang jelas.

## 8. TAMBAHAN WAJIB

- Server-side match/result validation; deteksi skor, statistik, dan aktivitas tidak wajar.
- Login notification, manajemen perangkat/session, logout semua perangkat, brute-force protection, pemulihan akun aman.
- Cloud save versioning, backup otomatis, konflik save, recovery, dan migrasi antarversi.
- Crash/ANR reporting, backend/database health, alert, maintenance mode, rollback.
- Onboarding, tutorial kontrol/editor/VIP, pesan error jelas, accessibility, Bahasa Indonesia dan Inggris, customer support.
- Privacy Policy, Terms of Service, pemeriksaan izin dan kepatuhan distribusi, release notes, APK backup.


### 8.1 MULTILINGUAL / INTERNATIONALIZATION (WAJIB RILIS 1.0.0)

KeeyX menggunakan dua bahasa penuh sejak rilis pertama:

- **Bahasa Indonesia (id):** bahasa default untuk perangkat dengan locale Indonesia.
- **English (en):** bahasa internasional dan fallback utama jika terjemahan bahasa pilihan belum tersedia.

**Pengaturan bahasa**
- Sediakan pilihan **System Default**, **Bahasa Indonesia**, dan **English**.
- Deteksi bahasa perangkat saat pertama kali aplikasi dibuka.
- Pengguna dapat mengganti bahasa kapan saja tanpa kehilangan progres atau perlu memasang ulang aplikasi.
- Simpan preferensi bahasa secara lokal dan sinkronkan ke akun ketika pengguna login.
- Jika locale perangkat tidak didukung, gunakan English. Jika terjemahan suatu string belum tersedia, gunakan fallback English untuk string tersebut.

**Cakupan terjemahan**
- Seluruh UI: menu, tombol, tab, dashboard, pengaturan, editor, dialog, popup, tooltip, dan pesan validasi.
- Tutorial, instruksi kontrol, gameplay messages, hasil pertandingan, dan notifikasi.
- Master League/career: berita, pesan transfer, konferensi pers, dan interaksi manajer.
- Online: menu chat, report, moderation, leaderboard, dan pesan sistem. Pesan buatan pengguna tidak diterjemahkan otomatis tanpa fitur terjemahan yang jelas.
- VIP: benefit, paket, status langganan, pembayaran, dan ketentuan.
- Email OTP, pemulihan akun, email transaksi, serta customer support.

**Aturan implementasi**
- Gunakan resource localization Android (misalnya `res/values/strings.xml` dan `res/values-id/strings.xml`); jangan menanam teks UI langsung di source code.
- Untuk backend/email, gunakan template terjemahan terpusat dengan locale yang tervalidasi.
- Hindari mencampur bahasa dalam satu layar, kecuali nama resmi atau konten yang memang ditulis pengguna.
- Jangan menerjemahkan nama klub, pemain, kompetisi, merek, dan istilah resmi secara sembarangan.
- Format tanggal, waktu, angka, mata uang, plural, dan teks panjang harus mengikuti locale.
- Pastikan layout tetap benar untuk teks lebih panjang; jangan sampai terpotong atau overflow.
- Siapkan arsitektur agar bahasa lain dapat ditambahkan kemudian tanpa membangun ulang sistem bahasa.
- Uji pergantian bahasa di portrait/landscape, setelah restart, setelah login di perangkat lain, dan pada kondisi offline.

**Syarat selesai:** kedua bahasa tersedia konsisten di seluruh alur utama aplikasi dan backend yang terlihat pengguna; tidak ada string penting yang tertinggal atau tampil sebagai key teknis.

## 9. GAMEPLAY DAN REALISME

Uji ball physics, gerakan dan transisi pemain, collision/contact physics, rambut/pakaian, player/goalkeeper AI, taktik/positioning, crowd/stadium atmosphere, wasit/aturan, statistik, hasil pertandingan, Master League, career, simulasi, watch/skip match. Uji satu pertandingan penuh dari kick-off hingga full-time, termasuk penyimpanan hasil dan kelanjutan kompetisi.

---

# BAGIAN II — CORE DEVELOPMENT PRINCIPLES

## 10. FEATURE PRESERVATION
Pertahankan semua fitur yang sudah ada. Rebuild UI tidak boleh menghilangkan fungsi lama. Jangan mengganti fitur berfungsi dengan placeholder atau menghapus modul tanpa audit dependensi dan persetujuan. Perbaikan harus meningkatkan kualitas tanpa mengurangi kemampuan aplikasi.

## 11. NO FALSE COMPLETION
Kode selesai bukan berarti fitur selesai; build berhasil bukan berarti siap rilis; aset tersedia bukan berarti terintegrasi; server online bukan berarti backend stabil. PASS hanya jika diuji dan ada bukti. Jika belum diuji, statusnya NOT TESTED.

## 12. SERVER AUTHORITY
Server adalah sumber kebenaran untuk akun, autentikasi, VIP/transaksi, ranking/statistik, hasil pertandingan online, inventaris/hak akses, banned status, dan cloud save. Client mengajukan perubahan; server memvalidasi dan memutuskan.

## 13. SECURITY FIRST
Terapkan least privilege, enkripsi, perlindungan signing key/secret, integrity verification, deteksi manipulasi, penolakan request tidak sah, audit log, backup/recovery, dan pengujian penyalahgunaan. Jangan bergantung pada satu lapisan keamanan.

## 14. FAIR PLAY
VIP tidak boleh memberi keuntungan kompetitif ilegal. Cegah manipulasi skor, statistik, ranking, dan hasil. Gunakan validasi server, sanksi berbasis bukti, mekanisme banding, dan perlindungan pemain jujur.

## 15. DATA INTEGRITY
Validasi integritas data resmi. Tolak perubahan tidak sah. Gunakan versioning/checksum/signature sesuai kebutuhan, cegah konflik sinkronisasi menimpa data valid, catat perubahan penting, dan pastikan pemulihan tidak menghilangkan progres sah.

## 16. NO BLIND MERGE
Periksa branch dan HEAD sebelum mengubah kode. Bandingkan perubahan tiap AI, identifikasi konflik kode/UI/database/aset, jangan merge seluruh branch secara membabi buta, pertahankan perubahan benar, jalankan tes setelah integrasi, dan catat commit serta hasil CI.

## 17. PERFORMANCE FIRST
Optimalkan CPU/GPU/RAM, loading aset, FPS, suhu, dan baterai. Cegah memory leak. Sesuaikan kualitas grafis dengan kemampuan perangkat. Jangan mengorbankan stabilitas demi efek visual.

## 18. USER EXPERIENCE
Navigasi harus jelas, semua tombol berfungsi, pesan error mudah dipahami, progres pengguna terlindungi, UI konsisten di portrait/landscape, animasi halus, dan aplikasi responsif pada perangkat yang didukung.

## 19. RELEASE DISCIPLINE
Tidak ada rilis dengan blocker kritis. Jangan klaim selesai tanpa bukti. Perubahan harus dapat ditelusuri. Backup sebelum perubahan berisiko, siapkan rollback, uji perangkat fisik, pertahankan versi 1.0.0 tanpa persetujuan perubahan, dan jangan menyentuh `main` tanpa instruksi eksplisit.

## 20. PRIORITAS KEPUTUSAN
1. Keamanan akun dan data.
2. Stabilitas aplikasi dan backend.
3. Integritas fitur dan gameplay.
4. Integrasi aset dan kompatibilitas.
5. Performa perangkat.
6. Kualitas UI/UX.
7. Fitur tambahan dan kosmetik.

Jangan menambah fitur baru ketika fitur inti masih memiliki masalah kritis.

## 21. DEFINITION OF DONE
Pekerjaan selesai hanya jika implementasi benar, fitur lama tidak rusak, tidak ada regresi, pengujian terkait berhasil, integrasi berhasil, bukti tersedia, dokumentasi/checkpoint diperbarui, dan risiko tersisa dilaporkan terbuka.

**Prinsip utama: KeeyX harus benar-benar berfungsi, aman, stabil, realistis, dan dapat dipercaya — bukan sekadar terlihat selesai.**

---

# BAGIAN III — FINAL RELEASE GATE

## 22. CHECKLIST FINAL

**UI dan fitur**
- [ ] UI/UX selesai; fitur lama dipertahankan.
- [ ] Semua fitur, tombol, tab, portrait, dan landscape diuji.

**Online/backend**
- [ ] OTP dan autentikasi lulus.
- [ ] Chat, All Rank, Online League, sinkronisasi lulus.
- [ ] Migrasi tervalidasi.
- [ ] Mixed-load test sesuai target lulus.
- [ ] Backup dan recovery diuji.

**PES2018/gameplay**
- [ ] Aset tervalidasi dan terintegrasi.
- [ ] Mapping pemain/tim benar.
- [ ] Model, skeleton, skinning, animasi diuji.
- [ ] Stadion/perlengkapan tampil benar.
- [ ] Gameplay dan simulasi lulus.

**Keamanan/VIP**
- [ ] Anti-tamper dan data protection diuji.
- [ ] Data penting divalidasi server-side.
- [ ] Ban/moderation berfungsi.
- [ ] VIP tidak dapat dimanipulasi dari client.
- [ ] Appeal dan audit log tersedia.

**Build/operasional**
- [ ] Native CI dan Backend CI lulus.
- [ ] APK release ditandatangani dan diuji di perangkat fisik.
- [ ] Tidak ada blocker kritis crash/ANR.
- [ ] Monitoring, backup, rollback tersedia.
- [ ] Release notes dan kebijakan privasi tersedia.

Jangan menyatakan READY FOR RELEASE jika pemeriksaan kritis belum PASS.

## 23. FORMAT LAPORAN SETIAP PEKERJAAN

**Nama pekerjaan:**  
**Branch:**  
**HEAD commit:**  
**Fitur yang diperiksa:**  
**File yang diubah:**  
**Commit:**  
**Hasil CI:**  
**Bukti pengujian:**  
**Bug ditemukan:**  
**Bug diperbaiki:**  
**Pekerjaan tersisa:**  
**Risiko rilis:**  
**Status:** PASS / PARTIAL / FAIL / NOT TESTED.

## 24. ATURAN KERJA FINAL

1. Pertahankan seluruh fitur yang ada.
2. Jangan mengulang pekerjaan yang selesai dan tervalidasi.
3. Jangan menimpa hasil AI lain tanpa membandingkan perubahan.
4. Integrasikan melalui audit, bukan merge besar membabi buta.
5. Jangan mengubah `main`.
6. Gunakan branch integrasi `keeyx-gptx`, kecuali ada instruksi baru.
7. Jangan membuat branch baru tanpa kebutuhan dan persetujuan.
8. Jangan klaim selesai tanpa hasil pengujian.
9. Jangan membuat APK sebelum integrasi dan pemeriksaan yang diperlukan selesai.
10. Catat perubahan dan checkpoint agar pekerjaan dapat dilanjutkan tanpa mengulang.

---


## 25. INTEGRASI TERARAH: KeeyX-Final → keeyx-gptx

**Baseline 26 Desember 2026 (WIB):**
- Source read-only: `KeeyX-Final` @ `64cf3af219f9db497e763fad73eeaf0b9ba0dce7`.
- Destination sebelum perubahan dokumen: `keeyx-gptx` @ `d1cd6485f6f564dc436144c6de6afa8544a5c26b`.
- Common ancestor: `195a0b3f9597fc42624d078f7a3183f65b0fa618`. [Compare](https://github.com/keeyx666/Native-Project/compare/keeyx-gptx...KeeyX-Final): Final memiliki 971 commit unik, GPTX 507 commit unik. Ini perbedaan riwayat, bukan jumlah fitur hilang.
- Sebelum kerja ini, tree app/backend/.github GPTX identik dengan baseline audit `9a14cab623bfe3c35423ff108e2a9b5a0a930c08`. Jangan mengulang bukti otomatis yang masih relevan.
- `main` @ `84d3deae6e61b11175dd5f69ff459522d2acbf3c` dan branch sumber tidak boleh diubah.

### 25.1 Inventaris keputusan integrasi

| Scope tree blob (Final vs GPTX) | Identik | Berbeda di path sama | Hanya Final | Hanya GPTX |
|---|---:|---:|---:|---:|
| app/src/main/java | 166 | 50 | 7 | 8 |
| app/src/main/res | 3 | 12 | 0 | 1 |
| app/src/test | 120 | 13 | 8 | 11 |
| backend (seluruh blob) | 108 | 13 | 0 | 29 |

Tree dibaca rekursif, tidak terpotong. Ini bukan audit semantik penuh; sumber-only belum tentu valid, target-only tidak boleh otomatis dibuang. Baseline legacy memiliki tree hash identik. Compare commits tidak dijadikan inventaris lengkap file karena daftar perubahan terbatas.

### 25.2 Batch kerja wajib, urutan dan kriteria penutupan

| Batch | Tugas tracker | Keputusan/aksi terarah | Gate selesai |
|---|---|---|---|
| F01 | T01 | Bekukan fitur baru; inventaris delta pada SHA aktual. Catat per kandidat KEEP GPTX / PORT TERPILIH / FIX / BLOCKED / IDENTICAL / OUT OF SCOPE serta alasan, dependency, bukti. | Semua kandidat sah yang relevan memiliki keputusan; tidak ada overwrite massal. |
| F02 | T02–T08 | Pertahankan backend server-authoritative, migrasi 046–056, cloud .Xsave fail-closed, autentikasi, chat/moderation, dan tes GPTX. Bandingkan kontrak kompatibel dan verifikasi blocker P0 di tracker. | Tes Native dan Backend lulus pada source relevan; staging/recovery serta perangkat yang belum diuji dicatat sebagai blocker. |
| F03 | T09–T10 | Gabungkan hanya perbaikan manajerial dan UI original yang terbukti belum ada; lindungi tiga mode, watch/skip otomatis, poin kompetitif tanpa taruhan. Review CareerScreens, GameScreens, GameShell, MainActivity, KxMasterLeague/KxMlPages/taktik, desain responsif GPTX. | Regresi fitur inti, orientasi dan dialog; tidak ada kontrol pemain manual dan tidak ada taruhan. |
| F04 | T11–T12 | Pertahankan policy audio, viewport, overlay dan desain GPTX. Bandingkan perbaikan audio/tema sah Final; perbaiki locale karena kedua branch masih fallback id dan tidak punya System Default. | Locale System/ID/EN, fallback EN, lifecycle VIP/free, artwork, timer, audio focus serta tes orientasi; sinkronisasi bahasa dan device E2E dibuktikan terpisah. |
| F05 | T13 | Buat keputusan hak penggunaan/distribusi sebelum integrasi aset. Jangan port aset, model, tekstur, musik atau tampilan game pihak ketiga yang dilindungi tanpa izin; gunakan aset asli atau berlisensi yang dapat diverifikasi. Pisahkan kandidat renderer independen dari aset. | Manifest hak, mapping, checksum dan pengujian runtime 3D/performa dengan aset yang sah; preview diagnostik bukan aset final. |
| F06 | T14–T15 | Jalankan verifikasi final stabilitas, accessibility, keamanan, dokumen dan signed release 1.0.0 setelah gate sebelumnya terpenuhi. | Bukti perangkat fisik, CI, recovery/rollback, izin distribusi, dan izin owner untuk release. |

### 25.3 Aturan eksekusi berkelanjutan

1. Baca AGENTS.md dan tracker/checkpoint/matrix/evidence sebelum setiap sesi; perbarui hanya delta sejak checkpoint. P0 dapat dikerjakan paralel secara konseptual sebagai modul independen, tetapi jangan menulis file yang sama bersamaan.
2. Untuk tiap kandidat: cek source dan target aktual, dependensi, kontrak dan tes; pertahankan yang identik, adaptasi perubahan relevan saja pada GPTX. Jangan checkout seluruh tree Final atau cherry-pick rangkaian commit tanpa review.
3. Jangan port modul taruhan historis, skema stake atau penyelesaian taruhan; jangan menyalin materi pihak ketiga yang tidak berizin. Pertahankan pengelolaan karier dan kompetisi poin tanpa taruhan.
4. Selesaikan satu batch koheren per commit; jalankan tes terkait, catat SHA, run ID, hasil serta batas pengujian. Jika CI masih menunggu, tulis PENDING, bukan PASS. Jangan reset progres yang sudah terbukti.
5. Jika perlu perangkat fisik, kredensial staging yang sah, izin aset atau keputusan owner, tandai BLOCKED dengan tindakan spesifik; lanjutkan pekerjaan independen yang aman. Jangan memalsukan bukti.
6. Gunakan `MASTER_TASK_TRACKER.md` untuk status tugas T01–T15, `FEATURE_MATRIX.md` untuk keputusan per kandidat, `DEVELOPMENT_CHECKPOINT.md` untuk task berikutnya, dan `RELEASE_EVIDENCE.md` untuk bukti runtime/CI. Directive ini adalah standar, bukan klaim progres.
7. Integrasi selesai hanya jika semua kandidat relevan telah diputuskan, blocker kritis ditutup, dan seluruh gate final lulus. Tidak perlu meminta konfirmasi untuk setiap perubahan rutin yang sudah diotorisasi; jangan deploy, rilis APK, ubah main, atau mengubah versi tanpa gate/izin.

# HASIL AKHIR YANG DITUJU

**KEEYX — Native Android Football Game** dengan UI profesional, seluruh fitur berfungsi, integrasi aset PES2018 tervalidasi, gameplay realistis, layanan online stabil, data terlindungi, sistem anti-cheat dan ban, VIP aman, serta siap dipublikasikan.

**Prioritas tertinggi: kualitas, keamanan, stabilitas, integritas data, dan kesiapan rilis.**
