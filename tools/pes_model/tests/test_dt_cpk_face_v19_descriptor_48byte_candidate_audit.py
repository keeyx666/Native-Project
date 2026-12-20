import sys, unittest, zlib, struct
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from dt_cpk_face_v19_descriptor_48byte_candidate_audit import inspect_raw, GROUP_STARTS, EXPECTED_DESCRIPTOR, EXPECTED_RECORDS


def fixture_payload():
    b = bytearray(188848)
    struct.pack_into(">8I", b, 0x50, *EXPECTED_DESCRIPTOR)
    for off, words in zip(EXPECTED_DESCRIPTOR[4:], EXPECTED_RECORDS):
        struct.pack_into(">7I", b, off, *words)
    struct.pack_into(">14H", b, 0xAD8, 0,0,0,0,9,3,4,7,1,2,8,0,5,6)
    for start in GROUP_STARTS:
        for row in range(3):
            # Unit XYZ vector and a distinct fourth component.
            struct.pack_into(">4f", b, start + row*16, 1.0, 0.0, 0.0, float(row))
    return bytes(b)


def wrap(payload):
    packed = zlib.compress(payload)
    return b"\\x01\\x10\\x01WESYS" + len(packed).to_bytes(4, "big") + len(payload).to_bytes(4, "big") + packed


class FaceV19Descriptor48ByteAuditTests(unittest.TestCase):
    def test_complete_sample_and_descriptor_links(self):
        result = inspect_raw(wrap(fixture_payload()), "fixture")
        self.assertTrue(result["model_complete"])
        self.assertTrue(result["descriptor_matches_observed_v19_directory"])
        self.assertTrue(result["descriptor_records_match_observed_pattern"])
        self.assertTrue(result["all_18_xyz_norms_near_one"])
        self.assertEqual(len(result["six_48_byte_groups"]), 6)

    def test_truncated_tail_keeps_prefix_only_status(self):
        payload = fixture_payload() + bytes(range(256)) * 500
        raw = wrap(payload)
        result = inspect_raw(raw[:-100], "truncated-fixture")
        self.assertTrue(result["prefix_region_bounded"])
        self.assertFalse(result["model_complete"])
        self.assertEqual(result["status"], "prefix_region_audited")

    def test_trailing_zlib_data_does_not_count_as_complete(self):
        raw = wrap(fixture_payload()) + b"trailing"
        result = inspect_raw(raw, "trailing-fixture")
        self.assertFalse(result["model_complete"])
        self.assertGreater(result["zlib_unused_data_bytes"], 0)

    def test_wrong_descriptor_pattern_is_reported_not_reinterpreted(self):
        b = bytearray(fixture_payload())
        struct.pack_into(">I", b, 0x60, 0x211)
        result = inspect_raw(wrap(bytes(b)), "wrong-directory")
        self.assertFalse(result["descriptor_matches_observed_v19_directory"])


if __name__ == "__main__":
    unittest.main()
