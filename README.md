<img src="docs/icon.png" alt="CalC icon" width="96">

# CalC 2

An offline scientific calculator for Android 8.0+ with flick input and haptic feedback.
Inspired by UniCalculator's feature set; the code is written from scratch.

## Screens

<p>
  <img src="docs/screens/scientific.png" alt="Scientific keypad with an integral" width="200">
  <img src="docs/screens/flick.png" alt="Flicking up on sin to get asin" width="200">
  <img src="docs/screens/matrix.png" alt="Solving a matrix equation" width="200">
  <img src="docs/screens/convert.png" alt="Converting metres to feet" width="200">
</p>

These are previews drawn from the app's own screen code with a simplified layout, not captures from a phone.

## Keys
Tap for the main symbol, swipe toward a small label for the other one. Labels in the bottom
corners are left and right flicks. Hold a key to preview its choices.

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

The first build creates `debug.keystore` (password `android`) to sign the APK. It is left out of
this repository. Android only installs an update over an app signed with the same key, so keep
the file, or copy in the one you already have. It is a test key, not one for publishing to a store.

## License
Copyright (C) 2026 Vaibhav0278

CalC is free software: you can redistribute it and modify it under the terms of the GNU General
Public License as published by the Free Software Foundation, either version 3 of the License, or
(at your option) any later version. It comes with no warranty. See [LICENSE](LICENSE) for the
full terms.
