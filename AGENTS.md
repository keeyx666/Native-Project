# AGENTS — KeeyX 1.0.0

Baseline audit 26 Desember 2026 (Asia/Jakarta) | branch `keeyx-gptx` | source HEAD `9a14cab623bfe3c35423ff108e2a9b5a0a930c08` | target 1.0.0.

## Batas kerja
- Repo: keeyx666/Native-Project. Hanya kerjakan branch keeyx-gptx, cek HEAD aktual sebelum perubahan. Jangan ubah main, branch produksi OTP, branch sumber lain, atau membuat branch baru tanpa persetujuan. Jangan deploy, tag, build release APK, atau mengubah konfigurasi produksi sebelum gate terkait dan izin terpenuhi.
- Arah produk: native Android Java, package com.keey.x, target versi 1.0.0. Baseline hybrid hanya referensi UX milik proyek; jangan menjadikannya UI runtime. Pertahankan identitas navy/hitam/cyan, portrait dan immersive landscape, UI terbaru, dan tiga dunia: X LEGACY (offline), X LEAGUE (online resmi), X MAJESTY (ranking poin).
- Semua pertandingan adalah simulasi otomatis (watch/skip); pengguna mengelola klub, roster, formasi, taktik, pergantian, bukan mengontrol pemain langsung. Kompetisi poin tanpa taruhan. Jangan mengaktifkan kembali fitur taruhan atau skema stake/penyelesaian berbasis taruhan historis.
- Free tetap mendapat gameplay inti; VIP hanya personalisasi, kenyamanan, musik premium, dan editor offline, bukan keunggulan online. Online memakai roster/hasil resmi server; 11 starter + 13 cadangan dari 30 pemain terdaftar sesuai aturan mode.
- Gunakan .Xsave sebagai satu-satunya format aktif; jangan menghidupkan format lama. Validasi tanda tangan dan integritas; pertahankan autosave serta konflik cloud, jangan melonggarkan fail-closed. Jangan menaruh kredensial atau private key di APK, log, atau repo. Jangan menganggap obfuscation sebagai perlindungan secret.
- Musik: Free hanya soundtrack berlisensi/original ketika foreground, tanpa panel/overlay/kontrol; VIP menerima panel, playlist, timer, audio focus, overlay dan background selama hak aktif. Warna mengikuti artwork dengan fallback biru netral, artwork diam; hanya reel mekanis bergerak. Floating mini music bar tetap tidak diaktifkan. Gunakan hanya musik dan aset original atau yang memiliki izin penggunaan/distribusi yang terdokumentasi; jangan menyalin aset game pihak ketiga yang dilindungi.
- Bahasa mengikuti directive: System Default, Indonesia, English; unsupported locale fallback English. Jangan mengganti desain secara serampangan.

## Alur kerja wajib
1. Baca directive docs/KEEYX_FINAL_DEVELOPMENT_RELEASE_DIRECTIVE.md, MASTER_TASK_TRACKER.md, DEVELOPMENT_CHECKPOINT.md, FEATURE_MATRIX.md, RELEASE_EVIDENCE.md. Catatan historis KEEYX_MASTER_HANDOFF.md/STATUS_CHECKPOINT.md bukan otorisasi pindah branch; bukti terbaru menang atas klaim lama.
2. Verifikasi HEAD dan perubahan yang masuk sejak audit. Pilih blocker prioritas tertinggi yang belum lulus. Cek file, tes dan bukti antarbranch; hash sama berarti isi sama, hash berbeda tidak membuktikan fitur hilang. Jangan merge besar atau copy kode lama tanpa review.
3. Kerjakan satu batch substansial yang terkait; pertahankan fitur sah dan tes regresi. Jangan ulang implementasi yang sudah tervalidasi jika source dan kontrak tetap sama. Jangan mengganti modul dengan placeholder.
4. Jalankan tes relevan. PASS hanya untuk scope yang benar-benar terbukti, dengan SHA, run ID, hasil job, dan batas uji. CANCELLED/SKIPPED bukan PASS; source-only PARTIAL; tanpa tes NOT TESTED. Jangan menutupi bug.
5. Update tracker, matrix bila relevan, dan checkpoint/evidence dalam commit yang dapat ditelusuri. Tulis file yang diubah, hasil, blocker berikut, dan siapa yang perlu melakukan langkah perangkat/staging. Gunakan commit kecil yang koheren; jangan force-push atau ubah main.
6. Gate terakhir: signed APK versi 1.0.0, tes perangkat fisik, stabilitas backend, security, izin distribusi aset, dan bukti release checklist. Tidak ada klaim READY FOR RELEASE jika gate kritis terbuka.

## Status authority
Directive mendefinisikan tujuan; tracker/evidence mencatat kondisi aktual. Pekerjaan yang sudah terbukti harus dipertahankan, bukan diulang. Jika sumber bertentangan, laporkan perbedaan dan minta keputusan hanya jika berdampak material.
