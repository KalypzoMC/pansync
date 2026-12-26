# lauf-5

**Ergebnis: bestanden**

- Datum: 26.12.2026 06:45:34
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: A stirbt mit gefüllter Shulkerkiste (keepInventory an) und wechselt im Todesbildschirm. Erwartet: A lebt auf farmwelt mit vollen HP, Items und Level vollständig

## Ablauf

- Szenario `tod`, Codestand eb515e28d4af
- ✅ A sieht den Todesbildschirm
- ✅ A lebt mit vollen HP und behält die Level
- ✅ Jede Nummer genau einmal auf beiden Servern (28)
- Zweiter Tod: Ein Plugin nimmt die Level und gibt 30 Punkte
- ✅ A hat genau diese Punkte
- ✅ Jede Nummer genau einmal auf beiden Servern (28)
