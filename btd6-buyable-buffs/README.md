# Buyable Buffs (BTD6 mod)

A [BTD6 Mod Helper](https://github.com/gurrenm3/BTD-Mod-Helper) mod that adds the **Buff Merchant**, a
monkey in the Support section of the tower shop that sells every tower buff in the game. It works like
Geraldo's shop:

1. Place a Buff Merchant and select it.
2. Press **Shop** in its menu and pick a buff.
3. Tap the tower that should get it, the same way you pick a tower for Overclock. While you're picking, the
   message at the top shows exactly what the buff does.

The tower keeps the buff for the rest of the game.

## The buffs

The merchant finds the buffs itself when the game starts, so it also picks up buffs added in game updates.
It sells every upgrade, hero level and Geraldo item that buffs *other* towers: Monkey Village, Alchemist brews,
Overclock and Ultraboost, Shinobi Tactics, Energizer, Sub Commander, Trade Empire, Elite Sniper, Banana Central,
Mermonkey, every hero's buffs, Sharpening Stone, Jar of Pickles and more. Each upgrade that adds a buff or
makes one stronger is its own item.

- **Chains:** buffs from the same upgrade path form a chain. For example, Acidic Mixture Dip leads to Berserker
  Brew, then Stronger Stimulant, then Permanent Brew. A later item is locked until you've bought the one
  before it. On a tower, it replaces the earlier one.
- **Stacking:** buffs that stack in the game (Shinobi Tactics, Ultraboost) can be given to the same tower
  again, up to the game's limit. Each stack costs a bit more.
- **Price:** the first item of every chain costs $1,000, the second $2,000, and so on.
- **Description:** the merchant's info screen lists every buff with its exact numbers, taken from the game,
  for example "+15% attack speed, +10% range".
- **How it's applied:** like Geraldo's items and brews, the buff is a mutator on the tower. It shows the
  buff's icon on the tower, stays on through upgrades and is saved with the game.

When the game starts, the MelonLoader console lists every buff it found, with its chain, price and effects.

## Installing

1. Install [MelonLoader](https://github.com/LavaGang/MelonLoader/releases) into BTD6, then put
   [`Btd6ModHelper.dll`](https://github.com/gurrenm3/BTD-Mod-Helper/releases) in the game's `Mods` folder.
2. Start BTD6 once, wait for the main menu, and close it.
3. Either copy a prebuilt `BuyableBuffs.dll` into `Mods`, or double-click **`Install.bat`** in this folder. It
   builds the mod against your copy of the game and puts it in `Mods`.

## Building by hand

```bash
dotnet build -p:BloonsTD6="C:\Program Files (x86)\Steam\steamapps\common\BloonsTD6"
```

## Files

- `Buffs.cs`: finds every buff in the game and turns the game's numbers into stat changes.
- `Merchant.cs`: the Buff Merchant, its shop menu, and the "pick a tower" input.
- `BuffMutator.cs`: the buff on the tower.
- `Icons.cs`: the game's buff icons.
- `Reflect.cs`: reads game fields by name, so a renamed field in a game update is skipped instead of crashing.

Only use this in single-player. Using mods in co-op, races, odysseys or other leaderboard modes can get your
account flagged.
