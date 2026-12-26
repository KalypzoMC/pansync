# panSync-API

Für Paper-Plugins, die mit Spielern arbeiten, deren Inventar panSync zwischen Servern überträgt. Wer sie normal benutzt, kann weder Items verdoppeln noch verlieren.

## Einbinden

```kotlin
repositories {
    mavenCentral()
    maven("https://central.sonatype.com/repository/maven-snapshots/") // nur für -SNAPSHOT
}
dependencies {
    compileOnly("de.kalypzo:pansync-api:<Version>")
}
```

```yaml
# plugin.yml
depend: [panSync]
```

```java
PanSync sync = PanSync.get(this);
```

## Etwas tun, sobald der Spieler geladen ist

Beim `PlayerJoinEvent` hat der Spieler noch seinen **alten lokalen** Stand. Was ein Plugin ihm dort gibt, geht verloren, und panSync warnt im Log.

```java
sync.whenReady(player, p -> p.getInventory().addItem(kit)); // sofort oder nach dem Laden

@EventHandler
public void onReady(PanSyncReadyEvent event) {
    abilities.refreshState(event.getPlayer());
}
```

`whenReady` läuft auf dem Haupt-Thread und höchstens einmal. Geht der Spieler vorher, verfällt es. `sync.isReady(player)` fragt nur nach.

## Items beim Laden aktualisieren

```java
@EventHandler
public void onLoad(PanSyncLoadEvent event) {
    event.updateItems(item -> registry.resolve(item).orElse(item));
}
```

- Die Funktion sieht jedes Item einzeln, auch die in Shulkerkisten und Bündeln, von innen nach außen.
- Eine Kiste wird nur neu geschrieben, wenn sich darin etwas geändert hat.
- Wirft die Funktion einen Fehler, bleibt dieses Item, wie es war.
- Hier nie das Inventar anfassen, der Spieler ist noch leer.

Für Items, die panSync nie sieht, etwa in einer Truhe: `PanSyncItems.update(item, fn)`.

## Unlesbare Items retten

Fehlt einem Server etwas, das ein Item braucht, zum Beispiel ein Song, bleibt es gespeichert und kommt auf dem nächsten passenden Server zurück. Ein Plugin kann es ersetzen:

```java
@EventHandler
public void onUnreadable(PanSyncItemUnreadableEvent event) {
    if (event.nbt().contains("totorix:music.pudding")) event.replaceWith(puddingDisc());
}
```

Liegt es in einer Kiste, nennt das Event genau dieses Item. Mit Ersatz ist die Kiste wieder da, der übrige Inhalt unverändert.

## Einem Spieler etwas geben, egal wo er ist

```java
sync.give(uuid, "foundation:certificate/42", certificate)
    .thenAccept(result -> ...); // QUEUED oder ALREADY_GIVEN
```

- Gilt für Spieler hier, auf einem anderen Server und offline. Das Item kommt an, sobald der Spieler bereit ist und Platz hat.
- Derselbe Schlüssel gibt nie zweimal. **Scheitert das Future, einfach mit demselben Schlüssel noch einmal aufrufen.** Ein neuer Schlüssel könnte das Item verdoppeln.
- Leere Items, Stapel über 99 und Schlüssel mit Leerzeichen lehnt `give` sofort mit einer `IllegalArgumentException` ab.
- Beim Ankommen feuert `PanSyncDeliveredEvent` mit Schlüssel und Item.

## Den letzten Stand lesen

```java
sync.load(uuid).thenAcceptAsync(state -> ..., pantheon.mainThread());
```

`PlayerState` enthält Inventar und Enderchest als Kopien in Bukkits Slot-Reihenfolge, dazu die unlesbaren Items. Bei Spielern, die online sind, kann der Stand bis zu einer Minute alt sein.

## Zusagen

- Ab `PanSyncReadyEvent` gehört der Spieler diesem Server, Inventar und Werte sind verbindlich.
- Gespeichert wird im `PlayerQuitEvent` mit `HIGHEST`. Änderungen bis einschließlich `HIGH` sind dabei.
- Alle Events laufen auf dem Haupt-Thread. Bei Futures ist der Thread offen.
- SemVer: Veraltetes bleibt mindestens eine Minor-Version als `@Deprecated` erhalten.

## Von HuskSync umsteigen

Die Daten der Spieler übernimmt [`/pansync import`](import.md). Für Plugins gilt:

| HuskSync | panSync |
|---|---|
| `BukkitSyncCompleteEvent` | `PanSyncReadyEvent` oder `whenReady` |
| `BukkitPreSyncEvent`, Snapshot auspacken, ändern, einpacken | `PanSyncLoadEvent.updateItems` |
| `getCurrentData`, `getLatestSnapshot` | `load` |
| `editCurrentData`, `setCurrentData`, um ein Item zu geben | `give` |
| `Data.Items`, `OnlineUser` | `ItemStack`, `Player` |
| Prüfen, ob der Spieler gesperrt ist | `isReady` |

Eigene Daten gehören in `player.data()` von Pantheon. Was fest zum Inventarstand gehören muss, kommt in den PDC des Spielers.
