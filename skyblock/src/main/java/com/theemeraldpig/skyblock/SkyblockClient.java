package com.theemeraldpig.skyblock;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public class SkyblockClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyMapping menu = KeyBindingHelper.registerKeyBinding(
            new KeyMapping("key.soloskyblock.menu", GLFW.GLFW_KEY_M, "key.categories.soloskyblock"));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menu.consumeClick()) {
                if (mc.player != null) mc.player.connection.sendCommand("menu");
            }
        });
    }
}
