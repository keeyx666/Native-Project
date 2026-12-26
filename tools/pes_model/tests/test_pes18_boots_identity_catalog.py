import unittest

from tools.pes_model.pes18_boots_identity_catalog import (
    BootsIdentityCatalogError,
    parse_boots_bin,
    classify_model_family,
    build_identity_crosswalk,
    select_boots_database,
    select_spike_thumbnails,
)


class BootsIdentityCatalogTests(unittest.TestCase):
    @staticmethod
    def _make_boots_record(boot_id, colorway="Black / White",
                           material="Kangaroo Leather", model_name="WEPES Classic",
                           opaque=b"\\xD5\\x00"):
        import struct
        fields = []
        for value in (colorway, material, model_name):
            encoded = value.encode("utf-8")
            if len(encoded) > 100:
                raise ValueError("fixture field too long")
            fields.append(encoded + b"\\0" * (100 - len(encoded)))
        return struct.pack(">H", boot_id) + opaque + b"".join(fields)

    def test_parses_fixed_304_byte_boots_bin_record_and_be16_id(self):
        record = self._make_boots_record(
            2011, "Laser Orange", "Flyknit", "Magista Obra II"
        )
        parsed = parse_boots_bin(record)
        self.assertEqual(parsed["record_size_bytes"], 304)
        self.assertEqual(parsed["record_count"], 1)
        self.assertEqual(parsed["rows"][0]["boot_id"], 2011)
        self.assertEqual(parsed["rows"][0]["colorway"], "Laser Orange")
        self.assertEqual(parsed["rows"][0]["material_description"], "Flyknit")
        self.assertEqual(parsed["rows"][0]["model_name"], "Magista Obra II")
        self.assertEqual(parsed["rows"][0]["opaque_prefix_tail_hex"], "d500")

    def test_boots_bin_ids_must_be_unique_and_increasing(self):
        record_a = self._make_boots_record(51)
        record_b = self._make_boots_record(51, colorway="Blue")
        with self.assertRaisesRegex(BootsIdentityCatalogError, "duplicate"):
            parse_boots_bin(record_a + record_b)
        record_c = self._make_boots_record(52)
        with self.assertRaisesRegex(BootsIdentityCatalogError, "strictly increasing"):
            parse_boots_bin(record_c + record_a)

    def test_boots_bin_rejects_nonzero_string_padding(self):
        record = bytearray(self._make_boots_record(51))
        record[4 + len("Black / White") + 1] = 0x41
        with self.assertRaisesRegex(BootsIdentityCatalogError, "non-zero padding"):
            parse_boots_bin(bytes(record))

    def test_boots_bin_rejects_bad_utf8_and_partial_records(self):
        record = bytearray(self._make_boots_record(51))
        record[4:6] = b"\\xFF\\xFE"
        with self.assertRaisesRegex(BootsIdentityCatalogError, "UTF-8"):
            parse_boots_bin(bytes(record))
        with self.assertRaisesRegex(BootsIdentityCatalogError, "multiple of 304"):
            parse_boots_bin(bytes(record) + b"x")

    def test_classifies_known_source_model_families(self):
        self.assertEqual(classify_model_family("Ocean Storm X17+ 360 SPEED"),
                         {"brand": "Adidas", "series": "X"})
        self.assertEqual(classify_model_family("Magista Obra II"),
                         {"brand": "Nike", "series": "Magista"})
        self.assertEqual(classify_model_family("PUMA ONE 17.1"),
                         {"brand": "PUMA", "series": "ONE"})
        self.assertEqual(classify_model_family("MORELIA NEO II"),
                         {"brand": "Mizuno", "series": "Morelia"})
        self.assertEqual(classify_model_family("FURON 3.0"),
                         {"brand": "New Balance", "series": "Furon"})
        self.assertEqual(classify_model_family("WEPES Classic")["brand"], "WEPES / Generic")

    def test_crosswalk_requires_exact_database_thumbnail_and_model_folder_ids(self):
        boots_rows = [{
            "row_index": 0, "record_offset": 0, "boot_id": 51,
            "opaque_prefix_tail_hex": "d500", "colorway": "Black / White",
            "material_description": "Kangaroo Leather", "model_name": "WEPES Classic"
        }]
        thumbs = [
            {"boot_id": 51, "variant": "t"},
            {"boot_id": 51, "variant": "l"},
        ]
        root = "common/character0/model/character/boots/k0051/"
        entries = [{"path": root + name} for name in (
            "boots.model", "boots.mtl", "k0051_c.dds", "k0051_n.dds", "k0051_sr.dds"
        )]
        report = build_identity_crosswalk(boots_rows, thumbs, entries)
        self.assertTrue(report["all_boots_ids_match_thumbnails"])
        self.assertTrue(report["all_boots_ids_match_dt33_model_folders"])
        self.assertEqual(report["entries"][0]["runtime_model_folder"], "k0051")
        self.assertEqual(report["entries"][0]["brand"], "WEPES / Generic")

    def test_crosswalk_rejects_mismatched_thumbnail_or_mesh_ids(self):
        boots_rows = [{
            "row_index": 0, "record_offset": 0, "boot_id": 51,
            "opaque_prefix_tail_hex": "d500", "colorway": "Black / White",
            "material_description": "Kangaroo Leather", "model_name": "WEPES Classic"
        }]
        thumbs = [{"boot_id": 52, "variant": "t"}, {"boot_id": 52, "variant": "l"}]
        root = "common/character0/model/character/boots/k0051/"
        entries = [{"path": root + name} for name in (
            "boots.model", "boots.mtl", "k0051_c.dds", "k0051_n.dds", "k0051_sr.dds"
        )]
        with self.assertRaisesRegex(BootsIdentityCatalogError, "IDs do not exactly match Spike"):
            build_identity_crosswalk(boots_rows, thumbs, entries)

    def test_selects_one_exact_boots_database_entry(self):
        rows = [
            {"path": "common/etc/pesdb/Boots.bin", "file_size": 256, "extract_size": 256},
            {"path": "common/etc/pesdb/Player.bin", "file_size": 4096, "extract_size": 4096},
        ]
        self.assertEqual(select_boots_database(rows)["path"], "common/etc/pesdb/Boots.bin")

    def test_missing_or_duplicate_boots_database_fails_closed(self):
        with self.assertRaisesRegex(BootsIdentityCatalogError, "found 0"):
            select_boots_database([])
        rows = [
            {"path": "common/etc/pesdb/Boots.bin", "file_size": 256, "extract_size": 256},
            {"path": "common/etc/pesdb/Boots.bin", "file_size": 256, "extract_size": 256},
        ]
        with self.assertRaisesRegex(BootsIdentityCatalogError, "found 2"):
            select_boots_database(rows)

    def test_boots_database_size_cap_is_enforced(self):
        rows = [{"path": "common/etc/pesdb/Boots.bin",
                 "file_size": 17 * 1024 * 1024, "extract_size": 17 * 1024 * 1024}]
        with self.assertRaisesRegex(BootsIdentityCatalogError, "16 MiB"):
            select_boots_database(rows)

    def test_selects_only_direct_spike_thumbnail_dds(self):
        rows = [
            {"path": "common/render/thumbnail/spike/k0051_t.dds", "file_size": 512, "extract_size": 512},
            {"path": "common/render/thumbnail/spike/ek0051_l.dds", "file_size": 512, "extract_size": 512},
            {"path": "common/render/thumbnail/spike/sub/k0052_t.dds", "file_size": 512, "extract_size": 512},
            {"path": "common/character0/model/character/boots/k0051/boots.model",
             "file_size": 1024, "extract_size": 1024},
            {"path": "common/render/thumbnail/spike/readme.txt", "file_size": 64, "extract_size": 64},
        ]
        selected = select_spike_thumbnails(rows)
        self.assertEqual([name for name, _row in selected], ["ek0051_l.dds", "k0051_t.dds"])
        self.assertEqual([int(name[2:6] if name.lower().startswith("ek") else name[1:5])
                          for name, _row in selected], [51, 51])

    def test_rejects_case_insensitive_duplicate_thumbnail_names(self):
        rows = [
            {"path": "common/render/thumbnail/spike/k0051_t.dds", "file_size": 512, "extract_size": 512},
            {"path": "common/render/thumbnail/spike/K0051_T.DDS", "file_size": 512, "extract_size": 512},
        ]
        with self.assertRaisesRegex(BootsIdentityCatalogError, "duplicate"):
            select_spike_thumbnails(rows)

    def test_thumbnail_size_cap_is_enforced(self):
        rows = [{"path": "common/render/thumbnail/spike/k0051_t.dds",
                 "file_size": 3 * 1024 * 1024, "extract_size": 512}]
        with self.assertRaisesRegex(BootsIdentityCatalogError, "2 MiB"):
            select_spike_thumbnails(rows)

    def test_unrelated_or_traversal_paths_are_not_selected(self):
        rows = [
            {"path": "common/render/thumbnail/spike/../k0051_t.dds", "file_size": 512, "extract_size": 512},
            {"path": "common/render/thumbnail/spike/k0051_t.dds/extra", "file_size": 512, "extract_size": 512},
        ]
        with self.assertRaisesRegex(BootsIdentityCatalogError, "no k####_\\*.dds"):
            select_spike_thumbnails(rows)


if __name__ == "__main__":
    unittest.main()
