# lauf-3

**Ergebnis: bestanden**

- Datum: 26.12.2026 05:14:43
- Commit: 5688332
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: Agora ist beim Quit von A nicht erreichbar und kommt später zurück. Erwartet: Der Save wird nachgeholt, kein neuerer Stand überschrieben

## Ablauf

- Szenario `agora-weg`, Codestand 6acc880600fd
- Agora ist weg. A bekommt eine volle Kiste und geht
- ✅ Der Save liegt als Datei auf citybuild
- ✅ Jede Nummer genau einmal in der Datenbank (29)
- ✅ Freigegeben
- ✅ Keine Datei mehr übrig
- ✅ Jede Nummer genau einmal auf beiden Servern (30)
- B war die ganze Zeit online und wechselt jetzt
- ✅ Jede Nummer genau einmal auf beiden Servern (30)
- ✅ Jede Nummer genau einmal in der Datenbank (1)
