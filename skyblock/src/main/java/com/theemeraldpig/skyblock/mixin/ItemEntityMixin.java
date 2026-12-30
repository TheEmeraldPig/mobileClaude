package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.Islands;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Visitors can't pick up what a farm drops, only what a player threw. */
@Mixin(ItemEntity.class)
public class ItemEntityMixin {
    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
    private void soloskyblock$notYours(Player p, CallbackInfo info) {
        if (((ItemEntity) (Object) this).getOwner() == null && Islands.guest(p)) info.cancel();
    }
}
