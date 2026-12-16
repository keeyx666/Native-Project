# Phase 224 — Persiapan rilis 1.0.0
- Versi: 1.0.0 / build 10002 (build.gradle + workflow build-native-update.yml).
- Audit kompilasi seluruh kode: 1 error nyata diperbaiki (CareerScreens.text int → float). Semua kode utama lolos.
- Tes: 189/189 lolos (42 kelas), termasuk tes yang sebelumnya tak bisa dijalankan (stub JUnit dilengkapi).
- WhatsNew.java: layar "Yang baru di KeeyX 1.0.0" sekali per versi, setelah intro.
- CHANGELOG.md, docs/release/RELEASE_CHECKLIST_1.0.0.md.
- Workflow di luar zip: secret KEEYX_MOD_PASSWORD tetap ada; folder .github di dalam proyek = salinan lama.
