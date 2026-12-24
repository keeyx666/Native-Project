#!/usr/bin/env python3
"""Audit PES18 DpFileList and EDIT00000000 save from a verified content.rar.

The DpFileList is parsed as a sequence of 48-byte records. The EDIT save is
validated as an STFS SAVE package, its data.bin is block-hash verified, and
the PESX payload is decrypted in memory with strict segment-length bounds.
Only derived player-reference metadata is written to the workflow artifact;
raw save payloads are not uploaded.
"""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import subprocess
import sys
import tempfile
import zlib

try:
    from .cpk_archive_batch_audit import parse_slt_listing, safe_member_path, MIB
    from .stfs_cpk_audit import StfsPackage, StfsError, TITLE_ID, CONTENT_DLC
    from .pes18_edit_payload import parse_pes18_edit_payload, EditPayloadError
    from .pes18_edit_data import parse_pes18_edit_data, EditDataError, write_outputs
    from .pes18_x360_edit_roster import (
        parse_x360_edit_identity, RosterFormatError,
        write_outputs as write_x360_identity_outputs,
    )
except ImportError:
    from cpk_archive_batch_audit import parse_slt_listing, safe_member_path, MIB
    from stfs_cpk_audit import StfsPackage, StfsError, TITLE_ID, CONTENT_DLC
    from pes18_edit_payload import parse_pes18_edit_payload, EditPayloadError
    from pes18_edit_data import parse_pes18_edit_data, EditDataError, write_outputs
    from pes18_x360_edit_roster import (
        parse_x360_edit_identity, RosterFormatError,
        write_outputs as write_x360_identity_outputs,
    )

DP_MAGIC = 0x00000262
DP_UNKNOWN0 = 100
DP_UNKNOWN1 = 101
DP_RECORD_SIZE = 48
MAX_DP_BYTES = 4 * MIB
MAX_SAVE_BYTES = 64 * MIB

DP_PATH = "content/0000000000000000/4A3007D3/00000001/DpFileList.bin"
EDIT_PATH = "content/E00034BCBD5E2FAD/4A3007D3/00000001/EDIT00000000"


class ArchiveAuditError(ValueError):
    pass


def list_rar_entries(archive: Path) -> list[dict[str, str]]:
    result = subprocess.run(
        ["7z", "l", "-slt", str(archive)],
        capture_output=True,
        text=True,
        check=False,
    )
    if result.returncode != 0:
        raise ArchiveAuditError(
            f"7z listing failed: {(result.stderr or result.stdout)[-2000:]}"
        )
    return parse_slt_listing(result.stdout)


def extract_verified_member(
    archive: Path,
    member: dict[str, object],
    output: Path,
    *,
    max_bytes: int,
    expected_magic: tuple[bytes, ...] | None = None,
) -> dict[str, object]:
    path = safe_member_path(str(member["path"]))
    expected_size = int(member["size"])
    expected_crc = member.get("archive_crc32")
    if expected_size <= 0 or expected_size > max_bytes:
        raise ArchiveAuditError(f"{path}: declared size {expected_size} exceeds limit {max_bytes}")
    if expected_crc is None:
        raise ArchiveAuditError(f"{path}: RAR listing does not expose a CRC32")

    output.parent.mkdir(parents=True, exist_ok=True)
    digest = hashlib.sha256()
    crc = 0
    written = 0
    stderr_text = ""
    with tempfile.TemporaryFile() as stderr_file:
        process = subprocess.Popen(
            ["7z", "x", "-so", "-y", str(archive), path],
            stdout=subprocess.PIPE,
            stderr=stderr_file,
        )
        try:
            assert process.stdout is not None
            with output.open("wb") as sink:
                while True:
                    block = process.stdout.read(1024 * 1024)
                    if not block:
                        break
                    written += len(block)
                    if written > expected_size or written > max_bytes:
                        process.kill()
                        raise ArchiveAuditError(f"{path}: extracted size exceeded declared limit")
                    sink.write(block)
                    digest.update(block)
                    crc = zlib.crc32(block, crc)
            code = process.wait()
        except Exception:
            if process.poll() is None:
                process.kill()
            process.wait()
            output.unlink(missing_ok=True)
            raise
        stderr_file.seek(0)
        stderr_text = stderr_file.read(8192).decode("utf-8", "replace")

    actual_crc = crc & 0xFFFFFFFF
    if code != 0 or written != expected_size or actual_crc != int(expected_crc):
        output.unlink(missing_ok=True)
        raise ArchiveAuditError(
            f"{path}: extraction validation failed (exit={code}, size={written}/{expected_size}, "
            f"CRC={actual_crc:08X}/{int(expected_crc):08X}) {stderr_text[-500:]}"
        )
    prefix = output.read_bytes()[:4]
    if expected_magic and prefix not in expected_magic:
        output.unlink(missing_ok=True)
        raise ArchiveAuditError(f"{path}: unexpected magic {prefix!r}")
    return {
        "path": path,
        "size": written,
        "crc32": f"{actual_crc:08X}",
        "sha256": digest.hexdigest(),
        "magic": prefix.decode("latin-1"),
    }



def extract_dpfile_list_from_stfs(package_path: Path, output_path: Path) -> tuple[dict[str, object], bytes]:
    """Extract the actual DpFileList.bin from its verified STFS wrapper."""
    with StfsPackage(package_path) as package:
        if package.title_id != TITLE_ID:
            raise StfsError(f"wrong DpFileList STFS title ID 0x{package.title_id:08X}")
        if package.content_type != CONTENT_DLC:
            raise StfsError(f"unexpected DpFileList STFS content type 0x{package.content_type:X}")
        matches = [
            entry for entry in package.entries
            if not entry["directory"] and str(entry["name"]).casefold() == "dpfilelist.bin"
        ]
        if len(matches) != 1:
            raise StfsError(f"expected exactly one inner DpFileList.bin, found {len(matches)}")
        entry = matches[0]
        size = int(entry["size"])
        if size < DP_RECORD_SIZE or size > MAX_DP_BYTES:
            raise StfsError(f"inner DpFileList size outside bounds: {size}")
        output_path.parent.mkdir(parents=True, exist_ok=True)
        stream_report = package.stream_entry(entry, output_path)
        data = output_path.read_bytes()
        if len(data) != size or stream_report["size"] != size:
            raise StfsError(f"inner DpFileList short read: {len(data)}/{size}")
        return ({
            "stfs_magic": package.magic,
            "title_id": f"0x{package.title_id:08X}",
            "content_type": package.content_type,
            "metadata_version": package.metadata_version,
            "layout": package.layout,
            "display_name": package.display_name,
            "inner_path": package.entry_path(entry),
            "size_bytes": size,
            "blocks_verified": stream_report["blocks_read"],
            "sha256": stream_report["sha256"],
            "crc32": stream_report["crc32"],
        }, data)


def parse_dp_file_list(data: bytes) -> dict[str, object]:
    if len(data) < DP_RECORD_SIZE or len(data) > MAX_DP_BYTES:
        raise ArchiveAuditError(f"DpFileList size outside bounds: {len(data)}")
    trailing_bytes = len(data) % DP_RECORD_SIZE
    if trailing_bytes and any(data[len(data) - trailing_bytes:]):
        raise ArchiveAuditError("DpFileList has non-zero trailing bytes after complete records")
    entries = []
    empty_seen = False
    total_records = len(data) // DP_RECORD_SIZE
    for index in range(total_records):
        offset = index * DP_RECORD_SIZE
        magic, priority, unknown0, unknown1 = (
            int.from_bytes(data[offset + i:offset + i + 4], "big")
            for i in (0, 4, 8, 12)
        )
        raw_name = data[offset + 16:offset + DP_RECORD_SIZE]
        if magic == priority == unknown0 == unknown1 == 0 and not any(raw_name):
            empty_seen = True
            continue
        if empty_seen:
            raise ArchiveAuditError(f"DpFileList has a non-empty record after empty padding at {index}")
        if magic != DP_MAGIC:
            raise ArchiveAuditError(f"DpFileList record {index} magic 0x{magic:08X} is invalid")
        if unknown0 != DP_UNKNOWN0 or unknown1 != DP_UNKNOWN1:
            raise ArchiveAuditError(
                f"DpFileList record {index} fields {unknown0}/{unknown1} are not 100/101"
            )
        name = raw_name.split(b"\x00", 1)[0].decode("latin-1")
        if not name or "/" in name or "\\" in name or not name.lower().endswith(".cpk"):
            raise ArchiveAuditError(f"DpFileList record {index} has unsafe/non-CPK name {name!r}")
        entries.append({
            "record_index": index,
            "priority": priority,
            "name": name,
        })
    if not entries:
        raise ArchiveAuditError("DpFileList contains no active CPK records")
    names = [row["name"].casefold() for row in entries]
    duplicate_names = sorted(name for name in set(names) if names.count(name) > 1)
    return {
        "status": "parsed",
        "record_size": DP_RECORD_SIZE,
        "total_record_slots": total_records,
        "active_entry_count": len(entries),
        "duplicate_name_count": len(duplicate_names),
        "duplicate_names": duplicate_names,
        "entries": entries,
    }



def normalize_exact_name(value: str) -> str:
    import re
    import unicodedata
    value = unicodedata.normalize("NFKD", value)
    value = "".join(ch for ch in value if not unicodedata.combining(ch))
    value = value.upper()
    value = re.sub(r"[^A-Z0-9 ]+", " ", value)
    return " ".join(value.split())


def compare_callname_crosswalk(
    edit_data: dict[str, object],
    crosswalk_csv: Path,
    output_dir: Path,
) -> dict[str, object]:
    import csv
    import re
    token_pattern = re.compile(r"^R([0-9]{6})$")
    token_rows: dict[int, list[dict[str, str]]] = {}
    with crosswalk_csv.open("r", encoding="utf-8-sig", newline="") as stream:
        for row in csv.DictReader(stream):
            token = str(row.get("resource_token", "")).strip().upper()
            match = token_pattern.fullmatch(token)
            if not match:
                continue
            numeric = int(match.group(1))
            token_rows.setdefault(numeric, []).append(row)

    players = edit_data.get("players", [])
    player_by_id: dict[int, list[dict[str, object]]] = {}
    for player in players:
        player_by_id.setdefault(int(player["player_id"]), []).append(player)

    comment_sources: dict[int, list[dict[str, object]]] = {}
    for player in players:
        reference = player.get("commentary_name_id")
        if reference is None:
            continue
        comment_sources.setdefault(int(reference), []).append(player)

    output_rows = []
    player_id_match_count = 0
    player_id_name_match_count = 0
    commentary_match_count = 0
    commentary_target_resolved_count = 0
    commentary_target_name_match_count = 0
    ambiguous_token_count = 0

    for numeric, rows in sorted(token_rows.items()):
        candidate_names = sorted({
            name.strip()
            for row in rows
            for name in str(row.get("candidate_player_name", "")).split("|")
            if name.strip()
        })
        unique_candidate_names = {
            normalize_exact_name(name) for name in candidate_names if normalize_exact_name(name)
        }
        normalized_candidate_name = next(iter(unique_candidate_names)) if len(unique_candidate_names) == 1 else None

        player_matches = player_by_id.get(numeric, [])
        comment_matches = comment_sources.get(numeric, [])
        if player_matches:
            player_id_match_count += 1
        if comment_matches:
            commentary_match_count += 1
        if len(unique_candidate_names) > 1:
            ambiguous_token_count += 1

        player_name_exact = any(
            normalized_candidate_name is not None
            and normalize_exact_name(str(player.get("name", ""))) == normalized_candidate_name
            for player in player_matches
        )
        if player_name_exact:
            player_id_name_match_count += 1

        target_players = player_matches
        if comment_matches:
            for source_player in comment_matches:
                if player_by_id.get(numeric):
                    commentary_target_resolved_count += 1
            target_players = player_matches

        commentary_target_name_exact = bool(target_players) and any(
            normalized_candidate_name is not None
            and normalize_exact_name(str(player.get("name", ""))) == normalized_candidate_name
            for player in target_players
        )
        if commentary_target_name_exact and comment_matches:
            commentary_target_name_match_count += 1

        output_rows.append({
            "resource_token": f"R{numeric:06d}",
            "candidate_player_name": " | ".join(candidate_names),
            "native_card_id_exact_unique": rows[0].get("native_card_id_exact_unique", ""),
            "native_catalog_exact_name_status": rows[0].get("native_catalog_exact_name_status", ""),
            "token_equals_edit_player_id": bool(player_matches),
            "edit_player_ids": " | ".join(str(p["player_id"]) for p in player_matches),
            "edit_player_names": " | ".join(str(p.get("name", "")) for p in player_matches),
            "player_id_name_exact_match": player_name_exact,
            "token_equals_edit_commentary_reference": bool(comment_matches),
            "commentary_source_player_ids": " | ".join(str(p["player_id"]) for p in comment_matches),
            "commentary_reference_target_resolves": bool(comment_matches and player_matches),
            "commentary_target_name_exact_match": commentary_target_name_exact and bool(comment_matches),
            "candidate_name_conflict": len(unique_candidate_names) > 1,
        })

    csv_path = output_dir / "pes18-callname-token-edit-save-join.csv"
    fields = list(output_rows[0].keys()) if output_rows else [
        "resource_token", "candidate_player_name", "native_card_id_exact_unique",
        "native_catalog_exact_name_status", "token_equals_edit_player_id",
        "edit_player_ids", "edit_player_names", "player_id_name_exact_match",
        "token_equals_edit_commentary_reference", "commentary_source_player_ids",
        "commentary_reference_target_resolves", "commentary_target_name_exact_match",
        "candidate_name_conflict",
    ]
    with csv_path.open("w", encoding="utf-8-sig", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields)
        writer.writeheader()
        writer.writerows(output_rows)

    return {
        "status": "compared",
        "crosswalk_csv": str(crosswalk_csv),
        "crosswalk_row_count": len(output_rows),
        "resource_tokens_equal_to_edit_player_id": player_id_match_count,
        "player_id_name_exact_matches": player_id_name_match_count,
        "resource_tokens_equal_to_edit_commentary_reference": commentary_match_count,
        "commentary_references_resolving_to_edit_player_id": commentary_target_resolved_count,
        "commentary_target_name_exact_matches": commentary_target_name_match_count,
        "tokens_with_conflicting_candidate_names": ambiguous_token_count,
        "join_csv": csv_path.name,
        "limitations": [
            "Numeric token matches are reported as observed equality only; they do not prove shared identifier semantics.",
            "A commentary reference is cross-checked against this save's player IDs only when the target is present in the same save.",
            "Names are compared by exact normalization (case, diacritics, punctuation and whitespace), not fuzzy matching.",
            "KeeyX native card IDs are retained as metadata but are not presumed to equal PES18 IDs.",
        ],
    }


def compare_dpfile_to_cpk_inventory(
    dp_report: dict[str, object],
    cpk_report_path: Path | None,
) -> dict[str, object]:
    if cpk_report_path is None or not cpk_report_path.is_file():
        return {"status": "not_run", "reason": "CPK batch report was not supplied"}
    cpk_report = json.loads(cpk_report_path.read_text(encoding="utf-8"))
    packages = cpk_report.get("cpks", [])
    by_name: dict[str, list[dict[str, object]]] = {}
    for package in packages:
        name = str((package.get("stfs") or {}).get("inner_cpk_name", "")).casefold()
        if name:
            by_name.setdefault(name, []).append(package)

    mappings = []
    missing = []
    duplicate_dp_names = []
    seen = set()
    for entry in dp_report.get("entries", []):
        name = str(entry["name"])
        key = name.casefold()
        matches = by_name.get(key, [])
        if key in seen:
            duplicate_dp_names.append(name)
        seen.add(key)
        if not matches:
            missing.append(name)
        mappings.append({
            "dp_record_index": entry["record_index"],
            "dp_priority": entry["priority"],
            "dp_cpk_name": name,
            "matched_package_count": len(matches),
            "archive_path": matches[0].get("archive_path") if matches else None,
            "stfs_status": (matches[0].get("stfs") or {}).get("status") if matches else None,
            "cpk_inventory_status": matches[0].get("inventory_status") if matches else None,
            "directory_entry_count": (matches[0].get("cpk_inventory") or {}).get("directory_entry_count") if matches else None,
            "inner_cpk_sha256": (matches[0].get("stfs") or {}).get("inner_cpk_sha256") if matches else None,
        })

    dp_names = {str(entry["name"]).casefold() for entry in dp_report.get("entries", [])}
    not_in_dp = sorted(
        str((package.get("stfs") or {}).get("inner_cpk_name", ""))
        for package in packages
        if str((package.get("stfs") or {}).get("inner_cpk_name", "")).casefold() not in dp_names
    )
    matched = sum(item["matched_package_count"] == 1 for item in mappings)
    return {
        "status": "compared",
        "cpk_report": str(cpk_report_path),
        "dpfile_entry_count": len(mappings),
        "matched_dpfile_entries_to_one_package": matched,
        "dpfile_names_missing_from_cpk_inventory": missing,
        "cpk_packages_not_referenced_by_dpfile": not_in_dp,
        "duplicate_dpfile_names": duplicate_dp_names,
        "mappings": mappings,
        "limitations": [
            "This is an exact filename join, not a proof that the game successfully loads or plays each package.",
            "An inner CPK whose STFS or CPK inventory failed may still appear as unmatched.",
        ],
    }

def try_parse_x360_identity(data: bytes) -> dict[str, object]:
    """Try the bounded X360 EDIT identity profile without selecting ID byte order."""
    try:
        report = parse_x360_edit_identity(data)
    except (RosterFormatError, TypeError) as exc:
        return {"status": "rejected", "error": str(exc)}
    return {"status": "parsed", "report": report}


def audit_edit_save(save_path: Path, output_dir: Path, crosswalk_csv: Path | None = None) -> dict[str, object]:
    with StfsPackage(save_path) as package:
        if package.title_id != TITLE_ID:
            raise StfsError(f"wrong save title ID 0x{package.title_id:08X}")
        if package.content_type != CONTENT_DLC:
            raise StfsError(f"unexpected save content type 0x{package.content_type:X}")
        if package.layout != "save":
            raise StfsError(f"expected STFS SAVE layout, got {package.layout}")
        file_table = [
            {
                "path": package.entry_path(entry),
                "directory": bool(entry["directory"]),
                "size": int(entry["size"]),
                "blocks": int(entry["blocks"]),
            }
            for entry in package.entries
        ]
        data_bin_candidates = [
            entry for entry in package.entries
            if not entry["directory"] and str(entry["name"]).casefold() == "data.bin"
        ]
        if not data_bin_candidates:
            raise StfsError("EDIT00000000 STFS package has no data.bin")
        if len(data_bin_candidates) != 1:
            raise StfsError(
                f"EDIT00000000 STFS package has {len(data_bin_candidates)} data.bin candidates; "
                "refusing ambiguous selection"
            )
        data_bin = data_bin_candidates[0]
        data_bin_path = package.entry_path(data_bin)
        save_display_name = package.display_name
        if int(data_bin["size"]) > MAX_SAVE_BYTES:
            raise StfsError(f"data.bin exceeds {MAX_SAVE_BYTES} byte cap")
        import tempfile
        with tempfile.TemporaryDirectory(prefix="keeyx-edit-save-") as temp_root:
            encrypted_path = Path(temp_root) / "data.bin"
            read_report = package.stream_entry(data_bin, encrypted_path)
            if read_report["size"] != int(data_bin["size"]):
                raise StfsError("data.bin size did not match the STFS file table")
            encrypted = encrypted_path.read_bytes()

    encrypted_sha = hashlib.sha256(encrypted).hexdigest()
    try:
        parsed_payload = parse_pes18_edit_payload(encrypted)
    except EditPayloadError as exc:
        # X360 SAVE data.bin uses a distinct EDIT table profile. Try its bounded
        # identity-only parser after the generic PC/PESX paths reject the payload.
        # This does not decode attributes or infer a numeric ID byte order.
        x360_attempt = try_parse_x360_identity(encrypted)
        source_metadata = {
            "path": data_bin_path,
            "size": int(data_bin["size"]),
            "stfs_blocks_verified": read_report["blocks_read"],
            "sha256": encrypted_sha,
            "crc32": read_report["crc32"],
        }
        if x360_attempt["status"] == "parsed":
            x360_report = x360_attempt["report"]
            assert isinstance(x360_report, dict)
            x360_summary = {
                key: value for key, value in x360_report.items()
                if key != "players"
            }
            x360_output_dir = output_dir / "x360-identity-index"
            write_x360_identity_outputs(x360_report, x360_output_dir)
            return {
                "status": "identity_indexed_attributes_unvalidated",
                "stfs_magic": "CON",
                "title_id": f"0x{TITLE_ID:08X}",
                "layout": "save",
                "display_name": save_display_name,
                "file_table": file_table,
                "data_bin": source_metadata,
                "generic_payload_diagnostic": exc.as_dict(),
                "x360_identity_index": {
                    "status": "identity_indexed_attributes_unvalidated",
                    "report": x360_summary,
                    "json": "x360-identity-index/pes18-x360-edit-identity-audit.json",
                    "csv": "x360-identity-index/pes18-x360-player-identities.csv",
                },
                "limitations": [
                    "The STFS SAVE container and data.bin block hashes were verified.",
                    "The generic PC EDIT and full PESX interpretations rejected this payload.",
                    "The separate X360 profile validated bounded identity fields only.",
                    "Numeric player-ID byte order remains unresolved; both LE and BE candidates are retained.",
                    "Player attributes, positions, skills, ratings, teams and transfers are not decoded.",
                    "The raw encrypted or decrypted save payload is not included in the artifact.",
                ],
            }
        # A failed X360 profile remains a diagnostic rejection, not an empty roster.
        return {
            "status": "payload_rejected",
            "stfs_magic": "CON",
            "title_id": f"0x{TITLE_ID:08X}",
            "layout": "save",
            "display_name": save_display_name,
            "file_table": file_table,
            "data_bin": source_metadata,
            "payload_diagnostic": exc.as_dict(),
            "x360_identity_diagnostic": x360_attempt,
            "limitations": [
                "The STFS SAVE container and data.bin block hashes were verified.",
                "Generic PC/PESX and bounded X360 identity interpretations were attempted.",
                "Player rows were not exported because no supported payload profile validated.",
                "The raw encrypted or decrypted save payload is not included in the artifact.",
            ],
        }
    edit_data = parsed_payload["edit_data"]

    token_join = (
        compare_callname_crosswalk(edit_data, crosswalk_csv, output_dir)
        if crosswalk_csv is not None and crosswalk_csv.is_file()
        else {"status": "not_run", "reason": "crosswalk CSV not supplied"}
    )

    csv_path = output_dir / "pes18-edit-player-commentary-candidates.csv"
    json_path = output_dir / "pes18-edit-player-commentary-candidates.json"
    write_outputs(edit_data, json_path, csv_path)

    return {
        "status": "parsed",
        "stfs_magic": "CON",
        "title_id": f"0x{TITLE_ID:08X}",
        "layout": "save",
        "display_name": save_display_name,
        "file_table": file_table,
        "data_bin": {
            "size": int(data_bin["size"]),
            "stfs_blocks_verified": read_report["blocks_read"],
            "sha256": encrypted_sha,
            "crc32": read_report["crc32"],
        },
        "edit_payload_format": parsed_payload["payload_format"],
        "pesx": parsed_payload.get("pesx_metadata"),
        "edit_data": {
            key: value for key, value in edit_data.items() if key != "players"
        },
        "players_json": json_path.name,
        "players_csv": csv_path.name,
        "callname_token_join": token_join,
        "limitations": [
            "Only the PES18 player table in EDIT data was parsed.",
            "No equality between commentary_name_id and R###### audio resource tokens is assumed.",
            "No KeeyX card ID join is performed in this step.",
            "The raw encrypted or decrypted save payload is not included in the artifact.",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--archive", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--dp-path", default=DP_PATH)
    parser.add_argument("--edit-path", default=EDIT_PATH)
    parser.add_argument("--crosswalk-csv", type=Path)
    parser.add_argument("--cpk-report", type=Path)
    args = parser.parse_args()

    args.output.mkdir(parents=True, exist_ok=True)
    try:
        listed = list_rar_entries(args.archive)
        by_path = {
            str(row.get("Path", "")): row
            for row in listed
            if row.get("Path")
        }
        for wanted in (args.dp_path, args.edit_path):
            if wanted not in by_path:
                raise ArchiveAuditError(f"required RAR member not found: {wanted}")

        dp_row = by_path[args.dp_path]
        dp_member = {
            "path": args.dp_path,
            "size": int(dp_row["Size"]),
            "archive_crc32": int(dp_row["CRC"], 16),
        }
        with tempfile.TemporaryDirectory(prefix="keeyx-save-dp-") as temp_root:
            temp_root_path = Path(temp_root)
            dp_tmp = temp_root_path / "DpFileList.con"
            dp_extract = extract_verified_member(
                args.archive, dp_member, dp_tmp, max_bytes=MAX_SAVE_BYTES,
                expected_magic=(b"CON ", b"LIVE", b"PIRS"),
            )
            dp_inner_tmp = temp_root_path / "DpFileList.raw"
            dp_stfs_report, dp_data = extract_dpfile_list_from_stfs(dp_tmp, dp_inner_tmp)
            dp_report = parse_dp_file_list(dp_data)
            dp_report["source"] = dp_extract
            dp_report["stfs_payload"] = dp_stfs_report
            dp_report["cpk_inventory_join"] = compare_dpfile_to_cpk_inventory(
                dp_report, args.cpk_report
            )

            edit_row = by_path[args.edit_path]
            edit_member = {
                "path": args.edit_path,
                "size": int(edit_row["Size"]),
                "archive_crc32": int(edit_row["CRC"], 16),
            }
            save_tmp = temp_root_path / "EDIT00000000.con"
            save_extract = extract_verified_member(
                args.archive,
                edit_member,
                save_tmp,
                max_bytes=MAX_SAVE_BYTES,
                expected_magic=(b"CON ", b"LIVE", b"PIRS"),
            )
            edit_report = audit_edit_save(save_tmp, args.output, args.crosswalk_csv)
            edit_report["outer_save"] = save_extract

        report = {
            "status": "complete" if edit_report.get("status") == "parsed" else "partial",
            "dp_file_list": dp_report,
            "edit_save": edit_report,
            "crosswalk_status": "not_joined",
            "limitations": [
                "DpFileList entries identify patch CPK filenames and priorities; they do not prove player IDs.",
                "EDIT commentary IDs remain a separate identifier namespace until independently joined to the EditPlayerName resource-token bank.",
            ],
        }
    except Exception as exc:
        report = {"status": "failed", "error": str(exc)}
        args.output.mkdir(parents=True, exist_ok=True)
        (args.output / "pes18-save-dpfile-audit.json").write_text(
            json.dumps(report, indent=2, ensure_ascii=False) + "\n",
            encoding="utf-8",
        )
        print(json.dumps(report))
        return 2

    (args.output / "pes18-save-dpfile-audit.json").write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    edit_summary = edit_report.get("edit_data", {})
    print(json.dumps({
        "status": report["status"],
        "dpfile_entries": dp_report["active_entry_count"],
        "edit_save_status": edit_report.get("status"),
        "player_count": edit_summary.get("player_count"),
        "unique_player_ids": edit_summary.get("unique_player_id_count"),
        "unique_commentary_refs": edit_summary.get("unique_commentary_reference_count"),
        "pesx_diagnostic": edit_report.get("pesx_diagnostic"),
    }))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
