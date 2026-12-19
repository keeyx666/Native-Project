#!/usr/bin/env python3
"""Read-only, fail-closed extraction/probing of named PES2018 shared hair MTL entries."""
from __future__ import annotations
import argparse, hashlib, json, zlib
from pathlib import Path

TARGETS = {
    "common/character1/model/character/face/common/hair_d.mtl",
    "common/character1/model/character/d/modD.mtl",
}

def xml_payload(payload: bytes) -> bool:
    # Accept UTF-8 BOM and leading ASCII whitespace, but do not decode arbitrary binary.
    if payload.startswith(b"\xef\xbb\xbf"):
        payload = payload[3:]
    return payload.lstrip(b" \t\r\n").startswith(b"<")

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("cpk", type=Path)
    ap.add_argument("inventory", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    a = ap.parse_args()
    inv = json.loads(a.inventory.read_text(encoding="utf-8"))
    header = inv.get("header_values") or {}
    content = header.get("ContentOffset")
    if not isinstance(content, int):
        raise SystemExit("Missing CpkHeader ContentOffset; refusing to guess offsets")
    rows = [e for e in inv.get("directory_entries", []) if e.get("path", "").lstrip("/") in TARGETS]
    found = {e["path"].lstrip("/"): e for e in rows}
    missing = sorted(TARGETS - set(found))
    if missing:
        raise SystemExit("Target path(s) missing from TOC: " + ", ".join(missing))
    a.output.mkdir(parents=True, exist_ok=True)
    manifest = []
    file_size = a.cpk.stat().st_size
    with a.cpk.open("rb") as src:
        for path in sorted(TARGETS):
            e = found[path]
            stored, unpack, rel = e.get("file_size"), e.get("extract_size"), e.get("file_offset")
            if not all(isinstance(x, int) for x in (stored, unpack, rel)) or stored < 0 or rel < 0:
                raise SystemExit(f"Invalid TOC size/offset for {path}")
            if stored != unpack:
                manifest.append({"path": path, "status": "skipped_compressed", "stored_size": stored, "extract_size": unpack})
                continue
            probes = []
            # PES CPK readers use a fixed 0x800 content base for TOC FileOffset.
            # Keep ContentOffset as a separate diagnostic candidate; do not assume it is authoritative.
            for basis, off in (("pes_effective_content_base_0x800", 0x800 + rel),
                               ("file_offset", rel),
                               ("header_content_offset_plus_file_offset", content + rel)):
                if off < 0 or off + stored > file_size:
                    probes.append({"basis": basis, "offset": off, "status": "out_of_bounds"})
                    continue
                src.seek(off)
                payload = src.read(stored)
                decoded = None
                decode_status = "raw_non_xml"
                if xml_payload(payload):
                    decoded = payload
                    decode_status = "raw_xml"
                elif len(payload) >= 16 and payload[3:8] == b"WESYS":
                    try:
                        decoded = zlib.decompress(payload[16:])
                        decode_status = "wesys_zlib_xml" if xml_payload(decoded) else "wesys_zlib_non_xml"
                    except zlib.error as exc:
                        decode_status = "wesys_zlib_failed"
                        probe_error = str(exc)
                probe = {"basis": basis, "offset": off,
                         "status": "xml_candidate" if decoded is not None and xml_payload(decoded) else "non_xml_signature",
                         "decode_status": decode_status, "bytes_read": len(payload),
                         "prefix_hex": payload[:32].hex(),
                         "prefix_ascii": payload[:32].decode("ascii", "backslashreplace")}
                if decode_status == "wesys_zlib_failed":
                    probe["decode_error"] = probe_error
                if decoded is not None and xml_payload(decoded):
                    probe["sha256"] = hashlib.sha256(decoded).hexdigest()
                    probe["decoded_size"] = len(decoded)
                    probe["_payload"] = decoded
                probes.append(probe)
            valid = [p for p in probes if "_payload" in p]
            unique = {(p["offset"], p["sha256"]) for p in valid}
            if len(unique) != 1:
                manifest.append({"path": path, "status": "offset_unresolved", "toc_file_offset": rel,
                                 "content_offset": content, "stored_size": stored, "probes": [
                                     {k: v for k, v in p.items() if k != "_payload"} for p in probes]})
                continue
            chosen = valid[0]
            out = a.output / Path(path).name
            out.write_bytes(chosen["_payload"])
            manifest.append({"path": path, "status": "extracted_xml_text", "offset_basis": chosen["basis"],
                             "absolute_offset": chosen["offset"], "stored_size": stored,
                             "sha256": chosen["sha256"], "output": str(out),
                             "preview": chosen["_payload"][:512].decode("utf-8-sig", "replace")})
    (a.output / "manifest.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")
    print(json.dumps(manifest, indent=2))

if __name__ == "__main__":
    main()
