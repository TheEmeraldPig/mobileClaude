package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Screens that ask for something: an amount, a player or an item. */
final class Picker {
    private Picker() {}

    /** Left-click adds, right-click takes off. */
    static class Amount extends Gui.Page {
        private static final int[] SLOTS = {10, 12, 14, 16, 19, 21, 23, 25};
        private final String title;
        private final Currency currency;
        private final double max;
        private final DoubleFunction<String> what;
        private final BiConsumer<Gui, Double> done;
        private final Supplier<Gui.Page> back;
        double amount;

        /** What: a line that says what happens with this amount. */
        Amount(String title, Currency currency, double max, DoubleFunction<String> what, BiConsumer<Gui, Double> done, Supplier<Gui.Page> back) {
            this.title = title;
            this.currency = currency;
            this.max = Math.max(0, currency.round(max));
            this.what = what;
            this.done = done;
            this.back = back;
        }

        @Override
        public String title() {
            return "§8" + title;
        }

        private void set(Gui g, double to) {
            amount = currency.round(Math.clamp(to, 0, max));
            g.redraw();
        }

        @Override
        public void draw(Gui g) {
            ItemStack shown = Text.icon(Items.SUNFLOWER, currency.text(amount), what.apply(amount));
            g.set(4, currency == Currency.GEMS ? Text.look(shown, "gems") : shown);
            for (int i = 0; i < SLOTS.length; i++) {
                double step = Math.pow(10, i);
                String name = step < 1000 ? Text.number(step) : step < 1e6 ? Text.number(step / 1000) + "K" : Text.number(step / 1e6) + "M";
                g.set(SLOTS[i], Text.icon(Items.LIME_CONCRETE, "§a+" + name, "§eLeft-click§7: more", "§eRight-click§7: less"), c -> set(g, amount + (c.right() ? -step : step)));
            }
            g.set(37, Text.icon(Items.RED_CONCRETE, "§cBack to 0"), c -> set(g, 0));
            if (max < 1e12) g.set(39, Text.icon(Items.CHEST, "§6All of it", currency.text(max)), c -> set(g, max));
            g.set(43, Text.icon(Items.LIME_DYE, "§a§lDone", what.apply(amount)), c -> {
                if (amount > 0) done.accept(g, amount);
                else Sounds.no(g.player);
            });
            g.set(48, Text.icon(Items.OAK_DOOR, "§cBack"), c -> g.show(back.get()));
            g.set(50, Menus.balance(g.player));
            g.fill(0, Gui.SIZE - 1);
        }
    }

    /** Everybody online but yourself; with all, everybody who ever played. */
    static class Players extends Menus.ListPage<UUID> {
        private final String title, line;
        private final boolean all;
        private final BiConsumer<Gui, UUID> done;
        private final Supplier<Gui.Page> back;
        private List<UUID> ids = List.of();

        Players(String title, String line, boolean all, BiConsumer<Gui, UUID> done, Supplier<Gui.Page> back) {
            this.title = title;
            this.line = line;
            this.all = all;
            this.done = done;
            this.back = back;
        }

        @Override
        public String title() {
            return "§8" + title;
        }

        @Override
        public void draw(Gui g) {
            ids = new ArrayList<>(g.player.server.getPlayerList().getPlayers().stream().filter(p -> all || p != g.player).map(ServerPlayer::getUUID).toList());
            if (all) SkyData.get(g.player.server).players.forEach((id, d) -> {
                if (!ids.contains(id) && !d.name.isEmpty()) ids.add(id);
            });
            if (ids.isEmpty()) g.set(22, Text.icon(Items.BARRIER, "§7Nobody else is online"));
            super.draw(g);
        }

        @Override
        List<UUID> entries() {
            return ids;
        }

        @Override
        Gui.Page parent() {
            return back.get();
        }

        @Override
        void drawEntry(Gui g, int slot, UUID id) {
            SkyData data = SkyData.get(g.player.server);
            boolean online = g.player.server.getPlayerList().getPlayer(id) != null;
            PlayerData d = data.players.get(id);
            g.set(slot, Islands.head(data, id, online ? "§aOnline" : "§8Offline", all && d != null ? "§7" + Text.money(d.balance) + ", " + Currency.GEMS.text(d.gems) : null, "§e" + line), c -> done.accept(g, id));
        }

        @Override
        void drawExtra(Gui g) {
            if (all) Admin.extra(g);
        }
    }

    /** What you carry. The menu of players with the mod doesn't show the inventory itself. */
    static class Item extends Menus.ListPage<Integer> {
        private final String title;
        private final BiConsumer<Gui, Integer> done;
        private final Supplier<Gui.Page> back;
        private List<Integer> slots = List.of();

        Item(String title, BiConsumer<Gui, Integer> done, Supplier<Gui.Page> back) {
            this.title = title;
            this.done = done;
            this.back = back;
        }

        @Override
        public String title() {
            return "§8" + title;
        }

        @Override
        public void draw(Gui g) {
            slots = IntStream.range(0, 36).filter(i -> !g.player.getInventory().getItem(i).isEmpty()).boxed().toList();
            if (slots.isEmpty()) g.set(22, Text.icon(Items.BARRIER, "§7You carry nothing"));
            super.draw(g);
        }

        @Override
        List<Integer> entries() {
            return slots;
        }

        @Override
        Gui.Page parent() {
            return back.get();
        }

        @Override
        void drawEntry(Gui g, int slot, Integer from) {
            g.set(slot, Text.dress(g.player.getInventory().getItem(from).copy(), null, "§eClick to choose"), c -> done.accept(g, from));
        }
    }
}
