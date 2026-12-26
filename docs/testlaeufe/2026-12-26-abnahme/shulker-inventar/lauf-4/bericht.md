# lauf-4

**Ergebnis: nicht bestanden**

- Datum: 26.12.2026 05:41:31
- Commit: 86b8726
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: Gefüllte Shulkerkiste (27 nummerierte Stapel) im Inventar, A wechselt citybuild -> farmwelt -> citybuild. Erwartet: Alle 27 Slots gleich, geprüft über Client, Server und Datenbank

## Ablauf

- Szenario `shulker-inventar`, Codestand 1a5ebf3a7c8c
- ✅ Server farmwelt: inventory gleich
- ✅ Client auf farmwelt sieht alle 27 Stapel
- ✅ Jede Nummer genau einmal in der Datenbank (28)
- ❌ Jede Nummer genau einmal auf beiden Servern (28): erwartet `[1, 100, 101, 102, 103, 104, 105, 106, 107, 108, 109, 110, 111, 112, 113, 114, 115, 116, 117, 118, 119, 120, 121, 122, 123, 124, 125, 126]`, war `[1, 100, 101, 102, 103, 104, 105, 106, 107, 108, 109, 110, 111, 112, 113, 114, 115, 116, 117, 118, 119, 120, 121, 122, 123, 124, 125, 126, 1105]`

![Inventar auf farmwelt](05.png)

- ✅ Server citybuild: inventory gleich
- ✅ Client auf citybuild sieht alle 27 Stapel
- ✅ Jede Nummer genau einmal in der Datenbank (28)
- ❌ Jede Nummer genau einmal auf beiden Servern (28): erwartet `[1, 100, 101, 102, 103, 104, 105, 106, 107, 108, 109, 110, 111, 112, 113, 114, 115, 116, 117, 118, 119, 120, 121, 122, 123, 124, 125, 126]`, war `[1, 100, 101, 102, 103, 104, 105, 106, 107, 108, 109, 110, 111, 112, 113, 114, 115, 116, 117, 118, 119, 120, 121, 122, 123, 124, 125, 126, 1105]`

![Inventar auf citybuild](10.png)

