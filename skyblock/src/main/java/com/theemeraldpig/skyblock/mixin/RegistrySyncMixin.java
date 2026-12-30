package com.theemeraldpig.skyblock.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.theemeraldpig.skyblock.Guests;
import com.theemeraldpig.skyblock.SkyblockMod;
import java.util.Map;
import net.fabricmc.fabric.impl.registry.sync.RegistrySyncManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Fabric turns away players with Fabric but without this mod because they lack our blocks, which they never get to see. */
@Mixin(value = RegistrySyncManager.class, remap = false)
public class RegistrySyncMixin {
    @ModifyExpressionValue(method = "configureClient", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/fabricmc/fabric/impl/registry/sync/RegistrySyncManager;createAndPopulateRegistryMap()Ljava/util/Map;"))
    private static Map<ResourceLocation, Map<ResourceLocation, Integer>> soloskyblock$hide(Map<ResourceLocation, Map<ResourceLocation, Integer>> all,
            @Local(argsOnly = true) ServerConfigurationPacketListenerImpl handler) {
        if (all != null && Guests.lacksMod(handler)) all.values().forEach(ids -> ids.keySet().removeIf(id -> id.getNamespace().equals(SkyblockMod.ID)));
        return all;
    }
}
