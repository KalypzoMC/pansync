# Stand

**Jede Session beginnt mit `dev/check.sh`.** Auftrag: [AUFTRAG.md](AUFTRAG.md), Abnahme: [szenarien.json](szenarien.json).

| Schritt | Stand |
|---|---|
| 1 Testnetz und Messungen | fertig, [Zusammenfassung](testlaeufe/2026-12-26-etappe-1/zusammenfassung.md) |
| 2 Durchstich | fertig |
| 3 Kern vollständig | fertig, Prüferbefunde nachgestellt und behoben |
| 4 API und Workflows | Code, Workflows und [api.md](api.md) stehen, Prüferbefunde behoben |
| 5 Abnahme | fertig: 24 Szenarien, je drei Läufe in Folge bestanden, [Zusammenfassung](testlaeufe/2026-12-26-abnahme/zusammenfassung.md) |

**Nächster Schritt:** nächster Auftrag: HuskSync-Import mit Riegel. Jede Codeänderung setzt `passes` beim nächsten Lauf zurück.

## Muss vor dem Live-Gang
- **HuskSync-Import und sein Riegel fehlen.** Ohne den Riegel aus Design-Abschnitt 11 starten Spieler mit dem lokalen Stand des Servers. Bis dahin darf panSync nicht live.
- Snapshots, Karten, `/invsee` und `/ec` fehlen (Design 8 bis 10).
- `abilities`, `foundation`, `essentials` umstellen, `navigator` und `itemskins` prüfen.
- `keepInventory` und die Stoppzeit der Container in der echten Umgebung prüfen.
- GitHub-Repo `KalypzoMC/panSync` und die Organisations-Secrets: Die Workflows sind nur lokal geprüft, nie gelaufen.

- **Kick-Meldung:** Hängt der alte Server, wird der Spieler nach 10 Sekunden abgewiesen. Die Meldung steht im Serverlog, im Testclient war sie nicht zu sehen. Velocity leitet ihn vermutlich gleich weiter. Im echten Netz prüfen.
- Nach so einem Hänger lehnt Pantheon den ersten neuen Login einmal ab („released while loading“). Der nächste klappt.
- **Vor dem ersten Push:** Im Detailplan zu Etappe 1 (Zeile 117) und in `dev/testkit/tests/test_fim.py` (Zeile 66) steht ein echter Spielername als Testwert. Ersetzen, auch in der Git-Historie. Danach braucht die Abnahme wegen des neuen Codestands eine neue Serie.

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
- **Texte für Spieler** sind fest und deutsch. Vom Nutzer bestätigt.
- **Lizenz MIT** wie bei Pantheon, denn Maven Central verlangt eine. Vom Nutzer bestätigt.
- **Codestand der Abnahme:** Hash über `api`, `paper`, `dev`, `gradle` und die Gradle-Dateien. Berichte ändern ihn nicht.
- **Vier Szenarien ergänzt:** `freigabe`, `tod`, `fremde-fenster` und `uebergroesse`.
- **Feste IP-Adressen im Testnetz:** Docker tauscht sie nach einem Neustart sonst, und Velocity merkt sich die alten. Ein Spieler landete so auf dem falschen Server.
- **Unveränderte Items behalten ihre Bytes.** Minecraft ordnet denselben Inhalt sonst jedes Mal anders an.
- **Ein Save, den die Datenbank dauerhaft ablehnt,** hält nach dem Neustart nur noch seinen Spieler fest, nicht den ganzen Server. Das Log nennt die Datei.
- **Regelmäßige Saves enthalten auch Mauszeiger und 2x2-Feld.** Nach einem Absturz liegt das Item in einem freien Slot.

## Bekannte Grenzen
- Harter Absturz: Es fehlt, was seit dem letzten Save passiert ist (höchstens rund eine Minute). Ein Item, das kurz vorher zwischen zwei Spielern oder Spieler und Kiste gewechselt hat, kann doppelt sein oder fehlen. Vom Nutzer für Version 1 bestätigt.
- Node-ID und `plugins/panSync` müssen Neustarts und Farmwelt-Resets überleben. Vom Nutzer bestätigt. Beim Einrichten der echten Server prüfen, dass der Ordner beim Farmwelt-Reset nicht gelöscht wird.
- Die Liste der vergebenen `give`-Schlüssel wächst mit jedem Geschenk um rund 40 Bytes pro Spieler.
- Liegt beim harten Absturz ein Item schon länger in Amboss, Werkbank oder einem ähnlichen Block, fehlt es. Beim normalen Gehen und Stoppen bleibt es erhalten.
- Gibt ein Plugin Items aus seinem Fenster erst einen Tick nach dem Schließen zurück, fehlen sie beim Gehen und Stoppen.
- Items, die Minecraft gar nicht speichern kann, fehlen nach dem Wechsel und stehen im Log, auch Stapel über 99 in einer Kiste. Steckt so ein Item in einem Bündel, fehlt das ganze Bündel. Lose zu große Stapel werden aufgeteilt und bleiben erhalten.
- Agora nimmt höchstens 16 MB pro Nachricht an. Wer mehr bei sich trägt, wird nicht gespeichert und bleibt gesperrt.
- panSync im laufenden Betrieb zu entladen oder neu zu laden wird nicht unterstützt. Alle Spieler werden dabei gekickt.
- Auf einem Server, der ein Item in einer Shulkerkiste nicht lesen kann, fehlt dort die ganze Kiste. Wo es lesbar ist, ist alles wieder da.
- Nicht getestet: viele Spieler gleichzeitig, mehr als zwei Server, echte Spielerdaten, ein Klick eines fremden Betrachters genau im Moment des Wechsels, das Rezeptbuch während der Sperre.
