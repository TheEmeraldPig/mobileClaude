package com.theemeraldpig.skyblock;

import com.theemeraldpig.skyblock.mixin.CommonListenerAccessor;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Players without the mod. Whatever is sent to them has our blocks, items and monsters swapped for vanilla ones that look alike;
 * the world itself keeps the real ones. Every new block, item or monster needs a stand-in here.
 */
public final class Guests {
    /** Never sent: a client that knows this channel has a version of the mod that fits. */
    public record Hello() implements CustomPacketPayload {
        public static final Type<Hello> TYPE = new Type<>(DungeonBlocks.id("hello_1"));
        static final StreamCodec<FriendlyByteBuf, Hello> CODEC = StreamCodec.unit(new Hello());

        @Override
        public Type<Hello> type() {
            return TYPE;
        }
    }

    /** Added to every connection. */
    public interface Flag {
        boolean soloskyblock$guest();
        void soloskyblock$guest(boolean guest);
    }

    private static final Map<Object, Object> SWAPS = new IdentityHashMap<>();
    /** Whether this thread is writing something for a guest right now. */
    private static final ThreadLocal<Boolean> WRITING = ThreadLocal.withInitial(() -> false);
    /** Saves all others the lookups until the first guest joins. */
    static volatile boolean any;
    private static final Map<UUID, Integer> CLICKED = new HashMap<>();

    private Guests() {}

    static void init() {
        PayloadTypeRegistry.configurationS2C().register(Hello.TYPE, Hello.CODEC);
        ServerConfigurationConnectionEvents.BEFORE_CONFIGURE.register((handler, server) -> {
            boolean guest = lacksMod(handler);
            ((Flag) ((CommonListenerAccessor) handler).soloskyblock$connection()).soloskyblock$guest(guest);
            any |= guest;
        });
        block(DungeonBlocks.SEAL, Blocks.PURPLE_STAINED_GLASS);
        // Thorny, and players know that it hurts. It doesn't block the way, like the spikes.
        SWAPS.put(DungeonBlocks.SPIKES.defaultBlockState(), Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 1));
        SWAPS.put(DungeonBlocks.SPIKES, Blocks.SWEET_BERRY_BUSH);
        // A stand-in must not be smaller than the real block, or players get stuck in what they can't see.
        block(DungeonBlocks.POT, Blocks.BARREL);
        block(DungeonBlocks.ALTAR, Blocks.END_PORTAL_FRAME);
        List<Block> bricks = List.of(Blocks.STONE_BRICKS, Blocks.PRISMARINE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.RED_NETHER_BRICKS, Blocks.PURPUR_BLOCK);
        List<Block> rocks = List.of(Blocks.TUFF, Blocks.DIORITE, Blocks.MOSSY_COBBLESTONE, Blocks.BLACKSTONE, Blocks.PURPLE_TERRACOTTA);
        List<Block> lamps = List.of(Blocks.SHROOMLIGHT, Blocks.SEA_LANTERN, Blocks.VERDANT_FROGLIGHT, Blocks.GLOWSTONE, Blocks.PEARLESCENT_FROGLIGHT);
        for (Theme t : Theme.values()) {
            block(DungeonBlocks.BRICKS.get(t), bricks.get(t.ordinal()));
            block(DungeonBlocks.ROCKS.get(t), rocks.get(t.ordinal()));
            block(DungeonBlocks.LAMPS.get(t), lamps.get(t.ordinal()));
            Map<ArmorItem.Type, Item> set = DungeonBlocks.ARMOR.get(t);
            SWAPS.put(set.get(ArmorItem.Type.HELMET), Items.LEATHER_HELMET);
            SWAPS.put(set.get(ArmorItem.Type.CHESTPLATE), Items.LEATHER_CHESTPLATE);
            SWAPS.put(set.get(ArmorItem.Type.LEGGINGS), Items.LEATHER_LEGGINGS);
            SWAPS.put(set.get(ArmorItem.Type.BOOTS), Items.LEATHER_BOOTS);
        }
        DungeonBlocks.MOBS.forEach((kind, type) -> SWAPS.put(type, monster(type, 0)));
    }

    private static void block(Block ours, Block theirs) {
        SWAPS.put(ours, theirs);
        SWAPS.put(ours.defaultBlockState(), theirs.defaultBlockState());
        if (ours.asItem() != Items.AIR) SWAPS.put(ours.asItem(), theirs.asItem());
    }

    /** The vanilla monster for one of ours. The theme comes along in the packet that shows it. */
    public static EntityType<?> monster(EntityType<?> type, int theme) {
        for (var e : DungeonBlocks.MOBS.entrySet()) {
            if (e.getValue() != type) continue;
            Theme t = Theme.values()[Math.floorMod(theme, Theme.values().length)];
            return switch (e.getKey()) {
                case BRUTE -> switch (t) {
                    case CRYPT -> EntityType.ZOMBIE;
                    case FROST -> EntityType.DROWNED;
                    case OVERGROWN -> EntityType.ZOMBIE_VILLAGER;
                    case INFERNO -> EntityType.ZOMBIFIED_PIGLIN;
                    case VOID -> EntityType.ENDERMAN;
                };
                case CRAWLER -> t == Theme.OVERGROWN ? EntityType.CAVE_SPIDER : EntityType.SPIDER;
                case WISP -> t == Theme.INFERNO ? EntityType.BLAZE : t == Theme.FROST ? EntityType.BREEZE : EntityType.VEX;
                case BOSS -> t.guest == EntityType.CAVE_SPIDER ? EntityType.BOGGED : t.guest;
            };
        }
        return type;
    }

    public static boolean lacksMod(ServerConfigurationPacketListenerImpl handler) {
        return !ServerConfigurationNetworking.canSend(handler, Hello.TYPE);
    }

    static boolean is(ServerPlayer p) {
        return p.connection != null && is(p.connection);
    }

    public static boolean is(ServerCommonPacketListenerImpl handler) {
        return any && ((CommonListenerAccessor) handler).soloskyblock$connection() instanceof Flag f && f.soloskyblock$guest();
    }

    /** From here on, what this thread writes is or isn't for a guest. */
    public static void writing(boolean guest) {
        if (any) WRITING.set(guest);
    }

    public static boolean writing() {
        return any && WRITING.get();
    }

    /** The stand-in for a block, block state, item or kind of monster of ours while writing for a guest. */
    @SuppressWarnings("unchecked")
    public static <T> T swap(T value) {
        return writing() ? (T) SWAPS.getOrDefault(value, value) : value;
    }

    /** The stand-in for a stack, with the name and colour of the real thing. */
    public static ItemStack stack(ItemStack s) {
        if (s.isEmpty() || !(SWAPS.get(s.getItem()) instanceof Item item)) return s;
        ItemStack out = new ItemStack(item, s.getCount());
        out.applyComponents(s.getComponentsPatch());
        out.set(DataComponents.ITEM_NAME, Component.literal(s.getItem().getName(s).getString()));
        if (s.getItem() instanceof ArmorItem) {
            for (Theme t : Theme.values()) if (DungeonBlocks.ARMOR.get(t).containsValue(s.getItem())) out.set(DataComponents.DYED_COLOR, new DyedItemColor(t.rgb, false));
        }
        // Creative players send their items back as they see them.
        return Text.tag(out, "real", Text.id(s.getItem()));
    }

    /** Undoes stack() for what a guest in creative mode sends. */
    public static ItemStack real(ItemStack s) {
        Item item = Text.item(Text.tag(s, "real"));
        if (item == Items.AIR || SWAPS.get(item) != s.getItem()) return s;
        ItemStack out = new ItemStack(item, s.getCount());
        out.applyComponents(s.getComponentsPatch());
        out.remove(DataComponents.ITEM_NAME);
        out.remove(DataComponents.DYED_COLOR);
        CustomData.update(DataComponents.CUSTOM_DATA, out, t -> t.remove("ssb_real"));
        return out;
    }

    /** A guest's game thinks that a click places a block or uses an item up; show what really happened. */
    static void clicked(ServerPlayer p) {
        if (!is(p)) return;
        CLICKED.put(p.getUUID(), p.server.getTickCount());
        SkyblockMod.later(p.inventoryMenu::sendAllDataToRemote);
    }

    /** Guests use the item in hand once more right after clicking a block or robot with it. */
    static boolean again(ServerPlayer p) {
        return is(p) && p.server.getTickCount() - CLICKED.getOrDefault(p.getUUID(), -99) <= 1;
    }

    static void forget(ServerPlayer p) {
        CLICKED.remove(p.getUUID());
    }

    /** What to press for the menu. */
    static String menuKey(ServerPlayer p) {
        return is(p) ? "Sneak + F" : "M";
    }
}
