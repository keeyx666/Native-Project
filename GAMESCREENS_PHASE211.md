# Phase 211 — Layar game (GameScreens)

File baru (app/src/main/java/com/keey/x/):
- League.java — liga 8 tim, 7 pekan, klasemen dihitung dari seed (Java murni, sudah diuji).
- GameScreens.java — layar utama: banner promo, laga berikutnya, tombol "Mainkan laga", klasemen,
  "Unduh data", "Musim baru". Dibangun lewat kode, tanpa XML.
- GameActivity.java — Activity yang menampilkan GameScreens.

AndroidManifest.xml — tambahkan:
  <uses-permission android:name="android.permission.INTERNET" />
  <application ...>
      <activity android:name=".GameActivity" android:exported="true">
          <intent-filter>
              <action android:name="android.intent.action.MAIN" />
              <category android:name="android.intent.category.LAUNCHER" />
          </intent-filter>
      </activity>
  </application>
(jika sudah ada activity launcher lain, hapus intent-filter di salah satunya.)

Tersimpan: hanya nomor pekan dan musim (SharedPreferences privat).
Belum: susunan pemain sendiri (tim pakai pemain sintetis dari MatchSheets), transfer, simpan statistik pemain.
