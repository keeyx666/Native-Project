import csv
import json
import tempfile
import unittest
import zipfile
from pathlib import Path

from tools.pesdb_release_pack import PackError, build_pack, read_mappings

COLUMNS = ["game_player_id", "game_player_serial", "pesdb_card_id", "player_name", "source_url", "evidence", "verification_status", "verified_at"]


def row(game_id="12345", serial="7", provider="123456", name="Example Player", status="verified"):
    return {"game_player_id": game_id, "game_player_serial": serial, "pesdb_card_id": provider,
            "player_name": name, "source_url": f"https://pesdb.net/efootball/players/example-{provider}",
            "evidence": "Nama dan klub dicocokkan pada halaman pemain PESDB.",
            "verification_status": status, "verified_at": "2026-12-24"}


class PesdbReleasePackTests(unittest.TestCase):
    def write_csv(self, path, rows):
        with path.open("w", newline="", encoding="utf-8") as f:
            w = csv.DictWriter(f, fieldnames=COLUMNS)
            w.writeheader(); w.writerows(rows)

    def write_crosswalk(self, root, game_id="12345", serial=7, name="Example Player"):
        roster = root / "squad_registry.json"
        names = root / "player_names.tsv"
        roster.write_text(json.dumps({"players": [
            {"player_id": game_id, "serial": serial, "name": None}
        ]}), encoding="utf-8")
        names.write_text(f"{game_id}\t{name}\n", encoding="utf-8")
        return roster, names

    def test_crosswalk_requires_exact_roster_pair_and_player_name(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td); source = root / "mappings.csv"
            self.write_csv(source, [row()])
            roster, names = self.write_crosswalk(root)
            self.assertEqual(1, len(read_mappings(source, roster, names)))

            wrong_serial = root / "wrong-serial.json"
            wrong_serial.write_text(json.dumps({"players": [
                {"player_id": "12345", "serial": 8, "name": None}
            ]}), encoding="utf-8")
            with self.assertRaises(PackError):
                read_mappings(source, wrong_serial, names)

            wrong_names = root / "wrong-names.tsv"
            wrong_names.write_text("12345\tDifferent Player\n", encoding="utf-8")
            with self.assertRaisesRegex(PackError, "player_names.tsv"):
                read_mappings(source, roster, wrong_names)

    def test_checked_in_production_mappings_match_current_roster_crosswalk(self):
        root = Path(__file__).resolve().parents[2]
        rows = read_mappings(
            root / "data/pesdb/mappings.csv",
            root / "app/src/main/assets/players/squad_registry.json",
            root / "app/src/main/assets/player_names.tsv",
        )
        self.assertGreaterEqual(len(rows), 10)

    def test_builds_versioned_pack_with_manifest_checksum(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td); source = root / "mappings.csv"; output = root / "pack.zip"
            self.write_csv(source, [row()])
            result = build_pack(source, output, "1.2.3", generated_at="2026-12-24T00:00:00Z")
            self.assertEqual(1, result["mapping_count"])
            with zipfile.ZipFile(output) as z:
                manifest = json.loads(z.read("pesdb/manifest.json"))
                mappings = json.loads(z.read("pesdb/mappings.json"))
            self.assertEqual("1.2.3", manifest["dataset_version"])
            self.assertEqual(1, manifest["mapping_count"])
            self.assertEqual("123456", mappings["mappings"][0]["pesdb_card_id"])

    def test_rejects_duplicate_internal_identity_and_duplicate_provider_id(self):
        with tempfile.TemporaryDirectory() as td:
            source = Path(td) / "m.csv"
            self.write_csv(source, [row(), row(name="Duplicate")])
            with self.assertRaisesRegex(PackError, r"game_player_id \+ serial"):
                read_mappings(source)
            self.write_csv(source, [row(), row(game_id="12346", serial="8")])
            with self.assertRaisesRegex(PackError, "pesdb_card_id dipakai"):
                read_mappings(source)

    def test_rejects_unverified_or_mismatched_source_identity(self):
        with tempfile.TemporaryDirectory() as td:
            source = Path(td) / "m.csv"
            self.write_csv(source, [row(status="candidate")])
            with self.assertRaisesRegex(PackError, "verified"):
                read_mappings(source)
            bad = row(); bad["source_url"] = "https://pesdb.net/efootball/players/example-654321"
            self.write_csv(source, [bad])
            with self.assertRaisesRegex(PackError, "tidak mengandung"):
                read_mappings(source)

    def test_refuses_empty_mapping_dataset(self):
        with tempfile.TemporaryDirectory() as td:
            source = Path(td) / "m.csv"
            self.write_csv(source, [])
            with self.assertRaisesRegex(PackError, "kosong"):
                read_mappings(source)

    def test_rejects_unmapped_or_malformed_photos(self):
        with tempfile.TemporaryDirectory() as td:
            root = Path(td); source = root / "m.csv"; photos = root / "photos"
            photos.mkdir(); (photos / "999999.png").write_bytes(b"\x89PNG\r\n\x1a\n" + b"x")
            self.write_csv(source, [row()])
            with self.assertRaisesRegex(PackError, "tidak memiliki mapping"):
                build_pack(source, root / "out.zip", "1.0.0", photos)
            (photos / "999999.png").unlink()
            (photos / "123456.png").write_bytes(b"not png")
            with self.assertRaisesRegex(PackError, "tidak cocok"):
                build_pack(source, root / "out.zip", "1.0.0", photos)


if __name__ == "__main__":
    unittest.main()
