# KeeyX — Patch gabungan Phase 207–212

Ekstrak ke root repo (timpa bila diminta). Isi:
- 207 Mesin laga (Java + JS + tes)      - 208 Data pack tersembunyi + fallback utama/alternatif
- 209 Hasil laga (runner, report, dialog) - 210 Banner promo (promo.json)
- 211 Layar game (League, GameScreens, GameActivity) - 212 Dukungan RAR (RAR4/ZIP)

Langkah manual setelah ekstrak:
1. app/build.gradle -> dependencies:
     implementation 'com.github.junrar:junrar:8.1.2'
     implementation 'org.slf4j:slf4j-api:2.0.17'
     testImplementation 'junit:junit:4.13.2'   // bila tes ikut dijalankan
2. AndroidManifest.xml:
     <uses-permission android:name="android.permission.INTERNET" />
     <activity android:name=".GameActivity" android:exported="true">
         <intent-filter>
             <action android:name="android.intent.action.MAIN" />
             <category android:name="android.intent.category.LAUNCHER" />
         </intent-filter>
     </activity>
   (hapus intent-filter launcher lain bila bentrok)
3. Jika minifyEnabled true, proguard-rules.pro:
     -dontwarn org.slf4j.**
     -keep class com.github.junrar.** { *; }
4. Workflow: tambahkan opsi '3' pada input hari (lihat WORKFLOW_3HARI.md).
5. Repo harus publik agar promo.json terbaca banner; ubah PromoConfig.URL bila repo/branch beda.

Catatan: RAR5 tidak didukung (pakai RAR4 atau ZIP). Kode Android belum dikompilasi; uji lewat build.
Catatan tiap fase: MATCH_ENGINE_PHASE207.md, DATAPACK_PHASE208.md, MATCH_UI_PHASE209.md(*),
BANNER_PROMO_PHASE210.md, GAMESCREENS_PHASE211.md, RAR_SUPPORT_PHASE212.md.
