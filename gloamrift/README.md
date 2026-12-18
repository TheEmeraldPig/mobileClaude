# Gloamrift

A pixel roguelite platformer in one file (`index.html`). It mixes Magicite's run structure (descend floor by floor, craft gear, level up, die and keep shards for permanent upgrades) with a Kyora-style world where every grain of terrain can be dug, blasted and built.

Open `index.html` in a browser. It plays with keyboard and mouse or with touch in landscape.

- **World:** each floor is a seeded 640×320 grid of material cells. Sand falls, water and lava flow (only 16×16 chunks that changed are simulated), and lava touching water turns to basalt.
- **Floors:** 1–3 Verdant Hollows (surface, rift buried underground), 5–7 Glowroot Caverns, 9–11 Ember Depths, and a Rift Golem arena every 4th floor. After floor 12 the biomes repeat, harder.
- **Crafting:** picks (hand → timber → copper → rift) decide which materials you can dig; blades, armour, a lantern, the Ember Wand (firebolts), bombs and potions.
- **Meta:** rift shards earned on death buy upgrades at the Shrine; they are kept in `localStorage` (`gloamrift.meta`).
- **Testing:** `window.__gr` exposes `startRun()`, `nextFloor()`, `give()` and the game state for Playwright.

This folder is separate from Mote and shares no code with it.
