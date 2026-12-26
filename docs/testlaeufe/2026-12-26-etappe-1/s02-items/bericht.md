# s02-items

**Ergebnis: bestanden**

- Datum: 26.12.2026 03:06:36
- Commit: 4bfcc97
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar
- Erwartet: Jeder Fall hat ein Ergebnis, mit Song sind alle drei vollständig

## Ablauf

- platte ohne Song (farmwelt): Fehler java.lang.IllegalStateException: Failed to get element totorix:music.pudding from registry minecraft:jukebox_song missed input: {"minecraft:jukebox_playable":"totorix:music.pudding"}
- shulkerkiste ohne Song (farmwelt): Fehler java.lang.IllegalStateException: Failed to get element totorix:music.pudding from registry minecraft:jukebox_song missed input: {"minecraft:jukebox_playable":"totorix:music.pudding"} missed input: {"minecraft:container":[{item:{components:{"minecraft:jukebox_playable":"totorix:music.pudding"},count:1,id:"minecraft:music_disc_13"},slot:3}]}
- buendel ohne Song (farmwelt): Fehler java.lang.IllegalStateException: Failed to get element totorix:music.pudding from registry minecraft:jukebox_song missed input: {"minecraft:jukebox_playable":"totorix:music.pudding"} missed input: {"minecraft:bundle_contents":[{components:{"minecraft:jukebox_playable":"totorix:music.pudding"},count:1,id:"minecraft:music_disc_13"}]}
- platte mit Song (citybuild): vollständig 
- ✅ platte mit Song ist vollständig
- shulkerkiste mit Song (citybuild): vollständig 
- ✅ shulkerkiste mit Song ist vollständig
- buendel mit Song (citybuild): vollständig 
- ✅ buendel mit Song ist vollständig
- ✅ Alle Items des Dumps verarbeitet
- ✅ Die Summen enthalten keine UUID

Summen der Massenprobe (DataVersion, Art, Ort im Item):

```
4671 changed components: 7
4671 changed components.minecraft:bundle_contents.components.minecraft:item_name: 4
4671 changed components.minecraft:bundle_contents.components.minecraft:map_color: 1
4671 changed components.minecraft:bundle_contents.id: 4
4671 changed components.minecraft:container.item.components.minecraft:item_name: 1
4671 changed components.minecraft:container.item.components.minecraft:map_color: 1
4671 changed components.minecraft:container.item.id: 1
4671 changed components.minecraft:item_name: 12
4671 changed components.minecraft:item_name.translate: 1
4671 changed components.minecraft:map_color: 2
4671 changed components.minecraft:pot_decorations: 3
4671 changed id: 12
4671 items: 31547
5023 error IllegalStateException: 2
5023 items: 3039
```

