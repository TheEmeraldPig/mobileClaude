# Glowdelve

A run-based delving game: Magicite-style runs (short levels, bosses, permadeath, unlocks)
in a Kyora-style destructible, lit pixel world. Built with Go and
[Ebitengine](https://ebitengine.org) on a copy of Mote's engine (`../mote`); the two games share
no code at build time, so changing one never changes the other.

## Playing

- **Main menu:** New delve, or Continue if a delve is under way. A delve is saved when you quit
  and at every level, so you can pick it up later.
- **Classes:** a delve starts by choosing a mote. Only the Delver is open at first; the others
  unlock across delves (the class screen says how). Each has its own colours, kit and perk:

  | Class | Perk | Unlock |
  |---|---|---|
  | Delver | none | always |
  | Miner | digs 50% faster, stone pickaxe and bombs | mine 1500 blocks |
  | Knight | +1 heart, copper sword and armor | defeat a boss |
  | Hunter | +1 damage, 50% more coins | defeat 100 creatures |
  | Wisp | levitates 60% longer, glows, potions | reach the Gloam Depths |
  | Starborn | +1 heart, +1 damage, copper pickaxe and lantern | win a delve |

- **Levels:** nine levels in three acts: Greenwood (hills, shallow caves, copper), Sunscour Dunes
  (sand, iron near the surface, a sun that never sets) and the Gloam Depths (a band of caves with no
  sky, lava below, gold in the rock). Each level is a slice of the world, 768 cells wide; violet
  mist marks its ends. Everything can be dug. The portal stands at the east end; an arrow at the
  edge of the screen points to it. Every third level is shorter and ends in a boss (Mossback,
  the Dune Warden, the Gloam Warden) that seals the portal until it falls.
- **Between levels** the path splits into three of: Campfire (heal fully), Trader (buy gear with
  coins), Cache (a bundle of supplies) and Shrine (choose a boon).
- **Experience:** creatures give experience; each level-up offers three boons (more hearts,
  damage, mining speed, levitation, speed, healing, coins, armor or light).
- **Crafting** works anywhere (C, or the hammer button on phones). There are no stations.
- **Dying ends the delve.** The end screen shows what you reached and any classes you unlocked.
  Records are kept in `progress.json`.

Controls are Mote's: A/D move, W or Space levitate, 1-8 or the wheel pick an item, click to dig
or fight, E inventory, C crafting, Esc pause. On phones: the joystick, the hotbar and touching
the world.

## How it's built

Glowdelve is `mote/` copied and renamed (module path, save folder `Glowdelve`, Android app id
`com.theemeraldpig.glowdelve`, LAN ports 47479/47480, test variables `GD_*`). The delve is
layered on top:

- `game/run.go`: the delve: acts, classes, boons, experience, levels (`startLevel`), the portal,
  the path between levels, creatures and bosses per act (`runSpawn`, `spawnBoss`) and the end of a
  delve. `RunState` is saved with the level (`Delve` in `save.go`); `Progress` lives in
  `progress.json`.
- `game/runmenus.go`: the class, path, boon and end screens, and the delve's HUD (experience bar,
  boss bar, portal arrow).
- World generation: each level is built from `<run seed>-<level>` with `lvW` (its width) and
  `lvTheme` set. `shapeLevel` (run after the normal passes in `genChunk`) adds a bedrock floor 150
  cells below the surface, or for the Depths seals everything outside a band of rows and carves a
  tunnel through it (`tunnelY`). `oreDepth` shifts the ore tables per act. Villages and the Core
  are left out of levels. With `lvW = 0` generation is exactly Mote's (the world behind the main
  menu), which `world_test.go` checks; `run_test.go` checks levels rebuild identically.
- Hooks into the engine are small and named after what they do: `dmgBonus`, `mineMult`,
  `levMult`, `speedMult`, `regenFrames`, `armorBonus`, `lightBonus`, `coinMult`, `runKill`,
  `runMined`, `runUpdate` (keeps the mote in the level and opens the portal), `drawPortal`,
  `drawLevelEdges`, `portalLight`.

## Downloads

Every push that changes `glowdelve/` runs `.github/workflows/glowdelve.yml`, which publishes a
release named `glowdelve-build-<number>` with `Glowdelve.exe` and `Glowdelve.apk`. These releases
are never marked "latest" (Mote's updaters use that). Glowdelve's updaters (`update_windows.go`,
`android/.../Updater.java`) list the releases and pick the newest `glowdelve-build-N`.

## Testing

```sh
Xvfb :99 -screen 0 1400x900x24 &
go build -o /tmp/gd ./cmd/glowdelve
HOME=/tmp/h DISPLAY=:99 GD_NOAUDIO=1 GD_SIZE=1280x720 \
  GD_SCRIPT="10:delve=delver,120:shot=/tmp/a.png,125:toportal,130:intoportal,150:shot=/tmp/b.png,160:quit" /tmp/gd
# phone layout: add GD_TOUCH=1 and GD_SIZE=1200x560
xvfb-run -a go test ./game
```

Delve hooks: `delve=CLASS`, `classes`, `level=N`, `toportal`, `intoportal`, `path=N`,
`boonpick=N`, `xp=N`, `boss`, `killboss`, `runinfo`, plus all of Mote's.
