package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.Guests;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerConfigurationPacketListenerImpl.class)
public class ConfigurationListenerMixin {
    @Inject(method = "handleResourcePackResponse", at = @At("RETURN"))
    private void soloskyblock$pack(ServerboundResourcePackPacket packet, CallbackInfo info) {
        if (packet.action() == ServerboundResourcePackPacket.Action.SUCCESSFULLY_LOADED) Guests.packLoaded((ServerConfigurationPacketListenerImpl) (Object) this, packet.id());
    }
}
