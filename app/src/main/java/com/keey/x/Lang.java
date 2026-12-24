package com.keey.x;

import android.content.Context;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Terjemahan UI game yang mengikuti bahasa HP (atau pilihan bahasa dalam app via KeeyXLocale).
 * Basisnya bahasa Indonesia; bila bahasa aktif bukan "id", teks dicari di kamus (saat ini Inggris).
 * Logika aplikasi tetap memakai teks Indonesia sebagai kunci; terjemahan hanya saat menampilkan.
 */
public final class Lang {
    private Lang() { }

    private static volatile String cur = "id";

    /** Perbarui bahasa aktif dari KeeyXLocale (bila diset) atau bahasa sistem HP. */
    public static void refresh(Context c) {
        try {
            String tag = KeeyXLocale.getTag(c);
            String l = (tag == null || tag.isEmpty())
                    ? Locale.getDefault().getLanguage()
                    : Locale.forLanguageTag(tag).getLanguage();
            cur = normalize(l);
        } catch (Exception e) {
            cur = "id";
        }
    }

    public static String current() { return cur; }

    /** Android melaporkan bahasa Indonesia sebagai "in" (kode lama); samakan ke "id". */
    static String normalize(String language) {
        if (language == null || language.isEmpty()) return "id";
        String l = language.toLowerCase(Locale.ROOT);
        return "in".equals(l) ? "id" : l;
    }

    /** Terjemahkan satu teks. "id" -> apa adanya; selain itu cari di kamus Inggris (fallback apa adanya). */
    public static String t(String s) {
        if (s == null || "id".equals(cur)) return s;
        String v = EN.get(s);
        if (v != null) return v;
        // Teks gabungan (berisi angka/nama) tidak bisa dicari utuh di kamus.
        for (int i = 0; i < PATTERNS.length; i++) {
            java.util.regex.Matcher m = PATTERNS[i].matcher(s);
            if (m.find()) s = m.replaceAll(REPLACEMENTS[i]);
        }
        return s;
    }

    private static final java.util.regex.Pattern[] PATTERNS = {
            java.util.regex.Pattern.compile("^Peringkat (\\d+)"),
            java.util.regex.Pattern.compile("Pekan (\\d+) dari (\\d+)$"),
            java.util.regex.Pattern.compile("^(MUSIM|Musim) (?=\\d)"),
            java.util.regex.Pattern.compile("^(\\d+) kontrak habis musim ini$"),
            java.util.regex.Pattern.compile("^(\\d+) pemain cedera$"),
            java.util.regex.Pattern.compile("^Ikut sistem · layar sekarang (\\d+) Hz$"),
            java.util.regex.Pattern.compile("^Dikunci (\\d+) Hz$"),
            java.util.regex.Pattern.compile("^Lewati pekan (\\d+)\\?$"),
            java.util.regex.Pattern.compile("^Menunggu lawan… IP kamu (.+)$"),
            java.util.regex.Pattern.compile("^Lawan: (.+)\\. Menghitung laga…$"),
            java.util.regex.Pattern.compile("^Menghubungkan ke (.+)…$"),
            java.util.regex.Pattern.compile("^(Menang|Seri|Kalah) · Laga persahabatan$"),
            java.util.regex.Pattern.compile("^GOL! (.+?)( \\(assist (.+)\\))?$"),
            java.util.regex.Pattern.compile("^Bola direbut (.+)$"),
            java.util.regex.Pattern.compile("^Tembakan (.+)$"),
            java.util.regex.Pattern.compile("^Melebar: (.+)$"),
            java.util.regex.Pattern.compile("^Diselamatkan (.+)$"),
            java.util.regex.Pattern.compile("^Tekel bersih (.+)$"),
            java.util.regex.Pattern.compile("^Umpan dipotong (.+)$"),
            java.util.regex.Pattern.compile("^Pekan (\\d+)$"),
            java.util.regex.Pattern.compile("^(\\d+) logo tersimpan$"),
            java.util.regex.Pattern.compile("^Pergantian: (.+) \u2192 (.+)$"),
            java.util.regex.Pattern.compile("^Penuh · kualitas Tinggi(.*)$"),
            java.util.regex.Pattern.compile("^Hemat · kualitas Hemat(.*)$"),
            java.util.regex.Pattern.compile("^Maksimal · (\\d+) Hz$"),
            java.util.regex.Pattern.compile("^Menyalin… (\\d+)% \\((\\d+) / (\\d+) MB\\)$"),
            java.util.regex.Pattern.compile("^Menyalin… (\\d+) MB$"),
            java.util.regex.Pattern.compile("^Mengunduh… (\\d+)% \\((\\d+) / (\\d+) MB\\)$"),
            java.util.regex.Pattern.compile("^Mengunduh… (\\d+) MB$"),
            java.util.regex.Pattern.compile("^Mengekstrak ke (.+)…$"),
            java.util.regex.Pattern.compile("^(\\d+) file terpasang di (.+)$"),
            java.util.regex.Pattern.compile("^Ruang penyimpanan kurang: butuh sekitar (\\d+) MB, tersedia (\\d+) MB$"),
            java.util.regex.Pattern.compile("^Gagal: "),
            java.util.regex.Pattern.compile("^(\\d+) pemain di save$"),
            java.util.regex.Pattern.compile("^Pindahkan isinya ke (.+)$"),
            java.util.regex.Pattern.compile("^Pilih (Android/data/\\S+)\\. Bila ditolak, pilih folder di Download lalu pindahkan isinya\\.$"),
            java.util.regex.Pattern.compile("folder data aplikasi")};
    private static final String[] REPLACEMENTS = {
            "Rank $1", "Week $1 of $2", "Season ", "$1 contract(s) expiring this season", "$1 injured player(s)",
            "Follow system · display now $1 Hz", "Locked at $1 Hz", "Skip matchday $1?",
            "Waiting for opponent… your IP $1", "Opponent: $1. Simulating…", "Connecting to $1…", "$1 · Friendly",
            "GOAL! $1$2", "Ball won by $1", "Shot by $1", "Wide: $1", "Saved by $1", "Clean tackle by $1", "Pass cut out by $1", "Matchday $1", "$1 logos saved", "Substitution: $1 \u2192 $2", "Full · High quality$1", "Saver · Low quality$1", "Max · $1 Hz",
            "Copying… $1% ($2 / $3 MB)", "Copying… $1 MB", "Downloading… $1% ($2 / $3 MB)", "Downloading… $1 MB", "Extracting to $1…", "$1 files installed in $2", "Not enough storage: needs about $1 MB, $2 MB free", "Failed: ", "$1 players in save", "Move its contents to $1", "Choose $1. If refused, choose a folder in Download and move its contents.", "app data folder"};

    private static final Map<String, String> EN = new HashMap<>();
    private static void put(String a, String b) { EN.put(a, b); }
    static {
        put("PERFORMA", "PERFORMANCE");
        put("Penuh", "Full");
        put("Hemat", "Saver");
        put("Maks", "Max");
        put("Edit dan ekspor dimatikan agar save aman.", "Editing and export are disabled to keep the save safe.");
        put("Semua aman.", "All good.");
        put("Ketuk 2 pemain untuk tukar · tahan = kapten", "Tap 2 players to swap · hold = captain");
        put("Tanpa rencana: ganti otomatis menit 65, 75, 85.", "No plan: automatic subs at 65, 75, 85.");
        put("Pergantian otomatis.", "Automatic substitutions.");
        put("Tidak layak mode kompetitif/online.", "Not eligible for competitive/online mode.");
        put("Ekspor membuat file baru. File asli tidak diubah.", "Export creates a new file. The original is untouched.");
        put("Kode VIP berlaku offline untuk perangkat ini.", "VIP codes work offline on this device.");
        put("Audius · butuh internet", "Audius · needs internet");
        put("Belum ada mod.", "No mods yet.");
        put("Kosongkan = link bawaan.", "Empty = built-in link.");
        put("Bagian akhir alamat klub di footylogos.com. Kosongkan = otomatis.", "Last part of the club address on footylogos.com. Empty = automatic.");
        put("Laga persahabatan 2 HP (Wi-Fi/hotspot sama). Save tidak diubah.", "Friendly between 2 phones (same Wi-Fi/hotspot). Your save is not changed.");
        put("Pilih Android/data/com.pes2018.port/files/patch. Bila ditolak, pilih folder di Download lalu pindahkan isinya.", "Choose Android/data/com.pes2018.port/files/patch. If refused, choose a folder in Download and move its contents.");
        put("Pindahkan isinya ke Android/data/com.pes2018.port/files/patch/", "Move its contents to Android/data/com.pes2018.port/files/patch/");
        put("Melewati batas: tidak bisa merekrut.", "Over the limit: cannot sign players.");
        put("Unduhan lain masih berjalan", "Another download is running");
        put("Mode karier lengkap", "Full career mode");
        put("Klub, skuad, transfer, kontrak, keuangan, akademi, latihan, musim & Eropa dalam satu tampilan.", "Club, squad, transfers, contracts, finances, academy, training, season & Europe in one place.");
        put("Laga langsung", "Live matches");
        put("Lewati, tonton, atau mainkan sendiri laga liga dengan stik sentuh atau gamepad.", "Skip, watch, or play league matches yourself with touch controls or a gamepad.");
        put("Taktik & manajer", "Tactics & manager");
        put("Formasi, gaya main, stamina, dan rencana pergantian ikut menentukan hasil.", "Formation, play style, stamina and substitution plans shape the result.");
        put("Dua HP dalam satu Wi-Fi atau hotspot, hasil identik di kedua perangkat.", "Two phones on the same Wi-Fi or hotspot, identical result on both.");
        put("Statistik & rating", "Stats & ratings");
        put("Laporan laga: penguasaan bola, tembakan, operan, rating pemain, Pemain Terbaik.", "Match report: possession, shots, passes, player ratings, Man of the Match.");
        put("Mod PES 2018", "PES 2018 mods");
        put("Pasang patch, manajer, ruang pers, dan scoreboard langsung dari zip.", "Install patches, managers, press rooms and scoreboards straight from a zip.");
        put("Tema bebas", "Custom theme");
        put("Pilih sendiri warna aksen, latar, panel, dan teks; simpan sebagai preset.", "Pick your own accent, background, panel and text colors; save them as presets.");
        put("Lancar di semua HP", "Smooth on every phone");
        put("Kualitas otomatis menyesuaikan perangkat, frame rate ikut layar atau pilihanmu.", "Quality adapts to your device; frame rate follows the display or your choice.");
        put("Yang baru di KeeyX", "What's new in KeeyX");
        put("Mulai", "Let's go");
        put("Peringkat", "Rank");
        put("Lewati laga · dihitung KeeyX", "Skip match · simulated by KeeyX");
        put("Lewati", "Skip");
        put("TEMA", "THEME");
        put("Warna bebas", "Custom colors");
        put("Warna klub", "Club colors");
        put("Ketuk Ubah", "Tap Edit");
        put("Ketuk Pakai", "Tap Use");
        put("Preset", "Presets");
        put("Pilih warna sendiri untuk aksen, latar, panel, dan teks. Kosong = warna bawaan klub.", "Pick your own accent, background, panel and text colors. Empty = club default.");
        put("Aksen", "Accent");
        put("Latar", "Background");
        put("Panel", "Panel");
        put("Teks", "Text");
        put("Bawaan", "Default");
        put("Ubah", "Edit");
        put("Teks sulit dibaca di latar ini", "Text is hard to read on this background");
        put("Perbaiki warna teks", "Fix text color");
        put("Simpan preset", "Save preset");
        put("Nama preset", "Preset name");
        put("Simpan", "Save");
        put("Preset disimpan", "Preset saved");
        put("Tema klub (lama)", "Club theme (classic)");
        put("PRESET", "PRESETS");
        put("Ketuk untuk memakai", "Tap to apply");
        put("Belum ada preset.", "No presets yet.");
        put("Pakai", "Apply");
        put("Kecerahan", "Brightness");
        put("Warna", "Color");
        put("Penguasaan bola", "Possession");
        put("Rebut bola", "Ball recoveries");
        put("Tembakan", "Shots");
        put("Tepat sasaran", "On target");
        put("Operan", "Passes");
        put("Akurasi operan", "Pass accuracy");
        put("Tekel", "Tackles");
        put("Penyelamatan", "Saves");
        put("Sepak pojok", "Corners");
        put("Pemain terbaik", "Man of the Match");
        put("RATING PEMAIN", "PLAYER RATINGS");
        put("Menyiapkan mesin laga…", "Preparing match engine…");
        put("Memuat data klub…", "Loading club data…");
        put("Menyusun jadwal musim…", "Building season schedule…");
        put("Siap", "Ready");
        put("Mod PES", "PES Mods");
        put("MOD PES 2018", "PES 2018 MODS");
        put("Port Android", "Android port");
        put("Pasang patch, manajer, ruang pers, dan scoreboard langsung dari zip (boleh ber-password). Tiap mod jadi satu folder di patch/, port menyusun DpFileList sendiri.", "Install patches, managers, press rooms and scoreboards straight from a zip (password zips too). Each mod becomes one folder in patch/; the port builds the DpFileList itself.");
        put("Folder tujuan", "Destination folder");
        put("Belum dipilih", "Not chosen");
        put("Pilih folder tujuan", "Choose destination folder");
        put("Ganti folder tujuan", "Change destination folder");
        put("Pasang mod dari zip", "Install mod from zip");
        put("TERPASANG", "INSTALLED");
        put("Subfolder di patch/", "Subfolders in patch/");
        put("Belum ada mod yang dipasang lewat KeeyX.", "No mods installed with KeeyX yet.");
        put("Hapus", "Delete");
        put("Pasang", "Install");
        put("Membaca zip…", "Reading zip…");
        put("Zip terkunci", "Locked zip");
        put("Password salah", "Wrong password");
        put("Masukkan password zip mod ini.", "Enter this mod zip's password.");
        put("Buka", "Open");
        put("Bukan folder patch port. Setelah memasang, pindahkan subfolder di sini ke Android/data/com.pes2018.port/files/patch/ dengan file manager.", "Not the port's patch folder. After installing, move the subfolders here to Android/data/com.pes2018.port/files/patch/ with a file manager.");
        put("Lewati · hasil langsung", "Skip · instant result");
        put("Tonton laga", "Watch match");
        put("Main sendiri (kendalikan pemain)", "Play it yourself (control players)");
        put("TEMBAK", "SHOOT");
        put("TEKEL", "TACKLE");
        put("OPER", "PASS");
        put("GANTI", "SWITCH");
        put("LARI", "SPRINT");
        put("JEDA", "PAUSED");
        put("Keluar", "Quit");
        put("Keluar dari laga?", "Quit the match?");
        put("Hasil laga ini akan dihitung KeeyX.", "This match result will be simulated by KeeyX.");
        put("Lanjut main", "Keep playing");
        put("Babak pertama selesai", "Half-time");
        put("Peluit akhir", "Full-time");
        put("Tendangan gawang", "Goal kick");
        put("Tendangan sudut", "Corner kick");
        put("Lemparan ke dalam", "Throw-in");
        put("GOL!", "GOAL!");
        put("Main & tonton", "Play & watch");
        put("Jeda", "Pause");
        put("Lanjut", "Resume");
        put("Hasil", "Result");
        put("Tutup", "Close");
        put("Sepak mula", "Kick-off");
        put("Membuka save…", "Opening save…");
        put("Mengenkripsi & menyimpan…", "Encrypting & saving…");
        put("MODE LIHAT SAJA", "VIEW-ONLY MODE");
        put("Save tidak dikenal", "Unknown save format");
        put("Edit, lewati laga, dan ekspor dimatikan supaya save tidak rusak. Tunggu update KeeyX untuk versi ini.", "Editing, match skipping and export are disabled so the save isn't damaged. Wait for a KeeyX update for this version.");
        put("Tanding lokal · 2 HP satu Wi-Fi", "Local match · 2 phones, same Wi-Fi");
        put("Tanding lokal", "Local match");
        put("Laga persahabatan dengan teman di Wi-Fi atau hotspot yang sama. Satu HP jadi tuan rumah, yang lain gabung. Save tidak diubah.", "Friendly match with a friend on the same Wi-Fi or hotspot. One phone hosts, the other joins. Your save is not changed.");
        put("Jadi tuan rumah", "Host");
        put("Gabung", "Join");
        put("Tuan rumah", "Host");
        put("Menyiapkan…", "Preparing…");
        put("Mencari tuan rumah di jaringan…", "Looking for a host on the network…");
        put("Tuan rumah tidak ditemukan", "No host found");
        put("Pilih tuan rumah", "Choose a host");
        put("Ketik IP tuan rumah…", "Enter host IP…");
        put("IP tuan rumah", "Host IP");
        put("Lihat IP di layar HP tuan rumah.", "Check the IP on the host's screen.");
        put("Menghubungkan…", "Connecting…");
        put("FRAME RATE", "FRAME RATE");
        put("Kehalusan layar", "Screen smoothness");
        put("Ikut sistem", "Follow system");
        put("Ikut sistem = sesuai pengaturan layar HP. Pilih angka lebih kecil untuk hemat baterai dan HP tidak cepat panas.", "Follow system = uses your phone's display setting. Pick a lower number to save battery and keep the phone cool.");
        put("Menang", "Win");
        put("Seri", "Draw");
        put("Kalah", "Loss");
        put("Tidak ada pekan yang bisa dilewati", "No matchday left to skip");
        put("Peringkat liga", "League rank");
        put("Poin", "Points");
        put("Saldo pelatih", "Coach balance");
        put("Kandang", "Home");
        put("Tandang", "Away");
        put("Semua ›", "All ›");
        put("  Save Editor", "  Save Editor");
        put("Your football save, your control", "Your football save, your control");
        put("Your Football Save, Your Control.", "Your Football Save, Your Control.");
        put("Master League", "Master League");
        put("KEEY", "KEEY");
        put("X", "X");
        put("KeeyX", "KeeyX");
        put("Matchday", "Matchday");
        put("VIP", "VIP");
        put("VIP aktif", "VIP active");
        put("CARA PAKAI", "HOW TO USE");
        put("Semua diproses di perangkat. Logo klub dimuat dari FootyLogos.com saat ada internet.", "Everything runs on your device. Club logos load from FootyLogos.com when online.");
        put("Beranda", "Home");
        put("Klub", "Club");
        put("Transfer", "Transfer");
        put("Perkembangan", "Development");
        put("Keuangan", "Finance");
        put("Pelatih", "Coach");
        put("Musim", "Season");
        put("Editor", "Editor");
        put("Pengaturan", "Settings");
        put("Menu", "Menu");
        put("Ikhtisar", "Overview");
        put("Ringkasan", "Overview");
        put("Sejarah", "History");
        put("Skuad", "Squad");
        put("Pemain", "Players");
        put("Kontrak", "Contracts");
        put("Penghargaan", "Honours");
        put("Taktik", "Tactics");
        put("Tenaga segar masuk!", "Fresh legs on!");
        put("Manajer", "Manager");
        put("Mantap!", "Great!");
        put("Tenang, fokus!", "Stay calm, focus!");
        put("Pasar", "Market");
        put("Catatan", "Log");
        put("Akademi", "Academy");
        put("Latihan", "Training");
        put("Gaji", "Wages");
        put("Dana", "Funds");
        put("Riwayat", "History");
        put("Profil", "Profile");
        put("Dompet", "Wallet");
        put("Klasemen", "Standings");
        put("Jadwal", "Fixtures");
        put("Statistik", "Stats");
        put("Liga", "Leagues");
        put("Eropa", "Europe");
        put("Aksi cepat", "Quick actions");
        put("Formasi", "Formation");
        put("Bersihkan", "Clean up");
        put("Umum", "General");
        put("Save", "Save");
        put("Tampilan", "Display");
        put("Tema", "Theme");
        put("Musik", "Music");
        put("Akun", "Account");
        put("Wallet", "Wallet");
        put("Data Pack", "Data Pack");
        put("PEMBERITAHUAN", "NOTIFICATIONS");
        put("HASIL TERBARU", "RECENT RESULTS");
        put("PINTASAN EDITOR", "EDITOR SHORTCUTS");
        put("SELANJUTNYA", "UP NEXT");
        put("PENCETAK GOL KLUB", "CLUB SCORERS");
        put("Semua aman. Tidak ada cedera atau kontrak yang segera habis.", "All clear. No injuries or expiring contracts.");
        put("Musim liga selesai", "League season finished");
        put("Lanjutkan di game untuk memulai musim berikutnya.", "Continue in the game to start the next season.");
        put("Belum ada laga liga musim ini.", "No league matches yet this season.");
        put("Tidak ada laga tersisa.", "No matches remaining.");
        put("Dana klub", "Club funds");
        put("Saldo pelatih +\u20ac1.000M", "Coach balance +\u20ac1,000M");
        put("SEMUA PEMAIN", "ALL PLAYERS");
        put("CADANGAN  ", "BENCH  ");
        put("Ketuk dua pemain untuk menukar posisi \u00b7 tahan untuk menjadikan kapten \u00b7 ketuk cadangan lalu pemain di lapangan.", "Tap two players to swap \u00b7 hold to set captain \u00b7 tap a sub then a player on the pitch.");
        put("Formasi & slot lengkap", "Full formation & slots");
        put("Ketuk pemain untuk membuka editor lengkap.", "Tap a player to open the full editor.");
        put("Rata-rata rating  ", "Average rating  ");
        put("GK", "GK");
        put("DF", "DF");
        put("MF", "MF");
        put("FW", "FW");
        put("Rating", "Rating");
        put("Usia", "Age");
        put("Posisi", "Position");
        put("Habis", "Expires");
        put("Gol", "Goals");
        put("Nomor", "Number");
        put("Nilai", "Value");
        put("Peran", "Role");
        put("Pilih pemain dulu, lalu ketuk slot kosong", "Pick a player first, then tap an empty slot");
        put("Kapten diganti", "Captain changed");
        put("Susunan diperbarui", "Line-up updated");
        put("RUANG TROFI", "TROPHY ROOM");
        put("TREN POSISI LIGA", "LEAGUE FINISH TREND");
        put("Cari lirik online", "Search lyrics online");
        put("Pencarian lirik dimatikan", "Lyrics search is off");
        put("MUSIM-MUSIM LALU", "PAST SEASONS");
        put("Edit trofi & bersihkan riwayat", "Edit trophies & clean history");
        put("JADWALKU", "MY FIXTURES");
        put("JADWAL PEKAN INI", "THIS ROUND");
        put("PERJALANAN MUSIM", "SEASON JOURNEY");
        put("BELUM ADA DATA", "NO DATA YET");
        put("Belum ada data musim ini.", "No data this season yet.");
        put("Hijau: langsung 16 besar \u00b7 Kuning: play-off \u00b7 Abu: tersingkir", "Green: into the last 16 \u00b7 Yellow: play-off \u00b7 Grey: eliminated");
        put("RATING", "RATINGS");
        put("Belum ada rating musim ini.", "No ratings this season yet.");
        put("KLUB DI LIGAMU", "CLUBS IN YOUR LEAGUE");
        put("Buka save untuk melihat daftar klub.", "Open a save to see the club list.");
        put("CATATAN PERKEMBANGAN", "DEVELOPMENT LOG");
        put("Belum ada catatan perkembangan.", "No development log yet.");
        put("PEMAIN AKADEMI", "ACADEMY PLAYERS");
        put("Akademi pemuda", "Youth academy");
        put("Belum ada pemain akademi.", "No academy players yet.");
        put("Setiap musim datang pemain muda baru. Mereka tumbuh menuju potensinya; makin sering bermain, makin cepat berkembang.", "New youngsters arrive each season. They grow toward their potential; the more they play, the faster they develop.");
        put("FOKUS TIM", "TEAM FOCUS");
        put("Rencana latihan diatur dari dalam game; KeeyX menampilkannya apa adanya.", "Training plans are set inside the game; KeeyX shows them as-is.");
        put("Potensi", "Potential");
        put("Academy", "Academy");
        put("Laga", "Match");
        put("DANA TRANSFER", "TRANSFER BUDGET");
        put("Anggaran transfer tersedia", "Available transfer budget");
        put("GAJI", "WAGES");
        put("OPERASIONAL MUSIM INI", "THIS SEASON'S OPERATIONS");
        put("Tanpa alokasi dewan & hadiah \u00b7 musim ", "Excluding board & prize money \u00b7 season ");
        put("TOTAL GAJI MINGGUAN", "TOTAL WEEKLY WAGES");
        put("GAJI PEMAIN", "PLAYER WAGES");
        put("Jika gaji melewati batas, klub tidak bisa merekrut pemain baru. Jual pemain, turunkan gaji, atau pindahkan sebagian dana transfer ke gaji di dalam game.", "If wages exceed the cap, the club can't sign new players. Sell players, lower wages, or move some transfer budget to wages inside the game.");
        put("Per minggu \u00b7 sekitar ", "Per week \u00b7 about ");
        put("Ubah dana", "Change funds");
        put("Ubah saldo", "Change balance");
        put("KEMAMPUAN", "ATTRIBUTES");
        put("Keseluruhan", "Overall");
        put("Hanya bagian di atas 70 yang memberi bonus di dalam game.", "Only values above 70 give a bonus in the game.");
        put("Edit pelatih", "Edit coach");
        put("SALDO TERSEDIA", "AVAILABLE BALANCE");
        put("Dompet pribadi", "Personal wallet");
        put("Dompet pribadi terpisah dari dana transfer klub.", "The personal wallet is separate from the club transfer budget.");
        put("RIWAYAT TRANSAKSI", "TRANSACTION HISTORY");
        put("Belum ada transaksi.", "No transactions yet.");
        put("AKSI CEPAT SEMUA PEMAIN", "QUICK ACTIONS FOR ALL PLAYERS");
        put("DANA CEPAT", "QUICK FUNDS");
        put("Jalankan", "Run");
        put("Atur nilai pasti\u2026", "Set exact value\u2026");
        put("SAVE MANAGER", "SAVE MANAGER");
        put("Belum ada save", "No save yet");
        put("Impor file .Xsave untuk mulai.", "Import an .Xsave file to start.");
        put("Buka / impor save", "Open / import save");
        put("Ekspor save (.Xsave)", "Export save (.Xsave)");
        put("Pulihkan cadangan otomatis terakhir", "Restore last auto-backup");
        put("CATATAN", "NOTE");
        put("Save ini sudah diubah KeeyX, jadi ditandai tidak layak untuk mode kompetitif/online. Mode offline tidak terpengaruh.", "This save was edited in KeeyX, so it's marked ineligible for competitive/online mode. Offline mode is unaffected.");
        put("MODE RINGAN", "LITE MODE");
        put("Mematikan gradasi, bayangan, kilau, dan glow; logo dimuat setengah ukuran. Semua fitur tetap ada.", "Turns off gradients, shadows, gloss and glow; logos load at half size. All features remain.");
        put("Otomatis", "Auto");
        put("Nyala", "On");
        put("Mati", "Off");
        put("LOGO KLUB", "CLUB LOGOS");
        put("Hapus cache logo & unduh ulang", "Clear logo cache & re-download");
        put("Cache logo dihapus", "Logo cache cleared");
        put("CARA PASANG", "HOW TO INSTALL");
        put("1. Isi link zip atau rar di kolom yang sesuai, lalu ketuk Unduh & pasang.", "1. Enter a zip or rar link in the right field, then tap Download & install.");
        put("3. Selesai! Data siap digunakan.", "3. Done! The data is ready to use.");
        put("Isi link dulu", "Enter a link first");
        put("Izinkan akses penyimpanan, lalu ketuk lagi", "Allow storage access, then tap again");
        put("FITUR VIP", "VIP FEATURE");
        put("Fitur ini khusus VIP. Kode VIP dibuat untuk ID perangkat ini dan bisa dipakai tanpa internet.", "This feature is VIP only. A VIP code is made for this device ID and works without internet.");
        put("Masukkan Kode VIP", "Enter VIP code");
        put("STATUS VIP", "VIP STATUS");
        put("ID PERANGKAT", "DEVICE ID");
        put("Salin ID", "Copy ID");
        put("ID perangkat disalin", "Device ID copied");
        put("ID ini tetap sama selama aplikasi ditandatangani dengan kunci yang sama, juga setelah instal ulang.", "This ID stays the same as long as the app is signed with the same key, even after reinstalling.");
        put("MASUKKAN KODE VIP", "ENTER VIP CODE");
        put("Aktifkan", "Activate");
        put("Kode tidak sah, sudah habis, atau dibuat untuk HP lain", "Code is invalid, expired, or made for another phone");
        put("Hapus kode dari HP ini", "Remove code from this phone");
        put("PEMBAGIAN FITUR", "FEATURE SPLIT");
        put("TIDAK BISA DITAMPILKAN", "CANNOT BE SHOWN");
        put("Sesuaikan", "Adjust");
        put("Semua", "All");
        put("Gagal: ", "Failed: ");
        put("joined", "Joined");
        put("salary", "Salary");
        put("Gaji manajer", "Manager wage");
        put("Ekspor", "Export");
        put("Buka save", "Open save");
        put("Impor file .Xsave untuk membaca data save.", "Import an .Xsave file to read save data.");
        put("Impor file", "Import file");
        put("Musik belum bisa diputar. Buka KeeyX lalu coba lagi.", "Music can't play yet. Open KeeyX and try again.");
        put("Aplikasi untuk membuka ini tidak tersedia di HP", "No app on this phone can open this");
        put("PEMAIN", "PLAYERS");
        put("EDIT PEMAIN", "EDIT PLAYER");
        put("Cari nama, posisi, negara, skill, ID…", "Search name, position, nation, skill, ID…");
        put("Bek", "Defenders");
        put("Gelandang", "Midfielders");
        put("Penyerang", "Forwards");
        put("Urutan skuad", "Squad order");
        put("Nama", "Name");
        put("Umur", "Age");
        put("Assist", "Assists");
        put("Main", "Apps");
        put("main", "apps");
        put("gol", "goals");
        put("th", "y");
        put("Gagal membaca pemain: ", "Couldn't read players: ");
        put("‹ Kembali", "‹ Back");
        put("Kemampuan", "Abilities");
        put("Skill", "Skills");
        put("Merah", "Red cards");
        put("ID kartu", "Card ID");
        put("IDENTITAS", "IDENTITY");
        put("PROFIL", "PROFILE");
        put("KESEHATAN", "FITNESS");
        put("POSISI", "POSITION");
        put("GAYA BERMAIN", "PLAYING STYLE");
        put("SKILL", "SKILLS");
        put("IMPOR DARI PESDB", "IMPORT FROM PESDB");
        put("Nama pemain", "Player name");
        put("Nomor punggung (1–99)", "Shirt number (1–99)");
        put("Kunci pemain", "Lock player");
        put("Umur (16–40)", "Age (16–40)");
        put("Tinggi (cm)", "Height (cm)");
        put("Berat (kg)", "Weight (kg)");
        put("Negara", "Nation");
        put("Kaki dominan", "Preferred foot");
        put("Kanan", "Right");
        put("Kiri", "Left");
        put("Overall kartu (0–150)", "Card overall (0–150)");
        put("Gaji kontrak", "Contract wage");
        put("Kontrak berakhir", "Contract ends");
        put("Cedera", "Injured");
        put("kelelahan", "fatigue");
        put("Pulihkan pemain ini", "Heal this player");
        put("Dipulihkan", "Healed");
        put("Posisi utama", "Main position");
        put("Ketuk posisi: Buruk → Bisa → Alami", "Tap a position: Poor → Playable → Natural");
        put("Utama", "Main");
        put("Alami", "Natural");
        put("Bisa", "Playable");
        put("Buruk", "Poor");
        put("Posisi utama selalu Alami", "The main position is always Natural");
        put("Semua posisi lapangan: Alami", "All outfield positions: Natural");
        put("Semua posisi lapangan Alami", "All outfield positions Natural");
        put("Gaya menyerang", "Attacking style");
        put("Gaya bertahan", "Defensive style");
        put("Belum ada skill", "No skills yet");
        put("Pilih skill…", "Choose skills…");
        put("Pilih skill", "Choose skills");
        put("Terapkan", "Apply");
        put("ID skill tambahan kartu:", "Extra card skill IDs:");
        put("Semua 99", "All 99");
        put("Lapangan 99", "Outfield 99");
        put("Link pesdb.net (atau teks halaman)", "pesdb.net link (or page text)");
        put("Baca & isi dari pesdb", "Read & fill from pesdb");
        put("Nama dan ID kartu tidak diubah.", "Name and card ID stay unchanged.");
        put("Tempel link pesdb.net dulu", "Paste a pesdb.net link first");
        put("Membaca pesdb…", "Reading pesdb…");
        put("Gagal membaca pesdb (periksa internet)", "Couldn't read pesdb (check internet)");
        put("Tidak ada data pemain di sana. Pastikan itu link halaman pemain pesdb.", "No player data there. Make sure it's a pesdb player page link.");
        put("Isi dari pesdb?", "Fill from pesdb?");
        put("Form terisi. Periksa lalu tekan Simpan.", "Form filled. Check it, then tap Save.");
        put("Foto kartu dipasang", "Card photo set");
        put("Foto tidak ditemukan; siluet tetap dipakai", "No photo found; silhouette kept");
        put("Pemain disimpan", "Player saved");
        put("nomor ditukar dengan", "number swapped with");
        put("Gagal menyimpan: ", "Save failed: ");
        put("Editor pemain tidak dapat dibuka: ", "Player editor can't open: ");
        put("GK – Kiper", "GK – Goalkeeper");
        put("CB – Bek tengah", "CB – Centre-back");
        put("LB – Bek kiri", "LB – Left-back");
        put("RB – Bek kanan", "RB – Right-back");
        put("DMF – Gelandang bertahan", "DMF – Defensive midfielder");
        put("CMF – Gelandang tengah", "CMF – Central midfielder");
        put("LMF – Gelandang kiri", "LMF – Left midfielder");
        put("RMF – Gelandang kanan", "RMF – Right midfielder");
        put("AMF – Gelandang serang", "AMF – Attacking midfielder");
        put("LWF – Sayap kiri", "LWF – Left winger");
        put("RWF – Sayap kanan", "RWF – Right winger");
        put("CF – Penyerang tengah", "CF – Centre-forward");
        put("Tanpa gaya bermain", "No playing style");
        put("Kiper Build-up", "Build-up Keeper");
        put("Kiper Penyapu", "Sweeper Keeper");
        put("Brasil", "Brazil");
        put("Kolombia", "Colombia");
        put("Ekuador", "Ecuador");
        put("Belgia", "Belgium");
        put("Kroasia", "Croatia");
        put("Siprus", "Cyprus");
        put("Ceko", "Czechia");
        put("Inggris", "England");
        put("Kepulauan Faroe", "Faroe Islands");
        put("Finlandia", "Finland");
        put("Prancis", "France");
        put("Jerman", "Germany");
        put("Yunani", "Greece");
        put("Hungaria", "Hungary");
        put("Islandia", "Iceland");
        put("Italia", "Italy");
        put("Lituania", "Lithuania");
        put("Luksemburg", "Luxembourg");
        put("Makedonia Utara", "North Macedonia");
        put("Belanda", "Netherlands");
        put("Irlandia Utara", "Northern Ireland");
        put("Norwegia", "Norway");
        put("Polandia", "Poland");
        put("Irlandia", "Republic of Ireland");
        put("Rumania", "Romania");
        put("Rusia", "Russia");
        put("Skotlandia", "Scotland");
        put("Spanyol", "Spain");
        put("Swedia", "Sweden");
        put("Swiss", "Switzerland");
        put("Turki", "Türkiye");
        put("Ukraina", "Ukraine");
        put("Umpan Pantul Kilat", "Flash Bounce Pass");
        put("Umpan Pembelah Lini", "Line Splitter Pass");
        put("Pemotong Aliran", "Flow Cutter");
        put("Lengkung Sisi Luar", "Outer Edge Bend");
        put("Jiwa Pemimpin", "Leader's Soul");
        put("Umpan Silang Laser", "Laser Cross");
        put("Pantang Menyerah", "Never Say Die");
        put("Tembok Penghadang", "Blocking Wall");
        put("Sepakan Sambar Langsung", "Snap Volley Strike");
        put("Umpan Lob Datar", "Flat Lob Pass");
        put("Umpan Takaran Pas", "Measured Pass");
        put("Sapu Bersih", "Clean Sweep");
        put("Meriam Jarak Jauh", "Long-Range Cannon");
        put("Kocek Geser Kilat", "Flash Shift Dribble");
        put("Penjaga Melekat", "Sticky Guard");
        put("Raja Udara", "King of the Air");
        put("Kontrol Injak Bola", "Sole Stop Control");
        put("Sepakan Torpedo", "Torpedo Strike");
        put("Pengubah Laga", "Game Changer");
        put("Rajin Turun Bertahan", "Tireless Tracker");
        put("Umpan Ajaib", "Magic Pass");
        put("Kepala Emas", "Golden Head");
        put("Lari Menusuk", "Piercing Run");
        put("Arsitek Bola Panjang", "Long Ball Architect");
        put("Liukan Labirin", "Labyrinth Weave");
        put("Kiper: Punt Langit", "Keeper: Sky Punt");
        put("Kiper: Lemparan Roket", "Keeper: Rocket Throw");
        put("Kiper: Punt Datar", "Keeper: Flat Punt");
        put("Kiper: Penakluk Penalti", "Keeper: Penalty Tamer");
        put("Kiper: Teriakan Komando", "Keeper: Command Shout");
        put("Ledakan Start", "Start Explosion");
        put("Halau Salto", "Somersault Clear");
        put("Sepakan Akrobat Udara", "Aerial Acrobat Strike");
        put("Jagoan Duel Udara", "Air Duel Ace");
        put("Penyulut Serangan", "Attack Igniter");
        put("Lengkung Kilat", "Lightning Bend");
        put("Sundulan Petir", "Thunder Header");
        put("Putar Potong Tumit", "Heel Cut Spin");
        put("Crossing Sekejap", "Instant Cross");
        put("Silang Lengkung Tajam", "Sharp Bend Cross");
        put("Kocek Elastis", "Elastic Dribble");
        put("Tembok Baja", "Steel Wall");
        put("Pancing Pelanggaran", "Foul Bait");
        put("Pelangi Jarak Jauh", "Long-Range Rainbow");
        put("Kaki Gurita", "Octopus Legs");
        put("Lemparan Ketapel", "Slingshot Throw-in");
        put("Tendangan Menyusur Tanah", "Grass Skimmer");
        put("Bola Lengket", "Glue Ball");
        put("Putar Rolet", "Roulette Spin");
        put("Giringan Laju", "Rolling Drive");
        put("Algojo Penalti", "Penalty Executioner");
        put("Sepakan Tak Terduga", "Out-of-Nowhere Strike");
        put("Sepakan Roket Naik", "Rising Rocket");
        put("Kocek Silang Kaki", "Crossed-Legs Feint");
        put("Pengejar Senyap", "Silent Chaser");
        put("Seniman Kocek", "Dribble Artist");
        put("Umpan Mata Elang", "Eagle Eye Pass");
        put("FORMASI", "FORMATION");
        put("KONTRAK", "CONTRACTS");
        put("Hijau: langsung 16 besar · Kuning: play-off · Abu: tersingkir", "Green: straight to last 16 · Yellow: play-off · Grey: out");
        put("Belum ada transaksi musim ini.", "No transactions this season yet.");
        put("Impor cadangan playlist (.json)", "Import playlist backup (.json)");
        put("Mode putar", "Play mode");
        put("TIMER TIDUR", "SLEEP TIMER");
        put("Matikan timer", "Turn off timer");
        put("SEDANG DIPUTAR", "NOW PLAYING");
        put("Atur ulang", "Reset");
        put("Cari", "Search");
        put("JENDELA TRANSFER", "TRANSFER WINDOW");
        put("CARI PEMAIN", "FIND PLAYERS");
        put("Cari di pasar", "Search the market");
        put("Tidak ada pemain yang cocok.", "No matching players.");
        put("JUAL PEMAIN KLUB", "SELL CLUB PLAYERS");
        put("Klub aktif belum tersedia pada save ini.", "No active club in this save yet.");
        put("Tidak ada pemain klub aktif.", "No players in the active club.");
        put("PEMAIN BEBAS KONTRAK", "FREE AGENTS");
        put("RIWAYAT TRANSFER", "TRANSFER HISTORY");
        put("Belum ada transfer.", "No transfers yet.");
        put("GAYA MAIN", "PLAYING STYLE");
        put("MANAJER & EFEK", "MANAGER & EFFECTS");
        put("PERGANTIAN & STAMINA", "SUBSTITUTIONS & STAMINA");
        put("Tambah pergantian", "Add substitution");
        put("Isi bangku cadangan dulu di tab Skuad.", "Fill the bench in the Squad tab first.");
        put("RINGKASAN", "SUMMARY");
        put("TRANSAKSI TERBARU", "RECENT TRANSACTIONS");
        put("Belum ada transaksi di save ini.", "No transactions in this save yet.");
        put("Saldo pelatih +€1.000M", "Manager balance +€1,000M");
        put("Atur nilai pasti…", "Set exact value…");
        put("Atur ulang penyesuaian otomatis", "Reset automatic adjustments");
        put("Pilih folder tujuan dulu", "Choose the target folder first");
        put("Mod dihapus", "Mod removed");
        put("Tidak ada file CPK di zip ini", "No CPK files in this zip");
        put("WARNA KLUB", "CLUB COLOURS");
        put("Aksen bebas aktif", "Custom accent on");
        put("Klub ini belum punya tabel warna.", "This club has no colour table yet.");
        put("Formasi tidak tersedia di save ini.", "No formation in this save.");
        put("Ofensif", "Attack");
        put("Defensif", "Defence");
        put("Geser pemain untuk memindah · tahan = atur angka", "Drag players to move · hold = enter numbers");
        put("Urungkan", "Undo");
        put("Diurungkan", "Undone");
        put("SUSUNAN", "LINE-UP");
        put("Kapten belum dipilih", "No captain yet");
        put("Kapten", "Captain");
        put("STARTER", "STARTERS");
        put("CADANGAN", "SUBSTITUTES");
        put("TIDAK DIPASANG", "NOT IN SQUAD");
        put("Kosong", "Empty");
        put("kosong", "empty");
        put("Pemain tidak dikenal", "Unknown player");
        put("Titik", "Point");
        put("Pindah ke slot…", "Move to slot…");
        put("Pindah ke slot", "Move to slot");
        put("Keluarkan dari susunan", "Remove from line-up");
        put("Jadikan kapten", "Make captain");
        put("Starter", "Starter");
        put("Cadangan", "Sub");
        put("X · kedalaman (0–50)", "X · depth (0–50)");
        put("Y · lebar (0–100)", "Y · width (0–100)");
        put("Simpan", "Save");
        put("Impor", "Import");
        put("Komentator", "Commentary");
        put("Unduh & pasang", "Download");
        put("Pasang ulang", "Reinstall");
        put("Terpasang", "Installed");
        put("Belum terpasang", "Not installed");
        put("Ubah link / password", "Change link / password");
        put("Proses berjalan…", "In progress…");
        put("folder data aplikasi", "app data folder");
        put("DATA PACK · KOMENTATOR", "DATA PACK · COMMENTARY");
        put("Memakai file yang sudah disalin…", "Using the copied file…");
        put("Memakai file yang sudah terunduh…", "Using the downloaded file…");
        put("Mengunduh…", "Downloading…");
        put("Mencoba link cadangan…", "Trying backup link…");
        put("File harus berupa arsip .zip atau .rar.", "The file must be a .zip or .rar archive.");
        put("File tidak terbaca.", "Can't read the file.");
        put("Penyalinan terputus. Coba lagi.", "Copy interrupted. Try again.");
        put("Proses data pack lain masih berjalan.", "Another data pack process is running.");
        put("Password arsip", "Archive password");
        put("Arsip dikunci password", "Archive is password-protected");
        put("Ekstrak", "Extract");
        put("Izinkan akses penyimpanan, lalu impor lagi", "Allow storage access, then import again");
        put("Data komentator belum terpasang", "Commentary data not installed");
        put("Ukurannya besar, sebaiknya pakai Wi-Fi.", "It's large; Wi-Fi recommended.");
        put("Unduh", "Download");
        put("Nanti", "Later");
        put("Batal", "Cancel");
        put("Pemilih file tidak tersedia", "File picker not available");
        put("Password salah.", "Wrong password.");
        put("Arsip kosong", "Archive is empty");
        put("Arsip ini dikunci password. Isi password, lalu coba lagi (tidak perlu unduh ulang).", "This archive is password-protected. Enter the password and try again (no need to download again).");
        put("Satu gerbang. Tiga cara menjalani sepak bola.", "One gateway. Three ways to experience football.");
        put("PILIH DUNIA", "CHOOSE YOUR WORLD");
        put("MASUK  ↗", "ENTER  ↗");
        put("Masuk ", "Enter ");
        put("Bangun klub dari nol, bentuk skuad, atur taktik, dan tulis sejarah kariermu dalam file .Xsave.",
                "Build a club from the ground up, shape your squad, set your tactics, and write your career history in a .Xsave file.");
        put("Masuk ke kompetisi resmi. Hadapi klub lain melalui jadwal, klasemen, dan progres yang dikelola server.",
                "Enter official competition. Face other clubs through server-managed fixtures, standings, and progression.");
        put("Buktikan kemampuan di panggung global. Kumpulkan poin kompetitif dan kejar posisi terbaik dunia.",
                "Prove yourself on the global stage. Earn competitive points and chase the world's top spots.");
        put("X UNIVERSE / ONLINE WORLDS", "X UNIVERSE / ONLINE WORLDS");
        put("Pilih Dunia Online", "Choose an Online World");
        put("Pilih kompetisi resmi X League atau peringkat global X Majesty. Keduanya memiliki progres dan dashboard terpisah.",
                "Choose official X League competition or the X Majesty global ranking. Each has separate progress and its own dashboard.");
        put("2 DUNIA", "2 WORLDS");
        put("Kompetisi resmi berbasis server: registrasi klub, jadwal, klasemen, dan musim.",
                "Server-managed official competition: club registration, fixtures, standings, and seasons.");
        put("Peringkat global berbasis poin kompetitif, statistik, dan riwayat musim.",
                "Global ranking based on competitive points, statistics, and season history.");
        put("PROGRES TERPISAH", "SEPARATE PROGRESS");
        put("X League memakai data kompetisi server. X Majesty memakai poin dan peringkat global. Keduanya tidak mengubah karier Offline atau file .Xsave.",
                "X League uses server-owned competition data. X Majesty uses global points and rankings. Neither changes the Offline career or .Xsave files.");
        put("Choose app language", "Choose app language");
    }
}
