import pathlib
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).parents[1]))
import fim
import net
from report import REPO, Report


def in_slot(slot: int) -> str:
    return net.rcon("citybuild", f'execute if items entity PanTestA {slot_name(slot)} diamond[custom_data~{{pansync_test:1}}]')


def slot_name(slot: int) -> str:
    return f"hotbar.{slot}" if slot < 9 else f"inventory.{slot - 9}"


def main() -> bool:
    with Report("s01-rauchtest", "Beide Clients spielen, A bewegt ein Item und wechselt hin und zurück",
                root=REPO / "dev/private/laeufe") as r:
        since = time.time()
        for client in (fim.A, fim.B):
            client.wait_in_world(60)
        fim.A.switch("citybuild") if "PanTestA" not in net.rcon("citybuild", "list") else None
        time.sleep(1)
        net.rcon("citybuild", "clear PanTestA")
        net.rcon("citybuild", "item replace entity PanTestA hotbar.0 with diamond[custom_data={pansync_test:1}]")
        r.step("A hat einen nummerierten Diamanten in Slot 0 und bewegt ihn nach Slot 9")
        fim.A.act({"do": "key", "key": "key.inventory"}, {"do": "click_slot", "slot": 36, "item": "minecraft:diamond"},
                  {"do": "click_slot", "slot": 9})
        r.check("Client sieht das Item im neuen Slot", "slot 9 (player) | minecraft:diamond x1" in fim.A.look("screen"), True)
        r.attach("Inventar", fim.A.screenshot())
        fim.A.act({"do": "close"})
        r.check("Server sieht das Item im neuen Slot", "passed" in in_slot(9), True)
        for server in ("farmwelt", "citybuild"):
            since = time.time()
            fim.A.switch(server)
            time.sleep(1.5)
            r.check(f"A ist auf {server}", "PanTestA" in net.rcon(server, "list"), True)
            r.check(f"Join steht im Log von {server}",
                    any("PanTestA joined the game" in line for line in net.logs(server, since)), True)
    return r.passed


if __name__ == "__main__":
    sys.exit(0 if main() else 1)
