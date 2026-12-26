import concurrent.futures
import pathlib
import random
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).parents[1]))
import fim
import handoff
import net
from report import Report

SIZES = (4_000, 70_000, 500_000)
SWITCHES = 50  # per client and size
ABORTS = 5  # per client
OTHER = {"citybuild": "farmwelt", "farmwelt": "citybuild"}


def where(client: fim.Client) -> str:
    return next(s for s in net.SERVERS if client.name in net.rcon(s, "list"))


def event(name: str, server: str, player: str):
    return lambda line: line.startswith(server) and f'"event":"{name}"' in line and player in line


def switch_loop(client: fim.Client, player: str, stream: net.LogStream, count: int) -> int:
    server, done = where(client), 0
    for _ in range(count):
        target = OTHER[server]
        mark = stream.mark()
        client.switch(target)
        if not stream.wait(event("claimed", target, player), 12, mark):
            raise net.NetError(f"{client.name}: no claim on {target}")
        done, server = done + 1, target
    return done


def abort_loop(client: fim.Client, player: str, stream: net.LogStream) -> int:
    done = 0
    for _ in range(ABORTS):
        target = OTHER[where(client)]
        client._guard()
        client._call_soon("command", command=f"server {target}")
        time.sleep(random.uniform(0.0, 0.25))
        client.crash()
        time.sleep(1)
        mark = stream.mark()
        client.start()
        claimed = stream.wait(lambda l: '"event":"claimed"' in l and player in l, 15, mark)
        done += claimed is not None
    return done


def main() -> bool:
    clients = (fim.A, fim.B)
    for server in net.SERVERS:
        net.rcon(server, "probe handoff")
    with Report("s03-uebergabe", "Alle Wechsel enden mit einer Übernahme, nach Abbrüchen klappt der nächste Login") as r:
        for client in clients:
            client.wait_in_world(60)
        players = {c.name: c.uuid for c in clients}
        with net.LogStream(*net.SERVERS) as stream, concurrent.futures.ThreadPoolExecutor() as pool:
            for size in SIZES:
                for server in net.SERVERS:
                    net.rcon(server, f"probe blob {size}")
                before = int(net.sql("select pg_total_relation_size('pantheon_idempotency')"))
                mark = stream.mark()
                started = time.time()
                done = sum(pool.map(lambda c: switch_loop(c, players[c.name], stream, SWITCHES), clients))
                took = time.time() - started
                time.sleep(1)
                found = [s for s in handoff.switches(stream.lines[mark:]) if s.join_to_quit_ms is not None]
                r.step(f"**Blob {size} Bytes:** {done} Wechsel in {took:.0f} s")
                r.check(f"Alle Wechsel übernommen ({size})", done, SWITCHES * len(clients))
                r.measure("Pre-Login auf B", [s.prelogin_ms for s in found if s.prelogin_ms is not None])
                r.measure("Join auf B bis Quit auf A", [s.join_to_quit_ms for s in found])
                r.measure("Sperre: Join auf B bis Übernahme", [s.join_to_claim_ms for s in found if s.join_to_claim_ms is not None])
                r.step(f"Quit auf A vor dem Join auf B: {sum(s.join_to_quit_ms < 0 for s in found)} von {len(found)}")
                r.step(f"Stand im Speicher bei der Übernahme veraltet: {sum(bool(s.stale) for s in found)} von "
                       f"{sum(s.stale is not None for s in found)}")
                after = int(net.sql("select pg_total_relation_size('pantheon_idempotency')"))
                r.step(f"Wachstum von pantheon_idempotency: {(after - before) / done / 1000:.1f} kB pro Wechsel")
            done = sum(pool.map(lambda c: abort_loop(c, players[c.name], stream), clients))
            r.check("Nach jedem Abbruch mitten im Wechsel übernimmt der nächste Login", done, ABORTS * len(clients))
    return r.passed


if __name__ == "__main__":
    sys.exit(0 if main() else 1)
