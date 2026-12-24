# Three-AI branch integration audit — 2026-12-24

Repository: `keeyx666/Native-Project`  
Integration branch: `KeeyX-Update`  
Validated integration HEAD: `b5747469e03b1e29c96e8caad91f1e4e9f3cb8f7`  
`main` at validation: `bdd0a09a88b1a693df15076ee48631c45f6a3367` (unchanged)

## Branch comparison

The three comparison branches were read and compared against `KeeyX-Update`. They are divergent histories, so a wholesale merge would risk replacing newer work or importing unrelated changes.

| Branch | Commits only on comparison branch | Commits only on Update | Integration decision |
|---|---:|---:|---|
| `KeeyX-Claude` | 45 | 91 | Port selected layout/viewport fixes; do not merge its unrelated locale, splash, dialog, artwork, and music-model work wholesale. |
| `KeeyX-PES-New` | 52 | 46 | Port the CPK model-asset census, then harden skeleton selection, decoded-output budgets, input validation, and CI coverage. |
| `KeeyX-AllRank-Standalone` | 99 | 1,759 | Keep Update as the integration source. The All Rank backend, migrations, native surfaces, and contract tests are already present in Update; do not re-import the older standalone branch wholesale. |

These are commit-graph counts, not a quality score. The comparison is used to select distinct, still-useful work while preserving the broader integration branch.

## Claude contribution: viewport-safe UI

Selected changes were ported to Update:

- Resolve orientation from the measured viewport when Android configuration is stale.
- Expose the shell's measured content width and account for the navigation rail when sizing GameScreens grids and Master League columns.
- Bound quick panels to the Activity/decor viewport, including compact and split-screen windows.
- Close anchored quick panels when the viewport changes.
- Make Live Match control buttons horizontally scrollable on narrow screens and use dp-based spacing in match controls.
- Keep Music Player overlays within the safe viewport. Snapshot the normal card and playlist layout before the keyboard opens, then restore the original sizes and fill/weight settings when the keyboard closes. Re-measure the online music dialog after viewport changes.

New reusable policies and tests:

- `ViewportOrientationPolicy`
- `OverlayLayoutBoundsPolicy`
- `ViewportOrientationPolicyTest`
- `OverlayLayoutBoundsPolicyTest`

This is a selective port, not a claim that every change on `KeeyX-Claude` was merged.

## PES-New contribution: bounded path-agnostic CPK model census

The census was added to Update:

- `tools/pes_model/cpk_model_asset_census.py`
- `tools/pes_model/tests/test_cpk_model_asset_census.py`
- `.github/workflows/pes18-model-asset-census.yml`

Hardening added during integration:

- Select exactly one canonical `body/body.skl`; if missing or ambiguous, leave the reference unavailable. An exact explicit path can be supplied for a separately verified skeleton. Do not merge all discovered SKLs into one synthetic reference rig.
- Enforce per-file limits and cumulative stored-read and decoded-output budgets. Inspect the WESYS declared output size before performing its second decompression.
- Reject malformed inventory roots, non-object directory entries, non-integer sizes, and booleans used as integer sizes.
- Report that this census does not validate CPK TOC file CRCs; it does not manufacture CRC evidence.
- Publish metadata-only reports and delete the downloaded CPK source files in the workflow cleanup step.

### Actual source results

Workflow: [PES18 path-agnostic model census run 51612085612 — SUCCESS](https://github.com/keeyx666/Native-Project/actions/runs/51612085612)

- `dt32_x36.cpk`: 267,567,962 bytes; SHA-256 `4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b`.
- `dt32` census: 1,855 MODEL/SKL candidates; 1,694 MODEL v19 files structurally validated; 160 signature-present files rejected by structural validation; one canonical `common/character1/model/character/body/body.skl` validated; 774 torso candidates from mesh/active-weight evidence.
- The 774 torso candidates are not 774 complete playable player models. Structural MODEL v19 validation is not proof of a complete production player asset or production-ready rig.
- `dt34_x36.cpk`: 210,993,034 bytes; SHA-256 `bbddf961362c7984a7301b4baa58aa17eb80a719bfec3aeac057c974e58a80f4`.
- `dt34` contained no model/SKL/FMDL candidates under the census selectors. It was not promoted as a player-model source.

The census does not modify source CPK bytes, assign player identities, or promote assets into production content. No raw source binary is uploaded as an artifact.

## All Rank contribution: preserve the integrated implementation

The standalone All Rank branch is older than the current integration branch. Update already contains All Rank server routes, standalone-profile/leaderboard behavior, migrations, native UI integration, and leaderboard contract tests. The latest Native CI run also executes the All Rank leaderboard contract tests. No standalone-branch cherry-pick was needed for this audit.

## Verification

- [PES18 Parser Regression run 51611934032 — SUCCESS](https://github.com/keeyx666/Native-Project/actions/runs/51611934032): 144 tests passed, including the new census tests.
- [PES18 model census run 51612085612 — SUCCESS](https://github.com/keeyx666/Native-Project/actions/runs/51612085612): release metadata, SHA-256 checks, dt32/dt34 inventory and census, metadata-only artifact upload, and source cleanup all passed.
- [Native unit tests run 51612085511 — SUCCESS](https://github.com/keeyx666/Native-Project/actions/runs/51612085511): JVM tests, PESDB Release Data Pack tooling tests, debug APK compilation, cloud .Xsave backend validation, server syntax, and All Rank leaderboard contract tests passed.
- An earlier [Build KeeyX run 51611272955 — SUCCESS](https://github.com/keeyx666/Native-Project/actions/runs/51611272955) also passed after the UI layout and Music Player viewport changes.

## Scope and safety boundary

- All writes in this audit were made to `KeeyX-Update`; `main` stayed at `bdd0a09a88b1a693df15076ee48631c45f6a3367`.
- No wholesale merge or branch reset was performed.
- UI changes are restricted to viewport/layout behavior; no branding, slogan, player identity, or Music Player playback semantics were intentionally replaced.
- PES model census output is structural evidence only. It does not prove standalone DT10 source provenance, validate CPK CRC, or establish production-ready player models.
