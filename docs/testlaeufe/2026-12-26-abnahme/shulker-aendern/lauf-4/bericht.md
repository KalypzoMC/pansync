# lauf-4

**Ergebnis: nicht bestanden**

- Datum: 26.12.2026 05:47:18
- Commit: fbebbf9
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: A nimmt auf farmwelt ein Item aus der Shulkerkiste, legt ein anderes hinein und wechselt zurück. Erwartet: Die Änderung ist auf citybuild sichtbar, kein Item doppelt oder weg

## Ablauf

- Szenario `shulker-aendern`, Codestand 2f77d2937176
- A stellt die Kiste auf farmwelt auf, nimmt Stapel 305 heraus, legt Gold hinein und baut sie ab

![Offene Kiste auf farmwelt](02.png)

- Beim Aufstellen löscht Minecraft die Nummer der Kiste selbst, der Inhalt behält seine
- ✅ Jede Nummer genau einmal auf beiden Servern (28)
- ✅ Server citybuild: inventory gleich
- ❌ Gold liegt in der Kiste, Stapel 305 nicht mehr: erwartet `[True, False]`, war `[False, False]`
- ❌ Client sieht dasselbe: erwartet `True`, war `False`
- ❌ Jede Nummer genau einmal in der Datenbank (28): erwartet `[300, 301, 302, 303, 304, 305, 306, 307, 308, 309, 310, 311, 312, 313, 314, 315, 316, 317, 318, 319, 320, 321, 322, 323, 324, 325, 326, 3901]`, war `[305]`
- ✅ Jede Nummer genau einmal auf beiden Servern (28)
