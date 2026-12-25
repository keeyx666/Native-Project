#!/usr/bin/env python3
"""Evidence-only decoder for PES18 X360 Face FRIG group masks."""
from __future__ import annotations
import argparse, hashlib, json, math, struct
from pathlib import Path
from typing import Any

EXPECTED_FRIG_SHA256 = "d06de8db39fa6e7e7b2692341edb5bfada7d060dcd7e32acd0f560c6f22a214a"
EXPECTED_BLOCK_SHA256 = "62e1562c1c761251a139bfb9df55915e47a3d970aa755d5b6274bae577b42be9"
EXPECTED_MASKS = {
    "Eyelid": [9, 10, 15, 16, 17, 18],
    "Mouth": [2, 11, 12, 13, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30],
    "MirrorL": [3, 5, 7, 10, 11, 16, 18, 20, 22, 24, 26, 29],
    "MirrorR": [4, 6, 8, 9, 12, 15, 17, 21, 23, 25, 28, 30],
}
EXPECTED_MASK_HASHES = {
    "Eyelid": 0x7A65BBF6, "Mouth": 0x3D9DD8F0,
    "MirrorL": 0x5AA84833, "MirrorR": 0x793450A1,
}
EXPECTED_RELATIVE_OFFSETS = [172, 316, 460, 604]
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


def parse_face_constraint_block(data: bytes, *, offset: int = 1200,
                                end_offset: int = 1948,
                                expected_sha256: str | None = EXPECTED_BLOCK_SHA256) -> dict[str, Any]:
    if end_offset <= offset:
        raise FrigConstraintError("invalid Face constraint block bounds")
    _bounds(data, offset, end_offset - offset, "Face constraint block")
    block = data[offset:end_offset]
    digest = hashlib.sha256(block).hexdigest()
    if expected_sha256 and digest != expected_sha256:
        raise FrigConstraintError(f"Face constraint block SHA-256 mismatch: {digest}")
    if len(block) != 748:
        raise FrigConstraintError(f"expected 748-byte Face constraint block, got {len(block)}")

    header = struct.unpack_from(">8I", block, 0)
    header_size, record_count, record_width = header[:3]
    offsets, root_group_hash = list(header[3:7]), header[7]
    if (header_size, record_count, record_width) != (32, 5, 28):
        raise FrigConstraintError(
            f"unexpected Face block header {header_size}/{record_count}/{record_width}"
        )
    if offsets != EXPECTED_RELATIVE_OFFSETS:
        raise FrigConstraintError(f"unexpected Face mask offsets: {offsets}")
    records_start = header_size
    records_end = records_start + record_count * record_width
    if records_end != offsets[0]:
        raise FrigConstraintError("Face record table does not end at first mask block")

    table_records = []
    for index in range(record_count):
        start = records_start + index * record_width
        raw = block[start:start + record_width]
        text_prefix = raw[:12].split(b"\0", 1)[0].rstrip(b"\xfe")
        try:
            label = text_prefix.decode("ascii") if text_prefix else None
        except UnicodeDecodeError:
            label = None
        words = struct.unpack_from(">4f", raw, 12)
        if not all(math.isfinite(value) for value in words):
            raise FrigConstraintError(f"non-finite transform fields in table record {index}")
        table_records.append({
            "index": index, "label": label, "raw_hex": raw.hex(),
            "trailing_f32_be": list(words),
        })
    if table_records[0]["label"] != "Eye":
        raise FrigConstraintError("first Face table record is not the Eye entry")

    masks = []
    for index, relative in enumerate(offsets):
        finish = offsets[index + 1] if index + 1 < len(offsets) else len(block)
        if finish - relative != 144:
            raise FrigConstraintError(f"mask block {index} is not 144 bytes")
        raw = block[relative:finish]
        name_hash = struct.unpack_from(">I", raw, 0)[0]
        name_bytes = raw[4:16].split(b"\0", 1)[0].rstrip(b"\xfe")
        try:
            name = name_bytes.decode("ascii")
        except UnicodeDecodeError as exc:
            raise FrigConstraintError(f"mask block {index} has a non-ASCII name") from exc
        weights = struct.unpack_from(">32f", raw, 16)
        if not all(math.isfinite(value) for value in weights):
            raise FrigConstraintError(f"mask {name} contains non-finite weights")
        if any(value not in (0.0, 1.0) for value in weights):
            raise FrigConstraintError(f"mask {name} contains a non-binary weight")
        members = [unit for unit, value in enumerate(weights) if value == 1.0]
        if name not in EXPECTED_MASKS:
            raise FrigConstraintError(f"unexpected Face mask name: {name}")
        if name_hash != EXPECTED_MASK_HASHES[name]:
            raise FrigConstraintError(f"mask hash mismatch for {name}: 0x{name_hash:08x}")
        if members != EXPECTED_MASKS[name]:
            raise FrigConstraintError(f"unit membership mismatch for {name}: {members}")
        masks.append({
            "name": name, "name_hash_u32_be": f"0x{name_hash:08x}",
            "offset": offset + relative, "size_bytes": 144, "unit_count": 32,
            "active_unit_indices": members,
            "active_unit_names": [UNIT_NAMES[unit] for unit in members],
            "active_unit_count": len(members), "weights_f32_be": list(weights),
        })

    return {
        "offset": offset, "size_bytes": len(block), "end_offset_exclusive": end_offset,
        "sha256": digest,
        "header": {
            "header_size_bytes": header_size, "table_record_count": record_count,
            "table_record_width_bytes": record_width,
            "mask_subblock_offsets_relative": offsets,
            "root_group_hash_u32_be": f"0x{root_group_hash:08x}",
        },
        "table_records": table_records, "masks": masks, "unit_name_order": UNIT_NAMES,
        "interpretation_boundary": (
            "32-wide binary unit-membership masks are decoded and joined to the verified FRIG/ASK unit order. "
            "Their engine-side effect (constraint, blend selection, or mirror dispatch) is not assigned by this audit."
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
        "format": "keeyx-pes18-x360-face-frig-constraint-mask-audit-v1",
        "status": "bounded_face_constraint_masks_decoded",
        "source": {"filename": path.name, "size_bytes": len(data), "sha256": digest},
        "frig_header": {
            "unit_count": header[3], "channel_count": header[4],
            "bone_table_offset": header[6], "face_constraint_offset": header[7],
        },
        "face_constraint_block": block,
        "semantics_proven": False,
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
        "status": report["status"],
        "unit_count": report["frig_header"]["unit_count"],
        "channel_count": report["frig_header"]["channel_count"],
        "masks": {mask["name"]: mask["active_unit_indices"] for mask in report["face_constraint_block"]["masks"]},
        "semantics_proven": report["semantics_proven"],
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
