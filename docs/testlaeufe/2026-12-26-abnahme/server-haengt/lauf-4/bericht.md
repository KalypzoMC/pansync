# lauf-4

**Ergebnis: bestanden**

- Datum: 26.12.2026 06:22:59
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: citybuild ist pausiert, A versucht auf farmwelt zu kommen. Erwartet: Kick nach 10 Sekunden, nach dem Fortsetzen Stand vollständig

## Ablauf

- Szenario `server-haengt`, Codestand eb515e28d4af
- ✅ A ist auf farmwelt noch gesperrt
- ✅ Kick mit Meldung
- ✅ Kick 9 bis 12 Sekunden nach dem Beitritt
- ✅ A wurde nie geladen

Was A sieht:

```
Nothing is shown.
```

- ✅ Nach dem Fortsetzen: Stand vollständig
- ✅ Jede Nummer genau einmal auf beiden Servern (28)
