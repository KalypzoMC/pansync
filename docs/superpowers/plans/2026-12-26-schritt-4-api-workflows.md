# Schritt 4: API und Workflows

**Ziel:** Die API aus Abschnitt 8 des Designs ohne `openInventory`, veröffentlicht nach dem Vorbild von Pantheon.

1. `api`: `PanSync` (`whenReady`, `isReady`, `give`, `load`), `PanSyncItems.update`, vier Events. Nur Bukkit-Typen, `compileOnly`, keine Abhängigkeiten im POM.
2. `give`: Schlüssel und Item in einer bedingten Operation. Das Item verlässt die Warteliste in derselben Operation, die das Inventar speichert.
3. Szenarien `api-update` (Kiste, Bündel, Bündel in Kiste, Fehler im fremden Plugin) und `api-give` (hier, anderer Server, offline, volles Inventar, je zweimal derselbe Schlüssel).
4. `.github/workflows/snapshot.yml` und `release.yml`: nur `de.kalypzo:pansync-api`, ohne Agora und Modrinth, Organisation KalypzoMC. Lokal geprüft mit `actionlint`, falls vorhanden, und `generatePomFileForMavenPublication`. Nichts wird hochgeladen.
5. `docs/api.md`.
6. Prüfer.
