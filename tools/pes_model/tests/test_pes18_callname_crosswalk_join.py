import csv
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_save_dpfile_audit import compare_callname_crosswalk


class CallnameCrosswalkJoinTests(unittest.TestCase):
    def test_compares_r_tokens_with_player_ids_and_commentary_references(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            crosswalk = root / "crosswalk.csv"
            with crosswalk.open("w", encoding="utf-8-sig", newline="") as stream:
                writer = csv.DictWriter(stream, fieldnames=[
                    "resource_token", "candidate_player_name",
                    "native_card_id_exact_unique", "native_catalog_exact_name_status",
                ])
                writer.writeheader()
                writer.writerow({
                    "resource_token": "R000123",
                    "candidate_player_name": "PLAYER TARGET",
                    "native_card_id_exact_unique": "88000001",
                    "native_catalog_exact_name_status": "unique_card_id",
                })
                writer.writerow({
                    "resource_token": "R000456",
                    "candidate_player_name": "PLAYER SOURCE",
                    "native_card_id_exact_unique": "",
                    "native_catalog_exact_name_status": "no_exact_match",
                })

            edit_data = {
                "players": [
                    {
                        "player_id": 123,
                        "commentary_name_id": 0xFFFFFFFF,
                        "name": "Player Target",
                    },
                    {
                        "player_id": 456,
                        "commentary_name_id": 123,
                        "name": "Player Source",
                    },
                ]
            }
            report = compare_callname_crosswalk(edit_data, crosswalk, root)
            self.assertEqual(report["crosswalk_row_count"], 2)
            self.assertEqual(report["resource_tokens_equal_to_edit_player_id"], 2)
            self.assertEqual(report["player_id_name_exact_matches"], 2)
            self.assertEqual(report["resource_tokens_equal_to_edit_commentary_reference"], 1)
            self.assertEqual(report["commentary_references_resolving_to_edit_player_id"], 1)
            self.assertEqual(report["commentary_target_name_exact_matches"], 1)
            self.assertTrue((root / report["join_csv"]).is_file())


if __name__ == "__main__":
    unittest.main()
