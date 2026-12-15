# KeeyX — Peta Ketergantungan Migrasi Native

Dokumen kerja dari pemeriksaan source `index.html` dan kelas Java yang ada. Ini bukan klaim bahwa fitur sudah dipindahkan.

## Komponen Java dan ketergantungan saat ini

| Kelas | WebView | JS bridge | API bridge yang diekspos |
|---|---:|---:|---|
| `AppPanel.java` | Ya | Tidak | — |
| `MusicService.java` | Ya | Ya | cmd, close, open, type, swapOut, swapIn, swapCancel, power, app, add, size |
| `NativeCards.java` | Ya | Ya | sync, pos |
| `NativeCassette.java` | Ya | Ya | sync |
| `NativeFooter.java` | Ya | Ya | sync |
| `NativeHeader.java` | Ya | Ya | sync |
| `NativeList.java` | Ya | Ya | sync |
| `NativeMenu.java` | Ya | Ya | menu, bar, busy, prompt |
| `NativePanel.java` | Ya | Tidak | — |
| `NativePitch.java` | Ya | Ya | sync, pos |
| `NativePlayer.java` | Ya | Tidak | — |
| `NativeProDialog.java` | Ya | Ya | sync |
| `NativePromo.java` | Ya | Ya | sync |
| `NativeSheetBar.java` | Ya | Ya | sync |
| `NativeSplash.java` | Ya | Ya | on, hide |
| `NativeTabBar.java` | Ya | Ya | sync |
| `NativeToast.java` | Ya | Ya | show, hide |
| `NativeToolbar.java` | Ya | Ya | sync |
| `NativeWelcome.java` | Ya | Ya | sync |
| `NativeXi.java` | Ya | Ya | sync, pos |
| `PopPanel.java` | Ya | Ya | sync, img |
| `ProBridge.java` | Tidak | Ya | id, isPro, expiry, redeem, clear, quotaLeft, quotaUse |
| `SettingsPanel.java` | Ya | Ya | sync |
| `VolumeBridge.java` | Tidak | Ya | on, ask, off, appColor, get, set, setLogo |
| `VolumeService.java` | Tidak | Tidak | — |

## Fungsi JavaScript yang perlu dipetakan

Pola deklarasi menemukan 478 nama fungsi dengan 582 kemunculan deklarasi (nama dapat berulang/overload secara pola). Daftar ini merupakan indeks awal, bukan jumlah fitur.

### Audio / musik

`closePlayer`, `createPlayer`, `eqApply`, `eqGet`, `eqSvg`, `extPause`, `freeAudio`, `leavePlayer`, `newAudio`, `openPlayer`, `playIdx`, `playedForNews`, `playedForUser`, `removePlayers`, `seekEnd`, `seekFlush`, `seekTo`, `seekUp`, `sortSongs`, `vPlayers`

### Save / file

`addFiles`, `addOpen`, `autoBackup`, `autoDonorOnOpen`, `importLeagues`, `lgLoad`, `load`, `loadDonor`, `loadFile`, `msave`, `open`, `openAdd`, `openDlg`, `openM`, `openMenu`, `openPlayer`, `openSheet`, `openV`, `payload`, `preloadNext`, `psave`, `restoreView`, `save`, `saveFile`, `setLoad`

### Pemain / editor

`applyFace`, `cardSkillsHTML`, `closePlayer`, `clubStatus`, `createPlayer`, `gStatus`, `leavePlayer`, `openPlayer`, `removePlayers`, `renderSkills`, `skillsHTML`, `state`, `trEditHTML`, `txtSkillCrosswalkHTML`, `vPlayers`

### Klub / liga / pertandingan

`auditWorldIds`, `autoCopyLeagues`, `buildLeague`, `buildWorldIndex`, `cardClubSelectHTML`, `clubCardStyle`, `clubCode`, `clubEn`, `clubFullName`, `clubHTML`, `clubHTML0`, `clubIndex`, `clubInitials`, `clubLogoHTML`, `clubStatus`, `clubTheme`, `clubYouthField`, `dispLeague`, `dispTeam`, `donorClubMap`, `donorWorld`, `ensureWorld`, `importLeagues`, `leagueClubs`, `leagueIds`, `leagueMembers`, `leagueRows`, `leagueSelectHTML`, `missingLeagues`, `squadAdd`, `squadArrays`, `squadGroups`, `squadOrder`, `switchClub`, `tableFrom`, `worldClubSelectHTML`, `worldDroppable`, `worldKeys`, `worldRef`, `zhLeague`

### UI / navigasi / pengaturan

`applyTheme`, `boostAbilities`, `cardView`, `closeMenu`, `clubTheme`, `flagToast`, `nameTheme`, `numPopup`, `openMenu`, `popup`, `renderTabs`, `restoreView`, `setTab`, `tableFrom`, `toast`, `toastM`

### PRO / VIP / promosi

`payload`, `pro`, `promoOn`

## Urutan kerja teknis berikutnya

1. Tentukan kontrak data dan event untuk setiap layar dari implementasi HTML/JS yang aktif.
2. Buat `MainActivity` Native Java dan layout root Android tanpa `BridgeActivity`/WebView.
3. Port navigasi dan komponen shell; semua event ditangani callback Java.
4. Port layar dan domain logic per modul, memakai repository save yang sudah ada setelah diuji round-trip.
5. Port audio ke lifecycle/service Android tanpa `JavascriptInterface`.
6. Ganti workflow ke Gradle Android Native dan jalankan build/regresi.

## Batasan verifikasi

- Belum ada Gradle wrapper atau folder `android/` di source root saat audit ini dibuat.
- Environment pemeriksaan ini tidak memiliki perintah `gradle` yang terpasang.
- Tidak ada APK Native final yang berhasil dibangun atau diuji di perangkat pada tahap ini.
- Tidak menghapus HTML/JS dahulu; baseline harus tetap utuh sampai seluruh modul punya pengganti teruji.
