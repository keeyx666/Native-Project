#!/usr/bin/env python3
"""Build a conservative exact-name candidate crosswalk between callname tokens and X360 EDIT names.

This is a text-only discovery aid. It does not equate a resource token with a
PES18 player ID or commentary reference and never selects player-ID byte order.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
import re
import unicodedata
from collections import Counter, defaultdict
from pathlib import Path


TOKEN_RE = re.compile(r"^R[0-9]{6}$")


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def normalize_exact_name(value: str) -> str:
    value = unicodedata.normalize("NFKD", str(value))
    value = "".join(char for char in value if not unicodedata.combining(char))
    value = value.upper()
    value = re.sub(r"[^A-Z0-9 ]+", " ", value)
    return " ".join(value.split())


def build_alias_index(players: list[dict[str, str]]) -> dict[str, dict[str, dict]]:
    """Index normalized full and shirt names, deduplicating aliases per player."""
    aliases: dict[str, dict[str, dict]] = defaultdict(dict)
    for row in players:
        record_index = str(row.get("record_index", "")).strip()
        if not record_index:
            raise ValueError("X360 roster row is missing record_index")
        for field in ("name", "shirt_name"):
            normalized = normalize_exact_name(row.get(field, ""))
            if normalized:
                entry = aliases[normalized].setdefault(record_index, {
                    "record_index": record_index,
                    "name": row.get("name", ""),
                    "shirt_name": row.get("shirt_name", ""),
                    "raw_player_id_hex": row.get("raw_player_id_hex", ""),
                    "player_id_be_candidate": row.get("player_id_be_candidate", ""),
                    "player_id_le_candidate": row.get("player_id_le_candidate", ""),
                    "matched_fields": set(),
                })
                entry["matched_fields"].add(field)
    return aliases


def crosscheck_rows(
    callname_rows: list[dict[str, str]],
    roster_rows: list[dict[str, str]],
) -> tuple[list[dict[str, object]], dict[str, object]]:
    alias_index = build_alias_index(roster_rows)
    output = []
    status_counts: Counter[str] = Counter()
    field_counts: Counter[str] = Counter()
    tokens_seen: Counter[str] = Counter()

    for source in callname_rows:
        token = str(source.get("resource_token", "")).strip().upper()
        if not TOKEN_RE.fullmatch(token):
            status = "invalid_resource_token"
            candidate_names = []
            matches = []
        else:
            tokens_seen[token] += 1
            candidate_names = [
                part.strip()
                for part in str(source.get("candidate_player_name", "")).split("|")
                if part.strip()
            ]
            normalized_names = sorted({
                normalize_exact_name(name)
                for name in candidate_names
                if normalize_exact_name(name)
            })
            if not normalized_names:
                status = "empty_candidate_name"
                matches = []
            elif len(normalized_names) > 1:
                status = "source_name_conflict"
                matches = []
            else:
                found = alias_index.get(normalized_names[0], {})
                matches = [found[key] for key in sorted(found, key=lambda x: int(x))]
                if len(matches) == 1:
                    status = "unique_exact_name_candidate"
                elif len(matches) > 1:
                    status = "ambiguous_exact_name_candidates"
                else:
                    status = "no_exact_name_candidate"

        status_counts[status] += 1
        for match in matches:
            fields = sorted(match["matched_fields"])
            for field in fields:
                field_counts[field] += 1

        output.append({
            "resource_token": token,
            "candidate_player_name": " | ".join(candidate_names),
            "match_status": status,
            "exact_candidate_count": len(matches),
            "x360_record_indices": " | ".join(m["record_index"] for m in matches),
            "x360_player_names": " | ".join(m["name"] for m in matches),
            "x360_shirt_names": " | ".join(m["shirt_name"] for m in matches),
            "x360_raw_player_id_hex": " | ".join(m["raw_player_id_hex"] for m in matches),
            "player_id_be_candidates": " | ".join(m["player_id_be_candidate"] for m in matches),
            "player_id_le_candidates": " | ".join(m["player_id_le_candidate"] for m in matches),
            "matched_name_fields": " | ".join(
                ",".join(sorted(m["matched_fields"])) for m in matches
            ),
            "native_card_id_exact_unique": source.get("native_card_id_exact_unique", ""),
            "native_catalog_exact_name_status": source.get("native_catalog_exact_name_status", ""),
            "base_cue_occurrences": source.get("base_cue_occurrences", ""),
            "patch_cue_occurrences": source.get("patch_cue_occurrences", ""),
            "cue_mapping_status": source.get("cue_mapping_status", ""),
            "id_semantics_status": "not_established",
            "id_endianness_selected": "",
        })

    duplicate_tokens = sorted(token for token, count in tokens_seen.items() if count > 1)
    summary = {
        "status": "candidate_crosscheck_complete",
        "callname_token_rows": len(callname_rows),
        "x360_roster_rows": len(roster_rows),
        "unique_resource_tokens": len(tokens_seen),
        "duplicate_resource_tokens": duplicate_tokens,
        "match_status_counts": dict(sorted(status_counts.items())),
        "matched_field_occurrences": dict(sorted(field_counts.items())),
        "limitations": [
            "This is exact normalized text matching only; it does not prove that a resource token belongs to a player.",
            "Short surnames and shirt names can collide across multiple players; ambiguous rows remain unresolved.",
            "No numeric equality between R###### tokens, X360 player IDs, or commentary references is assumed.",
            "Both LE and BE player-ID candidates are included as metadata; byte order is not selected.",
            "No player attributes, team assignments, or transfer semantics are inferred.",
        ],
    }
    if duplicate_tokens:
        summary["status"] = "candidate_crosscheck_has_duplicate_tokens"
    return output, summary


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--callname-csv", type=Path, required=True)
    parser.add_argument("--x360-roster-csv", type=Path, required=True)
    parser.add_argument("--output-dir", type=Path, required=True)
    args = parser.parse_args()

    for source in (args.callname_csv, args.x360_roster_csv):
        if not source.is_file():
            raise SystemExit(f"input CSV not found: {source}")

    with args.callname_csv.open("r", encoding="utf-8-sig", newline="") as stream:
        callname_rows = list(csv.DictReader(stream))
    with args.x360_roster_csv.open("r", encoding="utf-8-sig", newline="") as stream:
        roster_rows = list(csv.DictReader(stream))

    rows, summary = crosscheck_rows(callname_rows, roster_rows)
    args.output_dir.mkdir(parents=True, exist_ok=True)
    csv_path = args.output_dir / "pes18-callname-x360-exact-name-candidates.csv"
    json_path = args.output_dir / "pes18-callname-x360-exact-name-candidates.json"

    fields = list(rows[0]) if rows else [
        "resource_token", "candidate_player_name", "match_status",
        "exact_candidate_count", "x360_record_indices", "x360_player_names",
        "x360_shirt_names", "x360_raw_player_id_hex", "player_id_be_candidates",
        "player_id_le_candidates", "matched_name_fields", "native_card_id_exact_unique",
        "native_catalog_exact_name_status", "base_cue_occurrences", "patch_cue_occurrences",
        "cue_mapping_status", "id_semantics_status", "id_endianness_selected",
    ]
    with csv_path.open("w", encoding="utf-8-sig", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)

    summary.update({
        "callname_csv": str(args.callname_csv),
        "callname_csv_sha256": sha256_file(args.callname_csv),
        "x360_roster_csv": str(args.x360_roster_csv),
        "x360_roster_csv_sha256": sha256_file(args.x360_roster_csv),
        "output_csv": csv_path.name,
    })
    json_path.write_text(json.dumps(summary, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps(summary, ensure_ascii=False))
    return 0 if summary["status"] == "candidate_crosscheck_complete" else 2


if __name__ == "__main__":
    raise SystemExit(main())
