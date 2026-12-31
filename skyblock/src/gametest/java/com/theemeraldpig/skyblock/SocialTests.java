package com.theemeraldpig.skyblock;

import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** Gems, island types, player shops, trading, coin flips and what operators can do. */
public class SocialTests implements FabricGameTest {
    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        PlayerData d = PlayerData.of(p);
        d.balance = 0;
        d.gems = 0;
        return p;
    }

    private static int count(ServerPlayer p, net.minecraft.world.item.Item i) {
        return p.getInventory().countItem(i);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void gemsAndPaying(GameTestHelper h) {
        ServerPlayer a = player(h), b = player(h);
        PlayerData x = PlayerData.of(a), y = PlayerData.of(b);
        x.balance = 5000;
        // Only for real money.
        a.server.getCommands().performPrefixedCommand(a.createCommandSourceStack(), "gems");
        a.server.getCommands().performPrefixedCommand(a.createCommandSourceStack(), "gems buy 3");
        h.assertTrue(x.gems == 0 && x.balance == 5000, "bought gems with cash");
        x.gems = 2;
        Currency.send(a, b, Currency.GEMS, 1.9);
        Currency.send(a, b, Currency.CASH, -5);
        Currency.send(a, b, Currency.CASH, Double.NaN);
        Currency.send(a, a, Currency.CASH, 5);
        Currency.send(a, b, Currency.CASH, 1e9);
        h.assertTrue(x.gems == 1 && y.gems == 1 && y.balance == 0 && x.balance == 5000, "paying is wrong");
        PlayerData copy = PlayerData.load(x.save());
        h.assertTrue(copy.gems == 1, "gems not saved");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void islandTypesAreShownAndBuilt(GameTestHelper h) {
        ServerPlayer p = player(h);
        PlayerData d = PlayerData.of(p);
        SkyData data = SkyData.get(p.server);
        Islands.testing = true;
        try {
            Islands.Plot x = Islands.of(p);
            x.types.clear();
            for (IslandType t : IslandType.values()) {
                Nature one = IslandType.plan(t), two = IslandType.plan(t);
                h.assertTrue(one.blocks.equals(two.blocks) && one.blocks.size() > 700, t + " is not always the same");
                h.assertTrue(one.blocks.keySet().stream().allMatch(b -> Math.abs(b.getX()) < 16 && Math.abs(b.getZ()) < 16), t + " is too wide");
                h.assertTrue(one.top(0, 0) == 0 && !one.blocks.containsKey(new BlockPos(0, 1, 0)) && !one.blocks.containsKey(new BlockPos(0, 2, 0)), t + ": no room to stand");
                h.assertTrue(!one.blocks.containsKey(new BlockPos(-4, one.top(-4, 0) + 1, 0)), t + ": something is in place of the chest");
            }
            var before = p.serverLevel();
            Vec3 stood = p.position();
            Projection.open(p);
            h.assertTrue(Hub.inside(p) && p.getX() < -10_000, "not in an empty place");
            Projection.close(p.getUUID());
            h.assertTrue(p.serverLevel() == before && p.position().distanceTo(stood) < 0.01, "not brought back");
            Projection.open(p);
            Projection view = Projection.of(p);
            h.assertTrue(view != null && view.size() > 200 && view.size() < 2500, "nothing to see");
            h.assertTrue(Hub.guarded(p), "clicks do something else meanwhile");
            view.select(1 + IslandType.CHERRY.ordinal());
            view.choose();
            view.choose();
            h.assertTrue(x.types.isEmpty(), "a type without gems");
            d.gems = (long) IslandType.CHERRY.price() + 3;
            view.choose();
            h.assertTrue(x.types.isEmpty(), "bought with one click");
            view.choose();
            BlockPos at = x.types.get("cherry");
            h.assertTrue(at != null && d.gems == 3, "not bought");
            var level = IslandWorlds.of(p.server, x);
            h.assertTrue(Projection.of(p) == null && p.blockPosition().equals(at.above()) && p.level() == level, "not there");
            h.assertTrue(level.getBlockState(at).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) && level.getBiome(at).is(net.minecraft.world.level.biome.Biomes.CHERRY_GROVE), "not built");
            h.assertTrue(BlockPos.betweenClosedStream(at.offset(-4, 0, 0), at.offset(-4, 6, 0)).anyMatch(b -> level.getBlockEntity(b) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity c && !c.isEmpty()), "no chest");
            h.assertTrue(!IslandType.unlock(p, IslandType.CHERRY, true), "built twice");
            SkyData copy = SkyData.load(data.save(new net.minecraft.nbt.CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
            h.assertTrue(at.equals(copy.islands.get(x.id).types.get("cherry")), "not saved");
        } finally {
            Islands.testing = false;
        }
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void playerShops(GameTestHelper h) {
        ServerPlayer a = player(h), b = player(h);
        SkyData data = SkyData.get(a.server);
        data.offers.clear();
        a.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 5));
        a.getInventory().setItem(1, new ItemStack(Items.EMERALD, 7));
        h.assertTrue(!PlayerShop.sell(a, 0, Currency.GEMS, 0.5) && !PlayerShop.sell(a, 5, Currency.CASH, 5), "nonsense was offered");
        h.assertTrue(PlayerShop.sell(a, 0, Currency.CASH, 100) && PlayerShop.sell(a, 1, Currency.GEMS, 4) && count(a, Items.DIAMOND) == 0, "not offered");
        SkyData copy = SkyData.load(data.save(new net.minecraft.nbt.CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(copy.offers.size() == 2 && copy.offers.get(1).item().getCount() == 5 && copy.offers.get(0).currency() == Currency.GEMS, "offers not saved");
        PlayerShop.Offer gems = data.offers.get(0), cash = data.offers.get(1);
        PlayerShop.take(b, cash);
        h.assertTrue(count(b, Items.DIAMOND) == 0, "bought without money");
        PlayerData.of(b).balance = 150;
        PlayerShop.take(b, cash);
        PlayerShop.take(b, cash);
        h.assertTrue(count(b, Items.DIAMOND) == 5 && PlayerData.of(b).balance == 50 && PlayerData.of(a).balance == 100, "sale is wrong");
        PlayerShop.take(a, gems);
        h.assertTrue(count(a, Items.EMERALD) == 7 && data.offers.isEmpty() && PlayerData.of(a).gems == 0, "could not take it back");
        // The seller is away.
        UUID away = UUID.randomUUID();
        data.players.put(away, new PlayerData());
        PlayerShop.Offer o = new PlayerShop.Offer(away, new ItemStack(Items.APPLE), Currency.CASH, 20, 0);
        data.offers.add(o);
        PlayerShop.take(b, o);
        h.assertTrue(data.players.get(away).balance == 20 && data.players.get(away).mail.size() == 1, "the seller got nothing");
        data.players.remove(away);
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void tradesAreSafe(GameTestHelper h) {
        ServerPlayer a = player(h), b = player(h);
        PlayerData.of(a).balance = 50;
        a.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 5));
        b.getInventory().setItem(3, new ItemStack(Items.APPLE, 9));
        Trade.ask(a, b);
        Trade.accept(b);
        h.assertTrue(a.containerMenu instanceof Gui g && g.page() instanceof Trade.TradePage && b.containerMenu instanceof Gui, "no trade opened");
        // Something offered is gone by the time they agree.
        Trade t = new Trade(a, b);
        t.a.items.put(3, a.getInventory().getItem(3).copy());
        t.b.items.put(3, b.getInventory().getItem(3).copy());
        t.a.money.put(Currency.CASH, 50.0);
        t.changedAt = -100;
        t.ready(t.a);
        t.changed();
        h.assertTrue(!t.a.ready, "a change keeps the agreement");
        t.ready(t.b);
        h.assertTrue(!t.b.ready, "agreed too fast");
        t.changedAt = -100;
        a.getInventory().getItem(3).shrink(1);
        t.ready(t.a);
        t.ready(t.b);
        h.assertTrue(t.over && count(a, Items.DIAMOND) == 4 && count(b, Items.APPLE) == 9 && PlayerData.of(a).balance == 50, "a changed offer went through");
        t = new Trade(a, b);
        t.a.items.put(3, a.getInventory().getItem(3).copy());
        t.b.items.put(3, b.getInventory().getItem(3).copy());
        t.a.money.put(Currency.CASH, 30.0);
        t.changedAt = -100;
        t.ready(t.a);
        t.ready(t.b);
        h.assertTrue(count(a, Items.DIAMOND) == 0 && count(a, Items.APPLE) == 9 && count(b, Items.DIAMOND) == 4 && count(b, Items.APPLE) == 0, "wrong items");
        h.assertTrue(PlayerData.of(a).balance == 20 && PlayerData.of(b).balance == 30, "wrong money");
        t.finish();
        h.assertTrue(PlayerData.of(b).balance == 30, "traded twice");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void coinFlipsAndLottery(GameTestHelper h) {
        ServerPlayer a = player(h), b = player(h);
        PlayerData x = PlayerData.of(a), y = PlayerData.of(b);
        x.balance = y.balance = 100;
        Social.offer(a, Currency.CASH, 500);
        h.assertTrue(!Social.FLIPS.containsKey(a.getUUID()), "offered more than they have");
        Social.offer(a, Currency.CASH, 60);
        Social.Flip f = Social.FLIPS.get(a.getUUID());
        Social.play(a, f);
        h.assertTrue(x.balance == 100, "played against themselves");
        Social.play(b, f);
        Social.play(b, f);
        h.assertTrue(x.balance + y.balance == 200 && Math.abs(x.balance - y.balance) == 120, x.balance + " and " + y.balance);
        x.balance = y.balance = 0;
        Social.offer(a, Currency.CASH, 10);
        h.assertTrue(Social.FLIPS.isEmpty(), "flips without money");
        x.balance = y.balance = 1e6;
        SkyData data = SkyData.get(a.server);
        data.lottery.clear();
        data.lotteryPot = 0;
        Social.ticket(a, 500);
        Social.ticket(b, 1);
        double pot = data.lotteryPot;
        h.assertTrue(data.lottery.get(a.getUUID()) == Social.MAX_TICKETS && pot == 101 * Config.general.lotteryTicket, "wrong tickets");
        UUID won = Social.draw(a.server, a.getRandom());
        h.assertTrue(won != null && data.lottery.isEmpty() && data.lotteryPot == 0 && Math.abs(x.balance + y.balance - 2e6) < 0.01, "the lottery lost money");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void onlyOperatorsControlThings(GameTestHelper h) {
        ServerPlayer a = player(h), b = player(h);
        PlayerData y = PlayerData.of(b);
        y.name = "Tester_B";
        var commands = a.server.getCommands();
        var plain = a.createCommandSourceStack().withPermission(0);
        commands.performPrefixedCommand(plain, "admin money give Tester_B 100");
        commands.performPrefixedCommand(plain, "admin ban Tester_B");
        h.assertTrue(y.balance == 0, "everybody can give money");
        h.assertTrue(commands.getDispatcher().getRoot().getChild("admin").canUse(plain) == false, "everybody sees /admin");
        var op = a.server.createCommandSourceStack().withSuppressedOutput();
        for (String c : new String[] {"money give Tester_B 100", "money take Tester_B 30", "gems set Tester_B 12", "mute Tester_B 5m", "level Tester_B 10"}) commands.performPrefixedCommand(op, "admin " + c);
        h.assertTrue(y.balance == 70 && y.gems == 12 && Leveling.level(y) == 10, y.balance + " " + y.gems + " " + Leveling.level(y));
        // Everybody shares this island in the tests, so it is put back at once.
        commands.performPrefixedCommand(op, "admin island upgrade Tester_B reaper 1");
        int level = Islands.of(b).upgrade(Upgrade.REAPER);
        Islands.of(b).upgrades.remove(Upgrade.REAPER.name());
        h.assertTrue(level == 1, "no upgrade");
        h.assertTrue(!Admin.mayTalk(b), "muted players can talk");
        commands.performPrefixedCommand(op, "admin unmute Tester_B");
        h.assertTrue(Admin.mayTalk(b), "still muted");
        commands.performPrefixedCommand(op, "admin money take Tester_B 1000");
        h.assertTrue(y.balance == 0, "money below zero");
        for (String c : new String[] {"crate", "item", "spawner", "reload"}) h.assertTrue(commands.getDispatcher().getRoot().getChild("admin").getChild(c) != null, "no /admin " + c);
        Admin.Target t = Admin.target(a.server, "tester_b");
        Admin.Target offline = new Admin.Target(a.server, UUID.randomUUID(), new PlayerData());
        offline.d().name = "Gone_Player";
        Admin.ban(offline, 60, "test");
        h.assertTrue(Admin.banned(offline), "not banned");
        Admin.unban(offline);
        h.assertTrue(!Admin.banned(offline) && t != null, "still banned");
        h.succeed();
    }
}
