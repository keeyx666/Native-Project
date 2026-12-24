# Phase 375 — PES18 X360 EDIT manager, competition and stadium inventory

Tanggal: 24 Desember 2026  
Branch: \`KeeyX-Update\`  
Source snapshot: \`pes18_elitevippatch_upd2627_callname/SAVE DATA/EDIT00000000/data.bin\`  
Source size: 5,203,344 bytes  
Source SHA-256: \`be219373d7bfbdb3f95a97a424ebac08662e59fb90bc2dc77ce8e3601184d078\`

## Hasil

Parser metadata EDIT baru mengindeks tabel tambahan yang berada di antara Team table dan Game Plan:
- Manager: 850 slots, **763 valid manager identities** and 87 unused rows.
- Competition: 50 slots, **45 readable competition name/ID candidates** and five unused rows.
- Stadium: 45 slots, **44 stadium identities** and one unused marker.
- Opaque section: **2,500 × 0x84-byte records**; each row exports its byte offset, first 16 bytes and SHA-256 only. No field semantics are guessed.
- Competition Entry: **752 × 4-byte entries** preserving original order.

## Cross-validation

The parser rebuilds the Team ID set from the same snapshot and cross-checks each nonempty Competition Entry candidate against it:
- 478 entries match unique Team IDs exactly.
- 28 entries are zero/empty.
- 246 entries use marker \`0x0003FFFF\`.
- Zero nonempty entries are unmatched; no Team ID is duplicated in the nonempty sequence.

The sequence is intentionally exported without competition/league/division grouping. Marker positions alone do not prove the semantic boundaries of those groups.

Manager IDs and Stadium IDs are unique in the snapshot; every decoded Manager and Stadium row has a readable UTF-8 name. Competition ID candidates are unique and all 45 display-name candidates decode as UTF-8. The Competition prefix remains raw because its full schema has not been independently proven.

Manager nationality byte order is cross-checked against the nationality IDs of all 19,315 player records in the same EDIT snapshot. The 763 Manager rows contain 64 distinct big-endian nationality values; every one of the 763 rows matches the player nationality catalog under big-endian interpretation, while **0/763** match under little-endian interpretation. The export now retains the raw bytes and BE/LE candidates for Manager IDs, nationality IDs and manager-picture IDs, plus BE/LE candidates for Stadium IDs. The selected display fields remain candidates where no independent reference exists; the nationality result is the part supported by an exact in-snapshot cross-reference.

## Geometry

- Manager: offset \`0x40A35C\`, stride \`0x58\`, 850 records.
- Competition: offset \`0x41C78C\`, stride \`0x7C\`, 50 records.
- Stadium: offset \`0x41DFC4\`, stride \`0x80\`, 45 records.
- Opaque region: offset \`0x41F644\`, stride \`0x84\`, 2,500 records.
- Competition Entry: offset \`0x487FB4\`, stride \`0x04\`, 752 records.
- The opaque region ends at the Team-Player roster area (\`0x46FF54\)); the Competition Entry section ends at Game Plan (\`0x488B74\)).

## Outputs

Workflow output directory: \`reports/pes18-x360-edit-metadata/\`

- \`pes18-x360-managers.csv\`
- \`pes18-x360-competitions.csv\`
- \`pes18-x360-stadiums.csv\`
- \`pes18-x360-competition-entry-sequence.csv\`
- \`pes18-x360-opaque-section-index.csv\`
- \`pes18-x360-edit-metadata-audit.json\`

The parser and five tests are included in PES18 Parser Regression. The Targeted Patch Asset Audit invokes the parser on the pinned EDIT snapshot and uploads its output.

## Boundary

This phase expands the verified EDIT-save inventory. It does not produce the external DT10 database. The opaque 2,500-record region remains uninterpreted, and Competition Entry group boundaries remain unresolved. No data is promoted to production assets or used to fabricate a league mapping. The full X360 DT10 base CPK and original database payloads remain a separate source gate.

No UI, navigation, Music Player, branding or production assets are changed.
