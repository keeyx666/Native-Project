package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * Karier baru TANPA file save: KeeyX membuat dunia sendiri (liga bawaan, nama klub asli, pemain fiktif
 * buatan KeeyX — bukan nama/foto eFootball), lalu membentuknya sebagai dokumen save yang sama strukturnya
 * dengan .Xsave, sehingga semua layar (Beranda, Klub, Musim, Transfer, Editor, Match, Online) langsung jalan.
 *
 * Murni Java + org.json (bisa diuji tanpa Android). Deterministik per seed.
 */
public final class NewCareer {
    private NewCareer() { }

    public static final class League {
        public final long id;
        public final String name, country;
        public final String[] clubs;
        /** Kekuatan klub (rata-rata OVR starter), sejajar dengan clubs. */
        public final int[] power;
        final String[] nations; // kode negara dominan liga
        League(long id, String name, String country, String[] nations, Object... clubPower) {
            this.id = id; this.name = name; this.country = country; this.nations = nations;
            clubs = new String[clubPower.length / 2];
            power = new int[clubs.length];
            for (int i = 0; i < clubs.length; i++) { clubs[i] = (String) clubPower[i * 2]; power[i] = (Integer) clubPower[i * 2 + 1]; }
        }
    }

    /** Liga bawaan musim 2026/27 (komposisi klub musim terbaru yang tercatat). */
    public static final League[] LEAGUES = {
            new League(113, "Premier League", "Inggris", new String[]{"ENG", "ENG", "ENG", "ESP", "FRA", "BRA", "POR", "NED", "BEL", "DEN"},
                    "Arsenal", 84, "Aston Villa", 79, "AFC Bournemouth", 75, "Brentford", 75, "Brighton & Hove Albion", 76,
                    "Burnley", 71, "Chelsea", 81, "Crystal Palace", 76, "Everton", 74, "Fulham", 74,
                    "Leeds United", 72, "Liverpool", 84, "Manchester City", 84, "Manchester United", 79, "Newcastle United", 80,
                    "Nottingham Forest", 76, "Sunderland", 72, "Tottenham Hotspur", 79, "West Ham United", 74, "Wolverhampton Wanderers", 73),
            new League(119, "La Liga", "Spanyol", new String[]{"ESP", "ESP", "ESP", "ESP", "ARG", "URU", "FRA", "BRA", "POR", "COL"},
                    "Deportivo Alavés", 71, "Athletic Club", 78, "Atlético Madrid", 82, "FC Barcelona", 85, "Celta Vigo", 74,
                    "Elche CF", 70, "RCD Espanyol", 72, "Getafe CF", 72, "Girona FC", 73, "Levante UD", 70,
                    "RCD Mallorca", 72, "CA Osasuna", 73, "Rayo Vallecano", 73, "Real Betis", 77, "Real Madrid", 86,
                    "Real Oviedo", 69, "Real Sociedad", 76, "Sevilla FC", 74, "Valencia CF", 73, "Villarreal CF", 78),
            new League(116, "Serie A", "Italia", new String[]{"ITA", "ITA", "ITA", "ITA", "ARG", "FRA", "NED", "CRO", "BRA", "DEN"},
                    "Atalanta", 79, "Bologna", 77, "Cagliari", 71, "Como", 76, "Cremonese", 69,
                    "Fiorentina", 75, "Genoa", 71, "Hellas Verona", 70, "Inter Milan", 84, "Juventus", 81,
                    "Lazio", 77, "Lecce", 69, "AC Milan", 81, "Napoli", 83, "Parma", 71,
                    "Pisa", 69, "AS Roma", 80, "Sassuolo", 71, "Torino", 73, "Udinese", 72),
            new League(900307, "Bundesliga", "Jerman", new String[]{"GER", "GER", "GER", "GER", "FRA", "NED", "DEN", "CRO", "POR", "BEL"},
                    "Bayern München", 85, "Borussia Dortmund", 80, "Bayer 04 Leverkusen", 80, "RB Leipzig", 78, "Eintracht Frankfurt", 77,
                    "VfB Stuttgart", 77, "SC Freiburg", 75, "Borussia Mönchengladbach", 73, "VfL Wolfsburg", 73, "Werder Bremen", 72,
                    "TSG Hoffenheim", 74, "1. FSV Mainz 05", 73, "FC Augsburg", 71, "1. FC Union Berlin", 72, "FC St. Pauli", 70,
                    "1. FC Heidenheim", 69, "1. FC Köln", 71, "Hamburger SV", 71),
            new League(122, "Ligue 1", "Prancis", new String[]{"FRA", "FRA", "FRA", "FRA", "BEL", "POR", "BRA", "ESP", "NED", "CRO"},
                    "Paris Saint-Germain", 85, "Olympique de Marseille", 78, "AS Monaco", 78, "OGC Nice", 75, "LOSC Lille", 77,
                    "Olympique Lyonnais", 76, "RC Strasbourg Alsace", 74, "RC Lens", 75, "Stade Brestois 29", 72, "Toulouse FC", 71,
                    "AJ Auxerre", 70, "Stade Rennais FC", 74, "FC Nantes", 71, "Angers SCO", 69, "Le Havre AC", 69,
                    "FC Lorient", 69, "Paris FC", 71, "FC Metz", 68),
    };

    // ------------------------------------------------------------------ nama fiktif KeeyX

    private static final String[][] FIRST = {
            /*ENG*/ {"Harry", "Jack", "Oliver", "George", "Charlie", "Alfie", "Reece", "Callum", "Mason", "Tyler", "Jordan", "Lewis", "Kieran", "Ethan", "Ryan", "Danny", "Josh", "Nathan", "Owen", "Toby"},
            /*ESP*/ {"Álvaro", "Pablo", "Javier", "Sergio", "Iker", "Unai", "Adrián", "Marcos", "Raúl", "Diego", "Hugo", "Mario", "Rubén", "Óscar", "Andrés", "Íñigo", "Aitor", "Carlos", "Dani", "Nacho"},
            /*ITA*/ {"Lorenzo", "Matteo", "Alessandro", "Davide", "Federico", "Riccardo", "Simone", "Andrea", "Marco", "Nicolò", "Gianluca", "Stefano", "Tommaso", "Luca", "Emanuele", "Pietro", "Daniele", "Filippo", "Giacomo", "Samuele"},
            /*GER*/ {"Lukas", "Jonas", "Leon", "Felix", "Maximilian", "Niklas", "Tim", "Florian", "Julian", "Moritz", "Jannik", "Kai", "Fabian", "Tobias", "Dominik", "Malte", "Sebastian", "Lennart", "Marvin", "Philipp"},
            /*FRA*/ {"Théo", "Lucas", "Hugo", "Mathis", "Enzo", "Bastien", "Quentin", "Romain", "Clément", "Maxime", "Yanis", "Adrien", "Florian", "Kylian", "Jules", "Rayan", "Noah", "Axel", "Loïc", "Nathan"},
            /*BRA*/ {"Gabriel", "Matheus", "Thiago", "Rafael", "Bruno", "Vinícius", "Lucas", "Caio", "Felipe", "Igor", "Danilo", "Renan", "Wesley", "Éder", "Murilo", "Douglas", "Gustavo", "Rodrigo", "André", "Leandro"},
            /*ARG*/ {"Facundo", "Nahuel", "Lautaro", "Joaquín", "Agustín", "Franco", "Gonzalo", "Tomás", "Valentín", "Matías", "Exequiel", "Thiago", "Santiago", "Leandro", "Nicolás", "Emiliano", "Ezequiel", "Germán", "Bruno", "Ramiro"},
            /*POR*/ {"João", "Rúben", "Diogo", "Tiago", "Gonçalo", "Nuno", "Rafael", "Vitinha", "Francisco", "Bernardo", "Ricardo", "Pedro", "Hélder", "Fábio", "Miguel", "Duarte", "Tomás", "Rodrigo", "André", "Henrique"},
            /*NED*/ {"Daan", "Sem", "Bram", "Jesse", "Thijs", "Ruben", "Stijn", "Lars", "Niels", "Wout", "Milan", "Jurriën", "Teun", "Joey", "Sven", "Luuk", "Koen", "Rick", "Bart", "Jasper"},
            /*BEL*/ {"Arthur", "Louis", "Victor", "Wout", "Jens", "Maxime", "Siebe", "Robbe", "Thibault", "Arne", "Dries", "Brecht", "Cédric", "Lander", "Michiel", "Senne", "Yari", "Joren", "Elias", "Mathias"},
            /*DEN*/ {"Mads", "Rasmus", "Mikkel", "Jonas", "Frederik", "Anders", "Kasper", "Magnus", "Emil", "Oliver", "Victor", "Nikolaj", "Christian", "Andreas", "Mathias", "Lasse", "Søren", "Jakob", "Tobias", "Simon"},
            /*CRO*/ {"Luka", "Ivan", "Marko", "Josip", "Mateo", "Ante", "Domagoj", "Nikola", "Mislav", "Borna", "Filip", "Dario", "Toni", "Petar", "Kristijan", "Lovro", "Martin", "Duje", "Bruno", "Karlo"},
            /*URU*/ {"Federico", "Rodrigo", "Maximiliano", "Diego", "Facundo", "Matías", "Agustín", "Sebastián", "Nicolás", "Brian", "Ronald", "Manuel", "Mauro", "Gastón", "Fabricio", "Emiliano", "Bruno", "Kevin", "Darwin", "Lucas"},
            /*COL*/ {"Juan", "Andrés", "Jhon", "Daniel", "Cristian", "Santiago", "Yerry", "Kevin", "Jorge", "Luis", "Mateus", "Camilo", "Davinson", "Richard", "Jefferson", "Steven", "Brayan", "Carlos", "Wilmar", "Duván"},
    };
    private static final String[][] LAST = {
            /*ENG*/ {"Whitfield", "Ashworth", "Pembroke", "Calloway", "Thornbury", "Haskins", "Bradwell", "Langford", "Fenwick", "Holloway", "Marsden", "Ridley", "Stanton", "Wexley", "Blackmore", "Crossley", "Danforth", "Elstone", "Garside", "Kingsley", "Lowther", "Norbury", "Oakes", "Prescott", "Rowntree"},
            /*ESP*/ {"Arteaga", "Belloso", "Cabrera", "Domingo", "Echevarri", "Ferrán", "Galdeano", "Herrera", "Iturbe", "Jáuregui", "Lizarra", "Montero", "Navarrete", "Olaso", "Peñalver", "Quintana", "Robledo", "Salcedo", "Tornero", "Urrutia", "Valdés", "Zabala", "Arbeloa", "Gorostiza", "Medel"},
            /*ITA*/ {"Albertini", "Bonaventi", "Castellano", "De Santis", "Esposti", "Ferrandi", "Galletti", "Iacobelli", "Lombardo", "Marchesi", "Negrini", "Orlandini", "Pellegri", "Quaranta", "Ruggiero", "Sartori", "Tedeschi", "Valsecchi", "Zanetta", "Bellotti", "Caruso", "Donati", "Fabbrini", "Mancuso", "Rinaldi"},
            /*GER*/ {"Achterberg", "Brandauer", "Dornhof", "Eichler", "Falkner", "Gerstner", "Hollmann", "Kessling", "Lindner", "Mertens", "Nowitzki", "Oberle", "Pfeiffer", "Reinholt", "Schaller", "Trautmann", "Vogler", "Wendling", "Zimmer", "Brückner", "Hartwig", "Kranz", "Lorenz", "Seifert", "Weidner"},
            /*FRA*/ {"Aubertin", "Bellamy", "Chauvet", "Delorme", "Escoffier", "Fontaine", "Garnier", "Hébrard", "Jolivet", "Lacombe", "Marceau", "Navarre", "Pélissier", "Rouvière", "Sauvage", "Tessier", "Valette", "Bonnard", "Charpentier", "Dumont", "Guérin", "Lemaire", "Moreau", "Picard", "Renard"},
            /*BRA*/ {"Albuquerque", "Barbosa", "Cavalcante", "Damasceno", "Esteves", "Figueiredo", "Guimarães", "Holanda", "Jardim", "Leitão", "Macedo", "Nascimento", "Pimentel", "Quaresma", "Rezende", "Sampaio", "Teixeira", "Valadares", "Xavier", "Brandão", "Coutinho", "Fontes", "Moura", "Paixão", "Siqueira"},
            /*ARG*/ {"Aguirre", "Bustamante", "Carrizo", "Echeverría", "Funes", "Gaitán", "Ibarra", "Ledesma", "Medina", "Nievas", "Ojeda", "Palacios", "Quiroga", "Riquelme", "Sosa", "Toledo", "Villalba", "Zárate", "Barrios", "Cufré", "Domínguez", "Galarza", "Lugones", "Pereyra", "Sánchez"},
            /*POR*/ {"Abreu", "Bettencourt", "Carvalhal", "Damião", "Esteves", "Freitas", "Gouveia", "Lacerda", "Magalhães", "Nóbrega", "Oliveira", "Pacheco", "Quintela", "Rebelo", "Salgueiro", "Tavares", "Valente", "Amaral", "Brito", "Cardoso", "Faria", "Leal", "Mota", "Portela", "Sequeira"},
            /*NED*/ {"Van Aalst", "Bakhuis", "De Clercq", "Dekkers", "Eijkman", "Van Gelder", "Hofstede", "Jansma", "Kuipers", "Van Leeuwen", "Mulder", "Nijhof", "Oosterhuis", "Postma", "Ruiters", "Schouten", "Terpstra", "Veenstra", "Wijnands", "De Zeeuw", "Brouwer", "Kramer", "Smeets", "Visser", "Hoekstra"},
            /*BEL*/ {"Aerts", "Bogaert", "Claes", "De Smedt", "Engels", "Geens", "Hermans", "Jacobs", "Lambrechts", "Mertens", "Nuyts", "Peeters", "Raes", "Segers", "Thys", "Van Damme", "Wouters", "Verbeke", "Cools", "Dierckx", "Goossens", "Maes", "Smets", "Willems", "Janssens"},
            /*DEN*/ {"Andersen", "Bertelsen", "Dalsgaard", "Engholm", "Frandsen", "Gregersen", "Holmgaard", "Iversen", "Juhl", "Kjærgaard", "Lindholm", "Mølgaard", "Nørgaard", "Overgaard", "Poulsen", "Rasmussen", "Skov", "Thygesen", "Vestergaard", "Bech", "Dahl", "Krogh", "Lund", "Riis", "Toft"},
            /*CRO*/ {"Babić", "Čolak", "Dragić", "Erceg", "Filipović", "Grgić", "Horvat", "Ilić", "Jurić", "Kovačević", "Lončar", "Marić", "Novak", "Pavlović", "Radić", "Šarić", "Tomić", "Vidović", "Živković", "Bašić", "Galić", "Knežević", "Matić", "Perić", "Vuković"},
            /*URU*/ {"Acosta", "Benítez", "Cabrera", "Da Silva", "Esquivel", "Fernández", "Gargano", "Hernández", "Larrosa", "Méndez", "Núñez", "Olivera", "Pintos", "Rodríguez", "Silva", "Techera", "Varela", "Zunino", "Arambarri", "Bentancur", "Correa", "Ferreira", "Lemos", "Martínez", "Viera"},
            /*COL*/ {"Arango", "Borja", "Córdoba", "Díaz", "Escobar", "Galeano", "Hurtado", "Ibargüen", "Lerma", "Mosquera", "Murillo", "Ospina", "Palacios", "Quiñones", "Rentería", "Solís", "Uribe", "Valencia", "Zapata", "Asprilla", "Cuadrado", "Garcés", "Mina", "Perea", "Tovar"},
    };
    private static final String[] NAT_CODE = {"ENG", "ESP", "ITA", "GER", "FRA", "BRA", "ARG", "POR", "NED", "BEL", "DEN", "CRO", "URU", "COL"};
    private static final String[] FOREIGN = {"BRA", "ARG", "POR", "NED", "BEL", "DEN", "CRO", "URU", "COL", "FRA", "ESP"};

    // ------------------------------------------------------------------ skuad template

    /** Posisi 30 pemain: 11 starter, 13 cadangan matchday, 6 reserve di luar matchday. */
    private static final int[] SQUAD_POS = {
            0, 2, 1, 1, 3, 5, 4, 5, 9, 12, 10,      // starter 4-3-3
            0, 1, 2, 3, 4, 5, 8, 6, 7, 11, 12, 1, 0, // cadangan matchday (slot 11-23)
            0, 8, 1, 5, 9, 12};                       // reserve di luar matchday (slot 24-29)
    /** Titik formasi 4-3-3 (x = kedalaman 3..43, y = kiri 16 .. kanan 88). */
    private static final int[][] F433 = {{3, 52}, {14, 16}, {10, 38}, {10, 66}, {14, 88}, {24, 30}, {19, 52}, {24, 74}, {38, 20}, {42, 52}, {38, 84}};

    public static final int SQUAD_SIZE = SQUAD_POS.length;
    static final long CARD_BASE = 71_000_000L;
    static final long SYNTH_CLUB_BASE = 8_100_000L;

    // ------------------------------------------------------------------ API

    /** Opsi karier baru. */
    static boolean isOfficialSourceWorld(JSONObject world) {
        JSONObject players = world == null ? null : world.optJSONObject("players");
        return players != null && players.length() > 0
                && !world.optBoolean("keeyx_generated", false);
    }

    public static final class Options {
        public int league, club;
        public String coachName = "Pelatih KeeyX";
        public long seed = 2026;
        public String startDate = "2026-07-01";
        /** Data dunia (iml_world_v1) dari save asli: bila ada, skuad tiap klub memakai pemain asli dari sini. */
        public JSONObject sourceWorld;
        /** card -> JSON gameplayer asli (skill, atribut, gaya main) dari save sumber. */
        public java.util.Map<String, JSONObject> sourceCards;
        /** Strict mode: every club in the league must have 30 official source players. */
        public boolean requireOfficialSquads;
        /** Selected-club mode: selected club needs 30 official players; opponents may be completed by KeeyX. */
        public boolean requireSelectedOfficialSquad;
    }

    /** Pemain asli klub cid dari save sumber, urut susunan 4-3-3 (11 starter terbaik per lini) lalu cadangan. */
    static List<JSONObject> realSquad(JSONObject world, long cid) {
        List<JSONObject> all = new ArrayList<>();
        JSONObject ps = world == null ? null : world.optJSONObject("players");
        if (ps == null) return all;
        java.util.Set<String> rosterIds = new java.util.LinkedHashSet<>();
        JSONObject sourceClub = sourceClubRecord(world, cid);
        if (sourceClub != null) collectRosterPlayerIds(sourceClub, ps, rosterIds);
        java.util.Iterator<String> it = ps.keys();
        while (it.hasNext()) {
            String pid = it.next();
            JSONObject r = ps.optJSONObject(pid);
            if (r == null || (r.optLong("club", -1) != cid && !rosterIds.contains(pid))) continue;
            String st = r.optString("status", "active");
            if ("retired".equals(st) || "free".equals(st) || r.optString("name", "").trim().isEmpty()) continue;
            all.add(r);
        }
        all.sort((a, b) -> recOvr(b) - recOvr(a));
        if (all.size() > 30) all = new ArrayList<>(all.subList(0, 30));
        List<JSONObject> out = new ArrayList<>();
        for (int k = 0; k < 11 && !all.isEmpty(); k++) {
            int g = KxPesdbSync.group(SQUAD_POS[k]);
            JSONObject pick = null;
            for (JSONObject r : all) if (KxPesdbSync.group(recPos(r, -1)) == g) { pick = r; break; }
            if (pick == null) pick = all.get(0);
            all.remove(pick);
            out.add(pick);
        }
        out.addAll(all);
        return out;
    }

    private static JSONObject sourceClubRecord(JSONObject world, long cid) {
        JSONObject clubs = world == null ? null : world.optJSONObject("clubs");
        if (clubs == null) return null;
        JSONObject direct = clubs.optJSONObject(String.valueOf(cid));
        if (direct != null) return direct;
        java.util.Iterator<String> keys = clubs.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject club = clubs.optJSONObject(key);
            if (club != null && sourceClubIdValue(key, club) == cid) return club;
        }
        return null;
    }

    private static void collectRosterPlayerIds(Object value, JSONObject players, java.util.Set<String> out) {
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            boolean playerIdList = array.length() > 0;
            for (int i = 0; i < array.length(); i++) {
                Object item = array.opt(i);
                if (!(item instanceof String || item instanceof Number) || !players.has(String.valueOf(item))) {
                    playerIdList = false;
                    break;
                }
            }
            if (playerIdList) {
                for (int i = 0; i < array.length(); i++) out.add(String.valueOf(array.opt(i)));
                return;
            }
            for (int i = 0; i < array.length(); i++) collectRosterPlayerIds(array.opt(i), players, out);
        } else if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            java.util.Iterator<String> keys = object.keys();
            while (keys.hasNext()) collectRosterPlayerIds(object.opt(keys.next()), players, out);
        }
    }

    /** Resolve source-save club IDs by the source world's own club catalog before falling back to PES IDs. */
    static long sourceClubId(JSONObject world, String clubName, long fallbackId) {
        JSONObject clubs = world == null ? null : world.optJSONObject("clubs");
        if (clubs == null || clubName == null) return fallbackId;
        String wanted = normalizeClubName(clubName);
        java.util.Iterator<String> keys = clubs.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject club = clubs.optJSONObject(key);
            if (club == null || !wanted.equals(normalizeClubName(club.optString("name", "")))) continue;
            long id = sourceClubIdValue(key, club);
            if (id > 0L) return id;
        }
        String alias = canonicalClubName(wanted);
        keys = clubs.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONObject club = clubs.optJSONObject(key);
            if (club == null || !alias.equals(canonicalClubName(normalizeClubName(club.optString("name", ""))))) continue;
            long id = sourceClubIdValue(key, club);
            if (id > 0L) return id;
        }
        return fallbackId;
    }

    private static long sourceClubIdValue(String key, JSONObject club) {
        try { return Long.parseLong(key); } catch (NumberFormatException ignored) { }
        Object raw = club.opt("id");
        try { return raw instanceof Number ? ((Number) raw).longValue() : Long.parseLong(String.valueOf(raw)); }
        catch (Exception ignored) { return -1L; }
    }

    private static String normalizeClubName(String value) {
        String normalized = java.text.Normalizer.normalize(value == null ? "" : value,
                java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return normalized.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static String canonicalClubName(String name) {
        switch (name) {
            case "alaves": case "cdalaves": case "deportivoalaves": return "deportivoalaves";
            case "barcelona": case "fcbarcelona": return "fcbarcelona";
            case "betis": case "realbetis": return "realbetis";
            case "athleticbilbao": case "athleticclub": return "athleticclub";
            case "celta": case "celtadevigo": case "celtavigo": return "celtavigo";
            case "espanyol": case "rcdespanyol": return "rcdespanyol";
            case "getafe": case "getafecf": return "getafecf";
            case "girona": case "gironafc": return "gironafc";
            case "mallorca": case "rcdmallorca": return "rcdmallorca";
            case "osasuna": case "caosasuna": return "caosasuna";
            case "rayo": case "rayovallecano": return "rayovallecano";
            case "sevilla": case "sevillafc": return "sevillafc";
            case "valencia": case "valenciacf": return "valenciacf";
            case "villarreal": case "villarrealcf": return "villarrealcf";
            default: return name;
        }
    }

    static int recOvr(JSONObject r) {
        int v = r.optInt("ovr", r.optInt("overall", 0));
        if (v <= 0) v = r.optInt("ca", 120) / 2;
        return Math.max(40, Math.min(99, v));
    }

    static int recPos(JSONObject r, int fallback) {
        Object p = r.opt("pos");
        if (p instanceof Number) { int i = ((Number) p).intValue(); return i >= 0 && i < GameData.POS.length ? i : fallback; }
        String s = String.valueOf(p).trim().toUpperCase(java.util.Locale.ROOT);
        for (int i = 0; i < GameData.POS.length; i++) if (GameData.POS[i].equals(s)) return i;
        return fallback;
    }

    static String recNat(JSONObject r, String fallback) {
        Object n = r.opt("nat");
        if (n instanceof Number) {
            int id = ((Number) n).intValue();
            for (java.util.Map.Entry<String, Integer> e : GameData.NATION_CODE.entrySet()) if (e.getValue() == id) return e.getKey();
            return fallback;
        }
        String s = n == null ? "" : String.valueOf(n).trim();
        return s.isEmpty() || "null".equals(s) ? fallback : s;
    }

    public static long clubId(int league, int clubIdx) {
        long id = ClubNames.idOf(LEAGUES[league].clubs[clubIdx]);
        return id > 0 ? id : SYNTH_CLUB_BASE + league * 100L + clubIdx;
    }

    /** Membuat seluruh isi save (format 73ml-save, schema 6) untuk karier baru. */
    public static JSONObject build(Options o) throws JSONException {
        if (o.league < 0 || o.league >= LEAGUES.length) throw new IllegalArgumentException("Liga tidak valid");
        League lg = LEAGUES[o.league];
        if (o.club < 0 || o.club >= lg.clubs.length) throw new IllegalArgumentException("Klub tidak valid");
        if (o.requireOfficialSquads || o.requireSelectedOfficialSquad) {
            List<String> incomplete = new ArrayList<>();
            int from = o.requireOfficialSquads ? 0 : o.club;
            int to = o.requireOfficialSquads ? lg.clubs.length : o.club + 1;
            for (int c = from; c < to; c++) {
                int available = realSquad(o.sourceWorld,
                        sourceClubId(o.sourceWorld, lg.clubs[c], clubId(o.league, c))).size();
                if (available < SQUAD_SIZE)
                    incomplete.add(lg.clubs[c] + " " + available + "/" + SQUAD_SIZE);
            }
            if (!incomplete.isEmpty()) {
                if (o.requireSelectedOfficialSquad && !o.requireOfficialSquads) {
                    throw new IllegalStateException("Skuad resmi klub pilihan " + incomplete.get(0)
                            + " belum lengkap. Dibutuhkan 30 pemain resmi di save sumber.");
                }
                StringBuilder detail = new StringBuilder();
                int limit = Math.min(5, incomplete.size());
                for (int i = 0; i < limit; i++) {
                    if (i > 0) detail.append(", ");
                    detail.append(incomplete.get(i));
                }
                if (incomplete.size() > limit) detail.append(", +").append(incomplete.size() - limit).append(" klub lain");
                throw new IllegalStateException("Skuad resmi belum lengkap di " + incomplete.size()
                        + "/" + lg.clubs.length + " klub: " + detail
                        + ". Pastikan katalog klub dan daftar pemain pada save sumber resmi terbaca.");
            }
        }
        String coach = o.coachName == null || o.coachName.trim().isEmpty() ? "Pelatih KeeyX" : o.coachName.trim();
        Random rnd = new Random(o.seed * 31 + o.league * 977L + o.club);
        long me = clubId(o.league, o.club);

        JSONObject clubs = new JSONObject();
        JSONObject worldPlayers = new JSONObject();
        // Preserve only source-save roster records for presentation/analysis screens.
        // Generated KeeyX fillers are never copied into this catalog.
        JSONObject sourceRosters = new JSONObject();
        JSONArray rows = new JSONArray();
        JSONArray squadList = new JSONArray();
        JSONArray order = new JSONArray();
        JSONObject relPlayers = new JSONObject();
        Set<String> usedNames = new HashSet<>();
        long nextCard = CARD_BASE;
        double myPayroll = 0;
        int captainIdx = 0, captainScore = -1;
        boolean generatedSquadPlayersUsed = false;
        int completeOfficialClubCount = 0;

        for (int c = 0; c < lg.clubs.length; c++) {
            long cid = clubId(o.league, c);
            int power = lg.power[c];
            double payroll = 0;
            List<JSONObject> real = realSquad(o.sourceWorld, sourceClubId(o.sourceWorld, lg.clubs[c], cid));
            if (real.size() >= SQUAD_SIZE) completeOfficialClubCount++;
            if (o.sourceWorld != null && !real.isEmpty()) {
                // Arrange the source-only preview XI by the native 4-3-3 role groups
                // before appending the remaining source reserves. Do not sort every
                // position solely by OVR, or a high-rated forward could appear at GK/DF.
                List<JSONObject> sourceDisplayOrder = new ArrayList<>();
                List<JSONObject> sourceRemaining = new ArrayList<>(real);
                for (int slot = 0; slot < 11 && !sourceRemaining.isEmpty(); slot++) {
                    int requiredGroup = KxPesdbSync.group(SQUAD_POS[slot]);
                    int selected = -1;
                    for (int candidate = 0; candidate < sourceRemaining.size(); candidate++) {
                        if (KxPesdbSync.group(recPos(sourceRemaining.get(candidate), -1)) == requiredGroup) {
                            selected = candidate;
                            break;
                        }
                    }
                    if (selected < 0) selected = 0;
                    sourceDisplayOrder.add(sourceRemaining.remove(selected));
                }
                sourceDisplayOrder.addAll(sourceRemaining);
                JSONArray sourcePlayers = new JSONArray();
                for (JSONObject sourcePlayer : sourceDisplayOrder) {
                    if (sourcePlayer == null) continue;
                    int sourcePos = recPos(sourcePlayer, -1);
                    JSONObject entry = new JSONObject()
                            .put("name", PlayerNameFormat.display(sourcePlayer.optString("name", "")))
                            .put("position", sourcePos >= 0 && sourcePos < GameData.POS.length
                                    ? GameData.POS[sourcePos] : "")
                            .put("overall", recOvr(sourcePlayer))
                            .put("age", sourcePlayer.optInt("age", 0));
                    Object sourceId = sourcePlayer.opt("id");
                    Object sourceCard = sourcePlayer.opt("card");
                    if (sourceId != null && sourceId != JSONObject.NULL)
                        entry.put("source_player_id", String.valueOf(sourceId));
                    if (sourceCard != null && sourceCard != JSONObject.NULL)
                        entry.put("source_card_id", String.valueOf(sourceCard));
                    sourcePlayers.put(entry);
                }
                if (sourcePlayers.length() > 0) {
                    sourceRosters.put(String.valueOf(cid), new JSONObject()
                            .put("club_name", lg.clubs[c])
                            .put("source_player_count", real.size())
                            .put("complete_30", real.size() >= SQUAD_SIZE)
                            .put("players", sourcePlayers));
                }
            }
            int count = SQUAD_SIZE;
            for (int k = 0; k < count; k++) {
                // Preserve official records where available; fill only missing slots with a KeeyX template.
                JSONObject rec = k < real.size() ? real.get(k) : null;
                if (rec == null) generatedSquadPlayersUsed = true;
                int slotPos = SQUAD_POS[Math.min(k, SQUAD_POS.length - 1)];
                int pos = rec != null ? recPos(rec, slotPos) : slotPos;
                int ovr = rec != null ? recOvr(rec) : playerOvr(power, k, rnd);
                int age = rec != null ? Math.max(16, Math.min(45, rec.optInt("age", 26))) : playerAge(k, ovr, power, rnd);
                String nat = rec != null ? recNat(rec, nationFor(lg, rnd)) : nationFor(lg, rnd);
                String name;
                if (rec != null) { name = PlayerNameFormat.display(rec.optString("name")); usedNames.add(name); }
                else name = uniqueName(nat, rnd, usedNames);
                int ca = ovr * 2;
                int pa = Math.min(200, ca + Math.max(0, (27 - age)) * (2 + rnd.nextInt(3)));
                double value = marketValue(ovr, age);
                double wage = weeklyWageK(ovr);
                int until = 1 + 1 + rnd.nextInt(4);
                long card = nextCard++;
                payroll += wage;

                JSONObject wp = new JSONObject();
                wp.put("id", String.valueOf(card));
                wp.put("name", name);
                wp.put("club", cid);
                wp.put("pos", GameData.POS[pos]);
                wp.put("grp", MatchDay.groupOf(GameData.POS[pos], null));
                wp.put("ca", ca);
                wp.put("pa", pa);
                wp.put("ovr", ovr);
                wp.put("overall", ovr);
                wp.put("age", age);
                wp.put("nat", nat);
                wp.put("value", value);
                wp.put("wage", wage);
                wp.put("until", until);
                wp.put("status", "active");
                if (cid == me) wp.put("card", card);
                worldPlayers.put(String.valueOf(card), wp);

                if (cid == me) {
                    JSONObject p = null;
                    // pemain asli yang ada lengkap di save sumber: pakai data aslinya (skill, atribut, gaya main)
                    JSONObject srcGp = rec == null || o.sourceCards == null ? null : o.sourceCards.get(String.valueOf(rec.opt("card")));
                    if (srcGp != null) {
                        try {
                            p = new JSONObject(srcGp.toString());
                            p.put("gameplayer_id", new JSONObject().put("id", card).put("serial", 1));
                            p.put("name", name);
                            p.put("_overall", ovr);
                            p.put("_iml_ca", new JSONObject().put("ca", ca).put("pa", pa));
                            p.put("_iml_contract", new JSONObject().put("wage", wage).put("until", until));
                            p.put("games", 0).put("goal", 0).put("assist", 0);
                            p.put("uniform_number", uniformFor(pos, k + 1));
                            p.remove(PlayerBase.KEY);
                            PlayerBase.stamp(p, String.valueOf(card), ovr, ca);
                        } catch (Exception e) { p = null; }
                    }
                    if (p == null) p = gamePlayer(card, name, pos, ovr, age, nat, ca, pa, wage, until, k < 11 ? k + 1 : k + 1, rnd);
                    rows.put(new JSONArray().put(card).put(1).put(p.toString()));
                    squadList.put(new JSONObject()
                            .put("gameplayer_id", new JSONObject().put("id", card).put("serial", 1))
                            .put("uniform_number", p.getInt("uniform_number")));
                    order.put(k < 24 ? k : 255);
                    relPlayers.put(String.valueOf(card), new JSONObject().put("card", card).put("wage", wage).put("until", until));
                    myPayroll += wage;
                    int score = k < 11 && pos != 0 ? age * 3 + ovr : -1;
                    if (score > captainScore) { captainScore = score; captainIdx = k; }
                }
            }
            double budgetM = Math.round(Math.pow(Math.max(1, power - 60), 1.9) * 0.55 * 10) / 10.0;
            clubs.put(String.valueOf(cid), new JSONObject()
                    .put("name", lg.clubs[c])
                    .put("league", lg.id)
                    .put("power", power)
                    .put("budget", budgetM)
                    .put("payroll", Math.round(payroll * 10) / 10.0)
                    .put("wage_cap", Math.round(payroll * 1.25 * 10) / 10.0));
        }

        // Pemain bebas (tanpa klub) untuk pasar transfer.
        for (int k = 0; k < 30; k++) {
            int pos = 1 + rnd.nextInt(12);
            if (k % 10 == 0) pos = 0;
            int ovr = 58 + rnd.nextInt(15);
            int age = 22 + rnd.nextInt(14);
            String nat = nationFor(lg, rnd);
            long card = nextCard++;
            JSONObject wp = new JSONObject()
                    .put("id", String.valueOf(card)).put("name", uniqueName(nat, rnd, usedNames))
                    .put("club", 0).put("pos", GameData.POS[pos]).put("grp", MatchDay.groupOf(GameData.POS[pos], null))
                    .put("ca", ovr * 2).put("pa", ovr * 2).put("ovr", ovr).put("overall", ovr).put("age", age).put("nat", nat)
                    .put("value", 0).put("wage", weeklyWageK(ovr) * 0.6).put("until", 0).put("status", "free");
            worldPlayers.put(String.valueOf(card), wp);
        }

        JSONObject world = new JSONObject()
                .put("competition", lg.id)
                .put("season", 1)
                .put("clubs", clubs)
                .put("players", worldPlayers)
                .put("log", new JSONArray())
                .put("w2", new JSONObject().put("win", "S1-SUMMER").put("to", "2026-08-31")
                        .put("buys", new JSONObject()).put("sells", new JSONObject()))
                .put("cal", new JSONObject().put("date", o.startDate))
                .put("keeyx_generated", generatedSquadPlayersUsed)
                .put("keeyx_mixed_rosters", o.sourceWorld != null && generatedSquadPlayersUsed && completeOfficialClubCount > 0)
                .put("keeyx_official_club_count", completeOfficialClubCount)
                .put("keeyx_roster_policy", o.requireOfficialSquads ? "all-clubs-official"
                        : o.requireSelectedOfficialSquad ? "selected-club-official-with-fallback"
                        : o.sourceWorld != null ? "source-where-available-with-fallback" : "keeyx-generated");

        // Jadwal liga: round-robin dua putaran.
        List<Long> members = new ArrayList<>();
        for (int c = 0; c < lg.clubs.length; c++) members.add(clubId(o.league, c));
        JSONArray schedule = schedule(members, new Random(o.seed ^ 0x5EED));
        JSONArray memberArr = new JSONArray();
        for (long id : members) memberArr.put(id);
        JSONObject state = new JSONObject()
                .put("season", 1)
                .put("competition", lg.id)
                .put("fixture", 1)
                .put("completed", false)
                .put("schedule_v2", schedule)
                .put("members", new JSONObject().put(String.valueOf(lg.id), memberArr))
                .put("played", new JSONObject());

        int myPower = lg.power[o.club];
        double budgetEur = Math.round(Math.pow(Math.max(1, myPower - 60), 1.9) * 0.55 * 10) / 10.0 * 1e6;
        JSONObject finance = new JSONObject()
                .put("budget", budgetEur)
                .put("start", budgetEur)
                .put("rev_week", Math.round(myPower * myPower / 900.0 * 10) / 10.0)
                .put("wage_alloc", Math.round(myPayroll * 1.25 * 10) / 10.0)
                .put("ledger", new JSONArray())
                .put("relationships", new JSONObject().put("players", relPlayers));
        JSONObject coachObj = new JSONObject()
                .put("name", coach)
                .put("created_on", o.startDate)
                .put("attributes", new JSONObject()
                        .put("tactics", 45).put("motivation", 45).put("coaching", 45)
                        .put("youth", 40).put("fitness", 40).put("discipline", 45))
                .put("wallet", new JSONObject().put("balance_eur", 0))
                .put("employment", new JSONObject().put("club", me).put("hired_on", o.startDate)
                        .put("weekly_wage_eur", 15000 + (myPower - 65) * 1500).put("paid_through", o.startDate));

        JSONObject meta = new JSONObject()
                .put("iml_world_v1", world.toString())
                .put("iml_source_rosters_v1", new JSONObject()
                        .put("schema_version", 1)
                        .put("source_policy", "official-save-source-only")
                        .put("clubs", sourceRosters).toString())
                .put("my_league_state_v1", state.toString())
                .put("iml_finance_v1", finance.toString())
                .put("iml_coach_v1", coachObj.toString())
                .put("iml_health_v1", new JSONObject().put("cards", new JSONObject()).toString())
                .put("iml_honors_v1", new JSONArray().toString());

        JSONObject squad = new JSONObject().put("squad_data", new JSONObject()
                .put("player_list", squadList)
                .put("squad_gameplan", new JSONObject()
                        .put("match_plan_settings", new JSONObject().put("order", order).put("captain", captainIdx))
                        .put("formation", new JSONArray().put(formation()))));

        JSONObject summary = new JSONObject()
                .put("season", 1)
                .put("team", me)
                .put("team_name", lg.clubs[o.club])
                .put("comp", lg.id)
                .put("league_name", lg.name)
                .put("rounds", schedule.length())
                .put("round", 1)
                .put("date", o.startDate)
                .put("points", 0).put("won", 0).put("drawn", 0).put("lost", 0)
                .put("rank", 0)
                .put("coach", coach);

        return new JSONObject()
                .put("format", "73ml-save")
                .put("schema", 6)
                .put("summary", summary)
                .put("meta", meta)
                .put("keeyx_origin", new JSONObject().put("kind", "new-career").put("league", lg.id)
                        .put("club", me).put("seed", o.seed).put("generator", "keeyx-newcareer-v1"))
                .put("tables", new JSONObject()
                        .put("gameplayers", new JSONObject().put("cols", new JSONArray().put("id").put("serial").put("json")).put("rows", rows))
                        .put("squads", new JSONObject().put("cols", new JSONArray().put("id").put("json"))
                                .put("rows", new JSONArray().put(new JSONArray().put(1).put(squad.toString())))));
    }

    // ------------------------------------------------------------------ bagian-bagian

    /** Round-robin metode lingkaran; putaran kedua = kebalikan kandang/tandang. */
    static JSONArray schedule(List<Long> clubs, Random rnd) throws JSONException {
        List<Long> t = new ArrayList<>(clubs);
        java.util.Collections.shuffle(t, rnd);
        if (t.size() % 2 == 1) t.add(-1L);
        int n = t.size(), half = n - 1;
        List<long[][]> first = new ArrayList<>();
        for (int r = 0; r < half; r++) {
            long[][] games = new long[n / 2][];
            for (int i = 0; i < n / 2; i++) {
                long a = t.get(i), b = t.get(n - 1 - i);
                boolean flip = (i == 0 && r % 2 == 1) || (i > 0 && (r + i) % 2 == 1);
                games[i] = flip ? new long[]{b, a} : new long[]{a, b};
            }
            first.add(games);
            t.add(1, t.remove(n - 1));
        }
        JSONArray out = new JSONArray();
        int fx = 1;
        for (int leg = 0; leg < 2; leg++) {
            for (long[][] games : first) {
                JSONArray ml = new JSONArray();
                for (long[] g : games) {
                    if (g[0] < 0 || g[1] < 0) continue;
                    long h = leg == 0 ? g[0] : g[1], a = leg == 0 ? g[1] : g[0];
                    ml.put(new JSONObject().put("home_team_id", h).put("away_team_id", a));
                }
                out.put(new JSONObject().put("fixture", fx++).put("match_list", ml));
            }
        }
        return out;
    }

    private static JSONObject formation() throws JSONException {
        JSONArray off = new JSONArray(), def = new JSONArray();
        for (int i = 0; i < 11; i++) {
            int role = SQUAD_POS[i];
            off.put(new JSONObject().put("role", role).put("position_x", F433[i][0]).put("position_y", F433[i][1]));
            int dx = i == 0 ? F433[i][0] : Math.max(4, F433[i][0] - (i >= 8 ? 10 : 4));
            def.put(new JSONObject().put("role", role).put("position_x", dx).put("position_y", F433[i][1]));
        }
        return new JSONObject().put("formation_offensive", off).put("formation_defensive", def)
                .put("is_position_edited", new JSONArray().put("NO").put("NO"));
    }

    static int playerOvr(int power, int slot, Random r) {
        int base;
        if (slot < 11) base = power + r.nextInt(7) - 3;
        else if (slot < 24) base = power - 3 - r.nextInt(4);
        else if (slot < 30) base = power - 12 - r.nextInt(6);
        else base = power - 12 - r.nextInt(6);
        return clamp(base, 45, 95);
    }

    static int playerAge(int slot, int ovr, int power, Random r) {
        if (slot >= 24) return 17 + r.nextInt(3);
        int age = 21 + r.nextInt(12);
        if (ovr < power - 6 && r.nextBoolean()) age = 18 + r.nextInt(4);
        return age;
    }

    private static String nationFor(League lg, Random r) {
        return r.nextInt(100) < 72 ? lg.nations[r.nextInt(lg.nations.length)] : FOREIGN[r.nextInt(FOREIGN.length)];
    }

    private static String uniqueName(String nat, Random r, Set<String> used) {
        int ni = 0;
        for (int i = 0; i < NAT_CODE.length; i++) if (NAT_CODE[i].equals(nat)) { ni = i; break; }
        for (int tries = 0; tries < 50; tries++) {
            String n = FIRST[ni][r.nextInt(FIRST[ni].length)] + " " + LAST[ni][r.nextInt(LAST[ni].length)];
            if (used.add(n)) return n;
        }
        String n = FIRST[ni][r.nextInt(FIRST[ni].length)] + " " + LAST[ni][r.nextInt(LAST[ni].length)] + " " + (used.size() % 97);
        used.add(n);
        return n;
    }

    static double marketValue(int ovr, int age) {
        double v = Math.pow(Math.max(1, ovr - 55), 2.15) * 0.045;
        if (age <= 23) v *= 1.35; else if (age >= 31) v *= 0.55;
        return Math.round(v * 10) / 10.0;
    }

    /** Gaji per minggu dalam ribuan euro. */
    static double weeklyWageK(int ovr) {
        return Math.round(Math.pow(Math.max(1, ovr - 50), 1.8) * 0.09 * 10) / 10.0;
    }

    /** Baris gameplayers lengkap untuk pemain klubmu. */
    private static JSONObject gamePlayer(long card, String name, int pos, int ovr, int age, String nat, int ca, int pa,
                                         double wage, int until, int number, Random r) throws JSONException {
        JSONArray prm = new JSONArray();
        for (int i = 0; i < 64; i++) prm.put(0);
        prm.put(0, pos);
        Integer fit = GameData.POS_FIT_INDEX.get(GameData.POS[pos]);
        if (fit != null) prm.put(fit.intValue(), 2);
        int[] w = weights(pos);
        for (int idx = 14; idx <= 40; idx++) {
            if (idx == 33) continue;
            int v = ovr + w[idx - 14] + r.nextInt(9) - 4;
            prm.put(idx, clamp(v, 35, 99));
        }
        prm.put(33, 5);
        prm.put(43, r.nextInt(100) < 22 ? 1 : 0);
        prm.put(46, GameData.param46ForAge(age));
        prm.put(47, pos == 0 ? 186 + r.nextInt(10) : pos == 1 ? 182 + r.nextInt(10) : 168 + r.nextInt(18));
        prm.put(48, 0);
        prm.put(48, (prm.getInt(47) - 100) - 8 + r.nextInt(10));
        JSONObject p = new JSONObject();
        p.put("gameplayer_id", new JSONObject().put("id", card).put("serial", 1));
        p.put("name", name);
        p.put("parameters", prm);
        p.put("_careerplan_base_parameters", new JSONArray(prm.toString()));
        p.put("play_style", new JSONArray().put(0).put(0));
        p.put("_iml_ca", new JSONObject().put("ca", ca).put("pa", pa));
        p.put("_iml_contract", new JSONObject().put("wage", wage).put("until", until));
        p.put("_iml_years", Math.max(0, age - GameData.baseAgeFrom46(GameData.param46ForAge(age))));
        Integer natId = GameData.NATION_CODE.get(nat);
        p.put("_nation_id", natId == null ? 0 : natId);
        p.put("_overall", ovr);
        p.put("uniform_number", uniformFor(pos, number));
        p.put("_skills", new JSONArray());
        p.put("games", 0).put("goal", 0).put("assist", 0);
        PlayerBase.stamp(p, String.valueOf(card), ovr, ca);
        return p;
    }

    private static int uniformFor(int pos, int slotNo) { return slotNo; }

    /** Selisih atribut #14..#40 terhadap OVR per posisi. */
    private static int[] weights(int pos) {
        int[] w = new int[27];
        // urutan: 14 AttAw,15 DefAw,16 GKAw,17 Drib,18 BallC,19 Tight,20 Fin,21 LowP,22 Loft,23 Head,24 Tack,25 Aggr,26 DefEng,
        //         27 SetP,28 Curl,29 GKCatch,30 GKParry,31 GKRefl,32 GKReach,33 Form,34 Speed,35 Phys,36 Bal,37 Kick,38 Acc,39 Jump,40 Stam
        int[] gk  = {-35, -20, 4, -35, -25, -35, -40, -20, -15, -30, -35, -25, -30, -30, -30, 3, 3, 4, 3, 0, -25, -5, -20, 0, -25, -5, -20};
        int[] cb  = {-25, 4, -45, -18, -12, -18, -25, -8, -8, 3, 4, 2, 4, -20, -20, -45, -45, -45, -45, 0, -8, 3, -10, -5, -10, 2, -5};
        int[] fb  = {-12, 0, -45, -6, -6, -8, -20, -3, 0, -12, 0, -5, 0, -12, -6, -45, -45, -45, -45, 0, 3, -6, 0, -8, 3, -10, 3};
        int[] dm  = {-12, 2, -45, -8, -2, -4, -15, 3, 2, -8, 2, 0, 3, -8, -8, -45, -45, -45, -45, 0, -6, 0, -4, -3, -6, -6, 3};
        int[] cm  = {-2, -6, -45, -2, 2, 0, -8, 4, 3, -12, -8, -6, -6, -2, -2, -45, -45, -45, -45, 0, -4, -6, -2, -2, -2, -10, 3};
        int[] am  = {3, -20, -45, 3, 4, 3, -3, 3, 0, -15, -20, -15, -18, 0, 2, -45, -45, -45, -45, 0, -2, -12, 2, -2, 0, -14, -4};
        int[] wg  = {2, -22, -45, 4, 2, 3, -4, -2, -3, -15, -25, -15, -20, -6, 0, -45, -45, -45, -45, 0, 5, -12, 2, -4, 5, -12, -2};
        int[] fw  = {4, -25, -45, 0, 2, -2, 4, -6, -10, -2, -25, -10, -22, -10, -8, -45, -45, -45, -45, 0, 0, 0, -4, 2, 0, -2, -6};
        int[] src;
        switch (pos) {
            case 0: src = gk; break;
            case 1: src = cb; break;
            case 2: case 3: src = fb; break;
            case 4: src = dm; break;
            case 5: src = cm; break;
            case 8: src = am; break;
            case 6: case 7: case 9: case 10: src = wg; break;
            default: src = fw; break;
        }
        System.arraycopy(src, 0, w, 0, 27);
        return w;
    }

    static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    /** Label singkat untuk daftar pilih klub. */
    public static String clubLabel(int league, int club) {
        League lg = LEAGUES[league];
        int p = lg.power[club];
        String stars = p >= 83 ? "★★★★★" : p >= 79 ? "★★★★" : p >= 75 ? "★★★" : p >= 71 ? "★★" : "★";
        return String.format(Locale.US, "%s  ·  %s", lg.clubs[club], stars);
    }
}
