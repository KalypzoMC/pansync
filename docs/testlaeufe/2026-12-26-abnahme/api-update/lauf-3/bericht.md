# lauf-3

**Ergebnis: bestanden**

- Datum: 26.12.2026 05:17:52
- Commit: 5688332
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: Test-Plugin ändert per updateItems ein Item in einer Shulkerkiste. Erwartet: Nur dieses Item ist geändert, unveränderte Kisten bleiben bytegleich

## Ablauf

- Szenario `api-update`, Codestand 6acc880600fd
- ✅ Der absichtliche Fehler bei Item 2206 steht im Log
- ✅ Nur Item 2205 in der ersten Kiste ist geändert
- ✅ Es ist wirklich eine Änderung
- ✅ Nur Item 2242 im Bündel ist geändert
- ✅ Es ist wirklich eine Änderung
- ✅ Nur Item 2244 im Bündel in der Kiste ist geändert
- ✅ Es ist wirklich eine Änderung
- ✅ Zweite Kiste gleich
- ✅ Erste Kiste in der Datenbank neu geschrieben
- ✅ Zweite Kiste in der Datenbank bytegleich
- ✅ Jede Nummer genau einmal auf beiden Servern (63)
