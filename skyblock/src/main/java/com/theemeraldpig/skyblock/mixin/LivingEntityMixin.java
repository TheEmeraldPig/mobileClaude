package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.Combat;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public class LivingEntityMixin {
    @ModifyVariable(method = "hurt", at = @At("HEAD"), argsOnly = true)
    private float soloskyblock$damage(float amount, DamageSource source) {
        return Combat.modify((LivingEntity) (Object) this, source, amount);
    }
}
