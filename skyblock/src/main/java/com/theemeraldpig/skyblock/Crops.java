package com.theemeraldpig.skyblock;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class Crops {
    private Crops() {}

    /** A ripe crop as it looks just after planting, or null for plants that aren't replanted (cane, melons...). */
    public static BlockState replanted(BlockState s) {
        Block b = s.getBlock();
        if (b instanceof CropBlock c) return c.getStateForAge(0);
        if (b instanceof NetherWartBlock) return s.setValue(NetherWartBlock.AGE, 0);
        if (b instanceof CocoaBlock) return s.setValue(CocoaBlock.AGE, 0);
        return null;
    }
}
