#!/bin/sh
# Usage: build.sh <IRremoteESP8266 checkout> <arduino-heatpumpir checkout> <build dir>
# Compiles both libraries for the PC and writes generated.tsv and heatpumpir.tsv.
set -e
here=$(cd "$(dirname "$0")" && pwd); lib=$1/src; hp=$2; out=$3; mkdir -p "$out/hp"
compile() {  # <object dir> <flags>, sources on stdin
  xargs -P "$(nproc)" -I{} sh -c \
    'o="$1/$(basename "$2" .cpp).o"; [ "$o" -nt "$2" ] || g++ $3 -c "$2" -o "$o"' _ "$1" {} "$2"
}
ls "$lib"/*.cpp "$here/gen.cpp" | compile "$out" \
  "-std=gnu++11 -O1 -w -DUNIT_TEST -D_IR_LOCALE_=en-AU -I$here -I$lib"
g++ "$out"/*.o -o "$out/gen"
"$out/gen" > "$out/generated.tsv"

ls "$hp"/*HeatpumpIR.cpp "$hp"/DaikinHeatpump*.cpp "$hp/HeatpumpIRFactory.cpp" "$hp/IRSender.cpp" "$here/heatpumpir/gen.cpp" \
  | sort -u | compile "$out/hp" "-std=gnu++11 -O1 -w -DARDUINO=100 -I$here/heatpumpir -I$hp"
g++ "$out"/hp/*.o -o "$out/hp-gen"
"$out/hp-gen" airway bgh r51m vaillant $(grep -o 'PSTR("[^"]*")' "$hp/HeatpumpIRFactory.cpp" | cut -d'"' -f2) > "$out/heatpumpir.tsv"
