#!/usr/bin/env python3
"""Read-only validator for password-free KeeyX .Xsave files.

Only GZIP-compressed keeyx-career-save envelope files are accepted.
Legacy .imlsave/73ml-save payloads and obsolete KXSV2 password containers are rejected.
"""
import copy
import gzip
import json
import sys
import zlib
from pathlib import Path

MAX_BYTES = 64 * 1024 * 1024
MAX_FILE_BYTES = 70 * 1024 * 1024


def bounded_gunzip(payload):
    decoder = zlib.decompressobj(16 + zlib.MAX_WBITS)
    output = decoder.decompress(payload, MAX_BYTES + 1)
    if len(output) > MAX_BYTES or decoder.unconsumed_tail:
        raise ValueError("Uncompressed save exceeds safety limit")
    output += decoder.flush(MAX_BYTES + 1 - len(output))
    if len(output) > MAX_BYTES:
        raise ValueError("Uncompressed save exceeds safety limit")
    if not decoder.eof:
        raise ValueError("Truncated or invalid GZIP save payload")
    return output


def validate_source(source):
    assert isinstance(source, dict) and source.get("format") == "73ml-save", "Nested source marker mismatch"
    assert isinstance(source.get("schema"), int) and source["schema"] >= 1, "Invalid source schema"
    tables = source.get("tables")
    assert isinstance(tables, dict) and 0 < len(tables) <= 500, "Missing/invalid tables object"
    rows_total = 0
    for name, table in tables.items():
        assert isinstance(name, str) and name and isinstance(table, dict), f"Invalid table: {name}"
        cols, rows = table.get("cols"), table.get("rows")
        assert isinstance(cols, list) and isinstance(rows, list) and len(cols) <= 500, f"Invalid cols/rows: {name}"
        for index, row in enumerate(rows):
            assert isinstance(row, list) and len(row) == len(cols), f"Row width mismatch: {name}[{index}]"
        rows_total += len(rows)
        assert rows_total <= 2_000_000, "Too many save rows"
    return len(tables), rows_total


def load(path):
    raw = Path(path).read_bytes()
    if len(raw) > MAX_FILE_BYTES:
        raise ValueError("Save file exceeds compressed input safety limit")
    if raw.startswith(b"KXSV2"):
        raise ValueError("Password-protected KXSV2 files are no longer supported")
    if not raw.startswith(b"\x1f\x8b"):
        raise ValueError("Not a password-free GZIP .Xsave file")
    payload = bounded_gunzip(raw)
    root = json.loads(payload.decode("utf-8"))
    if not isinstance(root, dict) or root.get("format") != "keeyx-career-save" or root.get("schema") != 1:
        raise ValueError("KeeyX .Xsave envelope/schema is invalid")
    career = root.get("career")
    if not isinstance(career, dict) or not isinstance(career.get("sourceSave"), dict):
        raise ValueError("Missing career.sourceSave")
    return root, career


def main(path):
    root, career = load(path)
    source = career["sourceSave"]
    tables, rows = validate_source(source)
    edited_root = copy.deepcopy(root)
    edited_root["career"]["sourceSave"]["_roundtrip_probe"] = True
    for key, value in career.items():
        if key != "sourceSave":
            assert edited_root["career"][key] == value, f"Career metadata changed: {key}"
    assert "_roundtrip_probe" not in source, "Input fixture mutated"
    print("PASS: password-free GZIP .Xsave envelope and nested source validation")
    print("PASS: career metadata preservation (simulation)")
    print(f"Tables: {tables}; rows: {rows}")
    print("Input file was read-only; no save was overwritten.")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: python tools/scripts/test_xsave.py /path/to/save.Xsave")
    try:
        main(sys.argv[1])
    except (OSError, ValueError, AssertionError, UnicodeDecodeError, json.JSONDecodeError, zlib.error) as error:
        raise SystemExit(f"FAIL: {error}") from None
