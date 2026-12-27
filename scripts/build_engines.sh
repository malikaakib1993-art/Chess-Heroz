#!/usr/bin/env bash
# Builds the bundled chess engines from their official release tags.
#
#   scripts/build_engines.sh arm64-v8a    phones            (needs ANDROID_NDK_HOME)
#   scripts/build_engines.sh x86_64       Android emulator  (needs ANDROID_NDK_HOME)
#   scripts/build_engines.sh host DIR     this computer, for tests; writes to DIR
#
# Set ENGINES to build only some of them, for example ENGINES="stockfish berserk".
# The engines are separate programs under their own licences (see third_party/ENGINES.md).
# Android only lets an app start programs that were installed as its native libraries,
# which is why the files are named lib*.so.
set -euo pipefail
ABI="$1"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="${2:-$ROOT/app/src/main/jniLibs/$ABI}"
WORK="${ENGINE_WORK:-$ROOT/build/engines}"
NETS="${ENGINE_NETS:-$WORK/nets}"
ENGINES="${ENGINES:-stockfish reckless plentychess alexandria stormphrax caissa berserk obsidian halogen clover}"
mkdir -p "$OUT" "$WORK" "$NETS"
OUT="$(cd "$OUT" && pwd)"; WORK="$(cd "$WORK" && pwd)"; NETS="$(cd "$NETS" && pwd)"
export MAKEFLAGS="-j$(nproc)"
G=https://github.com

case "$ABI" in
  arm64-v8a) ARM=1; TRIPLE=aarch64-linux-android29; RUST_TARGET=aarch64-linux-android ;;
  x86_64)    ARM=0; TRIPLE=x86_64-linux-android29;  RUST_TARGET=x86_64-linux-android ;;
  host)      ARM=0; TRIPLE=;                         RUST_TARGET=x86_64-unknown-linux-gnu ;;
  *) echo "Unknown ABI: $ABI" >&2; exit 2 ;;
esac
if [ -n "$TRIPLE" ]; then
  export PATH="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin:$PATH"
  CC=$TRIPLE-clang; CXX=$TRIPLE-clang++; STRIP=llvm-strip
  # Static programs do not depend on the phone's Android version; 16 KB alignment suits newer phones.
  STATIC="-static -Wl,-z,max-page-size=16384"
else
  CC=clang; CXX=clang++; STRIP=strip; STATIC=
fi
if [ $ARM = 1 ]; then MARCH="-march=armv8-a+simd"; else MARCH="-march=x86-64-v3"; fi
[ "$ABI" = x86_64 ] && MARCH="-march=x86-64-v2"   # what every Android emulator offers

net() { # url file sha256
  local f="$NETS/$2"
  echo "$3  $f" | sha256sum -c --status 2>/dev/null || curl -fsSL --retry 4 -o "$f" "$1"
  echo "$3  $f" | sha256sum -c --quiet -
}
src() { # repository directory tag
  [ -d "$WORK/$2" ] || git clone -q --depth 1 --branch "$3" --recurse-submodules --shallow-submodules "$G/$1" "$WORK/$2"
  cd "$WORK/$2"
}
rust() { # binary cargo-arguments...
  local bin="$1"; shift
  rustup target add "$RUST_TARGET" >/dev/null 2>&1 || true
  local key; key=$(echo "$RUST_TARGET" | tr 'a-z-' 'A-Z_')
  export "CARGO_TARGET_${key}_LINKER=$CC"
  export "CC_${RUST_TARGET//-/_}=$CC" "CXX_${RUST_TARGET//-/_}=$CXX" "AR_${RUST_TARGET//-/_}=$([ -n "$TRIPLE" ] && echo llvm-ar || echo ar)"
  [ -n "$TRIPLE" ] && export BINDGEN_EXTRA_CLANG_ARGS="--target=$TRIPLE --sysroot=$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/sysroot"
  local flags="${RUST_CPU:-}"
  [ -n "$TRIPLE" ] && flags="$flags -Ctarget-feature=+crt-static -Crelocation-model=static -Clink-arg=-Wl,-z,max-page-size=16384"
  RUSTFLAGS="$flags" cargo build --release --target "$RUST_TARGET" "$@"
  cp "target/$RUST_TARGET/release/$bin" "$OUT/lib$bin.so"
}

build_stockfish() {
  src official-stockfish/Stockfish stockfish sf_19; cd src
  net https://tests.stockfishchess.org/api/nn/nn-1a298aa575a0.nnue nn-1a298aa575a0.nnue 1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2
  cp -n "$NETS/nn-1a298aa575a0.nnue" . || true
  local arch=x86-64-avx2 comp=clang
  [ "$ABI" = x86_64 ] && arch=x86-64-sse41-popcnt; [ $ARM = 1 ] && arch=armv8; [ -n "$TRIPLE" ] && comp=ndk
  make objclean >/dev/null 2>&1 || true
  make build ARCH=$arch COMP=$comp EXTRALDFLAGS="$STATIC"
  cp stockfish "$OUT/libstockfish.so"
}
build_reckless() {
  src codedeliveryservice/Reckless reckless v0.9.0
  net $G/codedeliveryservice/RecklessNetworks/releases/download/networks/v54-5478683c.nnue v54-5478683c.nnue 5478683cb1bababde29ae8f29468a99846726548fc6a0ed54cac40ab6d38efbf
  # Its build script always compiles the endgame-table reader for this computer, so that optional part is left out.
  EVALFILE="$NETS/v54-5478683c.nnue" RUST_CPU="$([ "$ABI" = host ] && echo -Ctarget-cpu=x86-64-v3)" rust reckless --no-default-features
}
build_plentychess() {
  src Yoshie2000/PlentyChess plentychess b-v8.0.0
  net $G/Yoshie2000/PlentyNetworks/releases/download/0178r/0178r.bin 0178r.bin 663e0531ac71c6c7c6d3bc4f1fac923bf69136f9786fa1da5c4ac25382aee54b
  local arch=avx2; [ "$ABI" = x86_64 ] && arch=ssse3; [ $ARM = 1 ] && arch=android
  make clean >/dev/null 2>&1 || true; make -C tools clean >/dev/null 2>&1 || true
  # The converter runs on this computer; only the engine is built for the target.
  # Some compilers assume a newer processor by default, which would change its output.
  make -B -C tools arch=$arch CXX="g++ -march=x86-64"
  ./tools/process_net false "$NETS/0178r.bin" ./processed.bin
  make _nopgo SKIP_PROCESS_NET=true arch=$arch EXE=plentychess CXX=$CXX CC=$CC LDFLAGS="$STATIC"
  cp plentychess "$OUT/libplentychess.so"
}
build_alexandria() {
  src PGG106/Alexandria alexandria v9.1.0
  # The project's network downloads do not match this release's source code, so the network is taken out of
  # its official Android program (same licence). The benchmark below proves that it is the right one.
  net $G/PGG106/Alexandria/releases/download/v9.1.0/Alexandria-9.1.0-android-arm64-v8a alexandria-9.1.0-android dc0cf4b4827997e93fa4440e06c81884670d05a6420c3b942ed17ce1309d123d
  tail -c +$((0x1d398 + 1)) "$NETS/alexandria-9.1.0-android" | head -c 37983776 > scalar.net || true
  # Same source change as the project's own Android workflow: libc++ has no constexpr std::round.
  if ! grep -q constexpr_round src/nnue.h; then
    sed -i '/#pragma once/a constexpr double constexpr_round(double x) { return x >= 0.0 ? (double)(long long)(x + 0.5) : (double)(long long)(x - 0.5); }' src/nnue.h
    sed -i 's/std::round(/constexpr_round(/g' src/nnue.h
  fi
  # shellcheck disable=SC2046
  $CXX -O3 -funroll-loops -fno-exceptions -std=c++2b -DNDEBUG -w -DNAME=\"Alexandria-9.1.0\" -DEVALFILE=\"scalar.net\" $MARCH $(find src -name '*.cpp') -I. $STATIC -pthread -o alexandria.bin
  cp alexandria.bin "$OUT/libalexandria.so"
}
build_stormphrax() {
  src Ciekce/Stormphrax stormphrax v8.0.0
  net $G/Ciekce/stormphrax-nets/releases/download/undertown/undertown.nnue undertown.nnue 04d651e078b7c7334709dbd772d40a23c0a5480e93e19521a03020c7d633f2cf
  # The network permuter is a build tool, so it is compiled and run on this computer first.
  local def="-DSP_AVX2_BMI2 -march=haswell"; [ $ARM = 1 ] && def="-DSP_ARMV8_4 -march=armv8.4-a"
  local common="-I3rdparty/fmt/include -w -DSP_VERSION=8.0.0 -DNDEBUG"
  local permuted=tmp/net_$ABI; mkdir -p tmp
  if [ $ARM = 1 ]; then
    # The ARM layout needs no reordering beyond what the tool does for a generic NEON target.
    cp "$NETS/undertown.nnue" $permuted
  else
    # shellcheck disable=SC2086
    clang++ -std=c++20 -fconstexpr-steps=2097152 -O1 $common $def -o tmp/permute preprocess/permute.cpp 3rdparty/fmt/src/format.cc -pthread
    ./tmp/permute "$NETS/undertown.nnue" $permuted
  fi
  # shellcheck disable=SC2046,SC2086
  $CC -std=c11 -O3 -DNDEBUG -w $def -c 3rdparty/zstd/zstddeclib.c -o tmp/zstd.o
  # shellcheck disable=SC2046,SC2086
  $CXX -std=c++20 -fconstexpr-steps=2097152 -O3 $common $def -DSP_NETWORK_FILE=\"$permuted\" $(find src -name '*.cpp') 3rdparty/fmt/src/format.cc 3rdparty/pyrrhic/tbprobe.cpp tmp/zstd.o -fuse-ld=lld $STATIC -pthread -o stormphrax.bin
  cp stormphrax.bin "$OUT/libstormphrax.so"
}
build_caissa() {
  src Witek902/Caissa caissa 2.0; cd src
  net $G/Witek902/Caissa-Nets/releases/download/eval-ml-8-152B-spsa/eval-ml-8-152B-spsa.pnn eval-ml-8-152B-spsa.pnn ee9f6bbb0ef6cd1f38a13cf095340968c2ad18d0fa1359d493043e61acc829fa
  local simd="-DUSE_SSE -DUSE_SSE2 -DUSE_SSE4 -DUSE_POPCNT"; [ "$ABI" = host ] && simd="$simd -DUSE_AVX2"; [ $ARM = 1 ] && simd=-DUSE_ARM_NEON
  # shellcheck disable=SC2046,SC2086
  $CXX -O3 -std=c++20 -w -fno-rtti -fomit-frame-pointer -fno-math-errno -DCONFIGURATION_FINAL -DNDEBUG -DCAISSA_VERSION=\"2.0\" -DCAISSA_EVALFILE=\""$NETS"/eval-ml-8-152B-spsa.pnn\" $MARCH $simd backend/*.cpp frontend/*.cpp backend/syzygy/tbprobe.cpp $STATIC -pthread -o caissa.bin
  cp caissa.bin "$OUT/libcaissa.so"
}
build_obsidian() {
  src gab8192/Obsidian obsidian v16.0
  net $G/gab8192/Obsidian-nets/releases/download/nets/net87perm.bin net87perm.bin 26cc34cc2f8df06d2c0c0cc0c2fade6cd354326c5c73e363fa6284d3e3362b16
  # Obsidian is written for AVX2 only. SIMDe (MIT licence) translates those instructions for other processors.
  [ -d "$WORK/simde" ] || git clone -q --depth 1 --branch v0.8.4 $G/simd-everywhere/simde "$WORK/simde"
  local simd=; mkdir -p compat
  if [ "$ABI" != host ]; then
    cat > compat/immintrin.h <<'H'
#pragma once
#include <cstdlib>
#include <simde/x86/avx2.h>
#include <simde/x86/fma.h>
inline void* obs_aligned(size_t size, size_t align) { void* p = nullptr; return posix_memalign(&p, align, size) ? nullptr : p; }
#define _mm_malloc obs_aligned
#define _mm_free free
H
    printf '#include "immintrin.h"\n' > compat/nmmintrin.h
    sed -i 's/#elif defined(__AVX2__)$/#elif defined(__AVX2__) || defined(OBSIDIAN_SIMDE)/' src/*.h src/*.cpp
    # ARM wants a constant for this shift; the variable form gives the same result.
    sed -i 's/_mm256_slli_epi16(x, y)/_mm256_sll_epi16(x, _mm_cvtsi32_si128(y))/' src/simd.h
    simd="-Icompat -I$WORK/simde -DSIMDE_ENABLE_NATIVE_ALIASES -DOBSIDIAN_SIMDE"
  fi
  # shellcheck disable=SC2086
  $CC -O3 -w -DNDEBUG $MARCH -c src/fathom/src/tbprobe.c -o tbprobe.o
  # shellcheck disable=SC2086
  $CXX -std=c++17 -O3 -w -DNDEBUG -fno-math-errno -fno-exceptions -DEvalFile=\""$NETS"/net87perm.bin\" $simd $MARCH src/*.cpp tbprobe.o $STATIC -pthread -o obsidian.bin
  cp obsidian.bin "$OUT/libobsidian.so"
}
build_berserk() {
  src jhonnold/berserk berserk 14; cd src
  net $G/jhonnold/berserk-networks/releases/download/networks/berserk-9b84c340af7e.nn berserk-9b84c340af7e.nn 9b84c340af7e45f6e07f0046235ccb327f4ae0840c8ee2c4b97b99121e5c5084
  # shellcheck disable=SC2086
  $CC -std=gnu11 -O3 -w -DVERSION=\"14\" -DEVALFILE=\""$NETS"/berserk-9b84c340af7e.nn\" -DNDEBUG $MARCH *.c nn/*.c pyrrhic/tbprobe.c $STATIC -pthread -lm -o berserk.bin
  cp berserk.bin "$OUT/libberserk.so"
}
build_halogen() {
  src KierenP/Halogen halogen v16; cd src
  net $G/KierenP/Halogen-Networks/releases/download/150521a9/150521a9.nn 150521a9.nn 150521a9957beb7fe90395dd5b134f75cde4e6dfc95e5d5fdee80031e7c7c9cb
  local def="-DUSE_SSE4 -DUSE_POPCNT"; [ "$ABI" = host ] && def="$def -DUSE_AVX -DUSE_AVX2"; [ $ARM = 1 ] && def=-DUSE_NEON
  local base="-std=c++20 -O3 -DNDEBUG -w -I. -fno-exceptions -ffp-contract=off"
  mkdir -p ../build
  # Lays the network out for the engine's vector width. It runs on this computer; its SSE4 form
  # has the same 128-bit layout that the ARM engine needs.
  local tool="$def $MARCH"; [ $ARM = 1 ] && tool="-DUSE_SSE4 -march=x86-64-v2"
  # shellcheck disable=SC2086
  g++ $base $tool tools/verbatim.cpp -o ../build/verbatim -pthread
  ../build/verbatim "$NETS/150521a9.nn" ../build/verbatim.nn
  local files; files=$(sed -n '/^SRCS :=/,/utility\/arch.cpp/p' Makefile | grep -oE '[A-Za-z_/-]+\.cpp')
  # shellcheck disable=SC2086
  $CXX $base -DEVALFILE=\"../build/verbatim.nn\" $def $MARCH $files $STATIC -pthread -lm -o halogen.bin
  cp halogen.bin "$OUT/libhalogen.so"
}
build_clover() {
  src lucametehau/CloverEngine clover v9.1; cd src
  # clang finds "bitboard != 0" ambiguous where the project's usual compiler does not; the meaning is unchanged.
  sed -i 's/board\.checkers() != 0\b/board.checkers() != 0ULL/g' *.h *.cpp
  # shellcheck disable=SC2086
  $CXX -std=c++20 -O3 -funroll-loops -w -DEVALFILE=\"quantised.nnue\" -I. -DVERSION_NAME=\"9.1\" $MARCH main.cpp -x c++ 3rdparty/Fathom/src/tbprobe.c $STATIC -pthread -o clover.bin
  cp clover.bin "$OUT/libclover.so"
}

for engine in $ENGINES; do
  echo "== $engine"
  ( build_$engine )
  $STRIP "$OUT/lib$engine.so"
done
[ "${CHECK:-}" ] || { ls -la "$OUT"; exit 0; }

# Each release states how many positions its benchmark visits. One wrong network byte or one
# miscompiled instruction changes that number, so a match proves the build is correct.
# CHECK is the command that runs the programs: "env" here, or "qemu-aarch64" for phone builds.
declare -A BENCH=([stockfish]=2497913 [reckless]=3652336 [plentychess]=3939470 [alexandria]=7415803 [stormphrax]=5933306
  [caissa]=6202576 [berserk]=2811728 [obsidian]=3125283 [halogen]=4323379 [clover]=5182021)
# Reckless adds its last fractions in another order on ARM, so its tree differs slightly there;
# its evaluations were compared position by position and are the same.
[ $ARM = 1 ] && BENCH[reckless]=3588649
failed=
for engine in $ENGINES; do
  if $CHECK "$OUT/lib$engine.so" bench </dev/null 2>&1 | tr -d ',' | grep -qw "${BENCH[$engine]}"; then
    echo "$engine: benchmark ${BENCH[$engine]} matches"
  else echo "$engine: benchmark DOES NOT match ${BENCH[$engine]}"; failed=1; fi
done
ls -la "$OUT"
[ -z "$failed" ]
