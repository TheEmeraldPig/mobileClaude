package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.DungeonMob;
import com.theemeraldpig.skyblock.Guests;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.SynchedEntityData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The vanilla monster that a guest sees has other things in these places. */
@Mixin(SynchedEntityData.DataValue.class)
public class EntityDataMixin {
    @Shadow
    @Final
    private EntityDataSerializer<?> serializer;

    @Inject(method = "write", at = @At("HEAD"), cancellable = true)
    private void soloskyblock$skip(RegistryFriendlyByteBuf buf, CallbackInfo info) {
        if (serializer == DungeonMob.OURS && Guests.writing()) info.cancel();
    }
}
