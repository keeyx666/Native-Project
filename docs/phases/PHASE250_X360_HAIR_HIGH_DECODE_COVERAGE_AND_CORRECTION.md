# PHASE250 — X360 Hair-High Decode Coverage and PHASE249 Correction

## Scope
This phase rechecks the 29 `hair_high_x360.model` files from Face CPK Extraction Probe run #6 using the actual WESYS payload decoder and the existing root-array preflight results. It corrects an over-broad implication in PHASE249: a matching WESYS header does not mean that every payload passes decompression or structural validation.

## Verified results
- 29/29 hair-high files begin with the known 16-byte WESYS marker.
- 24/29 successfully decompress and pass the current root-array structural preflight.
- 5/29 fail strict decompression:
  - 1631: zlib checksum/data-check failure.
  - 2120: incomplete/truncated stream (no EOF).
  - 4502: invalid DEFLATE code lengths.
  - 63614: incomplete/truncated stream (no EOF).
  - 926: invalid DEFLATE distance.
- The five failures are decoder observations only. They are not labelled corrupt, encrypted, or unrecoverable.

## Compact decoded-size cluster
Four player files (1080, 2137, 3214, 881) decompress to 64,848 bytes each. Their decoded SHA-256 digests differ, so equal decoded size is not evidence that the payloads are identical. Their face-high counterparts are among the four face-high WESYS candidates; however, only 3214 and 881 face-high files pass the current strict decoder.

## CPK metadata boundary
The extraction probe's successfully parsed CPK TOC entries report `is_compressed=false` and `request_compress=false` for sampled extracted face assets, with file_size equal to extract_size. This is archive-entry metadata and does not explain the internal WESYS/zlib payload framing. Failed CPK chunk parses are excluded from any general claim about all source archives.

## Correction to PHASE249
PHASE249's statement that all 29 hair-high files carry the known WESYS marker remains correct. It must not be read as meaning all 29 decode successfully. This phase establishes the more precise split: 29 marker matches, 24 strict decode + root-array passes, 5 decode failures.

## Gate status
- Hair-high WESYS marker count: 29/29 CONFIRMED.
- Hair-high strict decode and root-array pass: 24/29 CONFIRMED.
- Hair-high decode failures: 5/29 CONFIRMED.
- Equal decoded size means identical content: NOT ESTABLISHED (hashes differ).
- Cause of any failed stream: UNRESOLVED.
- Production decoder changes justified: NO.

## Next validation
1. Compare the 24 decoded hair-high skeleton/mesh signatures by player, not only decoded byte lengths.
2. Inspect raw wrapper length fields against actual decompressor consumption for the five failures without altering payload bytes.
3. Revisit the matching face-high/hair-high pairs only for independently decoded assets.
4. Keep unverified files out of GLB export and production runtime paths.
