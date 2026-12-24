#!/usr/bin/env python3
"""Summarize exact PES18 player/team database path candidates from CPK TOC JSON reports.

This is a metadata-only inventory. It does not extract or decode any CPK payload
and does not infer that a filename alone contains valid player data.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path

try:
    from .cpk_sparse_utf_inventory import (
        CPK_DIRECTORY_REQUIRED_COLUMNS,
        is_player_database_path,
    )
except ImportError:
    from cpk_sparse_utf_inventory import (
        CPK_DIRECTORY_REQUIRED_COLUMNS,
        is_player_database_path,
    )


def _read_expected_assets(path: Path) -> list[str]:
    assets = []
    seen = set()
    for line_number, raw in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        name = raw.strip()
        if not name:
            continue
        if not name.lower().endswith(".cpk") or "/" in name or "\\" in name:
            raise ValueError(f"unsafe CPK asset name at {path}:{line_number}: {name!r}")
        key = name.casefold()
        if key in seen:
            raise ValueError(f"duplicate CPK asset name at {path}:{line_number}: {name!r}")
        seen.add(key)
        assets.append(name)
    if not assets:
        raise ValueError(f"no expected CPK assets listed in {path}")
    return assets


def _inspect_report(report_path: Path, expected_name: str) -> tuple[dict, list[dict]]:
    try:
        report = json.loads(report_path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        return {
            "asset": expected_name,
            "status": "invalid_report",
            "error": str(exc),
        }, []

    if not isinstance(report, dict):
        return {"asset": expected_name, "status": "invalid_report", "error": "report root is not an object"}, []

    actual_name = str(report.get("file", expected_name))
    if actual_name.casefold() != expected_name.casefold():
        return {
            "asset": expected_name,
            "status": "invalid_report",
            "error": f"report file identity mismatch: {actual_name!r}",
        }, []

    tables = report.get("tables")
    packets = report.get("packets")
    entries = report.get("directory_entries")
    if not isinstance(tables, list) or not isinstance(packets, list) or not isinstance(entries, list):
        return {
            "asset": expected_name,
            "status": "invalid_report",
            "error": "missing tables, packets, or directory_entries list",
        }, []

    toc_packets = [
        packet for packet in packets
        if isinstance(packet, dict)
        and packet.get("kind") == "TOC_HDR"
        and packet.get("table_name")
    ]
    toc_tables = [
        table for table in tables
        if isinstance(table, dict) and "toc" in str(table.get("name", "")).casefold()
    ]
    usable_tables = []
    for table in toc_tables:
        columns = table.get("columns", [])
        column_names = {str(value) for value in columns} if isinstance(columns, list) else set()
        if CPK_DIRECTORY_REQUIRED_COLUMNS.issubset(column_names):
            usable_tables.append(table)

    if not toc_packets:
        status = "toc_unresolved"
    elif not usable_tables:
        status = "toc_schema_unresolved"
    elif not entries:
        status = "directory_entries_empty"
    else:
        status = "directory_schema_resolved"

    candidates = []
    # Never promote filename/path guesses from a TOC whose column schema failed.
    if status == "directory_schema_resolved":
        for entry in entries:
            if not isinstance(entry, dict):
                continue
            path_text = str(entry.get("path", ""))
            if not path_text or not is_player_database_path(path_text):
                continue
            candidates.append({
                "cpk_file": expected_name,
                "path": path_text,
                "table": entry.get("table"),
                "file_size": entry.get("file_size"),
                "extract_size": entry.get("extract_size"),
                "file_offset": entry.get("file_offset"),
                "id": entry.get("id"),
            })

    header = report.get("header_values")
    if not isinstance(header, dict):
        header = {}
    table_summary = [
        {
            "name": table.get("name"),
            "row_count": table.get("row_count"),
            "columns": table.get("columns", []),
        }
        for table in toc_tables
    ]
    return {
        "asset": expected_name,
        "status": status,
        "sha256": report.get("sha256"),
        "size_bytes": report.get("size_bytes"),
        "scan_prefix_bytes": report.get("scan_prefix_bytes"),
        "cpk_mode": header.get("CpkMode"),
        "toc_tables": table_summary,
        "directory_entry_count": len(entries),
        "database_candidate_count": len(candidates),
    }, candidates


def build_inventory(reports_dir: Path, expected_assets_file: Path) -> dict:
    assets = _read_expected_assets(expected_assets_file)
    asset_reports = []
    candidates = []
    missing_reports = []

    for name in assets:
        report_path = reports_dir / f"{name}.json"
        if not report_path.is_file():
            missing_reports.append(name)
            asset_reports.append({"asset": name, "status": "missing_report"})
            continue
        summary, found = _inspect_report(report_path, name)
        asset_reports.append(summary)
        candidates.extend(found)

    resolved_count = sum(
        row.get("status") == "directory_schema_resolved"
        for row in asset_reports
    )
    unresolved_assets = [
        row["asset"] for row in asset_reports
        if row.get("status") != "directory_schema_resolved"
    ]
    return {
        "status": "complete" if not unresolved_assets else "partial",
        "scope": "exact filenames from the supplied CPK asset list; TOC metadata only",
        "expected_asset_count": len(assets),
        "report_found_count": len(assets) - len(missing_reports),
        "directory_schema_resolved_count": resolved_count,
        "directory_schema_unresolved_count": len(unresolved_assets),
        "unresolved_assets": unresolved_assets,
        "database_candidate_count": len(candidates),
        "database_candidates": candidates,
        "asset_reports": asset_reports,
        "limitations": [
            "A resolved TOC establishes directory metadata only; it does not prove payload validity or successful in-game loading.",
            "No match means no exact known database filename/path was found in the resolved TOC entries; unresolved TOCs remain unknown.",
            "No compressed payload was extracted or decoded by this inventory.",
            "Player Identity, Player Appearance, Player Attributes, and Team Assignment remain separate data layers.",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--reports-dir", type=Path, required=True)
    parser.add_argument("--assets-file", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()

    try:
        report = build_inventory(args.reports_dir, args.assets_file)
    except (OSError, ValueError) as exc:
        report = {"status": "rejected", "error": str(exc)}
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report))
        return 2

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": report["status"],
        "expected_assets": report["expected_asset_count"],
        "directory_schema_resolved": report["directory_schema_resolved_count"],
        "database_candidates": report["database_candidate_count"],
        "unresolved_assets": report["unresolved_assets"],
    }, ensure_ascii=False))
    return 0 if report["status"] in ("complete", "partial") else 2


if __name__ == "__main__":
    raise SystemExit(main())
