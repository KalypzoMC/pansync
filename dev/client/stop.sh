#!/usr/bin/env bash
# Ends test client a or b, only by the pid start.sh wrote and only if that is still our client.
set -euo pipefail
file=$(dirname "$0")/run/${1:?usage: stop.sh <a|b>}/client.pid
[[ -f $file ]] || exit 0
pid=$(cat "$file")
if grep -qz "devlaunchinjector" "/proc/$pid/cmdline" 2>/dev/null && [[ $(readlink "/proc/$pid/cwd") == */dev/client/run/$1 ]]; then
  kill "$pid"
  for _ in $(seq 50); do kill -0 "$pid" 2>/dev/null || break; sleep 0.2; done
fi
rm -f "$file"
