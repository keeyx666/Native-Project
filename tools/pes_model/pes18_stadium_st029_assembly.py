#!/usr/bin/env python3
"""Assemble the core static PES2018 stNNN stadium MODEL components into a diagnostic GLB.

This is a structural/geometry preview only. It deliberately does not replace the
native match scene or claim material, texture, lighting, animation, or runtime parity.
"""
from __future__ import annotations

import argparse
import json
import re
from pathlib import Path
from typing import Any

try:
    from pes2018_model_structarray_probe import inspect as inspect_model
    from pes18_stadium_static_glb_export import build_glb_document, write_glb, validate_glb
except ImportError:
    from tools.pes_model.pes2018_model_structarray_probe import inspect as inspect_model
    from tools.pes_model.pes18_stadium_static_glb_export import build_glb_document, write_glb, validate_glb

CORE_MODEL = re.compile(r"^st_(back|center|front|left|right)[1-3]\\.model$", re.IGNORECASE)


def combine_static_models(sources: list[tuple[str, dict[str, Any]]]) -> dict[str, Any]:
    """Merge geometry records while preserving each source mesh's original indices."""
    if not sources:
        raise ValueError("no stadium source models were supplied")
    geometries: list[dict[str, Any]] = []
    meshes: list[dict[str, Any]] = []
    source_paths: list[str] = []
    for source_path, model in sources:
        if model.get("validated") is not True or model.get("model_version") != 19:
            raise ValueError(f"{source_path}: MODEL v19 structural validation is required")
        if int(model.get("bone_name_count", 0)) != 0 or int(model.get("bone_matrix_count", 0)) != 0:
            raise ValueError(f"{source_path}: skinned model is not eligible for static stadium assembly")
        source_geometries = model.get("geometries")
        source_meshes = model.get("meshes")
        if not isinstance(source_geometries, list) or not source_geometries:
            raise ValueError(f"{source_path}: no geometry records")
        if not isinstance(source_meshes, list) or not source_meshes:
            raise ValueError(f"{source_path}: no mesh records")
        offset = len(geometries)
        for index, geometry in enumerate(source_geometries):
            row = dict(geometry)
            row["source_model"] = source_path
            row["source_geometry_index"] = index
            geometries.append(row)
        for index, mesh in enumerate(source_meshes):
            row = dict(mesh)
            geometry_index = row.get("geometry_index")
            if not isinstance(geometry_index, int) or not 0 <= geometry_index < len(source_geometries):
                raise ValueError(f"{source_path}: mesh {index} references invalid geometry")
            row["geometry_index"] = offset + geometry_index
            row["source_model"] = source_path
            row["source_mesh_index"] = index
            meshes.append(row)
        source_paths.append(source_path)
    return {
        "validated": True,
        "model_version": 19,
        "bone_name_count": 0,
        "bone_matrix_count": 0,
        "geometries": geometries,
        "meshes": meshes,
        "source_models": source_paths,
    }


def export_stadium_assembly(
    source_root: Path,
    stadium_id: str,
    output_path: Path,
    report_path: Path,
    *,
    max_total_source_bytes: int = 128 * 1024 * 1024,
) -> dict[str, Any]:
    if not re.fullmatch(r"st[0-9]{3}", stadium_id):
        raise ValueError("stadium ID must use the PES stNNN format")
    model_dir = source_root / "common/bg/model/bg/stadium" / stadium_id / "model"
    if not model_dir.is_dir():
        raise ValueError(f"source model directory not found: {model_dir}")
    files = [p for p in sorted(model_dir.glob("*.model")) if CORE_MODEL.fullmatch(p.name)]
    if not files:
        raise ValueError(f"no core st_* MODEL components found for {stadium_id}")
    total_bytes = sum(p.stat().st_size for p in files)
    if total_bytes > max_total_source_bytes:
        raise ValueError("stadium source models exceed total byte budget")

    parsed_sources: list[tuple[str, dict[str, Any]]] = []
    source_summaries = []
    for path in files:
        size = path.stat().st_size
        if size > 64 * 1024 * 1024:
            raise ValueError(f"{path.name} exceeds per-model byte cap")
        try:
            parsed = inspect_model(path, include_buffers=True)
        except Exception as exc:
            raise ValueError(f"{path.name}: MODEL structural validation failed: {exc}") from exc
        if parsed.get("bone_name_count", 0) or parsed.get("bone_matrix_count", 0):
            raise ValueError(f"{path.name}: static exporter refuses skinning/bones")
        rel = path.relative_to(source_root).as_posix()
        parsed_sources.append((rel, parsed))
        source_summaries.append({
            "path": rel,
            "bytes": size,
            "geometry_count": len(parsed["geometries"]),
            "mesh_count": len(parsed["meshes"]),
            "vertex_count": sum(int(g["vertex_count"]) for g in parsed["geometries"]),
            "triangle_count": sum(int(g["face_vertex_count"]) // 3 for g in parsed["geometries"]),
            "model_version": parsed["model_version"],
            "bone_count": parsed["bone_name_count"],
        })

    combined = combine_static_models(parsed_sources)
    source_label = f"common/bg/model/bg/stadium/{stadium_id}/static-stadium-assembly"
    document, binary, report = build_glb_document(combined, source_label)
    document["extras"]["stadium_id"] = stadium_id
    document["extras"]["source_models"] = [path for path, _ in parsed_sources]
    write_glb(document, binary, output_path)
    validation = validate_glb(output_path)
    result = {
        "format": "keeyx-pes18-static-stadium-assembly-diagnostic-v1",
        "status": "exported_diagnostic_only",
        "stadium_id": stadium_id,
        "source_model_count": len(parsed_sources),
        "source_models": source_summaries,
        "source_bytes": total_bytes,
        "geometry_count": report["geometry_count"],
        "mesh_count": report["mesh_count"],
        "vertex_count": report["vertex_count"],
        "triangle_count": report["triangle_count"],
        "bounds_min": report["bounds_min"],
        "bounds_max": report["bounds_max"],
        "material_status": "unresolved_neutral_placeholder",
        "coordinate_frame_policy": "serialized MODEL positions preserved; no guessed per-component transforms",
        "output_glb": str(output_path),
        "output_bytes": output_path.stat().st_size,
        "output_validation": validation,
        "runtime_ready": False,
        "limitations": [
            "Static unskinned geometry only; no skeleton, animation, or runtime deformation.",
            "PES LightMapG3 material/texture bindings are not converted; one neutral placeholder material is used.",
            "No Android Filament physical-device render regression has been performed.",
            "This diagnostic must not replace the existing native match scene.",
        ],
    }
    report_path.parent.mkdir(parents=True, exist_ok=True)
    report_path.write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\\n", encoding="utf-8")
    return result


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source_directory", type=Path)
    parser.add_argument("--stadium-id", default="st029")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--report", type=Path, required=True)
    parser.add_argument("--max-total-source-mb", type=int, default=128)
    args = parser.parse_args()
    result = export_stadium_assembly(
        args.source_directory,
        args.stadium_id,
        args.output,
        args.report,
        max_total_source_bytes=args.max_total_source_mb * 1024 * 1024,
    )
    print(json.dumps({key: result[key] for key in (
        "stadium_id", "source_model_count", "geometry_count", "mesh_count",
        "vertex_count", "triangle_count", "output_bytes", "runtime_ready",
    )}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
