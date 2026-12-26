#!/usr/bin/env python3
"""Validate and cross-reference PES18 Stadium database records from nicho_stadium.

This audit decodes only the fixed-width Stadium tables whose row geometry and
text fields are source-verified. It preserves unknown prefix/association values
as opaque fields instead of inferring their semantics.
"""
from __future__ import annotations

import argparse
import json
import struct
from pathlib import Path
from typing import Any

STADIUM_RECORD_SIZE = 272
STADIUM_NAME_WIDTH = 121
STADIUM_SLUG_WIDTH = 22
STADIUM_ORDER_RECORD_SIZE = 8
MAX_STADIUM_ROWS = 256
MAX_ORDER_ROWS = 8192
MAX_TEAM_DATABASE_BYTES = 8 * 1024 * 1024


class StadiumDatabaseAuditError(ValueError):
    """A stadium database payload failed a strict structural validation gate."""


def _decode_fixed_utf8(raw: bytes, label: str) -> str:
    if not raw:
        raise StadiumDatabaseAuditError(f"{label}: empty fixed-width field")
    terminator = raw.find(b"\0")
    value_bytes = raw if terminator < 0 else raw[:terminator]
    if terminator >= 0 and any(raw[terminator + 1:]):
        raise StadiumDatabaseAuditError(f"{label}: non-zero padding after NUL terminator")
    try:
        value = value_bytes.decode("utf-8", "strict").strip()
    except UnicodeDecodeError as exc:
        raise StadiumDatabaseAuditError(f"{label}: invalid UTF-8") from exc
    if not value:
        raise StadiumDatabaseAuditError(f"{label}: empty text value")
    return value


def parse_stadium_bin(data: bytes) -> dict[str, Any]:
    if not isinstance(data, bytes) or not data or len(data) % STADIUM_RECORD_SIZE:
        raise StadiumDatabaseAuditError(
            f"Stadium.bin length must be a non-zero multiple of {STADIUM_RECORD_SIZE} bytes"
        )
    count = len(data) // STADIUM_RECORD_SIZE
    if count > MAX_STADIUM_ROWS:
        raise StadiumDatabaseAuditError(f"Stadium.bin record count exceeds {MAX_STADIUM_ROWS}")
    rows: list[dict[str, Any]] = []
    seen: set[int] = set()
    previous = 0
    for index in range(count):
        offset = index * STADIUM_RECORD_SIZE
        record = data[offset:offset + STADIUM_RECORD_SIZE]
        prefix = record[:4]
        stadium_id, opaque_class_code = struct.unpack_from(">HH", record, 4)
        if stadium_id <= 0 or stadium_id in seen:
            raise StadiumDatabaseAuditError(
                f"Stadium.bin row {index}: zero or duplicate stadium ID {stadium_id}"
            )
        if stadium_id <= previous:
            raise StadiumDatabaseAuditError("Stadium.bin IDs are not strictly increasing")
        seen.add(stadium_id)
        previous = stadium_id
        rows.append({
            "row_index": index,
            "record_offset": offset,
            "opaque_prefix_hex": prefix.hex(),
            "stadium_id": stadium_id,
            "opaque_class_code_u16be": opaque_class_code,
            "name_localized": _decode_fixed_utf8(
                record[8:8 + STADIUM_NAME_WIDTH], f"Stadium.bin row {index} localized name"
            ),
            "name_english": _decode_fixed_utf8(
                record[129:129 + STADIUM_NAME_WIDTH], f"Stadium.bin row {index} English name"
            ),
            "slug": _decode_fixed_utf8(
                record[250:250 + STADIUM_SLUG_WIDTH], f"Stadium.bin row {index} slug"
            ),
        })
    return {
        "record_size_bytes": STADIUM_RECORD_SIZE,
        "record_count": count,
        "prefix_layout": ["opaque_4_bytes", "stadium_id:uint16be", "opaque_class_code:uint16be"],
        "text_layout": [
            "name_localized:utf8[121]",
            "name_english:utf8[121]",
            "slug:utf8[22]",
        ],
        "rows": rows,
    }


def parse_stadium_order_bin(data: bytes, stadium_ids: set[int]) -> dict[str, Any]:
    if not isinstance(data, bytes) or not data or len(data) % STADIUM_ORDER_RECORD_SIZE:
        raise StadiumDatabaseAuditError(
            f"StadiumOrder.bin length must be a non-zero multiple of {STADIUM_ORDER_RECORD_SIZE} bytes"
        )
    count = len(data) // STADIUM_ORDER_RECORD_SIZE
    if count > MAX_ORDER_ROWS:
        raise StadiumDatabaseAuditError(f"StadiumOrder.bin record count exceeds {MAX_ORDER_ROWS}")
    rows = []
    seen_orders: set[int] = set()
    for index in range(count):
        offset = index * STADIUM_ORDER_RECORD_SIZE
        order_rank, stadium_id = struct.unpack_from(">HH", data, offset)
        associated_code = int.from_bytes(data[offset + 4:offset + 8], "little")
        if order_rank <= 0 or order_rank in seen_orders:
            raise StadiumDatabaseAuditError(
                f"StadiumOrder.bin row {index}: zero or duplicate order rank {order_rank}"
            )
        if stadium_id not in stadium_ids:
            raise StadiumDatabaseAuditError(
                f"StadiumOrder.bin row {index}: stadium ID {stadium_id} not present in Stadium.bin"
            )
        if associated_code <= 0 or associated_code > 0xFFFFFFFF:
            raise StadiumDatabaseAuditError(
                f"StadiumOrder.bin row {index}: invalid opaque associated code"
            )
        seen_orders.add(order_rank)
        rows.append({
            "row_index": index,
            "order_rank": order_rank,
            "stadium_id": stadium_id,
            "opaque_associated_code_u32le": associated_code,
        })
    return {
        "record_size_bytes": STADIUM_ORDER_RECORD_SIZE,
        "record_count": count,
        "record_layout": [
            "order_rank:uint16be",
            "stadium_id:uint16be",
            "opaque_associated_code:uint32le",
        ],
        "order_ranks_unique": True,
        "rows": rows,
    }


def parse_stadium_order_confederation_bin(
    data: bytes, stadium_ids: set[int]
) -> dict[str, Any]:
    if not isinstance(data, bytes) or not data or len(data) % STADIUM_ORDER_RECORD_SIZE:
        raise StadiumDatabaseAuditError(
            "StadiumOrderInConfederation.bin length must be a non-zero multiple of 8 bytes"
        )
    count = len(data) // STADIUM_ORDER_RECORD_SIZE
    if count > MAX_ORDER_ROWS:
        raise StadiumDatabaseAuditError(
            f"StadiumOrderInConfederation.bin record count exceeds {MAX_ORDER_ROWS}"
        )
    rows = []
    seen_orders: set[int] = set()
    for index in range(count):
        offset = index * STADIUM_ORDER_RECORD_SIZE
        stadium_id, order_rank, opaque_association_code, reserved = struct.unpack_from(
            ">4H", data, offset
        )
        if stadium_id != 0 and stadium_id not in stadium_ids:
            raise StadiumDatabaseAuditError(
                f"StadiumOrderInConfederation.bin row {index}: stadium ID {stadium_id} not present in Stadium.bin"
            )
        if stadium_id == 0 and opaque_association_code != 0:
            raise StadiumDatabaseAuditError(
                f"StadiumOrderInConfederation.bin row {index}: unassigned stadium sentinel has a non-zero association code"
            )
        if order_rank <= 0 or order_rank in seen_orders:
            raise StadiumDatabaseAuditError(
                f"StadiumOrderInConfederation.bin row {index}: zero or duplicate order rank {order_rank}"
            )
        if reserved != 0:
            raise StadiumDatabaseAuditError(
                f"StadiumOrderInConfederation.bin row {index}: reserved uint16be is non-zero"
            )
        seen_orders.add(order_rank)
        rows.append({
            "row_index": index,
            "stadium_id": stadium_id,
            "order_rank": order_rank,
            "opaque_association_code_u16be": opaque_association_code,
            "reserved_u16be": reserved,
        })
    return {
        "record_size_bytes": STADIUM_ORDER_RECORD_SIZE,
        "record_count": count,
        "record_layout": [
            "stadium_id:uint16be",
            "order_rank:uint16be",
            "opaque_association_code:uint16be",
            "reserved:uint16be",
        ],
        "order_ranks_unique": True,
        "reserved_values_zero": True,
        "rows": rows,
    }


def build_report(input_dir: Path) -> dict[str, Any]:
    stadium_path = input_dir / "Stadium.bin"
    order_path = input_dir / "StadiumOrder.bin"
    conf_path = input_dir / "StadiumOrderInConfederation.bin"
    team_path = input_dir / "Team.bin"
    for path in (stadium_path, order_path, conf_path, team_path):
        if not path.is_file():
            raise FileNotFoundError(f"missing required PES18 stadium database file: {path.name}")

    stadium = parse_stadium_bin(stadium_path.read_bytes())
    ids = {int(row["stadium_id"]) for row in stadium["rows"]}
    order = parse_stadium_order_bin(order_path.read_bytes(), ids)
    conf = parse_stadium_order_confederation_bin(conf_path.read_bytes(), ids)

    team_size = team_path.stat().st_size
    if team_size <= 0 or team_size > MAX_TEAM_DATABASE_BYTES:
        raise StadiumDatabaseAuditError(
            f"Team.bin byte length outside accepted bounds: {team_size}"
        )
    team_bytes = team_path.read_bytes()
    team_stride = 168 if team_size % 168 == 0 else None

    by_id = {int(row["stadium_id"]): row for row in stadium["rows"]}
    order_rows = [
        {
            **row,
            "stadium_name_english": by_id[row["stadium_id"]]["name_english"],
            "stadium_slug": by_id[row["stadium_id"]]["slug"],
        }
        for row in order["rows"]
    ]
    conf_rows = [
        {
            **row,
            "stadium_id_assigned": row["stadium_id"] != 0,
            "stadium_name_english": by_id[row["stadium_id"]]["name_english"] if row["stadium_id"] in by_id else None,
            "stadium_slug": by_id[row["stadium_id"]]["slug"] if row["stadium_id"] in by_id else None,
        }
        for row in conf["rows"]
    ]
    return {
        "format": "keeyx-pes18-stadium-database-audit-v1",
        "status": "structured_stadium_records_validated",
        "sources": {
            "Stadium.bin": {"bytes": stadium_path.stat().st_size},
            "StadiumOrder.bin": {"bytes": order_path.stat().st_size},
            "StadiumOrderInConfederation.bin": {"bytes": conf_path.stat().st_size},
            "Team.bin": {
                "bytes": team_size,
                "candidate_record_stride_bytes": team_stride,
                "candidate_record_count": team_size // team_stride if team_stride else None,
                "record_schema_validated": False,
                "note": "Team.bin retained as raw database evidence; record semantics are not inferred by this report.",
            },
        },
        "stadium_table": {k: v for k, v in stadium.items() if k != "rows"},
        "stadiums": stadium["rows"],
        "stadium_order_table": {
            **{k: v for k, v in order.items() if k != "rows"},
            "rows": order_rows,
        },
        "stadium_order_in_confederation_table": {
            **{k: v for k, v in conf.items() if k != "rows"},
            "rows": conf_rows,
        },
        "validated_gates": {
            "stadium_record_stride_and_utf8_fields_valid": True,
            "stadium_ids_unique_and_sorted": True,
            "all_order_stadium_ids_resolve": True,
            "all_confederation_stadium_ids_resolve": True,
            "order_ranks_unique": True,
            "confederation_order_ranks_unique": True,
            "team_schema_validated": False,
            "stadium_geometry_runtime_ready": False,
        },
        "limitations": [
            "The four-byte Stadium.bin prefix and two-byte class/category field remain opaque.",
            "StadiumOrder.bin associated uint32 values are retained as opaque little-endian codes; no team/club meaning is assigned.",
            "StadiumOrderInConfederation.bin association uint16 values are retained as opaque big-endian codes; no confederation semantics are inferred.",
            "Team.bin is not parsed beyond its bounded byte count and candidate 168-byte stride.",
            "Database IDs and names do not prove that a matching stadium geometry, material, weather or Filament runtime scene is installed.",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input-dir", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = build_report(args.input_dir)
    except Exception as exc:
        report = {
            "format": "keeyx-pes18-stadium-database-audit-v1",
            "status": "rejected",
            "error": str(exc)[:1500],
        }
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        print(json.dumps({"status": report["status"], "error": report["error"]}, ensure_ascii=False))
        return 2
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": report["status"],
        "stadium_count": report["stadium_table"]["record_count"],
        "stadium_order_count": report["stadium_order_table"]["record_count"],
        "confederation_order_count": report["stadium_order_in_confederation_table"]["record_count"],
        "team_bytes": report["sources"]["Team.bin"]["bytes"],
        "team_schema_validated": report["validated_gates"]["team_schema_validated"],
        "output": str(args.output),
    }, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
