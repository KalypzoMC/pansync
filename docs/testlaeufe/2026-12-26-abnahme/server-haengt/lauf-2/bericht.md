# lauf-2

**Ergebnis: bestanden**

- Datum: 26.12.2026 04:59:14
- Commit: 5688332
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: citybuild ist pausiert, A versucht auf farmwelt zu kommen. Erwartet: Kick nach 10 Sekunden, nach dem Fortsetzen Stand vollständig

## Ablauf

- Szenario `server-haengt`, Codestand 6acc880600fd
- ✅ A ist auf farmwelt noch gesperrt
- ✅ Kick mit Meldung
- Kick 9 s nach der ersten Prüfung
- ✅ A wurde nie geladen

Was A sieht:

```
Nothing is shown.
```

- ✅ Nach dem Fortsetzen: Stand vollständig
- ✅ Jede Nummer genau einmal auf beiden Servern (28)
