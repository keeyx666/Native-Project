package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * KeeyX legacy editor's additional_skill_id contract.
 *
 * These are PES skill IDs (1..74), not parameters[] indexes and not TXT crosswalk numbers.
 * Only explicitly mapped IDs become match-engine skills; unknown/reserved IDs remain visible
 * in the save/UI but never receive a guessed gameplay effect.
 */
final class AdditionalSkillIds {
    static final int SLOT_COUNT = 5;
    static final int MIN_ID = 1;
    static final int MAX_ID = 74;

    private static final String[] NAMES = {
            "", "Double Touch", "Elastico", "Putaran Marseille", "Sombrero", "Geser Tumit",
            "Cut Behind & Turn", "Scotch Move", "Tap Trick", "Putaran Zidane", "Sole Control",
            "Momentum Dribbling", "Acceleration Burst", "Magnetic Feet", "AMAZON", "Sundulan",
            "Bullet Header", "Tendangan Melengkung Jarak Jauh", "Blitz Curler",
            "Kontrol Tendangan Chip", "Tembakan Knuckle", "Tembakan Menukik",
            "Tembakan Menaik", "Tembakan Jarak Jauh", "Low Screamer", "INDUS",
            "Tembakan Kilat", "Acrobatic Finishing", "Trik Tumit", "Tendangan Langsung",
            "Penyelesaian Fenomenal", "Willpower", "Umpan Satu Sentuhan", "Umpan Terobosan",
            "Weighted Pass", "Umpan Silang Presisi", "Umpan Crossing Menukik", "Outside Curl",
            "Rabona", "No Look Pass", "Umpan Pengubah Permainan", "Umpan Visioner",
            "Umpan Fenomenal", "MEKONG", "Umpan Lambung Rendah", "Tendangan Rendah Kiper",
            "GK High Punt", "Long Throw", "Lemparan Jauh Kiper", "Spesialis Penalti",
            "GK Penalty Saver", "THAMES", "NILE", "Kiper Mengatur Pertahanan",
            "Raungan Kiper", "Diving", "Menandai Lawan", "Pressing", "Interception",
            "Blocking", "Aerial Superiority", "Tekel Menyapu", "Tekel Jangkauan Jauh",
            "Tackle Kuat", "Fortress", "Penyapuan Akrobatik", "Benteng Udara", "Shadow Hunt",
            "CONGO", "Kapten", "Attack Trigger", "Super Sub", "Semangat Bertarung",
            "Attacking Surge", "Steamroller"
    };

    private static final Map<Integer, String> GAMEPLAY_KEYS;
    private static final Set<Integer> RESERVED;

    static {
        LinkedHashMap<Integer, String> keys = new LinkedHashMap<>();
        keys.put(1, "doubleTouch");
        keys.put(2, "flipFlap");
        keys.put(3, "marseilleTurn");
        keys.put(4, "sombrero");
        keys.put(6, "cutBehindTurn");
        keys.put(7, "scotchMove");
        keys.put(10, "soleControl");
        keys.put(11, "momentumDribbling");
        keys.put(12, "accelerationBurst");
        keys.put(13, "magneticFeet");
        keys.put(15, "headingSkill");
        keys.put(16, "bulletHeader");
        keys.put(17, "longRangeCurler");
        keys.put(18, "blitzCurler");
        keys.put(19, "chipShotControl");
        keys.put(20, "knuckleShot");
        keys.put(21, "dippingShot");
        keys.put(22, "risingShots");
        keys.put(23, "longRangeShooting");
        keys.put(24, "lowScreamer");
        keys.put(27, "acrobaticFinishing");
        keys.put(28, "hellTrick");
        keys.put(29, "firstTimeShot");
        keys.put(30, "phenomenalFinishing");
        keys.put(32, "oneTouchPass");
        keys.put(33, "throughPassing");
        keys.put(34, "weightedPass");
        keys.put(35, "pinpointCrossing");
        keys.put(36, "edgedCrossing");
        keys.put(37, "outsideCurler");
        keys.put(38, "rabona");
        keys.put(39, "noLookPass");
        keys.put(41, "visionaryPass");
        keys.put(42, "phenomenalPassing");
        keys.put(44, "lowLoftedPass");
        keys.put(45, "gkLowPunt");
        keys.put(46, "gkHighPunt");
        keys.put(47, "longThrow");
        keys.put(48, "gkLongThrow");
        keys.put(49, "penaltySpecialist");
        keys.put(50, "gkPenaltySaver");
        keys.put(54, "gkSpiritRoar");
        keys.put(56, "manMarking");
        keys.put(58, "interception");
        keys.put(59, "blocker");
        keys.put(60, "aerialSuperiority");
        keys.put(61, "slidingTackle");
        keys.put(62, "longReachTackle");
        keys.put(64, "fortress");
        keys.put(65, "acrobaticClear");
        keys.put(66, "aerialForte");
        keys.put(67, "shadowHunt");
        keys.put(69, "captaincy");
        keys.put(70, "attackTrigger");
        keys.put(71, "superSub");
        keys.put(72, "fightingSpirit");
        GAMEPLAY_KEYS = Collections.unmodifiableMap(keys);

        LinkedHashSet<Integer> reserved = new LinkedHashSet<>();
        Collections.addAll(reserved, 14, 25, 43, 51, 52, 68);
        RESERVED = Collections.unmodifiableSet(reserved);
    }

    private AdditionalSkillIds() { }

    /** Returns at most five non-zero, unique IDs in stored order; does not mutate the save. */
    static List<Integer> read(JSONObject player) {
        if (player == null) return Collections.emptyList();
        JSONArray values = player.optJSONArray("additional_skill_id");
        if (values == null) return Collections.emptyList();
        LinkedHashSet<Integer> result = new LinkedHashSet<>();
        for (int i = 0; i < values.length() && result.size() < SLOT_COUNT; i++) {
            Object raw = values.opt(i);
            int id = parseId(raw);
            if (id >= MIN_ID && id <= MAX_ID) result.add(id);
        }
        return new ArrayList<>(result);
    }

    /** Merge native skill keys and mapped additional IDs without changing the source JSON. */
    static List<String> gameplaySkills(JSONObject player) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        if (player == null) return new ArrayList<>();
        JSONArray nativeSkills = player.optJSONArray("_skills");
        if (nativeSkills == null) nativeSkills = player.optJSONArray("skills");
        for (int i = 0; nativeSkills != null && i < nativeSkills.length(); i++) {
            String key = GameData.canonicalSkill(nativeSkills.optString(i, ""));
            if (key != null && GameData.SKILL_NAMES.containsKey(key)) result.add(key);
        }
        for (Integer id : read(player)) {
            String key = gameplayKey(id);
            if (key != null && GameData.SKILL_NAMES.containsKey(key)) result.add(key);
        }
        return new ArrayList<>(result);
    }

    static String gameplayKey(int id) {
        String key = GAMEPLAY_KEYS.get(id);
        return key == null ? null : GameData.canonicalSkill(key);
    }

    static boolean hasGameplayMapping(int id) {
        String key = gameplayKey(id);
        return key != null && GameData.SKILL_NAMES.containsKey(key);
    }

    static int unmappedCount(JSONObject player) {
        int count = 0;
        for (Integer id : read(player)) if (!hasGameplayMapping(id)) count++;
        return count;
    }

    static boolean isSelectable(int id) {
        return id >= MIN_ID && id <= MAX_ID && !RESERVED.contains(id);
    }

    static String displayName(int id) {
        if (RESERVED.contains(id)) return "Skill cadangan (ID " + id + ")";
        if (id >= MIN_ID && id <= MAX_ID && NAMES[id] != null && !NAMES[id].isEmpty())
            return NAMES[id];
        return "ID " + id + " (di luar kamus)";
    }

    static JSONArray toJson(List<Integer> ids) {
        JSONArray result = new JSONArray();
        if (ids != null) for (Integer id : ids) if (id != null) result.put(id);
        return result;
    }

    private static int parseId(Object raw) {
        if (raw instanceof Number) return ((Number) raw).intValue();
        if (raw instanceof String) {
            try { return Integer.parseInt(((String) raw).trim()); }
            catch (NumberFormatException ignored) { return -1; }
        }
        return -1;
    }
}
