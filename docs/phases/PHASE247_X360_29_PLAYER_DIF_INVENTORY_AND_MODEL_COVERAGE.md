# PHASE247 — 29-Player FACE DIF Inventory and Model Decode Coverage

## Scope
The corrected read-only inventory was run against the complete extracted face CPK probe artifact from Face CPK Extraction Probe run 6. All 29 per-player `face.xml` files were processed after decoding their WESYS wrappers.

## DIF inventory
- XML files inspected: 29.
- WESYS-wrapped XML files decoded: 29.
- DIF base64 payloads decoded: 29.
- DIF payload size: 960 bytes for all 29.
- Unique DIF SHA-256 hashes: 29.
- DIF parse errors: 0.
- Each player folder also contains a `face_high_x360.model` file.

This establishes 29 co-located DIF/model file pairs in the extracted release subset. Co-location does not, by itself, prove the DIF payload semantically drives that model.

## Face-model structural coverage
The X360 structural preflight scanned 89 model files across face, hair, and related assets:
- 30 files passed root section-array bounds validation.
- 59 files did not pass the current wrapper/decompression gate.

For the 29 specific `face_high_x360.model` files:
- 3214 and 881 passed the current WESYS decompression and root-array preflight.
- The other 27 did not pass the current gate: 25 were not recognised by the current 16-byte WESYS wrapper decoder, and 2 had zlib streams that did not reach EOF.
- These outcomes are format/decoder coverage limitations. They are not evidence that those 27 assets are corrupt, encrypted, or unusable.

A full mesh parse using the existing read-only geometry probe succeeded for 3214 and 881 only. Both yielded 2,178 vertices, 3,998 triangles, and mesh vertex counts [1,374, 134, 40, 630].

## Consequence for DIF research
The archive now provides 29 distinct DIF payloads, which is materially better coverage than the five previously analyzed. However, the matching face model geometry is currently fully decoded for only two of these players with the present parser.

Therefore, no 29-sample DIF-versus-geometry statistical test is justified yet. The two decoded model samples are insufficient for robust inference, and the 29 co-located file pairs must not be treated as 29 geometry pairs.

## Workflow and test status
- Face CPK Extraction Probe run 6, ID `50458237840`: SUCCESS.
- Native unit tests run 193 for commit `f4a8aa3b4bdaa07fc2c8bc82af33627487cbd6bb`, ID `50458237856`: SUCCESS.
- Artifact `keeyx-face-cpk-probe` contains the corrected inventory and extracted sample assets.

## Next work
1. Classify the 27 unsupported face-model wrapper variants by signature and header structure without modifying source assets.
2. Determine whether the alternate wrappers can be decoded with a verified format rule; do not guess a generic decompressor.
3. Re-run geometry parsing for newly validated models and only then increase the paired DIF/model sample count.
4. Keep DIF semantics unassigned and the production decoder unchanged until an independent correlation is validated.
