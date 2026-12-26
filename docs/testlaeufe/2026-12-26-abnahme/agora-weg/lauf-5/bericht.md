# lauf-5

**Ergebnis: bestanden**

- Datum: 26.12.2026 06:41:08
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: Agora ist beim Quit von A nicht erreichbar und kommt später zurück. Erwartet: Der Save wird nachgeholt, kein neuerer Stand überschrieben

## Ablauf

- Szenario `agora-weg`, Codestand eb515e28d4af
- Agora ist weg. A bekommt eine volle Kiste und geht
- ✅ Der Save liegt als Datei auf citybuild
- ✅ Jede Nummer genau einmal in der Datenbank (29)
- ✅ Freigegeben
- ✅ Keine Datei mehr übrig
- ✅ Jede Nummer genau einmal auf beiden Servern (30)
- Der alte Save taucht noch einmal auf, obwohl es einen neueren Stand mit 1898 gibt
- ✅ Die Datei ist verarbeitet
- ✅ Jede Nummer genau einmal in der Datenbank (30)
- ✅ A gehört weiter farmwelt
- ✅ Jede Nummer genau einmal auf beiden Servern (31)
- B war die ganze Zeit online und wechselt jetzt
- ✅ Jede Nummer genau einmal auf beiden Servern (31)
- ✅ Jede Nummer genau einmal in der Datenbank (1)
