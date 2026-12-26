# panSync: Design (Stand 26.12.2026, noch nichts gebaut)

## 1. Ziel
Ein Paper-Plugin ersetzt HuskSync auf allen Servern, auf denen es heute läuft. Es speichert über Pantheon, ohne Redis und ohne Fabric. Alle Server mit panSync teilen sich einen Stand.

**Warum:**
- HuskSync-Updates kommen zu spät.
- Items, die HuskSync nicht lesen kann, gehen verloren.

**Wäre trotz funktionierender Technik ein Fehlschlag:** doppelte Items, still verschwundene Items oder ein Spieler, der mit altem Stand spielt.

**Nicht in Version 1:** Fabric, Folia, Gruppen mit getrennten Inventaren, Statistiken, Advancements, Position, wachsende Karten, Befehl für komplettes Zurücksetzen.

## 2. Was übertragen wird
- Von dir gewünscht: Inventar, Enderchest, HP, Attribute, PDC, XP, Effekte, Spielmodus, Karten, Snapshots.
- Von mir ergänzt: Hunger, gewählter Hotbar-Slot.
- Attribute: dieselbe Liste wie in eurer HuskSync-Config (max_health, max_absorption, luck, scale, step_height, gravity). Modifikatoren von Effekten, vom Kreativmodus und von getragenen Items werden nicht gespeichert, die setzt das Spiel selbst.
- PDC: Der gespeicherte Stand ersetzt den lokalen.

## 3. Ansätze
**Eigenbau oder HuskSync behalten**
- **Eigenbau (dein Wunsch):** löst Updates, Item-Verlust, Redis und die umständliche API zusammen. Preis: Der kritischste Teil des Netzwerks ist dann eigener Code.
- Eigener HuskSync-Fork (von dir verworfen, auch als Übergang): Unlesbare Items zu behalten wäre dort ein kleiner Eingriff. Redis, Abstraktionsschicht, NBT-API und die Pflege bei jedem Minecraft-Update blieben.
- Eure Roadmap in `ai-knowledge` rät bisher vom Ersetzen ab („Risiko ohne Gegenwert“). Sie wird beim Umstieg angepasst.

**Übergabe zwischen Servern**
- **Besitzer-Feld in den Spielerdaten (von dir gewählt):** kommt mit der heutigen Pantheon-API aus und bleibt bei Abstürzen sicher.
- B fragt A nach dem Stand: scheitert, wenn A hängt.
- Sperre in Agora: sauber, aber Änderungen in zwei weiteren Repos.

**Speicherort**
- **`player.data()` (nach deinem Einwand gewählt):** beim Login schon geladen, B erfährt Änderungen sofort.
- Eigener Store: entlastet Lobby und Ranglisten, muss aber extra geladen werden.

**Item-Format**
- **Bytes von Paper, `ItemStack#serializeAsBytes` (mein Vorschlag):** hebt alte Items beim Laden selbst auf die neue Minecraft-Version.
- Item-NBT-API: nicht nötig, siehe Abschnitt 4.

## 4. Meinung zur Item-NBT-API: nein
- Deine Fehlermeldung lief durch genau diese Bibliothek. Sie nutzt am Ende Minecrafts eigenen Item-Leser, und dem fehlte der Song. Mit ihr wäre die Platte genauso verloren gegangen.
- Sie braucht für neue Minecraft-Versionen ein eigenes Update. HuskSync musste für 26.4 darauf warten. Das ist eines der Probleme, die wir loswerden wollen.
- Paper kann Items und PDC selbst in Bytes umwandeln und zurück.
- Nur der Import muss HuskSyncs Textformat lesen. Dafür reicht voraussichtlich `adventure-nbt`, eine kleine Bibliothek ohne Minecraft-Interna. *(Gemessen in Etappe 1: Sie liest alle 34.586 Items des Dumps. Gemischte Listen müssen dafür erlaubt werden.)*

## 5. Übergabe
**Felder:** `holder` (Server), `holder_token` (zufällig pro Übernahme), `save_no` (steigt mit jedem Save), die letzten 20 Save-Kennungen, `data_version` und die Spielerdaten. Inventar und Enderchest liegen in einem zweiten Namespace, damit eine XP-Änderung nicht jedes Mal das ganze Inventar mitschickt. Eine Operation umfasst beide.

**Join auf B**
1. Der Spieler ist ab dem Join gesperrt: keine Bewegung, keine Klicks, keine Befehle, kein Schaden, nichts aufheben oder fallen lassen.
2. B übernimmt atomar, nur wenn `holder` leer ist. Sonst wartet B auf die Meldung von Pantheon und fragt zusätzlich jede Sekunde nach.
3. Nach der Übernahme liest B den Stand einmal frisch *(zugesagt ist der Stand im Speicher nicht; gemessen in Etappe 1: nie veraltet)*, wendet ihn an, feuert die Events und hebt die Sperre auf.
4. Nach 10 Sekunden ohne Übernahme: Kick mit Meldung.
5. Geht der Spieler während der Sperre, wird nie gespeichert. Eine schon gelungene Übernahme gibt B zurück.
6. Kommt auf die Übernahme keine Antwort, kann sie trotzdem gelungen sein. Findet B sein eigenes Token vor, gilt sie als gelungen. Nach einem Kick wiederholt B die Freigabe, bis sie bestätigt ist.

**Speichern auf A**
- Jeder Schreibvorgang, auch für kleine Werte, ist an `holder_token` und eine höhere `save_no` gebunden. Ein verspäteter älterer Save kann damit keinen neueren überschreiben.
- Gehört der Spieler A nicht mehr, lehnt die Datenbank den Save ab, und A kickt den Spieler.
- Beim Quit gehen Daten und Freigabe in einer einzigen Operation raus.
- Kommt keine Antwort, liegt der Save als Datei in `plugins/panSync/pending` und wird wiederholt, auch nach einem Neustart. An den letzten Save-Kennungen erkennt A, ob er schon angekommen war.
- Ein Item am Mauszeiger oder im eigenen Handwerksfeld legt A beim Quit selbst ins Inventar. Ist es voll, wird es zugestellt wie bei `give`. Der Server würde es erst nach dem Quit-Event auf den Boden werfen *(gemessen in Etappe 1)*.
- Beim Stoppen laufen Plugins vor den Spielern aus, ein Quit-Event kommt nicht mehr *(gemessen in Etappe 1)*. Deshalb schließt A in `onDisable` offene Inventare, schreibt alle Dateien, sendet dann und löscht sie nach der Bestätigung.
- *(Geändert bei der Umsetzung)* Fremde Fenster schließt A schon, wenn das erste Plugin ausgeht. In `onDisable` hören die anderen Plugins nicht mehr zu und könnten ihre Items nicht zurückgeben.
- *(Geändert)* Auch beim Quit entsteht zuerst die Datei. Sonst kostet ein Absturz in den Sekunden bis zur Antwort den letzten Stand.
- *(Geändert)* Regelmäßige Saves enthalten auch Mauszeiger und eigenes Handwerksfeld. Nach einem Absturz liegt das Item in einem freien Slot.
- *(Ergänzt)* Die Node-ID kommt wie bei Pantheon aus der Umgebung oder aus dessen `config.yml`.

**Start, Absturz und Admin-Freigabe**
- A arbeitet beim Start zuerst `pending` ab und gibt danach alle Spieler frei, die noch auf A eingetragen sind, jeweils nur mit dem gelesenen Token. Bis das fertig ist, lässt A niemanden herein.
- Startet Pantheon nicht, lässt panSync niemanden herein. Sonst würden Spieler mit altem lokalem Inventar spielen.
- `/pansync release <Spieler>` gibt von Hand frei, wenn ein Server nicht wiederkommt. Der Befehl warnt und verlangt eine Bestätigung. Läuft A doch noch, kickt A den Spieler, sobald es die Änderung sieht.
- Kommt danach noch ein alter Save von A, der nie angekommen war, überschreibt er nichts. Er landet als Snapshot „verspätet“, mit Warnung im Log.

**Bekannte Grenzen bei einem harten Absturz (`kill -9`)**
- Es fehlt, was seit dem letzten erfolgreichen Save passiert ist.
- **Spieler und Kiste:** Welt und Inventar werden getrennt gespeichert. Ein kurz vorher bewegtes Item kann fehlen oder doppelt sein. Ein kürzerer Welt-Autosave (laut Config-Backup 5 Minuten) verkleinert das.
- **Spieler und Spieler:** Gibt X ein Item an Y und nur einer von beiden wurde danach gespeichert, ist es nach dem Absturz doppelt oder weg.
- **Freigabe von Hand**, während A eingefroren ist: Was der Spieler seit dem letzten Save in Kisten gelegt hat, kann doppelt sein.

## 6. Speichern
- Alle 60 Sekunden pro Spieler, zeitlich verteilt, dazu beim Quit.
- Inventar und Enderchest werden mit dem letzten Stand verglichen. Sind sie gleich (z. B. AFK), werden sie weder umgewandelt noch geschrieben. Kleine Werte wie XP werden einzeln geschrieben, wenn sie sich ändern.
- Kein eigener Save beim Tod. Wer tot geht, wird als lebend mit vollen HP gespeichert. Voraussetzung ist `keepInventory` auf allen Servern mit panSync, auch in der Farmwelt.
- Stammt ein Stand von einer neueren Minecraft-Version als der Server: Kick mit Meldung statt Teilverlust.
- Kein gespeicherter Stand vorhanden: Der lokale Stand des Servers wird übernommen, damit nichts verschwindet.

## 7. Items, die sich nicht lesen lassen
- Jeder Slot wird einzeln gespeichert und gelesen. Ein kaputtes Item betrifft nie den Rest.
- „Unlesbar“ heißt nicht nur Fehlermeldung: Fehlt dem gelesenen Item gegenüber den gespeicherten Bytes etwas, zählt es auch als unlesbar. Sonst käme die Platte ohne ihren Song zurück, und der nächste Save machte das endgültig. *(Gemessen in Etappe 1: Paper wirft bei der Platte einen Fehler. Der Vergleich bleibt als zweites Netz, bei Ständen derselben Minecraft-Version.)*
- Es bleibt als Bytes in einem eigenen Feld erhalten und wird bei jedem Laden neu versucht. Klappt es, kommt es in seinen Slot, sonst in den nächsten freien. Ist alles voll, bleibt es gespeichert.
- Der Spieler bekommt einen Hinweis, das Log Item, Slot und Grund.
- Das gilt auch für eine Shulkerkiste, in der ein unlesbares Item liegt: Sie bleibt als Ganzes erhalten.
- *(Gemessen)* Auf dem Server, der das Item nicht lesen kann, fehlt deshalb die ganze Kiste samt lesbarem Inhalt. Auf einem anderen Server ist alles wieder da.
- *(Gemessen)* Lose Stapel über 99 teilt panSync auf. Einen zu großen Stapel in einer Kiste gibt Minecraft nicht mehr heraus: Er geht mit Log-Eintrag verloren, die Kiste und der Rest bleiben.

## 8. API für andere Plugins
**Leitlinie:** Die vier häufigen Aufgaben brauchen je einen Aufruf. Wer die API normal benutzt, kann weder Items verdoppeln noch verlieren.

**Einbinden**
- **Veröffentlichung per GitHub Actions, wie bei Pantheon:** Repo `KalypzoMC/panSync`, dieselben Organisations-Secrets (`MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD`, `SIGNING_KEY`, `SIGNING_KEY_ID`, `SIGNING_KEY_PASSWORD`) und dasselbe Gradle-Plugin (`com.vanniktech.maven.publish`).
  - Push auf `main`: bauen, testen, `-SNAPSHOT` von `pansync-api` veröffentlichen.
  - Tag `v<Version>`: bauen, testen, `pansync-api` auf Maven Central veröffentlichen und das Plugin-Jar an ein GitHub-Release hängen.
  - Nur `pansync-api` geht nach Maven Central, das Plugin selbst nicht. Modrinth ist nicht vorgesehen.
  - Eingerichtet wird das zu Beginn von Etappe 2, zusammen mit dem Modul `api`.
- Eigenes Artefakt `de.kalypzo:pansync-api` auf Maven Central, als `compileOnly`. Es enthält nur die API und bringt keine Bibliotheken mit. `abilities` spricht HuskSync heute per Reflection an, weil dessen Jar eine fremde Adventure-Version mitbringt.
- **Nur Bukkit-Typen, keine eigene Abstraktion:** `ItemStack`, `Player`, `PotionEffect`, `GameMode`. Keine Hüllklassen wie `Data.Items` oder `OnlineUser` und kein plattformneutrales Modul. Es gibt nur zwei Module, `api` und `paper`.
- Aufbau wie bei Pantheon: `PanSync.get(plugin)`, Futures, `Optional`, `@Nullable` per JSpecify.

**Aufgabe 1: etwas tun, sobald der Spieler fertig geladen ist**
```java
@EventHandler
public void onReady(PanSyncReadyEvent event) {
    abilities.refreshState(event.getPlayer());
}

sync.whenReady(player, p -> p.getInventory().addItem(kit)); // sofort oder nach dem Sync
sync.isReady(player);
```
- `whenReady` läuft auf dem Haupt-Thread, höchstens einmal. Geht der Spieler vorher, verfällt es.

**Aufgabe 2: Items beim Laden aktualisieren oder retten**
```java
@EventHandler
public void onLoad(PanSyncLoadEvent event) {
    event.updateItems(item -> registry.resolve(item).orElse(item));
}

@EventHandler
public void onUnreadable(PanSyncItemUnreadableEvent event) {
    if (event.nbt().contains("totorix:music.pudding")) event.replaceWith(puddingDisc());
}
```
- `updateItems` geht durch Inventar, Enderchest und den Inhalt von Shulkerkisten und Bündeln, von innen nach außen. Das Plugin sieht immer nur einzelne Items und muss von der Verschachtelung nichts wissen.
- Eine Kiste wird nur neu geschrieben, wenn sich darin etwas geändert hat. Slots und Reihenfolge bleiben gleich. Die Tiefe ist begrenzt.
- Dieselbe Funktion gibt es einzeln: `PanSyncItems.update(item, fn)`. Damit kann ein Plugin auch Items behandeln, die panSync nie sieht, etwa beim Aufheben oder Öffnen einer Truhe.
- Wirft ein Plugin bei einem Item einen Fehler, bleibt dieses Item unverändert, und das Log nennt den Fehler.
- `event.nbt()` ist der Inhalt des unlesbaren Items als Text, dazu gibt es Slot, Grund und Rohdaten. Ohne Ersatz bleibt das Item gespeichert.
- Liegt das unlesbare Item in einer Shulkerkiste, meldet das Event genau dieses Item und nicht die ganze Kiste. Mit Ersatz ist die Kiste wieder lesbar, der übrige Inhalt bleibt unverändert. Ohne Ersatz bleibt die Kiste als Ganzes gespeichert.

**Aufgabe 3: einem Spieler Items geben, egal wo er ist**
```java
sync.give(uuid, "foundation:certificate/42", certificate)
    .thenAccept(result -> ...);   // QUEUED oder ALREADY_GIVEN
```
- Funktioniert gleich, ob der Spieler hier, auf einem anderen Server oder offline ist. Das Item liegt sicher in seinen Daten und kommt ins Inventar, sobald er bereit ist und Platz hat.
- Der Schlüssel macht den Aufruf wiederholbar: Derselbe Schlüssel gibt das Item nie zweimal. Scheitert das Future, ruft man einfach noch einmal auf.
- Beim Ankommen feuert `PanSyncDeliveredEvent` mit Schlüssel und Item, etwa für eine Nachricht.
- Zustellung und Inventar werden in derselben Operation gespeichert, auch ein Absturz verdoppelt also nichts.
- Ersetzt in `foundation` den Schreibzugriff auf Offline-Inventare und einen großen Teil von `PendingDeliveries`.

**Aufgabe 4: ein fremdes Inventar oder eine fremde Enderchest öffnen**
```java
// essentials: /invsee <Spieler> und /ec <Spieler>
sync.openInventory(admin, uuid, PlayerContainer.INVENTORY, Access.EDIT);
sync.openInventory(admin, uuid, PlayerContainer.ENDER_CHEST, Access.VIEW);
// Ergebnis: OPENED, OPENED_READ_ONLY (mit Servername), NO_DATA oder BUSY
```
- **Aufteilung:** essentials besitzt Befehle, Rechte und Texte. panSync besitzt das Fenster und das sichere Ändern. Der Adapter in essentials besteht damit aus einem Aufruf pro Befehl.
- **Warum es bei HuskSync schlecht läuft:** Der Admin bearbeitet eine Kopie, und beim Schließen ersetzt sie das ganze Inventar. Was der Spieler in der Zwischenzeit aufgehoben oder abgelegt hat, geht verloren oder verdoppelt sich.
- **Bei panSync zählt jeder Klick einzeln.** Geändert wird nur der eine Slot, und nur, wenn darin noch liegt, was der Admin sieht. Sonst passiert nichts, und das Fenster zeigt den neuen Stand.
- **Spieler auf demselben Server:** Der Admin arbeitet direkt im echten Inventar, beide sehen Änderungen sofort.
- **Offline-Spieler:** Jede Änderung geht sofort in die Datenbank, nur solange kein Server den Spieler hält und sich der Stand nicht geändert hat. Der Admin bekommt ein Item erst, wenn das bestätigt ist. Der Login wird nie blockiert: Kommt der Spieler online, schließt sich das Fenster mit einem Hinweis.
- **Spieler auf einem anderen Server:** Ansicht des letzten Saves, nur lesend, mit einem Knopf, der den Admin auf dessen Server bringt. *(Von dir bestätigt.)*
- Rüstung und Zweithand sind eigene, beschriftete Plätze. Unlesbare Items erscheinen als Platzhalter und lassen sich nicht bewegen.
- Vor der ersten Änderung entsteht ein Snapshot, jede Änderung steht im Audit-Log.
- Die eigene Enderchest (`/ec`) bleibt ein normaler Bukkit-Aufruf. Während der Sperre ist sie gesperrt.

**Nur lesen**
```java
sync.load(uuid);   // CompletableFuture<Optional<PlayerState>>: letzter gespeicherter Stand
```
- `PlayerState` liefert Inventar und Enderchest als `ItemStack[]` in Bukkits Slot-Reihenfolge, als Kopien. Unlesbare Items stehen in einer eigenen Liste, denn aus ihnen lässt sich kein `ItemStack` bauen.

**Zusagen**
- Ab `PanSyncReadyEvent` gehört der Spieler diesem Server, Inventar und Werte sind verbindlich.
- Gespeichert wird im `PlayerQuitEvent` mit Priorität `HIGHEST`. Änderungen bis einschließlich `HIGH` sind dabei.
- Alle Events laufen auf dem Haupt-Thread. Bei Futures ist der Thread offen, zurück geht es wie gewohnt mit `pantheon.mainThread()`.
- Gibt ein Plugin schon im `PlayerJoinEvent` Items, warnt das Log und verweist auf `whenReady`. Sonst sucht man den Fehler lange.
- Die API folgt SemVer. Veraltetes bleibt mindestens eine Minor-Version als `@Deprecated` erhalten.
- Jede Methode hat Javadoc mit Thread, Fehlerfall und Beispiel. Dazu kommt eine Seite `docs/api.md` mit „von HuskSync umsteigen“.

**Bewusst nicht dabei**
- Eigene Datentypen: Dafür gibt es `player.data()` von Pantheon. Was fest zum Inventarstand gehören muss, kommt in den PDC.
- Fremde Inventare per Code frei überschreiben: zu leicht falsch zu benutzen. Dafür gibt es `give`, `load` und das Fenster aus Aufgabe 4. *(Geändert, vorher: `editOffline`.)*
- Eingriff in das Speichern oder die Übergabe.

**Prüfung:** `abilities` und `foundation` werden im Testnetz zuerst umgestellt. Brauchen sie Umwege, ist die API falsch, nicht das Plugin.

## 9. Snapshots
- Zeitpunkte: beim Quit und alle 15 Minuten, nur wenn sich Inventar oder Enderchest seit dem letzten Snapshot geändert haben. Automatisch gelöscht nach 14 Tagen.
- `/pansync snapshots <Spieler>` zeigt die Liste, ein Klick öffnet die Kiste. Inventar und Enderchest sind zwei Ansichten.
- Das Team nimmt Kopien heraus, der Snapshot bleibt unverändert. Jede Entnahme steht im Audit-Log.
- Unlesbare Items erscheinen als Platzhalter und lassen sich nicht entnehmen.
- XP, HP, Effekte und PDC sind mitgespeichert, aber ohne Befehl zum Zurückholen.

## 10. Karten
- Beim Speichern bekommt eine gesperrte Karte eine netzwerkweite Kennung im Item, ihr Bild kommt einmal in einen Store. Karten in Shulkerkisten und Bündeln zählen mit.
- Jeder Server ordnet der Kennung eine lokale Kartennummer zu. Die Zuordnung liegt in der Welt, damit sie bei einem Farmwelt-Reset mit verschwindet.
- Karten in Rahmen zeigen ihr Bild auch nach einem Neustart.

## 11. HuskSync-Import
- Wird `plugins/HuskSync/config.yml` erkannt und ist der Import noch nicht erledigt, lässt panSync niemanden auf den Server. Sonst würden Spieler mit altem lokalem Stand anfangen. *(Geändert, vorher: nur ein Hinweis im Log.)*
- „Import erledigt“ gilt netzwerkweit und steht in Pantheon. Solange weder ein Import noch `skip` vermerkt ist, lässt auch ein Server ohne HuskSync-Ordner niemanden herein. Eine Neuinstallation ohne HuskSync braucht also einmal `skip`.
- In der Konsole: `/pansync import check` (Probelauf, schreibt nichts), dann `/pansync import run`. `/pansync import skip` verzichtet bewusst.
- Er liest den neuesten Stand pro Spieler und die Kartenbilder aus Postgres. Zugangsdaten kommen aus der HuskSync-Config. MySQL und MongoDB kann er nicht, ihr nutzt Postgres.
- Vorher müssen alle Server mit HuskSync sauber gestoppt sein, damit der letzte Stand in der Datenbank liegt.
- Vorhandene panSync-Daten überschreibt er nie, ein zweiter Lauf ist harmlos.
- Schlägt ein Spieler fehl, steht er im Bericht und kommt erst nach einer Lösung auf den Server.
- Die HuskSync-Datenbank bleibt unverändert als Rückfallebene.

**Was der Prod-Dump vom 14. Dezember zeigt** (`player-dashboard/prod_20261214-0043.dump`)
- 1.430 Spieler mit Stand, 7.107 Snapshots, alle in Format 5 und lesbar entpackt. 205 weitere Spieler stehen ohne Stand in der Datenbank, sie gelten beim Import als neu.
- 1.337 der 1.430 neuesten Stände stammen noch aus 1.21.11. Der Import muss also fast alle Items auf 26.3 heben. Das ist der wichtigste Prüfpunkt.
- Bei diesen Ständen fehlen die Attribute. Fehlende Datenarten bleiben beim Import leer und werden nicht zurückgesetzt.
- 9 Spieler sind mit Kreativ- oder Zuschauermodus gespeichert. Der Probelauf listet sie auf.
- 21 Kartenbilder.
- Ein Stand ist klein: Inventar und Enderchest zusammen meist unter 10 KB, im größten Fall einige Dutzend KB.

**Generalprobe mit dem Dump**
- Alle 1.430 neuesten Stände werden importiert und Slot für Slot mit dem Original verglichen: Item, Anzahl und Zusatzdaten. Jede Abweichung muss durch das Versions-Update erklärbar sein, sonst gilt sie als Fehler.
- Mit einigen besonders vollen Ständen spielen die Testclients anschließend echte Wechsel durch.
- Der Dump enthält echte Spielerdaten. Er bleibt lokal, kommt nie ins Repo, und Testberichte nennen keine Spieler.

## 12. Arbeitsprozess
**Testumgebung, komplett lokal auf deinem PC**
- Vorlage ist `pantheon/dev`: Postgres, Agora, Velocity und zwei echte Server, hier „citybuild“ und „farmwelt“.
- Die Server laufen mit Leaf 26.3, wie im Fehlerlog von eurem Server. Dazu ein Durchlauf mit Paper.
- Zwei echte Minecraft-Clients 26.3 mit FIM-Fabric, je mit eigenem Spielordner, eigenem Port und Testnamen im Offline-Modus. Ich bediene beide.
- **Dein eigener Client bleibt tabu.** Die Testskripte sprechen die zwei Testclients direkt über deren eigene Ports an und nutzen nie die FIM-Verbindung zu deinem Spiel. Vor jeder Aktion prüft der Ablauf, dass der Client auf dem lokalen Testnetz ist, sonst bricht er ab.

**Jede Etappe läuft gleich ab**
1. Szenarien und erwartetes Ergebnis aufschreiben, bevor Code entsteht.
2. Bauen, mit Unit-Tests für die Logik.
3. Die Szenarien mit beiden Clients auf den zwei Servern durchspielen.
4. Ergebnis festschreiben: `docs/testlaeufe/<Datum>-<Etappe>/`, pro Szenario mit Schritten, Sicht des Clients, Stand der Datenbank, Log, Screenshot und bestanden oder nicht.
5. Alle früheren Szenarien erneut laufen lassen.
6. Du bekommst den Bericht und gibst die nächste Etappe frei.

**Regeln**
- Jeder Fehler wird zuerst als Szenario nachgestellt, dann behoben. Das Szenario bleibt für immer im Durchlauf.
- **Item-Zählung:** Jedes Test-Item trägt eine eigene Nummer. Nach jedem Szenario wird über beide Server und die Datenbank gezählt: Jede Nummer muss genau einmal da sein. Bei harten Abstürzen gilt stattdessen die Grenze aus Abschnitt 5.
- Ein nicht gelaufenes Szenario gilt als nicht bestanden, nie als „vermutlich ok“.

**Pflicht-Szenarien**
- Wechsel hin und zurück mit allen Datenarten, auch mit vollem Inventar und vollen Shulkerkisten.
- Wechsel mitten im Item-Bewegen, Fallenlassen, Handeln und mit offener Kiste.
- Klicks, Drops und Befehle während der Sperre.
- 200 schnelle Wechsel hintereinander mit beiden Clients.
- Verbindungsabbruch und sofortiger Neu-Login, derselbe Name zweimal.
- Server hart beenden, sauber stoppen und einfrieren, jeweils mit Spieler darauf und während eines Wechsels.
- Agora stoppen: während des Spielens, beim Quit und beim Join.
- Admin-Freigabe, danach kommt der alte Server mit altem Save zurück.
- Pudding-Platte ohne registrierten Song, einzeln und in einer Shulkerkiste, danach mit Song.
- Tod und Wechsel im Todesbildschirm, mit `keepInventory` an und aus.
- AFK: kein Schreiben des Inventars und kein Snapshot. AFK-Farm: beides ja.
- `/invsee` und `/ec` auf Spieler hier, offline und auf dem anderen Server. Beide Clients bewegen gleichzeitig denselben Slot, der Spieler loggt sich mitten in der Änderung ein oder aus, der Admin verliert mittendrin die Verbindung.
- Item in Shulkerkiste, Bündel und Bündel in Shulkerkiste aktualisieren. Unveränderte Kisten bleiben gleich.
- Snapshot öffnen, Item entnehmen, Audit-Eintrag prüfen.
- Gesperrte Karte im Inventar, in einer Shulkerkiste und im Rahmen, auch nach Neustart.
- Import mit einer nachgebauten HuskSync-Datenbank, inklusive unlesbarem Item, zweitem Lauf und fehlgeschlagenem Spieler.
- `give` an Spieler hier, auf dem anderen Server, offline, mitten im Wechsel, mit vollem Inventar, zweimal mit demselben Schlüssel und mit Absturz direkt danach.
- Antwort von Agora geht verloren, obwohl gespeichert wurde: beim Save, beim Quit und bei der Übernahme.
- Ein alter Save kommt nach einem neueren an.
- Sauberer Stopp mit Item am Mauszeiger und im Crafting-Feld.
- Pantheon startet nicht.
- Andere Plugins haben noch wartende Schreibvorgänge für denselben Spieler.

**Zur garantierten Fehlerfreiheit:** Garantieren kann das kein Test. Zusagen kann ich diese Hürde: Live geht panSync erst, wenn alle Szenarien dreimal in Folge auf demselben Stand bestanden sind, die Item-Zählung nie abweicht und kein Fehler offen ist, der Daten betrifft.

## 13. Etappen
1. **Testnetz und Messung:** Netz und Clients starten. Messen, wann Velocity den Spieler von A trennt. Prüfen, ob Paper bei der Pudding-Platte einen Fehler wirft oder nur den Song weglässt, und ob `adventure-nbt` HuskSyncs Text liest.
2. **Kern:** Übergabe, Sperre, Speichern, Laden, unlesbare Items.
3. **Störfälle:** Absturz, Ausfall von Agora, `pending`, Admin-Freigabe.
4. **API**, erprobt mit umgestellten Kopien von `abilities` und `foundation` im Testnetz.
5. **Fremde Inventare und Snapshots:** `/invsee` und `/ec` über einen Adapter in einer Kopie von essentials, dazu die Snapshot-Kiste.
6. **Karten.**
7. **Import**, dazu die Generalprobe mit dem Prod-Dump vom 14. Dezember (siehe Abschnitt 11).
8. **Umstieg:** `abilities`, `foundation` und `essentials` umstellen, `navigator` und `itemskins` prüfen (beide fassen Items beim Join an), Wartungsfenster, Import, erst danach öffnen.

**Zurück zu HuskSync:** Das geht jederzeit, aber mit dem Stand von vor dem Umstieg. Deshalb beobachten wir die ersten Stunden eng.

## 14. Noch offen
- **Gemessen in Etappe 1:** Sperre im Median 22 ms, Pre-Login 4 ms. Velocity trennt A rund 250 ms vor dem Join auf B.
- **Auch zu messen:** Agora hebt das Ergebnis jedes Saves 24 Stunden auf, samt Inventar. Wächst das zu stark, wird das Save-Intervall länger oder Agora speichert weniger davon.
- **Vor Etappe 3 zu bestätigen (Annahmen, noch nicht von dir bestätigt):** Die Grenze „Spieler und Spieler“ aus Abschnitt 5 ist für Version 1 in Ordnung. Alle Server behalten ihre Pantheon-Node-ID und den Ordner `plugins/panSync`, auch nach einem Farmwelt-Reset.
- **Vor dem Umstieg zu prüfen:** aktuelle HuskSync-Config, `keepInventory` in der Farmwelt, genug Zeit beim Stoppen der Container.
- **Bleibt der Umsetzung überlassen:** Klassenaufbau, genaue Texte, Aussehen der Kiste.
