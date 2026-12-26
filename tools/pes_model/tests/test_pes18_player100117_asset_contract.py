#!/usr/bin/env python3
"""Cross-check the committed Player 100117 diagnostic asset contract.

This guards against stale filenames, hashes, mesh/skin counts, and status metadata
when the exporter refreshes the generated GLB or its manifests.
"""
from __future__ import annotations

import hashlib
import json
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[3]
PACK = ROOT / "app/src/main/assets/asset-packs/pes18-player100117"
MANIFEST_PATH = PACK / "asset-manifest.json"
REPORT_PATH = PACK / "reports/player100117-body-face-hair-diagnostic.json"
DESCRIPTOR_PATH = ROOT / "app/src/main/assets/asset-packs/pes18-player-100117-body-face-hair-diagnostic-assembly.json"
JAVA_HELPER_PATH = ROOT / "app/src/main/java/com/keey/x/KxPes18Player100117Preview.java"


def load_json(path: Path) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


class Player100117AssetContractTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.manifest = load_json(MANIFEST_PATH)
        cls.report = load_json(REPORT_PATH)
        cls.descriptor = load_json(DESCRIPTOR_PATH)
        cls.java_helper = JAVA_HELPER_PATH.read_text(encoding="utf-8")

    def test_manifest_glb_entry_matches_committed_binary_and_report(self) -> None:
        relative = "models/player100117-body-face-hair-diagnostic.glb"
        entry = next((item for item in self.manifest["files"] if item["path"] == relative), None)
        self.assertIsNotNone(entry, "asset-manifest must list the merged diagnostic GLB")
        model_path = PACK / relative
        self.assertTrue(model_path.is_file(), "merged diagnostic GLB must exist in the pack")
        self.assertEqual(entry["bytes"], model_path.stat().st_size)
        self.assertEqual(entry["sha256"], sha256_file(model_path))
        self.assertEqual(entry["bytes"], self.report["glb"]["bytes"])
        self.assertEqual(entry["sha256"], self.report["glb"]["sha256"])

    def test_assembly_descriptor_matches_current_merged_report(self) -> None:
        glb = self.report["glb"]
        geometry = self.report["combined_geometry"]
        skeleton = self.report["skeleton"]
        assembly = self.descriptor["assembly"]

        self.assertEqual(self.descriptor["output_file"], "player100117-body-face-hair-diagnostic.glb")
        self.assertEqual(self.descriptor["output_bytes"], glb["bytes"])
        self.assertEqual(self.descriptor["output_sha256"], glb["sha256"])
        self.assertEqual(assembly["mesh_count"], glb["meshes"])
        self.assertEqual(assembly["vertices"], geometry["vertices"])
        self.assertEqual(assembly["triangles"], geometry["triangles"])
        self.assertEqual(assembly["glb_nodes"], glb["nodes"])
        self.assertEqual(assembly["glb_skins"], glb["skins"])
        self.assertEqual(assembly["skin_joint_counts"], glb["skin_joint_counts"])
        self.assertEqual(
            assembly["face_body_shared_anchor_names"],
            skeleton["face_shared_body_anchor_names"],
        )
        self.assertEqual(assembly["body_meshes"], 1)
        self.assertEqual(assembly["face_meshes"], 4)
        self.assertEqual(assembly["hair_meshes"], 3)
        self.assertTrue(assembly["source_skin_palettes_preserved"])
        self.assertFalse(assembly["face_hair_runtime_parent_binding_verified"])
        self.assertFalse(assembly["face_hair_animation"])

    def test_java_data_pin_points_to_the_committed_asset(self) -> None:
        glb = self.report["glb"]
        expected = (
            'FILE_NAME = "player100117-body-face-hair-diagnostic.glb"',
            'asset-packs/pes18-player100117/models/player100117-body-face-hair-diagnostic.glb',
            f'PREVIEW_BYTES = {glb["bytes"]}L',
            f'PREVIEW_MESH_COUNT = {glb["meshes"]}',
            f'PREVIEW_SKIN_COUNT = {glb["skins"]}',
            glb["sha256"],
        )
        for value in expected:
            with self.subTest(value=value):
                self.assertIn(value, self.java_helper)

    def test_player_identity_and_production_gates_remain_fail_closed(self) -> None:
        self.assertEqual(self.manifest["player_appearance_id"], "100117")
        self.assertEqual(self.descriptor["face_hair_player_appearance_id"], "100117")
        self.assertTrue(all(value is False for value in self.manifest["production_gates"].values()))
        self.assertTrue(all(value is False for value in self.descriptor["production_gates"].values()))
        self.assertFalse(self.manifest["ui_modified"])
        self.assertFalse(self.manifest["apk_built"])


if __name__ == "__main__":
    unittest.main()
