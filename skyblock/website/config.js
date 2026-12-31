// Everything about the website that changes is in here.
const SITE = {
  name: "Solo Skyblock",
  address: "",      // What players type into Minecraft, such as "play.example.com". Empty: "Opening soon".
  discord: "",      // An invite link. Empty hides it.
  tebexToken: "",   // The public token of the Tebex store. Empty: the store can be looked at, but not used.
  currency: "USD",
};
// Names must be the same as those of the packages in Tebex. Once the token is set, prices come from there and
// anything that isn't in the Tebex store can't be bought.
const GEMS = [
  { name: "200 gems", price: 1.99, about: "A Cherry, Jungle, Snowy or Desert island, with some left over." },
  { name: "550 gems", price: 4.99, about: "Enough for the VIP rank, or the End island." },
  { name: "1,200 gems", price: 9.99, about: "Enough for the MVP rank, or for all seven islands." },
  { name: "2,500 gems", price: 19.99, about: "Enough for the Elite rank and the End island." },
];
// Keep in step with Defaults.ranks() in the mod.
const RANKS = [
  { name: "VIP", icon: "rank_vip", price: 4.99, gems: 500, pay: "10%", wait: "", fly: false, profiles: 3 },
  { name: "MVP", icon: "rank_mvp", price: 9.99, gems: 1000, pay: "20%", wait: "15%", fly: false, profiles: 4 },
  { name: "Elite", icon: "rank_elite", price: 19.99, gems: 2000, pay: "35%", wait: "30%", fly: true, profiles: 5 },
  { name: "Legend", icon: "rank_legend", price: 39.99, gems: 4000, pay: "50%", wait: "50%", fly: true, profiles: 5 },
];
// Keep in step with IslandType in the mod.
const ISLANDS = [
  ["desert", "Desert", 50, "An oasis in the sand. Husks come out at night.", "a husk spawner, cactus, sand, terracotta and gold"],
  ["snowy", "Snowy", 50, "Snow, ice and strays.", "a stray spawner, spruce saplings, berries and blue ice"],
  ["jungle", "Jungle", 75, "Slimes to farm, with melons and bamboo.", "a slime spawner, jungle saplings, cocoa, bamboo and melon seeds"],
  ["cherry", "Cherry", 100, "Pink trees around a pond.", "two sheep spawners, cherry saplings, petals, a bee nest and honeycomb"],
  ["mushroom", "Mushroom", 150, "Monsters never show up here by themselves.", "three cow spawners, mushrooms, mycelium and diamonds"],
  ["nether", "Nether", 250, "Blazes to farm and a pool of lava.", "a blaze spawner, nether wart, soul sand and ancient debris"],
  ["end", "End", 500, "Only endermen come at night.", "two enderman spawners, chorus flowers, pearls, shulker shells and end rods"],
];
