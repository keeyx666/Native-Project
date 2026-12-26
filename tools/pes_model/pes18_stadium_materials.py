"""PES2018 MODEL v19 material reference and diagnostic GLB texture binding.

This module resolves MODEL mesh material pointers against the adjacent MTL material
table and embeds only the MTL DiffuseMap as a visual preview. LightMapG3's LightMap
and MaskMap/weather composition are deliberately recorded but not simulated.
"""
from __future__ import annotations

import struct
import xml.etree.ElementTree as ET
from typing import Any, Callable


def _u32(data: bytes, offset: int) -> int:
    if offset < 0 or offset + 4 > len(data):
        raise ValueError(f"MODEL u32 offset out of bounds: {offset}")
    return struct.unpack_from(">I", data, offset)[0]


def _array(data: bytes, base: int, allowed_sizes: set[int]) -> tuple[int, int, int]:
    if base < 0 or base + 12 > len(data):
        raise ValueError(f"MODEL array header out of bounds: {base}")
    relative_offset, count, record_size = struct.unpack_from(">III", data, base)
    records = base + relative_offset
    if relative_offset < 12 or record_size not in allowed_sizes:
        raise ValueError(f"invalid MODEL array layout at {base}: {(relative_offset, count, record_size)}")
    if count > 1_000_000 or records > len(data) or count * record_size > len(data) - records:
        raise ValueError(f"MODEL array exceeds file bounds at {base}")
    return records, count, record_size


def parse_model_material_names(model_bytes: bytes) -> list[str | None]:
    """Resolve each MODEL v19 mesh's material pointer to its Section 6 name."""
    if len(model_bytes) < 36 or model_bytes[:8] != b"MODEL\0\0\0":
        raise ValueError("invalid PES MODEL header")
    toc = _u32(model_bytes, 8)
    root = 8 + toc
    section_records, section_count, section_size = _array(model_bytes, root, {4})
    if section_count != 11 or section_size != 4:
        raise ValueError(f"expected 11 MODEL sections, got {section_count}")
    sections = [root + _u32(model_bytes, section_records + 4 * i) for i in range(section_count)]
    if any(section < 0 or section >= len(model_bytes) for section in sections):
        raise ValueError("MODEL section pointer outside file")

    mesh_records, mesh_count, mesh_size = _array(model_bytes, sections[4], {20, 24})
    name_records, name_count, name_size = _array(model_bytes, sections[6], {4})
    if name_size != 4:
        raise ValueError("MODEL material-name pointer table is not 4-byte aligned")

    material_names: list[str] = []
    for index in range(name_count):
        relative = _u32(model_bytes, name_records + 4 * index)
        start = sections[6] + relative
        if start < sections[6] or start >= len(model_bytes):
            raise ValueError(f"material name {index} points outside Section 6")
        end = model_bytes.find(b"\0", start)
        if end < 0:
            raise ValueError(f"material name {index} is not null terminated")
        try:
            material_names.append(model_bytes[start:end].decode("ascii"))
        except UnicodeDecodeError as exc:
            raise ValueError(f"material name {index} is not ASCII") from exc

    resolved: list[str | None] = []
    for mesh_index in range(mesh_count):
        record = mesh_records + mesh_index * mesh_size
        _, _, _, material_relative, _ = struct.unpack_from(">iIIii", model_bytes, record)
        if material_relative == 0:
            resolved.append(None)
            continue
        target = sections[4] + material_relative
        delta = target - name_records
        if delta < 0 or delta % 4:
            raise ValueError(f"mesh {mesh_index} material pointer is misaligned")
        material_index = delta // 4
        if material_index >= len(material_names):
            raise ValueError(f"mesh {mesh_index} material pointer exceeds Section 6 table")
        resolved.append(material_names[material_index])
    return resolved


def parse_mtl_text(mtl_text: str) -> dict[str, dict[str, Any]]:
    """Parse MTL material names, sampler paths and render states."""
    try:
        root = ET.fromstring(mtl_text)
    except ET.ParseError as exc:
        raise ValueError(f"invalid PES MTL XML: {exc}") from exc
    if root.tag != "materialset":
        raise ValueError("unexpected PES MTL root element")
    materials: dict[str, dict[str, Any]] = {}
    for element in root.findall("material"):
        name = element.get("name")
        if not name or name in materials:
            raise ValueError(f"missing or duplicate MTL material name: {name}")
        samplers: dict[str, dict[str, str]] = {}
        for sampler in element.findall("sampler"):
            sampler_name = sampler.get("name")
            if sampler_name:
                samplers[sampler_name] = dict(sampler.attrib)
        states: dict[str, str] = {}
        for state in element.findall("state"):
            state_name = state.get("name")
            if state_name:
                states[state_name] = state.get("value", "0")
        materials[name] = {
            "name": name,
            "shader": element.get("shader", ""),
            "samplers": samplers,
            "states": states,
        }
    if not materials:
        raise ValueError("MTL contains no materials")
    return materials


def _sampler_wrap(value: str | None) -> int:
    value = (value or "wrap").lower()
    return {"wrap": 10497, "mirror": 33648, "clamp": 33071}.get(value, 10497)


def embed_diffuse_materials(
    document: dict[str, Any],
    binary: bytes,
    mesh_material_names: list[str | None],
    mtl_materials: dict[str, dict[str, Any]],
    texture_loader: Callable[[str], bytes],
) -> tuple[bytes, dict[str, Any]]:
    """Bind per-mesh MTL materials and embed unique PNG DiffuseMaps in a GLB."""
    gltf_meshes = document.get("meshes")
    if not isinstance(gltf_meshes, list) or len(gltf_meshes) != len(mesh_material_names):
        raise ValueError("mesh material mapping count does not match the GLB mesh count")
    missing = sorted({name for name in mesh_material_names if name is None or name not in mtl_materials})
    if missing:
        raise ValueError(f"mesh references unresolved MTL materials: {missing}")

    ordered_names = list(dict.fromkeys(str(name) for name in mesh_material_names))
    output_binary = bytearray(binary)
    buffer_views = document.setdefault("bufferViews", [])
    images: list[dict[str, Any]] = []
    textures: list[dict[str, Any]] = []
    samplers: list[dict[str, Any]] = []
    materials: list[dict[str, Any]] = []
    texture_by_path: dict[str, int] = {}
    sampler_by_key: dict[tuple[int, int], int] = {}
    material_by_name: dict[str, int] = {}
    texture_report: dict[str, dict[str, Any]] = {}

    def append_view(payload: bytes) -> int:
        while len(output_binary) % 4:
            output_binary.append(0)
        offset = len(output_binary)
        output_binary.extend(payload)
        index = len(buffer_views)
        buffer_views.append({"buffer": 0, "byteOffset": offset, "byteLength": len(payload)})
        return index

    for name in ordered_names:
        source = mtl_materials[name]
        sampler_rows = source.get("samplers", {})
        diffuse = sampler_rows.get("DiffuseMap", {})
        diffuse_path = diffuse.get("path")
        texture_index = None
        if diffuse_path and diffuse_path.upper() != "%SYS_ZERO":
            if diffuse_path not in texture_by_path:
                png_bytes = texture_loader(diffuse_path)
                if not isinstance(png_bytes, bytes) or not png_bytes.startswith(b"\x89PNG\r\n\x1a\n"):
                    raise ValueError(f"DiffuseMap did not decode to a PNG: {diffuse_path}")
                image_view = append_view(png_bytes)
                image_index = len(images)
                images.append({
                    "name": diffuse_path.rsplit("/", 1)[-1],
                    "bufferView": image_view,
                    "mimeType": "image/png",
                })
                wrap_key = (_sampler_wrap(diffuse.get("uaddr")), _sampler_wrap(diffuse.get("vaddr")))
                sampler_index = sampler_by_key.get(wrap_key)
                if sampler_index is None:
                    sampler_index = len(samplers)
                    sampler_by_key[wrap_key] = sampler_index
                    samplers.append({
                        "magFilter": 9729,
                        "minFilter": 9987,
                        "wrapS": wrap_key[0],
                        "wrapT": wrap_key[1],
                    })
                texture_index = len(textures)
                texture_by_path[diffuse_path] = texture_index
                textures.append({"sampler": sampler_index, "source": image_index})
                texture_report[diffuse_path] = {
                    "image_index": image_index,
                    "texture_index": texture_index,
                    "png_bytes": len(png_bytes),
                }
            else:
                texture_index = texture_by_path[diffuse_path]

        states = source.get("states", {})
        alpha_blend = str(states.get("alphablend", "0")) == "1"
        alpha_test = str(states.get("alphatest", "0")) == "1"
        double_sided = str(states.get("twosided", "0")) == "1"
        extras = {
            "source_shader": source.get("shader"),
            "source_diffuse_map": diffuse_path,
            "source_light_map": sampler_rows.get("LightMap", {}).get("path"),
            "source_mask_map": sampler_rows.get("MaskMap", {}).get("path"),
            "source_other_maps": {
                key: value.get("path")
                for key, value in sampler_rows.items()
                if key not in {"DiffuseMap", "LightMap", "MaskMap"}
            },
            "source_alpha_blend": alpha_blend,
            "source_alpha_test": alpha_test,
            "source_alpha_ref": states.get("alpharef", "0"),
            "lightmap_g3_parity": "not_implemented",
            "maskmap_weather_blend_parity": "not_implemented",
        }
        material: dict[str, Any] = {
            "name": name,
            "pbrMetallicRoughness": {
                "baseColorFactor": [1.0, 1.0, 1.0, 1.0],
                "metallicFactor": 0.0,
                "roughnessFactor": 1.0,
            },
            "doubleSided": double_sided,
            "extras": extras,
        }
        if texture_index is not None:
            material["pbrMetallicRoughness"]["baseColorTexture"] = {"index": texture_index}
        if alpha_blend:
            material["alphaMode"] = "BLEND"
        elif alpha_test:
            material["alphaMode"] = "MASK"
            try:
                material["alphaCutoff"] = max(0.0, min(1.0, float(states.get("alpharef", "128")) / 255.0))
            except (TypeError, ValueError):
                material["alphaCutoff"] = 0.5
        material_by_name[name] = len(materials)
        materials.append(material)

    for index, name in enumerate(mesh_material_names):
        primitives = gltf_meshes[index].get("primitives", [])
        if len(primitives) != 1:
            raise ValueError(f"GLB mesh {index} does not have exactly one primitive")
        primitive = primitives[0]
        primitive["material"] = material_by_name[str(name)]
        extras = primitive.setdefault("extras", {})
        extras["source_material_name"] = str(name)
        extras["material_mapping_status"] = "diffuse_texture_bound_lightmap_maskmap_omitted"

    document["materials"] = materials
    if images:
        document["images"] = images
        document["textures"] = textures
        document["samplers"] = samplers
    document.setdefault("extras", {}).setdefault("limitations", []).append(
        "PES MTL DiffuseMap images are decoded from DDS and embedded as PNG; secondary shader channels such as LightMap, MaskMap, DecalMap, NormalMap, GroundColorMap and TurfDetailMap remain metadata-only."
    )
    report = {
        "material_count": len(materials),
        "mesh_material_assignment_count": len(mesh_material_names),
        "unique_diffuse_texture_count": len(texture_by_path),
        "diffuse_textures": texture_report,
        "materials": [
            {
                "name": material["name"],
                "diffuse_map": material["extras"]["source_diffuse_map"],
                "light_map": material["extras"]["source_light_map"],
                "mask_map": material["extras"]["source_mask_map"],
                "other_maps": material["extras"]["source_other_maps"],
                "alpha_mode": material.get("alphaMode", "OPAQUE"),
                "double_sided": material["doubleSided"],
            }
            for material in materials
        ],
        "status": "diffuse_preview_materials_bound_lightmap_g3_approximate",
        "runtime_ready": False,
    }
    return bytes(output_binary), report
