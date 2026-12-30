package com.theemeraldpig.skyblock;

import java.util.Arrays;
import net.minecraft.core.RegistryAccess;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Builds the mod's own items. They are vanilla items with a name and a hidden tag. */
public final class Special {
    private Special() {}

    /**
     * Items named in the shop and in crates: addon:NAME, robot:KIND, book:ENCHANTMENT:LEVEL,
     * relic:NAME, core:THEME, gear:KIND:THEME:TIER:RANK (tiers 0-5, ranks 0-5), loot:TIER:RANK, mystery_book, scroll, repair_kit and elixir.
     */
    public static boolean exists(String id) {
        if (id == null) return false;
        String[] w = id.split(":");
        return switch (w[0]) {
            case "addon" -> w.length == 2 && Addon.byId(w[1]) != null;
            case "robot" -> w.length == 2 && Robot.Kind.byId(w[1]) != null;
            case "book" -> w.length == 3 && Enchants.IDS.contains(w[1]) && w[2].matches("[1-9]");
            case "relic" -> w.length == 2 && Relic.byId(w[1]) != null;
            case "loot" -> w.length == 3 && w[1].matches("[0-5]") && w[2].matches("[0-5]");
            case "core" -> w.length == 2 && Theme.byId(w[1]) != null;
            case "gear" -> w.length == 5 && Gear.Kind.byId(w[1]) != null && Theme.byId(w[2]) != null && w[3].matches("[0-5]") && w[4].matches("[0-5]");
            case "mystery_book", "scroll", "repair_kit", "elixir" -> w.length == 1;
            default -> false;
        };
    }

    public static ItemStack byId(String id, RegistryAccess registries) {
        String[] w = id.split(":");
        return switch (w[0]) {
            case "addon" -> addon(Addon.byId(w[1]));
            case "robot" -> robot(Robot.Kind.byId(w[1]), 1);
            case "book" -> Enchants.book(registries, w[1], Integer.parseInt(w[2]));
            case "relic" -> Relic.byId(w[1]).stack(registries);
            case "loot" -> {
                RandomSource r = RandomSource.create();
                yield Gear.make(r, Gear.Kind.values()[r.nextInt(Gear.Kind.values().length)], Theme.values()[r.nextInt(Theme.values().length)],
                    Gear.Tier.values()[Integer.parseInt(w[1])], Integer.parseInt(w[2]));
            }
            case "core" -> Gear.core(Theme.byId(w[1]));
            case "gear" -> Gear.make(RandomSource.create(), Gear.Kind.byId(w[1]), Theme.byId(w[2]), Gear.Tier.values()[Integer.parseInt(w[3])], Integer.parseInt(w[4]));
            case "elixir" -> consumable(new ItemStack(Items.DRAGON_BREATH), id, "§b§lElixir of Growth", "§7Right-click for §b500 XP");
            case "mystery_book" -> consumable(new ItemStack(Items.BOOK), id, "§d§lMystery Enchant Book",
                "§7Right-click for a random", "§7skyblock enchantment");
            case "scroll" -> consumable(new ItemStack(Items.PAPER), id, "§6§lOvercharge Scroll",
                "§7Put gear in your other hand and", "§7right-click: one of its enchantments",
                "§7goes up a level, even past the", "§7normal limit (up to 3 extra)");
            default -> consumable(new ItemStack(Items.PRISMARINE_CRYSTALS), id, "§b§lRepair Kit",
                "§7Put gear in your other hand and", "§7right-click to repair it fully");
        };
    }

    private static ItemStack consumable(ItemStack s, String id, String name, String... lore) {
        return Text.glint(Text.dress(Text.tag(s, "use", id), name, lore));
    }

    public static ItemStack addon(Addon a) {
        ItemStack s = Text.tag(new ItemStack(a.icon), "addon", a.id());
        Text.dress(s, "§3§l" + a.title + " §7(Spawner Addon)", Arrays.stream(a.about).map(l -> "§7" + l).toArray(String[]::new));
        return Text.glint(Text.dress(s, null, "§eRight-click a placed spawner to install", a.max > 1 ? "§8Up to " + a.max + " per spawner" : null));
    }

    public static ItemStack robot(Robot.Kind kind, int level) {
        ItemStack s = Text.tag(Text.tag(new ItemStack(Items.ARMOR_STAND), "robot", kind.id()), "level", "" + level);
        return Text.glint(Text.dress(s, "§b§l" + kind.title + " Robot §7Lv " + level, "§7" + kind.about, "§7" + kind.where,
            "§eRight-click the ground to place", "§7Right-click the robot for its menu"));
    }

    public static ItemStack spawner(String mob, int count) {
        ItemStack s = Text.tag(new ItemStack(Items.SPAWNER, count), "spawner", mob);
        return Text.dress(s, "§e" + Text.entityName(mob) + " Spawner",
            "§7Place it on or near the same kind", "§7of spawner to §fmerge§7 them.");
    }

    public static ItemStack crate(Config.Crate crate) {
        ItemStack s = Text.tag(new ItemStack(Items.ENDER_CHEST), "crate", crate.id);
        return Text.glint(Text.dress(s, crate.title(), "§eRight-click §7to open it", "§eSneak and right-click §7to open all"));
    }

    public static ItemStack wand() {
        ItemStack s = Text.tag(new ItemStack(Items.BLAZE_ROD), "wand", "sell");
        return Text.glint(Text.dress(s, "§6§lSell Wand", "§7Right-click a chest to sell", "§7everything inside it."));
    }
}
