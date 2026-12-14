# KalC Qalculate JNI prototype

This is an isolated feasibility prototype. It is not part of the production APK and must not be wired into the existing calculator until the acceptance criteria pass.

## Goals

- Keep the production Java calculation path unchanged.
- Preserve KalC's GPL-3.0-or-later project licensing.
- Use upstream libqalculate through an independently authored JNI boundary.
- Serialize native calls until thread-safety guarantees are established.
- Operate offline; no INTERNET permission or exchange-rate downloads.

## Current status

This directory defines the boundary and build contract only. It does not yet contain or claim a working libqalculate build. Native dependency versions, source hashes, licences and ABI coverage must be verified before vendoring or linking anything.

## Planned layout

- app/: minimal Android host used only for the prototype.
- app/src/main/kotlin/: Kotlin-facing engine adapter and result model.
- app/src/main/cpp/: independently authored JNI bridge and CMake integration.
- native/: pinned upstream source and dependency build scripts, added only after provenance and licence review.
- tests/: cross-engine regression vectors and Android instrumentation tests.

## Acceptance criteria

1. Reproducible clean build with documented JDK, Android Gradle Plugin, Gradle, SDK and NDK versions.
2. Verified native libraries for every ABI KalC intends to ship.
3. Kotlin-to-JNI-to-libqalculate evaluation works on API 26+.
4. Offline operation; no INTERNET permission.
5. Tests cover arithmetic, large precision, complex values, calculus, units and matrices.
6. Native errors are translated to typed Kotlin results; no JNI crashes.
7. Calls are serialized until thread safety is demonstrated.
8. Dependency inventory records exact versions, licences, source URLs and SHA-256 hashes.
9. Native binary size and cold-start/evaluation latency are measured.
10. No production engine switch until parity and regression review are approved.

## Licensing

KalC remains GPL-3.0-or-later. Do not copy source from the GPL-2.0-only Android application or its wrapper. Audit the exact libqalculate release, patches, generated bindings and every bundled native dependency. Preserve required notices and corresponding source/build scripts. This is an engineering checklist, not legal advice.

## Next steps

1. Verify published Android artifact metadata and inspect the AAR contents.
2. Audit the standalone Android wrapper source and determine whether reusable components have GPL-3.0-compatible terms.
3. Pin upstream libqalculate and native dependency sources with SHA-256 hashes.
4. Implement the CMake/NDK build and JNI adapter.
5. Add regression tests and run on emulator/device for each target ABI.
