#!/usr/bin/env python3
"""Self-contained tests for the read-only KXSV2 fixture inspector."""
import gzip
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path

from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from cryptography.hazmat.primitives.kdf.pbkdf2 import PBKDF2HMAC

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = Path(__file__).resolve().parent / "test_xsave.py"
MAGIC = b"KXSV2"
PASSWORD = "test-only-password-189"


def make_save(path, password=PASSWORD):
    source = {"format": "73ml-save", "schema": 1,
              "tables": {"players": {"cols": ["id"], "rows": [["p1"], ["p2"]]}}}
    compressed = gzip.compress(json.dumps(source, separators=(",", ":")).encode())
    salt = bytes(range(16))
    nonce = bytes(range(12))
    key = PBKDF2HMAC(algorithm=hashes.SHA256(), length=32, salt=salt,
                     iterations=210_000).derive(password.encode())
    packed = MAGIC + salt + nonce + AESGCM(key).encrypt(nonce, compressed, MAGIC)
    path.write_bytes(packed)


def run(path, password=None):
    env = os.environ.copy()
    env.pop("KEEYX_XSAVE_PASSWORD", None)
    if password is not None:
        env["KEEYX_XSAVE_PASSWORD"] = password
    return subprocess.run([sys.executable, str(SCRIPT), str(path)], env=env,
                          text=True, capture_output=True)


def main():
    with tempfile.TemporaryDirectory() as tmp:
        path = Path(tmp) / "fixture.Xsave"
        make_save(path)
        original = path.read_bytes()
        good = run(path, PASSWORD)
        assert good.returncode == 0, good.stderr
        assert "KXSV2 AES-256-GCM authentication and decryption" in good.stdout
        assert "Tables: 1; rows: 2" in good.stdout
        assert path.read_bytes() == original, "Inspector modified the input fixture"

        missing = run(path)
        assert missing.returncode != 0 and "KEEYX_XSAVE_PASSWORD" in missing.stderr
        wrong = run(path, "incorrect-password")
        assert wrong.returncode != 0 and "password is incorrect" in wrong.stderr

        tampered = bytearray(original)
        tampered[-1] ^= 0x01
        path.write_bytes(tampered)
        bad_tag = run(path, PASSWORD)
        assert bad_tag.returncode != 0 and "authentication failed" in bad_tag.stderr

    print("PASS: valid encrypted KXSV2 fixture decrypts and validates")
    print("PASS: missing and incorrect passwords fail closed")
    print("PASS: modified ciphertext fails AES-GCM authentication")
    print("PASS: inspector never mutates the input file")


if __name__ == "__main__":
    main()
