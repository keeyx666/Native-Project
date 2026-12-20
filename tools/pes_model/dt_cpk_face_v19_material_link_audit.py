#!/usr/bin/env python3
"""Read-only FACE v19 material-name, MTL, XML, and texture-path crosswalk."""
from __future__ import annotations
import argparse, hashlib, json, zlib
from pathlib import Path
import xml.etree.ElementTree as ET
from dt_cpk_face_v19_mesh_geometry_audit import decode_wesys, inspect_payload


def decode_asset_wrapper(raw: bytes, label: str) -> bytes:
    if len(raw) < 16 or raw[3:8] != b"WESYS":
        raise ValueError(f"{label}: unsupported WESYS wrapper")
    compressed = int.from_bytes(raw[8:12], "big")
    expected = int.from_bytes(raw[12:16], "big")
    if compressed != len(raw) - 16:
        raise ValueError(f"{label}: compressed size mismatch")
    dec = zlib.decompressobj()
    data = dec.decompress(raw[16:]) + dec.flush()
    if not dec.eof or dec.unused_data or dec.unconsumed_tail or len(data) != expected:
        raise ValueError(f"{label}: incomplete or non-strict WESYS stream")
    return data


def parse_material_xml(data: bytes) -> dict:
    root = ET.fromstring(data)
    if root.tag != "materialset":
        raise ValueError("MTL root is not materialset")
    materials, seen = [], set()
    for node in root.findall("material"):
        name = node.attrib.get("name", "")
        if not name or name in seen:
            raise ValueError("empty or duplicate material name")
        seen.add(name)
        samplers = [{"name": x.attrib.get("name", ""), "path": x.attrib.get("path", ""),
                     "srgb": x.attrib.get("srgb")} for x in node.findall("sampler")]
        materials.append({"name": name, "shader": node.attrib.get("shader", ""),
                          "samplers": samplers,
                          "states": {x.attrib.get("name", ""): x.attrib.get("value", "")
                                     for x in node.findall("state")}})
    return {"material_count": len(materials), "materials": materials}


def inspect_directory(model_path: Path) -> dict:
    payload = decode_wesys(model_path.read_bytes())
    geometry = inspect_payload(payload, model_path.as_posix())
    directory = model_path.parent
    mtl_data = decode_asset_wrapper((directory / "face.mtl").read_bytes(), "face.mtl")
    xml_data = decode_asset_wrapper((directory / "face.xml").read_bytes(), "face.xml")
    mtl = parse_material_xml(mtl_data)
    by_name = {x["name"]: x for x in mtl["materials"]}
    if set(geometry["materials"]) != set(by_name):
        raise ValueError("section-6 material names do not match face.mtl")
    xml_root = ET.fromstring(xml_data)
    model_node = xml_root.find("model")
    if model_node is None or model_node.attrib.get("material") != "./face.mtl":
        raise ValueError("face.xml model/material declaration mismatch")
    links = []
    for mesh in geometry["meshes"]:
        material = by_name[mesh["material"]["name"]]
        textures = []
        for sampler in material["samplers"]:
            path = sampler["path"]
            local = path.startswith("./")
            target = directory / path[2:] if local else None
            textures.append({"sampler": sampler["name"], "path": path,
                             "scope": "player_local" if local else "external_common",
                             "present_in_player_directory": bool(target and target.is_file())})
        links.append({"mesh_index": mesh["mesh_index"], "material_name": material["name"],
                      "shader": material["shader"], "samplers": textures,
                      "states": material["states"]})
    return {"source": model_path.as_posix(), "payload_sha256": geometry["payload_sha256"],
            "face_mtl_sha256": hashlib.sha256(mtl_data).hexdigest(),
            "face_xml_sha256": hashlib.sha256(xml_data).hexdigest(),
            "face_xml_model_path": model_node.attrib.get("path"),
            "face_xml_material_path": model_node.attrib.get("material"),
            "material_names_match_section6": True, "materials": links}


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("model_root", type=Path)
    ap.add_argument("--output", type=Path, required=True)
    args = ap.parse_args()
    rows, errors = [], []
    for path in sorted(args.model_root.rglob("face_high_x360.model")):
        try:
            rows.append(inspect_directory(path))
        except Exception as exc:
            errors.append({"source": path.as_posix(), "error": str(exc)})
    report = {"tool": "DT CPK FACE v19 material and texture-path crosswalk",
              "strictly_audited_count": len(rows), "rejected_count": len(errors),
              "models": rows, "errors": errors}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"strictly_audited_count": len(rows), "rejected_count": len(errors),
                      "models": [{"source": x["source"], "face_mtl_sha256": x["face_mtl_sha256"],
                                  "face_xml_sha256": x["face_xml_sha256"],
                                  "materials": [(m["mesh_index"], m["material_name"], m["shader"])
                                                for m in x["materials"]]} for x in rows]}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
