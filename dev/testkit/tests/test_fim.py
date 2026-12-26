import http.server
import json
import pathlib
import sys
import threading
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parents[1]))
import fim


class FakeFim:
    def __init__(self, status, act_error=None):
        self.seen = []
        fake = self

        class Handler(http.server.BaseHTTPRequestHandler):
            def do_POST(self):
                body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
                tool = body["params"]["name"]
                fake.seen.append(tool)
                error = act_error if tool == "act" else None
                result = {"content": [{"type": "text", "text": error or status}]}
                if error:
                    result["isError"] = True
                data = json.dumps({"jsonrpc": "2.0", "id": body["id"], "result": result}).encode()
                self.send_response(200)
                self.send_header("Content-Length", str(len(data)))
                self.end_headers()
                self.wfile.write(data)

            def log_message(self, *args):
                pass

        self.http = http.server.HTTPServer(("127.0.0.1", 0), Handler)
        threading.Thread(target=self.http.serve_forever, daemon=True).start()

    def client(self, name):
        return fim.Client(name, self.http.server_port, "t")

    def calls(self, tool):
        return self.seen.count(tool)

    def close(self):
        self.http.shutdown()
        self.http.server_close()


class FimTest(unittest.TestCase):
    def fake(self, *args, **kwargs):
        fake = FakeFim(*args, **kwargs)
        self.addCleanup(fake.close)
        return fake

    def test_refuses_port_of_the_users_client(self):
        with self.assertRaises(ValueError):
            fim.Client("X", 1102, "t")

    def test_act_is_not_sent_when_on_another_server(self):
        fake = self.fake(status="server: goonmc.de\nplayer: PanTestA\n")
        with self.assertRaises(fim.NotOnTestNet):
            fake.client("PanTestA").act({"do": "chat", "message": "hi"})
        self.assertEqual(fake.calls("act"), 0)

    def test_act_is_not_sent_for_another_player(self):
        fake = self.fake(status="server: 127.0.0.1:25565\nplayer: Offensichtlicher\n")
        with self.assertRaises(fim.NotOnTestNet):
            fake.client("PanTestA").act({"do": "chat", "message": "hi"})
        self.assertEqual(fake.calls("act"), 0)

    def test_tool_error_is_raised(self):
        fake = self.fake(status="server: 127.0.0.1:25565\nplayer: PanTestA\n", act_error="slot is empty")
        with self.assertRaisesRegex(fim.ToolError, "slot is empty"):
            fake.client("PanTestA").act({"do": "hotbar", "slot": 0})


if __name__ == "__main__":
    unittest.main()
