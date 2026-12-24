#!/usr/bin/env python3
"""Cross-check X360 EDIT ID byte order against a PES18 PlayerAppearance index."""
from __future__ import annotations
import argparse
import csv
import json
from pathlib import Path


def _read_ids(path: Path, column: str) -> list[int]:
    values = []
    with path.open("r", encoding="utf-8-sig", newline="") as stream:
        reader = csv.DictReader(stream)
        if not reader.fieldnames or column not in reader.fieldnames:
            raise ValueError(f"{path} is missing required CSV column {column!r}")
        for line, row in enumerate(reader, start=2):
            value = (row.get(column) or "").strip()
            if not value:
                continue
            try:
                parsed = int(value, 10)
            except ValueError as exc:
                raise ValueError(f"invalid {column} at {path}:{line}: {value!r}") from exc
            if not 0 <= parsed <= 0xFFFFFFFF:
                raise ValueError(f"{column} outside uint32 at {path}:{line}: {parsed}")
            values.append(parsed)
    return values


def _metrics(candidate_ids: list[int], appearance_ids: list[int]) -> dict[str, object]:
    roster = set(candidate_ids)
    appearance = set(appearance_ids)
    overlap = roster & appearance
    return {
        "roster_candidate_unique_count": len(roster),
        "appearance_index_unique_count": len(appearance),
        "overlap_count": len(overlap),
        "appearance_index_coverage": round(len(overlap) / len(appearance), 6) if appearance else 0.0,
        "roster_candidate_coverage": round(len(overlap) / len(roster), 6) if roster else 0.0,
        "appearance_ids_missing_from_roster": len(appearance - roster),
        "roster_ids_missing_from_appearance_index": len(roster - appearance),
    }


def cross_check(roster_csv: Path, appearance_csv: Path) -> dict[str, object]:
    le_ids = _read_ids(roster_csv, "player_id_le_candidate")
    be_ids = _read_ids(roster_csv, "player_id_be_candidate")
    appearance_ids = _read_ids(appearance_csv, "player_id")
    if not le_ids or not be_ids or not appearance_ids:
        raise ValueError("one or more source CSVs contain no player IDs")
    le = _metrics(le_ids, appearance_ids)
    be = _metrics(be_ids, appearance_ids)
    le_ratio = float(le["appearance_index_coverage"])
    be_ratio = float(be["appearance_index_coverage"])
    selected = None
    evidence = "insufficient_or_ambiguous"
    if be_ratio >= 0.95 and float(be["roster_candidate_coverage"]) >= 0.90 and le_ratio <= 0.01 and be_ratio - le_ratio >= 0.90:
        selected, evidence = "big_endian", "strong_match_to_PlayerAppearance.bin_index"
    elif le_ratio >= 0.95 and float(le["roster_candidate_coverage"]) >= 0.90 and be_ratio <= 0.01 and le_ratio - be_ratio >= 0.90:
        selected, evidence = "little_endian", "strong_match_to_PlayerAppearance.bin_index"
    return {
        "status": "cross_checked" if selected else "inconclusive",
        "id_endianness_selected": selected,
        "evidence": evidence,
        "thresholds": {
            "minimum_appearance_index_coverage": 0.95,
            "minimum_roster_candidate_coverage": 0.90,
            "maximum_alternate_candidate_coverage": 0.01,
            "minimum_coverage_gap": 0.90,
        },
        "sources": {"roster_csv": roster_csv.name, "appearance_index_csv": appearance_csv.name},
        "little_endian_candidate": le,
        "big_endian_candidate": be,
        "limitations": [
            "This resolves only the numeric byte order for IDs in the tested source pair.",
            "It does not validate statistics, positions, skills, teams or transfers.",
            "The appearance index must come from a verified PES18 CPK whose hash is retained separately.",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--roster-csv", type=Path, required=True)
    parser.add_argument("--appearance-csv", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = cross_check(args.roster_csv, args.appearance_csv)
    except (OSError, ValueError) as exc:
        report = {"status": "rejected", "error": str(exc), "id_endianness_selected": None}
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report))
        return 0
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": report["status"],
        "id_endianness_selected": report["id_endianness_selected"],
        "LE_appearance_coverage": report["little_endian_candidate"]["appearance_index_coverage"],
        "BE_appearance_coverage": report["big_endian_candidate"]["appearance_index_coverage"],
    }))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
