package com.theemeraldpig.skyblock;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Jobs, levels, stats, relics and dungeons. */
public class HunterTests implements FabricGameTest {
    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.STONE);
        Vec3 at = h.absoluteVec(new Vec3(3.5, 2, 3.5));
        p.moveTo(at.x, at.y, at.z);
        p.setOnGround(true);
        return p;
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void jobsPayAndLevelsGiveStats(GameTestHelper h) {
        ServerPlayer p = player(h);
        PlayerData d = PlayerData.of(p);
        double before = d.balance;
        for (int i = 0; i < 64; i++) Rewards.onMined(p, Blocks.COBBLESTONE.defaultBlockState());
        h.assertTrue(d.balance == before + 100, "job paid " + (d.balance - before));
        h.assertTrue(Leveling.level(d) == 2 && Leveling.free(d) == 3, "level " + Leveling.level(d));
        Rewards.onMined(p, Blocks.SUGAR_CANE.defaultBlockState());
        h.assertTrue(d.stat("job:farmer") == 0, "cane can be placed and broken forever");
        Leveling.spend(p, Leveling.Stat.VITALITY, 10);
        h.assertTrue(p.getMaxHealth() == 23 && Leveling.free(d) == 0, "health " + p.getMaxHealth());
        Leveling.xp(p, 10_000_000);
        h.assertTrue(Leveling.level(d) == 100 && d.stat("hunter") == 100, "no level cap");
        Leveling.spend(p, Leveling.Stat.VITALITY, 1000);
        h.assertTrue(p.getMaxHealth() == 80, "stat cap");
        PlayerData copy = PlayerData.load(d.save());
        h.assertTrue(Leveling.level(copy) == 100 && Leveling.free(copy) == Leveling.free(d), "not saved");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void relicsWork(GameTestHelper h) {
        ServerPlayer p = player(h);
        Set<Object> bases = new HashSet<>();
        for (Relic r : Relic.values()) h.assertTrue(bases.add(r.stack(p.registryAccess()).getItem()), r + " shares a cooldown");
        Mob zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(5, 2, 5));
        Mob cow = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(2, 2, 5));
        Relic.STAFF.use(p);
        h.assertTrue(zombie.getHealth() < zombie.getMaxHealth() && cow.getHealth() == cow.getMaxHealth(), "storm should hit monsters only");
        float left = zombie.getHealth();
        zombie.invulnerableTime = 0;
        Relic.STAFF.use(p);
        h.assertTrue(zombie.getHealth() == left, "no cooldown");
        p.setHealth(5);
        Relic.HEART.use(p);
        h.assertTrue(p.getHealth() == 13, "healed to " + p.getHealth());
        Relic.WHISTLE.use(p);
        List<Wolf> wolves = h.getLevel().getEntitiesOfClass(Wolf.class, p.getBoundingBox().inflate(4), w -> w.isOwnedBy(p));
        h.assertTrue(wolves.size() == 3, "wolves: " + wolves.size());
        wolves.get(0).tickCount = 2000;
        Relic.tick(p);
        h.assertTrue(wolves.get(0).isRemoved() && !wolves.get(1).isRemoved(), "shadows should leave after a minute");
        wolves.forEach(Mob::discard);
        zombie.discard();
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 1200)
    public void dungeonFromStartToEnd(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = player(h);
        PlayerData d = PlayerData.of(p);
        h.assertTrue(Dungeon.enter(p, Theme.CRYPT, Dungeon.Mode.RAID, Dungeon.Rank.S) == null, "level not checked");
        Leveling.xp(p, 10_000_000);
        BlockPos start = p.blockPosition();
        double before = d.balance;
        Dungeon run = Dungeon.enter(p, Theme.CRYPT, Dungeon.Mode.RAID, Dungeon.Rank.E);
        // Real clients answer when they have arrived; nothing can hurt them before that.
        p.hasChangedDimension();
        h.assertTrue(run != null && Dungeon.inside(p) && run.dens.size() == 5 && run.mobs().isEmpty(), "did not start");
        int[] ahead = {0};
        h.onEachTick(() -> {
            if (Dungeon.of(p) != run) return;
            p.setHealth(p.getMaxHealth());
            // Visits one den after another; the boss is locked in until the others are done.
            Dungeon.Den den = run.dens.stream().filter(x -> !x.cleared).findFirst().orElse(null);
            if (den == null) return;
            if (ahead[0]++ < 60 && run.cleared == 0) den = run.dens.get(4);
            run.visit(den);
            h.assertTrue(run.cleared == 4 || !run.dens.get(4).awake, "boss woke behind the seal");
            List.copyOf(run.mobs()).forEach(m -> m.hurt(p.serverLevel().damageSources().playerAttack(p), 100000));
        });
        h.runAfterDelay(300, () -> {
            h.assertTrue(run.cleared == 5 && d.stat("gates") == 1, "dens " + run.cleared + ", gates " + d.stat("gates"));
            h.assertTrue(d.balance >= before + 1500, "not paid");
            h.assertTrue(Dungeon.cooldown(d, Dungeon.Mode.RAID, Dungeon.Rank.E) > 0, "no cooldown");
            h.assertTrue(p.serverLevel().getBlockState(run.middle(run.dens.get(4))).is(Blocks.CHEST), "no reward chest");
        });
        h.runAfterDelay(960, () -> {
            h.assertTrue(Dungeon.of(p) == null && p.blockPosition().closerThan(start, 2), "not brought back");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 400)
    public void everyGateWorksAndDyingIsSafe(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = player(h);
        Leveling.xp(p, 10_000_000);
        BlockPos start = p.blockPosition();
        next(h, p, start, 0);
    }

    private static PlayerData d(ServerPlayer p) {
        return PlayerData.of(p);
    }

    private static void next(GameTestHelper h, ServerPlayer p, BlockPos start, int i) {
        if (i == 15) {
            h.succeed();
            return;
        }
        p.setOnGround(true);
        Dungeon run = Dungeon.enter(p, Theme.values()[i % 5], Dungeon.Mode.values()[i / 5], Dungeon.Rank.values()[i % 6]);
        // Real clients answer when they have arrived; nothing can hurt them before that.
        p.hasChangedDimension();
        h.assertTrue(run != null, "gate " + i + " did not open");
        BlockPos ground = p.blockPosition().below();
        h.assertTrue(Dungeon.inside(p) && !p.serverLevel().getBlockState(ground).isAir(), "not built");
        var place = p.serverLevel();
        d(p).stats.keySet().removeIf(k -> k.matches("(gate|waves|rush):.*"));
        p.invulnerableTime = 0;
        p.hurt(p.serverLevel().damageSources().genericKill(), 100000);
        h.assertTrue(p.isAlive() && p.getHealth() == p.getMaxHealth(), "died");
        h.runAfterDelay(3, () -> {
            h.assertTrue(Dungeon.of(p) == null && p.blockPosition().closerThan(start, 2), "not thrown out");
            h.assertTrue(place.getBlockState(ground).isAir(), "dungeon left behind");
            next(h, p, start, i + 1);
        });
    }
}
