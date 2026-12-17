#!/usr/bin/env bash
# Runs the cutaway scene on a headless weston (GPU-backed Xwayland) so it never touches the desktop.
set -euo pipefail
WT=/home/brian/Documents/arffornia/wt-mods-cutaway-spike
OUT=$WT/build/cutaway
mkdir -p "${TMPDIR:-/tmp}/arf-cutaway"; export XDG_RUNTIME_DIR=$(mktemp -d "${TMPDIR:-/tmp}/arf-cutaway/xdgXXXX")
chmod 700 "$XDG_RUNTIME_DIR"
unset WAYLAND_DISPLAY DISPLAY
rm -rf "$WT/run/scene/saves" "$OUT"
cd "$WT"
nix shell nixpkgs#weston -c weston --backend=headless --renderer=gl --xwayland --shell=kiosk --width=1920 --height=1080 \
  --refresh-rate=1000000 --socket=arf-cut --idle-time=0 > "$XDG_RUNTIME_DIR/weston.log" 2>&1 &
WESTON=$!
trap 'kill $WESTON 2>/dev/null || true' EXIT
for i in $(seq 60); do grep -q "xserver listening on display" "$XDG_RUNTIME_DIR/weston.log" && break; sleep 1; done
D=$(grep -o "xserver listening on display :[0-9]*" "$XDG_RUNTIME_DIR/weston.log" | grep -o ":[0-9]*$")
echo "weston X display $D"
export DISPLAY=$D
# the devShell forces Mesa llvmpipe for xvfb; here the frame cost must come from the real GPU
nix develop -c bash -c 'unset LIBGL_ALWAYS_SOFTWARE LIBGL_DRIVERS_PATH; export __GLX_VENDOR_LIBRARY_NAME=nvidia LD_LIBRARY_PATH=/run/opengl-driver/lib:$LD_LIBRARY_PATH; exec ./gradlew --no-daemon -Dorg.gradle.jvmargs=-Xmx1g runClientCutaway -PsceneOut="$0"' "$OUT"
