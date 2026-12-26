"""Takes the items out of a HuskSync dump, without anything that says whose they are."""
import json
import pathlib
import subprocess

ITEM_DATA = ("husksync:inventory", "husksync:ender_chest")


def unsnappy(data: bytes) -> bytes:
    pos = shift = length = 0
    while True:
        byte = data[pos]
        pos += 1
        length |= (byte & 0x7F) << shift
        shift += 7
        if byte < 0x80:
            break
    out = bytearray()
    while pos < len(data):
        tag = data[pos]
        pos += 1
        kind = tag & 3
        if kind == 0:
            size = tag >> 2
            if size >= 60:
                extra = size - 59
                size = int.from_bytes(data[pos:pos + extra], "little")
                pos += extra
            out += data[pos:pos + size + 1]
            pos += size + 1
            continue
        if kind == 1:
            size, offset, extra = (tag >> 2 & 7) + 4, (tag >> 5) << 8 | data[pos], 1
        else:
            extra = 2 if kind == 2 else 4
            size, offset = (tag >> 2) + 1, int.from_bytes(data[pos:pos + extra], "little")
        pos += extra
        start = len(out) - offset
        for i in range(size):  # may overlap itself
            out.append(out[start + i])
    if len(out) != length:
        raise ValueError(f"expected {length} bytes, got {len(out)}")
    return bytes(out)


def split_list(snbt: str, start: int) -> list[str]:
    """The elements of the SNBT list whose '[' is at start."""
    out, depth, quote, begin, i = [], 0, None, start + 1, start
    while True:
        c = snbt[i]
        if quote:
            if c == "\\":
                i += 1
            elif c == quote:
                quote = None
        elif c in "\"'":
            quote = c
        elif c in "[{":
            depth += 1
        elif c in "]}":
            depth -= 1
            if depth == 0:
                if snbt[begin:i].strip():
                    out.append(snbt[begin:i])
                return out
        elif c == "," and depth == 1:
            out.append(snbt[begin:i])
            begin = i + 1
        i += 1


def items(snapshot: dict) -> list[str]:
    out = []
    for key in ITEM_DATA:
        snbt = snapshot["data"].get(key, "")
        at = snbt.find("items:[")
        if at >= 0:
            out += [item for item in split_list(snbt, at + len("items:")) if "id:" in item]
    return out


def _version(item: str) -> int:
    at = item.rfind("DataVersion:")
    digits = item[at + 12:].split(",")[0].split("}")[0] if at >= 0 else "0"
    return int(digits)


def latest_snapshots(dump_path: pathlib.Path):
    copy = subprocess.run(["pg_restore", "-a", "-t", "husksync_user_data", "-f", "-", str(dump_path)],
                          check=True, capture_output=True, text=True).stdout
    yield from latest_from_copy(copy)


def latest_from_copy(copy: str):
    newest: dict[str, tuple[str, str]] = {}
    inside = False
    for line in copy.splitlines():
        if line.startswith("COPY "):
            inside = True
        elif line == "\\.":
            inside = False
        elif inside:
            _, player, stamp, _, _, data = line.split("\t")
            if player not in newest or stamp > newest[player][0]:
                newest[player] = (stamp, data)
    for _, data in newest.values():
        yield json.loads(unsnappy(bytes.fromhex(data.removeprefix("\\\\x"))))


def latest_by_player(copy: str) -> dict[str, dict]:
    """Player -> newest state. Only for memory, never for a report."""
    newest = {}
    for line in copy.splitlines():
        parts = line.split("\t")
        if len(parts) == 6 and (parts[1] not in newest or parts[2] > newest[parts[1]][0]):
            newest[parts[1]] = (parts[2], parts[5])
    return {player: json.loads(unsnappy(bytes.fromhex(data.removeprefix("\\\\x")))) for player, (_, data) in newest.items()}


def latest_items(dump_path: pathlib.Path, out_path: pathlib.Path) -> int:
    count = 0
    with open(out_path, "w") as out:
        for snapshot in latest_snapshots(dump_path):
            for item in items(snapshot):
                out.write(json.dumps({"v": _version(item), "item": item}) + "\n")
                count += 1
    return count
