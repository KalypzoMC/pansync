#!/usr/bin/env bash
# Loads the pinned versions into dev/jars/. Existing files are kept.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p jars
FIM=../../../00_einjojo/FIM-Fabric/versions/26.3/build/libs/FIM-Fabric-0.8.0+mc26.3.jar
CE=~/Downloads/craft-engine-paper-plugin-26.11.jar

release() { # repo tag file
  [[ -s jars/$3 ]] || gh release download "$2" -R "$1" -p "$3" -D jars
}
release Winds-Studio/Leaf ver-26.3 leaf-26.3-44.jar
if [[ ! -s jars/paper-26.3-273.jar ]]; then # only for the scenario "paper"
  sum=2279e4e07120679c8847eee24565b37494b8189b7fd9f33767a3757f2f041364
  curl -fsSL -o jars/paper.part "https://fill-data.papermc.io/v1/objects/$sum/paper-26.3-273.jar"
  echo "$sum  jars/paper.part" | sha256sum -c --quiet
  mv jars/paper.part jars/paper-26.3-273.jar
fi
release KalypzoMC/pantheon v0.7.0 pantheon-paper-0.7.0.jar
release KalypzoMC/pantheon v0.7.0 pantheon-velocity-0.7.0.jar
[[ -s "jars/$(basename "$FIM")" ]] || cp "$FIM" jars/
[[ -s "jars/$(basename "$CE")" ]] || cp "$CE" jars/

# CraftEngine's own config with a pack host the clients on this machine can reach, one port per server.
for entry in citybuild:8163 farmwelt:8164; do
  python3 - "jars/$(basename "$CE")" "jars/craftengine-${entry%:*}.yml" "${entry#*:}" <<'PY'
import sys, zipfile
jar, out, port = sys.argv[1:]
text = zipfile.ZipFile(jar).read("config.yml").decode()
for old, new in {
    '    ip: "auto"': '    ip: "127.0.0.1"',
    '    port: "auto"': f'    port: {port}',
    "metrics: true": "metrics: false",
    "update-checker: true": "update-checker: false",
    "      qps_per_ip: 10/60": "      qps_per_ip: 1000/60",
}.items():
    if text.count(old) != 1:
        sys.exit(f"CraftEngine config changed, expected exactly one {old!r}")
    text = text.replace(old, new)
open(out, "w").write(text)
PY
done
ls jars
