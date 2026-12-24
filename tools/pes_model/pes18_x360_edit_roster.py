#!/usr/bin/env python3
"""Identity-only parser for the PES18 X360 EDIT data.bin variant.

The X360 header uses byte-swapped player/team counts relative to the PC
4ccEditor parser. Player ID byte order remains unresolved until a verified
PlayerAppearance.bin index cross-check is available.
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
    if len(data) < TEAM_TABLE_OFFSET:
        raise RosterFormatError(
            f"payload ends before known PES18 team-table boundary 0x{TEAM_TABLE_OFFSET:X}"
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

    ids_le = [p["player_id_le_candidate"] for p in players]
    ids_be = [p["player_id_be_candidate"] for p in players]
    if any(value == 0 for value in ids_le) or len(set(ids_le)) != player_count:
        raise RosterFormatError("LE player-ID candidate has zero or duplicate values")
    if any(value == 0 for value in ids_be) or len(set(ids_be)) != player_count:
        raise RosterFormatError("BE player-ID candidate has zero or duplicate values")

    return {
        "status": "identity_indexed_attributes_unvalidated",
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
            "player_id_be_strictly_increasing": all(a < b for a, b in zip(ids_be, ids_be[1:])),
            "player_id_le_strictly_increasing": all(a < b for a, b in zip(ids_le, ids_le[1:])),
            "appearance_reference_nonzero": appearance_nonzero,
            "appearance_reference_zero": player_count - appearance_nonzero,
            "appearance_id_matches_player_id_raw_bytes": sum(
                p["raw_player_id_hex"] == p["raw_appearance_id_hex"]
                for p in players
            ),
        },
        "id_endianness": {
            "selected": None,
            "little_endian_candidate": "awaiting PlayerAppearance.bin cross-check",
            "big_endian_candidate": "awaiting PlayerAppearance.bin cross-check",
        },
        "attributes": {
            "status": "not_decoded",
            "reason": "X360-specific attribute bitstream has not been validated against a known reference export",
        },
        "players": players,
        "limitations": [
            "This is an identity-field index, not a complete PES18 player database export.",
            "Player ID byte order remains unresolved until matched to a verified PlayerAppearance.bin or independent roster source.",
            "Player attributes, positions, skills, team assignments and transfers are not decoded by this tool.",
            "Names are read only from the known PES18 player-name fields after structural checks.",
        ],
    }


def write_outputs(report: dict[str, object], output_dir: Path) -> None:
    output_dir.mkdir(parents=True, exist_ok=True)
    players = report.pop("players")
    (output_dir / "pes18-x360-edit-identity-audit.json").write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )
    csv_path = output_dir / "pes18-x360-player-identities.csv"
    fields = [
        "record_index", "record_offset", "raw_player_id_hex",
        "player_id_le_candidate", "player_id_be_candidate", "name", "shirt_name",
        "raw_appearance_id_hex", "appearance_id_le_candidate",
        "appearance_id_be_candidate", "appearance_reference_present",
    ]
    with csv_path.open("w", newline="", encoding="utf-8-sig") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields)
        writer.writeheader()
        writer.writerows(players)
    print(json.dumps({
        "status": report["status"],
        "player_count": report["header"]["player_count"],
        "team_count": report["header"]["team_count"],
        "player_name_nonempty": report["identity_validation"]["player_name_nonempty"],
        "player_id_be_strictly_increasing": report["identity_validation"]["player_id_be_strictly_increasing"],
        "id_endianness_selected": report["id_endianness"]["selected"],
        "csv": csv_path.name,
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
