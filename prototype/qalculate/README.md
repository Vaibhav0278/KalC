# Qalculate prototype

An experiment to see whether [libqalculate](https://github.com/Qalculate/libqalculate) is worth
adding to KalC. It is a separate app with its own package name. KalC does not use it.

    native/     build.sh, the C++ bridge, one small patch for Android
    app/        a Kotlin test screen with no permissions

## Building
    native/build.sh host                                   # test on Linux
    ANDROID_NDK=... native/build.sh android arm64-v8a      # and x86_64
    gradle assembleRelease                                 # Gradle 8.11

GitHub Actions does all of this on every push to `qalculate-prototype`, then runs the self-test on
an emulator. The APKs are attached to the run. They are signed with a key made for that run, so
uninstall an earlier copy before installing a newer one.

## What is different from KalC's engine
libqalculate's parser is forgiving, so KalC input must not be passed to it unchecked:

| Input | libqalculate reads it as |
|---|---|
| `nCr(5,2)`, `nPr(5,2)` | units (nanocoulomb, nanopoise). It calls these `comb` and `perm` |
| `abc`, `foo+1`, `eigenvalues(…)` | products of units, with no error |
| `rank(A)` | the statistical rank of the values, not the matrix rank |
| `d/dx(x^3,2)` | an error: the second argument is the variable |
| `2+` | 2, with a warning |
| `1/0` | `1 ∕ 0`, with a warning |

Turning units off did not make it strict. If it is adopted, KalC's own parser should keep
checking the input and translate the result into libqalculate's syntax.

The time limit and the stop button work where libqalculate checks for them. That held for every
long calculation tried, but it is not a guarantee.

## Licences
KalC and this bridge are GPL-3.0-or-later. An APK built here also contains
libqalculate 5.13.2 (GPL-2.0-or-later), GMP 6.3.0 (LGPL-3.0-or-later or GPL-2.0-or-later),
MPFR 4.2.2 (LGPL-3.0-or-later) and libxml2 2.15.4 (MIT). `native/build.sh` pins their sources by
checksum. Anyone given an APK must also be able to get those sources.

The bridge, build script and patch were written for KalC. No code from the qalculate-android or
libqalculate-android projects is used.
