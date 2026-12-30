package com.theemeraldpig.skyblock;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.tree.CommandNode;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.UserBanListEntry;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** For operators: /admin with and without a menu. Works on everybody who ever joined, not only on who is online. */
public final class Admin {
    private static final int LEVEL = 2, BAN_LEVEL = 3;
    private static final SimpleCommandExceptionType UNKNOWN = new SimpleCommandExceptionType(Text.of("Nobody with that name has played here"));
    private static final SimpleCommandExceptionType OFFLINE = new SimpleCommandExceptionType(Text.of("That player isn't online"));
    private static final SimpleCommandExceptionType PROTECTED = new SimpleCommandExceptionType(Text.of("You can't do that to yourself or another operator. Use /deop first"));
    private static final SimpleCommandExceptionType TIME = new SimpleCommandExceptionType(Text.of("Give a time such as 30m, 12h or 7d, or forever"));

    private Admin() {}

    interface Task {
        /** Returns what happened. */
        String run(CommandContext<CommandSourceStack> c, Target t) throws CommandSyntaxException;
    }

    record Target(MinecraftServer server, UUID id, PlayerData d) {
        ServerPlayer player() {
            return server.getPlayerList().getPlayer(id);
        }

        ServerPlayer online() throws CommandSyntaxException {
            if (player() == null) throw OFFLINE.create();
            return player();
        }

        String name() {
            return d.name.isEmpty() ? "Someone" : d.name;
        }

        GameProfile profile() {
            return player() != null ? player().getGameProfile() : new GameProfile(id, name());
        }
    }

    static boolean allowed(ServerPlayer p) {
        return p.hasPermissions(LEVEL);
    }

    static Target target(MinecraftServer server, String name) {
        SkyData data = SkyData.get(server);
        for (Map.Entry<UUID, PlayerData> e : data.players.entrySet()) if (e.getValue().name.equalsIgnoreCase(name)) return new Target(server, e.getKey(), e.getValue());
        ServerPlayer p = server.getPlayerList().getPlayerByName(name);
        return p == null ? null : new Target(server, p.getUUID(), PlayerData.of(p));
    }

    // ---- What can be done ----
    /** Nobody bans or silences themselves, the owner of a single player world, or an operator. */
    private static boolean safe(Target t, ServerPlayer by) {
        return by != null && by.getUUID().equals(t.id) || t.server.isSingleplayerOwner(t.profile()) || t.server.getPlayerList().isOp(t.profile());
    }

    /** Minutes 0 is forever. */
    static String ban(Target t, long minutes, String why) {
        Date until = minutes == 0 ? null : new Date(System.currentTimeMillis() + minutes * 60_000);
        t.server.getPlayerList().getBans().add(new UserBanListEntry(t.profile(), null, "Solo Skyblock", until, why));
        if (t.player() != null) t.player().connection.disconnect(Text.of("§cYou are banned " + length(minutes) + ".\n§7" + why));
        return "Banned " + t.name() + " " + length(minutes) + ".";
    }

    static boolean banned(Target t) {
        return t.server.getPlayerList().getBans().isBanned(t.profile());
    }

    static String unban(Target t) {
        t.server.getPlayerList().getBans().remove(t.profile());
        return t.name() + " can join again.";
    }

    static String mute(Target t, long minutes) {
        t.d.mutedUntil = minutes == 0 ? Long.MAX_VALUE : System.currentTimeMillis() + minutes * 60_000;
        Currency.tell(t.server, t.id, "§cYou can't use the chat " + length(minutes) + ".");
        return "Muted " + t.name() + " " + length(minutes) + ".";
    }

    static String unmute(Target t) {
        t.d.mutedUntil = 0;
        Currency.tell(t.server, t.id, "§aYou can use the chat again.");
        return t.name() + " can use the chat again.";
    }

    /** For the chat: tells them why nothing happens. */
    static boolean mayTalk(ServerPlayer p) {
        if (PlayerData.of(p).mutedUntil <= System.currentTimeMillis()) return true;
        Text.send(p, "§cYou can't use the chat at the moment.");
        return false;
    }

    static String money(Target t, Currency c, double change) {
        double before = c.of(t.d);
        c.pay(t.d, Math.max(-before, c.round(Math.abs(change)) * Math.signum(change)));
        if (change > 0) Currency.tell(t.server, t.id, "You were given " + c.text(change) + "§7.");
        return t.name() + " now has " + c.text(c.of(t.d));
    }

    private static String length(long minutes) {
        return minutes == 0 ? "forever" : minutes % 1440 == 0 ? "for " + minutes / 1440 + (minutes == 1440 ? " day" : " days") : "for " + Text.time(minutes * 60);
    }

    private static long minutes(String s) throws CommandSyntaxException {
        if (s.equals("forever")) return 0;
        if (!s.matches("[1-9]\\d{0,4}[mhd]")) throw TIME.create();
        return Long.parseLong(s.substring(0, s.length() - 1)) * switch (s.charAt(s.length() - 1)) {
            case 'd' -> 1440;
            case 'h' -> 60;
            default -> 1;
        };
    }

    // ---- Commands ----
    private static RequiredArgumentBuilder<CommandSourceStack, String> who() {
        return argument("player", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(
            SkyData.get(c.getSource().getServer()).players.values().stream().map(d -> d.name).filter(n -> !n.isEmpty()), b));
    }

    private static com.mojang.brigadier.Command<CommandSourceStack> run(Task task) {
        return c -> {
            Target t = target(c.getSource().getServer(), StringArgumentType.getString(c, "player"));
            if (t == null) throw UNKNOWN.create();
            String done = task.run(c, t);
            // Other operators see it too.
            c.getSource().sendSuccess(() -> Text.of(done), true);
            return 1;
        };
    }

    private static com.mojang.brigadier.Command<CommandSourceStack> runSafe(Task task) {
        return run((c, t) -> {
            if (safe(t, c.getSource().getPlayer())) throw PROTECTED.create();
            return task.run(c, t);
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> one(String name, Task task) {
        return literal(name).then(who().executes(run(task)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> purse(Currency m) {
        LiteralArgumentBuilder<CommandSourceStack> node = literal(m == Currency.CASH ? "money" : "gems");
        for (String what : List.of("give", "take", "set")) {
            node.then(literal(what).then(who().then(argument("amount", DoubleArgumentType.doubleArg(0, 1e12)).executes(run((c, t) -> {
                double n = DoubleArgumentType.getDouble(c, "amount");
                return money(t, m, what.equals("give") ? n : what.equals("take") ? -n : n - m.of(t.d));
            })))));
        }
        return node;
    }

    private static com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> suggest(Stream<String> all) {
        List<String> list = all.toList();
        return (c, b) -> SharedSuggestionProvider.suggest(list, b);
    }

    /** Has everything that /ssb has as well. */
    static void register(CommandDispatcher<CommandSourceStack> d, CommandNode<CommandSourceStack> ssb) {
        CommandNode<CommandSourceStack> root = d.register(literal("admin").requires(s -> s.hasPermission(LEVEL))
            .executes(c -> {
                Gui.open(c.getSource().getPlayerOrException(), page());
                return 1;
            })
            .then(purse(Currency.CASH)).then(purse(Currency.GEMS))
            .then(literal("level").then(who().then(argument("level", IntegerArgumentType.integer(1, Leveling.MAX_LEVEL)).executes(run((c, t) -> level(t, IntegerArgumentType.getInteger(c, "level")))))))
            .then(literal("ban").requires(s -> s.hasPermission(BAN_LEVEL)).then(who().executes(runSafe((c, t) -> ban(t, 0, "Banned by an operator")))
                .then(argument("time", StringArgumentType.word()).suggests(suggest(Stream.of("1h", "1d", "7d", "30d", "forever")))
                    .executes(runSafe((c, t) -> ban(t, minutes(StringArgumentType.getString(c, "time")), "Banned by an operator")))
                    .then(argument("reason", StringArgumentType.greedyString()).executes(runSafe((c, t) -> ban(t, minutes(StringArgumentType.getString(c, "time")), StringArgumentType.getString(c, "reason"))))))))
            .then(literal("unban").requires(s -> s.hasPermission(BAN_LEVEL)).then(who().executes(run((c, t) -> unban(t)))))
            .then(literal("kick").requires(s -> s.hasPermission(BAN_LEVEL)).then(who().executes(runSafe((c, t) -> kick(t, "Kicked by an operator")))
                .then(argument("reason", StringArgumentType.greedyString()).executes(runSafe((c, t) -> kick(t, StringArgumentType.getString(c, "reason")))))))
            .then(literal("mute").then(who().executes(runSafe((c, t) -> mute(t, 10)))
                .then(argument("time", StringArgumentType.word()).suggests(suggest(Stream.of("10m", "1h", "1d", "forever"))).executes(runSafe((c, t) -> mute(t, minutes(StringArgumentType.getString(c, "time"))))))))
            .then(one("unmute", (c, t) -> unmute(t)))
            .then(one("goto", (c, t) -> go(c.getSource().getPlayerOrException(), t.online())))
            .then(one("bring", (c, t) -> go(t.online(), c.getSource().getPlayerOrException())))
            .then(one("heal", (c, t) -> heal(t.online())))
            .then(one("inventory", (c, t) -> {
                Gui.open(c.getSource().getPlayerOrException(), new InventoryPage(t.online()));
                return "Opened the inventory of " + t.name() + ".";
            }))
            .then(literal("resetprofile").then(who().executes(run((c, t) -> Profiles.change(t, t.d.profile, 0, c.getSource().getTextName())))
                .then(argument("number", IntegerArgumentType.integer(1, Profiles.MAX)).executes(run((c, t) -> Profiles.change(t, IntegerArgumentType.getInteger(c, "number") - 1, 0, c.getSource().getTextName()))))))
            .then(one("backups", (c, t) -> {
                Gui.open(c.getSource().getPlayerOrException(), new Profiles.BackupsPage(t));
                return t.name() + " has " + t.d.backups.size() + " backups.";
            }))
            .then(one("resetgates", (c, t) -> resetGates(t)))
            .then(literal("island")
                .then(one("visit", (c, t) -> visit(c.getSource().getPlayerOrException(), t)))
                .then(literal("lost").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayer();
                    List<Islands.Plot> lost = Islands.lost(c.getSource().getServer(), SkyData.get(c.getSource().getServer()));
                    c.getSource().sendSuccess(() -> Text.of(lost.isEmpty() ? "No island is without an owner." : lost.size() + " islands without an owner. Go there, then use /admin island give <player>."), false);
                    for (Islands.Plot x : lost) {
                        BlockPos at = x.center().above(2);
                        ServerLevel level = IslandWorlds.of(c.getSource().getServer(), x);
                        String where = level.dimension().location().toString();
                        if (p != null) Text.send(p, "Island at §f" + at.getX() + ", " + at.getZ() + "§7 in §f" + where, "execute in " + where + " run tp @s " + at.getX() + " " + at.getY() + " " + at.getZ());
                        else c.getSource().sendSuccess(() -> Text.of("Island at " + at.getX() + ", " + at.getZ() + " in " + where), false);
                    }
                    return lost.size();
                }))
                .then(one("give", (c, t) -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (!Islands.own(t.server)) return "§cEverybody shares one island here.";
                    return Islands.give(t.server, t.id, t.d, p.level(), p.blockPosition());
                }))
                .then(one("lock", (c, t) -> {
                    Islands.Plot x = plot(t);
                    x.open = !x.open;
                    return "The island of " + t.name() + " is " + (x.open ? "open to visitors." : "closed to visitors.");
                }))
                .then(one("removemember", (c, t) -> {
                    if (Islands.owns(t.id, t.d, plot(t))) return "§c" + t.name() + " owns that island.";
                    Islands.remove(t.server, t.id, plot(t));
                    return t.name() + " is off that island and back on their own.";
                }))
                .then(one("makeowner", (c, t) -> {
                    plot(t).owner = t.id;
                    plot(t).profile = t.d.profile;
                    return t.name() + " now owns the island they live on.";
                }))
                .then(literal("upgrade").then(who().then(argument("upgrade", StringArgumentType.word()).suggests(suggest(Arrays.stream(Upgrade.values()).map(u -> u.name().toLowerCase(java.util.Locale.ROOT))))
                    .then(argument("level", IntegerArgumentType.integer(0, 100)).executes(run((c, t) -> {
                        String name = StringArgumentType.getString(c, "upgrade");
                        Upgrade u = Arrays.stream(Upgrade.values()).filter(x -> x.name().equalsIgnoreCase(name)).findFirst().orElse(null);
                        if (u == null) return "§cNo such upgrade.";
                        plot(t).upgrades.put(u.name(), Math.min(u.max, IntegerArgumentType.getInteger(c, "level")));
                        return u.title + " of " + t.name() + "'s island is now level " + plot(t).upgrade(u) + ".";
                    }))))))
                .then(literal("type").then(who().then(argument("type", StringArgumentType.word()).suggests(suggest(Arrays.stream(IslandType.values()).map(IslandType::id))).executes(run((c, t) -> {
                    IslandType type = IslandType.byId(StringArgumentType.getString(c, "type"));
                    return type == null ? "§cNo such island type." : IslandType.unlock(t.online(), type, true) ? "Gave " + t.name() + " the " + type.title + "§r." : "§cThey have it already, or there is no space.";
                }))))))
            .then(literal("prices").then(literal("reset").executes(c -> {
                c.getSource().sendSuccess(() -> Text.of(resetPrices(c.getSource().getServer())), true);
                return 1;
            })))
            .then(literal("lottery").then(literal("draw").executes(c -> {
                if (SkyData.get(c.getSource().getServer()).lottery.isEmpty()) c.getSource().sendFailure(Text.of("Nobody has a ticket"));
                else Social.draw(c.getSource().getServer(), c.getSource().getLevel().random);
                return 1;
            })))
            .then(literal("broadcast").then(argument("text", StringArgumentType.greedyString()).executes(c -> {
                Social.broadcast(c.getSource().getServer(), "§e" + StringArgumentType.getString(c, "text").replace('&', '§'));
                return 1;
            }))));
        for (CommandNode<CommandSourceStack> n : ssb.getChildren()) if (root.getChild(n.getName()) == null) root.addChild(n);
    }

    private static Islands.Plot plot(Target t) {
        SkyData data = SkyData.get(t.server);
        if (t.player() != null) return Islands.of(t.player());
        return t.d.island == null ? data.main() : data.islands.getOrDefault(t.d.island, data.main());
    }

    private static String level(Target t, int level) {
        // The first whole amount of XP with this level.
        long xp = (long) Math.ceil(30.0 * (level - 1) * (level - 1));
        t.d.stats.put("xp", xp);
        if (t.player() != null) Leveling.apply(t.player());
        return t.name() + " is now level " + Leveling.level(t.d) + ".";
    }

    private static String kick(Target t, String why) throws CommandSyntaxException {
        t.online().connection.disconnect(Text.of("§cYou were kicked.\n§7" + why));
        return "Kicked " + t.name() + ".";
    }

    private static String go(ServerPlayer p, ServerPlayer to) {
        p.stopRiding();
        p.teleportTo(to.serverLevel(), to.getX(), to.getY(), to.getZ(), p.getYRot(), p.getXRot());
        return p.getScoreboardName() + " is now with " + to.getScoreboardName() + ".";
    }

    private static String visit(ServerPlayer p, Target t) {
        Island.go(p, plot(t));
        return "Went to the island of " + t.name() + ".";
    }

    private static String heal(ServerPlayer p) {
        p.setHealth(p.getMaxHealth());
        p.getFoodData().eat(20, 1);
        p.clearFire();
        return "Healed " + p.getScoreboardName() + ".";
    }

    private static String resetGates(Target t) {
        t.d.stats.keySet().removeIf(k -> k.startsWith("gate"));
        return "All dungeon gates are open for " + t.name() + ".";
    }

    private static String resetPrices(MinecraftServer server) {
        SkyData data = SkyData.get(server);
        data.market.clear();
        data.marketRise = 0;
        return "All shop prices are back to normal.";
    }

    // ---- Menu ----
    static Gui.Page page() {
        return new Picker.Players("Admin", "Click to manage", true, (g, id) -> {
            if (allowed(g.player)) g.show(new PlayerPage(new Target(g.player.server, id, SkyData.get(g.player.server).players.get(id))));
        }, Social.CommunityPage::new);
    }

    /** Buttons below the list of players. */
    static void extra(Gui g) {
        g.set(46, Text.icon(Items.MAP, "§eReload the settings", "§7Reads config/soloskyblock again"), c -> {
            if (!allowed(g.player)) return;
            List<String> problems = Config.load();
            Text.send(g.player, problems.isEmpty() ? "§aSettings reloaded." : "§cProblems: " + String.join(", ", problems));
        });
        g.set(52, Text.icon(Items.TNT, "§cReset the shop prices", "§7Undoes what sales did to them"), c -> {
            if (allowed(g.player)) Text.send(g.player, resetPrices(g.player.server));
        });
    }

    static class PlayerPage extends Gui.Page {
        private final Target t;
        private int sure = -1;

        PlayerPage(Target t) {
            this.t = t;
        }

        @Override
        public String title() {
            return "§8Admin: " + t.name();
        }

        private void button(Gui g, int slot, boolean works, int level, ItemStack icon, boolean ask, Consumer<Gui> run) {
            if (!works) return;
            if (ask) Text.dress(icon, null, slot == sure ? "§c§lClick again to do it" : "§eClick");
            g.set(slot, icon, c -> {
                if (!g.player.hasPermissions(level)) return;
                if (ask && sure != slot) sure = slot;
                else {
                    sure = -1;
                    run.accept(g);
                }
                if (g.page() == this) g.redraw();
            });
        }

        private void amount(Gui g, Currency c, int sign) {
            String title = (sign > 0 ? "Give " : "Take ") + (c == Currency.CASH ? "cash" : "gems");
            g.show(new Picker.Amount(title, c, sign > 0 ? 1e12 : c.of(t.d), n -> "§7" + (sign > 0 ? "To" : "From") + " §f" + t.name(), (x, n) -> {
                if (allowed(g.player)) say(g, money(t, c, sign * n));
                g.show(new PlayerPage(t));
            }, () -> new PlayerPage(t)));
        }

        private static void say(Gui g, String text) {
            g.player.createCommandSourceStack().sendSuccess(() -> Text.of(text), true);
        }

        @Override
        public void draw(Gui g) {
            ServerPlayer p = g.player, online = t.player();
            boolean here = online != null, other = online != p, soft = !safe(t, p);
            g.set(4, Islands.head(SkyData.get(p.server), t.id, here ? "§aOnline" : "§8Offline", "§7Cash: " + Currency.CASH.text(t.d.balance), "§7Gems: " + Currency.GEMS.text(t.d.gems),
                "§7Level: §f" + Leveling.level(t.d), "§7Rank: " + Ranks.shown(t.d).title(), "§7Profile: §f" + (t.d.profile + 1) + " §8(of " + (t.d.parked.size() + 1) + ")", "§7Island level: §f" + plot(t).level, "§7Time played: §f" + Text.time(t.d.playTicks / 20)));
            button(g, 10, true, LEVEL, Text.icon(Items.LIME_CONCRETE, "§a§lGive cash"), false, x -> amount(g, Currency.CASH, 1));
            button(g, 12, true, LEVEL, Text.icon(Items.RED_CONCRETE, "§c§lTake cash"), false, x -> amount(g, Currency.CASH, -1));
            button(g, 14, true, LEVEL, Text.look(Text.icon(Items.AMETHYST_SHARD, "§d§lGive gems"), "gems"), false, x -> amount(g, Currency.GEMS, 1));
            button(g, 16, true, LEVEL, Text.icon(Items.RED_CONCRETE, "§c§lTake gems"), false, x -> amount(g, Currency.GEMS, -1));
            button(g, 19, here, BAN_LEVEL, Text.look(Text.icon(Items.NAME_TAG, "§6§lRank", "§7Now: " + Ranks.shown(t.d).title()), "ranks"), false, x -> g.show(new RankPage(t)));
            button(g, 21, here, LEVEL, Text.icon(Items.ENDER_CHEST, "§d§lGive a crate"), false, x -> g.show(new CratePage(t)));
            button(g, 23, here, LEVEL, Text.icon(Items.GOLDEN_APPLE, "§a§lHeal"), false, x -> say(g, heal(online)));
            button(g, 25, true, LEVEL, Text.icon(Items.ENDER_EYE, "§5§lOpen all gates", "§7No more waiting for dungeons"), false, x -> say(g, resetGates(t)));
            button(g, 28, here && other, LEVEL, Text.icon(Items.ENDER_PEARL, "§b§lGo to them"), false, x -> {
                p.closeContainer();
                say(g, go(p, online));
            });
            button(g, 30, here && other, LEVEL, Text.icon(Items.FISHING_ROD, "§b§lBring them here"), false, x -> say(g, go(online, p)));
            button(g, 32, true, LEVEL, Text.icon(Items.GRASS_BLOCK, "§2§lGo to their island"), false, x -> {
                p.closeContainer();
                say(g, visit(p, t));
            });
            button(g, 34, here && other, LEVEL, Text.icon(Items.CHEST, "§6§lInventory", "§7See it, and take things out"), false, x -> g.show(new InventoryPage(online)));
            boolean muted = t.d.mutedUntil > System.currentTimeMillis(), banned = banned(t);
            button(g, 45, true, LEVEL, Text.look(Text.icon(Items.ARMOR_STAND, "§b§lProfiles and backups", "§7Reset a profile, or give back", "§7one that was reset", "§7Backups: §f" + t.d.backups.size()), "profiles"), false, x -> g.show(new Profiles.BackupsPage(t)));
            button(g, 37, muted || soft, LEVEL, Text.icon(Items.WHITE_WOOL, muted ? "§a§lLet them talk again" : "§e§lMute for 10 minutes"), false, x -> say(g, muted ? unmute(t) : mute(t, 10)));
            button(g, 39, here && soft, BAN_LEVEL, Text.icon(Items.LEATHER_BOOTS, "§6§lKick"), true, x -> {
                online.connection.disconnect(Text.of("§cYou were kicked."));
                say(g, "Kicked " + t.name() + ".");
            });
            button(g, 41, soft && !banned, BAN_LEVEL, Text.icon(Items.IRON_BARS, "§c§lBan for a day"), true, x -> say(g, ban(t, 1440, "Banned by an operator")));
            button(g, 43, banned || soft, BAN_LEVEL, Text.icon(banned ? Items.LIME_DYE : Items.BARRIER, banned ? "§a§lUnban" : "§4§lBan forever"), true, x -> say(g, banned ? unban(t) : ban(t, 0, "Banned by an operator")));
            g.set(48, Text.icon(Items.OAK_DOOR, "§cBack"), c -> g.show(page()));
            g.set(50, Menus.balance(p));
            g.fill(0, Gui.SIZE - 1);
        }
    }

    private static class RankPage extends Menus.ListPage<Config.Rank> {
        private final Target t;

        RankPage(Target t) {
            this.t = t;
        }

        @Override
        public String title() {
            return "§8Rank for " + t.name();
        }

        @Override
        List<Config.Rank> entries() {
            return Config.ranks;
        }

        @Override
        Gui.Page parent() {
            return new PlayerPage(t);
        }

        @Override
        void drawEntry(Gui g, int slot, Config.Rank r) {
            g.set(slot, Text.look(Text.icon(Text.item(r.icon), r.title(), r.staff ? "§7Only a title. For real powers use /op" : null, "§eClick to give"), Config.RANK_ICONS.contains(r.id) ? "rank_" + r.id : "ranks"), c -> {
                if (t.player() != null && g.player.hasPermissions(BAN_LEVEL)) {
                    Ranks.set(t.player(), r);
                    PlayerPage.say(g, t.name() + " is now " + r.title());
                }
                g.show(new PlayerPage(t));
            });
        }
    }

    private static class CratePage extends Menus.ListPage<Config.Crate> {
        private final Target t;

        CratePage(Target t) {
            this.t = t;
        }

        @Override
        public String title() {
            return "§8Crate for " + t.name();
        }

        @Override
        List<Config.Crate> entries() {
            return Config.crates;
        }

        @Override
        Gui.Page parent() {
            return new PlayerPage(t);
        }

        @Override
        void drawEntry(Gui g, int slot, Config.Crate r) {
            g.set(slot, Text.dress(Special.crate(r), null, "§eClick§7: give one", "§eShift-click§7: give ten"), c -> {
                if (t.player() == null || !allowed(g.player)) return;
                Rewards.giveCrate(t.player(), r.id, c.shift() ? 10 : 1);
                PlayerPage.say(g, "Gave " + t.name() + " " + (c.shift() ? "10x " : "") + r.name);
            });
        }
    }

    /** What somebody carries, armor and offhand last. A click takes it. */
    static class InventoryPage extends Menus.ListPage<Integer> {
        private final ServerPlayer of;

        InventoryPage(ServerPlayer of) {
            this.of = of;
        }

        @Override
        public String title() {
            return "§8Inventory of " + of.getScoreboardName();
        }

        @Override
        public void tick(Gui g) {
            if (g.player.tickCount % 20 == 0) g.redraw();
        }

        @Override
        List<Integer> entries() {
            return IntStream.range(0, of.getInventory().getContainerSize()).boxed().toList();
        }

        @Override
        Gui.Page parent() {
            return page();
        }

        @Override
        void drawEntry(Gui g, int slot, Integer i) {
            ItemStack s = of.getInventory().getItem(i), seen = s.copy();
            if (!s.isEmpty()) g.set(slot, Text.dress(s.copy(), null, "§cClick to take it"), c -> {
                if (allowed(g.player) && !of.hasDisconnected() && ItemStack.matches(seen, of.getInventory().getItem(i))) g.player.getInventory().placeItemBackInInventory(of.getInventory().removeItemNoUpdate(i));
                g.redraw();
            });
        }
    }
}
