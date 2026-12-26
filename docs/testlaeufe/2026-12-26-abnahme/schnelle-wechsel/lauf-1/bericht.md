# lauf-1

**Ergebnis: bestanden**

- Datum: 26.12.2026 04:41:03
- Commit: 5688332
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: A und B wechseln je 20-mal direkt hintereinander, gegenläufig. Erwartet: Beide Stände vollständig, kein Kick

## Ablauf

- Szenario `schnelle-wechsel`, Codestand 6acc880600fd
- Befehl bis fertig geladen: Median 455 ms, p95 480 ms, Maximum 519 ms, 40 Werte
- ✅ Kein Kick
- ✅ PanTestA: inventory gleich
- ✅ PanTestA: ender_chest gleich
- ✅ PanTestA: values gleich
- ✅ PanTestB: inventory gleich
- ✅ PanTestB: ender_chest gleich
- ✅ PanTestB: values gleich
- ✅ Jede Nummer genau einmal auf beiden Servern (56)
