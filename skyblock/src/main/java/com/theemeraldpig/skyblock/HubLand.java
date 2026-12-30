package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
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
        // The cliff climbs in ledges, each a bit crooked.
        double c = Nature.smooth((-z - 17 + n.noise(x, z, 7, 12) * 2.2) / 9) * Math.exp(-Math.pow(x / 14, 2)) * Nature.smooth((40 + z) / 9) * (18 + n.noise(x, z, 5, 13) * 2);
        double step = c / 3.7, on = Math.floor(step);
        return Math.max(h, c < 1 ? c : (on + Nature.smooth((step - on - 0.55) / 0.45)) * 3.7);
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
        // Wide bands that run through the whole island, not single blocks.
        double v = n.noise(x + y * 0.5, z - y * 1.6, 13, 14);
        return y < -14 && v < 0.2 ? Blocks.DEEPSLATE : v > 0.45 ? Blocks.STONE : v < -0.5 ? Blocks.ANDESITE : decor("sky_stone");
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
        steps();
        ruins();
        giant(n.ground(-19, -19));
        for (int i = 0; i < 9; i++) {
            BlockPos g = n.spot(21, 34, 6);
            if (i % 3 == 0) n.tree(g, 6 + n.r.nextInt(3), 3.2, Blocks.CHERRY_LOG, Blocks.CHERRY_LEAVES);
            else if (i % 3 == 1) n.tree(g, 6 + n.r.nextInt(3), 3, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
            else n.tree(g, 5 + n.r.nextInt(2), 2.4, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES);
        }
        for (int i = 0; i < 9; i++) {
            BlockPos g = n.spot(14, 34, 6);
            if (g != null) n.boulder(g, 1.2 + n.r.nextDouble() * 1.7, () -> decor("sky_stone"));
        }
        moss();
        plants();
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
                for (int y = Math.min(n.tops.get(c), want) - 2; y <= want; y++) n.set(c.atY(y), decor("sky_stone"));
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

    /** Moss lies on top of stone, more of it near the water. */
    private void moss() {
        for (BlockPos c : new ArrayList<>(n.blocks.keySet())) {
            BlockState above = n.blocks.get(c.above());
            if (!n.blocks.get(c).is(decor("sky_stone")) || above != null && above.canOcclude() || c.getY() < -3) continue;
            double wet = 1 - Nature.smooth((Math.hypot(c.getX(), c.getZ() + 16) - 6) / 14);
            if (n.noise(c.getX(), c.getZ(), 5, 18) + wet > 0.1) n.set(c, decor("mossy_sky_stone"));
        }
    }

    /** Every plant has its place: glowing ones in the shade of the giant tree, lush ones by the water, flowers in patches, crystals under rock faces. */
    private void plants() {
        for (BlockPos t : new ArrayList<>(n.tops.keySet())) {
            BlockPos g = t.atY(n.tops.get(t)), up = g.above();
            BlockState on = n.blocks.get(g);
            if (on == null || n.blocks.containsKey(up) || Math.hypot(g.getX(), g.getZ()) > 45) continue;
            double luck = n.r.nextDouble(), patch = n.noise(g.getX(), g.getZ(), 6, 7);
            boolean wall = false, water = false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockState side = n.blocks.get(up.relative(d, 1)), far = n.blocks.get(up.relative(d).above(2));
                wall |= side != null && far != null && side.canOcclude() && far.is(side.getBlock()) && !side.is(Blocks.DARK_OAK_WOOD);
                for (int i = 1; i <= 3; i++) water |= n.blocks.getOrDefault(g.relative(d, i), Blocks.AIR.defaultBlockState()).is(Blocks.WATER);
            }
            if (wall && !on.is(decor("sky_path")) && g.getZ() < -8 && stalls.stream().allMatch(s -> Math.hypot(s.getX() - g.getX(), s.getZ() - g.getZ()) > 6) && patch > 0.1 && luck < 0.5) n.set(up, decor("sky_crystal"));
            if (!on.is(Blocks.GRASS_BLOCK)) continue;
            double shade = Math.hypot(g.getX() + 19, g.getZ() + 19);
            Block b = null;
            if (shade < 10) b = luck < 0.1 && patch > 0 ? decor("glowcap") : luck < 0.3 ? decor("star_grass") : luck < 0.5 ? Blocks.FERN : null;
            else if (water) b = luck < 0.16 ? decor("sky_bloom") : luck < 0.45 ? decor("star_grass") : luck < 0.55 ? Blocks.FERN : null;
            else if (patch > 0.4) b = luck < 0.3 ? n.noise(g.getX(), g.getZ(), 15, 8) > 0 ? decor("sky_bloom") : Blocks.AZURE_BLUET : luck < 0.5 ? Blocks.SHORT_GRASS : null;
            else if (luck < 0.22) b = Blocks.SHORT_GRASS;
            if (b != null) n.soft(up, b);
        }
    }

    private final java.util.Set<BlockPos> paved = new java.util.HashSet<>();

    private void pave(int x, int z, Block b) {
        BlockPos g = n.ground(x, z);
        if (g == null || paved.contains(g) && b != decor("sky_path") || !n.blocks.get(g).canOcclude() && !n.blocks.get(g).is(Blocks.DIRT_PATH) || n.blocks.get(g).is(Blocks.CLAY)) return;
        n.set(g, b);
        if (b == decor("sky_path")) paved.add(g);
    }

    /** Laid in rings around a rune, worn off towards the grass. */
    private void square() {
        for (int x = -11; x <= 11; x++) for (int z = -11; z <= 11; z++) {
            double d = Math.hypot(x, z), worn = n.noise(x, z, 4, 15);
            if (d + worn * 1.3 > 8.6 || z < -8) continue;
            boolean ring = d >= 3.5 && d < 4.5 || d >= 6.6 && d < 7.6 && worn < 0.35;
            Block b = d < 0.5 || Math.abs(x) + Math.abs(z) == 4 && x * z == 0 ? decor("rune_stone") : d < 1.6 || ring ? decor("sky_bricks") : d > 7.6 ? Blocks.DIRT_PATH : decor("sky_path");
            BlockPos g = n.ground(x, z);
            if (g == null || !n.blocks.get(g).is(Blocks.GRASS_BLOCK)) continue;
            n.set(g, b);
            if (b != Blocks.DIRT_PATH) paved.add(g);
        }
    }

    /** Flat stones in the middle, trodden earth beside them, and steps where it gets higher. */
    private void path(BlockPos to) {
        double side = (n.r.nextDouble() - 0.5) * 7, length = Math.hypot(to.getX(), to.getZ());
        for (double t = 0.3; t <= 1; t += 0.02) {
            double bend = Math.sin(t * Math.PI) * side, x = to.getX() * t - to.getZ() / length * bend, z = to.getZ() * t + to.getX() / length * bend;
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                double d = Math.hypot(dx, dz) + n.noise(x + dx, z + dz, 3, 16) * 0.4;
                if (d < 1.9) pave((int) Math.round(x) + dx, (int) Math.round(z) + dz, d < 1.25 ? decor("sky_path") : Blocks.DIRT_PATH);
            }
        }
    }

    private void steps() {
        for (BlockPos g : paved) {
            if (n.blocks.containsKey(g.above())) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (!paved.contains(g.relative(d).above())) continue;
                stairs(g.above(), d, false);
                break;
            }
        }
    }

    private void stairs(BlockPos at, Direction towards, boolean upsideDown) {
        n.blocks.put(at.immutable(), Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, towards).setValue(StairBlock.HALF, upsideDown ? Half.TOP : Half.BOTTOM));
    }

    // ---- The market ----
    private void stall(Hub.Stall s, BlockPos at) {
        Direction out = Math.abs(at.getX()) > Math.abs(at.getZ()) ? at.getX() > 0 ? Direction.EAST : Direction.WEST : at.getZ() > 0 ? Direction.SOUTH : Direction.NORTH, side = out.getClockWise();
        for (int u = -3; u <= 3; u++) for (int v = -3; v <= 3; v++) {
            BlockPos c = at.relative(side, u).relative(out, v);
            for (int y = 1; y < 7; y++) n.blocks.remove(c.above(y));
            if (Math.abs(u) < 3 && Math.abs(v) < 3) n.set(c, Math.abs(u) == 2 || Math.abs(v) == 2 ? Blocks.STRIPPED_SPRUCE_WOOD : Blocks.SPRUCE_PLANKS);
        }
        for (int u : new int[] {-2, 2}) for (int v : new int[] {-2, 2}) for (int y = 1; y <= 3; y++) n.set(at.relative(side, u).relative(out, v).above(y), Blocks.SPRUCE_FENCE);
        // Thin cloth over boards, lower at the front and the back.
        for (int u = -3; u <= 3; u++) for (int v = -3; v <= 3; v++) {
            boolean low = Math.abs(v) == 3;
            BlockPos c = at.relative(side, u).relative(out, v).above(low ? 3 : 4);
            if (Math.abs(v) == 2) n.set(c, Math.floorMod(u, 2) == 0 ? s.roof() : Blocks.WHITE_WOOL);
            else n.blocks.put(c, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
            n.set(c.above(), Math.floorMod(u, 2) == 0 ? carpet(s.roof()) : Blocks.WHITE_CARPET);
        }
        n.set(at.relative(out, 1).above(3), decor("star_lantern"));
        // A counter at the back with what this stall is about, and a neat pile of crates beside it.
        for (int u = -1; u <= 1; u++) n.set(at.relative(side, u).relative(out, 2).above(), u == 0 ? s.prop() : decor("market_crate"));
        n.set(at.relative(side, 1).relative(out, 2).above(2), decor("market_crate"));
        int by = n.r.nextBoolean() ? 3 : -3;
        for (int v = 0; v <= 1; v++) {
            BlockPos c = at.relative(side, by).relative(out, v);
            Integer top = n.top(c.getX(), c.getZ());
            if (top != null && top == at.getY()) n.set(c.above(), v == 0 ? Blocks.BARREL : decor("market_crate"));
        }
    }

    private static Block carpet(Block wool) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(BuiltInRegistries.BLOCK.getKey(wool).getPath().replace("wool", "carpet")));
    }

    // ---- Around it ----
    private void ruins() {
        // Two columns frame the waterfall. Two more have fallen down since.
        column(-6, -7, 5, true);
        column(6, -7, 5, true);
        column(-8, 5, 3, false);
        column(8, 5, 2, false);
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(12 + i * 60);
            BlockPos g = null;
            // Beside the paths, not on them.
            for (double d = 9; d < 11.5 && g == null; d += 0.5) {
                BlockPos c = n.ground((int) Math.round(Math.cos(a) * d), (int) Math.round(Math.sin(a) * d));
                if (c != null && n.blocks.get(c).is(Blocks.GRASS_BLOCK) && !n.blocks.containsKey(c.above())) g = c;
            }
            if (g == null) continue;
            n.use(g);
            n.set(g, decor("sky_bricks"));
            n.set(g.above(), Blocks.STONE_BRICK_WALL);
            n.set(g.above(2), Blocks.SPRUCE_FENCE);
            n.set(g.above(3), Blocks.SPRUCE_FENCE);
            n.set(g.above(4), decor("star_lantern"));
        }
    }

    private void column(int x, int z, int tall, boolean whole) {
        BlockPos g = n.ground(x, z);
        if (g == null) return;
        n.use(g);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            BlockPos c = g.offset(dx, 0, dz);
            Integer top = n.top(c.getX(), c.getZ());
            if (top == null || Math.abs(top - g.getY()) > 1) return;
            for (int y = 0; y < 8; y++) n.blocks.remove(c.above(y + 1));
            n.set(c, decor("sky_bricks"));
        }
        for (int y = 1; y <= tall; y++) n.set(g.above(y), decor(y == 3 && whole ? "rune_stone" : "sky_bricks"));
        for (Direction d : Direction.Plane.HORIZONTAL) {
            stairs(g.relative(d).above(), d.getOpposite(), false);
            if (whole) stairs(g.relative(d).above(tall), d.getOpposite(), true);
        }
        if (whole) n.set(g.above(tall + 1), decor("star_lantern"));
        else n.set(g.above(tall + 1), Blocks.STONE_BRICK_SLAB);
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
            int luck = n.r.nextInt(80);
            if (luck == 0) {
                int drop = 1 + n.r.nextInt(3);
                for (int y = 1; y <= drop; y++) n.soft(c.below(y), Blocks.CHAIN);
                n.soft(c.below(drop + 1), decor("star_lantern"));
            } else if (luck < 7) for (int y = 1 + n.r.nextInt(4); y > 0; y--) n.soft(c.below(y), decor("glow_vine"));
        }
    }

    /** Bits of land that drift around the hub. */
    private void islets() {
        for (int i = 0; i < 7; i++) {
            double a = i * Mth.TWO_PI / 7 + 0.4 + n.r.nextDouble() * 0.4, d = 52 + n.r.nextDouble() * 9, size = 3.5 + n.r.nextDouble() * 3.5;
            BlockPos c = new BlockPos((int) (Math.cos(a) * d), n.r.nextInt(22) - 8, (int) (Math.sin(a) * d));
            n.land(c, size, size * 1.1, (x, z) -> Math.max(0, n.noise(x + c.getX(), z + c.getZ(), 5, 17)) * 1.5, this::rock);
            BlockPos g = n.ground(c.getX(), c.getZ());
            n.tree(g, 3 + n.r.nextInt(3), 2, i % 2 == 0 ? Blocks.CHERRY_LOG : Blocks.OAK_LOG, i % 2 == 0 ? Blocks.CHERRY_LEAVES : Blocks.OAK_LEAVES);
        }
    }
}
