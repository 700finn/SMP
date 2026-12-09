

# SmpCore (Paper 1.21.11)

## Bauen
    mvn clean package        # Java 21 noetig -> target/SmpCore.jar

## Server-Setup
1. Paper 1.21.11
2. Plugins in `plugins/`: **SmpCore.jar**, **ViaVersion**, **ViaBackwards**, **LuckPerms**, optional **Multiverse-Core**
   - ViaVersion + ViaBackwards machen den Beitritt fuer Clients 1.21.10 bis 26.x moeglich.
     Das kann das Plugin nicht selbst; die Via-Version muss den jeweiligen Client unterstuetzen.
3. Server starten, `/setspawn` an deinem Spawn ausfuehren.

## Befehle
Spieler: /spawn /afk /shop /shardshop /sell [all] /balance /pay /baltop /shards /rtp /home /sethome /delhome /bounty
Staff: /sus /sustp /freeze /mute /unmute /vanish /invsee /staffchat (/sc) /clearchat (/cc)
Admin: /setspawn /crate /addtoshardshop <Preis> /eco /smpcore

## Raenge (LuckPerms)
| Rang | Paket-Permission | Vorteile |
|---|---|---|
| VIP | smp.rank.vip | 5 Homes, +25% Shards |
| VIP+ | smp.rank.vipplus | 8 Homes, +50% Shards, kein /rtp-Cooldown |
| Media | smp.rank.media | 10 Homes, +75% Shards, kein /rtp-Cooldown |
| Helper | smp.rank.helper | /mute, /unmute, /clearchat, /sc, /sus |
| Mod | smp.rank.mod | Helper + /freeze, /vanish, /invsee, Anticheat-Bypass |
| Admin | smp.admin | alles |

Eigene Werte: `smp.perk.homes.<Zahl>` und `smp.perk.shards.<Prozent>` (hoechster Wert zaehlt).

LuckPerms-Befehle:

    lp creategroup vip
    lp group vip permission set smp.rank.vip true
    lp creategroup vipplus
    lp group vipplus parent add vip
    lp group vipplus permission set smp.rank.vipplus true
    lp creategroup media
    lp group media parent add vipplus
    lp group media permission set smp.rank.media true
    lp creategroup helper
    lp group helper permission set smp.rank.helper true
    lp creategroup mod
    lp group mod parent add helper
    lp group mod permission set smp.rank.mod true
    lp creategroup admin
    lp group admin parent add mod
    lp group admin permission set smp.admin true
    lp user DEINNAME parent add admin

## Crates
/crate create <name> -> /crate additem <name> <gewicht> (Item in Hand) -> /crate place <name> (Block anschauen)
-> /crate givekey <Spieler> <name> [anzahl]. Rechtsklick auf den Block mit Key oeffnet die Crate.

## Anticheat
Speed, Fly (Hover/Steigen), Reach, AutoClicker. Punkte sinken alle 60 s. Schwellen in config.yml (anticheat.*).
Bei PvP-Falschmeldungen (Mace, Wind Charge, Elytra) speed-limit/reach-limit erhoehen.
