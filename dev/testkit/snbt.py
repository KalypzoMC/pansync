"""Reads SNBT, and finds what of an item is missing after an update. On purpose not the code of the plugin."""
import re
import struct

_WORD = re.compile(r"[^:,\[\]{}\"'\s]*")  # Adventure also writes other keys without quotes, even an empty one
_NUMBER = re.compile(r"([+-]?(?:\d+\.?\d*|\.\d+)(?:[eE][+-]?\d+)?)([bBsSlLfFdD]?)")
_CONTROL = {"b": "\b", "t": "\t", "n": "\n", "f": "\f", "r": "\r"}
MAPS = "minecraft:filled_map"
POT = ("back", "left", "right", "front")


def parse(text: str):
    value, at = _value(text, 0)
    if text[at:].strip():
        raise ValueError(f"rest at {at}")
    return value


def _value(s: str, i: int):
    c = s[i]
    if c == "{":
        out, i = {}, i + 1
        while s[i] != "}":
            key, i = _string(s, i)
            out[key], i = _value(s, i + 1)  # behind the colon
            if s[i] == ",":
                i = _behind_comma(s, i)
        return out, i + 1
    if c == "[":
        i += 3 if s[i + 1] in "BIL" and s[i + 2] == ";" else 1
        out = []
        while s[i] != "]":
            value, i = _value(s, i)
            out.append(value)
            if s[i] == ",":
                i = _behind_comma(s, i)
        return out, i + 1
    if c in "\"'":
        return _string(s, i)
    word, i = _string(s, i)
    number = _NUMBER.fullmatch(word)
    if not number:
        return {"true": 1, "false": 0}.get(word, word), i
    digits, kind = number.groups()
    if kind in "fF" and kind:
        return struct.unpack(">f", struct.pack(">f", float(digits)))[0], i
    return (float(digits) if kind in "dD" and kind or not re.fullmatch(r"[+-]?\d+", digits) else int(digits)), i


def _behind_comma(s: str, i: int) -> int:
    return i + 2 if s[i + 1] == " " else i + 1


def _string(s: str, i: int):
    if s[i] not in "\"'":
        word = _WORD.match(s, i)
        if not word.group() and s[i] != ":":
            raise ValueError(f"unexpected {s[i]!r} at {i}")
        return word.group(), word.end()
    quote, out, i = s[i], [], i + 1
    while s[i] != quote:
        c = s[i]
        if c == "\\":
            i += 1
            c = s[i]
            if c == "x":
                c = chr(int(s[i + 1:i + 3], 16))
                i += 2
            elif c in _CONTROL:
                c = _CONTROL[c]
            elif c not in "\\\"'":
                raise ValueError(f"unknown escape {c!r} at {i}")
        out.append(c)
        i += 1
    return "".join(out), i + 1


def missing(before, after, path: str = "") -> list[str]:
    """Paths that are gone or different. Lists with numbers stand as [], what Minecraft rebuilds on purpose is left out."""
    if isinstance(before, dict) and isinstance(after, dict):
        before = dict(before)
        if before.get("id") == MAPS and after.get("id") != MAPS and str(after.get("id")).endswith("_map"):
            before["id"] = after["id"]
            parts = {k: v for k, v in before.get("components", {}).items() if k not in ("minecraft:item_name", "minecraft:map_color")}
            before["components"] = parts
        horn = before.get("components", {})
        if before.get("id") == "minecraft:goat_horn" and horn.get("minecraft:instrument") == "minecraft:ponder_goat_horn":
            before["components"] = {k: v for k, v in horn.items() if k != "minecraft:instrument"}  # the default since 26.3
        out = []
        for key, value in before.items():
            if key == "count" and value == 1 and "id" in before and "count" not in after:
                continue
            if key == "components" and value == {} and key not in after:
                continue
            out += missing(value, after[key], f"{path}.{key}") if key in after else [f"{path}.{key}"]
        return out
    if path.endswith("pot_decorations") and isinstance(before, list) and isinstance(after, dict):
        return [f"{path}.{side}" for side, item in zip(POT, before) if after.get(side, {}).get("id") != item]
    if isinstance(before, list) and isinstance(after, list) and len(before) == len(after):
        if path.endswith("hidden_components"):
            return [] if sorted(before) == sorted(after) else [path]
        return [p for b, a in zip(before, after) for p in missing(b, _unwrap(b, a), path + "[]")]
    if path.endswith("translate") and str(before).startswith("filled_map.") and after == f"item.minecraft.{before[11:]}_map":
        return []
    return [] if before == after else [path]


def _unwrap(before, after):
    """In a list of mixed types Minecraft puts what is no compound under an empty key."""
    return after[""] if isinstance(after, dict) and set(after) == {""} and before != after else after
