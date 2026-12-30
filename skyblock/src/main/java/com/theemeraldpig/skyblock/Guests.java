package com.theemeraldpig.skyblock;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.theemeraldpig.skyblock.mixin.CommonListenerAccessor;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.FabricServerConfigurationNetworkHandler;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.server.network.config.ServerResourcePackConfigurationTask;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;

/**
 * Players without the mod. Whatever is sent to them has our blocks, items and monsters swapped for vanilla ones that look alike;
 * the world itself keeps the real ones. Every new block, item or monster needs a stand-in here.
 * They are offered a resource pack first (tools/guestpack.py). With it, the stand-ins are things that nobody else uses and look like ours.
 */
public final class Guests {
    /** Never sent: a client that knows this channel has a version of the mod that fits. */
    public record Hello() implements CustomPacketPayload {
        public static final Type<Hello> TYPE = new Type<>(DungeonBlocks.id("hello_2"));
        static final StreamCodec<FriendlyByteBuf, Hello> CODEC = StreamCodec.unit(new Hello());

        @Override
        public Type<Hello> type() {
            return TYPE;
        }
    }

    /** What a player has: the mod, nothing, or our resource pack. */
    public enum View { MOD, PLAIN, PACK }

    /** Added to every connection. */
    public interface Flag {
        View soloskyblock$view();
        void soloskyblock$view(View view);
    }

    private static final Map<Object, Object> SWAPS = new IdentityHashMap<>(), PACK_SWAPS = new IdentityHashMap<>();
    /** The numbers of the models in the pack, and the items that keep their kind when they get one. */
    private static final Map<String, Integer> NUMBERS = new HashMap<>();
    private static final Set<Item> HELD = new HashSet<>();
    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("soloskyblock".getBytes());
    /** For whom this thread is writing right now. */
    private static final ThreadLocal<View> WRITING = ThreadLocal.withInitial(() -> View.MOD);
    /** Saves all others the lookups until the first guest joins. */
    static volatile boolean any;
    private static final Map<UUID, Integer> CLICKED = new HashMap<>();

    private Guests() {}

    static void init() {
        PayloadTypeRegistry.configurationS2C().register(Hello.TYPE, Hello.CODEC);
        ServerConfigurationConnectionEvents.BEFORE_CONFIGURE.register((handler, server) -> {
            boolean guest = lacksMod(handler);
            ((Flag) ((CommonListenerAccessor) handler).soloskyblock$connection()).soloskyblock$view(guest ? View.PLAIN : View.MOD);
            any |= guest;
        });
        Properties pack = new Properties();
        try (InputStream in = Guests.class.getResourceAsStream("/guest_pack.properties"); Reader names = new InputStreamReader(Guests.class.getResourceAsStream("/guest_pack.json"))) {
            pack.load(in);
            JsonObject json = JsonParser.parseReader(names).getAsJsonObject();
            json.getAsJsonObject("numbers").entrySet().forEach(e -> NUMBERS.put(e.getKey(), e.getValue().getAsInt()));
            json.getAsJsonArray("held").forEach(i -> HELD.add(Text.item(i.getAsString())));
            for (int i = 0; i < json.getAsJsonArray("note").size(); i++) {
                BlockState note = Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.INSTRUMENT, NoteBlockInstrument.CUSTOM_HEAD).setValue(NoteBlock.NOTE, i);
                packed(BuiltInRegistries.BLOCK.get(DungeonBlocks.id(json.getAsJsonArray("note").get(i).getAsString())), note.setValue(NoteBlock.POWERED, true), note);
            }
            for (int i = 0; i < json.getAsJsonArray("cane").size(); i++) {
                BlockState cane = Blocks.SUGAR_CANE.defaultBlockState();
                packed(BuiltInRegistries.BLOCK.get(DungeonBlocks.id(json.getAsJsonArray("cane").get(i).getAsString())), cane.setValue(SugarCaneBlock.AGE, 14 - i), cane);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        BlockState leaves = Blocks.AZALEA_LEAVES.defaultBlockState();
        packed(DungeonBlocks.SEAL, leaves.setValue(LeavesBlock.DISTANCE, 1), leaves);
        packed(DungeonBlocks.POT, leaves.setValue(LeavesBlock.DISTANCE, 2), leaves);
        packed(DungeonBlocks.ALTAR, leaves.setValue(LeavesBlock.DISTANCE, 3), leaves);
        packed(DungeonBlocks.DECOR.get("sky_leaves"), leaves.setValue(LeavesBlock.DISTANCE, 4), leaves);
        packed(DungeonBlocks.DECOR.get("star_lantern"), leaves.setValue(LeavesBlock.DISTANCE, 5), leaves);
        for (int i = 1; i <= 5; i++) PACK_SWAPS.put(leaves.setValue(LeavesBlock.DISTANCE, i).setValue(LeavesBlock.WATERLOGGED, true), leaves.setValue(LeavesBlock.WATERLOGGED, true));
        packed(DungeonBlocks.SPIKES, Blocks.SUGAR_CANE.defaultBlockState().setValue(SugarCaneBlock.AGE, 15), Blocks.SUGAR_CANE.defaultBlockState());
        String url = pack.getProperty("url", ""), sha1 = pack.getProperty("sha1", "");
        ServerConfigurationConnectionEvents.CONFIGURE.register((handler, server) -> {
            if (!url.isEmpty() && Config.general.guestResourcePack && lacksMod(handler)) {
                ((FabricServerConfigurationNetworkHandler) handler).addTask(new ServerResourcePackConfigurationTask(new MinecraftServer.ServerResourcePackInfo(PACK_ID, url, sha1, false,
                    Text.of("Shows the dungeons, monsters, armor, icons and menus the way they are meant to look."))));
            }
        });
        DungeonBlocks.CUBES.forEach((n, b) -> block(DungeonBlocks.DECOR.get(n), b));
        DungeonBlocks.PLANTS.forEach((n, b) -> block(DungeonBlocks.DECOR.get(n), b));
        block(DungeonBlocks.DECOR.get("sky_leaves"), Blocks.FLOWERING_AZALEA_LEAVES);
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
            PACK_SWAPS.put(set.get(ArmorItem.Type.HELMET), Items.NETHERITE_HELMET);
            PACK_SWAPS.put(set.get(ArmorItem.Type.CHESTPLATE), Items.NETHERITE_CHESTPLATE);
            PACK_SWAPS.put(set.get(ArmorItem.Type.LEGGINGS), Items.NETHERITE_LEGGINGS);
            PACK_SWAPS.put(set.get(ArmorItem.Type.BOOTS), Items.NETHERITE_BOOTS);
        }
        DungeonBlocks.MOBS.forEach((kind, type) -> {
            SWAPS.put(type, monster(type, 0));
            PACK_SWAPS.put(type, host(kind));
        });
    }

    private static void block(Block ours, Block theirs) {
        SWAPS.put(ours, theirs);
        SWAPS.put(ours.defaultBlockState(), theirs.defaultBlockState());
        if (ours.asItem() != Items.AIR) SWAPS.put(ours.asItem(), theirs.asItem());
    }

    /** Gives a block a state that looks no different in vanilla; the pack changes that. A real block in that state is sent as another. */
    private static void packed(Block ours, BlockState theirs, BlockState instead) {
        PACK_SWAPS.put(ours, theirs.getBlock());
        PACK_SWAPS.put(ours.defaultBlockState(), theirs);
        PACK_SWAPS.put(theirs, instead);
        if (ours.asItem() != Items.AIR) PACK_SWAPS.put(ours.asItem(), Items.PAPER);
    }

    /** Called when a player answers the offer of a resource pack. */
    public static void packLoaded(ServerCommonPacketListenerImpl handler, UUID id) {
        if (id.equals(PACK_ID)) ((Flag) ((CommonListenerAccessor) handler).soloskyblock$connection()).soloskyblock$view(View.PACK);
    }

    static int number(String model) {
        return NUMBERS.getOrDefault(model, 0);
    }

    /** The animal that carries the parts of a Puppet. It has about the size of the monster, as that is what gets hit. */
    static EntityType<?> host(DungeonMob.Kind kind) {
        return kind == DungeonMob.Kind.CRAWLER ? EntityType.PIG : kind == DungeonMob.Kind.WISP ? EntityType.SHEEP : EntityType.ZOMBIE;
    }

    /** The vanilla monster for one of ours. The theme comes along in the packet that shows it. */
    public static EntityType<?> monster(EntityType<?> type, int theme) {
        for (var e : DungeonBlocks.MOBS.entrySet()) {
            if (e.getValue() != type) continue;
            if (writing() == View.PACK) return host(e.getKey());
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

    static View view(ServerPlayer p) {
        return p.connection == null ? View.MOD : view(p.connection);
    }

    public static View view(ServerCommonPacketListenerImpl handler) {
        return any && ((CommonListenerAccessor) handler).soloskyblock$connection() instanceof Flag f ? f.soloskyblock$view() : View.MOD;
    }

    static boolean is(ServerPlayer p) {
        return view(p) != View.MOD;
    }

    /** From here on, this thread writes for someone who has this. */
    public static void writing(View view) {
        if (any) WRITING.set(view);
    }

    public static View writing() {
        return any ? WRITING.get() : View.MOD;
    }

    /** The stand-in for a block, block state, item or kind of monster of ours while writing for a guest. */
    @SuppressWarnings("unchecked")
    public static <T> T swap(T value) {
        return switch (writing()) {
            case MOD -> value;
            case PLAIN -> (T) SWAPS.getOrDefault(value, value);
            case PACK -> (T) PACK_SWAPS.getOrDefault(value, value);
        };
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

    /** The same for players with the pack, where it also has the right look. */
    public static ItemStack packStack(ItemStack s, RegistryAccess registries) {
        if (s.isEmpty()) return s;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(s.getItem());
        boolean ours = id.getNamespace().equals(SkyblockMod.ID), armor = ours && s.getItem() instanceof ArmorItem;
        int number = number(ours ? id.getPath() : Text.look(s));
        if (number == 0) return s;
        ItemStack out = new ItemStack(armor ? (Item) PACK_SWAPS.get(s.getItem()) : HELD.contains(s.getItem()) ? s.getItem() : Items.PAPER, s.getCount());
        // On another item everything counts that this kind of item has by itself, such as how many fit in a stack.
        if (out.is(s.getItem())) out.applyComponents(s.getComponentsPatch());
        else out.applyComponents(s.getComponents());
        out.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(number));
        if (!out.is(s.getItem())) out.set(DataComponents.ITEM_NAME, Component.literal(s.getItem().getName(s).getString()));
        if (s.getHoverName().getString().replace("§r", "").isBlank()) out.set(DataComponents.HIDE_TOOLTIP, Unit.INSTANCE);
        if (armor) {
            for (Theme t : Theme.values()) if (DungeonBlocks.ARMOR.get(t).containsValue(s.getItem())) out.set(DataComponents.TRIM, new ArmorTrim(
                registries.registryOrThrow(Registries.TRIM_MATERIAL).getHolderOrThrow(ResourceKey.create(Registries.TRIM_MATERIAL, DungeonBlocks.id("dungeon"))),
                registries.registryOrThrow(Registries.TRIM_PATTERN).getHolderOrThrow(ResourceKey.create(Registries.TRIM_PATTERN, DungeonBlocks.id(t.id()))), false));
        }
        return Text.tag(out, "real", id.toString());
    }

    /** Undoes stack() for what a guest in creative mode sends. */
    public static ItemStack real(ItemStack s) {
        Item item = Text.item(Text.tag(s, "real"));
        if (item == Items.AIR) return s;
        ItemStack out = new ItemStack(item, s.getCount());
        out.applyComponents(s.getComponentsPatch());
        out.remove(DataComponents.ITEM_NAME);
        out.remove(DataComponents.DYED_COLOR);
        out.remove(DataComponents.CUSTOM_MODEL_DATA);
        out.remove(DataComponents.TRIM);
        CustomData.update(DataComponents.CUSTOM_DATA, out, t -> t.remove("ssb_real"));
        return out;
    }

    /** A guest's game thinks that a click places a block or uses an item up; show what really happened. */
    static void clicked(ServerPlayer p) {
        if (!is(p)) return;
        CLICKED.put(p.getUUID(), p.server.getTickCount());
        SkyblockMod.later(p.inventoryMenu::sendAllDataToRemote);
    }

    /** Building next to a stand-in can make a guest's game change how it looks. */
    static void touched(ServerPlayer p, BlockPos at) {
        if (view(p) != View.PACK) return;
        SkyblockMod.later(() -> {
            for (BlockPos b : BlockPos.betweenClosed(at.offset(-1, -2, -1), at.offset(1, 2, 1))) {
                BlockState s = p.level().getBlockState(b);
                if (PACK_SWAPS.containsKey(s)) p.connection.send(new ClientboundBlockUpdatePacket(b.immutable(), s));
            }
        });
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
