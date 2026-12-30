package com.theemeraldpig.skyblock;

import java.util.Locale;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Parts that go into a merged spawner. Saved by name, so don't rename them. */
public enum Addon {
    SPEED(Items.CLOCK, "Overclock", 5, "Spawns 12% more often each"),
    AMOUNT(Items.GHAST_TEAR, "Multiplier", 5, "Spawns 30% more mobs each"),
    DROPS(Items.RABBIT_FOOT, "Lucky Charm", 4, "Its mobs drop 25% more loot each"),
    XP(Items.EXPERIENCE_BOTTLE, "Wisdom Core", 4, "Its mobs give 50% more XP each"),
    RANGE(Items.SPYGLASS, "Range Tuner", 1, "Set how far away mobs spawn, 1 to 10 blocks"),
    STILL(Items.CHAIN, "Stasis Chip", 1, "Its mobs have no AI: they stand still"),
    UNBOUND(Items.NETHER_STAR, "Unbound Core", 1, "Ignores spawning rules: no player needed close by,",
        "no ground needed, and it works in tight spaces");

    public final Item icon;
    public final String title;
    public final int max;
    public final String[] about;

    Addon(Item icon, String title, int max, String... about) {
        this.icon = icon;
        this.title = title;
        this.max = max;
        this.about = about;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Addon byId(String id) {
        for (Addon a : values()) if (a.id().equals(id)) return a;
        return null;
    }
}
