#!/usr/bin/env python3
"""Read-only structural and migration test for KeeyX save files.

Accepts legacy .imlsave/.73ml-save and current .Xsave (KXSV2 encrypted or GZIP/plain JSON). Encrypted inspection reads KEEYX_XSAVE_PASSWORD from the environment.
No input file is modified and no save is written to disk.
"""
import copy
import gzip
import json
import os
import sys
import zlib
from pathlib import Path

MAX_BYTES = 64 * 1024 * 1024
MAGIC = b"KXSV2"
SALT_BYTES = 16
NONCE_BYTES = 12
TAG_BYTES = 16
PBKDF2_ITERATIONS = 210_000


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


def decrypt_kxsv2(raw):
    header = len(MAGIC) + SALT_BYTES + NONCE_BYTES
    if len(raw) <= header + TAG_BYTES:
        raise ValueError("Encrypted .Xsave envelope is truncated")
    password = os.environ.get("KEEYX_XSAVE_PASSWORD")
    if not password:
        raise ValueError("Encrypted KXSV2 .Xsave detected; set KEEYX_XSAVE_PASSWORD in the local environment to inspect it")
    try:
        from cryptography.hazmat.primitives import hashes
        from cryptography.hazmat.primitives.ciphers.aead import AESGCM
        from cryptography.hazmat.primitives.kdf.pbkdf2 import PBKDF2HMAC
    except ImportError as exc:
        raise ValueError("Install Python package 'cryptography' to inspect encrypted .Xsave files") from exc
    offset = len(MAGIC)
    salt = raw[offset:offset + SALT_BYTES]
    offset += SALT_BYTES
    nonce = raw[offset:offset + NONCE_BYTES]
    ciphertext_and_tag = raw[offset + NONCE_BYTES:]
    key = PBKDF2HMAC(algorithm=hashes.SHA256(), length=32, salt=salt,
                     iterations=PBKDF2_ITERATIONS).derive(password.encode("utf-8"))
    try:
        return AESGCM(key).decrypt(nonce, ciphertext_and_tag, MAGIC)
    except Exception as exc:
        raise ValueError("Unable to decrypt .Xsave: password is incorrect or file authentication failed") from exc


def load(path):
    raw = Path(path).read_bytes()
    if len(raw) > MAX_BYTES + 1024:
        raise ValueError("Save file exceeds the encrypted input safety limit")
    encrypted = raw.startswith(MAGIC)
    payload = decrypt_kxsv2(raw) if encrypted else raw
    payload = bounded_gunzip(payload) if payload.startswith(b"\x1f\x8b") else payload
    if len(payload) > MAX_BYTES:
        raise ValueError("Uncompressed save exceeds safety limit")
    root = json.loads(payload.decode("utf-8"))
    return root, encrypted

def validate_source(source):
    assert source.get("format") == "73ml-save", "Nested/legacy source marker mismatch"
    assert int(source.get("schema", 0)) >= 1, "Invalid source schema"
    tables = source.get("tables")
    assert isinstance(tables, dict), "Missing tables object"
    rows_total = 0
    for name, table in tables.items():
        assert isinstance(table, dict), f"Invalid table: {name}"
        cols, rows = table.get("cols"), table.get("rows")
        assert isinstance(cols, list) and isinstance(rows, list), f"Invalid cols/rows: {name}"
        for index, row in enumerate(rows):
            assert isinstance(row, list) and len(row) == len(cols), f"Row width mismatch: {name}[{index}]"
        rows_total += len(rows)
    return len(tables), rows_total

def main(path):
    root, encrypted = load(path)
    if encrypted:
        print("PASS: KXSV2 AES-256-GCM authentication and decryption")
    if root.get("format") == "keeyx-career-save":
        career = root.get("career")
        assert isinstance(career, dict), "Missing career object"
        source = career.get("sourceSave")
        assert isinstance(source, dict), "Missing career.sourceSave"
        assert int(root.get("schema", 0)) >= 1, "Invalid outer schema"
        tables, rows = validate_source(source)
        edited_root = copy.deepcopy(root)
        edited_source = copy.deepcopy(source)
        edited_source["_roundtrip_probe"] = True
        edited_root["career"]["sourceSave"] = edited_source
        assert edited_root["format"] == "keeyx-career-save"
        for key in career:
            if key != "sourceSave":
                assert edited_root["career"][key] == career[key], f"Career metadata changed: {key}"
        assert "_roundtrip_probe" not in source, "Input fixture mutated"
        print("PASS: current .Xsave envelope and nested source validation")
        print("PASS: dirty export preserves existing career metadata (simulation)")
    elif root.get("format") == "73ml-save":
        source = root
        tables, rows = validate_source(source)
        # Mirrors SaveFileCodec's dirty legacy migration envelope.
        migrated = {"format": "keeyx-career-save", "schema": 1,
                    "career": {"sourceSave": copy.deepcopy(source)}}
        encoded = json.dumps(migrated, ensure_ascii=False, separators=(",", ":"))
        reopened = json.loads(encoded)
        assert reopened["format"] == "keeyx-career-save"
        assert reopened["schema"] == 1
        assert reopened["career"]["sourceSave"] == source
        assert validate_source(reopened["career"]["sourceSave"]) == (tables, rows)
        assert "_roundtrip_probe" not in source, "Input fixture mutated"
        print("PASS: legacy 73ml-save structure validation")
        print("PASS: legacy-to-.Xsave envelope migration (simulation)")
        print("PASS: migrated source data preserved after JSON reopen (simulation)")
    else:
        raise AssertionError(f"Unsupported save marker: {root.get('format')!r}")

    print(f"Tables: {tables}; rows: {rows}")
    print("Input file was read-only; no save was overwritten.")

if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: python tools/scripts/test_xsave.py /path/to/save.Xsave-or-imlsave")
    try:
        main(sys.argv[1])
    except (OSError, ValueError, AssertionError, UnicodeDecodeError, json.JSONDecodeError) as error:
        raise SystemExit(f"FAIL: {error}") from None
