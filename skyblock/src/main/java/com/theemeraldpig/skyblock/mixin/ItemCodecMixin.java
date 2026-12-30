package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.Guests;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(targets = "net.minecraft.world.item.ItemStack$1")
public class ItemCodecMixin {
    @ModifyVariable(method = "encode(Lnet/minecraft/network/RegistryFriendlyByteBuf;Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"), argsOnly = true)
    private ItemStack soloskyblock$swap(ItemStack stack, RegistryFriendlyByteBuf buf) {
        return switch (Guests.writing()) {
            case MOD -> stack;
            case PLAIN -> Guests.stack(stack);
            case PACK -> Guests.packStack(stack, buf.registryAccess());
        };
    }
}
