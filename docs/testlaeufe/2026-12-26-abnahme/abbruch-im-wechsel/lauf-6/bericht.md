# lauf-6

**Ergebnis: bestanden**

- Datum: 26.12.2026 06:54:59
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: A trennt mitten im Wechsel die Verbindung und loggt sich neu ein. Erwartet: Stand vollständig, Spieler nicht gesperrt

## Ablauf

- Szenario `abbruch-im-wechsel`, Codestand eb515e28d4af
- A wechselt nach farmwelt, die Verbindung reißt ab: 157 ms nach dem Befehl
- farmwelt hatte A noch nicht geladen
- ✅ A ist nach dem Neu-Login geladen
- ✅ Danach: inventory gleich
- ✅ Danach: ender_chest gleich
- ✅ Jede Nummer genau einmal auf beiden Servern (29)
- A wechselt nach farmwelt, die Verbindung reißt ab: sobald farmwelt den Login sieht
- ✅ Der Zeitpunkt wurde erreicht
- farmwelt hatte A noch nicht geladen
- ✅ A ist nach dem Neu-Login geladen
- ✅ Danach: inventory gleich
- ✅ Danach: ender_chest gleich
- ✅ Jede Nummer genau einmal auf beiden Servern (29)
- A wechselt nach citybuild, die Verbindung reißt ab: sobald citybuild den Login sieht
- ✅ Der Zeitpunkt wurde erreicht
- citybuild hatte A noch nicht geladen
- ✅ A ist nach dem Neu-Login geladen
- ✅ Danach: inventory gleich
- ✅ Danach: ender_chest gleich
- ✅ Jede Nummer genau einmal auf beiden Servern (29)
- A wechselt nach farmwelt, die Verbindung reißt ab: direkt nach dem Laden
- ✅ Der Zeitpunkt wurde erreicht
- farmwelt hatte A schon geladen
- ✅ A ist nach dem Neu-Login geladen
- ✅ Danach: inventory gleich
- ✅ Danach: ender_chest gleich
- ✅ Jede Nummer genau einmal auf beiden Servern (29)
- citybuild hängt, A wechselt nach farmwelt und reißt beim Warten ab
- ✅ Der Zeitpunkt wurde erreicht
- ✅ A wartet noch auf seine Daten
- ✅ A wurde auf farmwelt nie geladen
- ✅ A ist nach dem Neu-Login geladen
- ✅ Danach: inventory gleich
- ✅ Danach: ender_chest gleich
- ✅ Jede Nummer genau einmal auf beiden Servern (29)
