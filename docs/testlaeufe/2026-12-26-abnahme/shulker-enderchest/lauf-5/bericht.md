# lauf-5

**Ergebnis: bestanden**

- Datum: 26.12.2026 06:14:48
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: Dieselbe Kiste liegt in der Enderchest, A öffnet sie nach dem Wechsel auf farmwelt. Erwartet: Alle 27 Slots gleich, geprüft über Client, Server und Datenbank

## Ablauf

- Szenario `shulker-enderchest`, Codestand eb515e28d4af
- ✅ Client sieht in der Enderchest alle 27 Stapel

![Enderchest auf farmwelt](02.png)

- ✅ Server farmwelt: ender_chest gleich
- ✅ Jede Nummer genau einmal in der Datenbank (28)
- ✅ Jede Nummer genau einmal auf beiden Servern (28)
- ✅ Server citybuild: ender_chest gleich
- ✅ Jede Nummer genau einmal auf beiden Servern (28)
- ✅ Jede Nummer genau einmal in der Datenbank (28)
- ✅ Client auf citybuild sieht alle 27 Stapel

![Enderchest auf citybuild](10.png)

