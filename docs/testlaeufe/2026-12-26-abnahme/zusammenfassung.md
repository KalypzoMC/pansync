# Abnahme: Ergebnis

**Alle 24 Szenarien haben dreimal hintereinander auf demselben Codestand bestanden.** Einige Prüfungen haben noch Lücken. Sie stehen unten.

- Datum: 26.12.2026, erster Bericht 06:14 Uhr, letzter 07:06 Uhr
- Codestand: `eb515e28d4af` in allen 72 Läufen, Commit `bb95953`
- Server: Leaf 26.3 Build 44, im Szenario `paper` Paper 26.3 Build 273
- Dazu: Velocity 4.3.1, Pantheon 0.7.0, CraftEngine 26.11 mit Default-Assets, Postgres 17
- Clients: zwei echte Minecraft-Clients 26.3 mit FIM-Fabric 0.8.0, Spieler `PanTestA` und `PanTestB`
- In `szenarien.json` steht überall `passes: true`. Ablauf und Erwartung sind seit Beginn der Abnahme unverändert.

## Frühere Versuche

- **Erste Serie** (Stand `6acc880600fd`, lauf-1 bis lauf-3): alles bestanden. Zwölf Prüfungen waren aber schwächer als ihr Text. Deshalb wurde das Testkit geschärft und neu gespielt.
- **Zweiter Versuch** (Stand `1a5ebf3a7c8c`): abgebrochen in `shulker-inventar`, lauf-4. Ein Item aus einem Probelauf lag noch auf `farmwelt` in einem nicht geladenen Chunk und wurde später mitgezählt. Seitdem bleibt der Spielbereich auf beiden Servern geladen.
- **Dritter Versuch** (Stand `2f77d2937176`): abgebrochen in `shulker-aendern`, lauf-4. A hob die Kiste nicht wieder auf. Laut Entwickler lag sie in einem Loch, das A beim Abbauen selbst gegraben hatte. Seitdem ist der Boden aus Bedrock, und A steht nach jedem Wechsel an einer festen Stelle.

`api`, `paper` und die Gradle-Dateien sind seit der ersten Serie unverändert. Geändert wurde nur das Testkit.

## Ergebnisse

| Szenario | Durchgang 1 | Durchgang 2 | Durchgang 3 |
|---|---|---|---|
| `shulker-inventar` | bestanden (lauf-6) | bestanden (lauf-7) | bestanden (lauf-8) |
| `shulker-enderchest` | bestanden (lauf-5) | bestanden (lauf-6) | bestanden (lauf-7) |
| `shulker-aendern` | bestanden (lauf-5) | bestanden (lauf-6) | bestanden (lauf-7) |
| `craftengine-einzeln` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `craftengine-shulker` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `craftengine-fehlt` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `unlesbares-item` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `uebrige-daten` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `sperre` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `mauszeiger` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `schnelle-wechsel` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `abbruch-im-wechsel` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `absturz` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `server-haengt` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `agora-weg` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `geordneter-stopp` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `afk` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `api-update` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `api-give` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `fremde-fenster` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `uebergroesse` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `paper` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `freigabe` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |
| `tod` | bestanden (lauf-4) | bestanden (lauf-5) | bestanden (lauf-6) |

## Was bewiesen ist

- Eine volle Shulkerkiste (27 Stapel) kommt in Inventar und Enderchest vollständig auf `farmwelt` an und wieder zurück. Server und Client sehen alle Stapel, in der Datenbank ist jede Nummer genau einmal. Das gilt auf Leaf und auf Paper.
- Eine auf `farmwelt` geänderte Kiste kommt geändert auf `citybuild` an.
- CraftEngine-Items behalten ID, Komponenten und Aussehen. In Kisten sieht auch der Client vor und nach jedem Wechsel denselben Inhalt.
- Während der Sperre wirken Tasten, Klicks, Laufen und Befehle nicht. Ohne Sperre wirken sie.
- Ein Abriss der Verbindung schadet nicht: beim Login (beide Richtungen), beim Warten auf die Daten und direkt nach dem Laden.
- Bei Absturz, hängendem Server, Agora-Ausfall und normalem Stopp ging kein gespeichertes Item verloren. Keines war doppelt.
- Je 20 schnelle Wechsel von zwei Spielern gleichzeitig gingen gut. Vom Befehl bis fertig geladen dauerte es im Median 432 bis 444 ms, höchstens 517 ms.

## Bilder

- Angesehen: alle 66 Bilder der Kisten- und CraftEngine-Szenarien und von `paper`, als Ausschnitt des Fensters.
- Die Kisten sind auf beiden Servern zu sehen.
- Die offene Kiste mit Topas-Schwert und Topas-Helm ist auf `farmwelt` zu sehen, auf Leaf und auf Paper.
- In `craftengine-einzeln` liegt ein normales Goldschwert daneben. Es sieht deutlich anders aus als das Topas-Schwert.
- Der Servername steht nur in der Bildunterschrift.

## Die zwölf schwachen Prüfungen der ersten Serie

| Nr. | Prüfung | Stand | Bemerkung |
|---|---|---|---|
| 1 | `fremde-fenster`: B greift zu | teilweise | Bewiesen ist, dass das Fenster von B zu ist. Ein Klick genau in dem Moment, in dem A geht, ist nicht getestet. |
| 2 | `fremde-fenster`: B schaut in die Enderchest | geschlossen | Die Prüfung sucht jetzt wirklich nach dem Item. Damit gibt es auch die Gegenprobe zur Sperre. |
| 3 | `abbruch-im-wechsel` | geschlossen | Fünf Zeitpunkte je Lauf, auch beim Warten und in Gegenrichtung. |
| 4 | `sperre` | weitgehend | Bewegung und Gegenprobe sind da. Für das Aufheben fehlt eine eigene Gegenprobe. |
| 5 | `agora-weg`: kein neuerer Stand überschrieben | weitgehend | Der alte Save taucht noch einmal auf und ändert nichts. Er war aber schon einmal gespeichert. Einen nie gespeicherten alten Save prüft nur `freigabe`. |
| 6 | `uebergroesse`: Verlust im Log | geschlossen | Wird jetzt geprüft. |
| 7 | `unlesbares-item`: Text der Prüfung | geschlossen | Der Text stimmt jetzt. Das Verhalten ist gleich: Auf `farmwelt` fehlt die ganze Kiste, auch der lesbare Inhalt. Auf `citybuild` ist alles wieder da. |
| 8 | `craftengine-shulker` | weitgehend | Client, Boden und Bilder sind neu. Die Datenbank wird nicht direkt geprüft. |
| 9 | `craftengine-einzeln` | geschlossen | Gegenprobe mit Goldschwert, und der Client wird nach jedem Wechsel gefragt. |
| 10 | Datenbank | teilweise | `shulker-enderchest` prüft jetzt auch den Rückweg. Verglichen werden weiter nur Nummern, nicht Slot, Art oder Menge. |
| 11 | Kick nach 10 Sekunden | teilweise | `server-haengt` prüft 9 bis 12 Sekunden, `absturz` prüft die Zeit nicht. Ob der Spieler die Meldung sieht, ist nicht belegt. |
| 12 | Rückweg nach `citybuild` | offen | Dort liegt noch die lokale Spielerdatei mit demselben Inhalt. Bei unveränderten Items belegt der Rückweg allein wenig. Das ist ein Schluss aus dem Code. Stark sind der Hinweg und `shulker-aendern`. |

## Was die Szenarien nicht abdecken

- Mehr als zwei Spieler und mehr als zwei Server
- Lange Laufzeit und Last
- Echte Spielerdaten und den Import aus HuskSync
- Karten, Snapshots, `/invsee`
- Auf Paper alles außer den drei Szenarien in `paper`
- Absturz von `farmwelt`, Velocity oder Postgres
- Absturz, kurz nachdem ein Item den Besitzer gewechselt hat

## Auffälligkeiten

- Nach dem Fortsetzen von `citybuild` lehnt Pantheon einen Login von A ab („released while loading“), in jedem Durchgang einmal. `server-haengt` verbindet A so lange neu, bis es klappt, höchstens rund zwei Minuten. Der abgelehnte Login lässt die Prüfung also nicht scheitern.
- In `server-haengt` zeigte der Client nach dem Kick nichts an („Nothing is shown“).
- „PanTestA moved too quickly“ steht mehrmals im Log beider Server. Die Ursache ist nicht geklärt.
- Die übrigen Warnungen und Fehler von panSync im Log passen zu den absichtlichen Störungen der Szenarien.
