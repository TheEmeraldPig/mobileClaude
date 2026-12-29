package com.theemeraldpig.skyblock;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Builds the mod's own items. They are vanilla items with a name and a hidden tag. */
public final class Special {
    private Special() {}

    public static ItemStack spawner(String mob, int count) {
        ItemStack s = Text.tag(new ItemStack(Items.SPAWNER, count), "spawner", mob);
        return Text.dress(s, "§e" + Text.entityName(mob) + " Spawner",
            "§7Place it on or near the same kind", "§7of spawner to §fmerge§7 them.");
    }

    public static ItemStack key(Config.Crate crate, int count) {
        ItemStack s = Text.tag(new ItemStack(Items.TRIPWIRE_HOOK, count), "key", crate.id);
        return Text.glint(Text.dress(s, crate.color + "§l" + crate.name + " Key",
            "§7Right-click to open a " + crate.color + crate.name + " Crate"));
    }

    public static ItemStack crate(Config.Crate crate) {
        ItemStack s = Text.tag(new ItemStack(Items.ENDER_CHEST), "crate", crate.id);
        return Text.glint(Text.dress(s, crate.title(), "§7Place it on your island, then", "§7right-click it to open it with a key."));
    }

    public static ItemStack wand() {
        ItemStack s = Text.tag(new ItemStack(Items.BLAZE_ROD), "wand", "sell");
        return Text.glint(Text.dress(s, "§6§lSell Wand", "§7Right-click a chest to sell", "§7everything inside it."));
    }
}
