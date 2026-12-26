# lauf-1

**Ergebnis: bestanden**

- Datum: 26.12.2026 04:48:51
- Commit: 5688332
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: give mit demselben Schlüssel zweimal, an Spieler hier, auf dem anderen Server und offline. Erwartet: Das Item kommt genau einmal an

## Ablauf

- Szenario `api-give`, Codestand 6acc880600fd
- ✅ Spieler hier und auf dem anderen Server haben ihr Item genau einmal (2)
- A geht offline und bekommt zwei weitere Items
- ✅ Es wartet in der Datenbank
- ✅ Jede Nummer genau einmal auf beiden Servern (3)
- B hat ein volles Inventar
- ✅ Es wartet, solange kein Platz ist
- ✅ Mit Platz kommt es an
- ✅ Jede Nummer genau einmal auf beiden Servern (3)
- ✅ Antworten
