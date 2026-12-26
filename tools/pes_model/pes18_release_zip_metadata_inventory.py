#!/usr/bin/env python3
"""Inspect ZIP/APK central directories from a GitHub Release using HTTP byte ranges.

Only archive metadata is fetched. No archive member content is downloaded,
extracted, or executed.
"""
from __future__ import annotations

import argparse
import json
import os
from pathlib import Path
import re
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen
import zipfile


RELEASE_API = (
    "https://api.github.com/repos/keeyx666/Native-Project/releases/tags/leeyx-body-v11"
)
DATABASE_BASENAMES = {
    "player.bin", "team.bin", "playerassignment.bin", "coach.bin",
    "competition.bin", "competitionentry.bin", "competitionregulation.bin",
    "competitionkind.bin", "stadium.bin", "tactics.bin", "tacticsformation.bin",
    "country.bin", "playerappearance.bin", "refereeappearance.bin",
}
MAX_RANGE_READ_BYTES = 16 * 1024 * 1024


class RangeReadError(RuntimeError):
    pass


class HttpRangeReader:
    """Small seekable file object backed only by HTTP 206 range responses."""

    def __init__(self, url: str, size: int, timeout: int = 90):
        if not url.startswith("https://github.com/keeyx666/Native-Project/releases/download/"):
            raise ValueError("refusing non-project release asset URL")
        if size <= 0:
            raise ValueError("invalid release asset size")
        self.url = url
        self.size = size
        self.timeout = timeout
        self.position = 0
        self.request_count = 0
        self.bytes_requested = 0
        self.closed = False

    def seekable(self) -> bool:
        return True

    def readable(self) -> bool:
        return True

    def tell(self) -> int:
        return self.position

    def seek(self, offset: int, whence: int = 0) -> int:
        if whence == 0:
            position = offset
        elif whence == 1:
            position = self.position + offset
        elif whence == 2:
            position = self.size + offset
        else:
            raise ValueError("invalid seek origin")
        if position < 0 or position > self.size:
            raise ValueError("seek outside remote archive bounds")
        self.position = position
        return position

    def read(self, length: int = -1) -> bytes:
        if self.closed:
            raise ValueError("read from closed range reader")
        if length is None or length < 0:
            length = self.size - self.position
        if length == 0 or self.position >= self.size:
            return b""
        length = min(length, self.size - self.position)
        if length > MAX_RANGE_READ_BYTES:
            raise RangeReadError(
                f"refusing unexpectedly large metadata read: {length} bytes"
            )
        start = self.position
        end = start + length - 1
        request = Request(
            self.url,
            headers={
                "Range": f"bytes={start}-{end}",
                "Accept-Encoding": "identity",
                "User-Agent": "KeeyX-PES18-ZipMetadataAudit/1.0",
            },
        )
        try:
            with urlopen(request, timeout=self.timeout) as response:
                status = getattr(response, "status", response.getcode())
                headers = response.headers
                payload = response.read()
        except (HTTPError, URLError, TimeoutError) as exc:
            raise RangeReadError(f"HTTP range request failed at {start}-{end}: {exc}") from exc

        if status != 206:
            raise RangeReadError(
                f"server did not honor byte range (HTTP {status}); full download refused"
            )
        content_range = headers.get("Content-Range", "")
        match = re.fullmatch(r"bytes (\d+)-(\d+)/(\d+)", content_range.strip())
        if not match:
            raise RangeReadError(f"missing/invalid Content-Range: {content_range!r}")
        actual_start, actual_end, actual_size = map(int, match.groups())
        if (actual_start, actual_end, actual_size) != (start, end, self.size):
            raise RangeReadError(
                f"Content-Range mismatch: {(actual_start, actual_end, actual_size)} "
                f"expected {(start, end, self.size)}"
            )
        if len(payload) != length:
            raise RangeReadError(f"short range read: {len(payload)}/{length}")

        self.request_count += 1
        self.bytes_requested += len(payload)
        self.position += len(payload)
        return payload

    def close(self) -> None:
        self.closed = True


def is_database_path(path: str) -> bool:
    normalized = path.replace("\\\\", "/").lower().strip("/")
    basename = normalized.rsplit("/", 1)[-1]
    return basename in DATABASE_BASENAMES or "/pesdb/" in f"/{normalized}/"


def summarize_member_names(names: list[str]) -> dict:
    cpk_files = sorted(
        name for name in names
        if name.lower().endswith(".cpk")
    )
    database_paths = sorted(
        name for name in names
        if is_database_path(name)
    )
    dt10_candidates = sorted(
        name for name in cpk_files
        if "dt10" in name.lower()
    )
    return {
        "member_count": len(names),
        "member_paths": sorted(names),
        "member_extension_counts": {
            suffix: sum(
                1 for name in names
                if (Path(name).suffix.lower() or "<no-extension>") == suffix
            )
            for suffix in sorted({
                Path(name).suffix.lower() or "<no-extension>"
                for name in names
            })
        },
        "cpk_member_count": len(cpk_files),
        "cpk_members": cpk_files,
        "dt10_cpk_candidates": dt10_candidates,
        "database_path_candidate_count": len(database_paths),
        "database_path_candidates": database_paths,
    }


def inspect_zip_file(fileobj) -> dict:
    with zipfile.ZipFile(fileobj) as archive:
        infos = archive.infolist()
        names = [info.filename for info in infos]
        summary = summarize_member_names(names)
        cpk_metadata = [
            {
                "path": info.filename,
                "file_size": info.file_size,
                "compressed_size": info.compress_size,
                "compression_method": info.compress_type,
                "crc32": f"{info.CRC:08x}",
                "header_offset": info.header_offset,
                "encrypted": bool(info.flag_bits & 0x1),
            }
            for info in infos
            if info.filename.lower().endswith(".cpk")
        ]
    summary["member_metadata"] = [
        {
            "path": info.filename,
            "file_size": info.file_size,
            "compressed_size": info.compress_size,
            "compression_method": info.compress_type,
            "crc32": f"{info.CRC:08x}",
            "header_offset": info.header_offset,
            "encrypted": bool(info.flag_bits & 0x1),
            "is_directory": info.is_dir(),
        }
        for info in infos
    ]
    summary["cpk_member_metadata"] = cpk_metadata
    summary["cpk_stored_member_count"] = sum(
        row["compression_method"] == zipfile.ZIP_STORED
        for row in cpk_metadata
    )
    summary["cpk_deflated_member_count"] = sum(
        row["compression_method"] == zipfile.ZIP_DEFLATED
        for row in cpk_metadata
    )
    return summary


def fetch_release_manifest() -> dict:
    headers = {
        "Accept": "application/vnd.github+json",
        "User-Agent": "KeeyX-PES18-ZipMetadataAudit/1.0",
    }
    token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    request = Request(RELEASE_API, headers=headers)
    with urlopen(request, timeout=90) as response:
        return json.loads(response.read())


def build_inventory(manifest: dict, selected_names: set[str] | None = None) -> dict:
    assets = manifest.get("assets")
    if not isinstance(assets, list):
        raise ValueError("release manifest has no assets list")

    targets = [
        asset for asset in assets
        if isinstance(asset, dict)
        and str(asset.get("name", "")).lower().endswith((".zip", ".apk"))
        and (selected_names is None or asset.get("name") in selected_names)
    ]
    if selected_names is not None:
        found = {asset.get("name") for asset in targets}
        missing = sorted(selected_names - found)
        if missing:
            raise ValueError(f"selected release assets not found: {missing}")

    results = []
    for asset in sorted(targets, key=lambda item: str(item.get("name", "")).lower()):
        name = str(asset["name"])
        size = int(asset["size"])
        digest = str(asset.get("digest") or "")
        url = str(asset["browser_download_url"])
        reader = HttpRangeReader(url, size)
        try:
            report = inspect_zip_file(reader)
            results.append({
                "asset": name,
                "size_bytes": size,
                "release_sha256": digest,
                "inventory_status": "central_directory_read",
                "range_requests": reader.request_count,
                "metadata_bytes_fetched": reader.bytes_requested,
                **report,
            })
        except (OSError, ValueError, zipfile.BadZipFile, RangeReadError) as exc:
            results.append({
                "asset": name,
                "size_bytes": size,
                "release_sha256": digest,
                "inventory_status": "failed",
                "range_requests": reader.request_count,
                "metadata_bytes_fetched": reader.bytes_requested,
                "error": str(exc),
            })
        finally:
            reader.close()

    failure_count = sum(row.get("inventory_status") != "central_directory_read" for row in results)
    dt10_matches = [
        {"asset": row["asset"], "path": member}
        for row in results
        for member in row.get("dt10_cpk_candidates", [])
    ]
    database_matches = [
        {"asset": row["asset"], "path": member}
        for row in results
        for member in row.get("database_path_candidates", [])
    ]
    return {
        "status": "complete" if failure_count == 0 else "partial",
        "release_tag": manifest.get("tag_name"),
        "archive_asset_count": len(results),
        "archive_asset_success_count": len(results) - failure_count,
        "archive_asset_failure_count": failure_count,
        "dt10_cpk_candidate_count": len(dt10_matches),
        "dt10_cpk_candidates": dt10_matches,
        "database_path_candidate_count": len(database_matches),
        "database_path_candidates": database_matches,
        "assets": results,
        "limitations": [
            "Only ZIP/APK central-directory metadata was read using HTTP byte ranges.",
            "No archive member data was downloaded, extracted, decompressed, or executed.",
            "The release-provided SHA-256 values are recorded but were not recomputed because payload bytes were not fetched.",
            "An empty candidate list applies only to the ZIP/APK assets successfully inventoried in this release.",
        ],
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--asset", action="append", default=None, help="Limit to an exact release asset name; repeatable.")
    args = parser.parse_args()

    try:
        manifest = fetch_release_manifest()
        selected = set(args.asset) if args.asset else None
        report = build_inventory(manifest, selected)
    except Exception as exc:
        report = {"status": "rejected", "error": str(exc)}
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(json.dumps(report))
        return 2

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": report["status"],
        "archive_asset_count": report["archive_asset_count"],
        "dt10_cpk_candidates": report["dt10_cpk_candidate_count"],
        "database_path_candidates": report["database_path_candidate_count"],
        "archive_asset_failure_count": report["archive_asset_failure_count"],
    }))
    return 0 if report["status"] == "complete" else 2


if __name__ == "__main__":
    raise SystemExit(main())
