package com.theemeraldpig.skyblock;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The menu as a wide window with tabs. The server only knows a chest with buttons (Gui); this draws the same
 * slots differently. Without the resource pack, or without this mod, the menu is that chest.
 */
public class SkyScreen extends AbstractContainerScreen<ChestMenu> {
    private static final int TAB_W = 78, TAB_H = 16, CELL_W = 24, CELL_H = 27, LEFT = TAB_W + 14, TOP = 27;
    private static final Menus.Tab KEYS = new Menus.Tab("controls", Items.STONE_BUTTON, "Keys", null);
    private final String tab;

    /** Hides the empty parts of the menu and the player's own slots. */
    private static class Cell extends Slot {
        private final boolean button;

        Cell(Slot old, int x, int y, boolean button) {
            super(old.container, old.getContainerSlot(), x, y);
            this.button = button;
            index = old.index;
        }

        @Override
        public boolean isActive() {
            String look = Text.look(getItem());
            return button && hasItem() && !look.equals("filler") && !look.equals("wallet") && !look.startsWith("line_");
        }

        @Override
        public boolean isHighlightable() {
            return false;
        }
    }

    public SkyScreen(ChestMenu menu, Inventory inventory, Component title, String tab) {
        super(menu, inventory, Component.literal(title.getString().replaceAll("§.", "")));
        this.tab = tab;
        imageWidth = LEFT + 9 * CELL_W + 6;
        imageHeight = TOP + 6 * CELL_H + 6;
        for (int i = 0; i < menu.slots.size(); i++) {
            menu.slots.set(i, new Cell(menu.slots.get(i), LEFT + i % 9 * CELL_W + 4, TOP + i / 9 * CELL_H + 5, i < Gui.SIZE));
        }
    }

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(SkyblockMod.ID, name);
    }

    static boolean available() {
        return Minecraft.getInstance().getResourceManager().getResource(sprite("textures/gui/sprites/panel.png")).isPresent();
    }

    /** The tab at this spot, Menus.TABS.size() for the key settings, or -1. */
    private int tabAt(double x, double y) {
        double dx = x - leftPos - 7, dy = y - topPos - 7;
        return dx >= 0 && dx < TAB_W && dy >= 0 && dy < (Menus.TABS.size() + 1) * TAB_H ? (int) (dy / TAB_H) : -1;
    }

    @Override
    protected boolean isHovering(int x, int y, int w, int h, double mx, double my) {
        return super.isHovering(x - 3, y - 4, w + 6, h + 8, mx, my);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        renderTooltip(g, mx, my);
    }

    @Override
    protected void renderBg(GuiGraphics g, float delta, int mx, int my) {
        g.blitSprite(sprite("panel"), leftPos, topPos, imageWidth, imageHeight);
        for (int i = 0; i <= Menus.TABS.size(); i++) {
            Menus.Tab t = i < Menus.TABS.size() ? Menus.TABS.get(i) : KEYS;
            int x = leftPos + 7, y = topPos + 7 + i * TAB_H;
            boolean on = t.id().equals(tab) || tabAt(mx, my) == i;
            g.blitSprite(sprite(on ? "tab_on" : "tab"), x, y, TAB_W, TAB_H - 1);
            g.pose().pushPose();
            g.pose().translate(x + 3, y + 1.5, 0);
            g.pose().scale(0.75f, 0.75f, 1);
            g.renderItem(t.icon(), 0, 0);
            g.pose().popPose();
            g.drawString(font, t.title(), x + 18, y + 4, on ? 0xFFFFFFFF : 0xFFA8BCDC, false);
        }
        for (int i = 0; i < Gui.SIZE; i++) {
            Slot s = menu.slots.get(i);
            ItemStack item = s.getItem();
            String look = Text.look(item), frame = Text.tag(item, "frame");
            int x = leftPos + s.x, y = topPos + s.y;
            if (look.startsWith("line_")) line(g, x + 8, y + 8, Integer.parseInt(look.substring(5)));
            if (!s.isActive()) continue;
            g.blitSprite(sprite(s == hoveredSlot ? "cell_hover" : frame.isEmpty() ? "cell" : "node_" + frame), x - 3, y - 3, 22, 22);
        }
    }

    /** A small name below a button that has room for it. */
    private void label(GuiGraphics g, int i) {
        Slot s = menu.slots.get(i);
        String frame = Text.tag(s.getItem(), "frame");
        if (!s.isActive() || !frame.isEmpty() && !frame.equals("on")) return;
        if (i % 9 > 0 && menu.slots.get(i - 1).isActive() || i % 9 < 8 && menu.slots.get(i + 1).isActive()) return;
        String name = font.plainSubstrByWidth(s.getItem().getHoverName().getString().replaceAll("§.", ""), 92);
        g.pose().pushPose();
        g.pose().translate(s.x + 8, s.y + 19.5, 0);
        g.pose().scale(0.5f, 0.5f, 1);
        g.drawString(font, name, -font.width(name) / 2, 0, 0xFFC4D4EE, false);
        g.pose().popPose();
    }

    @Override
    protected void renderSlot(GuiGraphics g, Slot s) {
        super.renderSlot(g, s);
        // Dims what is still locked.
        if (s.isActive() && Text.tag(s.getItem(), "frame").equals("locked")) g.fill(s.x - 1, s.y - 1, s.x + 17, s.y + 17, 250, 0xB0181A24);
    }

    /** Reaches a little over the edge of the cell, up to the frame of the next one. */
    private static void line(GuiGraphics g, int x, int y, int mask) {
        int color = (mask & 16) != 0 ? 0xFF6EDC64 : 0xFF46506A;
        if ((mask & 1) != 0) g.fill(x - 14, y - 1, x + 1, y + 1, color);
        if ((mask & 2) != 0) g.fill(x - 1, y - 1, x + 14, y + 1, color);
        if ((mask & 4) != 0) g.fill(x - 1, y - 17, x + 1, y + 1, color);
        if ((mask & 8) != 0) g.fill(x - 1, y - 1, x + 1, y + 17, color);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, LEFT + 2, 10, 0xFF7FD8FF, false);
        for (int i = 0; i < Gui.SIZE; i++) {
            ItemStack s = menu.slots.get(i).getItem();
            label(g, i);
            if (!Text.look(s).equals("wallet")) continue;
            Component money = s.getHoverName();
            g.drawString(font, money, imageWidth - 10 - font.width(money), 10, 0xFFFFFFFF, false);
        }
        g.fill(LEFT, 21, imageWidth - 8, 22, 0xFF26406C);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        int at = tabAt(x, y);
        if (at < 0) return super.mouseClicked(x, y, button);
        if (at == Menus.TABS.size()) minecraft.setScreen(new KeysScreen(null));
        else minecraft.gameMode.handleInventoryButtonClick(menu.containerId, at);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        for (int i = 0; i < SkyblockClient.KEYS.size(); i++) {
            if (!SkyblockClient.KEYS.get(i).matches(key, scan)) continue;
            // The menu key also closes the menu.
            if (i == 0) onClose();
            else SkyblockClient.run(i);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
