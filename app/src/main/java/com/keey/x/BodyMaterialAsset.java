package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Iterator;
import java.util.Set;

/**
 * Neutral, source-faithful Body v11 material metadata.
 *
 * This class does not interpret PES shader equations or infer sampler-to-UV
 * assignments. It only preserves decoded FMDL role names and per-mesh UV
 * availability for a later, evidence-backed renderer.
 */
public final class BodyMaterialAsset {
    private final String assetId;
    private final String shader;
    private final String technique;
    private final Set<String> uvChannels;
    private final Map<String, String> textureRoles;
    private final Set<String> unresolvedRoles;

    private BodyMaterialAsset(String assetId, String shader, String technique,
                              Set<String> uvChannels, Map<String, String> textureRoles,
                              Set<String> unresolvedRoles) {
        this.assetId = assetId;
        this.shader = shader;
        this.technique = technique;
        this.uvChannels = Collections.unmodifiableSet(new LinkedHashSet<>(uvChannels));
        this.textureRoles = Collections.unmodifiableMap(new LinkedHashMap<>(textureRoles));
        this.unresolvedRoles = Collections.unmodifiableSet(new LinkedHashSet<>(unresolvedRoles));
    }

    /** Parses the normalized metadata contract; it is not a binary FMDL decoder. */
    public static BodyMaterialAsset fromJson(JSONObject source) throws JSONException {
        if (source == null) throw new JSONException("material metadata is required");
        String assetId = required(source, "assetId");
        String shader = optional(source, "shader");
        String technique = optional(source, "technique");

        JSONArray uv = source.optJSONArray("uvChannels");
        if (uv == null) throw new JSONException("uvChannels array is required");
        Set<String> uvChannels = new LinkedHashSet<>();
        for (int i = 0; i < uv.length(); i++) {
            String channel = uv.optString(i, "").trim();
            if (!("UV0".equals(channel) || "UV1".equals(channel)
                    || "UV2".equals(channel) || "UV3".equals(channel))) {
                throw new JSONException("unsupported UV channel: " + channel);
            }
            if (!uvChannels.add(channel)) throw new JSONException("duplicate UV channel: " + channel);
        }
        if (uvChannels.isEmpty()) throw new JSONException("at least one UV channel is required");

        JSONObject roles = source.optJSONObject("textureRoles");
        if (roles == null) throw new JSONException("textureRoles object is required");
        Map<String, String> textureRoles = new LinkedHashMap<>();
        Iterator<String> roleKeys = roles.keys();
        while (roleKeys.hasNext()) {
            String key = roleKeys.next();
            if (key == null || key.trim().isEmpty()) throw new JSONException("empty texture role");
            Object value = roles.opt(key);
            if (!(value instanceof String)) throw new JSONException("texture role must map to a string: " + key);
            textureRoles.put(key, ((String) value).trim());
        }

        JSONArray unresolved = source.optJSONArray("unresolvedRoles");
        Set<String> unresolvedRoles = new LinkedHashSet<>();
        if (unresolved != null) {
            for (int i = 0; i < unresolved.length(); i++) {
                String role = unresolved.optString(i, "").trim();
                if (role.isEmpty()) throw new JSONException("empty unresolved role");
                unresolvedRoles.add(role);
            }
        }
        // A role cannot simultaneously claim a resolved asset and be unresolved.
        for (String role : unresolvedRoles) {
            if (textureRoles.containsKey(role) && !textureRoles.get(role).isEmpty()) {
                throw new JSONException("role is both resolved and unresolved: " + role);
            }
        }
        return new BodyMaterialAsset(assetId, shader, technique, uvChannels,
                textureRoles, unresolvedRoles);
    }

    private static String required(JSONObject source, String key) throws JSONException {
        String value = optional(source, key);
        if (value.isEmpty()) throw new JSONException(key + " is required");
        return value;
    }

    private static String optional(JSONObject source, String key) {
        return source.optString(key, "").trim();
    }

    public String getAssetId() { return assetId; }
    public String getShader() { return shader; }
    public String getTechnique() { return technique; }
    public Set<String> getUvChannels() { return uvChannels; }
    public Map<String, String> getTextureRoles() { return textureRoles; }
    public Set<String> getUnresolvedRoles() { return unresolvedRoles; }
    public boolean hasUvChannel(String channel) { return uvChannels.contains(channel); }
    public boolean isRoleUnresolved(String role) { return unresolvedRoles.contains(role); }
}
