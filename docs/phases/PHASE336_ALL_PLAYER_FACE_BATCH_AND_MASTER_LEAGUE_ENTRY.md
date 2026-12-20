# PHASE336 — All-Player FACE Batch Trial and Master League Mode Entry

Date: 2026-12-20  
Branch: `main`

## Batch workflow

- Workflow: Face CPK Extraction Probe
- Run: [50582032595](https://github.com/keeyx666/Native-Project/actions/runs/50582032595)
- Workflow result: SUCCESS
- Artifact: `keeyx-all-player-face-batch-trial`
- Artifact ID: `17347788522`
- Artifact contents: per-player trial GLBs, per-player reports, and `batch-summary.json`

The batch exporter discovered all 29 extracted `face_high_x360.model` samples and attempted every sample without stopping at the first unsupported file.

| Result | Count |
|---|---:|
| FACE high-model samples found | 29 |
| Trial GLBs exported | 2 |
| Blocked by strict decoder / geometry gate | 27 |
| Production-ready player models | 0 |

The two exported trial samples are player IDs `3214` and `881`. Both are the previously validated complete WESYS/MODEL streams. The 27 remaining samples were individually recorded with the decoder or geometry error; partial MODEL output was not accepted as a complete asset.

## Prefix findings reconfirmed

The 29 FACE high-model inventory retains the established distribution:

- WESYS wrapper header at offset 0: 4 files.
- WESYS wrapper header at offset 4096: 22 files.
- WESYS wrapper header at offset 8192: 3 files.
- Complete strict zlib/MODEL streams: 2 files.
- Incomplete streams: 25 files.
- zlib errors: 2 files.

The internal 4 KiB / 8 KiB prefix is present in the exact stored CPK entry bytes. Its semantics remain unknown. No prefix stripping, synthetic padding, guessed decryption, or stream repair was introduced.

The trial GLBs remain FACE-only. They do not include the full Body Global torso, and their material/visual limitations documented in PHASE334 remain open. They must not be registered as production player models.

## Native Master League entry update

Updated `app/src/main/java/com/keey/x/KxMlEntry.java`:

- Added a first-class **Online Master League** entry to the native Master League menu.
- The entry routes to the existing KeeyX Online dashboard and official-club registration flow.
- The Offline panel explicitly states that local career and `.Xsave` remain separate from Online league membership.
- The new-career screen labels the local path as **OFFLINE CAREER** and explains that it consumes a qualifying official source save; PES visual models remain gated on asset validation.
- Existing Continue, New Game, Save, import, and export paths are preserved.

This is a navigation/UX integration only. It does not claim that the Online roster has already been replaced with the full PES roster or that the trial GLBs are production-ready.

## CI

- Face CPK Extraction Probe run `50582032595`: SUCCESS.
- Native unit tests for batch workflow commit `accd846de13fa7da0acc70a00c61a9c1c46ebd0f`, run `50582032625`: SUCCESS.
- Native UI follow-up commit `7f0e7c4a42fe95dc96f9715f27f6eefa17cc7c50`: added the explicit Offline Career label and PES roster/visual-asset readiness note.
- Copy clarification commit `123aabec4f17e011fce50001ee729d9baa93b328`: clarifies that Offline requires a qualifying source save with official squads; CI run `50582443724` pending at documentation time.

## Next gates

1. Recover a documented, independently validated interpretation of the 4 KiB / 8 KiB embedded-prefix WESYS variants; do not guess a decoder.
2. Expand strict FACE mesh/texture decoding only after complete source streams pass size and EOF checks.
3. Recover and validate the full Body Global torso geometry, then build one deduplicated Body Global + FACE rig.
4. Extend the batch pipeline to hair and remaining player assets with family-specific parsers and identity/material checks.
5. Integrate only production-validated player assets into the Android Filament registry.
6. Continue native Online/Offline Master League UI and gameplay integration without removing existing KeeyX systems.

## Integrity

Original PES CPK, MODEL, SKL, DIF, and texture source bytes remain unchanged. No trial GLB was promoted to the production registry. No PR was merged.
