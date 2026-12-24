package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Immutable match-time snapshot of KeeyX player data.
 * Skill IDs and play-style IDs are read from the KeeyX save vocabulary;
 * no PES labels or duplicate rating system are introduced.
 */
final class MatchPlayerProfile {
    static final int FIRST_ATTRIBUTE = 14;
    static final int LAST_ATTRIBUTE = 40;
    static final int ATTRIBUTE_COUNT = LAST_ATTRIBUTE - FIRST_ATTRIBUTE + 1;

    static final MatchPlayerProfile EMPTY = new MatchPlayerProfile(
            new int[ATTRIBUTE_COUNT], Collections.<String>emptySet(), 0, 0, 0, -1, -1, -1, 0, 0, 0);

    private final int[] attributes;
    private final Set<String> skills;
    final int attackStyle;
    final int defenceStyle;
    /** Cosmetic-only movement animation preset: 0 natural, 1 powerful, 2 agile, 3 classic. */
    final int movementStyle;
    /** Appearance overrides: -1 means keep the team's GLB default. */
    final int hairStyle;
    final int sleeveStyle;
    final int socksStyle;
    /** ARGB colors; zero means keep the base GLB material. */
    final int kitPrimaryColor;
    final int kitSecondaryColor;
    final int bootColor;

    private MatchPlayerProfile(int[] attributes, Set<String> skills,
            int attackStyle, int defenceStyle, int movementStyle,
            int hairStyle, int sleeveStyle, int socksStyle,
            int kitPrimaryColor, int kitSecondaryColor, int bootColor) {
        this.attributes = attributes.clone();
        this.skills = Collections.unmodifiableSet(new LinkedHashSet<>(skills));
        this.attackStyle = validAttackStyle(attackStyle) ? attackStyle : 0;
        this.defenceStyle = validDefenceStyle(defenceStyle) ? defenceStyle : 0;
        this.movementStyle = clamp(movementStyle, 0, 3);
        this.hairStyle = hairStyle >= 0 && hairStyle <= 2 ? hairStyle : -1;
        this.sleeveStyle = sleeveStyle >= 0 && sleeveStyle <= 1 ? sleeveStyle : -1;
        this.socksStyle = socksStyle >= 0 && socksStyle <= 3 ? socksStyle : -1;
        this.kitPrimaryColor = kitPrimaryColor;
        this.kitSecondaryColor = kitSecondaryColor;
        this.bootColor = bootColor;
    }

    static MatchPlayerProfile fromPlayerData(JSONObject player) {
        if (player == null) return EMPTY;
        int[] attributes = new int[ATTRIBUTE_COUNT];
        JSONArray parameters = player.optJSONArray("parameters");
        if (parameters != null) {
            for (int index = FIRST_ATTRIBUTE; index <= LAST_ATTRIBUTE; index++) {
                if (index == 33) continue; // Form is a condition indicator, not a 0..99 ability.
                attributes[index - FIRST_ATTRIBUTE] = clamp(parameters.optInt(index, 0), 0, 99);
            }
        }

        LinkedHashSet<String> skills = new LinkedHashSet<>();
        JSONArray skillArray = player.optJSONArray("_skills");
        if (skillArray == null) skillArray = player.optJSONArray("skills");
        for (int i = 0; skillArray != null && i < skillArray.length(); i++) {
            String key = GameData.canonicalSkill(skillArray.optString(i, ""));
            if (GameData.SKILL_NAMES.containsKey(key)) skills.add(key);
        }
        // PES additional_skill_id is a separate five-slot numeric field. Convert only
        // IDs with an explicit KeeyX gameplay mapping; never infer an ID by array order.
        skills.addAll(AdditionalSkillIds.gameplaySkills(player));

        JSONArray styles = player.optJSONArray("play_style");
        int attack = styles == null ? -1 : styles.optInt(0, -1);
        int defence = styles == null ? -1 : styles.optInt(1, -1);
        if (attack < 0 && parameters != null) attack = parameters.optInt(61, 0);
        if (defence < 0 && parameters != null) defence = parameters.optInt(62, 0);
        JSONObject appearance = player.optJSONObject("_kx_appearance");
        int movement = appearance == null ? 0 : movementStyleId(appearance.opt("movement_style"));
        String kit = appearance == null ? "" : appearance.optString("kit",
                appearance.optString("kit_id", ""));
        String boots = appearance == null ? "" : appearance.optString("boots",
                appearance.optString("boot_id", ""));
        String hair = appearance == null ? "" : appearance.optString("hair",
                appearance.optString("hair_id", ""));
        String sleeve = appearance == null ? "" : appearance.optString("sleeve", "");
        String socks = appearance == null ? "" : appearance.optString("socks",
                appearance.optString("socks_id", ""));
        return new MatchPlayerProfile(attributes, skills, attack, defence, movement,
                hairStyleId(hair), sleeveStyleId(sleeve), socksStyleId(socks),
                kitPrimaryColor(kit), kitSecondaryColor(kit), bootColor(boots));
    }

    static MatchPlayerProfile fromWire(JSONObject wire) {
        if (wire == null) return EMPTY;
        JSONArray values = wire.optJSONArray("attributes");
        int[] attributes = new int[ATTRIBUTE_COUNT];
        for (int i = 0; values != null && i < Math.min(values.length(), ATTRIBUTE_COUNT); i++) {
            attributes[i] = clamp(values.optInt(i, 0), 0, 99);
        }
        LinkedHashSet<String> skills = new LinkedHashSet<>();
        JSONArray skillArray = wire.optJSONArray("skills");
        for (int i = 0; skillArray != null && i < skillArray.length(); i++) {
            String key = GameData.canonicalSkill(skillArray.optString(i, ""));
            if (GameData.SKILL_NAMES.containsKey(key)) skills.add(key);
        }
        return new MatchPlayerProfile(attributes, skills,
                wire.optInt("attack_style", 0), wire.optInt("defence_style", 0),
                wire.optInt("movement_style", 0), wire.optInt("hair_style", -1),
                wire.optInt("sleeve_style", -1), wire.optInt("socks_style", -1),
                wire.optInt("kit_primary_color", 0), wire.optInt("kit_secondary_color", 0),
                wire.optInt("boot_color", 0));
    }

    boolean isValidWire(JSONObject wire) {
        if (wire == null) return true; // Older/test fixtures without an optional profile remain neutral.
        JSONArray values = wire.optJSONArray("attributes");
        JSONArray skillArray = wire.optJSONArray("skills");
        if (values == null || values.length() != ATTRIBUTE_COUNT
                || skillArray == null || skillArray.length() > GameData.SKILL_NAMES.size()) return false;
        for (int i = 0; i < values.length(); i++) {
            int value = values.optInt(i, -1);
            if (value < 0 || value > 99) return false;
        }
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < skillArray.length(); i++) {
            String raw = skillArray.optString(i, "");
            String key = GameData.canonicalSkill(raw);
            if (raw.isEmpty() || !raw.equals(key) || !GameData.SKILL_NAMES.containsKey(key)
                    || !seen.add(key)) return false;
        }
        int hairStyle = wire.optInt("hair_style", -1);
        int sleeveStyle = wire.optInt("sleeve_style", -1);
        int socksStyle = wire.optInt("socks_style", -1);
        return validAttackStyle(wire.optInt("attack_style", -1))
                && validDefenceStyle(wire.optInt("defence_style", -1))
                && (hairStyle == -1 || (hairStyle >= 0 && hairStyle <= 2))
                && (sleeveStyle == -1 || (sleeveStyle >= 0 && sleeveStyle <= 1))
                && (socksStyle == -1 || (socksStyle >= 0 && socksStyle <= 3));
    }

    JSONObject toWire() throws JSONException {
        JSONArray values = new JSONArray();
        for (int value : attributes) values.put(value);
        JSONArray skillArray = new JSONArray();
        // Use GameData's stable insertion order for deterministic peer payloads.
        for (String key : GameData.SKILL_NAMES.keySet()) {
            if (skills.contains(key)) skillArray.put(key);
        }
        return new JSONObject().put("attributes", values).put("skills", skillArray)
                .put("attack_style", attackStyle).put("defence_style", defenceStyle)
                .put("movement_style", movementStyle).put("hair_style", hairStyle)
                .put("sleeve_style", sleeveStyle).put("socks_style", socksStyle)
                .put("kit_primary_color", kitPrimaryColor)
                .put("kit_secondary_color", kitSecondaryColor).put("boot_color", bootColor);
    }

    int attribute(int parameterIndex, int fallback) {
        if (parameterIndex < FIRST_ATTRIBUTE || parameterIndex > LAST_ATTRIBUTE
                || parameterIndex == 33) return fallback;
        int value = attributes[parameterIndex - FIRST_ATTRIBUTE];
        return value <= 0 ? fallback : value;
    }

    boolean hasSkill(String key) {
        return key != null && skills.contains(GameData.canonicalSkill(key));
    }

    int skillCount() { return skills.size(); }

    private static boolean validAttackStyle(int id) {
        return id == 0 || GameData.PLAY_STYLE_ATTACK.containsKey(id);
    }

    private static boolean validDefenceStyle(int id) {
        return id == 0 || GameData.PLAY_STYLE_DEFENCE.containsKey(id);
    }

    private static int hairStyleId(String value) {
        if (value == null) return -1;
        switch (value.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "default": return 0;
            case "short": return 1;
            case "curly": return 2;
            default: return -1;
        }
    }

    private static int sleeveStyleId(String value) {
        if (value == null) return -1;
        if ("short".equalsIgnoreCase(value.trim())) return 0;
        if ("long".equalsIgnoreCase(value.trim())) return 1;
        return -1;
    }

    private static int socksStyleId(String value) {
        if (value == null) return -1;
        switch (value.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "middle": return 0;
            case "long": return 1;
            case "short": return 2;
            case "noguard": return 3;
            default: return -1;
        }
    }

    private static int kitPrimaryColor(String value) {
        if (value == null) return 0;
        switch (value.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "home_red": return 0xFFC9273B;
            case "away_white": return 0xFFF0F2F5;
            case "goalkeeper": return 0xFF169A58;
            default: return 0;
        }
    }

    private static int kitSecondaryColor(String value) {
        if (value == null) return 0;
        switch (value.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "home_red": return 0xFFF6F6F6;
            case "away_white": return 0xFF243044;
            case "goalkeeper": return 0xFF20242C;
            default: return 0;
        }
    }

    private static int bootColor(String value) {
        if (value == null) return 0;
        switch (value.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "classic_black": return 0xFF171A20;
            case "white": return 0xFFF7F7F7;
            case "red": return 0xFFDA2639;
            case "blue": return 0xFF2358C8;
            case "gold": return 0xFFB58A2D;
            default: return 0;
        }
    }

    private static int movementStyleId(Object value) {
        if (value instanceof Number) return clamp(((Number) value).intValue(), 0, 3);
        String raw = value == null ? "natural" : String.valueOf(value).trim().toLowerCase(java.util.Locale.ROOT);
        switch (raw) {
            case "power": case "powerful": case "powerful_stride": return 1;
            case "agile": case "quick": return 2;
            case "classic": case "traditional": return 3;
            default: return 0;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
