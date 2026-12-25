#!/usr/bin/env python3
"""Bounded DT10 PES18 database payload extraction and record-alignment audit.

Only exact common/etc/pesdb/*.bin entries from one direct DT CPK are read.
No binary payload is written to reports or copied into Android production data.
"""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
from typing import Any

try:
    from .cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk
    from .crilayla import extract_cpk_payload
    from .pes18_pesdb import (
        Pes18DatabaseError,
        parse_player_assignment_bin,
        parse_player_bin,
        parse_team_bin,
    )
    from .pes18_x360_database_extract import (
        DatabaseExtractError,
        cpk_entry_absolute_range,
        decode_wesys_payload,
    )
except ImportError:
    from cpk_sparse_utf_inventory import has_usable_cpk_directory, inventory_cpk
    from crilayla import extract_cpk_payload
    from pes18_pesdb import (
        Pes18DatabaseError,
        parse_player_assignment_bin,
        parse_player_bin,
        parse_team_bin,
    )
    from pes18_x360_database_extract import (
        DatabaseExtractError,
        cpk_entry_absolute_range,
        decode_wesys_payload,
    )

FORMAT = "keeyx-pes18-dt10-database-entry-audit-v1"
EXPECTED_NAME = "dt10_x36.cpk"
EXPECTED_SIZE = 1_105_920
EXPECTED_SHA256 = "c28ff1ca2f850205c36bb1655c94a687afeb5e96e5402ae122b0ce58cc6e965c"
MAX_ENTRY_BYTES = 4 * 1024 * 1024
MAX_PREFIX_BYTES = 512
PLAYER_TEAM_PREFIX_SEARCH_BYTES = 512
ASSIGNMENT_PREFIX_SEARCH_BYTES = 64
EXPECTED_PATHS = {
    "common/etc/pesdb/Coach.bin",
    "common/etc/pesdb/Competition.bin",
    "common/etc/pesdb/CompetitionEntry.bin",
    "common/etc/pesdb/CompetitionRegulation.bin",
    "common/etc/pesdb/Player.bin",
    "common/etc/pesdb/PlayerAssignment.bin",
    "common/etc/pesdb/Stadium.bin",
    "common/etc/pesdb/Tactics.bin",
    "common/etc/pesdb/TacticsFormation.bin",
    "common/etc/pesdb/Team.bin",
}


class Dt10DatabaseAuditError(ValueError):
    """Invalid DT10 source, entry range, or PESDB alignment evidence."""


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def candidate_prefix_offsets(data_length: int, stride: int,
                             max_prefix: int = MAX_PREFIX_BYTES) -> list[int]:
    """Enumerate prefix lengths that align the remaining bytes to a known stride."""
    if data_length <= 0 or stride <= 0 or max_prefix < 0:
        raise Dt10DatabaseAuditError("invalid length, stride, or prefix bound")
    first = data_length % stride
    return [
        offset for offset in range(first, min(max_prefix, data_length - 1) + 1, stride)
        if (data_length - offset) > 0
    ]


def _player_candidates(payload: bytes) -> list[dict[str, Any]]:
    candidates = []
    for prefix in candidate_prefix_offsets(len(payload), 192, PLAYER_TEAM_PREFIX_SEARCH_BYTES):
        try:
            parsed = parse_player_bin(payload[prefix:])
        except Pes18DatabaseError:
            continue
        record_count = parsed["record_count"]
        if record_count <= 0:
            continue
        candidates.append({
            "prefix_bytes": prefix,
            "record_size": 192,
            "record_count": record_count,
            "unique_id_count": parsed["unique_id_count"],
            "duplicate_record_count": parsed["duplicate_record_count"],
            "missing_name_count": parsed["missing_name_count"],
            "utf8_replacement_records": parsed["utf8_replacement_records"],
            "id_min": parsed["id_min"],
            "id_max": parsed["id_max"],
            "_ids": parsed["ids"],
        })
    return candidates


def _team_candidates(payload: bytes) -> list[dict[str, Any]]:
    candidates = []
    for prefix in candidate_prefix_offsets(len(payload), 1400, PLAYER_TEAM_PREFIX_SEARCH_BYTES):
        try:
            parsed = parse_team_bin(payload[prefix:])
        except Pes18DatabaseError:
            continue
        record_count = parsed["record_count"]
        if record_count <= 0:
            continue
        candidates.append({
            "prefix_bytes": prefix,
            "record_size": 1400,
            "record_count": record_count,
            "unique_id_count": parsed["unique_id_count"],
            "duplicate_record_count": parsed["duplicate_record_count"],
            "missing_english_name_count": parsed["missing_english_name_count"],
            "utf8_replacement_records": parsed["utf8_replacement_records"],
            "id_min": parsed["id_min"],
            "id_max": parsed["id_max"],
            "_ids": parsed["ids"],
        })
    return candidates


def _assignment_candidates(payload: bytes, player_ids: set[int],
                           team_ids: set[int]) -> list[dict[str, Any]]:
    candidates = []
    for prefix in candidate_prefix_offsets(len(payload), 16, ASSIGNMENT_PREFIX_SEARCH_BYTES):
        try:
            parsed = parse_player_assignment_bin(payload[prefix:], player_ids, team_ids)
        except Pes18DatabaseError:
            continue
        candidates.append({
            "prefix_bytes": prefix,
            "record_size": 16,
            "record_count": parsed["record_count"],
            "unique_player_count": parsed["unique_player_count"],
            "unique_team_count": parsed["unique_team_count"],
            "unique_player_team_links": parsed["unique_player_team_links"],
            "duplicate_player_team_link_count": parsed["duplicate_player_team_link_count"],
            "missing_player_references": parsed["missing_player_references"],
            "missing_team_references": parsed["missing_team_references"],
        })
    return candidates


def _extract_selected_entries(cpk_path: Path, inventory: dict[str, Any]) -> dict[str, dict[str, Any]]:
    header = inventory.get("header_values")
    if not isinstance(header, dict):
        raise Dt10DatabaseAuditError("validated CpkHeader values are absent")
    content_offset = header.get("ContentOffset")
    toc_offset = header.get("TocOffset")
    if not isinstance(content_offset, int) or not isinstance(toc_offset, int):
        raise Dt10DatabaseAuditError("CPK ContentOffset/TocOffset are not integers")
    data_start = max(content_offset, toc_offset)
    cpk_size = cpk_path.stat().st_size

    found: dict[str, dict[str, Any]] = {}
    with cpk_path.open("rb") as source:
        for row in inventory.get("directory_entries", []):
            path = str(row.get("path", "")).replace("\\", "/")
            if path not in EXPECTED_PATHS:
                continue
            if path in found:
                raise Dt10DatabaseAuditError(f"duplicate exact PESDB path in TOC: {path}")
            safe = PurePosixPath(path)
            if safe.is_absolute() or any(part in ("", ".", "..") for part in path.split("/")):
                raise Dt10DatabaseAuditError(f"unsafe PESDB path: {path}")
            absolute, stored_size, extract_size = cpk_entry_absolute_range(header, row, cpk_size)
            if absolute < data_start:
                raise Dt10DatabaseAuditError(
                    f"{path}: entry begins before CPK content region: {absolute} < {data_start}"
                )
            if stored_size > MAX_ENTRY_BYTES or extract_size > MAX_ENTRY_BYTES:
                raise Dt10DatabaseAuditError(f"{path}: database entry exceeds bounded extraction limit")
            source.seek(absolute)
            stored = source.read(stored_size)
            if len(stored) != stored_size:
                raise Dt10DatabaseAuditError(f"{path}: short source read")
            decoded, codec = extract_cpk_payload(
                stored,
                stored_size=stored_size,
                extract_size=extract_size,
                max_output_size=MAX_ENTRY_BYTES,
            )
            payload, wesys = decode_wesys_payload(decoded, max_output_size=MAX_ENTRY_BYTES)
            found[path] = {
                "path": path,
                "absolute_offset": absolute,
                "file_offset": row.get("file_offset"),
                "stored_size": stored_size,
                "extract_size": extract_size,
                "stored_sha256": sha256(stored),
                "decoded_sha256": sha256(decoded),
                "payload_sha256": sha256(payload),
                "payload_size": len(payload),
                "first_64_bytes_hex": payload[:64].hex(),
                "cpk_codec": codec,
                "wesys": wesys,
                "_payload": payload,
            }
    missing = sorted(EXPECTED_PATHS - set(found))
    if missing:
        raise Dt10DatabaseAuditError("DT10 PESDB paths missing: " + ", ".join(missing))
    return found



def validate_x360_big_endian_tables(player_payload: bytes, team_payload: bytes,
                                    assignment_payload: bytes) -> dict[str, Any]:
    """Validate zero-prefix X360 big-endian identities and their assignment links.

    The fourth assignment word is preserved as opaque; only the first three
    big-endian identity fields are interpreted. No prefix bytes are stripped.
    """
    import struct
    from collections import Counter

    if not player_payload or len(player_payload) % 192:
        raise Dt10DatabaseAuditError(
            f"Player.bin decoded size {len(player_payload)} is not a multiple of 192"
        )
    if not team_payload or len(team_payload) % 1400:
        raise Dt10DatabaseAuditError(
            f"Team.bin decoded size {len(team_payload)} is not a multiple of 1400"
        )
    if not assignment_payload or len(assignment_payload) % 16:
        raise Dt10DatabaseAuditError(
            f"PlayerAssignment.bin decoded size {len(assignment_payload)} is not a multiple of 16"
        )

    player_ids = []
    missing_player_names = 0
    player_utf8_replacements = 0
    for index in range(0, len(player_payload), 192):
        row = player_payload[index:index + 192]
        player_id = struct.unpack_from(">I", row, 8)[0]
        if player_id == 0:
            raise Dt10DatabaseAuditError(
                f"Player.bin big-endian record {index // 192} has zero ID"
            )
        raw_name = row[144:192].split(b"\x00", 1)[0]
        name = raw_name.decode("utf-8", "replace").strip()
        player_utf8_replacements += int("\ufffd" in name)
        missing_player_names += int(not name)
        player_ids.append(player_id)

    team_ids = []
    missing_team_names = 0
    team_utf8_replacements = 0
    for index in range(0, len(team_payload), 1400):
        row = team_payload[index:index + 1400]
        team_id = struct.unpack_from(">I", row, 8)[0]
        if team_id == 0:
            raise Dt10DatabaseAuditError(
                f"Team.bin big-endian record {index // 1400} has zero ID"
            )
        raw_name = row[24:94].split(b"\x00", 1)[0]
        name = raw_name.decode("utf-8", "replace").strip()
        team_utf8_replacements += int("\ufffd" in name)
        missing_team_names += int(not name)
        team_ids.append(team_id)

    player_set, team_set = set(player_ids), set(team_ids)
    assignment_pairs = set()
    duplicate_pairs = 0
    missing_players = set()
    missing_teams = set()
    zero_entry_ids = 0
    assignment_count = 0
    for index in range(0, len(assignment_payload), 16):
        row = assignment_payload[index:index + 16]
        entry_id, player_id, team_id = struct.unpack_from(">III", row, 0)
        # The fourth 32-bit word is intentionally left opaque.
        if entry_id == 0 or player_id == 0 or team_id == 0:
            zero_entry_ids += 1
        if player_id not in player_set:
            missing_players.add(player_id)
        if team_id not in team_set:
            missing_teams.add(team_id)
        pair = (player_id, team_id)
        if pair in assignment_pairs:
            duplicate_pairs += 1
        assignment_pairs.add(pair)
        assignment_count += 1

    valid = (
        zero_entry_ids == 0
        and not missing_players
        and not missing_teams
        and assignment_count > 0
    )
    return {
        "byte_order": "big-endian (X360 candidate)",
        "prefix_bytes": 0,
        "player": {
            "record_size": 192,
            "record_count": len(player_ids),
            "unique_id_count": len(set(player_ids)),
            "duplicate_record_count": len(player_ids) - len(set(player_ids)),
            "id_min": min(player_ids),
            "id_max": max(player_ids),
            "missing_name_count": missing_player_names,
            "utf8_replacement_records": player_utf8_replacements,
            "first_ids": player_ids[:8],
        },
        "team": {
            "record_size": 1400,
            "record_count": len(team_ids),
            "unique_id_count": len(set(team_ids)),
            "duplicate_record_count": len(team_ids) - len(set(team_ids)),
            "id_min": min(team_ids),
            "id_max": max(team_ids),
            "missing_name_count": missing_team_names,
            "utf8_replacement_records": team_utf8_replacements,
            "first_ids": team_ids[:8],
        },
        "player_assignment": {
            "record_size": 16,
            "record_count": assignment_count,
            "unique_player_count": len({player for player, _team in assignment_pairs}),
            "unique_team_count": len({team for _player, team in assignment_pairs}),
            "unique_player_team_links": len(assignment_pairs),
            "duplicate_player_team_link_count": duplicate_pairs,
            "zero_identity_word_record_count": zero_entry_ids,
            "missing_player_reference_count": len(missing_players),
            "missing_player_reference_samples": sorted(missing_players)[:20],
            "missing_team_reference_count": len(missing_teams),
            "missing_team_reference_samples": sorted(missing_teams)[:20],
        },
        "cross_reference_valid": valid,
        "fourth_assignment_word_interpretation": "opaque; not decoded",
        "interpretation": (
            "This validates big-endian ID positions and assignment links at prefix zero. "
            "It does not independently validate every player attribute field or identify "
            "the meaning of opaque words."
        ),
    }

def audit_dt10(cpk_path: Path) -> dict[str, Any]:
    if not cpk_path.is_file():
        raise Dt10DatabaseAuditError("DT10 CPK file is missing")
    if cpk_path.name != EXPECTED_NAME:
        raise Dt10DatabaseAuditError(f"expected {EXPECTED_NAME}, got {cpk_path.name}")
    size = cpk_path.stat().st_size
    if size != EXPECTED_SIZE:
        raise Dt10DatabaseAuditError(f"Release file size mismatch: {size} != {EXPECTED_SIZE}")
    source_hash = sha256(cpk_path.read_bytes())
    if source_hash != EXPECTED_SHA256:
        raise Dt10DatabaseAuditError("DT10 Release SHA-256 mismatch")

    inventory = inventory_cpk(cpk_path)
    if not has_usable_cpk_directory(inventory):
        raise Dt10DatabaseAuditError("DT10 CPK directory TOC is not schema-validated")
    extracted = _extract_selected_entries(cpk_path, inventory)
    player = extracted["common/etc/pesdb/Player.bin"]["_payload"]
    teams = extracted["common/etc/pesdb/Team.bin"]["_payload"]
    assignments = extracted["common/etc/pesdb/PlayerAssignment.bin"]["_payload"]

    players = _player_candidates(player)
    team_rows = _team_candidates(teams)
    assignment_alignment_candidates = []
    for player_candidate in players:
        for team_candidate in team_rows:
            linked = _assignment_candidates(
                assignments, player_candidate["_ids"], team_candidate["_ids"]
            )
            for assignment_candidate in linked:
                assignment_alignment_candidates.append({
                    "player_prefix_bytes": player_candidate["prefix_bytes"],
                    "team_prefix_bytes": team_candidate["prefix_bytes"],
                    **assignment_candidate,
                    "player_record_count": player_candidate["record_count"],
                    "team_record_count": team_candidate["record_count"],
                })

    unique_alignment = len(assignment_alignment_candidates) == 1
    x360_big_endian = validate_x360_big_endian_tables(player, teams, assignments)
    public_entries = []
    for path in sorted(extracted):
        row = {key: value for key, value in extracted[path].items() if key != "_payload"}
        public_entries.append(row)

    safe_player_candidates = [
        {key: value for key, value in row.items() if key != "_ids"} for row in players
    ]
    safe_team_candidates = [
        {key: value for key, value in row.items() if key != "_ids"} for row in team_rows
    ]
    return {
        "format": FORMAT,
        "source": {
            "file": cpk_path.name,
            "size_bytes": size,
            "sha256": source_hash,
            "release_tag": "leeyx-body-v11",
        },
        "cpk": {
            "header_content_offset": inventory["header_values"].get("ContentOffset"),
            "header_toc_offset": inventory["header_values"].get("TocOffset"),
            "entry_address_base": min(
                inventory["header_values"]["ContentOffset"],
                inventory["header_values"]["TocOffset"],
            ),
            "directory_status": "parsed",
            "directory_entry_count": inventory.get("directory_entry_count"),
        },
        "extracted_entry_count": len(public_entries),
        "entries": public_entries,
        "record_alignment": {
            "x360_big_endian_zero_prefix": x360_big_endian,
            "legacy_little_endian_hypotheses": {
                "player": {
                "payload_bytes": len(player),
                "expected_stride": 192,
                "candidates": safe_player_candidates,
            },
            "team": {
                "payload_bytes": len(teams),
                "expected_stride": 1400,
                "candidates": safe_team_candidates,
            },
            },
            "legacy_little_endian_player_assignment": {
                "payload_bytes": len(assignments),
                "expected_stride": 16,
                "standalone_prefix_candidates": candidate_prefix_offsets(
                    len(assignments), 16, ASSIGNMENT_PREFIX_SEARCH_BYTES
                ),
            },
            "cross_reference_valid_alignment_candidates": assignment_alignment_candidates,
            "legacy_little_endian_unique_alignment_candidate": unique_alignment,
            "x360_big_endian_cross_reference_valid": x360_big_endian["cross_reference_valid"],
            "search_bounds": {
                "player_team_prefix_bytes": PLAYER_TEAM_PREFIX_SEARCH_BYTES,
                "assignment_prefix_bytes": ASSIGNMENT_PREFIX_SEARCH_BYTES,
            },
            "interpretation": (
                "Candidate prefixes are arithmetic/schema-fit hypotheses only. A unique "
                "cross-reference alignment does not prove the bytes before the records are a header "
                "or establish their field semantics. No bytes were trimmed or promoted."
            ),
        },
        "gates": {
            "release_size_sha256_verified": True,
            "cpk_toc_schema_validated": True,
            "all_ten_database_payload_ranges_bounded": True,
            "all_ten_payload_hashes_recorded": True,
            "legacy_little_endian_alignment_unique": unique_alignment,
            "player_team_assignment_big_endian_identity_links_validated": x360_big_endian["cross_reference_valid"],
            "record_prefix_semantics_verified": False,
            "player_attribute_semantics_verified": False,
            "database_imported_into_keeyx_career": False,
        },
        "limitations": [
            "Only the ten exact common/etc/pesdb/*.bin TOC entries are read.",
            "No RAR volume, ZIP patch, STFS container, or executable is used.",
            "Payload hashes and record-layout candidates are evidence; unknown prefixes are preserved.",
            "No database files are copied into production resources or an active career save.",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cpk", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = audit_dt10(args.cpk)
    except Exception as exc:
        report = {
            "format": FORMAT,
            "source": {"file": args.cpk.name},
            "status": "rejected",
            "error": f"{type(exc).__name__}: {exc}",
        }
        exit_code = 2
    else:
        report["status"] = (
            "x360_big_endian_identity_links_validated"
            if report["record_alignment"]["x360_big_endian_cross_reference_valid"]
            else "payloads_extracted_alignment_unresolved"
        )
        exit_code = 0
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    print(json.dumps({
        "status": report.get("status"),
        "source": report.get("source"),
        "extracted_entry_count": report.get("extracted_entry_count"),
        "x360_big_endian_cross_reference_valid": report.get("record_alignment", {}).get("x360_big_endian_cross_reference_valid"),
        "x360_player_records": report.get("record_alignment", {}).get("x360_big_endian_zero_prefix", {}).get("player", {}).get("record_count"),
        "x360_team_records": report.get("record_alignment", {}).get("x360_big_endian_zero_prefix", {}).get("team", {}).get("record_count"),
        "x360_assignment_records": report.get("record_alignment", {}).get("x360_big_endian_zero_prefix", {}).get("player_assignment", {}).get("record_count"),
        "legacy_little_endian_cross_reference_candidates": len(
            report.get("record_alignment", {}).get("cross_reference_valid_alignment_candidates", [])
        ),
        "error": report.get("error"),
    }, ensure_ascii=False))
    return exit_code


if __name__ == "__main__":
    raise SystemExit(main())
