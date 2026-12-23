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
    from .pesx_decryptor import decrypt_edit_file, PesxError
    from .pes18_edit_data import parse_pes18_edit_data, EditDataError, write_outputs
except ImportError:
    from cpk_archive_batch_audit import parse_slt_listing, safe_member_path, MIB
    from stfs_cpk_audit import StfsPackage, StfsError, TITLE_ID, CONTENT_DLC
    from pesx_decryptor import decrypt_edit_file, PesxError
    from pes18_edit_data import parse_pes18_edit_data, EditDataError, write_outputs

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


def audit_edit_save(save_path: Path, output_dir: Path) -> dict[str, object]:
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
        data_bin = next((entry for entry in package.entries if not entry["directory"] and str(entry["name"]).lower() == "data.bin"), None)
        if data_bin is None:
            raise StfsError("EDIT00000000 STFS package has no data.bin")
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
    pesx = decrypt_edit_file(encrypted, require_edit_type=True)
    edit_data = parse_pes18_edit_data(pesx.data)

    csv_path = output_dir / "pes18-edit-player-commentary-candidates.csv"
    json_path = output_dir / "pes18-edit-player-commentary-candidates.json"
    write_outputs(edit_data, json_path, csv_path)

    return {
        "status": "parsed",
        "stfs_magic": "CON",
        "title_id": f"0x{TITLE_ID:08X}",
        "layout": "save",
        "display_name": package.display_name if "package" in locals() else None,
        "file_table": file_table,
        "data_bin": {
            "size": int(data_bin["size"]),
            "stfs_blocks_verified": read_report["blocks_read"],
            "sha256": encrypted_sha,
            "crc32": read_report["crc32"],
        },
        "pesx": {
            "file_type": pesx.file_type,
            "game_version": pesx.game_version,
            "description_bytes": pesx.description_size,
            "logo_bytes": pesx.logo_size,
            "data_bytes": pesx.data_size,
            "serial_utf16_units": pesx.serial_units,
            "decrypted_data_sha256": hashlib.sha256(pesx.data).hexdigest(),
        },
        "edit_data": {
            key: value for key, value in edit_data.items() if key != "players"
        },
        "players_json": json_path.name,
        "players_csv": csv_path.name,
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
            dp_tmp = temp_root_path / "DpFileList.bin"
            dp_extract = extract_verified_member(
                args.archive, dp_member, dp_tmp, max_bytes=MAX_DP_BYTES
            )
            dp_data = dp_tmp.read_bytes()
            dp_report = parse_dp_file_list(dp_data)
            dp_report["source"] = dp_extract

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
            edit_report = audit_edit_save(save_tmp, args.output)
            edit_report["outer_save"] = save_extract

        report = {
            "status": "complete",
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
    print(json.dumps({
        "status": report["status"],
        "dpfile_entries": dp_report["active_entry_count"],
        "player_count": edit_report["edit_data"]["player_count"],
        "unique_player_ids": edit_report["edit_data"]["unique_player_id_count"],
        "unique_commentary_refs": edit_report["edit_data"]["unique_commentary_reference_count"],
    }))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
