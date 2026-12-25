# PHASE379 — PES18 Basic_CNSR source material and DDS conversion gate

Date: 2026-12-24
Branch: \`KeeyX-PES-New\`
Source CPK: \`dt32_x36.cpk\`
SHA-256: \`4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b\`

## Scope

Add a repeatable, read-only converter for the PES18 playersuit source material:

- MTL: \`common/character1/model/character/parts/playersuit/playersuit.mtl\`
- Shader: \`Basic_CNSR\`
- Samplers: \`DiffuseMap\`, \`NormalMap\`, \`RoughnessMap\`, and \`SpecularMap\`
- Textures: \`playersuit_bsm.dds\`, \`playersuit_nrm.dds\`, \`playersuit_rgm.dds\`, and \`playersuit_spe.dds\`

The converter uses the existing bounds-checked CPK/WESYS reader. It validates the MTL/XML, requires the exact four sampler roles and material-local paths, validates every declared sRGB flag as a literal 0/1 value while preserving omissions, and checks each complete declared DDS mip payload, retains the decoded original DDS files, and decodes the top mip of DXT1/DXT5 into RGBA8 PNG previews. Source sampler attributes and material states are retained in a JSON report with hashes.

## Material semantics boundary

This phase proves source conversion, not shader equivalence. The four source maps stay distinct. Every sampler's source sRGB value is preserved exactly, without deriving color space from the sampler name. The PES18 playersuit MTL explicitly sets RoughnessMap to sRGB=1; the converter retains that value rather than forcing the conventional linear assumption. Any omitted sRGB attribute remains omitted. No guessed channel packing or mapping of SpecularMap/RoughnessMap to glTF metallic-roughness is performed. A Filament Basic_CNSR-equivalent material remains a later renderer task.

## Tests and workflow

Eleven focused tests cover DXT1 opaque/transparent decoding, DXT5 alpha decoding, complete mip accounting, PNG CRC/scanline validation, invalid DDS rejection, exact Basic_CNSR sampler mapping, path traversal rejection, and wrong-shader rejection. The PES18 core CPK census workflow compiles and runs the converter tests, executes the converter on the pinned dt32 CPK, and uploads the MTL, decoded DDS files, PNG previews, and conversion report as an Actions artifact.

## Production boundary

This converter does not replace the rest-pose diagnostic GLB, create a production player GLB, add a player identity, modify the player registry/roster, or touch Android production assets. Complete face/hair/head/boots pairing, PES18 render-parent and helper-bone evidence, original animation decoding, posed deformation, and Filament device validation remain open gates.

## Integration note — KeeyX-Claude, 25 December 2026

This phase record is selectively mirrored from `KeeyX-PES-New`; its sources are the pinned direct PES18 Release CPK assets identified in the phase. The phase report and source-run artifact IDs are retained as provenance, not claimed as new target-branch results. Only the dedicated CI workflow runs on `KeeyX-Claude` can establish a fresh reproduction here. No source archive, extracted user game image, split archive, third-party patch, or unverified payload has been imported by this integration. The evidence remains diagnostic/read-only: it does not authorize production GLB/APK, player registry, roster, or career-save changes.
