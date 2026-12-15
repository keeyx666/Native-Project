package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;

/**
 * Separate world-data cache. It is deliberately not wired to the active career save.
 * Records are keyed by provider + stable provider player ID; names are never used as IDs.
 */
public final class WorldPlayerDatabase {
    private static final int MAX_OVR = 150;
    private static final int MAX_ATTRIBUTE = 150;
    private final JSONObject root;

    public WorldPlayerDatabase() {
        root = new JSONObject();
        try { root.put("schema", 1).put("players", new JSONObject()).put("history", new JSONArray()); }
        catch (JSONException impossible) { throw new IllegalStateException(impossible); }
    }

    public WorldPlayerDatabase(String serialized) throws JSONException {
        if (serialized == null || serialized.trim().isEmpty()) throw new JSONException("Database dunia kosong");
        root = new JSONObject(serialized);
        if (root.optInt("schema", -1) != 1 || root.optJSONObject("players") == null
                || root.optJSONArray("history") == null) throw new JSONException("Skema database dunia tidak didukung");
    }

    /** Upsert one provider-sourced player snapshot, preserving an auditable rating history. */
    public synchronized void upsert(JSONObject incoming) throws JSONException {
        if (incoming == null) throw new IllegalArgumentException("Data pemain kosong");
        String provider = required(incoming, "provider");
        String playerId = required(incoming, "provider_player_id");
        String key = provider + ":" + playerId;
        int overall = incoming.getInt("overall");
        if (overall < 0 || overall > MAX_OVR) throw new JSONException("OVR di luar batas");
        JSONObject attrs = incoming.optJSONObject("attributes");
        if (attrs == null) throw new JSONException("Atribut pemain tidak tersedia");
        Iterator<String> names = attrs.keys();
        while (names.hasNext()) {
            String name = names.next();
            int value = attrs.getInt(name);
            if (value < 0 || value > MAX_ATTRIBUTE) throw new JSONException("Atribut di luar batas: " + name);
        }
        String observedAt = required(incoming, "observed_at");
        JSONObject players = root.getJSONObject("players");
        JSONObject previous = players.optJSONObject(key);
        if (previous != null && !previous.optString("observed_at").equals(observedAt)) {
            root.getJSONArray("history").put(new JSONObject()
                    .put("key", key)
                    .put("observed_at", previous.optString("observed_at"))
                    .put("overall", previous.optInt("overall"))
                    .put("attributes", previous.optJSONObject("attributes") == null
                            ? new JSONObject() : new JSONObject(previous.getJSONObject("attributes").toString())));
        }
        JSONObject clean = new JSONObject(incoming.toString());
        clean.put("provider", provider).put("provider_player_id", playerId);
        players.put(key, clean);
    }

    public synchronized JSONObject get(String provider, String providerPlayerId) throws JSONException {
        String key = requiredValue(provider, "provider") + ":" + requiredValue(providerPlayerId, "provider player ID");
        JSONObject record = root.getJSONObject("players").optJSONObject(key);
        return record == null ? null : new JSONObject(record.toString());
    }

    /** Roll back one player to a stored historical rating snapshot; identity stays unchanged. */
    public synchronized boolean rollback(String provider, String providerPlayerId, int historyIndex) throws JSONException {
        String key = requiredValue(provider, "provider") + ":" + requiredValue(providerPlayerId, "provider player ID");
        JSONArray history = root.getJSONArray("history");
        if (historyIndex < 0 || historyIndex >= history.length()) return false;
        JSONObject snapshot = history.getJSONObject(historyIndex);
        if (!key.equals(snapshot.optString("key"))) return false;
        JSONObject current = root.getJSONObject("players").optJSONObject(key);
        if (current == null) return false;
        current.put("overall", snapshot.getInt("overall"));
        current.put("attributes", new JSONObject(snapshot.getJSONObject("attributes").toString()));
        current.put("observed_at", snapshot.getString("observed_at"));
        return true;
    }

    public synchronized String exportJson() { return root.toString(); }
    public synchronized int size() { return root.optJSONObject("players").length(); }

    private static String required(JSONObject object, String field) throws JSONException {
        return requiredValue(object.optString(field, null), field);
    }
    private static String requiredValue(String value, String label) throws JSONException {
        if (value == null || value.trim().isEmpty() || "null".equalsIgnoreCase(value.trim()))
            throw new JSONException("Identitas/sumber " + label + " wajib diisi");
        return value.trim();
    }
}
