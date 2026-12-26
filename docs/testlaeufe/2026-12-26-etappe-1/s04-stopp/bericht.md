# s04-stopp

**Ergebnis: bestanden**

- Datum: 26.12.2026 03:10:35
- Commit: 4bfcc97
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar
- Erwartet: Beobachtet: Reihenfolge von Disable und Quit, ob der Save ankommt, wo das Item landet

## Ablauf


![Item am Mauszeiger](00.png)

- Ereignisse beim Stopp: disable, saved
- ✅ onDisable läuft, während der Spieler noch online ist
- ✅ Kein PlayerQuitEvent mehr an Plugins
- Am Mauszeiger in onDisable: DIAMOND
- ✅ Ein Save aus onDisable kommt noch an
- Nach dem Neustart liegt das Item auf dem Boden
- ✅ Fundort beobachtet
