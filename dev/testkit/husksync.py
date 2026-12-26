"""A HuskSync database next to Agora's, and the import from it."""
import json
import re
import subprocess
import time
import uuid

import fim
import net
import sync

CONFIG = """database:
  type: POSTGRES
  credentials:
    host: postgres
    port: 5432
    database: husksync
    username: agora
    password: agora
    parameters: ?useSSL=false
"""
SCHEMA = """
create table husksync_users (uuid uuid primary key, username varchar(16) not null);
create table husksync_user_data (version_uuid uuid not null unique, player_uuid uuid not null references husksync_users,
  timestamp timestamp not null, save_cause varchar(32) not null, pinned boolean not null default false, data bytea not null,
  primary key (version_uuid, player_uuid));
"""


def psql(script: str, database: str = "husksync") -> str:
    """Any length, stops at the first error."""
    cmd = [*net.COMPOSE, "exec", "-T", "postgres", "psql", "-U", "agora", "-d", database, "-qAt", "-v", "ON_ERROR_STOP=1"]
    result = subprocess.run(cmd, input=script, capture_output=True, text=True, timeout=120)
    if result.returncode:
        raise net.NetError("psql: " + result.stderr[-500:])
    return result.stdout.strip()


def create() -> None:
    """An empty database, as HuskSync would have set it up."""
    psql("drop database if exists husksync;", "agora")
    psql("create database husksync;", "agora")
    psql(SCHEMA)


def configure(*servers: str) -> None:
    for server in servers:
        subprocess.run([*net.COMPOSE, "exec", "-T", "-u", "minecraft", server, "sh", "-c",
                        "mkdir -p plugins/HuskSync; cat > plugins/HuskSync/config.yml"], input=CONFIG, text=True, check=True)


def remove() -> None:
    """HuskSync was never here."""
    for server in net.SERVERS:
        net.compose("exec", "-T", server, "rm", "-rf", "plugins/HuskSync")
    psql("drop database if exists husksync;", "agora")


def snappy(data: bytes) -> bytes:
    """Only literals, that is valid too."""
    out, rest = bytearray(), len(data)
    while rest >= 0x80:
        out.append(rest & 0x7F | 0x80)
        rest >>= 7
    out.append(rest)
    for at in range(0, len(data), 60):
        part = data[at:at + 60]
        out.append(len(part) - 1 << 2)
        out += part
    return bytes(out)


def state(inventory: list[str], ender_chest: list[str], held: int = 0, version: str = "1.21.11", **values: str) -> bytes:
    """As HuskSync 4 stores it. The items are SNBT with Slot and DataVersion."""
    def items(entries: list[str], size: int) -> str:
        return f"{{items:[{','.join(entries)}],size:{size}}}" if entries else f"{{size:{size}}}"
    data = {"husksync:inventory": f"{{held_item_slot:{held},items:{items(inventory, 41)}}}",
            "husksync:ender_chest": items(ender_chest, 27), **{f"husksync:{k}": v for k, v in values.items()}}
    return snappy(json.dumps({"id": str(uuid.uuid4()), "pinned": False, "save_cause": "DISCONNECT", "server_name": "citybuild",
                              "minecraft_version": version, "platform_type": "bukkit", "format_version": 5, "data": data}).encode())


def insert(client: fim.Client, data: bytes, minutes_ago: int = 0) -> None:
    psql(f"insert into husksync_users values ('{client.uuid}', '{client.name}') on conflict do nothing;"
         f"insert into husksync_user_data values ('{uuid.uuid4()}', '{client.uuid}', now() - interval '{minutes_ago} minutes',"
         f" 'DISCONNECT', false, '\\x{data.hex()}');")


def fingerprint() -> str:
    return psql("select md5(string_agg(d::text, '' order by version_uuid)) from husksync_user_data d;")


def leave(client: fim.Client) -> None:
    """Off the network, and saved."""
    try:
        for server in net.SERVERS:
            net.rcon(server, "whitelist on")  # otherwise Velocity sends whoever is kicked to the other server
        end = time.time() + 20
        while (server := sync.where(client)) or net.sql(
                f"select 1 from pantheon_player where player = '{client.uuid}' and namespace = 'pansync' and data ? 'holder'"):
            if time.time() > end:
                raise net.NetError(f"{client.name} did not leave")
            if server:
                net.rcon(server, f"kick {client.name}")
    finally:
        for server in net.SERVERS:
            net.rcon(server, "whitelist off")


def forget(client: fim.Client) -> None:
    """As if panSync had never seen the player."""
    leave(client)
    net.sql(f"delete from pantheon_player where namespace like 'pansync%' and namespace not like 'pansync_probe%' and player = '{client.uuid}'")


def unsettle() -> None:
    net.sql("delete from pantheon_doc where data ? 'import'")


def settled() -> bool:
    return bool(net.sql("select 1 from pantheon_doc where data ? 'import'"))


def do(server: str, action: str, seconds: float = 60) -> list[str]:
    """/pansync import check or run. Returns what the console says about it."""
    with net.LogStream(server) as stream:
        net.rcon(server, f"pansync import {action}")
        if not stream.wait(lambda l: "Einzelheiten:" in l or "abgebrochen" in l, seconds):
            raise net.NetError(f"import {action} gave no result:\n" + "\n".join(stream.lines[-20:]))
        stream.wait(lambda l: "Der Import ist" in l, 3 if action == "run" else 0)
        return [re.sub(r"^.*?\]: (\[panSync\] )?", "", l) for l in stream.lines if "[panSync]" in l or "Caused by" in l]


def report(server: str, action: str) -> str:
    return net.compose("exec", "-T", server, "cat", f"plugins/panSync/import-{action}.txt")
