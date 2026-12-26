#!/usr/bin/env bash
# Start of every session: brings up network and clients if needed and plays a short switch.
set -euo pipefail
cd "$(dirname "$0")/.."
dev/fetch-jars.sh > /dev/null
./gradlew -q :paper:shadowJar :probe:shadowJar
python3 -m unittest discover -s dev/testkit/tests 2>&1 | tail -1
python3 - <<'PY'
import sys
sys.path.insert(0, "dev/testkit")
import fim, net
if net.not_ready(net._ps()):
    net.up()
for client in (fim.A, fim.B):
    client.start(wait=0)
    client.answering(90)
for client in (fim.A, fim.B):
    client.reconnect(90)
PY
python3 dev/testkit/scenarios/s01_smoke.py
