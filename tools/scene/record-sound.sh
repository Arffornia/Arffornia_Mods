#!/usr/bin/env bash
# Runs the command given with the game's audio sent to a null sink of its own, recorded into <sceneOut>/sound.wav.
# The speakers and the default sink are left alone. The first line of sound-start.txt is the start of the recording, in ms.
set -euo pipefail
for arg in "$@"; do case "$arg" in -PsceneOut=*) out=${arg#-PsceneOut=} ;; esac; done
mkdir -p "$out"
export PULSE_SERVER=${PULSE_SERVER:-unix:${XDG_RUNTIME_DIR:-/run/user/$(id -u)}/pulse/native}
tools=$(nix build --no-link --print-out-paths nixpkgs#pulseaudio)
libs=$(nix build --no-link --print-out-paths nixpkgs#libpulseaudio)
sink=arf_sound_$$
default=$("$tools/bin/pactl" get-default-sink)
module=$("$tools/bin/pactl" load-module module-null-sink sink_name=$sink sink_properties=device.description=$sink)
recorder=
trap 'kill $recorder 2>/dev/null || true; "$tools/bin/pactl" unload-module "$module"' EXIT
if [ "$("$tools/bin/pactl" get-default-sink)" != "$default" ]; then
  echo "the new sink became the default one, stopping" >&2
  exit 1
fi
"$tools/bin/parec" --device=$sink.monitor --file-format=wav --rate=44100 --channels=2 --latency-msec=20 "$out/sound.wav" &
recorder=$!
date +%s%3N > "$out/sound-start.txt"
env PULSE_SINK=$sink ALSOFT_DRIVERS=pulse LD_LIBRARY_PATH="$libs/lib:${LD_LIBRARY_PATH:-}" "$@"
