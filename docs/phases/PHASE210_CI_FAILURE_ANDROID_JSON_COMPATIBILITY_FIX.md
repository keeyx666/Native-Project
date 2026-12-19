# PHASE210 — CI FAILURE ROOT CAUSE AND ANDROID JSON COMPATIBILITY FIX

Date: 2026-12-19
Branch: main

## CI diagnosis

Workflow: Native unit tests, Run #124
Run ID: 50439111078
Failed commit: 8887417935534fc38660b23f0ee5f8fcced77e4e

The job successfully checked out the repository, configured Java 17, installed Android SDK components, and configured Gradle 8.9. The failure occurred during `:app:compileDebugJavaWithJavac`, before any unit test executed.

Exact compiler error:
```
BodyMaterialAsset.java:62: error: cannot find symbol
for (String key : roles.keySet()) {
                       ^
symbol:   method keySet()
location: variable roles of type JSONObject
```

## Root cause

The Android platform `org.json.JSONObject` API exposes `keys()` as an iterator. The source used `keySet()`, which is not part of the public Android JSONObject API surface. The local unit-test dependency had allowed compilation to progress differently from Android's main-source compile classpath.

## Fix committed

File: `app/src/main/java/com/keey/x/BodyMaterialAsset.java`

- Replaced `roles.keySet()` iteration with the public `roles.keys()` iterator.
- Added `java.util.Iterator` import.
- Kept validation behavior unchanged.
- No material semantics, texture paths, UV assignments, or unresolved-role policy changed.

Fix commit: `ebee099bf1f0c326eb9632c1b6088da7e4b121fe`

## API verification

Android's official JSONObject reference documents `Iterator<String> keys()` as a public method. It does not document `keySet()` as public API. See https://developer.android.com/reference/org/json/JSONObject

## Verification status

The fix has been pushed to main. The next automatic Native unit tests run must confirm compilation proceeds and then report actual test results. This phase does not claim the fix has passed CI.

No APK release build or device test is claimed.
