#!/usr/bin/env bash
# Runs a command on a headless weston (GPU-backed Xwayland), so a game client renders on the real GPU without
# touching the desktop. The devShell forces Mesa llvmpipe for xvfb; frame times must come from the GPU.
# Takes xvfb-run's place in make targets: its -a and -s <screen> options are skipped.
set -euo pipefail
while [ $# -gt 0 ]; do
  case $1 in -a) shift ;; -s) shift 2 ;; *) break ;; esac
done
work=$(mktemp -d "${TMPDIR:-/tmp}/arf-weston.XXXX")
chmod 700 "$work"
export XDG_RUNTIME_DIR=$work
unset WAYLAND_DISPLAY DISPLAY
nix shell nixpkgs#weston -c weston --backend=headless --renderer=gl --xwayland --shell=kiosk --width=1920 --height=1080 \
  --refresh-rate=1000000 --socket=arf-gpu --idle-time=0 > "$work/weston.log" 2>&1 &
weston=$!
trap 'kill $weston 2>/dev/null || true; rm -rf "$work"' EXIT
for _ in $(seq 60); do grep -q "xserver listening on display" "$work/weston.log" && break; sleep 1; done
DISPLAY=$(grep -o "xserver listening on display :[0-9]*" "$work/weston.log" | grep -o ":[0-9]*$")
export DISPLAY
unset LIBGL_ALWAYS_SOFTWARE LIBGL_DRIVERS_PATH
export __GLX_VENDOR_LIBRARY_NAME=nvidia LD_LIBRARY_PATH=/run/opengl-driver/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}
"$@"
