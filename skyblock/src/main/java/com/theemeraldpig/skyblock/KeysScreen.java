package com.theemeraldpig.skyblock;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Arrays;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Changes the mod's keys. They are ordinary Minecraft keys, so they show up in its own controls screen too. */
public class KeysScreen extends Screen {
    private final Screen parent;
    private KeyMapping waiting;

    public KeysScreen(Screen parent) {
        super(Component.literal("Skyblock Keys"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int n = SkyblockClient.KEYS.size(), rows = (n + 1) / 2, top = 52;
        for (int i = 0; i < n; i++) {
            KeyMapping k = SkyblockClient.KEYS.get(i);
            addRenderableWidget(Button.builder(label(k), b -> {
                waiting = k;
                rebuildWidgets();
            }).bounds(width / 2 - 154 + i % 2 * 156, top + i / 2 * 22, 152, 20).build());
        }
        int y = top + rows * 22 + 8;
        addRenderableWidget(Button.builder(Component.literal("Reset all"), b -> {
            SkyblockClient.KEYS.forEach(k -> k.setKey(k.getDefaultKey()));
            save();
        }).bounds(width / 2 - 154, y, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Minecraft keys"), b -> minecraft.setScreen(new KeyBindsScreen(this, minecraft.options)))
            .bounds(width / 2 - 50, y, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(width / 2 + 54, y, 100, 20).build());
    }

    private Component label(KeyMapping k) {
        String key = k.isUnbound() ? "§8none" : k.getTranslatedKeyMessage().getString();
        boolean clash = !k.isUnbound() && Arrays.stream(minecraft.options.keyMappings).anyMatch(o -> o != k && o.same(k));
        return Component.literal(Component.translatable(k.getName()).getString() + ": " + (k == waiting ? "§e> press a key <" : (clash ? "§c" : "§b") + key));
    }

    private void bind(InputConstants.Key key) {
        waiting.setKey(key);
        save();
    }

    private void save() {
        waiting = null;
        KeyMapping.resetMapping();
        minecraft.options.save();
        rebuildWidgets();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (waiting == null) return super.keyPressed(key, scan, mods);
        bind(key == GLFW.GLFW_KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.getKey(key, scan));
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (waiting == null) return super.mouseClicked(x, y, button);
        bind(InputConstants.Type.MOUSE.getOrCreate(button));
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        g.drawCenteredString(font, title, width / 2, 18, 0xFF7FD8FF);
        g.drawCenteredString(font, "Click one, then press the new key. Escape removes it. §cRed§7 is used twice.", width / 2, 34, 0xFFA8A8A8);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
