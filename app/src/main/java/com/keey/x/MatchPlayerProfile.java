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
            new int[ATTRIBUTE_COUNT], Collections.<String>emptySet(), 0, 0, 0);

    private final int[] attributes;
    private final Set<String> skills;
    final int attackStyle;
    final int defenceStyle;
    /** Cosmetic-only movement animation preset: 0 natural, 1 powerful, 2 agile, 3 classic. */
    final int movementStyle;

    private MatchPlayerProfile(int[] attributes, Set<String> skills,
            int attackStyle, int defenceStyle, int movementStyle) {
        this.attributes = attributes.clone();
        this.skills = Collections.unmodifiableSet(new LinkedHashSet<>(skills));
        this.attackStyle = validAttackStyle(attackStyle) ? attackStyle : 0;
        this.defenceStyle = validDefenceStyle(defenceStyle) ? defenceStyle : 0;
        this.movementStyle = clamp(movementStyle, 0, 3);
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
        return new MatchPlayerProfile(attributes, skills, attack, defence, movement);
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
                wire.optInt("attack_style", 0), wire.optInt("defence_style", 0), 0);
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
        return validAttackStyle(wire.optInt("attack_style", -1))
                && validDefenceStyle(wire.optInt("defence_style", -1));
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
                .put("attack_style", attackStyle).put("defence_style", defenceStyle);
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
