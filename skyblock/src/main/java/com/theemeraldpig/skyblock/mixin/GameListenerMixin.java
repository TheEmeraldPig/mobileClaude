package com.theemeraldpig.skyblock.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.theemeraldpig.skyblock.Guests;
import com.theemeraldpig.skyblock.SkyblockMod;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public class GameListenerMixin {
    @Shadow
    public ServerPlayer player;

    /** Guests have no menu key, so sneaking and swapping hands is theirs. */
    @Inject(method = "handlePlayerAction", cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V"))
    private void soloskyblock$menu(ServerboundPlayerActionPacket packet, CallbackInfo info) {
        if (packet.getAction() == ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND && player.isShiftKeyDown() && Guests.view(player.connection) != Guests.View.MOD) {
            SkyblockMod.openMenu(player);
            info.cancel();
        }
    }

    @Inject(method = "handleAnimate", at = @At("TAIL"))
    private void soloskyblock$swing(net.minecraft.network.protocol.game.ServerboundSwingPacket packet, CallbackInfo info) {
        SkyblockMod.swung(player);
    }

    @ModifyExpressionValue(method = "handleSetCreativeModeSlot", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/network/protocol/game/ServerboundSetCreativeModeSlotPacket;itemStack()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack soloskyblock$real(ItemStack stack) {
        return Guests.real(stack);
    }
}
