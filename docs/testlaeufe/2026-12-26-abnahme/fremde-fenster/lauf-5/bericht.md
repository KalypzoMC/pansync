# lauf-5

**Ergebnis: bestanden**

- Datum: 26.12.2026 06:46:15
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: A wechselt, während ein eigenes Item in Fenstern anderer Plugins liegt (Händler, Amboss, Werkbank, Handel). Danach schaut B in Enderchest und Inventar von A, A wechselt, B greift zu. Zuletzt versucht B dasselbe, während A noch gesperrt ist. Erwartet: Jedes Item genau einmal und bei A

## Ablauf

- Szenario `fremde-fenster`, Codestand eb515e28d4af
- 2601 liegt im Fenster: {"event":"window","kind":"merchant","type":"MERCHANT","location":"null"}
- ✅ Fenster merchant: Jede Nummer genau einmal (1)
- ✅ Fenster merchant: Alles beim Spieler
- 2602 liegt im Fenster: {"event":"window","kind":"anvil","type":"ANVIL","location":"Location{world=CraftWorld{key=minecraft:overworld},x=0.0,y=-60.0,z=0.0,pitch=0.0,yaw=0.0}"}
- ✅ Fenster anvil: Jede Nummer genau einmal (2)
- ✅ Fenster anvil: Alles beim Spieler
- 2603 liegt im Fenster: {"event":"window","kind":"crafting","type":"WORKBENCH","location":"Location{world=CraftWorld{key=minecraft:overworld},x=0.0,y=-60.0,z=0.0,pitch=0.0,yaw=0.0}"}
- ✅ Fenster crafting: Jede Nummer genau einmal (3)
- ✅ Fenster crafting: Alles beim Spieler
- 2604 liegt im Fenster: {"event":"window","kind":"trade","type":"CHEST","location":"null"}
- ✅ Fenster trade: Jede Nummer genau einmal (4)
- ✅ Fenster trade: Alles beim Spieler
- ✅ B schaut in ender_chest von A
- A geht, B greift danach nach 2610
- ✅ Das Fenster von B ist zu, der Klick geht ins Leere
- Klick im Client: Stopped at step 1: No menu is open
- ✅ Jede Nummer genau einmal auf beiden Servern (5)
- ✅ B schaut in inventory von A
- A geht, B greift danach nach 2611
- ✅ Das Fenster von B ist zu, der Klick geht ins Leere
- Klick im Client: Stopped at step 1: No menu is open
- ✅ Jede Nummer genau einmal auf beiden Servern (6)
- A wartet auf farmwelt, dort liegt noch der alte lokale Stand. B versucht hineinzusehen
- ✅ A ist auf farmwelt noch gesperrt
- ✅ B bekommt ender_chest nicht zu sehen
- ✅ B bekommt inventory nicht zu sehen
- ✅ A wird geladen
- ✅ Jede Nummer genau einmal auf beiden Servern (6)
