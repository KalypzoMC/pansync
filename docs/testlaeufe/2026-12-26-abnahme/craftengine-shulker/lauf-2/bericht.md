# lauf-2

**Ergebnis: bestanden**

- Datum: 26.12.2026 04:53:41
- Commit: 5688332
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: CraftEngine-Items in Shulkerkisten, je eine in Inventar und Enderchest, Wechsel hin und zurück. Erwartet: ID und Komponenten gleich, CraftEngine erkennt die Items

## Ablauf

- Szenario `craftengine-shulker`, Codestand 6acc880600fd
- ✅ CraftEngine erkennt die Items in beiden Kisten
- ✅ Server farmwelt, samt CraftEngine-IDs: inventory gleich
- ✅ Server farmwelt, samt CraftEngine-IDs: ender_chest gleich
- ✅ Server citybuild, samt CraftEngine-IDs: inventory gleich
- ✅ Server citybuild, samt CraftEngine-IDs: ender_chest gleich

![Beide Kisten nach Hin- und Rückweg](06.png)

