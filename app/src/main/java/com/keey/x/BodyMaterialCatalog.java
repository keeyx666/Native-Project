package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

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

    /**
     * Loads normalized catalog JSON from a caller-owned stream.
     * The stream is not closed by this method; callers such as AssetManager
     * integrations should close it with try-with-resources.
     */
    public static BodyMaterialCatalog fromInputStream(InputStream input)
            throws JSONException, IOException {
        if (input == null) throw new JSONException("catalog input stream is required");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (count > 0) output.write(buffer, 0, count);
        }
        return fromJson(new JSONObject(new String(output.toByteArray(), "UTF-8")));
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
