import json
import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parents[1]))
import handoff


def ev(node, event, t, **more):
    return "2026-01-01T00:00:00Z [INFO]: [Probe] HANDOFF " + json.dumps(
        {"node": node, "player": "p", "event": event, "t": t, **more})


class HandoffTest(unittest.TestCase):
    def test_measures_one_switch(self):
        s = handoff.switches([
            ev("farmwelt", "prelogin_start", 1000), ev("farmwelt", "prelogin_end", 1012),
            ev("farmwelt", "join", 1100), ev("citybuild", "quit", 1130),
            ev("citybuild", "saved", 1134), ev("farmwelt", "claimed", 1137)])
        self.assertEqual((s[0].prelogin_ms, s[0].join_to_quit_ms, s[0].join_to_claim_ms), (12, 30, 37))

    def test_quit_before_join_is_negative(self):
        s = handoff.switches([ev("citybuild", "quit", 1000), ev("farmwelt", "join", 1050),
                              ev("farmwelt", "claimed", 1055)])
        self.assertEqual(s[0].join_to_quit_ms, -50)

    def test_disconnect_during_switch_is_aborted(self):
        s = handoff.switches([ev("farmwelt", "join", 1000), ev("farmwelt", "aborted", 1200)])
        self.assertTrue(s[0].aborted)

    def test_first_login_has_no_quit(self):
        s = handoff.switches([ev("citybuild", "join", 1000), ev("citybuild", "claimed", 1005)])
        self.assertIsNone(s[0].join_to_quit_ms)

    def test_stale_read_after_claim(self):
        s = handoff.switches([ev("farmwelt", "join", 1000), ev("farmwelt", "claimed", 1005),
                              ev("farmwelt", "fresh", 1009, live="3", stored="4")])
        self.assertTrue(s[0].stale)


if __name__ == "__main__":
    unittest.main()
