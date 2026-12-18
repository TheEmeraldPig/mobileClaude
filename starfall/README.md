# Starfall

A run-based action platformer in the style of Magicite, written from scratch in Go with
[Ebitengine](https://ebitengine.org) (it shares no code with Mote).

- **Title menu:** Play and Pets. Nothing carries over between runs except what you unlock (classes,
  pets) and the recipes and starting items you have discovered. Star shards are spent at merchants
  during a run.
- **New run screen:** every class is shown as a grid of heads, each with its own headgear; click one to
  pick it and see its perk and stat bars. Locked classes are dark, with how to unlock them. Below,
  click the item you start with: nothing, or anything you have ever crafted. Bare hands punch
  creatures and slowly break trees and rocks. Every run starts as a **Wanderer** until more unlock:

  | Class | Perk | Unlock |
  |---|---|---|
  | Wanderer | none | always |
  | Knight | +40 health | defeat a boss |
  | Ranger | faster, extra air jump | reach Glowcap Hollow |
  | Mystic | +40 mana, -20 health | craft a wand |
  | Miner | gathers twice as fast | break 100 trees, rocks or ores |
  | Hunter | +25% damage | defeat 150 creatures |
  | Cook | hungry half as fast | cook 10 roasts |
  | Brawler | fists hit 3x as hard | defeat 25 creatures bare-handed |
  | Alchemist | salves heal 2x | use 10 salves |
  | Bomber | bombs hit 2x | throw 40 bombs |
  | Explorer | sees hidden caves from afar, a little faster | explore 5 hidden caves |
  | Survivor | +20 health, heals 2x as fast | play 10 runs |
  | Starborn | +30 health and mana | win a run |

  The run-over screen lists anything the run unlocked.
- **Map:** a run crosses Verdant Reach, Glowcap Hollow and Ember Dunes. Before each step you pick the
  next stop: a fight level, a merchant, a rest (heals and fills food) or a shrine (trade health for a
  level-up). Every third stop is the biome's boss.
- **Levels:** smooth natural land that can't be destroyed, with steep rocky slopes and floating
  ledges. Hit trees, rocks and ore with your pick to gather. Most levels hide a cave entrance
  (press F): a dark cave with ore and sometimes a chest, and a portal back out.
- **Pets** (unlocked by playing, one at a time): Fox pulls in drops from far away (defeat 50
  creatures), Lumen lights your way (explore 2 caves), Biter bites nearby creatures (defeat 2 bosses),
  Owl marks hidden caves from afar (reach Ember Dunes).
- **Survival and crafting:** keep the food bar up with berries, meat and roasts. Crafting works by
  experiment: click bag items into the three crafting slots and press Craft. A recipe goes in the
  recipe book the first time you make it and stays there (the book has pages). Wood Sword, Wood Pick,
  Roast and Bandage are in the book from the start. Recipes not found yet show as hints: their
  first item and how many items they use. The map screen also shows a tip at each stop.
  Right-click two bag slots to swap them.

  | Makes | From |
  |---|---|
  | Wood Sword | wood, wood |
  | Wood Pick | wood, wood, stone |
  | Stone / Copper / Iron / Crystal Pick | wood + 2 stone / copper / iron; iron + 2 crystal |
  | Stone / Copper / Iron / Crystal Sword | fiber + 2 stone / copper / iron / crystal |
  | Ember Sword | fiber, ember, ember |
  | Bark / Stone / Copper / Iron / Crystal / Ember Armor | wood, wood, fiber / 3 stone / 3 copper / 3 iron / 3 crystal / 3 ember |
  | Spark Rod | wood, copper, gel |
  | Crystal Wand | wood, crystal, crystal |
  | Ember Staff | crystal, ember, ember |
  | Bombs x3 | gel, stone, stone |
  | Blast Bombs x2 | gel, ember, stone |
  | Bandages x2 | fiber, fiber |
  | Salve | fiber, gel, berries |
  | Greater Salve | salve, gel, crystal |
  | Roast | meat, wood |
  | Berry Jam | berries, berries |
  | Stew | meat, meat, berries |
  Each level-up raises a stat. Dying ends the run.
- **Look:** pixel art, always scaled by whole numbers so pixels stay square, with text drawn from
  hard-edged glyphs (`game/text.go`). The player is built from a head, a body and pixel limbs
  (`drawHero`): legs swing as you walk, the front arm and held item point at the mouse, the head nods
  toward it and the eyes follow it. Creatures squash, stretch, bob and lean. It is lit by a coloured light map (sky light, darker ground, shade under ledges,
  glows from the player, ore, spells and pets), swaying grass that bends as you walk through,
  falling leaves, pollen, spores, embers, cave dust, birds, butterflies and fireflies.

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
| Jump (everyone has a double jump) | W / Space | Jump button, or push the joystick up |
| Use the selected item | Click (aims at the cursor) | Touch and hold the world |
| Select item | 1-8, scroll wheel | Tap the hotbar |
| Bag and crafting | E / Tab | Bag |
| Drop the held item | Q (in the bag: right-click a slot, then Drop or Q) | Bag: select a slot, then Drop |
| Talk, enter a cave | F / Enter | |
| Pause | Esc | II |
| Sound on/off | M (or in the pause menu) | Pause menu |

## Layout

- `game/world.go`: level generation. The land is a height curve sampled 4 times per unit
  (noise plus soft terraces, with slopes capped so any cliff can be jumped). It also makes floating
  ledges, resource nodes (trees, rocks, ore, chests) and handles walking on slopes.
- `game/sound.go`: all sound effects and music are synthesised at start-up (no audio files):
  a music loop per biome, one for bosses and one for the title. With no sound device the game
  restarts itself without sound (`STARFALL_NOAUDIO=1` does the same).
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
- `game/run.go`: classes, pets, the route map and its events, caves.
- `game/living.go`: ambient particles, grass, butterflies, cave mouths and the cave wall.
- `game/game.go`: the loop, input (touch and PC), HUD, bag and crafting, title menu, saves.
- `game/testhooks.go`: scripted runs for screenshots.

## Testing

```sh
Xvfb :99 -screen 0 1400x900x24 &
go build -o /tmp/sf ./cmd/starfall
DISPLAY=:99 STARFALL_SCRIPT="10:start=0,120:shot=/tmp/a.png,130:quit" /tmp/sf
# touch layout: STARFALL_TOUCH=1 STARFALL_SIZE=1200x560
```

Script commands: `start=CLASS`, `pick`, `mix=ID;ID;ID`, `addmix=ID`, `level=N`, `knowall`, `title`, `petmenu`, `node=J`, `ev=KIND` (make the next stop this kind and pick it), `cave`, `act`, `pet=N`, `goto=X`, `x=TILE`, `give=ITEM*N`, `sel=N`, `bag`, `levelup`, `shop`,
`input=moveX;aimX;aimY;use;jump`, `tonode=KIND`, `noinput`, `state`, `fps`, `pin=N`, `play`, `shot=PATH`, `quit`. Set `STARFALL_LAUNCHER=1` to
show the launcher on Linux.
