package com.theemeraldpig.skyblock;

import java.util.Locale;
import java.util.function.IntFunction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Island upgrades. They belong to the island, not to one player. */
public enum Upgrade {
    GENERATOR(Items.DIAMOND_ORE, "Ore Generator", 8, 500, 3.2, "Your cobblestone generator makes better ores", l -> OreGenerator.describe(l)),
    SPAWNER_SPEED(Items.SPAWNER, "Spawner Speed", 10, 3000, 1.9, "Spawners work faster", l -> "+" + Math.round(100 / (1 - 0.06 * l) - 100) + "% speed"),
    REAPER(Items.NETHERITE_SWORD, "Reaper", 10, 4000, 2.0, "Kill more of a mob stack with each blow", l -> (1 + 2 * l) + " mobs per kill"),
    SELL_BONUS(Items.GOLD_INGOT, "Sell Bonus", 10, 5000, 2.0, "Everything sells for more", l -> "+" + 5 * l + "% sell price"),
    CROPS(Items.WHEAT, "Crop Growth", 5, 2000, 2.5, "Crops near you grow faster", l -> "+" + 50 * l + "% growth"),
    KEY_LUCK(Items.TRIPWIRE_HOOK, "Crate Luck", 5, 7500, 2.5, "Find more crates while you play", l -> "+" + 25 * l + "% crate chance");

    public final Item icon;
    public final String title;
    public final int max;
    private final double base, growth;
    public final String about;
    public final IntFunction<String> effect;

    Upgrade(Item icon, String title, int max, double base, double growth, String about, IntFunction<String> effect) {
        this.icon = icon;
        this.title = title;
        this.max = max;
        this.base = base;
        this.growth = growth;
        this.about = about;
        this.effect = effect;
    }

    /** Price of going from this level to the next, rounded to two leading digits. */
    public double cost(int level) {
        return Double.parseDouble(String.format(Locale.ROOT, "%.1e", base * Math.pow(growth, level)));
    }
}
