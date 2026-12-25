# PHASE387 — PES18 Face-Skeleton Versioned Source Gate

Date: 2026-12-25  
Repository: keeyx666/Native-Project  
Working branch: KeeyX-PES-New

## Why this phase exists

PHASE386 established that 31 distinct face-specific skf_* names used by the dt36 face MODEL palettes are absent from the exact PES18 Xbox 360 dt32 body.skl. The next question is whether those names identify a separate face rig or whether the body skeleton was expected to contain them.

This phase compares the missing names against the existing legacy face.skl audit records. It does not substitute that legacy skeleton into the PES18 model pipeline.

## Exact name-family correspondence

The dt36 batch crosswalk found these 31 missing face-specific names:

- skf_brow_i_l, skf_brow_i_r
- skf_brow_o_l, skf_brow_o_r
- skf_cheek_l, skf_cheek_r
- skf_cheek_s_l, skf_cheek_s_r
- skf_doublechin
- skf_eyelid_b_l, skf_eyelid_b_r
- skf_eyelid_t_l, skf_eyelid_t_r
- skf_glabella, skf_jaw
- skf_lip_b_c, skf_lip_b_l, skf_lip_b_r
- skf_lip_s_l, skf_lip_s_r
- skf_lip_t_c, skf_lip_t_l, skf_lip_t_r
- skf_lip_volume
- skf_nasolabialfold_t_l, skf_nasolabialfold_t_r
- skf_nose, skf_nosewing_l, skf_nosewing_r
- skf_orbicularisoculi_b_l, skf_orbicularisoculi_b_r

All 31 exact strings appear in the supplied Body Global Model v11 face.skl name table recorded by PHASE214. PHASE215 also maps a 33-bone facial.fmdl embedded palette by exact name to that same 49-record face.skl; the other two shared names are sk_neck and sk_head.

The additional dt36 helper dsk_hair is not part of that 31-name face-specific set and is also absent from the PES18 body.skl.

This exact name correspondence strongly suggests that the dt36 facial meshes expect a separate face-bone namespace or a combined face/body rig. It does not prove that the old face.skl is the correct source for these PES18 assets.

## Legacy face.skl evidence — comparison only

The old audited file is:

- Source path: Assets/pes16/model/character/common/face.skl inside the separate New Body Global Model v11 comparison archive.
- Size: 3,409 bytes.
- SHA-256: 869d1c481cd311444734e91764c9713f52fe994db5eb616b416dfe8793e2c11b.
- Header: magic 12, 49 records, 56 bytes per record.
- PHASE214 found all names non-empty, parent indices in range, no parent cycles, and finite 12-float transform payloads.
- Topology: 45 records have parent -1 and four records have non-root parent indices.
- PHASE215 reports 33 facial.fmdl embedded bones, 4 skinned meshes, 1,600 skinned vertices, valid active influence resolution by exact name, and all 33 names occurring exactly once in this 49-record face.skl name table.

Important limitation from PHASE215: the FMDL embedded hierarchy and SKL parent-index table are not identical. The recorded name mapping is not a license to copy parent indices or reuse transform matrices without an independent same-version check.

## Why the legacy face.skl is not promoted

- The file comes from a separate Body Global Model v11 comparison archive, not from the pinned PES18 dt32–dt36 CPK source.
- The archive path contains Assets/pes16, but path labels alone do not establish the version of every member.
- PHASE340 proved that the Body Global v11 archive's body.skl member is byte-identical to a PES21 175-bone body.skl reference despite its legacy PES16 path. This demonstrates why the packaging path cannot be used as version proof.
- PHASE259 describes PES2021 face.skl, face_anim_skel.ask and face_render_skel.ask evidence. Those are useful later-version references, not direct PES18 X360 extraction.

The legacy face.skl therefore remains a name-family comparison reference only. It is not copied, aliased, or used to fabricate missing PES18 joints, parent links, or inverse-bind matrices.

## Current PES18 base-release source coverage

Across the pinned dt32–dt36 base CPK inventory:

- dt32 contains the exact body.skl entry used in PHASE386.
- dt33, dt34 and dt35 do not provide a separate face.skl in their parsed CPK directory inventories.
- The 1,670 nested dt36 face CPKs contain MODEL/MTL/DDS/XML entries but no .skl entries.

This rules out a separately named face.skl inside the scanned dt32–dt36 base-release directory tables. It does not rule out a rig embedded in MODEL payload data, a skeleton/animation resource in an additional PES18 patch CPK, or another same-version archive.

## Next required evidence

1. Search the remaining same-version PES18 base/patch CPKs and legal source packages for face.skl, face animation/render skeleton assets, or an equivalent face-rig container.
2. Verify exact release/platform identity and source hashes before parsing any candidate.
3. Compare all 31 skf_* names, dsk_hair, the body-shared sk_head/sk_neck/sk_chest anchors, record indices and parent tables.
4. Preserve body SKL parentage, face SKL parentage, animation-rig parentage and render hierarchy as separate concepts until same-version evidence links them.
5. Decode at least one PES18 face animation clip and validate a known posed deformation before any skinned GLB/renderer promotion.

No source skeleton, face model, animation asset, GLB, player registry, roster entry, Android runtime asset, or .Xsave is changed by this phase. The face-skeleton and animation gates remain closed.
