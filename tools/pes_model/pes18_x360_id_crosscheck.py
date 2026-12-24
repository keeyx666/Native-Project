#!/usr/bin/env python3
"""Cross-check X360 EDIT ID byte order against a verified PES18 PlayerAppearance index.

The appearance file is a keyed asset index, not a complete player roster. The
decision therefore measures exact appearance-key coverage and sequence
consistency; roster coverage is reported but is not incorrectly required to
approach 100 percent.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
import re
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


def _strictly_increasing(values: list[int]) -> bool:
    return bool(values) and all(left < right for left, right in zip(values, values[1:]))


def _file_sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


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


def cross_check(
    roster_csv: Path,
    appearance_csv: Path,
    appearance_cpk_sha256: str | None = None,
) -> dict[str, object]:
    le_ids = _read_ids(roster_csv, "player_id_le_candidate")
    be_ids = _read_ids(roster_csv, "player_id_be_candidate")
    appearance_ids = _read_ids(appearance_csv, "player_id")
    if not le_ids or not be_ids or not appearance_ids:
        raise ValueError("one or more source CSVs contain no player IDs")
    if len(le_ids) != len(be_ids):
        raise ValueError("LE/BE candidate row counts differ in the EDIT identity CSV")
    if len(set(le_ids)) != len(le_ids) or len(set(be_ids)) != len(be_ids):
        raise ValueError("EDIT ID candidate sequence contains duplicate values")
    if len(set(appearance_ids)) != len(appearance_ids):
        raise ValueError("PlayerAppearance index contains duplicate IDs")
    if appearance_cpk_sha256 is not None and not re.fullmatch(r"[0-9a-fA-F]{64}", appearance_cpk_sha256):
        raise ValueError("appearance CPK SHA-256 must be exactly 64 hexadecimal characters")

    le = _metrics(le_ids, appearance_ids)
    be = _metrics(be_ids, appearance_ids)
    le_ratio = float(le["appearance_index_coverage"])
    be_ratio = float(be["appearance_index_coverage"])
    be_ordered = _strictly_increasing(be_ids)
    le_ordered = _strictly_increasing(le_ids)
    appearance_ordered = _strictly_increasing(appearance_ids)

    selected = None
    evidence = "insufficient_or_ambiguous"
    if (
        be_ordered
        and not le_ordered
        and appearance_ordered
        and be_ratio >= 0.90
        and le_ratio <= 0.01
        and be_ratio - le_ratio >= 0.90
    ):
        selected, evidence = "big_endian", "strong_exact_match_to_verified_PlayerAppearance_key_subset"
    elif (
        le_ordered
        and not be_ordered
        and appearance_ordered
        and le_ratio >= 0.90
        and be_ratio <= 0.01
        and le_ratio - be_ratio >= 0.90
    ):
        selected, evidence = "little_endian", "strong_exact_match_to_verified_PlayerAppearance_key_subset"

    return {
        "status": "cross_checked" if selected else "inconclusive",
        "id_endianness_selected": selected,
        "evidence": evidence,
        "thresholds": {
            "minimum_appearance_index_coverage": 0.90,
            "maximum_alternate_candidate_coverage": 0.01,
            "minimum_coverage_gap": 0.90,
            "require_selected_candidate_strictly_increasing": True,
            "require_alternate_candidate_not_strictly_increasing": True,
            "require_appearance_index_strictly_increasing": True,
            "roster_candidate_coverage_is_descriptive_not_a_gate": True,
        },
        "sequence_validation": {
            "big_endian_roster_strictly_increasing": be_ordered,
            "little_endian_roster_strictly_increasing": le_ordered,
            "appearance_index_strictly_increasing": appearance_ordered,
            "appearance_index_unique": len(set(appearance_ids)) == len(appearance_ids),
        },
        "sources": {
            "roster_csv": roster_csv.name,
            "roster_csv_sha256": _file_sha256(roster_csv),
            "appearance_index_csv": appearance_csv.name,
            "appearance_index_csv_sha256": _file_sha256(appearance_csv),
            "appearance_cpk_sha256": appearance_cpk_sha256.lower() if appearance_cpk_sha256 else None,
        },
        "little_endian_candidate": le,
        "big_endian_candidate": be,
        "limitations": [
            "This selects the numeric interpretation of the player-ID field for this tested X360 EDIT snapshot.",
            "PlayerAppearance.bin is an appearance-key index, not a complete player roster; roster_candidate_coverage is descriptive only.",
            "Unmatched appearance keys and roster IDs remain explicit and are not filled by proximity or name guessing.",
            "This does not validate player attributes, positions, skills, team assignments or transfers.",
            "The dt36 CPK hash must be verified against its pinned release manifest before treating this cross-check as source-authentic.",
        ],
    }


def write_verified_roster(
    source_csv: Path,
    destination: Path,
    selected_endianness: str,
    appearance_ids: set[int],
) -> None:
    candidate_column = (
        "player_id_be_candidate" if selected_endianness == "big_endian"
        else "player_id_le_candidate"
    )
    with source_csv.open("r", encoding="utf-8-sig", newline="") as source:
        reader = csv.DictReader(source)
        if not reader.fieldnames or candidate_column not in reader.fieldnames:
            raise ValueError(f"{source_csv} is missing {candidate_column!r}")
        fields = list(reader.fieldnames) + [
            "player_id_verified", "player_id_endianness", "appearance_index_key_match"
        ]
        rows = []
        for row in reader:
            player_id = int(row[candidate_column], 10)
            row["player_id_verified"] = player_id
            row["player_id_endianness"] = selected_endianness
            row["appearance_index_key_match"] = player_id in appearance_ids
            rows.append(row)

    destination.parent.mkdir(parents=True, exist_ok=True)
    with destination.open("w", encoding="utf-8-sig", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--roster-csv", type=Path, required=True)
    parser.add_argument("--appearance-csv", type=Path, required=True)
    parser.add_argument("--appearance-cpk-sha256")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--verified-roster-csv", type=Path)
    args = parser.parse_args()
    try:
        report = cross_check(
            args.roster_csv,
            args.appearance_csv,
            appearance_cpk_sha256=args.appearance_cpk_sha256,
        )
        if args.verified_roster_csv is not None:
            if report["id_endianness_selected"]:
                appearance_ids = set(_read_ids(args.appearance_csv, "player_id"))
                write_verified_roster(
                    args.roster_csv,
                    args.verified_roster_csv,
                    str(report["id_endianness_selected"]),
                    appearance_ids,
                )
                report["verified_roster_csv"] = args.verified_roster_csv.name
            else:
                args.verified_roster_csv.unlink(missing_ok=True)
                report["verified_roster_csv"] = None
    except (OSError, ValueError) as exc:
        report = {"status": "rejected", "error": str(exc), "id_endianness_selected": None}
        if args.verified_roster_csv is not None:
            args.verified_roster_csv.unlink(missing_ok=True)
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report))
        return 2

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": report["status"],
        "id_endianness_selected": report["id_endianness_selected"],
        "LE_appearance_coverage": report.get("little_endian_candidate", {}).get("appearance_index_coverage"),
        "BE_appearance_coverage": report.get("big_endian_candidate", {}).get("appearance_index_coverage"),
        "verified_roster_csv": report.get("verified_roster_csv"),
    }))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
