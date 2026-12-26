# lauf-4

**Ergebnis: bestanden**

- Datum: 26.12.2026 06:16:28
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: Schallplatte mit nur auf citybuild registriertem Song, einzeln und in einer Shulkerkiste, Wechsel hin und zurück. Erwartet: PanSyncItemUnreadableEvent auf farmwelt, auf citybuild alles wieder vollständig

## Ablauf

- Szenario `unlesbares-item`, Codestand eb515e28d4af
- ✅ Das Event nennt genau die Platten, auch die in der Kiste
- Grund laut Event: Failed to get element totorix:music.pudding from registry minecraft:jukebox_song missed input: {"minecraft:jukebox_playable":"totorix:music.pudding"}
- ✅ Auf farmwelt fehlen Platten und Kisten ganz, alles andere ist da
- A legt auf farmwelt ein Item in den freien Slot der Platte
- ✅ Alle Items von vorher sind unverändert da
- ✅ Kiste und Enderchest-Platte liegen in ihrem alten Slot
- ✅ Jede Nummer genau einmal auf beiden Servern (9)
- ✅ Jede Nummer genau einmal in der Datenbank (9)
