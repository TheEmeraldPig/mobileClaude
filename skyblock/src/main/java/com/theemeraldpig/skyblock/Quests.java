package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Quest trees. What a quest asks and pays is in challenges.json; where it sits and what comes before it is here. */
public final class Quests {
    private Quests() {}

    /** A quest on the 9x5 grid. Lines run to it through the column on its left, so keep that one free. */
    record Node(String id, int column, int row, String parent) {}

    record Tree(String id, String title, Item icon, List<Node> nodes) {}

    // "quest column row parent"
    static final List<Tree> TREES = List.of(
        tree("mining", "§bMining", Items.IRON_PICKAXE, """
            cobble1 0 2 -
            cobble2 2 1 cobble1
            cobble3 4 0 cobble2
            cobble4 8 0 cobble3
            ore1 2 3 cobble1
            iron1 4 2 ore1
            ore2 6 2 iron1
            ore3 8 2 ore2
            gold1 4 4 ore1
            diamond1 6 4 gold1
            debris1 8 4 diamond1
            """),
        tree("nature", "§aNature", Items.OAK_SAPLING, """
            log1 0 2 -
            log2 2 0 log1
            log3 4 0 log2
            crop1 2 2 log1
            crop2 4 2 crop1
            crop3 6 2 crop2
            crop4 8 2 crop3
            fish1 2 4 log1
            fish2 4 4 fish1
            fish3 6 4 fish2
            """),
        tree("combat", "§cCombat", Items.IRON_SWORD, """
            kill1 0 2 -
            zombie1 2 0 kill1
            skeleton1 4 0 zombie1
            creeper1 6 0 skeleton1
            wither1 8 0 creeper1
            kill2 2 2 kill1
            kill3 4 2 kill2
            kill4 6 2 kill3
            kill5 8 2 kill4
            blaze 4 4 kill2
            ender 6 4 blaze
            golem 8 4 ender
            """),
        tree("hunter", "§9Hunter", Items.ENDER_EYE, """
            gate1 0 2 -
            gate2 2 0 gate1
            gate3 4 0 gate2
            relic1 6 0 gate3
            clear_d 2 2 gate1
            clear_c 4 2 clear_d
            clear_b 6 2 clear_c
            clear_a 8 2 clear_b
            clear_s 8 0 clear_a
            boss1 2 1 gate1
            wave1 4 1 boss1
            wave2 6 1 wave1
            forge1 2 3 gate1
            forge2 4 3 forge1
            legend1 6 3 forge2
            hunter1 2 4 gate1
            hunter2 4 4 hunter1
            hunter3 6 4 hunter2
            """),
        tree("machines", "§6Machines", Items.DISPENSER, """
            spawner1 0 2 -
            robot1 2 0 spawner1
            robot2 4 0 robot1
            robot3 6 0 robot2
            spawner2 2 2 spawner1
            spawner3 4 2 spawner2
            spawner4 6 2 spawner3
            addon1 2 4 spawner1
            addon2 4 4 addon1
            """),
        tree("wealth", "§eWealth", Items.GOLD_INGOT, """
            earn1 0 2 -
            earn2 2 2 earn1
            earn3 4 2 earn2
            earn4 6 2 earn3
            earn5 8 2 earn4
            level1 2 0 earn1
            level2 4 0 level1
            level3 6 0 level2
            crate1 2 1 earn1
            crate2 4 1 crate1
            crate3 6 1 crate2
            daily1 2 3 earn1
            daily2 4 3 daily1
            enchant1 2 4 earn1
            enchant2 4 4 enchant1
            """));

    private static Tree tree(String id, String title, Item icon, String lines) {
        List<Node> nodes = new ArrayList<>();
        for (String line : lines.strip().split("\n")) {
            String[] w = line.strip().split(" ");
            nodes.add(new Node(w[0], Integer.parseInt(w[1]), Integer.parseInt(w[2]), w[3].equals("-") ? null : w[3]));
        }
        return new Tree(id, title, icon, nodes);
    }

    static Config.Challenge quest(String id) {
        for (Config.Challenge c : Config.challenges) if (c.id.equals(id)) return c;
        return null;
    }

    private static Node node(String id) {
        for (Tree t : TREES) for (Node n : t.nodes) if (n.id.equals(id)) return n;
        return null;
    }

    /** Open once the quest before it is claimed. One that was deleted from the config doesn't block the way. */
    static boolean open(PlayerData d, String id) {
        for (Node n = node(id); n != null && n.parent != null; n = node(n.parent)) {
            if (quest(n.parent) != null) return d.claimed.contains(n.parent);
        }
        return true;
    }

    static boolean ready(PlayerData d, Config.Challenge c) {
        return !d.claimed.contains(c.id) && d.stat(c.stat) >= c.target && open(d, c.id);
    }

    static long ready(PlayerData d) {
        return Config.challenges.stream().filter(c -> ready(d, c)).count();
    }

    /** Quests someone added to the config that aren't in a tree. */
    static List<Config.Challenge> extra() {
        return Config.challenges.stream().filter(c -> node(c.id) == null).toList();
    }

    /** Which cells lines run through: left 1, right 2, up 4, down 8, and 16 when the way is open. */
    static Map<Integer, Integer> lines(Tree tree, PlayerData d) {
        Map<Integer, Integer> cells = new LinkedHashMap<>();
        for (Node n : tree.nodes) {
            Node from = n.parent == null ? null : node(n.parent);
            if (from == null) continue;
            int on = open(d, n.id) ? 16 : 0;
            if (from.column == n.column) {
                for (int r = Math.min(from.row, n.row) + 1; r < Math.max(from.row, n.row); r++) cells.merge(r * 9 + n.column, 12 | on, (a, b) -> a | b);
                continue;
            }
            int bend = n.column - 1;
            for (int c = from.column + 1; c < bend; c++) cells.merge(from.row * 9 + c, 3 | on, (a, b) -> a | b);
            int step = Integer.signum(n.row - from.row);
            for (int r = from.row; ; r += step) {
                int mask = (r == from.row ? 1 : step > 0 ? 4 : 8) | (r == n.row ? 2 : step > 0 ? 8 : 4);
                cells.merge(r * 9 + bend, mask | on, (a, b) -> a | b);
                if (r == n.row) break;
            }
        }
        return cells;
    }

    public static class QuestsPage extends Gui.Page {
        private int tree;

        @Override
        public String title() {
            return "§8Quests";
        }

        @Override
        String tab() {
            return "quests";
        }

        @Override
        public void draw(Gui g) {
            PlayerData d = PlayerData.of(g.player);
            List<Config.Challenge> extra = extra();
            if (tree < TREES.size()) {
                Tree t = TREES.get(tree);
                lines(t, d).forEach((slot, mask) -> g.set(slot, Text.look(
                    Text.icon((mask & 16) != 0 ? Items.LIME_STAINED_GLASS_PANE : Items.GRAY_STAINED_GLASS_PANE, "§r "), "line_" + mask)));
                for (Node n : t.nodes) {
                    Config.Challenge c = quest(n.id);
                    if (c != null) cell(g, n.row * 9 + n.column, c, d, n);
                }
            } else {
                for (int i = 0; i < Math.min(45, extra.size()); i++) cell(g, i, extra.get(i), d, null);
            }
            for (int i = 0; i < TREES.size(); i++) {
                Tree t = TREES.get(i);
                tab(g, i, d, t.title, Text.look(Text.icon(t.icon, ""), "tree_" + t.id), t.nodes.stream().map(n -> quest(n.id)).filter(java.util.Objects::nonNull).toList());
            }
            if (!extra.isEmpty()) tab(g, TREES.size(), d, "§fMore", Text.look(Text.icon(Items.PAPER, ""), "tree_more"), extra);
            else g.set(51, Menus.balance(g.player));
            long ready = ready(d);
            ItemStack all = Text.icon(Items.LIME_DYE, "§a§lClaim everything", ready > 0 ? "§7Ready: §f" + ready : "§7Nothing is ready yet");
            g.set(52, ready > 0 ? Text.glint(all) : all, c -> {
                // Claiming one can open the next.
                for (boolean more = true; more; ) {
                    more = false;
                    for (Config.Challenge q : Config.challenges) {
                        if (!ready(d, q)) continue;
                        Rewards.claim(g.player, q);
                        more = true;
                    }
                }
                g.redraw();
            });
            g.set(53, Text.icon(Items.OAK_DOOR, "§cBack"), c -> g.show(new Menus.MainPage()));
            g.fill(0, Gui.SIZE - 1);
        }

        private void tab(Gui g, int i, PlayerData d, String title, ItemStack icon, List<Config.Challenge> quests) {
            long done = quests.stream().filter(c -> d.claimed.contains(c.id)).count(), ready = quests.stream().filter(c -> ready(d, c)).count();
            Text.dress(icon, title + " Quests", "§7Done: §f" + done + "/" + quests.size(), ready > 0 ? "§a" + ready + " ready to claim!" : null, i == tree ? null : "§eClick to look");
            if (i == tree) Text.tag(icon, "frame", "ready");
            g.set(45 + i, ready > 0 ? Text.glint(icon) : icon, c -> {
                tree = i;
                g.redraw();
            });
        }

        private void cell(Gui g, int slot, Config.Challenge c, PlayerData d, Node n) {
            boolean claimed = d.claimed.contains(c.id), open = open(d, c.id), ready = ready(d, c);
            Config.Crate key = c.key == null ? null : Config.crate(c.key);
            Config.Challenge before = n == null || n.parent == null ? null : quest(n.parent);
            ItemStack icon = Text.icon(Text.item(c.icon), (claimed ? "§a" : open ? "§e" : "§8") + "§l" + c.name,
                "§7" + describe(c), Menus.bar((double) d.stat(c.stat) / c.target) + " §7" + Math.min(d.stat(c.stat), c.target) + "/" + c.target, "",
                "§7Reward: §a" + Text.money(c.money) + (key == null ? "" : "§7 and a " + key.color + key.name + " Crate"),
                claimed ? "§aClaimed" : ready ? "§a§lClick to claim!" : !open && before != null ? "§cClaim §f" + before.name + "§c first" : null);
            Text.tag(icon, "frame", claimed ? "done" : ready ? "ready" : open ? "open" : "locked");
            g.set(slot, ready ? Text.glint(icon) : icon, x -> {
                Rewards.claim(g.player, c);
                g.redraw();
            });
        }
    }

    static String describe(Config.Challenge ch) {
        String s = ch.stat;
        if (s.startsWith("mine:")) return "Mine " + ch.target + " " + Text.item(s.substring(5)).getDescription().getString();
        if (s.startsWith("kill:")) return "Kill " + ch.target + " of: " + Text.entityName(s.substring(5));
        if (s.startsWith("clear:")) return "Clear the " + s.substring(6) + "-Rank gate " + (ch.target == 1 ? "once" : ch.target + " times");
        return switch (s) {
            case "logs" -> "Chop " + ch.target + " logs";
            case "ores" -> "Mine " + ch.target + " ores";
            case "crops" -> "Harvest " + ch.target + " grown crops";
            case "fish" -> "Catch " + ch.target + " fish";
            case "kills" -> "Kill " + ch.target + " mobs";
            case "spawners" -> "Have " + ch.target + " spawners placed at once";
            case "crates" -> "Open " + ch.target + " crates";
            case "earned" -> "Earn " + Text.money(ch.target) + " from selling, jobs and dungeons";
            case "level" -> "Reach island level " + ch.target;
            case "hunter" -> "Reach level " + ch.target;
            case "gates" -> "Clear " + ch.target + (ch.target == 1 ? " dungeon" : " dungeons");
            case "bosses" -> "Beat " + ch.target + " dungeon bosses";
            case "waves" -> "Survive " + ch.target + " waves in Endless Waves";
            case "forged" -> "Upgrade dungeon gear " + ch.target + " times";
            case "legendary" -> "Get a Legendary or Mythic piece of gear";
            case "relics" -> "Use relic powers " + ch.target + " times";
            case "robots" -> "Have " + ch.target + (ch.target == 1 ? " robot" : " robots") + " placed at once";
            case "addons" -> "Install " + ch.target + " spawner addons";
            case "enchants" -> "Open " + ch.target + " mystery enchant books";
            case "scrolls" -> "Use " + ch.target + " overcharge scrolls";
            case "dailies" -> "Claim " + ch.target + " daily rewards";
            default -> s + ": " + ch.target;
        };
    }
}
