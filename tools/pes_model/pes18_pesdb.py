#!/usr/bin/env python3
"""Conservative PES 2018 Player/Team/Assignment record parser.

Only PES2018.exe-verified record strides and identity/name offsets are decoded.
Unknown bytes and fields remain opaque.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import struct
from pathlib import Path

PLAYER_RECORD_SIZE = 192
TEAM_RECORD_SIZE = 1400
ASSIGNMENT_RECORD_SIZE = 16


class Pes18DatabaseError(ValueError):
    pass


def _records(data: bytes, stride: int, label: str) -> list[bytes]:
    if not data:
        raise Pes18DatabaseError(f"{label} is empty")
    if len(data) % stride:
        raise Pes18DatabaseError(
            f"{label} size {len(data)} is not divisible by {stride}-byte records"
        )
    return [data[offset:offset + stride] for offset in range(0, len(data), stride)]


def _decode_name(raw: bytes) -> tuple[str, bool]:
    value = raw.split(b"\x00", 1)[0]
    decoded = value.decode("utf-8", "replace").strip()
    return decoded, "\ufffd" in decoded


def parse_player_bin(data: bytes) -> dict:
    rows = _records(data, PLAYER_RECORD_SIZE, "Player.bin")
    ids: list[int] = []
    missing_names = 0
    utf8_replacements = 0
    for index, row in enumerate(rows):
        player_id = struct.unpack_from("<I", row, 8)[0]
        if player_id == 0:
            raise Pes18DatabaseError(f"Player.bin record {index} has zero player ID")
        primary, bad_primary = _decode_name(row[144:192])
        fallback, bad_fallback = _decode_name(row[98:144])
        if not primary and not fallback:
            missing_names += 1
        utf8_replacements += int(bad_primary or bad_fallback)
        ids.append(player_id)
    duplicates = len(ids) - len(set(ids))
    if duplicates:
        raise Pes18DatabaseError(f"Player.bin contains {duplicates} duplicate player IDs")
    return {
        "record_size": PLAYER_RECORD_SIZE,
        "record_count": len(rows),
        "unique_id_count": len(set(ids)),
        "id_min": min(ids),
        "id_max": max(ids),
        "missing_name_count": missing_names,
        "utf8_replacement_records": utf8_replacements,
        "ids": set(ids),
    }


def parse_team_bin(data: bytes) -> dict:
    rows = _records(data, TEAM_RECORD_SIZE, "Team.bin")
    ids: list[int] = []
    missing_names = 0
    utf8_replacements = 0
    for index, row in enumerate(rows):
        team_id = struct.unpack_from("<I", row, 8)[0]
        if team_id == 0:
            raise Pes18DatabaseError(f"Team.bin record {index} has zero team ID")
        name, bad = _decode_name(row[24:94])
        missing_names += int(not name)
        utf8_replacements += int(bad)
        ids.append(team_id)
    duplicates = len(ids) - len(set(ids))
    if duplicates:
        raise Pes18DatabaseError(f"Team.bin contains {duplicates} duplicate team IDs")
    return {
        "record_size": TEAM_RECORD_SIZE,
        "record_count": len(rows),
        "unique_id_count": len(set(ids)),
        "id_min": min(ids),
        "id_max": max(ids),
        "missing_english_name_count": missing_names,
        "utf8_replacement_records": utf8_replacements,
        "ids": set(ids),
    }


def parse_player_assignment_bin(data: bytes, player_ids: set[int], team_ids: set[int]) -> dict:
    rows = _records(data, ASSIGNMENT_RECORD_SIZE, "PlayerAssignment.bin")
    missing_players: set[int] = set()
    missing_teams: set[int] = set()
    pairs: set[tuple[int, int]] = set()
    duplicate_pairs = 0
    for index, row in enumerate(rows):
        _entry_id, player_id, team_id, _flags = struct.unpack("<4I", row)
        if player_id == 0 or team_id == 0:
            raise Pes18DatabaseError(
                f"PlayerAssignment.bin record {index} has zero player/team ID"
            )
        if player_id not in player_ids:
            missing_players.add(player_id)
        if team_id not in team_ids:
            missing_teams.add(team_id)
        pair = (player_id, team_id)
        if pair in pairs:
            duplicate_pairs += 1
        pairs.add(pair)
    if duplicate_pairs:
        raise Pes18DatabaseError(
            f"PlayerAssignment.bin contains {duplicate_pairs} duplicate player/team links"
        )
    if missing_players:
        raise Pes18DatabaseError(
            f"PlayerAssignment.bin references {len(missing_players)} missing Player.bin IDs; "
            f"sample={sorted(missing_players)[:8]}"
        )
    if missing_teams:
        raise Pes18DatabaseError(
            f"PlayerAssignment.bin references {len(missing_teams)} missing Team.bin IDs; "
            f"sample={sorted(missing_teams)[:8]}"
        )
    return {
        "record_size": ASSIGNMENT_RECORD_SIZE,
        "record_count": len(rows),
        "unique_player_count": len({player for player, _team in pairs}),
        "unique_team_count": len({team for _player, team in pairs}),
        "unique_player_team_links": len(pairs),
        "missing_player_references": 0,
        "missing_team_references": 0,
    }


def validate_database(player_path: Path, assignment_path: Path, team_path: Path) -> dict:
    player_data = player_path.read_bytes()
    assignment_data = assignment_path.read_bytes()
    team_data = team_path.read_bytes()
    players = parse_player_bin(player_data)
    teams = parse_team_bin(team_data)
    assignments = parse_player_assignment_bin(assignment_data, players["ids"], teams["ids"])

    def table(data: bytes, details: dict) -> dict:
        return {
            **{key: value for key, value in details.items() if key != "ids"},
            "size": len(data),
            "sha256": hashlib.sha256(data).hexdigest(),
        }

    return {
        "status": "schema_validated",
        "format": "PES18_X360_PESDB",
        "tables": {
            "Player.bin": table(player_data, players),
            "PlayerAssignment.bin": table(assignment_data, assignments),
            "Team.bin": table(team_data, teams),
        },
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--player", type=Path, required=True)
    parser.add_argument("--assignment", type=Path, required=True)
    parser.add_argument("--team", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = validate_database(args.player, args.assignment, args.team)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": report["status"],
        "tables": {
            name: {
                "record_size": value["record_size"],
                "record_count": value["record_count"],
                "sha256": value["sha256"],
            }
            for name, value in report["tables"].items()
        },
    }, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
