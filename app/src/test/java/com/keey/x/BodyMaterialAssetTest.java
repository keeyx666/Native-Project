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
        BodyMaterialCatalog catalog;
        try {
            catalog = BodyMaterialCatalog.fromInputStream(input);
        } finally {
            input.close();
        }
        assertEquals(BodyMaterialCatalog.SUPPORTED_SCHEMA_VERSION, catalog.getSchemaVersion());
        assertEquals(3, catalog.size());
        BodyMaterialAsset arm = catalog.get("arm_mat");
        assertEquals("pes3DDF_Skin_Occ", arm.getTechnique());
        assertTrue(arm.isRoleUnresolved("Base_Tex_SRGB"));
        assertTrue(arm.hasUvChannel("UV0"));
        assertFalse(arm.hasUvChannel("UV1"));
        BodyMaterialAsset face = catalog.get("facial_skin_montage");
        assertTrue(face.hasUvChannel("UV0"));
        assertTrue(face.hasUvChannel("UV1"));
    }


    @Test public void catalogRejectsUnsupportedSchemaVersion() throws Exception {
        try {
            BodyMaterialCatalog.fromJson(new JSONObject(
                    "{\"schemaVersion\":2,\"materials\":[{\"assetId\":\"x\","
                    + "\"uvChannels\":[\"UV0\"],\"textureRoles\":{}}]}"));
            fail("unsupported schema version must be rejected");
        } catch (JSONException expected) { }
    }

    @Test public void catalogRejectsDuplicateMaterialIds() throws Exception {
        String record = "{\"assetId\":\"same\",\"uvChannels\":[\"UV0\"],\"textureRoles\":{}}";
        try {
            BodyMaterialCatalog.fromJson(new JSONObject(
                    "{\"schemaVersion\":1,\"materials\":[" + record + "," + record + "]}"));
            fail("duplicate material IDs must be rejected");
        } catch (JSONException expected) { }
    }

    @Test public void catalogLookupAndCollectionAreStable() throws Exception {
        BodyMaterialCatalog catalog = BodyMaterialCatalog.fromJson(new JSONObject(
                "{\"schemaVersion\":1,\"materials\":[{\"assetId\":\"one\","
                + "\"uvChannels\":[\"UV0\"],\"textureRoles\":{}}]}"));
        assertNotNull(catalog.get("one"));
        assertNull(catalog.get("missing"));
        try {
            catalog.getMaterials().clear();
            fail("catalog map must be immutable");
        } catch (UnsupportedOperationException expected) { }
    }


    @Test public void streamLoaderRejectsMalformedJson() throws Exception {
        java.io.ByteArrayInputStream input = new java.io.ByteArrayInputStream(
                "{not-json".getBytes("UTF-8"));
        try {
            BodyMaterialCatalog.fromInputStream(input);
            fail("malformed JSON must be rejected");
        } catch (JSONException expected) { }
    }

    @Test public void streamLoaderRejectsNullInput() throws Exception {
        try {
            BodyMaterialCatalog.fromInputStream(null);
            fail("null input must be rejected");
        } catch (JSONException expected) { }
    }

    private static void assertInvalid(String json) throws Exception {
        try {
            BodyMaterialAsset.fromJson(new JSONObject(json));
            fail("invalid material metadata should be rejected");
        } catch (JSONException expected) { }
    }
}
