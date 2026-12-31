# mobileClaude

## sandbox/ (the game "Mote")

- A single-file browser game in `sandbox/index.html`, played mostly on a phone in landscape. Keep phone (touch) and computer (keyboard and mouse) layouts working; `IS_TOUCH` picks between them.
- **World generation is seeded.** Any terrain or world feature must follow the rules in `sandbox/README.md` under "Adding terrain features". The short version: no `Math.random()` in generation, add features as `GEN_PASSES`, and handle features that cross chunk borders.
- **UI style comes from the mote sprite:** dark outline `--o`, violet body `--b`, light top-left edge `--l`, shaded bottom-right edge `--s`, gold accent `--t`, 3px pixel bevels via `.btn`, `.px` and `.sheet`, and the Pixelify Sans and Silkscreen fonts. New menus and buttons should reuse these classes.
- Test with Playwright using the preinstalled Chromium (`executablePath: '/opt/pw-browsers/chromium'`), in both a desktop viewport and a phone context (`hasTouch: true, isMobile: true`).

## mote/ (native version of Mote: Windows .exe, Android .apk, Steam)

- A Go + Ebitengine port of the game. See `mote/README.md`.
- This native version is now the main one; the web version in `sandbox/` is no longer kept in sync and builds different worlds.
- `game/world_test.go` must keep passing: a seed must always build the same chunks. If you change world generation on purpose, update its reference numbers and say so (every seed's world changes).
- Lighting is a flood fill in `game/render.go` (levels 0-64) that also tracks which kind of light reached each cell; `game/lighting.go` turns that into a blurred colour light map multiplied over the world, with glowing things on an emissive layer and a soft haze around lights. New light-giving blocks go in `blockLight()` in `world.go` and get a colour through `blockLightSrc()`/`lightTints`.
- New block types: add an id, a colour in `blockRGB`, `isSolid`/`blocksLight` handling and a `blockItem` entry in `world.go`, and sim handling in `sim.go` if they move or grow.
- The game is a sandbox like Terraria/Starbound (not a roguelite). Each world is a save in `worlds/<id>.json` with a game mode (Easy, Normal, Hard, Hardcore; see `worlds.go`). New world or character state must go in `serializeState`/`restoreState` in `save.go`.
- Workstations are background objects (`stations.go`), not blocks: they don't collide, have a dark outline, open their own crafting menu, and give back one item when mined. Recipes say which station they need (`at` in `items.go`).
- Building tools (shapes, walls, paint, rotate/flip, holograms) are in `build.go`; keep the build bar usable on phones.
- Every push to `mote/` builds and releases `Mote.exe`, `Mote-steam.exe` and `Mote.apk` through `.github/workflows/mote.yml`.
- Check layouts by running under Xvfb with the test hooks in `game/testhooks.go` (`MOTE_SCRIPT`, `MOTE_TOUCH=1`, `MOTE_NOAUDIO=1`).

## skyblock/ (Minecraft mod "Solo Skyblock")

- A Fabric mod for Minecraft 1.21.1 (Java 21, Mojang mappings). See `skyblock/README.md`.
- Menus are vanilla chest menus on the server; keep them working without the resource pack. `SkyScreen` only draws them differently.
- Dungeon blocks, monsters and armor are drawn by `skyblock/tools/art.py`; caves are planned in `Cave.java`, which must keep every den reachable.
- Players without the mod can join: `Guests.java` swaps our blocks, items and monsters for vanilla ones while sending. Anything new that is registered needs a stand-in there, and must work without client code. Those players are offered a resource pack made by `tools/guestpack.py`: run it after changing art, icons or `DungeonModels` (whose shapes it and `Puppet.java` copy).
- Shop prices move with sales (`Market.java`); always go through it, never use `ShopItem.buy`/`sell` directly for payments.
- New menu buttons and items need an icon in `skyblock/tools/icons.py`; new quests need a place in `Quests.TREES`.
- Updates must never break old worlds or configs: read "Working on it" in the README before renaming anything saved, and raise `mod_version`.
- `gradle runGametest` must pass, including the check that no recipe makes infinite money.
- Every player has their own island in its own dimension (`Islands.java`, `IslandWorlds.java`); find it with `IslandWorlds.of(server, plot)`, never `server.overworld()`; visitors may not change anything, so new interactions must check `Hub.guarded(player)`.
- The server zip comes from `skyblock/server/` and must keep starting with a double click (the workflow tests this); the hub and its NPCs are in `Hub.java`, ranks in `Ranks.java`.
- Players have up to five profiles (`Profiles.java`); new saved player state belongs to a profile unless it is in `PlayerData.ACCOUNT`. Resets must always leave a backup.
- Islands and the hub are planned by `Nature` (natural shapes, seeded) and shown by `Projection`. Money goes through `Currency` (cash and gems). Gems are only sold for real money and belong to the player, not a profile: never let cash buy them or a reset delete them. `skyblock/website/` repeats rank perks and gem costs; keep it in step. Operator commands are in `Admin.java`; anything players can earn or own needs a way to control it there.
- `.github/workflows/skyblock.yml` releases the `.jar`. Keep `--latest=false`: Mote's updater uses the latest release.
