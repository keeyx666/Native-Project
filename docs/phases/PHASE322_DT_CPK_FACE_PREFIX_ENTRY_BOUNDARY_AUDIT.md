# PHASE322 — DT CPK FACE Prefix / Entry-Boundary Audit

## Scope and safeguards
- FACE DT CPK targets only: `face_normal.dds` and `eye_occlusion.dds`.
- Original CPK and extracted assets were read only.
- No Body Global reference, no prefix stripping/reordering, no experimental decode, and no GLB export.
- Source: the 66 MB `keeyx-face-cpk-probe.zip` used in PHASE320–321.

## Verified results

Each target's declared raw CPK byte range was re-read directly from `nested-cpk-source/` and compared byte-for-byte with its extracted member.

| Family | Entries | WESYS header offsets | Raw CPK ranges equal extracted bytes |
|---|---:|---|---:|
| `eye_occlusion.dds` | 29 | 4096: 6; no WESYS header: 23 | 29/29 |
| `face_normal.dds` | 29 | 0: 2; 4096: 20; 8192: 7 | 29/29 |
| **Total** | **58** | **0: 2; 4096: 26; 8192: 7; absent: 23** | **58/58** |

Additional observations:
- CPK `file_offset % 4096` is `0` for 30 entries and `2048` for 28 entries. Thus WESYS offsets 4096/8192 are not simply the CPK entry-start alignment offset.
- Across these 58 audited manifest entries, the gap from the nearest preceding audited manifest entry ranges from 0 to 1973 bytes. This is a manifest-neighbor measurement, not a claim about every physical CPK record or all CPK padding.
- Since every extracted member equals the raw CPK slice beginning exactly at its manifest `file_offset`, bytes before an internal WESYS header are physically part of that logical entry's stored byte range. They were not added by extraction and are not located before the declared CPK entry start.

## Interpretation / limits

PHASE322 establishes the **location** of the prefix: it is embedded within the stored logical CPK entry. It does **not** establish the prefix's semantic role. Evidence cannot yet distinguish a format header, embedded sub-container, padding, opaque payload, or another layer. High entropy is not proof of encryption.

The 23 `eye_occlusion.dds` entries without a WESYS header remain included in the 29-entry raw-range audit; no header offset is guessed. No leading bytes were removed or reinterpreted.

## Local verification

- Helper: `tools/pes_model/dt_cpk_face_cpk_prefix_boundary_audit.py`
- Tests: `tools/pes_model/tests/test_dt_cpk_face_cpk_prefix_boundary_audit.py`
- Local tests: **4/4 passed** (exact embedded prefix, raw-range mismatch rejection, no-WESYS handling, out-of-bounds rejection).
- Full probe audit: **58/58 raw CPK ranges matched extracted bytes**.
- GitHub Actions: requires post-push verification; local tests are not CI success.

## Gate / next step

Texture decoding and GLB remain blocked. Next, correlate embedded prefix bytes across FACE entries and inspect their internal structure against CPK/DT metadata without modifying source bytes. Preserve the raw entry as canonical input until the prefix's meaning is demonstrated.
