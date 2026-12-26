"""Reads the HANDOFF lines of the probe plugin."""
import dataclasses
import json


@dataclasses.dataclass
class Switch:
    player: str
    node: str
    joined: int
    prelogin_ms: int | None = None
    join_to_quit_ms: int | None = None
    join_to_claim_ms: int | None = None
    aborted: bool = False
    stale: bool | None = None


def events(lines: list[str]) -> list[dict]:
    found = [json.loads(line.split("HANDOFF ", 1)[1]) for line in lines if "HANDOFF " in line]
    return sorted(found, key=lambda e: e["t"])


def switches(lines: list[str]) -> list[Switch]:
    all_events = events(lines)
    out = []
    for i, join in enumerate(all_events):
        if join["event"] != "join":
            continue
        s = Switch(join["player"], join["node"], join["t"])
        mine = [e for e in all_events if e["player"] == s.player]
        at = mine.index(join)
        before = [e for e in mine[:at] if e["node"] == s.node]
        next_join = next((k for k in range(at + 1, len(mine)) if mine[k]["event"] == "join"), len(mine))
        after = [e for e in mine[at + 1:next_join] if e["node"] == s.node]

        def last(name):
            return next((e["t"] for e in reversed(before) if e["event"] == name), None)

        start, end = last("prelogin_start"), last("prelogin_end")
        if start is not None and end is not None and end >= start:
            s.prelogin_ms = end - start
        # The other server's quit belongs to this join if nothing else of this player happened there in between
        previous = max((k for k in range(at) if mine[k]["event"] == "join"), default=-1)
        quits = [e["t"] for e in mine[previous + 1:next_join] if e["event"] == "quit" and e["node"] != s.node]
        if quits:
            s.join_to_quit_ms = quits[0] - s.joined
        for e in after:
            if e["event"] == "claimed":
                s.join_to_claim_ms = e["t"] - s.joined
            elif e["event"] == "aborted":
                s.aborted = True
            elif e["event"] == "fresh":
                s.stale = e["live"] != e["stored"]
        out.append(s)
    return out
