import unittest
import zlib

from tools.pes_model.pes18_x360_database_extract import (
    DatabaseExtractError,
    cri_crc32,
    cri_cpk_file_crc32,
    cpk_content_base,
    cpk_crc_metadata,
    cpk_crc_report_fields,
    decode_wesys_payload,
    cpk_entry_absolute_range,
    cpk_entry_offset_candidates,
    safe_database_relative_path,
    select_pesdb_bin_entries,
    select_validated_cpk_candidate,
)


class CriCrc32Tests(unittest.TestCase):
    def test_matches_cri_cpk_crc_algorithm_and_empty_payload_sentinel(self):
        self.assertEqual(cri_crc32(b""), 0xFFFFFFFE)
        self.assertEqual(cri_crc32(b"abc"), 0xFC9392D9)
        self.assertEqual(cri_crc32(b"Player database sample"), 0xA797AF9B)
        self.assertEqual(cri_cpk_file_crc32(b""), 0xFFFFFFFE)
        self.assertEqual(cri_cpk_file_crc32(b"abc"), 0xAB4277D6)


class CpkCrcReportFieldTests(unittest.TestCase):
    def test_maps_nested_diagnostics_to_stable_report_fields(self):
        diagnostics = {
            "zlib_crc32_cpk_stored": "11223344",
            "zlib_crc32_cpk_decoded": "22334455",
            "cri_crc32_cpk_stored_seed0": "33445566",
            "cri_cpk_file_crc32_seed_file_size": "33445567",
            "cri_crc32_cpk_decoded": "44556677",
            "zlib_crc32_wesys_decoded": "55667788",
            "cri_crc32_wesys_decoded": "66778899",
        }
        fields = cpk_crc_report_fields(diagnostics)
        self.assertEqual(fields["stored_crc32"], "11223344")
        self.assertEqual(fields["decoded_crc32"], "22334455")
        self.assertEqual(fields["stored_cri_crc32"], "33445566")
        self.assertEqual(fields["stored_cri_file_crc32"], "33445567")
        self.assertEqual(fields["decoded_cri_crc32"], "44556677")
        self.assertEqual(fields["wesys_decoded_crc32"], "55667788")
        self.assertEqual(fields["wesys_decoded_cri_crc32"], "66778899")

    def test_rejects_incomplete_crc_diagnostics(self):
        with self.assertRaises(DatabaseExtractError):
            cpk_crc_report_fields({"zlib_crc32_cpk_stored": "11223344"})



class CpkCandidateSelectionTests(unittest.TestCase):
    @staticmethod
    def candidate(**overrides):
        value = {
            "basis": "content_offset_plus_file_offset",
            "toc_crc_match": True,
            "stored_cri_file_crc32": "AB4277D6",
            "_stored": b"abc",
            "_decoded": b"decoded",
        }
        value.update(overrides)
        return value

    def test_requires_file_size_seeded_crc_match_when_enabled(self):
        candidate = self.candidate(toc_crc_match=False)
        with self.assertRaisesRegex(DatabaseExtractError, "CRC mismatch"):
            select_validated_cpk_candidate([candidate], crc_enabled=True)

    def test_rejects_wesys_decode_failure_as_payload_candidate(self):
        failed = {
            "basis": "content_offset_plus_file_offset",
            "status": "wesys_decode_rejected",
            "error": "WESYS size mismatch",
        }
        with self.assertRaisesRegex(DatabaseExtractError, "found 0"):
            select_validated_cpk_candidate([failed], crc_enabled=True)

    def test_rejects_candidate_without_payload_bytes(self):
        candidate = {
            "basis": "content_offset_plus_file_offset",
            "toc_crc_match": True,
        }
        with self.assertRaisesRegex(DatabaseExtractError, "no validated payload bytes"):
            select_validated_cpk_candidate([candidate], crc_enabled=True)

    def test_allows_crc_absent_only_when_file_crc_is_disabled(self):
        candidate = self.candidate(toc_crc_match=None)
        self.assertIs(
            select_validated_cpk_candidate([candidate], crc_enabled=False),
            candidate,
        )

    def test_requires_exactly_one_spec_defined_candidate(self):
        candidate = self.candidate()
        other = self.candidate(absolute_offset=123)
        with self.assertRaisesRegex(DatabaseExtractError, "found 2"):
            select_validated_cpk_candidate([candidate, other], crc_enabled=True)


class CpkCrcMetadataTests(unittest.TestCase):
    def test_reports_crc_control_fields_and_hashes_binary_crc_table(self):
        metadata = cpk_crc_metadata({
            "ContentOffset": 0x800,
            "ContentSize": 0x1000,
            "TocOffset": 0x2000,
            "TocSize": 0x400,
            "EnableFileCrc": 1,
            "CrcMode": 0,
            "CrcTable": b"\x01\x02\x03",
        })
        self.assertEqual(metadata["EnableFileCrc"], 1)
        self.assertEqual(metadata["CrcMode"], 0)
        self.assertEqual(metadata["ContentOffset"], 0x800)
        self.assertEqual(metadata["CrcTable"]["length"], 3)
        self.assertEqual(metadata["CrcTable"]["prefix_hex"], "010203")
        self.assertEqual(
            metadata["CrcTable"]["sha256"],
            "039058c6f2c0cb492c533b0a4d14ef77cc0f78abccced5287d84a1a2011cfb81",
        )



class WesysPayloadTests(unittest.TestCase):
    def test_decodes_pes18_big_endian_wesys_zlib_container(self):
        plain = b"PES18 WESYS database sample" * 40
        packed = zlib.compress(plain)
        container = (
            b"\x01\x10\x81WESYS"
            + len(packed).to_bytes(4, "big")
            + len(plain).to_bytes(4, "big")
            + packed
        )
        decoded, metadata = decode_wesys_payload(container)
        self.assertEqual(decoded, plain)
        self.assertEqual(metadata["format"], "wesys_zlib")
        self.assertTrue(metadata["is_wesys"])
        self.assertEqual(metadata["flags_hex"], "011081")
        self.assertEqual(metadata["compressed_size"], len(packed))
        self.assertEqual(metadata["uncompressed_size"], len(plain))
        self.assertEqual(metadata["zlib_header_hex"], packed[:2].hex())

    def test_passes_through_non_wesys_payloads(self):
        payload = b"plain binary data"
        decoded, metadata = decode_wesys_payload(payload)
        self.assertEqual(decoded, payload)
        self.assertFalse(metadata["is_wesys"])

    def test_rejects_bad_size_and_oversized_wesys_payloads(self):
        plain = b"bounded"
        packed = zlib.compress(plain)
        bad_size = b"\x01\x10\x81WESYS" + (len(packed) + 1).to_bytes(4, "big") + len(plain).to_bytes(4, "big") + packed
        with self.assertRaises(DatabaseExtractError):
            decode_wesys_payload(bad_size)
        good = b"\x01\x10\x81WESYS" + len(packed).to_bytes(4, "big") + len(plain).to_bytes(4, "big") + packed
        with self.assertRaises(DatabaseExtractError):
            decode_wesys_payload(good, max_output_size=len(plain) - 1)

    def test_rejects_truncated_or_wrong_length_zlib_stream(self):
        plain = b"payload"
        packed = zlib.compress(plain)
        truncated = b"\x01\x10\x81WESYS" + (len(packed) - 1).to_bytes(4, "big") + len(plain).to_bytes(4, "big") + packed[:-1]
        with self.assertRaises(DatabaseExtractError):
            decode_wesys_payload(truncated)
        wrong_size = b"\x01\x10\x81WESYS" + len(packed).to_bytes(4, "big") + (len(plain) + 1).to_bytes(4, "big") + packed
        with self.assertRaises(DatabaseExtractError):
            decode_wesys_payload(wrong_size)



class SafeDatabasePathTests(unittest.TestCase):
    def test_accepts_exact_relative_database_path(self):
        self.assertEqual(
            safe_database_relative_path("common/etc/pesdb/Player.bin").as_posix(),
            "common/etc/pesdb/Player.bin",
        )

    def test_rejects_absolute_traversal_and_noncanonical_paths(self):
        for value in (
            "/common/etc/pesdb/Player.bin",
            "../common/etc/pesdb/Player.bin",
            "common/../etc/pesdb/Player.bin",
            "common//etc/pesdb/Player.bin",
            "common/./etc/pesdb/Player.bin",
        ):
            with self.subTest(value=value):
                with self.assertRaises(DatabaseExtractError):
                    safe_database_relative_path(value)


class CpkEntryBoundsTests(unittest.TestCase):
    def test_uses_validated_minimum_content_and_toc_offset_basis(self):
        header = {"ContentOffset": 0x1000, "TocOffset": 0x800}
        entry = {"file_offset": 0x200, "file_size": 0x40, "extract_size": 0x80}
        self.assertEqual(cpk_content_base(header, 0x4000), 0x800)
        self.assertEqual(cpk_entry_absolute_range(header, entry, 0x4000), (0xA00, 0x40, 0x80))

    def test_rejects_missing_and_out_of_bounds_offsets(self):
        with self.assertRaises(DatabaseExtractError):
            cpk_content_base({"ContentOffset": 100}, 1000)
        with self.assertRaises(DatabaseExtractError):
            cpk_entry_absolute_range(
                {"ContentOffset": 900, "TocOffset": 850},
                {"file_offset": 200, "file_size": 100, "extract_size": 100},
                1000,
            )


class CpkOffsetCandidateTests(unittest.TestCase):
    def test_returns_bounded_offset_interpretations_without_guessing(self):
        header = {"ContentOffset": 2048, "TocOffset": 45476352}
        entry = {"file_offset": 42956288, "file_size": 936932, "extract_size": 936932}
        self.assertEqual(
            cpk_entry_offset_candidates(header, entry, 45491576),
            [
                ("file_offset_absolute", 42956288, 936932, 936932),
                ("content_offset_plus_file_offset", 42958336, 936932, 936932),
                ("file_offset_minus_content_offset", 42954240, 936932, 936932),
            ],
        )

    def test_rejects_offsets_that_cross_the_toc_or_leave_file(self):
        header = {"ContentOffset": 2048, "TocOffset": 4096}
        entry = {"file_offset": 4000, "file_size": 200, "extract_size": 200}
        with self.assertRaises(DatabaseExtractError):
            cpk_entry_offset_candidates(header, entry, 5000)


class DatabasePathSelectionTests(unittest.TestCase):
    def test_selects_all_pesdb_bin_variants_but_not_uniform_team_assets(self):
        rows = [
            {"path": "common/etc/pesdb/Player.Bin"},
            {"path": "common/etc/pesdb/PlayerAssignment.bin"},
            {"path": "common/etc/pesdb/Team.bin"},
            {"path": "common/etc/pesdb/Player4.Bin"},
            {"path": "common/etc/pesdb/Team4.bin"},
            {"path": "common/character0/model/character/uniform/team/1026/Team.bin"},
        ]
        selected = select_pesdb_bin_entries(rows)
        self.assertEqual(
            [path.name for path, _row in selected],
            ["Player.Bin", "PlayerAssignment.bin", "Team.bin", "Player4.Bin", "Team4.bin"],
        )


if __name__ == "__main__":
    unittest.main()
