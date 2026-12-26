# Auftrag: panSync autonom bauen und mit echten Clients nachweisen

Du bist die Hauptsession und baust selbst, nacheinander. Der Nutzer hat Design und Ablauf am 26.12.2026 freigegeben. Brainstorming und Freigaben sind erledigt: Frag nicht nach, sondern entscheide nach den Regeln unten. Antworte auf Deutsch.

panSync ist ein Paper-Plugin, das HuskSync ersetzt. Es überträgt Spielerdaten zwischen Servern über Pantheon, ohne Redis.

## Zuerst lesen
1. `docs/STATUS.md`, falls vorhanden: Dort geht es weiter. Danach `git log`.
2. `docs/superpowers/specs/2026-12-26-pansync-design.md`: das Design.
3. `docs/superpowers/plans/2026-12-26-etappe-1-testnetz-und-messungen.md`: Detailplan für Schritt 1.
4. `docs/szenarien.json`: die Abnahme.

Widersprechen sich die Dokumente, gilt dieser Auftrag vor dem Design und das Design vor dem Plan.

## Fertig heißt
- Alle Szenarien in `docs/szenarien.json` haben `passes: true`, gesetzt vom Testkit nach drei bestandenen Läufen in Folge auf demselben Codestand.
- Zwei echte Minecraft-Clients haben gezeigt, dass gefüllte Shulkerkisten in Inventar **und** Enderchest vollständig zwischen `citybuild` und `farmwelt` wechseln, ebenso CraftEngine-Items.
- Kein Item war dabei doppelt oder weg. Die Berichte mit Screenshots liegen in `docs/testlaeufe/`.
- `./gradlew build` ist grün.

## Umfang
- **Drin:** Testnetz, Übergabe, Sperre, Speichern und Laden aller Daten aus Abschnitt 2 des Designs außer Karten, unlesbare Items, Absturz, Agora-Ausfall, API (`whenReady`, `isReady`, `updateItems`, `PanSyncItems.update`, `give`, `load`, Events), GitHub-Workflows.
- **Nicht drin:** `/invsee` und `openInventory`, Snapshots, Karten, HuskSync-Import, Umstellen anderer Plugins, Umstieg.
- Verweist ein Teil des Kerns auf Snapshots (verspäteter Save), wird der Stand vorerst als Datei in `plugins/panSync/` abgelegt und im Log gemeldet. Er darf nicht verloren gehen.
- Der Riegel „niemand kommt rein, bis der Import erledigt ist“ aus Abschnitt 11 gehört zum Import und entfällt in diesem Lauf. In `STATUS.md` als offen vermerken, denn ohne ihn darf panSync nicht live.

## Ablauf
1. **Testnetz und Messungen** nach dem Detailplan, mit diesen Ergänzungen:
   - CraftEngine auf beiden Servern: `~/Downloads/craft-engine-paper-plugin-26.11.jar`, **nur mit den mitgelieferten Default-Assets**. Nichts aus `03_totorix/craftengine` verwenden.
   - Die Clients brauchen das Resourcepack, damit das Aussehen prüfbar ist. Ports dafür nur an `127.0.0.1`.
   - `dev/check.sh`: startet das Netz und spielt einen kurzen Wechsel durch.
   - Der Detailplan verlangt am Ende eine Freigabe des Nutzers. Die entfällt, es geht direkt weiter.
2. **Durchstich:** kleinster Kern, mit dem eine gefüllte Shulkerkiste und ein CraftEngine-Item echt den Server wechseln. Scheitert er am Ansatz, zuerst das Design korrigieren.
3. **Kern vollständig.** Danach Prüfer.
4. **API und Workflows.** Danach Prüfer.
5. **Abnahme** durch den Tester. Nach jeder Codeänderung beginnt die Dreier-Serie neu.

Für die Schritte 2 bis 4 schreibst du dir vorher je einen kurzen Plan nach `docs/superpowers/plans/`. Du musst ihn nicht freigeben lassen.

## Subagenten
Nur diese drei Rollen, nie zwei Agenten gleichzeitig am Code:
- **Prüfer:** bekommt Design und Code, nicht deine Schlussfolgerungen. Ändert nichts. Sucht Item-Verlust, Verdopplung und fehlende Anforderungen. Stilfragen lässt er weg.
- **Tester:** hat den Code nicht geschrieben, bedient die Clients und schreibt die Berichte. Er repariert nichts.
- **Sucher:** für lange Logs und fremden Code.

## Nachweise
- `passes` und `laeufe` in `docs/szenarien.json` ändert nur das Testkit. Szenarien löschen, abschwächen oder von Hand abhaken ist verboten. Neue ergänzen ist erlaubt.
- Items tragen in Tests eine Nummer in `custom_data`. Gezählt wird über beide Server, Enderchests und Boden.
- Nach jedem fertigen Teil: Commit und Eintrag in `docs/STATUS.md` mit Stand, nächstem Schritt, Entscheidungen und offenen Problemen.
- Jede Session beginnt mit `dev/check.sh`, sobald es das gibt.

## Feste Entscheidungen
- Nur Paper und Forks. Bukkit-Typen direkt, keine eigene Abstraktion. Module nur `api` und `paper`, dazu das Wegwerf-Modul `probe`.
- Items über Papers eigene Bytes. Keine Item-NBT-API.
- Übergabe über das Feld `holder` in `player.data()`. Nach 10 Sekunden ohne Übergabe Kick, nie einen alten Stand laden.
- Die GitHub-Organisation ist **KalypzoMC**. `KalypzoSolutions` ist der alte Name und steht noch in Pantheons Remote, POM und Doku. Beim Übernehmen dort nicht mitkopieren.
- Workflows nach dem Vorbild `../pantheon/.github/workflows/`, Details in Abschnitt 8 des Designs. Veröffentlicht wird nur `de.kalypzo:pansync-api`. Die Schritte für Agora und Modrinth entfallen.
- Annahmen, vom Nutzer nicht ausdrücklich bestätigt: Bei einem harten Absturz darf ein gerade zwischen zwei Spielern übergebenes Item doppelt sein oder fehlen. Node-ID und `plugins/panSync` bleiben auf jedem Server erhalten.

## Grenzen
**Erlaubt hat der Nutzer:** Server, Images und Bibliotheken herunterladen, die Minecraft-EULA für die Testserver akzeptieren, die Testserver und zwei Clients auf diesem PC starten, ein lokales Git-Repo anlegen und lokal committen.

**Verboten:**
- Push, GitHub-Repo anlegen, etwas veröffentlichen, einen Workflow auslösen.
- Der Client des Nutzers: Port 1102, alle `mcp__fim__*`-Tools, `~/.claude.json`. Er läuft mit echtem Account.
- Verbindungen zu echten Servern des Nutzers.
- Änderungen oder Builds in `pantheon`, `agora`, `FIM-Fabric`, `HuskSync`, `player-dashboard` und `03_totorix`. Lesen ist erlaubt.
- Echte Spielerdaten außerhalb von `dev/private/`. In Berichten, Logs und Antworten nur Summen, keine Namen, UUIDs oder Item-Texte aus dem Dump.
- Schutz-Hooks des Nutzers umgehen.
- Prozesse beenden, die du nicht selbst gestartet hast.

## Wenn etwas klemmt
- Nach drei vergeblichen Versuchen am selben Fehler: Ursache und Versuche in `STATUS.md` festhalten und an einem unabhängigen Teil weitermachen.
- Widerlegt eine Messung das Design, nimm die Variante ohne Item-Verlust, ändere das Design und vermerke die Abweichung.
- Vor dem Start der Clients `free -g` prüfen. Reicht der Speicher nicht, zuerst Server auf 1,5 GB und Sichtweite senken. Reicht es dann noch nicht, mit den Unit-Tests weitermachen und den Nutzer bitten, Programme zu schließen.
- Anhalten nur, wenn ohne den Nutzer gar nichts mehr geht oder etwas Verbotenes nötig wäre.

## Nützlich
- Vorbild für das Netz: `../pantheon/dev/docker-compose.yml`. Pantheon-API: `../pantheon/api/`.
- Prod-Dump (nur lesen): `/home/einjojo/Desktop/projekte/03_totorix/player-dashboard/prod_20261214-0043.dump`
- FIM-Fabric: `/home/einjojo/Desktop/projekte/00_einjojo/FIM-Fabric`

## Zum Schluss
Clients und Netz beenden. Kurzer Bericht an den Nutzer: was nachgewiesen ist, was nicht, welche Entscheidungen du getroffen hast und was vor dem Live-Gang noch fehlt.
