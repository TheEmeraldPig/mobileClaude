SOLO SKYBLOCK SERVER (Minecraft Java 1.21.1)

START IT
  Windows:   unzip this folder somewhere, then double-click start.bat
             (If Windows says it protected your PC: More info > Run anyway.)
  Mac/Linux: open a terminal in this folder and type: sh start.sh
  The first start downloads Java and Minecraft and takes a few minutes.
  Type yes when it asks about the Minecraft EULA.
  It is ready when it says "Done". Leave the window open while people play.

JOIN IT
  You, on the same computer:   Multiplayer > Direct Connection > localhost
  Friends on your Wi-Fi:       your computer's address, such as 192.168.1.20
                               (Windows: run ipconfig, look for IPv4 Address)
  Friends anywhere else:       your public address. Your router has to forward
                               port 25565 (TCP) to your computer first.
  Nobody needs mods, only Minecraft Java 1.21.1. Say yes to the resource pack.

MAKE YOURSELF THE BOSS
  Type these in the server window, with your own Minecraft name:
    op YourName
    rank set YourName owner

FOR ADMINS
  /admin                       A menu to control everything: money, gems, ranks,
                               bans, mutes, crates, inventories, islands.
  /admin money give <player> <amount>      also take and set, also gems
  /admin ban <player> 7d <reason>          and /admin unban <player>
  /admin mute <player> 10m                 and /admin unmute <player>
  /rank set <player> <rank>    member vip mvp elite legend helper mod admin owner
                               The last four are only titles. For real powers use op.
  /admin island lost                       Islands that lost their owner.
  /admin island give <player>              Gives the island you stand on to them.
  /npc add "&aName" shop       An NPC where you stand. Clicking it runs /shop.
  /npc remove                  Takes away the nearest NPC.
  /gamemode creative           Lets you change the hub. Others can't break it.
  whitelist on                 Only people you add (whitelist add Name) can join.

FOR PLAYERS
  /hub  /is  /menu (or Sneak + F)  /rank  /fly
  Everybody has their own island. Others can visit, but not touch anything.
  /is invite <player>          Lets a friend live on your island.
  /is team                     Who lives there. Click somebody to take them off.
  /is visit                    All islands, the best first.
  /is lock                     Keeps visitors out, or lets them in again.
  /is leave                    Moves you off a shared island, to your own.

  /guide                       More island types, for gems. /gems buys gems.
  /playershop  /gemshop        Buy from other players. To sell what you hold:
                               /playershop sell 500
  /pay <player> <amount>       /trade <player>   /cf <amount>   /lottery

SETTINGS
  config/soloskyblock/ranks.json    ranks, prices and perks
  config/soloskyblock/general.json  the rest, such as alwaysJoinInHub
  server.properties                 the name in the server list, player limit...

STOP IT
  Type stop in the server window and wait until it says you can press a key.
  The world is also saved every minute, in case the window gets closed.

UPDATE IT
  Stop the server and replace the solo-skyblock .jar in the mods folder.
  Keep a copy of the "world" folder now and then: that is your backup.
