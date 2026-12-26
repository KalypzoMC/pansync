# Etappe 1: Testnetz und Messungen – Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ein lokales Netz mit zwei echten Servern und zwei ferngesteuerten Clients, das die offenen technischen Fragen des Designs mit Messwerten beantwortet, bevor panSync gebaut wird.

**Architecture:** Docker Compose startet Postgres, Agora, Velocity und zwei Leaf-Server. Ein Python-Testkit (nur Standardbibliothek) steuert die Clients über den HTTP-Endpunkt von FIM-Fabric und die Server über Docker und RCON, und schreibt Berichte. Ein Wegwerf-Plugin `probe` misst Übergabe und Item-Verhalten auf den echten Servern.

**Tech Stack:** Java 25, Gradle 9.9.4, Leaf 26.3 (Build 44), Velocity 4.3.1, Pantheon 0.7.0, Agora 0.3.2, Postgres 17, Fabric Loom 1.20.2, FIM-Fabric 0.8.0+mc26.3, Python 3.14.

**Spec:** `docs/superpowers/specs/2026-12-26-pansync-design.md` (Abschnitte 5, 7, 11, 12, 13)

## Global Constraints

- **Der FIM-Client des Nutzers ist tabu:** Port 1102 wird nie angesprochen, `mcp__fim__*` nie aufgerufen, `~/.claude.json` und `config/fim-claude.json` des Nutzers nie geändert.
- Testclients: `PanTestA` auf Port 1121, `PanTestB` auf Port 1122, Offline-Modus, nur gegen `127.0.0.1:25565`.
- Alle Ports nur an `127.0.0.1` binden.
- Echte Spielerdaten bleiben in `dev/private/` (gitignored). Ausgaben und Berichte enthalten nur Summen, nie Namen, UUIDs oder Item-Texte aus dem Dump.
- In den Repos `pantheon`, `agora`, `FIM-Fabric`, `HuskSync` und `player-dashboard` wird nichts geändert und nichts gebaut.
- `probe` ist Wegwerf-Code. Er wird nicht in panSync übernommen.
- Berichte auf Deutsch unter `docs/testlaeufe/<JJJJ-MM-TT>-etappe-1/`.
- Ein nicht gelaufenes Szenario gilt als nicht bestanden.
- Commits auf Englisch nach Conventional Commits, mit der Co-Authored-By-Zeile der Session. Kein Push, kein Remote.

## Review Focus

1. Ein Testclient landet auf einem anderen Server als dem Testnetz: Das Testkit bricht ab, bevor es etwas tut (Task 2).
2. Paper liest ein Item „erfolgreich“, lässt aber einen Teil weg: Das zählt als Verlust, nicht als Erfolg (Task 4).
3. Der Spieler trennt während des Wechsels die Verbindung: Die Messung hängt nicht, sondern meldet den Wechsel als abgebrochen (Task 5).
4. Ein Server oder Agora startet nicht: `net.up()` scheitert nach 180 Sekunden mit dem Log des schuldigen Containers (Task 1).
5. Reste eines früheren Laufs verfälschen die Messung: Jeder Messlauf beginnt mit leeren Volumes (Task 1).

## Dateien

- `.gitignore`: `dev/jars/`, `dev/private/`, `dev/client/run/`, `build/`, `.gradle*/`, `__pycache__/`
- `dev/docker-compose.yml`, `dev/agora/tokens.txt`, `dev/velocity/`, `dev/paper/config/`: das Netz
- `dev/fetch-jars.sh`: lädt die festen Versionen nach `dev/jars/`
- `dev/client/`: kleines Loom-Projekt, startet die zwei Clients
- `dev/probe/`: Wegwerf-Plugin
- `dev/testkit/net.py`: Netz starten, stoppen, Logs, RCON, SQL
- `dev/testkit/fim.py`: einen Testclient steuern
- `dev/testkit/report.py`: Bericht schreiben
- `dev/testkit/scenarios/`: die Szenarien
- `dev/testkit/tests/`: Tests des Testkits (`unittest`)
- `dev/README.md`: starten, bedienen, aufräumen

---

### Task 1: Netz mit zwei Servern

**Files:**
- Create: `.gitignore`, `dev/fetch-jars.sh`, `dev/docker-compose.yml`, `dev/agora/tokens.txt`, `dev/velocity/velocity.toml`, `dev/velocity/forwarding.secret`, `dev/paper/config/paper-global.yml`, `dev/testkit/net.py`, `dev/README.md`
- Test: `dev/testkit/tests/test_net.py`

**Interfaces:**
- Produces (`net.py`): `up(clean: bool = True) -> None`, `down() -> None`, `logs(service: str, since: float) -> list[str]`, `rcon(service: str, command: str) -> str`, `sql(query: str) -> str`, `kill(service: str)`, `stop(service: str)`, `start(service: str)`, `pause(service: str)`, `unpause(service: str)`, `class NetError(Exception)`. Dienste: `postgres`, `agora`, `proxy`, `citybuild`, `farmwelt`.

- [ ] **Step 1: Repo anlegen.** `git init` im Projektordner, `.gitignore` wie oben, Design und Plan als erster Commit.
- [ ] **Step 2: `dev/fetch-jars.sh` schreiben.** Bricht bei jedem Fehler ab, überspringt vorhandene Dateien. Quellen:
  - `leaf-26.3-44.jar` aus dem GitHub-Release `ver-26.3` von `Winds-Studio/Leaf`. Live lief laut Fehlerlog Build 39, der ist dort nicht mehr verfügbar. Das kommt in den Bericht.
  - `pantheon-paper-0.7.0.jar` und `pantheon-velocity-0.7.0.jar` per `gh release download v0.7.0 -R KalypzoMC/pantheon`.
  - `FIM-Fabric-0.8.0+mc26.3.jar` als Kopie aus `../../00_einjojo/FIM-Fabric/versions/26.3/build/libs/`.
- [ ] **Step 3: `dev/docker-compose.yml` nach dem Vorbild `../pantheon/dev/docker-compose.yml`.** Abweichungen:
  - Projektname `pansync-dev`, nur ein Proxy, Paper-Dienste `citybuild` und `farmwelt`, gleichlautende `PANTHEON_NODE_ID` und Servernamen in `velocity.toml`.
  - Agora-Image `ghcr.io/kalypzomc/agora@sha256:4a1b24ee75c8dd61132f07a62dccc88a99c513fee6878ff56ac6ba433043e150`. Das ist Version 0.3.2, per Digest festgelegt, weil der Tag `0.3.2` sich am 26.12.2026 nicht abrufen ließ. Pantheon 0.7.0 ist gegen Agora 0.2.0 gebaut. Ob beide zusammenspielen, zeigt Step 8.
  - Server mit `TYPE: CUSTOM` und `CUSTOM_SERVER` auf das gemountete Leaf-Jar, `MEMORY: 2G`, `MODE: survival`, `stop_grace_period: 60s`.
  - Plugins `pantheon-paper-0.7.0.jar` und `dev/probe/build/libs/probe.jar`. Bis Task 4 ist die Zeile für `probe` auskommentiert.
  - `dev/private` read-only nach `/private`.
  - Proxy auf `127.0.0.1:25565`.
  - Tokens `dev-token-<name>`, Forwarding-Secret `pansync-dev-secret`, als reine Testwerte kommentiert.
- [ ] **Step 4: Fehlschlagenden Test schreiben**

```python
class NetTest(unittest.TestCase):
    def test_unhealthy_service_is_named(self):
        ps = [{"Service": "agora", "Health": "unhealthy"}, {"Service": "proxy", "Health": "healthy"}]
        self.assertEqual(net.not_ready(ps), ["agora"])

    def test_missing_service_counts_as_not_ready(self):
        self.assertIn("citybuild", net.not_ready([]))
```

- [ ] **Step 5:** Run: `python3 -m unittest discover -s dev/testkit/tests` Expected: FAIL, `net` fehlt
- [ ] **Step 6: `net.py` implementieren.** `not_ready(ps: list[dict]) -> list[str]` prüft alle fünf Dienste. `up` ruft bei `clean=True` zuerst `docker compose down -v` auf und wartet höchstens 180 Sekunden. Danach `NetError` mit Dienst und den letzten 50 Logzeilen. `logs` nutzt `docker compose logs --timestamps`.
- [ ] **Step 7:** Tests erneut. Expected: PASS
- [ ] **Step 8: Echt starten.** Run: `dev/fetch-jars.sh && python3 -c "import sys; sys.path.insert(0,'dev/testkit'); import net; net.up(); print(net.rcon('citybuild','list')); print(net.rcon('farmwelt','list'))"`
  Expected: beide melden 0 Spieler. In den Logs von Agora stehen drei verbundene Nodes: `proxy`, `citybuild`, `farmwelt`.
- [ ] **Step 9: Commit** `feat(dev): local network with two leaf servers`

---

### Task 2: Zwei ferngesteuerte Clients

**Files:**
- Create: `dev/client/settings.gradle.kts`, `dev/client/build.gradle.kts`, `dev/client/src/main/resources/fabric.mod.json`, `dev/client/start.sh`, `dev/testkit/fim.py`
- Test: `dev/testkit/tests/test_fim.py`

**Interfaces:**
- Produces (`fim.py`): `class Client(name: str, port: int, token: str)` mit `status() -> dict[str, str]`, `look(*sections: str) -> str`, `act(*steps: dict) -> str`, `screenshot() -> pathlib.Path`, `switch(server: str) -> None`. Konstanten `A`, `B`. `class NotOnTestNet(Exception)`, `class ToolError(Exception)`.

- [ ] **Step 1: Loom-Projekt.** Minecraft 26.3, Fabric Loader 0.20.1, Fabric API `0.170.0+26.3`, Gradle-Wrapper 9.9.4. Zwei Client-Runs `clientA` und `clientB` mit Ordnern `run/a` und `run/b` und den Argumenten `--username PanTestA` bzw. `PanTestB` sowie `--quickPlayMultiplayer 127.0.0.1:25565`.
- [ ] **Step 2: `dev/client/start.sh <a|b>`.** Kopiert das FIM-Jar nach `run/<x>/mods`, schreibt `run/<x>/config/fim-claude.json` mit `{"enabled":true,"port":1121,"token":"pansync-a"}` bzw. `1122` und `pansync-b`, setzt in `options.txt` die Lautstärke auf 0 und überspringt den Tutorial- und Barrierefreiheits-Dialog. Startet mit eigenem `--project-cache-dir .gradle-<x>`, damit beide gleichzeitig laufen. Schreibt die PID nach `run/<x>/client.pid`. Beendet wird nur diese PID.
- [ ] **Step 3: Fehlschlagende Tests schreiben.** `FakeFim` ist ein `http.server` im Test, der eine feste `status`-Antwort liefert und Aufrufe zählt.

```python
def test_refuses_port_of_the_users_client(self):
    with self.assertRaises(ValueError):
        fim.Client("X", 1102, "t")

def test_act_is_not_sent_when_on_another_server(self):
    fake = FakeFim(status="server: goonmc.de\nplayer: PanTestA\n")
    with self.assertRaises(fim.NotOnTestNet):
        fake.client("PanTestA").act({"do": "chat", "message": "hi"})
    self.assertEqual(fake.calls("act"), 0)

def test_act_is_not_sent_for_another_player(self):
    fake = FakeFim(status="server: 127.0.0.1:25565\nplayer: Offensichtlicher\n")
    with self.assertRaises(fim.NotOnTestNet):
        fake.client("PanTestA").act({"do": "chat", "message": "hi"})
    self.assertEqual(fake.calls("act"), 0)

def test_tool_error_is_raised(self):
    fake = FakeFim(status="server: 127.0.0.1:25565\nplayer: PanTestA\n", act_error="slot is empty")
    with self.assertRaisesRegex(fim.ToolError, "slot is empty"):
        fake.client("PanTestA").act({"do": "hotbar", "slot": 0})
```

- [ ] **Step 4:** Run: `python3 -m unittest discover -s dev/testkit/tests` Expected: FAIL, `fim` fehlt
- [ ] **Step 5: `fim.py` implementieren.** JSON-RPC `tools/call` per POST an `http://127.0.0.1:<port>/mcp` mit `Authorization: Bearer <token>`, Timeout 65 Sekunden. `act`, `look` und `screenshot` rufen zuerst `status` auf. Erlaubt sind nur `server` gleich `127.0.0.1:25565` oder `localhost:25565` und der eigene Spielername. `switch` schickt den Befehl `server <name>`.
- [ ] **Step 6:** Tests erneut. Expected: PASS
- [ ] **Step 7: Echt prüfen.** Netz und beide Clients starten. `fim.A.status()` und `fim.B.status()` nennen `127.0.0.1:25565`. `fim.A.switch("farmwelt")`, danach nennt `net.rcon("farmwelt", "list")` den Namen `PanTestA`. Ein Screenshot klappt auch, wenn das Fenster auf einem anderen Workspace liegt. Klappt er nicht, kommt in die `dev/README.md`, dass die Fenster sichtbar bleiben müssen.
- [ ] **Step 8: Commit** `feat(dev): two scripted test clients guarded against foreign servers`

---

### Task 3: Berichte

**Files:**
- Create: `dev/testkit/report.py`, `dev/testkit/scenarios/s01_smoke.py`
- Test: `dev/testkit/tests/test_report.py`

**Interfaces:**
- Consumes: `net`, `fim.A`, `fim.B`
- Produces: `class Report(name: str, expected: str)` als Kontextmanager mit `step(text)`, `check(text, actual, expected) -> bool`, `measure(text, values_ms: list[float])`, `attach(label, text_or_path)`. Schreibt `docs/testlaeufe/<Datum>-etappe-1/<name>/bericht.md`.

- [ ] **Step 1: Fehlschlagende Tests schreiben**

```python
def test_exception_makes_the_report_fail(self):
    with self.assertRaises(RuntimeError):
        with report("x") as r:
            r.check("ok", 1, 1)
            raise RuntimeError("boom")
    self.assertIn("Ergebnis: nicht bestanden", self.text("x"))
    self.assertIn("boom", self.text("x"))

def test_report_without_checks_fails(self):
    with report("leer"):
        pass
    self.assertIn("Ergebnis: nicht bestanden", self.text("leer"))

def test_measure_shows_median_p95_and_max(self):
    with report("m") as r:
        r.check("ok", 1, 1)
        r.measure("Sperre", [float(i) for i in range(1, 101)])
    self.assertIn("Median 50 ms, p95 95 ms, Maximum 100 ms, 100 Werte", self.text("m"))
```

- [ ] **Step 2:** Tests laufen lassen. Expected: FAIL
- [ ] **Step 3: `report.py` implementieren.** Der Kopf des Berichts nennt Datum, Git-Commit, die Dateinamen aus `dev/jars/` und das erwartete Ergebnis. Perzentile nach der Nearest-Rank-Methode.
- [ ] **Step 4:** Tests erneut. Expected: PASS
- [ ] **Step 5: `s01_smoke.py`.** Beide Clients joinen. A bekommt per RCON einen Diamanten mit `custom_data={pansync_test:1}` und bewegt ihn per Klick in einen anderen Slot. A wechselt nach `farmwelt` und zurück. Geprüft wird: der neue Slot über `look("inventory")` und über `data get entity PanTestA Inventory`, beide Joins im Serverlog.
- [ ] **Step 6:** Run: `python3 dev/testkit/scenarios/s01_smoke.py` Expected: `Ergebnis: bestanden`, Bericht mit Screenshot liegt im Ordner
- [ ] **Step 7: Commit** `feat(dev): scenario reports and smoke scenario`

---

### Task 4: Wie verhält sich Paper bei unlesbaren Items?

**Files:**
- Create: `settings.gradle.kts`, `gradle/libs.versions.toml`, Gradle-Wrapper 9.9.4, `dev/probe/build.gradle.kts`, `dev/probe/src/main/resources/plugin.yml`, `dev/probe/src/main/java/de/kalypzo/pansync/probe/{ProbePlugin,ItemProbe}.java`, `dev/testkit/dump.py`, `dev/testkit/datapack/`, `dev/testkit/scenarios/s02_items.py`
- Modify: `dev/docker-compose.yml` (Zeile für `probe` aktivieren)
- Test: `dev/probe/src/test/java/de/kalypzo/pansync/probe/ItemProbeTest.java`, `dev/testkit/tests/test_dump.py`

**Interfaces:**
- Produces (Java): `static byte[] ItemProbe.toItemBytes(String snbt) throws IOException` (Text zu gzip-NBT für `ItemStack.deserializeBytes`), `static Set<String> ItemProbe.lost(CompoundBinaryTag before, CompoundBinaryTag after)` (Pfade, die im Original stehen und danach fehlen oder anders sind). Konsolenbefehle `probe item <Datei>` und `probe bulk <Datei>`, Ausgabe je eine Zeile `PROBE {json}`.
- Produces (Python): `dump.latest_items(dump_path, out_path) -> int`, schreibt pro Zeile `{"v": <DataVersion>, "item": "<snbt>"}` ohne Spielerbezug.

- [ ] **Step 1: Fehlschlagende Java-Tests schreiben**

```java
@Test void readsHuskSyncText() throws Exception {
    var tag = ItemProbe.read(ItemProbe.toItemBytes(
        "{DataVersion:4671,Slot:4,components:{\"minecraft:jukebox_playable\":\"totorix:music.pudding\"},count:1,id:\"minecraft:music_disc_13\"}"));
    assertThat(tag.getString("id")).isEqualTo("minecraft:music_disc_13");
    assertThat(tag.getInt("DataVersion")).isEqualTo(4671);
}

@Test void findsLostComponentInsideAContainer() {
    // before: Shulkerkiste mit Platte samt jukebox_playable, after: dieselbe Kiste, Platte ohne jukebox_playable
    assertThat(ItemProbe.lost(before, after))
        .containsExactly("components.minecraft:container[0].item.components.minecraft:jukebox_playable");
}

@Test void slotIsNotALoss() {
    // Slot gehört zu HuskSyncs Liste, nicht zum Item
    assertThat(ItemProbe.lost(withSlot, withoutSlot)).isEmpty();
}
```

- [ ] **Step 2:** Run: `./gradlew :probe:test` Expected: FAIL
- [ ] **Step 3: `ItemProbe` implementieren** mit `adventure-nbt` 5.2.0 (`TagStringIO`, `BinaryTagIO`), im Jar nach `de.kalypzo.pansync.probe.lib` verschoben. `ItemProbe.read(byte[]) -> CompoundBinaryTag` gehört dazu. Paper-API `26.3.build.273-stable`, Pantheon-API `0.7.0`, beide `compileOnly`.
- [ ] **Step 4:** Tests erneut. Expected: PASS
- [ ] **Step 5: `dump.py` mit Test.** Der Test baut eine Zeile im `COPY`-Format mit einem Snappy-komprimierten Snapshot und erwartet genau dessen Items. Leere Slots zählen nicht. Implementierung über `pg_restore -a -t husksync_user_data -f -` und einen kleinen Snappy-Entpacker, nur der neueste Snapshot pro Spieler.
- [ ] **Step 6: Datapack `totorix-song`** mit `data/totorix/jukebox_song/music.pudding.json` (Felder `sound_event`, `description`, `length_in_seconds`, `comparator_output`) und `pack.mcmeta` für Data-Format 121.
- [ ] **Step 7: `s02_items.py`, vier Fälle auf `citybuild`:** Platte einzeln, Platte in einer Shulkerkiste, Platte in einem Bündel, jeweils ohne Song. Danach Datapack einspielen, neu starten, dieselben drei Fälle mit Song. Festgehalten wird pro Fall: `Fehler`, `still verändert` mit Pfaden oder `vollständig`. Der Bericht gilt als bestanden, wenn jeder Fall eines dieser Ergebnisse hat und mit Song alle drei `vollständig` sind.
- [ ] **Step 8: Massenprobe.** `dump.latest_items` aus `player-dashboard/prod_20261214-0043.dump` nach `dev/private/items.jsonl`, dann `probe bulk`. Der Bericht nennt nur Summen: gelesen, Fehler nach Fehlerart, Items mit Verlust nach Komponentenname, getrennt nach DataVersion 4671 und 5023. Bei 4671 sind Unterschiede durch das Versions-Update zu erwarten, sie werden nach Komponente aufgelistet und einzeln eingeordnet.
- [ ] **Step 9: Datenschutz prüfen.** Run: `git status --short --ignored dev/private && grep -rnE "[0-9a-f]{8}-[0-9a-f]{4}-" docs/testlaeufe` Expected: `dev/private/` ist ignoriert, `grep` findet nichts
- [ ] **Step 10: Commit** `test(dev): probe how paper reads broken and legacy items`

---

### Task 5: Übergabe messen

**Files:**
- Create: `dev/probe/src/main/java/de/kalypzo/pansync/probe/HandoffProbe.java`, `dev/testkit/handoff.py`, `dev/testkit/scenarios/s03_handoff.py`, `dev/testkit/scenarios/s04_shutdown.py`
- Test: `dev/testkit/tests/test_handoff.py`

**Interfaces:**
- Consumes: Pantheon 0.7.0 (`players().data(uuid).atomic()`, `players().onChange`)
- Produces (Java): Logzeilen `HANDOFF {"node","player","event","t"}` mit `t` in Epoch-Millisekunden. Events: `prelogin_start`, `prelogin_end`, `configure`, `join`, `quit`, `saved`, `claimed`, `aborted`, `disable`. Konsolenbefehl `probe blob <Bytes>`.
- Produces (Python): `handoff.switches(lines: list[str]) -> list[Switch]`, `Switch(join_to_quit_ms, join_to_claim_ms, prelogin_ms, aborted)`.

- [ ] **Step 1: Fehlschlagende Tests schreiben**

```python
def test_measures_one_switch(self):
    s = handoff.switches([
        ev("farmwelt", "prelogin_start", 1000), ev("farmwelt", "prelogin_end", 1012),
        ev("farmwelt", "join", 1100), ev("citybuild", "quit", 1130),
        ev("citybuild", "saved", 1134), ev("farmwelt", "claimed", 1137)])
    self.assertEqual((s[0].prelogin_ms, s[0].join_to_quit_ms, s[0].join_to_claim_ms), (12, 30, 37))

def test_quit_before_join_is_negative(self):
    s = handoff.switches([ev("citybuild", "quit", 1000), ev("farmwelt", "join", 1050), ev("farmwelt", "claimed", 1055)])
    self.assertEqual(s[0].join_to_quit_ms, -50)

def test_disconnect_during_switch_is_aborted(self):
    s = handoff.switches([ev("farmwelt", "join", 1000), ev("farmwelt", "aborted", 1200)])
    self.assertTrue(s[0].aborted)
```

- [ ] **Step 2:** Tests laufen lassen. Expected: FAIL
- [ ] **Step 3: `handoff.py` implementieren.** Expected danach: PASS
- [ ] **Step 4: `HandoffProbe` implementieren.** Namespace `pansync_probe`, Felder `holder` (String ohne Default) und `blob` (String). Join (`LOWEST`): Übernahme per `atomic().require(HOLDER, not(exists())).set(HOLDER, token)`. Bei `false` neuer Versuch bei `onChange` von `holder` und zusätzlich jede Sekunde, nach 10 Sekunden oder beim Quit `aborted`. Quit (`HIGHEST`): in einem `atomic()` mit `require(HOLDER, eq(token))` den Blob setzen und `holder` leeren, `saved` nach der Bestätigung. `onDisable` protokolliert, wie viele Spieler noch online sind und ob schon ein Quit kam.
- [ ] **Step 5: `s03_handoff.py`.** Blob-Größen 4.000, 70.000 und 500.000 Bytes. Je Größe 100 Wechsel mit A und B abwechselnd. Dazu 10 Wechsel mit Verbindungsabbruch mittendrin. Pro Größe in den Bericht: `prelogin_ms`, `join_to_quit_ms`, `join_to_claim_ms` und das Wachstum von `pantheon_idempotency` (`pg_total_relation_size`) pro Save. Bestanden, wenn alle 300 Wechsel mit `claimed` enden und nach den Abbrüchen ein neuer Login wieder übernimmt.
- [ ] **Step 6: `s04_shutdown.py`.** A steht auf `citybuild` mit einem Item am Mauszeiger, dann `net.stop("citybuild")`. Festgehalten wird: Reihenfolge von `disable` und `quit`, ob `saved` noch ankommt und wo das Item danach in der Spielerdatei liegt. Bestanden, wenn alle drei Punkte beobachtet wurden.
- [ ] **Step 7:** Run: beide Szenarien. Expected: `Ergebnis: bestanden`
- [ ] **Step 8: Commit** `test(dev): measure handoff timing and shutdown order`

---

### Task 6: Auswertung

**Files:**
- Create: `docs/testlaeufe/<Datum>-etappe-1/zusammenfassung.md`
- Modify: `docs/superpowers/specs/2026-12-26-pansync-design.md` (Abschnitte 5, 7, 12, 14)

- [ ] **Step 1: Zusammenfassung schreiben,** je Frage eine Antwort mit Verweis auf den Bericht:
  - Trennt Velocity A vor oder nach dem Join auf B? Wie lange dauert die Sperre (Median, p95)?
  - Reichen 10 Sekunden bis zum Kick, und ist „warten erst nach dem Join“ richtig?
  - Wirft Paper bei der Pudding-Platte einen Fehler, oder lässt es still etwas weg?
  - Liest `adventure-nbt` alle Items aus dem Dump? Braucht der Import die NBT-API?
  - Welche Items aus 1.21.11 verändern sich beim Heben auf 26.3?
  - Was kostet ein Spielerstand beim Login, und wie stark wächst Agoras Tabelle?
  - Werden beim Stoppen zuerst die Plugins beendet oder zuerst die Spieler getrennt?
- [ ] **Step 2: Empfehlung geben:** weiter mit Etappe 2, Design ändern oder abbrechen. Abbruchgrund ist, wenn die Übergabe auch ohne Störung nicht zuverlässig endet. Eine Sperre über 1 Sekunde im Median geht als Entscheidung an den Nutzer.
- [ ] **Step 3: Design anpassen,** wo ein Messwert es widerlegt. Geänderte Stellen mit „(gemessen in Etappe 1)“ kennzeichnen.
- [ ] **Step 4: Aufräumen.** Testclients über ihre PID beenden, `net.down()`. Das Netz bleibt für Etappe 2 per `net.up()` startbar.
- [ ] **Step 5: Commit** `docs: stage 1 results`

Danach bekommt der Nutzer die Zusammenfassung und gibt Etappe 2 frei.
