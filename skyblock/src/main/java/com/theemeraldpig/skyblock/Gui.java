package com.theemeraldpig.skyblock;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A six-row chest screen whose slots are buttons. Items can never be taken out or put in. */
public class Gui extends ChestMenu {
    public static final int SIZE = 54;
    /** Hidden in the title, with the open tab behind it: tells SkyScreen that this chest is a menu. */
    static final String MARK = "ssb:";

    public record Click(boolean right, boolean shift) {}

    /** One screen of the menu. */
    public abstract static class Page {
        /** The trade this screen is a part of, if any. */
        Trade about;
        public abstract String title();
        public abstract void draw(Gui g);
        /** The tab this page belongs to; null stays on the one it was opened from. */
        String tab() { return null; }
        public void tick(Gui g) {}
        /** The player closed the menu or moved to another page. */
        public void closed(Gui g) {}
    }

    public final ServerPlayer player;
    private final SimpleContainer slots;
    private final Map<Integer, Consumer<Click>> buttons = new HashMap<>();
    private Page page;
    private String tab = "";

    private Gui(int id, Inventory inv, SimpleContainer slots, ServerPlayer player, Page page) {
        super(MenuType.GENERIC_9x6, id, inv, slots, 6);
        this.player = player;
        this.slots = slots;
        this.page = page;
        if (page.tab() != null) tab = page.tab();
        redraw();
    }

    public static void open(ServerPlayer player, Page page) {
        player.openMenu(new SimpleMenuProvider(
            (id, inv, p) -> new Gui(id, inv, new SimpleContainer(SIZE), player, page), title(player, page, page.tab() == null ? "" : page.tab())));
    }

    private static Component title(ServerPlayer player, Page page, String tab) {
        // The pack has the window as a letter as big as the chest, with others that move back over it.
        if (Guests.view(player) == Guests.View.PACK) {
            return Component.empty().append(Component.literal("\ue001\ue000\ue002").withStyle(s -> s.withFont(DungeonBlocks.id("menu")).withColor(0xFFFFFF)))
                .append(Component.literal(page.title().replace("§8", "§b")));
        }
        return Component.literal(page.title()).withStyle(s -> s.withInsertion(MARK + tab));
    }

    /** Changes page without closing the window, so the mouse stays where it is. */
    public void show(Page next) {
        Page old = page;
        page = next;
        if (next.tab() != null) tab = next.tab();
        old.closed(this);
        redraw();
        player.connection.send(new ClientboundOpenScreenPacket(containerId, getType(), title(player, next, tab)));
        sendAllDataToRemote();
    }

    public Page page() {
        return page;
    }

    public void redraw() {
        slots.clearContent();
        buttons.clear();
        page.draw(this);
    }

    public void set(int slot, ItemStack icon) {
        slots.setItem(slot, icon);
    }

    public void set(int slot, ItemStack icon, Consumer<Click> onClick) {
        slots.setItem(slot, icon);
        buttons.put(slot, onClick);
    }

    public void fill(int from, int to) {
        for (int i = from; i <= to; i++) if (slots.getItem(i).isEmpty()) set(i, Text.icon(Items.BLACK_STAINED_GLASS_PANE, "§r "));
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player p) {
        boolean normal = type == ClickType.PICKUP || type == ClickType.QUICK_MOVE;
        if (normal && slot >= 0 && slot < SIZE) {
            Click click = new Click(button == 1, type == ClickType.QUICK_MOVE);
            // Run after the click packet is finished with, because buttons may open other screens.
            SkyblockMod.later(() -> {
                Consumer<Click> action = buttons.get(slot);
                if (action == null || player.containerMenu != this) return;
                Sounds.click(player);
                action.accept(click);
            });
        }
        // The client guesses what a click does; undo its guess, offhand slot included.
        SkyblockMod.later(() -> {
            if (player.containerMenu == this) sendAllDataToRemote();
            if (type == ClickType.SWAP) player.inventoryMenu.sendAllDataToRemote();
        });
    }

    /** The tabs of SkyScreen. */
    @Override
    public boolean clickMenuButton(Player p, int id) {
        if (id < 0 || id >= Menus.TABS.size()) return false;
        SkyblockMod.later(() -> {
            if (player.containerMenu != this) return;
            Sounds.click(player);
            show(Menus.TABS.get(id).page().get());
        });
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player p, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player p) {
        return true;
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        page.closed(this);
    }
}
