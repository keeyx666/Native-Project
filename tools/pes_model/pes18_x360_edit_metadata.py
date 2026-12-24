#!/usr/bin/env python3
"""Inventory verified PES18 X360 EDIT manager, competition, stadium and team-index tables.

Only fixed-size fields with a stable byte interpretation are decoded. Competition
names and the competition-entry sequence are exported as candidates/raw order;
no undocumented league/division grouping is inferred.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
from collections import Counter
from pathlib import Path

HEADER_SIZE = 0x7C
TEAM_COUNT_OFFSET = 0x64
TEAM_TABLE_OFFSET = 0x3C3E5C
TEAM_RECORD_SIZE = 0x1E0
TEAM_RESERVED_MARKER = 0x0003FFFF

MANAGER_OFFSET = 0x40A35C
MANAGER_RECORD_SIZE = 0x58
MANAGER_RECORD_COUNT = 850
MANAGER_NAME_OFFSET = 0x09
MANAGER_NAME_SIZE = 79

COMPETITION_OFFSET = 0x41C78C
COMPETITION_RECORD_SIZE = 0x7C
COMPETITION_RECORD_COUNT = 50
COMPETITION_NAME_CANDIDATE_OFFSET = 0x0E
COMPETITION_NAME_CANDIDATE_SIZE = COMPETITION_RECORD_SIZE - COMPETITION_NAME_CANDIDATE_OFFSET
UNUSED_32BIT_MARKER = 0xFFFF0000

STADIUM_OFFSET = 0x41DFC4
STADIUM_RECORD_SIZE = 0x80
STADIUM_RECORD_COUNT = 45
STADIUM_NAME_OFFSET = 0x04
STADIUM_NAME_SIZE = 124

OPAQUE_OFFSET = 0x41F644
OPAQUE_RECORD_SIZE = 0x84
OPAQUE_RECORD_COUNT = 2500

TEAM_ROSTER_OFFSET = 0x46FF54
TEAM_ROSTER_RECORD_SIZE = 0xA4
TEAM_ROSTER_RECORD_COUNT = 600
COMPETITION_ENTRY_OFFSET = 0x487FB4
COMPETITION_ENTRY_RECORD_SIZE = 4
COMPETITION_ENTRY_COUNT = 752
MAX_INPUT_BYTES = 64 * 1024 * 1024


class EditMetadataFormatError(ValueError):
    pass


def _u32(data: bytes, offset: int, label: str) -> int:
    if offset < 0 or offset + 4 > len(data):
        raise EditMetadataFormatError(f"{label} outside input at 0x{offset:X}")
    return int.from_bytes(data[offset:offset + 4], "big")


def _decode_name(raw: bytes, label: str, index: int) -> str:
    value = raw.split(b"\0", 1)[0]
    try:
        return value.decode("utf-8", "strict").strip()
    except UnicodeDecodeError as exc:
        raise EditMetadataFormatError(f"invalid UTF-8 in {label} record {index}: {exc}") from exc


def _section_hash(data: bytes, offset: int, size: int) -> str:
    return hashlib.sha256(data[offset:offset + size]).hexdigest()


def parse_x360_edit_metadata(data: bytes) -> dict:
    if not isinstance(data, (bytes, bytearray)):
        raise TypeError("input must be bytes")
    if len(data) > MAX_INPUT_BYTES:
        raise EditMetadataFormatError(f"input exceeds {MAX_INPUT_BYTES} byte safety limit")
    if len(data) < HEADER_SIZE:
        raise EditMetadataFormatError("EDIT payload shorter than 0x7C-byte header")

    team_count = int.from_bytes(data[TEAM_COUNT_OFFSET:TEAM_COUNT_OFFSET + 2], "big")
    player_count = int.from_bytes(data[0x60:0x62], "big")
    if not 1 <= player_count <= 21000:
        raise EditMetadataFormatError(f"invalid Player count {player_count}")
    if not 1 <= team_count <= 750:
        raise EditMetadataFormatError(f"invalid Team count {team_count}")
    player_nationality_be = set()
    player_nationality_le = set()
    for player_index in range(player_count):
        player_offset = 0x7C + player_index * 0xBC
        if player_offset + 0x0C > len(data):
            raise EditMetadataFormatError("player identity table exceeds source bytes")
        raw_nationality = data[player_offset + 0x0A:player_offset + 0x0C]
        player_nationality_be.add(int.from_bytes(raw_nationality, "big"))
        player_nationality_le.add(int.from_bytes(raw_nationality, "little"))
    team_rows_count = team_count + 1
    team_end = TEAM_TABLE_OFFSET + team_rows_count * TEAM_RECORD_SIZE
    if team_end != MANAGER_OFFSET or team_end > len(data):
        raise EditMetadataFormatError("Team table geometry does not fit before Manager section")

    team_ids: set[int] = set()
    for i in range(team_rows_count):
        value = _u32(data, TEAM_TABLE_OFFSET + i * TEAM_RECORD_SIZE, f"Team ID row {i}")
        if value == TEAM_RESERVED_MARKER:
            if i != team_rows_count - 1:
                raise EditMetadataFormatError("unused Team marker is not the final Team row")
            continue
        if value in team_ids or value == 0:
            raise EditMetadataFormatError(f"duplicate/zero Team ID in metadata cross-check: {value}")
        team_ids.add(value)
    if len(team_ids) != team_count:
        raise EditMetadataFormatError(f"expected {team_count} real Team IDs, parsed {len(team_ids)}")

    manager_total = MANAGER_RECORD_SIZE * MANAGER_RECORD_COUNT
    manager_end = MANAGER_OFFSET + manager_total
    competition_end = COMPETITION_OFFSET + COMPETITION_RECORD_SIZE * COMPETITION_RECORD_COUNT
    stadium_end = STADIUM_OFFSET + STADIUM_RECORD_SIZE * STADIUM_RECORD_COUNT
    opaque_end = OPAQUE_OFFSET + OPAQUE_RECORD_SIZE * OPAQUE_RECORD_COUNT
    roster_end = TEAM_ROSTER_OFFSET + TEAM_ROSTER_RECORD_SIZE * TEAM_ROSTER_RECORD_COUNT
    competition_entry_end = COMPETITION_ENTRY_OFFSET + COMPETITION_ENTRY_RECORD_SIZE * COMPETITION_ENTRY_COUNT
    expected_boundaries = [
        (manager_end, COMPETITION_OFFSET, "Manager"),
        (competition_end, STADIUM_OFFSET, "Competition"),
        (stadium_end, OPAQUE_OFFSET, "Stadium"),
        (opaque_end, TEAM_ROSTER_OFFSET, "Opaque"),
        (roster_end, COMPETITION_ENTRY_OFFSET, "Team roster"),
        (competition_entry_end, 0x488B74, "Competition Entry"),
    ]
    for end, expected, label in expected_boundaries:
        if end != expected:
            raise EditMetadataFormatError(f"{label} table boundary mismatch: 0x{end:X} != 0x{expected:X}")
    if competition_entry_end > len(data):
        raise EditMetadataFormatError("Competition Entry table exceeds source bytes")

    managers = []
    manager_ids = set()
    manager_unused = 0
    for index in range(MANAGER_RECORD_COUNT):
        offset = MANAGER_OFFSET + index * MANAGER_RECORD_SIZE
        row = data[offset:offset + MANAGER_RECORD_SIZE]
        raw_manager_id = row[0:4]
        manager_id = int.from_bytes(raw_manager_id, "big")
        if manager_id == 0xFFFFFFFF and not any(row[4:]):
            manager_unused += 1
            continue
        if manager_id in (0, 0xFFFFFFFF) or manager_id in manager_ids:
            raise EditMetadataFormatError(f"invalid or duplicate Manager ID at row {index}: 0x{manager_id:08X}")
        manager_ids.add(manager_id)
        raw_nationality = row[4:6]
        nationality_be = int.from_bytes(raw_nationality, "big")
        nationality_le = int.from_bytes(raw_nationality, "little")
        raw_picture_id = row[6:8]
        manager_picture_be = int.from_bytes(raw_picture_id, "big")
        manager_picture_le = int.from_bytes(raw_picture_id, "little")
        manager_name = _decode_name(row[MANAGER_NAME_OFFSET:MANAGER_NAME_OFFSET + MANAGER_NAME_SIZE], "Manager name", index)
        if not manager_name:
            raise EditMetadataFormatError(f"Manager {manager_id} has no name")
        managers.append({
            "record_index": index,
            "record_offset": offset,
            "raw_manager_id_hex": raw_manager_id.hex(),
            "manager_id": manager_id,
            "manager_id_be_candidate": manager_id,
            "manager_id_le_candidate": int.from_bytes(raw_manager_id, "little"),
            "raw_nationality_id_hex": raw_nationality.hex(),
            "nationality_id": nationality_be,
            "nationality_id_be_candidate": nationality_be,
            "nationality_id_le_candidate": nationality_le,
            "nationality_be_matches_player_catalog": nationality_be in player_nationality_be,
            "nationality_le_matches_player_catalog": nationality_le in player_nationality_be,
            "raw_manager_picture_id_hex": raw_picture_id.hex(),
            "manager_picture_id": manager_picture_be,
            "manager_picture_id_be_candidate": manager_picture_be,
            "manager_picture_id_le_candidate": manager_picture_le,
            "unknown_byte_0x08": row[8],
            "manager_name": manager_name,
            "raw_record_hex": row.hex(),
        })
    if len(managers) + manager_unused != MANAGER_RECORD_COUNT:
        raise EditMetadataFormatError("Manager table row accounting mismatch")

    competitions = []
    competition_ids = set()
    competition_unused = 0
    for index in range(COMPETITION_RECORD_COUNT):
        offset = COMPETITION_OFFSET + index * COMPETITION_RECORD_SIZE
        row = data[offset:offset + COMPETITION_RECORD_SIZE]
        raw_id = row[:4]
        competition_id = int.from_bytes(raw_id, "big")
        if competition_id == UNUSED_32BIT_MARKER:
            competition_unused += 1
            if any(row[4:]):
                raise EditMetadataFormatError(f"unused Competition row {index} has nonzero trailing bytes")
            continue
        if competition_id in (0, 0xFFFFFFFF) or competition_id in competition_ids:
            raise EditMetadataFormatError(f"invalid/duplicate Competition ID at row {index}: 0x{competition_id:08X}")
        competition_ids.add(competition_id)
        candidate = _decode_name(
            row[COMPETITION_NAME_CANDIDATE_OFFSET:COMPETITION_NAME_CANDIDATE_OFFSET + COMPETITION_NAME_CANDIDATE_SIZE],
            "Competition display-name candidate", index
        )
        if not candidate:
            raise EditMetadataFormatError(f"Competition row {index} has no readable display-name candidate")
        competitions.append({
            "record_index": index,
            "record_offset": offset,
            "raw_competition_id_hex": raw_id.hex(),
            "competition_id_be_candidate": competition_id,
            "display_name_candidate": candidate,
            "name_offset_is_candidate_only": True,
            "unknown_prefix_hex": row[4:COMPETITION_NAME_CANDIDATE_OFFSET].hex(),
            "raw_record_hex": row.hex(),
        })
    if len(competitions) != 45 or competition_unused != 5:
        raise EditMetadataFormatError(f"unexpected Competition table profile: decoded={len(competitions)} unused={competition_unused}")

    stadiums = []
    stadium_ids = set()
    stadium_unused = 0
    for index in range(STADIUM_RECORD_COUNT):
        offset = STADIUM_OFFSET + index * STADIUM_RECORD_SIZE
        row = data[offset:offset + STADIUM_RECORD_SIZE]
        stadium_id = int.from_bytes(row[:4], "big")
        if stadium_id == UNUSED_32BIT_MARKER:
            stadium_unused += 1
            if any(row[4:]):
                raise EditMetadataFormatError(f"unused Stadium row {index} has nonzero trailing bytes")
            continue
        if stadium_id in (0, 0xFFFFFFFF) or stadium_id in stadium_ids:
            raise EditMetadataFormatError(f"invalid/duplicate Stadium ID at row {index}: 0x{stadium_id:08X}")
        stadium_ids.add(stadium_id)
        name = _decode_name(row[STADIUM_NAME_OFFSET:STADIUM_NAME_OFFSET + STADIUM_NAME_SIZE], "Stadium name", index)
        if not name:
            raise EditMetadataFormatError(f"Stadium {stadium_id} has no name")
        raw_stadium_id = row[:4]
        stadiums.append({
            "record_index": index,
            "record_offset": offset,
            "raw_stadium_id_hex": raw_stadium_id.hex(),
            "stadium_id": stadium_id,
            "stadium_id_be_candidate": stadium_id,
            "stadium_id_le_candidate": int.from_bytes(raw_stadium_id, "little"),
            "stadium_name": name,
            "raw_record_hex": row.hex(),
        })
    if len(stadiums) != 44 or stadium_unused != 1:
        raise EditMetadataFormatError(f"unexpected Stadium table profile: decoded={len(stadiums)} unused={stadium_unused}")

    opaque_rows = []
    for index in range(OPAQUE_RECORD_COUNT):
        offset = OPAQUE_OFFSET + index * OPAQUE_RECORD_SIZE
        row = data[offset:offset + OPAQUE_RECORD_SIZE]
        opaque_rows.append({
            "record_index": index,
            "record_offset": offset,
            "first_16_bytes_hex": row[:16].hex(),
            "record_sha256": hashlib.sha256(row).hexdigest(),
        })

    competition_entries = []
    entry_counts = Counter()
    seen_entry_ids = set()
    for index in range(COMPETITION_ENTRY_COUNT):
        offset = COMPETITION_ENTRY_OFFSET + index * COMPETITION_ENTRY_RECORD_SIZE
        raw = data[offset:offset + 4]
        value = int.from_bytes(raw, "big")
        if value == TEAM_RESERVED_MARKER:
            status = "unused_or_group_terminator_marker"
        elif value == 0:
            status = "empty_entry"
        elif value in team_ids:
            status = "verified_team_id"
            if value in seen_entry_ids:
                raise EditMetadataFormatError(f"duplicate Team ID in Competition Entry sequence at index {index}")
            seen_entry_ids.add(value)
        else:
            status = "unmatched_team_id_candidate"
        entry_counts[status] += 1
        competition_entries.append({
            "record_index": index,
            "record_offset": offset,
            "raw_value_hex": raw.hex(),
            "value_be_candidate": value,
            "status": status,
        })

    if entry_counts["unmatched_team_id_candidate"]:
        raise EditMetadataFormatError("Competition Entry contains an unmatched nonempty Team ID candidate")
    if len(seen_entry_ids) != 478:
        raise EditMetadataFormatError(f"expected 478 verified Team references in Competition Entry; found {len(seen_entry_ids)}")
    if entry_counts["empty_entry"] != 28 or entry_counts["unused_or_group_terminator_marker"] != 246:
        raise EditMetadataFormatError(f"Competition Entry sentinel profile changed: {dict(entry_counts)}")

    digest = hashlib.sha256(data).hexdigest()
    return {
        "status": "x360_edit_metadata_tables_indexed",
        "format": "PES18_X360_EDIT_METADATA",
        "source_size_bytes": len(data),
        "source_sha256": digest,
        "team_cross_reference": {
            "player_count_header": player_count,
            "player_nationality_distinct_be": len(player_nationality_be),
            "team_count_header": team_count,
            "team_table_real_ids": len(team_ids),
            "team_unused_marker": f"0x{TEAM_RESERVED_MARKER:08X}",
        },
        "sections": {
            "manager": {"offset": MANAGER_OFFSET, "record_size": MANAGER_RECORD_SIZE,
                "record_count": MANAGER_RECORD_COUNT, "decoded_count": len(managers), "unused_count": manager_unused,
                "sha256": _section_hash(data, MANAGER_OFFSET, manager_total)},
            "competition": {"offset": COMPETITION_OFFSET, "record_size": COMPETITION_RECORD_SIZE,
                "record_count": COMPETITION_RECORD_COUNT, "decoded_count": len(competitions), "unused_count": competition_unused,
                "sha256": _section_hash(data, COMPETITION_OFFSET, COMPETITION_RECORD_SIZE * COMPETITION_RECORD_COUNT)},
            "stadium": {"offset": STADIUM_OFFSET, "record_size": STADIUM_RECORD_SIZE,
                "record_count": STADIUM_RECORD_COUNT, "decoded_count": len(stadiums), "unused_count": stadium_unused,
                "sha256": _section_hash(data, STADIUM_OFFSET, STADIUM_RECORD_SIZE * STADIUM_RECORD_COUNT)},
            "opaque_section": {"offset": OPAQUE_OFFSET, "record_size": OPAQUE_RECORD_SIZE,
                "record_count": OPAQUE_RECORD_COUNT, "decoded_fields": 0, "raw_record_hashes_exported": len(opaque_rows),
                "sha256": _section_hash(data, OPAQUE_OFFSET, OPAQUE_RECORD_SIZE * OPAQUE_RECORD_COUNT)},
            "competition_entry": {"offset": COMPETITION_ENTRY_OFFSET, "record_size": COMPETITION_ENTRY_RECORD_SIZE,
                "record_count": COMPETITION_ENTRY_COUNT, "status_counts": dict(entry_counts),
                "sha256": _section_hash(data, COMPETITION_ENTRY_OFFSET, COMPETITION_ENTRY_RECORD_SIZE * COMPETITION_ENTRY_COUNT)},
        },
        "validation": {
            "manager_ids_unique": len(manager_ids) == len(managers),
            "all_decoded_managers_have_names": all(bool(row["manager_name"]) for row in managers),
            "all_manager_nationality_be_values_match_player_catalog": all(row["nationality_be_matches_player_catalog"] for row in managers),
            "manager_nationality_le_match_count": sum(row["nationality_le_matches_player_catalog"] for row in managers),
            "competition_ids_unique": len(competition_ids) == len(competitions),
            "all_competition_name_candidates_readable": len(competitions) == 45,
            "stadium_ids_unique": len(stadium_ids) == len(stadiums),
            "all_decoded_stadiums_have_names": all(bool(row["stadium_name"]) for row in stadiums),
            "all_nonempty_competition_entries_match_team_table": entry_counts["unmatched_team_id_candidate"] == 0,
            "competition_entry_sequence_preserved_without_group_inference": True,
        },
        "summary": {
            "manager_count": len(managers),
            "manager_nationality_distinct_be": len({row["nationality_id_be_candidate"] for row in managers}),
            "manager_nationality_rows_matching_player_catalog_be": sum(row["nationality_be_matches_player_catalog"] for row in managers),
            "manager_nationality_rows_matching_player_catalog_le": sum(row["nationality_le_matches_player_catalog"] for row in managers),
            "competition_count": len(competitions),
            "stadium_count": len(stadiums),
            "opaque_records": len(opaque_rows),
            "competition_entry_verified_team_references": entry_counts["verified_team_id"],
            "competition_entry_empty": entry_counts["empty_entry"],
            "competition_entry_markers": entry_counts["unused_or_group_terminator_marker"],
        },
        "managers": managers,
        "competitions": competitions,
        "stadiums": stadiums,
        "opaque_records": opaque_rows,
        "competition_entries": competition_entries,
        "limitations": [
            "Competition display names are extracted from a consistent readable string area, but the remaining record prefix fields are not semantically decoded.",
            "Competition Entry values are cross-checked Team IDs, empty entries, or 0x0003FFFF markers; competition/group boundaries are not inferred.",
            "The 2,500 x 0x84-byte section is treated as opaque; only offsets, raw per-record hashes and section hash are exported.",
            "This is EDIT-save metadata, not the full external DT10 database or an independent game round-trip.",
        ],
    }


def write_outputs(report: dict, output_dir: Path) -> None:
    output_dir.mkdir(parents=True, exist_ok=True)
    arrays = {
        "managers": ("pes18-x360-managers.csv", ["record_index", "record_offset", "raw_manager_id_hex", "manager_id", "manager_id_be_candidate", "manager_id_le_candidate", "raw_nationality_id_hex", "nationality_id", "nationality_id_be_candidate", "nationality_id_le_candidate", "nationality_be_matches_player_catalog", "nationality_le_matches_player_catalog", "raw_manager_picture_id_hex", "manager_picture_id", "manager_picture_id_be_candidate", "manager_picture_id_le_candidate", "unknown_byte_0x08", "manager_name", "raw_record_hex"]),
        "competitions": ("pes18-x360-competitions.csv", ["record_index", "record_offset", "raw_competition_id_hex", "competition_id_be_candidate", "display_name_candidate", "name_offset_is_candidate_only", "unknown_prefix_hex", "raw_record_hex"]),
        "stadiums": ("pes18-x360-stadiums.csv", ["record_index", "record_offset", "raw_stadium_id_hex", "stadium_id", "stadium_id_be_candidate", "stadium_id_le_candidate", "stadium_name", "raw_record_hex"]),
        "opaque_records": ("pes18-x360-opaque-section-index.csv", ["record_index", "record_offset", "first_16_bytes_hex", "record_sha256"]),
        "competition_entries": ("pes18-x360-competition-entry-sequence.csv", ["record_index", "record_offset", "raw_value_hex", "value_be_candidate", "status"]),
    }
    summary = {key: value for key, value in report.items() if key not in arrays}
    (output_dir / "pes18-x360-edit-metadata-audit.json").write_text(
        json.dumps(summary, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )
    for key, (filename, fields) in arrays.items():
        with (output_dir / filename).open("w", newline="", encoding="utf-8-sig") as stream:
            writer = csv.DictWriter(stream, fieldnames=fields)
            writer.writeheader()
            writer.writerows({field: row.get(field) for field in fields} for row in report[key])
    (output_dir / "README.txt").write_text(
        "KeeyX PES18 X360 EDIT Metadata Pack\n\n"
        "Contains Manager and Stadium records, Competition display-name candidates, the raw Competition Entry sequence, and an opaque-section index.\n"
        "Competition/group boundaries are intentionally not inferred from the entry sequence.\n"
        "The 2,500-record opaque area is not semantically decoded; raw record SHA-256 and first bytes are provided for future cross-reference.\n"
        "This is data from the EDIT save and is not a complete external DT10 database.\n",
        encoding="utf-8"
    )
    print(json.dumps({"status": summary["status"], "summary": summary["summary"],
        "files": [v[0] for v in arrays.values()] + ["pes18-x360-edit-metadata-audit.json"]}))


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = parse_x360_edit_metadata(args.input.read_bytes())
        write_outputs(report, args.output)
    except (OSError, EditMetadataFormatError) as exc:
        args.output.mkdir(parents=True, exist_ok=True)
        (args.output / "pes18-x360-edit-metadata-audit.json").write_text(
            json.dumps({"status": "rejected", "error": str(exc)}, indent=2) + "\n", encoding="utf-8"
        )
        print(json.dumps({"status": "rejected", "error": str(exc)}))
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
