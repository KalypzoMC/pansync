# lauf-2

**Ergebnis: bestanden**

- Datum: 26.12.2026 04:53:51
- Commit: 5688332
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: Das CraftEngine-Item ist auf farmwelt nicht definiert, A wechselt hin und zurück. Erwartet: Auf citybuild ist das Item wieder vollständig da

## Ablauf

- Szenario `craftengine-fehlt`, Codestand 6acc880600fd
- ✅ citybuild kennt die Mütze
- ✅ farmwelt kennt sie nicht
- ✅ Das Item ist trotzdem vollständig
- ✅ Zurück auf citybuild, samt CraftEngine-ID: inventory gleich
- ✅ Zurück auf citybuild, samt CraftEngine-ID: ender_chest gleich
