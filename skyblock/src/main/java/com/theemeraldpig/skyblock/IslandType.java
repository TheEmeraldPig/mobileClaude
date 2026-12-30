package com.theemeraldpig.skyblock;

import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Islands for gems. Each is built once, next to what the player has, with its own biome and chest. */
public enum IslandType {
    DESERT("§e§lDesert Island", 50, "An oasis. Husks come out at night", Biomes.DESERT, Blocks.SAND, Blocks.SANDSTONE, Blocks.SANDSTONE,
        () -> items(Special.spawner("minecraft:husk", 1), Items.CACTUS, 8, Items.SAND, 64, Items.TERRACOTTA, 32, Items.GOLD_INGOT, 16)),
    SNOWY("§b§lSnowy Island", 50, "Snow, ice and strays", Biomes.SNOWY_PLAINS, Blocks.SNOW_BLOCK, Blocks.DIRT, Blocks.PACKED_ICE,
        () -> items(Special.spawner("minecraft:stray", 1), Items.SPRUCE_SAPLING, 8, Items.SWEET_BERRIES, 16, Items.BLUE_ICE, 8, Items.SNOW_BLOCK, 32)),
    JUNGLE("§2§lJungle Island", 75, "Slimes to farm, melons and bamboo", Biomes.JUNGLE, Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.MOSSY_COBBLESTONE,
        () -> items(Special.spawner("minecraft:slime", 1), Items.JUNGLE_SAPLING, 8, Items.COCOA_BEANS, 16, Items.BAMBOO, 16, Items.MELON_SEEDS, 8)),
    CHERRY("§d§lCherry Island", 100, "Pink trees by a pond", Biomes.CHERRY_GROVE, Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.CALCITE,
        () -> items(Special.spawner("minecraft:sheep", 2), Items.CHERRY_SAPLING, 8, Items.PINK_PETALS, 32, Items.BEE_NEST, 1, Items.HONEYCOMB, 16)),
    MUSHROOM("§c§lMushroom Island", 150, "No monsters appear here by themselves", Biomes.MUSHROOM_FIELDS, Blocks.MYCELIUM, Blocks.DIRT, Blocks.STONE,
        () -> items(Special.spawner("minecraft:cow", 3), Items.RED_MUSHROOM, 16, Items.BROWN_MUSHROOM, 16, Items.MYCELIUM, 32, Items.DIAMOND, 4)),
    NETHER("§4§lNether Island", 250, "Blazes to farm, and a lava pool", Biomes.WARPED_FOREST, Blocks.CRIMSON_NYLIUM, Blocks.NETHERRACK, Blocks.BLACKSTONE,
        () -> items(Special.spawner("minecraft:blaze", 1), Items.NETHER_WART, 16, Items.SOUL_SAND, 32, Items.CRIMSON_FUNGUS, 8, Items.ANCIENT_DEBRIS, 2)),
    END("§5§lEnd Island", 500, "Only endermen come at night", Biomes.THE_END, Blocks.END_STONE, Blocks.END_STONE, Blocks.END_STONE,
        () -> items(Special.spawner("minecraft:enderman", 2), Items.CHORUS_FLOWER, 8, Items.ENDER_PEARL, 16, Items.SHULKER_SHELL, 4, Items.END_ROD, 16));

    private static final int[][] WAYS = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}, {1, 1}, {-1, 1}, {-1, -1}};

    final String title, about;
    private final int gems;
    private final ResourceKey<Biome> biome;
    private final Block top, under, rock;
    private final Supplier<ItemStack[]> chest;

    IslandType(String title, int gems, String about, ResourceKey<Biome> biome, Block top, Block under, Block rock, Supplier<ItemStack[]> chest) {
        this.title = title;
        this.gems = gems;
        this.about = about;
        this.biome = biome;
        this.top = top;
        this.under = under;
        this.rock = rock;
        this.chest = chest;
    }

    String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    static IslandType byId(String id) {
        for (IslandType t : values()) if (t.id().equals(id)) return t;
        return null;
    }

    double price() {
        return Math.ceil(gems * Math.max(0, Config.general.islandTypePrice));
    }

    private static ItemStack[] items(ItemStack spawner, Object... more) {
        ItemStack[] all = new ItemStack[more.length / 2 + 1];
        all[0] = spawner;
        for (int i = 0; i < more.length; i += 2) all[i / 2 + 1] = more[i] instanceof ItemStack s ? s : new ItemStack((Item) more[i], (int) more[i + 1]);
        return all;
    }

    /** Buys it (free for operators' gifts) and goes there. */
    static boolean unlock(ServerPlayer p, IslandType t, boolean free) {
        Islands.Plot x = Islands.of(p);
        if (!Islands.testing && !Island.isSkyblock(p.server)) {
            Text.send(p, "§cThis only works in a Skyblock Island world.");
            return false;
        }
        if (x.types.containsKey(t.id())) return false;
        ServerLevel level = IslandWorlds.of(p.server, x);
        BlockPos at = t.spot(level, x);
        if (at == null) {
            Text.send(p, "§cThere is no free space for it around your island.");
            return false;
        }
        if (!free && !Currency.GEMS.charge(p, t.price())) return false;
        build(level, at, t);
        x.types.put(t.id(), at);
        Text.send(p, "§aThe " + t.title + "§a is yours! It has a chest to get you started.");
        Sounds.levelUp(p);
        return true;
    }

    /** Free space in this type's direction, further out if something was built there. */
    private BlockPos spot(ServerLevel level, Islands.Plot x) {
        int[] way = WAYS[ordinal()];
        for (int far = 64; far <= 512; far += 32) {
            BlockPos at = x.center().offset(way[0] * far, 0, way[1] * far);
            if (BlockPos.betweenClosedStream(at.offset(-13, -14, -13), at.offset(13, 16, 13)).allMatch(level::isEmptyBlock)) return at;
        }
        return null;
    }

    static ItemStack[] chest(IslandType t) {
        if (t != null) return t.chest.get();
        Config.Crate common = Config.crate("common");
        return items(Special.spawner("minecraft:chicken", 1), Items.LAVA_BUCKET, 1, Items.ICE, 2, Items.OAK_SAPLING, 2, Items.BONE_MEAL, 16, Items.WHEAT_SEEDS, 8, Items.SUGAR_CANE, 2,
            Items.CACTUS, 1, Items.SAND, 4, Items.BREAD, 16, Items.TORCH, 16, common == null ? Items.AIR : Special.crate(common).copyWithCount(3), 0);
    }

    /** No type is the island that everybody starts with. */
    static void build(ServerLevel level, BlockPos at, IslandType t) {
        Nature plan = plan(t);
        plan.place(level, at);
        if (t != null) FillBiomeCommand.fill(level, at.offset(-13, -14, -13), at.offset(13, 20, 13), level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(t.biome));
        BlockPos chest = at.offset(-4, plan.top(-4, 0) + 1, 0);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        ItemStack[] items = chest(t);
        if (level.getBlockEntity(chest) instanceof ChestBlockEntity c) for (int i = 0; i < items.length; i++) c.setItem(i, items[i]);
    }

    /** The middle is always flat, for the player, and so is the place of the chest. */
    static Nature plan(IslandType t) {
        Nature n = new Nature(t == null ? 3 : 40 + t.ordinal());
        Block top = t == null ? Blocks.GRASS_BLOCK : t.top, under = t == null ? Blocks.DIRT : t.under, rock = t == null ? Blocks.STONE : t.rock;
        double hills = t == null ? 0 : 2.4;
        n.land(BlockPos.ZERO, t == null ? 8.2 : 10.5, t == null ? 6 : 7.5, (x, z) -> Nature.smooth((Math.hypot(x, z) - 3.5) / 4) * Nature.smooth(Math.hypot(x + 4, z) / 4) * (n.noise(x, z, 9, 10) + 0.35) * hills,
            (x, y, z, depth, steep) -> depth == 0 ? top : depth < 3 ? under : n.noise(x + y, z, 4, 11) > 0.45 ? rock2(rock) : rock);
        n.use(BlockPos.ZERO);
        n.use(new BlockPos(-4, 0, 0));
        n.blocks.remove(new BlockPos(-4, 1, 0));
        if (t == null) {
            n.set(new BlockPos(0, -4, 0), Blocks.BEDROCK);
            n.tree(n.ground(3, 3), 5, 2.3, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
            n.sprinkle(0.18, 3.2, s -> s.is(Blocks.GRASS_BLOCK), Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.DANDELION, Blocks.SHORT_GRASS, Blocks.POPPY);
        } else t.grow(n);
        n.blocks.remove(new BlockPos(-4, n.top(-4, 0) + 1, 0));
        return n;
    }

    private static Block rock2(Block rock) {
        return rock == Blocks.STONE ? Blocks.ANDESITE : rock == Blocks.PACKED_ICE ? Blocks.STONE : rock == Blocks.MOSSY_COBBLESTONE ? Blocks.STONE : rock == Blocks.CALCITE ? Blocks.STONE
            : rock == Blocks.BLACKSTONE ? Blocks.BASALT : rock == Blocks.SANDSTONE ? Blocks.TERRACOTTA : Blocks.END_STONE_BRICKS;
    }

    private void grow(Nature n) {
        switch (this) {
            case DESERT -> {
                n.pool(4, 3, 2.6, 2.1, Blocks.WATER, Blocks.SAND);
                n.palm(n.spot(5.5, 8, 2), 6, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES);
                n.palm(n.spot(5.5, 8, 4), 5, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES);
                stones(n, 2, 1.9, Blocks.SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE);
                for (int i = 0; i < 5; i++) {
                    BlockPos g = n.spot(4, 9.5, 3);
                    if (g == null || Direction.Plane.HORIZONTAL.stream().anyMatch(d -> n.blocks.containsKey(g.above().relative(d)) || n.blocks.containsKey(g.above(2).relative(d)))) continue;
                    // Cacti only stand on sand with nothing beside them.
                    n.set(g, Blocks.SAND);
                    for (int y = 1 + n.r.nextInt(3); y > 0; y--) n.set(g.above(y), Blocks.CACTUS);
                }
                n.sprinkle(0.05, 3, s -> s.is(Blocks.SAND), Blocks.DEAD_BUSH);
            }
            case SNOWY -> {
                n.pool(4, -4, 2.6, 2, Blocks.ICE, Blocks.PACKED_ICE);
                for (int h : new int[] {9, 7, 6, 5}) n.conifer(n.spot(4.5, 9, 4), h, true, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LEAVES);
                stones(n, 2, 1.8, Blocks.STONE, Blocks.ANDESITE, Blocks.PACKED_ICE);
                n.sprinkle(0.3, 3, s -> s.is(Blocks.SNOW_BLOCK), Blocks.SNOW);
            }
            case JUNGLE -> {
                n.pool(4, 4, 2, 2.6, Blocks.WATER, Blocks.CLAY);
                n.tree(n.spot(5, 7.5, 3), 9, 3.1, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES);
                n.tree(n.spot(5, 8.5, 5), 6, 2.3, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES);
                stones(n, 2, 1.8, Blocks.MOSSY_COBBLESTONE, Blocks.MOSS_BLOCK, Blocks.STONE);
                for (int i = 0; i < 4; i++) {
                    BlockPos g = n.spot(4, 9, 2);
                    if (g != null) for (int y = 2 + n.r.nextInt(5); y > 0; y--) n.set(g.above(y), Blocks.BAMBOO);
                }
                n.sprinkle(0.06, 4, s -> s.is(Blocks.GRASS_BLOCK), Blocks.MELON);
                n.sprinkle(0.4, 2, s -> s.is(Blocks.GRASS_BLOCK), Blocks.FERN, Blocks.SHORT_GRASS, Blocks.FERN, Blocks.BLUE_ORCHID);
            }
            case CHERRY -> {
                n.pool(4, 3, 3, 2.2, Blocks.WATER, Blocks.CLAY);
                n.tree(n.spot(5, 8, 4), 6, 2.9, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES);
                n.tree(n.spot(5, 8.5, 6), 5, 2.4, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES);
                stones(n, 2, 1.8, Blocks.CALCITE, Blocks.STONE, Blocks.DIORITE);
                n.sprinkle(0.35, 2, s -> s.is(Blocks.GRASS_BLOCK), Blocks.PINK_PETALS, Blocks.SHORT_GRASS, Blocks.PINK_PETALS, Blocks.PINK_TULIP);
            }
            case MUSHROOM -> {
                n.pool(3, -5, 2.2, 1.8, Blocks.WATER, Blocks.CLAY);
                n.mushroom(n.spot(5, 7.5, 4), 7, 3.4, Blocks.MUSHROOM_STEM, Blocks.RED_MUSHROOM_BLOCK, Blocks.MUSHROOM_STEM);
                n.mushroom(n.spot(5, 8, 5), 5, 3, Blocks.MUSHROOM_STEM, Blocks.BROWN_MUSHROOM_BLOCK, Blocks.BROWN_MUSHROOM_BLOCK);
                n.mushroom(n.spot(5, 8.5, 4), 3, 1.9, Blocks.MUSHROOM_STEM, Blocks.RED_MUSHROOM_BLOCK, Blocks.MUSHROOM_STEM);
                stones(n, 2, 1.6, Blocks.STONE, Blocks.ANDESITE, Blocks.MOSSY_COBBLESTONE);
                n.sprinkle(0.14, 3, s -> s.is(Blocks.MYCELIUM), Blocks.RED_MUSHROOM, Blocks.BROWN_MUSHROOM);
            }
            case NETHER -> {
                n.pool(4, 4, 2.4, 2, Blocks.LAVA, Blocks.BLACKSTONE);
                n.mushroom(n.spot(5, 7.5, 4), 8, 3, Blocks.CRIMSON_STEM, Blocks.NETHER_WART_BLOCK, Blocks.SHROOMLIGHT);
                n.mushroom(n.spot(5, 8.5, 5), 5, 2.3, Blocks.CRIMSON_STEM, Blocks.NETHER_WART_BLOCK, Blocks.SHROOMLIGHT);
                stones(n, 2, 2, Blocks.BLACKSTONE, Blocks.BASALT, Blocks.MAGMA_BLOCK);
                n.sprinkle(0.3, 3, s -> s.is(Blocks.CRIMSON_NYLIUM), Blocks.CRIMSON_ROOTS, Blocks.CRIMSON_FUNGUS, Blocks.CRIMSON_ROOTS);
            }
            case END -> {
                for (int i = 0; i < 4; i++) {
                    BlockPos g = n.spot(4.5, 9, 4);
                    if (g != null) chorus(n, g.above(), 3 + n.r.nextInt(3), 0);
                }
                n.blocks.replaceAll((at, s) -> s.is(Blocks.CHORUS_PLANT) ? joined(n, at) : s);
                // An old spire.
                BlockPos g = n.spot(5, 8, 3);
                if (g != null) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                    for (int y = 0; y < 7 - 3 * (Math.abs(x) + Math.abs(z)) + n.r.nextInt(2); y++) n.set(g.offset(x, y, z), n.r.nextInt(4) == 0 ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN);
                }
                stones(n, 2, 1.8, Blocks.END_STONE, Blocks.END_STONE_BRICKS, Blocks.PURPUR_BLOCK);
            }
        }
    }

    private static void stones(Nature n, int count, double size, Block... rock) {
        for (int i = 0; i < count; i++) {
            BlockPos g = n.spot(5, 9.5, 3);
            if (g != null) n.boulder(g, size * (0.7 + n.r.nextDouble() * 0.5), () -> rock[n.r.nextInt(rock.length)]);
        }
    }

    private static void chorus(Nature n, BlockPos at, int height, int turns) {
        for (int y = 0; y < height; y++) n.set(at.above(y), Blocks.CHORUS_PLANT);
        BlockPos top = at.above(height);
        boolean grown = false;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (turns > 1 || n.r.nextInt(5) < 2 || n.blocks.containsKey(top.below().relative(d))) continue;
            chorus(n, top.below().relative(d), 1 + n.r.nextInt(2), turns + 1);
            grown = true;
        }
        if (!grown) n.set(top, Blocks.CHORUS_FLOWER);
    }

    private static BlockState joined(Nature n, BlockPos at) {
        BlockState s = Blocks.CHORUS_PLANT.defaultBlockState();
        for (Direction d : Direction.values()) {
            BlockState o = n.blocks.get(at.relative(d));
            s = s.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d), o != null && (o.is(Blocks.CHORUS_PLANT) || o.is(Blocks.CHORUS_FLOWER) || d == Direction.DOWN && o.is(Blocks.END_STONE)));
        }
        return s;
    }
}
