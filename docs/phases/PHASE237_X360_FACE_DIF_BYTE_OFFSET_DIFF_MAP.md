# PHASE237 — FACE DIF 29-Player Byte-Offset Diff Map

## Scope
A byte-level comparison was run against the 29 extracted per-player `face.xml` files. Each XML was decoded from its WESYS wrapper, the whitespace in the base64 `<dif>` content was removed, and the resulting binary payload was decoded. No guessed transforms or production changes were used.

## Dataset validation
- 29/29 player XML files yielded a DIF payload.
- Every payload is 960 bytes.
- Every payload starts with `FACE`.
- Every payload has big-endian version 5 at offset 4.
- All 29 SHA-256 hashes are unique.

## Constant versus variable bytes
Comparing each byte offset across all 29 payloads:
- 515 of 960 byte positions are identical across all players.
- 445 positions vary across the sample.

### Constant ranges
`0–8, 12, 16, 20–23, 26–27, 32–35, 38–39, 72–239, 252–255, 268–271, 284–287, 300–303, 316–319, 332–335, 348–351, 364–367, 380–383, 396–399, 412–415, 428–431, 444–447, 460–463, 476–479, 492–495, 508–511, 524–527, 540–543, 556–559, 572–575, 588–591, 604–607, 620–623, 636–639, 652–655, 668–671, 684–687, 700–703, 716–719, 732–735, 748–751, 764–959`.

### Variable ranges
`9–11, 13–15, 17–19, 24–25, 28–31, 36–37, 40–71, 240–251, 256–267, 272–283, 288–299, 304–315, 320–331, 336–347, 352–363, 368–379, 384–395, 400–411, 416–427, 432–443, 448–459, 464–475, 480–491, 496–507, 512–523, 528–539, 544–555, 560–571, 576–587, 592–603, 608–619, 624–635, 640–651, 656–667, 672–683, 688–699, 704–715, 720–731, 736–747, 752–763`.

The repeating 12-byte variable blocks at offsets 240–251 and then every 16 bytes through 752–763, separated by 4-byte constant blocks, are a strong structural pattern. They are not enough by themselves to assign field names or claim a morph-target layout.

## Correction to PHASE236 numeric summary
The three big-endian float32 values at offsets 8, 12, and 16 are equal within each individual payload. Across 29 players, each position has 13 distinct values and ranges from approximately 0.90 to 1.1167402. PHASE236's stated upper bound of 1.00 was incomplete and is corrected here.

The repeated scalar's meaning remains unknown. Equality across these offsets does not establish whether it is a scale, blend parameter, or another field.

## Interpretation boundary
The diff map identifies constant and player-dependent byte regions only. It does not establish the meaning of the 40–71 header-like variable region or the repeating 12-byte records. No claim is made that this is facial morph data, animation data, skeleton hierarchy, or bind-pose data.

## Next gate
Correlate the repeating 12-byte blocks against independently available per-player metadata and known geometry differences. Check whether records behave like float triples, packed values, or indices across the full sample. Preserve the opaque payload until the interpretation is supported by multiple independent validations.
