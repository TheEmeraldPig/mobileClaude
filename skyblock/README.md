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
- **Crates**: Common, Rare, Epic, Legendary and Spawner, opened with keys. Keys come from mining, farming, kills, play
  time, `/daily`, challenges and the crate menu. Crates can also be placed as blocks.
- **Upgrades**: ore generator, spawner speed, Reaper (more kills per blow), sell bonus, crop growth, key luck.
- **Challenges**, daily rewards, island level (`/is level`), a sidebar, and rescue from the void.
- `/is` goes home and `/is sethome` moves home.

With cheats on: `/ssb reload`, `/ssb money`, `/ssb key`, `/ssb spawner`.

## Changing it

The first start writes `config/soloskyblock/`: `general.json`, `shop.json`, `crates.json` (make your own crates here)
and `challenges.json`. Edit them and run `/ssb reload`. Delete a file to get its defaults back.

Crate reward types: `item` (`id`, `count`, optional `name` and `enchants`), `money` (`money`), `spawner` (`id`, `count`),
`key` (`id` is the crate), `booster` (`boost`, `minutes`) and `wand`. A reward's chance is its `weight` out of the total.

## Working on it

    gradle build          # build/libs/solo-skyblock-<version>.jar
    gradle runClient
    gradle runGametest    # needs eula=true in build/gametest/eula.txt

- `Defaults.java` holds the default prices. With every bonus things sell for 3x, so keep sell prices under a third of
  the cheapest way to get the item. The `noInfiniteMoney` test checks this against every recipe.
- World data (money, upgrades, spawner stacks) is in `SkyData`/`PlayerData`; add new fields to both save and load.
