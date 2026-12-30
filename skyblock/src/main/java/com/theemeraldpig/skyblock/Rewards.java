package com.theemeraldpig.skyblock;

import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Counters for challenges, free crates, daily rewards and boosters. */
public final class Rewards {
    private static final long HOUR = 3_600_000L;

    private Rewards() {}

    public static void onMined(ServerPlayer p, BlockState state) {
        PlayerData d = PlayerData.of(p);
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        d.count(p, "mine:" + id, 1);
        boolean log = state.is(BlockTags.LOGS), crop = ripe(state);
        boolean ore = id.endsWith("_ore") || state.is(Blocks.ANCIENT_DEBRIS);
        if (ore) {
            // An ore taken with Silk Touch could be placed and mined again and again.
            var silk = p.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SILK_TOUCH);
            ore = EnchantmentHelper.getItemEnchantmentLevel(silk, p.getMainHandItem()) == 0;
        }
        if (log) d.count(p, "logs", 1);
        if (ore) d.count(p, "ores", 1);
        if (crop) d.count(p, "crops", 1);
        if (log) Leveling.work(p, Leveling.Job.LUMBERJACK, 1);
        if (ore) Leveling.work(p, Leveling.Job.MINER, 4);
        if (state.is(Blocks.COBBLESTONE) || state.is(Blocks.STONE)) Leveling.work(p, Leveling.Job.MINER, 1);
        // Not for cane or melons, which could be placed and broken over and over.
        if (crop && Crops.replanted(state) != null) Leveling.work(p, Leveling.Job.FARMER, 1);
        if (log || ore || crop || state.is(Blocks.COBBLESTONE) || state.is(Blocks.STONE)) {
            luckyCrate(p, Config.general.miningKeyChance);
        }
    }

    static boolean ripe(BlockState s) {
        Block b = s.getBlock();
        if (b instanceof CropBlock c) return c.isMaxAge(s);
        if (b instanceof NetherWartBlock) return s.getValue(NetherWartBlock.AGE) == 3;
        if (b instanceof CocoaBlock) return s.getValue(CocoaBlock.AGE) == 2;
        return s.is(Blocks.MELON) || s.is(Blocks.PUMPKIN) || s.is(Blocks.SUGAR_CANE) || s.is(Blocks.CACTUS);
    }

    public static void onKills(ServerPlayer p, String mob, int kills) {
        PlayerData d = PlayerData.of(p);
        d.count(p, "kills", kills);
        d.count(p, "kill:" + mob, kills);
        Leveling.work(p, Leveling.Job.SLAYER, kills);
        luckyCrate(p, 1 - Math.pow(1 - Config.general.mobKeyChance, kills));
    }

    private static void luckyCrate(ServerPlayer p, double chance) {
        if (p.isCreative()) return;
        chance *= 1 + 0.25 * (SkyData.get(p.server).upgrade(Upgrade.KEY_LUCK) + Enchants.level(p, "key_finder"));
        if (p.getRandom().nextDouble() >= chance) return;
        double r = p.getRandom().nextDouble();
        giveCrate(p, r < 0.02 ? "epic" : r < 0.15 ? "rare" : "common", 1);
    }

    /** Gives a crate and says so. Ignores crates that were taken out of the config. */
    public static void giveCrate(ServerPlayer p, String crateId, int n) {
        Config.Crate c = Config.crate(crateId);
        if (c == null) return;
        Economy.give(p, Special.crate(c), n);
        Text.send(p, "You got §f" + n + "x " + c.color + c.name + " Crate§7!");
        Sounds.levelUp(p);
    }

    /** Milliseconds until the daily reward is ready, 0 when it is. */
    public static long dailyWait(PlayerData d) {
        return Math.max(0, d.lastDaily + 20 * HOUR - System.currentTimeMillis());
    }

    public static double dailyMoney(int streak) {
        return 500 + 250 * Math.min(streak, 30);
    }

    public static void daily(ServerPlayer p) {
        PlayerData d = PlayerData.of(p);
        if (dailyWait(d) > 0) {
            Text.send(p, "§cYour next daily reward is ready in " + Text.time(dailyWait(d) / 1000) + ".");
            Sounds.no(p);
            return;
        }
        long now = System.currentTimeMillis();
        d.streak = now - d.lastDaily < 48 * HOUR ? d.streak + 1 : 1;
        d.lastDaily = now;
        double money = Math.round(dailyMoney(d.streak) * Ranks.bonus(d));
        d.pay(money);
        Text.send(p, "Day §f" + d.streak + "§7 reward: §a" + Text.money(money));
        giveCrate(p, d.streak % 7 == 0 ? "epic" : d.streak % 3 == 0 ? "rare" : "common", 1);
        d.count(p, "dailies", 1);
    }

    public static void claim(ServerPlayer p, Config.Challenge c) {
        PlayerData d = PlayerData.of(p);
        if (!Quests.ready(d, c) || !d.claimed.add(c.id)) {
            Sounds.no(p);
            return;
        }
        d.pay(c.money);
        Text.send(p, "§aClaimed §f" + c.name + "§a: " + Text.money(c.money));
        if (c.key != null) giveCrate(p, c.key, 1);
        Sounds.levelUp(p);
    }

    public static void tick(ServerPlayer p) {
        PlayerData d = PlayerData.of(p);
        d.playTicks++;
        int every = Config.general.commonKeyMinutes * 1200;
        if (every > 0 && d.playTicks % every == 0) giveCrate(p, "common", 1);
        if (d.boostTicks > 0 && --d.boostTicks == 0) {
            d.boostMult = 1;
            Text.send(p, "§eYour sell booster ran out.");
        }
    }
}
