package com.keey.x;

import static org.junit.Assert.assertEquals;

import java.lang.reflect.Field;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class LangTest {
    private static void use(String tag) throws Exception {
        Field f = Lang.class.getDeclaredField("cur");
        f.setAccessible(true);
        f.set(null, tag);
    }

    @Before public void english() throws Exception { use("en"); }

    @After public void reset() throws Exception { use("id"); }

    @Test public void composedTextsAreTranslated() {
        assertEquals("Rank 11", Lang.t("Peringkat 11"));
        assertEquals("La Liga  ·  Week 1 of 38", Lang.t("La Liga  ·  Pekan 1 dari 38"));
        assertEquals("Season 9 · La Liga", Lang.t("Musim 9 · La Liga"));
        assertEquals("1 contract(s) expiring this season", Lang.t("1 kontrak habis musim ini"));
        assertEquals("Points", Lang.t("Poin"));
    }

    @Test public void worldSelectorCopyIsTranslatedButCanonicalBrandingStaysExact() {
        assertEquals("CHOOSE YOUR WORLD", Lang.t("PILIH DUNIA"));
        assertEquals("ENTER  ↗", Lang.t("MASUK  ↗"));
        assertEquals("One gateway. Three ways to experience football.",
                Lang.t("Satu gerbang. Tiga cara menjalani sepak bola."));
        assertEquals("Build a club from the ground up, shape your squad, set your tactics, and write your career history in a .Xsave file.",
                Lang.t("Bangun klub dari nol, bentuk skuad, atur taktik, dan tulis sejarah kariermu dalam file .Xsave."));
        assertEquals("Three Worlds, One Universe", Lang.t("Three Worlds, One Universe"));
        assertEquals("Your Football, Your Control.", Lang.t("Your Football, Your Control."));
    }

    @Test public void coreNativeScreensHaveEnglishLabelsWithoutIndonesianFallback() {
        assertEquals("Week", Lang.t("Pekan"));
        assertEquals("Join Online League", Lang.t("Daftar Liga Online"));
        assertEquals("Choose an official club", Lang.t("Pilih klub resmi"));
        assertEquals("ONLINE TRANSFER MARKET", Lang.t("BURSA TRANSFER ONLINE"));
        assertEquals("KeeyX Data Center", Lang.t("Pusat Data KeeyX"));
        assertEquals("Individual training", Lang.t("Latihan individu"));
        assertEquals("Players", Lang.t("Pemain"));
        assertEquals("Fixtures", Lang.t("Jadwal"));
        assertEquals("Standings", Lang.t("Klasemen"));
    }

    @Test public void musicOverlayAndDialogCopyAreCovered() {
        assertEquals("Music Settings", Lang.t("Pengaturan Musik"));
        assertEquals("Disable", Lang.t("Nonaktifkan"));
        assertEquals("Music button size · 120%", Lang.t("Ukuran tombol musik · 120%"));
        assertEquals("Mute music", Lang.t("Bisukan musik"));
        assertEquals("Clear playlist?", Lang.t("Kosongkan playlist?"));
        assertEquals("All songs will be removed from the playlist. Files on your phone will not be deleted.",
                Lang.t("Semua lagu dihapus dari playlist. File di HP tidak dihapus."));
    }

    @Test public void homeCareerDatabaseAndSettingsCopyAreTranslated() {
        assertEquals("Choose save folder", Lang.t("Pilih folder simpan"));
        assertEquals("Match Center", Lang.t("Pusat Pertandingan"));
        assertEquals("Player database", Lang.t("Database pemain"));
        assertEquals("Sync players from PESDB", Lang.t("Sinkron pemain dari PESDB"));
        assertEquals("Formation editor", Lang.t("Editor formasi"));
        assertEquals("Club finances", Lang.t("Keuangan klub"));
        assertEquals("Cloud version history", Lang.t("Riwayat versi Cloud"));
        assertEquals("Display mode", Lang.t("Mode Tampilan"));
        assertEquals("OFFLINE CAREER", Lang.t("KARIER OFFLINE"));
    }

    @Test public void assetAndAccountFeedbackAreTranslated() {
        assertEquals("Download Body v11", Lang.t("Unduh Body v11"));
        assertEquals("Package is already available", Lang.t("Paket sudah tersedia"));
        assertEquals("Sign in before purchasing VIP.", Lang.t("Login terlebih dahulu untuk membeli VIP."));
        assertEquals("Transfer failed", Lang.t("Transfer gagal"));
    }

    @Test public void directInputAndOnlineCompetitionLabelsAreTranslated() {
        assertEquals("Search by name, position, country, or ID…", Lang.t("Cari nama, posisi, negara, ID…"));
        assertEquals("Enable music player", Lang.t("Aktifkan pemutar musik"));
        assertEquals("Show volume button", Lang.t("Tampilkan tombol volume"));
        assertEquals("Auto-play background music", Lang.t("Putar musik latar otomatis"));
        assertEquals("Checking GitHub Releases…", Lang.t("Memeriksa GitHub Releases…"));
        assertEquals("Loading official clubs...", Lang.t("Memuat klub resmi..."));
        assertEquals("Join Online League", Lang.t("Daftar Liga Online"));
    }

    @Test public void walletPaymentAndMusicOverlayFeedbackAreTranslated() {
        assertEquals("Transfer amount (IDR 10,000–5,000,000)", Lang.t("Nominal transfer (Rp10.000–Rp5.000.000)"));
        assertEquals("Sender name as shown on the bank account", Lang.t("Nama pengirim sesuai rekening"));
        assertEquals("Bank transaction reference number", Lang.t("Nomor referensi transaksi bank"));
        assertEquals("Processing purchase…", Lang.t("Memproses pembelian..."));
        assertEquals("Request manual top-up", Lang.t("Ajukan Top-up Manual"));
        assertEquals("Creating order...", Lang.t("Membuat order..."));
        assertEquals("Show circular equalizer", Lang.t("Tampilkan equalizer melingkar"));
        assertEquals("Search songs…", Lang.t("Cari lagu…"));
        assertEquals("Remove song from local playlist", Lang.t("Hapus lagu dari playlist lokal"));
    }

    @Test public void walletDynamicStatusesAndMusicCountsAreTranslated() {
        assertEquals("KeeyX floating music controls", Lang.t("Kontrol musik mengambang KeeyX"));
        assertEquals("Now playing", Lang.t("Sedang diputar"));
        assertEquals("Paused", Lang.t("Dijeda"));
        assertEquals("songs in online playlist", Lang.t("lagu di playlist online"));
        assertEquals("songs available", Lang.t("lagu tersedia"));
        assertEquals(", selected", Lang.t(", dipilih"));
        assertEquals(" • Payment is pending. Return here and check the status.", Lang.t(" • Menunggu pembayaran. Kembali ke sini lalu periksa status."));
    }

    @Test public void walletMusicAccessibilityAndLeagueFeedbackAreTranslated() {
        assertEquals("MANUAL TRANSFER TO KEEYX ACCOUNT", Lang.t("TRANSFER MANUAL KE REKENING KEEYX"));
        assertEquals("Account number: ", Lang.t("No. rekening: "));
        assertEquals("Account name: ", Lang.t("Atas nama: "));
        assertEquals("Unmute music", Lang.t("Suarakan musik"));
        assertEquals("Mute music", Lang.t("Bisukan musik"));
        assertEquals("Offline music", Lang.t("Musik offline"));
        assertEquals("Remove from favorites", Lang.t("Hapus dari favorit"));
        assertEquals("This club catalog only has ", Lang.t("Katalog klub ini hanya menyediakan "));
        assertEquals("Registration failed: ", Lang.t("Pendaftaran gagal: "));
        assertEquals("KeeyX Manager", Lang.t("Pelatih KeeyX"));
    }

    @Test public void exactLookupTranslatesKnownLabelsWithoutChangingDynamicText() {
        assertEquals("Sign in with Google", Lang.exact("Login dengan Google"));
        assertEquals("Pekan 2 dari 5", Lang.exact("Pekan 2 dari 5"));
        assertEquals("Matchday 2 of 5", Lang.t("Pekan 2 dari 5"));
        assertEquals("\nYOUR CLUB POSITION\n", Lang.t("\nPOSISI KLUBMU\n"));
        assertEquals("Sign in with Google", Lang.exact("Login dengan Google"));
        assertEquals("Manage Release v11 Assets", Lang.exact("Kelola Aset Release v11"));
        assertEquals("VIP Plans & Payments in Indonesia", Lang.t("Paket VIP & pembayaran Indonesia"));
        assertEquals("Cards", Lang.t("Kartu"));
        assertEquals("TACTICS SETUP", Lang.t("SET TAKTIK"));
        assertEquals("Back to Home", Lang.exact("Kembali ke Beranda"));
    }

    @Test public void indonesianScreenLabelsRemainIndonesian() throws Exception {
        use("id");
        assertEquals("Daftar Liga Online", Lang.t("Daftar Liga Online"));
        assertEquals("Pengaturan Musik", Lang.t("Pengaturan Musik"));
        assertEquals("Pekan", Lang.t("Pekan"));
    }

    @Test public void appLanguageSelectorMatchesTheShippedTranslationPair() {
        org.junit.Assert.assertArrayEquals(new String[]{"system", "id", "en"}, KeeyXLocale.availableTags());
        org.junit.Assert.assertEquals("en", KeeyXLocale.normalizeTag("fr"));
        org.junit.Assert.assertEquals("id", KeeyXLocale.normalizeTag("in"));
        org.junit.Assert.assertEquals("en", KeeyXLocale.normalizeTag("en-US"));
    }

    @Test public void indonesianIsUntouched() throws Exception {
        use("id");
        assertEquals("Peringkat 11", Lang.t("Peringkat 11"));
    }

    @Test public void androidLegacyIndonesianCodeIsNormalised() {
        org.junit.Assert.assertEquals("id", Lang.normalize("in"));
        org.junit.Assert.assertEquals("id", Lang.normalize("id"));
        org.junit.Assert.assertEquals("id", Lang.normalize(""));
        org.junit.Assert.assertEquals("en", Lang.normalize("EN"));
    }
}
