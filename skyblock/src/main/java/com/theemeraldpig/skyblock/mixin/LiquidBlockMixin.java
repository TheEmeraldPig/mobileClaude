package com.theemeraldpig.skyblock.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.theemeraldpig.skyblock.OreGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Turns cobblestone generators into ore generators. */
@Mixin(LiquidBlock.class)
public class LiquidBlockMixin {
    @ModifyArg(method = "shouldSpreadLiquid", index = 1,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private BlockState soloskyblock$rollOre(BlockPos pos, BlockState state, @Local(argsOnly = true) Level level) {
        return OreGenerator.replace(level, pos, state);
    }
}
