package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.SkyblockMod;
import com.theemeraldpig.skyblock.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Shows our icon for our items; without one the item looks like the vanilla item it is. */
@Mixin(ItemRenderer.class)
public class ItemRendererMixin {
    @Inject(method = "getModel", at = @At("HEAD"), cancellable = true)
    private void skyblockIcon(ItemStack stack, Level level, LivingEntity entity, int seed, CallbackInfoReturnable<BakedModel> info) {
        String look = Text.look(stack);
        if (look.isEmpty()) return;
        ModelManager models = Minecraft.getInstance().getModelManager();
        BakedModel model = models.getModel(ResourceLocation.fromNamespaceAndPath(SkyblockMod.ID, "item/" + look));
        if (model != null && model != models.getMissingModel()) info.setReturnValue(model);
    }
}
