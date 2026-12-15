# ============================================================================
# KeeyX — aturan R8/ProGuard untuk build rilis.
#
# R8 mengubah nama kelas, metode, dan field menjadi acak (a, b, c…), membuang kode
# yang tak terpakai, dan menghapus log. Ini membuat APK JAUH lebih sulit dibaca bila
# dibongkar — tetapi tidak membuatnya mustahil dibongkar. Satu-satunya pengaman nyata
# untuk rahasia (kunci privat, password asli) adalah TIDAK menaruhnya di dalam APK.
# ============================================================================

# Jangan simpan atribut debug yang memudahkan pembacaan ulang.
-dontusemixedcaseclassnames
-repackageclasses ''
-allowaccessmodification
-optimizationpasses 5

# Buang semua pemanggilan Log di rilis (nama variabel/alur jadi tak terlihat).
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
    public static *** w(...);
    public static *** e(...);
    public static *** wtf(...);
}

# Komponen Android (Activity/Service) diambil otomatis dari AndroidManifest; tidak perlu keep manual.
# View kustom KeeyX dibuat lewat kode, bukan XML, jadi boleh ikut di-obfuscate.

# --- Pustaka data pack ---------------------------------------------------------
# zip4j dan junrar bekerja setelah di-obfuscate; cukup bungkam peringatan dependensi opsional.
-dontwarn net.lingala.zip4j.**
-dontwarn com.github.junrar.**
-dontwarn org.slf4j.**
-dontwarn java.awt.**
-dontwarn javax.**

# junrar memakai java.util.logging; nama kelas internalnya boleh berubah.
-keep class com.github.junrar.rarfile.** { *; }

# BuildConfig berisi nilai bawaan (link/kunci publik/ password teracak). R8 menyisakan
# yang dipakai; biarkan sisanya dibuang. Tidak ada keep di sini agar nilainya ikut tersamar.

# Enum dipakai secara normal (bukan via nama), jadi boleh di-obfuscate penuh.

# Kriptografi VIP memakai JCA standar (KeyFactory/Signature "EC"), tanpa refleksi — tanpa keep.

# Simpan nomor baris agar laporan crash bisa dibaca.
-keepattributes SourceFile,LineNumberTable
