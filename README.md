# SmpCore (Paper 1.21.11)

## Bauen
    mvn clean package        # Java 21 noetig -> target/SmpCore.jar

## Server-Setup
1. Paper 1.21.11
2. Plugins in `plugins/`: **SmpCore.jar**, **ViaVersion**, **ViaBackwards**, optional **Multiverse-Core**
   - ViaVersion + ViaBackwards machen den Beitritt fuer Clients 1.21.10 bis 26.x moeglich.
     Das kann das Plugin nicht selbst; die Via-Version muss den jeweiligen Client unterstuetzen.
3. Server starten, `/setspawn` an deinem Spawn ausfuehren.

## Befehle
Spieler: /spawn /afk /shop /shardshop /sell [all] /balance /pay /baltop /shards /rtp /home /sethome /delhome /bounty
Admin (smp.admin): /setspawn /crate /addtoshardshop <Preis> /eco /smpcore
Staff (smp.sus): /sus, /sus view <Name>, /sus clear <Name>, /sustp

## Crates
/crate create <name> -> /crate additem <name> <gewicht> (Item in Hand) -> /crate place <name> (Block anschauen)
-> /crate givekey <Spieler> <name> [anzahl]. Rechtsklick auf den Block mit Key oeffnet die Crate.

## Anticheat
Speed, Fly (Hover/Steigen), Reach, AutoClicker. Punkte sinken alle 60 s. Schwellen in config.yml (anticheat.*).
Bei PvP-Falschmeldungen (Mace, Wind Charge, Elytra) speed-limit/reach-limit erhoehen.
