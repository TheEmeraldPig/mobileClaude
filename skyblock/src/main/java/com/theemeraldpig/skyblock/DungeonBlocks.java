package com.theemeraldpig.skyblock;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Real blocks, armor and monsters for the dungeons, drawn by tools/art.py. Ids are saved in worlds: never rename one. */
public final class DungeonBlocks {
    static final Map<Theme, Block> BRICKS = new EnumMap<>(Theme.class), ROCKS = new EnumMap<>(Theme.class), LAMPS = new EnumMap<>(Theme.class);
    static final Map<Theme, Map<ArmorItem.Type, Item>> ARMOR = new EnumMap<>(Theme.class);
    static final Map<DungeonMob.Kind, EntityType<DungeonMob>> MOBS = new EnumMap<>(DungeonMob.Kind.class);

    static final Block SEAL = new Block(fixed().sound(SoundType.AMETHYST).lightLevel(s -> 8).noOcclusion());
    static final Block SPIKES = new Shaped(fixed().sound(SoundType.METAL).noOcclusion().noCollission(), Block.box(1, 0, 1, 15, 9, 15)) {
        @Override
        protected void entityInside(BlockState s, Level level, BlockPos pos, Entity e) {
            if (e instanceof ServerPlayer p) Dungeon.spiked(p);
        }
    };
    static final Block POT = new Shaped(BlockBehaviour.Properties.of().instabreak().noLootTable().sound(SoundType.DECORATED_POT).noOcclusion(), Block.box(3, 0, 3, 13, 13, 13));
    static final Block ALTAR = new Shaped(fixed().sound(SoundType.STONE).lightLevel(s -> 12).noOcclusion(), Block.box(1, 0, 1, 15, 13, 15)) {
        @Override
        protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer p) SkyblockMod.later(() -> Dungeon.altar(p, pos));
            return InteractionResult.SUCCESS;
        }
    };

    /** What the hub is decorated with, and what stands in for each: full blocks, and plants. */
    static final Map<String, Block> DECOR = new java.util.LinkedHashMap<>();
    static final Map<String, Block> CUBES = Map.of("sky_stone", Blocks.ANDESITE, "mossy_sky_stone", Blocks.MOSSY_COBBLESTONE, "sky_bricks", Blocks.STONE_BRICKS, "rune_stone", Blocks.CHISELED_STONE_BRICKS,
        "sky_path", Blocks.COBBLESTONE, "star_lantern", Blocks.LANTERN, "market_crate", Blocks.BARREL);
    static final Map<String, Block> PLANTS = Map.of("sky_bloom", Blocks.BLUE_ORCHID, "star_grass", Blocks.FERN, "glowcap", Blocks.RED_MUSHROOM, "sky_crystal", Blocks.AMETHYST_CLUSTER, "glow_vine", Blocks.HANGING_ROOTS);

    private DungeonBlocks() {}

    private static class Shaped extends Block {
        private final VoxelShape shape;

        Shaped(Properties properties, VoxelShape shape) {
            super(properties);
            this.shape = shape;
        }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shape;
        }
    }

    private static BlockBehaviour.Properties fixed() {
        return BlockBehaviour.Properties.of().strength(-1, 3_600_000).noLootTable();
    }

    static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(SkyblockMod.ID, name);
    }

    private static Block block(String name, Block b, boolean item) {
        Registry.register(BuiltInRegistries.BLOCK, id(name), b);
        if (item) Registry.register(BuiltInRegistries.ITEM, id(name), new BlockItem(b, new Item.Properties()));
        return b;
    }

    static void init() {
        block("dungeon_seal", SEAL, false);
        block("dungeon_spikes", SPIKES, false);
        block("dungeon_pot", POT, false);
        block("blessing_altar", ALTAR, false);
        CUBES.keySet().forEach(n -> DECOR.put(n, block(n, n.equals("star_lantern")
            ? new Shaped(BlockBehaviour.Properties.of().strength(1, 6).sound(SoundType.LANTERN).lightLevel(s -> 15).noOcclusion(), Block.box(3, 0, 3, 13, 11, 13))
            : new Block(BlockBehaviour.Properties.of().strength(1.5f, 6).sound(n.equals("market_crate") ? SoundType.WOOD : SoundType.STONE).lightLevel(s -> n.equals("rune_stone") ? 7 : 0)), true)));
        PLANTS.keySet().forEach(n -> DECOR.put(n, block(n, new Shaped(BlockBehaviour.Properties.of().instabreak().noOcclusion().noCollission().sound(n.equals("sky_crystal") ? SoundType.AMETHYST : SoundType.GRASS)
            .lightLevel(s -> n.equals("star_grass") ? 0 : n.equals("sky_bloom") ? 5 : 10), Block.box(2, 0, 2, 14, 13, 14)), true)));
        DECOR.put("sky_leaves", block("sky_leaves", new Block(BlockBehaviour.Properties.of().strength(0.2f).noOcclusion().sound(SoundType.CHERRY_LEAVES)), true));
        Supplier<Ingredient> none = () -> Ingredient.EMPTY;
        for (Theme t : Theme.values()) {
            BlockBehaviour.Properties stone = BlockBehaviour.Properties.of().strength(2, 6).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE_BRICKS);
            BRICKS.put(t, block(t.id() + "_bricks", new Block(stone), true));
            ROCKS.put(t, block(t.id() + "_rock", new Block(BlockBehaviour.Properties.of().strength(1.5f, 6).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE)), true));
            LAMPS.put(t, block(t.id() + "_lamp", new Block(BlockBehaviour.Properties.of().strength(1, 6).sound(SoundType.GLASS).lightLevel(s -> 15)), true));
            // The real armor values depend on tier and rank and are set on each item by Gear.
            Holder<ArmorMaterial> material = Registry.registerForHolder(BuiltInRegistries.ARMOR_MATERIAL, id(t.id()), new ArmorMaterial(
                Map.of(ArmorItem.Type.HELMET, 2, ArmorItem.Type.CHESTPLATE, 5, ArmorItem.Type.LEGGINGS, 4, ArmorItem.Type.BOOTS, 2, ArmorItem.Type.BODY, 5),
                15, SoundEvents.ARMOR_EQUIP_NETHERITE, none, List.of(new ArmorMaterial.Layer(id(t.id()))), 0, 0));
            Map<ArmorItem.Type, Item> set = new EnumMap<>(ArmorItem.Type.class);
            for (ArmorItem.Type type : new ArmorItem.Type[] {ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS}) {
                set.put(type, Registry.register(BuiltInRegistries.ITEM, id(t.id() + "_" + type.getName()), new ArmorItem(material, type, new Item.Properties().stacksTo(1).fireResistant())));
            }
            ARMOR.put(t, set);
        }
        for (DungeonMob.Kind k : DungeonMob.Kind.values()) {
            String name = "dungeon_" + k.name().toLowerCase(java.util.Locale.ROOT);
            EntityType<DungeonMob> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, id(name),
                EntityType.Builder.<DungeonMob>of(DungeonMob::new, MobCategory.MONSTER).sized(k.width, k.height).build(name));
            MOBS.put(k, type);
            FabricDefaultAttributeRegistry.register(type, DungeonMob.attributes(k));
        }
    }
}
