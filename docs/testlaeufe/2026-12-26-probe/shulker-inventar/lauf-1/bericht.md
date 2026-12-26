# lauf-1

**Ergebnis: nicht bestanden**

- Datum: 26.12.2026 03:30:10
- Commit: 99cb160
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar, paper-26.3-273.jar
- Erwartet: Gefüllte Shulkerkiste (27 nummerierte Stapel) im Inventar, A wechselt citybuild -> farmwelt -> citybuild. Erwartet: Alle 27 Slots gleich, geprüft über Client, Server und Datenbank

## Ablauf

- Szenario `shulker-inventar`, Codestand nicht festgeschrieben

Abbruch:

```
Traceback (most recent call last):
  File "/home/einjojo/Desktop/projekte/10_kalypzo/panSync/dev/testkit/acceptance.py", line 777, in play
    SCENARIOS[name](r)
    ~~~~~~~~~~~~~~~^^^
  File "/home/einjojo/Desktop/projekte/10_kalypzo/panSync/dev/testkit/acceptance.py", line 106, in shulker_inventory
    sync.begin(A, B)
    ~~~~~~~~~~^^^^^^
  File "/home/einjojo/Desktop/projekte/10_kalypzo/panSync/dev/testkit/sync.py", line 199, in begin
    client.reconnect(90)
    ~~~~~~~~~~~~~~~~^^^^
  File "/home/einjojo/Desktop/projekte/10_kalypzo/panSync/dev/testkit/fim.py", line 124, in reconnect
    self.wait_in_world(max(1.0, end - time.time()))
    ~~~~~~~~~~~~~~~~~~^^^^^^^^^^^^^^^^^^^^^^^^^^^^^
  File "/home/einjojo/Desktop/projekte/10_kalypzo/panSync/dev/testkit/fim.py", line 139, in wait_in_world
    raise NotOnTestNet(f"{self.name} is not in the world after {seconds:.0f} s: {last}")
fim.NotOnTestNet: PanTestA is not in the world after 90 s: {'server': '127.0.0.1:25565', 'minecraft': '26.3', 'screen': 'ContainerScreen "Ender Chest"', 'window focused': 'true', 'acting': 'allowed', 'brand': 'Leaf (Velocity)', 'ping': '0 ms', 'game mode': 'survival', 'player': 'PanTestA', 'dimension': 'minecraft:overworld', 'position': '0.50 -60.00 0.50', 'yaw/pitch': '-45.0 / 21.6', 'health': '20.0 / 20.0', 'food': '20', 'held item': 'minecraft:golden_sword x1 "Topaz Sword"'}
```

