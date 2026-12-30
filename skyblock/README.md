# Solo Skyblock

A Fabric mod for Minecraft Java 1.21.1 that puts a skyblock server into single player. It comes with its
own resource pack for the icons and the menu window.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft 1.21.1.
2. Put `solo-skyblock-*.jar` and [Fabric API](https://modrinth.com/mod/fabric-api) for 1.21.1 in `.minecraft/mods`.
3. Singleplayer > Create New World > **World** tab > World Type: **Skyblock Island**.

Press **M** in the game, or the **Skyblock Menu** button in your inventory or the pause screen. Tabs on the left lead to
everything. Other keys: **B** shop, **J** quests, **K** stats, **G** dungeons. Change them, or set more, in the menu's
**Keys** tab. The commands below work too.

## What's in it

- **Shop**: `/shop`, `/sell` (what you hold), `/sellall`, and a Sell Wand for chests.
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
- Daily rewards, island level (`/is level`), a sidebar, and rescue from the void.
- `/is` goes home and `/is sethome` moves home.

With cheats on: `/ssb reload`, `/ssb money`, `/ssb crate`, `/ssb xp`, `/ssb den` (jump to the next den), `/ssb spawner`, `/ssb item`.

## Updating

Replace the old `.jar` with the new one. Worlds and config files carry over:

- The first time a world opens in a new version, its data is copied to `data/soloskyblock-<old version>.bak`.
- New shop items, crates and quests are added to your config files. Your prices stay, and things you deleted stay
  deleted. The files from before are in `config/soloskyblock/backup/`.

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
