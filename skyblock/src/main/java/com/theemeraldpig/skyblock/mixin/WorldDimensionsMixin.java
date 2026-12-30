package com.theemeraldpig.skyblock.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Our dungeon dimension alone shouldn't bring up the "experimental settings" warning. Other reasons for it still do. */
@Mixin(WorldDimensions.class)
abstract class WorldDimensionsMixin {
    @Unique
    private static final ResourceKey<LevelStem> soloskyblock$DUNGEON = ResourceKey.create(Registries.LEVEL_STEM, ResourceLocation.fromNamespaceAndPath("soloskyblock", "dungeon"));

    @Inject(method = "checkStability", at = @At("HEAD"), cancellable = true)
    private static void soloskyblock$known(ResourceKey<LevelStem> key, LevelStem stem, CallbackInfoReturnable<Lifecycle> result) {
        if (key == soloskyblock$DUNGEON) result.setReturnValue(Lifecycle.stable());
    }

    /** The game also warns when there are more than its own three. */
    @ModifyExpressionValue(method = "bake", at = @At(value = "INVOKE", target = "Ljava/util/List;size()I"))
    private int soloskyblock$count(int size, Registry<LevelStem> registry) {
        boolean ours = registry.containsKey(soloskyblock$DUNGEON) || ((WorldDimensions) (Object) this).get(soloskyblock$DUNGEON).isPresent();
        return ours ? size - 1 : size;
    }
}
