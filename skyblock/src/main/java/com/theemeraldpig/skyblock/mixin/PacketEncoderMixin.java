package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.Guests;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PacketEncoder.class)
public class PacketEncoderMixin {
    private static final String ENCODE = "encode(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;Lio/netty/buffer/ByteBuf;)V";

    @Inject(method = ENCODE, at = @At("HEAD"))
    private void soloskyblock$start(ChannelHandlerContext ctx, Packet<?> packet, ByteBuf out, CallbackInfo info) {
        Guests.writing(ctx.pipeline().get("packet_handler") instanceof Guests.Flag f ? f.soloskyblock$view() : Guests.View.MOD);
    }

    @Inject(method = ENCODE, at = @At("RETURN"))
    private void soloskyblock$end(ChannelHandlerContext ctx, Packet<?> packet, ByteBuf out, CallbackInfo info) {
        Guests.writing(Guests.View.MOD);
    }
}
