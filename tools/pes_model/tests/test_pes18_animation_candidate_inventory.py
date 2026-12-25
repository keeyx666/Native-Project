import hashlib
import struct
import unittest
import zlib

from tools.pes_model.pes18_animation_candidate_inventory import (
    inspect_payload,
    probe_header,
)
from tools.pes_model.pes18_x360_database_extract import cri_cpk_file_crc32


def make_wesys(payload: bytes) -> bytes:
    compressed = zlib.compress(payload)
    return (
        b"\x00\x00\x00WESYS"
        + struct.pack(">II", len(compressed), len(payload))
        + compressed
    )


class AnimationCandidateInventoryTests(unittest.TestCase):
    def test_plain_bin_payload_is_only_unclassified(self):
        payload = b"\x10\x20\x30\x40This is a sample PES payload"
        result = inspect_payload(payload, len(payload), 1024)
        self.assertEqual(result["status"], "decoded_for_header_inventory")
        self.assertEqual(result["classification"], "unclassified_bin_payload")
        self.assertNotIn("is_animation", result)
        self.assertEqual(result["decoded_sha256"], hashlib.sha256(payload).hexdigest())

    def test_wesys_wrapper_is_decoded_and_header_preserved(self):
        payload = b"MOT?" + bytes(range(64)) + b"track_sample_left_arm"
        wrapper = make_wesys(payload)
        result = inspect_payload(wrapper, len(wrapper), 4096)
        self.assertEqual(result["status"], "decoded_for_header_inventory")
        self.assertEqual(result["wesys_decode"]["status"], "decoded")
        self.assertEqual(result["decoded_sha256"], hashlib.sha256(payload).hexdigest())
        self.assertEqual(result["header_probe"]["first_4_ascii"], "MOT?")
        self.assertEqual(result["classification"], "unclassified_bin_payload")

    def test_malformed_wesys_is_rejected_not_promoted(self):
        malformed = b"\x00\x00\x00WESYS" + struct.pack(">II", 20, 100) + b"bad"
        result = inspect_payload(malformed, len(malformed), 4096)
        self.assertEqual(result["status"], "wesys_decode_rejected")
        self.assertEqual(result["wesys_decode"]["status"], "rejected")
        self.assertEqual(result["classification"], "unclassified_bin_payload")

    def test_compressed_cpk_entry_must_have_crilayla_signature(self):
        result = inspect_payload(b"not-a-valid-wrapper", 100, 4096)
        self.assertEqual(result["status"], "cpk_decode_rejected")
        self.assertEqual(result["classification"], "unclassified_bin_payload")

    def test_enabled_cpk_file_crc_must_match_stored_payload(self):
        payload = b"verified source binary"
        crc = cri_cpk_file_crc32(payload)
        result = inspect_payload(
            payload, len(payload), 1024, toc_crc=crc, crc_enabled=True
        )
        self.assertEqual(result["cpk_crc"]["status"], "matched")
        self.assertEqual(result["status"], "decoded_for_header_inventory")

    def test_enabled_cpk_file_crc_mismatch_is_fail_closed(self):
        payload = b"tampered source binary"
        crc = cri_cpk_file_crc32(payload) ^ 1
        result = inspect_payload(
            payload, len(payload), 1024, toc_crc=crc, crc_enabled=True
        )
        self.assertEqual(result["cpk_crc"]["status"], "mismatch")
        self.assertEqual(result["status"], "cpk_crc_rejected")
        self.assertNotIn("decoded_sha256", result)

    def test_probe_collects_header_tokens_but_does_not_interpret_them(self):
        result = probe_header(b"xxxxANIMxxxx body.skl sk_chest")
        self.assertIn("ANIM", result["known_token_hits_in_first_128_bytes"])
        self.assertIn("body.skl sk_chest", " ".join(result["printable_ascii_strings"]))


if __name__ == "__main__":
    unittest.main()
