# Abnahme: Ergebnis

**Alle 24 Szenarien haben dreimal hintereinander bestanden.** Einige Prüfungen sind aber schwächer, als ihr Text klingt. Sie stehen unten.

- Datum: 26.12.2026, erster Bericht 04:37 Uhr, letzter 05:21 Uhr
- Codestand: `6acc880600fd` in allen 72 Läufen, Commit `5688332`
- Server: Leaf 26.3 Build 44, im Szenario `paper` Paper 26.3 Build 273
- Dazu: Velocity 4.3.1, Pantheon 0.7.0, CraftEngine 26.11 mit Default-Assets, Postgres 17
- Clients: zwei echte Minecraft-Clients 26.3 mit FIM-Fabric 0.8.0, Spieler `PanTestA` und `PanTestB`
- In `szenarien.json` steht überall `passes: true`. Ablauf und Erwartung sind unverändert.

| Szenario | Lauf 1 | Lauf 2 | Lauf 3 |
|---|---|---|---|
| `shulker-inventar` | bestanden | bestanden | bestanden |
| `shulker-enderchest` | bestanden | bestanden | bestanden |
| `shulker-aendern` | bestanden | bestanden | bestanden |
| `craftengine-einzeln` | bestanden | bestanden | bestanden |
| `craftengine-shulker` | bestanden | bestanden | bestanden |
| `craftengine-fehlt` | bestanden | bestanden | bestanden |
| `unlesbares-item` | bestanden | bestanden | bestanden |
| `uebrige-daten` | bestanden | bestanden | bestanden |
| `sperre` | bestanden | bestanden | bestanden |
| `mauszeiger` | bestanden | bestanden | bestanden |
| `schnelle-wechsel` | bestanden | bestanden | bestanden |
| `abbruch-im-wechsel` | bestanden | bestanden | bestanden |
| `absturz` | bestanden | bestanden | bestanden |
| `server-haengt` | bestanden | bestanden | bestanden |
| `agora-weg` | bestanden | bestanden | bestanden |
| `geordneter-stopp` | bestanden | bestanden | bestanden |
| `afk` | bestanden | bestanden | bestanden |
| `api-update` | bestanden | bestanden | bestanden |
| `api-give` | bestanden | bestanden | bestanden |
| `fremde-fenster` | bestanden | bestanden | bestanden |
| `uebergroesse` | bestanden | bestanden | bestanden |
| `paper` | bestanden | bestanden | bestanden |
| `freigabe` | bestanden | bestanden | bestanden |
| `tod` | bestanden | bestanden | bestanden |

## Was bewiesen ist

- Eine volle Shulkerkiste (27 Stapel) kommt in Inventar und Enderchest vollständig auf `farmwelt` an und wieder zurück. Der Server sieht alle Slots gleich, der Client alle 27 Stapel. In der Datenbank ist jede Nummer genau einmal. Das gilt auf Leaf und auf Paper.
- Eine auf `farmwelt` geänderte Kiste kommt geändert auf `citybuild` an.
- CraftEngine-Items behalten ID und Komponenten, auch in Kisten. Einzelne Items sehen auf beiden Servern gleich aus, und auf den Bildern ist die Topas-Textur zu erkennen.
- Für einen Server unlesbare Items bleiben gespeichert und sind auf `citybuild` wieder da.
- Bei Absturz, hängendem Server, Agora-Ausfall und normalem Stopp ging kein gespeichertes Item verloren. Keines war doppelt.
- Je 20 schnelle Wechsel von zwei Spielern gleichzeitig gingen gut. Vom Befehl bis fertig geladen dauerte es im Median 442 bis 467 ms, höchstens 527 ms.

## Bilder

- Angesehen: alle Bilder der Kisten- und CraftEngine-Szenarien und von `paper`, aus allen drei Läufen. Die Kisten sind auf beiden Servern zu sehen, einzelne CraftEngine-Items auch. CraftEngine-Items in einer Kiste zeigt kein Bild.
- Offen und mit Inhalt ist die Kiste nur in `shulker-aendern` zu sehen, auf `farmwelt` vor dem Rückweg. Sonst ist sie geschlossen. Den Inhalt belegen dort die Messwerte.
- `craftengine-shulker` hat nur ein Bild, von `citybuild`. Ein Bild von `farmwelt` fehlt.
- `shulker-inventar`, Lauf 1, `farmwelt`: Der Client lud beim Bild noch das Resourcepack.
- Der Servername steht auf keinem Bild, nur in der Bildunterschrift.

## Schwache Prüfungen

1. `fremde-fenster`: „B schaut in ender_chest von A“ besteht immer, denn die Bedingung ist für die Enderchest fest wahr. Damit fehlt auch die Gegenprobe zu „B bekommt ender_chest nicht zu sehen“.
2. `fremde-fenster`: Der Zugriff von B wurde nie ausgeführt. In allen drei Läufen war das Fenster schon zu („No menu is open“). Bewiesen ist nur, dass danach kein Item fehlt oder doppelt ist.
3. `abbruch-im-wechsel`: Alle sechs Abrisse trafen dieselbe Phase. A war von `citybuild` schon weg und auf `farmwelt` noch nicht beigetreten. Ein Abriss während des Ladens auf `farmwelt` kam nie vor, die Richtung `farmwelt` nach `citybuild` auch nicht.
4. `sperre`: Der eingegebene Befehl kam laut Serverlog in allen drei Läufen an und wirkte nicht. Für Tasten und Klicks fehlt so ein Beleg, und es gibt keine Gegenprobe ohne Sperre. Ob A sich bewegt hat, wird nicht geprüft.
5. `agora-weg`: „Kein neuerer Stand überschrieben“ wird nicht getestet, weil nie ein neuerer Stand entsteht. Das deckt nur `freigabe` ab, dort nach einem Einfrieren.
6. `uebergroesse`: Der erwartete Logeintrag zum Verlust wird nicht geprüft. Von Hand nachgesehen: Er steht in allen drei Läufen im Log von `citybuild`.
7. `unlesbares-item`: „Lesbares ist da, die Platten nicht“ klingt zu gut. Auf `farmwelt` fehlt die ganze Kiste, auch der lesbare Diamant darin. Auf `citybuild` ist alles wieder da.
8. `craftengine-shulker`: Geprüft wird nur auf den Servern, nicht im Client und nicht in der Datenbank. Die Items haben keine Nummern und werden nicht gezählt.
9. `craftengine-einzeln`: Der Bildvergleich bestünde auch, wenn beide Server nur das normale Gold-Item zeigten. „Client sieht den Slot als eigenes Item“ prüft nur Text, und zwar von vor dem ersten Wechsel.
10. Datenbank: Verglichen werden nur Nummern, nicht Slot, Art oder Menge. In `shulker-enderchest` fehlt nach dem Rückweg die Prüfung im Client und in der Datenbank.
11. `server-haengt` und `absturz`: Die 10 Sekunden bis zum Kick werden nicht geprüft, ein früherer Kick bestünde auch. In `server-haengt` waren es laut Bericht 9 Sekunden nach der ersten Prüfung.
12. `server-haengt`: Die Kick-Meldung wird nur im Serverlog geprüft. Beim Client war nichts zu lesen („Nothing is shown“).
13. Rückweg nach `citybuild` (Schluss aus dem Code, nicht gemessen): Dort liegt noch die lokale Spielerdatei mit demselben Inhalt. Bei unveränderten Items belegt der Rückweg allein also wenig. Stark sind der Hinweg und `shulker-aendern`.

## Was die Szenarien nicht abdecken

- Mehr als zwei Spieler und mehr als zwei Server
- Lange Laufzeit und Last
- Echte Spielerdaten und den Import aus HuskSync
- Karten, Snapshots, `/invsee`
- Auf Paper alles außer den drei Szenarien in `paper`
- Absturz von `farmwelt`, Velocity oder Postgres
- Absturz, kurz nachdem ein Item den Besitzer gewechselt hat

## Auffälligkeiten

- Nach dem Fortsetzen von `citybuild` in `server-haengt` lehnte Pantheon in jedem Lauf einmal einen Login von A ab („released while loading“). Der nächste Versuch klappte.
- Während Agora in `agora-weg` aus war, lehnte `farmwelt` in jedem Lauf einen Login von A ab („not connected“). Das ist zu erwarten.
- „PanTestA moved too quickly“ steht mehrmals im Log beider Server. Die Ursache ist nicht geklärt.
- Beim Start waren nur rund 3 GB Arbeitsspeicher frei. Die Laufzeiten blieben trotzdem in allen Durchgängen fast gleich.
- `docker logs` reicht nur bis zum letzten `paper`-Szenario zurück, denn es legt die Container neu an. Ältere Zeilen stehen in den Logdateien der Server.
