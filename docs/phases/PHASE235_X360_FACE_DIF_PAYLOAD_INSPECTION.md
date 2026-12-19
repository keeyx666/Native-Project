# PHASE235 — Per-Player FACE DIF Payload Inspection

## Scope
Inspected the decoded `face.xml` for player 3214 and extracted its embedded `<dif>` base64 payload. This uses only the already extracted per-player asset. No external archive is required and no runtime code was changed.

## Confirmed observations
- The XML declares a face model at `./face_high_*.model` with material `./face.mtl`.
- The `<dif>` element contains a base64-encoded binary payload.
- Decoded payload length: 960 bytes.
- The payload begins with ASCII magic `FACE`.
- The following big-endian 32-bit value is 5.
- The next two big-endian 32-bit words decode to the same float value (approximately 0.98).

## Interpretation boundary
This is a separate per-player FACE payload embedded in XML. Its presence is confirmed, but its record layout and semantic meaning are not established. It must not be treated as a bone-parent hierarchy, bind-pose table, or inverse-bind matrix source without a documented schema or cross-validated parser.

The model's 40 bone names and 40 matrices remain available from `face_high_x360.model`; this DIF block has not yet been shown to provide parent indices for those bones.

## Bind-pose gate status
- Bone names and matrix records: present.
- Mesh-local palette to global bone ID resolution: validated in PHASE227.
- Matrix numeric structure: audited in PHASE228.
- Parent-child hierarchy: still not established.
- Matrix semantic (bind vs inverse bind vs engine-space): still not established.
- FACE DIF binary layout: identified by magic/version only; semantics unresolved.
- Skinned bind-pose reconstruction: not yet validated.

## Next safe step
Compare the 960-byte FACE payload across several player IDs and determine which fields vary with player identity, while keeping the binary opaque until a stable schema is independently supported. In parallel, seek a matching X360 skeleton/hierarchy source rather than borrowing the unrelated generic `face.skl` hierarchy.
