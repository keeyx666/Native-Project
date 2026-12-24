"""Regression coverage for conservative callname-to-X360 name candidates."""

import unittest

from tools.pes_model.pes18_callname_x360_name_crosscheck import (
    crosscheck_rows,
    normalize_exact_name,
)


class CallnameX360ExactNameCrosscheckTests(unittest.TestCase):
    def setUp(self):
        self.roster = [
            {
                "record_index": "0",
                "name": "Park Ji-sung",
                "shirt_name": "PARK JI SUNG",
                "raw_player_id_hex": "0000448d",
                "player_id_be_candidate": "17549",
                "player_id_le_candidate": "2365587456",
            },
            {
                "record_index": "1",
                "name": "Y. ENDŌ",
                "shirt_name": "ENDO",
                "raw_player_id_hex": "400000fa",
                "player_id_be_candidate": "1073742074",
                "player_id_le_candidate": "4194304064",
            },
            {
                "record_index": "2",
                "name": "Y. ENDO",
                "shirt_name": "ENDO",
                "raw_player_id_hex": "40003ca1",
                "player_id_be_candidate": "1073757345",
                "player_id_le_candidate": "2705064000",
            },
            {
                "record_index": "3",
                "name": "Lautaro Valenti",
                "shirt_name": "L. VALENTI",
                "raw_player_id_hex": "0000005b",
                "player_id_be_candidate": "91",
                "player_id_le_candidate": "1526726656",
            },
        ]

    def test_normalization_removes_diacritics_punctuation_and_case(self):
        self.assertEqual(normalize_exact_name("Y. Endō"), "Y ENDO")
        self.assertEqual(normalize_exact_name("  PARK-JI   SUNG "), "PARK JI SUNG")

    def test_unique_exact_name_candidate_is_retained_with_both_id_candidates(self):
        rows, summary = crosscheck_rows(
            [{
                "resource_token": "R000557",
                "candidate_player_name": "PARK JI SUNG",
                "native_card_id_exact_unique": "88033407929774",
                "native_catalog_exact_name_status": "unique_card_id",
                "base_cue_occurrences": "12",
                "patch_cue_occurrences": "12",
                "cue_mapping_status": "cue_token_match",
            }],
            self.roster,
        )
        self.assertEqual(rows[0]["match_status"], "unique_exact_name_candidate")
        self.assertEqual(rows[0]["x360_record_indices"], "0")
        self.assertEqual(rows[0]["x360_raw_player_id_hex"], "0000448d")
        self.assertEqual(rows[0]["player_id_be_candidates"], "17549")
        self.assertEqual(rows[0]["player_id_le_candidates"], "2365587456")
        self.assertEqual(rows[0]["id_semantics_status"], "not_established")
        self.assertEqual(rows[0]["id_endianness_selected"], "")
        self.assertEqual(summary["match_status_counts"]["unique_exact_name_candidate"], 1)

    def test_ambiguous_surname_is_not_forced_to_one_player(self):
        rows, _ = crosscheck_rows(
            [{"resource_token": "R000250", "candidate_player_name": "ENDO"}],
            self.roster,
        )
        self.assertEqual(rows[0]["match_status"], "ambiguous_exact_name_candidates")
        self.assertEqual(rows[0]["exact_candidate_count"], 2)
        self.assertEqual(rows[0]["x360_record_indices"], "1 | 2")

    def test_unmatched_name_remains_unmatched(self):
        rows, _ = crosscheck_rows(
            [{"resource_token": "R999999", "candidate_player_name": "NOT IN ROSTER"}],
            self.roster,
        )
        self.assertEqual(rows[0]["match_status"], "no_exact_name_candidate")
        self.assertEqual(rows[0]["exact_candidate_count"], 0)
        self.assertEqual(rows[0]["x360_raw_player_id_hex"], "")

    def test_multiple_source_names_are_marked_as_conflict(self):
        rows, _ = crosscheck_rows(
            [{"resource_token": "R000557", "candidate_player_name": "Park Ji-sung | ENDO"}],
            self.roster,
        )
        self.assertEqual(rows[0]["match_status"], "source_name_conflict")
        self.assertEqual(rows[0]["exact_candidate_count"], 0)

    def test_duplicate_resource_tokens_are_reported(self):
        rows, summary = crosscheck_rows(
            [
                {"resource_token": "R000557", "candidate_player_name": "PARK JI SUNG"},
                {"resource_token": "R000557", "candidate_player_name": "PARK JI SUNG"},
            ],
            self.roster,
        )
        self.assertEqual(len(rows), 2)
        self.assertEqual(summary["duplicate_resource_tokens"], ["R000557"])
        self.assertEqual(summary["status"], "candidate_crosscheck_has_duplicate_tokens")


if __name__ == "__main__":
    unittest.main()
