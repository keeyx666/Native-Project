import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const read = (p) => fs.readFileSync(path.join(repoRoot, p), 'utf8');

test('canonical Android identity is com.keey.x across Gradle and manifest', () => {
  const gradle = read('app/build.gradle');
  const manifest = read('app/src/main/AndroidManifest.xml');
  assert.match(gradle, /namespace\s+'com\.keey\.x'/);
  assert.match(gradle, /applicationId\s+'com\.keey\.x'/);
  assert.match(manifest, /<manifest[^>]*>/);
  assert.doesNotMatch(gradle + manifest, /com\.x\.keeyx2/);
});

test('release CI installs SDK 35 and runs debug unit tests before release packaging', () => {
  const workflow = read('.github/workflows/build-native.yml');
  assert.match(workflow, /platforms;android-35/);
  assert.match(workflow, /build-tools;35\.0\.0/);
  const tests = workflow.indexOf('testDebugUnitTest');
  const release = workflow.indexOf('assembleRelease');
  assert.ok(tests >= 0 && release > tests);
  assert.match(workflow, /upload-artifact@v4/);
});

test('release CI uses keystore secrets and verifies the resulting signature', () => {
  const workflow = read('.github/workflows/build-native.yml');
  for (const secret of ['KEYSTORE_BASE64', 'KEYSTORE_PASSWORD']) {
    assert.ok(workflow.includes(`secrets.${secret}`), `missing ${secret} secret reference`);
  }
  assert.ok(workflow.indexOf('testDebugUnitTest') < workflow.indexOf('assembleRelease'));
  assert.match(workflow, /apksigner" verify/);
  assert.match(workflow, /KeeyX-\$\{VERSION_FILE\}\.apk/);
  assert.match(workflow, /VERSION_FILE=.*VERSION_NAME/);
  assert.equal(fs.existsSync(path.join(repoRoot, '.github/workflows/build-native-update.yml')), false,
    'workflow lama build-native-update.yml harus dihapus dari repo');
});

test('release signing material is not committed in the Android project', () => {
  const candidates = ['keystore.jks', 'release.jks', 'upload-keystore.jks', 'debug.keystore'];
  for (const name of candidates) {
    assert.equal(fs.existsSync(path.join(repoRoot, name)), false, `${name} must not be at repo root`);
  }
  const gradle = read('app/build.gradle');
  assert.match(gradle, /System\.getenv\('KEYSTORE_PASSWORD'\)/);
  assert.match(gradle, /System\.getenv\('KEY_ALIAS'\)/);
});
