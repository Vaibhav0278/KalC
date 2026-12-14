#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Builds libqalculate and KalC's bridge to it.
#
#   ./build.sh host                  test on this Linux machine
#   ./build.sh android arm64-v8a     libkalcq.so for a phone (needs $ANDROID_NDK)
#   ./build.sh android x86_64        libkalcq.so for an emulator
#
# Host mode uses the system's GMP, MPFR and libxml2 (apt install libgmp-dev libmpfr-dev
# libxml2-dev). Both modes need g++, make, pkg-config, intltool, patch and curl.
# Downloads and object files go to $WORK (default: ./work beside this script).
set -euo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
APP=$HERE/../app/src/main
WORK=${WORK:-$HERE/work}
MODE=${1:?usage: build.sh host|android [abi]}
ABI=${2:-host}
JOBS=$(nproc)
API=26
PREFIX=$WORK/$ABI/prefix
mkdir -p "$WORK/src" "$WORK/$ABI" "$PREFIX"

QALC=libqalculate-5.13.2
QALC_SHA=81af6c54018d5cbc9ce4df5a82c3ffb7b195193d72dcabb904f522b69936f3e6
GMP=gmp-6.3.0
GMP_SHA=a3c2b80201b89e68616f4ad30bc66aee4927c3ce50e33929ca819d5c43538898
MPFR=mpfr-4.2.2
MPFR_SHA=b67ba0383ef7e8a8563734e2e889ef5ec3c3b898a01d00fa0a6869ad81c6ce01
XML=libxml2-2.15.4
XML_SHA=98087fd181d9070724f3fbc65c7377db03038eb92bd882374daff44940138821

# fetch <file> <sha256> <url>...   keeps a download only if its checksum matches
fetch() {
    local file=$WORK/src/$1 sha=$2
    shift 2
    [ -f "$file" ] && echo "$sha  $file" | sha256sum -c --status && return 0
    local url
    for url in "$@"; do
        curl -fsSL --retry 3 --connect-timeout 30 -o "$file" "$url" || continue
        echo "$sha  $file" | sha256sum -c && return 0
    done
    echo "Could not download $(basename "$file") with the expected checksum" >&2
    return 1
}

unpack() {  # unpack <file>   into a fresh directory under $WORK/$ABI
    local name=${1%.tar.*}
    rm -rf "${WORK:?}/$ABI/$name"
    tar -xf "$WORK/src/$1" -C "$WORK/$ABI"
}

fetch $QALC.tar.gz $QALC_SHA \
    https://github.com/Qalculate/libqalculate/releases/download/v5.13.2/$QALC.tar.gz

CONFIGURE_HOST=()
QALC_EXTRA=()
if [ "$MODE" = android ]; then
    : "${ANDROID_NDK:?set ANDROID_NDK to the NDK directory}"
    TOOLS=$ANDROID_NDK/toolchains/llvm/prebuilt/linux-x86_64/bin
    case $ABI in
        arm64-v8a) TRIPLE=aarch64-linux-android ;;
        x86_64)    TRIPLE=x86_64-linux-android ;;
        *) echo "Unsupported ABI: $ABI" >&2; exit 1 ;;
    esac
    export CC=$TOOLS/$TRIPLE$API-clang CXX=$TOOLS/$TRIPLE$API-clang++
    export AR=$TOOLS/llvm-ar RANLIB=$TOOLS/llvm-ranlib STRIP=$TOOLS/llvm-strip NM=$TOOLS/llvm-nm
    export CFLAGS="-O2 -fPIC" CXXFLAGS="-O2 -fPIC"
    export CPPFLAGS="-I$PREFIX/include" LDFLAGS="-L$PREFIX/lib -static-libstdc++"
    export PKG_CONFIG_LIBDIR=$PREFIX/lib/pkgconfig PKG_CONFIG="pkg-config --static"
    CONFIGURE_HOST=(--build="$(gcc -dumpmachine)" --host=$TRIPLE)
    # libqalculate also looks for a compiler for the build machine, and hands it the C standard
    # flag chosen for the NDK's clang. Skip C23, which an older gcc does not know by that name.
    QALC_EXTRA=(CC_FOR_BUILD=gcc ac_cv_prog_cc_c23=no)

    fetch $GMP.tar.xz $GMP_SHA \
        https://gmplib.org/download/gmp/$GMP.tar.xz https://ftpmirror.gnu.org/gmp/$GMP.tar.xz
    fetch $MPFR.tar.xz $MPFR_SHA \
        https://ftp.gnu.org/gnu/mpfr/$MPFR.tar.xz https://ftpmirror.gnu.org/mpfr/$MPFR.tar.xz
    fetch $XML.tar.xz $XML_SHA \
        https://download.gnome.org/sources/libxml2/2.15/$XML.tar.xz

    if [ ! -f "$PREFIX/lib/libgmp.a" ]; then
        unpack $GMP.tar.xz
        (cd "$WORK/$ABI/$GMP" && ./configure "${CONFIGURE_HOST[@]}" --prefix="$PREFIX" \
            --disable-shared --enable-static --with-pic && make -j"$JOBS" && make install)
    fi
    if [ ! -f "$PREFIX/lib/libmpfr.a" ]; then
        unpack $MPFR.tar.xz
        (cd "$WORK/$ABI/$MPFR" && ./configure "${CONFIGURE_HOST[@]}" --prefix="$PREFIX" \
            --with-gmp="$PREFIX" --disable-shared --enable-static --with-pic \
            && make -j"$JOBS" && make install)
    fi
    if [ ! -f "$PREFIX/lib/libxml2.a" ]; then
        unpack $XML.tar.xz
        (cd "$WORK/$ABI/$XML" && ./configure "${CONFIGURE_HOST[@]}" --prefix="$PREFIX" \
            --disable-shared --enable-static --with-pic \
            --without-python --without-iconv --without-zlib --without-http --without-modules \
            && make -j"$JOBS" && make install)
    fi
fi

if [ ! -f "$PREFIX/lib/libqalculate.a" ]; then
    unpack $QALC.tar.gz
    (cd "$WORK/$ABI/$QALC" \
        && patch -p1 < "$HERE/patches/android.patch" \
        && ./configure "${CONFIGURE_HOST[@]}" --prefix="$PREFIX" \
            --disable-shared --enable-static --with-pic --disable-nls --disable-textport \
            ${QALC_EXTRA[@]+"${QALC_EXTRA[@]}"} \
            --without-libcurl --without-icu --without-gnuplot-call --disable-insecure \
        && make -j"$JOBS" -C libqalculate && make -C libqalculate install \
        && make -C data && make -C data install)
fi

XML_CFLAGS=$(${PKG_CONFIG:-pkg-config} --cflags libxml-2.0)
FLAGS="-O2 -fPIC -std=c++17 -Wall -I$PREFIX/include $XML_CFLAGS"

if [ "$MODE" = host ]; then
    ${CXX:-g++} $FLAGS -o "$WORK/$ABI/host_test" "$HERE/src/engine.cpp" "$HERE/src/host_test.cpp" \
        "$PREFIX/lib/libqalculate.a" $(pkg-config --libs libxml-2.0) -lmpfr -lgmp -lpthread
    "$WORK/$ABI/host_test" "$PREFIX/share/qalculate" "$APP/assets/selftest.tsv"
else
    OUT=$APP/jniLibs/$ABI
    mkdir -p "$OUT" "$APP/assets/definitions"
    $CXX $FLAGS -shared -static-libstdc++ -o "$OUT/libkalcq.so" \
        "$HERE/src/engine.cpp" "$HERE/src/jni.cpp" \
        "$PREFIX/lib/libqalculate.a" "$PREFIX/lib/libxml2.a" \
        "$PREFIX/lib/libmpfr.a" "$PREFIX/lib/libgmp.a" -lm \
        -Wl,--exclude-libs,ALL -Wl,--no-undefined -Wl,-z,max-page-size=16384
    $STRIP --strip-unneeded "$OUT/libkalcq.so"
    cp "$PREFIX"/share/qalculate/*.xml "$APP/assets/definitions/"
    ls -l "$OUT/libkalcq.so"
    du -sh "$APP/assets/definitions"
fi
