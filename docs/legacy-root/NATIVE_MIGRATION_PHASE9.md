# KeeyX Native Migration — Phase 9

## Scope delivered in source
- Connected the dashboard to a native squad-management screen.
- Read squad membership from `squads.rows[0].squad_data.player_list`.
- Resolve each squad member against `gameplayers` using the saved gameplayer ID and serial.
- Display starter, substitute, reserve, shirt number, and captain status.
- Assign a player to one of 11 starter or 12 substitute slots using the repository swap behavior.
- Move a player to the reserve state (`255`).
- Set the captain using the squad repository.
- Display saved offensive and defensive formation presets.
- Edit offensive/defensive formation point coordinates within the repository's 0–100 validation range.
- All mutations mark the save document dirty; the user must export the `.imlsave` to persist the changes to a file.

## Fixture cross-check
Checked against `73ML-巴塞罗那-S7-20261205-0145-v4.imlsave`:
- 23 squad player entries.
- 40 order entries in the observed save structure.
- 2 formation presets.
- 11 offensive and 11 defensive points per preset.
- Captain index present (3).
- All 23 squad player references resolved to `gameplayers` records.
- Observed slot values include starters, substitutes, and reserve marker 255.

## Not claimed as complete
- No Gradle/Android SDK is installed in the working environment, so this phase has not been compiled or run on a device.
- Formation editing changes coordinates in the save data; no visual pitch drag-and-drop editor is implemented yet.
- This does not complete the full KeeyX migration. Other screens, feature logic, audio, settings, and visual parity remain outstanding.
