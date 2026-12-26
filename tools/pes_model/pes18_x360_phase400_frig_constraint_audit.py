#!/usr/bin/env python3
"""Evidence-only decoder for the five-child PES18 X360 Face FRIG group node."""
from __future__ import annotations
import argparse, hashlib, json, math, struct
from pathlib import Path
from typing import Any

EXPECTED_FRIG_SHA256 = "d06de8db39fa6e7e7b2692341edb5bfada7d060dcd7e32acd0f560c6f22a214a"
EXPECTED_BLOCK_SHA256 = "62e1562c1c761251a139bfb9df55915e47a3d970aa755d5b6274bae577b42be9"
EXPECTED_CHILD_OFFSETS = [0x1C, 0xAC, 0x13C, 0x1CC, 0x25C]
EXPECTED_GROUP_HASH = 0x1E7CBE3D
EXPECTED_GROUPS = {
    "Eye": {"hash": 0x1E7CBE3D, "members": [3, 4, 5, 6, 9, 10, 14, 15, 16, 17, 18]},
    "Eyelid": {"hash": 0x7A65BBF6, "members": [9, 10, 15, 16, 17, 18]},
    "Mouth": {"hash": 0x3D9DD8F0, "members": [2, 11, 12, 13, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30]},
    "MirrorL": {"hash": 0x5AA84833, "members": [3, 5, 7, 10, 11, 16, 18, 20, 22, 24, 26, 29]},
    "MirrorR": {"hash": 0x793450A1, "members": [4, 6, 8, 9, 12, 15, 17, 21, 23, 25, 28, 30]},
}
UNIT_NAMES = [
    "RIG_ROOT", "skf_head", "skf_jaw", "skf_brow_o_l", "skf_brow_o_r",
    "skf_brow_i_l", "skf_brow_i_r", "skf_nasolabialfold_t_l",
    "skf_nasolabialfold_t_r", "skf_orbicularisoculi_b_r",
    "skf_orbicularisoculi_b_l", "skf_lip_b_l", "skf_lip_b_r",
    "skf_lip_b_c", "skf_glabella", "skf_eyelid_t_r", "skf_eyelid_t_l",
    "skf_eyelid_b_r", "skf_eyelid_b_l", "skf_nose", "skf_nosewing_l",
    "skf_nosewing_r", "skf_cheek_l", "skf_cheek_r", "skf_cheek_s_l",
    "skf_cheek_s_r", "skf_lip_t_l", "skf_lip_t_c", "skf_lip_t_r",
    "skf_lip_s_l", "skf_lip_s_r", "NMdriverB",
]


class FrigConstraintError(ValueError):
    pass


def _bounds(data: bytes, start: int, size: int, label: str) -> None:
    if start < 0 or size < 0 or start > len(data) or size > len(data) - start:
        raise FrigConstraintError(f"{label} outside FRIG bounds: {start}+{size}")


def parse_face_constraint_block(
    data: bytes, *, offset: int = 1200, end_offset: int = 1948,
    expected_sha256: str | None = EXPECTED_BLOCK_SHA256,
) -> dict[str, Any]:
    """Parse group header {headerBytes, childCount, childOffsets[5], nameHash}."""
    if end_offset <= offset:
        raise FrigConstraintError("invalid Face constraint block bounds")
    _bounds(data, offset, end_offset - offset, "Face constraint block")
    block = data[offset:end_offset]
    digest = hashlib.sha256(block).hexdigest()
    if expected_sha256 and digest != expected_sha256:
        raise FrigConstraintError(f"Face constraint block SHA-256 mismatch: {digest}")
    if len(block) != 748:
        raise FrigConstraintError(f"expected 748-byte Face constraint block, got {len(block)}")

    # The first child starts at 0x1C; its first word (Eye hash) is also
    # the eighth word seen by an eight-word unpack of this region. It is not
    # a separate group hash. The actual offset table occupies seven words.
    header = struct.unpack_from(">7I", block, 0)
    header_size, child_count = header[:2]
    child_offsets = list(header[2:7])
    if header_size != 0x20 or child_count != 5:
        raise FrigConstraintError(f"unexpected Face group header size/count {header_size}/{child_count}")
    if child_offsets != EXPECTED_CHILD_OFFSETS:
        raise FrigConstraintError(f"unexpected Face child offsets: {child_offsets}")
    if child_offsets[0] != header_size - 4:
        raise FrigConstraintError("first Face child must begin in the final four-byte header slot")

    children = []
    for index, relative in enumerate(child_offsets):
        finish = child_offsets[index + 1] if index + 1 < len(child_offsets) else len(block)
        if finish - relative != 144:
            raise FrigConstraintError(f"Face child {index} has size {finish-relative}, expected 144")
        _bounds(block, relative, 144, f"Face child {index}")
        raw = block[relative:finish]
        name_hash = struct.unpack_from(">I", raw, 0)[0]
        name_bytes = raw[4:16].split(b"\0", 1)[0].rstrip(b"\xfe")
        try:
            name = name_bytes.decode("ascii")
        except UnicodeDecodeError as exc:
            raise FrigConstraintError(f"Face child {index} has non-ASCII name") from exc
        weights = struct.unpack_from(">32f", raw, 16)
        if not all(math.isfinite(value) for value in weights):
            raise FrigConstraintError(f"Face group {name} contains non-finite weights")
        if any(value not in (0.0, 1.0) for value in weights):
            raise FrigConstraintError(f"Face group {name} contains non-binary weights")
        members = [unit for unit, value in enumerate(weights) if value == 1.0]
        expected = EXPECTED_GROUPS.get(name)
        if expected is None:
            raise FrigConstraintError(f"unexpected Face child name: {name}")
        if name_hash != expected["hash"]:
            raise FrigConstraintError(f"Face group hash mismatch for {name}: 0x{name_hash:08x}")
        if members != expected["members"]:
            raise FrigConstraintError(f"unit membership mismatch for {name}: {members}")
        children.append({
            "child_index": index, "name": name, "name_hash_u32_be": f"0x{name_hash:08x}",
            "relative_offset": relative, "offset": offset + relative, "size_bytes": 144,
            "unit_count": 32, "active_unit_indices": members,
            "active_unit_names": [UNIT_NAMES[unit] for unit in members],
            "active_unit_count": len(members), "weights_f32_be": list(weights),
            "raw_hex": raw.hex(),
        })

    if [child["name"] for child in children] != list(EXPECTED_GROUPS):
        raise FrigConstraintError("Face child order differs from Eye/Eyelid/Mouth/MirrorL/MirrorR")
    union = sorted(set().union(*(set(child["active_unit_indices"]) for child in children)))
    return {
        "offset": offset, "size_bytes": len(block), "end_offset_exclusive": end_offset,
        "sha256": digest,
        "group_header": {
            "header_size_bytes": header_size, "child_count": child_count,
            "child_offsets_relative": child_offsets,
            "layout_note": "The first child starts at header_size - 4; its hash occupies the final four-byte slot of the declared header region.",
        },
        "children": children, "masks": children, "mask_union_unit_indices": union,
        "unit_name_order": UNIT_NAMES,
        "interpretation_boundary": (
            "Five 144-byte children (Eye, Eyelid, Mouth, MirrorL, MirrorR) each contain a "
            "32-wide binary unit-membership vector. The byte layout and membership are verified; "
            "the runtime constraint, blending, or mirror operation is not assigned by this audit."
        ),
    }


def audit_frig(path: Path) -> dict[str, Any]:
    data = path.read_bytes()
    digest = hashlib.sha256(data).hexdigest()
    if digest != EXPECTED_FRIG_SHA256:
        raise FrigConstraintError(f"pinned FRIG SHA-256 mismatch: {digest}")
    if len(data) != 2200:
        raise FrigConstraintError(f"expected 2200-byte FRIG, got {len(data)}")
    header = struct.unpack_from(">8I", data, 0)
    if header[3:7] != (32, 59, 2200, 1948) or header[7] != 1200:
        raise FrigConstraintError(f"unexpected FRIG region header: {header}")
    block = parse_face_constraint_block(data, offset=header[7], end_offset=header[6])
    return {
        "format": "keeyx-pes18-x360-face-frig-group-node-audit-v2",
        "status": "bounded_five_child_face_group_node_decoded",
        "source": {"filename": path.name, "size_bytes": len(data), "sha256": digest},
        "frig_header": {
            "unit_count": header[3], "channel_count": header[4],
            "bone_table_offset": header[6], "face_constraint_offset": header[7],
        },
        "face_constraint_block": block,
        "group_membership_proven": True, "runtime_operation_proven": False,
        "production_playback_approved": False,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("frig", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = audit_frig(args.frig)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({
        "status": report["status"], "unit_count": report["frig_header"]["unit_count"],
        "channel_count": report["frig_header"]["channel_count"],
        "groups": {row["name"]: row["active_unit_indices"] for row in report["face_constraint_block"]["children"]},
        "mask_union_unit_indices": report["face_constraint_block"]["mask_union_unit_indices"],
        "runtime_operation_proven": report["runtime_operation_proven"],
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
