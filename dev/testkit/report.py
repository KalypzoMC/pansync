"""Writes one report per scenario to docs/testlaeufe/<date>-<stage>/<name>/bericht.md."""
import datetime
import math
import pathlib
import shutil
import subprocess
import traceback

REPO = pathlib.Path(__file__).resolve().parents[2]


def _percentile(values: list[float], percent: int) -> float:
    ordered = sorted(values)
    return ordered[max(0, math.ceil(len(ordered) * percent / 100) - 1)]


class Report:
    def __init__(self, name: str, expected: str, stage: str = "etappe-1", root: pathlib.Path = REPO / "docs/testlaeufe"):
        self.name, self.expected = name, expected
        self.dir = root / f"{datetime.date.today().isoformat()}-{stage}" / name
        self.lines: list[str] = []
        self.checks: list[bool] = []
        self.passed = False

    def __enter__(self) -> "Report":
        shutil.rmtree(self.dir, ignore_errors=True)
        self.dir.mkdir(parents=True)
        return self

    def step(self, text: str) -> None:
        print(f"  {text}")
        self.lines.append(f"- {text}")

    def check(self, text: str, actual, expected) -> bool:
        ok = actual == expected
        self.checks.append(ok)
        line = f"{'✅' if ok else '❌'} {text}" + ("" if ok else f": erwartet `{expected}`, war `{actual}`")
        print(f"  {line}")
        self.lines.append(f"- {line}")
        return ok

    def measure(self, text: str, values_ms: list[float]) -> None:
        self.step(f"{text}: Median {_percentile(values_ms, 50):.0f} ms, p95 {_percentile(values_ms, 95):.0f} ms, "
                  f"Maximum {max(values_ms):.0f} ms, {len(values_ms)} Werte" if values_ms else f"{text}: keine Werte")

    def attach(self, label: str, text_or_path: str | pathlib.Path) -> None:
        if isinstance(text_or_path, pathlib.Path):
            target = self.dir / f"{len(self.lines):02d}{text_or_path.suffix}"
            shutil.copy(text_or_path, target)
            self.lines.append(f"\n![{label}]({target.name})\n")
        else:
            self.lines.append(f"\n{label}:\n\n```\n{text_or_path.strip()}\n```\n")

    def __exit__(self, kind, error, trace) -> bool:
        if error is not None:
            self.checks.append(False)
            self.attach("Abbruch", "".join(traceback.format_exception(kind, error, trace)))
        self.passed = bool(self.checks) and all(self.checks)
        commit = subprocess.run(["git", "rev-parse", "--short", "HEAD"], cwd=REPO, capture_output=True, text=True)
        jars = ", ".join(sorted(p.name for p in (REPO / "dev/jars").glob("*.jar")))
        result = "bestanden" if self.passed else "nicht bestanden"
        head = [f"# {self.name}", "", f"**Ergebnis: {result}**", "",
                f"- Datum: {datetime.datetime.now():%d.%m.%Y %H:%M:%S}", f"- Commit: {commit.stdout.strip()}",
                f"- Versionen: {jars}", f"- Erwartet: {self.expected}", "", "## Ablauf", ""]
        (self.dir / "bericht.md").write_text("\n".join(head + self.lines) + "\n")
        print(f"{self.name}: Ergebnis: {result}")
        return False
