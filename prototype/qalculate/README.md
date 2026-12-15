# Qalculate prototype

An experiment to see whether [libqalculate](https://github.com/Qalculate/libqalculate) is worth
adding to KalC. It is a separate app with its own package name. KalC does not use it.

    native/     build.sh, the C++ bridge, one small patch for Android
    app/        a Kotlin test screen with no permissions, and the KalC translator
    compare/    runs KalC's own tests through libqalculate

## Building
    native/build.sh host                                   # test on Linux
    compare/run.sh                                         # then compare with KalC
    ANDROID_NDK=... native/build.sh android arm64-v8a      # and x86_64
    gradle assembleRelease                                 # Gradle 8.11

GitHub Actions does all of this on every push to `qalculate-prototype`, then runs the self-test on
an emulator. The APKs are attached to the run. They are signed with a key made for that run, so
uninstall an earlier copy before installing a newer one.

## Passing KalC's notation to libqalculate
libqalculate's parser is forgiving, so KalC input is never handed to it as typed.
`QalcBackend.java` lets KalC's parser read it, writes the syntax tree out in libqalculate's
syntax and reads the answer back. It is needed because libqalculate would otherwise:

| Given | libqalculate does |
|---|---|
| `nCr(5,2)`, `abc`, `eigenvalues(…)` | reads names as products of units, with no error |
| `rank(A)` | ranks the values statistically (the matrix rank is `rk`) |
| nested `sum`/`integrate` with one variable name | returns a wrong number |
| `A^0` | returns `A` |
| `integrate(f, x)` | reads `x` as a limit |
| a divergent definite integral | returns an antiderivative instead of an error |
| a 1×1 matrix | returns a plain number |

`compare/run.sh` runs the calculations in KalC's `test/Tests.java`, plus cases aimed at
translation mistakes, through both engines. What still differs is listed in
`compare/known-differences.tsv`:

| Difference | Which is right |
|---|---|
| `eig` | libqalculate has no eigenvalue function |
| `∫(sin(x)÷x,−1,1)` | KalC gives the value; libqalculate cannot |
| `∫(cos(x)×e^(sin(x)))` | KalC finds the formula; libqalculate does not |
| `∫(e^(x^2))`, `∫(sin(x)÷x)` | libqalculate finds `erf` and `Si` formulas; KalC has none |
| `asin(10^1000)` | libqalculate answers; KalC says it is too large |
| `cos(360×10^9+60)` in degrees | libqalculate (0.5). KalC gives 0.500000238…, a KalC bug |
| `√(2)×√(2)−2` | libqalculate (0). KalC leaves rounding dust |
| `0^0` | a convention: KalC says 1, libqalculate leaves it |

Agreement on these cases does not prove the translation right in general. Error messages also
differ, and formulas are written in libqalculate's style.

The time limit and the stop button work where libqalculate checks for them. That held for every
long calculation tried, but it is not a guarantee.

## Licences
KalC and this bridge are GPL-3.0-or-later. An APK built here also contains
libqalculate 5.13.2 (GPL-2.0-or-later), GMP 6.3.0 (LGPL-3.0-or-later or GPL-2.0-or-later),
MPFR 4.2.2 (LGPL-3.0-or-later) and libxml2 2.15.4 (MIT). `native/build.sh` pins their sources by
checksum. Anyone given an APK must also be able to get those sources.

The bridge, build script and patch were written for KalC. No code from the qalculate-android or
libqalculate-android projects is used.
