#!/usr/bin/env python3
"""Parse the PES 2018 EDIT data player table without guessing unknown sections.

The parser uses the PES18 layout documented by the public RiggedWiki EDIT
reference and the4chancup/4ccEditor. It reads only the known 0x7C header and
the 0x74-byte player records. Other sections are left uninterpreted.
"""
from __future__ import annotations

import argparse
import csv
import json
from pathlib import Path
import struct


DATA_HEADER_SIZE = 0x7C
PLAYER_RECORD_SIZE = 0x74
PLAYER_NAME_OFFSET = 0x34
PLAYER_NAME_BYTES = 46
PRINT_NAME_OFFSET = 0x62
PRINT_NAME_BYTES = 18
NO_COMMENTARY_ID = 0xFFFFFFFF
MAX_PLAYERS = 20000
MAX_TEAMS = 4096


class EditDataError(ValueError):
    pass


def _decode_fixed_utf8(raw: bytes) -> tuple[str, bool]:
    content = raw.split(b"\x00", 1)[0]
    decoded = content.decode("utf-8", "replace").strip()
    had_replacement = "\uFFFD" in decoded
    return decoded, had_replacement


def parse_pes18_edit_data(data: bytes) -> dict[str, object]:
    if len(data) < DATA_HEADER_SIZE:
        raise EditDataError(
            f"EDIT data is shorter than 0x{DATA_HEADER_SIZE:X}-byte header: {len(data)}"
        )

    player_count = struct.unpack_from("<H", data, 0x60)[0]
    team_count = struct.unpack_from("<H", data, 0x64)[0]
    if player_count <= 0 or player_count > MAX_PLAYERS:
        raise EditDataError(f"implausible PES18 player count: {player_count}")
    if team_count > MAX_TEAMS:
        raise EditDataError(f"implausible PES18 team count: {team_count}")

    player_table_end = DATA_HEADER_SIZE + player_count * PLAYER_RECORD_SIZE
    if player_table_end > len(data):
        raise EditDataError(
            f"player table ends at 0x{player_table_end:X}, beyond data size 0x{len(data):X}"
        )

    players = []
    ids: list[int] = []
    comment_ids: list[int] = []
    invalid_names = 0
    for index in range(player_count):
        offset = DATA_HEADER_SIZE + index * PLAYER_RECORD_SIZE
        record = data[offset:offset + PLAYER_RECORD_SIZE]
        if len(record) != PLAYER_RECORD_SIZE:
            raise EditDataError(f"player record {index} is truncated")
        player_id, commentary_id = struct.unpack_from("<II", record, 0)
        name, bad_name = _decode_fixed_utf8(
            record[PLAYER_NAME_OFFSET:PLAYER_NAME_OFFSET + PLAYER_NAME_BYTES]
        )
        print_name, bad_print = _decode_fixed_utf8(
            record[PRINT_NAME_OFFSET:PRINT_NAME_OFFSET + PRINT_NAME_BYTES]
        )
        if bad_name or bad_print:
            invalid_names += 1
        ids.append(player_id)
        if commentary_id != NO_COMMENTARY_ID:
            comment_ids.append(commentary_id)
        players.append({
            "record_index": index,
            "record_offset": offset,
            "player_id": player_id,
            "commentary_name_id": None if commentary_id == NO_COMMENTARY_ID else commentary_id,
            "commentary_name_raw": commentary_id,
            "name": name,
            "print_name": print_name,
            "name_has_utf8_replacement": bad_name,
            "print_name_has_utf8_replacement": bad_print,
        })

    id_counts: dict[str, int] = {}
    for value in ids:
        key = str(value)
        id_counts[key] = id_counts.get(key, 0) + 1
    comment_counts: dict[str, int] = {}
    for value in comment_ids:
        key = str(value)
        comment_counts[key] = comment_counts.get(key, 0) + 1

    return {
        "format": "PES18_EDIT_DATA",
        "data_size_bytes": len(data),
        "data_header_size": DATA_HEADER_SIZE,
        "player_record_size": PLAYER_RECORD_SIZE,
        "player_table_start": DATA_HEADER_SIZE,
        "player_table_end": player_table_end,
        "player_count": player_count,
        "team_count": team_count,
        "unique_player_id_count": len(set(ids)),
        "duplicate_player_id_count": sum(count > 1 for count in id_counts.values()),
        "nonempty_commentary_reference_count": len(comment_ids),
        "unique_commentary_reference_count": len(set(comment_ids)),
        "duplicate_commentary_reference_count": sum(count > 1 for count in comment_counts.values()),
        "name_fields_with_utf8_replacement": invalid_names,
        "players": players,
        "limitations": [
            "Only the known PES18 player record table is interpreted.",
            "The 32-bit commentary-name field is retained as a reference value; its namespace has not been inferred.",
            "No equality with an R###### audio resource token or KeeyX card ID is assumed.",
            "Player appearance, teams, tactics, and following data sections are not parsed here.",
        ],
    }


def write_outputs(report: dict[str, object], output_json: Path, output_csv: Path | None) -> None:
    output_json.parent.mkdir(parents=True, exist_ok=True)
    output_json.write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    if output_csv is not None:
        output_csv.parent.mkdir(parents=True, exist_ok=True)
        fields = [
            "record_index", "record_offset", "player_id", "commentary_name_id",
            "name", "print_name", "name_has_utf8_replacement", "print_name_has_utf8_replacement",
        ]
        with output_csv.open("w", encoding="utf-8-sig", newline="") as stream:
            writer = csv.DictWriter(stream, fieldnames=fields)
            writer.writeheader()
            for player in report["players"]:
                writer.writerow({key: player[key] for key in fields})


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("data_file", type=Path)
    parser.add_argument("--output-json", type=Path, required=True)
    parser.add_argument("--output-csv", type=Path)
    args = parser.parse_args()
    try:
        payload = args.data_file.read_bytes()
        report = parse_pes18_edit_data(payload)
    except Exception as exc:
        report = {"status": "failed", "error": str(exc)}
        args.output_json.parent.mkdir(parents=True, exist_ok=True)
        args.output_json.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report))
        return 2
    report["status"] = "parsed"
    write_outputs(report, args.output_json, args.output_csv)
    print(json.dumps({
        "status": report["status"],
        "player_count": report["player_count"],
        "team_count": report["team_count"],
        "unique_player_ids": report["unique_player_id_count"],
        "unique_commentary_references": report["unique_commentary_reference_count"],
    }))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
