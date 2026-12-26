import json
import pathlib
import re
import sys

sys.path.insert(0, str(pathlib.Path(__file__).parents[1]))
import dump
import net
from report import REPO, Report

DUMP = REPO / "../../03_totorix/player-dashboard/prod_20261214-0043.dump"
PRIVATE = REPO / "dev/private"

DISC = '{count:1,id:"minecraft:music_disc_13",components:{"minecraft:jukebox_playable":"totorix:music.pudding"}}'
CASES = {
    "platte": DISC,
    "shulkerkiste": f'{{count:1,id:"minecraft:shulker_box",components:{{"minecraft:container":[{{slot:3,item:{DISC}}}]}}}}',
    "buendel": f'{{count:1,id:"minecraft:bundle",components:{{"minecraft:bundle_contents":[{DISC}]}}}}',
}
WORDS = {"error": "Fehler", "changed": "still verändert", "complete": "vollständig"}


def probe(stream: net.LogStream, server: str, command: str, seconds: float) -> dict:
    mark = stream.mark()
    net.rcon(server, command)
    line = stream.wait(lambda l: l.startswith(server) and "PROBE {" in l, seconds, mark)
    if line is None:
        raise net.NetError(f"no answer to {command}")
    return json.loads(line.split("PROBE ", 1)[1])


def main() -> bool:
    with Report("s02-items", "Jeder Fall hat ein Ergebnis, mit Song sind alle drei vollständig") as r:
        for name, snbt in CASES.items():
            text = snbt[:-1] + ",DataVersion:5023}"
            (PRIVATE / f"{name}.snbt").write_text(text)
        with net.LogStream(*net.SERVERS) as stream:
            for server, song in (("farmwelt", "ohne"), ("citybuild", "mit")):
                for name in CASES:
                    answer = probe(stream, server, f"probe item /private/{name}.snbt", 20)
                    detail = answer.get("error") or answer.get("lost") or ""
                    r.step(f"{name} {song} Song ({server}): {WORDS[answer['result']]} {detail[:400]}")
                    if song == "mit":
                        r.check(f"{name} mit Song ist vollständig", answer["result"], "complete")
            if DUMP.exists():
                count = dump.latest_items(DUMP, PRIVATE / "items.jsonl")
                sums = probe(stream, "citybuild", "probe bulk /private/items.jsonl", 120)
                r.check("Alle Items des Dumps verarbeitet", sum(v for k, v in sums.items() if k.endswith(" items")), count)
                table = "\n".join(f"{k}: {v}" for k, v in sorted(sums.items()))
                r.check("Die Summen enthalten keine UUID", re.search(r"[0-9a-f]{8}-[0-9a-f]{4}-", table), None)
                r.attach("Summen der Massenprobe (DataVersion, Art, Ort im Item)", table)
    return r.passed


if __name__ == "__main__":
    sys.exit(0 if main() else 1)
