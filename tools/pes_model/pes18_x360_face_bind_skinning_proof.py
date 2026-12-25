#!/usr/bin/env python3
"""Evidence-only Phase402 bind-matrix and weighted rest-pose proof for PES18 X360 FACE 100117."""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import struct
import tempfile
import zlib
from collections import Counter
from pathlib import Path

FACE_MODEL = (131446, "c33bfb9ba6da6796343df14ae53f6cc4b177b7ec06bcea1b10ddd37f322afa29",
              188720, "a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7")
ASK_PINS = {
    "face_anim_skel.ask": ("animation", 1827, "742d55c3c467bfc5c618e071b307e73745435c6277d00561a8027f419d4499ad"),
    "face_render_skel.ask": ("render", 1827, "81db41cc0197328492c9d79a25a44728240da631475158cb9536f5e1b02714c1"),
}
BODY_PINS = ("114e3d397e5c381047888627c0ec1fa643059c2f172753c37ae09215933b3e6e",
             "e9ed0332585e3f150ef7c3282bdb899d1227a89173de6888854374f7ab5cd81a")
ANCHORS = {"sk_chest", "sk_neck", "sk_head", "dsk_clavicle_l", "dsk_clavicle_r", "dsk_neckback", "dsk_scm"}
NAMES = ("skf_head", "skf_jaw", "skf_brow_o_l", "skf_brow_o_r", "skf_brow_i_l", "skf_brow_i_r",
         "skf_nasolabialfold_t_l", "skf_nasolabialfold_t_r", "skf_orbicularisoculi_b_r",
         "skf_orbicularisoculi_b_l", "skf_lip_b_l", "skf_lip_b_r", "skf_lip_b_c", "skf_glabella",
         "skf_eyelid_t_r", "skf_eyelid_t_l", "skf_eyelid_b_r", "skf_eyelid_b_l", "skf_nose",
         "skf_nosewing_l", "skf_nosewing_r", "skf_cheek_l", "skf_cheek_r", "skf_cheek_s_l",
         "skf_cheek_s_r", "skf_lip_t_l", "skf_lip_t_c", "skf_lip_t_r", "skf_lip_s_l", "skf_lip_s_r", "NMdriverB")
PARENTS = {name: 0 for name in NAMES[1:]}
PARENTS.update({"skf_lip_b_l": 1, "skf_lip_b_r": 1, "skf_lip_b_c": 1})
PARENT_NAMES = {0: "skf_head", 1: "skf_jaw"}
SPAN_HIST = {3: 2, 5: 2, 13: 6, 14: 2, 15: 5, 16: 10, 19: 2, 20: 1}
CHANGED = {"skf_lip_b_l", "skf_lip_b_r", "skf_lip_b_c"}
ASK_SIZE, ASK_DATA_END, ASK_NAME_START, ASK_RECORD_START, ASK_STRIDE = 1827, 0x55C, 0x570, 0x30, 28
DATA_END = ASK_DATA_END


class ProofError(ValueError):
    """Pinned source or structural proof failed closed."""


def sha(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def decode_wesys(raw: bytes) -> bytes:
    if len(raw) != FACE_MODEL[0] or sha(raw) != FACE_MODEL[1] or raw[3:8] != b"WESYS":
        raise ProofError("100117 FACE MODEL WESYS source pin mismatch")
    packed, expanded = int.from_bytes(raw[8:12], "big"), int.from_bytes(raw[12:16], "big")
    if packed != len(raw) - 16 or expanded != FACE_MODEL[2]:
        raise ProofError("FACE MODEL WESYS declared lengths differ from pin")
    dec = zlib.decompressobj()
    data = dec.decompress(raw[16:], expanded + 1)
    if dec.unconsumed_tail or len(data) > expanded:
        raise ProofError("FACE MODEL WESYS decompression exceeded bound")
    data += dec.flush()
    if not dec.eof or dec.unused_data or dec.unconsumed_tail or len(data) != expanded or sha(data) != FACE_MODEL[3]:
        raise ProofError("FACE MODEL decoded payload integrity mismatch")
    return data


def inv3(a):
    d = (a[0][0] * (a[1][1]*a[2][2] - a[1][2]*a[2][1])
         - a[0][1] * (a[1][0]*a[2][2] - a[1][2]*a[2][0])
         + a[0][2] * (a[1][0]*a[2][1] - a[1][1]*a[2][0]))
    if not math.isfinite(d) or abs(d) < 1e-10:
        raise ProofError("singular or non-finite affine matrix")
    return [[(a[1][1]*a[2][2]-a[1][2]*a[2][1])/d, (a[0][2]*a[2][1]-a[0][1]*a[2][2])/d, (a[0][1]*a[1][2]-a[0][2]*a[1][1])/d],
            [(a[1][2]*a[2][0]-a[1][0]*a[2][2])/d, (a[0][0]*a[2][2]-a[0][2]*a[2][0])/d, (a[0][2]*a[1][0]-a[0][0]*a[1][2])/d],
            [(a[1][0]*a[2][1]-a[1][1]*a[2][0])/d, (a[0][1]*a[2][0]-a[0][0]*a[2][1])/d, (a[0][0]*a[1][1]-a[0][1]*a[1][0])/d]]


def inv_affine(m):
    if len(m) != 12:
        raise ProofError("expected row-major 3x4 affine matrix")
    r = [m[0:3], m[4:7], m[8:11]]
    ri = inv3(r)
    t = [m[3], m[7], m[11]]
    ti = [-sum(ri[i][j]*t[j] for j in range(3)) for i in range(3)]
    return [ri[0][0], ri[0][1], ri[0][2], ti[0], ri[1][0], ri[1][1], ri[1][2], ti[1], ri[2][0], ri[2][1], ri[2][2], ti[2]]


def mul(a, b):
    out = []
    for r in range(3):
        for c in range(3):
            out.append(sum(a[r*4+k]*b[k*4+c] for k in range(3)))
        out.append(sum(a[r*4+k]*b[k*4+3] for k in range(3)) + a[r*4+3])
    return out


def point(m, p):
    return tuple(sum(m[r*4+k]*p[k] for k in range(3)) + m[r*4+3] for r in range(3))


def parse_ask_bytes(data: bytes, filename: str, *, verify_source: bool = True):
    pin = ASK_PINS.get(filename)
    if pin is None:
        raise ProofError(f"unexpected ASK filename: {filename}")
    if verify_source and (len(data) != pin[1] or sha(data) != pin[2]):
        raise ProofError(f"{filename} source size/SHA-256 mismatch")
    if len(data) != ASK_SIZE:
        raise ProofError("ASK physical size differs from X360 v2 contract")
    h = struct.unpack_from(">12I", data, 0)
    if h[:2] != (2, 31) or h[2:5] != (0, 0, 0) or h[5:7] != (ASK_DATA_END, 0xFFFFFFFF) or h[7:] != (0, 0, 0, 0, 0):
        raise ProofError("ASK v2 header differs from pinned X360 contract")
    names, pos = [], ASK_NAME_START
    for _ in range(31):
        end = data.find(b"\0", pos)
        if end < 0:
            raise ProofError("ASK name table truncated")
        try:
            names.append(data[pos:end].decode("ascii"))
        except UnicodeDecodeError as exc:
            raise ProofError("ASK bone name is not ASCII") from exc
        pos = end + 1
    if tuple(names) != NAMES or pos != len(data):
        raise ProofError("ASK ordered name table differs from Phase399 contract")
    rows, ptrs = [], []
    for ri in range(31):
        off = ASK_RECORD_START + ri * ASK_STRIDE
        ptr, parent, x, y, z, tail0, tail1 = struct.unpack_from(">II3fII", data, off)
        xyz = [float(x), float(y), float(z)]
        if not all(math.isfinite(v) for v in xyz):
            raise ProofError("ASK non-finite XYZ")
        if ri < 30:
            name, bone_index = names[ri+1], ri+1
            if parent != PARENTS[name] or not 0x394 <= ptr < ASK_DATA_END:
                raise ProofError(f"ASK parent or pointer mismatch for {name}")
            ptrs.append(ptr)
            parent_index = parent
        else:
            name, bone_index, parent_index = names[0], 0, -1
            if ptr or parent or xyz != [0.0, 0.0, 0.0]:
                raise ProofError("ASK root record differs from pinned contract")
        rows.append({"index": bone_index, "name": name, "parent_index": parent_index,
                     "parent_name": None if parent_index < 0 else PARENT_NAMES[parent_index],
                     "xyz": xyz, "tail": [tail0, tail1], "pointer": ptr or None})
    if any(a <= b for a, b in zip(ptrs, ptrs[1:])):
        raise ProofError("ASK pointer targets are not strictly descending")
    for i, row in enumerate(rows[:30]):
        end = ASK_DATA_END if i == 0 else ptrs[i-1]
        start = ptrs[i]
        if end <= start:
            raise ProofError("ASK pointer span is empty or reversed")
        span = data[start:end]
        row["span"] = {"start": start, "end": end, "size": len(span), "sha256": sha(span)}
    rows[-1]["span"] = {"start": None, "end": None, "size": 0, "sha256": None}
    hist = dict(Counter(row["span"]["size"] for row in rows[:30]))
    if hist != SPAN_HIST:
        raise ProofError("ASK pointer span histogram differs from Phase401 evidence")
    return {"variant": pin[0], "sha256": sha(data), "bones": rows}


def parse_ask(path: Path):
    return parse_ask_bytes(path.read_bytes(), path.name, verify_source=True)


def compare_anchors(matrices, body):
    shared = set(matrices) & set(body)
    if shared != ANCHORS:
        raise ProofError(f"expected exact seven body.skl anchors, found {sorted(shared)}")
    errors = []
    for name in sorted(ANCHORS):
        m = matrices[name]
        expected = inv_affine(body[name])
        err = max(abs(x-y) for x, y in zip(m, expected))
        errors.append({"bone": name, "max_abs_matrix_error": err, "within_1e-4": err <= 1e-4})
    maximum = max(row["max_abs_matrix_error"] for row in errors)
    if maximum > 1e-4:
        raise ProofError("FACE Section-0 matrices do not match inverse body.skl anchors")
    return {"compared_bones": len(errors), "within_1e-4": sum(x["within_1e-4"] for x in errors),
            "max_abs_matrix_error": maximum, "per_bone": errors}


def read_body_audit(path):
    d = json.loads(path.read_text(encoding="utf-8"))
    if (d.get("source_sha256"), d.get("decoded_sha256")) != BODY_PINS:
        raise ProofError("body.skl audit provenance differs from original DT32 source pin")
    rows = d.get("records")
    if not isinstance(rows, list):
        raise ProofError("body.skl audit lacks parsed record list")
    out = {}
    for row in rows:
        values = row.get("raw_float_payload_12")
        if isinstance(row.get("name"), str) and isinstance(values, list) and len(values) == 12:
            if not all(isinstance(x, (int, float)) and math.isfinite(x) for x in values):
                raise ProofError("body.skl matrix has non-finite values")
            out[row["name"]] = [float(x) for x in values]
    return out


def audit(face_path, anim_path, render_path, body_path):
    payload = decode_wesys(face_path.read_bytes())
    # Reuse the checked MODEL v19 geometry/skin reader already in this repository.
    try:
        from .pes2018_model_structarray_probe import inspect as inspect_model
    except ImportError:
        from pes2018_model_structarray_probe import inspect as inspect_model
    with tempfile.TemporaryDirectory() as td:
        model_path = Path(td) / "face_high_x360.model"
        model_path.write_bytes(payload)
        m = inspect_model(model_path, include_buffers=True)
    if (m["model_version"], m["bone_name_count"], m["geometry_count"], m["mesh_count"],
            sum(g["vertex_count"] for g in m["geometries"])) != (19, 38, 4, 4, 2178):
        raise ProofError("100117 FACE MODEL geometry/skin census differs from source pin")
    matrices = {x["bone_name"]: x["raw_float32_values"] for x in m["bone_matrices_in_file_order"]}
    if len(matrices) != 38 or any(not isinstance(v, list) or len(v) != 12 for v in matrices.values()):
        raise ProofError("FACE MODEL Section-0 type-7 matrix table is incomplete")
    body = read_body_audit(body_path)
    anchor = compare_anchors(matrices, body)
    globals_ = {name: inv_affine(values) for name, values in matrices.items()}
    anim, render = parse_ask(anim_path), parse_ask(render_path)
    if [x["name"] for x in anim["bones"]] != [x["name"] for x in render["bones"]] or [x["parent_index"] for x in anim["bones"]] != [x["parent_index"] for x in render["bones"]]:
        raise ProofError("animation/render ASK bone order or parent graph differs")

    def position_crosswalk(ask):
        rows = []
        for b in ask["bones"]:
            if b["name"] == "skf_head" or b["name"] not in globals_:
                continue
            parent = "sk_head" if b["parent_name"] == "skf_head" else b["parent_name"]
            if parent not in globals_:
                continue
            local = mul(inv_affine(globals_[parent]), globals_[b["name"]])
            target = [local[3], local[7], local[11]]
            rows.append({"bone": b["name"], "error": math.dist(b["xyz"], target)})
        if len(rows) != 29:
            raise ProofError("expected 29 exact ASK-to-FACE local-position comparisons")
        return {"compared_bones": len(rows), "mean_position_error": sum(x["error"] for x in rows)/len(rows),
                "max_position_error": max(x["error"] for x in rows), "per_bone": rows}

    ap, rp = position_crosswalk(anim), position_crosswalk(render)
    ab, rb = {x["name"]: x for x in anim["bones"]}, {x["name"]: x for x in render["bones"]}
    changed = [{"bone": n, "delta_length": math.dist(ab[n]["xyz"], rb[n]["xyz"])} for n in NAMES if ab[n]["xyz"] != rb[n]["xyz"]]
    equal_spans = sum(ab[n]["span"]["sha256"] == rb[n]["span"]["sha256"] for n in NAMES[1:])
    if {x["bone"] for x in changed} != CHANGED or len(changed) != 3 or equal_spans != 1:
        raise ProofError("animation/render lower-lip or pointer-span regression differs from Phase401")

    # Bind-pose identity and weighted source-vertex preservation for every original mesh.
    identity = [1.,0.,0.,0.,0.,1.,0.,0.,0.,0.,1.,0.]
    matrix_error = max(max(abs(a-b) for a,b in zip(mul(globals_[n], matrices[n]), identity)) for n in matrices)
    if matrix_error > 1e-6:
        raise ProofError("FACE global references do not invert Section-0 matrices")
    mesh_rows, all_errors, total = [], [], 0
    geometry_refs = [mesh["geometry_index"] for mesh in m["meshes"]]
    if sorted(geometry_refs) != list(range(len(m["geometries"]))) or len(set(geometry_refs)) != len(geometry_refs):
        raise ProofError("mesh-to-geometry references are not a one-to-one source census")
    for mesh_index, mesh in enumerate(m["meshes"]):
        g = m["geometries"][mesh["geometry_index"]]
        palette = mesh["bone_group_names"]
        errs = []
        for p, weights, ids in zip(g["_positions"], g["_weights"], g["_boneids"]):
            if len(weights) != 4 or len(ids) != 4 or any(not math.isfinite(w) or w < 0 for w in weights) or abs(sum(weights) - 1.0) > 1e-4:
                raise ProofError("source mesh weight row failed the four-lane / normalized-weight contract")
            out = [0.,0.,0.]
            for weight, local_id in zip(weights, ids):
                if weight <= 0:
                    continue
                if local_id >= len(palette):
                    raise ProofError("active vertex local bone index exceeds mesh palette")
                bone = palette[local_id]
                transformed = point(mul(globals_[bone], matrices[bone]), p)
                for axis in range(3):
                    out[axis] += weight * transformed[axis]
            err = math.dist(out, p)
            errs.append(err)
            all_errors.append(err)
        total += len(errs)
        mesh_rows.append({"mesh_index": mesh_index, "geometry_index": mesh["geometry_index"],
                          "vertices": len(errs), "bone_group_size": len(palette),
                          "max_vertex_drift": max(errs, default=0.)})
    if total != 2178:
        raise ProofError("weighted rest-pose proof did not consume all 2,178 original vertices")
    return {
        "format": "keeyx-pes18-x360-face-bind-skinning-proof-v1",
        "status": "MODEL_BIND_MATRIX_AND_WEIGHTED_REST_POSE_CROSSCHECK_PASS_ASK_ROTATION_SEMANTICS_OPEN",
        "sources": {"face_model_wrapper_sha256": sha(face_path.read_bytes()),
                    "face_model_decoded_sha256": sha(payload), "body_skl_source_sha256": BODY_PINS[0],
                    "face_animation_ask_sha256": anim["sha256"], "face_render_ask_sha256": render["sha256"]},
        "face_model": {"version": 19, "bones": 38, "geometry_count": 4, "mesh_count": 4, "vertex_count": total,
                       "matrix_format": "Section 0 type 7; 12 big-endian float32 values; row-major 3x4 affine matrix",
                       "matrix_semantics": "inverse reference/bind transform, cross-checked against same-name body.skl values on seven shared anchors"},
        "body_skl_anchor_crosscheck": anchor,
        "ask": {"format": "PES2018 X360 big-endian v2; 0x30 header; 31 x 28-byte records", "bone_count": 31,
                "exact_face_palette_name_matches": 29, "ask_only_names": ["skf_head", "NMdriverB"],
                "animation_position_crosscheck": ap, "render_position_crosscheck": rp,
                "different_xyz_records": changed, "pointer_spans_identical_between_variants": equal_spans,
                "pointer_span_count": 30, "pointer_span_semantics": "opaque bounded byte ranges; encoding not decoded"},
        "cpu_bind_pose_skinning": {"mesh_count": len(mesh_rows), "geometry_count": len(m["geometries"]), "vertex_count": total,
                                   "max_skin_matrix_identity_error": matrix_error,
                                   "max_vertex_drift": max(all_errors), "mean_vertex_drift": sum(all_errors)/len(all_errors),
                                   "per_mesh": mesh_rows,
                                   "interpretation": "algebraic weighted rest-pose consistency; not animation or engine validation"},
        "gates": {"face_model_v19_structure": True, "section0_matrix_format_confirmed": True,
                  "section0_inverse_reference_semantics_crosschecked_to_body_skl": True,
                  "all_original_mesh_weights_and_local_palette_indices_valid": True,
                  "weighted_bind_pose_vertex_rest_consistency": True,
                  "ask_pointer_span_rotation_encoding_decoded": False, "ask_full_3d_bind_transforms_proven": False,
                  "animation_quaternion_basis_and_timebase_proven": False,
                  "actual_animation_driven_face_deformation_validated": False, "production_glb_or_apk_approved": False},
        "limits": ["The CPU bind-pose check inverts the same Section-0 matrices it uses as inverse references; seven body.skl anchors independently support this interpretation.",
                   "skf_head to sk_head remains a candidate root anchor; it is not an exact name match.",
                   "ASK pointer spans remain opaque and are not called rotations, quaternions, matrices, or inverse binds.",
                   "No GANI quaternion axis/sign convention, vector scale, timebase, or animation-driven deformation is approved.",
                   "No production GLB, APK, roster, registry, or save data is modified."],
    }


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--face-model", type=Path, required=True)
    p.add_argument("--face-anim-ask", type=Path, required=True)
    p.add_argument("--face-render-ask", type=Path, required=True)
    p.add_argument("--body-skl-audit", type=Path, required=True)
    p.add_argument("--output", type=Path, required=True)
    a = p.parse_args()
    try:
        result = audit(a.face_model, a.face_anim_ask, a.face_render_ask, a.body_skl_audit)
        code = 0
    except Exception as exc:
        result = {"format": "keeyx-pes18-x360-face-bind-skinning-proof-v1", "status": "rejected",
                  "error": f"{type(exc).__name__}: {exc}"}
        code = 2
    a.output.parent.mkdir(parents=True, exist_ok=True)
    a.output.write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({"status": result.get("status"),
                      "body_anchor_max_error": result.get("body_skl_anchor_crosscheck", {}).get("max_abs_matrix_error"),
                      "ask_animation_max_position_error": result.get("ask", {}).get("animation_position_crosscheck", {}).get("max_position_error"),
                      "ask_render_max_position_error": result.get("ask", {}).get("render_position_crosscheck", {}).get("max_position_error"),
                      "cpu_bind_pose_max_vertex_drift": result.get("cpu_bind_pose_skinning", {}).get("max_vertex_drift"),
                      "vertex_count": result.get("cpu_bind_pose_skinning", {}).get("vertex_count"),
                      "gates": result.get("gates"), "error": result.get("error")}, indent=2))
    return code


if __name__ == "__main__":
    raise SystemExit(main())
