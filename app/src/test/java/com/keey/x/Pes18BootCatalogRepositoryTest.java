package com.keey.x;

import static org.junit.Assert.*;

import org.json.JSONException;
import org.junit.Test;

public class Pes18BootCatalogRepositoryTest {
    private static final String CATALOG = "{\n  \"format\":\"keeyx-pes18-boots-brand-model-catalog-v1\",\n  \"products\":[\n    {\"boot_id\":2011,\"brand\":\"Nike\",\"series\":\"Magista\",\"model_name\":\"Magista Obra II\",\"colorway\":\"Laser Orange\",\"material_description\":\"Flyknit\",\"runtime_model_code\":2011,\"runtime_model_folder\":\"k2011\",\"model_path\":\"common/character0/model/character/boots/k2011/boots.model\",\"material_path\":\"common/character0/model/character/boots/k2011/boots.mtl\",\"edit_model_path\":\"common/character0/model/character/boots/k2011/boots_edit.model\",\"edit_material_path\":\"common/character0/model/character/boots/k2011/boots_edit.mtl\",\"texture_paths\":[\"common/character0/model/character/boots/k2011/k2011_c.dds\",\"common/character0/model/character/boots/k2011/k2011_n.dds\",\"common/character0/model/character/boots/k2011/k2011_sr.dds\"],\"edit_texture_paths\":[\"common/character0/model/character/boots/k2011/ek2011_c.dds\",\"common/character0/model/character/boots/k2011/ek2011_n.dds\",\"common/character0/model/character/boots/k2011/ek2011_sr.dds\",\"common/character0/model/character/boots/k2011/ek2011i_c.dds\",\"common/character0/model/character/boots/k2011/ek2011i_n.dds\",\"common/character0/model/character/boots/k2011/ek2011i_sr.dds\"],\"thumbnail_left\":\"common/render/thumbnail/spike/k2011_l.dds\",\"thumbnail_top\":\"common/render/thumbnail/spike/k2011_t.dds\"},\n    {\"boot_id\":5011,\"brand\":\"Mizuno\",\"series\":\"Morelia\",\"model_name\":\"MORELIA NEO II\",\"colorway\":\"Blueprint / White / Safety Yellow\",\"material_description\":\"Kangaroo Leather\",\"runtime_model_code\":5011,\"runtime_model_folder\":\"k5011\",\"model_path\":\"common/character0/model/character/boots/k5011/boots.model\",\"material_path\":\"common/character0/model/character/boots/k5011/boots.mtl\",\"edit_model_path\":\"common/character0/model/character/boots/k5011/boots_edit.model\",\"edit_material_path\":\"common/character0/model/character/boots/k5011/boots_edit.mtl\",\"texture_paths\":[\"common/character0/model/character/boots/k5011/k5011_c.dds\",\"common/character0/model/character/boots/k5011/k5011_n.dds\",\"common/character0/model/character/boots/k5011/k5011_sr.dds\"],\"edit_texture_paths\":[\"common/character0/model/character/boots/k5011/ek5011_c.dds\",\"common/character0/model/character/boots/k5011/ek5011_n.dds\",\"common/character0/model/character/boots/k5011/ek5011_sr.dds\",\"common/character0/model/character/boots/k5011/ek5011i_c.dds\",\"common/character0/model/character/boots/k5011/ek5011i_n.dds\",\"common/character0/model/character/boots/k5011/ek5011i_sr.dds\"],\"thumbnail_left\":\"common/render/thumbnail/spike/k5011_l.dds\",\"thumbnail_top\":\"common/render/thumbnail/spike/k5011_t.dds\"}\n  ]\n}";

    @Test public void resolvesBrandSeriesModelAndColorway() throws Exception {
        Pes18BootCatalogRepository catalog = Pes18BootCatalogRepository.parse(CATALOG);
        Pes18BootCatalogRepository.BootModel model = catalog.findById(2011);
        assertNotNull(model);
        assertEquals("Nike", model.brand);
        assertEquals("Magista", model.series);
        assertEquals("Magista Obra II", model.modelName);
        assertEquals("Laser Orange", model.colorway);
        assertEquals(3, model.texturePaths.size());
        assertEquals(6, model.editTexturePaths.size());
        assertTrue(model.thumbnailLeft.endsWith("k2011_l.dds"));
        assertTrue(catalog.getBrands().contains("Mizuno"));
        assertTrue(catalog.getSeries("Nike").contains("Mercurial"));
        assertEquals(1, catalog.getModels("Nike", "Magista").size());
        assertEquals("Laser Orange", catalog.getColorways("Nike", "Magista", "Magista Obra II").get(0));
    }

    @Test public void rejectsDuplicateModelIds() throws Exception {
        String duplicate = CATALOG.replace(
                "\"products\":[",
                "\"products\":[{\"boot_id\":2011,\"brand\":\"Nike\",\"series\":\"Magista\",\"model_name\":\"Magista Obra II\",\"colorway\":\"Laser Orange\",\"material_description\":\"Flyknit\",\"runtime_model_code\":2011,\"runtime_model_folder\":\"k2011\",\"model_path\":\"common/character0/model/character/boots/k2011/boots.model\",\"material_path\":\"common/character0/model/character/boots/k2011/boots.mtl\",\"edit_model_path\":\"common/character0/model/character/boots/k2011/boots_edit.model\",\"edit_material_path\":\"common/character0/model/character/boots/k2011/boots_edit.mtl\",\"texture_paths\":[\"common/character0/model/character/boots/k2011/k2011_c.dds\",\"common/character0/model/character/boots/k2011/k2011_n.dds\",\"common/character0/model/character/boots/k2011/k2011_sr.dds\"],\"edit_texture_paths\":[\"common/character0/model/character/boots/k2011/ek2011_c.dds\",\"common/character0/model/character/boots/k2011/ek2011_n.dds\",\"common/character0/model/character/boots/k2011/ek2011_sr.dds\",\"common/character0/model/character/boots/k2011/ek2011i_c.dds\",\"common/character0/model/character/boots/k2011/ek2011i_n.dds\",\"common/character0/model/character/boots/k2011/ek2011i_sr.dds\"],\"thumbnail_left\":\"common/render/thumbnail/spike/k2011_l.dds\",\"thumbnail_top\":\"common/render/thumbnail/spike/k2011_t.dds\"},");
        try {
            Pes18BootCatalogRepository.parse(duplicate);
            fail("Duplicate boot IDs must be rejected");
        } catch (JSONException expected) {
            assertTrue(expected.getMessage().contains("duplikat"));
        }
    }

    @Test public void rejectsUnsafeOrMismatchedRuntimePaths() throws Exception {
        String invalid = CATALOG.replace("k2011/boots.model", "k9999/boots.model");
        try {
            Pes18BootCatalogRepository.parse(invalid);
            fail("Mismatched boot model paths must be rejected");
        } catch (JSONException expected) {
            assertTrue(expected.getMessage().contains("Invalid PES18 boot asset paths"));
        }
    }
}
