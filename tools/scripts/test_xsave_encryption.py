#!/usr/bin/env python3
"""Self-contained regression tests for passwordless strict .Xsave inspection."""
import gzip
import json
import subprocess
import sys
import tempfile
from pathlib import Path

SCRIPT = Path(__file__).resolve().parent / "test_xsave.py"


def run(path):
    return subprocess.run([sys.executable, str(SCRIPT), str(path)], text=True, capture_output=True)


def main():
    with tempfile.TemporaryDirectory() as tmp:
        path = Path(tmp) / "fixture.Xsave"
        source = {"format": "73ml-save", "schema": 6,
                  "tables": {"players": {"cols": ["id"], "rows": [["p1"], ["p2"]]}}}
        envelope = {"format": "keeyx-career-save", "schema": 1,
                    "career": {"manager": "Test", "sourceSave": source}}
        packed = gzip.compress(json.dumps(envelope, separators=(",", ":")).encode())
        path.write_bytes(packed)
        original = path.read_bytes()
        good = run(path)
        assert good.returncode == 0, good.stderr
        assert "password-free GZIP .Xsave" in good.stdout
        assert "Tables: 1; rows: 2" in good.stdout
        assert path.read_bytes() == original, "Inspector modified input fixture"

        legacy = gzip.compress(json.dumps(source, separators=(",", ":")).encode())
        path.write_bytes(legacy)
        rejected_legacy = run(path)
        assert rejected_legacy.returncode != 0 and "envelope/schema is invalid" in rejected_legacy.stderr

        path.write_bytes(json.dumps(envelope).encode())
        rejected_plain_json = run(path)
        assert rejected_plain_json.returncode != 0 and "Not a password-free GZIP" in rejected_plain_json.stderr

        path.write_bytes(b"KXSV2" + b"old-password-payload")
        rejected_encrypted = run(path)
        assert rejected_encrypted.returncode != 0 and "no longer supported" in rejected_encrypted.stderr

        tampered = bytearray(packed)
        tampered[-1] ^= 0x01
        path.write_bytes(tampered)
        rejected_corrupt = run(path)
        assert rejected_corrupt.returncode != 0

    print("PASS: valid password-free .Xsave validates without a password")
    print("PASS: legacy payload renamed as .Xsave is rejected")
    print("PASS: uncompressed JSON and obsolete encrypted KXSV2 are rejected")
    print("PASS: corrupt GZIP is rejected and input is never modified")


if __name__ == "__main__":
    main()
