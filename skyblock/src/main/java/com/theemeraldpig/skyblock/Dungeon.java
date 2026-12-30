package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Clearable;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * One run through a gate: a cave in the dungeon dimension, built for one player and removed afterwards. The theme decides
 * look and monsters, the mode what happens in it, the rank how hard it is and what it pays.
 */
public final class Dungeon {
    static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, DungeonBlocks.id("dungeon"));
    /** Each theme has its own biome, in stripes this wide. See worldgen/biome and dimension/dungeon.json. */
    private static final int STRIPE = 2048;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("soloskyblock:dungeon", Comparator.comparingLong(ChunkPos::toLong));
    private static final long COOLDOWN = 10 * 60 * 20;
    private static final List<Dungeon> RUNS = new ArrayList<>();

    /** Names are saved as gate:E and so on. */
    public enum Rank {
        E(1, 1500, 200, 60, "common", BuiltInLootTables.SIMPLE_DUNGEON),
        D(10, 4000, 600, 110, "common", BuiltInLootTables.ABANDONED_MINESHAFT),
        C(20, 10000, 1500, 200, "rare", BuiltInLootTables.DESERT_PYRAMID),
        B(35, 25000, 4000, 350, "rare", BuiltInLootTables.STRONGHOLD_CORRIDOR),
        A(50, 60000, 10000, 600, "epic", BuiltInLootTables.BASTION_TREASURE),
        S(75, 150000, 25000, 1000, "legendary", BuiltInLootTables.END_CITY_TREASURE);

        final int level, money, xp, bossHealth;
        final String key;
        final ResourceKey<LootTable> loot;

        Rank(int level, int money, int xp, int bossHealth, String key, ResourceKey<LootTable> loot) {
            this.level = level;
            this.money = money;
            this.xp = xp;
            this.bossHealth = bossHealth;
            this.key = key;
            this.loot = loot;
        }

        /** The rank of a player of this level. */
        static Rank of(int level) {
            Rank best = E;
            for (Rank r : values()) if (level >= r.level) best = r;
            return best;
        }
    }

    /** Names of the last two are saved with their cooldowns. */
    public enum Mode {
        RAID("§a§lRaid", Items.IRON_DOOR, 1, "Clear four dens in any order to", "break the seal, then beat the boss.", "Side caves hide treasure"),
        WAVES("§c§lEndless Waves", Items.CLOCK, 5, "Hold out as long as you can.", "Every wave pays, even if you fall;", "a boss comes every fifth wave"),
        RUSH("§6§lBoss Rush", Items.WITHER_SKELETON_SKULL, 20, "Four bosses in any order, then", "the last one. Pays almost double");

        final String title;
        final Item icon;
        final int level;
        final String[] about;

        Mode(String title, Item icon, int level, String... about) {
            this.title = title;
            this.icon = icon;
            this.level = level;
            this.about = about;
        }

        /** Raids keep the key that gates had before there were modes. */
        String key(Rank r) { return (this == RAID ? "gate:" : name().toLowerCase(Locale.ROOT) + ":") + r; }
    }

    /** A chamber with something to beat. It sleeps until the player comes near. */
    static final class Den {
        final Cave.Node node;
        final List<Mob> mobs = new ArrayList<>();
        boolean awake, cleared, elite;
        Mob boss;

        Den(Cave.Node node) { this.node = node; }
    }

    final List<Den> dens = new ArrayList<>();
    final List<Blessing> blessings = new ArrayList<>();
    final Map<BlockPos, List<Blessing>> altars = new HashMap<>();
    private final ServerPlayer p;
    private final Theme theme;
    private final Mode mode;
    private final Rank rank;
    private final ServerLevel level;
    private final BlockPos origin;
    private final ServerLevel backLevel;
    private final BlockPos back;
    private final ServerBossEvent bar = new ServerBossEvent(Text.of(""), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
    private final Cave cave;
    /** Steps to the next goal from everywhere, for the trail on the floor. */
    private int[] trail;
    int cleared, wave;
    private int ticks, leaving, pause;
    private boolean ended;
    private Vec3 safe;

    private Dungeon(ServerPlayer p, Theme theme, Mode mode, Rank rank, ServerLevel level) {
        this.p = p;
        this.theme = theme;
        this.mode = mode;
        this.rank = rank;
        this.level = level;
        backLevel = p.serverLevel();
        back = p.blockPosition();
        int slot = 0;
        while (taken(theme, slot)) slot++;
        origin = corner(theme, slot);
        cave = Cave.make(RandomSource.create(), mode);
        List<Theme> others = new ArrayList<>(List.of(Theme.values()));
        others.remove(theme);
        Collections.shuffle(others);
        for (Cave.Node n : cave.nodes) {
            n.theme = mode == Mode.RUSH && n.kind != Cave.Kind.BOSS ? others.get(cave.nodes.indexOf(n) % 4) : theme;
            if (n.kind != Cave.Kind.DEN && n.kind != Cave.Kind.BOSS) continue;
            if (mode == Mode.RUSH && n.kind == Cave.Kind.DEN) n.theme = others.get(dens.size());
            dens.add(new Den(n));
        }
        if (mode == Mode.RAID) dens.get(level.random.nextInt(4)).elite = true;
    }

    private static BlockPos corner(Theme t, int slot) {
        return new BlockPos((slot * Theme.values().length + t.ordinal()) * STRIPE + (STRIPE - Cave.W) / 2, 4, (STRIPE - Cave.D) / 2);
    }

    static boolean taken(Theme t, int slot) {
        return RUNS.stream().anyMatch(r -> r.origin.equals(corner(t, slot)));
    }

    static Dungeon of(Entity p) {
        for (Dungeon r : RUNS) if (r.p == p) return r;
        return null;
    }

    /** Works on the client too. */
    static boolean inside(Entity e) {
        return e.level().dimension() == DIMENSION;
    }

    /** For someone who joins without a run, also in the place where dungeons were before 1.4.0. */
    static boolean lost(ServerPlayer p) {
        return of(p) == null && (inside(p) || p.level().dimension() == Level.OVERWORLD && p.getX() >= 100_000 && p.getX() < 104_100 && p.getY() > 198 && p.getY() < 210);
    }

    List<Mob> mobs() {
        return dens.stream().flatMap(d -> d.mobs.stream()).toList();
    }

    static int blessings(ServerPlayer p, Blessing b) {
        Dungeon run = of(p);
        return run == null ? 0 : Collections.frequency(run.blessings, b);
    }

    static int bonus(ServerPlayer p, Leveling.Stat stat) {
        Dungeon run = of(p);
        return run == null ? 0 : run.blessings.stream().filter(b -> b.stat == stat).mapToInt(b -> b.amount).sum();
    }

    static long cooldown(PlayerData d, Mode m, Rank r) {
        Long last = d.stats.get(m.key(r));
        return last == null ? 0 : Math.max(0, last + (long) (COOLDOWN * (1 - Math.min(100, Ranks.of(d).gateWait) / 100)) - d.playTicks);
    }

    static Dungeon enter(ServerPlayer p, Theme theme, Mode mode, Rank rank) {
        PlayerData d = PlayerData.of(p);
        int needs = Math.max(rank.level, Math.max(theme.level, mode.level));
        ServerLevel level = p.server.getLevel(DIMENSION);
        String no = level == null ? "The dungeon dimension is missing. Restart the world to load it." : Leveling.level(d) < needs ? "You need to be level " + needs + " for this."
            : of(p) != null ? "You are already in a dungeon." : cooldown(d, mode, rank) > 0 ? "This gate opens again in " + Text.time(cooldown(d, mode, rank) / 20) + "."
            : p.level().getDifficulty() == Difficulty.PEACEFUL ? "Dungeons need a difficulty above Peaceful."
            : !p.onGround() && !p.isCreative() ? "Stand on solid ground first." : null;
        if (no != null) {
            Text.send(p, "§c" + no);
            Sounds.no(p);
            return null;
        }
        d.stats.put(mode.key(rank), d.playTicks);
        Dungeon run = new Dungeon(p, theme, mode, rank, level);
        RUNS.add(run);
        p.closeContainer();
        p.stopRiding();
        run.ticket(true);
        run.wipe();
        run.cave.build(level, run.origin);
        for (Cave.Node n : run.cave.nodes) if (n.kind == Cave.Kind.NOOK) run.chest(n);
        Cave.Node start = run.cave.node(mode == Mode.WAVES ? Cave.Kind.DEN : Cave.Kind.START);
        run.safe = Vec3.atBottomCenterOf(run.origin.offset(run.cave.center(start)));
        run.aim();
        // Look along the trail.
        List<BlockPos> way = run.cave.way(run.trail, run.cave.center(start), 8);
        BlockPos ahead = way.isEmpty() ? BlockPos.ZERO : way.get(way.size() - 1).subtract(run.cave.center(start));
        p.teleportTo(level, run.safe.x, run.safe.y, run.safe.z, (float) (Mth.atan2(-ahead.getX(), ahead.getZ()) * Mth.RAD_TO_DEG), 0);
        if (mode == Mode.WAVES) run.wave();
        run.bar.addPlayer(p);
        Text.send(p, theme.color + "You enter the " + theme.title + " §8(" + rank + "-Rank " + mode.title.substring(4) + ")§7. "
            + (mode == Mode.WAVES ? "Monsters come out of the side caves. " : "Follow the glowing trail to the next den, or explore: side caves hide treasure. ")
            + "Altars give blessings. Dying here only throws you out; §e/is§7 leaves early.");
        Sounds.play(p, SoundEvents.PORTAL_TRAVEL, 0.3f, 1.2f);
        return run;
    }

    /** Keeps the cave loaded and running. Without it monsters could unload and be forgotten. */
    private void ticket(boolean on) {
        ChunkPos at = new ChunkPos(origin.offset(Cave.W / 2, 0, Cave.D / 2));
        if (on) level.getChunkSource().addRegionTicket(TICKET, at, 9, at);
        else level.getChunkSource().removeRegionTicket(TICKET, at, 9, at);
    }

    /** Clears the whole area without spilling chests, also of what a crash left there. */
    private void wipe() {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int cx = origin.getX() >> 4; cx <= origin.getX() + Cave.W >> 4; cx++) for (int cz = origin.getZ() >> 4; cz <= origin.getZ() + Cave.D >> 4; cz++) {
            LevelChunk chunk = level.getChunk(cx, cz);
            for (BlockPos b : List.copyOf(chunk.getBlockEntities().keySet())) Clearable.tryClear(chunk.getBlockEntity(b));
            for (int i = 0; i < chunk.getSectionsCount(); i++) {
                LevelChunkSection section = chunk.getSection(i);
                if (section.hasOnlyAir()) continue;
                for (int j = 0; j < 4096; j++) {
                    if (section.getBlockState(j & 15, j >> 8, j >> 4 & 15).isAir()) continue;
                    at.set((cx << 4) + (j & 15), (chunk.getSectionYFromSectionIndex(i) << 4) + (j >> 8), (cz << 4) + (j >> 4 & 15));
                    level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
        level.getEntities((Entity) null, new AABB(origin).expandTowards(Cave.W, 60, Cave.D).inflate(4), e -> !(e instanceof Player)).forEach(Entity::discard);
    }

    private void chest(Cave.Node n) {
        BlockPos at = origin.offset(cave.center(n));
        level.setBlock(at, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        if (!(level.getBlockEntity(at) instanceof ChestBlockEntity c)) return;
        c.setLootTable(rank.loot, level.random.nextLong());
        // Filling a slot makes the chest roll its own loot first.
        c.setItem(13, Gear.core(n.theme));
    }

    private void altar(Cave.Node n) {
        BlockPos at = origin.offset(cave.center(n));
        if (altars.put(at, Blessing.three(level.random)) == null) level.setBlock(at, DungeonBlocks.ALTAR.defaultBlockState(), Block.UPDATE_ALL);
        Text.send(p, "§6An altar appears. §7Right-click it to choose a blessing.");
    }

    static void altar(ServerPlayer p, BlockPos at) {
        Dungeon run = of(p);
        if (run != null && run.altars.containsKey(at)) Gui.open(p, new Blessing.Page(run, at));
    }

    void bless(BlockPos at, Blessing b) {
        if (altars.remove(at) == null) return;
        blessings.add(b);
        level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        if (b == Blessing.SHIELD) Blessing.shield(p, blessings(p, b));
        p.closeContainer();
        Text.send(p, "You received the " + b.title() + "§7.");
        Sounds.levelUp(p);
    }

    static void spiked(ServerPlayer p) {
        Dungeon run = of(p);
        if (run != null) p.hurt(p.damageSources().cactus(), 2 + run.rank.ordinal());
    }

    /** A smashed pot: some money, and sometimes health or essence. */
    static void smash(ServerPlayer p, BlockPos at) {
        Dungeon run = of(p);
        if (run == null) return;
        int luck = run.level.random.nextInt(10);
        if (luck < 3) run.heal(at);
        else if (luck < 5) PlayerData.of(p).count(p, "essence", 1 + run.rank.ordinal());
        else Economy.earn(p, Math.ceil(run.rank.money * 0.004 * Leveling.bonus(p)));
        p.displayClientMessage(Text.of(luck < 3 ? "§c+2 hearts" : luck < 5 ? "§b+" + (1 + run.rank.ordinal()) + " essence" : "§a+" + Text.money(Math.ceil(run.rank.money * 0.004 * Leveling.bonus(p)))), true);
    }

    private void heal(BlockPos at) {
        p.heal(4);
        level.sendParticles(ParticleTypes.HEART, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0);
    }

    private double strength() {
        return mode == Mode.WAVES ? 1 + 0.06 * wave : 1;
    }

    private <M extends Mob> M add(Den den, EntityType<M> type, BlockPos at) {
        // Guests need the theme when the monster first appears, so it is set before that.
        M m = type.spawn(level, x -> {
            if (x instanceof DungeonMob d) d.theme(den.node.theme);
        }, at, MobSpawnType.MOB_SUMMONED, false, false);
        if (m == null) return null;
        scale(m, Attributes.MAX_HEALTH, (1 + 0.5 * rank.ordinal()) * strength());
        scale(m, Attributes.ATTACK_DAMAGE, (1 + 0.35 * rank.ordinal()) * strength());
        m.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(32);
        m.setHealth(m.getMaxHealth());
        // Keeps them from despawning and merging.
        m.setPersistenceRequired();
        m.setTarget(p);
        den.mobs.add(m);
        return m;
    }

    private BlockPos spot(Den den) {
        // In waves they come from the caves around.
        Cave.Node n = mode == Mode.WAVES ? cave.nodes.get(1 + level.random.nextInt(4)) : den.node;
        return origin.offset(cave.spot(n, mode == Mode.WAVES ? 0 : 3));
    }

    private void spawn(Den den) {
        int roll = level.random.nextInt(10);
        EntityType<? extends Mob> type = roll < 2 ? den.node.theme.guest : DungeonBlocks.MOBS.get(roll < 5 ? DungeonMob.Kind.BRUTE : roll < 8 ? DungeonMob.Kind.CRAWLER : DungeonMob.Kind.WISP);
        add(den, type, spot(den));
    }

    /** A boss calls two crawlers, unless there are plenty already. */
    static void summon(DungeonMob by, LivingEntity target) {
        Dungeon run = of(target);
        if (run == null) return;
        for (Den den : run.dens) if (den.mobs.contains(by) && den.mobs.size() <= 5) {
            for (int i = 0; i < 2; i++) run.add(den, DungeonBlocks.MOBS.get(DungeonMob.Kind.CRAWLER), by.blockPosition());
            return;
        }
    }

    private void elite(Den den) {
        DungeonMob m = add(den, DungeonBlocks.MOBS.get(DungeonMob.Kind.BRUTE), spot(den));
        if (m != null) m.elite(DungeonMob.Affix.values()[level.random.nextInt(DungeonMob.Affix.values().length)]);
    }

    private void boss(Den den, double health) {
        Mob boss = den.boss = add(den, DungeonBlocks.MOBS.get(DungeonMob.Kind.BOSS), origin.offset(cave.center(den.node)));
        if (boss == null) return;
        boss.getAttribute(Attributes.SCALE).setBaseValue(1.7);
        boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.min(1024, rank.bossHealth * health));
        boss.setHealth(boss.getMaxHealth());
        title("§7" + den.node.theme.title, den.node.theme.color + "§l" + den.node.theme.boss);
        Sounds.play(p, SoundEvents.WITHER_SPAWN, 0.4f, 1f);
    }

    private void title(String small, String big) {
        p.connection.send(new ClientboundSetSubtitleTextPacket(Text.of(small)));
        p.connection.send(new ClientboundSetTitleTextPacket(Text.of(big)));
    }

    private static void scale(Mob m, net.minecraft.core.Holder<Attribute> a, double by) {
        if (m.getAttribute(a) != null) m.getAttribute(a).setBaseValue(m.getAttribute(a).getBaseValue() * by);
    }

    BlockPos middle(Den den) {
        return origin.offset(cave.center(den.node));
    }

    /** For tests and /ssb den: goes next to the middle of a den. */
    void visit(Den den) {
        Vec3 at = Vec3.atBottomCenterOf(middle(den));
        p.teleportTo(level, at.x, at.y, at.z - 5, 0, 0);
        safe = at;
    }

    void wake(Den den) {
        den.awake = true;
        Blessing.shield(p, blessings(p, Blessing.SHIELD));
        if (mode == Mode.RUSH) boss(den, 0.5 + 0.1 * cleared);
        else if (den.node.kind == Cave.Kind.BOSS) boss(den, 1);
        else {
            for (int i = 0; i < 4 + cleared; i++) spawn(den);
            if (den.elite) elite(den);
            title(den.elite ? "§6An elite is here" : "§7Kill everything in here", theme.color + "§lDen " + (cleared + 1) + " of 4");
            Sounds.play(p, SoundEvents.RAID_HORN.value(), 20f, 1f);
        }
    }

    private void wave() {
        Den den = dens.get(0);
        den.awake = true;
        wave++;
        Blessing.shield(p, blessings(p, Blessing.SHIELD));
        for (int i = 0; i < Math.min(10, 3 + wave / 2); i++) spawn(den);
        if (wave % 5 == 0) boss(den, 0.5 * strength());
        else if (wave % 3 == 0) elite(den);
    }

    /** Points the trail at every den that is left, or at the boss once the seal is gone. */
    private void aim() {
        trail = cave.field(dens.stream().filter(d -> !d.cleared && (d.node.kind != Cave.Kind.BOSS || cleared == dens.size() - 1)).map(d -> d.node).toList());
    }

    private void showWay() {
        BlockPos at = p.blockPosition().subtract(origin);
        int far = cave.at(trail, at);
        if (far < 0) return;
        for (BlockPos b : cave.way(trail, at, 14)) {
            level.sendParticles(ParticleTypes.END_ROD, origin.getX() + b.getX() + 0.5, origin.getY() + b.getY() + 0.2, origin.getZ() + b.getZ() + 0.5, 1, 0.1, 0, 0.1, 0);
        }
        p.displayClientMessage(Text.of("§fFollow the lights: §e" + (cleared == dens.size() - 1 ? "the boss" : "next den") + "§f, " + far + " blocks"), true);
    }

    private void killed(Den den, Mob m) {
        PlayerData d = PlayerData.of(p);
        boolean big = m == den.boss, elite = m instanceof DungeonMob x && x.affix != null;
        d.count(p, "essence", (big ? 12 : elite ? 5 : 1) * (1L + rank.ordinal()));
        if (big) d.count(p, "bosses", 1);
        Theme t = m instanceof DungeonMob x ? x.theme() : den.node.theme;
        if (big || level.random.nextInt(25) == 0) Economy.give(p, Gear.core(t), 1);
        if (elite || level.random.nextInt(30) == 0) Gear.found(p, Gear.random(level.random, t, rank.ordinal(), rank.ordinal() + (elite ? 1 : 0)));
        if (level.random.nextInt(8) == 0) heal(m.blockPosition());
    }

    private void tick() {
        if (p.hasDisconnected() || !inside(p) || p.level().getDifficulty() == Difficulty.PEACEFUL) {
            end();
            return;
        }
        if (leaving > 0) {
            if (--leaving == 0) end();
            return;
        }
        if (pause > 0 && --pause == 0) wave();
        if (++ticks % 10 != 0) return;
        // Whoever gets behind the walls is put back.
        BlockPos at = p.blockPosition().subtract(origin);
        if (cave.open(at) || cave.open(at.above())) {
            if (p.onGround()) safe = p.position();
        } else p.teleportTo(safe.x, safe.y, safe.z);
        Den fight = null;
        for (Den den : dens) {
            if (!den.awake && (den.node.kind != Cave.Kind.BOSS || cleared == dens.size() - 1) && den.node.distance(at.getX(), at.getZ()) < den.node.r + 1 && Math.abs(at.getY() - den.node.y) < 9) wake(den);
            for (Mob m : List.copyOf(den.mobs)) {
                if (m.isAlive()) continue;
                den.mobs.remove(m);
                if (m.isDeadOrDying()) killed(den, m);
            }
            if (!den.awake || den.cleared || pause > 0) continue;
            // The last ones shine through walls. Bosses are easy enough to find.
            if (den.mobs.size() <= 2) den.mobs.forEach(m -> m.setGlowingTag(m != den.boss));
            if (den.mobs.isEmpty()) cleared(den);
            else if (fight == null || den.boss != null) fight = den;
            if (leaving > 0) return;
        }
        boolean big = fight != null && fight.boss != null && fight.boss.isAlive();
        String left = mode == Mode.WAVES ? "Wave " + wave : cleared == dens.size() - 1 ? "The seal is broken" : "Seal: " + cleared + "/" + (dens.size() - 1) + " dens cleared";
        bar.setName(Text.of(theme.color + theme.title + " " + rank + " §7- " + (big ? "§c" + fight.node.theme.boss : left + (fight == null ? "" : ", " + fight.mobs.size() + " left"))));
        bar.setProgress(big ? fight.boss.getHealth() / fight.boss.getMaxHealth() : mode == Mode.WAVES ? wave % 5 / 5f : cleared / (float) dens.size());
        if (fight == null && mode != Mode.WAVES) showWay();
    }

    private void cleared(Den den) {
        if (mode == Mode.WAVES) {
            PlayerData.of(p).count(p, "waves", 1);
            if (wave % 3 == 0) altar(den.node);
            if (wave % 5 == 0) Gear.found(p, Gear.random(level.random, theme, rank.ordinal(), rank.ordinal() + wave / 10.0));
            p.displayClientMessage(Text.of("§aWave " + wave + " cleared! §7The next one starts in 5 seconds."), true);
            pause = 100;
            return;
        }
        den.cleared = true;
        cleared++;
        if (den.node.kind == Cave.Kind.BOSS) {
            win(den);
            return;
        }
        altar(den.node);
        if (cleared == dens.size() - 1) {
            for (BlockPos b : cave.open()) level.setBlock(origin.offset(b), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            title("§7The way to the boss is open", "§d§lThe seal breaks");
            Sounds.play(p, SoundEvents.END_PORTAL_SPAWN, 0.4f, 1.2f);
        } else Sounds.levelUp(p);
        aim();
    }

    private void pay(double times) {
        double money = Math.round(rank.money * times * Leveling.bonus(p));
        long xp = Math.round(rank.xp * times);
        Economy.earn(p, money);
        Text.send(p, "Reward: §a" + Text.money(money) + "§7 and §b" + xp + " XP");
        Leveling.xp(p, xp);
    }

    private void win(Den den) {
        Text.send(p, "§aGate cleared! §7You leave in 30 seconds, so grab the chest.");
        pay(mode == Mode.RUSH ? 1.8 : 1);
        Rewards.giveCrate(p, rank.key, 1);
        if (mode == Mode.RUSH || level.random.nextInt(4) == 0) Rewards.giveCrate(p, "dungeon", 1);
        PlayerData.of(p).count(p, "gates", 1);
        PlayerData.of(p).count(p, "clear:" + rank, 1);
        chest(den.node);
        for (int i = mode == Mode.RUSH ? 0 : 1; i < 2; i++) Gear.found(p, Gear.random(level.random, theme, rank.ordinal(), rank.ordinal() + 1));
        if (level.random.nextInt(10) <= rank.ordinal()) {
            // The blade is the last relic and only for the two highest ranks.
            Relic r = Relic.values()[level.random.nextInt(Relic.values().length - (rank.compareTo(Rank.A) >= 0 ? 0 : 1))];
            var stack = r.stack(p.registryAccess());
            Text.send(p, "§6The boss dropped a relic: " + stack.getHoverName().getString());
            Economy.give(p, stack, 1);
        }
        bar.setName(Text.of("§aGate cleared!"));
        bar.setProgress(1);
        leaving = 600;
    }

    private void end() {
        if (ended) return;
        ended = true;
        RUNS.remove(this);
        bar.removeAllPlayers();
        p.removeEffect(MobEffects.ABSORPTION);
        // The wave that is still going doesn't count.
        int done = pause > 0 ? wave : wave - 1;
        if (mode == Mode.WAVES && done > 0) {
            Text.send(p, "You survived §f" + done + "§7 waves.");
            pay(0.12 * done);
            if (done >= 10) Rewards.giveCrate(p, rank.key, 1);
            if (done >= 10) Rewards.giveCrate(p, "dungeon", done / 10);
        }
        // Also when the player quits, so they come back at home.
        if (inside(p)) {
            if (!p.hasDisconnected()) p.closeContainer();
            p.teleportTo(backLevel, back.getX() + 0.5, back.getY(), back.getZ() + 0.5, p.getYRot(), p.getXRot());
            p.resetFallDistance();
        }
        wipe();
        ticket(false);
    }

    static void tickAll() {
        for (Dungeon r : List.copyOf(RUNS)) r.tick();
    }

    static void endAll() {
        for (Dungeon r : List.copyOf(RUNS)) r.end();
    }

    /** Dying in a dungeon throws you out with everything you carry. Returns true when it did. */
    static boolean saved(ServerPlayer p) {
        Dungeon run = of(p);
        if (run == null || !inside(p)) return false;
        p.setHealth(p.getMaxHealth());
        p.removeAllEffects();
        p.clearFire();
        SkyblockMod.later(run::end);
        Text.send(p, "§cYou were defeated and thrown out of the gate. §7You kept your things.");
        return true;
    }

    public static class GatesPage extends Gui.Page {
        private Theme theme = Theme.CRYPT;
        private Mode mode = Mode.RAID;

        @Override
        public String title() {
            return "§8Dungeons";
        }

        @Override
        String tab() {
            return "dungeon";
        }

        private static ItemStack icon(Item item, String look, String title, boolean open, boolean chosen, int needs, List<String> about) {
            List<String> lore = new ArrayList<>(about);
            if (!open) lore.add("§cNeeds level " + needs);
            else lore.add(chosen ? "§aChosen" : "§eClick to choose");
            ItemStack s = Text.look(Text.icon(open ? item : Items.IRON_BARS, title, lore.toArray(String[]::new)), open ? look : "locked");
            return chosen ? Text.tag(s, "frame", "on") : s;
        }

        @Override
        public void draw(Gui g) {
            ServerPlayer p = g.player;
            PlayerData d = PlayerData.of(p);
            int level = Leveling.level(d);
            for (Theme t : Theme.values()) {
                g.set(2 * t.ordinal(), icon(DungeonBlocks.BRICKS.get(t).asItem(), "theme_" + t.id(), t.color + "§l" + t.title, level >= t.level, t == theme, t.level,
                    List.of("§7Boss: §f" + t.boss, "§7Its monsters: §f" + t.effectWord + " you", "§7Gear stat: " + t.stat.title, "§74-piece set: §f" + t.set)), c -> {
                    if (level < t.level) Sounds.no(p);
                    else theme = t;
                    g.redraw();
                });
            }
            for (Mode m : Mode.values()) {
                g.set(20 + 2 * m.ordinal(), icon(m.icon, "mode_" + m.name().toLowerCase(Locale.ROOT), m.title, level >= m.level, m == mode, m.level,
                    java.util.Arrays.stream(m.about).map(a -> "§7" + a).toList()), c -> {
                    if (level < m.level) Sounds.no(p);
                    else mode = m;
                    g.redraw();
                });
            }
            for (Rank r : Rank.values()) {
                long wait = cooldown(d, mode, r);
                double times = mode == Mode.RAID ? 1 : mode == Mode.RUSH ? 1.8 : 0.12;
                boolean open = level >= r.level;
                g.set(new int[] {29, 31, 33, 38, 40, 42}[r.ordinal()], Text.look(Text.icon(open ? Items.ENDER_EYE : Items.IRON_BARS, "§5§lEnter: " + r + "-Rank",
                    theme.color + theme.title + "§7, " + mode.title.substring(4), "",
                    "§7Reward: §a" + Text.money(Math.round(r.money * times * Leveling.bonus(p))) + "§7, §b" + Math.round(r.xp * times) + " XP" + (mode == Mode.WAVES ? "§7 per wave" : ""),
                    "§7and a " + r.key + " crate" + (mode == Mode.WAVES ? " after 10 waves" : ""), "§7Gear: §f" + r + "-Rank", mode == Mode.WAVES ? null : "§7Relic chance: §6" + 10 * (r.ordinal() + 1) + "%", "",
                    !open ? "§cNeeds level " + r.level : wait > 0 ? "§cOpens in " + Text.time(wait / 20) : "§aClick to enter"), open ? "gate_" + r.name().toLowerCase(Locale.ROOT) : "locked"),
                    c -> enter(p, theme, mode, r));
            }
            g.set(47, Text.icon(Items.SMITHING_TABLE, "§3§lForge", "§7Upgrade the gear you find"), c -> g.show(new Gear.ForgePage()));
            g.set(49, Text.icon(Items.OAK_DOOR, "§cBack"), c -> g.show(new Menus.MainPage()));
            g.set(53, Menus.balance(p));
            g.fill(0, Gui.SIZE - 1);
        }
    }
}
