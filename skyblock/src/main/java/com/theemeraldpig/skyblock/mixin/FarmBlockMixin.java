package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.Islands;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Visitors don't trample crops. */
@Mixin(FarmBlock.class)
public class FarmBlockMixin {
    @Inject(method = "turnToDirt", at = @At("HEAD"), cancellable = true)
    private static void soloskyblock$keep(Entity e, BlockState s, Level level, BlockPos pos, CallbackInfo info) {
        if (e instanceof Player p && Islands.guest(p)) info.cancel();
    }
}
