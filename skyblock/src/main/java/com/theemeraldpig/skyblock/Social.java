package com.theemeraldpig.skyblock;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Things to do with the money of others: coin flips, the lottery and the list of the richest. */
public final class Social {
    /** Open coin flips. The money is only taken when somebody plays. */
    static final Map<UUID, Flip> FLIPS = new LinkedHashMap<>();
    static final int MAX_TICKETS = 100;

    record Flip(ServerPlayer from, Currency currency, double amount) {}

    private Social() {}

    static void broadcast(MinecraftServer server, String text) {
        server.getPlayerList().broadcastSystemMessage(Text.of("§b§lSkyblock §8» §7" + text), false);
    }

    // ---- Coin flips ----
    static void offer(ServerPlayer p, Currency c, double amount) {
        amount = c.round(amount);
        if (!(amount > 0) || c.of(PlayerData.of(p)) + 1e-6 < amount) {
            Text.send(p, "§cYou don't have that much.");
            return;
        }
        FLIPS.put(p.getUUID(), new Flip(p, c, amount));
        for (ServerPlayer o : p.server.getPlayerList().getPlayers()) {
            Text.send(o, "§f" + p.getScoreboardName() + "§7 flips a coin for " + c.text(amount) + "§7. Who plays?", "cf");
        }
    }

    static void play(ServerPlayer p, Flip f) {
        UUID id = f.from.getUUID();
        if (p == f.from || FLIPS.get(id) != f) return;
        if (f.from.hasDisconnected() || f.currency.of(PlayerData.of(f.from)) + 1e-6 < f.amount) {
            FLIPS.remove(id);
            Text.send(p, "§c" + f.from.getScoreboardName() + " can't pay any more.");
            return;
        }
        if (!f.currency.charge(p, f.amount)) return;
        FLIPS.remove(id);
        f.currency.pay(PlayerData.of(f.from), -f.amount);
        ServerPlayer winner = p.getRandom().nextBoolean() ? p : f.from, loser = winner == p ? f.from : p;
        f.currency.pay(PlayerData.of(winner), 2 * f.amount);
        broadcast(p.server, "§f" + winner.getScoreboardName() + "§7 won " + f.currency.text(f.amount) + "§7 from §f" + loser.getScoreboardName() + "§7 in a coin flip!");
        Sounds.levelUp(winner);
        Sounds.no(loser);
    }

    static void house(ServerPlayer p, double amount) {
        amount = Currency.CASH.round(amount);
        if (!(amount > 0) || !Economy.charge(p, amount)) return;
        // Never a better chance than a fair coin, or it would print money.
        boolean won = p.getRandom().nextDouble() * 100 < Math.min(50, Config.general.houseWinChance);
        if (won) PlayerData.of(p).pay(2 * amount);
        Text.send(p, won ? "§aYou won " + Text.money(amount) + "!" : "§cThe house won " + Text.money(amount) + ".");
        if (won) Sounds.levelUp(p);
        else Sounds.no(p);
    }

    // ---- Lottery ----
    static void ticket(ServerPlayer p, int n) {
        SkyData data = SkyData.get(p.server);
        int have = data.lottery.getOrDefault(p.getUUID(), 0);
        n = Math.min(n, MAX_TICKETS - have);
        if (n <= 0) Text.send(p, "§cYou have all " + MAX_TICKETS + " tickets one player can have.");
        else if (Economy.charge(p, n * Config.general.lotteryTicket)) {
            data.lottery.put(p.getUUID(), have + n);
            data.lotteryPot += n * Config.general.lotteryTicket;
            Text.send(p, "Bought " + n + (n == 1 ? " ticket." : " tickets.") + " In the pot: §a" + Text.money(data.lotteryPot));
            Sounds.coin(p);
        }
    }

    static void tick(MinecraftServer server) {
        SkyData data = SkyData.get(server);
        // It waits for a second player.
        if (data.lottery.size() < 2) data.lotteryTicks = Math.max(1, Config.general.lotteryMinutes) * 1200L;
        else if (--data.lotteryTicks <= 0) draw(server, server.overworld().random);
    }

    static UUID draw(MinecraftServer server, RandomSource random) {
        SkyData data = SkyData.get(server);
        int n = random.nextInt(data.lottery.values().stream().mapToInt(i -> i).sum());
        for (Map.Entry<UUID, Integer> e : data.lottery.entrySet()) {
            if ((n -= e.getValue()) >= 0) continue;
            UUID id = e.getKey();
            double pot = data.lotteryPot;
            data.lottery.clear();
            data.lotteryPot = 0;
            if (data.players.get(id) != null) data.players.get(id).pay(pot);
            broadcast(server, "§f" + Islands.name(data, id) + "§7 won the lottery: §a" + Text.money(pot) + "§7!");
            if (server.getPlayerList().getPlayer(id) == null) Currency.tell(server, id, "§aYou won the lottery while you were away: " + Text.money(pot) + "!");
            return id;
        }
        return null;
    }

    // ---- Screens ----
    static Gui.Page gems(ServerPlayer p) {
        double price = Config.general.gemPrice;
        return new Picker.Amount("Buy gems", Currency.GEMS, price <= 0 ? 0 : PlayerData.of(p).balance / price, n -> "§7Price: §a" + Text.money(n * price) + " §8(" + Text.money(price) + " each)", (g, n) -> {
            Currency.buyGems(p, n);
            g.show(gems(p));
        }, CommunityPage::new);
    }

    private static Gui.Page pay() {
        return new Picker.Players("Pay a player", "Click to pay them", false, (g, id) -> g.show(new Choice("Pay with", c -> new Picker.Amount("Pay " + Islands.name(SkyData.get(g.player.server), id), c, c.of(PlayerData.of(g.player)),
            n -> "§7To §f" + Islands.name(SkyData.get(g.player.server), id), (x, n) -> {
                ServerPlayer to = g.player.server.getPlayerList().getPlayer(id);
                if (to != null) Currency.send(g.player, to, c, n);
                g.show(new CommunityPage());
            }, CommunityPage::new))), CommunityPage::new);
    }

    static Gui.Page trade() {
        return new Picker.Players("Trade", "Click to ask them", false, (g, id) -> {
            ServerPlayer to = g.player.server.getPlayerList().getPlayer(id);
            g.player.closeContainer();
            if (to != null) Trade.ask(g.player, to);
        }, CommunityPage::new);
    }

    /** Cash or gems. */
    static class Choice extends Gui.Page {
        private final String title;
        private final java.util.function.Function<Currency, Gui.Page> next;

        Choice(String title, java.util.function.Function<Currency, Gui.Page> next) {
            this.title = title;
            this.next = next;
        }

        @Override
        public String title() {
            return "§8" + title;
        }

        @Override
        public void draw(Gui g) {
            PlayerData d = PlayerData.of(g.player);
            g.set(20, Text.icon(Items.SUNFLOWER, "§a§lCash", "§7You have " + Currency.CASH.text(d.balance)), c -> g.show(next.apply(Currency.CASH)));
            g.set(24, Text.look(Text.icon(Items.AMETHYST_SHARD, "§d§lGems", "§7You have " + Currency.GEMS.text(d.gems)), "gems"), c -> g.show(next.apply(Currency.GEMS)));
            g.set(48, Text.icon(Items.OAK_DOOR, "§cBack"), c -> g.show(new CommunityPage()));
            g.set(50, Menus.balance(g.player));
            g.fill(0, Gui.SIZE - 1);
        }
    }

    public static class CommunityPage extends Gui.Page {
        @Override
        public String title() {
            return "§8Players and Money";
        }

        @Override
        String tab() {
            return "home";
        }

        @Override
        public void draw(Gui g) {
            ServerPlayer p = g.player;
            SkyData data = SkyData.get(p.server);
            g.set(10, Text.look(Text.icon(Items.EMERALD, "§a§lPlayer Shop", "§7Buy from other players", "§7and sell to them for cash"), "pshop"), c -> g.show(new PlayerShop.ShopPage(Currency.CASH)));
            g.set(12, Text.look(Text.icon(Items.AMETHYST_CLUSTER, "§d§lGem Shop", "§7The same, but for gems"), "gshop"), c -> g.show(new PlayerShop.ShopPage(Currency.GEMS)));
            g.set(14, Text.look(Text.icon(Items.AMETHYST_SHARD, "§d§lBuy gems", "§7You have " + Currency.GEMS.text(PlayerData.of(p).gems), "§7One costs §a" + Text.money(Config.general.gemPrice)), "gems"), c -> g.show(gems(p)));
            g.set(16, Text.look(Text.icon(Items.FILLED_MAP, "§2§lIsland Types", "§7More islands for your land,", "§7each with its own biome"), "types"), c -> Projection.open(g.player));
            g.set(28, Text.icon(Items.SUNFLOWER, "§e§lPay", "§7Give somebody cash or gems"), c -> g.show(pay()));
            g.set(30, Text.look(Text.icon(Items.CHEST, "§6§lTrade", "§7Swap items, cash and gems", "§7with somebody, safely"), "trade"), c -> g.show(trade()));
            g.set(32, Text.look(Text.icon(Items.GOLD_NUGGET, "§6§lCoin Flip", "§7Double or nothing", "§7Open games: §f" + FLIPS.size()), "coinflip"), c -> g.show(new FlipPage()));
            int mine = data.lottery.getOrDefault(p.getUUID(), 0);
            g.set(34, Text.look(Text.icon(Items.PAPER, "§b§lLottery", "§7In the pot: §a" + Text.money(data.lotteryPot), "§7Your tickets: §f" + mine + "/" + MAX_TICKETS,
                data.lottery.size() < 2 ? "§7Starts once two players are in" : "§7Draw in §f" + Text.time(data.lotteryTicks / 20), "§eClick§7: buy one for §a" + Text.money(Config.general.lotteryTicket), "§eShift-click§7: buy ten"), "lottery"), c -> {
                ticket(p, c.shift() ? 10 : 1);
                g.redraw();
            });
            g.set(39, Text.look(Text.icon(Items.GOLD_BLOCK, "§6§lRichest players"), "tree_wealth"), c -> g.show(new TopPage()));
            if (Admin.allowed(p)) g.set(41, Text.look(Text.icon(Items.COMMAND_BLOCK, "§c§lAdmin", "§7Only operators see this"), "admin"), c -> g.show(Admin.page()));
            g.set(48, Text.icon(Items.OAK_DOOR, "§cBack"), c -> g.show(new Menus.MainPage()));
            g.set(50, Menus.balance(p));
            g.fill(0, Gui.SIZE - 1);
        }
    }

    static class FlipPage extends Menus.ListPage<Flip> {
        private List<Flip> shown = List.of();

        @Override
        public String title() {
            return "§8Coin Flip";
        }

        @Override
        String tab() {
            return "home";
        }

        @Override
        public void draw(Gui g) {
            shown = List.copyOf(FLIPS.values());
            if (shown.isEmpty()) g.set(22, Text.icon(Items.BARRIER, "§7Nobody is waiting for a game"));
            super.draw(g);
        }

        @Override
        public void tick(Gui g) {
            if (g.player.tickCount % 20 == 0 && !shown.equals(List.copyOf(FLIPS.values()))) g.redraw();
        }

        @Override
        List<Flip> entries() {
            return shown;
        }

        @Override
        Gui.Page parent() {
            return new CommunityPage();
        }

        @Override
        void drawEntry(Gui g, int slot, Flip f) {
            boolean mine = f.from == g.player;
            g.set(slot, Islands.head(SkyData.get(g.player.server), f.from.getUUID(), "§7For " + f.currency.text(f.amount), mine ? "§cClick to call it off" : "§eClick to play"), c -> {
                if (mine) FLIPS.remove(g.player.getUUID());
                else play(g.player, f);
                g.redraw();
            });
        }

        @Override
        void drawExtra(Gui g) {
            g.set(46, Text.icon(Items.LIME_CONCRETE, "§a§lOffer a flip", "§7The winner gets both stakes"), c -> g.show(new Choice("Play for", m -> new Picker.Amount("Your stake", m, m.of(PlayerData.of(g.player)), n -> "§7Double or nothing", (x, n) -> {
                offer(g.player, m, n);
                g.show(new FlipPage());
            }, FlipPage::new))));
            g.set(52, Text.look(Text.icon(Items.GOLD_NUGGET, "§6§lAgainst the house", "§7Chance to win: §f" + Text.number(Math.min(50, Config.general.houseWinChance)) + "%"), "coinflip"), c ->
                g.show(houseStake(g)));
        }

        private static Gui.Page houseStake(Gui g) {
            return new Picker.Amount("Your stake", Currency.CASH, PlayerData.of(g.player).balance, n -> "§7Double or nothing", (x, n) -> {
                house(g.player, n);
                g.show(new FlipPage());
            }, FlipPage::new);
        }
    }

    static class TopPage extends Menus.ListPage<UUID> {
        private List<UUID> ids = List.of();

        @Override
        public String title() {
            return "§8Richest Players";
        }

        @Override
        String tab() {
            return "home";
        }

        @Override
        public void draw(Gui g) {
            SkyData data = SkyData.get(g.player.server);
            ids = data.players.entrySet().stream().filter(e -> !e.getValue().name.isEmpty())
                .sorted(Comparator.comparingDouble(e -> -e.getValue().balance)).map(Map.Entry::getKey).toList();
            super.draw(g);
        }

        @Override
        List<UUID> entries() {
            return ids;
        }

        @Override
        Gui.Page parent() {
            return new CommunityPage();
        }

        @Override
        void drawEntry(Gui g, int slot, UUID id) {
            SkyData data = SkyData.get(g.player.server);
            PlayerData d = data.players.get(id);
            ItemStack head = Islands.head(data, id, "§7Place: §e#" + (ids.indexOf(id) + 1), Currency.CASH.text(d.balance), Currency.GEMS.text(d.gems));
            g.set(slot, head);
        }
    }
}
