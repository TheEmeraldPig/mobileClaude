package com.theemeraldpig.skyblock.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.theemeraldpig.skyblock.IslandWorlds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The way back from the Nether and the End leads to the player's island. */
@Mixin({NetherPortalBlock.class, EndPortalBlock.class})
public class PortalMixin {
    @ModifyExpressionValue(method = "getPortalDestination",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;getLevel(Lnet/minecraft/resources/ResourceKey;)Lnet/minecraft/server/level/ServerLevel;"))
    private ServerLevel soloskyblock$island(ServerLevel to, @Local(argsOnly = true) Entity e) {
        return IslandWorlds.back(to, e);
    }
}
