package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/** Every screen of the menu. */
public final class Menus {
    private Menus() {}

    private static ItemStack balance(ServerPlayer p) {
        return Text.icon(Items.SUNFLOWER, "§7Balance: §a" + Text.money(PlayerData.of(p).balance));
    }

    private static String bar(double part) {
        int full = (int) Math.floor(Math.min(1, part) * 20);
        return "§a" + "|".repeat(full) + "§8" + "|".repeat(20 - full);
    }

    /** A list over the top five rows with arrows below. */
    private abstract static class ListPage<T> extends Gui.Page {
        private int page;

        abstract List<T> entries();
        abstract void drawEntry(Gui g, int slot, T entry);
        abstract Gui.Page parent();
        void drawExtra(Gui g) {}

        @Override
        public void draw(Gui g) {
            List<T> all = entries();
            int pages = Math.max(1, (all.size() + 44) / 45);
            page = Math.min(page, pages - 1);
            for (int i = 0; i < 45 && page * 45 + i < all.size(); i++) drawEntry(g, i, all.get(page * 45 + i));
            if (page > 0) g.set(45, Text.icon(Items.ARROW, "§ePrevious page"), c -> turn(g, -1));
            if (page < pages - 1) g.set(53, Text.icon(Items.ARROW, "§eNext page"), c -> turn(g, 1));
            g.set(48, Text.icon(Items.OAK_DOOR, "§cBack"), c -> g.show(parent()));
            g.set(50, balance(g.player));
            drawExtra(g);
            g.fill(45, 53);
        }

        private void turn(Gui g, int by) {
            page += by;
            g.redraw();
        }
    }

    public static class MainPage extends Gui.Page {
        @Override
        public String title() {
            return "§8Skyblock Menu";
        }

        @Override
        public void draw(Gui g) {
            ServerPlayer p = g.player;
            PlayerData d = PlayerData.of(p);
            SkyData data = SkyData.get(p.server);
            ItemStack head = Text.icon(Items.PLAYER_HEAD, "§b§l" + p.getScoreboardName(),
                "§7Balance: §a" + Text.money(d.balance), "§7Mob kills: §f" + d.stat("kills"), "§7Ores mined: §f" + d.stat("ores"),
                "§7Crops harvested: §f" + d.stat("crops"), "§7Crates opened: §f" + d.stat("crates"),
                "§7Time played: §f" + Text.time(d.playTicks / 20));
            head.set(DataComponents.PROFILE, new ResolvableProfile(p.getGameProfile()));
            g.set(4, head);
            g.set(19, Text.icon(Items.EMERALD, "§a§lShop", "§7Buy and sell items", "§7and buy mob spawners"), c -> g.show(new ShopPage()));
            g.set(21, Text.icon(Items.ENDER_CHEST, "§d§lCrates", "§7Open lootboxes with keys", "§7You have §f" + Crates.allKeys(p) + "§7 keys"),
                c -> g.show(new CratesPage()));
            g.set(23, Text.icon(Items.ANVIL, "§6§lUpgrades", "§7Better ore generator, faster", "§7spawners, higher prices..."), c -> g.show(new UpgradesPage()));
            long ready = Config.challenges.stream().filter(c -> !d.claimed.contains(c.id) && d.stat(c.stat) >= c.target).count();
            ItemStack book = Text.icon(Items.WRITABLE_BOOK, "§e§lChallenges", "§7Finish goals for money and keys",
                ready > 0 ? "§a" + ready + " ready to claim!" : null);
            g.set(25, ready > 0 ? Text.glint(book) : book, c -> g.show(new ChallengesPage()));
            g.set(29, Text.icon(Items.HOPPER, "§a§lSell All", "§7Sell everything the shop takes", "§7from your inventory",
                "§7Price bonus: §fx" + String.format(java.util.Locale.ROOT, "%.2f", Economy.multiplier(p))), c -> {
                Economy.sellInventory(p, null, Integer.MAX_VALUE);
                g.redraw();
            });
            long wait = Rewards.dailyWait(d);
            ItemStack daily = Text.icon(Items.CLOCK, "§b§lDaily Reward", "§7Streak: §f" + d.streak + " days",
                wait > 0 ? "§cReady in " + Text.time(wait / 1000) : "§aClick to claim!");
            g.set(31, wait > 0 ? daily : Text.glint(daily), c -> {
                Rewards.daily(p);
                g.redraw();
            });
            g.set(33, Text.icon(Items.GRASS_BLOCK, "§2§lIsland", "§7Level: §b" + data.level + " §8(best " + data.bestLevel + ")",
                "§eLeft-click §7to go home", "§eRight-click §7to work out your level"), c -> {
                if (c.right()) {
                    islandLevel(p);
                    g.redraw();
                } else {
                    p.closeContainer();
                    Island.goHome(p);
                }
            });
            g.set(49, Text.icon(Items.OAK_SIGN, "§7Sidebar: " + (d.sidebar ? "§aon" : "§coff"), "§7Click to change"), c -> {
                d.sidebar = !d.sidebar;
                g.redraw();
            });
            g.fill(0, Gui.SIZE - 1);
        }
    }

    public static void islandLevel(ServerPlayer p) {
        if (!Island.isSkyblock(p.server)) {
            Text.send(p, "§cIsland levels only work in a Skyblock Island world.");
            return;
        }
        Text.send(p, "Your island is level §b" + Island.measure(p) + "§7. Place blocks (metal blocks count most) and spawners to raise it.");
    }

    public static class ShopPage extends Gui.Page {
        private static final int[] SLOTS = {10, 12, 14, 16, 19, 21, 23, 25, 28, 30, 32, 34, 37, 39, 41, 43, 11, 13, 15, 20, 22, 24, 29, 31, 33, 38, 40, 42};

        @Override
        public String title() {
            return "§8Shop";
        }

        @Override
        public void draw(Gui g) {
            for (int i = 0; i < Math.min(SLOTS.length, Config.shop.size()); i++) {
                Config.Category cat = Config.shop.get(i);
                g.set(SLOTS[i], Text.icon(Text.item(cat.icon), cat.name, "§7" + cat.items.size() + " items"), c -> g.show(new CategoryPage(cat)));
            }
            g.set(48, Text.icon(Items.OAK_DOOR, "§cBack"), c -> g.show(new MainPage()));
            g.set(50, balance(g.player));
            g.fill(0, Gui.SIZE - 1);
        }
    }

    public static class CategoryPage extends ListPage<Config.ShopItem> {
        private final Config.Category cat;

        public CategoryPage(Config.Category cat) {
            this.cat = cat;
        }

        @Override
        public String title() {
            return "§8Shop - " + cat.name.replaceAll("§.", "");
        }

        @Override
        List<Config.ShopItem> entries() {
            return cat.items;
        }

        @Override
        Gui.Page parent() {
            return new ShopPage();
        }

        @Override
        void drawEntry(Gui g, int slot, Config.ShopItem e) {
            boolean spawner = e.spawner != null;
            ItemStack icon = spawner ? Text.icon(Items.SPAWNER, "§e" + Text.entityName(e.spawner) + " Spawner") : new ItemStack(Text.item(e.item));
            int stack = spawner ? 16 : icon.getMaxStackSize();
            double sell = e.sell * Economy.multiplier(g.player);
            List<String> lore = new ArrayList<>();
            lore.add(e.buy > 0 ? "§7Buy: §a" + Text.money(e.buy) : "§8Can't be bought");
            lore.add(e.sell > 0 ? "§7Sell: §6" + Text.money(sell) : "§8Can't be sold");
            lore.add("");
            if (e.buy > 0) lore.add("§eLeft-click §7buy 1" + (stack > 1 ? " §8| §eShift §7buy " + stack : ""));
            if (e.sell > 0) lore.add("§eRight-click §7sell 1 §8| §eShift §7sell all");
            g.set(slot, Text.dress(icon, null, lore.toArray(String[]::new)), c -> {
                if (!c.right()) {
                    if (e.buy > 0) Economy.buy(g.player, e, c.shift() ? stack : 1);
                } else if (e.sell > 0) {
                    Economy.sellInventory(g.player, Text.item(e.item), c.shift() ? Integer.MAX_VALUE : 1);
                }
                g.redraw();
            });
        }

        @Override
        void drawExtra(Gui g) {
            g.set(49, Text.icon(Items.HOPPER, "§a§lSell All", "§7Sell everything the shop takes", "§7from your inventory"), c -> {
                Economy.sellInventory(g.player, null, Integer.MAX_VALUE);
                g.redraw();
            });
        }
    }

    public static class CratesPage extends ListPage<Config.Crate> {
        private static final double BLOCK_PRICE = 1000;

        @Override
        public String title() {
            return "§8Crates";
        }

        @Override
        List<Config.Crate> entries() {
            return Config.crates;
        }

        @Override
        Gui.Page parent() {
            return new MainPage();
        }

        @Override
        void drawEntry(Gui g, int slot, Config.Crate crate) {
            // Spread the first few crates across the middle of the screen.
            int at = Config.crates.size() <= 7 ? 19 + slot : slot;
            int keys = Crates.keys(g.player, crate);
            ItemStack icon = Text.icon(Text.item(crate.icon), crate.title(), "§7Your keys: §f" + keys, "",
                "§eLeft-click §7open", "§eShift-left §7open all at once", "§eRight-click §7see rewards, buy keys");
            g.set(at, keys > 0 ? Text.glint(icon) : icon, c -> {
                if (c.right()) g.show(new CratePage(crate));
                else if (c.shift()) {
                    Crates.openAll(g.player, crate);
                    g.redraw();
                } else Crates.open(g.player, crate);
            });
        }
    }

    public static class CratePage extends ListPage<Config.Reward> {
        private final Config.Crate crate;

        public CratePage(Config.Crate crate) {
            this.crate = crate;
        }

        @Override
        public String title() {
            return "§8" + crate.name + " Crate";
        }

        @Override
        List<Config.Reward> entries() {
            return crate.rewards;
        }

        @Override
        Gui.Page parent() {
            return new CratesPage();
        }

        @Override
        void drawEntry(Gui g, int slot, Config.Reward r) {
            g.set(slot, Crates.icon(g.player, crate, r));
        }

        @Override
        void drawExtra(Gui g) {
            ServerPlayer p = g.player;
            g.set(49, Text.icon(Items.ENDER_CHEST, "§a§lOpen", "§7Your keys: §f" + Crates.keys(p, crate)), c -> Crates.open(p, crate));
            if (crate.keyPrice > 0) {
                g.set(47, Text.icon(Items.TRIPWIRE_HOOK, "§eBuy a key", "§7Price: §a" + Text.money(crate.keyPrice)), c -> {
                    if (Economy.charge(p, crate.keyPrice)) Rewards.giveKey(p, crate.id, 1);
                    g.redraw();
                });
            }
            g.set(51, Text.icon(Items.CHEST, "§eBuy a crate block", "§7Decorate your island with it", "§7Price: §a" + Text.money(CratesPage.BLOCK_PRICE)), c -> {
                if (Economy.charge(p, CratesPage.BLOCK_PRICE)) Economy.give(p, Special.crate(crate), 1);
                g.redraw();
            });
        }
    }

    public static class UpgradesPage extends Gui.Page {
        private static final int[] SLOTS = {20, 22, 24, 29, 31, 33};

        @Override
        public String title() {
            return "§8Island Upgrades";
        }

        @Override
        public void draw(Gui g) {
            SkyData data = SkyData.get(g.player.server);
            for (Upgrade u : Upgrade.values()) {
                int level = data.upgrade(u);
                boolean max = level >= u.max;
                g.set(SLOTS[u.ordinal()], Text.icon(u.icon, "§6§l" + u.title + " §7" + level + "/" + u.max, "§7" + u.about, "",
                    "§7Now: §f" + u.effect.apply(level), max ? null : "§7Next: §a" + u.effect.apply(level + 1),
                    max ? "§aFully upgraded" : "§7Price: §e" + Text.money(u.cost(level))), c -> {
                    int now = data.upgrade(u);
                    if (now >= u.max || !Economy.charge(g.player, u.cost(now))) return;
                    data.upgrades.put(u.name(), now + 1);
                    Text.send(g.player, "§aUpgraded §f" + u.title + "§a to level " + (now + 1) + "!");
                    Sounds.levelUp(g.player);
                    g.redraw();
                });
            }
            g.set(48, Text.icon(Items.OAK_DOOR, "§cBack"), c -> g.show(new MainPage()));
            g.set(50, balance(g.player));
            g.fill(0, Gui.SIZE - 1);
        }
    }

    public static class ChallengesPage extends ListPage<Config.Challenge> {
        @Override
        public String title() {
            return "§8Challenges";
        }

        @Override
        List<Config.Challenge> entries() {
            return Config.challenges;
        }

        @Override
        Gui.Page parent() {
            return new MainPage();
        }

        @Override
        void drawEntry(Gui g, int slot, Config.Challenge ch) {
            PlayerData d = PlayerData.of(g.player);
            boolean claimed = d.claimed.contains(ch.id), done = d.stat(ch.stat) >= ch.target;
            Config.Crate key = ch.key == null ? null : Config.crate(ch.key);
            ItemStack icon = Text.icon(claimed ? Items.LIME_DYE : Text.item(ch.icon), (claimed ? "§a" : "§e") + "§l" + ch.name,
                "§7" + describe(ch), bar((double) d.stat(ch.stat) / ch.target) + " §7" + Math.min(d.stat(ch.stat), ch.target) + "/" + ch.target, "",
                "§7Reward: §a" + Text.money(ch.money) + (key == null ? "" : "§7 and a " + key.color + key.name + " Key"),
                claimed ? "§aClaimed" : done ? "§a§lClick to claim!" : null);
            g.set(slot, done && !claimed ? Text.glint(icon) : icon, c -> {
                Rewards.claim(g.player, ch);
                g.redraw();
            });
        }

        private static String describe(Config.Challenge ch) {
            String s = ch.stat;
            if (s.startsWith("mine:")) return "Mine " + ch.target + " " + Text.item(s.substring(5)).getDescription().getString();
            if (s.startsWith("kill:")) return "Kill " + ch.target + " of: " + Text.entityName(s.substring(5));
            return switch (s) {
                case "logs" -> "Chop " + ch.target + " logs";
                case "ores" -> "Mine " + ch.target + " ores";
                case "crops" -> "Harvest " + ch.target + " grown crops";
                case "kills" -> "Kill " + ch.target + " mobs";
                case "spawners" -> "Have " + ch.target + " spawners placed at once";
                case "crates" -> "Open " + ch.target + " crates";
                case "earned" -> "Earn " + Text.money(ch.target) + " by selling";
                case "level" -> "Reach island level " + ch.target;
                case "dailies" -> "Claim " + ch.target + " daily rewards";
                default -> s + ": " + ch.target;
            };
        }
    }

    /** Opened by right-clicking a merged spawner. */
    public static class SpawnerPage extends Gui.Page {
        private final ServerLevel level;
        private final BlockPos pos;

        public SpawnerPage(ServerLevel level, BlockPos pos) {
            this.level = level;
            this.pos = pos;
        }

        @Override
        public String title() {
            return "§8Spawner";
        }

        @Override
        public void draw(Gui g) {
            Placed s = PlacedBlocks.at(level, pos);
            if (s != null) {
                double seconds = Config.general.spawnerIntervalTicks * (1 - 0.06 * SkyData.get(g.player.server).upgrade(Upgrade.SPAWNER_SPEED)) / 20;
                g.set(13, Text.icon(Items.SPAWNER, "§e§l" + s.count + "x §f" + Text.entityName(s.type) + " Spawner",
                    "§7Spawns §f" + s.count + " to " + 2 * s.count + "§7 mobs every §f" + String.format(java.util.Locale.ROOT, "%.1f", seconds) + "s",
                    "§7while you are within " + Config.general.spawnerPlayerRange + " blocks", "",
                    "§7Hold matching spawners and right-click", "§7this one to merge them. Sneak to add", "§7the whole hand."));
                button(g, 29, 1);
                button(g, 31, 64);
                button(g, 33, s.count);
            }
            g.set(49, Text.icon(Items.OAK_DOOR, "§cClose"), c -> g.player.closeContainer());
            g.fill(0, Gui.SIZE - 1);
        }

        private void button(Gui g, int slot, int n) {
            g.set(slot, Text.icon(Items.HOPPER, slot == 33 ? "§eTake all" : "§eTake " + n), c -> {
                PlacedBlocks.take(g.player, level, pos, n);
                if (PlacedBlocks.at(level, pos) == null) g.player.closeContainer();
                else g.redraw();
            });
        }
    }
}
