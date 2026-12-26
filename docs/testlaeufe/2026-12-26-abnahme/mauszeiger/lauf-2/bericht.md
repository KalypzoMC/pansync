# lauf-2

**Ergebnis: bestanden**

- Datum: 26.12.2026 04:55:43
- Commit: 5688332
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: A wechselt mit einem Item am Mauszeiger und offenem Inventar. Erwartet: Das Item ist genau einmal da

## Ablauf

- Szenario `mauszeiger`, Codestand 6acc880600fd
- Inventar offen: 1201 am Mauszeiger, 1202 im Handwerksfeld
- ✅ Lage vor dem Wechsel

![Vor dem Wechsel](03.png)

- ✅ Jede Nummer genau einmal auf beiden Servern (3)
- ✅ Alle drei liegen im Inventar
- Enderchest offen: 1201 am Mauszeiger, 1203 liegt in der Truhe
- ✅ 1201 am Mauszeiger
- ✅ Jede Nummer genau einmal auf beiden Servern (3)
- ✅ Alles im Inventar oder in der Enderchest
- Volles Inventar: 1201 am Mauszeiger hat keinen Platz
- ✅ Jede Nummer genau einmal in der Datenbank (38)
- ✅ Nach dem Platzmachen ist auch 1201 da (37)
