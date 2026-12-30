package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.Guests;
import net.minecraft.core.IdMapper;
import net.minecraft.core.MappedRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Every block, item and monster is sent as its number, and all numbers come from here. */
@Mixin({MappedRegistry.class, IdMapper.class})
public class IdMixin {
    @ModifyVariable(method = "getId(Ljava/lang/Object;)I", at = @At("HEAD"), argsOnly = true)
    private Object soloskyblock$swap(Object value) {
        return Guests.swap(value);
    }
}
