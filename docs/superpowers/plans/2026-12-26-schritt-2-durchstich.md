# Schritt 2: Durchstich

**Ziel:** Eine gefüllte Shulkerkiste und ein CraftEngine-Item wechseln echt den Server, über den echten Schreibweg des Designs.

**Grundlage aus Schritt 1:** Velocity trennt A rund 250 ms vor dem Join auf B. Die Sperre dauert im Median 22 ms. Paper wirft bei unlesbaren Items einen Fehler. Beim Stopp laufen die Plugins vor den Spielern aus.

**Module**
- `api`: `PanSync`, `PanSyncItems`, `PlayerState`, `PlayerContainer`, `UnreadableItem`, `GiveResult`, Events.
- `paper`: das Plugin.

**Klassen in `paper`**
- `Fields`: Namespaces `pansync` (Besitz, kleine Werte), `pansync_items` (Inventar, Enderchest, Unlesbares), `pansync_give` (Zustellungen).
- `PlayerData`: der gespeicherte Stand als Record, nur Strings und Zahlen, damit er als Datei und als Operation gleich aussieht.
- `Snapshot`: Spieler zu `PlayerData` und zurück.
- `ItemCodec`: Item zu Base64 und zurück, mit Verlustprüfung und Suche nach dem Übeltäter in Kisten und Bündeln.
- `Storage`: Übernahme, Save, Freigabe als bedingte Operationen, dazu `pending` und `late`.
- `Session`, `Sessions`: Zustand pro Spieler (gesperrt, bereit, verloren), Ablauf bei Join und Quit.
- `LockListener`: was während der Sperre verboten ist.
- `PanSyncPlugin`: Start, Türsteher, Stopp.

**Reihenfolge:** `api` und Codec mit Tests, dann `Storage`, dann `Sessions`, dann das Szenario mit echten Clients.

**Prüfung:** `shulker-inventar`, `shulker-enderchest`, `craftengine-einzeln`, `craftengine-shulker` laufen einmal durch.
