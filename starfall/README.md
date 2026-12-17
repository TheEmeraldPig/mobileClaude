# Starfall

A run-based action platformer in the style of Magicite, written from scratch in Go with
[Ebitengine](https://ebitengine.org) (it shares no code with Mote). You're a stranded star-walker
crossing three biomes: Verdant Reach, Glowcap Hollow and Ember Dunes. Each has two open-sky levels
and a boss. The land is smooth, natural and can't be destroyed: rolling hills, steep rocky slopes
you have to jump up, and floating ledges. Hit trees, rocks and ore deposits with your pick to
gather materials. Pick a class (Knight, Ranger or Mystic) at the start of each run. Keep your food
bar up with berries, meat and roasts, or you starve. Crafting is by experiment: put up to three
ingredients in the bag's Combine slots to discover recipes, which stay known across runs. Each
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
  per world unit and scaled up with nearest filtering, so slopes become clean pixel staircases.
  `pixelArt` switches images to nearest filtering while drawing it. The ground is one strip with a
  tiling pixel-art soil texture and a hard-edged grass band (rock on steep slopes), evenly lit with
  no depth darkening. The HUD, menus and launcher are pixel art too: `drawUI` draws them into a second buffer (`g.ui`,
  slightly finer than the world) with the Pixelify Sans pixel font (`game/assets`, SIL Open Font License). Hill layers behind repeat
  sideways with parallax, Terraria-style, with additive glows on top. Shapes drawn every frame use
  batched images (`circ`, `rrect`), never anti-aliased paths, which keeps it fast.
- `game/game.go`: the loop, input (touch and PC), HUD, bag and crafting, the upgrades shop, saves.
- `game/testhooks.go`: scripted runs for screenshots.

## Testing

```sh
Xvfb :99 -screen 0 1400x900x24 &
go build -o /tmp/sf ./cmd/starfall
DISPLAY=:99 STARFALL_SCRIPT="10:start=0,120:shot=/tmp/a.png,130:quit" /tmp/sf
# touch layout: STARFALL_TOUCH=1 STARFALL_SIZE=1200x560
```

Script commands: `start=CLASS`, `pick`, `mix=ID;ID;ID`, `level=N`, `x=TILE`, `give=ITEM*N`, `sel=N`, `bag`, `levelup`, `shop`,
`input=moveX;aimX;aimY;use;jump`, `tonode=KIND`, `noinput`, `state`, `fps`, `pin=N`, `play`, `shot=PATH`, `quit`. Set `STARFALL_LAUNCHER=1` to
show the launcher on Linux.
