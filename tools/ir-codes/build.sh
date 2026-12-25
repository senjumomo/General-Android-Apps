#!/bin/sh
# Usage: build.sh <IRremoteESP8266 checkout> <build dir>
# Compiles the library for the PC and writes <build dir>/generated.tsv.
set -e
here=$(cd "$(dirname "$0")" && pwd); lib=$1/src; out=$2; mkdir -p "$out"
flags="-std=gnu++11 -O1 -w -DUNIT_TEST -D_IR_LOCALE_=en-AU -I$here -I$lib"
ls "$lib"/*.cpp "$here/gen.cpp" | xargs -P "$(nproc)" -I{} sh -c \
  'o="$1/$(basename "$2" .cpp).o"; [ "$o" -nt "$2" ] || g++ $3 -c "$2" -o "$o"' _ "$out" {} "$flags"
g++ "$out"/*.o -o "$out/gen"
"$out/gen" > "$out/generated.tsv"
