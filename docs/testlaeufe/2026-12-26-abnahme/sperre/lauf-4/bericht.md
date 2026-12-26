# lauf-4

**Ergebnis: bestanden**

- Datum: 26.12.2026 06:17:37
- Commit: bb95953
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: A versucht während des Ladens Items zu bewegen, zu werfen, aufzuheben und zu benutzen. Erwartet: Nichts davon wirkt, danach ist der Stand vollständig

## Ablauf

- Szenario `sperre`, Codestand eb515e28d4af
- Auf farmwelt liegt jetzt noch ein alter lokaler Stand mit Item 1101. Auf citybuild kommt 1102 dazu
- A wirft, tauscht, benutzt, läuft und gibt einen Befehl ein, zu Füßen liegt 1103
- ✅ A ist auf farmwelt noch gesperrt
- ✅ Noch gesperrt
- ✅ Während der Sperre: inventory gleich
- ✅ Während der Sperre: cursor gleich
- ✅ Während der Sperre: at gleich
- ✅ Nach dem Fortsetzen wird A geladen
- ✅ Der Befehl hat nicht gewirkt
- ✅ Jede Nummer genau einmal auf beiden Servern (3)
- A öffnet das Inventar und klickt auf Slots
- ✅ A ist auf farmwelt noch gesperrt
- ✅ Noch gesperrt
- ✅ Während der Sperre: inventory gleich
- ✅ Während der Sperre: cursor gleich
- ✅ Nach dem Fortsetzen wird A geladen
- ✅ Jede Nummer genau einmal auf beiden Servern (3)
- 1190 im Handwerksfeld und 1191 am Mauszeiger, beide aus dem alten lokalen Stand
- ✅ A ist auf farmwelt noch gesperrt
- ✅ Noch gesperrt
- ✅ Nach dem Fortsetzen wird A geladen
- ✅ Jede Nummer genau einmal auf beiden Servern (3)
- ✅ B war davon nicht betroffen
- Gegenprobe ohne Sperre: Dieselben Tasten und Klicks wirken
- ✅ Klicks ändern das Inventar
- ✅ Tasten ändern das Inventar
- ✅ A ist gelaufen
- ✅ Der Befehl hat gewirkt
- ✅ 1104 und 1105 genau einmal
