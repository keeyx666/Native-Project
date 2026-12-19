# PHASE253 — PES MODEL Data-Range Fingerprints

## Source
- Decoded assets from CPK Inventory #21 artifact (ID 17309368552).
- Artifact workflow: https://github.com/keeyx666/Native-Project/actions/runs/50487466569
- Eight decoded `.model` files were independently processed with byte-range hashing and Shannon entropy.

## Observed layout
For each file, the six 32-bit big-endian values at header words 10–15 form monotonically increasing in-file boundaries. They divide each file into seven positional ranges. This is a byte-level observation only; the range labels do not imply geometry semantics.

| File | Main range length | Trailing range lengths |
|---|---:|---|
| arm.model | 98,160 | 12, 12, 76, 288, 164 |
| arm_cap.model | 98,160 | 12, 12, 76, 288, 164 |
| arm_half.model | 61,700 | 12, 12, 76, 252, 168 |
| thigh_long.model | 51,684 | 12, 12, 76, 112, 160 |
| thigh_middle.model | 83,676 | 12, 12, 76, 112, 168 |
| thigh_short.model | 141,396 | 12, 12, 76, 112, 160 |
| facial.model | 140,268 | 92, 96, 284, 608, 204 |
| facial2d.model | 54,860 | 12, 12, 72, 12, 160 |

## Cross-file observations
- All eight files have the same seven-range positional pattern.
- The large second range has high byte entropy (about 6.79–7.09 bits/byte), unlike the short trailing ranges.
- `arm.model` and `arm_cap.model` share the same header boundaries and all trailing-range hashes, but their large second-range hashes differ. This suggests a shared structural envelope with distinct main payloads; it does not prove that the payload is vertex data.
- The thigh models also share the trailing range lengths 12, 12, 76, 112, followed by a size-dependent final range. Their large second ranges differ.
- The facial files have a different trailing-range size pattern from the body/limb files.

## Reproducibility
Added `tools/pes_model/pes2018_model_range_fingerprint.py`. It emits per-range offsets, lengths, hashes, entropy, alignment, and byte previews. It does not label ranges as vertex/index/skin data.

## Remaining unknowns
No decoded schema yet identifies vertex attributes, index width/topology, submesh boundaries, material slots, skin weights, bone indices, or transform convention. The renderer remains unchanged; no GLB export or runtime model integration is authorized by this phase.
