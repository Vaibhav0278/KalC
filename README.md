<img src="docs/icon.png" alt="KalC icon" width="96">

# KalC

An offline scientific calculator for Android 8.0+ with flick input and haptic feedback.
Inspired by UniCalculator's feature set; the code is written from scratch.

## Screens

<p>
  <img src="docs/screens/scientific.png" alt="Scientific keypad with an integral" width="200">
  <img src="docs/screens/flick.png" alt="Flicking up on sin to get asin" width="200">
  <img src="docs/screens/matrix.png" alt="Solving a matrix equation" width="200">
  <img src="docs/screens/convert.png" alt="Converting metres to feet" width="200">
</p>


## Limits
An expression can be up to 10,000 characters. Matrix elimination treats a difference as zero
when two numbers agree to 13 digits, which absorbs rounding from √, sin and similar. `eig` on a
non-triangular matrix of 3×3 or larger works to about 15 digits, and says so when the sizes of
the entries differ too much.

## Privacy
KalC has no internet permission, and its history, matrices and settings are left out of Android
backup and phone-to-phone transfer. Moving to a new phone starts with an empty app.

## Number range
`+ − × ÷` keep 34 digits, for numbers up to 10^±6000; results are shown with 15. `√`, `∛`, `ln`, `log`,
powers, `abs` and `arg` work across that range too, with about 15 digits (fewer for very large
powers). Other functions work up to about 10^±150. In radians, `sin`, `cos` and `tan` stop at
10^15, where a floating point angle no longer says where in the circle it is.

## Converter and tools
The discount tool takes 0 to 100%, and prices can't be negative. BMI ranges are for adults aged
20 and over only, and are not a diagnosis.

## Keys
Tap for the main symbol, swipe toward a small label for the other one. Labels in the bottom
corners are left and right flicks. Hold a key to preview its choices.

Flicking is never required. With TalkBack, each alternate is a custom action on its key, and
double tap and hold lists them all. On a keyboard, hold Enter, press Shift+Enter or press Menu.

## Calculus
Type the function of x, then commas. Trigonometry inside calculus is in radians.

| Type | Result |
|---|---|
| `∫(x^2,0,3)` | 9 |
| `∫(x×e^x)` | a formula + C, where one of the built-in rules applies |
| `d/dx(sin(x^2))` | a formula |
| `d/dx(x^3,2)` | 12 |
| `Σ(x^2,1,10)` | 385 |
| `Π(x,1,5)` | 120 |
| `nCr(5,2)` | 10 |
| `nPr(5,2)` | 20 |

Definite integrals and derivatives at a point also accept ∞ (integrals only) and most functions.

## Complex numbers
`i`, `√(−4)`, `(1+2i)(3−4i)`, `2∠90`, arg, conj, Re, Im. The `a+bi` chip switches to polar form.

## Matrices
Set A to D with the chips, then `A×B`, `det(A)`, `inv(A)`, `Aᵀ`, `rref(A)`, `rank(A)`,
`eig(A)`, `solve(A,B)`, `dot`, `cross`. Up to 8×8. "Save as A–D" keeps a result.

## Build
    sudo apt install default-jdk aapt android-sdk-platform-23 dalvik-exchange zipalign apksigner zip
    ./build.sh

No Gradle or Android Studio is needed. These are the versions used, all from Ubuntu 24.04:

| Package | Version | Provides |
|---|---|---|
| `default-jdk` | OpenJDK 21 | `javac`, `keytool` |
| `aapt` | 14~beta1 | `aapt2` |
| `android-sdk-platform-23` | 6.0.1 | `android.jar` |
| `dalvik-exchange` | 10.0.0 | the dex compiler |
| `zipalign` | 10.0.0 | |
| `apksigner` | 31.0.2 | |

The app compiles against API 23 because that is what Ubuntu packages, and targets API 35.
Newer APIs, such as vibration effects, are reached through reflection. Set `ANDROID_JAR` to use a
different `android.jar`.

GitHub Actions runs the tests and builds an APK on every push. That APK is signed with a
throwaway key, so it cannot update an installed copy.

The first build creates `debug.keystore` (password `android`) to sign the APK. It is left out of
this repository. Android only installs an update over an app signed with the same key, so keep
the file, or copy in the one you already have. It is a test key, not one for publishing to a store.

## License
Copyright (C) 2026 Vaibhav0278

KalC is free software: you can redistribute it and modify it under the terms of the GNU General
Public License as published by the Free Software Foundation, either version 3 of the License, or
(at your option) any later version. It comes with no warranty. See [LICENSE](LICENSE) for the
full terms.
