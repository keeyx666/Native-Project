Phase 217: Taktik & manajer di pinggir lapangan.
- Tactics (murni Java): formasi (6), gaya main (5), bonus coaching 0..+4% dari kemampuan manajer; pengali serangan/pertahanan.
- MatchEngine.play(..., homeT, awayT): taktik null = hasil identik dengan sebelumnya. CPU selalu netral.
- MatchDay.playNextRound(repo, override, tactics): taktik klubmu dipakai saat Lewati/Tonton laga.
- Tab baru Klub > Taktik (GameScreens.tacticsScreen), simpan di SharedPreferences kx_tactics (TacticsStore).
- LiveMatchView: formasi klubmu tampil di lapangan; manajer berdiri di pinggir, bergelembung (label taktik, reaksi gol, turun minum).
- Belum: taktik di mode Main sendiri & tanding lokal (menyusul 218/219).
