"""The import with a real dump of HuskSync: s06_generalprobe.py <dump>. Everything lives in memory, the report has sums only.

Run it with PANSYNC_IN_MEMORY=1, and "docker compose -p pansync-memory down -v" afterwards.
"""
import base64
import collections
import gzip
import json
import pathlib
import subprocess
import sys

sys.path.insert(0, str(pathlib.Path(__file__).parents[1]))
import dump
import fim
import husksync
import net
import snbt
import sync
from report import REPO, Report

TABLES = ("husksync_users", "husksync_user_data")
COPY = "\\copy (select version_uuid, player_uuid, timestamp, save_cause, pinned, data from husksync_user_data) to stdout"
CONTAINERS = ("inventory", "ender_chest")


def load(path: str) -> None:
    husksync.psql("drop database if exists husksync;", "agora")
    husksync.psql("create database husksync;", "agora")
    husksync.psql(subprocess.run(["pg_restore", "--no-owner", "--no-acl", "--section=pre-data", "--section=data",
                                  *(a for t in TABLES for a in ("-t", t)), "-f", "-", path],
                                 check=True, capture_output=True, text=True).stdout)


def item(b64: str) -> dict:
    return sync._Nbt(gzip.decompress(base64.b64decode(b64))).root()


def slots(text: str) -> dict[int, dict]:
    return {int(slot): item(b64) for slot, b64 in (e.split(":") for e in text.split(";") if e)}


def numbers(text: str) -> list[float]:
    return [float(n) for n in text.split(";")]


def near(a: list[float], b: list[float]) -> bool:
    return len(a) == len(b) and all(abs(x - y) < 1e-5 for x, y in zip(a, b))


def compare(old: dict[str, dict], new: dict[str, dict]) -> tuple[collections.Counter, collections.Counter]:
    """How many players have each part unchanged, and the paths of everything that differs in items."""
    good, paths = collections.Counter(), collections.Counter()
    for player, state in old.items():
        now, data = new.get(player, {}), state["data"]
        if "data_version" not in now:
            good["Spieler ohne Stand"] += 1
            continue
        part = lambda name: json.loads(data["husksync:" + name])  # noqa: E731
        inventory = snbt.parse(data["husksync:inventory"])
        for name, source in zip(CONTAINERS, (inventory["items"], snbt.parse(data["husksync:ender_chest"]))):
            before = source.get("items", [])
            after = slots(now[name])
            good["Behälter mit denselben Slots"] += sorted(i["Slot"] for i in before) == sorted(after)
            for entry in before:
                there = after.get(entry["Slot"], {})
                good["Items"] += 1
                good["Stück vorher"] += entry["count"]
                good["Stück nachher"] += there.get("count", 1) if there else 0
                paths.update(snbt.missing({k: v for k, v in entry.items() if k not in ("Slot", "DataVersion")}, there))
        health, xp, hunger = part("health")["health"], part("experience"), part("hunger")
        effects = lambda all_: [(e["type"], e["duration"], e["amplifier"]) for e in all_]  # noqa: E731
        good["HP"] += now["health"] == "full" if health <= 0 else near(numbers(now["health"]), [health, 0])
        good["XP"] += near(numbers(now["xp"]), [xp["exp_level"], xp["exp_progress"], xp["total_experience"]])
        good["Hunger"] += near(numbers(now["hunger"]), [hunger["food_level"], hunger["saturation"], hunger["exhaustion"]])
        good["Spielmodus"] += now["game_mode"] == part("game_mode")["game_mode"]
        good["Hotbar-Slot"] += int(now["hotbar_slot"]) == inventory["held_item_slot"]
        good["Effekte"] += effects(json.loads(now["effects"])) == effects(part("potion_effects"))
        good["PDC"] += not snbt.missing(snbt.parse(data["husksync:persistent_data"]), sync._Nbt(base64.b64decode(now["pdc"])).root())
        if "husksync:attributes" in data:
            good["Attribute"] += ({a["name"]: a["baseValue"] for a in part("attributes")["attributes"]}
                                  == {k: a["base"] for k, a in json.loads(now["attributes"]).items()})
        else:
            good["Attribute"] += "attributes" not in now
    return good, paths


def stored() -> dict[str, dict]:
    out = collections.defaultdict(dict)
    for line in net.sql("select player || ' ' || data from pantheon_player where namespace in ('pansync', 'pansync_items')").splitlines():
        player, data = line.split(" ", 1)
        out[player].update(json.loads(data))
    return out


def as_player(client: fim.Client, player: str) -> None:
    """The client gets a copy of what the import stored for somebody."""
    husksync.forget(client)
    net.sql(f"insert into pantheon_player (player, namespace, data) select '{client.uuid}', namespace, data - 'holder' - 'holder_token'"
            f" from pantheon_player where namespace in ('pansync', 'pansync_items') and player = '{player}'")
    client.reconnect(60)


def on_server(client: fim.Client) -> dict[str, dict[int, dict]]:
    state = sync.dump(client)
    return {name: {int(slot): snbt.parse(entry["nbt"]) for slot, entry in state[name].items()} for name in CONTAINERS}


def differences(before: dict, after: dict) -> list[str]:
    """Without what belongs to nobody: which player, which item."""
    return [name + path for name in CONTAINERS for slot, entry in before[name].items()
            for path in snbt.missing({k: v for k, v in entry.items() if k != "DataVersion"}, after[name].get(slot, {}))]


def play(r: Report, now: dict[str, dict]) -> None:
    size = lambda p: sum(len(now[p][name]) for name in CONTAINERS)  # noqa: E731
    fullest = sorted(now, key=size, reverse=True)[:4]
    dead = next(p for p in now if now[p]["health"] == "full")
    plain = sorted(now, key=size)[len(now) // 2]
    for first, second in (fullest[:2], fullest[2:], (dead, plain)):
        for client, player in ((fim.A, first), (fim.B, second)):
            as_player(client, player)
        for client, player in ((fim.A, first), (fim.B, second)):
            expected = {name: slots(now[player][name]) for name in CONTAINERS}
            hidden = len(sync.stored(client)["unreadable"])
            start = on_server(client)
            total = sum(map(len, expected.values()))
            r.check(f"{client.name}: Items beim Betreten ({total}, davon {hidden} hier unlesbar)",
                    (sum(map(len, start.values())) + hidden, len(differences(expected, start)) if not hidden else 0), (total, 0))
            for _ in range(2):
                sync.switch(client, sync.OTHER[sync.where(client)])
            r.check(f"{client.name}: nach Hin- und Rückwechsel unverändert", differences(start, on_server(client)), [])


def main(path: str) -> bool:
    if not net.IN_MEMORY:
        sys.exit("Echte Spielerdaten nur mit PANSYNC_IN_MEMORY=1")
    if net.not_ready(net._ps()):
        net.up()
    with Report("s06-generalprobe", "Jeder Spieler des Dumps ist importiert, jedes Item stimmt Slot für Slot, echte Wechsel ändern nichts",
                "generalprobe", REPO / "dev/private/laeufe") as r:  # an error text can name players, so look before publishing
        for client in (fim.A, fim.B):
            husksync.leave(client)
        load(path)
        husksync.configure("citybuild")  # no restart after this: a volume in memory is empty once its server stops
        husksync.unsettle()
        net.sql("delete from pantheon_player where namespace like 'pansync%'")
        before = husksync.fingerprint()
        for action in ("check", "run"):
            r.attach(f"import {action}", "\n".join(l for l in husksync.do("citybuild", action, 100) if "Nobody" not in l))
        r.check("HuskSync-Datenbank unverändert", husksync.fingerprint(), before)
        old, now = dump.latest_by_player(husksync.psql(COPY)), stored()
        good, paths = compare(old, now)
        r.attach("Unabhängiger Vergleich, Anzahl der Spieler mit unverändertem Wert", "\n".join(f"{k}: {v}" for k, v in good.items()))
        for part in ("HP", "XP", "Hunger", "Spielmodus", "Hotbar-Slot", "Effekte", "PDC", "Attribute"):
            r.check(f"{part} bei allen gleich", good[part], len(old))
        r.check("Behälter mit denselben Slots", good["Behälter mit denselben Slots"], 2 * len(old))
        r.check("Stück insgesamt", good["Stück nachher"], good["Stück vorher"])
        r.check("Unerklärte Abweichungen an Items", dict(paths), {})
        play(r, now)
    return r.passed


if __name__ == "__main__":
    sys.exit(0 if main(sys.argv[1]) else 1)
