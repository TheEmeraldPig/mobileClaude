package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * Plans floating islands with uneven shores, hanging rock, crooked trees, boulders and ponds. A plan is only a list of blocks
 * around 0, 0, 0, so that it can be shown (Projection) before it is built. The same seed always gives the same plan.
 */
final class Nature {
    interface Height {
        double at(int x, int z);
    }

    interface Rock {
        Block at(int x, int y, int z, int depth, boolean steep);
    }

    final Map<BlockPos, BlockState> blocks = new HashMap<>();
    /** How high the ground is. */
    final Map<BlockPos, Integer> tops = new HashMap<>();
    private final List<BlockPos> used = new ArrayList<>();
    final RandomSource r;
    private final SimplexNoise noise;
    /** Leaves that never fall. */
    boolean keepLeaves;

    Nature(long seed) {
        r = RandomSource.create(seed);
        noise = new SimplexNoise(r);
    }

    /** Between -1 and 1. Each layer is another pattern. */
    double noise(double x, double z, double size, int layer) {
        return noise.getValue(x / size + layer * 57.3, z / size - layer * 31.7);
    }

    static double smooth(double t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    void set(BlockPos at, Block b) {
        blocks.put(at.immutable(), b.defaultBlockState());
    }

    void soft(BlockPos at, Block b) {
        blocks.putIfAbsent(at.immutable(), b.defaultBlockState());
    }

    Integer top(int x, int z) {
        return tops.get(new BlockPos(x, 0, z));
    }

    BlockPos ground(int x, int z) {
        Integer y = top(x, z);
        return y == null ? null : new BlockPos(x, y, z);
    }

    // ---- Land ----
    void land(BlockPos center, double radius, double thick, Height height, Rock rock) {
        Map<BlockPos, Double> inside = new HashMap<>();
        // Only what hangs together with the middle.
        List<BlockPos> open = new ArrayList<>(List.of(BlockPos.ZERO));
        Set<BlockPos> seen = new HashSet<>(open);
        while (!open.isEmpty()) {
            BlockPos p = open.removeLast();
            int wx = p.getX() + center.getX(), wz = p.getZ() + center.getZ();
            double m = 1 - Math.sqrt(p.getX() * p.getX() + p.getZ() * p.getZ()) / radius + noise(wx, wz, radius * 0.8, 1) * 0.2 + noise(wx, wz, 4, 2) * 0.09;
            if (m <= 0 && !p.equals(BlockPos.ZERO)) continue;
            inside.put(p, m);
            for (Direction d : Direction.Plane.HORIZONTAL) if (seen.add(p.relative(d))) open.add(p.relative(d));
        }
        // Hills get lower towards the shore, which rounds off below.
        inside.forEach((p, m) -> tops.put(new BlockPos(p.getX() + center.getX(), 0, p.getZ() + center.getZ()),
            center.getY() + (int) Math.round(height.at(p.getX(), p.getZ()) * smooth(m / 0.32) - (radius > 20 ? 2.5 * (1 - smooth(m / 0.14)) : 0))));
        inside.forEach((p, m) -> {
            int x = p.getX() + center.getX(), z = p.getZ() + center.getZ(), top = top(x, z);
            boolean steep = false;
            for (Direction d : Direction.Plane.HORIZONTAL) steep |= Math.abs(tops.getOrDefault(new BlockPos(x, 0, z).relative(d), top) - top) > 1;
            double spikes = Math.max(0, noise(x, z, 5, 3) - 0.15) * thick * Math.min(1, m * 2.5);
            int bottom = center.getY() - (int) Math.round(1 + Math.pow(Math.max(0, m), 0.85) * thick * 1.15 + spikes + noise(x, z, 3, 4));
            for (int y = top; y >= Math.min(bottom, top - 1); y--) set(new BlockPos(x, y, z), rock.at(x, y, z, top - y, steep));
        });
    }

    /** Free, even ground somewhere between these distances. Null if there is none left. */
    BlockPos spot(double min, double max, int apart) {
        for (int i = 0; i < 80; i++) {
            double a = r.nextDouble() * Mth.TWO_PI, d = min + r.nextDouble() * (max - min);
            BlockPos g = ground((int) Math.round(Math.cos(a) * d), (int) Math.round(Math.sin(a) * d));
            if (g == null || !blocks.containsKey(g) || blocks.containsKey(g.above()) || !blocks.get(g).canOcclude()) continue;
            boolean good = used.stream().noneMatch(u -> u.distSqr(new BlockPos(g.getX(), 0, g.getZ())) < apart * apart);
            for (Direction s : Direction.Plane.HORIZONTAL) {
                Integer t = top(g.getX() + s.getStepX(), g.getZ() + s.getStepZ());
                good &= t != null && Math.abs(t - g.getY()) <= 1;
            }
            if (!good) continue;
            use(g);
            return g;
        }
        return null;
    }

    void use(BlockPos at) {
        used.add(new BlockPos(at.getX(), 0, at.getZ()));
    }

    /** A pond: it only takes ground that has higher or equal ground all around. */
    void pool(int cx, int cz, double rx, double rz, Block liquid, Block bed) {
        List<BlockPos> cells = new ArrayList<>();
        int level = Integer.MAX_VALUE;
        for (int x = (int) -rx - 1; x <= rx + 1; x++) for (int z = (int) -rz - 1; z <= rz + 1; z++) {
            if (Math.hypot(x / rx, z / rz) + noise(cx + x, cz + z, 4, 5) * 0.25 > 1 || top(cx + x, cz + z) == null) continue;
            cells.add(new BlockPos(cx + x, 0, cz + z));
            level = Math.min(level, top(cx + x, cz + z));
        }
        for (BlockPos c : cells) {
            boolean held = true;
            for (Direction d : Direction.Plane.HORIZONTAL) held &= tops.getOrDefault(c.relative(d), Integer.MIN_VALUE) >= level - 1 && blocks.containsKey(c.relative(d).atY(level));
            if (!held) continue;
            for (int y = top(c.getX(), c.getZ()); y > level; y--) blocks.remove(c.atY(y));
            set(c.atY(level), liquid);
            set(c.atY(level - 1), bed);
            tops.put(c, level - 1);
        }
    }

    void boulder(BlockPos at, double size, Supplier<Block> rock) {
        int n = Mth.ceil(size) + 1;
        double sx = 0.8 + r.nextDouble() * 0.5, sz = 0.8 + r.nextDouble() * 0.5;
        for (BlockPos p : BlockPos.betweenClosed(-n, -1, -n, n, n, n)) {
            double d = Math.sqrt(p.getX() * p.getX() * sx + p.getY() * p.getY() * 1.7 + p.getZ() * p.getZ() * sz) + noise(at.getX() + p.getX() + p.getY() * 1.3, at.getZ() + p.getZ(), 2.5, 6) * 0.6;
            BlockPos b = at.offset(p);
            Integer top = top(b.getX(), b.getZ());
            if (d < size && top != null && b.getY() >= top) soft(b, rock.get());
        }
    }

    /** Puts one of these on some of the ground. Each kind has its own patches. */
    void sprinkle(double chance, double from, java.util.function.Predicate<BlockState> on, Block... plants) {
        for (BlockPos t : new ArrayList<>(tops.keySet())) {
            BlockPos g = t.atY(tops.get(t));
            if (Math.hypot(g.getX(), g.getZ()) < from || !blocks.containsKey(g) || !on.test(blocks.get(g)) || blocks.containsKey(g.above())) continue;
            double patch = noise(g.getX(), g.getZ(), 7, 7) * 0.5 + 0.5;
            if (r.nextDouble() < chance * (0.3 + 1.4 * patch)) {
                double kind = noise(g.getX(), g.getZ(), 9, 8) * 0.5 + 0.5 + r.nextGaussian() * 0.15;
                set(g.above(), plants[Mth.clamp((int) (kind * plants.length), 0, plants.length - 1)]);
            }
        }
    }

    // ---- Things that grow ----
    private void log(BlockPos at, Block b, Direction.Axis axis) {
        BlockState s = b.defaultBlockState();
        blocks.put(at.immutable(), s.hasProperty(RotatedPillarBlock.AXIS) ? s.setValue(RotatedPillarBlock.AXIS, axis) : s);
    }

    private void leaf(BlockPos at, Block b) {
        BlockState s = b.defaultBlockState();
        if (s.hasProperty(LeavesBlock.DISTANCE)) s = keepLeaves ? s.setValue(LeavesBlock.PERSISTENT, true) : s.setValue(LeavesBlock.DISTANCE, 1);
        blocks.putIfAbsent(at.immutable(), s);
    }

    /** A ragged ball, flatter below. */
    void blob(BlockPos at, double size, double flat, Block b) {
        int n = Mth.ceil(size) + 1;
        for (BlockPos p : BlockPos.betweenClosed(-n, -n, -n, n, n, n)) {
            double y = p.getY() * (p.getY() < 0 ? flat * 1.5 : flat);
            double d = Math.sqrt(p.getX() * p.getX() + y * y + p.getZ() * p.getZ());
            if (d + noise.getValue((at.getX() + p.getX()) / 2.7, (at.getY() + p.getY()) / 2.7, (at.getZ() + p.getZ()) / 2.7) * 0.8 + r.nextDouble() * 0.4 < size) leaf(at.offset(p), b);
        }
    }

    /** Grows a branch and returns its end. */
    BlockPos branch(BlockPos from, double angle, double length, double rise, Block log) {
        double x = from.getX(), y = from.getY(), z = from.getZ();
        BlockPos at = from;
        for (double i = 0; i < length; i += 0.5) {
            angle += r.nextGaussian() * 0.12;
            x += Math.cos(angle) * 0.5;
            z += Math.sin(angle) * 0.5;
            y += rise * 0.5;
            at = BlockPos.containing(x + 0.5, y, z + 0.5);
            log(at, log, Math.abs(Math.cos(angle)) > Math.abs(Math.sin(angle)) ? Direction.Axis.X : Direction.Axis.Z);
        }
        return at;
    }

    /** A crooked trunk. Returns its top. */
    BlockPos trunk(BlockPos ground, int height, double lean, Block log) {
        double a = r.nextDouble() * Mth.TWO_PI, x = 0, z = 0;
        BlockPos at = ground;
        for (int y = 1; y <= height; y++) {
            if (y > 2) {
                a += r.nextGaussian() * 0.3;
                x += Math.cos(a) * lean;
                z += Math.sin(a) * lean;
            }
            BlockPos next = ground.offset((int) Math.round(x), y, (int) Math.round(z));
            // Without gaps where it bends.
            if (next.getX() != at.getX() || next.getZ() != at.getZ()) log(next.below(), log, Direction.Axis.Y);
            log(next, log, Direction.Axis.Y);
            at = next;
        }
        return at;
    }

    void tree(BlockPos ground, int height, double crown, Block log, Block leaves) {
        if (ground == null) return;
        BlockPos top = trunk(ground, height, 0.22, log);
        int arms = 2 + r.nextInt(3);
        double a = r.nextDouble() * Mth.TWO_PI;
        for (int i = 0; i < arms; i++) {
            BlockPos end = branch(top.below(1 + r.nextInt(2)), a + i * Mth.TWO_PI / arms, crown * (0.7 + r.nextDouble() * 0.5), 0.3 + r.nextDouble() * 0.4, log);
            blob(end, crown * (0.75 + r.nextDouble() * 0.3), 1.35, leaves);
        }
        blob(top.above(), crown, 1.2, leaves);
    }

    void conifer(BlockPos ground, int height, boolean snow, Block log, Block leaves) {
        if (ground == null) return;
        for (int y = 1; y < height; y++) log(ground.above(y), log, Direction.Axis.Y);
        for (int y = 2; y <= height + 1; y++) {
            double size = (height + 2 - y) * 0.36 * ((height - y) % 2 == 0 ? 1.15 : 0.6) + 0.35;
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (Math.hypot(x, z) + r.nextDouble() * 0.7 < size + 0.3) leaf(ground.offset(x, y, z), leaves);
        }
        if (snow) for (BlockPos p : new ArrayList<>(blocks.keySet())) if (blocks.get(p).is(leaves) && r.nextInt(3) > 0) soft(p.above(), Blocks.SNOW);
    }

    void palm(BlockPos ground, int height, Block log, Block leaves) {
        if (ground == null) return;
        BlockPos top = trunk(ground, height, 0.35, log);
        leaf(top.above(), leaves);
        for (int i = 0; i < 7; i++) {
            double a = i * Mth.TWO_PI / 7 + r.nextDouble() * 0.4;
            for (double d = 0.5; d < 3.6 + r.nextDouble(); d += 0.5) leaf(top.offset((int) Math.round(Math.cos(a) * d), (int) Math.round(1 - d * d * 0.16), (int) Math.round(Math.sin(a) * d)), leaves);
        }
    }

    /** A giant mushroom or fungus. */
    void mushroom(BlockPos ground, int height, double size, Block stem, Block cap, Block spots) {
        if (ground == null) return;
        BlockPos top = trunk(ground, height, 0.15, stem);
        int n = Mth.ceil(size) + 1;
        for (BlockPos p : BlockPos.betweenClosed(-n, -2, -n, n, 2, n)) {
            // The rim hangs down.
            double d = Math.hypot(p.getX(), p.getZ()), y = 1.4 - d * d / size / size * 2.6 + r.nextDouble() * 0.5;
            if (d < size + 0.3 && p.getY() <= y && p.getY() > y - 1.7) soft(top.offset(p), r.nextInt(7) == 0 ? spots : cap);
        }
    }

    // ---- Building ----
    void place(ServerLevel level, BlockPos center) {
        blocks.entrySet().stream().sorted(Comparator.comparingInt(e -> e.getKey().getY()))
            .forEach(e -> level.setBlock(center.offset(e.getKey()), e.getValue(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
    }
}
