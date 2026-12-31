# Solo Skyblock

A Fabric mod for Minecraft Java 1.21.1 that turns single player or a server into skyblock. On a server only the server
needs it: anyone with plain Minecraft 1.21.1 can join. Players who have the mod too get its icons, menu window, keys and
dungeon art.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft 1.21.1.
2. Put `solo-skyblock-*.jar` and [Fabric API](https://modrinth.com/mod/fabric-api) for 1.21.1 in `.minecraft/mods`.
3. Singleplayer > Create New World > **World** tab > World Type: **Skyblock Island**.

Press **M** in the game, or the **Skyblock Menu** button in your inventory or the pause screen. Tabs on the left lead to
everything. Other keys: **B** shop, **J** quests, **K** stats, **G** dungeons. Change them, or set more, in the menu's
**Keys** tab. The commands below work too.

## Website

`website/` is the server's website: a home page, a guide and a store. It's online at https://solo-skyblock.onrender.com, hosted by Render
(`render.yaml`) from the folder `skyblock-site/` on the default branch (`ccr-8aa21e3a-wx714w`). To put a change online, copy `website/`
there. No build step.

`config.js` has the address, Discord link, prices, ranks and islands; keep those in step with the mod. With the public token of a Tebex store
in `tebexToken`, prices come from Tebex and the basket leads to its checkout. Packages there need the same names (`200 gems`, `VIP`...)
and run `admin gems give {username} 200` or `rank give {username} vip`. The server needs Tebex's Fabric mod.

## On a server

1. Unzip `solo-skyblock-server.zip` from the [release](https://github.com/TheEmeraldPig/mobileClaude/releases) and double-click
   `start.bat` (`sh start.sh` on Linux and Mac). It gets Java and Minecraft by itself; `README.txt` inside has the rest.
2. Friends join with normal Minecraft 1.21.1. Opening a single player world to LAN works for them as well.

For a server you already have: put the mod and Fabric API in `mods` and set `level-type=soloskyblock\:skyblock` in
`server.properties` before the first start. To use a world from single player, copy it in and set `level-name` to its name.

- **Hub** (`/hub`): new players on a server start here (`newPlayersInHub`, `alwaysJoinInHub` in `general.json`). Only players in
  creative mode can change it.
- **NPCs**: `/npc add "&aName" shop` puts one where you stand; whoever clicks it runs `/shop`, with their own rights. `/npc remove`
  takes away the nearest.
- **Ranks** (`/rank`): bought with gems, or with real money in a web store, for a title, more pay, shorter dungeon waits, more
  profiles and `/fly`. Edit them in `ranks.json`; `staff` ranks are only titles. `/rank set <player> <rank>` sets one. For a store, put
  its link in `storeLink` in `general.json` (`/store` shows it) and let it run `rank give <player> <rank>` after somebody has paid; that
  also works while they are away and never takes a better rank off.
- **Profiles** (`/profile`): up to five separate games for each player, two without a rank. Each has its own island, money, level,
  quests, inventory, ender chest and XP. `/profile reset` starts the current one over, once a day (`profileResetHours`).
- **Islands**: everybody gets their own, in a world of its own with the island types they buy. Others can visit it (`/is visit`), but not touch anything. `/is invite <player>` lets a friend
  live on yours, `/is team` shows who does, `/is lock` keeps visitors out. With `ownIslands` off in `general.json` all share one island.

Players without the mod open the menu with **Sneak + F** (swap hands) or `/menu` and see
chest menus. When they join, the game offers them a **resource pack** (about 0.4 MB, downloaded from this project's release
page): with it they get the custom icons, blocks, armor, monsters and menu window too. Without it dungeons are made of normal
blocks and monsters, and dungeon armor is dyed leather. Everything works the same either way. `guestResourcePack: false` in
`general.json` turns the offer off.

## What's in it

- **Shop**: `/shop`, `/sell` (what you hold), `/sellall`, and a Sell Wand for chests.
- **Moving prices**: every stack you sell takes 1% off the buy and sell price of that item and adds 0.1% of the normal price
  to every other item the shop takes, down to a sell price of 1 cent. Items at 1 cent still raise the others. Robots count
  too. Things the shop doesn't take, such as spawners, keep their price. `marketDrop` and `marketRise` in `general.json`
  change the speed; `0` turns it off.
- **Merging spawners**: place a spawner within 5 blocks of a matching one and it joins the stack. Sneak to add the
  whole hand. Right-click to see or take from a stack; mining takes one, sneak-mining takes all.
- **Merging mobs**: the same kinds nearby become one mob with a count. Each kill takes one off. Mobs that die without
  an attacker (fall grinders, drowning) drop loot for the whole stack. Feeding, shearing, naming or leashing takes one
  mob off the stack. Named and tamed mobs never merge.
- **Crates**: Common, Rare, Epic, Legendary, Spawner, Gadget and Dungeon. A crate is an item: right-click to open it, sneak
  to open all of a kind. They come from mining, farming, kills, play time, `/daily`, quests, dungeons and the crate menu.
- Killing a mob from a stack recharges your attack at once (`noCooldownOnStackKill`).
- **Robots** (`/robots`): Farmer, Miner (cobblestone generators), Lumberjack and Hunter. Place one, right-click it for
  its menu, level it up to 10. A chest touching it is filled by itself; from level 3 it can sell instead.
- **Spawner addons**: Overclock (faster), Multiplier (more mobs), Lucky Charm (more drops), Wisdom Core (more XP), Range
  Tuner (spawn distance 1-10), Stasis Chip (no AI), Unbound Core (ignores spawning rules). Right-click a spawner with one.
- **Enchanting**: 13 new enchantments (Telekinesis, Auto Smelt, Vein Miner, Timber, Harvester, Stack Slayer, Greed,
  Beheading, Crate Finder, Experience, Swift, Springs, Vitality) from the shop, enchanting tables and Mystery Books, plus
  Overcharge Scrolls and Repair Kits.
- **Jobs** (`/stats`): mining, farming, chopping, fighting and fishing pay money and XP as you do them.
- **Levels**: up to 100, with 3 stat points each for Strength, Vitality, Agility, Intelligence, Fortune,
  Precision (critical chance), Ferocity (critical damage), Toughness and Recovery.
- **Dungeons** (`/dungeon`): caves in their own dimension, different every time, with forks, loops and side caves.
  - Five kinds, each with its own blocks, monsters, boss and attacks: Forgotten Crypt, Frozen Keep, Overgrown Hive,
    Ember Forge and Void Citadel. Six ranks, E to S.
  - Raid: clear four dens in any order to break the seal, then beat the boss. Endless Waves: hold out, a boss every fifth
    wave. Boss Rush: all five bosses. A trail of lights leads to the nearest thing that is left.
  - Altars give a choice of three blessings that last until you leave. Smash pots, avoid spikes, look for chests.
  - Dying only throws you out. Each gate reopens after 10 minutes of play.
- **Dungeon gear** (`/forge`): five weapons with right-click powers and five armor sets with bonuses for 2 and 4 pieces, in
  six tiers from Common to Mythic. The forge upgrades, rerolls, raises tiers and salvages for essence and cores.
- **Relics**: items with a right-click power (dash, leap, storm, heal, shadow wolves...), from the shop and dungeons.
- **Upgrades**: ore generator, spawner speed, Reaper (more kills per blow), sell bonus, crop growth, crate luck.
- **Quests** (`/quests`): six trees (Mining, Nature, Combat, Hunter, Machines, Wealth). Claiming one opens the next.
- **Gems**: a second currency, only sold for real money in your web store (`storeLink` in `general.json`, shown by `/gems`). Let the store run
  `admin gems give <player> <amount>` after a sale. Players keep them when they reset, and share them between their profiles.
- **Island types** (`/guide`, or the Island Guide in the hub): you go to an empty place where the island spins in front of you. Scroll for the
  next, left-click to buy or go there, sneak to go back. Each of the seven (Desert to End) is built once beside your island, with its
  own biome, a spawner and supplies. What you built is never touched.
- **Player shops**: `/playershop` (also `/ah`) for cash and `/gemshop` for gems. Sell what you hold with `sell <price>` behind it.
- **Other players** (`/community`): `/pay <player> <amount> [gems]`, `/trade <player>`, `/cf <amount> [gems]` or `/cf house <amount>`,
  `/lottery`, `/baltop`.
- Daily rewards, island level (`/is level`), a sidebar, and rescue from the void.
- `/is` goes home and `/is sethome` moves home.

For operators: **`/admin`** opens a list of everybody who ever played, with buttons to give or take cash and gems, set ranks, give
crates, ban, kick, mute, teleport and look into inventories. As commands: `/admin money|gems give|take|set <player> <amount>`,
`ban <player> [7d] [reason]`, `unban`, `kick`, `mute`, `unmute`, `level`, `goto`, `bring`, `heal`, `inventory`, `resetgates`,
`resetprofile <player> [1-5]`, `backups`,
`island visit|lock|removemember|makeowner|upgrade|type`, `prices reset`, `lottery draw`, `broadcast`. Banning and kicking need operator
level 3. Operators can't be banned or muted. Every profile that is reset, by its player or an operator, is kept as a backup with its
island and items; `/admin backups <player>` lists them and gives them back. It also has everything from `/ssb`:

With cheats on: `/ssb reload`, `/ssb money`, `/ssb crate`, `/ssb xp`, `/ssb den` (jump to the next den), `/ssb spawner`, `/ssb item`.

## Updating

Replace the old `.jar` with the new one. Worlds and config files carry over:

- The first time a world opens in a new version, its data is copied to `data/soloskyblock-<old version>.bak`.
- New shop items, crates and quests are added to your config files. Your prices stay, and things you deleted stay
  deleted. The files from before are in `config/soloskyblock/backup/`.

The world is saved every minute. If the skyblock save (`data/soloskyblock.dat`) is ever damaged, the newest good copy beside it is
used by itself. Islands that lost their owner are still in the world: `/admin island lost` lists them, and `/admin island give
<player>` gives the one you stand on to somebody.

Going back to an older version is not supported: it doesn't know the newer things and drops them.

## Changing it

The first start writes `config/soloskyblock/`: `general.json`, `shop.json`, `crates.json` (make your own crates here)
and `challenges.json` (the quests; ones you add yourself show up under **More**). Edit them and run `/ssb reload`. Delete a file to get its defaults back.

Crate reward types: `item` (`id`, `count`, optional `name` and `enchants`), `money` (`money`), `spawner` (`id`, `count`),
`crate` (`id` is the crate; `key` from older files means the same), `booster` (`boost`, `minutes`), `wand` and
`special` (`id` such as `addon:speed`, `robot:miner`, `book:timber:1`, `relic:dagger`, `mystery_book`, `scroll`, `repair_kit`, `elixir`, `core:frost`,
`gear:blade:void:4:3` or `loot:4:3` for a random piece; the numbers are tier 0-5 and rank 0-5). A reward's chance is its `weight` out of the total.

**Icons:** the pack is inside the mod and on by default. To change it, unzip `solo-skyblock-icons.zip` from the release
into your `resourcepacks` folder, edit the pictures in `assets/soloskyblock/textures`, and put it above the built-in one.
With the built-in pack off, menus are ordinary chests with Minecraft's own items.

## Working on it

    gradle build          # build/libs/solo-skyblock-<version>.jar
    gradle runClient
    gradle runGametest    # needs eula=true in build/gametest/eula.txt

- `Defaults.java` holds the default prices. With every bonus things sell for 3x, so keep sell prices under a third of
  the cheapest way to get the item. The `noInfiniteMoney` test checks this against every recipe.
- World data (money, upgrades, spawner stacks) is in `SkyData`/`PlayerData`; add new fields to both save and load.
- Every island has its own dimension (`IslandWorlds`, `soloskyblock:island_x_z`), made while the server runs, with the island at 0, 0.
  Use `IslandWorlds.of(server, plot)`, never `server.overworld()`. Islands from before 1.9.0 lay on a 2048 block grid in the overworld;
  at the first start their chunks are copied out and the old blocks stay as a backup nobody can reach. With `ownIslands` off, a new
  world's island is in the overworld. Island worlds share time and weather: when everybody in one of them sleeps, it is morning for all.
  Upgrades and level belong to a `Plot`; ask `Islands.of(player)`, or `island` of a spawner or robot. Anything new that
  changes the world must respect `Hub.guarded(player)`, which is true for visitors too.
- `PlayerData` holds the profile that is being played; `Profiles` parks the others in it. A new field that belongs to the player and not
  to a profile goes in `PlayerData.ACCOUNT`. Whoever pays an owner later (robots, shop) uses `Profiles.with`, and `Islands.owns` tells
  whether an island is of the current profile.
- `Nature` plans islands as a list of blocks: `HubLand` (the hub) and `IslandType` use it, and `Projection` shows such a plan in packets
  before it is built. The same seed must give the same plan, so take all chance from `Nature.r` and `Nature.noise`.
- Money goes through `Currency`. A `Trade` leaves everything in the inventories until both agree and then checks it again.
- `HubLand` builds the hub once (`SkyData.hub`), so changes that players make there stay. For a new one raise `Hub.VERSION` and move
  `CENTER`; older hubs stay at 0, 0 and 512, 0 of the hub dimension. Far to the west there are the empty places for `Projection`. NPCs are villagers with a tag that holds
  their command. `Ranks` shows ranks through scoreboard teams.
- `server/` is what goes into the server zip (`tools/serverzip.sh`). The workflow starts it on Windows and Linux before releasing.
- `Market` moves the prices; every sale and purchase has to go through it. Buy and sell move together so that buying to
  sell again never pays.
- `Guests` is for players without the mod: while something is written for one, our blocks, items and monsters are swapped
  for vanilla ones. Whatever new thing is registered needs a stand-in there (`MarketTests` checks this), solid stand-ins
  must not be smaller than the real block, and nothing may depend on client code. Clients say that they have the mod by
  knowing the `hello_2` channel; raise the number when an older mod on the client would no longer fit.
- Their resource pack: `tools/guestpack.py` makes the extra parts from our pictures and shapes, `tools/guestpack.sh` zips it. The
  release workflow gives its address to the build (`-PpackUrl`, `-PpackSha`); a jar built without them offers no pack. With the
  pack, blocks are sent as unused states of vanilla blocks and icons as numbered models on paper. `Puppet` builds monsters
  from item displays riding an invisible animal; its shapes and movement must follow `DungeonModels`.
- Old worlds and configs must keep working. `UpdateTests` loads files written by 1.0.0 (`src/gametest/resources/v1`).
  Never rename or remove saved names: item tags (`ssb_...`), `Addon`, `Relic`, `Dungeon.Rank`, `Leveling.Job`/`Stat`, `Robot.Kind` and `Upgrade` names, the `stack`
  attachment, and enchantment ids. New default shop entries, crates and challenges reach old configs through
  `ConfigUpdater`. Raise `mod_version` with every release so worlds are backed up.
- Menus are chests on the server (`Gui`, `Menus`) and must stay usable that way. `SkyScreen` draws the same slots as a
  window when the resource pack is on. A tab is an entry in `Menus.TABS` and `Page.tab()`.
- Icons are drawn by `tools/icons.py` (needs Pillow); run it after adding one. A button gets its icon from the item it
  uses (`Text.LOOKS`) or from `Text.look`. `MenuTests` fails when one is missing from the pack.
- What a quest asks and pays is in `Defaults`; where it sits in a tree is in `Quests.TREES`.
- Levels, stats and jobs live in `PlayerData.stats` (`xp`, `point:*`, `job:*`, `gate:*`). Gear is all in item tags
  (`Gear`); `Gear.Tier`, `Gear.Kind` and `Theme` are saved by name or position, so only add to the end.
- `Cave` plans a dungeon in a grid, checks that everything can be reached, and builds it in the `soloskyblock:dungeon`
  dimension; it is cleared when the run ends (`Dungeon`). Each theme's fog and sounds are its biome in `worldgen/biome`.
  `DungeonModels` holds the monsters' shapes; `tools/art.py` draws blocks, monsters and armor, with matching box positions.
- New rewards for a crate that exists go in `Defaults.more(...)`, so old configs get them too.
