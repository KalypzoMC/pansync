import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parents[1]))
import net


class NetTest(unittest.TestCase):
    def test_unhealthy_service_is_named(self):
        ps = [{"Service": s, "Health": "healthy"} for s in net.SERVICES if s != "agora"]
        ps.append({"Service": "agora", "Health": "unhealthy"})
        self.assertEqual(net.not_ready(ps), ["agora"])

    def test_missing_service_counts_as_not_ready(self):
        self.assertIn("citybuild", net.not_ready([]))

    def test_stopped_container_is_named(self):
        ps = [{"Service": "agora", "State": "running"}, {"Service": "farmwelt", "State": "exited"}]
        self.assertEqual(net.exited(ps), ["farmwelt"])


if __name__ == "__main__":
    unittest.main()
