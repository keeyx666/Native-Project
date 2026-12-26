"""Compare APK assets/ with the reviewed merged asset directory without extraction.

Validates the staged tree before comparing packaged content. Does not validate signing,
res/, remote downloads, the legal sufficiency of evidence, or runtime behaviour.
"""
import argparse
import hashlib
import json
from pathlib import Path
import stat
import sys
from zipfile import BadZipFile, ZipFile

from validate import regular_file, safe_name, unique_fields, validate


def check_apk(manifest, payload, evidence, apk):
    raw = manifest.read_bytes()
    count = validate(manifest, payload, evidence)
    if raw != manifest.read_bytes():
        raise ValueError("manifest changed during validation")
    assets = json.loads(raw, object_pairs_hook=unique_fields)["assets"]
    expected = {asset["path"]: asset["sha256"] for asset in assets}
    seen = set()
    with ZipFile(apk) as package:
        for entry in package.infolist():
            name = entry.orig_filename
            if not name.startswith("assets/"):
                continue
            if name == "assets/" and entry.is_dir():
                continue
            relative = name[len("assets/"):]
            if entry.is_dir():
                relative = relative[:-1]
            if (not safe_name(relative) or name != entry.filename
                    or stat.S_ISLNK(entry.external_attr >> 16)):
                raise ValueError(f"unsafe APK path: {name!r}")
            if entry.is_dir():
                if entry.file_size:
                    raise ValueError(f"unexpected directory data: {relative}")
                continue
            if relative in seen:
                raise ValueError(f"duplicate APK asset: {relative}")
            if relative not in expected:
                raise ValueError(f"undeclared APK asset: {relative}")
            seen.add(relative)
            source = regular_file(payload, relative)
            if source.stat().st_size != entry.file_size:
                raise ValueError(f"APK size mismatch: {relative}")
            digest = hashlib.sha256()
            with package.open(entry) as packed:
                for chunk in iter(lambda: packed.read(1024 * 1024), b""):
                    digest.update(chunk)
            if digest.hexdigest() != expected[relative]:
                raise ValueError(f"APK checksum mismatch: {relative}")
    if len(seen) != count:
        raise ValueError(f"expected {count} reviewed assets, found {len(seen)} in APK")
    return count


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for field in ("manifest", "payload", "evidence", "apk"):
        parser.add_argument(field, type=Path)
    args = parser.parse_args()
    try:
        total = check_apk(**vars(args))
    except (ValueError, OSError, BadZipFile, RuntimeError) as error:
        sys.exit(f"BLOCKED: {error}")
    print(f"{total} assets match the staged payload. Manual rights review still required.")
