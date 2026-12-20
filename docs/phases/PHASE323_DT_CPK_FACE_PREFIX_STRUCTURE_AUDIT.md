# PHASE323 — DT CPK FACE Prefix Structure Characterization

## Scope
FACE DT CPK only: `eye_occlusion.dds` and `face_normal.dds`. The probe archive's raw nested CPK bytes were read without modification. Every examined raw CPK entry range was checked against its extracted member. No Body Global, no prefix stripping/reordering, no speculative decoding, and no GLB export.

## Results

| Texture family | Prefixes observed | Prefix lengths | Unique prefix hashes |
|---|---:|---|---:|
| `eye_occlusion.dds` | 6 | 4096: 6 | 6 |
| `face_normal.dds` | 27 | 4096: 20; 8192: 7 | 27 |
| **Total** | **33** | | **33** |

- All 33 prefixes have distinct full SHA-256 hashes; no repeated prefix was found within these samples.
- No known DDS, CPK, WESYS, PNG, JPEG, or ZIP signature was found in the inspected prefix regions.
- Ten byte pairs satisfy the zlib CMF/FLG header check (one in eye occlusion, nine in face normal). Probing each candidate as a zlib stream returned a zlib error; none decoded to a complete stream.
- The 33 raw CPK entry ranges still match their extracted members exactly.

## Interpretation

The prefixes are entry-internal and sample-specific in this probe. The tested signatures do not identify a known nested container or a directly decodable zlib stream. This is not proof of encryption, nor proof that the bytes are padding. They may be proprietary metadata or another opaque structure; the available evidence does not distinguish these possibilities.

The zlib-like byte pairs are only candidate signatures, not confirmed compressed payloads. No candidate was repaired, truncated, reordered, or fed into the texture decoder.

## Verification
- Helper: `tools/pes_model/dt_cpk_face_prefix_structure_audit.py`
- Tests: `tools/pes_model/tests/test_dt_cpk_face_prefix_structure_audit.py`
- Local tests: **4/4 passed**.
- Probe audit: **33/33 raw CPK entry ranges matched extracted members**.
- CI: pending post-push check; no CI success is claimed.

## Gate and next work
FACE texture decoding remains blocked pending a documented interpretation of the opaque prefix and successful complete WESYS decode. After this FACE gate, continue the asset inventory by families: pitch/field, kits and clothing, shorts, socks, boots, and remaining player equipment. Keep each family on its own source-byte and format audit before conversion or rendering.
