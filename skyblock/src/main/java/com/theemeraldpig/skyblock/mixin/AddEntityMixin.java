package com.theemeraldpig.skyblock.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.theemeraldpig.skyblock.Guests;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.EntityType;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientboundAddEntityPacket.class)
public class AddEntityMixin {
    @Shadow
    @Final
    private int data;

    @ModifyExpressionValue(method = "write", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
        target = "Lnet/minecraft/network/protocol/game/ClientboundAddEntityPacket;type:Lnet/minecraft/world/entity/EntityType;"))
    private EntityType<?> soloskyblock$monster(EntityType<?> type) {
        return Guests.writing() == Guests.View.MOD ? type : Guests.monster(type, data);
    }
}
