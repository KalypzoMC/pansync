# lauf-5

**Ergebnis: bestanden**

- Datum: 26.12.2026 06:33:13
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: CraftEngine-Items in Shulkerkisten, je eine in Inventar und Enderchest, Wechsel hin und zurück. Erwartet: ID und Komponenten gleich, CraftEngine erkennt die Items

## Ablauf

- Szenario `craftengine-shulker`, Codestand eb515e28d4af
- ✅ CraftEngine erkennt die Items in beiden Kisten

![Beide Kisten auf citybuild vor dem Wechsel](02.png)

- ✅ Client sieht je zwei Items mit Topas
- ✅ Server farmwelt, samt CraftEngine-IDs: inventory gleich
- ✅ Server farmwelt, samt CraftEngine-IDs: ender_chest gleich

![Beide Kisten auf farmwelt](06.png)

- ✅ Client auf farmwelt sieht denselben Inhalt
- ✅ Nichts liegt am Boden
- ✅ Server citybuild, samt CraftEngine-IDs: inventory gleich
- ✅ Server citybuild, samt CraftEngine-IDs: ender_chest gleich

![Beide Kisten auf citybuild](11.png)

- ✅ Client auf citybuild sieht denselben Inhalt
- ✅ Nichts liegt am Boden
- ✅ Server farmwelt, samt CraftEngine-IDs: inventory gleich
- ✅ Server farmwelt, samt CraftEngine-IDs: ender_chest gleich

![Beide Kisten auf farmwelt](16.png)

- ✅ Client auf farmwelt sieht denselben Inhalt
- ✅ Nichts liegt am Boden
- A stellt die Kiste auf farmwelt auf und öffnet sie

![Offene Kiste mit CraftEngine-Items auf farmwelt](20.png)

