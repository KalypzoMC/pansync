# Umstieg von HuskSync

panSync übernimmt von jedem Spieler den neuesten Stand aus HuskSyncs Postgres-Datenbank: Inventar, Enderchest, HP, Hunger, XP, Attribute, Effekte, Spielmodus, Hotbar-Slot und PDC. HuskSyncs Datenbank wird nur gelesen.

**Nicht übernommen** werden Fortschritte (Advancements), Statistiken, Flugstatus und ältere Snapshots, denn panSync überträgt sie nicht. Bilder gesperrter Karten folgen erst mit der Kartenfunktion.

## Ablauf

1. Alle Server mit HuskSync **sauber stoppen**, damit der letzte Stand in der Datenbank liegt. Datenbank sichern.
2. Auf jedem Server das HuskSync-Jar entfernen und panSync einsetzen. Den Ordner `plugins/HuskSync` auf mindestens einem Server stehen lassen, dort stehen die Zugangsdaten.
3. Server starten. Es kommt noch niemand herein.
4. In der Konsole des Servers, der die meisten Items kennt (Datapacks, Songs): `/pansync import check`. Das schreibt nichts. Einzelheiten stehen in `plugins/panSync/import-check.txt`.
5. `/pansync import run`. Danach öffnen alle Server von selbst.

Ein zweiter Lauf überschreibt niemanden, der schon in panSync gespielt hat. Wer nur importiert wurde und seitdem einen neueren Stand in HuskSync hat, bekommt den neueren. Bricht ein Lauf ab oder übernimmt er keinen einzigen Spieler, bleiben alle Server zu.

Ein Server, auf dem HuskSync noch installiert ist, lässt niemanden herein.

## Zurück zu HuskSync und später noch einmal umsteigen

Der Vermerk „Import erledigt“ bleibt stehen, und wer schon in panSync gespielt hat, behält seinen alten Stand. **Ohne die folgenden Schritte spielen beim zweiten Umstieg alle mit altem Inventar.** Deshalb vorher:

1. Alle Server stoppen, Agoras Datenbank sichern.
2. In Agoras Datenbank alles von panSync löschen:
   ```sql
   delete from pantheon_player where namespace in ('pansync', 'pansync_items', 'pansync_give');
   delete from pantheon_doc where data ? 'import';
   ```
   Das löscht auch Geschenke anderer Plugins, die noch nicht abgeholt sind.
3. Auf jedem Server `plugins/panSync/pending` leeren, dort liegen Saves von damals.
4. Oben bei Schritt 1 neu anfangen.

## Wenn etwas nicht aufgeht

| Meldung | Bedeutung | Lösung |
|---|---|---|
| `Hier unlesbar, bleibt gespeichert` | Dieser Server kennt etwas an dem Item nicht. | Nichts nötig, es erscheint auf einem Server, der es kennt. |
| `Daten eines anderen Plugins, nicht übernommen` | Das Plugin hat eigene Daten über HuskSync synchronisiert. | Vor dem Lauf klären, wie das Plugin sie künftig speichert. |
| `NICHT IMPORTIERT … ist gerade auf einem Server` | panSync führt den Spieler als online. | Server leeren und noch einmal `import run`. Ist der Server abgeschaltet: `/pansync release <Spieler>`. |
| `FEHLGESCHLAGEN … ginge etwas verloren` | Beim Heben auf die neue Version verlöre ein Item etwas, oder ein Behälter fehlt im Stand. | Prüfen, dann `/pansync import accept <UUID>` und auf demselben Server, ohne Neustart dazwischen, noch einmal `import run`. |
| `FEHLGESCHLAGEN … beschädigt`, `Unbekanntes Format` oder `nennt keine Version` | Der Stand lässt sich nicht lesen. | Datensatz in HuskSync reparieren und noch einmal `import run`, oder `/pansync import skip <UUID>`: Der Spieler fängt dann mit leerem Inventar, leerer Enderchest und ohne XP an. |

Fehlgeschlagene Spieler werden beim Betreten abgewiesen, alle anderen können spielen.

Spieler, von denen HuskSync keinen Stand hat, gelten als neu. Sie behalten wie bisher, was der erste betretene Server lokal von ihnen kennt.

**Ohne HuskSync:** einmal `/pansync import skip confirm`, für das ganze Netz. Alle Spieler fangen dann mit dem lokalen Stand des ersten betretenen Servers an.
