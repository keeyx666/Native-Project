import unittest
from tools.pes_model.pes18_dt13_animation_extract import (
    Dt13AnimationAuditError, EXPECTED_EXTENSION_COUNTS, safe_relative_path,
    select_animation_entries, EXPECTED_FACE_RIG_PAYLOADS,
    select_face_rig_entries, write_face_rig_payload,
)

class Dt13AnimationSelectionTests(unittest.TestCase):
    def test_rejects_absolute_and_traversal_paths(self):
        self.assertIsNone(safe_relative_path("../common/face.gani"))
        self.assertIsNone(safe_relative_path("/common/face.gani"))
        self.assertEqual(safe_relative_path("common\\face.gani"), "common/face.gani")

    def test_selects_exact_extensions(self):
        rows = []
        for suffix, count in EXPECTED_EXTENSION_COUNTS.items():
            for index in range(count):
                rows.append({"path": f"common/anime/test/{index}{suffix}"})
        self.assertEqual(len(select_animation_entries(rows)), sum(EXPECTED_EXTENSION_COUNTS.values()))

    def test_rejects_duplicate_casefolded_paths(self):
        rows = [{"path": "common/anime/face.gani"}, {"path": "COMMON/ANIME/FACE.GANI"}]
        with self.assertRaises(Dt13AnimationAuditError):
            select_animation_entries(rows)

    def test_selects_only_the_three_hash_pinned_face_rig_sources(self):
        rows = [
            {"path": path, "file_size": pin["size_bytes"], "extract_size": pin["size_bytes"]}
            for path, pin in EXPECTED_FACE_RIG_PAYLOADS.items()
        ]
        rows.extend([
            {"path": "common/anime/FoxAnim/Hand/CharacterAssets/hand_skel.ask", "file_size": 1800, "extract_size": 1800},
            {"path": "common/anime/FoxAnim/Body/CharacterAssets/body_skel.frig", "file_size": 1800, "extract_size": 1800},
        ])
        selected = select_face_rig_entries(rows)
        self.assertEqual(set(selected), set(EXPECTED_FACE_RIG_PAYLOADS))
        self.assertEqual(len(selected), 3)

    def test_rejects_missing_or_mis_sized_face_rig_source(self):
        rows = [
            {"path": path, "file_size": pin["size_bytes"], "extract_size": pin["size_bytes"]}
            for path, pin in EXPECTED_FACE_RIG_PAYLOADS.items()
        ]
        with self.assertRaises(Dt13AnimationAuditError):
            select_face_rig_entries(rows[:-1])
        rows[0]["file_size"] -= 1
        with self.assertRaises(Dt13AnimationAuditError):
            select_face_rig_entries(rows)

    def test_face_rig_export_rejects_unpinned_paths_and_bad_bytes(self):
        from pathlib import Path
        from tempfile import TemporaryDirectory
        with TemporaryDirectory() as directory:
            with self.assertRaises(Dt13AnimationAuditError):
                write_face_rig_payload(
                    "common/anime/FoxAnim/Hand/CharacterAssets/hand_skel.ask",
                    b"not a pinned file",
                    Path(directory),
                )
            pinned = next(iter(EXPECTED_FACE_RIG_PAYLOADS))
            with self.assertRaises(Dt13AnimationAuditError):
                write_face_rig_payload(pinned, b"wrong payload", Path(directory))

    def test_rejects_unexpected_extension_counts(self):
        with self.assertRaises(Dt13AnimationAuditError):
            select_animation_entries([{"path": "common/anime/only.gani"}])

if __name__ == "__main__":
    unittest.main()
