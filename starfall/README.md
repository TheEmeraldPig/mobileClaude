# Starfall

A run-based action platformer, written from scratch in Go with [Ebitengine](https://ebitengine.org)
(it shares no code with Mote). You're a stranded star-walker crossing three biomes (Verdant Reach,
Glowcap Hollow and Ember Dunes). Each biome has two open-sky levels and a boss. Mine and chop
for materials, craft tools, weapons, armor, wands and bombs anywhere from the bag, level up and
pick perks, and reach the portal at the right edge of each level. Dying ends the run; the star
shards you collected buy permanent upgrades between runs.

## Downloads

Every push that changes `starfall/` runs `.github/workflows/starfall.yml`, which publishes a
release named `starfall-build-<number>` with `Starfall.exe` (Windows only). These releases are never marked "latest", so Mote's updaters ignore them.

## Launcher (Windows)

`Starfall.exe` opens a launcher first. It lists every `starfall-build-N` release:
- **Auto-update** (on by default): when a newer build exists, it downloads it to the versions
  folder, and **Play** runs it. `Starfall.exe` never rewrites itself, because antivirus programs treat
  an exe that replaces itself as malware.
- **Versions**: **Use** pins any build, older or newer. **Play** then downloads it (once) to
  `%AppData%\Starfall\versions\<N>\Starfall.exe` and runs it with `--play`, which skips its launcher.
  Pick **Latest** to follow new builds again.
- **Start full screen**: on or off (F11 toggles in game).

All builds share one save.

The exe isn't code-signed (that needs a paid certificate), so Windows may warn about it. CI adds
version info, an icon and a manifest (`go-winres`, from `cmd/starfall/icon.png`) and keeps symbols,
which makes false virus alerts less likely. Code: `game/launcher.go`; the build number comes from
`-X .../game.Version=N` in the workflow.

## Controls

| | PC | Touchscreen |
|---|---|---|
| Move | A / D | Left joystick |
| Jump (and air jump) | W / Space | Jump button, or push the joystick up |
| Use the selected item | Click (aims at the cursor) | Touch and hold the world |
| Select item | 1-8, scroll wheel | Tap the hotbar |
| Bag and crafting | E / Tab | Bag |
| Pause | Esc | II |

## Layout

- `game/world.go`: tiles, seeded level generation (open-sky surface, caves, ores, trees, chests),
  collision and the light flood.
- `game/actors.go`: items, recipes, creatures and bosses, shots, drops and the player.
- `game/draw.go`: rendering. Tile sprites with rounded open corners are drawn once per level,
  with anti-aliasing. Hill layers repeat sideways with parallax, Terraria-style. A one-pixel-per-tile
  light map is stretched and multiplied over the scene, with additive glows on top. Shapes drawn every
  frame come from batched images (`circ`, `rrect`), never anti-aliased paths, which keeps phones fast.
- `game/game.go`: the loop, input (touch and PC), HUD, bag and crafting, the upgrades shop, saves.
- `game/testhooks.go`: scripted runs for screenshots.

## Testing

```sh
Xvfb :99 -screen 0 1400x900x24 &
go build -o /tmp/sf ./cmd/starfall
DISPLAY=:99 STARFALL_SCRIPT="10:start,120:shot=/tmp/a.png,130:quit" /tmp/sf
# touch layout: STARFALL_TOUCH=1 STARFALL_SIZE=1200x560
```

Script commands: `start`, `level=N`, `x=TILE`, `give=ITEM*N`, `sel=N`, `bag`, `levelup`, `shop`,
`input=moveX;aimX;aimY;use;jump`, `noinput`, `state`, `fps`, `pin=N`, `play`, `shot=PATH`, `quit`. Set `STARFALL_LAUNCHER=1` to
show the launcher on Linux.
