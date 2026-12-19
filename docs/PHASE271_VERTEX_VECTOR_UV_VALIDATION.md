# PHASE271 — Vertex Vector and UV Sanity Checks

## Basis

PHASE270 established that the eight selected release models use a valid MODEL v19 Big Endian section/StructArray layout and that their geometry, face indices, mesh pointers, bone groups, and skinning weights pass structural validation.

The downloaded CI #41 artifact permitted direct inspection of the arm vertex streams. For `arm.model`, field type 2 decodes as finite XYZ positions; field type 3 decodes as unit-length normal vectors; field types 15 and 16 decode as unit-length tangent-space vectors; and field type 7 decodes as finite two-component UV values. Reading these streams as little-endian yields implausible/non-finite values, while big-endian gives coherent ranges and unit vector magnitudes.

## New checks

The probe additionally:
- Requires position/normal/tangent/bitangent vector fields (types 2, 3, 15, 16) to use the observed triple-float32 format.
- Rejects non-finite vector components.
- Checks normal/tangent/bitangent magnitudes within 0.002 of unit length.
- Checks observed UV type 7 / double-float32 data for finite values and records its min/max.
- Reports vector component bounds and magnitude ranges in `model-structarray-probe.json`.

## CI verification

CI CPK Inventory #42 completed successfully on main at commit `3be173fabbd73d7f4c7d621a14e200cc04a49256` (run [50490320133](https://github.com/keeyx666/Native-Project/actions/runs/50490320133)). Its uploaded artifact `pes2018-cpk-inventory` (artifact ID `17310955258`) contains the updated report. The report has top-level `validated: true`; all eight model entries are validated and include per-geometry `vector_stats` and `uv_stats`.

## Scope and remaining work

These results establish format/data-integrity checks only. They are not visual proof that the model is oriented, scaled, textured, or shaded correctly, and they do not establish Android renderer readiness.

The artifact's candidate extraction includes two material files. The decoded `body.mtl` references `model/character/body/skin_nrm.dds`, but that texture is not present in this candidate artifact. The next investigation must trace the referenced texture and related material/texture assets through the release CPK inventory, then validate mesh appearance and coordinate conventions separately.
