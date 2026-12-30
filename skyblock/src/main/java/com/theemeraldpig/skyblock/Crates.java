package com.theemeraldpig.skyblock;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Keys, rolling and handing out rewards. */
public final class Crates {
    private Crates() {}

    public static int keys(ServerPlayer p, Config.Crate crate) {
        Inventory inv = p.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (Text.tag(s, "key").equals(crate.id)) n += s.getCount();
        }
        return n;
    }

    public static int allKeys(ServerPlayer p) {
        return Config.crates.stream().mapToInt(c -> keys(p, c)).sum();
    }

    private static boolean takeKey(ServerPlayer p, Config.Crate crate) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (Text.tag(s, "key").equals(crate.id)) {
                s.shrink(1);
                return true;
            }
        }
        Text.send(p, "§cYou don't have a " + crate.name + " key. Find them by mining, killing mobs and playing, or buy one in /crates.");
        Sounds.no(p);
        return false;
    }

    public static int roll(Config.Crate crate, RandomSource random) {
        double r = random.nextDouble() * crate.totalWeight();
        for (int i = 0; i < crate.rewards.size(); i++) {
            r -= crate.rewards.get(i).weight;
            if (r < 0) return i;
        }
        return crate.rewards.size() - 1;
    }

    /** Uses up a key and starts the spinning animation. */
    public static void open(ServerPlayer p, Config.Crate crate) {
        deliverPending(p);
        if (!takeKey(p, crate)) return;
        int won = roll(crate, p.getRandom());
        // Remembered first, so quitting during the animation doesn't lose the reward.
        PlayerData.of(p).pendingCrate = crate.id + ":" + won;
        Gui.Page page = new RollPage(crate, won);
        if (p.containerMenu instanceof Gui g) g.show(page);
        else Gui.open(p, page);
    }

    /** Opens every key at once and lists what came out. */
    public static void openAll(ServerPlayer p, Config.Crate crate) {
        int n = keys(p, crate);
        if (n == 0) {
            takeKey(p, crate);
            return;
        }
        Map<String, Integer> won = new LinkedHashMap<>();
        for (int i = 0; i < n && takeKey(p, crate); i++) {
            Config.Reward r = crate.rewards.get(roll(crate, p.getRandom()));
            grant(p, r);
            won.merge(name(r), 1, Integer::sum);
        }
        PlayerData.of(p).count(p, "crates", n);
        Text.send(p, "Opened §f" + n + "x " + crate.title() + "§7:");
        won.forEach((name, times) -> p.sendSystemMessage(Text.of(" §8- §f" + (times > 1 ? times + "x " : "") + name)));
        Sounds.levelUp(p);
    }

    /** Hands over a reward that was rolled but not given yet. */
    public static void deliverPending(ServerPlayer p) {
        PlayerData d = PlayerData.of(p);
        if (d.pendingCrate.isEmpty()) return;
        int colon = d.pendingCrate.lastIndexOf(':');
        Config.Crate crate = Config.crate(d.pendingCrate.substring(0, colon));
        int index = Integer.parseInt(d.pendingCrate.substring(colon + 1));
        d.pendingCrate = "";
        if (crate == null || index >= crate.rewards.size()) return;
        Config.Reward r = crate.rewards.get(index);
        grant(p, r);
        d.count(p, "crates", 1);
        double chance = r.weight / crate.totalWeight();
        Component msg = Text.of("§b§lSkyblock §8» §7You won §f" + name(r) + "§7 from a " + crate.title() + "§7!");
        if (chance < 0.03) p.server.getPlayerList().broadcastSystemMessage(Text.of("§6§l★ RARE DROP ★ §f" + p.getScoreboardName() + "§7 won §f" + name(r) + "§7!"), false);
        else p.sendSystemMessage(msg);
        Sounds.levelUp(p);
    }

    public static void grant(ServerPlayer p, Config.Reward r) {
        switch (r.type) {
            case "money" -> PlayerData.of(p).pay(r.money);
            case "booster" -> {
                PlayerData d = PlayerData.of(p);
                long ticks = r.minutes * 1200L;
                // Same or weaker boosters add time to the one that is running.
                if (d.boostTicks > 0 && d.boostMult >= r.boost) d.boostTicks += ticks;
                else {
                    d.boostMult = r.boost;
                    d.boostTicks = ticks;
                }
            }
            default -> Economy.give(p, item(p, r), r.count);
        }
    }

    /** The actual item for a reward, one of it. */
    private static ItemStack item(ServerPlayer p, Config.Reward r) {
        return switch (r.type) {
            case "spawner" -> Special.spawner(r.id, 1);
            case "key" -> Special.key(Config.crate(r.id), 1);
            case "wand" -> Special.wand();
            case "special" -> Special.byId(r.id, p.registryAccess());
            default -> {
                ItemStack s = new ItemStack(Text.item(r.id));
                if (r.name != null) Text.dress(s, r.name);
                if (r.enchants != null) {
                    var registry = p.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
                    r.enchants.forEach((id, level) -> {
                        ResourceLocation rl = ResourceLocation.tryParse(id);
                        if (rl != null) registry.getHolder(rl).ifPresent(h -> s.enchant(h, level));
                    });
                }
                yield s;
            }
        };
    }

    public static String name(Config.Reward r) {
        return switch (r.type) {
            case "money" -> Text.money(r.money);
            case "booster" -> r.boost + "x Sell Booster (" + r.minutes + " min)";
            case "wand" -> "Sell Wand";
            case "special" -> (r.count > 1 ? r.count + "x " : "") + specialName(r.id);
            case "spawner" -> r.count + "x " + Text.entityName(r.id) + " Spawner";
            case "key" -> r.count + "x " + Config.crate(r.id).name + " Key";
            default -> (r.count > 1 ? r.count + "x " : "") + (r.name != null ? r.name : Text.item(r.id).getDescription().getString());
        };
    }

    private static String specialName(String id) {
        String[] w = id.split(":");
        return switch (w[0]) {
            case "addon" -> Addon.byId(w[1]).title + " Addon";
            case "robot" -> Robot.Kind.byId(w[1]).title + " Robot";
            case "scroll" -> "Overcharge Scroll";
            case "relic" -> "Relic";
            case "elixir" -> "Elixir of Growth";
            case "mystery_book" -> "Mystery Enchant Book";
            case "repair_kit" -> "Repair Kit";
            default -> "Enchanted Book";
        };
    }

    public static ItemStack icon(ServerPlayer p, Config.Crate crate, Config.Reward r) {
        double chance = 100 * r.weight / crate.totalWeight();
        String rarity = chance < 3 ? "§6§lJACKPOT" : chance < 7 ? "§5Epic" : chance < 12 ? "§9Rare" : "§aCommon";
        String line = rarity + " §8- §7" + String.format(Locale.ROOT, "%.1f%%", chance);
        return switch (r.type) {
            case "money" -> Text.icon(Items.SUNFLOWER, "§a" + name(r), line);
            case "booster" -> Text.icon(Items.POTION, "§d" + name(r), line);
            default -> {
                ItemStack s = item(p, r);
                s.setCount(Math.min(r.count, s.getMaxStackSize()));
                yield Text.dress(s, null, line);
            }
        };
    }

    /** Rewards slide past a marker, slow down and stop on the one that was won. */
    private static class RollPage extends Gui.Page {
        private static final int STEPS = 38;
        private final Config.Crate crate;
        private final int[] strip = new int[STEPS + 9];
        private final RandomSource random = RandomSource.create();
        private int step, wait = 1;
        private boolean done;

        RollPage(Config.Crate crate, int won) {
            this.crate = crate;
            for (int i = 0; i < strip.length; i++) strip[i] = roll(crate, random);
            strip[STEPS + 4] = won;
        }

        @Override
        public String title() {
            return "§8Opening " + crate.name + " Crate...";
        }

        @Override
        public void draw(Gui g) {
            for (int i = 0; i < 9; i++) g.set(18 + i, icon(g.player, crate, crate.rewards.get(strip[step + i])));
            g.set(13, Text.look(Text.icon(Items.HOPPER, "§e▼"), "pointer"));
            g.set(31, Text.look(Text.icon(Items.LIME_STAINED_GLASS_PANE, "§e▲"), "pointer_up"));
            if (done) {
                int left = keys(g.player, crate);
                g.set(47, Text.icon(Items.TRIPWIRE_HOOK, "§aOpen another", "§7You have §f" + left + "§7 more"), c -> open(g.player, crate));
                g.set(51, Text.look(Text.icon(Items.ARROW, "§7Back to crates"), "back"), c -> g.show(new Menus.CratesPage()));
            }
            var panes = new net.minecraft.world.item.Item[] {Items.LIME_STAINED_GLASS_PANE, Items.YELLOW_STAINED_GLASS_PANE,
                Items.ORANGE_STAINED_GLASS_PANE, Items.PINK_STAINED_GLASS_PANE, Items.LIGHT_BLUE_STAINED_GLASS_PANE, Items.PURPLE_STAINED_GLASS_PANE};
            for (int i = 0; i < Gui.SIZE; i++) {
                if (i < 9 || i > 35 && i < 45) g.set(i, Text.icon(done ? Items.LIME_STAINED_GLASS_PANE : panes[random.nextInt(panes.length)], "§r "));
            }
            g.fill(0, Gui.SIZE - 1);
        }

        @Override
        public void tick(Gui g) {
            if (done || --wait > 0) return;
            if (step == STEPS) {
                done = true;
                deliverPending(g.player);
            } else {
                step++;
                // Two steps back from the end it takes about half a second per step.
                int left = STEPS - step;
                wait = left > 18 ? 1 : left > 10 ? 2 : left > 5 ? 4 : left > 2 ? 7 : left > 0 ? 10 : 14;
                Sounds.tick(g.player);
            }
            g.redraw();
        }

        @Override
        public void closed(Gui g) {
            // After a disconnect the inventory is already saved, so the reward waits for the next login.
            if (!done && !g.player.hasDisconnected() && !g.player.isRemoved()) {
                done = true;
                deliverPending(g.player);
            }
        }
    }
}
