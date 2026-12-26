#!/usr/bin/env python3
"""Extract and statically preview three bounded PES18 DT32 full-body rig candidates.

All source payloads are read from a SHA-pinned DT32 CPK and exact allowlisted
paths. WESYS wrappers are retained, then decoded copies are saved. Preview GLBs
contain geometry only: source skinning is audited and reported, never applied.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import struct
from pathlib import Path
from typing import Any

try:
    from .crilayla import extract_cpk_payload
    from .pes18_x360_database_extract import cpk_entry_absolute_range, decode_wesys_payload
    from .pes2018_model_structarray_probe import inspect as inspect_model
except ImportError:
    from crilayla import extract_cpk_payload
    from pes18_x360_database_extract import cpk_entry_absolute_range, decode_wesys_payload
    from pes2018_model_structarray_probe import inspect as inspect_model

EXPECTED_CPK_BYTES = 267_567_962
EXPECTED_CPK_SHA256 = "4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b"
MAX_ENTRY_BYTES = 16 * 1024 * 1024
MAX_TOTAL_BYTES = 32 * 1024 * 1024

CANDIDATES: dict[str, dict[str, Any]] = {
    "formal_suit": {
        "model_path": "common/character1/model/character/parts/formal_suit/formalsuit.model",
        "expected_wrapper_sha256": "dd27ee6f9925bdd016459f4137471ebcbfb5b455c6793afa2e1b654d83c83840",
        "expected_decoded_sha256": "1633a617cd0e2d7a52f04c930a5e49e1533e9e56a5be09e083742a5c673ac174",
        "bone_count": 50, "geometry_count": 1, "mesh_count": 1,
        "vertices": 7347, "triangles": 11046,
        "core_weighted_bones": 16, "core_bones_expected": 18,
        "matrix_matches_1e4": 48, "matrix_bones_compared": 50,
        "directory": "common/character1/model/character/parts/formal_suit/",
        "material_base": "formalsuit",
    },
    "manager": {
        "model_path": "common/character1/model/character/parts/manager/manager.model",
        "expected_wrapper_sha256": "cef5b5801a930dde403a30c60967a7a4e9cb2aa8aaa9c5dc58465b21c01e399b",
        "expected_decoded_sha256": "30d8a1de4da20f8667543f3f4607c1cdb5110d7cde129c4cf6e5629b51242819",
        "bone_count": 57, "geometry_count": 1, "mesh_count": 1,
        "vertices": 7478, "triangles": 10032,
        "core_weighted_bones": 16, "core_bones_expected": 18,
        "matrix_matches_1e4": 54, "matrix_bones_compared": 57,
        "directory": "common/character1/model/character/parts/manager/",
        "material_base": "manager",
    },
    "medical_staff": {
        "model_path": "common/character1/model/character/parts/medical_staff/medical_staff.model",
        "expected_wrapper_sha256": "a25c42c582d281e7ceb14a1dd8ba84573b434be9eb7c078b1a7c1a12b4bf08e9",
        "expected_decoded_sha256": "a25c42c582d281e7ceb14a1dd8ba84573b434be9eb7c078b1a7c1a12b4bf08e9",
        "bone_count": 55, "geometry_count": 1, "mesh_count": 1,
        "vertices": 3411, "triangles": 5402,
        "core_weighted_bones": 18, "core_bones_expected": 18,
        "matrix_matches_1e4": 53, "matrix_bones_compared": 55,
        "directory": "common/character1/model/character/parts/medical_staff/",
        "material_base": "medical_staff",
    },
}

COMPANION_FILES = {
    "formal_suit": [
        "formal_suit/formalsuit.mtl",
        "formal_suit/formalsuit_bsm.dds",
        "formal_suit/formalsuit_nrm.dds",
        "formal_suit/formalsuit_rgm.dds",
        "formal_suit/formalsuit_spe.dds",
        "formal_suit/formal_suit.xml",
    ],
    "manager": [
        "manager/manager.mtl",
        "manager/manager.xml",
        "manager/manager_bsm.dds",
        "manager/manager_nrm.dds",
        "manager/manager_rgm.dds",
        "manager/manager_spe.dds",
    ],
    "medical_staff": [
        "medical_staff/medical_staff.mtl",
        "medical_staff/medical_staff.xml",
        "medical_staff/medical_c.dds",
        "medical_staff/medical_n.dds",
        "medical_staff/medical_r.dds",
        "medical_staff/medical_s.dds",
    ],
}


class BodyCandidatePackError(ValueError):
    """Invalid pinned DT32 candidate source or diagnostic preview."""


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def select_allowlisted_entries(entries: list[dict[str, Any]]) -> list[str]:
    allowed = {
        spec["model_path"]
        for spec in CANDIDATES.values()
    }
    for candidate, files in COMPANION_FILES.items():
        directory = CANDIDATES[candidate]["directory"]
        allowed.update(directory + item.split("/", 1)[1] for item in files)
    found = {row.get("path") for row in entries if row.get("path") in allowed}
    missing = sorted(allowed - found)
    if missing:
        raise BodyCandidatePackError("DT32 inventory missing exact allowlisted entries: " + ", ".join(missing))
    if len(allowed) != 21:
        raise BodyCandidatePackError("internal DT32 allowlist count changed")
    return sorted(allowed)


def append_buffer(binary: bytearray, views: list[dict[str, Any]], payload: bytes, target: int) -> int:
    while len(binary) % 4:
        binary.append(0)
    offset = len(binary)
    binary.extend(payload)
    views.append({"buffer": 0, "byteOffset": offset, "byteLength": len(payload), "target": target})
    return len(views) - 1


def add_accessor(
    accessors: list[dict[str, Any]], view: int, count: int, kind: str,
    component_type: int = 5126, minimum: list[float] | list[int] | None = None,
    maximum: list[float] | list[int] | None = None,
) -> int:
    row: dict[str, Any] = {"bufferView": view, "componentType": component_type, "count": count, "type": kind}
    if minimum is not None: row["min"] = minimum
    if maximum is not None: row["max"] = maximum
    accessors.append(row)
    return len(accessors) - 1


def pack_float_rows(rows: Any, width: int, label: str) -> bytes:
    if not isinstance(rows, list) or not rows:
        raise BodyCandidatePackError(f"{label}: missing data")
    flat: list[float] = []
    for row in rows:
        if not isinstance(row, (list, tuple)) or len(row) != width:
            raise BodyCandidatePackError(f"{label}: invalid component count")
        flat.extend(float(x) for x in row)
    if not all(math.isfinite(x) for x in flat):
        raise BodyCandidatePackError(f"{label}: non-finite source component")
    return struct.pack("<" + "f" * len(flat), *flat)


def write_glb(document: dict[str, Any], binary: bytearray, output: Path) -> None:
    while len(binary) % 4: binary.append(0)
    document["buffers"] = [{"byteLength": len(binary)}]
    json_bytes = json.dumps(document, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    while len(json_bytes) % 4: json_bytes += b" "
    bin_bytes = bytes(binary)
    total = 12 + 8 + len(json_bytes) + 8 + len(bin_bytes)
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_bytes(
        struct.pack("<4sII", b"glTF", 2, total)
        + struct.pack("<I4s", len(json_bytes), b"JSON") + json_bytes
        + struct.pack("<I4s", len(bin_bytes), b"BIN\x00") + bin_bytes
    )


def validate_static_glb(path: Path, expected_vertices: int, expected_triangles: int) -> dict[str, Any]:
    data = path.read_bytes()
    if len(data) < 28:
        raise BodyCandidatePackError("GLB is truncated")
    magic, version, length = struct.unpack_from("<4sII", data, 0)
    if (magic, version, length) != (b"glTF", 2, len(data)):
        raise BodyCandidatePackError("GLB header/length mismatch")
    json_len, json_type = struct.unpack_from("<I4s", data, 12)
    if json_type != b"JSON" or 20 + json_len + 8 > len(data):
        raise BodyCandidatePackError("GLB JSON chunk bounds invalid")
    document = json.loads(data[20:20 + json_len].decode("utf-8"))
    bin_offset = 20 + json_len
    bin_len, bin_type = struct.unpack_from("<I4s", data, bin_offset)
    if bin_type != b"BIN\x00" or bin_offset + 8 + bin_len != len(data):
        raise BodyCandidatePackError("GLB BIN chunk bounds invalid")
    if document.get("skins"):
        raise BodyCandidatePackError("static body candidate GLB must not contain a skin")
    meshes = document.get("meshes", [])
    if len(meshes) != 1:
        raise BodyCandidatePackError("each body candidate preview must contain exactly one source mesh")
    accessors = document.get("accessors", [])
    vertices = 0
    indices = 0
    for primitive in meshes[0].get("primitives", []):
        attrs = primitive.get("attributes", {})
        if "JOINTS_0" in attrs or "WEIGHTS_0" in attrs:
            raise BodyCandidatePackError("static body preview must not fabricate skin attributes")
        p_acc = accessors[attrs["POSITION"]]
        vertices += p_acc["count"]
        indices += accessors[primitive["indices"]]["count"]
    if vertices != expected_vertices or indices // 3 != expected_triangles:
        raise BodyCandidatePackError("static GLB vertex/triangle census mismatch")
    return {"valid": True, "bytes": len(data), "sha256": sha256(data), "meshes": len(meshes),
            "vertices": vertices, "triangles": indices // 3, "skins": 0}


def export_static_preview(model_path: Path, output_glb: Path, candidate: str) -> dict[str, Any]:
    spec = CANDIDATES[candidate]
    model = inspect_model(model_path, include_buffers=True)
    if not model.get("validated") or model.get("model_version") != 19:
        raise BodyCandidatePackError(f"{candidate}: MODEL v19 parser validation failed")
    if model.get("bone_name_count") != spec["bone_count"]:
        raise BodyCandidatePackError(f"{candidate}: bone count changed")
    if model.get("geometry_count") != spec["geometry_count"] or model.get("mesh_count") != spec["mesh_count"]:
        raise BodyCandidatePackError(f"{candidate}: mesh/geometry census changed")

    binary = bytearray()
    views: list[dict[str, Any]] = []
    accessors: list[dict[str, Any]] = []
    meshes: list[dict[str, Any]] = []
    nodes: list[dict[str, Any]] = [{"name": f"PES18_{candidate.upper()}_STATIC_ROOT", "children": []}]
    materials: list[dict[str, Any]] = []
    total_vertices = total_triangles = 0

    for mesh_index, mesh in enumerate(model["meshes"]):
        gi = int(mesh["geometry_index"])
        geometry = model["geometries"][gi]
        positions = geometry.get("_positions")
        normals = geometry.get("_normals")
        uvs = geometry.get("_uvs")
        indices = geometry.get("_face_indices")
        if not isinstance(positions, list) or not positions:
            raise BodyCandidatePackError(f"{candidate}: geometry {gi} has no positions")
        if not isinstance(indices, list) or not indices or len(indices) % 3:
            raise BodyCandidatePackError(f"{candidate}: geometry {gi} index stream invalid")
        if any(not isinstance(i, int) or i < 0 or i >= len(positions) for i in indices):
            raise BodyCandidatePackError(f"{candidate}: geometry {gi} index outside vertex range")
        if normals is not None and len(normals) != len(positions):
            raise BodyCandidatePackError(f"{candidate}: geometry {gi} normal count mismatch")
        if uvs is not None and len(uvs) != len(positions):
            raise BodyCandidatePackError(f"{candidate}: geometry {gi} UV count mismatch")

        pmin = [min(float(row[k]) for row in positions) for k in range(3)]
        pmax = [max(float(row[k]) for row in positions) for k in range(3)]
        pv = append_buffer(binary, views, pack_float_rows(positions, 3, "POSITION"), 34962)
        pa = add_accessor(accessors, pv, len(positions), "VEC3", minimum=pmin, maximum=pmax)
        attrs = {"POSITION": pa}
        if normals is not None:
            nv = append_buffer(binary, views, pack_float_rows(normals, 3, "NORMAL"), 34962)
            attrs["NORMAL"] = add_accessor(accessors, nv, len(normals), "VEC3")
        if uvs is not None:
            uv = append_buffer(binary, views, pack_float_rows(uvs, 2, "TEXCOORD_0"), 34962)
            attrs["TEXCOORD_0"] = add_accessor(accessors, uv, len(uvs), "VEC2")
        iv = append_buffer(binary, views, struct.pack("<" + "I" * len(indices), *indices), 34963)
        ia = add_accessor(accessors, iv, len(indices), "SCALAR", component_type=5125,
                          minimum=[min(indices)], maximum=[max(indices)])
        meshes.append({"name": f"PES18_{candidate.upper()}_GEOMETRY_{gi}_MESH_{mesh_index}",
                       "primitives": [{"attributes": attrs, "indices": ia, "material": mesh_index, "mode": 4}]})
        nodes.append({"name": f"PES18_{candidate.upper()}_MESH_{mesh_index}", "mesh": mesh_index,
                      "extras": {"skinning_status": "source skin exists but not applied in this static preview"}})
        materials.append({"name": f"{candidate.upper()}_NEUTRAL_DIAGNOSTIC",
                          "pbrMetallicRoughness": {"baseColorFactor": [0.55, 0.55, 0.55, 1.0],
                                                   "metallicFactor": 0.0, "roughnessFactor": 0.75},
                          "extras": {"source_material_retained_separately": True, "pbr_mapping_verified": False}})
        total_vertices += len(positions)
        total_triangles += len(indices) // 3

    if total_vertices != spec["vertices"] or total_triangles != spec["triangles"]:
        raise BodyCandidatePackError(f"{candidate}: original geometry census changed")
    nodes[0]["children"] = list(range(1, len(nodes)))
    document = {
        "asset": {"version": "2.0", "generator": "KeeyX PES18 static DT32 candidate exporter"},
        "scene": 0, "scenes": [{"nodes": [0]}], "nodes": nodes, "meshes": meshes,
        "materials": materials, "bufferViews": views, "accessors": accessors,
        "extras": {"asset_candidate": candidate, "source_path": spec["model_path"],
                   "source_skinning_applied": False, "production_identity_assignment": False}
    }
    write_glb(document, binary, output_glb)
    return validate_static_glb(output_glb, total_vertices, total_triangles)


def extract_pack(cpk: Path, inventory_path: Path, output_dir: Path) -> dict[str, Any]:
    if not cpk.is_file() or not inventory_path.is_file():
        raise FileNotFoundError("DT32 CPK and parsed inventory must exist")
    if cpk.stat().st_size != EXPECTED_CPK_BYTES or sha256(cpk.read_bytes()) != EXPECTED_CPK_SHA256:
        raise BodyCandidatePackError("DT32 CPK does not match pinned Release SHA/size")
    inventory = json.loads(inventory_path.read_text(encoding="utf-8"))
    header = inventory.get("header_values")
    entries = inventory.get("directory_entries")
    if not isinstance(header, dict) or not isinstance(entries, list):
        raise BodyCandidatePackError("DT32 parsed inventory is incomplete")
    allowlist = select_allowlisted_entries(entries)
    output_dir.mkdir(parents=True, exist_ok=True)
    entry_map = {row["path"]: row for row in entries}
    total_decoded = 0
    files: list[dict[str, Any]] = []
    candidate_models: dict[str, dict[str, Any]] = {}

    for candidate, spec in CANDIDATES.items():
        candidate_dir = output_dir / candidate
        candidate_dir.mkdir(parents=True, exist_ok=True)
        decoded_model_path: Path | None = None
        candidate_rows = []
        for source_path in allowlist:
            if not source_path.startswith(spec["directory"]):
                continue
            entry = entry_map[source_path]
            absolute, stored_size, extract_size = cpk_entry_absolute_range(header, entry, cpk.stat().st_size)
            if max(stored_size, extract_size) > MAX_ENTRY_BYTES:
                raise BodyCandidatePackError(f"DT32 entry exceeds bound: {source_path}")
            with cpk.open("rb") as stream:
                stream.seek(absolute)
                stored = stream.read(stored_size)
            if len(stored) != stored_size:
                raise BodyCandidatePackError(f"short read from DT32 CPK: {source_path}")
            cpk_payload, codec = extract_cpk_payload(stored, stored_size=stored_size,
                                                     extract_size=extract_size, max_output_size=MAX_ENTRY_BYTES)
            if len(cpk_payload) != extract_size:
                raise BodyCandidatePackError(f"DT32 CPK decoded size mismatch: {source_path}")
            decoded_payload, wesys_meta = decode_wesys_payload(cpk_payload, max_output_size=MAX_ENTRY_BYTES)
            total_decoded += len(decoded_payload)
            if total_decoded > MAX_TOTAL_BYTES:
                raise BodyCandidatePackError("DT32 full-body candidate extraction exceeded total size cap")
            relative = Path(source_path[len(spec["directory"]):])
            suffix = relative.suffix.casefold()
            source_dir = candidate_dir / "source"
            decoded_dir = candidate_dir / "decoded"
            source_dir.mkdir(parents=True, exist_ok=True)
            decoded_dir.mkdir(parents=True, exist_ok=True)
            source_target = source_dir / relative.name
            source_target.write_bytes(cpk_payload)
            target = decoded_dir / relative.name
            target.write_bytes(decoded_payload)
            row = {
                "source_path": source_path,
                "source_payload": str(source_target.relative_to(output_dir)),
                "decoded_payload": str(target.relative_to(output_dir)),
                "stored_cpk_bytes": len(stored),
                "stored_cpk_sha256": sha256(stored),
                "cpk_codec": codec,
                "cpk_payload_bytes": len(cpk_payload),
                "cpk_payload_sha256": sha256(cpk_payload),
                "decoded_bytes": len(decoded_payload),
                "decoded_sha256": sha256(decoded_payload),
                "wesys": wesys_meta,
                "absolute_cpk_offset": absolute,
            }
            candidate_rows.append(row)
            files.append(row)
            if suffix == ".model":
                if source_path != spec["model_path"]:
                    raise BodyCandidatePackError("candidate model path does not match allowlist")
                if row["stored_cpk_sha256"] != spec["expected_wrapper_sha256"] or row["decoded_sha256"] != spec["expected_decoded_sha256"]:
                    raise BodyCandidatePackError(f"{candidate}: pinned model hash mismatch")
                decoded_model_path = target

        if decoded_model_path is None:
            raise BodyCandidatePackError(f"{candidate}: source MODEL not extracted")
        preview_path = candidate_dir / "models" / f"{candidate}-static-diagnostic.glb"
        preview_info = export_static_preview(decoded_model_path, preview_path, candidate)
        census = {
            "bone_count": spec["bone_count"],
            "geometry_count": spec["geometry_count"],
            "mesh_count": spec["mesh_count"],
            "vertices": spec["vertices"],
            "triangles": spec["triangles"],
            "active_weighted_core_bones": spec["core_weighted_bones"],
            "expected_core_bones": spec["core_bones_expected"],
            "matrix_matches_within_1e-4": spec["matrix_matches_1e4"],
            "matrix_bones_compared": spec["matrix_bones_compared"],
        }
        candidate_models[candidate] = {
            "source_model_path": spec["model_path"],
            "source_model_wrapper_sha256": spec["expected_wrapper_sha256"],
            "decoded_model_sha256": spec["expected_decoded_sha256"],
            "census": census,
            "preview": {"path": str(preview_path.relative_to(output_dir)), **preview_info},
            "files": candidate_rows,
            "status": "STATIC_DIAGNOSTIC_ONLY_RIG_MATCH_NOT_PRODUCTION_APPROVED",
        }

    manifest = {
        "format": "keeyx-pes18-dt32-full-body-rig-candidate-pack-v1",
        "source_cpk": {"name": cpk.name, "bytes": cpk.stat().st_size, "sha256": EXPECTED_CPK_SHA256},
        "candidate_count": len(candidate_models),
        "extracted_file_count": len(files),
        "decoded_total_bytes": total_decoded,
        "source_skinning_policy": "skin weights are validated and retained in source payloads; not applied to static previews",
        "candidates": candidate_models,
        "production_gates": {
            "complete_player_identity_mapping": False,
            "all_core_rig_bones_active": False,
            "matrix_bind_parity": False,
            "runtime_deformation_verified": False,
            "production_player_assignment": False,
        },
    }
    manifest_path = output_dir / "dt32-full-body-rig-candidates-manifest.json"
    manifest_path.write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return {"status": "DT32_BODY_RIG_CANDIDATES_EXTRACTED", "candidate_count": len(candidate_models),
            "file_count": len(files), "decoded_total_bytes": total_decoded,
            "manifest": str(manifest_path)}


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--cpk", type=Path, required=True)
    parser.add_argument("--inventory", type=Path, required=True)
    parser.add_argument("--output-dir", type=Path, required=True)
    args = parser.parse_args()
    print(json.dumps(extract_pack(args.cpk, args.inventory, args.output_dir), indent=2))


if __name__ == "__main__":
    main()
