# lauf-1

**Ergebnis: bestanden**

- Datum: 26.12.2026 04:39:03
- Commit: 5688332
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: Schallplatte mit nur auf citybuild registriertem Song, einzeln und in einer Shulkerkiste, Wechsel hin und zurück. Erwartet: PanSyncItemUnreadableEvent auf farmwelt, auf citybuild alles wieder vollständig

## Ablauf

- Szenario `unlesbares-item`, Codestand 6acc880600fd
- ✅ Das Event nennt genau die Platten, auch die in der Kiste
- Grund laut Event: Failed to get element totorix:music.pudding from registry minecraft:jukebox_song missed input: {"minecraft:jukebox_playable":"totorix:music.pudding"}
- ✅ Lesbares ist da, die Platten nicht
- A legt auf farmwelt ein Item in den freien Slot der Platte
- ✅ Alle Items von vorher sind unverändert da
- ✅ Kiste und Enderchest-Platte liegen in ihrem alten Slot
- ✅ Jede Nummer genau einmal auf beiden Servern (9)
- ✅ Jede Nummer genau einmal in der Datenbank (9)
