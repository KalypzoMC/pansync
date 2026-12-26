# Schritt 1: Ergebnisse

**Empfehlung: weiter mit dem Durchstich.** Die Übergabe endete in 310 von 310 Fällen mit einer Übernahme, auch nach 10 harten Verbindungsabbrüchen.

| Frage | Antwort | Bericht |
|---|---|---|
| Wann trennt Velocity A? | **Vor** dem Join auf B, im Median rund 255 ms vorher, in 300 von 300 Wechseln. | `s03-uebergabe` |
| Wie lange dauert die Sperre? | Median 22 bis 24 ms, p95 höchstens 61 ms, Maximum 115 ms. Die Größe des Stands ändert daran nichts. | `s03-uebergabe` |
| Reichen 10 Sekunden bis zum Kick, und ist Warten nach dem Join richtig? | Ja. Bei gesunden Servern ist der Save beim Join längst da. 10 Sekunden greifen nur bei Störungen. | `s03-uebergabe` |
| Ist der Stand im Speicher von B bei der Übernahme veraltet? | In 300 Wechseln nie. panSync liest ihn trotzdem nach der Übernahme frisch, denn zugesagt ist es nicht. | `s03-uebergabe` |
| Wirft Paper bei der Pudding-Platte einen Fehler? | Ja, einzeln, in der Shulkerkiste und im Bündel. Es lässt nicht still etwas weg. Mit Song sind alle drei vollständig. | `s02-items` |
| Liest `adventure-nbt` alle Items aus dem Dump? | Ja, alle 34.586, wenn gemischte Listen erlaubt und für Minecraft verpackt werden. Der Import braucht die NBT-API nicht. | `s02-items` |
| Was ändert sich beim Heben von 1.21.11 auf 26.3? | Nur Umbauten von Minecraft: Schatzkarten haben eigene Item-IDs (ohne `item_name` und `map_color`), Topfverzierungen eine neue Form, Bockshörner mit dem Standardton keine Angabe mehr. Kein Verlust. | `s02-items` |
| Welche Items des Dumps sind heute unlesbar? | 2, beide wegen des Songs `totorix:pudding`, den das Testnetz nicht kennt. | `s02-items` |
| Was kostet ein Stand beim Login? | Pre-Login im Median 4 ms bei 4 und 70 kB, 13 ms bei 500 kB. | `s03-uebergabe` |
| Wie stark wächst Agoras Tabelle? | Um etwa die Größe des geschriebenen Stands, für 24 Stunden. Bei 10 kB pro Save und 200 Spielern, die jede Minute etwas ändern, sind das rund 3 GB. Unveränderte Inventare schreiben nichts. | `s03-uebergabe` |
| Was endet beim Stoppen zuerst? | Die Plugins. `onDisable` läuft, solange die Spieler noch online sind, ein `PlayerQuitEvent` kommt danach nicht mehr an. Ein Save aus `onDisable` kommt an. | `s04-stopp` |
| Was passiert mit einem Item am Mauszeiger? | Der Server wirft es **nach** dem Quit-Event auf den Boden. panSync muss es vorher selbst ins Inventar legen. | `s04-stopp` |

Live lief laut Fehlerlog Leaf Build 39. Der ist nicht mehr abrufbar, getestet wurde mit Build 44.
