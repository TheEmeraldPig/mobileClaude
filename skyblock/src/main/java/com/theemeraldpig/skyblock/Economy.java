package com.theemeraldpig.skyblock;

import java.util.function.IntFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class Economy {
    private Economy() {}

    public static double multiplier(ServerPlayer p) {
        PlayerData d = PlayerData.of(p);
        return (1 + 0.05 * SkyData.get(p.server).upgrade(Upgrade.SELL_BONUS)) * (d.boostTicks > 0 ? d.boostMult : 1);
    }

    /** Damaged, enchanted, renamed and special items are never sold by accident. */
    public static boolean sellable(ItemStack s) {
        return !s.isEmpty() && s.getComponentsPatch().isEmpty() && Config.sellPrice(s.getItem()) > 0;
    }

    /** Sells from the player's main inventory: at most max of one item, or everything when only is null. */
    public static void sellInventory(ServerPlayer p, Item only, int max) {
        sell(p, p.getInventory()::getItem, 36, only, max);
        p.containerMenu.broadcastChanges();
    }

    public static void sellContainer(ServerPlayer p, Container c) {
        sell(p, c::getItem, c.getContainerSize(), null, Integer.MAX_VALUE);
        c.setChanged();
    }

    private static void sell(ServerPlayer p, IntFunction<ItemStack> slots, int size, Item only, int max) {
        double total = 0, mult = multiplier(p);
        SkyData data = SkyData.get(p.server);
        int sold = 0;
        for (int i = 0; i < size && sold < max; i++) {
            ItemStack s = slots.apply(i);
            if (!sellable(s) || only != null && !s.is(only)) continue;
            int n = Math.min(s.getCount(), max - sold);
            total += Market.sold(data, s.getItem(), n) * mult;
            sold += n;
            s.shrink(n);
        }
        if (sold == 0) {
            Text.send(p, "§cNothing to sell.");
            Sounds.no(p);
            return;
        }
        earn(p, total);
        Text.send(p, "Sold §f" + sold + "x " + (only == null ? "items" : only.getDescription().getString()) + "§7 for §a" + Text.money(total)
            + (mult > 1.001 ? " §8(x" + String.format(java.util.Locale.ROOT, "%.2f", mult) + ")" : ""));
        Sounds.coin(p);
    }

    public static void earn(ServerPlayer p, double amount) {
        PlayerData d = PlayerData.of(p);
        d.pay(amount);
        d.count(p, "earned", Math.max(1, Math.round(amount)));
    }

    /** Takes the money, or tells the player what they are missing. */
    public static boolean charge(ServerPlayer p, double price) {
        PlayerData d = PlayerData.of(p);
        if (d.take(price)) return true;
        Text.send(p, "§cYou need " + Text.money(price - d.balance) + " more.");
        Sounds.no(p);
        return false;
    }

    static ItemStack item(ServerPlayer p, Config.ShopItem entry) {
        if (entry.special != null) return Special.byId(entry.special, p.registryAccess());
        return entry.spawner != null ? Special.spawner(entry.spawner, 1) : new ItemStack(Text.item(entry.item));
    }

    public static void buy(ServerPlayer p, Config.ShopItem entry, int count) {
        double price = Market.buy(SkyData.get(p.server), entry) * count;
        if (entry.buy <= 0 || !charge(p, price)) return;
        ItemStack one = item(p, entry);
        String name = one.getHoverName().getString();
        give(p, one, count);
        Text.send(p, "Bought §f" + count + "x " + name + "§7 for §c" + Text.money(price));
        Sounds.coin(p);
    }

    /** Gives any number of an item; what doesn't fit is dropped at the player's feet. */
    public static void give(ServerPlayer p, ItemStack one, int count) {
        while (count > 0) {
            int n = Math.min(count, one.getMaxStackSize());
            p.getInventory().placeItemBackInInventory(one.copyWithCount(n));
            count -= n;
        }
    }
}
