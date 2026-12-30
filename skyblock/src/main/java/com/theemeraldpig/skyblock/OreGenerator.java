package com.theemeraldpig.skyblock;

import java.util.function.ToIntBiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class OreGenerator {
    private static final Block[] ORES = {Blocks.COAL_ORE, Blocks.COPPER_ORE, Blocks.IRON_ORE, Blocks.REDSTONE_ORE,
        Blocks.LAPIS_ORE, Blocks.GOLD_ORE, Blocks.DIAMOND_ORE, Blocks.EMERALD_ORE, Blocks.ANCIENT_DEBRIS};
    // Chance in 1000 for each ore above, one row per upgrade level. The rest is cobblestone.
    private static final int[][] TIERS = {
        {0, 0, 0, 0, 0, 0, 0, 0, 0},
        {80, 30, 0, 0, 0, 0, 0, 0, 0},
        {90, 40, 40, 0, 0, 0, 0, 0, 0},
        {90, 40, 60, 30, 20, 0, 0, 0, 0},
        {90, 40, 80, 40, 30, 25, 0, 0, 0},
        {90, 40, 90, 50, 40, 40, 8, 0, 0},
        {90, 40, 100, 60, 50, 50, 16, 6, 0},
        {80, 40, 110, 70, 60, 60, 28, 12, 0},
        {70, 40, 120, 80, 70, 70, 40, 20, 3},
    };
    private static final RandomSource RANDOM = RandomSource.createThreadSafe();
    /** The upgrade level at a place. */
    public static volatile ToIntBiFunction<Level, BlockPos> level = (l, b) -> 0;

    private OreGenerator() {}

    public static BlockState replace(Level in, BlockPos pos, BlockState state) {
        if (!state.is(Blocks.COBBLESTONE)) return state;
        int roll = RANDOM.nextInt(1000);
        int[] tier = TIERS[Math.min(level.applyAsInt(in, pos), TIERS.length - 1)];
        for (int i = 0; i < tier.length; i++) {
            if ((roll -= tier[i]) < 0) return ORES[i].defaultBlockState();
        }
        return state;
    }

    public static String describe(int level) {
        int sum = 0, best = -1;
        for (int i = 0; i < ORES.length; i++) {
            sum += TIERS[level][i];
            if (TIERS[level][i] > 0) best = i;
        }
        return best < 0 ? "cobblestone only" : sum / 10 + "% ores, up to " + ORES[best].getName().getString();
    }
}
