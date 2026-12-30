package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.Island;
import net.minecraft.core.BlockPos;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Spawn protection would cover the whole island. */
@Mixin(DedicatedServer.class)
public class DedicatedServerMixin {
    @Inject(method = "isUnderSpawnProtection", at = @At("HEAD"), cancellable = true)
    private void soloskyblock$open(ServerLevel level, BlockPos pos, Player player, CallbackInfoReturnable<Boolean> info) {
        if (Island.isSkyblock(level.getServer())) info.setReturnValue(false);
    }
}
