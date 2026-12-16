# KeeyX Internationalization — Phase 9

Date: 14 December 2026
Base: Phase 8 source.

## Implemented

- Migrated the native music screen title, explanatory copy, navigation, playback controls, volume label, and migration note into Android string resources.
- Added matching entries to all nine existing locale bundles: Indonesian, English, Spanish, French, German, Portuguese, Japanese, Arabic, and Simplified Chinese.
- Kept playback actions and service command wiring unchanged.

## Remaining literal UI candidates in MainActivity

The following lines still contain literal text passed to common text/label helpers and need review before claiming complete extraction:

- `MainActivity.java` line 80: brand.addView(text("Keey", 30, TEXT, true));
- `MainActivity.java` line 83: page.addView(text("Your Football Save, Your Control.", 13, MUTED, false), margin(0, 2, 0, 24));
- `MainActivity.java` line 86: savePanel.addView(text("SAVE MANAGER", 11, ACCENT, true));
- `MainActivity.java` line 87: savePanel.addView(text("Kelola file permainan", 19, TEXT, true), margin(0, 8, 0, 5));
- `MainActivity.java` line 88: saveStatus = text("Belum ada save yang dibuka.", 13, TEXT, true);
- `MainActivity.java` line 90: saveDetails = text("Impor file .imlsave untuk membaca data save.", 12, MUTED, false);
- `MainActivity.java` line 92: Button open = actionButton("Buka / Impor Save");
- `MainActivity.java` line 95: Button export = actionButton("Ekspor Save (.imlsave)");
- `MainActivity.java` line 100: Button players = actionButton("Lihat Daftar Pemain Native");
- `MainActivity.java` line 105: Button clubs = actionButton("Klub, Liga, Jadwal & Klasemen Native");
- `MainActivity.java` line 110: Button squad = actionButton("Kelola Skuad & Formasi Native");
- `MainActivity.java` line 115: Button finance = actionButton("Keuangan & Riwayat Native");
- `MainActivity.java` line 120: Button transfers = actionButton("Pasar Transfer Native");
- `MainActivity.java` line 125: Button contracts = actionButton("Kontrak Pemain Native");
- `MainActivity.java` line 130: Button theme = actionButton("Tema & Warna Klub Native");
- `MainActivity.java` line 135: Button music = actionButton("Musik & Audio Native");
- `MainActivity.java` line 141: info.addView(text("MIGRASI ANDROID NATIVE", 11, ACCENT, true));
- `MainActivity.java` line 142: info.addView(text("KeeyX berjalan melalui Activity Android Java", 17, TEXT, true), margin(0, 8, 0, 5));
- `MainActivity.java` line 143: info.addView(text("Pengelolaan file save kini terhubung ke Android Storage Access Framework dan codec .imlsave native. Layar pemain, skuad, klub/liga, transfer dan keuangan kini memiliki alur native awal. Tema warna klub sudah native. Pemutar audio native awal sudah tersedia; popup melayang dan kesetaraan fitur penuh masih dalam pengerjaan.", 12, MUTED, false));
- `MainActivity.java` line 146: page.addView(text("MODUL MIGRASI BERIKUTNYA", 11, MUTED, true), margin(2, 0, 0, 10));
- `MainActivity.java` line 175: page.addView(text("Status migrasi: layar native awal untuk pemain, skuad, klub/liga, transfer, keuangan, kontrak, tema, dan save manager sudah tersedia. Popup musik melayang, pengaturan audio lanjutan, dan kesetaraan penuh dengan APK lama masih belum selesai.", 11, MUTED, false), margin(2, 12, 2, 0));
- `MainActivity.java` line 201: Toast.makeText(this, uiLabel("Impor save terlebih dahulu."), Toast.LENGTH_SHORT).show();
- `MainActivity.java` line 213: page.addView(text("KEUANGAN", 12, ACCENT, true));
- `MainActivity.java` line 223: page.addView(text("RIWAYAT TERBARU", 11, ACCENT, true), margin(0, 12, 0, 8));
- `MainActivity.java` line 233: page.addView(text("Data hanya dibaca dari save. Belum ada transaksi yang diubah oleh layar ini.", 10, MUTED, false), margin(0, 10, 0, 0));
- `MainActivity.java` line 236: Toast.makeText(this, uiLabel("Data keuangan tidak dapat dibaca: ") + safeMessage(error), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 242: Toast.makeText(this, uiLabel("Impor save terlebih dahulu."), Toast.LENGTH_SHORT).show();
- `MainActivity.java` line 254: page.addView(text("PASAR TRANSFER", 12, ACCENT, true));
- `MainActivity.java` line 262: page.addView(text("FREE AGENT", 11, ACCENT, true), margin(0, 12, 0, 8));
- `MainActivity.java` line 271: page.addView(text("RIWAYAT TRANSFER", 11, ACCENT, true), margin(0, 12, 0, 8));
- `MainActivity.java` line 279: page.addView(text("Mode baca saja: proposal transfer belum mengubah kepemilikan, kontrak, payroll, budget, atau riwayat save.", 10, MUTED, false), margin(0, 10, 0, 0));
- `MainActivity.java` line 282: Toast.makeText(this, uiLabel("Pasar transfer tidak dapat dibaca: ") + safeMessage(error), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 288: Toast.makeText(this, uiLabel("Impor save terlebih dahulu."), Toast.LENGTH_SHORT).show();
- `MainActivity.java` line 300: page.addView(text("KONTRAK PEMAIN", 12, ACCENT, true));
- `MainActivity.java` line 319: page.addView(text("Tampilan baca saja. Negosiasi/perpanjangan belum mengubah data kontrak atau payroll save.",
- `MainActivity.java` line 323: Toast.makeText(this, uiLabel("Data kontrak tidak dapat dibaca: ") + safeMessage(error), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 333: Toast.makeText(this, uiLabel("Impor save terlebih dahulu."), Toast.LENGTH_SHORT).show();
- `MainActivity.java` line 344: page.addView(text("KLUB & LIGA", 12, ACCENT, true));
- `MainActivity.java` line 396: heading.addView(text("#  Klub", 11, ACCENT, true), new LinearLayout.LayoutParams(0, -2, 1f));
- `MainActivity.java` line 397: heading.addView(text("M  SG  P", 11, ACCENT, true));
- `MainActivity.java` line 410: page.addView(text("Klasemen ini merupakan hasil perhitungan dari hasil pertandingan yang tersimpan; bukan prediksi atau klasemen live.",
- `MainActivity.java` line 414: Toast.makeText(this, uiLabel("Data klub/liga tidak dapat dibaca: ") + safeMessage(error), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 434: Toast.makeText(this, uiLabel("Impor save terlebih dahulu."), Toast.LENGTH_SHORT).show();
- `MainActivity.java` line 445: page.addView(text("DAFTAR PEMAIN", 12, ACCENT, true));
- `MainActivity.java` line 457: item.addView(text("OVR " + player.overall + " • Card " + player.card,
- `MainActivity.java` line 464: if (players.size() > limit) page.addView(text("Menampilkan " + limit + " pemain pertama.", 11, MUTED, false));
- `MainActivity.java` line 467: Toast.makeText(this, uiLabel("Gagal membaca pemain: ") + safeMessage(error), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 473: Toast.makeText(this, uiLabel("Impor save terlebih dahulu."), Toast.LENGTH_SHORT).show();
- `MainActivity.java` line 485: page.addView(text("SKUAD & FORMASI", 12, ACCENT, true));
- `MainActivity.java` line 494: page.addView(text("FORMASI TERSIMPAN: " + formationCount, 11, ACCENT, true), margin(0, 0, 0, 7));
- `MainActivity.java` line 498: formationCard.addView(text("Preset formasi " + (fi + 1), 14, TEXT, true));
- `MainActivity.java` line 501: Button offensive = actionButton("Edit ofensif");
- `MainActivity.java` line 505: Button defensive = actionButton("Edit defensif");
- `MainActivity.java` line 535: Button assign = actionButton("Atur slot");
- `MainActivity.java` line 539: Button reserve = actionButton("Cadangkan");
- `MainActivity.java` line 544: try { squad.movePlayerToReserve(gameId, serial); Toast.makeText(this, uiLabel("Pemain dipindahkan ke cadangan."), Toast.LENGTH_SHORT).show(); showSquadScreen(); }
- `MainActivity.java` line 548: Button captain = actionButton("Kapten");
- `MainActivity.java` line 553: try { squad.setCaptain(gameId, serial); Toast.makeText(this, uiLabel("Kapten diperbarui."), Toast.LENGTH_SHORT).show(); showSquadScreen(); }
- `MainActivity.java` line 560: if (captainIndex < 0) page.addView(text("Kapten belum ditentukan.", 11, MUTED, false));
- `MainActivity.java` line 561: page.addView(text("Perubahan tersimpan di memori save. Gunakan Ekspor Save dari Beranda untuk menyimpan file.",
- `MainActivity.java` line 565: Toast.makeText(this, uiLabel("Gagal membaca skuad: ") + safeMessage(error), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 574: Toast.makeText(this, uiLabel("Titik formasi tidak tersedia."), Toast.LENGTH_SHORT).show();
- `MainActivity.java` line 588: Toast.makeText(this, uiLabel("Gagal membaca titik formasi: ") + safeMessage(error), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 599: form.addView(text("Koordinat X (0–100)", 12, MUTED, true));
- `MainActivity.java` line 605: form.addView(text("Koordinat Y (0–100)", 12, MUTED, true), margin(0, 8, 0, 0));
- `MainActivity.java` line 612: .setTitle(uiLabel("Edit titik pemain ") + (pointIndex + 1))
- `MainActivity.java` line 615: .setPositiveButton(uiLabel("Simpan"), (dialog, which) -> {
- `MainActivity.java` line 621: Toast.makeText(this, uiLabel("Koordinat formasi diperbarui."), Toast.LENGTH_SHORT).show();
- `MainActivity.java` line 624: Toast.makeText(this, uiLabel("Gagal menyimpan titik: ") + safeMessage(error), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 628: Toast.makeText(this, uiLabel("Titik formasi tidak dapat dibuka: ") + safeMessage(error), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 637: .setTitle(uiLabel("Pilih posisi skuad"))
- `MainActivity.java` line 642: Toast.makeText(this, uiLabel("Susunan skuad diperbarui."), Toast.LENGTH_SHORT).show();
- `MainActivity.java` line 645: Toast.makeText(this, uiLabel("Gagal mengatur slot: ") + safeMessage(error), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 674: form.addView(text("Posisi pemain", 12, MUTED, true), margin(0, 8, 0, 2));
- `MainActivity.java` line 685: form.addView(text("Perubahan disimpan ke data save aktif. Ekspor save dari beranda untuk menulis file .imlsave.", 11, MUTED, false), margin(0, 10, 0, 0));
- `MainActivity.java` line 691: .setPositiveButton(uiLabel("Simpan"), (dialog, which) -> {
- `MainActivity.java` line 708: Toast.makeText(this, uiLabel("Profil pemain diperbarui di memori save. Ekspor save untuk menyimpan file."), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 711: Toast.makeText(this, uiLabel("Perubahan gagal: ") + safeMessage(error), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 715: Toast.makeText(this, uiLabel("Editor pemain tidak dapat dibuka: ") + safeMessage(error), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 918: page.addView(text("TEMA", 12, ACCENT, true));
- `MainActivity.java` line 925: box.addView(text("Warna tema", 17, TEXT, true));
- `MainActivity.java` line 926: box.addView(text("Impor save terlebih dahulu. Warna tema mengikuti klub di dalam save dan disimpan per klub.", 12, MUTED, false), margin(0, 6, 0, 0));
- `MainActivity.java` line 934: box.addView(text("Warna tema", 17, TEXT, true));
- `MainActivity.java` line 935: box.addView(text("Mengubah warna seluruh tampilan: latar, kartu, dan garis. Disimpan untuk klub ini (ID " + team + ").", 12, MUTED, false), margin(0, 6, 0, 10));
- `MainActivity.java` line 939: Button auto = actionButton("Otomatis — ikut warna logo klub");
- `MainActivity.java` line 945: page.addView(text("Klub ini belum punya tabel warna. Gunakan warna lain di bawah.", 12, MUTED, false), margin(2, 0, 0, 10));
- `MainActivity.java` line 947: page.addView(text("WARNA KLUB", 11, MUTED, true), margin(2, 0, 0, 8));
- `MainActivity.java` line 950: page.addView(text("WARNA LAIN", 11, MUTED, true), margin(2, 0, 0, 8));
- `MainActivity.java` line 989: Toast.makeText(this, uiLabel("Buka file save terlebih dahulu."), Toast.LENGTH_SHORT).show();
- `MainActivity.java` line 1016: if(uris.isEmpty()){Toast.makeText(this, uiLabel("Tidak ada file audio dipilih."),Toast.LENGTH_SHORT).show();return;}
- `MainActivity.java` line 1020: } catch(Exception e){Toast.makeText(this, uiLabel("Gagal memuat audio: ")+safeMessage(e),Toast.LENGTH_LONG).show();}
- `MainActivity.java` line 1035: saveStatus.setText(uiLabel("Save berhasil dibuka"));
- `MainActivity.java` line 1037: Toast.makeText(this, uiLabel("Save berhasil diimpor."), Toast.LENGTH_SHORT).show();
- `MainActivity.java` line 1039: Toast.makeText(this, uiLabel("Gagal membuka save: ") + safeMessage(error), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 1047: Toast.makeText(this, uiLabel("Save berhasil diekspor."), Toast.LENGTH_SHORT).show();
- `MainActivity.java` line 1049: Toast.makeText(this, uiLabel("Gagal ekspor save: ") + safeMessage(error), Toast.LENGTH_LONG).show();
- `MainActivity.java` line 1055: saveStatus.setText(uiLabel("Belum ada save yang dibuka."));
- `MainActivity.java` line 1056: saveDetails.setText(uiLabel("Impor file .imlsave untuk membaca data save."));

## Validation

- All nine string resource XML files were parsed successfully.
- Each locale has the same set of string keys.
- No duplicate string keys were found.
- Source-level review only; Android compilation and device testing were not performed.
- Locale bundles are partial translations, not complete coverage of all languages or countries.
