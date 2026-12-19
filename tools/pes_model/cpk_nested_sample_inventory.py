#!/usr/bin/env python3
"""Bounded nested CPK sample probe with header values and offset-basis checks."""
from __future__ import annotations
import argparse, json
import hashlib
from pathlib import Path
from cpk_utf_inventory import read_packet, parse_utf

OFFSET_FIELDS = (("TocOffset", b"TOC ", "TOC_HDR"),
                 ("EtocOffset", b"ETOC", "ETOC_HDR"),
                 ("ItocOffset", b"ITOC", "ITOC_HDR"),
                 ("GtocOffset", b"GTOC", "GTOC_HDR"))

def parse_packet_at(blob, off, tag):
    packet = read_packet(blob, off, tag)
    if not packet:
        return None
    return parse_utf(packet, 0)

def signature_score(path, payload):
    ext = Path(path).suffix.lower()
    head = payload[:32]
    if head.startswith(b"\x01\x10\x01WESYS"):
        return 100, "wesys_wrapper"
    if ext == ".dds" and head.startswith(b"DDS "):
        return 100, "dds_magic"
    if ext in (".xml", ".mtl") and payload.lstrip().startswith(b"<"):
        return 100, "xml_text"
    if ext == ".model" and head.startswith(b"MODEL\x00\x00\x00"):
        return 100, "model_v19_magic"
    if head.startswith(b"CPK "):
        return -100, "nested_cpk_header_not_asset"
    if head.startswith((b"TOC ", b"ETOC", b"ITOC", b"GTOC")):
        return -100, "cpk_directory_packet_not_asset"
    return 0, "unknown_signature"

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("outer_cpk", type=Path)
    ap.add_argument("inventory", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    ap.add_argument("--limit", type=int, default=20)
    ap.add_argument("--scan-mb", type=int, default=16)
    a = ap.parse_args()
    outer = json.loads(a.inventory.read_text(encoding="utf-8"))
    rows = [r for r in outer.get("directory_entries", [])
            if str(r.get("path", "")).lower().endswith(".cpk")
            and isinstance(r.get("file_offset"), int)
            and isinstance(r.get("file_size"), int)]
    a.output.mkdir(parents=True, exist_ok=True)
    results = []
    extracted_root = a.output / "extracted-assets"
    extracted_root.mkdir(parents=True, exist_ok=True)
    with a.outer_cpk.open("rb") as src:
        for row in rows[:a.limit]:
            src.seek(row["file_offset"])
            blob = src.read(row["file_size"])
            if len(blob) != row["file_size"]:
                results.append({"path": row["path"], "status": "short_read"})
                continue
            scan = blob[:a.scan_mb * 1024 * 1024]
            offsets, pos = [], 0
            while True:
                pos = scan.find(b"CPK ", pos)
                if pos < 0 or len(offsets) >= 32: break
                offsets.append(pos)
                pos += 4
            item = {"path": row["path"], "size_bytes": row["file_size"],
                    "cpk_packet_offsets": offsets, "status": "no_valid_cpk_packet"}
            for cpk_off in offsets:
                hdr = parse_packet_at(blob, cpk_off, b"CPK ")
                if not hdr or hdr.get("table_name") != "CpkHeader":
                    continue
                hrow = hdr["rows"][0] if hdr.get("rows") else {}
                item["header"] = hrow
                item["header_packet_offset"] = cpk_off
                item["header_columns"] = [c["name"] for c in hdr["columns"]]
                item["toc_candidates"] = []
                for field, tag, label in OFFSET_FIELDS:
                    raw = hrow.get(field)
                    if not isinstance(raw, int) or raw in (0xFFFFFFFF, 0xFFFFFFFFFFFFFFFF, 0):
                        continue
                    attempts = []
                    for basis, candidate in (("absolute", raw), ("header_relative", cpk_off + raw),
                                             ("payload_relative", cpk_off + 16 + raw)):
                        if candidate in [x["offset"] for x in attempts]:
                            continue
                        sub = parse_packet_at(blob, candidate, tag)
                        attempts.append({"basis": basis, "offset": candidate,
                                         "table_name": sub["table_name"] if sub else None,
                                         "row_count": len(sub["rows"]) if sub else 0,
                                         "columns": [c["name"] for c in sub["columns"]] if sub else []})
                        if sub:
                            item.setdefault("tables", []).append({"kind": label, "offset": candidate,
                                "name": sub["table_name"], "rows": len(sub["rows"]),
                                "columns": [c["name"] for c in sub["columns"]]})
                            if "toc" in sub["table_name"].lower():
                                entries = []
                                for r in sub["rows"]:
                                    fn, dn = r.get("FileName", ""), r.get("DirName", "")
                                    if fn or dn:
                                        entries.append({"path": (str(dn).strip("/") + "/" if dn else "") + str(fn),
                                            "file_size": r.get("FileSize"), "extract_size": r.get("ExtractSize"),
                                            "file_offset": r.get("FileOffset"), "id": r.get("ID")})
                                item["directory_entry_count"] = len(entries)
                                item["entries"] = entries[:500]
                    item["toc_candidates"].append({"field": field, "tag": label,
                                                   "raw_value": raw, "attempts": attempts})
                item["status"] = "valid_cpk_header_values"
                extracted = []
                for entry in entries:
                    rel = Path(entry["path"])
                    # Keep each nested player package isolated and prevent path traversal.
                    safe_parts = [p for p in rel.parts if p not in ("", ".", "..")]
                    if not safe_parts:
                        continue
                    target = extracted_root / Path(row["path"]).stem / Path(*safe_parts[-2:])
                    offset, size = entry.get("file_offset"), entry.get("file_size")
                    if not isinstance(offset, int) or not isinstance(size, int) or offset < 0 or size < 0:
                        extracted.append({"path": entry["path"], "status": "invalid_offset_or_size"})
                        continue
                    content_base = hrow.get("ContentOffset", 0)
                    candidates = []
                    for basis, candidate in (("file_offset", offset),
                                             ("content_offset_plus_file_offset", content_base + offset),
                                             ("file_offset_minus_content_offset", offset - content_base)):
                        if candidate < 0 or candidate + size > len(blob) or candidate in [q["offset"] for q in candidates]:
                            continue
                        payload_try = blob[candidate:candidate + size]
                        score, sig = signature_score(entry["path"], payload_try)
                        candidates.append({"basis": basis, "offset": candidate, "score": score, "signature": sig})
                    ranked = sorted(candidates, key=lambda q: q["score"], reverse=True)
                    if not ranked or ranked[0]["score"] <= 0:
                        extracted.append({"path": entry["path"], "status": "ambiguous_no_known_signature",
                                          "candidates": candidates})
                        continue
                    best = ranked[0]
                    tied = [q for q in ranked if q["score"] == best["score"]]
                    if len(tied) > 1:
                        extracted.append({"path": entry["path"], "status": "ambiguous_tied_signatures",
                                          "candidates": candidates})
                        continue
                    payload = blob[best["offset"]:best["offset"] + size]
                    target.parent.mkdir(parents=True, exist_ok=True)
                    target.write_bytes(payload)
                    extracted.append({"path": entry["path"], "status": "signature_verified",
                                      "offset_basis": best["basis"], "absolute_offset": best["offset"],
                                      "signature": best["signature"], "candidate_offsets": candidates,
                                      "stored_size": size, "sha256": hashlib.sha256(payload).hexdigest(),
                                      "output": str(target)})
                item["extracted_files"] = extracted
                item["extracted_count"] = sum(x["status"] == "signature_verified" for x in extracted)
                item["ambiguous_count"] = sum(x["status"].startswith("ambiguous_") for x in extracted)
                item["extract_errors"] = [x for x in extracted if not x["status"].startswith("ambiguous_") and x["status"] != "signature_verified"]
                break
            results.append(item)
    out = a.output / "nested-cpk-sample.json"
    out.write_text(json.dumps({"outer_cpk": a.outer_cpk.name, "sample_limit": a.limit,
        "sampled_count": len(results), "results": results,
        "limitations": "Bounded sample; selects offsets only when payload signatures match extensions. Unknown or tied offsets are not extracted. WESYS decompression is separate."}, indent=2), encoding="utf-8")
    print(json.dumps({"sampled": len(results),
        "valid_headers": sum(x.get("status") == "valid_cpk_header_values" for x in results),
        "toc_tables": sum(bool(x.get("tables")) for x in results), "output": str(out)}))
if __name__ == "__main__":
    main()
