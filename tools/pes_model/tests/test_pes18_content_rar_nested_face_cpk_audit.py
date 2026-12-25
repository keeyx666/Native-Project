import struct
import unittest
import zlib
from pathlib import Path
from tempfile import TemporaryDirectory

from tools.pes_model.cpk_sparse_utf_inventory import CpkError
from tools.pes_model.pes18_content_rar_nested_face_cpk_audit import (
    _decode_face_model_sample,
    _local_file_range_reader,
    classify_source_path,
)
from tools.pes_model.pes18_x360_database_extract import cri_cpk_file_crc32


class FaceCpkSourcePathTests(unittest.TestCase):
    def test_local_file_range_reader_returns_exact_bounded_ranges(self):
        with TemporaryDirectory() as scratch:
            path = Path(scratch) / "parent.cpk"
            path.write_bytes(b"0123456789")
            read_at = _local_file_range_reader(path, path.stat().st_size)
            self.assertEqual(read_at(2, 4), b"2345")
            with self.assertRaises(CpkError):
                read_at(8, 4)
            with self.assertRaises(CpkError):
                read_at(-1, 1)


    def test_face_model_sample_decodes_raw_model_and_checks_crc(self):
        payload = b"MODEL" + bytes(range(64))
        entry = {
            "file_size": len(payload),
            "extract_size": len(payload),
            "crc": cri_cpk_file_crc32(payload),
        }
        cpk_payload, decoded, report = _decode_face_model_sample(
            payload, entry, {"EnableFileCrc": True}, 4096
        )
        self.assertEqual(cpk_payload, payload)
        self.assertEqual(decoded, payload)
        self.assertEqual(report["cpk_file_crc"]["status"], "matched")
        self.assertTrue(report["model_magic"])

    def test_face_model_sample_fails_closed_on_crc_mismatch(self):
        payload = b"MODEL" + bytes(range(64))
        entry = {
            "file_size": len(payload),
            "extract_size": len(payload),
            "crc": cri_cpk_file_crc32(payload) ^ 1,
        }
        with self.assertRaisesRegex(CpkError, "File CRC mismatch"):
            _decode_face_model_sample(
                payload, entry, {"EnableFileCrc": True}, 4096
            )

    def test_face_model_sample_decodes_wesys_wrapper(self):
        payload = b"MODEL" + bytes(range(48))
        compressed = zlib.compress(payload)
        wrapped = (
            bytes(3) + b"WESYS"
            + struct.pack(">II", len(compressed), len(payload))
            + compressed
        )
        entry = {
            "file_size": len(wrapped),
            "extract_size": len(wrapped),
            "crc": cri_cpk_file_crc32(wrapped),
        }
        _cpk_payload, decoded, report = _decode_face_model_sample(
            wrapped, entry, {"EnableFileCrc": True}, 4096
        )
        self.assertEqual(decoded, payload)
        self.assertTrue(report["wesys"]["is_wesys"])
        self.assertTrue(report["model_magic"])

    def test_face_skeleton_and_animation_paths_are_candidates(self):
        for path in (
            "face_skel.frig",
            "common/anime/FoxAnim/Face/Animations/Base/test.gani",
            "common/character0/model/face/body_anim_skel.ask",
        ):
            self.assertTrue(classify_source_path(path), path)

    def test_unrelated_face_mesh_is_not_a_skeleton_or_animation_candidate(self):
        self.assertEqual(
            classify_source_path("common/character0/model/character/face/real/100013/face.model"),
            [],
        )

    def test_body_skeleton_path_is_a_candidate(self):
        self.assertIn(
            "source_extension",
            classify_source_path("common/character0/model/character/body/body.skl"),
        )


if __name__ == "__main__":
    unittest.main()
