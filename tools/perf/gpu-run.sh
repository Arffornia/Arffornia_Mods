#!/usr/bin/env bash
# Stands in for xvfb-run in `make scene` (make perf-client): runs the command on a headless weston with GPU-backed
# Xwayland, so frame times come from the real GPU and the game never takes the desktop. xvfb-run's own flags are dropped.
set -euo pipefail
while [ $# -gt 0 ]; do
  case "$1" in
    -a) shift ;;
    -s|-n|-f|-e) shift 2 ;;
    *) break ;;
  esac
done
runtime=$(mktemp -d "${TMPDIR:-/tmp}/arf-perf-XXXXXX")
chmod 700 "$runtime"
export XDG_RUNTIME_DIR=$runtime
unset WAYLAND_DISPLAY DISPLAY
nix shell nixpkgs#weston -c weston --backend=headless --renderer=gl --xwayland --shell=kiosk --width="${ARF_GPU_WIDTH:-1600}" --height="${ARF_GPU_HEIGHT:-900}" \
  --refresh-rate=1000000 --socket=arf-perf --idle-time=0 > "$runtime/weston.log" 2>&1 &
weston=$!
trap 'kill $weston 2>/dev/null || true; rm -rf "$runtime"' EXIT
for _ in $(seq 60); do grep -q "xserver listening on display" "$runtime/weston.log" && break; sleep 1; done
DISPLAY=$(grep -o "xserver listening on display :[0-9]*" "$runtime/weston.log" | grep -o ":[0-9]*$")
export DISPLAY
# The devShell forces Mesa llvmpipe for xvfb; frame times must come from the host GPU driver.
unset LIBGL_ALWAYS_SOFTWARE LIBGL_DRIVERS_PATH
if [ -d /run/opengl-driver/lib ]; then
  export LD_LIBRARY_PATH=/run/opengl-driver/lib:${LD_LIBRARY_PATH:-}
fi
if command -v nvidia-smi >/dev/null; then
  export __GLX_VENDOR_LIBRARY_NAME=nvidia
  gpu=$(nvidia-smi --query-gpu=name,driver_version --format=csv,noheader | head -1)
else
  unset __GLX_VENDOR_LIBRARY_NAME
  gpu=unknown
fi
for arg in "$@"; do
  case "$arg" in -PsceneOut=*) out=${arg#-PsceneOut=}; mkdir -p "$out"; printf '%s\n' "$gpu" > "$out/gpu.txt" ;; esac
done
"$@"
