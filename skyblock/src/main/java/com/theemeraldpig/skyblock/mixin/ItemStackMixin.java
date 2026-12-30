package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.Guests;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Names of items in chat carry the item with them, and chat is the same for everybody. */
@Mixin(ItemStack.class)
public class ItemStackMixin {
    @Inject(method = "getDisplayName", at = @At("HEAD"), cancellable = true)
    private void soloskyblock$swap(CallbackInfoReturnable<Component> info) {
        ItemStack me = (ItemStack) (Object) this, shown = Guests.stack(me);
        if (shown != me) info.setReturnValue(shown.getDisplayName());
    }
}
