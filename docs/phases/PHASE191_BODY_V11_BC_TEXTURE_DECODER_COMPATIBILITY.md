# Phase 191 — Body v11 BC Texture Decoder Compatibility

## Scope
A decoder compatibility check was performed against the 17 FTEX assets in the supplied `New.Body.Global.Model.v11.zip`. This phase does not add decoded textures to the Android app and does not bind textures to materials.

## Decoder evidence
The independent PES 2021 importer at GameplayFootball revision `efd50d91c71947ab85974ddccbf224514eeab32f` identifies the observed pixel-format IDs as:
- 2: DXT1 / BC1
- 4: DXT5 / BC3
- 11: BC7

The upstream importer converts these to DDS, using legacy DXT FourCC for BC1/BC3 and the DX10 DDS extension for BC7. Pillow's DDS reader was exercised against the first mip of every Body v11 FTEX after expansion using the Phase 190 container layout. The reader accepted all 17 images at the dimensions recorded in their FTEX headers.

## Result
- FTEX files whose first mip was accepted by the DDS image decoder: **17/17**
- Formats covered: **BC1, BC3, BC7**
- No format-specific decoder rejection was observed in this compatibility pass.

## Important limitation
This confirms that the decoded first-mip byte streams can be interpreted by the selected DDS image decoder. It is not yet a visual quality review and does not validate channel semantics (base colour, normal, specular/roughness, transparency), colour space, UV orientation, or shader expectations. The 152-mip container/decompression validation remains the Phase 190 result; this phase's image-decoder check was limited to each file's top mip.

The FMDL parser already extracts embedded material instances, texture slot names, and texture file/directory references for structural checks, but the existing report does not yet emit a full cross-file binding table. The next gate is to export that mapping for the actual player package and verify each referenced FTEX against its material slot before producing textured GLB assets.

## Integration status
No PNG/DDS was added to app assets. No FMDL material was assigned to a GLB. No player was registered in Master League. No APK or `.Xsave` was modified.

## Reproducibility note
The decoder compatibility pass used the Phase 190 expanded mip payloads and DDS header mapping documented by the cited upstream importer. This report records the result; it does not claim that the Android runtime's Filament renderer has been tested with these textures.
