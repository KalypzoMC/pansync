# lauf-6

**Ergebnis: bestanden**

- Datum: 26.12.2026 06:14:31
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: Gefüllte Shulkerkiste (27 nummerierte Stapel) im Inventar, A wechselt citybuild -> farmwelt -> citybuild. Erwartet: Alle 27 Slots gleich, geprüft über Client, Server und Datenbank

## Ablauf

- Szenario `shulker-inventar`, Codestand eb515e28d4af
- ✅ Server farmwelt: inventory gleich
- ✅ Client auf farmwelt sieht alle 27 Stapel
- ✅ Jede Nummer genau einmal in der Datenbank (28)
- ✅ Jede Nummer genau einmal auf beiden Servern (28)

![Inventar auf farmwelt](05.png)

- ✅ Server citybuild: inventory gleich
- ✅ Client auf citybuild sieht alle 27 Stapel
- ✅ Jede Nummer genau einmal in der Datenbank (28)
- ✅ Jede Nummer genau einmal auf beiden Servern (28)

![Inventar auf citybuild](10.png)

