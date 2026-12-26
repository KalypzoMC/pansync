import pathlib
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).parents[1]))
import fim
import handoff
import net
from report import Report

ITEM = "diamond[custom_data~{pansync_test:4}]"


def main() -> bool:
    for server in net.SERVERS:
        net.rcon(server, "probe handoff")
    with Report("s04-stopp", "Beobachtet: Reihenfolge von Disable und Quit, ob der Save ankommt, wo das Item landet") as r:
        fim.A.wait_in_world(60)
        if "PanTestA" not in net.rcon("citybuild", "list"):
            fim.A.switch("citybuild")
            time.sleep(2)
        net.rcon("citybuild", "clear PanTestA")
        net.rcon("citybuild", "item replace entity PanTestA hotbar.0 with diamond[custom_data={pansync_test:4}]")
        fim.A.act({"do": "key", "key": "key.inventory"}, {"do": "click_slot", "slot": 36, "item": "minecraft:diamond"})
        r.attach("Item am Mauszeiger", fim.A.screenshot())
        with net.LogStream("citybuild") as stream:
            net.stop("citybuild")
            time.sleep(1)
            seen = [e for e in handoff.events(stream.lines) if e["player"] == fim.A.uuid]
        order = [e["event"] for e in seen]
        r.step(f"Ereignisse beim Stopp: {', '.join(order)}")
        r.check("onDisable läuft, während der Spieler noch online ist", "disable" in order, True)
        r.check("Kein PlayerQuitEvent mehr an Plugins", "quit" in order, False)
        r.step(f"Am Mauszeiger in onDisable: {next((e['cursor'] for e in seen if e['event'] == 'disable'), '?')}")
        r.check("Ein Save aus onDisable kommt noch an", "saved" in order, True)
        net.start("citybuild")
        fim.A.reconnect()
        if "PanTestA" not in net.rcon("citybuild", "list"):
            fim.A.switch("citybuild")
        time.sleep(2)
        places = {
            "im Inventar": f"execute if items entity PanTestA container.* {ITEM}",
            "am Mauszeiger": f"execute if items entity PanTestA player.cursor {ITEM}",
            "auf dem Boden": 'execute if entity @e[type=item,nbt={Item:{components:{"minecraft:custom_data":{pansync_test:4}}}}]',
        }
        found = [name for name, command in places.items() if "passed" in net.rcon("citybuild", command)]
        r.step(f"Nach dem Neustart liegt das Item {', '.join(found) or 'nirgends'}")
        r.check("Fundort beobachtet", len(found), 1)
    return r.passed


if __name__ == "__main__":
    sys.exit(0 if main() else 1)
