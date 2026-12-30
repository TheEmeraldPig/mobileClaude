package com.theemeraldpig.skyblock;

import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ChestMenu;
import org.lwjgl.glfw.GLFW;

public class SkyblockClient implements ClientModInitializer {
    /** What each key does, as the command it sends; the menu comes first. */
    private static final List<String> COMMANDS = List.of("menu", "shop", "quests", "stats", "dungeon", "crates", "upgrades", "robots", "island menu", "island", "sellall", "daily", "forge");
    private static final int[] DEFAULTS = {GLFW.GLFW_KEY_M, GLFW.GLFW_KEY_B, GLFW.GLFW_KEY_J, GLFW.GLFW_KEY_K, GLFW.GLFW_KEY_G};
    static final List<KeyMapping> KEYS = Stream.iterate(0, i -> i < COMMANDS.size(), i -> i + 1).map(i -> new KeyMapping(
        "key.soloskyblock." + COMMANDS.get(i).replace(' ', '_'), i < DEFAULTS.length ? DEFAULTS[i] : GLFW.GLFW_KEY_UNKNOWN, "key.categories.soloskyblock")).toList();

    static void run(int key) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.connection.sendCommand(COMMANDS.get(key));
    }

    /** Shows one of our menus in its own window. Returns false for ordinary chests and when the resource pack is off. */
    public static boolean openMenu(Minecraft mc, int id, Component title) {
        String mark = title.getStyle().getInsertion();
        if (mark == null || !mark.startsWith(Gui.MARK) || mc.player == null || !SkyScreen.available()) return false;
        ChestMenu menu = ChestMenu.sixRows(id, mc.player.getInventory());
        mc.player.containerMenu = menu;
        mc.setScreen(new SkyScreen(menu, mc.player.getInventory(), title, mark.substring(Gui.MARK.length())));
        return true;
    }

    @Override
    public void onInitializeClient() {
        DungeonModels.init();
        KEYS.forEach(KeyBindingHelper::registerKeyBinding);
        // Listening is what tells a server that this player has the mod.
        ClientConfigurationNetworking.registerGlobalReceiver(Guests.Hello.TYPE, (payload, context) -> {});
        ClientPlayNetworking.registerGlobalReceiver(Recharge.TYPE, (payload, context) -> Recharge.fill(context.player()));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            for (int i = 0; i < KEYS.size(); i++) while (KEYS.get(i).consumeClick()) run(i);
        });
        ResourceManagerHelper.registerBuiltinResourcePack(ResourceLocation.fromNamespaceAndPath(SkyblockMod.ID, "skyblock_icons"),
            FabricLoader.getInstance().getModContainer(SkyblockMod.ID).orElseThrow(), Component.literal("Solo Skyblock Icons"), ResourcePackActivationType.DEFAULT_ENABLED);
        // Fabric turns the pack on only once, and Minecraft would forget that if no option is changed before quitting.
        ClientLifecycleEvents.CLIENT_STARTED.register(mc -> mc.options.save());
        // Every icon in the pack, or in one that adds to it.
        PreparableModelLoadingPlugin.register((resources, executor) -> java.util.concurrent.CompletableFuture.supplyAsync(() ->
            resources.listResources("models/item", f -> f.getNamespace().equals(SkyblockMod.ID) && f.getPath().endsWith(".json")).keySet().stream()
                .map(f -> f.withPath(p -> p.substring("models/".length(), p.length() - ".json".length()))).toList(), executor), (models, context) -> context.addModels(models));
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (!(screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen || screen instanceof PauseScreen p && p.showsPauseMenu())) return;
            // Only where the mod is on the other side as well.
            if (mc.getConnection() == null || mc.getConnection().getCommands().getRoot().getChild("quests") == null) return;
            Screens.getButtons(screen).add(Button.builder(Component.literal("Skyblock Menu"), b -> {
                screen.onClose();
                run(0);
            }).bounds(width / 2 - 50, 4, 100, 18).build());
        });
    }
}
