#!/usr/bin/env python3
"""Read-only hygiene and release preflight for KeeyX Native."""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
CHECKS = []
FAILURES = []


def check(name, condition, detail=""):
    ok = bool(condition)
    CHECKS.append((name, ok, detail))
    if not ok:
        FAILURES.append(name)


def files_under(path, suffix=None):
    base = ROOT / path
    if not base.exists():
        return []
    items = [p for p in base.rglob("*") if p.is_file()]
    return [p for p in items if suffix is None or p.suffix == suffix]


# Required active project/build entry points.
required = [
    "settings.gradle",
    "build.gradle",
    "app/build.gradle",
    "app/src/main/AndroidManifest.xml",
    "app/src/main/java/com/keey/x/MainActivity.java",
    "app/src/main/java/com/keey/x/MusicPlaybackService.java",
    "app/src/main/java/com/keey/x/SaveFileCodec.java",
    ".github/workflows/build-native.yml",
    ".github/workflows/test-native.yml",
]
missing = [p for p in required if not (ROOT / p).is_file()]
check("required project/build files", not missing, ", ".join(missing))

# Keep the native source boundary clean.
source_files = files_under("app/src/main")
source = "\n".join(p.read_text(errors="ignore") for p in source_files if p.suffix in {".java", ".xml"})
forbidden = re.findall(
    r"(?m)^\s*import\s+(?:android\.webkit\.WebView|com\.getcapacitor(?:\.[\w.]+)?|org\.apache\.cordova(?:\.[\w.]+)?)\b|new\s+(?:android\.webkit\.)?WebView\s*\(|@JavascriptInterface\b|\bBridgeActivity\b",
    source,
    flags=re.I,
)
check("native source boundary", not forbidden, f"{len(forbidden)} web-container/bridge API use(s)")

# Android resource/manifest XML must remain well-formed.
# XML-named files under app/src/main/assets may be packed game payloads
# (for example WESYS + zlib containers), not plain-text Android XML.
xml_files = [
    p for p in source_files
    if p.suffix == ".xml" and "assets" not in p.relative_to(ROOT / "app/src/main").parts
]
xml_errors = []
for path in xml_files:
    try:
        ET.parse(path)
    except Exception as exc:
        xml_errors.append(f"{path.relative_to(ROOT)}: {exc}")
check("Android XML parse", not xml_errors, "; ".join(xml_errors))

# Stable package/application identity.
gradle_path = ROOT / "app/build.gradle"
manifest_path = ROOT / "app/src/main/AndroidManifest.xml"
gradle = gradle_path.read_text(errors="ignore") if gradle_path.exists() else ""
manifest = manifest_path.read_text(errors="ignore") if manifest_path.exists() else ""
check("application identity", "applicationId 'com.keey.x'" in gradle and "namespace 'com.keey.x'" in gradle)
check("minSdk 26", bool(re.search(r"minSdk\s+26", gradle)))
check("launcher activity declared", ".MainActivity" in manifest and "android.intent.action.MAIN" in manifest)
check("media playback service declared", ".MusicPlaybackService" in manifest and "mediaPlayback" in manifest)

# Test source must exercise production implementations, not same-FQCN copies.
main_root = ROOT / "app/src/main/java"
test_root = ROOT / "app/src/test/java"
main_rel = {p.relative_to(main_root).as_posix() for p in main_root.rglob("*.java")} if main_root.exists() else set()
test_rel = {p.relative_to(test_root).as_posix() for p in test_root.rglob("*.java")} if test_root.exists() else set()
shadowed = sorted(main_rel & test_rel)
check("no production classes shadowed by test copies", not shadowed, ", ".join(shadowed))

# Generated Python bytecode is not source and must not be versioned.
cache_files = [
    p.relative_to(ROOT).as_posix()
    for p in ROOT.rglob("*")
    if p.is_file()
    and ".git" not in p.parts
    and (p.suffix == ".pyc" or "__pycache__" in p.parts)
]
check("no Python bytecode/cache files", not cache_files, ", ".join(cache_files))
ignore = (ROOT / ".gitignore").read_text(errors="ignore") if (ROOT / ".gitignore").exists() else ""
check("Python caches ignored", "__pycache__/" in ignore and "*.py[cod]" in ignore)

# Catch accidental no-op click callbacks and explicitly null listeners.
java_sources = files_under("app/src/main/java", ".java")
empty_listener = re.compile(
    r"\.setOnClickListener\s*\(\s*(?:[A-Za-z_$][\w$]*|\(\s*[A-Za-z_$][\w$]*\s*\))\s*->\s*\{\s*\}\s*\)",
    re.S,
)
no_op = []
for path in java_sources:
    body = path.read_text(errors="ignore")
    if empty_listener.search(body):
        no_op.append(str(path.relative_to(ROOT)))
check("no empty click listeners", not no_op, ", ".join(no_op))

# The explicit power action must stop both app-owned foreground services before process exit.
bubble_path = ROOT / "app/src/main/java/com/keey/x/KxMusicBubble.java"
bubble = bubble_path.read_text(errors="ignore") if bubble_path.exists() else ""
shutdown_start = bubble.find("public static void shutdownAll")
shutdown_end = bubble.find("\n    /**", shutdown_start + 1) if shutdown_start >= 0 else -1
shutdown_body = bubble[shutdown_start:shutdown_end if shutdown_end >= 0 else len(bubble)]
shutdown_ok = (
    "MusicPlaybackService.command(c, MusicPlaybackService.ACTION_STOP)" in shutdown_body
    and "VolumeService.stopNow(c)" in shutdown_body
    and "finishAndRemoveTask()" in shutdown_body
    and "Process.killProcess" in shutdown_body
    and "if (VolumeService.instance != null)" not in shutdown_body
)
check("power action stops app services and closes the task", shutdown_ok)

# Keep CI checks aligned with the actual workflows.
test_workflow_path = ROOT / ".github/workflows/test-native.yml"
build_workflow_path = ROOT / ".github/workflows/build-native.yml"
test_workflow = test_workflow_path.read_text(errors="ignore") if test_workflow_path.exists() else ""
build_workflow = build_workflow_path.read_text(errors="ignore") if build_workflow_path.exists() else ""
test_markers = [
    ":app:testDebugUnitTest",
    ":app:assembleDebug",
    "tools.pesdb_tests.test_pesdb_release_pack",
    "backend/test/cloud-career-saves.test.js",
    "backend/test/all-rank-leaderboard.test.mjs",
]
missing_test_markers = [marker for marker in test_markers if marker not in test_workflow]
check("native CI covers JVM, tooling, backend and debug compile", not missing_test_markers, ", ".join(missing_test_markers))
release_markers = [":app:assembleRelease", "KEYSTORE_BASE64", "apksigner", "mapping.txt"]
missing_release_markers = [marker for marker in release_markers if marker not in build_workflow]
check("release CI signs/verifies APK and keeps R8 mapping", not missing_release_markers, ", ".join(missing_release_markers))

# Every visible Master League menu entry must dispatch to a real page branch.
master_path = ROOT / "app/src/main/java/com/keey/x/KxMasterLeague.java"
master_source = master_path.read_text(errors="ignore") if master_path.exists() else ""
menu_start = master_source.find("public static final String[][] MENU")
sections_start = master_source.find("static final String[][] SECTIONS", menu_start)
menu_source = master_source[menu_start:sections_start] if menu_start >= 0 and sections_start > menu_start else ""
menu_tabs = re.findall(r'\{\s*"([^"]+)"\s*,\s*"[^"]+"\s*\}', menu_source)
page_start = master_source.find("public View page(String tab)")
page_end = master_source.find("LinearLayout pageBox()", page_start) if page_start >= 0 else -1
page_source = master_source[page_start:page_end] if page_start >= 0 and page_end > page_start else ""
page_routes = set(re.findall(r'case\s+"([^"]+)"', page_source))
missing_routes = sorted(set(menu_tabs) - page_routes - {"Beranda"})
default_home = "default: content = home();" in page_source
check(
    "every visible Master League menu tab dispatches to a page",
    bool(menu_tabs) and not missing_routes and default_home,
    ", ".join(missing_routes) if missing_routes else (
        f"menu_tabs={len(menu_tabs)}, page_source={len(page_source)}, default_home={default_home}"
    ) if not menu_tabs or not page_source or not default_home else "",
)

# Critical click/touch controls must retain their action paths.
splash_path = ROOT / "app/src/main/java/com/keey/x/KxSplash.java"
splash_source = splash_path.read_text(errors="ignore") if splash_path.exists() else ""
splash_ok = (
    "setClickable(true)" in splash_source
    and "onTouchEvent(MotionEvent e)" in splash_source
    and "MotionEvent.ACTION_DOWN" in splash_source
    and "t() > 0.8f" in splash_source
)
volume_path = ROOT / "app/src/main/java/com/keey/x/VolumeService.java"
volume_source = volume_path.read_text(errors="ignore") if volume_path.exists() else ""
volume_ok = (
    # The shared floating control exposes working +/- actions and a music-centred button.
    "ball.setOnClickListener(v -> setOpen(!open));" in volume_source
    and "ball.setOnTouchListener(new CombinedTouch())" in volume_source
    and "up.setOnTouchListener" in volume_source
    and "down.setOnTouchListener" in volume_source
    and "adjustStreamVolume(AudioManager.STREAM_MUSIC" in volume_source
    # Temporary visual-only level indicator reads the actual Android media stream.
    and "private VolumeMeterView volumeMeter;" in volume_source
    and "volumeMeter = new VolumeMeterView(this);" in volume_source
    and "volumeMeter.setLevel(current, max);" in volume_source
    and "h.postDelayed(hideVolumeMeter, 1800L);" in volume_source
    and "volumeMeter.animate().alpha(0f)" in volume_source
    and "private final class VolumeMeterView extends View" in volume_source
    and "canvas.drawRoundRect(bounds, radius, radius, fillPaint);" in volume_source
    and "volumeValue" not in volume_source
    and '"/15"' not in volume_source
    # Orientation-specific layout: portrait stacks vertically, landscape lays controls out horizontally.
    and "root.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL)" in volume_source
    and "root.setGravity(portrait ? Gravity.CENTER_HORIZONTAL : Gravity.CENTER_VERTICAL)" in volume_source
    # Tap toggles the volume controls, double tap opens the native music panel; there is no hold gesture.
    and "ViewConfiguration.getDoubleTapTimeout()" in volume_source
    and "delayedSingleTap" in volume_source
    and "ball.performClick()" in volume_source
    and "openMusicOverlay();" in volume_source
    and "startActivity(new Intent(this, KxMusicPanelActivity.class)" in volume_source
    and "openMusicOnHold" not in volume_source
    and "h.postDelayed(openMusicOnHold" not in volume_source
    # Keep the WindowManager root on WindowManager.LayoutParams when its orientation/size changes.
    and "lp.width = expandedWidth();" in volume_source
    and "lp.height = stackHeight();" in volume_source
    and "root.setLayoutParams(new LinearLayout.LayoutParams" not in volume_source
    # Dragging and edge-snap remain available without showing Android's system volume popup.
    and "snap();" in volume_source
    and "ValueAnimator.ofInt(from, to)" in volume_source
    and "AudioManager.FLAG_SHOW_UI" not in volume_source
)
music_path = ROOT / "app/src/main/java/com/keey/x/KxMusicOverlay.java"
music_source = music_path.read_text(errors="ignore") if music_path.exists() else ""
music_ok = (
    "muteButton.setOnClickListener" in music_source
    and "MusicPlaybackService.setMuted(a, on)" in music_source
    and "vol.setOnSeekBarChangeListener" in music_source
    and "MusicPlaybackService.setVolume(a, v)" in music_source
)
check("splash, separate KeeyX volume HUD/music-panel actions and music controls are wired", splash_ok and volume_ok and music_ok)

# Body v11 is not exposed while its current release asset is unavailable.
body_paths = [
    "app/src/main/java/com/keey/x/KxBodyAssetsScreen.java",
    "app/src/main/java/com/keey/x/KxBodyV11AssetDownloader.java",
    "app/src/main/java/com/keey/x/BodyMaterialAsset.java",
    "app/src/main/java/com/keey/x/BodyMaterialCatalog.java",
    "app/src/main/assets/asset-packs/body-global-model-v11.json",
    "app/src/test/java/com/keey/x/BodyMaterialAssetTest.java",
    "app/src/test/resources/body-v11/material-fixture.json",
]
game_shell_path = ROOT / "app/src/main/java/com/keey/x/GameShell.java"
game_shell_source = game_shell_path.read_text(errors="ignore") if game_shell_path.exists() else ""
game_screens_path = ROOT / "app/src/main/java/com/keey/x/GameScreens.java"
game_screens_source = game_screens_path.read_text(errors="ignore") if game_screens_path.exists() else ""
settings_tabs_clean = 'case "settings": return new String[]{"Umum", "Kontrol", "Save", "VIP", "Tampilan", "Tema", "Musik", "KeeyX Online", "Tombol volume", "Akun", "Wallet"};' in game_shell_source
mods_tabs_clean = 'case "mods": return new String[]{"Mod Aset"};' in game_shell_source
mods_route_clean = 'case "mods/Mod Aset": return pes18Assets();' in game_screens_source
mods_page_generic = (
    'addPageIntro(page, "MOD & ASET", "Pusat Mod Aset"' in game_screens_source
    and 'return "Aset PES18"' not in game_screens_source
)
body_removed = (
    all(not (ROOT / path).exists() for path in body_paths)
    and settings_tabs_clean
    and mods_tabs_clean
    and mods_route_clean
    and mods_page_generic
    and 'case "mods/Aset 3D"' not in game_screens_source
    and 'case "settings/Aset"' not in game_screens_source
)
check("Retired Body v11 screen stays removed and generic Mod Aset route is active", body_removed)

keeyx_online_ok = (
    'case "settings/KeeyX Online": return keeyxOnlineScreen();' in game_screens_source
    and "private View keeyxOnlineScreen()" in game_screens_source
    and "AudiusApi.trendingUrl()" in game_screens_source
    and "AudiusApi.searchUrl(audiusQuery)" in game_screens_source
    and "MusicPlaybackService.addOnlineTrack(a, AudiusApi.queueUri(t), false)" in game_screens_source
    and "KeeyX Online" in game_shell_source
)
check("KeeyX Online has a native settings route, public catalog and KeeyX queue integration", keeyx_online_ok)

glb_path = ROOT / "app/src/main/java/com/keey/x/KxGlbViewerActivity.java"
glb_source = glb_path.read_text(errors="ignore") if glb_path.exists() else ""
appearance_path = ROOT / "app/src/main/java/com/keey/x/KxPlayerAppearancePreview.java"
appearance_source = appearance_path.read_text(errors="ignore") if appearance_path.exists() else ""
preview_ok = (
    "surfaceView.setOnTouchListener(modelViewer)" in glb_source
    and "Choreographer.getInstance().postFrameCallback(this)" in glb_source
    and "Choreographer.getInstance().removeFrameCallback(this)" in glb_source
    and "figure.setOnTouchListener(rotatePreview)" in appearance_source
    and "button.setOnClickListener" in appearance_source
    and "syncValues();" in appearance_source
    and "refreshFigure();" in appearance_source
    and "notifyChanged();" in appearance_source
)
check("GLB viewer gesture lifecycle and player appearance controls are wired", preview_ok)

music_panel_path = ROOT / "app/src/main/java/com/keey/x/KxMusicPanelActivity.java"
music_panel = music_panel_path.read_text(errors="ignore") if music_panel_path.exists() else ""
now_playing_path = ROOT / "app/src/main/java/com/keey/x/NowPlayingPanel.java"
now_playing = now_playing_path.read_text(errors="ignore") if now_playing_path.exists() else ""
music_panel_ok = (
    "overlay.openStandalone(this::finish)" in music_panel
    and "overlay.handleBack()" in music_panel
    and "overlay.dispose()" in music_panel
    and "importMusic(this, data)" in music_panel
    and "takePersistableUriPermission" in music_panel
    and "MusicPlaybackService.startQueue(c, service)" in music_panel
    and "setOnCheckedChangeListener" in now_playing
    and "MusicNow.setLyricsOn(c, on)" in now_playing
)
check("standalone music panel, local import and lyrics toggle are wired", music_panel_ok)

music_overlay_lifecycle_ok = (
    "private boolean disposed;" in music_source
    and "if (disposed || a.isFinishing() || a.isDestroyed()) return;" in music_source
    and "if (disposed || a.isFinishing() || a.isDestroyed() || open) return;" in music_source
    and "if (disposed) return;\n        disposed = true;" in music_source
)
check("standalone music overlay rejects stale callbacks after Activity teardown", music_overlay_lifecycle_ok)

audio_out_path = ROOT / "app/src/main/java/com/keey/x/KxAudioOut.java"
audio_out_source = audio_out_path.read_text(errors="ignore") if audio_out_path.exists() else ""
icon_path = ROOT / "app/src/main/java/com/keey/x/KxIconView.java"
icon_source = icon_path.read_text(errors="ignore") if icon_path.exists() else ""
output_policy_path = ROOT / "app/src/main/java/com/keey/x/AudioOutputDevicePolicy.java"
output_policy = output_policy_path.read_text(errors="ignore") if output_policy_path.exists() else ""
eq_path = ROOT / "app/src/main/java/com/keey/x/MusicEqualizer.java"
eq_source = eq_path.read_text(errors="ignore") if eq_path.exists() else ""
playback_source = (ROOT / "app/src/main/java/com/keey/x/MusicPlaybackService.java").read_text(errors="ignore")
output_test_path = ROOT / "app/src/test/java/com/keey/x/AudioOutputDevicePolicyTest.java"
bluetooth_output_ok = (
    "MusicPlaybackService.routedOutputDevice()" in audio_out_source
    and "AudioOutputDevicePolicy.classifyBluetooth" in audio_out_source
    and "rememberBattery" in audio_out_source
    and "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED" in music_source
    and "case \"bt_salon\":" in icon_source
    and "case \"bt_speaker\":" in icon_source
    and "case \"bt\":" in icon_source
    and output_test_path.is_file()
)
check("Bluetooth route, speaker/salon icons and device battery reporting are wired", bluetooth_output_ok)

bluetooth_eq_ok = (
    "new LoudnessEnhancer(sessionId)" in eq_source
    and "setTargetGain(outputBoostMb)" in eq_source
    and "AudioOutputDevicePolicy.equalizerMakeupGainMb(on, gains(c), bluetoothSpeakerOutput)" in eq_source
    and "EQ_MAKEUP_GAIN_MB = 600" in output_policy
    and "cutSumDb" in output_policy
    and "Math.max(0, -bounded)" in output_policy
    and "Math.min(EQ_MAKEUP_GAIN_MB, averageCutDb * 100)" in output_policy
    and "eqMakeupCompensatesCutsButNeverMistakesBoostsForLostLoudness" in output_test_path.read_text(errors="ignore")
    and "addOnRoutingChangedListener" in playback_source
    and "applyEqualizerOutputRoute(player, player.getRoutedDevice())" in playback_source
)
check("EQ attenuation-only make-up gain and output-route updates are wired", bluetooth_eq_ok)

# Master League lineup comparison must consume only source-save roster records.
lineup_path = ROOT / "app/src/main/java/com/keey/x/KxMlLineupCompare.java"
lineup_source = lineup_path.read_text(errors="ignore") if lineup_path.exists() else ""
career_path = ROOT / "app/src/main/java/com/keey/x/NewCareer.java"
career_source = career_path.read_text(errors="ignore") if career_path.exists() else ""
squad_mode_ok = (
    'new String[]{"Skuad", "Kedalaman", "Lawan"}' in master_source
    and 'new KxMlLineupCompare(this, a, ui, repo, sd).view()' in master_source
)
source_roster_ok = (
    'put("iml_source_rosters_v1"' in career_source
    and "List<JSONObject> real = realSquad(" in career_source
    and "for (JSONObject sourcePlayer : sourceDisplayOrder)" in career_source
    and 'catalog = repo.metaObject("iml_source_rosters_v1")' in lineup_source
    and "complete_30" in lineup_source
    and "ROSTER SUMBER TIDAK TERSEDIA" in lineup_source
    and "newCareerPreservesOnlyOfficialSourceRosterRecordsForLineupPreview" in
        (ROOT / "app/src/test/java/com/keey/x/NewCareerTest.java").read_text(errors="ignore")
)
check("Master League lineup comparison is wired to source-save-only roster data",
      squad_mode_ok and source_roster_ok)

# Do not bundle signing stores or private-key PEM files.
secret_suffixes = {".jks", ".keystore", ".p12", ".pfx"}
secret_files = []
for path in ROOT.rglob("*"):
    if not path.is_file() or any(part in {".git", "node_modules", "build", ".gradle"} for part in path.parts):
        continue
    if path.suffix.lower() in secret_suffixes:
        secret_files.append(str(path.relative_to(ROOT)))
check("no signing keystore bundled", not secret_files, ", ".join(secret_files))

for name, ok, detail in CHECKS:
    print(("PASS" if ok else "FAIL") + ": " + name + ((" — " + detail) if detail else ""))
print(f"SUMMARY: {sum(ok for _, ok, _ in CHECKS)}/{len(CHECKS)} static checks passed")
if FAILURES:
    sys.exit(1)
