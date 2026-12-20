#!/usr/bin/env python3
"""Characterize WESYS leading regions using hashes and byte statistics only."""
from __future__ import annotations
import argparse, hashlib, json, math
from collections import Counter, defaultdict
from pathlib import Path

SIGNATURES={
    b"MZ":"MZ", b"PK\x03\x04":"ZIP", b"\x7fELF":"ELF",
    b"DDS ":"DDS", b"MODEL":"MODEL", b"WESYS":"WESYS",
    b"\x89PNG\r\n\x1a\n":"PNG", b"\xff\xd8\xff":"JPEG",
    b"\x1f\x8b":"GZIP",
}

def sha(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

def entropy(data: bytes) -> float:
    if not data: return 0.0
    counts=Counter(data); size=len(data)
    return -sum((n/size)*math.log2(n/size) for n in counts.values())

def aligned_headers(raw: bytes):
    found=[]; pos=0
    while True:
        marker=raw.find(b"WESYS",pos)
        if marker<0: break
        start=marker-3
        if start>=0 and start+16<=len(raw) and raw[start+4:start+8]==b"ESYS":
            found.append(start)
        pos=marker+1
    return found

def inspect(path: Path, root: Path):
    raw=path.read_bytes()
    headers=aligned_headers(raw)
    if not headers or headers[0]==0: return None
    n=headers[0]; prefix=raw[:n]; counts=Counter(prefix)
    return {
        "path":str(path.relative_to(root)),
        "basename":path.name,
        "player_folder":path.parent.name,
        "prefix_length":n,
        "prefix_sha256":sha(prefix),
        "shannon_entropy_bits_per_byte":round(entropy(prefix),6),
        "distinct_byte_values":len(counts),
        "zero_byte_count":counts.get(0,0),
        "zero_byte_ratio":round(counts.get(0,0)/n,8),
        "printable_ascii_ratio":round(sum(32<=b<=126 for b in prefix)/n,8),
        "first16_hex":prefix[:16].hex(),
        "last16_hex":prefix[-16:].hex(),
        "known_signature_at_prefix_start":[name for sig,name in SIGNATURES.items() if prefix.startswith(sig)]
    }

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("root",type=Path)
    ap.add_argument("--output",type=Path,required=True)
    a=ap.parse_args()
    rows=[]
    for p in sorted(a.root.rglob("*")):
        if p.is_file():
            item=inspect(p,a.root)
            if item: rows.append(item)
    by_length=defaultdict(list); by_hash=defaultdict(list); by_family=defaultdict(list)
    for r in rows:
        by_length[r["prefix_length"]].append(r)
        by_hash[(r["prefix_length"],r["prefix_sha256"])].append(r["path"])
        by_family[r["basename"]].append(r)
    entropy_values=[r["shannon_entropy_bits_per_byte"] for r in rows]
    summary={
        "files_with_nonempty_wesys_leading_region":len(rows),
        "prefix_length_counts":{str(k):len(v) for k,v in sorted(by_length.items())},
        "entropy_bits_per_byte":{"min":min(entropy_values) if rows else None,
            "max":max(entropy_values) if rows else None,
            "mean":round(sum(entropy_values)/len(entropy_values),6) if rows else None},
        "distinct_byte_values_counts":dict(Counter(str(r["distinct_byte_values"]) for r in rows)),
        "zero_byte_ratio_mean":round(sum(r["zero_byte_ratio"] for r in rows)/len(rows),8) if rows else None,
        "printable_ascii_ratio_mean":round(sum(r["printable_ascii_ratio"] for r in rows)/len(rows),8) if rows else None,
        "known_signature_at_prefix_start_counts":dict(Counter(s for r in rows for s in r["known_signature_at_prefix_start"])),
        "unique_prefix_hashes":len(by_hash),
        "exact_duplicate_prefix_groups":[{"length":k[0],"sha256":k[1],"paths":v} for k,v in by_hash.items() if len(v)>1],
        "per_basename":{name:{
            "count":len(items),
            "prefix_length_counts":dict(Counter(str(x["prefix_length"]) for x in items)),
            "unique_prefix_hashes":len({x["prefix_sha256"] for x in items}),
            "mean_entropy_bits_per_byte":round(sum(x["shannon_entropy_bits_per_byte"] for x in items)/len(items),6)
        } for name,items in sorted(by_family.items())}
    }
    a.output.parent.mkdir(parents=True,exist_ok=True)
    a.output.write_text(json.dumps({"summary":summary,"files":rows},indent=2),encoding="utf-8")
    print(json.dumps(summary,indent=2))
if __name__=="__main__": main()
