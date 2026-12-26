# panSync

Überträgt Spielerdaten zwischen Paper-Servern über [Pantheon](https://github.com/KalypzoMC/pantheon), ohne Redis: Inventar, Enderchest, HP, Hunger, XP, Attribute, Effekte, Spielmodus, Hotbar-Slot und PDC.

- **Ein Spieler gehört immer nur einem Server.** Kann der vorherige Server nicht speichern, wird der Spieler nach 10 Sekunden abgewiesen, statt mit einem alten Stand zu spielen.
- **Items gehen nicht still verloren.** Was ein Server nicht lesen kann, bleibt gespeichert.
- **Agora weg oder Server abgestürzt:** Offene Saves liegen in `plugins/panSync/pending` und werden nachgeholt.

| | |
|---|---|
| Für andere Plugins | [docs/api.md](docs/api.md) |
| Design | [docs/superpowers/specs/2026-12-26-pansync-design.md](docs/superpowers/specs/2026-12-26-pansync-design.md) |
| Stand und offene Punkte | [docs/STATUS.md](docs/STATUS.md) |
| Testnetz mit zwei Servern und zwei echten Clients | [dev/README.md](dev/README.md) |

## Betrieb

- Braucht Pantheon 0.7 mit Agora und auf jedem Server eine feste, eigene Node-ID (`PANTHEON_NODE_ID` oder `node-id` in Pantheons `config.yml`). Der Ordner `plugins/panSync` muss einen Neustart überleben.
- `keepInventory` muss auf allen Servern an sein.
- Einem Server beim Stoppen mindestens 30 Sekunden geben.
- **Beim ersten Start kommt niemand herein**, bis einmal für das ganze Netz entschieden ist, was mit den Daten von HuskSync passiert: `/pansync import run` oder, ohne HuskSync, `/pansync import skip confirm`. Siehe [Umstieg von HuskSync](docs/import.md).
- `/pansync release <Spieler>` gibt einen Spieler frei, dessen Server nicht wiederkommt. Nur dann benutzen.
- Liegt etwas in `plugins/panSync/late`, kam ein Save zu spät. Er wurde nicht übernommen und muss von Hand geprüft werden.
