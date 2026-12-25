import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_animation_skeleton_asset_inventory import (
    AssetInventoryError,
    build_inventory,
)


class Pes18AnimationSkeletonInventoryTests(unittest.TestCase):
    def test_inventories_raw_and_wesys_decoded_face_and_body_assets(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            raw = root / "raw"
            decoded = root / "decoded"
            raw_face = raw / "common/anime/FoxAnim/Face/CharacterAssets/face_skel.frig"
            raw_clip = raw / "common/anime/FoxAnim/Face/Animations/Add/eye.gani"
            decoded_face = decoded / "common/anime/FoxAnim/Face/CharacterAssets/face_skel.frig"
            decoded_body = decoded / "common/anime/FoxAnim/Body/Animations/body_anime_file0.mtar"
            for path in (raw_face, raw_clip, decoded_face, decoded_body):
                path.parent.mkdir(parents=True, exist_ok=True)
            raw_face.write_bytes(b"bone root face skeleton raw payload")
            raw_clip.write_bytes(b"frame track key clip payload")
            decoded_face.write_bytes(b"bone root face skeleton decoded payload")
            decoded_body.write_bytes(b"body animation track payload")
            output = root / "inventory.json"

            report = build_inventory(raw, decoded, output)
            self.assertEqual(report["candidate_count"], 4)
            self.assertEqual(report["stage_counts"], {"raw": 2, "decoded_wesys": 2})
            self.assertTrue(output.is_file())
            self.assertFalse(report["gates"]["gani_animation_tracks_decoded"])
            rows = {
                (row["stage"], row["path"]): row for row in report["entries"]
            }
            self.assertEqual(
                rows[("raw", "common/anime/FoxAnim/Face/Animations/Add/eye.gani")]["asset_family"],
                "face",
            )
            self.assertNotEqual(
                rows[("raw", "common/anime/FoxAnim/Face/CharacterAssets/face_skel.frig")]["sha256"],
                rows[("decoded_wesys", "common/anime/FoxAnim/Face/CharacterAssets/face_skel.frig")]["sha256"],
            )

    def test_includes_animation_metadata_bin_by_name_and_path(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            raw = root / "raw"
            decoded = root / "decoded"
            meta = raw / "common/anime/Mbinfo/bin/Animation.bin"
            meta.parent.mkdir(parents=True)
            meta.write_bytes(b"animation metadata source")
            decoded.mkdir()
            report = build_inventory(raw, decoded, root / "out.json")
            self.assertEqual(report["candidate_count"], 1)
            self.assertEqual(report["entries"][0]["asset_family"], "animation_metadata")

    def test_enforces_file_and_total_byte_limits(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            raw = root / "raw"
            decoded = root / "decoded"
            raw.mkdir()
            decoded.mkdir()
            (raw / "large.gani").write_bytes(b"x" * 10)
            (raw / "next.mtar").write_bytes(b"y" * 10)
            report = build_inventory(
                raw, decoded, root / "out.json",
                max_file_bytes=9, max_total_bytes=9,
            )
            self.assertEqual(report["candidate_count"], 0)
            self.assertEqual(len(report["skipped"]), 2)
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            raw = root / "raw"
            decoded = root / "decoded"
            raw.mkdir()
            decoded.mkdir()
            (raw / "one.gani").write_bytes(b"1" * 6)
            (raw / "two.mtar").write_bytes(b"2" * 6)
            report = build_inventory(
                raw, decoded, root / "out.json",
                max_file_bytes=10, max_total_bytes=10,
            )
            self.assertEqual(report["candidate_count"], 1)
            self.assertEqual(report["skipped"][0]["status"], "skipped_total_budget")


if __name__ == "__main__":
    unittest.main()
