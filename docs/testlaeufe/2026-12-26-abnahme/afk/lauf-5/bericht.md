# lauf-5

**Ergebnis: bestanden**

- Datum: 26.12.2026 06:43:55
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: A steht zwei Minuten still. Erwartet: Inventar und Enderchest werden nicht erneut geschrieben

## Ablauf

- Szenario `afk`, Codestand eb515e28d4af
- ✅ Inventar und Enderchest von A wurden in zwei Minuten nicht geschrieben
- ✅ Gegenprobe: B bekam ein Item, sein Inventar wurde geschrieben
- ✅ Jede Nummer genau einmal in der Datenbank (1)
