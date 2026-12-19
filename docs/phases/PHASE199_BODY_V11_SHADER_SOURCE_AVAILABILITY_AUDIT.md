# Phase 199 — Shader Source Availability and Material Slot Audit

## Repository inspection
The current `main` tree was inspected for Filament material packages, shader source files, SPIR-V assets, and standalone shader definitions. No `.filamat`, `.material`, `.shader`, `.glsl`, `.spv`, `.fsh`, or `.vsh` files were found in the repository tree.

The Android project therefore does not currently contain a verified PES shader implementation that can establish the meaning of Body v11 FMDL texture channels.

## FMDL evidence
The FMDL parser reads and exposes:
- shader identifier string;
- technique identifier string;
- material-instance name;
- texture slot label;
- referenced texture filename and directory.

Those are source identifiers and references. They are not, by themselves, definitions of shader math or channel semantics. The earlier basename cross-check remains the only confirmed mapping from Body v11 material references to files in the supplied archive.

## Decision
Do not map `bsm`, `nrm`, `srm`, or `trm` to Filament parameters based only on suffixes or visual appearance. A material slot label can be recorded exactly, but its shader behavior remains unresolved until a matching shader definition or controlled reference render is available.

## Next evidence needed
1. Extract shader/technique/slot tuples from every parsed FMDL material instance.
2. Group tuples by shader and technique to identify repeated material families.
3. Compare those identifiers against a matching PES shader/material reference source or a known-good render.
4. Measure each texture's per-channel and alpha distributions before any channel packing conversion.
5. Build one controlled Filament material only after the semantic mapping is evidenced.

## Integration boundary
No Filament material was created or modified, no source texture was copied into the app, and no player model was assembled or assigned to Master League. No APK or `.Xsave` was modified.
