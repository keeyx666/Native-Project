package com.keey.x;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class BodyMaterialAssetTest {
    @Test public void parsesSkinOccWithoutInventingBaseTexture() throws Exception {
        BodyMaterialAsset asset = BodyMaterialAsset.fromJson(new JSONObject(
                "{\"assetId\":\"arm_mat\",\"shader\":\"pes_3ddf_skin_occ\","
                + "\"technique\":\"pes3DDF_Skin_Occ\",\"uvChannels\":[\"UV0\"],"
                + "\"textureRoles\":{\"NormalMap_Tex_NRM\":\"arm_nrm.tga\","
                + "\"SpecularMap_Tex_LIN\":\"arm_srm.tga\","
                + "\"Translucent_Tex_LIN\":\"arm_trm.tga\",\"Base_Tex_SRGB\":\"\"},"
                + "\"unresolvedRoles\":[\"Base_Tex_SRGB\"]}"));
        assertEquals("arm_mat", asset.getAssetId());
        assertTrue(asset.hasUvChannel("UV0"));
        assertFalse(asset.hasUvChannel("UV1"));
        assertTrue(asset.isRoleUnresolved("Base_Tex_SRGB"));
        assertEquals("", asset.getTextureRoles().get("Base_Tex_SRGB"));
    }

    @Test public void preservesUv0AndUv1AsSeparateAttributes() throws Exception {
        BodyMaterialAsset asset = BodyMaterialAsset.fromJson(new JSONObject(
                "{\"assetId\":\"uniform_shirt\",\"uvChannels\":[\"UV0\",\"UV1\"],"
                + "\"textureRoles\":{},\"unresolvedRoles\":[]}"));
        assertTrue(asset.hasUvChannel("UV0"));
        assertTrue(asset.hasUvChannel("UV1"));
        assertEquals(2, asset.getUvChannels().size());
    }

    @Test public void rejectsUnknownOrDuplicateUvChannels() throws Exception {
        assertInvalid("{\"assetId\":\"bad\",\"uvChannels\":[\"UV4\"],\"textureRoles\":{}}");
        assertInvalid("{\"assetId\":\"bad\",\"uvChannels\":[\"UV0\",\"UV0\"],\"textureRoles\":{}}");
    }

    @Test public void rejectsRoleMarkedBothResolvedAndUnresolved() throws Exception {
        assertInvalid("{\"assetId\":\"bad\",\"uvChannels\":[\"UV0\"],"
                + "\"textureRoles\":{\"Base_Tex_SRGB\":\"skin.png\"},"
                + "\"unresolvedRoles\":[\"Base_Tex_SRGB\"]}");
    }

    @Test public void metadataCollectionsAreImmutable() throws Exception {
        BodyMaterialAsset asset = BodyMaterialAsset.fromJson(new JSONObject(
                "{\"assetId\":\"eye\",\"uvChannels\":[\"UV0\",\"UV1\"],\"textureRoles\":{}}"));
        try {
            asset.getUvChannels().add("UV2");
            fail("UV channels must be immutable");
        } catch (UnsupportedOperationException expected) { }
        try {
            asset.getTextureRoles().put("Base_Tex_SRGB", "guess.png");
            fail("texture roles must be immutable");
        } catch (UnsupportedOperationException expected) { }
    }

    @Test public void loadsProvenanceTrackedBodyV11Fixture() throws Exception {
        java.io.InputStream input = getClass().getClassLoader()
                .getResourceAsStream("body-v11/material-fixture.json");
        assertNotNull("fixture resource must be on the test classpath", input);
        String json;
        try (java.util.Scanner scanner = new java.util.Scanner(input, "UTF-8").useDelimiter("\\A")) {
            json = scanner.hasNext() ? scanner.next() : "";
        }
        JSONObject root = new JSONObject(json);
        assertEquals(1, root.getInt("schemaVersion"));
        org.json.JSONArray materials = root.getJSONArray("materials");
        assertEquals(3, materials.length());
        BodyMaterialAsset arm = BodyMaterialAsset.fromJson(materials.getJSONObject(0));
        assertEquals("pes3DDF_Skin_Occ", arm.getTechnique());
        assertTrue(arm.isRoleUnresolved("Base_Tex_SRGB"));
        assertTrue(arm.hasUvChannel("UV0"));
        assertFalse(arm.hasUvChannel("UV1"));
        BodyMaterialAsset face = BodyMaterialAsset.fromJson(materials.getJSONObject(1));
        assertTrue(face.hasUvChannel("UV0"));
        assertTrue(face.hasUvChannel("UV1"));
    }

    private static void assertInvalid(String json) throws Exception {
        try {
            BodyMaterialAsset.fromJson(new JSONObject(json));
            fail("invalid material metadata should be rejected");
        } catch (JSONException expected) { }
    }
}
