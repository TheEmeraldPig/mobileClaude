package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.Guests;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Chunks are turned into bytes here already, long before the packet is written. */
@Mixin(PlayerChunkSender.class)
public class PlayerChunkSenderMixin {
    @Inject(method = "sendChunk", at = @At("HEAD"))
    private static void soloskyblock$start(ServerGamePacketListenerImpl to, ServerLevel level, LevelChunk chunk, CallbackInfo info) {
        Guests.writing(Guests.view(to));
    }

    @Inject(method = "sendChunk", at = @At("RETURN"))
    private static void soloskyblock$end(ServerGamePacketListenerImpl to, ServerLevel level, LevelChunk chunk, CallbackInfo info) {
        Guests.writing(Guests.View.MOD);
    }
}
