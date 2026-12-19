# PHASE205 — BODY V11 UV VALUE RANGE AND CHANNEL PRESERVATION AUDIT

Date: 2026-12-19
Branch: main
Scope: decode actual UV0–UV3 vertex values for the 79 mesh records identified in the Body v11 FMDL package. Read-only audit.

## Result

- Mesh records decoded: 79
- Parser errors: 0
- UV channels decoded: UV0 and UV1 only in this sample; no UV2/UV3 fields were present in these mesh records.
- Encodings: float16 and float32, decoded according to the FMDL vertex datum format.
- Values were checked for finite numbers and per-channel ranges.
- This is a vertex-data audit, not a visual texture/material validation.

## Important channel/range observations

| Shader / technique | Meshes | UV channels | Observed range highlights |
|---|---:|---|---|
| pes3DDF_Skin_Occ / pes_3ddf_skin_occ | 14 | UV0 | U 0.0075–0.9922; V 0.0183–0.9985 |
| pes3DDF_Skin_Montage_LNM / pes_3ddf_skin_montage | 2 | UV0 + UV1 | UV0 near full 0–1; UV1 U 0.1520–0.8477, V 0.1532–0.8545 |
| pes3DDF_Skin / pes_3ddf_skin | 1 | UV0 + UV1 | Both channels have identical observed range in this mesh |
| pes3DDF_Uniform / pes_3ddf_uniform | 4 | UV0 + UV1 | UV0 V 0.3125–0.5610; UV1 spans much more of the atlas |
| pes3DDF_Pants_NB_NC / pes_3ddf_pants_nb | 4 | UV0 + UV1 | UV0 V 0.5698–0.9497; UV1 V 0.0060–0.8755 |
| pes3DDF_Blin_NrmUV / pes_3ddf_basic_color_nrmuv | 6 | UV0 + UV1 | UV0 tightly localized around U 0.9585–0.9785, V 0.6895–0.7095; UV1 broadly spans the texture |
| pes3DDF_Eye / pes_3ddf_eye | 2 | UV0 + UV1 | Small excursions beyond [0,1] in both channels: min about -0.00583, max about 1.00488 |
| pes3DFW_EyeOcclusion / pes_3dfw_eyeocclusion | 1 | UV0 | Entire U range is negative (-0.9941 to -0.00643); V remains 0.00965–0.9922 |

## UV range policy

1. Do not clamp UVs to [0,1]. Eye meshes contain small deliberate-looking edge excursions; eye-occlusion uses a negative U range across all vertices.
2. Do not assume UV1 is redundant when it numerically resembles UV0. The single Skin mesh has equal aggregate ranges, but per-vertex correspondence and shader use still need verification.
3. Preserve float16 source precision unless a later renderer conversion explicitly requires float32.
4. Preserve UV channel identity and values; do not remap UV1 into UV0.
5. UV0-only Skin_Occ meshes are consistent with their encoded vertex formats. The FMDL data itself does not provide the missing Base texture override.
6. A range within [0,1] does not prove that a channel is used by a particular texture sampler. Shader parameter/UV mapping remains a separate validation step.

## Outliers and interpretation

- One mesh has an empty shader/technique string pair and UV0 range U -0.4958 to 1.0029; V 0.00025 to 0.9995. It is retained as an unresolved material record, not silently reclassified.
- Eye material UVs have 16/772 vertices outside [0,1] in each UV channel.
- EyeOcclusion has 40/40 UV0 vertices outside [0,1] because its U coordinates are negative. This is a recorded source property, not a parser failure.
- Other reported channels had zero vertices outside [0,1].

## Method and source semantics

- Parsed FMDL mesh records and resolved each mesh's material instance and mesh-format assignment.
- Resolved vertex buffer offsets/strides using FMDL mesh-format and vertex-format tables.
- Decoded UV datum type IDs 8–11 as UV0–UV3, and UV datum formats doubleFloat16 (7) and doubleFloat32 (2).
- Format interpretation cross-checked against the4chancup/pes-fmdl-blender FmdlFile.py, especially parseMeshes, parseMeshFormatAssignments, parseVertexFormats, and parseVertices.
- Reference source: https://github.com/the4chancup/pes-fmdl-blender/blob/master/pes-fmdl/FmdlFile.py

## Implementation gate

UV storage can now be specified for these 79 mesh records:
- retain per-mesh channel presence;
- retain raw decoded values and precision metadata;
- do not clamp, normalize, or merge channels;
- leave shader sampler-to-UV selection unresolved until shader binding is validated.

No model assembly, GLB export, material/shader implementation, Android integration, APK, or .Xsave data was changed.
