# lauf-1

**Ergebnis: bestanden**

- Datum: 26.12.2026 04:52:03
- Commit: 5688332
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: Szenarien shulker-inventar, shulker-enderchest und craftengine-shulker auf Paper statt Leaf. Erwartet: Gleiches Ergebnis

## Ablauf

- Szenario `paper`, Codestand 6acc880600fd
- ✅ Beide Server sind Paper
- This server is running Paper version 26.3-273-main@f9a9898 (2026-12-01T09:41:35Z) (Implementing API version 26.3.build.273-stable)
- **shulker_inventory**
- ✅ Server farmwelt: inventory gleich
- ✅ Client auf farmwelt sieht alle 27 Stapel
- ✅ Jede Nummer genau einmal in der Datenbank (28)
- ✅ Jede Nummer genau einmal auf beiden Servern (28)

![Inventar auf farmwelt](08.png)

- ✅ Server citybuild: inventory gleich
- ✅ Client auf citybuild sieht alle 27 Stapel
- ✅ Jede Nummer genau einmal in der Datenbank (28)
- ✅ Jede Nummer genau einmal auf beiden Servern (28)

![Inventar auf citybuild](13.png)

- **shulker_ender_chest**
- ✅ Client sieht in der Enderchest alle 27 Stapel

![Enderchest auf farmwelt](16.png)

- ✅ Server farmwelt: ender_chest gleich
- ✅ Jede Nummer genau einmal in der Datenbank (28)
- ✅ Jede Nummer genau einmal auf beiden Servern (28)
- ✅ Server citybuild: ender_chest gleich
- ✅ Jede Nummer genau einmal auf beiden Servern (28)

![Enderchest auf citybuild](22.png)

- **craftengine_box**
- ✅ CraftEngine erkennt die Items in beiden Kisten
- ✅ Server farmwelt, samt CraftEngine-IDs: inventory gleich
- ✅ Server farmwelt, samt CraftEngine-IDs: ender_chest gleich
- ✅ Server citybuild, samt CraftEngine-IDs: inventory gleich
- ✅ Server citybuild, samt CraftEngine-IDs: ender_chest gleich

![Beide Kisten nach Hin- und Rückweg](29.png)

