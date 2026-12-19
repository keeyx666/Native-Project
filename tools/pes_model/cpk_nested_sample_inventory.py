#!/usr/bin/env python3
"""Bounded nested CPK sample probe, including CRI packet headers after prefix blocks."""
from __future__ import annotations
import argparse, json, struct
from pathlib import Path
from cpk_utf_inventory import read_packet, parse_utf

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("outer_cpk", type=Path)
    ap.add_argument("inventory", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    ap.add_argument("--limit", type=int, default=20)
    ap.add_argument("--scan-mb", type=int, default=16)
    a = ap.parse_args()
    report = json.loads(a.inventory.read_text(encoding="utf-8"))
    rows = [r for r in report.get("directory_entries", [])
            if str(r.get("path", "")).lower().endswith(".cpk")
            and isinstance(r.get("file_offset"), int)
            and isinstance(r.get("file_size"), int)]
    a.output.mkdir(parents=True, exist_ok=True)
    results = []
    with a.outer_cpk.open("rb") as src:
        for row in rows[:a.limit]:
            src.seek(row["file_offset"])
            blob = src.read(row["file_size"])
            if len(blob) != row["file_size"]:
                results.append({"path": row["path"], "status": "short_read",
                                "expected": row["file_size"], "actual": len(blob)})
                continue
            scan = blob[:a.scan_mb * 1024 * 1024]
            offsets = []
            pos = 0
            while True:
                pos = scan.find(b"CPK ", pos)
                if pos < 0 or len(offsets) >= 32: break
                offsets.append(pos)
                pos += 4
            item = {"path": row["path"], "size_bytes": row["file_size"],
                    "first_32_bytes_hex": blob[:32].hex(),
                    "cpk_packet_offsets": offsets, "status": "no_valid_cpk_packet"}
            tables, entries, packet_info = [], [], []
            for off in offsets:
                packet = read_packet(blob, off, b"CPK ")
                if not packet: continue
                table = parse_utf(packet, 0)
                if not table: continue
                tables.append(table)
                packet_info.append({"kind": "CPK_HDR", "offset": off,
                                    "table_name": table["table_name"]})
                header = table["rows"][0] if table["rows"] else {}
                for key, tag, label in (("TocOffset", b"TOC ", "TOC_HDR"),
                                        ("EtocOffset", b"ETOC", "ETOC_HDR"),
                                        ("ItocOffset", b"ITOC", "ITOC_HDR"),
                                        ("GtocOffset", b"GTOC", "GTOC_HDR")):
                    toc_off = header.get(key)
                    if not isinstance(toc_off, int) or toc_off in (0xFFFFFFFF, 0xFFFFFFFFFFFFFFFF):
                        continue
                    subpacket = read_packet(blob, toc_off, tag)
                    if not subpacket: continue
                    sub = parse_utf(subpacket, 0)
                    if not sub: continue
                    tables.append(sub)
                    packet_info.append({"kind": label, "offset": toc_off,
                                        "table_name": sub["table_name"]})
                    if "toc" in sub["table_name"].lower():
                        for r in sub["rows"]:
                            fn, dn = r.get("FileName", ""), r.get("DirName", "")
                            if fn or dn:
                                entries.append({"path": (str(dn).strip("/") + "/" if dn else "") + str(fn),
                                                "file_size": r.get("FileSize"),
                                                "extract_size": r.get("ExtractSize"),
                                                "file_offset": r.get("FileOffset"),
                                                "id": r.get("ID")})
                break
            if tables:
                item.update({"status": "valid_cpk_utf_header",
                             "packets": packet_info,
                             "tables": [{"name": t["table_name"], "rows": len(t["rows"]),
                                         "columns": [c["name"] for c in t["columns"]]} for t in tables],
                             "directory_entry_count": len(entries),
                             "entries": entries[:500]})
            results.append(item)
    summary = {"outer_cpk": a.outer_cpk.name, "sample_limit": a.limit,
               "sampled_count": len(results), "results": results,
               "limitations": "Bounded sample; parses CRI CPK/TOC packets where recognized. Does not decompress or extract nested payload files."}
    out = a.output / "nested-cpk-sample.json"
    out.write_text(json.dumps(summary, indent=2), encoding="utf-8")
    print(json.dumps({"sampled": len(results), "valid_cpk_headers":
                      sum(x.get("status") == "valid_cpk_utf_header" for x in results),
                      "output": str(out)}))
if __name__ == "__main__":
    main()
