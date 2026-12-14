#!/bin/sh
# Builds KalC.apk without Gradle.
# Ubuntu/Debian: apt install default-jdk aapt android-sdk-platform-23 dalvik-exchange zipalign apksigner zip
set -eu
cd "$(dirname "$0")"
JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
OUT=build
rm -rf "$OUT" && mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/test"

# Everything except the Android screens is plain Java and is tested here.
PURE=""
for c in CalcException Num Matrix Node Parser Formula Engine Quadrature Rational Symbolic \
    Integrator Editor Flick Units Tools Spoken Handoff; do PURE="$PURE src/com/flickcalc/app/$c.java"; done
javac -encoding utf-8 -nowarn -d "$OUT/test" $PURE test/Tests.java
java -cp "$OUT/test" Tests

# Names of newer manifest attributes that the old android.jar lacks.
aapt2 compile --dir platform/res -o "$OUT/platform.zip"
aapt2 link --manifest platform/AndroidManifest.xml -o "$OUT/platform.apk" "$OUT/platform.zip"

aapt2 compile --dir res -o "$OUT/res.zip"
aapt2 link -I "$JAR" -I "$OUT/platform.apk" --manifest AndroidManifest.xml --java "$OUT/gen" \
    --min-sdk-version 26 --target-sdk-version 35 --version-code 6 --version-name 2.4 \
    -o "$OUT/unsigned.apk" "$OUT/res.zip"

# Java 8 bytecode, and no lambdas: dx cannot translate them.
javac -encoding utf-8 -source 8 -target 8 -Xlint:-options -bootclasspath "$JAR" \
    -d "$OUT/classes" $(find src "$OUT/gen" -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output="$OUT/classes.dex" "$OUT/classes"
(cd "$OUT" && zip -q unsigned.apk classes.dex)

zipalign -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
[ -f debug.keystore ] || keytool -genkeypair -keystore debug.keystore -storepass android \
    -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=KalC Debug"
apksigner sign --ks debug.keystore --ks-pass pass:android --out KalC.apk "$OUT/aligned.apk"
apksigner verify KalC.apk
echo "Built KalC.apk"
