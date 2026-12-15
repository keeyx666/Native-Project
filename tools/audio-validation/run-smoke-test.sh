#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
cat > "$TMP/MusicPlaybackService.java" <<'JAVA'
package com.keey.x;
public final class MusicPlaybackService { public static final int MODE_NORMAL=0, MODE_SHUFFLE=1, MODE_REPEAT=2; }
JAVA
javac -d "$TMP/out" "$TMP/MusicPlaybackService.java" \
  "$ROOT/app/src/main/java/com/keey/x/PlaybackModePolicy.java" \
  "$ROOT/app/src/main/java/com/keey/x/AudioVolumePolicy.java" \
  "$ROOT/app/src/main/java/com/keey/x/ShuffleQueuePolicy.java" \
  "$ROOT/tools/audio-validation/AudioPolicySmokeTest.java"
java -cp "$TMP/out" com.keey.x.AudioPolicySmokeTest
