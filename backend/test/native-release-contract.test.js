import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile, access } from 'node:fs/promises';

const project = new URL('../../', import.meta.url);
const javaRoot = new URL('app/src/main/java/com/keey/x/', project);

const requiredNativeFiles = [
  'MainActivity.java', 'SaveFileCodec.java', 'NativeSaveRepository.java',
  'NativeTransferRepository.java', 'NativeContractRepository.java',
  'NativeFinanceRepository.java', 'NativeSquadRepository.java',
  'NativeClubLeagueRepository.java', 'NativePlayerEditorRepository.java',
  'NativeCareerPlanRepository.java', 'MusicPlaybackService.java',
  'ThemeManager.java', 'ThemeData.java'
];

test('all core KeeyX native modules remain in the Android source set', async () => {
  for (const file of requiredNativeFiles) await access(new URL(file, javaRoot));
});

test('Android launcher stays on native Activity and declares no WebView bridge', async () => {
  const manifest = await readFile(new URL('app/src/main/AndroidManifest.xml', project), 'utf8');
  const activity = await readFile(new URL('MainActivity.java', javaRoot), 'utf8');
  assert.match(manifest, /android:name="\.MainActivity"/);
  assert.doesNotMatch(manifest + activity, /BridgeActivity|WebView|JavascriptInterface/);
});

test('main screen keeps entry points for player, squad, club, transfer, contract and audio modules', async () => {
  const activity = await readFile(new URL('MainActivity.java', javaRoot), 'utf8');
  for (const entry of ['showPlayerList()', 'showSquadScreen()', 'showClubLeagueScreen()', 'showTransferScreen()', 'showContractScreen()', 'showMusicScreen()']) {
    assert.ok(activity.includes(entry), `missing native entry point: ${entry}`);
  }
});

test('build workflow executes Android JVM tests before packaging', async () => {
  const workflow = await readFile(new URL('.github/workflows/build-native.yml', project), 'utf8');
  assert.match(workflow, /testDebugUnitTest/, 'build-native.yml must run Android unit tests');
  assert.ok(workflow.indexOf('testDebugUnitTest') < workflow.indexOf('assembleRelease'));
});

test('native project identity and minimum Android version remain stable', async () => {
  const gradle = await readFile(new URL('app/build.gradle', project), 'utf8');
  assert.match(gradle, /applicationId 'com\.keey\.x'/);
  assert.match(gradle, /minSdk 26/);
  assert.match(gradle, /targetSdk 35/);
});

test('release workflow requires external keystore secrets and verifies APK signature', async () => {
  const workflow = await readFile(new URL('.github/workflows/build-native.yml', project), 'utf8');
  assert.match(workflow, /KEYSTORE_BASE64/);
  assert.match(workflow, /KEYSTORE_PASSWORD/);
  assert.match(workflow, /KEY_ALIAS/);
  assert.match(workflow, /KEY_PASSWORD/);
  assert.match(workflow, /assembleRelease/);
  assert.match(workflow, /apksigner"? verify --verbose --print-certs/);
});

test('release signing reads credentials from environment and never bundles a keystore', async () => {
  const gradle = await readFile(new URL('app/build.gradle', project), 'utf8');
  assert.match(gradle, /signingConfig signingConfigs\.release/);
  assert.match(gradle, /KEEYX_KEYSTORE_FILE/);
  assert.match(gradle, /KEYSTORE_PASSWORD/);
  assert.match(gradle, /KEY_ALIAS/);
  assert.match(gradle, /KEY_PASSWORD/);
  await assert.rejects(access(new URL('keeyx-release.jks', project)));
});

test('Android Java source packages match the com.keey.x namespace and source path', async () => {
  const { readdir } = await import('node:fs/promises');
  async function walk(dir) {
    const out = [];
    for (const entry of await readdir(dir, { withFileTypes: true })) {
      const full = new URL(entry.name + (entry.isDirectory() ? '/' : ''), dir);
      if (entry.isDirectory()) out.push(...await walk(full));
      else if (entry.isFile() && entry.name.endsWith('.java')) out.push(full);
    }
    return out;
  }
  const files = await walk(javaRoot);
  assert.ok(files.length > 0, 'Android Java source set must not be empty');
  for (const file of files) {
    const source = await readFile(file, 'utf8');
    assert.match(source, /^package com\.keey\.x;/m, `${file.pathname} package mismatch`);
  }
});

test('stale alternate app build script is absent so there is one canonical Android configuration', async () => {
  await assert.rejects(access(new URL('app/app-build.gradle', project)));
});

test('GLB registry does not assign missing or unverified player identity assets', async () => {
  const registry = await readFile(new URL('KxGlbPlayerRegistry.java', javaRoot), 'utf8');
  assert.match(registry, /individual_player_glb_not_yet_verified/);
  assert.match(registry, /static_component_reference_not_a_player_model/);
  assert.doesNotMatch(registry, /players\/hernan_crespo\.glb|players\/kevin\.glb|players\/thibaut_courtois\.glb/);
  const reference = new URL('app/src/main/assets/players/fmdl_static_components/reference_component_assembly.glb', project);
  await access(reference);
});
