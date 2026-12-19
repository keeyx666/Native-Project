# PHASE234 — CPK Probe Artifact Coverage and Texture Payload Boundary

## Scope
Inspected the locally available `keeyx-face-cpk-probe.zip` (33 MB), its `cpk-probe.json`, and extracted face texture files. This is the available probe artifact, not a complete copy of the original release or all source CPKs.

## Artifact coverage
- ZIP contains 403 entries: one probe JSON plus 402 extracted asset files.
- Probe JSON contains 111 CPK chunk records.
- The ZIP's extracted paths are per-player face assets under `common/character0/model/character/face/real/<id>/`.
- No extracted path contains `face/common/` or the filename `face_eyelash.dds`.
- The artifact does not include a complete source-release CPK inventory or a complete TOC listing for every CPK in the release.

Therefore, the absence of the shared eyelash file in this artifact cannot be generalized to the complete release. The next step requires the original release archive or a complete CPK/TOC manifest, not further searching this same partial artifact.

## Raw texture inventory from extracted files
The extracted tree contains 29 normal maps and 29 eye-occlusion textures.

### Normal maps
- Sizes range from 282,915 to 301,715 bytes; all 29 sizes are distinct.
- Exactly two files (IDs 3214 and 881) begin with the known 16-byte WESYS signature.
- The remaining 27 have distinct non-WESYS first-eight-byte prefixes.
- None begins with standard DDS magic at offset zero.

### Eye-occlusion textures
- Sizes range from 3,684 to 5,953 bytes; 25 distinct sizes.
- All 29 have distinct first-eight-byte prefixes.
- None begins with the known WESYS signature or standard DDS magic at offset zero.

These observations establish payload diversity but do not identify compression, encryption, or an internal texture format.

## CPK metadata conclusion
The inspected per-player TOC entries mark these texture files as not CPK-compressed and report matching stored/extracted sizes. The current probe artifact does not provide a complete release-wide TOC inventory. The file-level payload format remains unresolved.

## Next required input
To proceed without guessing, obtain one of:
1. The complete original release ZIP/7z containing the CPK archives, or
2. A complete CPK TOC/manifest export with paths and entry metadata for the common face assets.

With that source, search the exact shared path `model/character/face/common/face_eyelash.dds`, inspect the source entries for normal/eye-occlusion files, and compare file-level metadata with the known-good diffuse/specular textures.

## Safety of conclusions
No speculative XOR, decryption, or byte-shift transform was attempted. No placeholder texture was substituted. No production decoder or runtime asset was changed.
