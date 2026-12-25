import struct
import zlib
import unittest

from tools.pes_model.pes18_facebonepoint_100117_anchor_audit import (
    FaceBonePointAuditError,
    crosscheck_head_stream_pairing,
    crosscheck_named_points,
    decode_common_facehi_wesys,
    decode_facebonepoint_wesys,
    parse_facebonepoint_payload,
)


def make_payload():
    counts = [1] * 26 + [2] * 4 + [1400]
    names = [f"bone_{i}" for i in range(26)]
    names += [f"eyelid_{i}_2" for i in range(4)] + ["sk_head"]
    payload = bytearray(19456)
    struct.pack_into(">3I", payload, 0, 12, 31, 24)
    strings_cursor = 12 + 31 * 24
    name_offsets = []
    for name in names:
        encoded = name.encode("ascii") + b"\0"
        name_offsets.append(strings_cursor)
        payload[strings_cursor:strings_cursor + len(encoded)] = encoded
        strings_cursor += len(encoded)

    cursor = (strings_cursor + 15) & ~15
    for row, (count, name_offset) in enumerate(zip(counts, name_offsets)):
        stream_values = [list(range(count)), [1.0] * count, list(range(count))]
        pointers = []
        for field, values in enumerate(stream_values):
            cursor = (cursor + 15) & ~15
            pointers.append(cursor)
            if field == 1:
                struct.pack_into(">" + "f" * count, payload, cursor, *values)
            else:
                struct.pack_into(">" + "I" * count, payload, cursor, *values)
            cursor += count * 4
        struct.pack_into(
            ">6I", payload, 12 + row * 24,
            count, name_offset, pointers[0], pointers[1], 0, pointers[2],
        )
    if cursor > len(payload):
        raise AssertionError("synthetic payload exceeds declared 19,456-byte length")
    return bytes(payload)


def wrap_wesys(payload):
    compressed = zlib.compress(payload)
    return (
        b"\x01\x10\x01WESYS"
        + len(compressed).to_bytes(4, "big")
        + len(payload).to_bytes(4, "big")
        + compressed
    )


class FaceBonePoint100117AnchorAuditTests(unittest.TestCase):
    def test_decodes_strict_wesys_wrapper(self):
        payload = make_payload()
        self.assertEqual(decode_facebonepoint_wesys(wrap_wesys(payload)), payload)

    def test_decodes_strict_common_facehi_wesys_wrapper(self):
        payload = make_payload()
        self.assertEqual(decode_common_facehi_wesys(wrap_wesys(payload)), payload)

    def test_head_stream_candidate_pairing_beats_random_control_without_claiming_semantics(self):
        source_positions = [
            (float(index), float(index * index), float(index % 3))
            for index in range(20)
        ]
        target_positions = [
            (x + 0.01, y - 0.02, z + 0.03)
            for x, y, z in source_positions
        ]
        indices = list(range(20))
        report = crosscheck_head_stream_pairing(
            indices, indices, source_positions, target_positions,
            seed=2026, iterations=1000,
        )
        self.assertTrue(report["stream_a_candidate_index_domain"]["all_indices_in_range"])
        self.assertTrue(report["stream_c_candidate_index_domain"]["all_indices_in_range"])
        self.assertEqual(report["candidate_stream_a_source_domain"]["unique_index_count"], 20)
        self.assertEqual(report["candidate_stream_c_target_domain"]["unique_index_count"], 20)
        self.assertLess(
            report["paired_position_distance_in_raw_model_space"]["rms"],
            report["random_permutation_control"]["median_rms"],
        )
        self.assertTrue(report["candidate_pairing_beats_all_random_controls"])
        self.assertFalse(report["semantics_verified"])

    def test_named_point_streams_can_be_checked_in_separate_model_contexts(self):
        parsed = parse_facebonepoint_payload(make_payload())
        descriptor = parsed["descriptors"][:1]
        descriptor[0]["stream_a_u32"][0] = 1
        descriptor[0]["stream_c_u32"][0] = 2
        identity = (1.0, 0.0, 0.0, 0.0,
                    0.0, 1.0, 0.0, 0.0,
                    0.0, 0.0, 1.0, 0.0)
        common = crosscheck_named_points(
            descriptor, ["bone_0"], {"bone_0": identity},
            [(9.0, 0.0, 0.0), (0.0, 0.0, 0.0), (8.0, 0.0, 0.0)],
        )
        player = crosscheck_named_points(
            descriptor, ["bone_0"], {"bone_0": identity},
            [(7.0, 0.0, 0.0), (6.0, 0.0, 0.0), (0.0, 0.0, 0.0)],
        )
        self.assertEqual(common["stream_a_matches_within_5e_5"], 1)
        self.assertEqual(common["stream_c_matches_within_5e_5"], 0)
        self.assertEqual(player["stream_a_matches_within_5e_5"], 0)
        self.assertEqual(player["stream_c_matches_within_5e_5"], 1)

    def test_head_stream_candidate_pairing_rejects_out_of_range_indices(self):
        with self.assertRaisesRegex(FaceBonePointAuditError, "common FACE mesh-0 range"):
            crosscheck_head_stream_pairing(
                [2], [0],
                [(0.0, 0.0, 0.0), (1.0, 0.0, 0.0)],
                [(0.0, 0.0, 0.0)],
            )

    def test_rejects_wesys_declared_length_mismatch(self):
        raw = bytearray(wrap_wesys(make_payload()))
        raw[12:16] = (123).to_bytes(4, "big")
        with self.assertRaises(FaceBonePointAuditError):
            decode_facebonepoint_wesys(bytes(raw))

    def test_parses_exact_31_descriptor_point_count_profile(self):
        report = parse_facebonepoint_payload(make_payload())
        self.assertEqual(report["descriptor_count"], 31)
        self.assertEqual(
            report["point_count_profile"],
            {
                "one_point_descriptors": 26,
                "two_point_descriptors": 4,
                "head_1400_point_descriptors": 1,
            },
        )
        self.assertTrue(report["stream_intervals_non_overlapping"])
        self.assertTrue(report["all_stream_pointers_16_byte_aligned"])
        self.assertTrue(report["all_stream_b_weights_finite_and_unit_interval"])
        self.assertEqual(report["descriptors"][0]["raw_name"], "bone_0")

    def test_rejects_overlapping_point_streams(self):
        payload = bytearray(make_payload())
        first = struct.unpack_from(">6I", payload, 12)
        struct.pack_into(">I", payload, 12 + 12, first[2])
        with self.assertRaisesRegex(FaceBonePointAuditError, "streams overlap"):
            parse_facebonepoint_payload(bytes(payload))

    def test_rejects_changed_descriptor_point_count(self):
        payload = bytearray(make_payload())
        struct.pack_into(">I", payload, 12, 2)
        with self.assertRaisesRegex(FaceBonePointAuditError, "point count"):
            parse_facebonepoint_payload(bytes(payload))

    def test_named_point_streams_crosscheck_against_inverse_face_matrices(self):
        parsed = parse_facebonepoint_payload(make_payload())
        descriptors = parsed["descriptors"]
        palette = [f"bone_{i}" for i in range(26)]
        identity = (1.0, 0.0, 0.0, 0.0,
                    0.0, 1.0, 0.0, 0.0,
                    0.0, 0.0, 1.0, 0.0)
        report = crosscheck_named_points(
            descriptors,
            palette,
            {name: identity for name in palette},
            [(0.0, 0.0, 0.0)] * 1400,
        )
        self.assertEqual(report["matrix_name_match_count"], 26)
        self.assertEqual(report["exact_name_match_count"], 26)
        self.assertEqual(report["either_stream_matches_within_5e_5"], 26)
        self.assertEqual(report["stream_a_matches_within_5e_5"], 26)
        self.assertEqual(report["stream_c_matches_within_5e_5"], 26)
        self.assertEqual(report["nearest_mesh0_vertex_matches_within_5e_5"], 26)

    def test_reports_nearest_vertex_without_rewriting_stream_candidates(self):
        parsed = parse_facebonepoint_payload(make_payload())
        descriptors = parsed["descriptors"][:1]
        descriptors[0]["stream_a_u32"][0] = 2
        descriptors[0]["stream_c_u32"][0] = 2
        palette = ["bone_0"]
        identity = (1.0, 0.0, 0.0, 0.0,
                    0.0, 1.0, 0.0, 0.0,
                    0.0, 0.0, 1.0, 0.0)
        report = crosscheck_named_points(
            descriptors,
            palette,
            {"bone_0": identity},
            [(1.0, 0.0, 0.0), (0.0, 0.0, 0.0), (0.009, 0.0, 0.0)],
        )
        row = report["per_descriptor"][0]
        self.assertEqual(row["nearest_mesh0_vertex_index"], 1)
        self.assertEqual(row["nearest_mesh0_vertex_distance"], 0.0)
        self.assertEqual(row["nearest_vertex_index_delta_from_stream_a"], -1)
        self.assertEqual(row["nearest_vertex_index_delta_from_stream_c"], -1)
        self.assertEqual(
            row["stream_point_comparisons"]["stream_a_u32"]["vertex_index_candidate"], 2
        )
        self.assertEqual(descriptors[0]["stream_a_u32"], [2])
        self.assertEqual(report["nearest_mesh0_vertex_matches_within_5e_5"], 1)

    def test_preserves_a_named_outlier_without_forcing_a_match(self):
        parsed = parse_facebonepoint_payload(make_payload())
        descriptors = parsed["descriptors"]
        # Move both candidate IDs for bone_0 outside the 1,400-vertex mesh.
        descriptors[0]["stream_a_u32"][0] = 1500
        descriptors[0]["stream_c_u32"][0] = 1500
        palette = [f"bone_{i}" for i in range(26)]
        identity = (1.0, 0.0, 0.0, 0.0,
                    0.0, 1.0, 0.0, 0.0,
                    0.0, 0.0, 1.0, 0.0)
        report = crosscheck_named_points(
            descriptors,
            palette,
            {name: identity for name in palette},
            [(0.0, 0.0, 0.0)] * 1400,
        )
        self.assertEqual(report["matrix_name_match_count"], 26)
        self.assertEqual(report["either_stream_matches_within_5e_5"], 25)
        row = report["per_descriptor"][0]
        self.assertEqual(row["raw_name"], "bone_0")
        self.assertFalse(row["best_stream_within_5e_5"])
        self.assertIsNone(row["best_stream_distance"])


if __name__ == "__main__":
    unittest.main()
