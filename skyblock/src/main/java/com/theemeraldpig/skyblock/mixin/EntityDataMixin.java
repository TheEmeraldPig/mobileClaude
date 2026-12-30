package com.theemeraldpig.skyblock.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.theemeraldpig.skyblock.DungeonMob;
import com.theemeraldpig.skyblock.Guests;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.SynchedEntityData;
import org.objectweb.asm.Opcodes;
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
    private int id;
    @Shadow
    @Final
    private EntityDataSerializer<?> serializer;

    @Inject(method = "write", at = @At("HEAD"), cancellable = true)
    private void soloskyblock$skip(RegistryFriendlyByteBuf buf, CallbackInfo info) {
        if (serializer == DungeonMob.OURS && Guests.writing() != Guests.View.MOD) info.cancel();
    }

    /** With the pack, a Puppet is shown in place of the monster. */
    @ModifyExpressionValue(method = "write", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lnet/minecraft/network/syncher/SynchedEntityData$DataValue;value:Ljava/lang/Object;"))
    private Object soloskyblock$hide(Object value) {
        return id == 0 && value instanceof Byte flags && (flags & 1 << DungeonMob.MARK) != 0 && Guests.writing() == Guests.View.PACK ? (Object) (byte) (flags | 1 << 5) : value;
    }
}
