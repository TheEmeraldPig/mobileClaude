package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Clearable;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;

/** One run through a gate: five rooms in a row, built high up and far away for one player and removed afterwards. */
public final class Dungeon {
    private static final int FAR = 100_000, Y = 200, ROOMS = 5, SIZE = 16, LENGTH = ROOMS * SIZE;
    private static final long COOLDOWN = 10 * 60 * 20;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final List<Dungeon> RUNS = new ArrayList<>();

    /** Names are saved as gate:E and so on. */
    public enum Rank {
        E(1, 1500, 200, 60, "common", Items.STONE_BRICKS, Blocks.STONE_BRICKS, BuiltInLootTables.SIMPLE_DUNGEON, EntityType.HUSK, EntityType.ZOMBIE, EntityType.SPIDER),
        D(10, 4000, 600, 100, "common", Items.MOSSY_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, BuiltInLootTables.ABANDONED_MINESHAFT, EntityType.STRAY, EntityType.ZOMBIE, EntityType.SKELETON),
        C(20, 10000, 1500, 180, "rare", Items.CUT_SANDSTONE, Blocks.CUT_SANDSTONE, BuiltInLootTables.DESERT_PYRAMID, EntityType.BOGGED, EntityType.HUSK, EntityType.CAVE_SPIDER, EntityType.STRAY),
        B(35, 25000, 4000, 300, "rare", Items.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_BRICKS, BuiltInLootTables.STRONGHOLD_CORRIDOR, EntityType.VINDICATOR, EntityType.PILLAGER, EntityType.VINDICATOR, EntityType.WITCH),
        A(50, 60000, 10000, 500, "epic", Items.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICKS, BuiltInLootTables.BASTION_TREASURE, EntityType.WITHER_SKELETON, EntityType.WITHER_SKELETON, EntityType.BLAZE),
        S(75, 150000, 25000, 1000, "legendary", Items.PURPUR_BLOCK, Blocks.PURPUR_BLOCK, BuiltInLootTables.END_CITY_TREASURE, EntityType.RAVAGER, EntityType.WITHER_SKELETON, EntityType.VINDICATOR, EntityType.BLAZE);

        final int level, money, xp, bossHealth;
        final String key;
        final Item icon;
        final BlockState wall;
        final ResourceKey<LootTable> loot;
        final EntityType<? extends Mob> boss;
        final List<EntityType<? extends Mob>> mobs;

        @SafeVarargs
        Rank(int level, int money, int xp, int bossHealth, String key, Item icon, Block wall, ResourceKey<LootTable> loot,
             EntityType<? extends Mob> boss, EntityType<? extends Mob>... mobs) {
            this.level = level;
            this.money = money;
            this.xp = xp;
            this.bossHealth = bossHealth;
            this.key = key;
            this.icon = icon;
            this.wall = wall.defaultBlockState();
            this.loot = loot;
            this.boss = boss;
            this.mobs = List.of(mobs);
        }

        /** The rank of a player of this level. */
        static Rank of(int level) {
            Rank best = E;
            for (Rank r : values()) if (level >= r.level) best = r;
            return best;
        }
    }

    final List<Mob> mobs = new ArrayList<>();
    private final ServerPlayer p;
    private final Rank rank;
    private final ServerLevel level;
    private final BlockPos origin;
    private final ServerLevel backLevel;
    private final BlockPos back;
    private final ServerBossEvent bar = new ServerBossEvent(Text.of(""), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
    int room;
    private int ticks, leaving;
    private Mob boss;

    private Dungeon(ServerPlayer p, Rank rank) {
        this.p = p;
        this.rank = rank;
        level = p.server.overworld();
        backLevel = p.serverLevel();
        back = p.blockPosition();
        int slot = 0;
        while (taken(slot)) slot++;
        origin = new BlockPos(FAR + slot * 64, Y, 0);
    }

    private static boolean taken(int slot) {
        return RUNS.stream().anyMatch(r -> r.origin.getX() == FAR + slot * 64);
    }

    static Dungeon of(Player p) {
        return RUNS.stream().filter(r -> r.p == p).findFirst().orElse(null);
    }

    /** Works on the client too. */
    static boolean inside(Entity e) {
        return e.level().dimension() == Level.OVERWORLD && e.getX() >= FAR && e.getX() < FAR + 64 * 64 && e.getZ() >= 0 && e.getZ() <= LENGTH + 1
            && e.getY() >= Y - 1 && e.getY() < Y + 8;
    }

    static long cooldown(PlayerData d, Rank r) {
        Long last = d.stats.get("gate:" + r);
        return last == null ? 0 : Math.max(0, last + COOLDOWN - d.playTicks);
    }

    static Dungeon enter(ServerPlayer p, Rank rank) {
        PlayerData d = PlayerData.of(p);
        String no = Leveling.level(d) < rank.level ? "You need to be level " + rank.level + " for this gate."
            : of(p) != null ? "You are already in a dungeon." : cooldown(d, rank) > 0 ? "This gate opens again in " + Text.time(cooldown(d, rank) / 20) + "."
            : p.level().getDifficulty() == Difficulty.PEACEFUL ? "Dungeons need a difficulty above Peaceful."
            : !p.onGround() && !p.isCreative() ? "Stand on solid ground first." : null;
        if (no != null) {
            Text.send(p, "§c" + no);
            Sounds.no(p);
            return null;
        }
        d.stats.put("gate:" + rank, d.playTicks);
        Dungeon run = new Dungeon(p, rank);
        RUNS.add(run);
        run.build();
        run.fillRoom();
        BlockPos o = run.origin;
        p.closeContainer();
        p.stopRiding();
        p.teleportTo(run.level, o.getX() + 8.5, Y + 1, 2.5, 0, 0);
        run.bar.addPlayer(p);
        Text.send(p, "§5You enter the " + rank + "-Rank gate. §7Clear every room, then beat the boss. Dying here only throws you out; §e/is§7 leaves early.");
        Sounds.play(p, SoundEvents.PORTAL_TRAVEL, 0.3f, 1.2f);
        return run;
    }

    private void set(int x, int y, int z, BlockState s) {
        level.setBlock(origin.offset(x, y, z), s, FLAGS);
    }

    /** Fills the whole area with air, without spilling chests, and takes away everything that isn't a player. */
    private void wipe() {
        level.getEntities((Entity) null, new AABB(origin).expandTowards(SIZE, 8, LENGTH).inflate(1), e -> !(e instanceof Player)).forEach(Entity::discard);
        for (BlockPos b : BlockPos.betweenClosed(origin, origin.offset(SIZE, 7, LENGTH))) {
            Clearable.tryClear(level.getBlockEntity(b));
            level.setBlock(b, Blocks.AIR.defaultBlockState(), FLAGS);
        }
    }

    private void build() {
        wipe();
        RandomSource random = level.random;
        for (int x = 0; x <= SIZE; x++) for (int y = 0; y <= 7; y++) for (int z = 0; z <= LENGTH; z++) {
            boolean lamp = y == 7 && x % 4 == 0 && z % 4 == 2;
            boolean door = z % SIZE == 0 && z > 0 && z < LENGTH && x >= 7 && x <= 9 && y >= 1 && y <= 3;
            if (door) set(x, y, z, Blocks.IRON_BARS.defaultBlockState().setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true));
            else if (x % SIZE == 0 || y % 7 == 0 || z % SIZE == 0) set(x, y, z, lamp ? Blocks.SEA_LANTERN.defaultBlockState() : rank.wall);
        }
        for (int r = 0; r < ROOMS; r++) {
            // Pillars stay clear of the way through the middle.
            for (int i = 0; i < 4; i++) {
                int x = 2 + random.nextInt(4) + (i % 2) * 8, z = r * SIZE + 4 + random.nextInt(9);
                for (int y = 1; y < 7; y++) set(x, y, z, y == 3 ? Blocks.SEA_LANTERN.defaultBlockState() : rank.wall);
            }
            if (r % 2 == 1) chest(r);
        }
    }

    private void chest(int r) {
        BlockPos at = origin.offset(8, 1, r * SIZE + 8);
        level.setBlock(at, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        if (level.getBlockEntity(at) instanceof ChestBlockEntity c) c.setLootTable(rank.loot, level.random.nextLong());
    }

    private Mob spawn(EntityType<? extends Mob> type) {
        // Along the side walls, where there are no pillars.
        Mob m = type.spawn(level, origin.offset(level.random.nextBoolean() ? 1 : 15, 1, room * SIZE + 8 + level.random.nextInt(7)), MobSpawnType.MOB_SUMMONED);
        if (m == null) return null;
        scale(m, Attributes.MAX_HEALTH, 1 + 0.5 * rank.ordinal());
        scale(m, Attributes.ATTACK_DAMAGE, 1 + 0.25 * rank.ordinal());
        m.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(32);
        m.setHealth(m.getMaxHealth());
        // Keeps them from despawning and merging.
        m.setPersistenceRequired();
        m.setTarget(p);
        mobs.add(m);
        return m;
    }

    private static void scale(Mob m, net.minecraft.core.Holder<Attribute> a, double by) {
        if (m.getAttribute(a) != null) m.getAttribute(a).setBaseValue(m.getAttribute(a).getBaseValue() * by);
    }

    private void fillRoom() {
        if (room < ROOMS - 1) {
            for (int i = 0; i < 3 + room; i++) spawn(rank.mobs.get(level.random.nextInt(rank.mobs.size())));
            return;
        }
        boss = spawn(rank.boss);
        if (boss == null) return;
        boss.moveTo(origin.getX() + 8.5, Y + 1, room * SIZE + 10.5, 180, 0);
        boss.getAttribute(Attributes.SCALE).setBaseValue(rank.boss == EntityType.RAVAGER ? 1.3 : 1.8);
        boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(rank.bossHealth);
        boss.setHealth(rank.bossHealth);
        boss.setCustomName(Text.of("§5§l" + rank + "-Rank Boss"));
        Sounds.play(p, SoundEvents.WITHER_SPAWN, 0.4f, 1f);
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
        if (++ticks % 10 != 0) return;
        mobs.removeIf(m -> !m.isAlive());
        boolean fight = boss != null && boss.isAlive();
        bar.setName(Text.of("§5" + rank + "-Rank Gate §7- " + (fight ? "§cBoss" : "Room " + (room + 1) + "/" + ROOMS + ", " + mobs.size() + " left")));
        bar.setProgress(fight ? boss.getHealth() / boss.getMaxHealth() : room / (float) ROOMS);
        if (fight && ticks % 200 == 0 && mobs.size() < 5) for (int i = 0; i < 2; i++) spawn(rank.mobs.get(0));
        if (!mobs.isEmpty()) return;
        if (room == ROOMS - 1) {
            win();
            return;
        }
        room++;
        for (int x = 7; x <= 9; x++) for (int y = 1; y <= 3; y++) set(x, y, room * SIZE, Blocks.AIR.defaultBlockState());
        fillRoom();
        Sounds.play(p, SoundEvents.IRON_DOOR_OPEN, 1f, 0.8f);
    }

    private void win() {
        double money = rank.money * Leveling.bonus(p);
        Economy.earn(p, money);
        Text.send(p, "§aGate cleared! §7Reward: §a" + Text.money(money) + "§7 and §b" + rank.xp + " XP§7. You leave in 30 seconds, so grab the chest.");
        Leveling.xp(p, rank.xp);
        Rewards.giveKey(p, rank.key, 1);
        PlayerData.of(p).count(p, "gates", 1);
        PlayerData.of(p).count(p, "clear:" + rank, 1);
        chest(room);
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
        RUNS.remove(this);
        bar.removeAllPlayers();
        if (!p.hasDisconnected() && inside(p)) {
            p.closeContainer();
            p.teleportTo(backLevel, back.getX() + 0.5, back.getY(), back.getZ() + 0.5, p.getYRot(), p.getXRot());
            p.resetFallDistance();
        }
        wipe();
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
        @Override
        public String title() {
            return "§8Dungeon Gates";
        }

        @Override
        String tab() {
            return "dungeon";
        }

        @Override
        public void draw(Gui g) {
            PlayerData d = PlayerData.of(g.player);
            int level = Leveling.level(d);
            g.set(4, Text.icon(Items.ENDER_EYE, "§5§lDungeon Gates", "§7Clear 4 rooms and a boss for", "§7money, XP, keys and relics.", "§7You keep your things if you die."));
            for (Rank r : Rank.values()) {
                long wait = cooldown(d, r);
                g.set(new int[] {20, 22, 24, 29, 31, 33}[r.ordinal()], Text.look(Text.icon(level >= r.level ? r.icon : Items.IRON_BARS, "§5§l" + r + "-Rank Gate",
                    "§7Reward: §a" + Text.money(r.money * Leveling.bonus(g.player)) + "§7, §b" + r.xp + " XP", "§7and a " + r.key + " key",
                    "§7Relic chance: §6" + 10 * (r.ordinal() + 1) + "%", "",
                    level < r.level ? "§cNeeds level " + r.level : wait > 0 ? "§cOpens in " + Text.time(wait / 20) : "§aClick to enter"), level < r.level ? "locked" : "gate_" + r.name().toLowerCase(java.util.Locale.ROOT)), c -> enter(g.player, r));
            }
            g.set(49, Text.icon(Items.OAK_DOOR, "§cBack"), c -> g.show(new Menus.MainPage()));
            g.set(53, Menus.balance(g.player));
            g.fill(0, Gui.SIZE - 1);
        }
    }
}
