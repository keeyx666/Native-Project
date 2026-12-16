# Phase 25 – Player Appearance Preview Panel

- Adds reusable `KxPlayerAppearancePreview` UI component.
- Shows the current player figure, supports drag rotation through `KxPlayerFigure`, and a 180-degree rotate action.
- Adds selectable kit, boot, hair, and tattoo appearance IDs and emits changes through a listener callback.
- Kit colors and tattoo visibility update the existing Canvas figure preview.
- Boot and hair choices are metadata selections only; no GLB boot/hair meshes are connected yet.
- This panel is a reusable component and is not yet wired into the existing `showPlayerEditor` navigation flow.
- No source `.efsave` is modified. Android build/tests not run.

Validation: ZIP integrity checked after packaging.
