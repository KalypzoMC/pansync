# lauf-1

**Ergebnis: bestanden**

- Datum: 26.12.2026 04:43:52
- Commit: 5688332
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: citybuild wird per kill beendet, während A mit gespeichertem Stand online ist, und startet neu. Erwartet: Bis zum Neustart kein alter Stand auf farmwelt, danach der letzte gespeicherte Stand

## Ablauf

- Szenario `absturz`, Codestand 6acc880600fd
- ✅ 9602 hängt am Mauszeiger und bleibt dort
- Warten auf den regelmäßigen Save von citybuild
- ✅ Jede Nummer genau einmal in der Datenbank (30)
- 9699 kommt nach dem letzten Save dazu und darf beim Absturz fehlen
- ✅ A kam bis farmwelt und wurde dort nach 10 Sekunden abgewiesen
- ✅ A wurde auf farmwelt nie geladen
- ✅ Der Spieler gehört weiter citybuild
- ✅ Der letzte gespeicherte Stand ist da
- ✅ Jede Nummer genau einmal auf beiden Servern (30)
