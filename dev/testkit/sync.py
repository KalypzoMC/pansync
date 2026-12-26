"""What the acceptance scenarios share: numbered items, what every place holds, and switching servers."""
import base64
import gzip
import json
import re
import struct
import subprocess
import time

import fim
import net

OTHER = {"citybuild": "farmwelt", "farmwelt": "citybuild"}
NUMBER = re.compile(r"pansync_test:(\d+)")
DATA = "/data/plugins/Probe"
PLACE = {fim.A.name: 0, fim.B.name: 10}  # x of the player, far enough apart to never click each other


# ---------- items ----------

def item(number: int, kind: str = "diamond", count: int = 1, components: str = "") -> str:
    """Item text for commands, with its number in custom_data."""
    return f"{kind}[custom_data={{pansync_test:{number}}}{',' + components if components else ''}] {count}"


def box(number: int, contents: dict[int, tuple[int, str, int]]) -> str:
    """A shulker box: slot -> (number, kind, count)."""
    slots = ",".join(f'{{slot:{slot},item:{{id:"{kind}",count:{count},components:{{"minecraft:custom_data":{{pansync_test:{n}}}}}}}}}'
                     for slot, (n, kind, count) in contents.items())
    return item(number, "shulker_box", 1, f"container=[{slots}]")


def full_box(number: int) -> tuple[str, list[int]]:
    """27 stacks, each different: the box and all numbers in it, its own included."""
    kinds = ("minecraft:diamond", "minecraft:emerald", "minecraft:oak_log")
    contents = {slot: (number * 100 + slot, kinds[slot % 3], slot + 1) for slot in range(27)}
    return box(number, contents), [number] + [n for n, _, _ in contents.values()]


def put(client: fim.Client, slot: str, text: str) -> None:
    """slot as in /item, for example hotbar.0 or enderchest.4"""
    put_on(where(client), client, slot, text)


def put_on(server: str, client: fim.Client, slot: str, text: str) -> None:
    answer = run(server, f"item replace entity {client.name} {slot} with {text}")
    if "Replaced" not in answer:
        raise net.NetError(f"item replace {slot}: {answer}")


def run(server: str, command: str) -> str:
    """A command of any length."""
    subprocess.run(["docker", "exec", "-u", "minecraft", "-i", f"{net.PROJECT}-{server}-1", "sh", "-c", f"mkdir -p {DATA}; cat > {DATA}/run.txt"],
                   input=command, text=True, check=True, timeout=30)
    return " ".join(_probe(server, "probe run", "run"))


def custom(client: fim.Client, item_id: str, count: int = 1) -> None:
    """A CraftEngine item into the first free slot."""
    net.rcon(where(client), f"ce item give {client.name} {item_id} {count}")


# ---------- what is where ----------

def where(client: fim.Client) -> str | None:
    return next((s for s in net.SERVERS if client.name in net.rcon(s, "list")), None)


def where_running(client: fim.Client, servers: list[str]) -> str | None:
    """Like where, while the other server cannot answer."""
    return next((s for s in servers if client.name in net.rcon(s, "list")), None)


def _probe(server: str, command: str, file: str):
    text = net.compose("exec", "-T", server, "sh", "-c",
                       f"rm -f {DATA}/{file}.json; rcon-cli '{command}' > /dev/null; "
                       f"for i in $(seq 100); do [ -f {DATA}/{file}.json ] && break; sleep 0.05; done; cat {DATA}/{file}.json", timeout=30)
    return json.loads(text)


def dump(client: fim.Client, server: str | None = None) -> dict:
    return _probe(server or where(client), f"probe dump {client.name}", f"dump-{client.name}")


def numbers(value) -> list[int]:
    """All item numbers in a dump, a part of one or plain text, sorted."""
    return sorted(int(n) for n in NUMBER.findall(value if isinstance(value, str) else json.dumps(value)))


def present(*clients: fim.Client, servers=net.SERVERS) -> list[int]:
    """Every number on the running servers: players online, ender chests, cursors, open windows, ground."""
    found: list[int] = []
    for server in servers:
        found += numbers(_probe(server, "probe loose", "loose"))
        online = net.rcon(server, "list")
        for client in clients:
            if client.name in online:
                found += numbers(dump(client, server))
    return sorted(found)


class _Nbt:
    """Just enough NBT to read stored items."""

    def __init__(self, data: bytes):
        self.data, self.at = data, 0

    def _take(self, form: str):
        value, = struct.unpack_from(">" + form, self.data, self.at)
        self.at += struct.calcsize(form)
        return value

    def _text(self) -> str:
        length = self._take("H")
        self.at += length
        text = self.data[self.at - length:self.at].decode("utf-8", "surrogatepass")  # Java writes an emoji as two halves
        return text.encode("utf-16", "surrogatepass").decode("utf-16", "replace")

    def value(self, kind: int):
        if kind in (1, 2, 3, 4, 5, 6):
            return self._take("bhiqfd"[kind - 1])
        if kind == 8:
            return self._text()
        if kind in (7, 11, 12):
            return [self._take({7: "b", 11: "i", 12: "q"}[kind]) for _ in range(self._take("i"))]
        if kind == 9:
            inner = self._take("b")
            return [self.value(inner) for _ in range(self._take("i"))]
        out = {}
        while (inner := self._take("b")) != 0:
            name = self._text()
            out[name] = self.value(inner)
        return out

    def root(self) -> dict:
        kind = self._take("b")
        self._text()
        return self.value(kind)


def _text(value) -> str:
    if isinstance(value, dict):
        return "{" + ",".join(f"{k}:{_text(v)}" for k, v in sorted(value.items())) + "}"
    return "[" + ",".join(map(_text, value)) + "]" if isinstance(value, list) else str(value)


def stored(client: fim.Client) -> dict:
    """The database: small values as they are, containers as slot -> item text, everything unreadable as a list."""
    out: dict = {"holder": None}
    rows = net.sql("select data from pantheon_player where namespace like 'pansync%' "
                   f"and namespace <> 'pansync_probe' and namespace <> 'pansync_probe_data' and player = '{client.uuid}'")
    for row in rows.splitlines():
        out.update(json.loads(row))
    def read(b64: str) -> str:
        return _text(_Nbt(gzip.decompress(base64.b64decode(b64))).root())
    for name in ("inventory", "ender_chest"):
        entries = [e.split(":") for e in out.get(name, "").split(";") if e]
        out[name] = {int(slot): read(b64) for slot, b64 in entries}
    out["unreadable"] = [read(e.split(":")[2]) for e in out.get("unreadable", "").split(";") if e]
    out["queue"] = [read(e.split(" ")[1]) for e in out.get("queue", [])]
    return out


def raw_slots(client: fim.Client) -> dict[str, str]:
    """The stored inventory: slot -> bytes as text."""
    text = net.sql(f"select data->>'inventory' from pantheon_player where namespace = 'pansync_items' and player = '{client.uuid}'")
    return dict(entry.split(":") for entry in text.split(";") if entry)


def in_database(client: fim.Client) -> list[int]:
    data = stored(client)
    return numbers({k: data[k] for k in ("inventory", "ender_chest", "unreadable", "queue")})


# ---------- moving ----------

def event(name: str, player: str):
    return lambda line: "SYNC {" in line and f'"event":"{name}"' in line and f'"player":"{player}"' in line


def switch(client: fim.Client, target: str, seconds: float = 12) -> None:
    """Switches and returns as soon as panSync has loaded the player there."""
    with net.LogStream(target) as stream:
        client.switch(target)
        if not stream.wait(event("ready", client.name), seconds):
            raise net.NetError(f"{client.name} was not ready on {target} after {seconds} s:\n" + "\n".join(stream.lines[-20:]))
    client.wait_in_world(10)
    net.rcon(target, f"tp {client.name} {PLACE[client.name]}.5 -60 0.5 0 0")


RESET = ("clear {p}", "effect clear {p}", "gamemode survival {p}", "xp set {p} 0 levels", "xp set {p} 0 points",
         "attribute {p} max_health base reset", "attribute {p} max_absorption base reset", "attribute {p} scale base reset",
         "attribute {p} luck modifier remove probe:luck", "probe clearender {p}", "probe held {p} 0", "probe body {p} 20 20 5",
         "tp {p} {x}.5 -60 0.5 0 0")


def begin(*clients: fim.Client, server: str = "citybuild") -> None:
    """Everybody alive, empty-handed, in place and on one server; nothing on the ground."""
    net.heal()
    # Items on the ground only count, and can only be cleared away, where the world is loaded, also with nobody there
    if any(["Marked" in net.rcon(name, "forceload add -32 -32 47 47") for name in net.SERVERS]):
        time.sleep(2)
    for client in clients:
        client.start(wait=0)
        client.answering(60)
        if client.in_world():
            close(client)
        client.reconnect(60)
        if where(client) != server:
            switch(client, server)
    for name in net.SERVERS:
        net.rcon(name, "kill @e[type=item]")
        net.rcon(name, "fill -4 -60 -4 16 -57 16 air")
        net.rcon(name, "fill -4 -61 -4 16 -61 16 bedrock")  # a hole would swallow items out of reach
        net.rcon(name, "kill @e[type=item]")
    for client in clients:
        for command in RESET:
            net.rcon(server, command.format(p=client.name, x=PLACE[client.name]))


def close(client: fim.Client) -> None:
    if client.status().get("screen", "none") != "none" and not client.status()["screen"].startswith("DeathScreen"):
        client.act({"do": "close"})
    time.sleep(0.1)
