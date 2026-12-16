# Changelog KeeyX

## Master League: penggemar & hadiah fans
- Beranda Master League punya kartu Penggemar: jumlah, perubahan laga terakhir, bar menuju hadiah berikutnya, dan tombol Klaim.
- Penggemar dihitung dari laga yang sudah dimainkan (menang +, seri sedikit +, kalah −; kandang lebih besar; bonus selisih gol) dan disimpan di save (iml_fans_v1).
- Halaman "Hadiah Penggemar": 10 target berikutnya dengan hadiah dana klub; hadiah yang siap diklaim sekaligus.

## Splash lebih hidup
- Latar bergaya lapangan: lingkaran tengah dan garis tengah tergambar bertahap, pita miring bertema meluncur masuk.
- Kilau emas berdenyut di belakang X, debu cahaya naik pelan, bar loading berujung bulat dengan kepala bercahaya, petunjuk "Ketuk untuk melewati".
- Warna aksen latar mengikuti tema; mode performa ringan melewati kilau dan partikel.

## Gerbang login saat app dibuka
- Layar "Masuk dulu" dengan tombol Login Google dan Login Email/OTP. Akun baru dibuat otomatis saat pertama masuk.
- Wajib hanya bila server KeeyX sudah dikonfigurasi (KEEYX_API_BASE_URL terisi) dan belum ada sesi akun tersimpan; tanpa server aplikasi dibuka seperti biasa.
- Tombol Google hanya muncul bila KEEYX_GOOGLE_WEB_CLIENT_ID terisi. Pengguna yang sudah pernah masuk tidak diminta login lagi.

## Panel musik luar app mengikuti index
- YouTube: ketik judul untuk mencari (membuka hasil pencarian YouTube di kotak panel) atau tempel link. Menutup panel tidak menghentikan video; hanya tombol X di kotak YouTube atau tombol power yang mematikannya.
- Tombol video on/off di header Playlist (ikon kamera): bila mati, video file dan kotak YouTube disembunyikan, tombol YT hilang, suara tetap jalan. Pilihan tersimpan.
- YouTube: tombol YT di header Playlist; tempel link, video diputar oleh player resmi YouTube (IFrame) di kotak 16:9 di panel. Musik KeeyX dijeda otomatis. Tidak melewati equalizer, penguat volume, atau fade.
- Video klip seperti YouTube: "Tambah lagu" kini menerima file video (mp4 dll). Saat file video diputar, gambar tampil 16:9 di atas panel musik dan suaranya tetap jalan walau panel ditutup.
- Fade in 1,5 detik saat lagu mulai atau dilanjutkan, fade out 2,5 detik di akhir lagu (lagu pendek di bawah ±9 detik tidak di-fade out).
- Hemat baterai: piringan luar memeriksa status musik tiap 4 detik saat tidak ada musik (1 detik saat musik jalan atau panel terbuka).
- Cincin aksen di tepi piringan (di dalam dan di luar app) dihapus.
- Pojok atas panel di luar app: tombol buka KeeyX (ikon putih) dan tombol power merah dengan konfirmasi (matikan musik, hapus notifikasi, keluar), seperti index.
- Ikon prev, play, pause, next, stop, acak, ulang, volume, tutup digambar vektor putih (tidak lagi jadi kotak kosong atau emoji berwarna).
- Piringan overlay aktif di mana saja selama KeeyX tidak terbuka, tanpa menunggu musik diputar.
- Panel musik: ikon perangkat keluaran (speaker HP, headset kabel, Bluetooth) beserta persen baterai (baterai perangkat Bluetooth bila bisa dibaca, selain itu baterai HP).
- Suara: penguat volume baru (LoudnessEnhancer, bawaan +7 dB, geser sampai +15 dB di Pengaturan musik), equalizer aktif bawaan dengan kurva ringan dan bass 30%.
- Notifikasi "Tombol volume aktif" dan notifikasi musik disembunyikan (kanal baru tanpa tampilan).

## Master League gaya eFootball PC
- Mode Master League terpisah (Beranda › Master League): menu samping, Kembali/Lanjut. Warna mengikuti tema UI (logo klub atau warna pilihan di Tampilan › Tema).
- Beranda, Jadwal per bulan + panel laga, Skuad (kartu di lapangan + cadangan), Klasemen.
- Transfer & Scouting: pasar dengan bintang, filter posisi/bintang, cari, urut OVR/nilai; bakat muda; daftar jual; pemain bebas; riwayat; laporan scout + tawar/jual.
- Perkembangan: rencana mingguan (ketuk hari: Libur/Pemulihan/Normal/Intens, muatan pekan, fokus tim), latihan individu per pemain (atribut naik +1 tiap 100 poin, dihitung tiap pekan), catatan perkembangan, akademi.
- Keuangan: halaman gaya Master League (dana, gaji & batas gaji, operasional musim, riwayat transaksi).
- Musim: ringkasan posisi, top skor & assist, liga lain, Eropa, riwayat musim & trofi.
- Piringan musik (di dalam dan di luar KeeyX) bisa digeser bebas; tidak lagi menempel ke tepi.
- Playlist: lagu yang sedang diputar otomatis naik ke posisi teratas, seperti di index.
- Di luar KeeyX: ketuk piringan membuka panel KeeyX Musik yang sama persis dengan di dalam aplikasi (lirik, playlist, timer, volume).
- Detail pemain: figur berjersey klub yang bisa diputar, wajah asli otomatis dari pesdb (ID kartu save = ID pesdb).


## 1.0.0 — build 10008 (final)
- Ringkasan › Match: kartu laga berikutnya gaya Master League (logo kedua klub, kekuatan, 5 laga terakhir, tanggal, kandang/tandang, peluang menang/seri/kalah).
- Karier baru dengan PEMAIN ASLI: bila save asli sedang terbuka, skuad semua klub di liga diambil dari data dunianya
  (nama, posisi, OVR, umur, negara); pemain klubmu yang lengkap di save sumber ikut skill, atribut & gaya mainnya.
- Warna 100% index: seluruh palet ikut klub (latar, kartu, garis, teks), tombol utama gradasi aksen; mode brand
  FC Barcelona (CLUB_BRAND) untuk tombol, judul, header dan X logo.
- ⚙ dan 💧 kini panel melayang seperti index (#setPanel, #glPanel): Pemutar musik, Piringan, Tombol musik, Bahasa,
  Tombol volume, Pengaturan lainnya; Mode tampilan Biasa/Transparan + Transparansi/Gelap.
- Overlay musik: pilih lagu tidak macet lagi (lompat lagu tanpa mengirim ulang 250 lagu; playlist hanya mewarnai ulang
  baris yang berubah); logo klub samar di panel lebih besar.
- Pemain asli dari pesdb: di karier baru (belum main/edit), Pemain › "Sinkron pemain asli dari pesdb" — tempel link
  daftar pesdb yang difilter Club; nama, posisi, negara, atribut, skill & OVR dipasang sesuai posisi, nilai asli dicap ulang.
- Pelatih: foto bisa dipilih sendiri (ketuk avatar), kontrak tampil rapi (bukan teks mentah), label Taktik/Motivasi/Kebugaran/Disiplin.
- Lanskap layar penuh: bilah sistem disembunyikan (diulang saat fokus kembali), latar sampai area kamera, isi tidak tertimpa.
- Tombol musik di luar KeeyX: piringan album melayang di atas aplikasi lain selama musik aktif (ketuk = ⏮ ⏯ ⏭,
  tahan = buka KeeyX, geser = pindah); izin sama dengan tombol volume, langsung ke sakelar izin tanpa dialog.
  Tidak ada lagi permintaan izin notifikasi saat memutar musik.
- Tombol volume: gambar (logo klub/album/galeri) memenuhi seluruh bulatan; + dan − tanpa gambar.
- Simbol ⏮ ⏯ ⏭ ⏹ selalu putih (tidak berubah jadi emoji berwarna).
- Pengaturan dirampingkan: tab Data Pack & Mod PES dihapus (juga pop-up unduh komentator saat buka app); Tampilan kini
  berisi Mode tampilan + satu kartu Tema (warna klub, warna bebas, preset; tab Tema digabung) (Performa, Frame rate, Logo klub, Klub di ligamu dihapus; bawaan: performa penuh, Hz maksimal, logo otomatis).
- Logo header seperti index: "Keey" besar (22sp, tebal), putih, tanpa bingkai, X menempel; kilat X tanpa kotak (cahaya tidak terpotong).
- Promo VIP kini untuk SEMUA paket: workflow "Atur Promo VIP" memakai diskon persen (1–80) + lama hari; banner
  "Diskon X% semua paket VIP · mulai Rp..", daftar paket VIP menampilkan harga promo, dan server (PROMO_JSON_URL)
  menagih harga promo yang sama.
- CI: langkah Android SDK memakai android-actions/setup-android; alias keystore dideteksi otomatis (atau secret
  KEY_ALIAS), tipe JKS/PKCS12 otomatis, KEY_PASSWORD opsional.
- CI: tes backend disesuaikan ke satu workflow build-native.yml (workflow lama build-native-update.yml dihapus); APK rilis kini diverifikasi apksigner.
- **Karier baru tanpa save**: Menu › Karier baru → pilih liga (Premier League, La Liga, Serie A, Bundesliga,
  Ligue 1) → pilih klub (nama asli) → nama pelatih. Dunia dibuat KeeyX: 25 pemain fiktif per klub (nama/foto bukan
  eFootball), jadwal liga dua putaran, klasemen, dana klub, gaji, pelatih, pemain bebas. Semua layar langsung jalan;
  tekan Simpan untuk membuat file .Xsave.
- **Menu utama gaya game** di Beranda: Match (laga pekan berikutnya: Lewati / Tonton / Main sendiri), Online,
  Karier baru (tombol Main PES dihapus dulu; Mod PES di Pengaturan tetap ada). Layar awal tanpa save: Mulai karier baru, Buka save, Match, Online, Musik, Pengaturan.
- **Beranda › Online**: tab baru berisi laga realtime, simulasi, rank, dan tanding lokal.
- **Taktik dua set**: Klub › Taktik punya pilihan Karier dan Match Online (formasi, gaya main, pergantian terpisah).
- **Match Online pakai nilai asli**: tiap pemain menyimpan nilai asli bertanda cek (`_kx_base`). Editan pemain
  berlaku di karier, tetapi di laga online/tanding lokal kekuatan kembali ke nilai asli. Nilai asli yang diubah
  manual ditolak. Save lama dicap otomatis selama editor pemain belum pernah dipakai.
- Statistik laga (main/gol/assist) tidak lagi menandai save sebagai "editor pemain dipakai".
- **Tampilan mengikuti index.html**: header dengan logo KeeyX berbingkai, subjudul "Klub S1", tombol ⚙ · ID · XI ·
  Buka · Simpan; menu 5 tab persis index (Ringkasan, Pemain, Keuangan, Pelatih, Sejarah) dengan ikon ◉ 👤 € ♞ ★;
  Ringkasan = kartu liga + kotak stat (Klub, Liga, Musim, Putaran, Peringkat, Poin, M/S/K, Tanggal game, Jumlah
  pemain); layar awal = kotak "Buka file save" + kartu menu + Cara pakai. Fitur tambahan KeeyX (Match, Online, Klub,
  Musim, Transfer, Perkembangan, Editor, Pengaturan) ada di kartu Match dan Menu lainnya. XI membuka Skuad.
- **Overlay musik model index.html + album & lirik**: tombol jadi piringan di tepi layar (geser, menempel kiri/kanan,
  posisi diingat). Bila lagu punya sampul album, piringan berubah menjadi gambar album yang berputar saat memutar.
  Panel "KeeyX Musik": sampul + judul + artis, lirik berjalan (tersinkron 3 baris / lirik biasa), bilah waktu yang
  bisa digeser, ⏮ ▶ ⏭ ⏹ mode, volume, Playlist (cari lagu, Timer, ketuk lagu untuk memutar, Tambah lagu dari HP,
  Kosongkan), "Designed by KeeyX". Lanskap: playlist di kolom kanan. Logo klub samar di pojok panel (VIP).
  Tombol Kembali menutup panel. "Tambah lagu dari HP" kini menambah ke playlist, bukan mengganti.
- **Banner rilis & promo di Ringkasan** (seperti #promoBn index.html): "KeeyX v1.0.0 sudah rilis!" (sekali per versi,
  ketuk → Yang baru); promo VIP "KeeyX VIP sudah hadir!" Diskon X% semua paket (mulai Rp50.000 dicoret) / 7 hari + "Promo berakhir … · sisa
  waktu"; "VIP kamu sudah berakhir"; pengingat perpanjang saat sisa hari ≤ 2–7. Tombol ✕ menyembunyikan sampai besok.
  Promo diatur kapan saja lewat workflow **Atur Promo VIP** (lama: 7/10/14/… hari atau 0 = matikan, tanggal mulai,
  harga promo, harga coret, paket hari) tanpa build ulang: workflow menulis promo/promo.json, app membacanya
  (dicek ulang tiap 30 menit, tetap jalan offline dengan data terakhir). Repo harus publik.
- **Rilis final 1.0.0**: tanpa label Beta (uji beta: variable KEEYX_BETA=true); APK bernama KeeyX-1.0.0.apk.
  Workflow dirapikan: Build KeeyX 1.0.0, Atur Promo VIP, dan Buat kode VIP (aktif lagi; ID * = satu kode untuk
  semua perangkat, mis. untuk trial bersama); link Data Pack/komentator tidak lagi ditulis
  di sumber, hanya dari GitHub Secrets.
- **Login akun**: Pengaturan › Akun kini benar-benar login: Email (kode 6 digit ke email) dan Google (Credential
  Manager, pilih akun Google di HP). Sesi tersimpan terenkripsi, token akses diperbarui otomatis. VIP dari server
  (pembayaran otomatis) kini dipakai VipStatus. Butuh KEEYX_API_BASE_URL (+ KEEYX_GOOGLE_WEB_CLIENT_ID untuk Google).
- **Server VPS**: backend/deploy/setup-vps.sh (satu perintah: Docker, PostgreSQL, HTTPS otomatis, kunci VIP,
  migrasi) + backend/deploy/DEPLOY_VPS.md.
- **Tombol volume melayang** (dipindah dari arsip legacy-hybrid VolumeService): + / − di tepi layar, di atas semua
  aplikasi (juga saat main PES), tetap hidup walau KeeyX ditutup. Pengaturan › Tombol volume: nyala/mati (izin
  "Tampil di atas aplikasi lain"), warna ikut tema / warna sendiri, ukuran, transparansi, bagian terlihat, jarak,
  30 model, gelembung. Gambar di tombol: logo klub aktif / pilih logo klub lain / gambar album lagu yang diputar
  (ikut berganti) / gambar dari HP / tanpa gambar. Fitur VIP (sama seperti versi lama).
- **Mode tampilan Transparan (glass)** seperti 💧 di index: latar aplikasi tembus (wallpaper HP terlihat) dengan
  slider Transparansi 0–85% dan Gelap 0–90%. Tombol 💧 di header, juga di Pengaturan › Tampilan.
- **Petir di huruf X**: X pada logo header, judul "KeeyX Musik", dan "Designed by KeeyX" disambar petir berkala
  (siklus 5 detik seperti kxBolt di index); hemat baterai di luar sambaran; diam di mode HP kentang.
- **Logo klub samar di dialog** (VIP), seperti index.
- **Tombol musik**: ukuran 60–160% dan bagian piringan yang terlihat 30–100% (Pengaturan › Musik).
- **Keyboard saat cari lagu**: panel musik naik tepat di atas keyboard, bagian sampul/lirik/kontrol dilipat
  sementara (potret) supaya kolom cari & playlist terlihat; tombol Cari di keyboard menutup keyboard.
- **Layar kunci / notifikasi musik**: judul memakai judul lagu dari metadata, bukan nama file "Artis - Judul".
- **Perbaikan tombol musik melayang (panel tidak bisa dibuka)**: di lanskap tombol jatuh di bawah bilah navigasi
  sistem (samping kanan), jadi ketukan diambil sistem. Posisi kini dihitung ulang setiap rotasi/perubahan inset dengan
  jarak bilah sistem meski sedang disembunyikan; panel musik muncul tepat di atas tombol, dan bila gagal ada pesan.
- **Lanskap**: menu 5 tab di samping kiri (vertikal), header di atas, isi maks 860 dp di tengah. Orientasi dibaca
  dari ukuran layar sebenarnya (perbaikan kerangka potret yang muncul di layar lanskap).

## 1.0.0 Beta — beta test (build 10003)
Versi final tetap 1.0.0; label "Beta" dimatikan saat rilis final (KEEYX_BETA=false).
- Mod PES: pilih aplikasi tujuan, Port (com.pes2018.port) atau Elmahwos (com.elmahwos.pes2018); folder patch
  dan pemilih folder mengikuti pilihan.
- Perbaikan crash: memutar musik membuat aplikasi tertutup (SecurityException WAKE_LOCK, Android 12, POCO X3 NFC).
  Izin WAKE_LOCK ditambahkan dan setWakeMode hanya dipasang bila izinnya ada. Android 13+: izin notifikasi
  diminta sekali saat pertama memutar musik supaya kontrol musik tampil di notifikasi.
- Sapu bersih crash:
  - Musik: layanan langsung masuk foreground saat antrean dikirim (antrean kosong / lagu gagal dibuka tidak lagi
    memicu "did not call startForeground"); perintah volume/mode/timer dan mulai memutar tidak menutup aplikasi
    bila Android menolak layanan latar.
  - Dialog tidak ditampilkan/ditutup saat layar sudah tertutup (BadTokenException / "not attached to window").
  - Pemilih file atau tautan yang tidak tersedia di HP tidak menutup aplikasi (ActivityNotFoundException).
  - Diperiksa aman: PendingIntent (FLAG_IMMUTABLE), tidak ada receiver/alarm/getaran tanpa izin, jaringan & foto
    di thread latar, equalizer dibungkus pengaman, input angka di dialog sudah dibungkus try.
- Data Pack: tombol **Impor file** (pilih .zip/.rar yang sudah ada di HP), juga di pop-up awal komentator.
- Editor › Formasi baru: geser titik pemain di papan (preset, ofensif/defensif), tahan untuk isi angka, Urungkan;
  susunan starter/cadangan/kapten dalam satu daftar. Perubahan ditulis ke save lewat repositori karier
  (editor lama bisa kehilangan perubahan karena baris skuad tersimpan sebagai teks).
- Semua dialog bergaya KeeyX (kartu gelap membulat, tombol warna aksen, tanpa huruf kapital semua).
- Layar Pemain, editor pemain, Riwayat, Pelatih, dan Dana memakai warna, judul, kartu, dan tombol yang sama
  dengan layar lain, termasuk tema warna pilihan; teksnya ikut bahasa HP.
- Tema: pilihan Warna klub langsung di tab Tema (tombol "Tema klub (lama)" dihapus).
- Kroscek: latar dialog dipasang sebelum tampil (menu grid tetap transparan), tombol dialog langsung bergaya
  (tanpa kedip); terjemahan bentrok "Otomatis"/"Sepak pojok" dibereskan (tendangan sudut di laga kini
  "Tendangan sudut"); 35 terjemahan Inggris yang kurang ditambahkan; kode gaya tim berupa angka tidak lagi
  tampil di Formasi. Diuji pada save uji: 2 preset × 11 titik (X 3–43, Y 16–88) dan edit tersimpan ke save.
- Editor › Pemain baru: chip filter posisi (Semua/GK/Bek/Gelandang/Penyerang) dan chip urutan, daftar satu kartu
  dengan nomor, foto, posisi, umur, negara, CA/PA, rating.
- Edit pemain baru: kartu pemain + tab Profil · Posisi · Kemampuan · Skill · PESDB; pilihan (negara, kaki, posisi,
  gaya bermain) lewat daftar pilih; grid kecakapan posisi baru; skill bisa dihapus satu per satu; tombol Simpan tidak
  tertutup tombol musik. Semua fungsi lama tetap (impor PESDB, foto kartu, nomor, kunci, kontrak, kemampuan).
- Bahasa Inggris: label editor, nama posisi, negara, gaya bermain, dan nama skill KeeyX versi Inggris
  (terjemahan nama KeeyX sendiri, bukan nama eFootball).
© 2026 KeeyX.Corp

### Fitur
- **Mode karier lengkap**: Beranda, Klub (skuad, pemain, kontrak, penghargaan, taktik), Transfer, Perkembangan
  (catatan, akademi, latihan), Keuangan, Pelatih, Musim (klasemen, jadwal, statistik, liga lain, Eropa), Editor.
- **Laga**: Lewati (mesin deterministik), Tonton (laga 2D + selebrasi gol), Main sendiri (stik sentuh / gamepad),
  laporan statistik & rating pemain, Pemain Terbaik.
- **Taktik & manajer**: 6 formasi, 5 gaya main, bonus coaching, stamina, rencana pergantian (maks 5),
  manajer di pinggir lapangan.
- **Tanding lokal**: 2 HP satu Wi-Fi/hotspot, taktik ikut, hasil diverifikasi identik di kedua HP.
- **Editor pemain** + impor data pemain dari pesdb; editor pelatih, dana klub, kontrak.
- **Mod PES 2018 (port Android)**: pasang patch lengkap & pilihan (manajer, ruang pers, scoreboard) dari zip,
  zip ber-password didukung.
- **Data Pack & komentator**: unduh 1 tombol, 2 tautan (utama + cadangan), lanjut unduhan.
- **VIP offline** dengan kode VIP.
- **Pemutar musik** latar + equalizer.
- **Tampilan**: UI mengikuti desain asli KeeyX, potret & lanskap (tombol), tema warna bebas + preset,
  font & bahasa ikut sistem HP (ID/EN), intro KeeyX.Corp, layar "Yang baru".
- **Kinerja**: 3 tingkat kualitas otomatis, frame rate ikut layar atau pilihan, mode HP kentang.
- **Keamanan save**: .Xsave terenkripsi, pengaman versi (mode lihat saja untuk format asing), cadangan & autosave,
  penanda integritas (save simulasi tidak layak kompetitif).

### Performa penuh (bawaan semua HP)
- Kualitas dikunci Tinggi, refresh rate maksimal layar (mis. 120 Hz di POCO X3 NFC), tanpa penurunan otomatis.
- Layar tetap menyala selama laga; aplikasi ditandai kategori game (dikenali mode game HP).
- Mode Otomatis & Hemat tetap bisa dipilih di Pengaturan › Tampilan.

### Diperbaiki menjelang rilis
- Error kompilasi di Editor Pemain (`CareerScreens.text` menerima ukuran huruf pecahan).
- Kerangka UI (header, navigasi bawah) disamakan dengan desain asli (index.html).
- Tombol musik melayang tidak lagi menutupi navigasi bawah.
- Subjudul header dobel ("KeeyX · SAVE EDITOR") dihapus.
- Data Pack: celah kosong & panduan yang tidak sesuai dihapus; cegah unduhan dobel.
- Teks penjelasan yang tidak perlu dihapus/diringkas di seluruh aplikasi; catatan teknis tidak lagi tampil.
- Tab Akun & Wallet (butuh server, belum aktif) disembunyikan; VIP tetap lewat kode offline.
- Main sendiri: formasi, gaya main, bonus coaching, stamina (bar di bawah pemainmu) & pergantian ikut berlaku.

### Diketahui / belum
- Belum diuji menyeluruh di perangkat fisik; lihat docs/release/RELEASE_CHECKLIST_1.0.0.md.
