# PHASE392 — PES18 content.rar Per-Player Face CPK TOC Audit

Date: 25 December 2026
Repository: keeyx666/Native-Project
Working branch: KeeyX-PES-New
Source Release: leeyx-body-v11
Source archive: content.rar

## Purpose

This phase checks the per-player face CPKs nested inside verified PES18 STFS package index 16. The objective is to find separately named face skeleton, animation skeleton, or animation clip resources that would not be visible in a root CPK TOC.

This phase reads container headers and directory TOCs only. It does not extract or semantically decode player model, material, or texture payloads, and it does not approve any production asset.

## Source and provenance

The seven Release parts were reassembled in order and checked against the split metadata:

- content.rar size: 11,761,530,964 bytes
- content.rar SHA-256: da6ed76cc5e195fd83ffea07f60d49c9255abe9b8f1a8e880bd129981788e6ad
- All seven part sizes and SHA-256 digests matched the live Release manifest.
- The complete RAR5 integrity test passed.

All 36 outer STFS packages passed the size/CRC gate and STFS Title ID/layout/block validation. The root CPK TOC pass parsed 35 of 36 inner CPKs; package index 3 remains unresolved because its CPK UTF packet could not be decoded. That package is not counted as a negative match.

## Root TOC result

Across the 35 successfully parsed root CPK TOCs:

- Exact path matches containing dt13: 0
- Root entries with skeleton/animation extensions or names: 145
- Those 145 entries consist of stadium/staff/cameraman/steward/coach movement or skeleton resources, plus one body.skl in root package index 5.
- Root nested CPK path count: 4,890
- Package index 16 is 16-ELITTEE_SOOCCER.cpk, size 1,439,908,184 bytes, SHA-256 526136a125954f63d6e122ad506158cb0ba63e9fd936fb609ac54c781d797571.

The root path search is scoped to 35 usable TOCs. Package index 3 remains unresolved.

## Nested per-player face CPK result

Workflow run: 51745289968
Source commit: c9917e8580dc6e8fc1ff7c17ec379fc7bf320f25
Artifact ID: 17832826238
Artifact SHA-256: 40ca4b7a9d7f3593f6f985273bee57461f66969fbbc762de2c0aa94568235911

Parent CPK identity was re-verified before child reads:

- Parent: 16-ELITTEE_SOOCCER.cpk
- Size: 1,439,908,184 bytes
- SHA-256: 526136a125954f63d6e122ad506158cb0ba63e9fd936fb609ac54c781d797571
- CPK mode: 5
- ContentOffset: 67,584
- CPK EnableFileCrc: enabled

The parent CPK was streamed once through the STFS reader; touched STFS data blocks were SHA-1 checked and the complete parent CPK SHA-256 matched the pinned value. Child CPK TOCs were then read from the verified local parent file. Every CPK FileOffset was resolved through the parent ContentOffset with explicit child/file bounds.

Results:

| Measure | Result |
|---|---:|
| Expected per-player face CPKs | 983 |
| Child CPK TOCs parsed | 983 |
| Partial child TOCs | 0 |
| Failed child TOCs | 0 |
| Skipped child TOCs | 0 |
| Skeleton/animation path matches | 0 |
| Nested child CPKs inside face CPKs | 0 |
| Directory metadata bytes read | 2,827,716 |
| Configured TOC read budget | 268,435,456 bytes |

Aggregate extension counts across the 983 face child CPKs:

| Extension | Entries |
|---|---:|
| .dds | 12,588 |
| .model | 4,441 |
| .mtl | 3,086 |
| .xml | 1,153 |
| .exe | 60 |
| .png | 15 |
| .db | 12 |
| .dat | 7 |

No child directory table included .skl, .ask, .frig, .gani, .mtar, .mot, .anim, or .anm; no path matched the face skeleton/animation tokens used by the scanner. All 983 child CPKs had usable directory TOCs.

## Interpretation and limits

This establishes that the 983 per-player face CPKs in this community Release package do not carry separately named skeleton or animation sidecar files in their directory TOCs. The CPKs contain per-player model, material, texture, XML, and small auxiliary entries.

It does not prove that the face rig, skin palette, bone names, or animation-related data are absent from the .model binary payloads. The .model entries have not yet been extracted, decompressed, structurally parsed, or compared to the PES18 body skeleton. Nor does this result resolve the one root package whose TOC remains unreadable.

Child CPK per-entry CRI File CRC values were not recomputed in this metadata-only scan. The full parent CPK SHA-256 was verified, and every STFS block touched during its sequential materialization was SHA-1 checked.

## Next bounded investigation

1. Select a face CPK by exact path (initial sample: common/character0/model/character/face/real/100013.cpk).
2. Enumerate its exact .model, .mtl, .dds, and .xml entries from the child TOC.
3. Extract one or more face model payloads with per-entry CPK File CRC validation when enabled, supported CRILAYLA decoding, and strict WESYS decoding.
4. Validate the decoded MODEL header and structural records. Specifically inspect whether geometry, material sections, bone palette/weights, or skeleton references are embedded in the model data.
5. Do not reuse the separate legacy face.skl or PES2021 skeleton records to fill missing PES18 data.
6. Only after a model/skeleton mapping is proven should a representative player face be posed and validated against the body rig.

## Production gate

This phase changes no player mapping, GLB, Android asset, APK payload, roster entry, or .Xsave. The PES18 face skeleton, animation-track, posed-deformation, and production-asset gates remain closed pending payload-level validation.
