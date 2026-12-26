"""The local test network: start, stop, logs, console and database."""
import json
import pathlib
import subprocess
import time

DEV = pathlib.Path(__file__).resolve().parents[1]
SERVICES = ["postgres", "agora", "proxy", "citybuild", "farmwelt"]
SERVERS = ["citybuild", "farmwelt"]
START_SECONDS = 180


class NetError(Exception):
    pass


def compose(*args: str, check: bool = True, timeout: float = 300) -> str:
    cmd = ["docker", "compose", "-p", "pansync-dev", "-f", str(DEV / "docker-compose.yml"), *args]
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


def wipe() -> None:
    """Empties database, worlds and plugin data. Downloaded libraries stay, they never change a measurement."""
    compose("kill", check=False)
    compose("down", "--remove-orphans")
    keep = " ".join(f"! -name {name}" for name in ("libraries", "versions", "cache"))
    script = f"rm -rf /pg/* /pg/.[!.]*; for d in /c /f; do find $d -mindepth 1 -maxdepth 1 {keep} -exec rm -rf {{}} +; done"
    mounts = [arg for name, at in (("postgres-data", "/pg"), ("citybuild-data", "/c"), ("farmwelt-data", "/f"))
              for arg in ("-v", f"pansync-dev_{name}:{at}")]
    subprocess.run(["docker", "run", "--rm", "--entrypoint", "sh", *mounts, "postgres:17-alpine", "-c", script],
                   check=True, capture_output=True, timeout=120)


def up(clean: bool = True) -> None:
    if clean:
        wipe()
    # A dependency that never gets healthy fails here already; _wait then names it with its log.
    compose("up", "-d", check=False, timeout=1200)
    _wait(SERVICES, START_SECONDS)


def down() -> None:
    compose("down")


def logs(service: str, since: float) -> list[str]:
    stamp = time.strftime("%Y-%m-%dT%H:%M:%S", time.gmtime(since)) + f".{int(since % 1 * 1e9):09d}Z"
    return compose("logs", "--timestamps", "--no-log-prefix", "--no-color", "--since", stamp, service).splitlines()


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


def pause(service: str) -> None:
    compose("pause", service)


def unpause(service: str) -> None:
    compose("unpause", service)
