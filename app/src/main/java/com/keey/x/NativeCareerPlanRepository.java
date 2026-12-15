package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Access to careerplan rows without guessing the meaning of their numeric keys.
 * Observed row layout: [owner_key, item_id, category, value, timestamp].
 */
public final class NativeCareerPlanRepository {
    private static final int OWNER_COLUMN = 0;
    private static final int ITEM_COLUMN = 1;
    private static final int CATEGORY_COLUMN = 2;
    private static final int VALUE_COLUMN = 3;
    private static final int TIMESTAMP_COLUMN = 4;

    private final SaveFileCodec.SaveDocument document;
    private final JSONArray rows;

    public NativeCareerPlanRepository(SaveFileCodec.SaveDocument document)
            throws JSONException {
        if (document == null) throw new IllegalArgumentException("SaveDocument kosong");
        this.document = document;
        JSONObject tables = document.getData().optJSONObject("tables");
        JSONObject table = tables == null ? null : tables.optJSONObject("careerplan");
        this.rows = table == null ? null : table.optJSONArray("rows");
        if (rows == null) throw new JSONException("Tabel careerplan tidak ditemukan");
    }

    public int size() { return rows.length(); }

    public JSONArray findByOwnerKey(long ownerKey) throws JSONException {
        JSONArray result = new JSONArray();
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = checkedRow(i);
            if (row.optLong(OWNER_COLUMN, Long.MIN_VALUE) == ownerKey)
                result.put(new JSONArray(row.toString()));
        }
        return result;
    }

    public JSONArray findByOwnerAndCategory(long ownerKey, String category)
            throws JSONException {
        if (category == null) throw new IllegalArgumentException("Kategori kosong");
        JSONArray result = new JSONArray();
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = checkedRow(i);
            if (row.optLong(OWNER_COLUMN, Long.MIN_VALUE) == ownerKey
                    && category.equals(row.optString(CATEGORY_COLUMN, "")))
                result.put(new JSONArray(row.toString()));
        }
        return result;
    }

    /** Update the value of an exact owner/item/category tuple; never inserts implicitly. */
    public boolean updateValue(long ownerKey, long itemId, String category, int value)
            throws JSONException {
        if (category == null || category.length() == 0)
            throw new IllegalArgumentException("Kategori kosong");
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = checkedRow(i);
            if (row.optLong(OWNER_COLUMN, Long.MIN_VALUE) == ownerKey
                    && row.optLong(ITEM_COLUMN, Long.MIN_VALUE) == itemId
                    && category.equals(row.optString(CATEGORY_COLUMN, ""))) {
                row.put(VALUE_COLUMN, value);
                SaveIntegrity.mark(document, SaveIntegrity.PLAYER);
                return true;
            }
        }
        return false;
    }

    /** Add a row only when the exact tuple does not already exist. */
    public void add(long ownerKey, long itemId, String category, int value, String timestamp)
            throws JSONException {
        if (category == null || category.length() == 0)
            throw new IllegalArgumentException("Kategori kosong");
        if (timestamp == null) throw new IllegalArgumentException("Timestamp kosong");
        if (contains(ownerKey, itemId, category))
            throw new JSONException("Career plan tuple sudah ada");
        JSONArray row = new JSONArray();
        row.put(ownerKey).put(itemId).put(category).put(value).put(timestamp);
        rows.put(row);
        SaveIntegrity.mark(document, SaveIntegrity.PLAYER);
    }

    public int removeByOwnerAndCategory(long ownerKey, String category) throws JSONException {
        if (category == null) throw new IllegalArgumentException("Kategori kosong");
        int removed = 0;
        for (int i = rows.length() - 1; i >= 0; i--) {
            JSONArray row = checkedRow(i);
            if (row.optLong(OWNER_COLUMN, Long.MIN_VALUE) == ownerKey
                    && category.equals(row.optString(CATEGORY_COLUMN, ""))) {
                rows.remove(i);
                removed++;
            }
        }
        if (removed > 0) SaveIntegrity.mark(document, SaveIntegrity.PLAYER);
        return removed;
    }

    private boolean contains(long ownerKey, long itemId, String category)
            throws JSONException {
        for (int i = 0; i < rows.length(); i++) {
            JSONArray row = checkedRow(i);
            if (row.optLong(OWNER_COLUMN, Long.MIN_VALUE) == ownerKey
                    && row.optLong(ITEM_COLUMN, Long.MIN_VALUE) == itemId
                    && category.equals(row.optString(CATEGORY_COLUMN, ""))) return true;
        }
        return false;
    }

    private JSONArray checkedRow(int index) throws JSONException {
        JSONArray row = rows.optJSONArray(index);
        if (row == null || row.length() <= TIMESTAMP_COLUMN)
            throw new JSONException("Baris careerplan tidak valid: " + index);
        return row;
    }
}
