import pathlib
import struct
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parents[1]))
import acceptance
import json
import sync


def run(passed=True, state="now"):
    return {"bestanden": passed, "stand": state}


class Series(unittest.TestCase):
    def rated(self, *runs) -> bool:
        entry = {"passes": True, "laeufe": list(runs)}
        acceptance.rate([entry], "now")
        return entry["passes"]

    def test_three_in_a_row_on_the_code_of_today(self):
        self.assertTrue(self.rated(run(), run(), run()))
        self.assertTrue(self.rated(run(False), run(state="old"), run(), run(), run()))

    def test_everything_else_does_not_count(self):
        self.assertFalse(self.rated())
        self.assertFalse(self.rated(run(), run()))
        self.assertFalse(self.rated(run(), run(False), run(), run()))
        self.assertFalse(self.rated(run(state="old"), run(), run()))
        self.assertFalse(self.rated(run(state="old"), run(state="old"), run(state="old")))

    def test_every_scenario_of_the_file_can_be_played(self):
        ids = {e["id"] for e in json.loads(acceptance.FILE.read_text())}
        self.assertEqual(ids, set(acceptance.SCENARIOS))


class Items(unittest.TestCase):
    def test_reads_numbers_out_of_nested_nbt(self):
        text = lambda s: struct.pack(">H", len(s)) + s.encode()  # noqa: E731
        number = b"\x03" + text("pansync_test") + struct.pack(">i", 42)
        inner = b"\x0a" + text("custom") + number + b"\x00"
        listed = b"\x09" + text("list") + b"\x0a" + struct.pack(">i", 1) + number + b"\x00"
        root = b"\x0a" + text("") + inner + listed + b"\x08" + text("id") + text("minecraft:stone") + b"\x00"
        value = sync._Nbt(root).root()
        self.assertEqual("minecraft:stone", value["id"])
        self.assertEqual([42, 42], sync.numbers(sync._text(value)))

    def test_a_full_box_has_27_different_stacks(self):
        text, numbers = sync.full_box(3)
        self.assertEqual(28, len(set(numbers)))
        self.assertEqual(sorted(numbers), sync.numbers(text))


if __name__ == "__main__":
    unittest.main()
