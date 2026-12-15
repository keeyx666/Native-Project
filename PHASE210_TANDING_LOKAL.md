# Phase 210 — Tanding lokal (2 HP, Wi-Fi/hotspot sama)

- Beranda > "Tanding lokal · 2 HP satu Wi-Fi": Jadi tuan rumah / Gabung. Laga persahabatan, save TIDAK diubah.
- `LocalMatch.java` protokol "keeyx-local-1" (JSON per baris, TCP 47123):
  hello {v, model, club, clubId, xi:[{k,g,ca,n}], nonce} → seed = mix(nonceTuanRumah ^ mix(nonceTamu))
  → kedua HP menghitung MatchEngine yang sama → saling kirim hash skor ("✓ Hasil cocok").
- Penemuan tuan rumah: UDP broadcast 47124 "KEEYX1|klub|port" (+ MulticastLock, `KxNet.java`); cadangan: ketik IP.
- Izin baru: ACCESS_WIFI_STATE, CHANGE_WIFI_MULTICAST_STATE (tanpa izin lokasi).
- Versi/model beda → ditolak dengan pesan "Samakan versi KeeyX".
- Catatan: ini persahabatan; CA dikirim dari HP masing-masing (bisa diedit). Online nanti wajib validasi server.
- Uji: LocalMatchTest (tuan rumah + tamu via 127.0.0.1, hasil identik & terverifikasi).
