#!/usr/bin/env bash
# Runs the command given with the game's audio recorded into <sceneOut>/sound.wav, on a PulseAudio server of its own whose
# only output is a null sink. The game opens the default device by name and ignores PULSE_SINK, so on the desktop's server it
# would play on the speakers; this one has none. sound-start.txt holds the start of the recording, in ms.
set -euo pipefail
for arg in "$@"; do case "$arg" in -PsceneOut=*) out=${arg#-PsceneOut=} ;; esac; done
mkdir -p "$out"
tools=$(nix build --no-link --print-out-paths nixpkgs#pulseaudio)
libs=$(nix build --no-link --print-out-paths nixpkgs#libpulseaudio)
home=$(mktemp -d "${TMPDIR:-/tmp}/arf-sound-XXXXXX")
server= recorder=
trap 'kill $recorder $server 2>/dev/null || true; rm -rf "$home"' EXIT
env -u PULSE_SERVER HOME="$home" XDG_RUNTIME_DIR="$home" XDG_CONFIG_HOME="$home" PULSE_RUNTIME_PATH="$home/run" PULSE_STATE_PATH="$home/state" DBUS_SESSION_BUS_ADDRESS=unix:path=/dev/null \
  "$tools/bin/pulseaudio" -n --daemonize=no --use-pid-file=no --exit-idle-time=-1 --disable-shm=yes \
  -L "module-null-sink sink_name=recorded rate=44100 channels=2" -L "module-native-protocol-unix auth-anonymous=1 socket=$home/native" > "$out/pulse.log" 2>&1 &
server=$!
export PULSE_SERVER=unix:$home/native
for _ in $(seq 50); do "$tools/bin/pactl" info > /dev/null 2>&1 && break; sleep 0.1; done
if [ "$("$tools/bin/pactl" list short sinks | cut -f2)" != recorded ]; then
  echo "the private audio server is not ready, or has another output: not starting the game" >&2
  exit 1
fi
"$tools/bin/parec" --device=recorded.monitor --file-format=wav --rate=44100 --channels=2 --latency-msec=20 "$out/sound.wav" &
recorder=$!
date +%s%3N > "$out/sound-start.txt"
# pulse and nothing after it: without its server the game stays silent instead of trying ALSA or PipeWire.
env ALSOFT_DRIVERS=pulse LD_LIBRARY_PATH="$libs/lib:${LD_LIBRARY_PATH:-}" "$@"
