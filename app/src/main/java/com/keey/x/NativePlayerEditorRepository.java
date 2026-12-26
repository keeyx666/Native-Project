package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Native player editor data layer. Indexes and bounds here are taken from the
 * existing KeeyX editor implementation (index.html), not inferred from labels.
 *
 * This class edits the JSON payload in gameplayers.rows[*][2]. It intentionally
 * does not calculate the game's overall rating or invent hidden skill mappings.
 */
public final class NativePlayerEditorRepository {
    public static final int PARAM_POSITION = 0;
    public static final int PARAM_PLAY_STYLE_ATTACK = 61;
    public static final int PARAM_PLAY_STYLE_DEFENCE = 62;
    public static final int PARAM_DOMINANT_FOOT = 43;
    public static final int PARAM_HEIGHT_CM = 47;
    public static final int PARAM_WEIGHT_KG = 48;
    public static final int PARAM_ATTRIBUTE_FIRST = 14;
    public static final int PARAM_ATTRIBUTE_LAST = 40;
    public static final int PARAM_FORM = 33;
    public static final int PARAM_ATTRIBUTE_MIN = 0;
    public static final int PARAM_ATTRIBUTE_MAX = 120;
    public static final int PARAM_POSITION_FIT_FIRST = 1;
    public static final int PARAM_POSITION_FIT_LAST = 13;
    public static final int POSITION_FIT_MAX = 2;

    private static final int JSON_COLUMN = 2;
    private final SaveFileCodec.SaveDocument document;
    private final JSONArray rows;
    private final PlayerEditorAccessPolicy.Mode mode;

    /** Backward-compatible offline editor constructor. Competitive callers must pass COMPETITIVE explicitly. */
    public NativePlayerEditorRepository(SaveFileCodec.SaveDocument document) throws JSONException {
        this(document, PlayerEditorAccessPolicy.Mode.OFFLINE);
    }

    public NativePlayerEditorRepository(SaveFileCodec.SaveDocument document, PlayerEditorAccessPolicy.Mode mode)
            throws JSONException {
        if (document == null) throw new IllegalArgumentException("SaveDocument kosong");
        if (mode == null) throw new IllegalArgumentException("Mode permainan tidak tersedia");
        PlayerEditorAccessPolicy.requireEditable(mode);
        this.mode = mode;
        this.document = document;
        JSONObject tables = document.getData().optJSONObject("tables");
        JSONObject table = tables == null ? null : tables.optJSONObject("gameplayers");
        this.rows = table == null ? null : table.optJSONArray("rows");
        if (rows == null) throw new JSONException("Tabel gameplayers tidak ditemukan");
    }

    public int size() { return rows.length(); }

    public JSONObject getPlayer(String card) throws JSONException {
        int index = findRow(card);
        return index < 0 ? null : readPlayer(index);
    }

    public JSONObject getPlayerByGameplayerId(long id, long serial) throws JSONException {
        for (int i=0; i<rows.length(); i++) {
            JSONObject p = readPlayer(i);
            JSONObject gid = p.optJSONObject("gameplayer_id");
            if (gid != null && gid.optLong("id", Long.MIN_VALUE) == id
                    && gid.optLong("serial", Long.MIN_VALUE) == serial) return copy(p);
        }
        return null;
    }

    /** Set an editor attribute and its career-plan baseline, as KeeyX setFit does. */
    public void setAttribute(String card, int parameterIndex, int value) throws JSONException {
        if (!isEditableAttribute(parameterIndex))
            throw new IllegalArgumentException("Indeks bukan atribut editor yang didukung");
        validateParameterValue(parameterIndex, value);
        JSONObject p = readRequired(card);
        setParameterAndBaseline(p, parameterIndex, value);
        write(card, p);
    }

    /** Set all supplied attributes atomically; invalid input changes nothing. */
    public void setAttributes(String card, int[] indexes, int[] values) throws JSONException {
        if (indexes == null || values == null || indexes.length != values.length)
            throw new IllegalArgumentException("Daftar indeks dan nilai tidak cocok");
        for (int i=0; i<indexes.length; i++) {
            if (!isEditableAttribute(indexes[i]))
                throw new IllegalArgumentException("Indeks atribut tidak didukung: " + indexes[i]);
            validateParameterValue(indexes[i], values[i]);
        }
        JSONObject p = readRequired(card);
        for (int i=0; i<indexes.length; i++) setParameterAndBaseline(p, indexes[i], values[i]);
        write(card, p);
    }

    /** Exact behavior of Core.boostAbilities: indexes 14..40 except 33. */
    public int boostAbilities(String card, int target, boolean includeBaseline)
            throws JSONException {
        requireRange(target, PARAM_ATTRIBUTE_MIN, PARAM_ATTRIBUTE_MAX, "Target boost");
        JSONObject p = readRequired(card);
        JSONArray parameters = requiredArray(p, "parameters");
        JSONArray baseline = p.optJSONArray("_careerplan_base_parameters");
        int changed = 0;
        for (int i=14; i<=40; i++) {
            if (i == PARAM_FORM || i >= parameters.length()) continue;
            int current = parameters.optInt(i, 0);
            if (!includeBaseline && current == 40) continue;
            if (current < target) {
                parameters.put(i, target);
                if (baseline != null && i < baseline.length()) baseline.put(i, target);
                changed++;
            }
        }
        if (changed > 0) write(card, p);
        return changed;
    }

    public void setPosition(String card, int positionId) throws JSONException {
        requireRange(positionId, 0, 12, "Posisi");
        JSONObject player = readRequired(card);
        setParameterAndBaseline(player, PARAM_POSITION, positionId);
        write(card, player);
    }

    /** Position proficiency: 0=not proficient, 1=partial, 2=full. */
    public void setPositionFit(String card, int parameterIndex, int fit) throws JSONException {
        if (parameterIndex < PARAM_POSITION_FIT_FIRST || parameterIndex > PARAM_POSITION_FIT_LAST)
            throw new IllegalArgumentException("Indeks kecakapan posisi tidak valid");
        requireRange(fit, 0, POSITION_FIT_MAX, "Kecakapan posisi");
        JSONObject p = readRequired(card);
        setParameterAndBaseline(p, parameterIndex, fit);
        write(card, p);
    }

    public void setPlayStyle(String card, int attackingId, int defensiveId) throws JSONException {
        requireRange(attackingId, 0, 255, "Gaya menyerang");
        requireRange(defensiveId, 0, 255, "Gaya bertahan");
        JSONObject p = readRequired(card);
        JSONArray playStyle = p.optJSONArray("play_style");
        if (playStyle == null) playStyle = new JSONArray();
        while (playStyle.length() < 2) playStyle.put(0);
        playStyle.put(0, attackingId);
        playStyle.put(1, defensiveId);
        p.put("play_style", playStyle);
        setParameterAndBaseline(p, PARAM_PLAY_STYLE_ATTACK, attackingId);
        setParameterAndBaseline(p, PARAM_PLAY_STYLE_DEFENCE, defensiveId);
        write(card, p);
    }

    public void setPhysicalProfile(String card, int heightCm, int weightKg, int dominantFoot)
            throws JSONException {
        requireRange(heightCm, 100, 230, "Tinggi");
        requireRange(weightKg, 40, 150, "Berat");
        requireRange(dominantFoot, 0, 1, "Kaki dominan");
        JSONObject p = readRequired(card);
        setParameterAndBaseline(p, PARAM_HEIGHT_CM, heightCm);
        setParameterAndBaseline(p, PARAM_WEIGHT_KG, weightKg);
        setParameterAndBaseline(p, PARAM_DOMINANT_FOOT, dominantFoot);
        write(card, p);
    }

    public void setSkills(String card, List<String> skillIds) throws JSONException {
        if (skillIds == null) throw new IllegalArgumentException("Daftar skill kosong");
        Set<String> unique = new LinkedHashSet<>();
        for (String id : skillIds) {
            if (id == null || id.trim().length() == 0)
                throw new IllegalArgumentException("ID skill kosong");
            unique.add(GameData.canonicalSkill(id));
        }
        JSONArray skills = new JSONArray();
        for (String id : unique) skills.put(id);
        JSONObject p = readRequired(card);
        p.put("_skills", skills);
        write(card, p);
    }

    /** Read the separate five-slot PES additional_skill_id list without conflating it with _skills. */
    public JSONArray getAdditionalSkills(String card) throws JSONException {
        return AdditionalSkillIds.toJson(AdditionalSkillIds.read(readRequired(card)));
    }

    /**
     * Update the five PES additional skill slots atomically.
     * IDs are validated against the legacy KeeyX editor dictionary; reserved IDs and
     * duplicates are rejected, while unsupported-but-valid IDs remain storable.
     */
    public void setAdditionalSkills(String card, List<Integer> skillIds) throws JSONException {
        if (skillIds == null) throw new IllegalArgumentException("Daftar additional skill kosong");
        if (skillIds.size() > AdditionalSkillIds.SLOT_COUNT)
            throw new IllegalArgumentException("Maksimal lima slot additional skill");
        JSONObject player = readRequired(card);
        Set<String> nativeSkills = new LinkedHashSet<>();
        JSONArray nativeArray = player.optJSONArray("_skills");
        if (nativeArray == null) nativeArray = player.optJSONArray("skills");
        for (int i = 0; nativeArray != null && i < nativeArray.length(); i++) {
            String key = GameData.canonicalSkill(nativeArray.optString(i, ""));
            if (key != null) nativeSkills.add(key);
        }

        Set<Integer> unique = new LinkedHashSet<>();
        for (Integer id : skillIds) {
            if (id == null || id < AdditionalSkillIds.MIN_ID || id > AdditionalSkillIds.MAX_ID)
                throw new IllegalArgumentException("ID additional skill harus 1–74");
            if (!AdditionalSkillIds.isSelectable(id))
                throw new IllegalArgumentException("ID additional skill " + id + " adalah slot cadangan");
            if (!unique.add(id))
                throw new IllegalArgumentException("ID additional skill tidak boleh ganda");
            String key = AdditionalSkillIds.gameplayKey(id);
            if (key != null && nativeSkills.contains(key))
                throw new IllegalArgumentException("Skill sudah dimiliki sebagai skill bawaan: " + GameData.skillName(key));
        }
        player.put("additional_skill_id", AdditionalSkillIds.toJson(new java.util.ArrayList<>(unique)));
        write(card, player);
    }

    /** Update the display name stored in the original player JSON payload. */
    public void setName(String card, String name) throws JSONException {
        if (name == null || name.trim().isEmpty())
            throw new IllegalArgumentException("Nama pemain wajib diisi");
        if (name.trim().length() > 64)
            throw new IllegalArgumentException("Nama pemain maksimal 64 karakter");
        JSONObject player = readRequired(card);
        player.put("name", name.trim());
        write(card, player);
    }

    public void setOverall(String card, int overall) throws JSONException {
        requireRange(overall, 0, 150, "Overall");
        JSONObject p = readRequired(card);
        p.put("_overall", overall);
        write(card, p);
    }

    public void setLocked(String card, boolean locked) throws JSONException {
        JSONObject p = readRequired(card);
        p.put("is_lock", locked ? "YES" : "NO");
        write(card, p);
    }

    public void setUniformNumber(String card, int number) throws JSONException {
        requireRange(number, 0, 99, "Nomor punggung");
        JSONObject p = readRequired(card);
        p.put("uniform_number", number);
        write(card, p);
    }

    /** Save accessory asset IDs separately so older appearance records remain compatible. */
    public void setAccessories(String card, List<String> accessoryIds) throws JSONException {
        if (accessoryIds == null) throw new IllegalArgumentException("Daftar aksesori kosong");
        Set<String> unique = new LinkedHashSet<>();
        for (String id : accessoryIds) {
            if (id == null || id.trim().isEmpty() || id.trim().length() > 80
                    || !id.trim().matches("[A-Za-z0-9._-]+"))
                throw new IllegalArgumentException("ID aksesori tidak valid");
            unique.add(id.trim());
        }
        if (unique.size() > 16) throw new IllegalArgumentException("Maksimal 16 aksesori");
        JSONObject player = readRequired(card);
        JSONObject appearance = player.optJSONObject("_kx_appearance");
        if (appearance == null) appearance = new JSONObject();
        JSONArray accessories = new JSONArray();
        for (String id : unique) accessories.put(id);
        appearance.put("accessories", accessories);
        appearance.put("schema", Math.max(2, appearance.optInt("schema", 1)));
        player.put("_kx_appearance", appearance);
        write(card, player);
    }

    /** Read saved accessory IDs; returns an empty array for legacy players. */
    public JSONArray getAccessories(String card) throws JSONException {
        JSONObject appearance = getAppearance(card);
        JSONArray saved = appearance.optJSONArray("accessories");
        return saved == null ? new JSONArray() : new JSONArray(saved.toString());
    }

    /**
     * Save cosmetic appearance selections without changing gameplay attributes.
     * Values are asset IDs resolved by the renderer; this method does not invent or
     * embed proprietary jersey/boot meshes into the save.
     */
    public void setAppearance(String card, String kitId, String bootId, String hairId,
                              boolean hasTattoos, String tattooId) throws JSONException {
        validateAssetId(kitId, "Seragam");
        validateAssetId(bootId, "Sepatu");
        validateAssetId(hairId, "Rambut");
        validateAssetId(tattooId, "Tato", true);
        JSONObject player = readRequired(card);
        JSONObject appearance = player.optJSONObject("_kx_appearance");
        if (appearance == null) appearance = new JSONObject();
        appearance.put("kit", kitId.trim());
        appearance.put("kit_id", kitId.trim());
        appearance.put("boot_id", bootId.trim());
        appearance.put("hair_id", hairId.trim());
        appearance.put("has_tattoos", hasTattoos);
        appearance.put("tattoo_id", hasTattoos ? tattooId.trim() : "");
        appearance.put("schema", Math.max(2, appearance.optInt("schema", 1)));
        player.put("_kx_appearance", appearance);
        write(card, player);
    }

    /** Save the complete offline appearance profile, including sleeve/sock/motion variants. */
    public void setAppearance(String card, String kitId, String bootId, String hairId,
            boolean hasTattoos, String tattooId, String sleeveId, String socksId,
            String movementStyle) throws JSONException {
        validateAssetId(kitId, "Seragam");
        validateAssetId(bootId, "Sepatu");
        validateAssetId(hairId, "Rambut");
        validateAssetId(tattooId, "Tato", true);
        validateAssetId(sleeveId, "Model lengan");
        validateAssetId(socksId, "Model kaus kaki");
        validateAssetId(movementStyle, "Gaya gerak");
        if (!"short".equals(sleeveId) && !"long".equals(sleeveId))
            throw new IllegalArgumentException("Model lengan tidak dikenal");
        if (!"long".equals(socksId) && !"middle".equals(socksId)
                && !"short".equals(socksId) && !"noguard".equals(socksId))
            throw new IllegalArgumentException("Model kaus kaki tidak dikenal");
        if (!"natural".equals(movementStyle) && !"power".equals(movementStyle)
                && !"agile".equals(movementStyle) && !"classic".equals(movementStyle))
            throw new IllegalArgumentException("Gaya gerak tidak dikenal");

        JSONObject player = readRequired(card);
        JSONObject appearance = player.optJSONObject("_kx_appearance");
        if (appearance == null) appearance = new JSONObject();
        appearance.put("kit", kitId.trim());
        appearance.put("kit_id", kitId.trim());
        appearance.put("boots", bootId.trim());
        appearance.put("boot_id", bootId.trim());
        appearance.put("hair", hairId.trim());
        appearance.put("hair_id", hairId.trim());
        appearance.put("has_tattoos", hasTattoos);
        appearance.put("tattoo", hasTattoos ? tattooId.trim() : "none");
        appearance.put("tattoo_id", hasTattoos ? tattooId.trim() : "");
        appearance.put("sleeve", sleeveId.trim());
        appearance.put("socks", socksId.trim());
        appearance.put("socks_id", socksId.trim());
        appearance.put("movement_style", movementStyle.trim());
        appearance.put("schema", Math.max(3, appearance.optInt("schema", 1)));
        player.put("_kx_appearance", appearance);
        write(card, player);
    }

    /** Return cosmetic selections, or an empty object for an uncustomized player. */
    public JSONObject getAppearance(String card) throws JSONException {
        JSONObject player = readRequired(card);
        JSONObject appearance = player.optJSONObject("_kx_appearance");
        return appearance == null ? new JSONObject() : copy(appearance);
    }

    private static void validateAssetId(String value, String label) {
        validateAssetId(value, label, false);
    }

    private static void validateAssetId(String value, String label, boolean allowEmpty) {
        if (value == null || (!allowEmpty && value.trim().isEmpty())
                || value.trim().length() > 80
                || !value.trim().matches("[A-Za-z0-9._-]*"))
            throw new IllegalArgumentException(label + " tidak valid");
    }

    /** Save the source-verified PES18 boot model selection without replacing legacy boot color IDs. */
    public void setBootSelection(String card, Pes18BootCatalogRepository.BootModel selection)
            throws JSONException {
        if (selection == null) throw new IllegalArgumentException("Model sepatu belum dipilih");
        if (selection.bootId <= 0 || selection.bootId > 9999
                || selection.runtimeModelCode != selection.bootId
                || !("k" + String.format(java.util.Locale.US, "%04d", selection.bootId))
                        .equals(selection.runtimeModelFolder)) {
            throw new IllegalArgumentException("Mapping ID model sepatu tidak valid");
        }
        validateAssetId(selection.brand, "Merek sepatu");
        validateAssetId(selection.series, "Seri sepatu");
        validateAssetId(selection.modelName, "Model sepatu");
        validateAssetId(selection.colorway, "Colorway sepatu");

        JSONObject player = readRequired(card);
        JSONObject appearance = player.optJSONObject("_kx_appearance");
        if (appearance == null) appearance = new JSONObject();
        JSONObject saved = new JSONObject()
                .put("boot_model_id", selection.bootId)
                .put("runtime_model_code", selection.runtimeModelCode)
                .put("runtime_model_folder", selection.runtimeModelFolder)
                .put("brand", selection.brand)
                .put("series", selection.series)
                .put("model_name", selection.modelName)
                .put("colorway", selection.colorway)
                .put("material_description", selection.materialDescription)
                .put("model_path", selection.modelPath)
                .put("material_path", selection.materialPath)
                .put("edit_model_path", selection.editModelPath)
                .put("edit_material_path", selection.editMaterialPath)
                .put("thumbnail_left", selection.thumbnailLeft)
                .put("thumbnail_top", selection.thumbnailTop);
        appearance.put("boot_selection", saved);
        appearance.put("schema", Math.max(4, appearance.optInt("schema", 1)));
        player.put("_kx_appearance", appearance);
        write(card, player);
    }

    /** Read the saved source-verified boot selection; legacy saves return an empty object. */
    public JSONObject getBootSelection(String card) throws JSONException {
        JSONObject appearance = getAppearance(card);
        JSONObject saved = appearance.optJSONObject("boot_selection");
        return saved == null ? new JSONObject() : copy(saved);
    }

    /** Save the source-verified PES18 boot model selection without replacing legacy boot color IDs. */
    public void setBootSelection(String card, Pes18BootCatalogRepository.BootModel selection)
            throws JSONException {
        if (selection == null) throw new IllegalArgumentException("Model sepatu belum dipilih");
        if (selection.bootId <= 0 || selection.bootId > 9999
                || selection.runtimeModelCode != selection.bootId
                || !("k" + String.format(java.util.Locale.US, "%04d", selection.bootId))
                        .equals(selection.runtimeModelFolder)) {
            throw new IllegalArgumentException("Mapping ID model sepatu tidak valid");
        }
        validateAssetId(selection.brand, "Merek sepatu");
        validateAssetId(selection.series, "Seri sepatu");
        validateAssetId(selection.modelName, "Model sepatu");
        validateAssetId(selection.colorway, "Colorway sepatu");

        JSONObject player = readRequired(card);
        JSONObject appearance = player.optJSONObject("_kx_appearance");
        if (appearance == null) appearance = new JSONObject();
        JSONObject saved = new JSONObject()
                .put("boot_model_id", selection.bootId)
                .put("runtime_model_code", selection.runtimeModelCode)
                .put("runtime_model_folder", selection.runtimeModelFolder)
                .put("brand", selection.brand)
                .put("series", selection.series)
                .put("model_name", selection.modelName)
                .put("colorway", selection.colorway)
                .put("material_description", selection.materialDescription)
                .put("model_path", selection.modelPath)
                .put("material_path", selection.materialPath)
                .put("edit_model_path", selection.editModelPath)
                .put("edit_material_path", selection.editMaterialPath)
                .put("thumbnail_left", selection.thumbnailLeft)
                .put("thumbnail_top", selection.thumbnailTop);
        appearance.put("boot_selection", saved);
        appearance.put("schema", Math.max(4, appearance.optInt("schema", 1)));
        player.put("_kx_appearance", appearance);
        write(card, player);
    }

    /** Read the saved source-verified boot selection; legacy saves return an empty object. */
    public JSONObject getBootSelection(String card) throws JSONException {
        JSONObject appearance = getAppearance(card);
        JSONObject saved = appearance.optJSONObject("boot_selection");
        return saved == null ? new JSONObject() : copy(saved);
    }

    /** Restore the complete player JSON snapshot; caller must have captured it earlier. */
    public void restorePlayer(String card, JSONObject snapshot) throws JSONException {
        if (snapshot == null) throw new IllegalArgumentException("Snapshot kosong");
        write(card, copy(snapshot));
    }

    public JSONObject snapshotPlayer(String card) throws JSONException {
        return copy(readRequired(card));
    }

    private void validateParameterValue(int index, int value) {
        if (index == PARAM_POSITION) {
            requireRange(value, 0, 12, "Posisi");
        } else if (index >= PARAM_POSITION_FIT_FIRST && index <= PARAM_POSITION_FIT_LAST) {
            requireRange(value, 0, POSITION_FIT_MAX, "Kecakapan posisi");
        } else if (index == PARAM_DOMINANT_FOOT) {
            requireRange(value, 0, 1, "Kaki dominan");
        } else if (index == PARAM_HEIGHT_CM) {
            requireRange(value, 100, 230, "Tinggi");
        } else if (index == PARAM_WEIGHT_KG) {
            requireRange(value, 40, 150, "Berat");
        } else if (index == PARAM_PLAY_STYLE_ATTACK || index == PARAM_PLAY_STYLE_DEFENCE) {
            requireRange(value, 0, 255, "Gaya bermain");
        } else {
            requireRange(value, PARAM_ATTRIBUTE_MIN, PARAM_ATTRIBUTE_MAX, "Atribut");
        }
    }

    private boolean isEditableAttribute(int index) {
        return index == PARAM_POSITION
                || (index >= PARAM_POSITION_FIT_FIRST && index <= PARAM_POSITION_FIT_LAST)
                || (index >= PARAM_ATTRIBUTE_FIRST && index <= PARAM_ATTRIBUTE_LAST
                    && index != PARAM_FORM)
                || index == PARAM_DOMINANT_FOOT || index == PARAM_HEIGHT_CM
                || index == PARAM_WEIGHT_KG || index == PARAM_PLAY_STYLE_ATTACK
                || index == PARAM_PLAY_STYLE_DEFENCE;
    }

    private void setParameterAndBaseline(JSONObject player, int index, int value)
            throws JSONException {
        JSONArray params = requiredArray(player, "parameters");
        if (index < 0 || index >= params.length())
            throw new JSONException("Parameter #" + index + " tidak tersedia");
        params.put(index, value);
        JSONArray base = player.optJSONArray("_careerplan_base_parameters");
        if (base != null && index < base.length()) base.put(index, value);
    }

    private JSONObject readRequired(String card) throws JSONException {
        int index = findRow(card);
        if (index < 0) throw new JSONException("Pemain tidak ditemukan: " + card);
        return readPlayer(index);
    }

    private JSONObject readPlayer(int index) throws JSONException {
        JSONArray row = rows.getJSONArray(index);
        if (row.length() <= JSON_COLUMN) throw new JSONException("Baris pemain tidak lengkap");
        Object raw = row.get(JSON_COLUMN);
        return raw instanceof JSONObject ? copy((JSONObject) raw)
                : new JSONObject(String.valueOf(raw));
    }

    private int findRow(String card) throws JSONException {
        if (card == null) return -1;
        for (int i=0; i<rows.length(); i++) {
            JSONArray row = rows.getJSONArray(i);
            if (card.equals(String.valueOf(row.opt(0)))) return i;
        }
        return -1;
    }

    private void write(String card, JSONObject player) throws JSONException {
        int index = findRow(card);
        if (index < 0) throw new JSONException("Pemain tidak ditemukan: " + card);
        rows.getJSONArray(index).put(JSON_COLUMN, player.toString());
        SaveIntegrity.mark(document, SaveIntegrity.PLAYER);
    }

    private static JSONArray requiredArray(JSONObject object, String key) throws JSONException {
        JSONArray array = object.optJSONArray(key);
        if (array == null) throw new JSONException("Array " + key + " tidak tersedia");
        return array;
    }

    private static JSONObject copy(JSONObject object) throws JSONException {
        return new JSONObject(object.toString());
    }

    private static void requireRange(int value, int min, int max, String label) {
        if (value < min || value > max)
            throw new IllegalArgumentException(label + " harus " + min + "–" + max);
    }
}
