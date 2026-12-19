# PHASE279 — CPK Animation Candidate Extension Inventory

## Evidence source
PES2018 CPK Inventory CI #44 artifact (run [50490796344](https://github.com/keeyx666/Native-Project/actions/runs/50490796344)), using the four available CPK directory reports. Counts below are directory entries reported by the CRI UTF parser, not counts of extracted or decoded payloads.

## Directory extension counts

| CPK | Directory entries | .model | .dds | .mtl | .bin | .xml | .skl |
|---|---:|---:|---:|---:|---:|---:|---:|
| dt32_x36.cpk | 4,455 | 1,854 | 1,574 | 925 | 83 | 18 | 1 |
| dt33_x36.cpk | 549 | 95 | 345 | 95 | 3 | 11 | 0 |
| dt34_x36.cpk | 6,892 | 0 | 5,097 | 0 | 1,795 | 0 | 0 |
| dt35_x36.cpk | 756 | 720 | 35 | 0 | 1 | 0 | 0 |
| **Total** | **12,652** | **2,669** | **7,051** | **1,020** | **1,882** | **29** | **1** |

No explicit `.mot`, `.anim`, or `.anm` filename extensions appear in these four reported directory sets. This is not proof that animation data is absent: it may be stored in `.bin`, embedded in another container, or located in an unscanned CPK such as `dt36_x36.cpk`.

## Existing extraction limits
The current workflow's candidate extractor uses a strict path allowlist focused on body/face geometry, skeleton, material, and textures. It does not extract every `.bin` or every animation-like candidate. The CPK UTF inventory scans a configured prefix for packet tables; the reports do not constitute a full byte-level scan of all archive payloads. Default workflow selection covers dt32 through dt35; dt36 is optional.

## Consequence
There is no defensible basis yet to name a PES2018 animation file or claim animated deformation has been tested. The next step is a bounded, evidence-led inventory of candidate `.bin` payloads and dt36 directory entries, recording path, size, stored/extract size, wrapper signature, and decoded header signature before choosing any file for deeper parsing.

## Scope
This phase records extension-level discovery from CI #44. It does not decode animation tracks, establish joint/group runtime semantics, or change Android renderer code.
