#!/usr/bin/env python3
"""Assemble the core static PES2018 stNNN stadium MODEL components into a diagnostic GLB.

This is a structural/geometry preview only. It deliberately does not replace the
native match scene or claim material, texture, lighting, animation, or runtime parity.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
from pathlib import Path
from typing import Any

try:
    from pes2018_model_structarray_probe import inspect as inspect_model
    from pes18_stadium_static_glb_export import build_glb_document, write_glb, validate_glb
    from pes18_stadium_materials import parse_model_material_names, parse_mtl_text, embed_diffuse_materials
except ImportError:
    from tools.pes_model.pes2018_model_structarray_probe import inspect as inspect_model
    from tools.pes_model.pes18_stadium_static_glb_export import build_glb_document, write_glb, validate_glb
    from tools.pes_model.pes18_stadium_materials import parse_model_material_names, parse_mtl_text, embed_diffuse_materials

CORE_MODEL = re.compile(r"^st_(back|center|front|left|right)[1-3]\.model$", re.IGNORECASE)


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



def _make_dds_texture_loader(stadium_directory: Path, fallback_directories: list[Path] | None = None, *,
                             max_single_bytes: int = 64 * 1024 * 1024,
                             max_total_source_bytes: int = 256 * 1024 * 1024):
    """Return a bounded DDS-to-PNG loader for the material's DiffuseMap."""
    import hashlib
    import io
    from pathlib import PurePosixPath

    try:
        from PIL import Image
    except ImportError as exc:
        raise RuntimeError("Pillow is required to decode PES DDS DiffuseMap textures") from exc

    root = stadium_directory.resolve()
    cache: dict[str, bytes] = {}
    report: dict[str, dict[str, Any]] = {}
    total_source_bytes = 0
    total_png_bytes = 0

    def load(raw_path: str) -> bytes:
        nonlocal total_source_bytes, total_png_bytes
        if raw_path in cache:
            return cache[raw_path]
        normalized = raw_path.replace("\\", "/")
        if normalized.upper() == "%SYS_ZERO":
            raise ValueError("%SYS_ZERO is a null texture sentinel")
        while normalized.startswith("./"):
            normalized = normalized[2:]
        relative = PurePosixPath(normalized)
        if relative.is_absolute() or ".." in relative.parts:
            raise ValueError(f"DiffuseMap path escapes the stadium directory: {raw_path}")
        search_roots = [stadium_directory.resolve()] + [
            directory.resolve() for directory in (fallback_directories or [])
        ]
        candidate = None
        for texture_root in search_roots:
            possible = (texture_root / Path(*relative.parts)).resolve()
            try:
                possible.relative_to(texture_root)
            except ValueError:
                continue
            if possible.is_file():
                candidate = possible
                break
        if candidate is None:
            raise ValueError(f"DiffuseMap file is missing from decoded and fallback roots: {raw_path}")
        source_size = candidate.stat().st_size
        if source_size <= 0 or source_size > max_single_bytes:
            raise ValueError(f"DiffuseMap exceeds the per-texture size limit: {raw_path}")
        if total_source_bytes + source_size > max_total_source_bytes:
            raise ValueError("DiffuseMap source textures exceed the aggregate byte limit")
        try:
            with Image.open(candidate) as source_image:
                source_image.load()
                width, height = source_image.size
                if width <= 0 or height <= 0 or width > 8192 or height > 8192:
                    raise ValueError(f"DiffuseMap dimensions exceed the 8192px guard: {raw_path}")
                rgba = source_image.convert("RGBA")
                output = io.BytesIO()
                rgba.save(output, format="PNG", optimize=True)
                png_bytes = output.getvalue()
        except Exception as exc:
            raise ValueError(f"Could not decode DDS DiffuseMap {raw_path}: {exc}") from exc
        if total_png_bytes + len(png_bytes) > max_total_source_bytes:
            raise ValueError("Decoded PNG textures exceed the aggregate byte limit")
        total_source_bytes += source_size
        total_png_bytes += len(png_bytes)
        cache[raw_path] = png_bytes
        report[raw_path] = {
            "source_path": str(candidate),
            "source_bytes": source_size,
            "source_sha256": hashlib.sha256(candidate.read_bytes()).hexdigest(),
            "width": width,
            "height": height,
            "mode": "RGBA",
            "png_bytes": len(png_bytes),
            "png_sha256": hashlib.sha256(png_bytes).hexdigest(),
        }
        return png_bytes

    return load, report



def export_stadium_assembly(
    source_root: Path,
    stadium_id: str,
    output_path: Path,
    report_path: Path,
    *,
    max_total_source_bytes: int = 128 * 1024 * 1024,
    raw_candidates_root: Path | None = None,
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

    stadium_directory = source_root / "common/bg/model/bg/stadium" / stadium_id
    pitch_directory = source_root / "common/bg/model/bg/pitch" / stadium_id
    pitch_model_path = pitch_directory / "model/pitch.model"
    pitch_mtl_path = pitch_directory / "pitch_s_df.mtl"
    pitch_source_summary = None
    if pitch_model_path.is_file() and pitch_mtl_path.is_file():
        pitch_size = pitch_model_path.stat().st_size
        if pitch_size > 64 * 1024 * 1024:
            raise ValueError(f"{pitch_model_path.name} exceeds per-model byte cap")
        try:
            pitch_model = inspect_model(pitch_model_path, include_buffers=True)
        except Exception as exc:
            raise ValueError(f"{pitch_model_path.name}: MODEL structural validation failed: {exc}") from exc
        if pitch_model.get("bone_name_count", 0) or pitch_model.get("bone_matrix_count", 0):
            raise ValueError("static pitch assembly refuses skinning/bones")
        pitch_rel = pitch_model_path.relative_to(source_root).as_posix()
        parsed_sources.append((pitch_rel, pitch_model))
        source_summaries.append({
            "path": pitch_rel,
            "role": "pitch",
            "bytes": pitch_size,
            "geometry_count": len(pitch_model["geometries"]),
            "mesh_count": len(pitch_model["meshes"]),
            "vertex_count": sum(int(g["vertex_count"]) for g in pitch_model["geometries"]),
            "triangle_count": sum(int(g["face_vertex_count"]) // 3 for g in pitch_model["geometries"]),
            "model_version": pitch_model["model_version"],
            "bone_count": pitch_model["bone_name_count"],
        })
        total_bytes += pitch_size
        if total_bytes > max_total_source_bytes:
            raise ValueError("stadium plus pitch source models exceed total byte budget")
        pitch_source_summary = {
            "path": pitch_rel,
            "mtl": pitch_mtl_path.relative_to(source_root).as_posix(),
            "role": "st029_day_summer_pitch",
        }

    combined = combine_static_models(parsed_sources)
    mtl_paths = [stadium_directory / "st_df.mtl"]
    if pitch_source_summary:
        mtl_paths.append(pitch_mtl_path)
    mtl_materials: dict[str, dict[str, Any]] = {}
    for candidate_mtl in mtl_paths:
        if not candidate_mtl.is_file():
            raise ValueError(f"required stadium/pitch material file not found: {candidate_mtl}")
        parsed_library = parse_mtl_text(candidate_mtl.read_text(encoding="utf-8"))
        duplicate_names = set(mtl_materials).intersection(parsed_library)
        if duplicate_names:
            raise ValueError(f"duplicate MTL material names across stadium and pitch: {sorted(duplicate_names)}")
        mtl_materials.update(parsed_library)

    source_material_names: dict[str, list[str | None]] = {}
    for source_path, parsed in parsed_sources:
        names = parse_model_material_names((source_root / source_path).read_bytes())
        if len(names) != len(parsed["meshes"]):
            raise ValueError(f"{source_path}: material pointer count differs from mesh count")
        source_material_names[source_path] = names
    mesh_material_names: list[str | None] = []
    for mesh in combined["meshes"]:
        source_path = str(mesh["source_model"])
        source_mesh_index = int(mesh["source_mesh_index"])
        mesh_material_names.append(source_material_names[source_path][source_mesh_index])
    source_label = f"common/bg/model/bg/stadium/{stadium_id}/static-stadium-assembly"
    document, binary, report = build_glb_document(combined, source_label)
    pitch_raw_directory = (
        raw_candidates_root / "common/bg/model/bg/pitch" / stadium_id
        if raw_candidates_root is not None else None
    )
    texture_fallbacks = [pitch_raw_directory] if pitch_raw_directory is not None else []
    texture_loader, dds_report = _make_dds_texture_loader(stadium_directory, texture_fallbacks)
    binary, material_report = embed_diffuse_materials(
        document, binary, mesh_material_names, mtl_materials, texture_loader
    )
    document["extras"]["stadium_id"] = stadium_id
    document["extras"]["source_models"] = [path for path, _ in parsed_sources]
    document["extras"]["source_mt_libraries"] = [
        candidate_mtl.relative_to(source_root).as_posix() for candidate_mtl in mtl_paths
    ]
    document["extras"]["material_status"] = material_report["status"]
    document["extras"]["pitch_model_included"] = pitch_source_summary is not None
    previous_limitations = document["extras"].setdefault("limitations", [])
    document["extras"]["limitations"] = [
        item for item in previous_limitations
        if "Original LightMapG3" not in item and "Neutral material is a visualization placeholder" not in item
    ]
    write_glb(document, binary, output_path)
    validation = validate_glb(output_path)
    result = {
        "format": "keeyx-pes18-static-stadium-assembly-diagnostic-v2",
        "status": "exported_diagnostic_with_diffuse_materials_only",
        "stadium_id": stadium_id,
        "source_model_count": len(parsed_sources),
        "stadium_component_model_count": sum(row.get("role") != "pitch" for row in source_summaries),
        "pitch_model": pitch_source_summary,
        "source_models": source_summaries,
        "source_bytes": total_bytes,
        "geometry_count": report["geometry_count"],
        "mesh_count": report["mesh_count"],
        "vertex_count": report["vertex_count"],
        "triangle_count": report["triangle_count"],
        "bounds_min": report["bounds_min"],
        "bounds_max": report["bounds_max"],
        "material_status": material_report["status"],
        "mtl_sources": [candidate_mtl.relative_to(source_root).as_posix() for candidate_mtl in mtl_paths],
        "material_mapping": material_report,
        "diffuse_texture_conversion": dds_report,
        "coordinate_frame_policy": "serialized MODEL positions preserved; no guessed per-component transforms",
        "output_glb": str(output_path),
        "output_bytes": output_path.stat().st_size,
        "output_sha256": hashlib.sha256(output_path.read_bytes()).hexdigest(),
        "output_validation": validation,
        "runtime_ready": False,
        "limitations": [
            "Static unskinned geometry only; no skeleton, animation, or runtime deformation.",
            "MTL diffuse DDS textures are converted to embedded PNG for diagnostic preview.",
            "Only DiffuseMap color previews are applied. Stadium LightMapG3 and pitch Turf_Day_G3 secondary maps (MaskMap, DecalMap, NormalMap, GroundColorMap, TurfDetailMap, AmbientMap, ShadeMap) are not reproduced.",
            "No Android Filament physical-device render regression has been performed.",
            "This diagnostic must not replace the existing native match scene.",
        ],
    }
    report_path.parent.mkdir(parents=True, exist_ok=True)
    report_path.write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    return result


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source_directory", type=Path)
    parser.add_argument("--stadium-id", default="st029")
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--report", type=Path, required=True)
    parser.add_argument("--max-total-source-mb", type=int, default=128)
    parser.add_argument("--raw-candidates-directory", type=Path)
    args = parser.parse_args()
    result = export_stadium_assembly(
        args.source_directory,
        args.stadium_id,
        args.output,
        args.report,
        max_total_source_bytes=args.max_total_source_mb * 1024 * 1024,
        raw_candidates_root=args.raw_candidates_directory,
    )
    print(json.dumps({key: result[key] for key in (
        "stadium_id", "source_model_count", "stadium_component_model_count", "pitch_model", "geometry_count", "mesh_count",
        "vertex_count", "triangle_count", "output_bytes", "runtime_ready",
    )}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
