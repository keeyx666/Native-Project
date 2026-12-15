Phase 218: Stamina & pergantian pemain.
- Stamina (murni Java): kelelahan naik tiap menit (maks -25% CA di menit 90; MF > FW > DF > GK), gaya main memengaruhi laju (Menyerang +10%, Bertahan -8%).
- Pengali kekuatan "kebugaran" relatif terhadap rencana otomatis manajer (ganti menit 65/75/85): tanpa rencana = 1,0, jadi hasil lama tidak berubah. Dibatasi 0,95..1,05.
- Rencana pergantian (maks 5) di Klub > Taktik: menit, pemain keluar (susunan), pemain masuk (cadangan slot 12-23). Disimpan di kx_tactics (subs).
- Mesin: pencetak gol dipilih dari susunan pada menit gol itu (pemain yang sudah diganti tidak mencetak gol; pemain masuk bisa).
- LiveMatchSim/LiveMatchView: pergantian terlihat di lapangan (nama berganti, event "Pergantian: A -> B"), manajer berkomentar.
- Belum: stamina/pergantian di mode Main sendiri dan tanding lokal.
