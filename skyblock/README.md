# Solo Skyblock

A Fabric mod for Minecraft Java 1.21.1 that puts a skyblock server into single player. All menus are chest
screens, so there are no custom textures.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) for Minecraft 1.21.1.
2. Put `solo-skyblock-*.jar` and [Fabric API](https://modrinth.com/mod/fabric-api) for 1.21.1 in `.minecraft/mods`.
3. Singleplayer > Create New World > **World** tab > World Type: **Skyblock Island**.

Press **M** or type `/menu` in the game.

## What's in it

- **Shop**: `/shop`, `/sell` (what you hold), `/sellall`, and a Sell Wand for chests.
- **Merging spawners**: place a spawner within 5 blocks of a matching one and it joins the stack. Sneak to add the
  whole hand. Right-click to see or take from a stack; mining takes one, sneak-mining takes all.
- **Merging mobs**: the same kinds nearby become one mob with a count. Each kill takes one off. Mobs that die without
  an attacker (fall grinders, drowning) drop loot for the whole stack. Feeding, shearing, naming or leashing takes one
  mob off the stack. Named and tamed mobs never merge.
- **Crates**: Common, Rare, Epic, Legendary, Spawner and Gadget, opened with keys. Keys come from mining, farming, kills, play
  time, `/daily`, challenges and the crate menu. Crates can also be placed as blocks.
- Killing a mob from a stack recharges your attack at once (`noCooldownOnStackKill`).
- **Robots** (`/robots`): Farmer, Miner (cobblestone generators), Lumberjack and Hunter. Place one, right-click it for
  its menu, level it up to 10. A chest touching it is filled by itself; from level 3 it can sell instead.
- **Spawner addons**: Overclock (faster), Multiplier (more mobs), Lucky Charm (more drops), Wisdom Core (more XP), Range
  Tuner (spawn distance 1-10), Stasis Chip (no AI), Unbound Core (ignores spawning rules). Right-click a spawner with one.
- **Enchanting**: 13 new enchantments (Telekinesis, Auto Smelt, Vein Miner, Timber, Harvester, Stack Slayer, Greed,
  Beheading, Key Finder, Experience, Swift, Springs, Vitality) from the shop, enchanting tables and Mystery Books, plus
  Overcharge Scrolls and Repair Kits.
- **Jobs** (`/stats`): mining, farming, chopping, fighting and fishing pay money and XP as you do them.
- **Levels**: up to 100, with 3 stat points each for Strength, Vitality, Agility, Intelligence and Fortune.
- **Dungeons** (`/dungeon`): gates from E to S rank, each with four rooms and a boss. They pay money, XP, a crate key,
  chest loot and sometimes a relic. Dying only throws you out. Each gate reopens after 10 minutes of play.
- **Relics**: items with a right-click power (dash, leap, storm, heal, shadow wolves...), from the shop and dungeons.
- **Upgrades**: ore generator, spawner speed, Reaper (more kills per blow), sell bonus, crop growth, key luck.
- **Challenges**, daily rewards, island level (`/is level`), a sidebar, and rescue from the void.
- `/is` goes home and `/is sethome` moves home.

With cheats on: `/ssb reload`, `/ssb money`, `/ssb key`, `/ssb spawner`, `/ssb item`.

## Updating

Replace the old `.jar` with the new one. Worlds and config files carry over:

- The first time a world opens in a new version, its data is copied to `data/soloskyblock-<old version>.bak`.
- New shop items, crates and challenges are added to your config files. Your prices stay, and things you deleted stay
  deleted. The files from before are in `config/soloskyblock/backup/`.

Going back to an older version is not supported: it doesn't know the newer things and drops them.

## Changing it

The first start writes `config/soloskyblock/`: `general.json`, `shop.json`, `crates.json` (make your own crates here)
and `challenges.json`. Edit them and run `/ssb reload`. Delete a file to get its defaults back.

Crate reward types: `item` (`id`, `count`, optional `name` and `enchants`), `money` (`money`), `spawner` (`id`, `count`),
`key` (`id` is the crate), `booster` (`boost`, `minutes`), `wand` and
`special` (`id` such as `addon:speed`, `robot:miner`, `book:timber:1`, `relic:dagger`, `mystery_book`, `scroll`, `repair_kit`, `elixir`). A reward's chance is its `weight` out of the total.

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
  `ConfigUpdater`; list new ones in `Defaults.addedSinceFirstVersion`
  too, for players coming straight from 1.0.0. Raise `mod_version` with every release so worlds are backed up.
- Levels, stats and jobs live in `PlayerData.stats` (`xp`, `point:*`, `job:*`, `gate:*`). Dungeons are built in the
  overworld at x 100000, y 200 and cleared when the run ends (`Dungeon`).
