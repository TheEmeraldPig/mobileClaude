# Gloamrift

A blocky pixel roguelite platformer in one file (`index.html`): Magicite-style levels and chunky pixel art, with a Kyora-style mystical look (twilight palette, glowing crystals, mushrooms and lava lighting up the dark, floating spores). You run right across each floor to the portal, break blocks for materials, craft gear, level up with perks, beat a Rock Golem every fourth floor, and keep shards between runs for permanent upgrades.

Play it in a browser with keyboard and mouse or with touch in landscape.

- **World:** each floor is a seeded 100×36 grid of 16px blocks. Hitting a block cracks it and then breaks it; the item pops out and flies to you. Chopping a trunk fells the whole tree.
- **Floors:** 1–3 Twilight Meadow, 5–7 Mushroom Caves, 9–11 Ember Caverns (lava pits), and a golem arena every 4th floor. After floor 12 the biomes repeat, harder.
- **Crafting:** picks (hands → wood → copper → crystal) decide which blocks you can break; swords, armour, the Fire Wand, bombs and potions.
- **Meta:** shards earned on death buy Shrine upgrades; they are kept in `localStorage` (`gloamrift.meta`).
- **Testing:** `window.__gr` exposes `startRun()`, `nextFloor()`, `give()` and the game state for Playwright.

This folder shares no code with Mote.
