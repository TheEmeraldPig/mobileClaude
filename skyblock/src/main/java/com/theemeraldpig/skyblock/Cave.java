package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.Vec3;

/**
 * The cave of one dungeon run: chambers joined by winding tunnels that fork and meet again. It is planned in a grid first
 * and checked: every chamber can be walked to, and the boss only through the seal.
 */
final class Cave {
    static final int W = 118, H = 40, D = 152;
    private static final byte ROCK = 0, AIR = 1, LAMP = 2, SPIKES = 3, POT = 4, SEAL = 5;

    enum Kind { START, DEN, BOSS, NOOK, PASS }

    static final class Node {
        final Kind kind;
        final int x, y, z, r;
        Theme theme;

        Node(Kind kind, int x, int y, int z, int r) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.z = z;
            this.r = r;
        }

        double distance(double px, double pz) {
            return Math.hypot(px - x, pz - z);
        }
    }

    final List<Node> nodes = new ArrayList<>();
    private final byte[] cells = new byte[W * H * D];
    private final boolean[] road = new boolean[W * D];
    private final RandomSource random;
    private final SimplexNoise noise;
    private final List<Vec3> lamps = new ArrayList<>();

    private Cave(RandomSource random) {
        this.random = random;
        noise = new SimplexNoise(random);
    }

    static Cave make(RandomSource random, Dungeon.Mode mode) {
        while (true) {
            Cave c = new Cave(random);
            if (mode == Dungeon.Mode.WAVES) c.planArena();
            else c.planMaze(mode == Dungeon.Mode.RUSH);
            c.decorate();
            if (c.sound()) return c;
        }
    }

    Node node(Kind kind) {
        return nodes.stream().filter(n -> n.kind == kind).findFirst().orElse(null);
    }

    // ---- Planning ----

    /** Nine chambers on a crooked grid, joined at random, and the boss behind one of the far ones. */
    private void planMaze(boolean rush) {
        List<Kind> kinds = new ArrayList<>(List.of(Kind.DEN, Kind.DEN, Kind.DEN, Kind.DEN, Kind.NOOK, Kind.NOOK, Kind.PASS, Kind.PASS));
        for (int i = kinds.size() - 1; i > 0; i--) Collections.swap(kinds, i, random.nextInt(i + 1));
        int start = random.nextInt(3), end = 6 + random.nextInt(3);
        kinds.add(start, Kind.START);
        for (int i = 0; i < 9; i++) {
            Kind k = kinds.get(i);
            int r = switch (k) {
                case DEN -> rush ? 12 : 9 + random.nextInt(3);
                case NOOK, START -> 6;
                default -> 5;
            };
            add(k, 24 + 34 * (i % 3), 24 + 34 * (i / 3), r, 6);
        }
        add(Kind.BOSS, 24 + 34 * (end % 3), 24 + 68 + 38, 15, 2);
        List<int[]> links = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            if (i % 3 < 2) links.add(new int[] {i, i + 1});
            if (i < 6) links.add(new int[] {i, i + 3});
        }
        for (int i = links.size() - 1; i > 0; i--) Collections.swap(links, i, random.nextInt(i + 1));
        int[] group = new int[9];
        for (int i = 0; i < 9; i++) group[i] = i;
        for (int[] l : links) {
            int a = group[l[0]], b = group[l[1]];
            // Links that aren't needed make loops, so there is more than one way around.
            if (a == b && random.nextInt(5) > 1) continue;
            for (int i = 0; i < 9; i++) if (group[i] == b) group[i] = a;
            tunnel(nodes.get(l[0]), nodes.get(l[1]));
        }
        List<Vec3> last = tunnel(nodes.get(end), node(Kind.BOSS));
        for (Node n : nodes) chamber(n);
        seal(last);
    }

    /** One great cavern with four side caves the monsters come out of. */
    private void planArena() {
        nodes.add(new Node(Kind.DEN, W / 2, 14, D / 2, 17));
        double turn = random.nextDouble() * Math.PI;
        for (int i = 0; i < 4; i++) {
            double a = turn + i * Math.PI / 2 + random.nextDouble() * 0.5;
            nodes.add(new Node(Kind.PASS, W / 2 + (int) (Math.cos(a) * 36), 14 + random.nextInt(9) - 4, D / 2 + (int) (Math.sin(a) * 36), 7));
        }
        for (int i = 1; i <= 4; i++) {
            tunnel(nodes.get(0), nodes.get(i));
            if (random.nextInt(3) > 0) tunnel(nodes.get(i), nodes.get(i % 4 + 1));
        }
        for (Node n : nodes) chamber(n);
    }

    private void add(Kind k, int x, int z, int r, int jitter) {
        nodes.add(new Node(k, x + random.nextInt(2 * jitter + 1) - jitter, 14 + random.nextInt(9) - 4, z + random.nextInt(2 * jitter + 1) - jitter, r));
    }

    private void chamber(Node n) {
        carve(n.x, n.y, n.z, n.r, Math.min(12, 4 + n.r * 0.6), 0.3);
    }

    /** A bent tunnel; returns the points along its floor. */
    private List<Vec3> tunnel(Node a, Node b) {
        Vec3 from = new Vec3(a.x, a.y, a.z), to = new Vec3(b.x, b.y, b.z), across = to.subtract(from).multiply(1, 0, 1).normalize().yRot(Mth.HALF_PI);
        double bend = (8 + random.nextInt(9)) * (random.nextBoolean() ? 1 : -1), snake = 2 + random.nextInt(3);
        int steps = (int) from.distanceTo(to);
        List<Vec3> out = new ArrayList<>();
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps, side = Math.sin(t * Math.PI);
            Vec3 at = from.lerp(to, t).add(across.scale(side * bend + Math.sin(t * 9) * side * snake));
            at = new Vec3(Mth.clamp(at.x, 6, W - 7), at.y, Mth.clamp(at.z, 6, D - 7));
            out.add(at);
            carve(at.x, (int) Math.round(at.y), at.z, 3 + noise.getValue(at.x / 9, at.z / 9) * 0.6, 5, 0.15);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) road[column((int) at.x + x, (int) at.z + z)] = true;
            if (i % 7 == 3) lamps.add(at);
        }
        return out;
    }

    /** Digs a hollow with a floor that rises and a roof that falls towards its uneven edge. */
    private void carve(double cx, int floor, double cz, double r, double height, double rough) {
        int reach = (int) (r * (1 + rough)) + 1;
        for (int x = Math.max(2, (int) cx - reach); x <= Math.min(W - 3, cx + reach); x++) for (int z = Math.max(2, (int) cz - reach); z <= Math.min(D - 3, cz + reach); z++) {
            double d = Math.hypot(x - cx, z - cz) / (r * (1 + rough * noise.getValue(x / 8.0, z / 8.0)));
            if (d >= 1) continue;
            int low = floor + 1 + (int) (d * d * d * 1.7);
            double top = floor + 2.5 + (height - 1.5) * Math.sqrt(1 - d * d) * (1 + 0.25 * noise.getValue(x / 5.0 + 50, z / 5.0));
            for (int y = low; y <= Math.min(H - 2, top); y++) cells[cell(x, y, z)] = AIR;
        }
    }

    private void seal(List<Vec3> path) {
        int i = path.size() * 45 / 100;
        Vec3 at = path.get(i), along = path.get(i + 2).subtract(path.get(i - 2)).multiply(1, 0, 1).normalize();
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) for (int y = -2; y <= 9; y++) {
            int c = cell((int) at.x + x, (int) at.y + y, (int) at.z + z);
            if (Math.abs(x * along.x + z * along.z) < 1 && cells[c] == AIR) cells[c] = SEAL;
        }
    }

    /** Drip stones, pillars, lamps, spikes and pots, off the road. */
    private void decorate() {
        for (Node n : nodes) {
            for (int i = 0; i < n.r * n.r / 5; i++) {
                int x = n.x + random.nextInt(2 * n.r) - n.r, z = n.z + random.nextInt(2 * n.r) - n.r;
                if (n.distance(x, z) < 4 || n.distance(x, z) > n.r - 1 || road(x, z)) continue;
                int floor = floor(x, n.y + 3, z);
                if (floor < 0) continue;
                int top = floor;
                while (cells[cell(x, top, z)] == AIR) top++;
                int kind = random.nextInt(10), h = 1 + random.nextInt(3);
                if (kind < 2 && n.r > 8) {
                    // A pillar that is thicker at both ends.
                    for (int y = floor; y < top; y++) {
                        cells[cell(x, y, z)] = ROCK;
                        if (y < floor + 2 || y > top - 3) for (Direction d : Direction.Plane.HORIZONTAL) if (!road(x + d.getStepX(), z + d.getStepZ())) fill(x + d.getStepX(), y, z + d.getStepZ());
                    }
                } else if (kind < 4) for (int y = floor; y < Math.min(floor + h, top); y++) cells[cell(x, y, z)] = ROCK;
                else if (kind < 7) for (int y = top - 1; y >= Math.max(top - h, floor + 4); y--) cells[cell(x, y, z)] = ROCK;
                else cells[cell(x, floor, z)] = kind == 7 ? POT : SPIKES;
            }
            lamps.add(new Vec3(n.x, n.y, n.z));
            for (int i = 0; i < n.r / 2; i++) {
                double a = Mth.TWO_PI * (i + random.nextDouble() * 0.6) / (n.r / 2);
                double x = n.x, z = n.z;
                while (cells[cell((int) x, n.y + 4, (int) z)] == AIR) {
                    x += Math.cos(a) * 0.5;
                    z += Math.sin(a) * 0.5;
                }
                cells[cell((int) x, n.y + 4, (int) z)] = LAMP;
            }
        }
        for (Vec3 l : lamps) {
            int y = (int) Math.round(l.y) + 2;
            while (cells[cell((int) l.x, y, (int) l.z)] == AIR) y++;
            if (cells[cell((int) l.x, y, (int) l.z)] == ROCK) cells[cell((int) l.x, y, (int) l.z)] = LAMP;
        }
    }

    private void fill(int x, int y, int z) {
        if (cells[cell(x, y, z)] == AIR) cells[cell(x, y, z)] = ROCK;
    }

    /** Whether everything can be reached, and the boss only once the seal is gone. */
    private boolean sound() {
        Node start = node(Kind.START), boss = node(Kind.BOSS);
        int[] from = field(List.of(start == null ? nodes.get(0) : start));
        for (Node n : nodes) if ((at(from, n) >= 0) == (n == boss)) return false;
        if (boss == null) return true;
        byte[] kept = cells.clone();
        open();
        boolean ok = at(field(List.of(start)), boss) > 0;
        System.arraycopy(kept, 0, cells, 0, kept.length);
        return ok;
    }

    // ---- Finding the way ----

    private static int cell(int x, int y, int z) {
        return (Mth.clamp(y, 0, H - 1) * D + Mth.clamp(z, 0, D - 1)) * W + Mth.clamp(x, 0, W - 1);
    }

    private static int column(int x, int z) {
        return Mth.clamp(z, 0, D - 1) * W + Mth.clamp(x, 0, W - 1);
    }

    private boolean road(int x, int z) {
        return road[column(x, z)];
    }

    private boolean open(int x, int y, int z) {
        byte c = cells[cell(x, y, z)];
        return c == AIR || c == SPIKES || c == POT;
    }

    boolean open(BlockPos p) {
        return p.getX() > 0 && p.getX() < W && p.getZ() > 0 && p.getZ() < D && p.getY() > 0 && p.getY() < H && open(p.getX(), p.getY(), p.getZ());
    }

    private boolean stand(int x, int y, int z) {
        return open(x, y, z) && open(x, y + 1, z) && !open(x, y - 1, z);
    }

    /** The height to stand at in this column, looking down from here; -1 if there is none. */
    int floor(int x, int y, int z) {
        for (int i = 0; i < 12 && y - i > 0; i++) if (stand(x, y - i, z)) return y - i;
        return -1;
    }

    BlockPos center(Node n) {
        return new BlockPos(n.x, floor(n.x, n.y + 3, n.z), n.z);
    }

    /** How many steps it is from everywhere to the nearest of these chambers; -1 where there is no way. */
    int[] field(Collection<Node> goals) {
        int[] out = new int[cells.length], queue = new int[cells.length];
        Arrays.fill(out, -1);
        int head = 0, tail = 0;
        for (Node n : goals) {
            BlockPos c = center(n);
            if (c.getY() < 0) continue;
            queue[tail++] = cell(c.getX(), c.getY(), c.getZ());
            out[queue[tail - 1]] = 0;
        }
        while (head < tail) {
            int c = queue[head++], x = c % W, z = c / W % D, y = c / W / D;
            for (Direction d : Direction.Plane.HORIZONTAL) for (int up = -1; up <= 1; up++) {
                int to = cell(x + d.getStepX(), y + up, z + d.getStepZ());
                if (out[to] >= 0 || !stand(x + d.getStepX(), y + up, z + d.getStepZ())) continue;
                out[to] = out[c] + 1;
                queue[tail++] = to;
            }
        }
        return out;
    }

    private int at(int[] field, Node n) {
        BlockPos c = center(n);
        return c.getY() < 0 ? -1 : field[cell(c.getX(), c.getY(), c.getZ())];
    }

    int at(int[] field, BlockPos p) {
        int y = floor(p.getX(), p.getY(), p.getZ());
        return y < 0 ? -1 : field[cell(p.getX(), y, p.getZ())];
    }

    /** The next steps downhill in a field from field(). */
    List<BlockPos> way(int[] field, BlockPos p, int steps) {
        List<BlockPos> out = new ArrayList<>();
        BlockPos at = new BlockPos(p.getX(), floor(p.getX(), p.getY(), p.getZ()), p.getZ());
        int far = at.getY() < 0 ? -1 : field[cell(at.getX(), at.getY(), at.getZ())];
        while (far > 0 && out.size() < steps) {
            BlockPos next = null;
            for (Direction d : Direction.Plane.HORIZONTAL) for (int up = -1; up <= 1; up++) {
                BlockPos to = at.relative(d).above(up);
                // Of several equally short ways the one on the road.
                if (open(to) && field[cell(to.getX(), to.getY(), to.getZ())] == far - 1 && (next == null || road(to.getX(), to.getZ()))) next = to;
            }
            if (next == null) break;
            out.add(at = next);
            far--;
        }
        return out;
    }

    /** Somewhere to stand in this chamber, at least so far from its middle. */
    BlockPos spot(Node n, int away) {
        for (int i = 0; i < 40; i++) {
            int x = n.x + random.nextInt(2 * n.r) - n.r, z = n.z + random.nextInt(2 * n.r) - n.r, y = floor(x, n.y + 3, z);
            if (y >= 0 && n.distance(x, z) >= away && n.distance(x, z) < n.r - 1 && open(x, y + 2, z) && cells[cell(x, y, z)] == AIR) return new BlockPos(x, y, z);
        }
        return center(n);
    }

    // ---- Building ----

    /** Opens the seal in the plan and returns where it was. */
    List<BlockPos> open() {
        List<BlockPos> out = new ArrayList<>();
        for (int c = 0; c < cells.length; c++) {
            if (cells[c] != SEAL) continue;
            cells[c] = AIR;
            out.add(new BlockPos(c % W, c / W / D, c / W % D));
        }
        return out;
    }

    /** Only the skin of the cave is placed; nobody sees what is behind it. */
    void build(ServerLevel level, BlockPos origin) {
        BlockPos.MutableBlockPos to = new BlockPos.MutableBlockPos();
        for (int y = 0; y < H; y++) for (int z = 0; z < D; z++) for (int x = 0; x < W; x++) {
            byte c = cells[cell(x, y, z)];
            if (c == AIR || c == ROCK && !skin(x, y, z)) continue;
            Theme t = theme(x, z);
            BlockState s = (switch (c) {
                case LAMP -> DungeonBlocks.LAMPS.get(t);
                case SPIKES -> DungeonBlocks.SPIKES;
                case POT -> DungeonBlocks.POT;
                case SEAL -> DungeonBlocks.SEAL;
                default -> road(x, z) && open(x, y + 1, z) && random.nextInt(6) > 0 ? DungeonBlocks.BRICKS.get(t)
                    : noise.getValue(x / 7.0, y / 7.0, z / 7.0) > 0.62 ? t.accent : DungeonBlocks.ROCKS.get(t);
            }).defaultBlockState();
            level.setBlock(to.setWithOffset(origin, x, y, z), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private boolean skin(int x, int y, int z) {
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++) if (cells[cell(x + i, y + j, z + k)] != ROCK) return true;
        return false;
    }

    private Theme theme(int x, int z) {
        Node best = nodes.get(0);
        for (Node n : nodes) if (n.distance(x, z) - n.r < best.distance(x, z) - best.r) best = n;
        return best.theme;
    }
}
