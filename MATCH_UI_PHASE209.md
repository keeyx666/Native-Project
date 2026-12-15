# Phase 209 — Hubungkan mesin laga ke layar

File baru (app/src/main/java/com/keey/x/):
- MatchRunner.java — memainkan laga dengan seed tetap (hasil sama tiap diulang).
- MatchReport.java — teks skor, statistik, gol, kartu (Java murni, bisa dites).
- MatchResultDialog.java — dialog hasil (skor, statistik, gol, kartu), tanpa XML.
- app/src/test/.../MatchReportTest.java — tes JUnit.

Pasang di GameScreens.java (pada kartu laga berikutnya):
  Button b = new Button(activity);
  b.setText("Mainkan laga");
  b.setOnClickListener(v -> {
      MatchEngine.Result r = MatchRunner.play(home, away, season, round, homeKey, awayKey);
      MatchResultDialog.show(activity, home, away, r);
  });
home/away = MatchEngine.Team (susun dengan MatchSheets: player(), synthetic(), opponentBase()).
Belum: menulis hasil ke save dan tabel klasemen.
