# lauf-2

**Ergebnis: bestanden**

- Datum: 26.12.2026 05:00:22
- Commit: 5688332
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: citybuild wird mit zwei Spielern online normal gestoppt. Erwartet: Beide Stände vollständig auf farmwelt

## Ablauf

- Szenario `geordneter-stopp`, Codestand 6acc880600fd
- B hat 9921 im Fenster eines Handels-Plugins, das es beim Schließen zurückgibt
- A hat ein Amboss-Menü eines Plugins offen, 9930 ist ein Knopf darin und darf kein Item werden
- ✅ A hat ein Item am Mauszeiger
- ✅ PanTestA ist auf farmwelt geladen
- ✅ PanTestB ist auf farmwelt geladen
- ✅ PanTestA: Stand vollständig
- ✅ PanTestB: Stand vollständig
- ✅ Jede Nummer genau einmal auf beiden Servern (59)
