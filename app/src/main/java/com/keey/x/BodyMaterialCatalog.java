package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Versioned loader for normalized Body v11 material metadata.
 *
 * This is deliberately not a binary FMDL/FTEX decoder and does not resolve
 * texture paths or infer shader/sampler semantics.
 */
public final class BodyMaterialCatalog {
    public static final int SUPPORTED_SCHEMA_VERSION = 1;

    private final Map<String, BodyMaterialAsset> materials;

    private BodyMaterialCatalog(Map<String, BodyMaterialAsset> materials) {
        this.materials = Collections.unmodifiableMap(new LinkedHashMap<>(materials));
    }

    public static BodyMaterialCatalog fromJson(JSONObject root) throws JSONException {
        if (root == null) throw new JSONException("catalog metadata is required");
        int version = root.optInt("schemaVersion", -1);
        if (version != SUPPORTED_SCHEMA_VERSION) {
            throw new JSONException("unsupported material catalog schemaVersion: " + version);
        }

        JSONArray records = root.optJSONArray("materials");
        if (records == null || records.length() == 0) {
            throw new JSONException("materials must be a non-empty array");
        }

        Map<String, BodyMaterialAsset> parsed = new LinkedHashMap<>();
        for (int i = 0; i < records.length(); i++) {
            JSONObject record = records.optJSONObject(i);
            if (record == null) throw new JSONException("material record must be an object at index " + i);
            BodyMaterialAsset material = BodyMaterialAsset.fromJson(record);
            String assetId = material.getAssetId();
            if (parsed.containsKey(assetId)) {
                throw new JSONException("duplicate material assetId: " + assetId);
            }
            parsed.put(assetId, material);
        }
        return new BodyMaterialCatalog(parsed);
    }

    public int getSchemaVersion() {
        return SUPPORTED_SCHEMA_VERSION;
    }

    public int size() {
        return materials.size();
    }

    public BodyMaterialAsset get(String assetId) {
        return materials.get(assetId);
    }

    public Map<String, BodyMaterialAsset> getMaterials() {
        return materials;
    }
}
