# Bonk City (Roblox)

Drive around a cartoon city and run people over for points. No blood: people go floppy, fly off and vanish in a puff of stars.

## Play it

1. Download `BonkCity.rbxl` from the newest `bonkcity-build-N` release.
2. Open it in Roblox Studio (free, Windows or Mac) and press **Play** (F5).
3. To put it on Roblox for phones and friends: **File > Publish to Roblox**. Points and cars save only once it is published. If a warning says they could not be loaded in Studio, turn on **Game Settings > Security > Enable Studio Access to API Services**.

The city is built when the game starts, so the map looks empty until you press Play.

## Controls

| | Drive | Boost |
|---|---|---|
| Computer | WASD or arrows | Space or Left Shift |
| Phone | Thumbstick | BOOST button |
| Gamepad | Left stick, triggers | A |

Hitting people refills boost. **Garage** changes car; **Reset** gives you a fresh car if you get stuck.

## Rules

- Rounds last 2:30, then a short results screen.
- Walker 10, Jogger 20, Big Bob 40, Golden Guy 150.
- Hit someone else within 3 seconds to build a combo, up to x5.
- All-time points unlock cars at 2,000, 8,000, 25,000 and 75,000.

All of these numbers are in `src/shared/Config.luau`.

## How it works

- `src/shared`: settings, city plan, car handling maths, scoring.
- `src/server`: builds the city and cars, moves the people, checks hits, gives points, saves.
- `src/client`: driving, camera, drawing people, on-screen text.

Your own device drives your car and spots hits so they feel instant. The server checks that each hit was possible before giving points.

## Build and test

Uses [Rojo](https://rojo.space) and [Lune](https://lune-org.github.io/docs):

```bash
cd roblox && rojo build -o BonkCity.rbxl
```

```bash
cd roblox && lune run tests/run.luau
```

The tests run outside Roblox, so real physics, sound and touch need checking in Studio.
