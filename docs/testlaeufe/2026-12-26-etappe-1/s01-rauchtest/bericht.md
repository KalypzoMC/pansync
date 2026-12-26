# s01-rauchtest

**Ergebnis: bestanden**

- Datum: 26.12.2026 04:32:19
- Commit: f1727de
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: Beide Clients spielen, A bewegt ein Item und wechselt hin und zurück

## Ablauf

- A hat einen nummerierten Diamanten in Slot 0 und bewegt ihn nach Slot 9
- ✅ Client sieht das Item im neuen Slot

![Inventar](02.png)

- ✅ Server sieht das Item im neuen Slot
- ✅ A ist auf farmwelt
- ✅ Join steht im Log von farmwelt
- ✅ A ist auf citybuild
- ✅ Join steht im Log von citybuild
