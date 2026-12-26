import csv
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from pes18_x360_phase400_source_extract import (
    Phase400SourceError,
    plan_extractions,
    safe_relative_path,
    source_inventory_rows,
)


def row(path, size=8, offset=0):
    return {
        "path_obj": safe_relative_path(path),
        "file_size": size,
        "extract_size": size,
        "file_offset": offset,
        "absolute_offset": offset + 100,
        "sha256_stored": "a" * 64,
    }


def expected_rows():
    return (
        [row(f"g{i}.gani", offset=i * 8) for i in range(181)]
        + [row("a.ask", offset=2000), row("b.ask", offset=2008), row("s.frig", offset=2016)]
    )


def toc_rows(rows):
    return [
        {
            "path": r["path_obj"].as_posix(),
            "file_size": r["file_size"],
            "extract_size": r["extract_size"],
            "file_offset": r["file_offset"],
        }
        for r in rows
    ]


class Phase400SourceExtractTests(unittest.TestCase):
    def test_rejects_parent_traversal_and_absolute_paths(self):
        for value in ("../face.gani", "/face.gani", "common/../face.gani", "common\\\\face.gani"):
            with self.subTest(value=value):
                with self.assertRaises(Phase400SourceError):
                    safe_relative_path(value)

    def test_inventory_filter_keeps_only_face_animation_sources(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "inventory.csv"
            fields = ["path", "file_size", "extract_size", "file_offset", "absolute_offset", "sha256_stored"]
            rows = []
            for index in range(181):
                rows.append({
                    "path": f"common/anime/FoxAnim/Face/Animations/Base/{index}.gani",
                    "file_size": 8, "extract_size": 8, "file_offset": index * 8,
                    "absolute_offset": 2048 + index * 8, "sha256_stored": "a" * 64,
                })
            for name, suffix, offset in (("anim", "ask", 2000), ("render", "ask", 2008), ("rig", "frig", 2016)):
                rows.append({
                    "path": f"common/anime/FoxAnim/Face/CharacterAssets/{name}.{suffix}",
                    "file_size": 8, "extract_size": 8, "file_offset": offset,
                    "absolute_offset": 2048 + offset, "sha256_stored": "b" * 64,
                })
            rows.extend([
                {"path": "common/anime/FoxAnim/Hand/hand.gani", "file_size": 8,
                 "extract_size": 8, "file_offset": 1, "absolute_offset": 2049,
                 "sha256_stored": "c" * 64},
                {"path": "common/anime/FoxAnim/Body/body.ask", "file_size": 8,
                 "extract_size": 8, "file_offset": 2, "absolute_offset": 2050,
                 "sha256_stored": "d" * 64},
            ])
            with path.open("w", newline="", encoding="utf-8") as stream:
                writer = csv.DictWriter(stream, fieldnames=fields)
                writer.writeheader()
                writer.writerows(rows)
            selected = source_inventory_rows(path)
            self.assertEqual(len(selected), 184)
            self.assertEqual(sum(row["path_obj"].suffix == ".gani" for row in selected), 181)
            self.assertEqual(sum(row["path_obj"].suffix == ".ask" for row in selected), 2)
            self.assertEqual(sum(row["path_obj"].suffix == ".frig" for row in selected), 1)

    def test_plan_requires_exact_pinned_source_counts(self):
        rows = [row("a.ask"), row("b.frig")]
        toc = toc_rows(rows)
        with self.assertRaisesRegex(Phase400SourceError, "source counts differ"):
            plan_extractions(rows, toc, 10000, 100)

    def test_plan_rejects_duplicate_toc_paths(self):
        rows = expected_rows()
        toc = toc_rows(rows)
        toc.append(dict(toc[0]))
        with self.assertRaisesRegex(Phase400SourceError, "duplicate CPK TOC path"):
            plan_extractions(rows, toc, 10000, 100)

    def test_plan_validates_all_184_pinned_ranges(self):
        rows = expected_rows()
        plan = plan_extractions(rows, toc_rows(rows), 10000, 100)
        self.assertEqual(len(plan), 184)
        self.assertEqual(sum(x["suffix"] == ".gani" for x in plan), 181)
        self.assertEqual(sum(x["suffix"] == ".ask" for x in plan), 2)
        self.assertEqual(sum(x["suffix"] == ".frig" for x in plan), 1)

    def test_plan_rejects_toc_offset_mismatch(self):
        rows = expected_rows()
        toc = toc_rows(rows)
        toc[-1] = dict(toc[-1], file_offset=9999)
        with self.assertRaisesRegex(Phase400SourceError, "differs from PHASE399"):
            plan_extractions(rows, toc, 20000, 100)

    def test_plan_rejects_out_of_bounds_archive_ranges(self):
        rows = expected_rows()
        with self.assertRaisesRegex(Phase400SourceError, "outside pinned CPK"):
            plan_extractions(rows, toc_rows(rows), 2100, 100)


if __name__ == "__main__":
    unittest.main()
