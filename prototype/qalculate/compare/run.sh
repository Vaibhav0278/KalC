#!/bin/sh
# Compares libqalculate (behind KalC's parser) with KalC's own tests, on this Linux machine.
# Run native/build.sh host first. $WORK must match the one it used.
set -eu
HERE=$(cd "$(dirname "$0")" && pwd)
NATIVE=$HERE/../native
KALC=$HERE/../../..
WORK=${WORK:-$NATIVE/work}
PREFIX=$WORK/host/prefix
OUT=$WORK/compare
rm -rf "$OUT" && mkdir -p "$OUT/classes"
${CXX:-g++} -O2 -std=c++17 -I"$PREFIX/include" $(pkg-config --cflags libxml-2.0) -I"$NATIVE/src" \
    -o "$OUT/repl" "$NATIVE/src/engine.cpp" "$HERE/repl.cpp" \
    "$PREFIX/lib/libqalculate.a" $(pkg-config --libs libxml-2.0) -lmpfr -lgmp -lpthread
SOURCES="$HERE/../app/src/main/java/com/flickcalc/app/QalcBackend.java $HERE/Compare.java"
for c in CalcException Num Matrix Node Parser Formula Engine Quadrature Rational Symbolic \
    Integrator; do SOURCES="$SOURCES $KALC/src/com/flickcalc/app/$c.java"; done
javac -encoding utf-8 -nowarn -d "$OUT/classes" $SOURCES
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$OUT/classes" Compare "$KALC/test/Tests.java" "$HERE/known-differences.tsv" \
    "$OUT/repl" "$PREFIX/share/qalculate"
