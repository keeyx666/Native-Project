# PHASE 361 — Secondary Hair and Jersey Motion

## Scope
- Add three selectable original hairstyles (close crop, short layered, long swept back), a lower jersey-hem mesh, two upper-arm jersey sleeves and two kit-coloured socks to each of the 22 articulated blockout players.
- Attach hair under the head, jersey hem under the torso, sleeves under each upper-arm joint, and socks under each shin so every layer inherits the appropriate body/limb motion.
- Drive local rotations using deterministic gait/action targets and fixed-60-Hz damped springs. Hair and cloth retain momentum briefly after braking or stopping instead of snapping still.
- Shorts, arms/sleeves, legs, socks and boots continue following their articulated segments.

## Technical limits
- This is procedural secondary-motion blockout, not a full cloth solver, groomed-strand simulation, or PES18 production rig.
- The base figures remain low-poly blockout players. Three geometry silhouettes are selected deterministically from each player's stable identity; production hair materials/grooming, fabric wrinkles, cloth collision, skinning, motion-captured clips and identity detail are still required.
- The jersey hem, upper-arm sleeves and kit-coloured socks are separate simple meshes attached to the torso/arm/shin joints. They move with damped panel motion, not as fully simulated fabric.
- No original PES source asset is modified; this active match GLB receives only original KeeyX low-poly geometry.

## Validation
- GLB JSON/BIN lengths, node names, accessors, indices and all 22 attachment references are checked during generation.
- JVM tests cover stronger hair/cloth/sock movement at sprint speed, wind/lateral acceleration response, body recoil/squash on contact, spring follow-through after sudden stops and bounded motion; the GLB asset test validates each player's hair, hem, sleeves and socks are parented to the correct pivots and all buffer views stay in bounds.
- Native unit-test and APK workflows must both pass before this phase is called integrated.


## Phase 362 — Articulated 3D match officials
- Added three independent 3D official figures using the same articulated pivot convention as the 22 AI players.
- The referee tracks the play; both assistant referees remain tied to the second-last-defender line on their respective touchlines.
- Each assistant carries a visible 3D flag. The assistant identified by the offside event raises the arm and flag; the Canvas overlay retains only a compact W/A1/A2 label and OFFSIDE status above the actual Filament figure.
- Official position, yaw and movement speed are captured in MatchWorldFrame from MatchOfficials at the fixed simulation tick.
- These are original low-poly KeeyX official figures, not imported PES models. Full face detail, fabric simulation and production character rigs remain part of the later asset gate.
