"""The local test network: start, stop, logs, console and database."""
import concurrent.futures
import json
import os
import pathlib
import subprocess
import threading
import time

DEV = pathlib.Path(__file__).resolve().parents[1]
# With real player data nothing may reach the disk: another project, whose volumes only exist in memory
IN_MEMORY = os.environ.get("PANSYNC_IN_MEMORY") == "1"
PROJECT = "pansync-memory" if IN_MEMORY else "pansync-dev"
COMPOSE = ["docker", "compose", "-p", PROJECT, "-f", str(DEV / "docker-compose.yml"),
           *(["-f", str(DEV / "docker-compose.memory.yml")] if IN_MEMORY else [])]
SERVICES = ["postgres", "agora", "proxy", "citybuild", "farmwelt"]
SERVERS = ["citybuild", "farmwelt"]
START_SECONDS = 180


class NetError(Exception):
    pass


def compose(*args: str, check: bool = True, timeout: float = 300) -> str:
    cmd = [*COMPOSE, *args]
    result = subprocess.run(cmd, capture_output=True, text=True, timeout=timeout)
    if check and result.returncode != 0:
        raise NetError(f"docker compose {' '.join(args)}: {result.stderr.strip()[-2000:]}")
    return result.stdout


def _ps() -> list[dict]:
    return [json.loads(line) for line in compose("ps", "-a", "--format", "json").splitlines() if line.strip()]


def not_ready(ps: list[dict]) -> list[str]:
    healthy = {c["Service"] for c in ps if c.get("Health") == "healthy"}
    return [s for s in SERVICES if s not in healthy]


def exited(ps: list[dict]) -> list[str]:
    return [c["Service"] for c in ps if c.get("State") in ("exited", "dead")]


def _wait(services: list[str], seconds: float) -> None:
    end = time.time() + seconds
    while True:
        ps = _ps()
        missing = [s for s in not_ready(ps) if s in services]
        if not missing:
            return
        dead = [s for s in exited(ps) if s in services]
        if dead or time.time() > end:
            why = "stopped" if dead else f"not ready after {seconds:.0f} s"
            culprits = dead or missing
            tail = compose("logs", "--tail", "50", culprits[0], check=False)
            raise NetError(f"{why}: {', '.join(culprits)}\n{tail}")
        time.sleep(1)


GAMERULES = {  # nothing but the scenario itself may change a player
    "keep_inventory": "true", "spawn_mobs": "false", "spawn_monsters": "false", "advance_time": "false",
    "natural_health_regeneration": "false", "respawn_radius": "0",
}


def prepare(server: str) -> None:
    """After an empty start: game rules and CraftEngine's pack, which it only builds on request."""
    for rule, value in GAMERULES.items():
        rcon(server, f"gamerule {rule} {value}")
    if server == "farmwelt":  # the one CraftEngine item only citybuild knows
        compose("exec", "-T", server, "rm", "plugins/CraftEngine/resources/default_assets/configuration/items/cap.yml")
    since = time.time()
    rcon(server, "ce reload all")
    end = since + 30
    while not any("Successfully uploaded resource pack" in line for line in logs(server, since)):
        if time.time() > end:
            raise NetError(f"{server}: CraftEngine did not build its resource pack")
        time.sleep(0.5)


def wipe() -> None:
    """Empties database, worlds and plugin data. Downloaded libraries stay, they never change a measurement."""
    compose("kill", check=False)
    compose("down", "--remove-orphans")
    keep = " ".join(f"! -name {name}" for name in ("libraries", "versions", "cache"))
    script = f"rm -rf /pg/* /pg/.[!.]*; for d in /c /f; do find $d -mindepth 1 -maxdepth 1 {keep} -exec rm -rf {{}} +; done"
    mounts = [arg for name, at in (("postgres-data", "/pg"), ("citybuild-data", "/c"), ("farmwelt-data", "/f"))
              for arg in ("-v", f"{PROJECT}_{name}:{at}")]
    subprocess.run(["docker", "run", "--rm", "--entrypoint", "sh", *mounts, "postgres:17-alpine", "-c", script],
                   check=True, capture_output=True, timeout=120)


def up(clean: bool = True) -> None:
    if clean:
        wipe()
    # A dependency that never gets healthy fails here already; _wait then names it with its log.
    compose("up", "-d", check=False, timeout=1200)
    _wait(SERVICES, START_SECONDS)
    if clean:
        with concurrent.futures.ThreadPoolExecutor() as pool:
            list(pool.map(prepare, SERVERS))
        settle()


def settle() -> None:
    """Nobody can join before it is decided what happens to the data of HuskSync. Here there is none."""
    rcon("citybuild", "pansync import skip confirm")


def down() -> None:
    compose("down")


def logs(service: str, since: float) -> list[str]:
    stamp = time.strftime("%Y-%m-%dT%H:%M:%S", time.gmtime(since)) + f".{int(since % 1 * 1e9):09d}Z"
    return compose("logs", "--timestamps", "--no-log-prefix", "--no-color", "--since", stamp, service).splitlines()


class LogStream:
    """Collects the log lines of some services while a scenario runs."""

    def __init__(self, *services: str):
        cmd = [*COMPOSE, "logs", "-f", "--tail", "0", "--no-color", *services]
        self.lines: list[str] = []
        self._new = threading.Condition()
        self._process = subprocess.Popen(cmd, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True)
        threading.Thread(target=self._read, daemon=True).start()
        time.sleep(0.7)  # until docker follows; a line before that would be missed

    def _read(self) -> None:
        for line in self._process.stdout:
            with self._new:
                self.lines.append(line.rstrip())
                self._new.notify_all()

    def mark(self) -> int:
        return len(self.lines)

    def wait(self, matches, seconds: float, start: int = 0) -> str | None:
        """The first line from start on that matches, or None after the given time."""
        end = time.time() + seconds
        with self._new:
            while True:
                for line in self.lines[start:]:
                    if matches(line):
                        return line
                start = len(self.lines)
                if not self._new.wait(max(0.0, end - time.time())) and time.time() >= end:
                    return None

    def __enter__(self) -> "LogStream":
        return self

    def __exit__(self, *_) -> None:
        self._process.terminate()
        self._process.wait()


def rcon(service: str, command: str) -> str:
    return compose("exec", "-T", service, "rcon-cli", command, timeout=30).replace("\x1b[0m", "").strip()


def sql(query: str) -> str:
    return compose("exec", "-T", "postgres", "psql", "-U", "agora", "-d", "agora", "-At", "-c", query).strip()


def kill(service: str) -> None:
    compose("kill", service)


def stop(service: str) -> None:
    compose("stop", service)


def start(service: str, wait: bool = True) -> None:
    compose("start", service)
    if wait:
        _wait([service], START_SECONDS)


def heal() -> None:
    """Whatever the last scenario left stopped or frozen runs again."""
    states = {c["Service"]: c["State"] for c in _ps()}
    for service in SERVICES:
        if states.get(service) == "paused":
            unpause(service)
        elif states.get(service) != "running":
            start(service)
    settle()


def restart(*services: str) -> None:
    """Orderly, all at the same time. The servers load new plugin jars this way."""
    with concurrent.futures.ThreadPoolExecutor() as pool:
        list(pool.map(lambda service: (stop(service), start(service)), services))


def pause(service: str) -> None:
    compose("pause", service)


def unpause(service: str) -> None:
    compose("unpause", service)
