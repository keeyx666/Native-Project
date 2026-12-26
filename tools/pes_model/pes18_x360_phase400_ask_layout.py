#!/usr/bin/env python3
"""Evidence-only parser for PES18 X360 Face ASK records and opaque 32-row block."""
from __future__ import annotations
import argparse
import hashlib
import json
import math
import struct
from pathlib import Path
from typing import Any

BONES = 31
FRIG_UNITS = 32
RECORD_BYTES = 28
ROW_BYTES = 16


class AskAuditError(ValueError):
    pass


def parse_ask_bytes(data: bytes, label: str = "<memory>") -> dict[str, Any]:
    if len(data) < 8:
        raise AskAuditError("truncated ASK header")
    version, count = struct.unpack_from(">II", data)
    if version != 2 or count != BONES:
        raise AskAuditError(f"unexpected Face ASK version/bone count {version}/{count}")
    records_end = 8 + count * RECORD_BYTES
    table_end = records_end + FRIG_UNITS * ROW_BYTES
    names_start = table_end + 4
    if names_start > len(data):
        raise AskAuditError("truncated records or opaque 32-row block")

    bones, names = [], set()
    for i in range(count):
        p = 8 + i * RECORD_BYTES
        prefix = struct.unpack_from(">3f", data, p)
        name_rel, parent = struct.unpack_from(">ii", data, p + 12)
        xy = struct.unpack_from(">2f", data, p + 20)
        if not all(math.isfinite(x) for x in (*prefix, *xy)):
            raise AskAuditError(f"non-finite bone record {i}")
        name_pos = p + 12 + name_rel
        if name_pos < names_start or name_pos >= len(data):
            raise AskAuditError(f"bone {i} name pointer outside name buffer")
        nul = data.find(b"\0", name_pos)
        if nul < 0:
            raise AskAuditError(f"bone {i} name is unterminated")
        try:
            name = data[name_pos:nul].decode("ascii")
        except UnicodeDecodeError as exc:
            raise AskAuditError(f"bone {i} name is not ASCII") from exc
        if not name or name in names:
            raise AskAuditError(f"empty or duplicate bone name at {i}")
        if parent < -1 or parent >= count or parent == i:
            raise AskAuditError(f"invalid parent {parent} for bone {i}")
        names.add(name)
        bones.append({
            "index": i, "name": name, "parent_index": parent,
            "prefix3": list(prefix), "tail_xy": list(xy),
            "record_offset": p, "name_offset": name_pos,
        })

    by_index = {row["index"]: row for row in bones}
    state: dict[int, int] = {}
    def visit(i: int) -> None:
        if state.get(i) == 1:
            raise AskAuditError(f"parent cycle at bone {i}")
        if state.get(i) == 2:
            return
        state[i] = 1
        parent = by_index[i]["parent_index"]
        if parent >= 0:
            visit(parent)
        state[i] = 2
    for i in range(count):
        visit(i)

    rows = []
    for i in range(FRIG_UNITS):
        p = records_end + i * ROW_BYTES
        values = struct.unpack_from(">4f", data, p)
        if not all(math.isfinite(x) for x in values):
            raise AskAuditError(f"non-finite opaque row {i}")
        rows.append({
            "row_index": i,
            "values_f32_be": list(values),
            "raw_hex": data[p:p + ROW_BYTES].hex(),
            "norm_diagnostic_only": math.sqrt(sum(x * x for x in values)),
        })
    trailer = data[table_end:names_start]
    trailer_value = struct.unpack(">f", trailer)[0]
    if not math.isfinite(trailer_value):
        raise AskAuditError("non-finite post-table trailer")

    return {
        "label": label, "size_bytes": len(data),
        "sha256": hashlib.sha256(data).hexdigest(),
        "version": version, "bone_count": count,
        "record_size_bytes": RECORD_BYTES,
        "records_start": 8, "records_end": records_end,
        "record_fields": [
            "3 big-endian float32 values",
            "signed relative name offset based at the offset field",
            "signed parent index",
            "2 big-endian float32 XY values",
        ],
        "name_buffer_start": names_start,
        "root_bones": [x["name"] for x in bones if x["parent_index"] == -1],
        "bones": bones,
        "opaque_block": {
            "offset": records_end, "row_count": FRIG_UNITS,
            "row_size_bytes": ROW_BYTES, "end_offset": table_end,
            "semantics": "unresolved four-float rows; not classified as quaternion/matrix/inverse bind",
            "zero_rows": [x["row_index"] for x in rows if all(v == 0 for v in x["values_f32_be"])],
            "near_unit_norm_rows": [x["row_index"] for x in rows if abs(x["norm_diagnostic_only"] - 1) < 1e-4],
            "rows": rows,
        },
        "post_table_trailer": {"raw_hex": trailer.hex(), "float32_be_diagnostic_only": trailer_value},
    }


def compare_asks(anim: dict[str, Any], render: dict[str, Any]) -> dict[str, Any]:
    if anim["bone_count"] != render["bone_count"]:
        raise AskAuditError("animation/render bone counts differ")
    for a, r in zip(anim["bones"], render["bones"]):
        if (a["index"], a["name"], a["parent_index"]) != (r["index"], r["name"], r["parent_index"]):
            raise AskAuditError(f"animation/render hierarchy mismatch at bone {a['index']}")
    xy_changes, prefix_max = [], 0.0
    for a, r in zip(anim["bones"], render["bones"]):
        prefix_max = max(prefix_max, *(abs(x-y) for x,y in zip(a["prefix3"], r["prefix3"])))
        distance = math.dist(a["tail_xy"], r["tail_xy"])
        if distance > 1e-7:
            xy_changes.append({"bone": a["name"], "animation_xy": a["tail_xy"],
                               "render_xy": r["tail_xy"], "distance": distance})
    ar = anim["opaque_block"]["rows"]
    rr = render["opaque_block"]["rows"]
    differing = [i for i,(a,r) in enumerate(zip(ar,rr)) if a["raw_hex"] != r["raw_hex"]]
    identities = [x["row_index"] for x in ar if x["values_f32_be"] == [1.0,0.0,0.0,0.0]]
    return {
        "bone_names_order_and_parent_indices_match": True,
        "bone_count": anim["bone_count"],
        "max_abs_prefix3_delta": prefix_max,
        "tail_xy_changed_bone_count": len(xy_changes),
        "tail_xy_changed_bones": xy_changes,
        "opaque_block": {
            "animation_rows": len(ar), "render_rows": len(rr),
            "row_count_matches_phase399_frig_unit_count": len(ar) == FRIG_UNITS,
            "differing_row_count": len(differing), "differing_rows": differing,
            "animation_identity_rows_wxyz_candidate_only": identities,
            "render_rows_near_unit_norm": render["opaque_block"]["near_unit_norm_rows"],
            "interpretation": "opaque data; row-to-FRIG-unit semantics and quaternion/matrix meaning unresolved",
        },
        "production_transform_semantics_validated": False,
        "production_skinning_validated": False,
        "production_assets_modified": False,
    }


def build_report(animation_path: Path, render_path: Path, output: Path) -> dict[str, Any]:
    anim = parse_ask_bytes(animation_path.read_bytes(), animation_path.name)
    render = parse_ask_bytes(render_path.read_bytes(), render_path.name)
    report = {
        "format": "keeyx-pes18-x360-phase400-ask-layout-diagnostic-v1",
        "status": "ask_layout_decoded_semantics_unresolved",
        "animation_ask": anim, "render_ask": render,
        "comparison": compare_asks(anim, render),
        "limitations": [
            "32-row count equals the Phase399 FRIG unit count, but ordinal row-to-unit binding is not independently proven.",
            "Rows are retained as opaque float32 data; no quaternion, matrix, or inverse-bind semantics are inferred.",
            "The animation and render ASK files remain distinct; three lower-lip XY offsets differ materially.",
            "No values are applied to animation decoding, CPU skinning, or production assets.",
        ],
        "production_assets_modified": False,
    }
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("animation_ask", type=Path)
    parser.add_argument("render_ask", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = build_report(args.animation_ask, args.render_ask, args.output)
    cmp = report["comparison"]
    print(json.dumps({
        "status": report["status"],
        "animation_sha256": report["animation_ask"]["sha256"],
        "render_sha256": report["render_ask"]["sha256"],
        "bone_count": cmp["bone_count"],
        "tail_xy_changed_bone_count": cmp["tail_xy_changed_bone_count"],
        "opaque_rows": cmp["opaque_block"]["animation_rows"],
        "opaque_rows_differing": cmp["opaque_block"]["differing_row_count"],
        "render_rows_near_unit_norm": len(cmp["opaque_block"]["render_rows_near_unit_norm"]),
        "production_skinning_validated": cmp["production_skinning_validated"],
    }, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
