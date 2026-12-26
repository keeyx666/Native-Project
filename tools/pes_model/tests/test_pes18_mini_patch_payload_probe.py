import struct
import tempfile
import zlib
import unittest
from pathlib import Path
from unittest.mock import Mock, patch

from tools.pes_model.pes18_mini_patch_payload_probe import (
    ProbeError,
    TARGETS,
    decode_cpk_entry,
    decode_database_payload,
    decode_uniform_texture_payload,
    validate_database_variant_tables,
    probe_candidate_record_stride,
    inspect_nested_cpks,
    _inner_cpk_entry_reader,
    probe_payload_signature,
    summarize_cpk_report,
    summarize_evidence,
)


def make_crilayla_literal_payload(body: bytes) -> bytes:
    original_header = bytes([0xA5]) * 0x100
    bits = []
    for value in reversed(body):
        bits.append(0)
        bits.extend((value >> bit) & 1 for bit in range(7, -1, -1))
    chunks = []
    for start in range(0, len(bits), 8):
        part = bits[start:start + 8]
        value = 0
        for bit in part:
            value = (value << 1) | bit
        value <<= 8 - len(part)
        chunks.append(value)
    stream = bytes(reversed(chunks))
    return (
        b"CRILAYLA"
        + struct.pack("<II", len(body), len(stream))
        + stream
        + original_header
    )


class MiniPatchPayloadProbeTests(unittest.TestCase):
    def test_release_visual_targets_include_one_team_kit_descriptor_and_emblem_sample(self):
        expected = {
            ("PATCH/kit",
             "common/character0/model/character/uniform/team/100/100_DEF_1st_realUni.bin",
             "uniform-kit-descriptor-sample"),
            ("PATCH/kit",
             "common/character0/model/character/uniform/team/101/101_DEF_1st_realUni.bin",
             "uniform-kit-descriptor-sample"),
            ("PATCH/kit",
             "common/character0/model/character/uniform/team/101/101_CL_1st_realUni.bin",
             "uniform-kit-descriptor-sample"),
            ("PATCH/kit",
             "common/character0/model/character/uniform/texture/EPL_whi_back.dds",
             "uniform-kit-texture-sample"),
            ("PATCH/kit",
             "common/character0/model/character/uniform/texture/EPL_red_leg.dds",
             "uniform-kit-texture-sample"),
            ("PATCH/kit",
             "common/character0/model/character/uniform/texture/EPL_whi_name.dds",
             "uniform-kit-texture-sample"),
            ("PATCH/kit",
             "common/character0/model/character/uniform/texture/u0100p1.dds",
             "uniform-kit-texture-sample"),
            ("PATCH/kit",
             "common/character0/model/character/uniform/texture/u0100p2.dds",
             "uniform-kit-texture-sample"),
            ("PATCH/kit",
             "common/character0/model/character/uniform/texture/u0100g1.dds",
             "uniform-kit-texture-sample"),
            ("PATCH/kit",
             "common/character0/model/character/uniform/texture/u0101p1.dds",
             "uniform-kit-texture-sample"),
            ("PATCH/kit",
             "common/character0/model/character/uniform/texture/u0101p2.dds",
             "uniform-kit-texture-sample"),
            ("PATCH/kit",
             "common/character0/model/character/uniform/texture/u0101g1.dds",
             "uniform-kit-texture-sample"),
            ("PATCH/emblema",
             "common/render/symbol/emblemLc/emb_0001.png",
             "emblem-lc-payload-sample"),
            ("PATCH/emblema",
             "common/render/symbol/flag/emblem_0100_f.png",
             "club-team-flag-sample"),
            ("PATCH/emblema",
             "common/render/symbol/flag/emblem_0101_r.png",
             "club-team-flag-sample"),
        }
        observed = {
            (row["zip_member"], row["cpk_entry"], row["role"])
            for row in TARGETS
        }
        self.assertTrue(expected.issubset(observed))
        self.assertIn("PATCH/kit", {row["zip_member"] for row in TARGETS})
        self.assertIn("PATCH/emblema", {row["zip_member"] for row in TARGETS})

    def test_wesys_database_payload_is_decoded_before_record_stride_probe(self):
        decoded = b"x" * 384
        compressed = zlib.compress(decoded)
        wrapper = (
            bytes.fromhex("011081")
            + b"WESYS"
            + struct.pack(">II", len(compressed), len(decoded))
            + compressed
        )
        database_payload, details = decode_database_payload(wrapper)
        self.assertEqual(database_payload, decoded)
        self.assertEqual(details["status"], "decoded")
        self.assertEqual(
            probe_candidate_record_stride(database_payload, 192)["whole_records_if_unprefixed"],
            2,
        )

    def test_raw_database_payload_is_preserved_without_wesys_wrapper(self):
        payload = b"x" * 384
        database_payload, details = decode_database_payload(payload)
        self.assertEqual(database_payload, payload)
        self.assertEqual(details["status"], "not_wesys")

    def test_decodes_wesys_uniform_dds_and_checks_block_compressed_payload(self):
        width = height = 4
        payload_bytes = 16  # One 4x4 DXT5 block.
        dds = bytearray(128 + payload_bytes)
        dds[:4] = b"DDS "
        struct.pack_into("<I", dds, 4, 124)
        struct.pack_into("<6I", dds, 8, 0x000A1007, height, width, payload_bytes, 0, 1)
        struct.pack_into("<8I", dds, 76, 32, 0x4, int.from_bytes(b"DXT5", "little"), 0, 0, 0, 0, 0)
        struct.pack_into("<5I", dds, 108, 0x1000, 0, 0, 0, 0)
        compressed = zlib.compress(bytes(dds))
        wrapper = b"\x01\x10\x81WESYS" + struct.pack(">II", len(compressed), len(dds)) + compressed

        decoded, details = decode_uniform_texture_payload(wrapper)
        self.assertEqual(decoded, bytes(dds))
        self.assertEqual(details["status"], "decoded_and_validated")
        self.assertEqual(details["wrapper"], "wesys")
        self.assertEqual(details["dds"]["width"], 4)
        self.assertEqual(details["dds"]["height"], 4)
        self.assertEqual(details["dds"]["fourcc"], "DXT5")
        self.assertEqual(details["dds"]["payload_bytes"], 16)

    def test_decodes_valid_dds_with_complete_mip_chain(self):
        width = height = 4
        mip_payload = 16 + 16 + 16  # 4x4, 2x2, and 1x1 DXT5 block levels.
        dds = bytearray(128 + mip_payload)
        dds[:4] = b"DDS "
        struct.pack_into("<I", dds, 4, 124)
        struct.pack_into("<6I", dds, 8, 0x000A1007, height, width, 16, 0, 3)
        struct.pack_into("<8I", dds, 76, 32, 0x4, int.from_bytes(b"DXT5", "little"), 0, 0, 0, 0, 0)
        struct.pack_into("<5I", dds, 108, 0x1000, 0, 0, 0, 0)
        compressed = zlib.compress(bytes(dds))
        wrapper = b"\\x01\\x10\\x81WESYS" + struct.pack(">II", len(compressed), len(dds)) + compressed

        decoded, details = decode_uniform_texture_payload(wrapper)
        self.assertEqual(decoded, bytes(dds))
        self.assertEqual(details["dds"]["mip_count"], 3)
        self.assertEqual(details["dds"]["base_level_payload_bytes"], 16)
        self.assertEqual(details["dds"]["expected_mip_chain_payload_bytes"], mip_payload)
        self.assertEqual(details["dds"]["payload_bytes"], mip_payload)

    def test_accepts_raw_valid_dds_without_wesys_wrapper(self):
        dds = bytearray(144)
        dds[:4] = b"DDS "
        struct.pack_into("<I", dds, 4, 124)
        struct.pack_into("<6I", dds, 8, 0x000A1007, 4, 4, 16, 0, 1)
        struct.pack_into("<8I", dds, 76, 32, 0x4, int.from_bytes(b"DXT5", "little"), 0, 0, 0, 0, 0)
        struct.pack_into("<5I", dds, 108, 0x1000, 0, 0, 0, 0)
        decoded, details = decode_uniform_texture_payload(bytes(dds))
        self.assertEqual(decoded, bytes(dds))
        self.assertEqual(details["wrapper"], "raw")

    def test_rejects_wesys_texture_with_non_dds_decoded_payload(self):
        body = b"not a DDS texture"
        compressed = zlib.compress(body)
        wrapper = b"\x01\x10\x81WESYS" + struct.pack(">II", len(compressed), len(body)) + compressed
        with self.assertRaisesRegex(ProbeError, "does not contain a DDS header"):
            decode_uniform_texture_payload(wrapper)

    def test_rejects_dds_with_inconsistent_dxt5_payload_size(self):
        dds = bytearray(128 + 8)
        dds[:4] = b"DDS "
        struct.pack_into("<I", dds, 4, 124)
        struct.pack_into("<6I", dds, 8, 0x000A1007, 4, 4, 8, 0, 1)
        struct.pack_into("<8I", dds, 76, 32, 0x4, int.from_bytes(b"DXT5", "little"), 0, 0, 0, 0, 0)
        struct.pack_into("<5I", dds, 108, 0x1000, 0, 0, 0, 0)
        with self.assertRaisesRegex(ProbeError, "payload size mismatch"):
            decode_uniform_texture_payload(bytes(dds))

    def test_validates_decoded_player_team_and_assignment_tables(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            player = bytearray(192)
            struct.pack_into("<I", player, 8, 101)
            player[144:155] = b"Test Player"
            team = bytearray(1400)
            struct.pack_into("<I", team, 8, 200)
            team[24:31] = b"Test FC"
            assignment = struct.pack("<4I", 1, 101, 200, 0)
            (root / "player.bin").write_bytes(player)
            (root / "team.bin").write_bytes(team)
            (root / "assignment.bin").write_bytes(assignment)
            report = validate_database_variant_tables([
                {"zip_member": "PATCH/etc", "database_logical_key": "Player.bin", "output_file": "player.bin"},
                {"zip_member": "PATCH/etc", "database_logical_key": "Team.bin", "output_file": "team.bin"},
                {"zip_member": "PATCH/etc", "database_logical_key": "PlayerAssignment.bin", "output_file": "assignment.bin"},
            ], root)
            self.assertEqual(report["status"], "complete")
            row = report["variants"]["PATCH/etc"]
            self.assertEqual(row["status"], "schema_validated")
            self.assertEqual(row["player_table"]["record_count"], 1)
            self.assertEqual(row["team_table"]["record_count"], 1)
            self.assertEqual(row["player_assignment_table"]["record_count"], 1)
            self.assertEqual(row["assignment_cross_reference_status"], "valid")

    def test_reports_missing_assignment_without_rejecting_primary_database_tables(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            player = bytearray(192)
            struct.pack_into("<I", player, 8, 101)
            player[144:155] = b"Test Player"
            team = bytearray(1400)
            struct.pack_into("<I", team, 8, 200)
            team[24:31] = b"Test FC"
            (root / "player.bin").write_bytes(player)
            (root / "team.bin").write_bytes(team)
            report = validate_database_variant_tables([
                {"zip_member": "PATCH/nicho_fix", "database_logical_key": "Player.bin", "output_file": "player.bin"},
                {"zip_member": "PATCH/nicho_fix", "database_logical_key": "Team.bin", "output_file": "team.bin"},
            ], root)
            row = report["variants"]["PATCH/nicho_fix"]
            self.assertEqual(row["status"], "schema_validated")
            self.assertEqual(row["assignment_cross_reference_status"], "not_present_in_this_patch_group")

    def test_rejects_assignment_cross_references_that_do_not_exist(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            player = bytearray(192)
            struct.pack_into("<I", player, 8, 101)
            player[144:155] = b"Test Player"
            team = bytearray(1400)
            struct.pack_into("<I", team, 8, 200)
            team[24:31] = b"Test FC"
            (root / "player.bin").write_bytes(player)
            (root / "team.bin").write_bytes(team)
            (root / "assignment.bin").write_bytes(struct.pack("<4I", 1, 999, 200, 0))
            report = validate_database_variant_tables([
                {"zip_member": "PATCH/etc", "database_logical_key": "Player.bin", "output_file": "player.bin"},
                {"zip_member": "PATCH/etc", "database_logical_key": "Team.bin", "output_file": "team.bin"},
                {"zip_member": "PATCH/etc", "database_logical_key": "PlayerAssignment.bin", "output_file": "assignment.bin"},
            ], root)
            row = report["variants"]["PATCH/etc"]
            self.assertEqual(row["status"], "schema_validation_failed")
            self.assertIn("missing Player.bin IDs", row["error"])

    def test_candidate_record_stride_reports_remainder_without_schema_claim(self):
        exact = probe_candidate_record_stride(b"x" * 384, 192)
        self.assertEqual(exact["status"], "exact_stride_multiple")
        self.assertEqual(exact["whole_records_if_unprefixed"], 2)
        self.assertFalse(exact["schema_validated"])
        partial = probe_candidate_record_stride(b"x" * 389, 192)
        self.assertEqual(partial["status"], "not_evenly_divisible_raw_payload")
        self.assertEqual(partial["trailing_bytes_if_unprefixed"], 5)
        self.assertEqual(
            probe_candidate_record_stride(b"x", None)["status"],
            "not_checked_no_confirmed_stride",
        )

    def test_raw_payload_is_returned_without_codec_change(self):
        payload = b"body-skeleton"
        decoded, codec = decode_cpk_entry(
            payload, len(payload), max_output_bytes=1024
        )
        self.assertEqual(decoded, payload)
        self.assertEqual(codec, "raw")

    def test_crilayla_payload_is_decoded_to_exact_declared_size(self):
        payload = b"face-mesh-payload" * 10
        stored = make_crilayla_literal_payload(payload)
        decoded, codec = decode_cpk_entry(
            stored, len(payload) + 0x100, max_output_bytes=4096
        )
        self.assertEqual(decoded[:0x100], bytes([0xA5]) * 0x100)
        self.assertEqual(decoded[0x100:], payload)
        self.assertEqual(codec, "crilayla")

    def test_zlib_is_not_assumed_to_be_cpk_entry_compression(self):
        payload = b"not a CPK compression stream"
        stored = zlib.compress(payload)
        with self.assertRaisesRegex(ProbeError, "not CRILAYLA"):
            decode_cpk_entry(
                stored, len(payload), max_output_bytes=4096
            )

    def test_rejects_declared_output_over_configured_cap(self):
        with self.assertRaises(ProbeError):
            decode_cpk_entry(b"x", 4097, max_output_bytes=4096)

    def test_rejects_unknown_compressed_entry(self):
        with self.assertRaises(ProbeError):
            decode_cpk_entry(b"not-zlib", 32, max_output_bytes=1024)

    def test_inner_cpk_entry_reader_applies_validated_content_base(self):
        package = Mock()
        inner = {"name": "face.cpk"}
        package.read_entry_range.return_value = b"sample-bytes"
        read_entry, content_base = _inner_cpk_entry_reader(
            package, inner, 8192, {"ContentOffset": 1024, "TocOffset": 2048}
        )
        result = read_entry(64, 12)
        self.assertEqual(content_base, 1024)
        self.assertEqual(result, b"sample-bytes")
        package.read_entry_range.assert_called_once_with(inner, 1088, 12)

    def test_inner_cpk_entry_reader_rejects_adjusted_range_outside_source(self):
        package = Mock()
        read_entry, _ = _inner_cpk_entry_reader(
            package, {"name": "face.cpk"}, 8192,
            {"ContentOffset": 1024, "TocOffset": 2048},
        )
        with self.assertRaises(ProbeError):
            read_entry(7168, 1025)
        package.read_entry_range.assert_not_called()

    def test_summarizes_nested_cpk_and_animation_paths(self):
        report = {
            "directory_entries": [
                {
                    "path": "common/face/face.cpk",
                    "file_size": 120,
                    "extract_size": 120,
                    "file_offset": 1000,
                    "id": 1,
                },
                {
                    "path": "common/anime/demo.gani",
                    "file_size": 40,
                    "extract_size": 40,
                    "file_offset": 1120,
                    "id": 2,
                },
            ]
        }
        summary = summarize_cpk_report(report)
        self.assertEqual(summary["nested_cpk_count"], 1)
        self.assertEqual(summary["nested_cpk_candidates"][0]["path"], "common/face/face.cpk")
        self.assertEqual(summary["skeleton_clip_count"], 1)
        self.assertEqual(summary["skeleton_clip_candidates"][0]["path"], "common/anime/demo.gani")

    def test_summarize_cpk_report_retains_model_and_skeleton_candidates(self):
        report = {
            "header_values": {"CpkMode": 3},
            "directory_entries": [
                {
                    "path": "face_high_x360.model",
                    "file_size": 100,
                    "extract_size": 100,
                    "file_offset": 300,
                    "id": 10,
                },
                {
                    "path": "face_skel.ask",
                    "file_size": 200,
                    "extract_size": 200,
                    "file_offset": 500,
                    "id": 11,
                },
                {
                    "path": "face_anim.gani",
                    "file_size": 300,
                    "extract_size": 300,
                    "file_offset": 700,
                    "id": 12,
                },
            ],
        }
        summary = summarize_cpk_report(report)
        self.assertEqual(summary["model_asset_count"], 2)
        self.assertEqual(
            [row["path"] for row in summary["model_asset_candidates"]],
            ["face_high_x360.model", "face_skel.ask"],
        )
        self.assertEqual(summary["skeleton_clip_count"], 2)
        self.assertEqual(
            [row["path"] for row in summary["skeleton_clip_candidates"]],
            ["face_skel.ask", "face_anim.gani"],
        )

    def test_non_wesys_payload_is_not_assumed_to_be_encrypted(self):
        result = probe_payload_signature(bytes.fromhex("05d39cb93466009d4be7ceec81032a48"))
        self.assertEqual(result["classification"], "unrecognized_header")
        self.assertFalse(result["wesys_marker_at_offset_3"])

    def test_wesys_materialset_wrapper_is_identified_without_calling_it_geometry(self):
        payload = b'<materialset name="sample"/>'
        compressed = zlib.compress(payload)
        wrapped = (
            bytes(3) + b"WESYS"
            + struct.pack(">II", len(compressed), len(payload))
            + compressed
        )
        result = probe_payload_signature(wrapped)
        self.assertEqual(result["classification"], "wesys_materialset_xml")
        self.assertEqual(result["decoded_size_bytes"], len(payload))

    def test_nested_entry_without_cpk_magic_is_reported_as_opaque(self):
        payload = bytes.fromhex("80dbbff5f334bf70")
        row = {
            "path": "common/face/player.cpk",
            "file_size": len(payload),
            "extract_size": len(payload),
            "file_offset": 512,
        }
        result = inspect_nested_cpks(
            lambda offset, length: payload[offset - 512:offset - 512 + length],
            [row],
            display_name="face.cpk",
            total_budget=1024,
        )
        self.assertEqual(result["nested_cpk_opaque_no_marker_count"], 1)
        self.assertEqual(result["children"][0]["status"], "opaque_no_cpk_marker")
        self.assertEqual(result["embedded_cpk_marker_total"], 0)

    def test_evidence_summary_marks_unresolved_payload_and_nested_children_partial(self):
        evidence = summarize_evidence([
            {
                "status": "parsed",
                "selected_payloads": [
                    {"status": "extracted"},
                    {"status": "decode_failed"},
                ],
                "nested_cpk_probe": {
                    "children": [
                        {"status": "opaque_non_cpk_magic"},
                        {"status": "partial"},
                        {"status": "parsed"},
                    ]
                },
            }
        ])
        self.assertEqual(evidence["status"], "partial")
        self.assertEqual(evidence["selected_payload_count"], 2)
        self.assertEqual(evidence["selected_payload_extracted_count"], 1)
        self.assertEqual(evidence["selected_payload_unresolved_count"], 1)
        self.assertEqual(evidence["nested_cpk_count"], 3)
        self.assertEqual(evidence["nested_cpk_opaque_no_marker_count"], 1)
        self.assertEqual(evidence["nested_cpk_partial_count"], 1)
        self.assertEqual(evidence["nested_cpk_parsed_count"], 1)

    def test_evidence_summary_accepts_a_valid_embedded_cpk_after_prefix(self):
        evidence = summarize_evidence([
            {
                "status": "parsed",
                "selected_payloads": [{"status": "extracted"}],
                "nested_cpk_probe": {
                    "children": [
                        {
                            "status": "embedded_cpk_parsed",
                            "marker_count": 3,
                            "embedded_cpk_parsed_count": 1,
                            "embedded_cpk_partial_count": 0,
                            "marker_scan_truncated": False,
                        }
                    ]
                },
            }
        ])
        self.assertEqual(evidence["status"], "complete")
        self.assertEqual(evidence["nested_cpk_parsed_count"], 1)
        self.assertEqual(evidence["nested_cpk_opaque_no_marker_count"], 0)
        self.assertEqual(evidence["unresolved_nested_cpk_count"], 0)

    def test_evidence_summary_keeps_embedded_marker_without_usable_toc_partial(self):
        evidence = summarize_evidence([
            {
                "status": "parsed",
                "selected_payloads": [{"status": "extracted"}],
                "nested_cpk_probe": {
                    "children": [
                        {
                            "status": "partial",
                            "marker_count": 1,
                            "embedded_cpk_parsed_count": 0,
                            "embedded_cpk_partial_count": 1,
                            "marker_scan_truncated": False,
                        }
                    ]
                },
            }
        ])
        self.assertEqual(evidence["status"], "partial")
        self.assertEqual(evidence["nested_cpk_partial_count"], 1)
        self.assertEqual(evidence["unresolved_nested_cpk_count"], 2)

    def test_evidence_summary_is_complete_only_when_every_selected_payload_and_child_is_resolved(self):
        evidence = summarize_evidence([
            {
                "status": "parsed",
                "selected_payloads": [{"status": "extracted"}],
                "nested_cpk_probe": {"children": [{"status": "parsed"}]},
            }
        ])
        self.assertEqual(evidence["status"], "complete")
        self.assertEqual(evidence["unresolved_member_count"], 0)
        self.assertEqual(evidence["unresolved_nested_cpk_count"], 0)

    def test_inspects_a_bounded_nested_cpk_and_reports_child_clip(self):
        payload = b"0123456789abcdefg" + b"CPK " + bytes(range(1, 80))
        stored = payload
        row = {
            "path": "common/face/face_assets.cpk",
            "file_size": len(stored),
            "extract_size": len(payload),
            "file_offset": 2048,
        }
        fake_child_report = {
            "header_values": {"CpkMode": 3},
            "directory_entries": [
                {
                    "path": "common/anime/face/sample.gani",
                    "file_size": 64,
                    "extract_size": 64,
                    "file_offset": 4096,
                }
            ],
        }
        with patch(
            "tools.pes_model.pes18_mini_patch_payload_probe.inventory_cpk_reader",
            return_value=fake_child_report,
        ), patch(
            "tools.pes_model.pes18_mini_patch_payload_probe.has_usable_cpk_directory",
            return_value=True,
        ) as usable:
            result = inspect_nested_cpks(
                lambda offset, length: stored[offset - 2048:offset - 2048 + length],
                [row],
                display_name="face.cpk",
                total_budget=1024,
            )
        self.assertEqual(result["nested_cpk_count"], 1)
        self.assertEqual(result["nested_cpk_parsed_count"], 1)
        child = result["children"][0]
        self.assertEqual(child["status"], "embedded_cpk_parsed")
        self.assertEqual(child["codec"], "raw")
        self.assertEqual(child["marker_count"], 1)
        self.assertEqual(child["marker_offsets"], [17])
        self.assertEqual(child["embedded_cpk_parsed_count"], 1)
        candidate = child["candidates"][0]
        self.assertEqual(candidate["status"], "parsed")
        self.assertEqual(candidate["directory_entry_count"], 1)
        self.assertEqual(candidate["skeleton_clip_count"], 1)
        self.assertEqual(candidate["extension_counts"], {".gani": 1})
        usable.assert_called_once_with(fake_child_report)


if __name__ == "__main__":
    unittest.main()
