package com.keey.x;

import static org.junit.Assert.*;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

public class NativePlayerEditorRepositoryTest {
    private SaveFileCodec.SaveDocument fixture() throws Exception {
        JSONArray params = new JSONArray();
        for (int i = 0; i < 64; i++) params.put(i == 0 ? 2 : 50);
        JSONObject player = new JSONObject()
                .put("name", "Pemain Uji")
                .put("_overall", 75)
                .put("uniform_number", 10)
                .put("parameters", params)
                .put("_careerplan_base_parameters", new JSONArray(params.toString()))
                .put("gameplayer_id", new JSONObject().put("id", 123).put("serial", 7));
        JSONArray cols = new JSONArray().put("card").put("serial").put("json").put("source").put("acquired_at");
        JSONArray row = new JSONArray().put("card-test").put(7).put(player.toString()).put("test").put(1);
        JSONObject table = new JSONObject().put("cols", cols).put("rows", new JSONArray().put(row));
        JSONObject data = new JSONObject().put("format", "73ml-save").put("schema", 6)
                .put("summary", new JSONObject().put("club", "Test Club"))
                .put("tables", new JSONObject().put("gameplayers", table));
        return SaveFileCodec.read(new ByteArrayInputStream(data.toString().getBytes(StandardCharsets.UTF_8)));
    }

    @Test public void editsPlayerProfileAndAttributesInActiveSave() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativePlayerEditorRepository repo = new NativePlayerEditorRepository(doc);
        repo.setName("card-test", "Nama Baru");
        repo.setOverall("card-test", 88);
        repo.setUniformNumber("card-test", 9);
        repo.setPosition("card-test", 4);
        repo.setPhysicalProfile("card-test", 182, 78, 0);
        repo.setAttributes("card-test", new int[]{14, 15, 16}, new int[]{90, 91, 92});
        repo.setLocked("card-test", true);
        JSONObject result = repo.getPlayer("card-test");
        assertEquals("Nama Baru", result.getString("name"));
        assertEquals(88, result.getInt("_overall"));
        assertEquals(9, result.getInt("uniform_number"));
        assertEquals(4, result.getJSONArray("parameters").getInt(0));
        assertEquals(90, result.getJSONArray("parameters").getInt(14));
        assertEquals(90, result.getJSONArray("_careerplan_base_parameters").getInt(14));
        assertEquals(182, result.getJSONArray("parameters").getInt(47));
        assertEquals("YES", result.getString("is_lock"));
        assertTrue(doc.getTotalRows() == 1);
    }

    @Test public void appearanceCosmeticsPersistWithoutChangingGameplayStats() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativePlayerEditorRepository repo = new NativePlayerEditorRepository(doc);
        repo.setAppearance("card-test", "kit_liverpool_home", "boot_black_01",
                "hair_short_02", true, "tattoo_sleeve_01");
        JSONObject player = repo.getPlayer("card-test");
        JSONObject appearance = repo.getAppearance("card-test");
        assertEquals("kit_liverpool_home", appearance.getString("kit_id"));
        assertEquals("boot_black_01", appearance.getString("boot_id"));
        assertTrue(appearance.getBoolean("has_tattoos"));
        assertEquals(50, player.getJSONArray("parameters").getInt(14));
        repo.setAppearance("card-test", "kit_plain", "boot_default", "hair_default", false, "");
        assertFalse(repo.getAppearance("card-test").getBoolean("has_tattoos"));
    }

    @Test public void sourceVerifiedBootSelectionPersistsWithoutReplacingLegacyBootPreset() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativePlayerEditorRepository editor = new NativePlayerEditorRepository(doc);
        Pes18BootCatalogRepository catalog = Pes18BootCatalogRepository.parse("{\n  \"format\":\"keeyx-pes18-boots-brand-model-catalog-v1\",\n  \"products\":[\n    {\"boot_id\":2011,\"brand\":\"Nike\",\"series\":\"Magista\",\"model_name\":\"Magista Obra II\",\"colorway\":\"Laser Orange\",\"material_description\":\"Flyknit\",\"runtime_model_code\":2011,\"runtime_model_folder\":\"k2011\",\"model_path\":\"common/character0/model/character/boots/k2011/boots.model\",\"material_path\":\"common/character0/model/character/boots/k2011/boots.mtl\",\"edit_model_path\":\"common/character0/model/character/boots/k2011/boots_edit.model\",\"edit_material_path\":\"common/character0/model/character/boots/k2011/boots_edit.mtl\",\"texture_paths\":[\"common/character0/model/character/boots/k2011/k2011_c.dds\",\"common/character0/model/character/boots/k2011/k2011_n.dds\",\"common/character0/model/character/boots/k2011/k2011_sr.dds\"],\"edit_texture_paths\":[\"common/character0/model/character/boots/k2011/ek2011_c.dds\",\"common/character0/model/character/boots/k2011/ek2011_n.dds\",\"common/character0/model/character/boots/k2011/ek2011_sr.dds\",\"common/character0/model/character/boots/k2011/ek2011i_c.dds\",\"common/character0/model/character/boots/k2011/ek2011i_n.dds\",\"common/character0/model/character/boots/k2011/ek2011i_sr.dds\"],\"thumbnail_left\":\"common/render/thumbnail/spike/k2011_l.dds\",\"thumbnail_top\":\"common/render/thumbnail/spike/k2011_t.dds\"},\n    {\"boot_id\":5011,\"brand\":\"Mizuno\",\"series\":\"Morelia\",\"model_name\":\"MORELIA NEO II\",\"colorway\":\"Blueprint / White / Safety Yellow\",\"material_description\":\"Kangaroo Leather\",\"runtime_model_code\":5011,\"runtime_model_folder\":\"k5011\",\"model_path\":\"common/character0/model/character/boots/k5011/boots.model\",\"material_path\":\"common/character0/model/character/boots/k5011/boots.mtl\",\"edit_model_path\":\"common/character0/model/character/boots/k5011/boots_edit.model\",\"edit_material_path\":\"common/character0/model/character/boots/k5011/boots_edit.mtl\",\"texture_paths\":[\"common/character0/model/character/boots/k5011/k5011_c.dds\",\"common/character0/model/character/boots/k5011/k5011_n.dds\",\"common/character0/model/character/boots/k5011/k5011_sr.dds\"],\"edit_texture_paths\":[\"common/character0/model/character/boots/k5011/ek5011_c.dds\",\"common/character0/model/character/boots/k5011/ek5011_n.dds\",\"common/character0/model/character/boots/k5011/ek5011_sr.dds\",\"common/character0/model/character/boots/k5011/ek5011i_c.dds\",\"common/character0/model/character/boots/k5011/ek5011i_n.dds\",\"common/character0/model/character/boots/k5011/ek5011i_sr.dds\"],\"thumbnail_left\":\"common/render/thumbnail/spike/k5011_l.dds\",\"thumbnail_top\":\"common/render/thumbnail/spike/k5011_t.dds\"}\n  ]\n}");
        Pes18BootCatalogRepository.BootModel model = catalog.findById(2011);
        assertNotNull(model);
        editor.setAppearance("card-test", "kit_blue_home", "classic_black",
                "hair_default", false, "none");
        editor.setBootSelection("card-test", model);

        JSONObject appearance = editor.getAppearance("card-test");
        JSONObject selection = editor.getBootSelection("card-test");
        assertEquals("classic_black", appearance.getString("boot_id"));
        assertEquals(2011, selection.getInt("boot_model_id"));
        assertEquals("Nike", selection.getString("brand"));
        assertEquals("Magista", selection.getString("series"));
        assertEquals("Magista Obra II", selection.getString("model_name"));
        assertEquals("Laser Orange", selection.getString("colorway"));
        assertEquals("k2011", selection.getString("runtime_model_folder"));
        assertEquals(4, appearance.getInt("schema"));

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        SaveFileCodec.write(doc, output);
        SaveFileCodec.SaveDocument reopened = SaveFileCodec.read(
                new ByteArrayInputStream(output.toByteArray()));
        JSONObject restored = new NativePlayerEditorRepository(reopened).getBootSelection("card-test");
        assertEquals(2011, restored.getInt("boot_model_id"));
        assertEquals("Magista", restored.getString("series"));
    }

    @Test public void invalidBatchAttributeDoesNotPartiallyModifyPlayer() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativePlayerEditorRepository repo = new NativePlayerEditorRepository(doc);
        try {
            repo.setAttributes("card-test", new int[]{14, 15}, new int[]{99, 121});
            fail("Invalid attribute should be rejected");
        } catch (IllegalArgumentException expected) {
            assertEquals(50, repo.getPlayer("card-test").getJSONArray("parameters").getInt(14));
            assertEquals(50, repo.getPlayer("card-test").getJSONArray("parameters").getInt(15));
        }
    }

    @Test public void editedPlayerSurvivesXsaveExportAndReopen() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        new NativePlayerEditorRepository(doc).setName("card-test", "Persisten");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        SaveFileCodec.write(doc, output, "phase80-test-password".toCharArray());
        SaveFileCodec.SaveDocument reopened = SaveFileCodec.read(
                new ByteArrayInputStream(output.toByteArray()), "phase80-test-password".toCharArray());
        JSONObject rowPlayer = new JSONObject(reopened.getTables().getJSONObject("gameplayers")
                .getJSONArray("rows").getJSONArray(0).getString(2));
        assertEquals("Persisten", rowPlayer.getString("name"));
    }

    @Test public void competitiveModeRejectsEditorBeforeAnyMutation() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        try {
            new NativePlayerEditorRepository(doc, PlayerEditorAccessPolicy.Mode.COMPETITIVE);
            fail("Competitive mode must reject player editor");
        } catch (SecurityException expected) {
            assertEquals("Pemain Uji", new NativePlayerEditorRepository(doc).getPlayer("card-test").getString("name"));
        }
    }

    @Test public void offlineEditMarksSaveIneligibleForCompetitiveValidation() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        new NativePlayerEditorRepository(doc, PlayerEditorAccessPolicy.Mode.OFFLINE).setName("card-test", "Offline Custom");
        JSONObject integrity = doc.getData().getJSONObject("keeyx_integrity");
        assertTrue(integrity.getBoolean("player_editor_used"));
        assertFalse(integrity.getBoolean("competitive_eligible"));
        assertEquals("PLAYER_EDITOR_MODIFIED", integrity.getString("reason"));
    }

    @Test public void appearanceMetadataAndPlayerStatsSurviveStrictXsaveRoundTrip() throws Exception {
        SaveFileCodec.SaveDocument source = fixture();
        NativePlayerEditorRepository editor = new NativePlayerEditorRepository(source);
        editor.setAppearance("card-test", "kit_blue_home", "boot_white_02",
                "hair_short_03", true, "tattoo_arm_02");
        editor.setAccessories("card-test", java.util.Arrays.asList("captain_band", "wrist_tape"));
        JSONObject before = editor.getPlayer("card-test");
        int originalSpeed = before.getJSONArray("parameters").getInt(14);

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        SaveFileCodec.write(source, output);
        SaveFileCodec.SaveDocument reopened = SaveFileCodec.read(
                new ByteArrayInputStream(output.toByteArray()));
        NativePlayerEditorRepository restored = new NativePlayerEditorRepository(reopened);
        JSONObject appearance = restored.getAppearance("card-test");
        assertEquals("kit_blue_home", appearance.getString("kit"));
        assertEquals("kit_blue_home", appearance.getString("kit_id"));
        assertEquals("boot_white_02", appearance.getString("boot_id"));
        assertEquals("hair_short_03", appearance.getString("hair_id"));
        assertTrue(appearance.getBoolean("has_tattoos"));
        assertEquals("tattoo_arm_02", appearance.getString("tattoo_id"));
        assertEquals(2, appearance.getInt("schema"));
        assertEquals("captain_band", restored.getAccessories("card-test").getString(0));
        assertEquals("wrist_tape", restored.getAccessories("card-test").getString(1));
        assertEquals(originalSpeed, restored.getPlayer("card-test")
                .getJSONArray("parameters").getInt(14));
    }


    @Test public void updatingLegacyAppearancePreservesUnknownFieldsAndAccessories() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativePlayerEditorRepository editor = new NativePlayerEditorRepository(doc);
        JSONObject legacyAppearance = new JSONObject()
                .put("kit_id", "legacy_kit")
                .put("boot_id", "legacy_boot")
                .put("hair_id", "legacy_hair")
                .put("has_tattoos", true)
                .put("tattoo_id", "legacy_tattoo")
                .put("legacy_custom_field", "keep-me")
                .put("accessories", new JSONArray().put("legacy_band"));
        JSONObject player = editor.getPlayer("card-test");
        player.put("_kx_appearance", legacyAppearance);
        editor.restorePlayer("card-test", player);

        editor.setAccessories("card-test", java.util.Arrays.asList("new_band"));
        editor.setAppearance("card-test", "new_kit", "new_boot", "new_hair", false, "");
        JSONObject saved = editor.getAppearance("card-test");
        assertEquals("keep-me", saved.getString("legacy_custom_field"));
        assertEquals("new_kit", saved.getString("kit_id"));
        assertEquals("new_boot", saved.getString("boot_id"));
        assertEquals("new_hair", saved.getString("hair_id"));
        assertFalse(saved.getBoolean("has_tattoos"));
        assertEquals("new_band", saved.getJSONArray("accessories").getString(0));
        assertEquals(2, saved.getInt("schema"));
    }

    @Test public void fiveAdditionalSkillsKeepKeeyXNamesAndCanonicalKeys() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativePlayerEditorRepository editor = new NativePlayerEditorRepository(doc);
        editor.setSkills("card-test", java.util.Arrays.asList(
                "soleControl", "throughPassing", "interception",
                "manMarking", "aerialSuperiority"));

        JSONArray saved = editor.getPlayer("card-test").getJSONArray("_skills");
        assertEquals(5, saved.length());
        assertEquals("stepOnSkillControl", saved.getString(0));
        assertEquals("Kontrol Injak Bola", GameData.skillName(saved.getString(0)));
        assertEquals("Umpan Pembelah Lini", GameData.skillName(saved.getString(1)));
        assertEquals("Pemotong Aliran", GameData.skillName(saved.getString(2)));
        assertEquals("Penjaga Melekat", GameData.skillName(saved.getString(3)));
        assertEquals("Raja Udara", GameData.skillName(saved.getString(4)));
    }

    @Test public void additionalSkillIdsPersistAsFiveDistinctSlotsAndReachMatchProfile() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativePlayerEditorRepository editor = new NativePlayerEditorRepository(doc);
        editor.setAdditionalSkills("card-test", java.util.Arrays.asList(32, 33, 56, 60, 71));

        JSONArray saved = editor.getAdditionalSkills("card-test");
        assertEquals(5, saved.length());
        assertEquals(32, saved.getInt(0));
        assertEquals(71, saved.getInt(4));
        MatchPlayerProfile profile = MatchPlayerProfile.fromPlayerData(editor.getPlayer("card-test"));
        assertTrue(profile.hasSkill("oneTouchPass"));
        assertTrue(profile.hasSkill("throughPassing"));
        assertTrue(profile.hasSkill("manMarking"));
        assertTrue(profile.hasSkill("aerialSuperiority"));
        assertTrue(profile.hasSkill("superSub"));
    }

    @Test public void additionalSkillSetterRejectsDuplicateReservedAndMoreThanFiveIds() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativePlayerEditorRepository editor = new NativePlayerEditorRepository(doc);
        assertAdditionalSkillRejected(editor, java.util.Arrays.asList(32, 32));
        assertAdditionalSkillRejected(editor, java.util.Arrays.asList(14));
        assertAdditionalSkillRejected(editor, java.util.Arrays.asList(1, 2, 3, 4, 5, 6));
    }

    private static void assertAdditionalSkillRejected(NativePlayerEditorRepository editor,
            java.util.List<Integer> values) throws Exception {
        try {
            editor.setAdditionalSkills("card-test", values);
            fail("ID additional skill tidak valid harus ditolak");
        } catch (IllegalArgumentException expected) {
            // Expected validation failure; save remains unchanged.
        }
    }

    @Test public void fullAppearanceProfilePersistsSleevesSocksAndMovementInXsave() throws Exception {
        SaveFileCodec.SaveDocument source = fixture();
        NativePlayerEditorRepository editor = new NativePlayerEditorRepository(source);
        editor.setAppearance("card-test", "home_red", "white", "short", true,
                "pattern_01", "long", "noguard", "agile");

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        SaveFileCodec.write(source, output);
        SaveFileCodec.SaveDocument reopened = SaveFileCodec.read(
                new ByteArrayInputStream(output.toByteArray()));
        JSONObject appearance = new NativePlayerEditorRepository(reopened).getAppearance("card-test");
        assertEquals("long", appearance.getString("sleeve"));
        assertEquals("noguard", appearance.getString("socks"));
        assertEquals("noguard", appearance.getString("socks_id"));
        assertEquals("agile", appearance.getString("movement_style"));
        assertEquals(3, appearance.getInt("schema"));
        assertEquals(50, new NativePlayerEditorRepository(reopened)
                .getPlayer("card-test").getJSONArray("parameters").getInt(14));
    }

    @Test public void invalidCosmeticMotionPresetDoesNotWriteAppearance() throws Exception {
        SaveFileCodec.SaveDocument doc = fixture();
        NativePlayerEditorRepository editor = new NativePlayerEditorRepository(doc);
        try {
            editor.setAppearance("card-test", "home_red", "white", "short",
                    false, "", "long", "middle", "teleport");
            fail("Unknown movement preset must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(editor.getAppearance("card-test").length() == 0);
        }
    }

}
