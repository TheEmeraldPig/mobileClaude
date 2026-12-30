package com.theemeraldpig.skyblock;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class Commands {
    private Commands() {}

    private static LiteralArgumentBuilder<CommandSourceStack> simple(String name, Consumer<ServerPlayer> run) {
        return literal(name).executes(c -> {
            run.accept(c.getSource().getPlayerOrException());
            return 1;
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> page(String name, Supplier<Gui.Page> page) {
        return simple(name, p -> Gui.open(p, page.get()));
    }

    private static int open(CommandContext<CommandSourceStack> c, Gui.Page page) throws CommandSyntaxException {
        Gui.open(c.getSource().getPlayerOrException(), page);
        return 1;
    }

    private interface Paying {
        void run(ServerPlayer p, CommandContext<CommandSourceStack> c, Currency m, double amount) throws CommandSyntaxException;
    }

    /** An amount of cash, or of gems with that word behind it. */
    private static ArgumentBuilder<CommandSourceStack, ?> amount(Paying run) {
        return argument("amount", DoubleArgumentType.doubleArg(0.01, 1e12)).executes(c -> {
            run.run(c.getSource().getPlayerOrException(), c, Currency.CASH, DoubleArgumentType.getDouble(c, "amount"));
            return 1;
        }).then(literal("gems").executes(c -> {
            run.run(c.getSource().getPlayerOrException(), c, Currency.GEMS, DoubleArgumentType.getDouble(c, "amount"));
            return 1;
        }));
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(page("menu", Menus.MainPage::new));
        d.register(page("crates", Menus.CratesPage::new));
        d.register(page("upgrades", Menus.UpgradesPage::new));
        for (String name : List.of("quests", "challenges")) d.register(page(name, Quests.QuestsPage::new));
        d.register(page("stats", Leveling.StatsPage::new));
        d.register(page("dungeon", Dungeon.GatesPage::new));
        d.register(page("forge", Gear.ForgePage::new));
        d.register(page("robots", Menus.RobotsPage::new));
        d.register(page("shop", Menus.ShopPage::new)
            .then(argument("category", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(Config.shop.stream().map(x -> x.id), b))
                .executes(c -> {
                    String id = StringArgumentType.getString(c, "category");
                    Gui.Page page = Config.shop.stream().filter(x -> x.id.equals(id)).findFirst()
                        .<Gui.Page>map(Menus.CategoryPage::new).orElseGet(Menus.ShopPage::new);
                    Gui.open(c.getSource().getPlayerOrException(), page);
                    return 1;
                })));
        d.register(simple("sellall", p -> Economy.sellInventory(p, null, Integer.MAX_VALUE)));
        d.register(simple("sell", p -> {
            ItemStack held = p.getMainHandItem();
            if (Economy.sellable(held)) Economy.sellInventory(p, held.getItem(), Integer.MAX_VALUE);
            else Text.send(p, "§cThe shop doesn't buy what you are holding.");
        }));
        d.register(simple("daily", Rewards::daily));
        for (String name : List.of("balance", "bal")) {
            d.register(simple(name, p -> Text.send(p, "Balance: §a" + Text.money(PlayerData.of(p).balance))));
        }
        d.register(simple("sidebar", p -> PlayerData.of(p).sidebar ^= true));
        for (String name : List.of("is", "island")) {
            d.register(simple(name, Island::goHome)
                .then(simple("home", Island::goHome))
                .then(simple("level", Menus::islandLevel))
                .then(page("menu", Menus.IslandPage::new))
                .then(simple("sethome", Island::setHome))
                .then(page("team", Islands.TeamPage::new))
                .then(simple("lock", Islands::lock))
                .then(simple("accept", Islands::accept))
                .then(simple("leave", Islands::leave))
                .then(literal("invite").then(argument("player", EntityArgument.player()).executes(c -> {
                    Islands.invite(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player"));
                    return 1;
                })))
                .then(page("visit", Islands.VisitPage::new).then(argument("player", EntityArgument.player()).executes(c -> {
                    Islands.visit(c.getSource().getPlayerOrException(), Islands.of(EntityArgument.getPlayer(c, "player")));
                    return 1;
                }))));
        }
        for (String name : List.of("hub", "spawn", "lobby")) d.register(simple(name, Hub::go));
        d.register(simple("fly", Ranks::toggleFly));
        d.register(simple("store", Ranks::openStore));
        Profiles.register(d);
        for (String name : List.of("rank", "ranks")) {
            d.register(page(name, Ranks.RanksPage::new).then(literal("give").requires(s -> s.hasPermission(3))
                // What a web store runs after somebody has paid.
                .then(argument("player", StringArgumentType.word()).then(argument("rank", StringArgumentType.word())
                    .suggests((c, b) -> SharedSuggestionProvider.suggest(Ranks.forSale().stream().map(r -> r.id), b))
                    .executes(c -> {
                        Admin.Target t = Admin.target(c.getSource().getServer(), StringArgumentType.getString(c, "player"));
                        Config.Rank r = Config.rank(StringArgumentType.getString(c, "rank"));
                        if (t == null || r == null || r.staff) {
                            c.getSource().sendFailure(Text.of(t == null ? "Nobody with that name has played here." : "No such rank for sale."));
                            return 0;
                        }
                        return done(c, Ranks.give(t, r) ? t.name() + " is now " + r.title() : t.name() + " has this rank or a better one.");
                    })))).then(literal("set").requires(s -> s.hasPermission(3))
                .then(argument("player", EntityArgument.player()).then(argument("rank", StringArgumentType.word())
                    .suggests((c, b) -> SharedSuggestionProvider.suggest(Config.ranks.stream().map(r -> r.id), b))
                    .executes(c -> {
                        ServerPlayer p = EntityArgument.getPlayer(c, "player");
                        Config.Rank r = Config.rank(StringArgumentType.getString(c, "rank"));
                        if (r == null) return done(c, "§cNo such rank. See ranks.json.");
                        Ranks.set(p, r);
                        return done(c, p.getScoreboardName() + " is now " + r.title());
                    })))));
        }
        // /npc add "&aName" shop: whoever clicks the NPC runs /shop.
        d.register(literal("npc").requires(s -> s.hasPermission(2))
            .then(literal("add").then(argument("name", StringArgumentType.string()).then(argument("command", StringArgumentType.greedyString()).executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                String command = StringArgumentType.getString(c, "command");
                Hub.npc(p.serverLevel(), p.position(), p.getYRot(), StringArgumentType.getString(c, "name").replace('&', '§'),
                    command.startsWith("/") ? command.substring(1) : command,
                    BuiltInRegistries.VILLAGER_PROFESSION.getRandom(p.getRandom()).orElseThrow().value(), BuiltInRegistries.VILLAGER_TYPE.getRandom(p.getRandom()).orElseThrow().value());
                return done(c, "NPC placed where you stand. §e/npc remove§r takes away the nearest one.");
            }))))
            .then(literal("remove").executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                var near = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, p.getBoundingBox().inflate(5), Hub::isNpc);
                near.sort(java.util.Comparator.comparingDouble(p::distanceToSqr));
                if (near.isEmpty()) return done(c, "§cNo NPC within 5 blocks.");
                near.get(0).discard();
                return done(c, "Removed " + near.get(0).getScoreboardName() + ".");
            })));
        d.register(literal("pay").executes(c -> open(c, new Social.CommunityPage())).then(argument("player", EntityArgument.player())
            .then(amount((p, c, m, n) -> Currency.send(p, EntityArgument.getPlayer(c, "player"), m, n)))));
        d.register(page("community", Social.CommunityPage::new));
        for (String name : List.of("guide", "islandtypes")) d.register(simple(name, Projection::open));
        d.register(page("baltop", Social.TopPage::new));
        d.register(literal("gems").executes(c -> open(c, Social.gems(c.getSource().getPlayerOrException())))
            .then(literal("buy").then(argument("gems", IntegerArgumentType.integer(1)).executes(c -> {
                Currency.buyGems(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "gems"));
                return 1;
            }))));
        for (String name : List.of("playershop", "ah", "gemshop")) {
            Currency m = name.equals("gemshop") ? Currency.GEMS : Currency.CASH;
            d.register(page(name, () -> new PlayerShop.ShopPage(m)).then(literal("sell").then(argument("price", DoubleArgumentType.doubleArg(0.01, 1e12)).executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                PlayerShop.sell(p, p.getInventory().selected, m, DoubleArgumentType.getDouble(c, "price"));
                return 1;
            }))));
        }
        d.register(literal("trade").executes(c -> open(c, Social.trade())).then(simple("accept", Trade::accept)).then(argument("player", EntityArgument.player()).executes(c -> {
            Trade.ask(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player"));
            return 1;
        })));
        for (String name : List.of("cf", "coinflip")) {
            d.register(page(name, Social.FlipPage::new).then(amount((p, c, m, n) -> Social.offer(p, m, n)))
                .then(literal("house").then(argument("amount", DoubleArgumentType.doubleArg(0.01, 1e12)).executes(c -> {
                    Social.house(c.getSource().getPlayerOrException(), DoubleArgumentType.getDouble(c, "amount"));
                    return 1;
                }))));
        }
        d.register(page("lottery", Social.CommunityPage::new).then(literal("buy").then(argument("tickets", IntegerArgumentType.integer(1, Social.MAX_TICKETS)).executes(c -> {
            Social.ticket(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "tickets"));
            return 1;
        }))));

        // Needs cheats (operator level 2).
        var ssb = d.register(literal("ssb").requires(s -> s.hasPermission(2))
            .then(literal("reload").executes(c -> {
                List<String> problems = Config.load();
                c.getSource().sendSuccess(() -> Text.of(problems.isEmpty() ? "§aConfig reloaded." : "§eReloaded with problems:\n§7" + String.join("\n", problems)), true);
                return 1;
            }))
            .then(literal("den").executes(c -> {
                // For looking at dungeons without walking.
                Dungeon run = Dungeon.of(c.getSource().getPlayerOrException());
                if (run != null) run.dens.stream().filter(x -> !x.cleared).findFirst().ifPresent(run::visit);
                return run == null ? 0 : 1;
            }))
            .then(literal("money").then(argument("player", EntityArgument.player())
                .then(argument("amount", DoubleArgumentType.doubleArg(0)).executes(c -> {
                    PlayerData.of(EntityArgument.getPlayer(c, "player")).balance = DoubleArgumentType.getDouble(c, "amount");
                    return done(c, "Balance set.");
                }))))
            .then(literal("xp").then(argument("player", EntityArgument.player())
                .then(argument("amount", IntegerArgumentType.integer(1)).executes(c -> {
                    Leveling.xp(EntityArgument.getPlayer(c, "player"), IntegerArgumentType.getInteger(c, "amount"));
                    return done(c, "Done.");
                }))))
            .then(literal("crate").then(argument("player", EntityArgument.player())
                .then(argument("crate", StringArgumentType.word())
                    .suggests((c, b) -> SharedSuggestionProvider.suggest(Config.crates.stream().map(x -> x.id), b))
                    .then(argument("count", IntegerArgumentType.integer(1, 1000)).executes(c -> {
                        Rewards.giveCrate(EntityArgument.getPlayer(c, "player"), StringArgumentType.getString(c, "crate"), IntegerArgumentType.getInteger(c, "count"));
                        return done(c, "Done.");
                    })))))
            .then(literal("item").then(argument("player", EntityArgument.player())
                .then(argument("id", StringArgumentType.string())
                    .suggests((c, b) -> SharedSuggestionProvider.suggest(Config.shop.stream().flatMap(x -> x.items.stream())
                        .filter(i -> i.special != null).map(i -> '"' + i.special + '"'), b))
                    .then(argument("count", IntegerArgumentType.integer(1, 64)).executes(c -> {
                        String id = StringArgumentType.getString(c, "id");
                        if (!Special.exists(id)) return done(c, "§cNo such item.");
                        ServerPlayer p = EntityArgument.getPlayer(c, "player");
                        Economy.give(p, Special.byId(id, p.registryAccess()), IntegerArgumentType.getInteger(c, "count"));
                        return done(c, "Done.");
                    })))))
            .then(literal("spawner").then(argument("player", EntityArgument.player())
                .then(argument("mob", ResourceLocationArgument.id())
                    .suggests((c, b) -> SharedSuggestionProvider.suggestResource(BuiltInRegistries.ENTITY_TYPE.keySet(), b))
                    .then(argument("count", IntegerArgumentType.integer(1, 1000)).executes(c -> {
                        String mob = ResourceLocationArgument.getId(c, "mob").toString();
                        if (Text.entity(mob) == null) return done(c, "§cNo such mob.");
                        Economy.give(EntityArgument.getPlayer(c, "player"), Special.spawner(mob, 1), IntegerArgumentType.getInteger(c, "count"));
                        return done(c, "Done.");
                    }))))));
        Admin.register(d, ssb);
    }

    private static int done(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendSuccess(() -> Text.of(text), true);
        return 1;
    }
}
