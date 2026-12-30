package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Two players swap things. What they offer stays in their inventory until both agree, so nothing can get lost;
 * if something is missing by then, nothing happens.
 */
final class Trade {
    private static final int MAX = 12;
    private static final Map<UUID, UUID> REQUESTS = new HashMap<>();

    static final class Side {
        final ServerPlayer p;
        /** Inventory slot, and what was in it. */
        final Map<Integer, ItemStack> items = new LinkedHashMap<>();
        final Map<Currency, Double> money = new HashMap<>();
        boolean ready;

        Side(ServerPlayer p) {
            this.p = p;
        }

        double money(Currency c) {
            return money.getOrDefault(c, 0.0);
        }

        boolean valid() {
            for (Currency c : Currency.values()) if (c.of(PlayerData.of(p)) + 1e-6 < money(c)) return false;
            return items.entrySet().stream().allMatch(e -> ItemStack.matches(p.getInventory().getItem(e.getKey()), e.getValue()));
        }

        boolean here(Trade t) {
            return !p.hasDisconnected() && p.isAlive() && p.containerMenu instanceof Gui g && g.page().about == t;
        }
    }

    final Side a, b;
    int version, changedAt;
    boolean over;

    Trade(ServerPlayer a, ServerPlayer b) {
        this.a = new Side(a);
        this.b = new Side(b);
        changedAt = a.server.getTickCount();
    }

    static void forget(UUID id) {
        REQUESTS.remove(id);
        REQUESTS.values().remove(id);
    }

    static void ask(ServerPlayer p, ServerPlayer to) {
        if (p == to) return;
        if (to.getUUID().equals(REQUESTS.get(p.getUUID()))) {
            accept(p);
            return;
        }
        REQUESTS.put(to.getUUID(), p.getUUID());
        Text.send(p, "Asked §f" + to.getScoreboardName() + "§7 to trade.");
        Text.send(to, "§f" + p.getScoreboardName() + "§7 wants to trade with you.", "trade accept");
        Sounds.coin(to);
    }

    static void accept(ServerPlayer p) {
        UUID id = REQUESTS.remove(p.getUUID());
        ServerPlayer from = id == null ? null : p.server.getPlayerList().getPlayer(id);
        if (from == null) {
            Text.send(p, "§cNobody is asking to trade with you.");
            return;
        }
        Trade t = new Trade(from, p);
        Gui.open(from, t.page(t.a));
        Gui.open(p, t.page(t.b));
    }

    Gui.Page page(Side s) {
        return about(new TradePage(this, s));
    }

    private Gui.Page about(Gui.Page page) {
        page.about = this;
        return page;
    }

    void changed() {
        a.ready = b.ready = false;
        changedAt = a.p.server.getTickCount();
        version++;
    }

    void ready(Side s) {
        if (!s.ready && s.p.server.getTickCount() - changedAt < 30) {
            Text.send(s.p, "§cSomething just changed. Look again first.");
            Sounds.no(s.p);
            return;
        }
        s.ready = !s.ready;
        version++;
        if (a.ready && b.ready) finish();
    }

    void finish() {
        if (over) return;
        if (!a.valid() || !b.valid()) {
            stop("§cThe trade was stopped: something that was offered is gone.");
            return;
        }
        over = true;
        // Everything is taken before anything is given, or a full inventory could put things in a slot that is still to be emptied.
        List<ItemStack> fromA = take(a), fromB = take(b);
        for (Currency c : Currency.values()) {
            double net = b.money(c) - a.money(c);
            c.pay(PlayerData.of(a.p), net);
            c.pay(PlayerData.of(b.p), -net);
        }
        fromB.forEach(a.p.getInventory()::placeItemBackInInventory);
        fromA.forEach(b.p.getInventory()::placeItemBackInInventory);
        for (Side s : List.of(a, b)) {
            if (s.here(this)) s.p.closeContainer();
            Text.send(s.p, "§aTraded with §f" + (s == a ? b : a).p.getScoreboardName() + "§a.");
            Sounds.levelUp(s.p);
        }
    }

    private static List<ItemStack> take(Side s) {
        List<ItemStack> all = new ArrayList<>();
        for (int slot : s.items.keySet()) all.add(s.p.getInventory().removeItemNoUpdate(slot));
        return all;
    }

    void stop(String why) {
        if (over) return;
        over = true;
        for (Side s : List.of(a, b)) {
            if (s.here(this)) s.p.closeContainer();
            if (!s.p.hasDisconnected()) Text.send(s.p, why);
        }
    }

    static final class TradePage extends Gui.Page {
        private final Trade t;
        private final Side me, other;
        private int seen = -1;

        TradePage(Trade t, Side me) {
            this.t = t;
            this.me = me;
            other = me == t.a ? t.b : t.a;
        }

        @Override
        public String title() {
            return "§8Trade with " + other.p.getScoreboardName();
        }

        @Override
        public void tick(Gui g) {
            if (!t.over && !other.here(t)) t.stop("§cThe trade was called off.");
            else if (seen != t.version) g.redraw();
        }

        @Override
        public void draw(Gui g) {
            seen = t.version;
            SkyData data = SkyData.get(g.player.server);
            for (Side s : List.of(me, other)) {
                int left = s == me ? 0 : 5, i = 0;
                g.set(left + 1, Islands.head(data, s.p.getUUID(), s == me ? "§7You give:" : "§7You get:"));
                for (Map.Entry<Integer, ItemStack> e : s.items.entrySet()) {
                    int slot = 9 + left + i % 4 + i / 4 * 9;
                    i++;
                    if (s == other) g.set(slot, e.getValue().copy());
                    else g.set(slot, Text.dress(e.getValue().copy(), null, "§eClick to keep it"), c -> {
                        me.items.remove(e.getKey());
                        t.changed();
                    });
                }
                for (Currency c : Currency.values()) {
                    ItemStack icon = Text.look(Text.icon(Items.SUNFLOWER, c.text(s.money(c)), s == me ? "§eClick to change" : null), c == Currency.CASH ? "coins" : "gems");
                    int slot = 36 + left + 2 * c.ordinal();
                    if (s == other) g.set(slot, icon);
                    else g.set(slot, icon, x -> g.show(t.about(new Picker.Amount("You give", c, c.of(PlayerData.of(me.p)), n -> "§7To §f" + other.p.getScoreboardName(), (y, n) -> money(g, c, n), () -> {
                        if (me.money(c) > 0) {
                            me.money.remove(c);
                            t.changed();
                        }
                        return t.page(me);
                    }))));
                }
            }
            g.set(45, Text.icon(Items.LIME_CONCRETE, "§a§lAdd an item"), c -> {
                if (me.items.size() < MAX) g.show(t.about(new Picker.Item("What do you give?", (x, slot) -> {
                    me.items.put(slot, me.p.getInventory().getItem(slot).copy());
                    t.changed();
                    g.show(t.page(me));
                }, () -> t.page(me))));
            });
            g.set(47, Text.icon(me.ready ? Items.LIME_DYE : Items.IRON_BARS, me.ready ? "§aYou agree" : "§e§lAgree", "§7The swap happens when both agree.", "§7Any change takes it back."), c -> t.ready(me));
            g.set(51, Text.icon(other.ready ? Items.LIME_DYE : Items.IRON_BARS, other.ready ? "§aThey agree" : "§7They haven't agreed yet"));
            g.set(49, Text.icon(Items.OAK_DOOR, "§cCall it off"), c -> t.stop("§cThe trade was called off."));
            g.set(53, Menus.balance(g.player));
            g.fill(0, Gui.SIZE - 1);
        }

        private void money(Gui g, Currency c, double n) {
            me.money.put(c, n);
            t.changed();
            g.show(t.page(me));
        }
    }
}
