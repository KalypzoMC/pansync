"""Controls one of the two test clients. Never talks to the user's own client on port 1102."""
import hashlib
import json
import os
import pathlib
import re
import signal
import subprocess
import threading
import time
import urllib.request
import uuid

USERS_PORT = 1102
TEST_NET = ("127.0.0.1:25565", "localhost:25565")
CLIENT_DIR = pathlib.Path(__file__).resolve().parents[1] / "client"


class NotOnTestNet(Exception):
    pass


class ToolError(Exception):
    pass


class Client:
    def __init__(self, name: str, port: int, token: str):
        if port == USERS_PORT:
            raise ValueError("port 1102 belongs to the user's own client")
        self.name, self.port, self.token = name, port, token
        digest = bytearray(hashlib.md5(f"OfflinePlayer:{name}".encode()).digest())
        digest[6], digest[8] = digest[6] & 0x0F | 0x30, digest[8] & 0x3F | 0x80
        self.uuid = str(uuid.UUID(bytes=bytes(digest)))  # what a server in offline mode gives this name

    def _call(self, tool: str, arguments: dict) -> list[dict]:
        body = {"jsonrpc": "2.0", "id": 1, "method": "tools/call", "params": {"name": tool, "arguments": arguments}}
        request = urllib.request.Request(f"http://127.0.0.1:{self.port}/mcp", json.dumps(body).encode(), {
            "Authorization": f"Bearer {self.token}", "Content-Type": "application/json"})
        with urllib.request.urlopen(request, timeout=65) as response:
            answer = json.load(response)
        if "error" in answer:
            raise ToolError(answer["error"]["message"])
        result = answer["result"]
        if result.get("isError"):
            raise ToolError(result["content"][0]["text"])
        return result["content"]

    def status(self) -> dict[str, str]:
        text = self._call("status", {})[0]["text"]
        return dict(line.split(": ", 1) for line in text.splitlines() if ": " in line)

    def _guard(self) -> None:
        status = self.status()
        if status.get("server") not in TEST_NET or status.get("player") != self.name:
            raise NotOnTestNet(f"{self.name}: server {status.get('server')!r}, player {status.get('player')!r}")

    def look(self, *sections: str) -> str:
        self._guard()
        return self._call("look", {"sections": list(sections)} if sections else {})[0]["text"]

    def look_path(self, path: str):
        self._guard()
        return json.loads(self._call("look", {"path": path})[0]["text"])

    def act(self, *steps: dict) -> str:
        self._guard()
        return self._call("act", {"steps": list(steps)})[0]["text"]

    def _call_soon(self, do: str, **step) -> None:
        """Sends one step without waiting for what follows it. The caller has checked the server."""
        def run():
            try:
                self._call("act", {"steps": [{"do": do, **step}]})
            except (OSError, ToolError):
                pass  # the client is about to go away
        threading.Thread(target=run, daemon=True).start()

    def screenshot(self) -> pathlib.Path:
        self._guard()
        return pathlib.Path(re.search(r"Full size: (.*)", self._call("screenshot", {})[0]["text"]).group(1))

    def switch(self, server: str) -> None:
        self.act({"do": "command", "command": f"server {server}"})

    @property
    def _dir(self) -> str:
        return self.name[-1].lower()

    def start(self, wait: float = 120) -> None:
        """Starts the game and waits until the player is in the world."""
        subprocess.run([CLIENT_DIR / "start.sh", self._dir], check=True, capture_output=True, timeout=300)
        if wait:
            self.wait_in_world(wait)

    def stop(self) -> None:
        subprocess.run([CLIENT_DIR / "stop.sh", self._dir], check=True, capture_output=True, timeout=30)

    def pid(self) -> int:
        return int((CLIENT_DIR / "run" / self._dir / "client.pid").read_text())

    def crash(self) -> None:
        """The connection breaks off without a goodbye."""
        pid = self.pid()
        os.kill(pid, signal.SIGKILL)
        end = time.time() + 10
        try:
            while time.time() < end:  # start.sh takes even a zombie for a running client
                os.kill(pid, 0)
                time.sleep(0.02)
        except ProcessLookupError:
            pass

    def answering(self, seconds: float) -> None:
        """Waits until a client that was just started can be asked."""
        end = time.time() + seconds
        while True:
            try:
                self.status()
                return
            except OSError:
                if time.time() > end:
                    raise
                time.sleep(0.5)

    def in_world(self) -> bool:
        return self.status().get("server") in TEST_NET

    def reconnect(self, seconds: float = 40) -> None:
        """From the disconnect screen or the menu back onto the test network."""
        end = time.time() + seconds
        while not self.in_world():
            if time.time() > end:
                raise NotOnTestNet(f"{self.name} could not reconnect: {self.status()}")
            screen = self.status().get("screen", "")
            for name, button in (("DisconnectedScreen", "Back to Server List"), ("TitleScreen", "Multiplayer"),
                                 ("JoinMultiplayerScreen", "Direct Connection"), ("DirectJoinServerScreen", "Join Server")):
                if screen.startswith(name):
                    try:
                        self._call("act", {"steps": [{"do": "click_widget", "text": button}]})
                    except ToolError:
                        pass  # the screen changed meanwhile, or the connection just ended
            time.sleep(0.2)
        self.wait_in_world(max(1.0, end - time.time()))

    def wait_in_world(self, seconds: float) -> None:
        end = time.time() + seconds
        last = "no answer"
        while time.time() < end:
            try:
                last = self.status()
                if last.get("server") in TEST_NET and last.get("player") == self.name and last.get("screen") == "none":
                    return
                if str(last.get("screen")).startswith("DeathScreen"):
                    self.act({"do": "click_widget", "text": "Respawn"})
            except (OSError, ToolError) as e:
                last = e
            time.sleep(0.5)
        raise NotOnTestNet(f"{self.name} is not in the world after {seconds:.0f} s: {last}")


A = Client("PanTestA", 1121, "pansync-a")
B = Client("PanTestB", 1122, "pansync-b")
