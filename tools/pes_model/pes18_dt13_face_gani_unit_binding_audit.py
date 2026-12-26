#!/usr/bin/env python3
"""Hash-pinned PES18 Face GANI group -> FRIG unit -> ASK bone audit.

Bone identity is established from each group's exact channel-index partition.
The opaque track hash is kept separate and is never interpreted as a bone-name hash.
"""
from __future__ import annotations
import argparse, csv, hashlib, json, struct
from collections import defaultdict
from pathlib import Path, PurePosixPath

CLIPS, GROUPS, CHANNELS = 181, 32, 59
MAGIC, MAX_BYTES = 0x0BFCA2D2, 2 * 1024 * 1024
KNOWN_ROOT_HASH = 0xD3C3FF90

class AuditError(ValueError):
    pass

def digest(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

def safe_path(raw: str) -> str:
    value = str(raw or "").replace("\\", "/")
    path = PurePosixPath(value)
    if (not value or path.is_absolute() or "\x00" in value
        or any(x in ("", ".", "..") for x in value.split("/"))
        or path.suffix.lower() != ".gani" or len(path.parts) != 3
        or path.parts[0] != "Animations" or path.parts[1] not in {"Base", "Add"}):
        raise AuditError(f"unsafe GANI path: {raw!r}")
    return path.as_posix()

def load_frig(path: Path):
    units, channel_to_unit = {}, {}
    with path.open("r", encoding="utf-8", newline="") as f:
        rows = list(csv.DictReader(f))
    required = {"channel_index","frig_unit_index","unit_type","ask_bone_index","ask_bone_name","observed_channel_type_id"}
    if not rows or not required.issubset(rows[0]):
        raise AuditError("FRIG map missing required columns")
    for r in rows:
        try:
            c, u = int(r["channel_index"]), int(r["frig_unit_index"])
            typ, ch_type = int(r["unit_type"]), int(r["observed_channel_type_id"])
            bi = int(r["ask_bone_index"]) if r["ask_bone_index"].strip() else None
            name = r["ask_bone_name"].strip()
        except (KeyError, ValueError, TypeError) as e:
            raise AuditError("invalid FRIG row") from e
        if not (0 <= c < CHANNELS and 0 <= u < GROUPS) or c in channel_to_unit:
            raise AuditError("duplicate or out-of-range FRIG channel/unit")
        channel_to_unit[c] = u
        item = units.setdefault(u, {"unit_type":typ,"bone_index":bi,"bone_name":name,
                                    "channels":[],"types":{}})
        if (item["unit_type"], item["bone_index"], item["bone_name"]) != (typ,bi,name):
            raise AuditError(f"FRIG unit {u} has inconsistent bone identity")
        item["channels"].append(c)
        item["types"][c] = ch_type
    if set(channel_to_unit) != set(range(CHANNELS)) or set(units) != set(range(GROUPS)):
        raise AuditError("FRIG map must cover 32 units and channels 0..58")
    for u, item in units.items():
        item["channels"].sort()
        if u == 0:
            if item["bone_index"] is not None or item["bone_name"] not in ("", "RIG_ROOT"):
                raise AuditError("FRIG unit 0 must be root motion, not a skinned bone")
        elif item["bone_index"] is None or not item["bone_name"]:
            raise AuditError(f"FRIG unit {u} lacks an ASK bone identity")
    return units

def parse_groups(data: bytes, label: str = "<memory>"):
    if len(data) < 0xA4 or len(data) > MAX_BYTES:
        raise AuditError(f"{label}: invalid GANI size")
    magic, node, declared = struct.unpack_from(">III", data, 0)
    if magic != MAGIC or declared != len(data) or node < 0x20 or node + 0x90 > len(data):
        raise AuditError(f"{label}: invalid GANI header")
    motion = node + 0x70
    if data[node+0x30:node+0x36] != b"MOTION":
        raise AuditError(f"{label}: MOTION marker missing")
    count = struct.unpack_from(">I", data, motion)[0]
    if count != GROUPS:
        raise AuditError(f"{label}: expected 32 groups, got {count}")
    table = motion + 20
    if table + count*4 > len(data):
        raise AuditError(f"{label}: group table out of bounds")
    offsets = struct.unpack_from(">32I", data, table)
    result, all_channels = [], []
    for i, rel in enumerate(offsets):
        pos = motion + rel
        if rel < 20 + count*4 or pos + 8 > len(data):
            raise AuditError(f"{label}: group {i} offset invalid")
        h = struct.unpack_from(">I", data, pos)[0]
        n = data[pos+4]
        start, end = pos+8, pos+8+n*8
        if n < 1 or n > 64 or end > len(data):
            raise AuditError(f"{label}: group {i} descriptor table invalid")
        channels, types = [], {}
        for j in range(n):
            dp = start + j*8
            rel_data, ch = struct.unpack_from(">Ih", data, dp)
            typ, width = data[dp+6] & 15, data[dp+7]
            target = dp + rel_data
            if rel_data < 8 or target < end or target >= len(data) or not 0 <= ch < CHANNELS:
                raise AuditError(f"{label}: group {i} channel descriptor invalid")
            if ch in all_channels or ch in channels:
                raise AuditError(f"{label}: duplicate channel index {ch}")
            channels.append(ch)
            types[ch] = typ
        all_channels.extend(channels)
        result.append({"group_index":i,"track_hash":h,"channels":sorted(channels),"types":types})
    if sorted(all_channels) != list(range(CHANNELS)):
        raise AuditError(f"{label}: groups do not partition channels 0..58")
    return result

def verify_binding(clips, units):
    if len(clips) != CLIPS:
        raise AuditError(f"expected {CLIPS} clips, found {len(clips)}")
    expected = {i:set(u["channels"]) for i,u in units.items()}
    hashes, hash_owners = defaultdict(set), defaultdict(set)
    for label, groups in clips:
        if len(groups) != GROUPS or [g["group_index"] for g in groups] != list(range(GROUPS)):
            raise AuditError(f"{label}: GANI group indexes are incomplete or reordered")
        for g in groups:
            i = g["group_index"]
            if set(g["channels"]) != expected[i]:
                raise AuditError(f"{label}: group {i} channel set does not match FRIG unit {i}")
            for ch, typ in g["types"].items():
                if typ != units[i]["types"][ch]:
                    raise AuditError(f"{label}: channel {ch} type differs from FRIG")
            hashes[i].add(g["track_hash"])
            hash_owners[g["track_hash"]].add(i)
    if any(len(v) != 1 for v in hashes.values()):
        raise AuditError("track hash changes across clips for a group")
    if any(len(v) != 1 for v in hash_owners.values()):
        raise AuditError("track hash collision across group indexes")
    rows = []
    for i in range(GROUPS):
        u = units[i]
        rows.append({
            "gani_group_index":i, "gani_track_hash":f"0x{next(iter(hashes[i])):08x}",
            "frig_unit_index":i, "frig_unit_type":u["unit_type"],
            "ask_bone_index":u["bone_index"],
            "ask_bone_name":u["bone_name"] or "RIG_ROOT",
            "channel_indexes":u["channels"], "verified_clip_count":len(clips),
        })
    return {
        "schema":"keeyx.pes18.dt13.face.gani.frig-unit-binding-audit.v1",
        "status":"all_181_face_gani_group_to_frig_unit_bindings_verified",
        "source_clip_count":len(clips),"verified_clip_count":len(clips),
        "gani_group_count":GROUPS,"frig_unit_count":len(units),"mapped_channel_count":CHANNELS,
        "all_181_clips_match_exact_frig_channel_partitions":True,
        "all_32_group_hashes_stable_across_181_clips":True,
        "all_32_group_hashes_unique_within_the_rig":True,
        "gani_group_index_to_frig_unit_index_verified":True,
        "gani_group_to_ask_bone_name_mapping_verified":True,
        "track_hash_to_bone_name_hash_semantics_verified":False,
        "group_0_hash_matches_known_strcode32_rig_root":next(iter(hashes[0])) == KNOWN_ROOT_HASH,
        "known_strcode32_rig_root_hash":f"0x{KNOWN_ROOT_HASH:08x}",
        "root_motion_group_is_not_a_skinned_bone":True,
        "evidence":"Each GANI group has the exact channel-index set assigned to the same-index FRIG unit in all 181 pinned clips; the FRIG map explicitly resolves each non-root unit to one ASK bone index/name. Track hashes remain opaque identifiers, not inferred bone-name hashes.",
        "bindings":rows,
    }

def audit(face_root: Path, summary_csv: Path, frig_csv: Path):
    units = load_frig(frig_csv)
    with summary_csv.open("r",encoding="utf-8",newline="") as f:
        pins = list(csv.DictReader(f))
    if len(pins) != CLIPS:
        raise AuditError(f"expected 181 pinned clips, found {len(pins)}")
    root = face_root.resolve(strict=True)
    if not root.is_dir():
        raise AuditError("Face GANI root is not a directory")
    expected = {}
    for r in pins:
        rel = safe_path(r.get("path",""))
        if rel.casefold() in expected:
            raise AuditError(f"duplicate pin {rel}")
        expected[rel.casefold()] = (rel,int(r["bytes"]),r["sha256"].lower())
    actual = [p.resolve(strict=True) for p in root.rglob("*.gani")]
    if len(actual) != CLIPS:
        raise AuditError(f"expected 181 extracted GANI files, found {len(actual)}")
    clips = []
    for rel,size,pin in expected.values():
        p = (root / PurePosixPath(rel)).resolve(strict=True)
        p.relative_to(root)
        raw = p.read_bytes()
        if len(raw) != size or digest(raw) != pin:
            raise AuditError(f"{rel}: pinned size/SHA-256 mismatch")
        clips.append((rel,parse_groups(raw,rel)))
    return verify_binding(clips,units)

def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--face-root",type=Path,required=True)
    ap.add_argument("--gani-summary-csv",type=Path,required=True)
    ap.add_argument("--frig-channel-map-csv",type=Path,required=True)
    ap.add_argument("--output-json",type=Path,required=True)
    ap.add_argument("--output-csv",type=Path,required=True)
    a = ap.parse_args()
    try:
        report = audit(a.face_root,a.gani_summary_csv,a.frig_channel_map_csv)
    except (AuditError,OSError,ValueError) as e:
        ap.exit(2,f"ERROR: {e}\n")
    a.output_json.parent.mkdir(parents=True,exist_ok=True)
    a.output_csv.parent.mkdir(parents=True,exist_ok=True)
    a.output_json.write_text(json.dumps(report,indent=2,sort_keys=True)+"\n",encoding="utf-8")
    fields = ["gani_group_index","gani_track_hash","frig_unit_index","frig_unit_type","ask_bone_index","ask_bone_name","channel_indexes","verified_clip_count"]
    with a.output_csv.open("w",encoding="utf-8",newline="") as f:
        w=csv.DictWriter(f,fieldnames=fields); w.writeheader()
        for row in report["bindings"]:
            w.writerow({**row,"channel_indexes":json.dumps(row["channel_indexes"],separators=(",",":"))})
    print(json.dumps({"status":report["status"],"clips":report["verified_clip_count"],"face_bones":31,"root_motion_separate":True,"hash_semantics_verified":False},indent=2))
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
