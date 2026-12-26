
Date: 25 December 2026  
Repository: `keeyx666/Native-Project`  
Working branch: `KeeyX-PES-New`  
Base commit: `dcd9ce268f9db0b48e6e2ca6ab902b2edb5fa827`  
Scope: format-level parsing of previously extracted PES2018 X360 demo GANI files; no production integration

## Outcome

**PASS — an X360 GANI structural/track-descriptor parser has been implemented and exercised against three provenance-pinned PES2018 Xbox 360 GANI samples.**

**FACE ANIMATION GATE REMAINS BLOCKED.** The three samples are demo Audi yell clips from the `dt80_100U_x36.cpk` community patch overlay. They are not player-face clips and do not supply the matching face ASK/FRIG rig. This phase validates an X360 GANI byte layout only; it does not claim facial animation recovery.

Implementation:

- `tools/pes_model/pes18_x360_gani_probe.py`
- `tools/pes_model/tests/test_pes18_x360_gani_probe.py`
- CI integration: `.github/workflows/pes18-mini-patch-source-triage.yml` and `.github/workflows/test-native.yml`
- Machine-readable sample profile: `assets/pes18-x360-model-audit/x360-gani-demo-format-profile.json`

## Source provenance

The samples were obtained from the already-completed corrected PHASE391 extraction artifact, not by repeating the `content.rar` audit, the 983-child CPK TOC audit, or the player 100013 extraction.

Outer release asset:

- Release tag: `leeyx-body-v11`
- Asset: `MINI.PATCH.PES18.V1.zip`
- Size: 2,074,976,814 bytes
- SHA-256: `992fad397b15a97729b64dc69d4ae2413da05d164caa45aba91ff6e122644f2d`

Selected inner CPK:

- STFS member: `PATCH/dt80_100U_x36`
- CPK name: `dt80_100U_x36.cpk`
- Size: 517,570,912 bytes
- SHA-256: `151c7a6cb132442e6dfd38f9e378927dc567d4f64deefc509ec62f5fbe59b80f`

The MINI patch is a community release overlay. It is not proven to be the original retail base-game animation archive and is not a substitute for `dt13_x36.cpk`.

### Exact sample entries

| CPK entry | Bytes | Payload SHA-256 | Frames | Track groups | Channels | Decoded keys |
|---|---:|---|---:|---:|---:|---:|
| `.../dml_mobH_audi_yell_fence_03.gani` | 13,088 | `4dfeb922b3aa427bd480e1325b91e4e07fc64cde1bda761071dfe87020df57c1` | 123 | 18 | 20 | 47 |
| `.../dml_mobH_audi_yell_southAmerica_08.gani` | 13,952 | `84a15b2cef249f501cafba349fb7ad47b1ecd589368fce66da573032b37767ea` | 120 | 18 | 20 | 51 |
| `.../dml_mobH_audi_yell_southAmerica_09.gani` | 8,960 | `756d501025dfae6c6ef444e2b1c02944b1bff27c63ba0fb8ee34818bc5dc4ac8` | 77 | 18 | 20 | 44 |

All three parser inputs were independently SHA-256 cross-checked against the corrected PHASE391 extraction report. All three passed structural parsing; zero were rejected.

## X360 layout observations

The samples support the following byte-level layout for this X360 demo GANI family:

1. Outer GANI header fields (magic, node offset, declared byte size) are big-endian.
2. The motion node marker is `MOTION`; its motion header is located at `node_offset + 0x70`.
3. Track-group counts, track hashes, channel offsets, channel indices, type flags, and channel widths are big-endian metadata.
4. Quaternion component fractions are packed LSB-first within the channel byte stream.
5. Vector/scalar channel values use little-endian half-float or float values according to the descriptor width; step values are byte-sized.
6. The observed samples contain 18 track groups and 20 channel descriptors each. Their type distribution is 17 `QUAT`, one `QUAT_DIFF`, one `VECTOR3`, and one `VECTOR_DIFF` per clip.
7. `ticks_per_frame=10` yields an FPS candidate of 30 using the current format-family timing interpretation. Timing semantics still need validation against a known runtime or reference clip before engine use.

The parser preserves track hashes and channel indices. It deliberately does not guess bone names from channel indices.

## Anomaly retained, not hidden

For each of the three demo clips, 18 of 20 channels have a final decoded key frame beyond the header's declared frame count. The probe records this condition instead of silently clipping keys or altering the declared duration. Whether this represents a terminal guard key, inclusive frame convention, or a decoding detail requires additional same-format evidence. The current parser output therefore labels frame rate/duration as candidates and does not approve runtime playback.

## Tests and CI

Eight focused unit tests cover:

- big-endian X360 header and LSB-first packed quaternion decoding;
- little-endian half-float vector decoding;
- bad magic;
- declared-size mismatch;
- out-of-range channel payload offset;
- unsupported channel type;
- matching extraction provenance;
- provenance hash mismatch failing closed.

The MINI patch triage workflow now runs these tests and then applies the parser to the three extracted GANI samples, verifying their hashes against the corrected extraction report and publishing `pes18-x360-gani-structural-probe.json` in its artifact. The Native test workflow also runs the focused parser suite.

## What this does not prove

- No retail/base-game `dt13_x36.cpk` was found in the `leeyx-body-v11` loose Release asset manifest.
- No X360 player-face `.gani` clip has been identified or decoded.
- No face-specific `.ask` or `.frig` skeleton semantics have been decoded.
- The three demo clip track hashes/indices have not been mapped to the 40 FACE bones or 45-node candidate render hierarchy.
- The published PES-family quaternion formula is recorded as a candidate decode, not as an X360 face runtime convention proof.
- The key-frame boundary anomaly remains unresolved.
- No real face pose, GLB export, Android/Filament runtime asset, APK, roster assignment, or XSave content is produced or changed.

## Next hard dependency

To finish original PES2018 X360 face animation recovery, the input still required is the exact `dt13_x36.cpk` (or another individually proven same-version X360 archive containing the face animation skeleton and face clip assets), extracted from a legally obtained PES2018 Xbox 360 game image with original filename, extraction provenance, exact byte size, and SHA-256.

Once available, the already-implemented X360 GANI parser is a starting structural probe only. It must be extended and verified against the actual face rig's ASK/FRIG layout, mapped by independently validated track/bone semantics, and proven with a real clip-driven face deformation before the production GLB gate can open.

No restricted source audit was repeated in this phase. Only `KeeyX-PES-New` is modified; `main` remains untouched.
