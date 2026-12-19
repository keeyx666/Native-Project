# PHASE270 — PES MODEL v19 Big-Endian Geometry Structure Validation

## Source artifact

Decoded model files from CPK Inventory #40:
- Workflow run: https://github.com/keeyx666/Native-Project/actions/runs/50489480848
- Artifact ID: `17310272117`
- Models: `arm.model`, `arm_cap.model`, `arm_half.model`, `thigh_long.model`, `thigh_middle.model`, `thigh_short.model`, `facial.model`, and `facial2d.model`.

## Independent format reference

The public `pes-model-blender` format notes describe the MODEL global section table, StructArray records, Section 0 bone matrices/groups, Section 1 geometry/vertex/face descriptors, Section 4 mesh references, and Section 5 bone-name strings:
https://github.com/the4chancup/pes-model-blender/blob/master/format.txt

Its reference parser reads the documented PC format as little-endian. The KeeyX release samples instead validate with big-endian fields: the magic is `MODEL\0\0\0`, the section-array offset at byte 8 is 16, the version at bytes 14–15 is 19, and the section table resolves to 11 sections. The implementation in this phase is an independent Big Endian structural probe; it does not copy the reference parser.

## Validation method

The new `tools/pes_model/pes2018_model_structarray_probe.py` checks:
1. MODEL v19 header and 11-entry global section table.
2. Section 5 bone-name offset records and NUL-terminated names.
3. Section 0 bone matrix records and local bone-group ID lists.
4. Section 1 geometry records, vertex-set and vertex-field descriptors, and every declared data-buffer boundary.
5. Section 1 face descriptor, triangle index buffer bounds, and every face index against the geometry's vertex count.
6. Section 4 mesh-to-geometry and mesh-to-bone-group references.
7. Skinning descriptor pairing, finite nonnegative weights, weight sums within 0.98–1.02, and positive-weight bone indices within the mesh's local bone group.

All offsets are resolved from their documented StructArray-relative bases. Buffer limits are checked against the next section boundary rather than merely the end of the file.

## Results from local validation against artifact #40

| Model | Bones | Meshes/geometries | Vertices per geometry | Triangles per geometry |
|---|---:|---:|---|---|
| arm.model | 16 | 1 | 1,142 | 1,840 |
| arm_cap.model | 16 | 1 | 1,142 | 1,840 |
| arm_half.model | 14 | 1 | 714 | 1,184 |
| thigh_long.model | 7 | 1 | 544 | 940 |
| thigh_middle.model | 7 | 1 | 878 | 1,596 |
| thigh_short.model | 7 | 1 | 1,488 | 2,676 |
| facial.model | 33 | 3 | 1,374; 134; 40 | 2,690; 104; 46 |
| facial2d.model | 0 | 1 | 1,374 | 2,690 |

Every listed geometry passed vertex-buffer bounds, face-buffer bounds, and face-index range checks. All skinned geometries had matching bone-index and bone-weight fields; all weights were finite and nonnegative, sums were within the tested tolerance, and weighted local bone IDs resolved inside their mesh bone groups. `facial2d.model` has no skinning fields and no bone table, as expected for this sample.

Weight-sum ranges observed:
- arm / arm_cap: 0.999981–1.000000
- arm_half: 1.000000–1.000000
- thigh_long / thigh_middle: 1.000000–1.000000
- thigh_short: 0.999901–1.000000
- facial geometries: 1.000000–1.000000

## Interpretation boundary

This is the first validated structural identification of actual vertex attributes, face indices, and local skinning references in these eight sample models. It is not yet a production exporter or renderer integration. Material shader interpretation, texture binding, coordinate-system validation against a visual reference, animation deformation, and runtime performance remain unverified. No GLB export or Android renderer hookup is included in this phase.

## CI

The new probe has been connected to `.github/workflows/pes2018-cpk-release-inventory.yml`. The local run against the downloaded #40 artifact passed all eight models. CI confirmation of the new probe is pending after the workflow update commit `98239c98eef8cb556db6035e86763a6237a0ffbf`.
