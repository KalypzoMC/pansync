#!/usr/bin/env bash
# Starts test client a or b on the local network: start.sh <a|b>. stop.sh ends it again.
set -euo pipefail
cd "$(dirname "$0")"
case "${1:-}" in
  a) name=PanTestA port=1121 ;;
  b) name=PanTestB port=1122 ;;
  *) echo "usage: start.sh <a|b>" >&2; exit 2 ;;
esac
run=$PWD/run/$1
if [[ -f $run/client.pid ]] && kill -0 "$(cat "$run/client.pid")" 2>/dev/null; then
  echo "client $1 is running already"; exit 0
fi
[[ -s build/classpath.txt ]] || ./gradlew --no-daemon -q launchFiles
mkdir -p "$run/mods" "$run/config"
cp ../jars/FIM-Fabric-0.8.0+mc26.3.jar "$run/mods/"
echo "{\"enabled\":true,\"port\":$port,\"token\":\"pansync-$1\"}" > "$run/config/fim-claude.json"
cat > "$run/options.txt" <<'O'
version:5023
soundCategory_master:0.0
tutorialStep:none
onboardAccessibility:false
skipMultiplayerWarning:true
joinedFirstServer:true
lastServer:127.0.0.1:25565
pauseOnLostFocus:false
narrator:0
enableVsync:false
inactivityFpsLimit:"minimized"
maxFps:30
renderDistance:4
simulationDistance:5
guiScale:2
graphicsPreset:"fast"
O
# The packs of the test servers are accepted without asking
python3 - "$run/servers.dat" <<'PY'
import struct, sys
s = lambda v: struct.pack(">H", len(v)) + v.encode()
server = b"\x08" + s("name") + s("pansync-dev") + b"\x08" + s("ip") + s("127.0.0.1:25565") + b"\x01" + s("acceptTextures") + b"\x01\x00"
open(sys.argv[1], "wb").write(b"\x0a" + s("") + b"\x09" + s("servers") + b"\x0a" + struct.pack(">i", 1) + server + b"\x00")
PY
cache=$PWD/.gradle/loom-cache
cat > "$run/launch.sh" <<L
#!/usr/bin/env bash
cd "$run"
echo \$\$ > client.pid
exec java -Xmx1400M -XX:+UseSerialGC --enable-native-access=ALL-UNNAMED \\
  -Dfabric.dli.config="$cache/launch.cfg" -Dfabric.dli.env=client \\
  -Dfabric.dli.main=net.fabricmc.loader.impl.launch.knot.KnotClient \\
  -cp "$(cat build/classpath.txt)" net.fabricmc.devlaunchinjector.Main \\
  --username "$name" --gameDir "$run" --width 1280 --height 720 \\
  --quickPlayMultiplayer 127.0.0.1:25565 > client.log 2>&1 < /dev/null
L
chmod +x "$run/launch.sh"
rm -f "$run/client.pid"
# On Hyprland the window opens on a workspace of its own, so it never takes the focus from the user.
if ! hyprctl dispatch "hl.dsp.exec_cmd(\"$run/launch.sh\", { workspace = \"name:pansync silent\" })" 2>/dev/null | grep -qx ok; then
  setsid "$run/launch.sh" &
fi
for _ in $(seq 50); do [[ -s $run/client.pid ]] && break; sleep 0.1; done
echo "client $1 started, pid $(cat "$run/client.pid")"
