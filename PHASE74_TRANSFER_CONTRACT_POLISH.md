# Phase 74 — Transfer & Contract Polish

Basis: Phase 73 Player Detail & Statistics Polish.

## Changes
- Transfer-market search now matches player name, position, and club name.
- Existing position/OVR-star filters and value/OVR sorting remain intact.
- Existing native transfer and contract repositories remain the transaction authority.
- No save schema or `.Xsave` serialization changes were made.
- Existing transfer-window, budget, payroll, wage, and contract validation paths are preserved.

## Safety notes
- This phase does not invent transfer offers or contract values.
- A market row still opens the existing scouting/player report flow; transaction confirmation remains in the existing transfer flow.
- Gradle/device verification is not claimed unless run in an Android build environment.
