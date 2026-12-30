package com.theemeraldpig.skyblock.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.theemeraldpig.skyblock.Islands;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Nether portals can be lit on islands. */
@Mixin(BaseFireBlock.class)
public class BaseFireMixin {
    @ModifyReturnValue(method = "inPortalDimension", at = @At("RETURN"))
    private static boolean soloskyblock$island(boolean may, Level level) {
        return may || Islands.world(level);
    }
}
