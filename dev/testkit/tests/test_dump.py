import json
import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parents[1]))
import dump


def snappy(data: bytes) -> bytes:
    """Literals only, which is valid Snappy."""
    out, n = bytearray(), len(data)
    while n >= 0x80:
        out.append(n & 0x7F | 0x80)
        n >>= 7
    out.append(n)
    for i in range(0, len(data), 60):
        part = data[i:i + 60]
        out.append(len(part) - 1 << 2)
        out += part
    return bytes(out)


def row(player, stamp, items):
    snapshot = {"data": {"husksync:inventory": "{held_item_slot:0,items:{size:41,items:[" + ",".join(items) + "]}}"}}
    return "\t".join(["v", player, stamp, "QUIT", "f", "\\\\x" + snappy(json.dumps(snapshot).encode()).hex()])


class DumpTest(unittest.TestCase):
    def test_copies_that_overlap(self):
        # "ab" as literal, then 6 bytes from 2 back
        self.assertEqual(dump.unsnappy(bytes([8, 1 << 2]) + b"ab" + bytes([(6 - 1) << 2 | 2, 2, 0])), b"abababab")

    def test_only_the_newest_snapshot_counts_and_empty_slots_do_not(self):
        disc = '{DataVersion:4671,Slot:4,components:{"minecraft:custom_name":"a, [b} \\" c"},count:1,id:"minecraft:stick"}'
        copy = "\n".join(["COPY public.x FROM stdin;", row("p", "2026-01-01", ['{Slot:0,id:"minecraft:dirt"}']),
                          row("p", "2026-01-02", [disc, "{Slot:5}"]), "\\."])
        self.assertEqual([dump.items(s) for s in dump.latest_from_copy(copy)], [[disc]])
        self.assertEqual(dump._version(disc), 4671)


if __name__ == "__main__":
    unittest.main()
