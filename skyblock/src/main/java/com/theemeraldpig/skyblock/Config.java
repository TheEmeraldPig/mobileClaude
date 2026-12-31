package com.theemeraldpig.skyblock;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Settings, shop, crates and challenges. All are JSON files in config/soloskyblock/ and can be edited. */
public final class Config {
    public static class General {
        /** Everybody gets their own island. Turned off, all live on the first one. */
        public boolean ownIslands = true;
        public int maxIslandMembers = 5;
        /** What the prices of island types are multiplied by. */
        public double islandTypePrice = 1;
        /** How many things one player can offer in the player shops. */
        public int maxListings = 10;
        /** The web store where gems and ranks are sold for real money, such as https://example.tebex.io. Empty for none. */
        public String storeLink = "";
        /** How long players have to wait before they can reset a profile again. */
        public double profileResetHours = 24;
        public double lotteryTicket = 1000;
        public int lotteryMinutes = 30;
        /** Coin flips against the house, in percent. At most 50. */
        public double houseWinChance = 48;
        public double startingMoney = 250;
        public int spawnerIntervalTicks = 300;
        public int spawnerPlayerRange = 32;
        public int spawnerMergeRadius = 5;
        public int spawnerMaxStack = 500;
        public int mobMergeIntervalTicks = 20;
        public double mobMergeRadius = 6;
        public int mobMaxStack = 1000;
        /** Falling, drowning and other deaths without an attacker drop loot for the whole stack. */
        public boolean grinderKillsWholeStack = true;
        public boolean voidRescue = true;
        public int commonKeyMinutes = 30;
        public double miningKeyChance = 0.0025;
        public double mobKeyChance = 0.004;
        public int islandLevelChunkRadius = 5;
        public int maxRobots = 25;
        /** Killing one mob of a stack recharges your attack at once. */
        public boolean noCooldownOnStackKill = true;
        /** On a server, new players start in the hub; with alwaysJoinInHub everyone does, every time. */
        public boolean newPlayersInHub = true, alwaysJoinInHub = false;
        /** Offers players without the mod a resource pack when they join. */
        public boolean guestResourcePack = true;
        /** How many percent selling a full stack takes off that item's price and adds to every other. 0 turns it off. */
        public double marketDrop = 1, marketRise = 0.1;
        public List<String> unstackableMobs = new ArrayList<>(List.of("minecraft:villager", "minecraft:wandering_trader",
            "minecraft:ender_dragon", "minecraft:wither", "minecraft:warden", "minecraft:elder_guardian", "minecraft:shulker",
            "minecraft:zombie_villager", "minecraft:axolotl", "minecraft:fox", "minecraft:panda", "minecraft:frog",
            "minecraft:bee", "minecraft:rabbit", "minecraft:mooshroom", "minecraft:allay", "minecraft:sniffer",
            "minecraft:goat", "minecraft:tropical_fish", "minecraft:snow_golem"));
    }

    public static class ShopItem {
        public String item;
        /** Set instead of item for a spawner of this mob. */
        public String spawner;
        /** Set instead of item for one of the mod's own items; see Special.byId. */
        public String special;
        /** 0 means it can't be bought, or can't be sold. */
        public double buy, sell;

        ShopItem(String item, String spawner, double buy, double sell) {
            this.item = item;
            this.spawner = spawner;
            this.buy = buy;
            this.sell = sell;
        }

        static ShopItem special(String id, double buy) {
            ShopItem i = new ShopItem(null, null, buy, 0);
            i.special = id;
            return i;
        }

        String key() {
            return spawner != null ? "spawner:" + spawner : special != null ? "special:" + special : item;
        }
    }

    public static class Category {
        public String id, name, icon;
        public List<ShopItem> items = new ArrayList<>();
    }

    public static class Reward {
        public double weight;
        /** Added to the default crates after 1.3.0, the last version that didn't keep track of single rewards. */
        transient boolean late;

        String key() {
            return ("key".equals(type) ? "crate" : type) + ":" + id + ":" + count + ":" + money + ":" + boost + ":" + name;
        }

        /** One of: item, money, spawner, crate, wand, booster, special. */
        public String type = "item";
        /** The item, the mob, or the crate. */
        public String id;
        public int count = 1;
        public double money;
        public double boost;
        public int minutes;
        public String name;
        public Map<String, Integer> enchants;
    }

    public static class Crate {
        public String id, name, color, icon;
        /** Price of one; 0 means it can't be bought. */
        public double keyPrice;
        public List<Reward> rewards = new ArrayList<>();

        public double totalWeight() {
            return rewards.stream().mapToDouble(r -> r.weight).sum();
        }

        public String title() {
            return color + "§l" + name + " Crate";
        }
    }

    public static class Challenge {
        public String id, name, icon, stat;
        public long target;
        public double money;
        public String key;

        Challenge(String id, String name, String icon, String stat, long target, double money, String key) {
            this.id = id;
            this.name = name;
            this.icon = icon;
            this.stat = stat;
            this.target = target;
            this.money = money;
            this.key = key;
        }
    }

    /** A rank of the server, worst first. Staff ranks can't be bought and only show a title. */
    public static class Rank {
        public String id = "", prefix = "", color = "gray", icon = "minecraft:paper";
        /** Price in gems, 0 for not for sale. Up to 1.9.0 ranks cost cash, which was called price. */
        public double gems = -1;
        private Double price;
        /** How many profiles they can have. */
        public int profiles;
        /** Percent more money from jobs, dungeons and daily rewards, and percent less waiting for dungeon gates. */
        public double bonus, gateWait;
        public boolean fly, staff;

        Rank() {}

        Rank(String id, String prefix, String color, String icon, double gems, int profiles, double bonus, double gateWait, boolean fly) {
            this.id = id;
            this.prefix = prefix;
            this.color = color;
            this.icon = icon;
            this.gems = Math.max(0, gems);
            this.profiles = profiles;
            this.bonus = bonus;
            this.gateWait = gateWait;
            this.fly = fly;
            staff = gems < 0;
        }

        /** Fills in what a file from before 1.10.0 doesn't have. Says whether there was anything to do. */
        boolean update(List<Rank> defaults, boolean newPrices) {
            Rank d = defaults.stream().filter(r -> r.id.equals(id)).findFirst().orElse(null);
            boolean old = gems < 0 || profiles <= 0;
            if (newPrices && d != null && Double.valueOf(gems).equals(Map.of("vip", 50d, "mvp", 500d, "elite", 5000d, "legend", 50_000d).get(id))) {
                gems = d.gems;
                old = true;
            }
            if (gems < 0) gems = d != null ? d.gems : price != null ? Math.ceil(price / 1000) : 0;
            if (profiles <= 0) profiles = d != null ? d.profiles : 2;
            price = null;
            return old;
        }

        String title() {
            return prefix == null || prefix.isEmpty() ? "§7Member" : prefix.replace('&', '§');
        }
    }

    /** Ranks with their own icon in tools/icons.py. */
    static final List<String> RANK_ICONS = List.of("member", "vip", "mvp", "elite", "legend");

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static General general = new General();
    public static List<Category> shop = new ArrayList<>();
    public static List<Crate> crates = new ArrayList<>();
    public static List<Challenge> challenges = new ArrayList<>();
    public static List<Rank> ranks = new ArrayList<>();
    private static final Map<Item, ShopItem> BY_ITEM = new HashMap<>();

    private Config() {}

    /** Reads every file, writing the defaults for ones that don't exist. Returns the problems found. */
    public static List<String> load() {
        return load(FabricLoader.getInstance().getConfigDir().resolve("soloskyblock"));
    }

    static List<String> load(Path dir) {
        List<String> problems = new ArrayList<>();
        ConfigUpdater updater = new ConfigUpdater(dir, GSON, problems);
        general = updater.read("general.json", General.class, new General(), null);
        shop = updater.<List<Category>>read("shop.json", new TypeToken<List<Category>>() {}.getType(), Defaults.shop(), updater::mergeShop);
        crates = updater.<List<Crate>>read("crates.json", new TypeToken<List<Crate>>() {}.getType(), Defaults.crates(),
            updater::mergeCrates);
        challenges = updater.<List<Challenge>>read("challenges.json", new TypeToken<List<Challenge>>() {}.getType(), Defaults.challenges(),
            (mine, defaults) -> updater.mergeById("challenge:", mine, defaults, c -> c.id));
        ranks = updater.<List<Rank>>read("ranks.json", new TypeToken<List<Rank>>() {}.getType(), Defaults.ranks(),
            (mine, defaults) -> {
                boolean changed = updater.mergeById("rank:", mine, defaults, r -> r.id);
                // The first prices in gems were made for gems that cost cash.
                boolean newPrices = updater.isNew("prices:1.11.0");
                for (Rank r : mine) if (r != null && r.id != null) changed |= r.update(defaults, newPrices);
                return changed;
            });
        updater.finish();
        check(problems);
        problems.forEach(p -> SkyblockMod.LOG.warn("Config: {}", p));
        return problems;
    }

    /** Drops entries that name things that don't exist, so a typo can't break a menu. */
    private static void check(List<String> problems) {
        BY_ITEM.clear();
        shop.removeIf(c -> c == null || c.items == null);
        for (Category c : shop) {
            c.items.removeIf(i -> {
                boolean bad = i == null || (i.special != null ? !Special.exists(i.special) : i.spawner != null ? Text.entity(i.spawner) == null
                    : i.item == null || Text.item(i.item) == Items.AIR);
                if (bad) problems.add("shop.json: unknown entry in " + c.id + ": " + (i == null ? "null" : i.key()));
                return bad;
            });
            for (ShopItem i : c.items) if (i.spawner == null && i.special == null) BY_ITEM.putIfAbsent(Text.item(i.item), i);
        }
        crates.removeIf(c -> c == null || c.id == null || c.rewards == null);
        for (Crate c : crates) {
            // What a key to a crate was before 1.4.0 is now the crate itself.
            for (Reward r : c.rewards) if (r != null && "key".equals(r.type)) r.type = "crate";
            c.rewards.removeIf(r -> {
                boolean bad = r == null || r.weight <= 0 || switch (String.valueOf(r.type)) {
                    case "item" -> r.id == null || Text.item(r.id) == Items.AIR;
                    case "spawner" -> r.id == null || Text.entity(r.id) == null;
                    case "crate" -> crate(r.id) == null;
                    case "special" -> !Special.exists(r.id);
                    case "money", "wand", "booster" -> false;
                    default -> true;
                };
                if (bad) problems.add("crates.json: bad reward in " + c.id + ": " + (r == null ? "null" : r.type + " " + r.id));
                return bad;
            });
        }
        crates.removeIf(c -> {
            if (c.rewards.isEmpty()) problems.add("crates.json: " + c.id + " has no rewards");
            return c.rewards.isEmpty();
        });
        ranks.removeIf(r -> r == null || r.id == null || r.id.isEmpty());
        for (Rank r : ranks) {
            if (r.icon == null || Text.item(r.icon) == Items.AIR) r.icon = "minecraft:paper";
            if (r.color == null) r.color = "gray";
        }
        challenges.removeIf(c -> c == null || c.id == null || c.stat == null);
    }

    public static Crate crate(String id) {
        for (Crate c : crates) if (c.id.equals(id)) return c;
        return null;
    }

    public static Rank rank(String id) {
        for (Rank r : ranks) if (r.id.equals(id)) return r;
        return null;
    }

    public static ShopItem shopItem(Item item) {
        return BY_ITEM.get(item);
    }

    /** Base sell price before bonuses; 0 when the shop doesn't take it. */
    public static double sellPrice(Item item) {
        ShopItem i = BY_ITEM.get(item);
        return i == null ? 0 : Math.max(0, i.sell);
    }
}
