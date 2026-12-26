#!/usr/bin/env python3
"""Cross-reference PES18 X360 EDIT Team Emblem fields against MINI patch emb_#### assets.

The 16-bit EDIT field is tested in both byte orders. An endian is selected only
when one candidate has strong exact-ID coverage and the alternative does not.
No team-to-emblem mapping is guessed when the evidence is ambiguous.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import zipfile
from collections import Counter
from pathlib import Path
from typing import Any

try:
    from .pes18_release_zip_metadata_inventory import (
        HttpRangeReader,
        fetch_release_manifest,
    )
    from .pes18_x360_edit_roster import parse_x360_edit_identity
except ImportError:
    from pes18_release_zip_metadata_inventory import HttpRangeReader, fetch_release_manifest
    from pes18_x360_edit_roster import parse_x360_edit_identity


RELEASE_ASSET = "pes18_elitevippatch_upd2627_callname.1.zip"
EDIT_MEMBER = "pes18_elitevippatch_upd2627_callname/SAVE DATA/EDIT00000000/data.bin"
EXPECTED_RELEASE_SHA256 = "d837a165edfe96986b4586605269c99205b3000b6be66971ad28e0a35b9cb4ab"
MAX_EDIT_BYTES = 64 * 1024 * 1024
TEAM_ID_PATTERN = re.compile(r"/uniform/team/(\d+)/", re.I)
EMBLEM_PATTERN = re.compile(r"/emb_(\d+)(?:_l)?\.(png|dds)$", re.I)


class CrosswalkError(ValueError):
    """Release member, EDIT schema, or crosswalk evidence is invalid."""


def build_emblem_path_map(directory_entries: list[dict[str, Any]]) -> dict[int, str]:
    """Choose a canonical emblem path per numeric ID; prefer regular PNG over DDS/low-res."""
    candidates: dict[int, list[tuple[int, str]]] = {}
    for row in directory_entries:
        path = str(row.get("path", ""))
        match = EMBLEM_PATTERN.search(path)
        if not match:
            continue
        emblem_id = int(match.group(1))
        lower = path.casefold()
        rank = 0
        if lower.endswith(".dds"):
            rank += 2
        if "_l." in lower:
            rank += 4
        candidates.setdefault(emblem_id, []).append((rank, path))
    return {
        emblem_id: sorted(paths, key=lambda item: (item[0], item[1]))[0][1]
        for emblem_id, paths in sorted(candidates.items())
    }


def extract_kit_team_ids(directory_entries: list[dict[str, Any]]) -> set[int]:
    result: set[int] = set()
    for row in directory_entries:
        match = TEAM_ID_PATTERN.search(str(row.get("path", "")))
        if match:
            result.add(int(match.group(1)))
    return result


def build_crosswalk(
    teams: list[dict[str, Any]],
    emblem_paths: dict[int, str],
    kit_team_ids: set[int],
) -> dict[str, Any]:
    if not teams:
        raise CrosswalkError("EDIT parser returned no Team records")
    if not emblem_paths:
        raise CrosswalkError("emblema index contains no emb_#### PNG/DDS paths")

    default_markers = {0, 0x00FF, 0xFFFF}
    endian_stats: dict[str, dict[str, Any]] = {}
    for endian in ("be", "le"):
        values = [
            int(row[f"team_emblem_id_{endian}_candidate"])
            for row in teams
        ]
        non_default = [value for value in values if value not in default_markers]
        matched = [value for value in non_default if value in emblem_paths]
        endian_stats[endian] = {
            "team_records": len(teams),
            "non_default_reference_count": len(non_default),
            "exact_emblem_id_match_count": len(matched),
            "unique_exact_emblem_id_match_count": len(set(matched)),
            "coverage": (len(matched) / len(non_default)) if non_default else 0.0,
            "candidate_match_counts": dict(sorted(Counter(matched).items())),
            "non_default_values_not_in_emblema_index": sorted(set(non_default) - set(emblem_paths)),
        }

    be = endian_stats["be"]
    le = endian_stats["le"]
    selected: str | None = None
    # Strong-evidence gate: at least 80% exact-ID coverage, while the opposite
    # byte order must explain no more than 10% of the same team's non-default fields.
    if be["non_default_reference_count"] and be["coverage"] >= 0.80:
        other_coverage = le["coverage"]
        if other_coverage <= 0.10:
            selected = "be"
    if le["non_default_reference_count"] and le["coverage"] >= 0.80:
        other_coverage = be["coverage"]
        if other_coverage <= 0.10:
            if selected is not None:
                selected = None
            else:
                selected = "le"

    team_rows = []
    for row in teams:
        team_id = int(row["team_id_be_candidate"])
        raw_be = int(row["team_emblem_id_be_candidate"])
        raw_le = int(row["team_emblem_id_le_candidate"])
        mapped_id = raw_be if selected == "be" else raw_le if selected == "le" else None
        emblem_path = emblem_paths.get(mapped_id) if mapped_id is not None else None
        team_rows.append({
            "team_id": team_id,
            "team_name": str(row.get("team_name", "")),
            "team_short_name": str(row.get("team_short_name", "")),
            "raw_team_emblem_id_hex": row.get("raw_team_emblem_id_hex"),
            "team_emblem_id_be_candidate": raw_be,
            "team_emblem_id_le_candidate": raw_le,
            "selected_emblem_id": mapped_id,
            "emblem_path": emblem_path,
            "emblem_match_status": (
                "exact_embedded_emblem_match" if emblem_path else
                "default_or_unmapped" if selected is not None else
                "byte_order_not_selected"
            ),
            "kit_folder_present": team_id in kit_team_ids,
        })

    mapped = [row for row in team_rows if row["emblem_path"]]
    result = {
        "format": "keeyx-pes18-edit-team-emblem-crosswalk-v1",
        "status": "mapped" if selected and mapped else "ambiguous_no_mapping",
        "selected_endianness": selected,
        "selection_rule": {
            "minimum_selected_coverage": 0.80,
            "maximum_alternative_coverage": 0.10,
            "default_markers_excluded": ["0x0000", "0x00FF", "0xFFFF"],
        },
        "endian_candidates": endian_stats,
        "emblem_resource_count": len(emblem_paths),
        "kit_team_folder_count": len(kit_team_ids),
        "edit_team_record_count": len(team_rows),
        "edit_team_ids_with_kit_folder": sum(row["kit_folder_present"] for row in team_rows),
        "mapped_team_emblem_count": len(mapped),
        "unmapped_team_emblem_count": len(team_rows) - len(mapped),
        "team_mappings": team_rows,
        "limitations": [
            "The EDIT Team Emblem 16-bit field is evaluated in both byte orders; no endian is selected without strong exact-ID coverage.",
            "Only the exact numeric equality between a Team Emblem candidate and an emb_#### filename is considered.",
            "This report establishes source mapping only; it does not bundle, license, or activate third-party crests in the Android app.",
        ],
    }
    return result


def run(output: Path, index_path: Path) -> dict[str, Any]:
    index = json.loads(index_path.read_text(encoding="utf-8"))
    groups = index.get("groups") or {}
    emblem_group = groups.get("emblema") or {}
    kit_group = groups.get("kit") or {}
    emblem_paths = build_emblem_path_map(emblem_group.get("all_directory_entries") or [])
    kit_team_ids = extract_kit_team_ids(kit_group.get("all_directory_entries") or [])
    if not emblem_paths or not kit_team_ids:
        raise CrosswalkError("the MINI patch visual TOC index is missing emblem paths or team kit folders")

    manifest = fetch_release_manifest()
    assets = [
        row for row in manifest.get("assets", [])
        if isinstance(row, dict) and row.get("name") == RELEASE_ASSET
    ]
    if len(assets) != 1:
        raise CrosswalkError(f"expected one release asset {RELEASE_ASSET}, found {len(assets)}")
    asset = assets[0]
    expected_digest = str(asset.get("digest") or "").removeprefix("sha256:")
    if expected_digest and expected_digest.lower() != EXPECTED_RELEASE_SHA256:
        raise CrosswalkError("Elite VIP release SHA-256 does not match the pinned source identity")

    reader = HttpRangeReader(str(asset["browser_download_url"]), int(asset["size"]))
    try:
        with zipfile.ZipFile(reader) as archive:
            try:
                info = archive.getinfo(EDIT_MEMBER)
            except KeyError as exc:
                raise CrosswalkError(f"required EDIT member is missing: {EDIT_MEMBER}") from exc
            if info.is_dir() or (info.flag_bits & 0x1):
                raise CrosswalkError("EDIT data.bin is a directory or encrypted ZIP member")
            if info.file_size <= 0 or info.file_size > MAX_EDIT_BYTES:
                raise CrosswalkError(f"EDIT data.bin size is outside 1..{MAX_EDIT_BYTES}: {info.file_size}")
            with archive.open(info, "r") as member:
                edit_data = member.read(MAX_EDIT_BYTES + 1)
            if len(edit_data) != info.file_size:
                raise CrosswalkError(f"EDIT member length mismatch: {len(edit_data)}/{info.file_size}")
            # zipfile verifies the member CRC while the full stream is consumed.
            zip_crc = f"{info.CRC:08x}"

        parsed = parse_x360_edit_identity(edit_data)
        crosswalk = build_crosswalk(parsed["teams"], emblem_paths, kit_team_ids)
        report = {
            **crosswalk,
            "release_tag": manifest.get("tag_name"),
            "source_asset": RELEASE_ASSET,
            "source_asset_sha256": EXPECTED_RELEASE_SHA256,
            "edit_member": EDIT_MEMBER,
            "edit_member_size_bytes": len(edit_data),
            "edit_member_zip_crc32": zip_crc,
            "edit_member_sha256": hashlib.sha256(edit_data).hexdigest(),
            "edit_player_count": parsed["header"]["player_count"],
            "edit_team_count": parsed["header"]["team_count"],
            "edit_parser_status": parsed["status"],
            "mini_patch_emblema_cpk_sha256": emblem_group.get("inner_cpk_sha256"),
            "mini_patch_kit_cpk_sha256": kit_group.get("inner_cpk_sha256"),
            "http_range_requests": reader.request_count,
            "http_metadata_bytes_fetched": reader.bytes_requested,
        }
    finally:
        reader.close()

    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source-index", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        report = run(args.output, args.source_index)
    except Exception as exc:
        raise SystemExit(f"Team Emblem crosswalk failed: {exc}") from exc
    print(json.dumps({
        "status": report["status"],
        "selected_endianness": report["selected_endianness"],
        "emblem_resource_count": report["emblem_resource_count"],
        "edit_team_record_count": report["edit_team_record_count"],
        "mapped_team_emblem_count": report["mapped_team_emblem_count"],
        "kit_team_folder_count": report["kit_team_folder_count"],
        "edit_team_ids_with_kit_folder": report["edit_team_ids_with_kit_folder"],
        "http_range_requests": report["http_range_requests"],
        "http_metadata_bytes_fetched": report["http_metadata_bytes_fetched"],
        "output": str(args.output),
    }, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
