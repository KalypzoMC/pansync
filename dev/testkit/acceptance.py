"""Plays the scenarios of docs/szenarien.json with both real clients and records the result there.

    acceptance.py [--runs N] [scenario ...]

Only a clean code state counts. Every report goes to docs/testlaeufe/<date>-abnahme/<scenario>/<run>/.
"""
import argparse
import datetime
import json
import os
import pathlib
import re
import random
import subprocess
import sys
import time

from PIL import Image, ImageChops

import fim
import husksync
import net
import snbt
import sync
from report import REPO, Report
from sync import OTHER

A, B = fim.A, fim.B
FILE = REPO / "docs/szenarien.json"
CODE = ["api", "paper", "dev", "gradle", "build.gradle.kts", "settings.gradle.kts", "gradle.properties"]
SERIES = 3
SCENARIOS = {}


def scenario(name: str):
    def add(function):
        SCENARIOS[name] = function
        return function
    return add


# ---------- shared checks ----------

def count(r: Report, expected: list[int], text: str = "Jede Nummer genau einmal auf beiden Servern") -> None:
    r.check(f"{text} ({len(expected)})", sync.present(A, B), sorted(expected))


def in_database(r: Report, client: fim.Client, expected: list[int]) -> None:
    r.check(f"Jede Nummer genau einmal in der Datenbank ({len(expected)})", sync.in_database(client), sorted(expected))


def same(r: Report, text: str, before: dict, after: dict, *parts: str) -> None:
    for part in parts:
        r.check(f"{text}: {part} gleich", after[part], before[part])


def box_on_client(slots: list, index: int) -> list[tuple]:
    """What the client itself knows about the box: slot, kind, count, number."""
    stack = next((s["item"]["stack"] for s in slots if s.get("index", s.get("slot")) == index and "item" in s), {})
    return [(e["slot"], e["item"]["id"], e["item"].get("count", 1),
             e["item"]["components"]["minecraft:custom_data"].get("pansync_test"))
            for e in stack.get("components", {}).get("minecraft:container", [])]


def full_contents(number: int) -> list[tuple]:
    kinds = ("minecraft:diamond", "minecraft:emerald", "minecraft:oak_log")
    return [(slot, kinds[slot % 3], slot + 1, number * 100 + slot) for slot in range(27)]


def open_ender_chest(client: fim.Client) -> list:
    """With a real click on a real ender chest. Returns the slots the client sees."""
    x = sync.PLACE[client.name]
    net.rcon(sync.where(client), f"setblock {x + 2} -60 2 ender_chest")
    time.sleep(0.3)
    client.act({"do": "use", "at": [x + 2.5, -59.5, 2.5], "block": "minecraft:ender_chest"},
               {"do": "wait_for", "screen": "Ender"})
    time.sleep(0.4)
    return client.look_path("screen")["container"]["slots"]


def look_of_slots(client: fim.Client, r: Report, label: str, indices: list[int]) -> list[Image.Image]:
    """The pixels of these slots in the open window."""
    client.act({"do": "look_at", "at": [sync.PLACE[client.name] + 0.5, -58, 30]}) if client.status()["screen"] == "none" else None
    window = client.look_path("screen")["container"]
    path = client.screenshot()
    r.attach(label, path)
    image = Image.open(path).convert("RGB")
    scale = image.width / (2 * window["left"] + window["width"])
    out = []
    for index in indices:
        slot = next(s for s in window["slots"] if s["index"] == index)
        x, y = window["left"] + slot["x"], window["top"] + slot["y"]
        out.append(image.crop([round(v * scale) for v in (x, y, x + 16, y + 16)]))
    return out


def equal_look(a: list[Image.Image], b: list[Image.Image]) -> bool:
    """Up to 40 of 255: the topaz sword shimmers by about 20, another item differs by more than 100."""
    return all(x.size == y.size and max(high for _, high in ImageChops.difference(x, y).getextrema()) <= 40 for x, y in zip(a, b))


def inventory_screen(client: fim.Client) -> None:
    client.act({"do": "key", "key": "key.inventory"}, {"do": "wait_for", "ms": 300})


# ---------- items ----------

@scenario("shulker-inventar")
def shulker_inventory(r: Report) -> None:
    sync.begin(A, B)
    text, expected = sync.full_box(1)
    sync.put(A, "hotbar.0", text)
    before = sync.dump(A)
    for target in ("farmwelt", "citybuild"):
        sync.switch(A, target)
        same(r, f"Server {target}", before, sync.dump(A), "inventory")
        r.check(f"Client auf {target} sieht alle 27 Stapel", box_on_client(A.look_path("inventory")["slots"], 0), full_contents(1))
        in_database(r, A, expected)
        count(r, expected)
        inventory_screen(A)
        r.attach(f"Inventar auf {target}", A.screenshot())
        sync.close(A)


@scenario("shulker-enderchest")
def shulker_ender_chest(r: Report) -> None:
    sync.begin(A, B)
    text, expected = sync.full_box(2)
    sync.put(A, "enderchest.4", text)
    before = sync.dump(A)
    sync.switch(A, "farmwelt")
    slots = open_ender_chest(A)
    r.check("Client sieht in der Enderchest alle 27 Stapel", box_on_client(slots, 4), full_contents(2))
    r.attach("Enderchest auf farmwelt", A.screenshot())
    sync.close(A)
    same(r, "Server farmwelt", before, sync.dump(A), "ender_chest")
    in_database(r, A, expected)
    count(r, expected)
    sync.switch(A, "citybuild")
    same(r, "Server citybuild", before, sync.dump(A), "ender_chest")
    count(r, expected)
    in_database(r, A, expected)
    r.check("Client auf citybuild sieht alle 27 Stapel", box_on_client(open_ender_chest(A), 4), full_contents(2))
    r.attach("Enderchest auf citybuild", A.screenshot())
    sync.close(A)


@scenario("shulker-aendern")
def shulker_change(r: Report) -> None:
    sync.begin(A, B)
    text, expected = sync.full_box(3)
    sync.put(A, "hotbar.0", text)
    sync.put(A, "hotbar.1", sync.item(3901, "gold_ingot", 5))
    expected.append(3901)
    sync.switch(A, "farmwelt")
    r.step("A stellt die Kiste auf farmwelt auf, nimmt Stapel 305 heraus, legt Gold hinein und baut sie ab")
    A.act({"do": "wait_for", "ms": 1500},  # right after a join the server still ignores clicks
          {"do": "hotbar", "slot": 0}, {"do": "use", "at": [2.5, -60, 2.5]}, {"do": "wait_for", "ms": 700},
          {"do": "use", "at": [2.5, -59.5, 2.5], "block": "minecraft:shulker_box"}, {"do": "wait_for", "screen": "Shulker"},
          {"do": "click_slot", "slot": 5}, {"do": "click_slot", "slot": 54},  # hotbar 0 is free now
          {"do": "click_slot", "slot": 55, "item": "minecraft:gold_ingot"}, {"do": "click_slot", "slot": 5})
    r.attach("Offene Kiste auf farmwelt", A.screenshot())
    r.step("Beim Aufstellen löscht Minecraft die Nummer der Kiste selbst, der Inhalt behält seine")
    expected.remove(3)
    A.act({"do": "close"}, {"do": "hotbar", "slot": 8},
          {"do": "attack", "at": [2.5, -59.5, 2.5], "block": "minecraft:shulker_box", "hold_ms": 4500})
    A.act({"do": "walk_to", "to": [2.5, -60, 2.5]}, {"do": "wait_for", "ms": 1000})
    on_farmwelt = sync.dump(A)
    r.check("A hat die Kiste wieder", 3901 in sync.numbers(on_farmwelt["inventory"]), True)
    r.step("Am Boden: " + (net.rcon("farmwelt", "execute as @e[type=item] run data get entity @s Pos").strip() or "nichts"))
    count(r, expected)
    sync.switch(A, "citybuild")
    after = sync.dump(A)
    same(r, "Server citybuild", on_farmwelt, after, "inventory")
    boxes = [e["nbt"] for e in after["inventory"].values() if "shulker_box" in e["nbt"]]
    r.check("Gold liegt in der Kiste, Stapel 305 nicht mehr",
            [3901 in sync.numbers(boxes), 305 in sync.numbers(boxes)], [True, False])
    r.check("Client sieht dasselbe", 3901 in [n for s in range(9) for *_, n in box_on_client(A.look_path("inventory")["slots"], s)], True)
    in_database(r, A, expected)
    count(r, expected)


# ---------- CraftEngine ----------

SWORD, HELMET = "default:topaz_sword", "default:topaz_helmet"


def custom_ids(part: dict) -> dict:
    return {slot: e["craftengine"] for slot, e in part.items()}


@scenario("craftengine-einzeln")
def craftengine_single(r: Report) -> None:
    sync.begin(A, B)
    sync.custom(A, SWORD)
    sync.custom(A, HELMET)
    net.rcon("citybuild", f"item replace entity {A.name} enderchest.0 from entity {A.name} hotbar.0")
    before = sync.dump(A)
    r.check("CraftEngine kennt die Items", [custom_ids(before["inventory"]), custom_ids(before["ender_chest"])],
            [{"0": [SWORD], "1": [HELMET]}, {"0": [SWORD]}])
    sync.put(A, "hotbar.2", "golden_sword")
    before = sync.dump(A)
    open_ender_chest(A)
    *looks, plain = look_of_slots(A, r, "Enderchest und Inventar auf citybuild, daneben ein normales Goldschwert", [0, 54, 55, 56])
    r.check("Gegenprobe: Das Topasschwert sieht anders aus als ein Goldschwert", equal_look(looks[:1], [plain]), False)
    r.check("Gegenprobe: Schwert und Helm sehen verschieden aus", equal_look(looks[1:2], looks[2:3]), False)
    sync.close(A)
    for target in ("farmwelt", "citybuild"):
        sync.switch(A, target)
        same(r, f"Server {target}, samt CraftEngine-ID", before, sync.dump(A), "inventory", "ender_chest")
        slots = open_ender_chest(A)
        r.check(f"Client auf {target} sieht den Slot als eigenes Item", "topaz" in json.dumps(slots[0]["item"]).lower(), True)
        r.check(f"Aussehen auf {target} gleich",
                equal_look(looks, look_of_slots(A, r, f"Enderchest und Inventar auf {target}", [0, 54, 55])), True)
        sync.close(A)


@scenario("craftengine-shulker")
def craftengine_box(r: Report) -> None:
    sync.begin(A, B)
    sync.custom(A, SWORD)
    sync.custom(A, HELMET)
    net.rcon("citybuild", "setblock 2 -60 4 shulker_box")
    for slot in (0, 1):
        net.rcon("citybuild", f"item replace block 2 -60 4 container.{slot + 3} from entity {A.name} hotbar.{slot}")
    net.rcon("citybuild", f"clear {A.name}")
    for slot, number in (("hotbar.0", 5), ("enderchest.0", 6)):
        net.rcon("citybuild", f"loot replace entity {A.name} {slot} mine 2 -60 4 air")
    before = sync.dump(A)
    r.check("CraftEngine erkennt die Items in beiden Kisten",
            [custom_ids(before["inventory"]), custom_ids(before["ender_chest"])],
            [{"0": [SWORD, HELMET]}, {"0": [SWORD, HELMET]}])

    def on_client(label: str) -> list:
        """The contents of both boxes as the client got them."""
        slots = open_ender_chest(A)
        r.attach(label, A.screenshot())
        sync.close(A)
        boxes = [next(s for s in slots if s["index"] == i)["item"]["stack"]["components"]["minecraft:container"] for i in (0, 54)]
        for entry in (e for contents in boxes for e in contents):
            # CraftEngine writes this into the packet, for each server anew
            entry["item"]["components"]["minecraft:custom_data"].pop("craftengine:network_data", None)
        return boxes
    seen = on_client("Beide Kisten auf citybuild vor dem Wechsel")
    r.check("Client sieht je zwei Items mit Topas", [(len(box), json.dumps(box).lower().count("topaz") >= 2) for box in seen], [(2, True)] * 2)
    for target in ("farmwelt", "citybuild", "farmwelt"):
        sync.switch(A, target)
        same(r, f"Server {target}, samt CraftEngine-IDs", before, sync.dump(A), "inventory", "ender_chest")
        r.check(f"Client auf {target} sieht denselben Inhalt", on_client(f"Beide Kisten auf {target}"), seen)
        r.check("Nichts liegt am Boden", [sync._probe(s, "probe loose", "loose") for s in net.SERVERS], [[], []])
    r.step("A stellt die Kiste auf farmwelt auf und öffnet sie")
    A.act({"do": "wait_for", "ms": 1500}, {"do": "hotbar", "slot": 0}, {"do": "use", "at": [-1.5, -60, 2.5]}, {"do": "wait_for", "ms": 700},
          {"do": "use", "at": [-1.5, -59.5, 2.5], "block": "minecraft:shulker_box"}, {"do": "wait_for", "screen": "Shulker"})
    r.attach("Offene Kiste mit CraftEngine-Items auf farmwelt", A.screenshot())
    sync.close(A)


@scenario("craftengine-fehlt")
def craftengine_missing(r: Report) -> None:
    sync.begin(A, B)
    sync.custom(A, "default:cap")
    net.rcon("citybuild", f"item replace entity {A.name} enderchest.0 from entity {A.name} hotbar.0")
    before = sync.dump(A)
    r.check("citybuild kennt die Mütze", custom_ids(before["inventory"]), {"0": ["default:cap"]})
    sync.switch(A, "farmwelt")
    there = sync.dump(A)
    r.check("farmwelt kennt sie nicht", custom_ids(there["inventory"]), {"0": []})
    r.check("Das Item ist trotzdem vollständig", there["inventory"]["0"]["nbt"], before["inventory"]["0"]["nbt"])
    sync.switch(A, "citybuild")
    same(r, "Zurück auf citybuild, samt CraftEngine-ID", before, sync.dump(A), "inventory", "ender_chest")


@scenario("unlesbares-item")
def unreadable(r: Report) -> None:
    sync.begin(A, B)
    song = 'jukebox_playable="totorix:music.pudding"'
    sync.put(A, "hotbar.0", sync.item(71, "music_disc_13", 1, song))
    disc = ('{id:"minecraft:music_disc_13",count:1,components:{"minecraft:custom_data":{pansync_test:72},'
            '"minecraft:jukebox_playable":"totorix:music.pudding"}}')
    other = '{id:"minecraft:diamond",count:7,components:{"minecraft:custom_data":{pansync_test:73}}}'
    sync.put(A, "hotbar.1", sync.item(74, "shulker_box", 1, f"container=[{{slot:3,item:{disc}}},{{slot:9,item:{other}}}]"))
    sync.put(A, "enderchest.2", sync.item(75, "music_disc_13", 1, song))
    sync.put(A, "hotbar.2", sync.item(76))
    only = disc.replace("72", "79")
    sync.put(A, "hotbar.3", sync.item(78, "shulker_box", 1, f"container=[{{slot:5,item:{only}}}]"))
    expected = [71, 72, 73, 74, 75, 76, 78, 79]
    before = sync.dump(A)
    with net.LogStream("farmwelt") as stream:
        sync.switch(A, "farmwelt")
        events = [json.loads(l[l.index("SYNC ") + 5:]) for l in stream.lines if '"event":"unreadable"' in l]
    r.check("Das Event nennt genau die Platten, auch die in der Kiste",
            sorted((e["container"], e["slot"], *sync.numbers(e["nbt"])) for e in events),
            [("ENDER_CHEST", "2", 75), ("INVENTORY", "0", 71), ("INVENTORY", "1", 72), ("INVENTORY", "3", 79)])
    r.step(f"Grund laut Event: {events[0]['reason'] if events else '-'}")
    r.check("Auf farmwelt fehlen Platten und Kisten ganz, alles andere ist da", sync.numbers(sync.dump(A)), [76])
    r.step("A legt auf farmwelt ein Item in den freien Slot der Platte")
    sync.put(A, "hotbar.0", sync.item(77))
    expected.append(77)
    sync.switch(A, "citybuild")
    after = sync.dump(A)
    everything = {e["nbt"] for e in after["inventory"].values()} | {e["nbt"] for e in after["ender_chest"].values()}
    r.check("Alle Items von vorher sind unverändert da",
            [e["nbt"] in everything for part in ("inventory", "ender_chest") for e in before[part].values()], [True] * 5)
    r.check("Kiste und Enderchest-Platte liegen in ihrem alten Slot",
            [after["inventory"].get("1"), after["ender_chest"].get("2")], [before["inventory"]["1"], before["ender_chest"]["2"]])
    count(r, expected)
    sync.switch(A, "farmwelt")
    in_database(r, A, expected)


# ---------- everything else about a player ----------

@scenario("uebrige-daten")
def other_values(r: Report) -> None:
    sync.begin(A, B)
    n = A.name
    for command in (f"attribute {n} max_health base set 30", f"attribute {n} scale base set 1.25",
                    f"attribute {n} luck modifier add probe:luck 2 add_value", f"attribute {n} max_absorption base set 6",
                    f"effect give {n} speed 600 0", f"effect give {n} speed 300 2", f"effect give {n} health_boost 600 1",
                    f"effect give {n} night_vision infinite 0 true", f"xp set {n} 17 levels", f"xp set {n} 20 points",
                    f"item replace entity {n} armor.chest with golden_chestplate[attribute_modifiers=[{{type:max_health,"
                    f"id:\"probe:plate\",amount:4,operation:add_value,slot:chest}}]]",
                    f"probe pdc {n} hallo", f"probe held {n} 4", f"gamemode adventure {n}"):
        sync.run("citybuild", command)
    time.sleep(0.3)
    sync.run("citybuild", f"probe body {n} 37.5 13 2.5")
    before = sync.dump(A)["values"]
    r.check("Ausgangslage: 37.5 von 42 HP", [before["health"], before["max_health"]], [37.5, "30.0 [minecraft:effect.health_boost 8.0 ADD_NUMBER, probe:plate 4.0 ADD_NUMBER]"])
    for target in ("farmwelt", "citybuild"):
        sync.switch(A, target)
        after = sync.dump(A)["values"]
        late = {k: before[k] - after[k] for k in before if k.startswith("duration ")}
        r.check(f"Wirkungsdauern auf {target} laufen weiter (höchstens 30 s)", all(0 <= d <= 600 for d in late.values()), True)
        fixed = lambda values: {k: v for k, v in values.items() if not k.startswith("duration ")}  # noqa: E731
        r.check(f"Alle Werte auf {target} gleich", fixed(after), fixed(before))
    r.attach("Werte", json.dumps(before, indent=1))
    r.attach("Anzeige des Clients", A.screenshot())


# ---------- moments that hurt ----------

def begin_lock(r: Report) -> None:
    """A is on farmwelt and waits, because citybuild hangs and cannot let go."""
    net.pause("citybuild")
    A.switch("farmwelt")
    A.wait_in_world(8)
    r.check("A ist auf farmwelt noch gesperrt", sync.dump(A, "farmwelt")["ready"], False)


def while_locked(r: Report, text: str, act, *parts: str) -> dict:
    """One short lock, a player is kicked after 10 seconds. Returns the state at its end."""
    r.step(text)
    try:
        begin_lock(r)
        before = sync.dump(A, "farmwelt")
        act()
        during = sync.dump(A, "farmwelt")
        r.check("Noch gesperrt", during["ready"], False)
        if parts:
            same(r, "Während der Sperre", before, during, *parts)
        with net.LogStream("farmwelt") as stream:
            net.unpause("citybuild")
            r.check("Nach dem Fortsetzen wird A geladen", stream.wait(sync.event("ready", A.name), 10) is not None, True)
    finally:
        net.heal()
    return during


@scenario("sperre")
def lock(r: Report) -> None:
    sync.begin(A, B, server="farmwelt")
    sync.put(A, "hotbar.0", sync.item(1101))
    sync.switch(A, "citybuild")
    r.step("Auf farmwelt liegt jetzt noch ein alter lokaler Stand mit Item 1101. Auf citybuild kommt 1102 dazu")
    sync.put(A, "hotbar.1", sync.item(1102))
    B_start = sync.dump(B)["inventory"]
    mark = f"lauf{time.time():.0f}"  # the value of the last run is stored as well
    net.rcon("farmwelt", f"op {A.name}")
    sync.run("farmwelt", "summon item 0.5 -60 0.5 {PickupDelay:0s,Item:{id:\"minecraft:diamond\",count:1,components:"
                         "{\"minecraft:custom_data\":{pansync_test:1103}}}}")

    def keys() -> None:
        A.act({"do": "key", "key": "key.drop"}, {"do": "key", "key": "key.swapOffhand"}, {"do": "key", "key": "key.use"},
              {"do": "key", "key": "key.forward", "hold_ms": 300}, {"do": "command", "command": f"probe pdc {A.name} {mark}"})

    def clicks() -> None:
        try:
            A.act({"do": "key", "key": "key.inventory"}, {"do": "click_slot", "slot": 36}, {"do": "click_slot", "slot": 20})
        except fim.ToolError as e:
            r.step(f"Klick im Client: {str(e).splitlines()[0]}")
        sync.close(A)

    try:
        during = while_locked(r, "A wirft, tauscht, benutzt, läuft und gibt einen Befehl ein, zu Füßen liegt 1103", keys,
                              "inventory", "cursor", "at")
        r.check("Der Befehl hat nicht gewirkt", during["values"].get("pdc") == mark, False)
    except BaseException:
        net.rcon("farmwelt", f"deop {A.name}")
        raise
    time.sleep(1)  # now A may pick it up
    count(r, [1101, 1102, 1103])
    sync.switch(A, "citybuild")
    while_locked(r, "A öffnet das Inventar und klickt auf Slots", clicks, "inventory", "cursor")
    count(r, [1101, 1102, 1103])
    sync.switch(A, "citybuild")
    while_locked(r, "1190 im Handwerksfeld und 1191 am Mauszeiger, beide aus dem alten lokalen Stand",
                 lambda: net.rcon("farmwelt", f"probe stale {A.name} 1190 1191"))
    count(r, [1101, 1102, 1103])
    r.check("B war davon nicht betroffen", sync.dump(B)["inventory"], B_start)

    r.step("Gegenprobe ohne Sperre: Dieselben Tasten und Klicks wirken")
    try:
        time.sleep(1.5)
        for text, act in (("Klicks", clicks), ("Tasten", keys)):
            sync.put(A, "hotbar.0", sync.item(1104 if act is clicks else 1105))  # the clicks move the first one away
            before = sync.dump(A)
            act()
            after = sync.dump(A)
            r.check(f"{text} ändern das Inventar", after["inventory"] != before["inventory"], True)
        r.check("A ist gelaufen", after["at"] != before["at"], True)
        r.check("Der Befehl hat gewirkt", after["values"].get("pdc"), mark)
    finally:
        net.rcon("farmwelt", f"deop {A.name}")
    left = sync.present(A, B)
    r.check("1104 und 1105 genau einmal", [left.count(1104), left.count(1105)], [1, 1])


@scenario("mauszeiger")
def cursor(r: Report) -> None:
    sync.begin(A, B)
    for slot, number in ((0, 1201), (1, 1202), (2, 1203)):
        sync.put(A, f"hotbar.{slot}", sync.item(number, count=3))
    expected = [1201, 1202, 1203]
    r.step("Inventar offen: 1201 am Mauszeiger, 1202 im Handwerksfeld")
    A.act({"do": "key", "key": "key.inventory"}, {"do": "click_slot", "slot": 37}, {"do": "click_slot", "slot": 1},
          {"do": "click_slot", "slot": 36})
    held = sync.dump(A)
    r.check("Lage vor dem Wechsel", [sync.numbers(held["cursor"]), sync.numbers(held["open"])], [[1201], [1202]])
    r.attach("Vor dem Wechsel", A.screenshot())
    sync.switch(A, "farmwelt")
    count(r, expected)
    r.check("Alle drei liegen im Inventar", sync.numbers(sync.dump(A)["inventory"]), expected)

    r.step("Enderchest offen: 1201 am Mauszeiger, 1203 liegt in der Truhe")
    slot = next(int(s) for s, e in sync.dump(A)["inventory"].items() if 1203 in sync.numbers(e["nbt"]))
    cursor_slot = next(int(s) for s, e in sync.dump(A)["inventory"].items() if 1201 in sync.numbers(e["nbt"]))
    in_window = lambda s: 54 + s if s < 9 else 18 + s  # noqa: E731  hotbar last, then the main slots
    open_ender_chest(A)
    A.act({"do": "click_slot", "slot": in_window(slot)}, {"do": "click_slot", "slot": 11},
          {"do": "click_slot", "slot": in_window(cursor_slot)})
    r.check("1201 am Mauszeiger", sync.numbers(sync.dump(A)["cursor"]), [1201])
    sync.switch(A, "citybuild")
    count(r, expected)
    after = sync.dump(A)
    r.check("Alles im Inventar oder in der Enderchest", [sync.numbers(after["inventory"]), sync.numbers(after["ender_chest"])],
            [[1201, 1202], [1203]])

    r.step("Volles Inventar: 1201 am Mauszeiger hat keinen Platz")
    slot = next(int(s) for s, e in after["inventory"].items() if 1201 in sync.numbers(e["nbt"]))
    A.act({"do": "key", "key": "key.inventory"}, {"do": "click_slot", "slot": 36 + slot if slot < 9 else slot})
    for i in range(36):
        if str(i) not in after["inventory"] or i == slot:
            sync.put(A, f"hotbar.{i}" if i < 9 else f"inventory.{i - 9}", sync.item(1210 + i, "stone", 64))
            expected.append(1210 + i)
    sync.switch(A, "farmwelt")
    in_database(r, A, expected)
    net.rcon("farmwelt", f"clear {A.name} stone[custom_data~{{pansync_test:1235}}]")
    expected.remove(1235)
    time.sleep(2.5)
    count(r, expected, "Nach dem Platzmachen ist auch 1201 da")


@scenario("schnelle-wechsel")
def fast_switches(r: Report) -> None:
    import concurrent.futures
    sync.begin(A)
    sync.begin(B, server="farmwelt")
    boxes = {A.name: sync.full_box(13), B.name: sync.full_box(14)}
    for client in (A, B):
        sync.put(client, "hotbar.0", boxes[client.name][0])
    before = {c.name: sync.dump(c) for c in (A, B)}
    started = time.time()

    def play(client: fim.Client, server: str, stream: net.LogStream) -> list[float]:
        times = []
        for _ in range(20):
            server, mark, t = OTHER[server], stream.mark(), time.time()
            client.switch(server)
            if not stream.wait(lambda line: line.startswith(server) and sync.event("ready", client.name)(line), 12, mark):
                raise net.NetError(f"{client.name} was not ready on {server}")
            times.append((time.time() - t) * 1000)
        client.wait_in_world(10)
        return times
    with net.LogStream(*net.SERVERS) as stream, concurrent.futures.ThreadPoolExecutor() as pool:
        both = [pool.submit(play, A, "citybuild", stream), pool.submit(play, B, "farmwelt", stream)]
        times = [t for f in both for t in f.result()]
    r.measure("Befehl bis fertig geladen", times)
    kicks = [line for s in net.SERVERS + ["proxy"] for line in net.logs(s, started) if "kicked" in line.lower() or "Kicked" in line]
    r.check("Kein Kick", kicks, [])
    for client in (A, B):
        same(r, client.name, before[client.name], sync.dump(client), "inventory", "ender_chest", "values")
    count(r, boxes[A.name][1] + boxes[B.name][1])


@scenario("abbruch-im-wechsel")
def broken_switch(r: Report) -> None:
    sync.begin(A, B)
    text, expected = sync.full_box(15)
    sync.put(A, "hotbar.0", text)
    sync.put(A, "enderchest.0", sync.item(1599))
    expected.append(1599)
    before = sync.dump(A)

    def cut(target: str, text: str, moment) -> None:
        source = OTHER[target]
        if sync.where(A) != source:
            sync.switch(A, source)
        r.step(f"A wechselt nach {target}, die Verbindung reißt ab: {text}")
        with net.LogStream(target) as stream:
            A._guard()
            A._call_soon("command", command=f"server {target}")
            moment(stream)
            A.crash()
            time.sleep(1)
            r.step(f"{target} hatte A " + ("schon" if any(sync.event("ready", A.name)(l) for l in stream.lines) else "noch nicht") + " geladen")
        net.heal()
        with net.LogStream(*net.SERVERS) as stream:
            A.start(wait=0)
            r.check("A ist nach dem Neu-Login geladen", stream.wait(sync.event("ready", A.name), 60) is not None, True)
        A.wait_in_world(10)
        same(r, "Danach", before, sync.dump(A), "inventory", "ender_chest")
        count(r, expected)

    def seen(matches):
        def moment(stream) -> None:
            r.check("Der Zeitpunkt wurde erreicht", stream.wait(matches, 10) is not None, True)
        return moment

    def waiting(stream) -> None:
        """citybuild hangs, so A stands on farmwelt and waits for its data."""
        seen(lambda l: A.name in l and "logged in with entity id" in l)(stream)
        time.sleep(1)
        r.check("A wartet noch auf seine Daten", sync.dump(A, "farmwelt")["ready"], False)

    delay = random.uniform(0, 0.45)
    cut("farmwelt", f"{delay * 1000:.0f} ms nach dem Befehl", lambda stream: time.sleep(delay))
    cut("farmwelt", "sobald farmwelt den Login sieht", seen(lambda l: "UUID of player " + A.name in l))
    cut("citybuild", "sobald citybuild den Login sieht", seen(lambda l: "UUID of player " + A.name in l))
    cut("farmwelt", "direkt nach dem Laden", seen(sync.event("ready", A.name)))
    if sync.where(A) != "citybuild":
        sync.switch(A, "citybuild")
    net.pause("citybuild")
    try:
        with net.LogStream("farmwelt") as stream:
            r.step("citybuild hängt, A wechselt nach farmwelt und reißt beim Warten ab")
            A._call_soon("command", command="server farmwelt")
            waiting(stream)
            A.crash()
            time.sleep(1)
            r.check("A wurde auf farmwelt nie geladen", any(sync.event("ready", A.name)(l) for l in stream.lines), False)
    finally:
        net.heal()
    with net.LogStream(*net.SERVERS) as stream:
        A.start(wait=0)
        r.check("A ist nach dem Neu-Login geladen", stream.wait(sync.event("ready", A.name), 60) is not None, True)
    A.wait_in_world(10)
    same(r, "Danach", before, sync.dump(A), "inventory", "ender_chest")
    count(r, expected)


def rejected(line: str) -> bool:
    return A.name in line and "noch nicht gespeichert" in line


@scenario("absturz")
def server_crash(r: Report) -> None:
    sync.begin(A, B)
    sync.switch(B, "farmwelt")
    sync.put(A, "hotbar.0", sync.item(9601))
    sync.switch(A, "farmwelt")
    sync.switch(A, "citybuild")
    text, expected = sync.full_box(16)
    sync.put(A, "hotbar.1", text)
    sync.put(A, "hotbar.3", sync.item(9602))
    expected += [9601, 9602]
    A.act({"do": "key", "key": "key.inventory"}, {"do": "click_slot", "slot": 39})
    r.check("9602 hängt am Mauszeiger und bleibt dort", sync.numbers(sync.dump(A)["cursor"]), [9602])
    r.step("Warten auf den regelmäßigen Save von citybuild")
    end = time.time() + 70
    while sync.in_database(A) != sorted(expected) and time.time() < end:
        time.sleep(1)
    in_database(r, A, expected)
    sync.put(A, "hotbar.2", sync.item(9699))
    r.step("9699 kommt nach dem letzten Save dazu und darf beim Absturz fehlen")
    with net.LogStream("farmwelt") as stream:
        net.kill("citybuild")
        A.crash()  # so that the proxy does not decide what happens next
        A.start(wait=0)
        kicked = stream.wait(rejected, 60)
        r.check("A kam bis farmwelt und wurde dort nach 10 Sekunden abgewiesen", kicked is not None, True)
        r.check("A wurde auf farmwelt nie geladen", any(sync.event("ready", A.name)(l) for l in stream.lines), False)
    r.check("Der Spieler gehört weiter citybuild", sync.stored(A)["holder"], "citybuild")
    net.start("citybuild")
    A.reconnect(60)
    if sync.where(A) != "citybuild":
        sync.switch(A, "citybuild")
    after = sync.dump(A)
    r.check("Der letzte gespeicherte Stand ist da", sync.numbers(after["inventory"]), sorted(expected))
    count(r, expected)


@scenario("server-haengt")
def server_hangs(r: Report) -> None:
    sync.begin(A, B)
    sync.switch(B, "farmwelt")
    text, expected = sync.full_box(17)
    sync.put(A, "hotbar.0", text)
    try:
        with net.LogStream("farmwelt") as stream:
            begin_lock(r)
            kicked = stream.wait(rejected, 15)
            r.check("Kick mit Meldung", kicked is not None, True)
            clock = lambda l: sum(int(x) * f for x, f in zip(re.search(r"\[(\d+):(\d+):(\d+)", l).groups(), (3600, 60, 1)))  # noqa: E731
            joined = next(l for l in stream.lines if A.name in l and "logged in with entity id" in l)
            r.check("Kick 9 bis 12 Sekunden nach dem Beitritt", 9 <= clock(kicked) - clock(joined) <= 12, True)
            r.check("A wurde nie geladen", any(sync.event("ready", A.name)(l) for l in stream.lines), False)
        time.sleep(1)
        r.attach("Was A sieht", A._call("look", {"sections": ["screen"]})[0]["text"][:600])
    finally:
        net.unpause("citybuild")
    with net.LogStream(*net.SERVERS) as stream:  # Pantheon refuses one login while the old one is still being cleared up
        A.reconnect(60)
        end = time.time() + 60
        while time.time() < end and sync.where(A) is None and stream.wait(sync.event("ready", A.name), 5) is None:
            A.reconnect(60)
    A.wait_in_world(10)
    r.check("Nach dem Fortsetzen: Stand vollständig", sync.numbers(sync.dump(A)["inventory"]), sorted(expected))
    count(r, expected)


@scenario("agora-weg")
def agora_down(r: Report) -> None:
    sync.begin(A, B)
    sync.switch(B, "farmwelt")
    sync.put(A, "hotbar.0", sync.item(9801))
    sync.switch(A, "farmwelt")
    sync.switch(A, "citybuild")
    old = sync.stored(A)["save_no"]
    net.stop("agora")
    try:
        text, expected = sync.full_box(18)
        sync.put(A, "hotbar.1", text)
        sync.put(B, "hotbar.0", sync.item(1899))
        expected.append(9801)
        r.step("Agora ist weg. A bekommt eine volle Kiste und geht")
        net.rcon("citybuild", f"kick {A.name}")
        time.sleep(7)
        files = net.compose("exec", "-T", "citybuild", "ls", "plugins/panSync/pending").split()
        r.check("Der Save liegt als Datei auf citybuild", [A.uuid in f for f in files], [True])
        old_file = f"/data/plugins/panSync/pending/{files[0]}"
        net.compose("exec", "-T", "citybuild", "cp", "-p", old_file, "/tmp/alt.json")
    finally:
        net.start("agora")
    end = time.time() + 40
    while (sync.stored(A)["holder"] or sync.stored(A)["save_no"] == old) and time.time() < end:
        time.sleep(1)
    in_database(r, A, expected)
    r.check("Freigegeben", sync.stored(A)["holder"], None)
    r.check("Keine Datei mehr übrig", net.compose("exec", "-T", "citybuild", "sh", "-c",
                                                 "ls plugins/panSync/pending plugins/panSync/late | grep json || true"), "")
    A.reconnect(60)
    count(r, expected + [1899])
    sync.put(A, "hotbar.2", sync.item(1898))
    expected.append(1898)
    sync.switch(A, "farmwelt")
    r.step("Der alte Save taucht noch einmal auf, obwohl es einen neueren Stand mit 1898 gibt")
    net.compose("exec", "-T", "citybuild", "sh", "-c", f"cat /tmp/alt.json > {old_file}.part && mv {old_file}.part {old_file}")
    time.sleep(4)
    r.check("Die Datei ist verarbeitet", net.compose("exec", "-T", "citybuild", "sh", "-c", f"[ -f {old_file} ] || echo weg").strip(), "weg")
    in_database(r, A, expected)
    r.check("A gehört weiter farmwelt", sync.stored(A)["holder"], "farmwelt")
    sync.switch(A, "citybuild")
    count(r, expected + [1899])
    r.step("B war die ganze Zeit online und wechselt jetzt")
    sync.switch(B, "citybuild")
    count(r, expected + [1899])
    in_database(r, B, [1899])


@scenario("geordneter-stopp")
def orderly_stop(r: Report) -> None:
    sync.begin(A, B)
    boxes = {A.name: sync.full_box(19), B.name: sync.full_box(20)}
    for client in (A, B):
        sync.put(client, "hotbar.0", boxes[client.name][0])
        sync.put(client, "hotbar.1", sync.item(9900 + sync.PLACE[client.name]))
    expected = {c.name: sorted(boxes[c.name][1] + [9900 + sync.PLACE[c.name]]) for c in (A, B)}
    r.step("B hat 9921 im Fenster eines Handels-Plugins, das es beim Schließen zurückgibt")
    net.rcon("citybuild", f"probe window {B.name} trade 9921")
    expected[B.name].append(9921)
    r.step("A hat ein Amboss-Menü eines Plugins offen, 9930 ist ein Knopf darin und darf kein Item werden")
    net.rcon("citybuild", f"probe window {A.name} button 9930")
    time.sleep(0.5)
    A.act({"do": "click_slot", "slot": 31})
    r.check("A hat ein Item am Mauszeiger", len(sync.numbers(sync.dump(A)["cursor"])), 1)
    try:
        with net.LogStream("farmwelt") as stream:
            net.stop("citybuild")
            for client in (A, B):
                try:
                    client.reconnect(30)
                except fim.NotOnTestNet:
                    pass  # the check below says so
                r.check(f"{client.name} ist auf farmwelt geladen",
                        stream.wait(sync.event("ready", client.name), 5) is not None, True)
        for client in (A, B):
            r.check(f"{client.name}: Stand vollständig", sync.numbers(sync.dump(client, "farmwelt")["inventory"]), expected[client.name])
    finally:
        net.start("citybuild")
    count(r, expected[A.name] + expected[B.name])


@scenario("afk")
def afk(r: Report) -> None:
    sync.begin(A, B)
    sync.put(A, "hotbar.0", sync.full_box(21)[0])
    sync.switch(A, "farmwelt")
    sync.switch(B, "farmwelt")

    def written(client: fim.Client) -> str:
        return net.sql(f"select version, updated_at from pantheon_player where player = '{client.uuid}' and namespace = 'pansync_items'")
    before, before_b = written(A), written(B)
    time.sleep(60)
    sync.put(B, "hotbar.3", sync.item(2199))
    time.sleep(65)
    r.check("Inventar und Enderchest von A wurden in zwei Minuten nicht geschrieben", written(A), before)
    r.check("Gegenprobe: B bekam ein Item, sein Inventar wurde geschrieben", written(B) != before_b, True)
    in_database(r, B, [2199])


# ---------- API ----------

@scenario("api-update")
def api_update(r: Report) -> None:
    sync.begin(A, B)
    one, first = sync.full_box(22)
    two, second = sync.full_box(23)
    inner = lambda n: f'{{id:"minecraft:emerald",count:3,components:{{"minecraft:custom_data":{{pansync_test:{n}}}}}}}'  # noqa: E731
    bundle = (f'{{id:"minecraft:bundle",count:1,components:{{"minecraft:custom_data":{{pansync_test:2243}},'
              f'"minecraft:bundle_contents":[{inner(2244)},{inner(2245)}]}}}}')
    sync.put(A, "hotbar.0", one)
    sync.put(A, "hotbar.1", two)
    sync.put(A, "hotbar.2", sync.item(2240, "bundle", 1, f"bundle_contents=[{inner(2241)},{inner(2242)}]"))
    sync.put(A, "enderchest.0", sync.item(2246, "shulker_box", 1, f"container=[{{slot:8,item:{bundle}}}]"))
    before = sync.dump(A)
    sync.switch(A, "farmwelt")  # so that the bytes come from this database round
    sync.switch(A, "citybuild")
    raw = sync.raw_slots(A)
    net.rcon("farmwelt", "probe update 2205 2242 2244 -2206")
    try:
        with net.LogStream("farmwelt") as stream:
            sync.switch(A, "farmwelt")
            failed = [line for line in stream.lines if "An update failed" in line]
    finally:
        net.rcon("farmwelt", "probe update")
    r.check("Der absichtliche Fehler bei Item 2206 steht im Log", len(failed), 1)
    after = sync.dump(A)

    def updated(nbt: str, number: int) -> str:
        return nbt.replace(f'"minecraft:custom_data":{{pansync_test:{number}}}',
                           f'"minecraft:custom_data":{{PublicBukkitValues:{{"probe:updated":1}},pansync_test:{number}}}')
    for part, slot, number, text in (("inventory", "0", 2205, "Nur Item 2205 in der ersten Kiste ist geändert"),
                                     ("inventory", "2", 2242, "Nur Item 2242 im Bündel ist geändert"),
                                     ("ender_chest", "0", 2244, "Nur Item 2244 im Bündel in der Kiste ist geändert")):
        old = before[part][slot]["nbt"]
        r.check(text, after[part][slot]["nbt"], updated(old, number))
        r.check("Es ist wirklich eine Änderung", updated(old, number) != old, True)
    r.check("Zweite Kiste gleich", after["inventory"]["1"], before["inventory"]["1"])
    sync.switch(A, "citybuild")
    stored = sync.raw_slots(A)
    r.check("Erste Kiste in der Datenbank neu geschrieben", stored["0"] != raw["0"], True)
    r.check("Zweite Kiste in der Datenbank bytegleich", stored["1"], raw["1"])
    count(r, first + second + list(range(2240, 2247)))


@scenario("api-give")
def api_give(r: Report) -> None:
    sync.begin(A, B)
    sync.switch(B, "farmwelt")
    run = f"{time.time():.0f}"
    results = []

    def give(client: fim.Client, number: int) -> None:
        with net.LogStream("citybuild") as stream:
            for _ in range(2):
                mark = stream.mark()
                net.rcon("citybuild", f"probe give {client.uuid} test:{run}/{number} {number}")
                line = stream.wait(lambda l: '"event":"give"' in l and f"/{number}" in l, 8, mark)
                results.append(json.loads(line[line.index("SYNC ") + 5:])["result"] if line else None)
    give(A, 2301)
    give(B, 2302)
    time.sleep(1)
    count(r, [2301, 2302], "Spieler hier und auf dem anderen Server haben ihr Item genau einmal")
    r.step("A geht offline und bekommt zwei weitere Items")
    net.rcon("citybuild", f"kick {A.name}")
    time.sleep(1)
    give(A, 2303)
    r.check("Es wartet in der Datenbank", sync.in_database(A), [2301, 2303])
    A.reconnect(60)
    time.sleep(1.5)
    count(r, [2301, 2302, 2303])
    r.step("B hat ein volles Inventar")
    net.rcon("farmwelt", f"clear {B.name}")
    for i in range(36):
        sync.put(B, f"hotbar.{i}" if i < 9 else f"inventory.{i - 9}", "stone 64")
    give(B, 2304)
    time.sleep(1.5)
    r.check("Es wartet, solange kein Platz ist", sync.numbers(sync.dump(B)["inventory"]), [])
    net.rcon("farmwelt", f"clear {B.name} stone 64")
    time.sleep(2)
    r.check("Mit Platz kommt es an", sync.numbers(sync.dump(B)["inventory"]), [2304])
    sync.switch(B, "citybuild")
    count(r, [2301, 2303, 2304])
    r.check("Antworten", results, ["QUEUED", "ALREADY_GIVEN"] * 4)


# ---------- more ----------

@scenario("freigabe")
def admin_release(r: Report) -> None:
    sync.begin(A, B)
    sync.switch(B, "farmwelt")
    sync.put(A, "hotbar.0", sync.item(2401))
    sync.switch(A, "farmwelt")
    sync.switch(A, "citybuild")
    sync.put(A, "hotbar.1", sync.item(2402))
    r.step("citybuild friert ein, 2402 ist noch nicht gespeichert. A wechselt trotzdem und wartet")
    try:
        with net.LogStream("farmwelt") as stream:
            begin_lock(r)
            sync.run("farmwelt", f"pansync release {A.name}")
            time.sleep(1)
            r.check("Ohne Bestätigung bleibt alles", sync.stored(A)["holder"], "citybuild")
            sync.run("farmwelt", f"pansync release {A.name} confirm")
            r.check("Mit Bestätigung wird A sofort geladen", stream.wait(sync.event("ready", A.name), 3) is not None, True)
        r.check("A hat den letzten gespeicherten Stand", sync.numbers(sync.dump(A, "farmwelt")["inventory"]), [2401])
        sync.put_on("farmwelt", A, "hotbar.2", sync.item(2403))
    finally:
        net.unpause("citybuild")
    end = time.time() + 20
    late = ""
    while A.uuid not in late and time.time() < end:  # until citybuild has noticed that A is gone and tried its old save
        time.sleep(1)
        late = net.compose("exec", "-T", "citybuild", "sh", "-c", "cat plugins/panSync/late/*.json || true")
    r.check("Der verspätete Save liegt als Datei auf citybuild", A.uuid in late, True)
    r.check("A hat weiter den neuen Stand", sync.numbers(sync.dump(A, "farmwelt")["inventory"]), [2401, 2403])
    sync.switch(A, "citybuild")
    count(r, [2401, 2403])
    in_database(r, A, [2401, 2403])
    net.compose("exec", "-T", "citybuild", "sh", "-c", "rm -f plugins/panSync/late/*.json")


@scenario("tod")
def death(r: Report) -> None:
    sync.begin(A, B)
    text, expected = sync.full_box(25)
    sync.put(A, "hotbar.0", text)
    net.rcon("citybuild", f"xp set {A.name} 7 levels")
    net.rcon("citybuild", f"kill {A.name}")
    time.sleep(0.7)
    r.check("A sieht den Todesbildschirm", A.status()["screen"].startswith("DeathScreen"), True)
    sync.switch(A, "farmwelt")
    after = sync.dump(A)
    r.check("A lebt mit vollen HP und behält die Level", [after["values"]["health"], after["values"]["level"]], [20.0, 7])
    count(r, expected)
    r.step("Zweiter Tod: Ein Plugin nimmt die Level und gibt 30 Punkte")
    net.rcon("farmwelt", "probe deathexp 30")
    try:
        net.rcon("farmwelt", f"kill {A.name}")
        time.sleep(0.7)
        sync.switch(A, "citybuild")
    finally:
        net.rcon("farmwelt", "probe deathexp 0")
    values = sync.dump(A)["values"]
    r.check("A hat genau diese Punkte", [values["level"], values["total_exp"]], [3, 30])
    count(r, expected)


@scenario("fremde-fenster")
def foreign_windows(r: Report) -> None:
    sync.begin(A, B)
    expected = []
    for number, kind in enumerate(("merchant", "anvil", "crafting", "trade"), 2601):
        server = sync.where(A)
        with net.LogStream(server) as stream:
            net.rcon(server, f"probe window {A.name} {kind} {number}")
            r.step(f"{number} liegt im Fenster: " + (stream.wait(lambda l: '"event":"window"' in l, 5) or "?").split("SYNC ")[-1])
        expected.append(number)
        sync.switch(A, sync.OTHER[server])
        count(r, expected, f"Fenster {kind}: Jede Nummer genau einmal")
        r.check(f"Fenster {kind}: Alles beim Spieler", sync.numbers(sync.dump(A)["inventory"]), expected)

    for part, slot, number in (("ender_chest", "enderchest.0", 2610), ("inventory", "hotbar.8", 2611)):
        server = sync.where(A)
        if sync.where(B) != server:
            sync.switch(B, server)
        sync.put(A, slot, sync.item(number))
        expected.append(number)
        net.rcon(server, f"probe view {B.name} {A.name} {part}")
        time.sleep(0.5)
        r.check(f"B schaut in {part} von A", number in sync.numbers(sync.dump(B)["open"]), True)
        r.step(f"A geht, B greift danach nach {number}")
        sync.switch(A, sync.OTHER[server])
        r.check("Das Fenster von B ist zu, der Klick geht ins Leere", B.status()["screen"], "none")
        try:
            B.act(*({"do": "click_slot", "slot": s} for s in ([0] if part == "ender_chest" else [35, 8])))
        except fim.ToolError as e:
            r.step(f"Klick im Client: {str(e).splitlines()[0]}")
        count(r, expected)

    if sync.where(A) != "farmwelt":
        sync.switch(A, "farmwelt")
    if sync.where(B) != "farmwelt":
        sync.switch(B, "farmwelt")
    sync.switch(A, "citybuild")
    r.step("A wartet auf farmwelt, dort liegt noch der alte lokale Stand. B versucht hineinzusehen")
    try:
        begin_lock(r)
        for part in ("ender_chest", "inventory"):
            net.rcon("farmwelt", f"probe view {B.name} {A.name} {part}")
            time.sleep(0.4)
            r.check(f"B bekommt {part} nicht zu sehen", B.status()["screen"], "none")
        with net.LogStream("farmwelt") as stream:
            net.unpause("citybuild")
            r.check("A wird geladen", stream.wait(sync.event("ready", A.name), 10) is not None, True)
    finally:
        net.heal()
    count(r, expected)


@scenario("uebergroesse")
def oversize(r: Report) -> None:
    sync.begin(A, B)
    r.step("Ein Plugin gibt A 150 Diamanten in einem Stapel und eine Kiste, in der neben Holz ein Stapel aus 120 Smaragden liegt. "
           "Den gibt Minecraft selbst nicht mehr heraus")
    net.rcon("citybuild", f"probe oversize {A.name}")
    for target in ("farmwelt", "citybuild"):
        with net.LogStream("citybuild") as stream:
            sync.switch(A, target)
            if target == "farmwelt":
                r.check("Der Verlust steht im Log", stream.wait(lambda l: "contains items Minecraft cannot store" in l, 3) is not None, True)
        text = json.dumps(sync.dump(A)["inventory"])
        found = {n: 0 for n in (2701, 2702, 2704)}
        for number, amount in re.findall(r"pansync_test:(\d+)\}[^{}]*\}(?:,count:(\d+))?", text):
            found[int(number)] += int(amount or 1)
        r.check(f"{target}: Loser Stapel vollständig, Kiste und übriger Inhalt da", found, {2701: 150, 2702: 1, 2704: 1})


@scenario("paper")
def on_paper(r: Report) -> None:
    jar = "paper-26.3-273.jar"
    try:
        _servers(jar)
        r.check("Beide Server sind Paper", ["running Paper version" in _version(s) for s in net.SERVERS], [True, True])
        r.step(_version("citybuild"))
        for part in (shulker_inventory, shulker_ender_chest, craftengine_box):
            r.step(f"**{part.__name__}**")
            part(r)
    finally:
        _servers(None)


def _version(server: str) -> str:
    """The first call only answers that it is still looking."""
    for _ in range(10):
        text = net.rcon(server, "version")
        if "This server is running" in text:
            return next(line for line in text.splitlines() if "This server is running" in line).replace("\x1b[37m", "")
        time.sleep(1)
    return text


def _servers(jar: str | None) -> None:
    """Both servers with another jar and the same data."""
    os.environ.pop("SERVER_JAR", None)
    if jar:
        os.environ["SERVER_JAR"] = jar
    net.compose("stop", *net.SERVERS)
    net.compose("up", "-d", *net.SERVERS)
    net._wait(net.SERVERS, 120)


# ---------- moving over from HuskSync ----------

def turned_away(r: Report, client: fim.Client, message: str) -> None:
    """The client really tries to join and ends up on no server."""
    with net.LogStream(*net.SERVERS) as stream:
        try:
            client.reconnect(10)
        except fim.NotOnTestNet:
            pass
        reason = stream.wait(lambda l: client.name in l and message in l, 5)
    r.check(f"{client.name} wird abgewiesen: „{message}“", (reason is not None, sync.where(client)), (True, None))


def old_item(slot: int, number: int, kind: str, count: int = 1, more: str = "", top: bool = True) -> str:
    """An item as HuskSync wrote it on 1.21.11."""
    text = f'count:{count},id:"minecraft:{kind}",components:{{"minecraft:custom_data":{{pansync_test:{number}}}{"," + more if more else ""}}}'
    return f"{{DataVersion:4671,Slot:{slot},{text}}}" if top else f"{{slot:{slot},item:{{{text}}}}}"


def old_box(slot: int, number: int, contents: list[str]) -> str:
    return old_item(slot, number, "shulker_box", 1, f'"minecraft:container":[{",".join(contents)}]')


def old_full_box(slot: int, number: int) -> tuple[str, list[int]]:
    kinds = ("diamond", "emerald", "oak_log")
    inside = [old_item(i, number * 100 + i, kinds[i % 3], i + 1, top=False) for i in range(27)]
    return old_box(slot, number, inside), [number] + [number * 100 + i for i in range(27)]


@scenario("import-riegel")
def import_gate(r: Report) -> None:
    sync.begin(A, B)
    try:
        for client in (A, B):
            husksync.leave(client)
        husksync.configure("farmwelt")
        husksync.unsettle()
        net.restart(*net.SERVERS)
        turned_away(r, A, "umgestellt")
        with net.LogStream(*net.SERVERS) as stream:
            net.rcon("farmwelt", "pansync import skip")
            time.sleep(3)
            r.check("Mit HuskSync-Config genügt `skip` allein nicht", husksync.settled(), False)
            net.rcon("farmwelt", "pansync import skip confirm")
            opened = [stream.wait(lambda l, s=s: l.startswith(s) and "Ready, players may join" in l, 10) is not None for s in net.SERVERS]
        r.check("Nach der Bestätigung öffnen beide Server ohne Neustart", opened, [True, True])
        for server in net.SERVERS:
            A.reconnect(60)
            if sync.where(A) != server:
                sync.switch(A, server)
            r.check(f"A spielt auf {server}", sync.dump(A)["ready"], True)
    finally:
        husksync.remove()
        net.settle()


@scenario("import")
def import_player(r: Report) -> None:
    sync.begin(A, B)
    song = '"minecraft:jukebox_playable":"totorix:music.pudding"'
    box, in_box = old_full_box(1, 32)
    ender_box, in_ender_box = old_full_box(4, 33)
    inventory = [old_item(0, 3101, "diamond", 5), box,
                 old_item(8, 3102, "filled_map", 1, '"minecraft:map_id":0,"minecraft:item_name":{translate:"filled_map.buried_treasure"}'),
                 old_item(9, 3103, "music_disc_13", 1, song),
                 old_box(10, 3104, [old_item(3, 3105, "music_disc_13", 1, song, top=False), old_item(9, 3106, "emerald", 7, top=False)]),
                 old_item(11, 3110, "written_book", 1, '"minecraft:written_book_content":{author:"x",title:{raw:"T"},'
                          'pages:[{raw:"Zeile 1\\nZeile 2\\n\\\\n"}]},"minecraft:unbreakable":{}'),
                 old_item(39, 3107, "iron_helmet"), old_item(40, 3108, "torch", 64)]
    ender_chest = [ender_box, old_item(26, 3109, "diamond", 64)]
    hidden = [3103, 3104, 3105, 3106]  # farmwelt does not know the song
    expected = sorted([3101, 3102, 3107, 3108, 3109, 3110, *in_box, *in_ender_box, *hidden])
    values = {
        "health": '{"health":13.5,"health_scale":20.0,"is_health_scaled":false}',
        "hunger": '{"food_level":11,"saturation":2.0,"exhaustion":0.5}',
        "experience": '{"total_experience":200,"exp_level":12,"exp_progress":0.25}',
        "game_mode": '{"game_mode":"ADVENTURE"}',
        "potion_effects": '[{"type":"minecraft:luck","amplifier":1,"duration":12000,"is_ambient":false,"show_particles":true,"has_icon":true}]',
        "attributes": '{"attributes":[{"name":"minecraft:max_health","baseValue":24.0,"modifiers":[]}]}',
        "persistent_data": '{"probe:value":"hallo\\nwelt"}',
    }
    try:
        husksync.leave(B)
        husksync.forget(A)
        husksync.create()
        husksync.insert(A, husksync.state([old_item(0, 3199, "dirt")], []), minutes_ago=60)
        husksync.insert(A, husksync.state(inventory, ender_chest, held=4, **values))
        husksync.configure("farmwelt")
        husksync.unsettle()
        before = husksync.fingerprint()

        said = husksync.do("farmwelt", "check")
        r.attach("Probelauf auf farmwelt", "\n".join(said))
        r.check("Der Probelauf liest alle Items und nennt die zwei unlesbaren",
                [f"Lesbar: 1 Spieler mit {len(inventory) + len(ender_chest)} Items" in said, "Hier unlesbare Items, bleiben gespeichert: 2" in said], [True, True])
        r.check("Er schreibt nichts", (sync.in_database(A), husksync.settled()), ([], False))
        r.attach("Import auf farmwelt", "\n".join(husksync.do("farmwelt", "run")))
        in_database(r, A, expected)
        r.check("Der Import ist vermerkt", husksync.settled(), True)

        r.step("A hat danach noch auf HuskSync gespielt und dabei einen Smaragd bekommen")
        inventory.append(old_item(12, 3111, "emerald", 3))
        expected = sorted([*expected, 3111])
        husksync.insert(A, husksync.state(inventory, ender_chest, held=4, **values))
        before = husksync.fingerprint()
        husksync.do("farmwelt", "run")
        in_database(r, A, expected)

        A.reconnect(60)
        B.reconnect(60)
        if sync.where(A) != "farmwelt":
            sync.switch(A, "farmwelt")
        r.check("Auf farmwelt fehlen nur Platte und Kiste mit Platte", sync.numbers(sync.dump(A)), [n for n in expected if n not in hidden])
        sync.switch(A, "citybuild")
        now = sync.dump(A)
        for part, old in (("inventory", inventory), ("ender_chest", ender_chest)):
            entries = {str(i.pop("Slot")): i for i in map(snbt.parse, old)}
            r.check(f"citybuild: {part} in denselben Slots", sorted(now[part]), sorted(entries))
            r.check(f"citybuild: {part} Item für Item wie in HuskSync",
                    {slot: snbt.missing({k: v for k, v in i.items() if k != "DataVersion"}, snbt.parse(now[part][slot]["nbt"]))
                     for slot, i in entries.items() if slot in now[part]}, {slot: [] for slot in entries})
        got = now["values"]
        r.attach("Werte", json.dumps(got, indent=1))
        r.check("HP, Hunger, Level, Spielmodus, Hotbar-Slot und PDC",
                [got[k] for k in ("health", "food", "level", "game_mode", "slot", "pdc")], [13.5, 11, 12, "ADVENTURE", 4, "hallo\nwelt"])
        r.check("Sättigung, Fortschritt im Level und gesamte XP", [got[k] for k in ("saturation", "exp", "total_exp")], [2.0, 0.25, 200])
        r.check("Maximale HP und Effekt", (got["max_health"].split(" ")[0], "effect luck" in got), ("24.0", True))
        count(r, expected)
        r.attach("Inventar des Clients auf citybuild", A.screenshot())

        sync.put(A, "hotbar.7", sync.item(3112))
        husksync.leave(A)
        stored = sync.raw_slots(A)
        r.check("Ein zweiter Lauf lässt den Stand in Ruhe",
                ("Hatten schon einen Stand in panSync, unverändert: 1" in husksync.do("farmwelt", "run"), sync.raw_slots(A) == stored), (True, True))
        r.check("Die HuskSync-Datenbank ist unverändert", husksync.fingerprint(), before)
    finally:
        husksync.remove()
        net.settle()


@scenario("import-fehler")
def import_failure(r: Report) -> None:
    sync.begin(A, B)
    sync.put(B, "hotbar.0", sync.item(3401))
    try:
        for server in net.SERVERS:
            if sync.where(A) != server:
                sync.switch(A, server)
            sync.put(A, "hotbar.0", sync.item(3404))  # what the servers still know from before
            sync.put(A, "enderchest.0", sync.item(3404))
        husksync.leave(B)
        husksync.forget(A)
        husksync.create()
        husksync.insert(A, husksync.state([old_item(0, 3403, "diamond")], [])[:-20])
        husksync.insert(B, husksync.state([old_item(0, 3402, "diamond")], []))
        husksync.configure("citybuild")
        husksync.unsettle()
        net.restart(*net.SERVERS)
        r.step("Agora ist weg, der Import läuft trotzdem an")
        net.stop("agora")
        try:
            said = husksync.do("citybuild", "run")
        finally:
            net.start("agora")
        r.check("Er bricht ab und sagt es", any("abgebrochen" in l for l in said), True)
        r.check("Der Riegel bleibt zu", husksync.settled(), False)
        turned_away(r, B, "umgestellt")
        with net.LogStream(*net.SERVERS) as stream:
            for _ in range(20):  # until citybuild has found Agora again
                said = husksync.do("citybuild", "run")
                if not any("abgebrochen" in l for l in said):
                    break
                time.sleep(2)
            opened = [stream.wait(lambda l, s=s: l.startswith(s) and "Ready, players may join" in l, 10) is not None for s in net.SERVERS]
        r.check("Der Import öffnet beide Server ohne Neustart", opened, [True, True])
        r.attach("Import auf citybuild", "\n".join(said))
        r.check("Der Bericht nennt A mit UUID", f"FEHLGESCHLAGEN {A.name} ({A.uuid})" in husksync.report("citybuild", "run"), True)
        turned_away(r, A, "nicht übernommen")
        B.reconnect(60)
        r.check("B behält den Stand von panSync", sync.numbers(sync.dump(B)), [3401])
        with net.LogStream("citybuild") as stream:
            net.rcon("citybuild", f"pansync import skip {A.uuid}")
            r.check("`skip` für A ist bestätigt", stream.wait(lambda l: A.uuid in l and "leerem Inventar" in l, 10) is not None, True)
        A.reconnect(60)
        r.check("Danach spielt A", sync.dump(A)["ready"], True)
        count(r, [3401])
    finally:
        husksync.remove()
        net.settle()


# ---------- series ----------

def state() -> str | None:
    """A hash of everything that decides the behaviour, or None if something of it is not committed."""
    git = lambda *a: subprocess.run(["git", *a], cwd=REPO, capture_output=True, text=True, check=True).stdout  # noqa: E731
    if git("status", "--porcelain", "--", *CODE).strip():
        return None
    import hashlib
    return hashlib.sha256(git("ls-tree", "-r", "HEAD", "--", *CODE).encode()).hexdigest()[:12]


def rate(entries: list[dict], now: str) -> None:
    """passes: the last three runs worked, all on the code of today."""
    for entry in entries:
        last = entry["laeufe"][-SERIES:]
        entry["passes"] = len(last) == SERIES and all(run["bestanden"] and run["stand"] == now for run in last)


def record(name: str, passed: bool, now: str, report: pathlib.Path) -> None:
    entries = json.loads(FILE.read_text())
    entry = next(e for e in entries if e["id"] == name)
    entry["laeufe"].append({"zeit": f"{datetime.datetime.now():%Y-%m-%d %H:%M:%S}", "stand": now, "bestanden": passed,
                            "bericht": str(report.relative_to(REPO))})
    rate(entries, now)
    FILE.write_text(json.dumps(entries, ensure_ascii=False, indent=2) + "\n")


def play(name: str, run: int, now: str | None) -> bool:
    entry = next(e for e in json.loads(FILE.read_text()) if e["id"] == name)
    root = REPO / ("docs/testlaeufe" if now else "dev/private/laeufe")
    if now:
        run = len(entry["laeufe"]) + 1  # a repetition never replaces an earlier report
    started = time.time()
    try:
        with Report(f"lauf-{run}", f"{entry['ablauf']}. Erwartet: {entry['erwartet']}", f"abnahme/{name}", root) as r:
            r.step(f"Szenario `{name}`, Codestand {now or 'nicht festgeschrieben'}")
            SCENARIOS[name](r)
    except Exception as e:  # stands in the report, the next scenario goes on
        print(f"  {type(e).__name__}: {str(e)[:1500]}")
    print(f"== {name} Lauf {run}: {'bestanden' if r.passed else 'NICHT BESTANDEN'} in {time.time() - started:.0f} s", flush=True)
    if now:
        record(name, r.passed, now, r.dir / "bericht.md")
    return r.passed


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("scenarios", nargs="*")
    parser.add_argument("--runs", type=int, default=1)
    args = parser.parse_args()
    now = state()
    if now is None:
        print("Ungespeicherte Änderungen am Code: Diese Läufe zählen nicht.")
    else:  # the servers must run exactly what the state stands for
        subprocess.run(["./gradlew", "-q", ":paper:shadowJar", ":probe:shadowJar"], cwd=REPO, check=True)
        net.heal()
        net.restart(*net.SERVERS)
    names = args.scenarios or list(SCENARIOS)
    failed = []
    for run in range(1, args.runs + 1):
        for name in names:
            if not play(name, run, now):
                failed.append(f"{name} (Lauf {run})")
    print("Nicht bestanden: " + (", ".join(failed) or "nichts"))
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
