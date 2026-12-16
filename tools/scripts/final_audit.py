#!/usr/bin/env python3
"""Read-only static audit for the KeeyX Native release candidate."""
from pathlib import Path
import re, sys, xml.etree.ElementTree as ET
ROOT = Path(__file__).resolve().parents[2]
errors=[]
checks=[]
def check(name, ok, detail=''):
    checks.append((name, bool(ok), detail))
    if not ok: errors.append(name)

# Required Gradle and Android entry files.
required = [
 'settings.gradle','build.gradle','app/build.gradle','app/src/main/AndroidManifest.xml',
 'app/src/main/java/com/keey/x/MainActivity.java',
 'app/src/main/java/com/keey/x/MusicPlaybackService.java',
 'app/src/main/java/com/keey/x/SaveFileCodec.java',
 '.github/workflows/build-native.yml', '.github/workflows/build-native-update.yml'
]
check('required project/build files', all((ROOT/p).is_file() for p in required), ', '.join(p for p in required if not (ROOT/p).is_file()))

# No web container/bridge in Android source set.
source = '\n'.join(p.read_text(errors='ignore') for p in (ROOT/'app/src/main').rglob('*') if p.is_file())
forbidden = re.findall(r'WebView|BridgeActivity|JavascriptInterface|Capacitor|cordova', source, flags=re.I)
check('native source boundary', not forbidden, f'{len(forbidden)} forbidden token occurrence(s)')

# XML well-formedness.
xml_files=list((ROOT/'app/src/main').rglob('*.xml'))
xml_errors=[]
for p in xml_files:
    try: ET.parse(p)
    except Exception as e: xml_errors.append(f'{p}: {e}')
check('Android XML parse', not xml_errors, '; '.join(xml_errors))

# Stable app identity and SDK baseline.
gradle=(ROOT/'app/build.gradle').read_text(errors='ignore')
manifest=(ROOT/'app/src/main/AndroidManifest.xml').read_text(errors='ignore')
check('application identity', "applicationId 'com.keey.x'" in gradle and "namespace 'com.keey.x'" in gradle)
check('minSdk 26', bool(re.search(r'minSdk\s+26', gradle)))
check('launcher activity declared', '.MainActivity' in manifest and 'android.intent.action.MAIN' in manifest)
check('media playback service declared', '.MusicPlaybackService' in manifest and 'mediaPlayback' in manifest)

# Workflow must run tests before packaging and must use secrets for release signing.
w1=(ROOT/'.github/workflows/build-native.yml').read_text(errors='ignore')
w2=(ROOT/'.github/workflows/build-native-update.yml').read_text(errors='ignore')
check('debug workflow runs backend and Android tests', 'npm test' in w1 and 'testDebugUnitTest' in w1)
check('update workflow runs tests and release signing', 'npm test' in w2 and 'testDebugUnitTest' in w2 and 'assembleRelease' in w2 and 'KEYSTORE_BASE64' in w2 and 'verify --verbose --print-certs' in w2)

# Do not allow checked-in signing stores or private-key PEM files.
secret_files=[]
for p in ROOT.rglob('*'):
    if not p.is_file() or any(part in {'.git','node_modules','build'} for part in p.parts): continue
    if p.suffix.lower() in {'.jks','.keystore','.p12','.pfx'}: secret_files.append(str(p.relative_to(ROOT)))
check('no signing keystore bundled', not secret_files, ', '.join(secret_files))

for name, ok, detail in checks:
    print(('PASS' if ok else 'FAIL') + ': ' + name + ((' — '+detail) if detail else ''))
print(f'SUMMARY: {sum(ok for _,ok,_ in checks)}/{len(checks)} static checks passed')
if errors: sys.exit(1)
