package com.keey.x;

import android.content.Context;
import android.content.res.AssetManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Reads the hash-audited PES18 footwear identity catalog for Player Editor/data-layer use. */
public final class Pes18BootCatalogRepository {
    public static final String ASSET_PATH = "asset-packs/pes18-boots-brand-model-catalog-v1.json";
    private static final int MAX_CATALOG_BYTES = 1024 * 1024;

    public static final class BootModel {
        public final int bootId;
        public final int runtimeModelCode;
        public final String brand;
        public final String series;
        public final String modelName;
        public final String colorway;
        public final String materialDescription;
        public final String runtimeModelFolder;
        public final String modelPath;
        public final String materialPath;
        public final String editModelPath;
        public final String editMaterialPath;
        public final String thumbnailLeft;
        public final String thumbnailTop;
        public final List<String> texturePaths;
        public final List<String> editTexturePaths;

        private BootModel(JSONObject row) throws JSONException {
            bootId = row.getInt("boot_id");
            runtimeModelCode = row.getInt("runtime_model_code");
            brand = required(row, "brand");
            series = required(row, "series");
            modelName = required(row, "model_name");
            colorway = required(row, "colorway");
            materialDescription = required(row, "material_description");
            runtimeModelFolder = required(row, "runtime_model_folder");
            modelPath = required(row, "model_path");
            materialPath = required(row, "material_path");
            editModelPath = required(row, "edit_model_path");
            editMaterialPath = required(row, "edit_material_path");
            thumbnailLeft = required(row, "thumbnail_left");
            thumbnailTop = required(row, "thumbnail_top");
            texturePaths = immutableStrings(row.getJSONArray("texture_paths"));
            editTexturePaths = immutableStrings(row.getJSONArray("edit_texture_paths"));
            validate();
        }

        private void validate() throws JSONException {
            String expectedFolder = "k" + String.format(Locale.US, "%04d", bootId);
            String expectedRoot = "common/character0/model/character/boots/" + expectedFolder + "/";
            String spikeRoot = "common/render/thumbnail/spike/" + expectedFolder;
            if (bootId <= 0 || bootId > 9999 || runtimeModelCode != bootId
                    || !expectedFolder.equals(runtimeModelFolder)) {
                throw new JSONException("Invalid PES18 boot model ID/folder mapping: " + bootId);
            }
            if (!modelPath.equals(expectedRoot + "boots.model")
                    || !materialPath.equals(expectedRoot + "boots.mtl")
                    || !editModelPath.equals(expectedRoot + "boots_edit.model")
                    || !editMaterialPath.equals(expectedRoot + "boots_edit.mtl")) {
                throw new JSONException("Invalid PES18 boot asset paths for " + expectedFolder);
            }
            if (!thumbnailLeft.equals(spikeRoot + "_l.dds")
                    || !thumbnailTop.equals(spikeRoot + "_t.dds")) {
                throw new JSONException("Invalid PES18 boot thumbnail paths for " + expectedFolder);
            }
            if (texturePaths.size() != 3 || editTexturePaths.size() != 6) {
                throw new JSONException("Unexpected PES18 boot texture count for " + expectedFolder);
            }
            for (String path : texturePaths) {
                if (!path.startsWith(expectedRoot) || !path.endsWith(".dds")) {
                    throw new JSONException("Invalid runtime boot texture path: " + path);
                }
            }
            for (String path : editTexturePaths) {
                if (!path.startsWith(expectedRoot) || !path.endsWith(".dds")) {
                    throw new JSONException("Invalid edit boot texture path: " + path);
                }
            }
        }
    }

    private final List<BootModel> models;
    private final Map<Integer, BootModel> byId;

    private Pes18BootCatalogRepository(List<BootModel> items) {
        models = Collections.unmodifiableList(new ArrayList<>(items));
        Map<Integer, BootModel> index = new LinkedHashMap<>();
        for (BootModel item : items) index.put(item.bootId, item);
        byId = Collections.unmodifiableMap(index);
    }

    public static Pes18BootCatalogRepository load(Context context) throws IOException, JSONException {
        if (context == null) throw new IllegalArgumentException("Context tidak tersedia");
        return load(context.getAssets());
    }

    public static Pes18BootCatalogRepository load(AssetManager assets) throws IOException, JSONException {
        if (assets == null) throw new IllegalArgumentException("AssetManager tidak tersedia");
        try (InputStream input = assets.open(ASSET_PATH);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > MAX_CATALOG_BYTES) {
                    throw new IOException("Katalog sepatu PES18 melebihi batas 1 MiB");
                }
                output.write(buffer, 0, count);
            }
            return parse(new String(output.toByteArray(), StandardCharsets.UTF_8));
        }
    }

    static Pes18BootCatalogRepository parse(String json) throws JSONException {
        if (json == null || json.trim().isEmpty()) throw new JSONException("Katalog sepatu PES18 kosong");
        JSONObject root = new JSONObject(json);
        if (!"keeyx-pes18-boots-brand-model-catalog-v1".equals(root.optString("format"))) {
            throw new JSONException("Format katalog sepatu PES18 tidak dikenal");
        }
        JSONArray rows = root.getJSONArray("products");
        if (rows.length() <= 0 || rows.length() > 512) {
            throw new JSONException("Jumlah model sepatu PES18 di luar batas");
        }
        List<BootModel> models = new ArrayList<>();
        Set<Integer> seen = new LinkedHashSet<>();
        for (int i = 0; i < rows.length(); i++) {
            BootModel item = new BootModel(rows.getJSONObject(i));
            if (!seen.add(item.bootId)) throw new JSONException("ID model sepatu duplikat: " + item.bootId);
            models.add(item);
        }
        return new Pes18BootCatalogRepository(models);
    }

    public List<BootModel> getAllModels() { return models; }

    public BootModel findById(int bootId) { return byId.get(bootId); }

    public List<String> getBrands() {
        Set<String> values = new LinkedHashSet<>();
        for (BootModel model : models) values.add(model.brand);
        return Collections.unmodifiableList(new ArrayList<>(values));
    }

    public List<String> getSeries(String brand) {
        Set<String> values = new LinkedHashSet<>();
        for (BootModel model : models) {
            if (same(model.brand, brand)) values.add(model.series);
        }
        return Collections.unmodifiableList(new ArrayList<>(values));
    }

    public List<BootModel> getModels(String brand, String series) {
        List<BootModel> values = new ArrayList<>();
        for (BootModel model : models) {
            if (same(model.brand, brand) && same(model.series, series)) values.add(model);
        }
        return Collections.unmodifiableList(values);
    }

    public List<String> getColorways(String brand, String series, String modelName) {
        Set<String> values = new LinkedHashSet<>();
        for (BootModel model : models) {
            if (same(model.brand, brand) && same(model.series, series)
                    && same(model.modelName, modelName)) values.add(model.colorway);
        }
        return Collections.unmodifiableList(new ArrayList<>(values));
    }

    private static boolean same(String first, String second) {
        return first != null && second != null && first.equalsIgnoreCase(second.trim());
    }

    private static String required(JSONObject object, String key) throws JSONException {
        String value = object.optString(key, "").trim();
        if (value.isEmpty()) throw new JSONException("Field katalog sepatu kosong: " + key);
        return value;
    }

    private static List<String> immutableStrings(JSONArray array) throws JSONException {
        List<String> values = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            String value = array.getString(i).trim();
            if (value.isEmpty()) throw new JSONException("Path aset sepatu kosong");
            values.add(value);
        }
        return Collections.unmodifiableList(values);
    }
}
