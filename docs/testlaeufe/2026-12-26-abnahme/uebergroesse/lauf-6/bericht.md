# lauf-6

**Ergebnis: bestanden**

- Datum: 26.12.2026 07:04:00
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: A hat Stapel über 99, lose und in einer Shulkerkiste, und wechselt hin und zurück. Erwartet: Lose Mengen, die Kiste und ihr übriger Inhalt bleiben erhalten. Den zu großen Stapel in der Kiste gibt Minecraft selbst nicht heraus, sein Verlust steht im Log

## Ablauf

- Szenario `uebergroesse`, Codestand eb515e28d4af
- Ein Plugin gibt A 150 Diamanten in einem Stapel und eine Kiste, in der neben Holz ein Stapel aus 120 Smaragden liegt. Den gibt Minecraft selbst nicht mehr heraus
- ✅ Der Verlust steht im Log
- ✅ farmwelt: Loser Stapel vollständig, Kiste und übriger Inhalt da
- ✅ citybuild: Loser Stapel vollständig, Kiste und übriger Inhalt da
