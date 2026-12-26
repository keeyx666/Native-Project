#!/usr/bin/env python3
"""Identity, Team, and team-assignment parser for the PES18 X360 EDIT data.bin variant.

The parser reads only structurally bounded tables whose offsets/strides are
corroborated by the PES18 EDIT layout and cross-table references. Player
attribute bitfields and tactics are intentionally left undecoded.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
from pathlib import Path

HEADER_SIZE = 0x7C
PLAYER_TABLE_OFFSET = 0x7C
PLAYER_RECORD_SIZE = 0xBC
PLAYER_ID_OFFSET = 0x00
PLAYER_NAME_OFFSET = 0x34
PLAYER_NAME_SIZE = 46
SHIRT_NAME_OFFSET = 0x62
SHIRT_NAME_SIZE = 18
APPEARANCE_ID_OFFSET = 0x74
PLAYER_COUNT_OFFSET = 0x60
TEAM_COUNT_OFFSET = 0x64
TEAM_TABLE_OFFSET = 0x3C3E5C
PLAYER_CAPACITY = (TEAM_TABLE_OFFSET - PLAYER_TABLE_OFFSET) // PLAYER_RECORD_SIZE

# PES18 X360 EDIT team/name and player-to-team roster areas.
TEAM_RECORD_SIZE = 0x1E0
# PES18 EDIT/TEAM entry: 16-bit Team Emblem field (byte order remains a candidate).
TEAM_EMBLEM_OFFSET = 0x08
TEAM_NAME_OFFSET = 0x98
TEAM_NAME_SIZE = 0x46
TEAM_SHORT_NAME_OFFSET = 0xDE
TEAM_SHORT_NAME_SIZE = 0x04
TEAM_ROSTER_OFFSET = 0x46FF54
TEAM_ROSTER_RECORD_SIZE = 0xA4
TEAM_ROSTER_SLOTS = 32
TEAM_ROSTER_PLAYER_IDS_OFFSET = 0x04
TEAM_ROSTER_SHIRT_NUMBERS_OFFSET = 0x84
TEAM_TACTICS_OFFSET = 0x488B74
MAX_INPUT_BYTES = 64 * 1024 * 1024


class RosterFormatError(ValueError):
    pass


def _u16(data: bytes, offset: int, endian: str) -> int:
    if offset < 0 or offset + 2 > len(data):
        raise RosterFormatError(f"u16 field outside input at 0x{offset:X}")
    return int.from_bytes(data[offset:offset + 2], endian)


def _decode_text(raw: bytes, label: str, record_index: int) -> str:
    value = raw.split(b"\0", 1)[0]
    try:
        return value.decode("utf-8", "strict").strip()
    except UnicodeDecodeError as exc:
        raise RosterFormatError(
            f"invalid UTF-8 in {label} for record {record_index}: {exc}"
        ) from exc


def _parse_team_tables(
    data: bytes,
    team_count: int,
    player_ids_be: set[int],
) -> tuple[dict[str, object], dict[str, object], list[dict], list[dict]]:
    team_table_end = TEAM_TABLE_OFFSET + team_count * TEAM_RECORD_SIZE
    roster_table_end = TEAM_ROSTER_OFFSET + team_count * TEAM_ROSTER_RECORD_SIZE
    if team_table_end > TEAM_ROSTER_OFFSET:
        raise RosterFormatError(
            f"team table overlaps roster table: end=0x{team_table_end:X}, "
            f"roster_start=0x{TEAM_ROSTER_OFFSET:X}"
        )
    if roster_table_end > len(data):
        raise RosterFormatError(
            f"team roster table ends at 0x{roster_table_end:X}, beyond input 0x{len(data):X}"
        )
    if roster_table_end > TEAM_TACTICS_OFFSET:
        raise RosterFormatError(
            f"team roster table overlaps tactics area: end=0x{roster_table_end:X}, "
            f"tactics_start=0x{TEAM_TACTICS_OFFSET:X}"
        )

    teams: list[dict] = []
    team_id_be: list[int] = []
    team_id_le: list[int] = []
    for index in range(team_count):
        offset = TEAM_TABLE_OFFSET + index * TEAM_RECORD_SIZE
        record = data[offset:offset + TEAM_RECORD_SIZE]
        if len(record) != TEAM_RECORD_SIZE:
            raise RosterFormatError(f"truncated Team record at index {index}")
        raw_id = record[:4]
        raw_emblem_id = record[TEAM_EMBLEM_OFFSET:TEAM_EMBLEM_OFFSET + 2]
        if len(raw_emblem_id) != 2:
            raise RosterFormatError(f"truncated Team Emblem field at record {index}")
        team_emblem_be = int.from_bytes(raw_emblem_id, "big")
        team_emblem_le = int.from_bytes(raw_emblem_id, "little")
        team_name = _decode_text(
            record[TEAM_NAME_OFFSET:TEAM_NAME_OFFSET + TEAM_NAME_SIZE],
            "team name", index
        )
        short_name = _decode_text(
            record[TEAM_SHORT_NAME_OFFSET:TEAM_SHORT_NAME_OFFSET + TEAM_SHORT_NAME_SIZE],
            "team short name", index
        )
        value_be = int.from_bytes(raw_id, "big")
        value_le = int.from_bytes(raw_id, "little")
        if value_be == 0:
            raise RosterFormatError(f"zero Team ID at record {index}")
        team_id_be.append(value_be)
        team_id_le.append(value_le)
        teams.append({
            "team_record_index": index,
            "team_record_offset": offset,
            "raw_team_id_hex": raw_id.hex(),
            "team_id_be_candidate": value_be,
            "team_id_le_candidate": value_le,
            "raw_team_emblem_id_hex": raw_emblem_id.hex(),
            "team_emblem_id_be_candidate": team_emblem_be,
            "team_emblem_id_le_candidate": team_emblem_le,
            "team_name": team_name,
            "team_short_name": short_name,
        })

    if len(set(team_id_be)) != team_count:
        raise RosterFormatError("duplicate big-endian Team IDs")
    if not all(left < right for left, right in zip(team_id_be, team_id_be[1:])):
        raise RosterFormatError("big-endian Team IDs are not strictly increasing")
    if sum(bool(team["team_name"]) for team in teams) == 0:
        raise RosterFormatError("Team table contains no readable team names")

    team_ids_by_index = [team["raw_team_id_hex"] for team in teams]
    team_id_set_be = set(team_id_be)
    assignments: list[dict] = []
    roster_team_matches = 0
    nonzero_player_slots = 0
    unmatched_player_references: list[dict] = []
    duplicate_slots_within_team = 0
    unique_assigned_ids: set[int] = set()
    jersey_numbers: list[int] = []

    for team_index in range(team_count):
        offset = TEAM_ROSTER_OFFSET + team_index * TEAM_ROSTER_RECORD_SIZE
        record = data[offset:offset + TEAM_ROSTER_RECORD_SIZE]
        if len(record) != TEAM_ROSTER_RECORD_SIZE:
            raise RosterFormatError(f"truncated team-roster record at index {team_index}")

        raw_team_id = record[:4]
        team_id_value_be = int.from_bytes(raw_team_id, "big")
        if raw_team_id.hex() != team_ids_by_index[team_index]:
            raise RosterFormatError(
                f"team-roster Team ID does not match Team table at index {team_index}"
            )
        if team_id_value_be not in team_id_set_be:
            raise RosterFormatError(
                f"team-roster references unknown Team ID {team_id_value_be}"
            )
        roster_team_matches += 1

        local_ids: set[int] = set()
        team = teams[team_index]
        for slot in range(TEAM_ROSTER_SLOTS):
            start = TEAM_ROSTER_PLAYER_IDS_OFFSET + slot * 4
            raw_player_id = record[start:start + 4]
            if len(raw_player_id) != 4:
                raise RosterFormatError(
                    f"truncated player reference at team {team_index}, slot {slot}"
                )
            player_id_be = int.from_bytes(raw_player_id, "big")
            player_id_le = int.from_bytes(raw_player_id, "little")
            shirt_number = record[TEAM_ROSTER_SHIRT_NUMBERS_OFFSET + slot]
            jersey_numbers.append(shirt_number)
            if player_id_be == 0:
                continue

            nonzero_player_slots += 1
            if player_id_be not in player_ids_be:
                unmatched_player_references.append({
                    "team_id_be_candidate": team_id_value_be,
                    "team_name": team["team_name"],
                    "slot_index": slot,
                    "player_id_be_candidate": player_id_be,
                    "raw_player_id_hex": raw_player_id.hex(),
                })
                continue
            if player_id_be in local_ids:
                duplicate_slots_within_team += 1
            local_ids.add(player_id_be)
            unique_assigned_ids.add(player_id_be)
            assignments.append({
                "team_id_be_candidate": team_id_value_be,
                "team_name": team["team_name"],
                "team_short_name": team["team_short_name"],
                "slot_index": slot,
                "raw_player_id_hex": raw_player_id.hex(),
                "player_id_be_candidate": player_id_be,
                "player_id_le_candidate": player_id_le,
                "shirt_number": shirt_number,
            })

    if unmatched_player_references:
        sample = unmatched_player_references[:5]
        raise RosterFormatError(
            f"{len(unmatched_player_references)} team-roster player references do not exist "
            f"in the X360 player table; sample={sample}"
        )
    if duplicate_slots_within_team:
        raise RosterFormatError(
            f"duplicate player slots inside team roster records: {duplicate_slots_within_team}"
        )
    if roster_team_matches != team_count:
        raise RosterFormatError(
            f"only {roster_team_matches}/{team_count} roster Team IDs match the Team table"
        )

    team_summary = {
        "offset": TEAM_TABLE_OFFSET,
        "record_size": TEAM_RECORD_SIZE,
        "record_count": team_count,
        "record_end_offset": team_table_end,
        "team_id_be_unique": len(set(team_id_be)) == team_count,
        "team_id_be_strictly_increasing": all(
            left < right for left, right in zip(team_id_be, team_id_be[1:])
        ),
        "team_name_nonempty": sum(bool(team["team_name"]) for team in teams),
        "team_short_name_nonempty": sum(bool(team["team_short_name"]) for team in teams),
        "team_emblem_offset": TEAM_EMBLEM_OFFSET,
        "team_emblem_field_bytes": 2,
        "team_emblem_be_non_default_count": sum(team["team_emblem_id_be_candidate"] not in {0x00FF, 0xFFFF} for team in teams),
        "team_emblem_be_unique_non_default_count": len({
            team["team_emblem_id_be_candidate"] for team in teams
            if team["team_emblem_id_be_candidate"] not in {0x00FF, 0xFFFF}
        }),
        "team_emblem_le_non_default_count": sum(team["team_emblem_id_le_candidate"] not in {0x00FF, 0xFFFF} for team in teams),
        "team_emblem_le_unique_non_default_count": len({
            team["team_emblem_id_le_candidate"] for team in teams
            if team["team_emblem_id_le_candidate"] not in {0x00FF, 0xFFFF}
        }),
        "team_emblem_endianness_selected": None,
        "team_emblem_default_markers_considered": ["0x00FF", "0xFFFF"],
        "name_offset": TEAM_NAME_OFFSET,
        "name_bytes": TEAM_NAME_SIZE,
        "short_name_offset": TEAM_SHORT_NAME_OFFSET,
        "short_name_bytes": TEAM_SHORT_NAME_SIZE,
    }
    roster_summary = {
        "offset": TEAM_ROSTER_OFFSET,
        "record_size": TEAM_ROSTER_RECORD_SIZE,
        "record_count": team_count,
        "record_end_offset": roster_table_end,
        "tactics_table_offset": TEAM_TACTICS_OFFSET,
        "bytes_before_tactics": TEAM_TACTICS_OFFSET - roster_table_end,
        "slots_per_team": TEAM_ROSTER_SLOTS,
        "team_id_raw_match_count": roster_team_matches,
        "nonzero_player_slot_count": nonzero_player_slots,
        "unique_assigned_player_count": len(unique_assigned_ids),
        "player_references_matched_to_be_candidate": nonzero_player_slots,
        "unmatched_player_reference_count": len(unmatched_player_references),
        "duplicate_slots_within_team": duplicate_slots_within_team,
        "shirt_number_min": min(jersey_numbers) if jersey_numbers else None,
        "shirt_number_max": max(jersey_numbers) if jersey_numbers else None,
        "limitations": [
            "Player ID byte order is only a candidate here; the independent dt36 PlayerAppearance cross-check is authoritative.",
            "The table represents the EDIT save's 32-slot team roster lists, not necessarily every registered player in the game database.",
            "Tactics and formation sections after the roster table are not decoded.",
        ],
    }
    return team_summary, roster_summary, teams, assignments


def parse_x360_edit_identity(data: bytes) -> dict[str, object]:
    if not isinstance(data, (bytes, bytearray)):
        raise TypeError("input must be bytes")
    if len(data) < HEADER_SIZE:
        raise RosterFormatError("EDIT payload shorter than 0x7C-byte header")
    if len(data) > MAX_INPUT_BYTES:
        raise RosterFormatError(f"EDIT payload exceeds {MAX_INPUT_BYTES} byte safety limit")

    player_count = _u16(data, PLAYER_COUNT_OFFSET, "big")
    team_count = _u16(data, TEAM_COUNT_OFFSET, "big")
    if not (1 <= player_count <= PLAYER_CAPACITY):
        raise RosterFormatError(
            f"X360 header player count {player_count} outside reserved capacity {PLAYER_CAPACITY}"
        )
    if not (1 <= team_count <= 750):
        raise RosterFormatError(f"X360 header team count {team_count} outside PES18 bounds")

    table_end = PLAYER_TABLE_OFFSET + player_count * PLAYER_RECORD_SIZE
    if table_end > TEAM_TABLE_OFFSET or table_end > len(data):
        raise RosterFormatError(
            f"player table exceeds known PES18 boundary: end=0x{table_end:X}, "
            f"team_start=0x{TEAM_TABLE_OFFSET:X}, input=0x{len(data):X}"
        )

    players = []
    empty_names = 0
    empty_shirt_names = 0
    appearance_nonzero = 0
    for index in range(player_count):
        offset = PLAYER_TABLE_OFFSET + index * PLAYER_RECORD_SIZE
        record = data[offset:offset + PLAYER_RECORD_SIZE]
        if len(record) != PLAYER_RECORD_SIZE:
            raise RosterFormatError(f"truncated player record at index {index}")

        raw_id = record[PLAYER_ID_OFFSET:PLAYER_ID_OFFSET + 4]
        raw_appearance_id = record[APPEARANCE_ID_OFFSET:APPEARANCE_ID_OFFSET + 4]
        name = _decode_text(
            record[PLAYER_NAME_OFFSET:PLAYER_NAME_OFFSET + PLAYER_NAME_SIZE],
            "player name", index
        )
        shirt_name = _decode_text(
            record[SHIRT_NAME_OFFSET:SHIRT_NAME_OFFSET + SHIRT_NAME_SIZE],
            "shirt name", index
        )
        if not name:
            empty_names += 1
        if not shirt_name:
            empty_shirt_names += 1
        if raw_appearance_id != b"\0\0\0\0":
            appearance_nonzero += 1

        players.append({
            "record_index": index,
            "record_offset": offset,
            "raw_player_id_hex": raw_id.hex(),
            "player_id_le_candidate": int.from_bytes(raw_id, "little"),
            "player_id_be_candidate": int.from_bytes(raw_id, "big"),
            "name": name,
            "shirt_name": shirt_name,
            "raw_appearance_id_hex": raw_appearance_id.hex(),
            "appearance_id_le_candidate": int.from_bytes(raw_appearance_id, "little"),
            "appearance_id_be_candidate": int.from_bytes(raw_appearance_id, "big"),
            "appearance_reference_present": raw_appearance_id != b"\0\0\0\0",
        })

    ids_le = [player["player_id_le_candidate"] for player in players]
    ids_be = [player["player_id_be_candidate"] for player in players]
    if any(value == 0 for value in ids_le) or len(set(ids_le)) != player_count:
        raise RosterFormatError("LE player-ID candidate has zero or duplicate values")
    if any(value == 0 for value in ids_be) or len(set(ids_be)) != player_count:
        raise RosterFormatError("BE player-ID candidate has zero or duplicate values")
    if not all(left < right for left, right in zip(ids_be, ids_be[1:])):
        raise RosterFormatError("BE player-ID candidate is not strictly increasing")

    team_id_set = set(ids_be)
    team_summary, roster_summary, teams, assignments = _parse_team_tables(
        data, team_count, team_id_set
    )

    return {
        "status": "identity_and_team_assignment_indexed_attributes_unvalidated",
        "format": "PES18_X360_EDIT_DATA",
        "input_bytes": len(data),
        "input_sha256": hashlib.sha256(data).hexdigest(),
        "header": {
            "header_size": HEADER_SIZE,
            "player_count_offset": PLAYER_COUNT_OFFSET,
            "team_count_offset": TEAM_COUNT_OFFSET,
            "counts_endianness": "big",
            "player_count_raw_hex": data[PLAYER_COUNT_OFFSET:PLAYER_COUNT_OFFSET + 2].hex(),
            "team_count_raw_hex": data[TEAM_COUNT_OFFSET:TEAM_COUNT_OFFSET + 2].hex(),
            "player_count": player_count,
            "team_count": team_count,
        },
        "player_table": {
            "offset": PLAYER_TABLE_OFFSET,
            "record_size": PLAYER_RECORD_SIZE,
            "record_count": player_count,
            "record_end_offset": table_end,
            "team_table_offset": TEAM_TABLE_OFFSET,
            "reserved_record_capacity": PLAYER_CAPACITY,
            "unused_reserved_slots": PLAYER_CAPACITY - player_count,
            "name_offset": PLAYER_NAME_OFFSET,
            "name_bytes": PLAYER_NAME_SIZE,
            "shirt_name_offset": SHIRT_NAME_OFFSET,
            "shirt_name_bytes": SHIRT_NAME_SIZE,
        },
        "identity_validation": {
            "record_count": player_count,
            "player_name_nonempty": player_count - empty_names,
            "player_name_empty": empty_names,
            "shirt_name_nonempty": player_count - empty_shirt_names,
            "shirt_name_empty": empty_shirt_names,
            "player_id_le_unique": len(set(ids_le)) == player_count,
            "player_id_be_unique": len(set(ids_be)) == player_count,
            "player_id_be_strictly_increasing": all(
                left < right for left, right in zip(ids_be, ids_be[1:])
            ),
            "player_id_le_strictly_increasing": all(
                left < right for left, right in zip(ids_le, ids_le[1:])
            ),
            "appearance_reference_nonzero": appearance_nonzero,
            "appearance_reference_zero": player_count - appearance_nonzero,
            "appearance_id_matches_player_id_raw_bytes": sum(
                player["raw_player_id_hex"] == player["raw_appearance_id_hex"]
                for player in players
            ),
        },
        "team_table": team_summary,
        "team_roster_table": roster_summary,
        "id_endianness": {
            "selected": None,
            "little_endian_candidate": "not selected",
            "big_endian_candidate": "awaiting verified PlayerAppearance.bin cross-check",
        },
        "attributes": {
            "status": "not_decoded",
            "reason": "X360-specific attribute bitstream has not yet been validated against a known reference export",
        },
        "players": players,
        "teams": teams,
        "team_assignments": assignments,
        "limitations": [
            "Player identity, Team names, and the EDIT save's team-roster assignment table are structurally indexed.",
            "The Team Emblem 16-bit field is exposed in both byte orders as candidates; no endian or emblem-resource mapping is selected by this parser alone.",
            "Numeric player-ID byte order remains unselected in this standalone parser; the separate verified dt36 PlayerAppearance cross-check determines it.",
            "Player attributes, positions, skills, weak foot, tactics, transfers and database-only players outside this EDIT save are not decoded.",
            "This EDIT save is not a replacement for PES18 DT10 Player.bin/PlayerAssignment.bin/Team.bin payloads.",
        ],
    }


def write_outputs(report: dict[str, object], output_dir: Path) -> None:
    output_dir.mkdir(parents=True, exist_ok=True)
    players = report.pop("players")
    teams = report.pop("teams")
    assignments = report.pop("team_assignments")
    (output_dir / "pes18-x360-edit-identity-audit.json").write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )

    player_fields = [
        "record_index", "record_offset", "raw_player_id_hex",
        "player_id_le_candidate", "player_id_be_candidate", "name", "shirt_name",
        "raw_appearance_id_hex", "appearance_id_le_candidate",
        "appearance_id_be_candidate", "appearance_reference_present",
    ]
    with (output_dir / "pes18-x360-player-identities.csv").open(
        "w", newline="", encoding="utf-8-sig"
    ) as stream:
        writer = csv.DictWriter(stream, fieldnames=player_fields)
        writer.writeheader()
        writer.writerows({key: player[key] for key in player_fields} for player in players)

    team_fields = [
        "team_record_index", "team_record_offset", "raw_team_id_hex",
        "team_id_be_candidate", "team_id_le_candidate", "team_name", "team_short_name",
    ]
    with (output_dir / "pes18-x360-teams.csv").open(
        "w", newline="", encoding="utf-8-sig"
    ) as stream:
        writer = csv.DictWriter(stream, fieldnames=team_fields)
        writer.writeheader()
        writer.writerows({key: team[key] for key in team_fields} for team in teams)

    assignment_fields = [
        "team_id_be_candidate", "team_name", "team_short_name", "slot_index",
        "raw_player_id_hex", "player_id_be_candidate", "player_id_le_candidate", "shirt_number",
    ]
    with (output_dir / "pes18-x360-team-player-assignments.csv").open(
        "w", newline="", encoding="utf-8-sig"
    ) as stream:
        writer = csv.DictWriter(stream, fieldnames=assignment_fields)
        writer.writeheader()
        writer.writerows(
            {key: assignment[key] for key in assignment_fields}
            for assignment in assignments
        )

    print(json.dumps({
        "status": report["status"],
        "player_count": report["header"]["player_count"],
        "team_count": report["header"]["team_count"],
        "player_name_nonempty": report["identity_validation"]["player_name_nonempty"],
        "team_name_nonempty": report["team_table"]["team_name_nonempty"],
        "team_roster_player_slots": report["team_roster_table"]["nonzero_player_slot_count"],
        "team_roster_unmatched_player_refs": report["team_roster_table"]["unmatched_player_reference_count"],
        "id_endianness_selected": report["id_endianness"]["selected"],
        "players_csv": "pes18-x360-player-identities.csv",
        "teams_csv": "pes18-x360-teams.csv",
        "assignments_csv": "pes18-x360-team-player-assignments.csv",
    }))


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        data = args.input.read_bytes()
        report = parse_x360_edit_identity(data)
    except (OSError, RosterFormatError) as exc:
        args.output.mkdir(parents=True, exist_ok=True)
        (args.output / "pes18-x360-edit-identity-audit.json").write_text(
            json.dumps({"status": "rejected", "error": str(exc)}, indent=2) + "\n",
            encoding="utf-8"
        )
        print(json.dumps({"status": "rejected", "error": str(exc)}))
        return 0
    write_outputs(report, args.output)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
