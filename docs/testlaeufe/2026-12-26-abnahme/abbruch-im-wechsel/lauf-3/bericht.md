# lauf-3

**Ergebnis: bestanden**

- Datum: 26.12.2026 05:11:39
- Commit: 5688332
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: A trennt mitten im Wechsel die Verbindung und loggt sich neu ein. Erwartet: Stand vollständig, Spieler nicht gesperrt

## Ablauf

- Szenario `abbruch-im-wechsel`, Codestand 6acc880600fd
- A wechselt nach farmwelt, 76 ms später reißt die Verbindung ab
- ✅ A ist nach dem Neu-Login geladen
- ✅ Danach: inventory gleich
- ✅ Danach: ender_chest gleich
- ✅ Jede Nummer genau einmal auf beiden Servern (29)
- A wechselt nach farmwelt, 289 ms später reißt die Verbindung ab
- ✅ A ist nach dem Neu-Login geladen
- ✅ Danach: inventory gleich
- ✅ Danach: ender_chest gleich
- ✅ Jede Nummer genau einmal auf beiden Servern (29)
