#!/usr/bin/env bash
# Measures the pack's key bindings on a fresh client and refreshes the snapshots the key tests read:
#   src/test/resources/keys/pack-keys.txt           the default binding each mod gives its keys
#   src/test/resources/keys/pack-key-conflicts.txt  what the Controls screen flags once pack-defaults.txt is applied
# Usage: tools/keys/dump.sh <pack-client-dir>
#   <pack-client-dir>: a launcher install (holds mods/, config/...). It is only read: the client runs on a throwaway
#   copy without options.txt, as a first launch, with build/libs/arffornia.jar (run `make build` first).
# Run it after the mod list or src/main/resources/arffornia/keys/pack-defaults.txt changes. Needs Xvfb, Java 21 and Nix
# (portablemc and the X/audio libraries LWJGL loads); the client never opens a window on your display.
set -euo pipefail

if [[ $# -ne 1 ]]; then
  echo "usage: $0 <pack-client-dir>" >&2
  exit 2
fi
repo=$(cd "$(dirname "$0")/../.." && pwd)
pack=$(realpath "$1")
[[ -d "$pack/mods" ]] || { echo "no mods/ in $pack" >&2; exit 1; }
jar="$repo/build/libs/arffornia.jar"
[[ -f "$jar" ]] || { echo "no $jar: run make build" >&2; exit 1; }

cache="${XDG_CACHE_HOME:-$HOME/.cache}/arffornia/icon-export"
work=$(mktemp -d "${TMPDIR:-/tmp}/arffornia-keys.XXXXXX")
display=":$((90 + RANDOM % 9))"
xvfb_pid=
cleanup() {
  if [[ -n "$xvfb_pid" ]]; then
    kill "$xvfb_pid" 2> /dev/null || true
  fi
  rm -rf "$work"
}
trap cleanup EXIT
mkdir -p "$cache/mc" "$work/client" "$work/out"
for dir in mods config defaultconfigs kubejs; do
  if [[ -d "$pack/$dir" ]]; then
    cp -a "$pack/$dir" "$work/client/"
  fi
done
cp "$jar" "$work/client/mods/arffornia.jar"

libs=/run/opengl-driver/lib
for pkg in openal libpulseaudio libx11 libxcursor libxinerama libxi libxrender \
  libxtst libxxf86vm libxext; do
  libs="$libs:$(nix build --no-link --print-out-paths "nixpkgs#$pkg" | tail -1)/lib"
done
java_bin=${JAVA_BIN:-$(command -v java)}

Xvfb "$display" -screen 0 1280x720x24 > /dev/null 2>&1 &
xvfb_pid=$!
sleep 2
echo "Measuring the key bindings of $pack"
LD_LIBRARY_PATH="$libs" DISPLAY="$display" nix shell nixpkgs#portablemc -c \
  portablemc --main-dir "$cache/mc" start neoforge::21.1.172 \
  --mc-dir "$work/client" --jvm "$java_bin" \
  --jvm-arg=-Xmx6G --jvm-arg="-Darffornia.dumpKeys=$work/out" \
  --resolution 854x480 -u KeyDump > "$work/run.log" 2>&1 || true

if [[ ! -f "$work/out/pack-key-conflicts.txt" ]]; then
  echo "dump failed; client log tail:" >&2
  tail -n 40 "$work/client/logs/latest.log" >&2 || tail -n 40 "$work/run.log" >&2
  exit 1
fi
cp "$work/out/pack-keys.txt" "$work/out/pack-key-conflicts.txt" "$repo/src/test/resources/keys/"
grep -i "pack key defaults" "$work/client/logs/latest.log" | sed 's/.*]: //' | cut -c1-120 || true
echo "$(wc -l < "$work/out/pack-keys.txt") bindings; conflicts by kind:"
tail -n +2 "$work/out/pack-key-conflicts.txt" | cut -d' ' -f1 | sort | uniq -c
