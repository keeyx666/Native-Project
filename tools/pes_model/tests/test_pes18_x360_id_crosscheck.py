import csv
import tempfile
import unittest
from pathlib import Path

from tools.pes_model.pes18_x360_id_crosscheck import cross_check, write_verified_roster


def write_csv(path, headers, rows):
    with path.open("w", encoding="utf-8-sig", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=headers)
        writer.writeheader()
        writer.writerows(rows)


class Pes18X360IdCrosscheckTests(unittest.TestCase):
    def test_selects_big_endian_on_strong_appearance_match(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            roster, appearance = root / "roster.csv", root / "appearance.csv"
            write_csv(roster, ["player_id_le_candidate", "player_id_be_candidate"], [
                {"player_id_le_candidate": 1526726656, "player_id_be_candidate": 91},
                {"player_id_le_candidate": 65536, "player_id_be_candidate": 256},
                {"player_id_le_candidate": 16842752, "player_id_be_candidate": 257},
            ])
            write_csv(appearance, ["player_id"], [
                {"player_id": 91}, {"player_id": 256}, {"player_id": 257}
            ])
            report = cross_check(roster, appearance, "a" * 64)
            self.assertEqual(report["status"], "cross_checked")
            self.assertEqual(report["id_endianness_selected"], "big_endian")
            self.assertTrue(report["sequence_validation"]["big_endian_roster_strictly_increasing"])
            self.assertFalse(report["sequence_validation"]["little_endian_roster_strictly_increasing"])
            self.assertEqual(report["sources"]["appearance_cpk_sha256"], "a" * 64)

    def test_selects_big_endian_when_appearance_index_is_a_subset_of_roster(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            roster, appearance = root / "roster.csv", root / "appearance.csv"
            values = [250, 251] + list(range(256, 284))
            rows = [
                {
                    "player_id_le_candidate": int.from_bytes(value.to_bytes(4, "big"), "little"),
                    "player_id_be_candidate": value,
                }
                for value in values
            ]
            write_csv(roster, ["player_id_le_candidate", "player_id_be_candidate"], rows)
            write_csv(appearance, ["player_id"], [
                {"player_id": value} for value in values[:9]
            ] + [{"player_id": 5000}])
            report = cross_check(roster, appearance)
            self.assertEqual(report["status"], "cross_checked")
            self.assertEqual(report["id_endianness_selected"], "big_endian")
            self.assertEqual(report["big_endian_candidate"]["appearance_index_coverage"], 0.9)
            self.assertEqual(report["big_endian_candidate"]["roster_candidate_coverage"], 0.3)

    def test_does_not_select_on_weak_overlap(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            roster, appearance = root / "roster.csv", root / "appearance.csv"
            write_csv(roster, ["player_id_le_candidate", "player_id_be_candidate"], [
                {"player_id_le_candidate": 1526726656, "player_id_be_candidate": 91},
                {"player_id_le_candidate": 65536, "player_id_be_candidate": 256},
                {"player_id_le_candidate": 16842752, "player_id_be_candidate": 257},
            ])
            write_csv(appearance, ["player_id"], [
                {"player_id": 91}, {"player_id": 999999}, {"player_id": 888888}
            ])
            report = cross_check(roster, appearance)
            self.assertEqual(report["status"], "inconclusive")
            self.assertIsNone(report["id_endianness_selected"])

    def test_does_not_select_when_appearance_index_is_not_strictly_increasing(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            roster, appearance = root / "roster.csv", root / "appearance.csv"
            write_csv(roster, ["player_id_le_candidate", "player_id_be_candidate"], [
                {"player_id_le_candidate": 1526726656, "player_id_be_candidate": 91},
                {"player_id_le_candidate": 65536, "player_id_be_candidate": 256},
                {"player_id_le_candidate": 16842752, "player_id_be_candidate": 257},
            ])
            write_csv(appearance, ["player_id"], [
                {"player_id": 141}, {"player_id": 91}, {"player_id": 450}
            ])
            report = cross_check(roster, appearance)
            self.assertEqual(report["status"], "inconclusive")
            self.assertIsNone(report["id_endianness_selected"])

    def test_writes_selected_roster_with_explicit_verified_id_column(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            roster, output = root / "roster.csv", root / "verified.csv"
            write_csv(roster, [
                "record_index", "player_id_le_candidate", "player_id_be_candidate", "name"
            ], [
                {"record_index": 0, "player_id_le_candidate": 1526726656, "player_id_be_candidate": 91, "name": "A"},
                {"record_index": 1, "player_id_le_candidate": 2365587456, "player_id_be_candidate": 141, "name": "B"},
            ])
            write_verified_roster(roster, output, "big_endian", {91})
            with output.open("r", encoding="utf-8-sig", newline="") as stream:
                rows = list(csv.DictReader(stream))
            self.assertEqual([row["player_id_verified"] for row in rows], ["91", "141"])
            self.assertEqual([row["appearance_index_key_match"] for row in rows], ["True", "False"])


if __name__ == "__main__":
    unittest.main()
