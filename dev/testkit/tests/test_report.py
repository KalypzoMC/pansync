import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parents[1]))
import report as reports


class ReportTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = pathlib.Path(tmp.name)

    def report(self, name):
        return reports.Report(name, "alles gleich", stage="test", root=self.root)

    def text(self, name):
        return next(self.root.glob(f"*/{name}/bericht.md")).read_text()

    def test_exception_makes_the_report_fail(self):
        with self.assertRaises(RuntimeError):
            with self.report("x") as r:
                r.check("ok", 1, 1)
                raise RuntimeError("boom")
        self.assertIn("Ergebnis: nicht bestanden", self.text("x"))
        self.assertIn("boom", self.text("x"))

    def test_report_without_checks_fails(self):
        with self.report("leer"):
            pass
        self.assertIn("Ergebnis: nicht bestanden", self.text("leer"))

    def test_failed_check_fails(self):
        with self.report("f") as r:
            self.assertFalse(r.check("anders", 1, 2))
        self.assertIn("Ergebnis: nicht bestanden", self.text("f"))
        self.assertFalse(r.passed)

    def test_passing(self):
        with self.report("p") as r:
            r.check("gleich", 1, 1)
        self.assertIn("**Ergebnis: bestanden**", self.text("p"))
        self.assertTrue(r.passed)

    def test_measure_shows_median_p95_and_max(self):
        with self.report("m") as r:
            r.check("ok", 1, 1)
            r.measure("Sperre", [float(i) for i in range(1, 101)])
        self.assertIn("Median 50 ms, p95 95 ms, Maximum 100 ms, 100 Werte", self.text("m"))


if __name__ == "__main__":
    unittest.main()
