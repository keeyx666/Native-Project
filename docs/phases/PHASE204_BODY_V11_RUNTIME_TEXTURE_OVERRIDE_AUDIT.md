# PHASE204 — BODY V11 RUNTIME TEXTURE OVERRIDE SOURCE AUDIT

Date: 2026-12-19
Branch: main
Scope: inspect the supplied Body Global Model v11 package for evidence that binds Skin_Occ arm/hand/thigh materials to their live Base textures.

## Outcome

**Runtime Base binding remains unverified. Do not implement a guessed texture mapping.**

The supplied archive contains model/package assets, but no separate runtime character material modifier source was found in its text/config inventory.

## Package-local evidence

1. The package XML is `common_package.fpk.xml`.
2. Its `Entries` list contains 72 members: 64 FMDL files, 7 SKL files, and 1 BIN file.
3. The XML `References` element is empty.
4. The only standalone text/config-like files in the extracted archive are:
   - `common_package.fpk.xml`
   - `PES.RU/Our social networks.txt`
5. No standalone XML, JSON, INI, CFG, Lua, or text file in the supplied archive contains a MaterialModifier2 definition or an explicit arm/hand/thigh Base texture assignment.
6. The sourceimages directory contains `thigh_1_bsm.ftex` through `thigh_6_bsm.ftex`, but their presence only proves that six candidate texture assets are packaged. It does not identify which mesh or player variant selects each one.
7. Skin_Occ arm/hand/thigh material instances continue to declare normal/specular/translucent slots without a Base slot in their FMDL records.

## External reference cross-check

- The PES FMDL reference parser documents material-instance texture assignments as FMDL records and shows how a mesh references its material instance. This supports the package-local parsing method; it does not reveal runtime overrides outside the package.
- The supplied archive's manifest is a package membership list, not a runtime shader/material-modifier table.
- Generic tutorials and community examples showing a Base_Tex_SRGB slot are not sufficient to identify the exact live override for this Body v11 revision.

## Explicitly not established

The following remain unknown:
- exact Base texture for each arm/hand Skin_Occ material instance;
- exact selection logic among thigh_1_bsm ... thigh_6_bsm;
- whether a MaterialModifier2 override is applied to all player body variants or only a subset;
- whether a player-specific face/body package supplies a separate override.

## Engineering decision

- Keep Skin_Occ Base texture binding as an unresolved runtime input.
- Do not substitute accessory_bsm, dummy_black_bsm, zero.dds, or any thigh texture by filename proximity.
- Do not infer per-player texture selection from the existence or numbering of texture files.
- Preserve UV0/UV1 layout established in Phase 203.
- No source shader, material, model, GLB, Android runtime, APK, or .Xsave data was changed.

## Next required evidence

A separate source package or runtime configuration from the same game/mod revision is required: specifically the file(s) that define character material modifiers or player body texture selection. Once supplied, trace each override to the corresponding FMDL material instance and confirm the resolved texture path before implementing the binding.
