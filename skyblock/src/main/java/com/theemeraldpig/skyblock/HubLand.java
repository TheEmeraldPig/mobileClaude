package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Grows the hub: a square in a hilly valley, a pond with a waterfall in the north, a giant tree, old ruins and a market. */
final class HubLand {
    private static final int FALL = 10;
    private final Nature n = new Nature(12);
    private final List<BlockPos> stalls = new ArrayList<>();

    private HubLand() {}

    private static Block decor(String name) {
        return DungeonBlocks.DECOR.get(name);
    }

    static void build(ServerLevel level) {
        HubLand h = new HubLand();
        h.plan();
        h.n.place(level, Hub.CENTER);
        for (int i = 0; i < h.stalls.size(); i++) {
            Hub.Stall s = Hub.STALLS.get(i);
            BlockPos at = h.stalls.get(i);
            float yaw = (float) (Mth.atan2(at.getX(), -at.getZ()) * Mth.RAD_TO_DEG);
            Hub.npc(level, Vec3.atBottomCenterOf(Hub.CENTER.offset(at.above())), yaw, s.name(), s.command(), s.job(), s.clothes());
        }
        CompoundTag sign = new CompoundTag();
        sign.putString("id", "minecraft:text_display");
        sign.putString("text", Component.Serializer.toJson(Text.of("§b§lSOLO SKYBLOCK\n§fWelcome to the hub!\n§eRight-click someone to talk to them"), level.registryAccess()));
        sign.putString("billboard", "center");
        Entity e = EntityType.loadEntityRecursive(sign, level, x -> x);
        e.moveTo(Hub.CENTER.getX() + 0.5, Hub.TOP + 4.4, Hub.CENTER.getZ() - 6.5);
        level.addFreshEntity(e);
    }

    // ---- The land ----
    private double hills(double x, double z) {
        double d = Math.hypot(x, z), pond = Math.hypot(x / 8, (z + 14.5) / 6);
        double h = Nature.smooth((d - 11) / 18) * ((n.noise(x, z, 17, 10) * 0.5 + 0.5) * 7 + n.noise(x, z, 6, 11) * 0.8) * Nature.smooth((pond - 1) / 0.7);
        double cliff = Nature.smooth((-z - 18.5 + n.noise(x, z, 6, 12) * 1.5) / 3.5) * Math.exp(-Math.pow(x / 14, 2)) * Nature.smooth((40 + z) / 9);
        return Math.max(h, cliff * (15 + n.noise(x, z, 5, 13) * 3));
    }

    private double height(int x, int z) {
        double h = hills(x, z);
        for (BlockPos s : stalls) {
            double near = 1 - Nature.smooth((Math.hypot(x - s.getX(), z - s.getZ()) - 3.3) / 4);
            h = Mth.lerp(near, h, s.getY());
        }
        return h;
    }

    private Block rock(int x, int y, int z, int depth, boolean steep) {
        if (depth == 0 && !steep) return Blocks.GRASS_BLOCK;
        if (depth < 3 && !steep) return Blocks.DIRT;
        double v = n.noise(x + y * 0.7, z - y * 0.4, 6, 14);
        return v > 0.35 ? decor("mossy_sky_stone") : v < -0.55 ? Blocks.ANDESITE : y < -14 && v < 0 ? Blocks.DEEPSLATE : decor("sky_stone");
    }

    private void plan() {
        n.keepLeaves = true;
        int count = Hub.STALLS.size();
        for (int i = 0; i < count; i++) {
            double a = Math.toRadians(42 + i * 276.0 / (count - 1)), d = 15.5 + i % 2 * 3.5 + n.r.nextDouble();
            int x = (int) Math.round(Math.sin(a) * d), z = (int) Math.round(-Math.cos(a) * d);
            stalls.add(new BlockPos(x, (int) Math.round(hills(x, z)), z));
        }
        n.land(BlockPos.ZERO, 38, 17, this::height, this::rock);
        waterfall();
        square();
        for (int i = 0; i < count; i++) {
            path(stalls.get(i));
            n.use(stalls.get(i));
        }
        for (int i = 0; i < count; i++) stall(Hub.STALLS.get(i), stalls.get(i));
        ruins();
        giant(n.ground(-19, -19));
        for (int i = 0; i < 9; i++) {
            BlockPos g = n.spot(21, 34, 6);
            if (i % 3 == 0) n.tree(g, 6 + n.r.nextInt(3), 3.2, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES);
            else if (i % 3 == 1) n.tree(g, 6 + n.r.nextInt(3), 3, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
            else n.tree(g, 4 + n.r.nextInt(2), 2.2, Blocks.BIRCH_LOG, decor("sky_leaves"));
        }
        for (int i = 0; i < 14; i++) {
            BlockPos g = n.spot(11, 34, 5);
            if (g != null) n.boulder(g, 1.1 + n.r.nextDouble() * 1.7, () -> n.r.nextInt(3) == 0 ? decor("mossy_sky_stone") : decor("sky_stone"));
        }
        for (int i = 0; i < 12; i++) crystals(n.spot(12, 35, 4));
        n.sprinkle(0.42, 3, s -> s.is(Blocks.GRASS_BLOCK), Blocks.SHORT_GRASS, decor("star_grass"), Blocks.SHORT_GRASS, decor("sky_bloom"), Blocks.CORNFLOWER, decor("star_grass"), Blocks.AZURE_BLUET, Blocks.FERN);
        islets();
    }

    /** A stream on top of the cliff. Where it ends, the water falls by itself. */
    private void waterfall() {
        n.pool(0, -14, 7, 5, Blocks.WATER, Blocks.CLAY);
        int lip = -40;
        for (int z = -30; z < -14; z++) if (n.top(0, z) != null && n.top(0, z) >= FALL) lip = z;
        for (int z = -32; z <= lip; z++) {
            int bend = (int) Math.round(Math.sin(z * 0.45) * 1.4 * Math.min(1, (lip - z) / 4.0));
            for (int x = -3; x <= 3; x++) {
                BlockPos c = new BlockPos(bend + x, 0, z);
                if (n.tops.get(c) == null) continue;
                boolean water = Math.abs(x) <= 1 && z > -32;
                int want = water ? FALL - 1 : Math.max(n.tops.get(c), FALL + (Math.abs(x) == 2 ? n.r.nextInt(2) : 0));
                for (int y = Math.min(n.tops.get(c), want) - 2; y <= want; y++) n.set(c.atY(y), decor(n.r.nextInt(3) == 0 ? "mossy_sky_stone" : "sky_stone"));
                for (int y = want + 1; y < 30; y++) n.blocks.remove(c.atY(y));
                if (water) n.set(c.atY(FALL), Blocks.WATER);
                n.tops.put(c, want);
            }
        }
        // The water has washed out a way down to the pond.
        for (int z = lip + 1; z <= -14; z++) for (int x = -2; x <= 2; x++) {
            BlockPos c = new BlockPos(x, 0, z);
            for (int y = 1; y < 30; y++) n.blocks.remove(c.atY(y));
            n.set(c, Blocks.WATER);
            n.set(c.below(), Blocks.CLAY);
            n.set(c.below(2), decor("sky_stone"));
            n.tops.put(c, -1);
        }
        for (int i = 0; i < 26; i++) {
            int x = n.r.nextInt(17) - 8, z = -20 + n.r.nextInt(12);
            BlockPos g = n.ground(x, z);
            if (g != null && n.blocks.get(g) != null && n.blocks.get(g).is(Blocks.CLAY) && Math.abs(x) > 2 && n.blocks.get(g.above()).is(Blocks.WATER)) n.set(g.above(2), Blocks.LILY_PAD);
        }
    }

    private Block paving() {
        return switch (n.r.nextInt(9)) {
            case 0 -> Blocks.COARSE_DIRT;
            case 1 -> Blocks.GRAVEL;
            case 2 -> decor("mossy_sky_stone");
            default -> decor("sky_path");
        };
    }

    private void pave(int x, int z) {
        BlockPos g = n.ground(x, z);
        if (g != null && n.blocks.get(g).is(Blocks.GRASS_BLOCK)) n.set(g, paving());
    }

    private void square() {
        for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) {
            double d = Math.hypot(x, z) + n.noise(x, z, 5, 15) * 1.6;
            if (d < 7 || d < 8.5 && n.r.nextInt(3) == 0) pave(x, z);
        }
        // What is left of an old circle of stones.
        for (int i = 0; i < 16; i++) {
            double a = i * Mth.TWO_PI / 16;
            BlockPos g = n.ground((int) Math.round(Math.cos(a) * 3.4), (int) Math.round(Math.sin(a) * 3.4));
            if (n.r.nextInt(4) > 0) n.set(g, i % 4 == 0 ? decor("rune_stone") : decor("sky_bricks"));
        }
    }

    private void path(BlockPos to) {
        double side = (n.r.nextDouble() - 0.5) * 7, length = Math.hypot(to.getX(), to.getZ());
        for (double t = 0.3; t <= 1; t += 0.02) {
            double bend = Math.sin(t * Math.PI) * side, x = to.getX() * t - to.getZ() / length * bend, z = to.getZ() * t + to.getX() / length * bend;
            double wide = 1.35 + n.noise(x, z, 3, 16) * 0.5;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (Math.hypot(dx, dz) < wide) pave((int) Math.round(x) + dx, (int) Math.round(z) + dz);
        }
    }

    // ---- The market ----
    private void stall(Hub.Stall s, BlockPos at) {
        Direction out = Math.abs(at.getX()) > Math.abs(at.getZ()) ? at.getX() > 0 ? Direction.EAST : Direction.WEST : at.getZ() > 0 ? Direction.SOUTH : Direction.NORTH, side = out.getClockWise();
        for (int u = -3; u <= 3; u++) for (int v = -3; v <= 3; v++) {
            BlockPos c = at.relative(side, u).relative(out, v);
            for (int y = 1; y < 7; y++) n.blocks.remove(c.above(y));
            boolean corner = Math.abs(u) == 2 && Math.abs(v) == 2;
            if (Math.abs(u) < 3 && Math.abs(v) < 3 && !(corner && n.r.nextBoolean())) n.set(c, n.r.nextInt(4) == 0 ? paving() : n.r.nextInt(3) == 0 ? Blocks.STRIPPED_SPRUCE_WOOD : Blocks.SPRUCE_PLANKS);
        }
        // Crooked posts under a cloth that hangs lower in front.
        for (int u : new int[] {-2, 2}) {
            for (int y = 1; y <= 3; y++) n.set(at.relative(side, u).relative(out, -1).above(y), y == 1 ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.SPRUCE_FENCE);
            for (int y = 1; y <= 4; y++) n.set(at.relative(side, u).relative(out, 2).above(y), y < 3 ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.SPRUCE_FENCE);
        }
        for (int u = -3; u <= 3; u++) for (int v = -2; v <= 2; v++) {
            boolean edge = Math.abs(u) == 3;
            if (edge && n.r.nextInt(3) == 0) continue;
            int y = (v < 0 ? 4 : 5) - (edge ? 1 : 0);
            Block cloth = Math.floorMod(u, 2) == 0 ? s.roof() : Blocks.WHITE_WOOL;
            n.set(at.relative(side, u).relative(out, v).above(y), cloth);
            if (v == -2 && !edge && n.r.nextInt(3) == 0) n.set(at.relative(side, u).relative(out, -3).above(y), cloth);
        }
        BlockPos lamp = at.relative(side, n.r.nextBoolean() ? 1 : -1).relative(out, -1).above(3);
        n.blocks.put(lamp, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        n.set(at.relative(out, 1).above(4), decor("star_lantern"));
        // Goods, not too tidy.
        for (int u = -1; u <= 1; u++) {
            BlockPos c = at.relative(side, u).relative(out, 2).above();
            n.set(c, u == 0 || n.r.nextBoolean() ? s.prop() : decor("market_crate"));
            if (n.r.nextInt(3) == 0) n.set(c.above(), decor("market_crate"));
        }
        for (int i = 0; i < 4; i++) {
            BlockPos c = at.relative(side, (n.r.nextBoolean() ? 1 : -1) * (2 + n.r.nextInt(2))).relative(out, n.r.nextInt(3) - 1);
            Integer top = n.top(c.getX(), c.getZ());
            if (top != null && top == at.getY() && !n.blocks.containsKey(c.above())) n.set(c.above(), i == 0 ? Blocks.BARREL : i == 1 ? s.prop() : decor("market_crate"));
        }
    }

    // ---- Around it ----
    private void ruins() {
        for (int i = 0; i < 11; i++) {
            double a = i * Mth.TWO_PI / 11 + 0.3 + n.r.nextDouble() * 0.25, d = 8.8 + n.r.nextDouble() * 1.8;
            BlockPos g = n.ground((int) Math.round(Math.cos(a) * d), (int) Math.round(Math.sin(a) * d));
            if (g == null || !n.blocks.get(g).canOcclude() || n.blocks.containsKey(g.above()) || g.getZ() < -7) continue;
            n.use(g);
            int tall = 1 + n.r.nextInt(4);
            for (int y = 0; y <= tall; y++) n.set(g.above(y), n.r.nextInt(4) == 0 ? decor("mossy_sky_stone") : y == tall - 1 && tall > 2 ? decor("rune_stone") : decor("sky_bricks"));
            if (i % 2 == 0) n.set(g.above(tall + 1), decor("star_lantern"));
            // Pieces that fell off.
            for (int j = n.r.nextInt(3); j > 0; j--) {
                BlockPos f = n.ground(g.getX() + n.r.nextInt(3) - 1, g.getZ() + n.r.nextInt(3) - 1);
                if (f != null) n.soft(f.above(), n.r.nextBoolean() ? Blocks.STONE_BRICK_SLAB : Blocks.MOSSY_COBBLESTONE_SLAB);
            }
        }
    }

    private void crystals(BlockPos g) {
        if (g == null) return;
        for (int i = 0; i < 6; i++) {
            BlockPos c = n.ground(g.getX() + n.r.nextInt(4) - 1, g.getZ() + n.r.nextInt(4) - 1);
            if (c != null && n.blocks.containsKey(c) && n.blocks.get(c).canOcclude()) n.soft(c.above(), decor((g.getX() + g.getZ() & 1) == 0 ? "glowcap" : "sky_crystal"));
        }
    }

    /** Older than the hub. */
    private void giant(BlockPos g) {
        double x = 0, z = 0, lean = 0.8;
        int tall = 17;
        List<BlockPos> ends = new ArrayList<>();
        for (int y = -1; y <= tall; y++) {
            lean += n.r.nextGaussian() * 0.25;
            x += Math.cos(lean) * 0.16;
            z += Math.sin(lean) * 0.16;
            double wide = 1.3 + 2.2 * Math.exp(-y / 3.0) + 0.7 * (1 - y / (double) tall);
            for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
                // The bark has ribs.
                if (Math.hypot(dx, dz) < wide + Math.sin(Math.atan2(dz, dx) * 5 + y * 0.15) * 0.45) n.set(g.offset((int) Math.round(x) + dx, y, (int) Math.round(z) + dz), n.r.nextInt(9) == 0 ? Blocks.STRIPPED_DARK_OAK_WOOD : Blocks.DARK_OAK_WOOD);
            }
            if (y > 7 && y % 2 == 0 || y == tall) {
                BlockPos from = g.offset((int) Math.round(x), y, (int) Math.round(z));
                for (int i = 0; i < 2; i++) ends.add(n.branch(from, y * 1.9 + i * Math.PI + n.r.nextDouble(), 11 - (y - 8) * 0.55 + n.r.nextInt(2), 0.3 + n.r.nextDouble() * 0.35, Blocks.DARK_OAK_WOOD));
            }
        }
        for (int i = 0; i < 7; i++) {
            double a = i * Mth.TWO_PI / 7 + n.r.nextDouble() * 0.5;
            for (double d = 3; d < 7 + n.r.nextInt(3); d += 0.5) {
                a += n.r.nextGaussian() * 0.06;
                BlockPos c = n.ground(g.getX() + (int) Math.round(Math.cos(a) * d), g.getZ() + (int) Math.round(Math.sin(a) * d));
                if (c != null) n.set(d < 5 ? c.above() : c, Blocks.DARK_OAK_WOOD);
            }
        }
        for (BlockPos e : ends) n.blob(e, 3.1 + n.r.nextDouble() * 1.2, 1.45, decor("sky_leaves"));
        n.blob(g.offset((int) Math.round(x), tall + 1, (int) Math.round(z)), 4.5, 1.3, decor("sky_leaves"));
        for (BlockPos c : new ArrayList<>(n.blocks.keySet())) {
            BlockState s = n.blocks.get(c);
            if (!s.is(decor("sky_leaves")) || n.blocks.containsKey(c.below())) continue;
            int luck = n.r.nextInt(60);
            if (luck == 0) {
                int drop = 1 + n.r.nextInt(3);
                for (int y = 1; y <= drop; y++) n.soft(c.below(y), Blocks.CHAIN);
                n.soft(c.below(drop + 1), decor("star_lantern"));
            } else if (luck < 12) n.soft(c.below(), decor("glow_vine"));
        }
    }

    /** Bits of land that drift around the hub. */
    private void islets() {
        for (int i = 0; i < 7; i++) {
            double a = i * Mth.TWO_PI / 7 + 0.4 + n.r.nextDouble() * 0.4, d = 52 + n.r.nextDouble() * 9, size = 3.5 + n.r.nextDouble() * 3.5;
            BlockPos c = new BlockPos((int) (Math.cos(a) * d), n.r.nextInt(22) - 8, (int) (Math.sin(a) * d));
            n.land(c, size, size * 1.1, (x, z) -> Math.max(0, n.noise(x + c.getX(), z + c.getZ(), 5, 17)) * 1.5, this::rock);
            BlockPos g = n.ground(c.getX(), c.getZ());
            if (i % 3 == 0) crystals(g);
            else n.tree(g, 3 + n.r.nextInt(3), 2, Blocks.OAK_LOG, i % 2 == 0 ? decor("sky_leaves") : Blocks.OAK_LEAVES);
        }
    }
}
