# Schritt 3: Kern vollständig

**Ziel:** Alle Szenarien außer den API-Szenarien laufen mit echten Clients durch, Störfälle eingeschlossen.

1. `dev/testkit/acceptance.py`: ein Szenario pro Eintrag in `docs/szenarien.json`, Zählung aller Nummern über beide Server und die Datenbank, Berichte nach `docs/testlaeufe/<Datum>-abnahme/<Szenario>/<Lauf>/`.
2. **Codestand** ist der Hash der Git-Bäume von `api`, `paper`, `dev`, `gradle` und der Gradle-Dateien. Berichte und Doku gehören nicht dazu. Gewertet wird nur ein Lauf ohne ungespeicherte Änderungen an diesen Pfaden. `passes` gilt, wenn die letzten drei Läufe auf dem heutigen Stand bestanden sind, und wird bei jedem Lauf für alle Szenarien neu berechnet.
3. Die Störfälle durchspielen, Fehler beheben, je mit Unit-Test, wo es ohne Server geht.
4. Zusätzliche Szenarien: `freigabe` (Admin-Freigabe, der alte Server kommt zurück), `tod` (Wechsel im Todesbildschirm).
5. Prüfer.
