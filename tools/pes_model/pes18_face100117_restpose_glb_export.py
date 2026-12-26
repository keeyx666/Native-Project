#!/usr/bin/env python3
"""Export pinned PES18 X360 player 100117 FACE as a diagnostic skinned rest-pose GLB.

The export preserves the original MODEL v19 vertex streams, per-mesh bone groups,
38-entry palette and Section-0 inverse-bind matrices. Facial joints intentionally
remain flat children of one diagnostic skeleton root: runtime parent semantics
and GANI retargeting are not yet proven. This is not a production player asset.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import struct
import zlib
from pathlib import Path
from typing import Any

try:
    from .pes2018_model_structarray_probe import inspect as inspect_model
except ImportError:
    from pes2018_model_structarray_probe import inspect as inspect_model

WRAPPER_SIZE = 131446
WRAPPER_SHA256 = "c33bfb9ba6da6796343df14ae53f6cc4b177b7ec06bcea1b10ddd37f322afa29"
DECODED_SIZE = 188720
DECODED_SHA256 = "a529184c1d0b1c6952424307c2476e8a752db57cc3261f8b84f5855a363917f7"


class ExportError(ValueError):
    pass


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def decode_pinned_wesys(raw: bytes) -> bytes:
    if len(raw) != WRAPPER_SIZE or sha256(raw) != WRAPPER_SHA256:
        raise ExportError("100117 FACE MODEL wrapper size/SHA-256 mismatch")
    if raw[3:8] != b"WESYS":
        raise ExportError("100117 FACE MODEL is not a WESYS wrapper")
    packed, expanded = struct.unpack_from(">II", raw, 8)
    if packed != len(raw) - 16 or expanded != DECODED_SIZE:
        raise ExportError("WESYS declared sizes differ from pinned source")
    dec = zlib.decompressobj()
    model = dec.decompress(raw[16:], expanded + 1)
    if dec.unconsumed_tail or len(model) > expanded:
        raise ExportError("WESYS decompression exceeded output bound")
    model += dec.flush()
    if (not dec.eof or dec.unused_data or dec.unconsumed_tail
            or len(model) != DECODED_SIZE or sha256(model) != DECODED_SHA256):
        raise ExportError("decoded FACE MODEL size/SHA-256 mismatch")
    return model


def inverse_affine(m: list[float]) -> list[float]:
    if len(m) != 12:
        raise ExportError("expected row-major affine 3x4")
    a = [[m[0],m[1],m[2]],[m[4],m[5],m[6]],[m[8],m[9],m[10]]]
    det = (a[0][0]*(a[1][1]*a[2][2]-a[1][2]*a[2][1])
           - a[0][1]*(a[1][0]*a[2][2]-a[1][2]*a[2][0])
           + a[0][2]*(a[1][0]*a[2][1]-a[1][1]*a[2][0]))
    if not math.isfinite(det) or abs(det) < 1e-10:
        raise ExportError("singular/non-finite source inverse-bind matrix")
    r = [
        [(a[1][1]*a[2][2]-a[1][2]*a[2][1])/det,
         (a[0][2]*a[2][1]-a[0][1]*a[2][2])/det,
         (a[0][1]*a[1][2]-a[0][2]*a[1][1])/det],
        [(a[1][2]*a[2][0]-a[1][0]*a[2][2])/det,
         (a[0][0]*a[2][2]-a[0][2]*a[2][0])/det,
         (a[0][2]*a[1][0]-a[0][0]*a[1][2])/det],
        [(a[1][0]*a[2][1]-a[1][1]*a[2][0])/det,
         (a[0][1]*a[2][0]-a[0][0]*a[2][1])/det,
         (a[0][0]*a[1][1]-a[0][1]*a[1][0])/det],
    ]
    t = [m[3],m[7],m[11]]
    ti = [-sum(r[i][j]*t[j] for j in range(3)) for i in range(3)]
    return [r[0][0],r[0][1],r[0][2],ti[0],
            r[1][0],r[1][1],r[1][2],ti[1],
            r[2][0],r[2][1],r[2][2],ti[2]]


def affine4(m: list[float]) -> list[list[float]]:
    if len(m) != 12:
        raise ExportError("expected 12 affine values")
    return [m[0:4],m[4:8],m[8:12],[0.0,0.0,0.0,1.0]]


def mat4_mul(a: list[list[float]], b: list[list[float]]) -> list[list[float]]:
    return [[sum(a[r][k]*b[k][c] for k in range(4)) for c in range(4)]
            for r in range(4)]


def gltf_matrix(m: list[list[float]]) -> list[float]:
    return [float(m[r][c]) for c in range(4) for r in range(4)]


def transform_point(m: list[list[float]], p: list[float]) -> list[float]:
    q = [sum(m[r][c]*([p[0],p[1],p[2],1.0][c]) for c in range(4))
         for r in range(4)]
    if abs(q[3]) < 1e-12:
        raise ExportError("homogeneous vertex w is near zero")
    return [q[i]/q[3] for i in range(3)]


def remap_local_influences(local_ids: list[int], weights: list[float],
                           global_group: list[int], palette_size: int = 38) -> tuple[list[int],list[float]]:
    if len(local_ids) != len(weights) or len(local_ids) not in (2,3,4):
        raise ExportError("unsupported local influence lane count")
    joints, padded_weights = [], []
    for local, weight in zip(local_ids, weights):
        if not math.isfinite(weight) or weight < 0:
            raise ExportError("invalid vertex weight")
        if weight > 0 and (local < 0 or local >= len(global_group)):
            raise ExportError("weighted local bone index exceeds mesh bone group")
        global_id = global_group[local] if 0 <= local < len(global_group) else 0
        if global_id < 0 or global_id >= palette_size:
            raise ExportError("mesh bone group points outside MODEL palette")
        joints.append(global_id)
        padded_weights.append(float(weight))
    while len(joints) < 4:
        joints.append(0)
        padded_weights.append(0.0)
    total = sum(padded_weights)
    if not 0.98 <= total <= 1.02:
        raise ExportError(f"vertex weights do not sum to one: {total}")
    return joints, padded_weights


def append_buffer(binary: bytearray, views: list[dict[str,Any]], payload: bytes,
                  target: int | None = None) -> int:
    while len(binary) % 4:
        binary.append(0)
    offset = len(binary)
    binary.extend(payload)
    view: dict[str,Any] = {"buffer":0,"byteOffset":offset,"byteLength":len(payload)}
    if target is not None:
        view["target"] = target
    views.append(view)
    return len(views)-1


def add_accessor(accessors: list[dict[str,Any]], view: int, component: int,
                 count: int, kind: str, minimum=None, maximum=None) -> int:
    row = {"bufferView":view,"componentType":component,"count":count,"type":kind}
    if minimum is not None: row["min"] = minimum
    if maximum is not None: row["max"] = maximum
    accessors.append(row)
    return len(accessors)-1


def pack_floats(rows: list[list[float]]) -> bytes:
    flat = [float(v) for row in rows for v in row]
    if not all(math.isfinite(v) for v in flat):
        raise ExportError("non-finite float in output stream")
    return struct.pack("<"+"f"*len(flat),*flat)


def pack_u16(rows: list[list[int]]) -> bytes:
    flat = [int(v) for row in rows for v in row]
    if any(v < 0 or v > 65535 for v in flat):
        raise ExportError("joint index exceeds uint16")
    return struct.pack("<"+"H"*len(flat),*flat)


def write_glb(document: dict[str,Any], binary: bytearray, path: Path) -> None:
    while len(binary) % 4: binary.append(0)
    document["buffers"] = [{"byteLength":len(binary)}]
    js = json.dumps(document,separators=(",",":"),ensure_ascii=False).encode("utf-8")
    while len(js) % 4: js += b" "
    payload = bytes(binary)
    total = 12+8+len(js)+8+len(payload)
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_bytes(struct.pack("<4sII",b"glTF",2,total)
                     +struct.pack("<I4s",len(js),b"JSON")+js
                     +struct.pack("<I4s",len(payload),b"BIN\x00")+payload)


def validate_glb(path: Path) -> dict[str,Any]:
    data = path.read_bytes()
    if len(data) < 28:
        raise ExportError("GLB is truncated")
    magic,version,length = struct.unpack_from("<4sII",data,0)
    if (magic,version,length) != (b"glTF",2,len(data)):
        raise ExportError("GLB header mismatch")
    jlen,jtype = struct.unpack_from("<I4s",data,12)
    if jtype != b"JSON" or 20+jlen+8 > len(data):
        raise ExportError("GLB JSON chunk bounds invalid")
    doc = json.loads(data[20:20+jlen].decode("utf-8"))
    off = 20+jlen
    blen,btype = struct.unpack_from("<I4s",data,off)
    if btype != b"BIN\x00" or off+8+blen != len(data):
        raise ExportError("GLB BIN chunk bounds invalid")
    if doc.get("asset",{}).get("version") != "2.0":
        raise ExportError("GLB asset version is not 2.0")
    if len(doc.get("skins",[])) != 1 or len(doc["skins"][0].get("joints",[])) != 38:
        raise ExportError("GLB skin does not retain the 38-entry source palette")
    if len(doc.get("meshes",[])) != 4:
        raise ExportError("GLB must contain four source FACE meshes")
    if len(doc.get("accessors",[])) < 1:
        raise ExportError("GLB accessors missing")
    return {"valid":True,"bytes":len(data),"nodes":len(doc.get("nodes",[])),
            "meshes":len(doc["meshes"]),"skins":len(doc["skins"]),
            "joints":len(doc["skins"][0]["joints"]),
            "accessors":len(doc["accessors"]),"sha256":sha256(data)}


def export_face(wrapper_path: Path, output_glb: Path, output_report: Path) -> dict[str,Any]:
    raw = wrapper_path.read_bytes()
    decoded = decode_pinned_wesys(raw)
    with __import__("tempfile").TemporaryDirectory(prefix="pes18-face-restpose-") as td:
        model_path = Path(td)/"face_high_x360.model"
        model_path.write_bytes(decoded)
        model = inspect_model(model_path,include_buffers=True)
    expected = (model.get("model_version"),model.get("bone_name_count"),
                model.get("geometry_count"),model.get("mesh_count"),
                sum(g.get("vertex_count",0) for g in model.get("geometries",[])))
    if expected != (19,38,4,4,2178):
        raise ExportError(f"unexpected 100117 FACE census: {expected}")
    palette = model["bone_names"]
    palette_index = {name:index for index,name in enumerate(palette)}
    matrix_rows = model["bone_matrices_in_file_order"]
    if len(matrix_rows) != 38 or [x["bone_name"] for x in matrix_rows] != palette:
        raise ExportError("MODEL palette/matrix source order mismatch")
    ibm_rows = [x["raw_float32_values"] for x in matrix_rows]
    global_rows = [inverse_affine(x) for x in ibm_rows]
    binary,views,accessors = bytearray(),[],[]
    nodes = [{"name":"PES18_FACE_100117_DIAGNOSTIC_ROOT",
              "children":list(range(1,39))+list(range(39,43)),
              "extras":{"purpose":"rest-pose diagnostic; flat palette; no inferred animation hierarchy"}}]
    for index,(name,global_m) in enumerate(zip(palette,global_rows),start=1):
        nodes.append({"name":name,"matrix":gltf_matrix(affine4(global_m)),
                      "extras":{"source_palette_index":index-1,"source_matrix":"inverse of MODEL Section-0 3x4"}})
    inverse_matrices = [gltf_matrix(affine4(m)) for m in ibm_rows]
    ibm_view = append_buffer(binary,views,pack_floats(inverse_matrices))
    ibm_accessor = add_accessor(accessors,ibm_view,5126,38,"MAT4")

    meshes_json, mesh_report = [], []
    total_vertices = total_triangles = 0
    for mesh_index,mesh in enumerate(model["meshes"]):
        gi = int(mesh["geometry_index"])
        geom = model["geometries"][gi]
        pos,norm,uv = geom.get("_positions"),geom.get("_normals"),geom.get("_uvs")
        weights,boneids,indices = geom.get("_weights"),geom.get("_boneids"),geom.get("_face_indices")
        if not all(isinstance(x,list) for x in (pos,weights,boneids,indices)):
            raise ExportError(f"geometry {gi} is missing required position/skin/index streams")
        count = int(geom["vertex_count"])
        if not all(len(x)==count for x in (pos,weights,boneids)):
            raise ExportError(f"geometry {gi} required vertex streams have different lengths")
        if norm is not None and (not isinstance(norm,list) or len(norm)!=count):
            raise ExportError(f"geometry {gi} normal stream is malformed")
        if uv is not None and (not isinstance(uv,list) or len(uv)!=count):
            raise ExportError(f"geometry {gi} UV stream is malformed")
        group_names = mesh["bone_group_names"]
        if not group_names or any(name not in palette_index for name in group_names):
            raise ExportError(f"mesh {mesh_index} has an unresolved source bone group name")
        group = [palette_index[name] for name in group_names]
        joints_out,weights_out = [],[]
        for ids,ws in zip(boneids,weights):
            j,w = remap_local_influences(list(ids),list(ws),group)
            joints_out.append(j); weights_out.append(w)
        if len(indices)==0 or len(indices)%3:
            raise ExportError(f"geometry {gi} index stream is not triangles")
        if indices and max(indices)>=count:
            raise ExportError(f"geometry {gi} index exceeds vertex count")

        pview=append_buffer(binary,views,pack_floats(pos),34962)
        jview=append_buffer(binary,views,pack_u16(joints_out),34962)
        wview=append_buffer(binary,views,pack_floats(weights_out),34962)
        iview=append_buffer(binary,views,struct.pack("<"+"I"*len(indices),*indices),34963)
        pmin=[min(row[k] for row in pos) for k in range(3)]
        pmax=[max(row[k] for row in pos) for k in range(3)]
        pa=add_accessor(accessors,pview,5126,count,"VEC3",pmin,pmax)
        attributes = {"POSITION":pa}
        if norm is not None:
            nview=append_buffer(binary,views,pack_floats(norm),34962)
            attributes["NORMAL"]=add_accessor(accessors,nview,5126,count,"VEC3")
        if uv is not None:
            uvview=append_buffer(binary,views,pack_floats(uv),34962)
            attributes["TEXCOORD_0"]=add_accessor(accessors,uvview,5126,count,"VEC2")
        ja=add_accessor(accessors,jview,5123,count,"VEC4")
        wa=add_accessor(accessors,wview,5126,count,"VEC4")
        ia=add_accessor(accessors,iview,5125,len(indices),"SCALAR",[min(indices)],[max(indices)])
        material_index = mesh_index
        meshes_json.append({"name":f"PES18_FACE_GEOMETRY_{gi}_MESH_{mesh_index}",
            "primitives":[{"attributes":{**attributes,"JOINTS_0":ja,"WEIGHTS_0":wa},
                          "indices":ia,"material":material_index,"mode":4}]})
        mesh_node = 39+mesh_index
        nodes.append({"name":f"PES18_FACE_GEOMETRY_{gi}_MESH_{mesh_index}",
                      "mesh":mesh_index,"skin":0,
                      "extras":{"source_geometry_index":gi,"source_mesh_index":mesh_index,
                                "source_bone_group_global_ids":group}})
        tri = len(indices)//3
        total_vertices += count; total_triangles += tri
        mesh_report.append({"mesh_index":mesh_index,"geometry_index":gi,
                            "vertices":count,"triangles":tri,"bone_group_size":len(group),
                            "active_weighted_vertices":sum(1 for row in weights if any(w>0 for w in row))})

    # Numerical CPU rest-pose check using every source palette matrix and every influence.
    max_error = 0.0
    for mesh_index,mesh in enumerate(model["meshes"]):
        geom = model["geometries"][int(mesh["geometry_index"])]
        group_names = mesh["bone_group_names"]
        if not group_names or any(name not in palette_index for name in group_names):
            raise ExportError(f"mesh {mesh_index} has an unresolved source bone group name")
        group = [palette_index[name] for name in group_names]
        for p,ids,ws in zip(geom["_positions"],geom["_boneids"],geom["_weights"]):
            deformed = [0.0,0.0,0.0]
            for local,w in zip(ids,ws):
                if w <= 0: continue
                global_id = group[int(local)]
                combined = mat4_mul(affine4(global_rows[global_id]),affine4(ibm_rows[global_id]))
                point = transform_point(combined,p)
                for axis in range(3): deformed[axis] += float(w)*point[axis]
            error = math.dist(p,deformed)
            max_error = max(max_error,error)
    if max_error > 2e-5:
        raise ExportError(f"CPU rest-pose displacement too high: {max_error}")

    materials = [{"name":f"PES18 FACE source material slot {i} (neutral diagnostic)",
                  "pbrMetallicRoughness":{"baseColorFactor":[0.72,0.67,0.62,1.0],
                                           "metallicFactor":0.0,"roughnessFactor":0.82}}
                 for i in range(4)]
    document = {
        "asset":{"version":"2.0","generator":"KeeyX PES18 X360 FACE 100117 rest-pose diagnostic exporter"},
        "scene":0,"scenes":[{"nodes":[0]}],"nodes":nodes,
        "skins":[{"name":"PES18_FACE_100117_SOURCE_PALETTE","skeleton":0,
                  "joints":list(range(1,39)),"inverseBindMatrices":ibm_accessor}],
        "meshes":meshes_json,"materials":materials,"accessors":accessors,
        "bufferViews":views,
        "extras":{"source_player_folder":"100117","identity_matched":False,
                  "source_wrapper_sha256":WRAPPER_SHA256,"decoded_model_sha256":DECODED_SHA256,
                  "animation_enabled":False,"hierarchy_status":"flat_palette_no_inferred_parent_edges",
                  "material_status":"neutral_placeholder_shader_not_converted"}
    }
    write_glb(document,binary,output_glb)
    container = validate_glb(output_glb)
    report = {"format":"keeyx-pes18-face-restpose-glb-v1","status":"DIAGNOSTIC_SKINNED_RESTPOSE_EXPORTED",
        "source":{"wrapper_bytes":len(raw),"wrapper_sha256":WRAPPER_SHA256,
                  "decoded_bytes":len(decoded),"decoded_sha256":DECODED_SHA256},
        "model":{"version":19,"palette_bones":38,"geometry_count":4,"mesh_count":4,
                 "vertices":total_vertices,"triangles":total_triangles,
                 "palette_order":palette},
        "meshes":mesh_report,"glb":container,
        "rest_pose":{"max_cpu_vertex_displacement":max_error,
                     "tolerance":2e-5,"status":"PASS"},
        "limitations":["flat joint hierarchy preserves the source palette but is not a proven runtime parent hierarchy",
                       "GANI quaternion/translation retargeting remains disabled",
                       "PES shader, DDS texture channels and material slots are not converted",
                       "hair/head/neck attachment and player identity are not certified",
                       "diagnostic GLB must not be registered as a production player"]}
    output_report.parent.mkdir(parents=True,exist_ok=True)
    output_report.write_text(json.dumps(report,indent=2),encoding="utf-8")
    return report


def main() -> None:
    ap=argparse.ArgumentParser()
    ap.add_argument("--face-model",type=Path,required=True)
    ap.add_argument("--output-glb",type=Path,required=True)
    ap.add_argument("--output-report",type=Path,required=True)
    args=ap.parse_args()
    report=export_face(args.face_model,args.output_glb,args.output_report)
    print(json.dumps({"status":report["status"],"glb":report["glb"],
        "vertices":report["model"]["vertices"],"triangles":report["model"]["triangles"],
        "max_cpu_vertex_displacement":report["rest_pose"]["max_cpu_vertex_displacement"]},indent=2))


if __name__=="__main__":
    main()
