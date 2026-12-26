import unittest
import zlib

from tools.pes_model.pes18_body_uniform_candidate_extract import (
    REQUIRED_PATHS,
    decode_asset_container,
    safe_relative_path,
    select_paths,
)


class Pes18BodyUniformCandidateExtractTests(unittest.TestCase):
    def test_required_source_pack_is_nonempty_and_has_pinned_player_body_inputs(self):
        self.assertIn(
            "common/character1/model/character/body/body.skl",
            REQUIRED_PATHS,
        )
        self.assertIn(
            "common/character1/model/character/parts/polo_shirt/polo_shirt.model",
            REQUIRED_PATHS,
        )
        self.assertIn(
            "common/character1/model/character/uniform/nocloth/socks_long.model",
            REQUIRED_PATHS,
        )
        self.assertIn(
            "common/character1/model/character/parts/playersuit/playersuit.model",
            REQUIRED_PATHS,
        )

    def test_safe_relative_path_normalizes_separators(self):
        self.assertEqual(
            safe_relative_path(r"common\character1\model\body\arm.model"),
            "common/character1/model/body/arm.model",
        )

    def test_rejects_absolute_and_parent_traversal_paths(self):
        for path in ("/tmp/arm.model", "../arm.model", "common/../arm.model", "common//arm.model"):
            with self.subTest(path=path):
                with self.assertRaises(ValueError):
                    safe_relative_path(path)

    def test_select_paths_requires_exactly_one_copy_of_every_pinned_entry(self):
        rows = [{"path": path} for path in REQUIRED_PATHS]
        rows.extend([
            {"path": "common/character1/model/character/uniform/edit/sh_001.dds"},
            {"path": "common/character1/model/character/uniform/common/uni_pattern_mtm00.DDS"},
        ])
        chosen = select_paths(rows)
        self.assertIn("common/character1/model/character/uniform/edit/sh_001.dds", chosen)
        self.assertIn("common/character1/model/character/uniform/common/uni_pattern_mtm00.DDS", chosen)
        self.assertEqual(len(chosen), len(set(chosen)))

    def test_rejects_missing_required_source(self):
        rows = [{"path": path} for path in REQUIRED_PATHS[1:]]
        with self.assertRaisesRegex(ValueError, "missing/non-unique"):
            select_paths(rows)

    def test_rejects_duplicate_required_source(self):
        rows = [{"path": path} for path in REQUIRED_PATHS]
        rows.append({"path": REQUIRED_PATHS[0]})
        with self.assertRaisesRegex(ValueError, "missing/non-unique"):
            select_paths(rows)

    def test_decodes_wesys_big_endian_header(self):
        payload = b"MODEL" + bytes(range(64))
        compressed = zlib.compress(payload)
        wrapper = (b"\\x01\\x10\\x01WESYS"
                   + len(compressed).to_bytes(4, "big")
                   + len(payload).to_bytes(4, "big")
                   + compressed)
        decoded, meta = decode_asset_container(wrapper)
        self.assertEqual(decoded, payload)
        self.assertEqual(meta["size_field_byte_order"], "big")

    def test_decodes_wesys_little_endian_header(self):
        payload = b"DDS " + bytes(range(64))
        compressed = zlib.compress(payload)
        wrapper = (b"\\x01\\x10\\x01WESYS"
                   + len(compressed).to_bytes(4, "little")
                   + len(payload).to_bytes(4, "little")
                   + compressed)
        decoded, meta = decode_asset_container(wrapper)
        self.assertEqual(decoded, payload)
        self.assertEqual(meta["size_field_byte_order"], "little")

    def test_raw_dds_is_not_misclassified_as_wesys(self):
        raw = b"DDS " + bytes(range(128))
        decoded, meta = decode_asset_container(raw)
        self.assertEqual(decoded, raw)
        self.assertEqual(meta["format"], "raw")

    def test_rejects_wesys_marker_with_unbounded_or_mismatched_lengths(self):
        raw = b"\\x01\\x10\\x01WESYS" + (999).to_bytes(4, "big") + (999).to_bytes(4, "big") + b"bad"
        with self.assertRaisesRegex(ValueError, "WESYS marker found"):
            decode_asset_container(raw)


if __name__ == "__main__":
    unittest.main()
