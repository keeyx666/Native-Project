# KeeyX Native

Android Java migration project for KeeyX.

- Application ID: `com.keey.x`
- App label: `KeeyX`
- Minimum Android: 8.0 (API 26)
- Java: 17
- Release workflow: `.github/workflows/build-native.yml`
- Automated verification: `.github/workflows/test-native.yml`

The project currently contains a native Android foundation and partial feature ports. It is not yet a complete feature-equivalent replacement of the original app. See `docs/native-migration/NATIVE_MIGRATION_STATUS.md` for implemented modules, remaining work and release gates.

## Struktur folder
| Folder | Isi |
|---|---|
| `app/` | Modul Android (kode aktif: `app/src/main`, tes: `app/src/test`) |
| `backend/` | Server Node.js (auth, VIP, wallet, admin, backup) |
| `docs/` | Dokumentasi per topik; mulai dari `docs/README.md` dan `docs/phases/INDEX.md` |
| `tools/` | Skrip audit/tes (`tools/scripts/`), validasi audio, tes PESDB |
| `assets/branding/` | Ikon aplikasi |
| `baseline/`, `source-reference/` | Acuan versi hybrid lama (hanya baca) |

Status terkini: `STATUS_CHECKPOINT.md`. Riwayat versi: `CHANGELOG.md`.

## Build dan verifikasi

**Build KeeyX** (`.github/workflows/build-native.yml`) menghasilkan APK **Release bertanda tangan**, bukan APK Debug. Workflow berjalan saat ada perubahan pada source aplikasi atau konfigurasi build di branch yang didukung, atau dapat dijalankan manual dari GitHub Actions. Untuk pemicu manual, isi versi aplikasi, pilih varian `release`, lalu tentukan apakah unit test dijalankan sebelum build. Build Release membutuhkan keystore persisten melalui GitHub Actions Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, dan `KEY_PASSWORD`); workflow tidak membuat fallback APK Debug bila signing tidak tersedia. APK diverifikasi dengan `apksigner`, dan artefak `KeeyX-<version>-release-diagnostics` berisi APK, mapping R8, serta checksum.

**Native unit tests** (`.github/workflows/test-native.yml`) menjalankan JVM unit tests, tes tooling PESDB Release Data Pack, audit repository statis, kompilasi APK Debug, validasi backend `.Xsave`, pemeriksaan sintaks server, dan tes kontrak All Rank. Keberhasilan CI memverifikasi kompilasi dan tes otomatis; pengujian sentuh, tampilan, audio, serta perilaku perangkat tetap memerlukan regresi pada perangkat Android.

## Phase 54 — Database backup and recovery

The backend includes operator-run encrypted PostgreSQL backup and guarded restore scripts in `backend/ops`. See `backend/README.md` for required PostgreSQL client tools, secret handling, retention, restore confirmation, and the limits of local backup automation. This phase does not run a backup against a live database or deploy a schedule.

## Phase 80 — Pemain & Editor Native

Lihat `docs/phases/PHASE80_PLAYER_EDITOR_NATIVE.md` untuk cakupan, perubahan, dan batasan modul pemain.

## Phase 185 — Package identity and release preflight

The canonical Android identity is `com.keey.x`. `app/build.gradle` is the only active Android module build script. Backend tests, native release-contract checks, audio policy smoke checks, and static project audit are documented in `docs/phases/PHASE185_PACKAGE_ID_AND_RELEASE_PREFLIGHT.md`. Android compilation and device verification remain required before calling this a final APK.
