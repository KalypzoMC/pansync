# lauf-5

**Ergebnis: bestanden**

- Datum: 26.12.2026 06:45:19
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: citybuild friert ein, ein Admin gibt A frei, A spielt auf farmwelt weiter, danach kommt citybuild mit dem alten Save zurück. Erwartet: Der neue Stand bleibt, der verspätete Save liegt als Datei auf citybuild, kein Item doppelt

## Ablauf

- Szenario `freigabe`, Codestand eb515e28d4af
- citybuild friert ein, 2402 ist noch nicht gespeichert. A wechselt trotzdem und wartet
- ✅ A ist auf farmwelt noch gesperrt
- ✅ Ohne Bestätigung bleibt alles
- ✅ Mit Bestätigung wird A sofort geladen
- ✅ A hat den letzten gespeicherten Stand
- ✅ Der verspätete Save liegt als Datei auf citybuild
- ✅ A hat weiter den neuen Stand
- ✅ Jede Nummer genau einmal auf beiden Servern (2)
- ✅ Jede Nummer genau einmal in der Datenbank (2)
