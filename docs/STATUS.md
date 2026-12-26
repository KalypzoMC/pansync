# Stand

**Jede Session beginnt mit `dev/check.sh`.** Auftrag: [AUFTRAG.md](AUFTRAG.md), Abnahme: [szenarien.json](szenarien.json).

| Schritt | Stand |
|---|---|
| 1 Testnetz und Messungen | fertig, [Zusammenfassung](testlaeufe/2026-12-26-etappe-1/zusammenfassung.md) |
| 2 Durchstich | fertig |
| 3 Kern vollständig | Code steht, Szenarien laufen, Prüfer steht aus |
| 4 API und Workflows | Code, Workflows und [api.md](api.md) stehen, API-Szenarien und Prüfer stehen aus |
| 5 Abnahme | offen |

**Nächster Schritt:** alle Szenarien einmal grün, dann Prüfer, dann drei Läufe durch den Tester:
`python3 dev/testkit/acceptance.py --runs 3`

## Muss vor dem Live-Gang
- **HuskSync-Import und sein Riegel fehlen.** Ohne den Riegel aus Design-Abschnitt 11 starten Spieler mit dem lokalen Stand des Servers. Bis dahin darf panSync nicht live.
- Snapshots, Karten, `/invsee` und `/ec` fehlen (Design 8 bis 10).
- `abilities`, `foundation`, `essentials` umstellen, `navigator` und `itemskins` prüfen.
- `keepInventory` und die Stoppzeit der Container in der echten Umgebung prüfen.
- GitHub-Repo `KalypzoMC/panSync` und die Organisations-Secrets: Die Workflows sind nur lokal geprüft, nie gelaufen.

## Entscheidungen
- **Kein Worktree**, direkt auf lokalem `main`: Das Repo ist neu, es gibt nichts zu schützen.
- **Leaf Build 44** statt 39, denn 39 ist nicht mehr abrufbar. Server mit 1,5 GB.
- **Clients** starten ohne Gradle direkt über Java, auf dem eigenen Hyprland-Workspace `pansync`.
- **`net.up()`** leert Welten, Datenbank und Plugin-Daten, behält aber heruntergeladene Bibliotheken.
- **Der Song** ist dauerhaft nur auf `citybuild`, die CraftEngine-Mütze `default:cap` nur auf `citybuild` definiert. So braucht kein Szenario eine Sonderkonfiguration.
- **`adventure-nbt` steckt auch im Kern**, verschoben in ein eigenes Paket: für den Verlustvergleich, `event.nbt()` und das Finden des unlesbaren Items in einer Kiste.
- **Alle Felder sind Text** (Items als Base64). Pantheon kennt keine Bytes, und ein Save sieht als Datei so aus wie in der Datenbank.
- **Nur bedingte Schreibvorgänge.** Pantheon hebt unbedingte bis zu 20 Stunden auf und spielt sie dann nach.
- **Nach der Übernahme liest panSync frisch**, obwohl der Stand im Speicher in 300 Wechseln nie veraltet war. Zugesagt ist es nicht.
- **Item am Mauszeiger und in Handwerksfeldern** (auch Amboss, Webstuhl, Händler) kommt beim Gehen ins Inventar, sonst in die Zustellung.
- **Verspätete Saves** liegen als Datei in `plugins/panSync/late`, weil es noch keine Snapshots gibt.
- **Texte für Spieler** sind fest und deutsch.
- **Lizenz MIT** wie bei Pantheon, denn Maven Central verlangt eine. Vom Nutzer noch nicht bestätigt.
- **Codestand der Abnahme:** Hash über `api`, `paper`, `dev`, `gradle` und die Gradle-Dateien. Berichte ändern ihn nicht.
- **Zwei Szenarien ergänzt:** `freigabe` und `tod`.

## Bekannte Grenzen
- Harter Absturz: Es fehlt, was seit dem letzten Save passiert ist (höchstens rund eine Minute). Ein Item, das kurz vorher zwischen zwei Spielern oder Spieler und Kiste gewechselt hat, kann doppelt sein oder fehlen. Vom Nutzer nicht ausdrücklich bestätigt.
- Node-ID und `plugins/panSync` müssen Neustarts und Farmwelt-Resets überleben. Vom Nutzer nicht ausdrücklich bestätigt.
- Die Liste der vergebenen `give`-Schlüssel wächst mit jedem Geschenk um rund 40 Bytes pro Spieler.
