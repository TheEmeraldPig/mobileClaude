package com.theemeraldpig.skyblock;

import java.util.Locale;
import net.minecraft.world.item.Item;

/**
 * Prices that follow what is sold: every stack sold makes that item cheaper and everything else the shop takes dearer.
 * Things the shop doesn't take keep their price: they could only ever go up.
 */
public final class Market {
    static final double LOWEST = 0.01;

    private Market() {}

    /** What the prices in the config are multiplied by. Never so low that the item sells for less than a cent. */
    static double factor(SkyData d, Config.ShopItem i) {
        if (i.sell <= 0 || i.item == null) return 1;
        return Math.max(LOWEST / i.sell, 1 + d.marketRise + d.market.getOrDefault(i.item, 0.0));
    }

    /** Moves together with the sell price, so buying something to sell it again never pays. */
    static double buy(SkyData d, Config.ShopItem i) {
        return i.buy * factor(d, i);
    }

    /** Before the player's bonuses. */
    static double sell(SkyData d, Config.ShopItem i) {
        return i.sell <= 0 ? 0 : i.sell * factor(d, i);
    }

    /** Sells n of an item and moves all prices. The price drops with each one, also within one sale. Returns what they are worth. */
    static double sold(SkyData d, Item item, int n) {
        Config.ShopItem i = Config.shopItem(item);
        if (i == null || i.sell <= 0) return 0;
        double stack = item.getDefaultMaxStackSize(), f = factor(d, i), lowest = LOWEST / i.sell, total = 0;
        double step = Math.pow(1 - Math.clamp(Config.general.marketDrop, 0, 99) / 100, 1 / stack);
        for (int k = 0; k < n; k++) {
            total += i.sell * f;
            f = Math.max(lowest, f * step);
        }
        // Saved as the distance to the common rise, so that one number moves every other item.
        d.marketRise += Math.max(0, Config.general.marketRise) / 100 * n / stack;
        d.market.put(i.item, f - 1 - d.marketRise);
        return total;
    }

    /** How far the price is from normal, for the shop. */
    static String trend(SkyData d, Config.ShopItem i) {
        double change = (factor(d, i) - 1) * 100;
        return Math.abs(change) < 0.05 ? "" : String.format(Locale.ROOT, change > 0 ? " §a▲ %.1f%%" : " §c▼ %.1f%%", Math.abs(change));
    }
}
