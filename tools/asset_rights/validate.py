"""Check a staged pack against its separately reviewed JSON rights manifest.

The manifest is {"version": 1, "assets": [...]} with one record per file.
Each mapping is a unique logical slot (e.g. team/12/home/texture). Evidence
paths refer to review documents outside the payload. This checks declarations,
coverage and file integrity, not legal validity, model quality or runtime use.
"""
import argparse
import hashlib
import json
from pathlib import Path
import sys


def unique_fields(pairs):
    obj = {}
    for key, value in pairs:
        if key in obj:
            raise ValueError(f"duplicate JSON field: {key}")
        obj[key] = value
    return obj


def safe_name(name):
    return (isinstance(name, str) and "\\" not in name and ":" not in name
            and all(part.strip() and part not in (".", "..") and part == part.strip()
                    for part in name.split("/")))


def regular_file(root, name):
    if not safe_name(name):
        raise ValueError(f"invalid relative path: {name!r}")
    path = root
    for part in name.split("/"):
        path = path / part
        if path.is_symlink():
            raise ValueError(f"symlink forbidden: {path}")
    if not path.is_file() or not path.stat().st_size:
        raise ValueError(f"missing or empty file: {path}")
    return path


def validate(manifest, payload, evidence):
    for root in (payload, evidence):
        if root.is_symlink() or not root.is_dir():
            raise ValueError(f"expected a directory: {root}")
    payload, evidence = payload.resolve(), evidence.resolve()
    if payload == evidence or payload in evidence.parents or evidence in payload.parents:
        raise ValueError("keep evidence separate from payload")
    if payload in manifest.resolve().parents:
        raise ValueError("keep manifest outside payload")
    doc = json.loads(manifest.read_text(encoding="utf-8"), object_pairs_hook=unique_fields)
    if (not isinstance(doc, dict) or type(doc.get("version")) is not int
            or doc["version"] != 1 or not isinstance(doc.get("assets"), list)
            or not doc["assets"]):
        raise ValueError("expected manifest version 1 with nonempty assets")
    errors = []
    paths, mappings = set(), set()
    for index, asset in enumerate(doc["assets"]):
        try:
            if not isinstance(asset, dict):
                raise ValueError("expected asset object")
            for field in ("path", "mapping", "source", "owner", "evidence", "sha256"):
                if not isinstance(asset.get(field), str) or not asset[field].strip():
                    raise ValueError(f"missing {field}")
            name, mapping = asset["path"], asset["mapping"]
            if name in paths:
                raise ValueError(f"duplicate path: {name}")
            paths.add(name)
            if not safe_name(mapping) or mapping in mappings:
                raise ValueError(f"invalid or duplicate mapping: {mapping}")
            mappings.add(mapping)
            if (asset.get("rights") not in ("original", "licensed")
                    or asset.get("redistribution") is not True):
                raise ValueError("original or licensed redistribution required")
            regular_file(evidence, asset["evidence"])
            digest = hashlib.sha256()
            with regular_file(payload, name).open("rb") as stream:
                for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                    digest.update(chunk)
            if digest.hexdigest() != asset["sha256"]:
                raise ValueError(f"SHA-256 mismatch: {name}")
        except (ValueError, OSError) as error:
            errors.append(f"assets[{index}]: {error}")
    pending = [payload]
    while pending:
        for entry in pending.pop().iterdir():
            if entry.is_symlink():
                errors.append(f"symlink forbidden: {entry}")
            elif entry.is_dir():
                pending.append(entry)
            elif not entry.is_file() or entry.relative_to(payload).as_posix() not in paths:
                errors.append(f"undeclared or unsupported file: {entry}")
    if errors:
        raise ValueError("\n".join(sorted(errors)))
    return len(paths)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for argument in ("manifest", "payload", "evidence"):
        parser.add_argument(argument, type=Path)
    args = parser.parse_args()
    try:
        count = validate(args.manifest, args.payload, args.evidence)
    except (OSError, ValueError) as error:
        sys.exit(f"BLOCKED: {error}")
    print(f"Verified declarations and checksums for {count} files. Manual licensing review required.")
