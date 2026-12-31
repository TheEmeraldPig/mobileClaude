package com.theemeraldpig.skyblock;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What players sell to each other: one shop for cash and one for gems. Offers stay while the seller is away. */
public final class PlayerShop {
    private PlayerShop() {}

    record Offer(UUID seller, ItemStack item, Currency currency, double price, int profile) {
        /** Whether it is from the profile that this player is playing. */
        boolean by(ServerPlayer p) {
            return seller.equals(p.getUUID()) && profile == PlayerData.of(p).profile;
        }

        CompoundTag save(HolderLookup.Provider registries) {
            CompoundTag t = new CompoundTag();
            t.putUUID("seller", seller);
            t.put("item", item.save(registries));
            t.putString("currency", currency.name());
            t.putDouble("price", price);
            t.putInt("profile", profile);
            return t;
        }

        static Offer load(CompoundTag t, HolderLookup.Provider registries) {
            return new Offer(t.getUUID("seller"), ItemStack.parse(registries, t.getCompound("item")).orElseThrow(() -> new IllegalArgumentException("unknown item")),
                Currency.valueOf(t.getString("currency")), t.getDouble("price"), t.getInt("profile"));
        }
    }

    /** Offers the stack in this slot. */
    static boolean sell(ServerPlayer p, int slot, Currency currency, double price) {
        SkyData data = SkyData.get(p.server);
        ItemStack s = p.getInventory().getItem(slot);
        price = currency.round(price);
        if (s.isEmpty() || !(price > 0)) {
            Text.send(p, s.isEmpty() ? "§cHold what you want to sell." : "§cThat price is too low.");
            return false;
        }
        if (data.offers.stream().filter(o -> o.by(p)).count() >= Config.general.maxListings) {
            Text.send(p, "§cYou can offer " + Config.general.maxListings + " things at once.");
            return false;
        }
        data.offers.addFirst(new Offer(p.getUUID(), s.copy(), currency, price, PlayerData.of(p).profile));
        p.getInventory().setItem(slot, ItemStack.EMPTY);
        Text.send(p, "Offering §f" + s.getCount() + "x " + s.getHoverName().getString() + "§7 for " + currency.text(price));
        Sounds.coin(p);
        return true;
    }

    /** Buys it, or takes back what you offer yourself. */
    static void take(ServerPlayer p, Offer o) {
        SkyData data = SkyData.get(p.server);
        String name = o.item.getCount() + "x " + o.item.getHoverName().getString();
        boolean mine = o.by(p);
        if (!data.offers.contains(o)) {
            Text.send(p, "§cSomeone was faster.");
            return;
        }
        if (!mine && !o.currency.charge(p, o.price)) return;
        data.offers.remove(o);
        p.getInventory().placeItemBackInInventory(o.item.copy());
        Sounds.coin(p);
        if (mine) {
            Text.send(p, "Took back §f" + name);
            return;
        }
        PlayerData seller = data.players.get(o.seller);
        if (seller != null && o.currency == Currency.GEMS) seller.gems += Math.round(o.price);
        else if (seller != null) Profiles.with(seller, o.profile, x -> o.currency.pay(x, o.price));
        Text.send(p, "Bought §f" + name + "§7 for " + o.currency.text(o.price));
        Currency.tell(p.server, o.seller, "§f" + p.getScoreboardName() + "§7 bought your §f" + name + "§7 for " + o.currency.text(o.price));
    }

    static class ShopPage extends Menus.ListPage<Offer> {
        private final Currency currency;
        private boolean mine;
        private Offer sure;
        private List<Offer> shown = List.of();

        ShopPage(Currency currency) {
            this.currency = currency;
        }

        @Override
        public String title() {
            return currency == Currency.CASH ? "§8Player Shop" : "§8Gem Shop";
        }

        @Override
        String tab() {
            return "shop";
        }

        private List<Offer> find(Gui g) {
            return SkyData.get(g.player.server).offers.stream().filter(o -> o.currency == currency && (!mine || o.by(g.player))).toList();
        }

        @Override
        public void draw(Gui g) {
            shown = find(g);
            if (shown.isEmpty()) g.set(22, Text.icon(Items.BARRIER, "§7Nothing for sale yet", "§7Be the first!"));
            super.draw(g);
        }

        @Override
        public void tick(Gui g) {
            if (g.player.tickCount % 20 == 0 && !find(g).equals(shown)) g.redraw();
        }

        @Override
        List<Offer> entries() {
            return shown;
        }

        @Override
        Gui.Page parent() {
            return new Social.CommunityPage();
        }

        @Override
        void drawEntry(Gui g, int slot, Offer o) {
            boolean own = o.by(g.player), op = Admin.allowed(g.player);
            ItemStack icon = Text.dress(o.item.copy(), null, "", "§7Price: " + o.currency.text(o.price), "§7Seller: §f" + Islands.name(SkyData.get(g.player.server), o.seller),
                own ? "§eClick to take it back" : o == sure ? "§a§lClick again to buy" : "§eClick to buy", op && !own ? "§cRight-click: take it out of the shop (operator)" : null);
            g.set(slot, o == sure ? Text.glint(icon) : icon, c -> {
                if (c.right() && op && !own) {
                    if (SkyData.get(g.player.server).offers.remove(o)) {
                        g.player.getInventory().placeItemBackInInventory(o.item.copy());
                        Currency.tell(g.player.server, o.seller, "§cAn operator took your §f" + o.item.getHoverName().getString() + "§c out of the shop.");
                    }
                } else if (own || o == sure) take(g.player, o);
                sure = own || o == sure ? null : o;
                g.redraw();
            });
        }

        @Override
        void drawExtra(Gui g) {
            g.set(46, Text.icon(Items.CHEST, mine ? "§eShow everything" : "§eShow only mine"), c -> {
                mine = !mine;
                g.redraw();
            });
            g.set(49, Text.icon(Items.LIME_CONCRETE, "§a§lSell something", "§7Choose an item and your price"), c -> g.show(new Picker.Item("What do you sell?", (x, slot) -> {
                ItemStack s = g.player.getInventory().getItem(slot).copy();
                g.show(new Picker.Amount("Your price", currency, 1e12, a -> "§7For all §f" + s.getCount() + "x " + s.getHoverName().getString(), (y, price) -> {
                    if (ItemStack.matches(s, g.player.getInventory().getItem(slot))) sell(g.player, slot, currency, price);
                    g.show(new ShopPage(currency));
                }, () -> new ShopPage(currency)));
            }, () -> new ShopPage(currency))));
            Currency other = currency == Currency.CASH ? Currency.GEMS : Currency.CASH;
            g.set(52, Text.look(Text.icon(Items.EMERALD, other == Currency.CASH ? "§aTo the cash shop" : "§dTo the gem shop"), other == Currency.CASH ? "pshop" : "gems"), c -> g.show(new ShopPage(other)));
        }
    }
}
