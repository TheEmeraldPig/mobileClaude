package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ItemLike;

/** Small helpers for text, item icons and hidden item tags. Colours use the classic section-sign codes. */
public final class Text {
    private Text() {}

    public static Component of(String s) {
        return Component.literal(s).withStyle(st -> st.withItalic(false));
    }

    public static void send(ServerPlayer p, String s) {
        p.sendSystemMessage(of("§b§lSkyblock §8» §7" + s));
    }

    /** A message with a button that opens a menu. */
    public static void send(ServerPlayer p, String s, String command) {
        p.sendSystemMessage(Component.empty().append(of("§b§lSkyblock §8» §7" + s)).append(Component.literal(" §e§n[Open]")
            .withStyle(st -> st.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + command)))));
    }

    public static String money(double v) {
        return v == Math.rint(v) ? String.format(Locale.ROOT, "$%,.0f", v) : String.format(Locale.ROOT, "$%,.2f", v);
    }

    /** Without a needless ".0". */
    static String number(double v) {
        return v == Math.rint(v) ? "" + (long) v : "" + v;
    }

    public static String shortMoney(double v) {
        if (v >= 1e12) return String.format(Locale.ROOT, "$%.2fT", v / 1e12);
        if (v >= 1e9) return String.format(Locale.ROOT, "$%.2fB", v / 1e9);
        if (v >= 1e6) return String.format(Locale.ROOT, "$%.2fM", v / 1e6);
        return money(v);
    }

    public static String time(long seconds) {
        if (seconds >= 3600) return seconds / 3600 + "h " + seconds % 3600 / 60 + "m";
        return seconds >= 60 ? seconds / 60 + "m " + seconds % 60 + "s" : seconds + "s";
    }

    public static ItemStack icon(ItemLike item, String name, String... lore) {
        ItemStack s = dress(new ItemStack(item), name, lore);
        String look = LOOKS.get(item.asItem());
        return look == null ? s : look(s, look);
    }

    // What a menu button of this item looks like in the resource pack (tools/icons.py), unless it says otherwise.
    private static final Map<Item, String> LOOKS = Map.ofEntries(Map.entry(Items.OAK_DOOR, "back"), Map.entry(Items.SUNFLOWER, "coins"),
        Map.entry(Items.EMERALD, "shop"), Map.entry(Items.ENDER_CHEST, "crates"), Map.entry(Items.ANVIL, "upgrades"), Map.entry(Items.WRITABLE_BOOK, "quests"),
        Map.entry(Items.HOPPER, "sell"), Map.entry(Items.CLOCK, "daily"), Map.entry(Items.GRASS_BLOCK, "island"), Map.entry(Items.DISPENSER, "robots"),
        Map.entry(Items.NETHER_STAR, "level"), Map.entry(Items.ENDER_EYE, "dungeon"), Map.entry(Items.OAK_SIGN, "sidebar"), Map.entry(Items.TRIPWIRE_HOOK, "key"),
        Map.entry(Items.CHEST, "chest"), Map.entry(Items.TNT, "reset"), Map.entry(Items.BLACK_STAINED_GLASS_PANE, "filler"), Map.entry(Items.LIME_DYE, "done"),
        Map.entry(Items.RED_CONCRETE, "minus"), Map.entry(Items.LIME_CONCRETE, "plus"), Map.entry(Items.IRON_BARS, "locked"), Map.entry(Items.SPYGLASS, "range"),
        Map.entry(Items.RED_STAINED_GLASS_PANE, "locked"), Map.entry(Items.SPAWNER, "spawner"), Map.entry(Items.ARMOR_STAND, "pickup"), Map.entry(Items.POTION, "booster"),
        Map.entry(Items.COMPARATOR, "settings"), Map.entry(Items.STONE_BUTTON, "controls"), Map.entry(Items.RED_BED, "home"), Map.entry(Items.RED_BANNER, "sethome"),
        Map.entry(Items.MAP, "measure"), Map.entry(Items.SMITHING_TABLE, "forge"));

    /** Gives an item an icon from the resource pack. */
    public static ItemStack look(ItemStack stack, String icon) {
        return tag(stack, "icon", icon);
    }

    /** The icon of an item, also for the mod's own items from before there were icons. Empty for all others. */
    @SuppressWarnings("deprecation")
    public static String look(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return "";
        CompoundTag t = data.getUnsafe();
        if (t.contains("ssb_icon")) return t.getString("ssb_icon");
        for (String kind : KINDS) if (t.contains("ssb_" + kind)) return kind + "_" + t.getString("ssb_" + kind);
        return "";
    }

    private static final List<String> KINDS = List.of("key", "crate", "relic", "addon", "robot", "use", "wand", "core");

    /** Sets the name (null keeps the current one) and adds lore lines after any that exist. */
    public static ItemStack dress(ItemStack stack, String name, String... lore) {
        if (name != null) stack.set(DataComponents.CUSTOM_NAME, of(name));
        List<Component> lines = new ArrayList<>(stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        for (String l : lore) if (l != null) lines.add(of(l));
        if (!lines.isEmpty()) stack.set(DataComponents.LORE, new ItemLore(lines));
        return stack;
    }

    public static ItemStack glint(ItemStack stack) {
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return stack;
    }

    /** The item with this id, or air when there is none. */
    public static Item item(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? Items.AIR : BuiltInRegistries.ITEM.get(rl);
    }

    public static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    public static EntityType<?> entity(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null);
    }

    public static String entityName(String id) {
        EntityType<?> t = entity(id);
        return t == null ? id : t.getDescription().getString();
    }

    // Hidden tags mark our special items: spawner, key, crate, wand.
    public static ItemStack tag(ItemStack stack, String key, String value) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putString("ssb_" + key, value));
        return stack;
    }

    /** The value of a hidden tag, or an empty string. */
    public static String tag(ItemStack stack, String key) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getString("ssb_" + key);
    }

    public static boolean special(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getAllKeys().stream().anyMatch(k -> k.startsWith("ssb_"));
    }
}
