import csv
import tempfile
import unittest
from pathlib import Path
from tools.pes_model.pes18_x360_id_crosscheck import cross_check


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
                {"player_id_le_candidate": 2365587456, "player_id_be_candidate": 141},
                {"player_id_le_candidate": 3254845440, "player_id_be_candidate": 450},
            ])
            write_csv(appearance, ["player_id"], [{"player_id": 91}, {"player_id": 141}, {"player_id": 450}])
            report = cross_check(roster, appearance)
            self.assertEqual(report["status"], "cross_checked")
            self.assertEqual(report["id_endianness_selected"], "big_endian")

    def test_does_not_select_on_weak_overlap(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            roster, appearance = root / "roster.csv", root / "appearance.csv"
            write_csv(roster, ["player_id_le_candidate", "player_id_be_candidate"], [
                {"player_id_le_candidate": 1526726656, "player_id_be_candidate": 91},
                {"player_id_le_candidate": 2365587456, "player_id_be_candidate": 141},
                {"player_id_le_candidate": 3254845440, "player_id_be_candidate": 450},
            ])
            write_csv(appearance, ["player_id"], [{"player_id": 91}, {"player_id": 999999}, {"player_id": 888888}])
            report = cross_check(roster, appearance)
            self.assertEqual(report["status"], "inconclusive")
            self.assertIsNone(report["id_endianness_selected"])


if __name__ == "__main__":
    unittest.main()
