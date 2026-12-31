package com.theemeraldpig.skyblock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

/** Several profiles for one player, starting over, and paid ranks. */
public class ProfileTests implements FabricGameTest {
    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    // In one go, like IslandTests.everybodyHasTheirOwnIsland.
    @GameTest(template = EMPTY_STRUCTURE)
    public void profilesAreSeparate(GameTestHelper h) {
        ServerPlayer p = player(h), friend = player(h);
        SkyData data = SkyData.get(p.server);
        var mainOwner = data.main().owner;
        data.main().owner = UUID.randomUUID();
        Islands.testing = true;
        try {
            PlayerData d = PlayerData.of(p);
            d.joined = true;
            Islands.Plot first = Islands.of(p);
            Island.goHome(p);
            d.balance = 1234;
            d.gems = 7;
            d.stats.put("xp", 100_000L);
            d.claimed.add("cobble1");
            Leveling.spend(p, Leveling.Stat.VITALITY, 5);
            p.getInventory().add(new ItemStack(Items.DIAMOND, 5));
            p.getInventory().armor.set(3, new ItemStack(Items.IRON_HELMET));
            p.getInventory().offhand.set(0, new ItemStack(Items.SHIELD));
            p.getEnderChestInventory().setItem(4, new ItemStack(Items.EMERALD, 9));
            p.setExperienceLevels(12);
            p.addEffect(new MobEffectInstance(MobEffects.JUMP, 500));
            p.setRespawnPosition(IslandWorlds.key(first.id), first.home, 0, true, false);
            float health = p.getMaxHealth();

            h.assertFalse(Profiles.play(p, 2), "a third profile without a rank");
            h.assertTrue(Profiles.play(p, 1), "no second profile");
            Islands.Plot second = Islands.of(p);
            h.assertTrue(PlayerData.of(p) == d && d.balance == Config.general.startingMoney && d.gems == 7 && d.stats.isEmpty() && d.claimed.isEmpty() && d.joined, "the new profile isn't new");
            h.assertTrue(p.getInventory().isEmpty() && p.getEnderChestInventory().isEmpty() && p.experienceLevel == 0 && p.getActiveEffects().isEmpty() && p.getRespawnPosition() == null
                && p.getMaxHealth() == 20 && p.getHealth() == 20, "something came along");
            h.assertTrue(second != first && first.owner.equals(p.getUUID()) && p.level() == IslandWorlds.of(p.server, second), "not on a new island");
            h.assertTrue(Islands.members(data, first).contains(p.getUUID()), "no longer lives on the first island");

            // What the first profile earns meanwhile goes to it.
            PlayerShop.Offer offer = new PlayerShop.Offer(p.getUUID(), new ItemStack(Items.APPLE), Currency.CASH, 20, 0);
            data.offers.add(offer);
            h.assertFalse(offer.by(p), "sees the offer of the other profile as its own");
            PlayerData.of(friend).balance = 20;
            PlayerShop.take(friend, offer);
            h.assertTrue(d.balance == Config.general.startingMoney, "the wrong profile was paid");

            // A friend who plays another profile still lives where they were invited.
            Islands.invite(p, friend);
            Islands.accept(friend);
            h.assertTrue(Islands.of(friend) == second && Profiles.play(friend, 1) && Islands.of(friend) != second, "friend didn't switch");
            h.assertTrue(Islands.members(data, second).size() == 2, "friend forgotten");
            h.assertFalse(Profiles.reset(p, false), "reset an island where others live");
            Islands.remove(p.server, friend.getUUID(), second);
            h.assertTrue(Islands.members(data, second).size() == 1 && Profiles.play(friend, 0) && Islands.of(friend) != second, "friend still there");

            // Saved and loaded in between.
            data.players.put(p.getUUID(), PlayerData.load(d.save()));
            d = PlayerData.of(p);
            p.getInventory().add(new ItemStack(Items.DIRT));
            h.assertTrue(Profiles.play(p, 0), "can't go back");
            h.assertTrue(d.balance == 1254 && d.gems == 7 && d.stat("xp") == 100_000 && d.claimed.contains("cobble1") && Islands.of(p) == first, "money or progress lost");
            h.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 5 && p.getInventory().countItem(Items.DIRT) == 0 && p.getInventory().armor.get(3).is(Items.IRON_HELMET)
                && p.getInventory().offhand.get(0).is(Items.SHIELD) && p.getEnderChestInventory().getItem(4).getCount() == 9, "items lost");
            h.assertTrue(p.experienceLevel == 12 && p.hasEffect(MobEffects.JUMP) && first.home.equals(p.getRespawnPosition()) && p.getMaxHealth() == health, "the body is not the same");

            data.offers.add(offer = new PlayerShop.Offer(p.getUUID(), new ItemStack(Items.APPLE), Currency.GEMS, 3, 1));
            PlayerData.of(friend).gems = 3;
            PlayerShop.take(friend, offer);
            h.assertTrue(d.gems == 10 && PlayerData.of(friend).gems == 0, "gems not paid to the player");
            d.gems = 7;

            // Starting over only touches the profile that is being played.
            d.rank = "vip";
            d.lastDaily = 99;
            h.assertTrue(Profiles.reset(p, false), "no reset");
            Islands.Plot fresh = Islands.of(p);
            h.assertTrue(d.balance == Config.general.startingMoney && d.gems == 7 && d.stats.isEmpty() && p.getInventory().isEmpty() && p.getEnderChestInventory().isEmpty(), "something is left");
            h.assertTrue(d.rank.equals("vip") && d.lastDaily == 99 && d.profile == 0 && d.parked.containsKey(1), "lost what stays");
            h.assertTrue(first.owner == null && second.owner.equals(p.getUUID()) && fresh != first && fresh != second, "wrong island");
            h.assertFalse(Profiles.reset(p, false), "reset twice in a row");
            h.assertTrue(Profiles.reset(p, true), "an operator has to wait");
            h.assertTrue(Islands.lost(p.server, data).stream().anyMatch(x -> x.id == first.id), "the old island can't be found");
            h.assertTrue(Islands.give(p.server, p.getUUID(), d, IslandWorlds.of(p.server, first), first.home).contains("belongs to") && Islands.of(p) == first, "can't be given back");
            h.assertTrue(Islands.give(p.server, p.getUUID(), d, IslandWorlds.of(p.server, second), second.home).startsWith("§c"), "took the island of the other profile");

            // Backups: everything that was reset, and giving one back.
            Islands.remove(p.server, p.getUUID(), first);
            d.stats.clear();
            h.assertTrue(d.backups.size() == 2 && d.backups.get(0).getInt("streak") == 0, "backups missing");
            d = PlayerData.load(d.save());
            data.players.put(p.getUUID(), d);
            Admin.Target t = new Admin.Target(p.server, p.getUUID(), d);
            // An operator gave the island to the player already. Without that it comes back with the rest.
            for (Islands.Plot x : data.islands.values()) if (Islands.owns(p, x)) x.abandon();
            d.island = null;
            Islands.of(p);
            p.getInventory().add(new ItemStack(Items.DIRT, 3));
            String done = Profiles.change(t, 0, Profiles.info(d.backups.get(0)).getLong("time"), "Op");
            h.assertTrue(done.endsWith("is back.") && d.balance == 1254 && d.gems == 7 && d.stat("xp") == 100_000 && d.claimed.contains("cobble1"), "progress not given back: " + done);
            h.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 5 && p.getInventory().countItem(Items.DIRT) == 0 && p.getEnderChestInventory().getItem(4).getCount() == 9 && p.experienceLevel == 12, "items not given back");
            h.assertTrue(Islands.of(p) == first && Islands.owns(p, first), "island not given back");
            h.assertTrue(d.backups.size() == 2 && d.rank.equals("vip") && Profiles.info(d.backups.get(1)).getString("by").equals("Op"), "what was there is lost");
            // One that isn't being played.
            h.assertTrue(Profiles.change(t, 1, 0, "Op").endsWith("starts over.") && second.owner == null && d.balance == 1254 && Islands.of(p) == first, "reset the wrong profile");
            h.assertTrue(Profiles.change(t, 1, Profiles.info(d.backups.get(2)).getLong("time"), "Op").endsWith("is back.") && second.owner.equals(p.getUUID()) && second.profile == 1, "second profile not given back");
            h.assertTrue(Profiles.play(p, 1) && Islands.of(p) == second && p.getInventory().countItem(Items.DIRT) == 1 && Profiles.play(p, 0), "second profile broken");
            // Somebody who is away.
            PlayerData away = new PlayerData();
            UUID gone = UUID.randomUUID();
            h.assertTrue(Profiles.change(new Admin.Target(p.server, gone, away), 0, 0, "Op").contains("as soon as they join") && away.backups.isEmpty(), "reset somebody who is away");
            d.waiting = away.waiting;
            Profiles.joined(p);
            h.assertTrue(d.waiting.isEmpty() && d.balance == Config.general.startingMoney && p.getInventory().isEmpty() && first.owner == null, "not reset after joining");

            // Nobody moves into an island that was left behind.
            data.main().abandon();
            h.assertTrue(Islands.of(player(h)) != data.main(), "a new player got an old island");
        } finally {
            Islands.testing = false;
            data.main().owner = mainOwner;
            data.main().left = false;
        }
        h.succeed();
    }

    /** In 1.10.0 every profile had its own gems. None may get lost. */
    @GameTest(template = EMPTY_STRUCTURE)
    public void gemsOfOldProfilesAreAddedUp(GameTestHelper h) {
        ServerPlayer p = player(h);
        PlayerData d = PlayerData.of(p);
        Profiles.play(p, 1);
        Profiles.reset(p, true);
        d.gems = 1;
        d.parked.get(0).putLong("gems", 20);
        d.backups.get(0).putLong("gems", 300);
        PlayerData x = PlayerData.load(PlayerData.load(d.save()).save());
        h.assertTrue(x.gems == 21, "parked gems: " + x.gems);
        SkyData.get(p.server).players.put(p.getUUID(), x);
        Profiles.change(new Admin.Target(p.server, p.getUUID(), x), 1, Profiles.info(x.backups.get(0)).getLong("time"), "Op");
        h.assertTrue(x.gems == 321, "gems of the backup: " + x.gems);
        h.assertTrue(Profiles.play(p, 0) && x.gems == 321 && Profiles.reset(p, true) && x.gems == 321, "gems changed");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void theStoreGivesRanks(GameTestHelper h) {
        ServerPlayer p = player(h);
        PlayerData away = new PlayerData();
        away.name = "Away";
        UUID id = UUID.randomUUID();
        SkyData.get(p.server).players.put(id, away);
        var console = p.server.createCommandSourceStack();
        p.server.getCommands().performPrefixedCommand(console, "rank give Away mvp");
        h.assertTrue(away.rank.equals("mvp") && away.mail.size() == 1 && Profiles.allowed(away) == 4, "not given");
        p.server.getCommands().performPrefixedCommand(console, "rank give Away vip");
        p.server.getCommands().performPrefixedCommand(console, "rank give Away owner");
        h.assertTrue(away.rank.equals("mvp") && away.staff.isEmpty(), "took the better rank away");
        SkyData.get(p.server).players.remove(id);
        h.assertTrue(Profiles.allowed(new PlayerData()) == 2 && Config.rank("elite").profiles == 5, "wrong number of profiles");
        h.succeed();
    }

    /** Ranks cost cash up to 1.9.0. */
    @GameTest(template = EMPTY_STRUCTURE)
    public void oldRankPricesBecomeGems(GameTestHelper h) throws IOException {
        Path dir = Files.createTempDirectory("ranks");
        Files.writeString(dir.resolve("ranks.json"), """
            [{"id": "member", "prefix": "", "color": "gray", "price": 0.0}, {"id": "vip", "prefix": "&a[VIP]", "color": "green", "price": 75000.0, "bonus": 12.0},
            {"id": "mine", "prefix": "&aX", "color": "green", "price": 1500.0}, {"id": "owner", "prefix": "&4O", "color": "red", "price": 0.0, "staff": true}]""");
        try {
            for (int i = 0; i < 2; i++) {
                h.assertTrue(Config.load(dir).isEmpty(), "problems");
                Config.Rank vip = Config.rank("vip"), mine = Config.rank("mine");
                h.assertTrue(vip.gems == 500 && vip.bonus == 12 && vip.profiles == 3 && mine.gems == 2 && mine.profiles == 2, "vip " + vip.gems + " mine " + mine.gems);
                h.assertTrue(Config.rank("member").gems == 0 && Config.rank("member").profiles == 2 && Config.rank("owner").staff && Config.rank("legend").gems == 4000, "other ranks");
            }
            h.assertFalse(Files.readString(dir.resolve("ranks.json")).contains("price"), "old price still there");
            // From 1.10.0: its own prices change once, somebody's own never do.
            String known = Files.readString(dir.resolve("known.json"));
            Files.writeString(dir.resolve("known.json"), known.replace("prices:1.11.0", "x"));
            Files.writeString(dir.resolve("ranks.json"), """
                [{"id": "vip", "color": "green", "gems": 60.0, "profiles": 3}, {"id": "mvp", "color": "green", "gems": 500.0, "profiles": 4}]""");
            Config.load(dir);
            h.assertTrue(Config.rank("vip").gems == 60 && Config.rank("mvp").gems == 1000, "prices of 1.10.0");
            Files.writeString(dir.resolve("ranks.json"), Files.readString(dir.resolve("ranks.json")).replace("1000.0", "500.0"));
            Config.load(dir);
            h.assertTrue(Config.rank("mvp").gems == 500, "changed a price twice");
        } finally {
            Config.load();
        }
        h.succeed();
    }
}
