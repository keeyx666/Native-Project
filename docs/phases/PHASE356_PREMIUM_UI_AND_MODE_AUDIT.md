# PHASE356 — Premium UI, mode navigation, VIP/Non-VIP audit
Tanggal: 21 Desember 2026
Branch audit: `KeeyX-Update`
Status: AUDIT AWAL — belum implementasi redesign

## Tujuan
Menjadi baseline audit sebelum perombakan UI native Android Java. Arah desain yang disetujui: realistis, premium, solid, rapi, fotografi sepak bola natural, dan tidak terlihat seperti template generik/AI. UI dikerjakan sebelum mesin/renderer 3D.

## Bukti kode yang diperiksa
- `app/src/main/java/com/keey/x/GameShell.java`
- `app/src/main/java/com/keey/x/GameScreens.java`
- `app/src/main/java/com/keey/x/MainActivity.java`
- `app/src/main/java/com/keey/x/KxUi.java`
- `app/src/main/java/com/keey/x/KxTheme.java`
- `app/src/main/java/com/keey/x/ThemeManager.java`
- `app/src/main/java/com/keey/x/NativeVipAccessPolicy.java`
- `app/src/main/java/com/keey/x/NativeVipFeatureGate.java`
- `app/src/main/java/com/keey/x/VipStatus.java`

## Temuan UI saat ini
1. **Kerangka navigasi** — `GameShell.SECTIONS` masih berorientasi modul karier (Beranda, Klub, Transfer, Perkembangan, Keuangan, Pelatih, Musim, Editor, Pengaturan, Pemain, Sejarah, Master League). Beranda memiliki tab Online, tetapi X LEGACY, X LEAGUE, dan X MAJESTY belum tampil sebagai tiga pintu mode utama yang eksplisit.
2. **Identitas mode** — label/brand final `X LEGACY`, `X LEAGUE`, `X MAJESTY` dan slogan `Three Worlds. One Football Universe.` perlu diterapkan konsisten pada pemilih mode, header, intro, dan materi UI.
3. **Beranda ML** — `GameScreens.home()` masih menampilkan hero pemain pilihan acak yang disimpan di preferences, kartu ringkasan dengan radial glow/garis aksen, pergantian klub, tindakan cepat, dan catatan save. Ini berfungsi sebagai dashboard data, tetapi perlu hierarki editorial yang lebih matang: identitas klub, foto/hero pemain yang relevan, pertandingan berikutnya, hasil terakhir, dan shortcut yang terkurasi.
4. **Aksen visual** — `KxUi` masih mendukung efek LED/shadow dan komponen bertema Matchday; `home()` memakai radial gradient/glow. Redesign harus mengurangi efek dekoratif dan mengutamakan permukaan solid, kontras, tipografi, foto natural, dan data yang mudah dipindai.
5. **Tema Free/VIP** — `MainActivity.applyTheme()` sudah memakai Black Titanium netral untuk Free dan tema klub untuk VIP; `KxTheme.apply()` juga mengabaikan override tema jika VIP tidak aktif. Ini sejalan dengan keputusan terbaru: Free tetap standar, VIP dapat mengustomisasi tema.
6. **Status VIP** — sumber entitlement dipusatkan di `VipStatus` dan tidak mengambil status VIP dari metadata save. Ini harus dipertahankan. Semua layar VIP perlu menampilkan status, masa aktif, benefit, dan kondisi terkunci secara jelas.
7. **Daftar benefit VIP** — `GameScreens.vipScreen()` saat ini masih menuliskan musik sebagai Gratis dan tema sebagai Gratis. Ini bertentangan dengan keputusan produk terbaru yang menetapkan playlist, tambah lagu, EQ, kontrol volume, overlay mengambang, dan pemutaran background sebagai benefit VIP. Perlu audit seluruh gate musik dan teks benefit sebelum UI VIP final.
8. **Mode online** — `onlineScreen()` saat ini menggabungkan panel All Rank dan Liga Online dalam satu halaman. Perlu dipisah secara visual dan navigasional agar X LEAGUE dan X MAJESTY tidak terasa sebagai satu mode.
9. **Istilah All Rank** — salinan UI yang diperiksa menyebut taruhan/pertaruhan dan pemotongan saldo GM. Fitur berbasis taruhan tidak boleh menjadi alur produk; audit berikutnya harus mengubah konsep ini menjadi poin/biaya kompetisi non-taruhan yang aman dan transparan, tanpa mempertaruhkan saldo atau aset pengguna.
10. **Foto pemain** — home hero memakai foto pemain melalui `PlayerPhotoView`, tetapi pemilihan acak kurang kuat sebagai identitas beranda. Redesign harus menggunakan foto yang benar-benar terkait dengan klub/kapten/pemain unggulan yang sah dari data, dengan fallback avatar jika aset tidak tersedia.

## Arah desain yang ditetapkan
- **X LEGACY**: dashboard karier offline; fokus klub, musim, matchday, skuad, transfer, kontrak, trofi, dan keuangan karier.
- **X LEAGUE**: dashboard kompetisi resmi online; fokus status klub, divisi/grup, jadwal, klasemen, hasil, promosi/degradasi, dan notifikasi.
- **X MAJESTY**: dashboard ranking global online; fokus profil kompetitif, poin/rating, statistik, riwayat peringkat, dan matchmaking non-taruhan.
- Ketiga mode harus terpisah dalam navigasi dan sumber data. Perpindahan mode tidak boleh mencampur atau menghapus progres.
- Visual: solid black/graphite/navy, aksen champagne/platinum atau aksen klub hanya pada VIP, tanpa transparansi global, tanpa neon/glow berlebihan, kartu tidak berlebihan, layout portrait/landscape native.
- Foto harus natural, relevan, dan menjadi bagian layout; hindari gambar dekoratif yang tidak memiliki hubungan dengan data.
- VIP dan Non-VIP harus sama-sama mendapat akses permainan inti. VIP hanya membuka benefit yang ditetapkan; tidak boleh memberi keuntungan kompetitif tidak adil.
- Musik Non-VIP dan VIP mengikuti keputusan produk yang tercatat di `STATUS_CHECKPOINT.md`; sinkronisasi status VIP saat aplikasi aktif harus dipertahankan dan diuji.

## Urutan implementasi berikutnya
1. Tetapkan arsitektur pemilih tiga mode dan navigasi utama pada GameShell.
2. Redesign dashboard X LEGACY sebagai layar pertama; jangan menghapus fungsi yang sudah ada.
3. Pisahkan dashboard X LEAGUE dan X MAJESTY serta sumber data masing-masing.
4. Audit ulang Settings > VIP, katalog benefit, dan semua gate musik agar sesuai matriks VIP/Non-VIP terbaru.
5. Audit portrait/landscape, ukuran layar, aksesibilitas, dan performa foto.
6. Jalankan unit test/build CI; uji perangkat diperlukan sebelum menyatakan UI selesai.

## Batasan
- Dokumen ini mencatat temuan audit awal, bukan klaim redesign telah diimplementasikan.
- Tidak mengubah data gameplay atau backend pada tahap audit ini.
- Tidak mengubah `main`; seluruh pengerjaan tetap di `KeeyX-Update`.
- Jangan menyatakan build/perangkat terverifikasi kecuali ada hasil yang dapat diperiksa.
