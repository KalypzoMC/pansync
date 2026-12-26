# lauf-6

**Ergebnis: bestanden**

- Datum: 26.12.2026 06:32:26
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: A nimmt auf farmwelt ein Item aus der Shulkerkiste, legt ein anderes hinein und wechselt zurück. Erwartet: Die Änderung ist auf citybuild sichtbar, kein Item doppelt oder weg

## Ablauf

- Szenario `shulker-aendern`, Codestand eb515e28d4af
- A stellt die Kiste auf farmwelt auf, nimmt Stapel 305 heraus, legt Gold hinein und baut sie ab

![Offene Kiste auf farmwelt](02.png)

- Beim Aufstellen löscht Minecraft die Nummer der Kiste selbst, der Inhalt behält seine
- ✅ A hat die Kiste wieder
- Am Boden: nichts
- ✅ Jede Nummer genau einmal auf beiden Servern (28)
- ✅ Server citybuild: inventory gleich
- ✅ Gold liegt in der Kiste, Stapel 305 nicht mehr
- ✅ Client sieht dasselbe
- ✅ Jede Nummer genau einmal in der Datenbank (28)
- ✅ Jede Nummer genau einmal auf beiden Servern (28)
