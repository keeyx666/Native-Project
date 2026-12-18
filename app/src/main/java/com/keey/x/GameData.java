package com.keey.x;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Tabel nama dan konstanta yang disalin persis dari editor KeeyX lama (index.html). */
public final class GameData {
    private GameData() {}

    /** Posisi utama: indeks = parameters[0]. */
    public static final String[] POS = {"GK","CB","LB","RB","DMF","CMF","LMF","RMF","AMF","LWF","RWF","SS","CF"};
    public static final String[] POS_LABEL = {"GK – Kiper","CB – Bek tengah","LB – Bek kiri","RB – Bek kanan","DMF – Gelandang bertahan","CMF – Gelandang tengah","LMF – Gelandang kiri","RMF – Gelandang kanan","AMF – Gelandang serang","LWF – Sayap kiri","RWF – Sayap kanan","SS – Second striker","CF – Penyerang tengah"};
    /** Indeks parameter kecakapan per posisi (PFI). */
    public static final Map<String,Integer> POS_FIT_INDEX = ordered("CF",1,"SS",2,"LWF",3,"RWF",4,"AMF",5,"DMF",6,"CMF",7,"LMF",8,"RMF",9,"CB",10,"LB",11,"RB",12,"GK",13);
    public static final Map<Integer,String> ABILITY_NAMES;
    static {
        LinkedHashMap<Integer,String> m = new LinkedHashMap<>();
        m.put(0, "Posisi utama");
        m.put(14, "Attacking Awareness");
        m.put(15, "Defensive Awareness");
        m.put(16, "GK Awareness");
        m.put(17, "Dribbling");
        m.put(18, "Ball Control");
        m.put(19, "Tight Possession");
        m.put(20, "Finishing");
        m.put(21, "Low Pass");
        m.put(22, "Lofted Pass");
        m.put(23, "Heading");
        m.put(24, "Tackling");
        m.put(25, "Aggression");
        m.put(26, "Defensive Engagement");
        m.put(27, "Set Piece Taking");
        m.put(28, "Curl");
        m.put(29, "GK Catching");
        m.put(30, "GK Parrying");
        m.put(31, "GK Reflexes");
        m.put(32, "GK Reach");
        m.put(33, "Form");
        m.put(34, "Speed");
        m.put(35, "Physical Contact");
        m.put(36, "Balance");
        m.put(37, "Kicking Power");
        m.put(38, "Acceleration");
        m.put(39, "Jumping");
        m.put(40, "Stamina");
        m.put(43, "Kaki dominan (0=kanan, 1=kiri)");
        m.put(47, "Tinggi (cm)");
        m.put(48, "Berat (kg)");
        m.put(61, "Gaya menyerang (ID)");
        m.put(62, "Gaya bertahan (ID)");
        ABILITY_NAMES = Collections.unmodifiableMap(m);
    }
    public static final Map<Integer,String> PLAY_STYLE_ATTACK;
    static {
        LinkedHashMap<Integer,String> m = new LinkedHashMap<>();
        m.put(0, "Tanpa gaya bermain");
        m.put(1, "Goal Poacher");
        m.put(2, "Dummy Runner");
        m.put(3, "Fox in the Box");
        m.put(4, "Prolific Winger");
        m.put(5, "Classic No. 10");
        m.put(6, "Hole Player");
        m.put(7, "Box-to-Box");
        m.put(8, "Anchor Man");
        m.put(10, "Extra Frontman");
        m.put(11, "Offensive Full-back");
        m.put(12, "Defensive Full-back");
        m.put(13, "Deep-lying Forward");
        m.put(14, "Creative Playmaker");
        m.put(15, "Build Up");
        m.put(18, "Roaming Flank");
        m.put(19, "Cross Specialist");
        m.put(20, "Orchestrator");
        m.put(21, "Full-back Finisher");
        m.put(34, "Kiper Build-up");
        PLAY_STYLE_ATTACK = Collections.unmodifiableMap(m);
    }
    public static final Map<Integer,String> PLAY_STYLE_DEFENCE;
    static {
        LinkedHashMap<Integer,String> m = new LinkedHashMap<>();
        m.put(0, "Tanpa gaya bermain");
        m.put(9, "The Destroyer");
        m.put(16, "Offensive Goalkeeper");
        m.put(17, "Defensive Goalkeeper");
        m.put(23, "Press Back");
        m.put(24, "Front Line Pressure");
        m.put(25, "Front Line Poacher");
        m.put(26, "Attack Outlet");
        m.put(27, "All-Action Defender");
        m.put(28, "Pass Disruptor");
        m.put(29, "Covering Role");
        m.put(30, "High-line Master");
        m.put(31, "Tough Marker");
        m.put(32, "Deep Defender");
        m.put(33, "Kiper Penyapu");
        PLAY_STYLE_DEFENCE = Collections.unmodifiableMap(m);
    }
    public static final Map<String,String> SKILL_NAMES;
    static {
        LinkedHashMap<String,String> m = new LinkedHashMap<>();
        m.put("oneTouchPass", "Umpan Pantul Kilat");
        m.put("throughPassing", "Umpan Pembelah Lini");
        m.put("interception", "Pemotong Aliran");
        m.put("outsideCurler", "Lengkung Sisi Luar");
        m.put("captaincy", "Jiwa Pemimpin");
        m.put("pinpointCrossing", "Umpan Silang Laser");
        m.put("fightingSpirit", "Pantang Menyerah");
        m.put("blocker", "Tembok Penghadang");
        m.put("firstTimeShot", "Sepakan Sambar Langsung");
        m.put("lowLoftedPass", "Umpan Lob Datar");
        m.put("weightedPass", "Umpan Takaran Pas");
        m.put("slidingTackle", "Sapu Bersih");
        m.put("longRangeShooting", "Meriam Jarak Jauh");
        m.put("doubleTouch", "Kocek Geser Kilat");
        m.put("manMarking", "Penjaga Melekat");
        m.put("aerialSuperiority", "Raja Udara");
        m.put("stepOnSkillControl", "Kontrol Injak Bola");
        m.put("longRangeDrive", "Sepakan Torpedo");
        m.put("superSub", "Pengubah Laga");
        m.put("trackBack", "Rajin Turun Bertahan");
        m.put("phenomenalPassing", "Umpan Ajaib");
        m.put("headingSkill", "Kepala Emas");
        m.put("incisiveRun", "Lari Menusuk");
        m.put("longBallExpert", "Arsitek Bola Panjang");
        m.put("mazingRun", "Liukan Labirin");
        m.put("gkHighPunt", "Kiper: Punt Langit");
        m.put("gkLongThrow", "Kiper: Lemparan Roket");
        m.put("gkLowPunt", "Kiper: Punt Datar");
        m.put("gkPenaltySaver", "Kiper: Penakluk Penalti");
        m.put("gkSpiritRoar", "Kiper: Teriakan Komando");
        m.put("accelerationBurst", "Ledakan Start");
        m.put("acrobaticClear", "Halau Salto");
        m.put("acrobaticFinishing", "Sepakan Akrobat Udara");
        m.put("aerialForte", "Jagoan Duel Udara");
        m.put("attackTrigger", "Penyulut Serangan");
        m.put("blitzCurler", "Lengkung Kilat");
        m.put("bulletHeader", "Sundulan Petir");
        m.put("cutBehindTurn", "Putar Potong Tumit");
        m.put("earlyCrosser", "Crossing Sekejap");
        m.put("edgedCrossing", "Silang Lengkung Tajam");
        m.put("flipFlap", "Kocek Elastis");
        m.put("fortress", "Tembok Baja");
        m.put("gamesmanship", "Pancing Pelanggaran");
        m.put("longRangeCurler", "Pelangi Jarak Jauh");
        m.put("longReachTackle", "Kaki Gurita");
        m.put("longThrow", "Lemparan Ketapel");
        m.put("lowScreamer", "Tendangan Menyusur Tanah");
        m.put("magneticFeet", "Bola Lengket");
        m.put("marseilleTurn", "Putar Rolet");
        m.put("momentumDribbling", "Giringan Laju");
        m.put("penaltySpecialist", "Algojo Penalti");
        m.put("phenomenalFinishing", "Sepakan Tak Terduga");
        m.put("risingShots", "Sepakan Roket Naik");
        m.put("scissorsFeint", "Kocek Silang Kaki");
        m.put("shadowHunt", "Pengejar Senyap");
        m.put("trickster", "Seniman Kocek");
        m.put("visionaryPass", "Umpan Mata Elang");
        m.put("soleControl", "Kontrol Telapak Kaki");
        m.put("dippingShot", "Sepakan Menukik");
        m.put("sombrero", "Kocek Sombrero");
        m.put("knuckleShot", "Sepakan Knuckle");
        m.put("rabona", "Umpan Rabona");
        // Kunci yang dipakai save game (revival) tetapi belum punya nama di aplikasi.
        m.put("hellTrick", "Trik Tumit");
        m.put("earlyCross", "Crossing Sekejap");
        m.put("attackingSurge", "Lonjakan Serangan");
        m.put("chipShotControl", "Kontrol Tendangan Chip");
        m.put("crossOverTurn", "Putar Silang Lintas");
        m.put("noLookPass", "Umpan Tanpa Menoleh");
        m.put("willPower", "Tekad Baja");
        m.put("scotchMove", "Gerakan Scotch");
        m.put("gkDirectDefending", "Kiper: Bertahan Langsung");
        m.put("gameChangingPass", "Umpan Penentu Laga");
        m.put("snapStrike", "Sepakan Jepret");
        m.put("tapTrick", "Trik Ketukan");
        m.put("improviser", "Sang Improvisator");
        m.put("powerTackle", "Tekel Bertenaga");
        m.put("maestroSignal", "Isyarat Maestro");
        SKILL_NAMES = Collections.unmodifiableMap(m);
    }
    public static final Map<Integer,String> NATIONS;
    static {
        LinkedHashMap<Integer,String> m = new LinkedHashMap<>();
        m.put(144, "Argentina");
        m.put(145, "Bolivia");
        m.put(146, "Brasil");
        m.put(147, "Chile");
        m.put(148, "Kolombia");
        m.put(149, "Ekuador");
        m.put(150, "Paraguay");
        m.put(151, "Peru");
        m.put(152, "Uruguay");
        m.put(153, "Venezuela");
        m.put(197, "Belgia");
        m.put(198, "Bosnia & Herzegovina");
        m.put(199, "Bulgaria");
        m.put(200, "Kroasia");
        m.put(201, "Siprus");
        m.put(202, "Ceko");
        m.put(203, "Denmark");
        m.put(204, "Inggris");
        m.put(205, "Estonia");
        m.put(206, "Kepulauan Faroe");
        m.put(207, "Finlandia");
        m.put(208, "Prancis");
        m.put(209, "Georgia");
        m.put(210, "Jerman");
        m.put(211, "Gibraltar");
        m.put(212, "Yunani");
        m.put(213, "Hungaria");
        m.put(214, "Islandia");
        m.put(215, "Italia");
        m.put(216, "Latvia");
        m.put(217, "Liechtenstein");
        m.put(218, "Lituania");
        m.put(219, "Luksemburg");
        m.put(220, "Makedonia Utara");
        m.put(221, "Malta");
        m.put(222, "Moldova");
        m.put(223, "Montenegro");
        m.put(224, "Belanda");
        m.put(225, "Irlandia Utara");
        m.put(226, "Norwegia");
        m.put(227, "Polandia");
        m.put(228, "Portugal");
        m.put(229, "Irlandia");
        m.put(230, "Rumania");
        m.put(231, "Rusia");
        m.put(232, "Skotlandia");
        m.put(233, "Serbia");
        m.put(234, "Slovakia");
        m.put(235, "Slovenia");
        m.put(236, "Spanyol");
        m.put(237, "Swedia");
        m.put(238, "Swiss");
        m.put(239, "Turki");
        m.put(240, "Ukraina");
        m.put(241, "Wales");
        NATIONS = Collections.unmodifiableMap(m);
    }
    public static final Map<String,Integer> NATION_CODE;
    static {
        LinkedHashMap<String,Integer> m = new LinkedHashMap<>();
        m.put("ARG", 144);
        m.put("BOL", 145);
        m.put("BRA", 146);
        m.put("CHI", 147);
        m.put("COL", 148);
        m.put("ECU", 149);
        m.put("PAR", 150);
        m.put("PER", 151);
        m.put("URU", 152);
        m.put("VEN", 153);
        m.put("BEL", 197);
        m.put("BIH", 198);
        m.put("BUL", 199);
        m.put("CRO", 200);
        m.put("CYP", 201);
        m.put("CZE", 202);
        m.put("DEN", 203);
        m.put("ENG", 204);
        m.put("EST", 205);
        m.put("FRO", 206);
        m.put("FIN", 207);
        m.put("FRA", 208);
        m.put("GEO", 209);
        m.put("GER", 210);
        m.put("GIB", 211);
        m.put("GRE", 212);
        m.put("HUN", 213);
        m.put("ISL", 214);
        m.put("ITA", 215);
        m.put("LVA", 216);
        m.put("LIE", 217);
        m.put("LTU", 218);
        m.put("LUX", 219);
        m.put("MKD", 220);
        m.put("MLT", 221);
        m.put("MDA", 222);
        m.put("MNE", 223);
        m.put("NED", 224);
        m.put("NIR", 225);
        m.put("NOR", 226);
        m.put("POL", 227);
        m.put("POR", 228);
        m.put("IRL", 229);
        m.put("ROM", 230);
        m.put("RUS", 231);
        m.put("SCO", 232);
        m.put("SBA", 233);
        m.put("SVK", 234);
        m.put("SVN", 235);
        m.put("ESP", 236);
        m.put("SWE", 237);
        m.put("SUI", 238);
        m.put("TUR", 239);
        m.put("UKR", 240);
        m.put("WAL", 241);
        NATION_CODE = Collections.unmodifiableMap(m);
    }
    /** Indeks atribut kiper (GKA). */
    public static boolean isGoalkeeperAttribute(int index) {
        return index == 16 || (index >= 29 && index <= 32);
    }

    /** Pemetaan #46 -> umur dasar (AGE_TESTED + baseAgeFrom46 di editor lama). */
    private static final int[][] AGE_TESTED = {{15,16},{17,16},{18,17},{19,18},{20,19},{21,20},{23,21},{24,22},{25,22},
            {28,24},{29,25},{30,26},{32,27},{33,28},{35,30},{39,34},{40,35},{42,37},{45,40}};
    public static final int AGE_MIN = 16;
    public static final int AGE_MAX_OK = 40;

    public static int baseAgeFrom46(int v) {
        for (int[] t : AGE_TESTED) if (t[0] == v) return t[1];
        if (v > 45) return 24;
        if (v >= 32) return v - 5;
        if (v > 28) return v - 4;
        if (v > 24) return v - 3;
        return Math.max(16, v - (int) Math.floor((v - 10) / 6.0));
    }

    public static int param46ForAge(int age) {
        if (age <= 16) return 15;
        int[] keys = new int[AGE_TESTED.length];
        for (int i = 0; i < keys.length; i++) keys[i] = AGE_TESTED[i][0];
        java.util.Arrays.sort(keys);
        for (int k : keys) if (baseAgeFrom46(k) == age && isTested(k)) return k;
        for (int v = 16; v <= 45; v++) if (baseAgeFrom46(v) >= age) return v;
        return 45;
    }

    private static boolean isTested(int k) {
        for (int[] t : AGE_TESTED) if (t[0] == k) return true;
        return false;
    }

    public static String positionName(int id) {
        return id >= 0 && id < POS.length ? POS[id] : "?";
    }

    public static int positionId(String name) {
        for (int i = 0; i < POS.length; i++) if (POS[i].equalsIgnoreCase(name)) return i;
        return -1;
    }

    public static String nationName(int id) {
        String n = NATIONS.get(id);
        return n == null ? (id > 0 ? "Negara #" + id : "-") : Lang.t(n);
    }

    /**
     * Nama lain untuk skill yang sama. Save game hanya memakai kunci kanonik (di kanan); PESDB/versi lama
     * menulis kunci di kiri. Bukti: di save game 1.703 kartu, kunci kiri muncul 0 kali.
     */
    public static final Map<String,String> SKILL_ALIASES;
    static {
        LinkedHashMap<String,String> a = new LinkedHashMap<>();
        a.put("soleControl", "stepOnSkillControl");
        a.put("longRangeCurler", "longRangeDrive");
        a.put("earlyCrosser", "earlyCross");
        SKILL_ALIASES = Collections.unmodifiableMap(a);
    }

    public static String canonicalSkill(String key) {
        if (key == null) return null;
        String c = SKILL_ALIASES.get(key);
        return c == null ? key : c;
    }

    public static String skillName(String key) {
        String n = SKILL_NAMES.get(canonicalSkill(key));
        return n == null ? key : Lang.t(n);
    }

    public static String abilityName(int index) {
        String n = ABILITY_NAMES.get(index);
        return n == null ? "#" + index : n;
    }

    /** Warna peran posisi (RCOL) dalam ARGB. */
    public static int roleColor(String pos) {
        if ("GK".equals(pos)) return 0xFFE8B93C;
        if ("CB".equals(pos) || "LB".equals(pos) || "RB".equals(pos)) return 0xFF4A90E2;
        if ("LWF".equals(pos) || "RWF".equals(pos) || "SS".equals(pos) || "CF".equals(pos)) return 0xFFFF6B7A;
        return 0xFF3ECF8E;
    }

    private static Map<String,Integer> ordered(Object... kv) {
        LinkedHashMap<String,Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], (Integer) kv[i + 1]);
        return Collections.unmodifiableMap(m);
    }
}
