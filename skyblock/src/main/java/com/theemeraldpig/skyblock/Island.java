package com.theemeraldpig.skyblock;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.FlatLevelSource;

/** The starting island, going home, and the island level. */
public final class Island {
    static final int TOP = 64;
    private static final Map<Block, Double> POINTS = Map.ofEntries(
        Map.entry(Blocks.COAL_BLOCK, 10d), Map.entry(Blocks.COPPER_BLOCK, 15d), Map.entry(Blocks.REDSTONE_BLOCK, 10d),
        Map.entry(Blocks.LAPIS_BLOCK, 10d), Map.entry(Blocks.IRON_BLOCK, 50d), Map.entry(Blocks.GOLD_BLOCK, 80d),
        Map.entry(Blocks.DIAMOND_BLOCK, 400d), Map.entry(Blocks.EMERALD_BLOCK, 300d), Map.entry(Blocks.NETHERITE_BLOCK, 3000d),
        Map.entry(Blocks.BEACON, 1000d), Map.entry(Blocks.HAY_BLOCK, 3d), Map.entry(Blocks.BOOKSHELF, 3d),
        Map.entry(Blocks.OBSIDIAN, 2d), Map.entry(Blocks.SEA_LANTERN, 2d), Map.entry(Blocks.GLOWSTONE, 2d));

    private Island() {}

    /** True when the overworld was made with the Skyblock Island world type (or is otherwise empty). */
    public static boolean isSkyblock(MinecraftServer server) {
        return server.overworld().getChunkSource().getGenerator() instanceof FlatLevelSource flat
            && flat.settings().getLayers().stream().allMatch(s -> s == null || s.isAir());
    }

    public static void createIfNeeded(MinecraftServer server) {
        SkyData data = SkyData.get(server);
        Islands.Plot main = data.main();
        if (main.made || !isSkyblock(server)) return;
        // Where everybody has their own, the first one gets a world like the others.
        if (Islands.own(server)) {
            main.world = true;
            main.home = main.center().above();
        }
        ServerLevel level = IslandWorlds.of(server, main);
        // Never on top of what somebody built, if their data got lost.
        if (Islands.free(level, main.center())) IslandType.build(level, main.center(), null);
        server.overworld().setDefaultSpawnPos(main.home, 0);
        server.getGameRules().getRule(GameRules.RULE_SPAWN_RADIUS).set(0, server);
        main.made = true;
    }

    public static void goHome(ServerPlayer p) {
        go(p, Islands.of(p));
    }

    static void go(ServerPlayer p, Islands.Plot x) {
        ServerLevel level = IslandWorlds.of(p.server, x);
        BlockPos home = x.home;
        if (!isSkyblock(p.server) && !x.made && home.equals(new BlockPos(0, 65, 0))) home = level.getSharedSpawnPos();
        go(p, level, home, x.made);
    }

    static void go(ServerPlayer p, ServerLevel level, BlockPos home, boolean repair) {
        // Someone may have mined the ground away.
        BlockPos below = home.below();
        if (repair && level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
            level.setBlockAndUpdate(below, Blocks.DIRT.defaultBlockState());
        }
        p.stopRiding();
        p.teleportTo(level, home.getX() + 0.5, home.getY(), home.getZ() + 0.5, p.getYRot(), p.getXRot());
        p.setDeltaMovement(0, 0, 0);
        p.resetFallDistance();
    }

    static void setHome(ServerPlayer p) {
        if (p.level() != IslandWorlds.of(p.server, Islands.of(p)) || !p.onGround() || Islands.own(p.server) && Islands.at(SkyData.get(p.server), p.level(), p.blockPosition()) != Islands.of(p)) {
            Text.send(p, "§cStand on solid ground on your island first.");
            return;
        }
        Islands.of(p).home = p.blockPosition();
        Text.send(p, "§aHome set.");
    }

    /** Falling off the island brings you home instead of killing you. */
    public static void rescue(ServerPlayer p) {
        if (!Config.general.voidRescue || p.isSpectator() || !p.isAlive()) return;
        if (p.level() != p.server.overworld() && !Islands.world(p.level()) || p.getY() > p.level().getMinBuildHeight() - 5 || !isSkyblock(p.server)) return;
        goHome(p);
        Text.send(p, "You fell off the island, but the void spat you back out.");
    }

    /** Counts what the island is made of. Each new best level pays a reward. */
    public static int measure(ServerPlayer p) {
        SkyData data = SkyData.get(p.server);
        Islands.Plot x = Islands.of(p);
        ServerLevel level = IslandWorlds.of(p.server, x);
        ChunkPos middle = new ChunkPos(x.center());
        double[] points = {0};
        int r = Config.general.islandLevelChunkRadius;
        for (int cx = -r; cx < r; cx++) {
            for (int cz = -r; cz < r; cz++) {
                for (LevelChunkSection section : level.getChunk(middle.x + cx, middle.z + cz).getSections()) {
                    if (section.hasOnlyAir()) continue;
                    section.getStates().count((state, n) -> {
                        if (state.isAir() || state.getBlock() instanceof LiquidBlock) return;
                        points[0] += n * POINTS.getOrDefault(state.getBlock(), 0.2);
                    });
                }
            }
        }
        for (Config.Category c : Config.shop) {
            for (Config.ShopItem i : c.items) {
                if (i.spawner == null) continue;
                long owned = data.placed.values().stream().filter(s -> !s.crate && s.island == x.id && s.type.equals(i.spawner)).mapToLong(s -> s.count).sum();
                points[0] += owned * i.buy / 1000;
            }
        }
        x.level = (int) (points[0] / 100);
        if (x.level > x.bestLevel) {
            int gained = x.level - x.bestLevel, crates = x.level / 10 - x.bestLevel / 10;
            x.bestLevel = x.level;
            PlayerData d = PlayerData.of(p);
            d.pay(gained * 500.0);
            Text.send(p, "§aNew best island level! §7Reward: §a" + Text.money(gained * 500.0));
            if (crates > 0) Rewards.giveCrate(p, "rare", crates);
            if (x.level > d.stat("level")) d.count(p, "level", x.level - d.stat("level"));
        }
        return x.level;
    }
}
