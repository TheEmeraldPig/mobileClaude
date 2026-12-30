package com.theemeraldpig.skyblock;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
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
        ServerLevel level = server.overworld();
        build(level, main.center());
        level.setDefaultSpawnPos(main.home, 0);
        level.getGameRules().getRule(GameRules.RULE_SPAWN_RADIUS).set(0, server);
        main.made = true;
    }

    static void build(ServerLevel level, BlockPos center) {
        RandomSource random = RandomSource.create(level.getSeed());
        for (int depth = 0; depth < 8; depth++) {
            double radius = 6.3 - depth * depth * 0.09 - depth * 0.15;
            for (int x = -7; x <= 7; x++) {
                for (int z = -7; z <= 7; z++) {
                    double edge = Math.sqrt(x * x + z * z) + (depth > 0 ? random.nextDouble() * 1.4 : 0);
                    if (edge > radius) continue;
                    BlockState s = (depth == 0 ? Blocks.GRASS_BLOCK : depth < 3 ? Blocks.DIRT : Blocks.STONE).defaultBlockState();
                    level.setBlock(center.offset(x, -depth, z), s, Block.UPDATE_CLIENTS);
                }
            }
        }
        level.setBlock(center.below(4), Blocks.BEDROCK.defaultBlockState(), Block.UPDATE_CLIENTS);

        BlockPos tree = center.offset(3, 1, 3);
        var oak = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(TreeFeatures.OAK);
        if (!oak.place(level, level.getChunkSource().getGenerator(), random, tree)) {
            level.setBlock(tree, Blocks.OAK_SAPLING.defaultBlockState(), Block.UPDATE_ALL);
        }

        BlockPos chest = center.offset(-4, 1, 0);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        if (level.getBlockEntity(chest) instanceof ChestBlockEntity c) {
            ItemStack[] items = {new ItemStack(Items.LAVA_BUCKET), new ItemStack(Items.ICE, 2), new ItemStack(Items.OAK_SAPLING, 2),
                new ItemStack(Items.BONE_MEAL, 16), new ItemStack(Items.WHEAT_SEEDS, 8), new ItemStack(Items.SUGAR_CANE, 2),
                new ItemStack(Items.CACTUS), new ItemStack(Items.SAND, 4), new ItemStack(Items.BREAD, 16),
                new ItemStack(Items.TORCH, 16), Special.spawner("minecraft:chicken", 1)};
            for (int i = 0; i < items.length; i++) c.setItem(i, items[i]);
            Config.Crate common = Config.crate("common");
            if (common != null) {
                c.setItem(19, Special.crate(common).copyWithCount(3));
            }
        }
    }

    public static void goHome(ServerPlayer p) {
        go(p, Islands.of(p));
    }

    static void go(ServerPlayer p, Islands.Plot x) {
        ServerLevel level = p.server.overworld();
        BlockPos home = x.home;
        if (!isSkyblock(p.server) && !x.made && home.equals(new BlockPos(0, 65, 0))) home = level.getSharedSpawnPos();
        // Someone may have mined the ground away.
        BlockPos below = home.below();
        if (x.made && level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
            level.setBlockAndUpdate(below, Blocks.DIRT.defaultBlockState());
        }
        p.stopRiding();
        p.teleportTo(level, home.getX() + 0.5, home.getY(), home.getZ() + 0.5, p.getYRot(), p.getXRot());
        p.setDeltaMovement(0, 0, 0);
        p.resetFallDistance();
    }

    static void setHome(ServerPlayer p) {
        if (p.level() != p.server.overworld() || !p.onGround() || Islands.own(p.server) && Islands.at(SkyData.get(p.server), p.level(), p.blockPosition()) != Islands.of(p)) {
            Text.send(p, "§cStand on solid ground on your island first.");
            return;
        }
        Islands.of(p).home = p.blockPosition();
        Text.send(p, "§aHome set.");
    }

    /** Falling off the island brings you home instead of killing you. */
    public static void rescue(ServerPlayer p) {
        if (!Config.general.voidRescue || p.isSpectator() || !p.isAlive()) return;
        if (p.level() != p.server.overworld() || p.getY() > p.level().getMinBuildHeight() - 5 || !isSkyblock(p.server)) return;
        goHome(p);
        Text.send(p, "You fell off the island, but the void spat you back out.");
    }

    /** Counts what the island is made of. Each new best level pays a reward. */
    public static int measure(ServerPlayer p) {
        ServerLevel level = p.server.overworld();
        SkyData data = SkyData.get(p.server);
        Islands.Plot x = Islands.of(p);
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
