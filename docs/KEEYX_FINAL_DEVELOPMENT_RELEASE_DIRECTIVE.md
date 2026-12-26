# KEEYX — FINAL DEVELOPMENT & RELEASE DIRECTIVE

**Versi dokumen:** 1.0  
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

# HASIL AKHIR YANG DITUJU

**KEEYX — Native Android Football Game** dengan UI profesional, seluruh fitur berfungsi, integrasi aset PES2018 tervalidasi, gameplay realistis, layanan online stabil, data terlindungi, sistem anti-cheat dan ban, VIP aman, serta siap dipublikasikan.

**Prioritas tertinggi: kualitas, keamanan, stabilitas, integritas data, dan kesiapan rilis.**
