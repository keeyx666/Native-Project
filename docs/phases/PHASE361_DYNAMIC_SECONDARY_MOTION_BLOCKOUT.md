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
