# lauf-2

**Ergebnis: bestanden**

- Datum: 26.12.2026 04:53:28
- Commit: 5688332
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: CraftEngine-Item aus den Default-Assets in Inventar und Enderchest, Wechsel hin und zurück. Erwartet: ID und Komponenten gleich, CraftEngine erkennt das Item, Aussehen im Screenshot gleich

## Ablauf

- Szenario `craftengine-einzeln`, Codestand 6acc880600fd
- ✅ CraftEngine kennt die Items

![Enderchest und Inventar auf citybuild](02.png)

- ✅ Gegenprobe: Schwert und Helm sehen verschieden aus
- ✅ Server farmwelt, samt CraftEngine-ID: inventory gleich
- ✅ Server farmwelt, samt CraftEngine-ID: ender_chest gleich

![Enderchest und Inventar auf farmwelt](06.png)

- ✅ Aussehen auf farmwelt gleich
- ✅ Server citybuild, samt CraftEngine-ID: inventory gleich
- ✅ Server citybuild, samt CraftEngine-ID: ender_chest gleich

![Enderchest und Inventar auf citybuild](10.png)

- ✅ Aussehen auf citybuild gleich
- ✅ Client sieht den Slot als eigenes Item, nicht als Goldschwert
