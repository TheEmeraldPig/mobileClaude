package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.MobStacks;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mobs from bought spawners don't burn in daylight, or a whole stack would vanish at sunrise. */
@Mixin(Mob.class)
public class MobMixin {
    @Inject(method = "isSunBurnTick", at = @At("HEAD"), cancellable = true)
    private void soloskyblock$noSunburn(CallbackInfoReturnable<Boolean> cir) {
        if (((Mob) (Object) this).getTags().contains(MobStacks.SPAWNER_TAG)) cir.setReturnValue(false);
    }
}
