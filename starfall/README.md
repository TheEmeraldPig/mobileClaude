# Starfall

A run-based action platformer in the style of Magicite, written from scratch in Go with
[Ebitengine](https://ebitengine.org) (it shares no code with Mote). You're a wanderer in a red scarf
crossing three biomes: Verdant Reach, Glowcap Hollow and Ember Dunes. Each has two open-sky levels
and a boss. The land is smooth, natural and can't be destroyed: rolling hills, steep rocky slopes
you have to jump up, and floating ledges. Hit trees, rocks and ore deposits with your pick to
gather materials. Pick a class (Knight, Ranger or Mystic) at the start of each run. Keep your food
bar up with berries, meat and roasts, or you starve. Crafting works by experiment: click items in the
bag to put them in the three crafting slots (each slot is one item, so two stone is two slots), then
press Craft. A recipe goes in the recipe book the first time you make it and stays there across
runs; the result shows beside the slots once you know it, and clicking a recipe in the book fills
the slots. Right-click two bag slots to swap them. Each
level-up raises a stat (Strength, Vitality, Agility, Wisdom). Reach the portal at the right edge of
each level. Dying ends the run; the star shards you collected buy permanent upgrades between runs.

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

- `game/world.go`: level generation. The land is a height curve sampled 4 times per unit
  (noise plus soft terraces, with slopes capped so any cliff can be jumped). It also makes floating
  ledges, resource nodes (trees, rocks, ore, chests) and handles walking on slopes.
- `game/actors.go`: items, recipes, gathering, creatures and bosses, shots, drops and the player.
- `game/draw.go`: rendering, in pixel art. The world is drawn into a small buffer at 16 art pixels
  per world unit and scaled up with nearest filtering. Then a light map multiplies it: the biome's
  light above ground, darkening a few tiles below the surface, plus glows from the player, ores,
  spells, glowing creatures and the portal. UI boxes have stepped pixel corners, no rounding. The
  HUD, menus and launcher are drawn into a second buffer (`g.ui`, slightly finer than the world)
  with the Pixelify Sans pixel font (`game/assets`, SIL Open Font License).
- `game/art.go` and `game/assets/sprites.txt`: the player, creatures, chest and item icons are
  hand-drawn as letters in `sprites.txt` (`a`/`c`/`d`/`x` take a creature's or item's colour).
  Trees, rocks, ore, clouds, background hills and the ground are generated per level as natural
  pixel shapes (`blob`: noisy edges, lit from the top left, dark outline); the ground and ledges are
  baked into strips with grass tufts, flowers, soil and pebbles.
- `game/game.go`: the loop, input (touch and PC), HUD, bag and crafting, the upgrades shop, saves.
- `game/testhooks.go`: scripted runs for screenshots.

## Testing

```sh
Xvfb :99 -screen 0 1400x900x24 &
go build -o /tmp/sf ./cmd/starfall
DISPLAY=:99 STARFALL_SCRIPT="10:start=0,120:shot=/tmp/a.png,130:quit" /tmp/sf
# touch layout: STARFALL_TOUCH=1 STARFALL_SIZE=1200x560
```

Script commands: `start=CLASS`, `pick`, `mix=ID;ID;ID`, `addmix=ID`, `level=N`, `x=TILE`, `give=ITEM*N`, `sel=N`, `bag`, `levelup`, `shop`,
`input=moveX;aimX;aimY;use;jump`, `tonode=KIND`, `noinput`, `state`, `fps`, `pin=N`, `play`, `shot=PATH`, `quit`. Set `STARFALL_LAUNCHER=1` to
show the launcher on Linux.
