# Phase 201 — PES Character Shader Evidence Cross-Reference

## Scope
Cross-reference the exact shader/technique identifiers discovered in Phase 200 against external PES shader references. This is a source-evidence audit only. No shader code was copied into KeeyX and no Filament material was implemented.

## Sources inspected
1. FoxKit PES19 Unity shader sources, repository `youarebritish/FoxKit`, commit `8fa6fea83d1b3fc959a12b3b71ceff38c5fede88`:
   - `pes3DDF_Skin_Occ.shader`
   - `pes3DDF_Blin.shader`
   - `pes3DDF_Uniform.shader`
   These are useful reference implementations, but are simplified Unity surface shaders and should not be treated as a byte-for-byte implementation of the PES 2021 renderer.
2. GodotFootball PES 2021 character shading reverse-engineering report, repository `zocram4cc/GodotFootball`, commit `6562646f61864192906776b6e28750e8717ea828`:
   - `docs/re/pes-re-shaders.md`
   The report documents its evidence method (DXBC extraction/disassembly, Lua shader/technique tables, FMDL census and read-only live MaterialModifier2 inspection). Its OBS/INF labels are retained as the source author's classifications; they are not independent KeeyX device validation.

## Direct matches to Phase 200 families

| Phase 200 FMDL shader / technique | External reference match | Evidence status |
|---|---|---|
| `pes_3ddf_skin_occ` / `pes3DDF_Skin_Occ` | FoxKit `pes3DDF_Skin_Occ.shader`; GodotFootball maps technique to `pes3ddf_skin_occ` | Exact name match; GodotFootball reports skin limb shader behavior |
| `pes_3ddf_uniform` / `pes3DDF_Uniform` | FoxKit `pes3DDF_Uniform.shader`; GodotFootball section 3.2 | Exact name match; socks-specific texture/UV behavior documented by GodotFootball |
| `pes_3ddf_basic_color` / `pes3DDF_Blin` | FoxKit `pes3DDF_Blin.shader` | Exact name match for base Blin only; do not assume every Blin variant is identical |
| `pes_3ddf_sleeve` / `pes3DDF_Sleeve_NC` | GodotFootball technique routing and section 3.1 shared shirt/collar/sleeve/pants family | Technique match; the report says sleeve differs in marking block and parameter registers |
| `pes_3ddf_pants_nb` / `pes3DDF_Pants_NB_NC` | GodotFootball technique routing and section 3.1 shared family | Technique match; pants has its own parameter packing and marking behavior |
| `pes_3ddf_shirt_nb` / `pes3DDF_Shirt_NB_NC` | GodotFootball technique routing and section 3.1 | Technique match, but this exact technique was not a separate Phase 200 top family |
| `pes_3ddf_sleeve_inner` / `pes3DDF_SleeveInner_NrmUV_NC` | GodotFootball technique routing and section 3.3 | Technique match; Normal and SRM use UV1 in that report |
| `fox_3ddf_glass` / `fox3DFW_Glass_LNM` | No matching detailed source inspected in this phase | Unresolved |
| `pes_3ddf_eye` / `pes3DDF_Eye` | GodotFootball section 3.9 | Technique match and role table documented, but Phase 200 has only two instances |
| `pes_3ddf_collar` / `pes3DDF_Collar` | GodotFootball technique routing / section 3.1 | Technique match within shared cloth family; preserve collar-specific UV/parameter differences |

## Material facts supported by inspected sources

### Skin limbs: `pes3DDF_Skin_Occ`
The GodotFootball report identifies the limb material's texture roles as:
- Base texture on UV0.
- Normal texture on UV0.
- SRM texture on UV0, with R used for specular and G for roughness.
- Translucency texture on UV0, with G used for translucency.
- Dirty texture on UV0, used as a dirt/sweat mask.

It also reports that `pes3ddf_skin_occ` and `pes3ddf_skin` have byte-identical pixel-shader bodies in the inspected PES 2021 build. This does not prove all game versions or all Body v11 assets share identical runtime parameters.

FoxKit's simplified Unity shader independently exposes Base, Normal, Specular, Translucent and Dirty properties, and explicitly performs a normal-map channel rearrangement before Unity's normal unpack. That is corroborating slot evidence, not a substitute for the PES 2021 DXBC equations.

### Generic Blin: `pes3DDF_Blin`
FoxKit's simplified shader exposes Base, Normal and Specular. Its surface function uses Base RGB as albedo, Base alpha for gloss/alpha test, a transformed normal sample, and the red channel of the specular texture as specular. The PES 2021 report's generic arm/hand Blin section separately documents a different full-engine G-buffer path, including SRM R/G use and a material preset. Do not transplant the simplified Unity surface function directly into Filament as an exact match.

### Uniform and cloth families
The PES 2021 report describes shirt/collar/sleeve/pants as a shared but parameter-sensitive family with:
- Kit atlas and SRM on UV0.
- Normal-map and pattern texture arrays on UV1.
- Separate marking/badge/number inputs and runtime transforms.
- Distinct per-part parameter packing and back-face behavior.

For socks (`pes3DDF_Uniform`), the report gives a distinct UV layout: Base/SRM/Stain/Pattern on UV0 and Normal on UV1. It also describes stain, pattern weave, roughness/specular and material-preset handling. This is why a generic three-texture cloth material would be incomplete.

## Texture-channel evidence (source-reported, not yet revalidated on Body v11 pixels)
The PES 2021 report states a common character texture convention:
- `*_SRGB`: colour sampled from sRGB to linear.
- `*_NRM`: tangent-space normal decode uses R/A for X and G for Y, with a source-specific green inversion/normal reconstruction convention.
- SRM: R = specular intensity, G = roughness, B unused in the examined character shaders.
- TRM: G = translucency.

These claims are source-reported for the examined PES 2021 build. They must still be checked against the actual Body v11 FTEX payloads, including representative per-channel pixel statistics and a known-good reference render, before shipping a Filament mapping.

## Important compatibility cautions
1. Phase 200 strings such as `pes_3ddf_skin_occ` are FMDL shader identifiers; the technique strings such as `pes3DDF_Skin_Occ` are separate identifiers. Keep both in any material registry.
2. The source report documents runtime overrides through MaterialModifier2. FMDL slot declarations alone do not contain every final runtime binding or parameter value.
3. Cloth uses texture arrays and multiple UV sets. A 2D-only material implementation would lose important behavior.
4. Shader families with suffixes such as `_NC`, `_LNM`, `NrmUV`, and `Translucent` must remain separate until their exact technique routing and parameters are verified.
5. The Body v11 package's supplied FTEX set is not the full game texture set. The Phase 194 unmatched stems and missing runtime bindings remain unresolved.

## Next gate
Build a source-backed material registry for the exact Phase 200 instances:
- preserve shader + technique + material name + slot names + texture path;
- attach source URLs and confidence/evidence labels;
- mark unsupported parameters and runtime overrides explicitly;
- select one bounded family for controlled Filament prototype only after its textures and UV inputs are available.

No Filament material, player GLB, runtime model, APK, or save file was changed by this phase.
