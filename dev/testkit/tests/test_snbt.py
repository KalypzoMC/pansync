import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parents[1]))
import snbt


class SnbtTest(unittest.TestCase):
    def test_reads_all_kinds(self):
        self.assertEqual(snbt.parse('{a:1b,"b:c":[I;1,-2],d:[{x:0.5f},"q\\"\\\\"],e:1.5E3d,f:\'"\',g:abc,h:[],i:-7L, +:[1, 2]}'),
                         {"a": 1, "b:c": [1, -2], "d": [{"x": 0.5}, 'q"\\'], "e": 1500.0, "f": '"', "g": "abc", "h": [], "i": -7, "+": [1, 2]})

    def test_control_characters_and_markers(self):
        self.assertEqual(snbt.parse(r'{a:"1\n2\\n\x1b"}'), {"a": "1\n2\\n\x1b"})
        self.assertRaises(ValueError, snbt.parse, r'{a:"\q"}')
        self.assertEqual(snbt.missing({"components": {"g": {}, "b": 1}}, {"components": {"b": 1}}), [".components.g"])
        self.assertEqual(snbt.missing({"components": {}}, {}), [])

    def test_only_what_minecraft_rebuilds_is_not_missing(self):
        old = {"id": "minecraft:filled_map", "count": 1, "components": {"minecraft:map_color": 3, "minecraft:map_id": 7}}
        self.assertEqual(snbt.missing(old, {"id": "minecraft:swamp_hut_map", "components": {"minecraft:map_id": 7}}), [])
        self.assertEqual(snbt.missing(old, {"id": "minecraft:swamp_hut_map"}), [".components"])
        self.assertEqual(snbt.missing({"id": "a", "count": 2}, {"id": "a"}), [".count"])
        self.assertEqual(snbt.missing({"l": [1, 2]}, {"l": [1, 3]}), [".l[]"])
        self.assertEqual(snbt.missing({"l": ["x", {"y": 1}]}, {"l": [{"": "x"}, {"y": 1}]}), [])


if __name__ == "__main__":
    unittest.main()
