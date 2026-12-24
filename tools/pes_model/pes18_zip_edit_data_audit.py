#!/usr/bin/env python3
"""Audit and parse the EDIT00000000/data.bin member from the callname patch ZIP."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import zipfile

try:
    from .pes18_edit_data import write_outputs
    from .pes18_edit_payload import EditPayloadError, parse_pes18_edit_payload
except ImportError:
    from pes18_edit_data import write_outputs
    from pes18_edit_payload import EditPayloadError, parse_pes18_edit_payload


MEMBER_PATH = "pes18_elitevippatch_upd2627_callname/SAVE DATA/EDIT00000000/data.bin"
MAX_EDIT_BYTES = 64 * 1024 * 1024


def audit_archive(archive_path: Path, output_dir: Path) -> dict[str, object]:
    output_dir.mkdir(parents=True, exist_ok=True)
    report_path = output_dir / "callname-patch-edit-data-audit.json"
    try:
        with zipfile.ZipFile(archive_path, "r") as archive:
            matches = [info for info in archive.infolist() if info.filename == MEMBER_PATH]
            if len(matches) != 1:
                raise ValueError(
                    f"expected exactly one {MEMBER_PATH!r}, found {len(matches)}"
                )
            info = matches[0]
            if info.file_size <= 0 or info.file_size > MAX_EDIT_BYTES:
                raise ValueError(
                    f"EDIT data member size {info.file_size} is outside 1..{MAX_EDIT_BYTES}"
                )
            with archive.open(info, "r") as stream:
                payload = stream.read(MAX_EDIT_BYTES + 1)
            if len(payload) != info.file_size or len(payload) > MAX_EDIT_BYTES:
                raise ValueError(
                    f"EDIT data member read size mismatch: {len(payload)}/{info.file_size}"
                )

        digest = hashlib.sha256(payload).hexdigest()
        try:
            parsed = parse_pes18_edit_payload(payload)
        except EditPayloadError as exc:
            report = {
                "status": "payload_rejected",
                "source_archive": archive_path.name,
                "member": MEMBER_PATH,
                "size_bytes": len(payload),
                "sha256": digest,
                "diagnostic": exc.as_dict(),
                "limitations": [
                    "ZIP CRC/integrity is checked by the parent release-audit workflow.",
                    "No player rows are emitted unless a supported EDIT payload format validates.",
                ],
            }
        else:
            edit_data = parsed["edit_data"]
            json_path = output_dir / "callname-patch-edit-player-records.json"
            csv_path = output_dir / "callname-patch-edit-player-records.csv"
            write_outputs(edit_data, json_path, csv_path)
            summary = {key: value for key, value in edit_data.items() if key != "players"}
            report = {
                "status": "parsed",
                "source_archive": archive_path.name,
                "member": MEMBER_PATH,
                "size_bytes": len(payload),
                "sha256": digest,
                "payload_format": parsed["payload_format"],
                "edit_data": summary,
                "players_json": json_path.name,
                "players_csv": csv_path.name,
                "limitations": [
                    "Only the known PES18 EDIT player-record table is interpreted.",
                    "Commentary-name IDs are retained as a separate namespace; no equality with R###### resource tokens is assumed.",
                    "No KeeyX eFootball card ID is assigned by this audit.",
                ],
            }
    except (OSError, zipfile.BadZipFile, ValueError) as exc:
        report = {
            "status": "archive_or_member_rejected",
            "source_archive": archive_path.name,
            "error": str(exc),
            "limitations": ["No player rows are emitted after archive/member validation fails."],
        }

    report_path.write_text(
        json.dumps(report, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    print(json.dumps({
        "status": report["status"],
        "member": report.get("member"),
        "payload_format": report.get("payload_format"),
        "player_count": (report.get("edit_data") or {}).get("player_count"),
        "sha256": report.get("sha256"),
        "diagnostic": report.get("diagnostic") or report.get("error"),
    }, ensure_ascii=False))
    return report


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--archive", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    audit_archive(args.archive, args.output)
    # A rejected research input remains a reportable result, not a workflow crash.
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
