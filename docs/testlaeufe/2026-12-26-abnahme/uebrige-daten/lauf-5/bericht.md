# lauf-5

**Ergebnis: bestanden**

- Datum: 26.12.2026 06:33:58
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: HP, Attribute, XP, Hunger, Effekte, Spielmodus, PDC und Hotbar-Slot, Wechsel hin und zurück. Erwartet: Alle Werte gleich

## Ablauf

- Szenario `uebrige-daten`, Codestand eb515e28d4af
- ✅ Ausgangslage: 37.5 von 42 HP
- ✅ Wirkungsdauern auf farmwelt laufen weiter (höchstens 30 s)
- ✅ Alle Werte auf farmwelt gleich
- ✅ Wirkungsdauern auf citybuild laufen weiter (höchstens 30 s)
- ✅ Alle Werte auf citybuild gleich

Werte:

```
{
 "health": 37.5,
 "absorption": 0.0,
 "food": 13,
 "saturation": 2.5,
 "level": 17,
 "exp": 0.42553192,
 "total_exp": 30,
 "game_mode": "ADVENTURE",
 "slot": 4,
 "pdc": "hallo",
 "max_health": "30.0 [minecraft:effect.health_boost 8.0 ADD_NUMBER, probe:plate 4.0 ADD_NUMBER]",
 "max_absorption": "6.0 []",
 "luck": "0.0 [probe:luck 2.0 ADD_NUMBER]",
 "scale": "1.25 []",
 "step_height": "0.6 []",
 "gravity": "0.08 []",
 "effect health_boost": "1 false true true",
 "duration health_boost": 11947,
 "effect night_vision": "0 false false false",
 "duration night_vision": -1,
 "effect speed": "2 false true true hidden 0",
 "duration speed": 5941
}
```


![Anzeige des Clients](07.png)

