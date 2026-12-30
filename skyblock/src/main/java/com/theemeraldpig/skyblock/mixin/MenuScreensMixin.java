package com.theemeraldpig.skyblock.mixin;

import com.theemeraldpig.skyblock.SkyblockClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MenuScreens.class)
public class MenuScreensMixin {
    @Inject(method = "create", at = @At("HEAD"), cancellable = true)
    private static void skyblockMenu(MenuType<?> type, Minecraft mc, int id, Component title, CallbackInfo info) {
        if (type == MenuType.GENERIC_9x6 && SkyblockClient.openMenu(mc, id, title)) info.cancel();
    }
}
