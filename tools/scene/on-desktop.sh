#!/usr/bin/env bash
# Stands in for xvfb-run in `make scene` (make rocket-demo): runs the game on the desktop with the machine's own GPU
# driver, which the devShell replaces by Mesa's software one for xvfb. xvfb-run's own flags are dropped.
set -euo pipefail
while [ $# -gt 0 ]; do
  case "$1" in
    -a) shift ;;
    -s|-n|-f|-e) shift 2 ;;
    *) break ;;
  esac
done
unset LIBGL_ALWAYS_SOFTWARE LIBGL_DRIVERS_PATH
if [ -d /run/opengl-driver/lib ]; then
  export LD_LIBRARY_PATH=/run/opengl-driver/lib:${LD_LIBRARY_PATH:-}
fi
if command -v nvidia-smi >/dev/null; then
  export __GLX_VENDOR_LIBRARY_NAME=nvidia
else
  unset __GLX_VENDOR_LIBRARY_NAME
fi
exec "$@"
