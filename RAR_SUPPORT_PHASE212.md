# Phase 212 — Dukungan unduh RAR

File yang diganti (timpa): app/src/main/java/com/keey/x/DataPackDownloader.java
Sekarang format dideteksi dari header file: ZIP atau RAR4 diekstrak otomatis.

Tambahkan pustaka di app/build.gradle (Groovy):
    dependencies {
        implementation 'com.github.junrar:junrar:8.1.2'
        implementation 'org.slf4j:slf4j-api:2.0.17'
    }
atau build.gradle.kts:
    implementation("com.github.junrar:junrar:8.1.2")
    implementation("org.slf4j:slf4j-api:2.0.17")

Jika minifyEnabled true, tambahkan di proguard-rules.pro:
    -dontwarn org.slf4j.**
    -keep class com.github.junrar.** { *; }

BATASAN PENTING:
- junrar hanya mendukung RAR4 ke bawah. RAR5 (format bawaan WinRAR 5 ke atas) TIDAK didukung
  dan akan gagal dengan pesan "RAR5 tidak didukung".
- Cara membuat RAR4 di WinRAR: Add to archive -> pilih "RAR4" pada Archive format.
  Atau cukup ubah ke ZIP (paling aman).
- Kode belum dikompilasi di sini; periksa lewat build workflow.
