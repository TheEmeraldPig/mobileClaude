package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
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

    public static String money(double v) {
        return v == Math.rint(v) ? String.format(Locale.ROOT, "$%,.0f", v) : String.format(Locale.ROOT, "$%,.2f", v);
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
        return dress(new ItemStack(item), name, lore);
    }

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
