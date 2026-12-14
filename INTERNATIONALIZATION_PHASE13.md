# KeeyX Internationalization — Phase 13 (.Xsave)

## Scope
- Changed Save Manager copy and export filename to the requested `.Xsave` extension.
- Kept `.imlsave` import compatibility: the native picker accepts documents by content and the codec still reads legacy `73ml-save` payloads.
- Added support for the actual compressed `keeyx-career-save` envelope: the codec validates and exposes its nested `career.sourceSave` (`73ml-save`) payload to existing native repositories.
- On export, the complete career envelope is preserved and only `career.sourceSave` is replaced when the save is marked dirty. Other career metadata remains intact.
- Updated all 9 locale resource sets to display `.Xsave`.

## Format compatibility
- `.Xsave` is a filename extension, not a translation of the internal JSON format marker.
- The outer JSON format remains `keeyx-career-save`; the nested source save remains `73ml-save`.
- GZIP and plain JSON input remain accepted by the bounded reader.

## Validation
- Checked the supplied `.Xsave` fixture: GZIP container, outer `keeyx-career-save`, nested `career.sourceSave.format=73ml-save`.
- XML parsing and locale key parity are checked during packaging.
- ZIP integrity is checked.
- No Android SDK/Gradle build or device regression test was performed here.
