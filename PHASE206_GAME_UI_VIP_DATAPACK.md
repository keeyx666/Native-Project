# Phase 206 — UI Matchday, VIP offline, Data Pack, mode ringan, kemasan rapat

## Tampilan baru (desain orisinal, bukan tiruan game)
- Kit UI "Matchday" (KxUi): suasana stadion malam + cahaya lampu berwarna klub, kartu program
  pertandingan, tag siaran berbentuk pil, papan skor LED, lencana rating bulat bertingkat.
- Kerangka (GameShell): dock navigasi melayang (vertikal di lanskap, mendatar di potret), tab pil,
  bilah status LED. Orientasi lewat tombol (tanpa rotasi otomatis), tersimpan; Activity tidak dibuat
  ulang saat putar (configChanges di manifest).
- Beranda: kartu laga berikutnya bergaya papan skor LED. Skuad: papan taktik pelatih (bingkai
  aluminium, garis kapur, pemain sebagai magnet warna kaus klub). Jadwal: strip perjalanan musim.
- Pemain di papan taktik diberi ukuran minimum dan dijepit agar nama/lencana tidak terpotong tepi;
  di lanskap lebar lapangan dibatasi mengikuti tinggi layar supaya tidak gepeng.

## Nama & lambang
- Nama klub ASLI untuk 180 klub (ClubNames.java); nama versi game tidak dipakai.
- Nama skill buatan KeeyX untuk 57 skill (GameData.SKILL_NAMES); nama resmi hanya dipakai internal.
- Avatar pemain orisinal (siluet kaus warna klub), tanpa gambar/foto dari game mana pun.
- Lambang klub dari FootyLogos.com, diunduh saat dibutuhkan lalu disimpan HD (maks 512 px) di HP;
  tidak dibundel di APK.

## VIP offline (Kode VIP)
- NativeProCode: verifikasi kode bertanda tangan ECDSA P-256 untuk ID perangkat (format sama dengan
  Kode Pro KeeyX lama -> kode lama tetap berlaku bila APK ditandatangani keystore yang sama).
- VipStatus: VIP aktif bila Kode VIP sah ATAU VIP akun server terverifikasi. Data di save tidak pernah
  jadi bukti VIP. Fitur VIP: aksi massal pemain, ubah dana klub & saldo pelatih (serta Lewati laga,
  tanding lokal, main langsung yang menyusul). Gratis: lihat semua data, edit pemain satuan, susunan,
  kontrak, trofi, impor/ekspor save, Data Pack, musik, tema.
- Layar Pengaturan > VIP: status, ID perangkat (salin), masukkan kode, pembagian fitur.
- Workflow "Buat Kode VIP" (buat-kode-vip.yml): membuat kode per-perangkat/universal dengan masa
  berlaku; memverifikasi kunci privat (PRO_PRIVATE_KEY) cocok dengan kunci publik aplikasi.

## Tanda integritas (fail-closed kompetitif/online)
- SaveIntegrity: SEMUA jalur tulis (pemain, dana, pelatih, trofi/riwayat, susunan, kontrak, transfer,
  aksi cepat) menandai keeyx_integrity.player_editor_used=true, competitive_eligible=false, dan alasan
  per jenis. Save yang diubah KeeyX otomatis tidak layak mode kompetitif/online; offline tak terpengaruh.

## Data Pack
- Dua pack: Data (folder privat app) dan Komentator (Download/narracao_origem). Mendukung .zip & .rar,
  termasuk ber-password (zip4j + junrar). Password komentator bisa dari build (teracak), jadi pengguna
  tak perlu mengetik.
- Unduhan dilanjutkan bila terputus (HTTP Range); arsip disimpan sampai ekstrak berhasil (password
  salah/relog tidak mengunduh ulang). Cek ruang penyimpanan sebelum unduh.
- Resolver tautan: link halaman MediaFire dan GoFile otomatis diubah jadi unduhan langsung.
- Link bawaan ditanam di build (bisa dioverride lewat GitHub Variables KEEYX_DATA_URL/KEEYX_KOMENTATOR_URL).

## Mode ringan (HP kentang)
- KxPerf: otomatis aktif di HP RAM rendah (isLowRamDevice/RAM<3,5GB/memoryClass/<=4 inti), bisa dipaksa
  di Pengaturan > Tampilan. Mematikan gradasi/bayangan/kilau/glow, logo didekode lebih kecil, cache lebih
  kecil, tanpa animasi. Shader tidak dibuat ulang di onDraw; SeasonData di-cache per perubahan save.

## Kemasan rapat (R8)
- Build rilis: minifyEnabled + shrinkResources + proguard-android-optimize + proguard-rules.pro.
  Nama kelas/metode disamarkan, kode/resource tak terpakai dibuang, log dihapus. Peta de-obfuscate
  (mapping.txt) diunggah sebagai artefak privat terpisah. Catatan jujur: ini mempersulit, bukan
  memustahilkan, pembongkaran APK; rahasia asli tetap tidak ditaruh di dalam APK.

## Lain-lain
- Hanya format .Xsave (dukungan .imlsave lama dibuang dari UI).

## Batas yang diuji
- javac terhadap stub Android: 0 error (257 kelas). Tes JVM: 20/20 (SeasonData, NativeProCode,
  SaveIntegrity, DataPackManager, NativeCareerRepository). E2E save asli: dekripsi -> edit (tanda
  integritas) -> enkripsi -> muat ulang OK. Backend node --test: 106/106.
- APK TIDAK dibangun/diuji di perangkat di sini (tanpa Android SDK). GoFile/MediaFire resolver ditulis
  sesuai API tetapi belum diuji terhadap server langsung.
