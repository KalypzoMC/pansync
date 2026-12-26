# Testnetz

Zwei Leaf-Server (`citybuild`, `farmwelt`) hinter Velocity, dazu Agora, Postgres und zwei echte Minecraft-Clients (`PanTestA`, `PanTestB`). Alles nur an `127.0.0.1`, mit öffentlichen Testwerten.

| Befehl | Wirkung |
|---|---|
| `dev/check.sh` | Netz und Clients starten, kurzer Wechsel. So beginnt jede Session. |
| `dev/client/start.sh a`, `stop.sh a` | Einen Client starten oder beenden |
| `python3 dev/testkit/scenarios/<name>.py` | Ein Szenario, Bericht nach `docs/testlaeufe/` |
| `docker compose -p pansync-dev -f dev/docker-compose.yml down` | Netz beenden |

- `net.up()` leert Datenbank, Welten und Plugin-Daten. Heruntergeladene Bibliotheken bleiben.
- Die Clients laufen auf Hyprland auf dem eigenen Workspace `pansync` und dürfen verdeckt bleiben.
- Port 1102 gehört dem Client des Nutzers, das Testkit lehnt ihn ab.
- Der Song `totorix:music.pudding` ist nur auf `citybuild` registriert.
- `dev/private/` ist nicht im Git. Nur dort dürfen echte Spielerdaten liegen.
