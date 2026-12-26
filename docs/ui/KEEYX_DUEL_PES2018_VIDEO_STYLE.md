# KeeyX Duel — PES2018-inspired interface pass

## Reference reading
The uploaded video shows a football-console interface built around a dark stadium backdrop, compact top status bars, dense left/right information panels, rectangular selection rows, clear active-state strips, roster/player cards, and tactical-pitch panels.

## KeeyX adaptation
- Keep the existing KeeyX logo, brand identity, active KeeyX/club palette, and saved theme overrides.
- Use the video as a layout and interaction reference, not as a source for PES logos, club marks, proprietary screenshots, or copied assets.
- Replace over-rounded surfaces with compact rectangular cards and tighter information density.
- Make selected navigation/tab/row states unmistakable using the current KeeyX accent and its calculated contrast color.
- Preserve the stadium/background layer, content handlers, repositories, save semantics, and all existing navigation routes.
- Improve table scanability with compact rows, alternating surfaces, and an accent-colored header.
- Keep portrait and landscape behavior; all navigation remains touch accessible.

## Verification target
Native unit tests and debug APK compilation are run by the repository's branch CI after this commit batch.
