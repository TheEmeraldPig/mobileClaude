package com.theemeraldpig.skyblock;

import com.theemeraldpig.skyblock.mixin.MinecraftServerAccessor;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.level.progress.ChunkProgressListener;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.VillageSiege;
import net.minecraft.world.entity.npc.CatSpawner;
import net.minecraft.world.entity.npc.WanderingTraderSpawner;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.BorderChangeListener;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.PatrolSpawner;
import net.minecraft.world.level.levelgen.PhantomSpawner;
import net.minecraft.world.level.storage.DerivedLevelData;

/** A world of its own for every island, made while the server runs. Islands from before 1.9.0 are copied out of the overworld. */
public final class IslandWorlds {
    private static final String NAME = "island_";
    private static final ChunkPos MIDDLE = new ChunkPos(0, 0);

    private IslandWorlds() {}

    static ResourceKey<Level> key(long id) {
        return ResourceKey.create(Registries.DIMENSION, DungeonBlocks.id(NAME + ChunkPos.getX(id) + "_" + ChunkPos.getZ(id)));
    }

    /** The island that this world belongs to, or null if it is another kind of world. */
    static Long id(ResourceKey<Level> key) {
        return key.location().getNamespace().equals(SkyblockMod.ID) ? id(key.location().getPath()) : null;
    }

    private static Long id(String name) {
        if (!name.startsWith(NAME)) return null;
        String[] at = name.substring(NAME.length()).split("_");
        try {
            return at.length == 2 ? ChunkPos.asLong(Integer.parseInt(at[0]), Integer.parseInt(at[1])) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Where this island is. */
    static ServerLevel of(MinecraftServer server, Islands.Plot x) {
        return x.world ? open(server, x.id) : server.overworld();
    }

    /** Shares time, weather and rules with the overworld. */
    private static class World extends ServerLevel {
        private final Clock clock;

        World(MinecraftServer server, ResourceKey<Level> key, LevelStem stem, Clock clock) {
            super(server, ((MinecraftServerAccessor) server).soloskyblock$executor(), ((MinecraftServerAccessor) server).soloskyblock$storage(), clock, key, stem, SILENT, false, server.overworld().getSeed(),
                List.of(new PhantomSpawner(), new PatrolSpawner(), new CatSpawner(), new VillageSiege(), new WanderingTraderSpawner(clock)), false, server.overworld().getRandomSequences());
            this.clock = clock;
        }

        @Override
        public void tick(BooleanSupplier time) {
            clock.ticking = true;
            super.tick(time);
            clock.ticking = false;
        }
    }

    private static class Clock extends DerivedLevelData {
        private final MinecraftServer server;
        private boolean ticking;

        Clock(MinecraftServer server) {
            super(server.getWorldData(), server.getWorldData().overworldData());
            this.server = server;
        }

        /** During a tick this only happens when everybody here has slept. Commands set the time of the overworld too. */
        @Override
        public void setDayTime(long time) {
            if (!ticking) return;
            server.overworld().setDayTime(time);
            if (server.overworld().isRaining()) server.overworld().setWeatherParameters(ServerLevel.RAIN_DELAY.sample(server.overworld().random), 0, false, false);
        }
    }

    private static final ChunkProgressListener SILENT = new ChunkProgressListener() {
        @Override
        public void updateSpawnPos(ChunkPos pos) {}

        @Override
        public void onStatusChange(ChunkPos pos, ChunkStatus status) {}

        @Override
        public void start() {}

        @Override
        public void stop() {}
    };

    static ServerLevel open(MinecraftServer server, long id) {
        ResourceKey<Level> key = key(id);
        ServerLevel level = server.getLevel(key);
        if (level != null) return level;
        var stems = server.registries().compositeAccess().registryOrThrow(Registries.LEVEL_STEM);
        ChunkGenerator empty = Island.isSkyblock(server) ? server.overworld().getChunkSource().getGenerator()
            : stems.getOrThrow(ResourceKey.create(Registries.LEVEL_STEM, Hub.DIMENSION.location())).generator();
        LevelStem stem = new LevelStem(server.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE).getHolderOrThrow(BuiltinDimensionTypes.OVERWORLD), empty);
        level = new World(server, key, stem, new Clock(server));
        server.overworld().getWorldBorder().addListener(new BorderChangeListener.DelegateBorderChangeListener(level.getWorldBorder()));
        // A new map instead of a change to the old one: the server may be going through it right now.
        Map<ResourceKey<Level>, ServerLevel> all = new LinkedHashMap<>(((MinecraftServerAccessor) server).soloskyblock$levels());
        all.put(key, level);
        ((MinecraftServerAccessor) server).soloskyblock$setLevels(all);
        ServerWorldEvents.LOAD.invoker().onWorldLoad(server, level);
        return level;
    }

    /** Every island that has a world, on the disk or open. */
    static Set<Long> all(MinecraftServer server) {
        Set<Long> ids = new TreeSet<>();
        for (ResourceKey<Level> key : server.levelKeys()) if (id(key) != null) ids.add(id(key));
        Path dir = folder(server, 0).getParent();
        if (Files.isDirectory(dir)) {
            try (var names = Files.list(dir)) {
                names.filter(f -> Files.isDirectory(f.resolve("region"))).map(f -> id(f.getFileName().toString())).filter(java.util.Objects::nonNull).forEach(ids::add);
            } catch (IOException e) {
                SkyblockMod.LOG.error("Could not look for islands in {}", dir, e);
            }
        }
        return ids;
    }

    private static Path folder(MinecraftServer server, long id) {
        return ((MinecraftServerAccessor) server).soloskyblock$storage().getDimensionPath(key(id));
    }

    /** All worlds have to be there before anybody joins, or they would be put in the overworld. */
    static void start(MinecraftServer server) {
        SkyData data = SkyData.get(server);
        if (Islands.own(server)) {
            for (Islands.Plot x : data.islands.values()) if (!x.world && x.made) move(server, data, x);
            server.getGameRules().getRule(GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0, server);
        }
        // The ones nobody lives on are opened when somebody goes there.
        for (Islands.Plot x : data.islands.values()) if (x.world && x.owner != null) open(server, x.id);
    }

    /** Robots and spawners go on while somebody who lives there is online, wherever they are. */
    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 40 != 0) return;
        SkyData data = SkyData.get(server);
        Set<Long> online = new TreeSet<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (PlayerData.of(p).island != null) online.add(PlayerData.of(p).island);
        for (Islands.Plot x : data.islands.values()) {
            ServerLevel level = x.world ? server.getLevel(key(x.id)) : null;
            if (level == null) continue;
            if (online.contains(x.id)) level.getChunkSource().addRegionTicket(TicketType.START, MIDDLE, 3, Unit.INSTANCE);
            else level.getChunkSource().removeRegionTicket(TicketType.START, MIDDLE, 3, Unit.INSTANCE);
        }
    }

    /** Portals of the Nether and the End lead to the overworld. For players with an island that means their island. */
    public static ServerLevel back(ServerLevel to, Entity e) {
        if (to == null || to.dimension() != Level.OVERWORLD || !Islands.own(to.getServer())) return to;
        Player p = e instanceof Player self ? self : e.level().getNearestPlayer(e, 48);
        return p instanceof ServerPlayer sp ? of(sp.server, Islands.of(sp)) : null;
    }

    /** Nobody lives in the overworld any more. Whoever is still there, from before the move or after a respawn, goes to the same place on the island. */
    static void leaveOverworld(ServerPlayer p) {
        if (p.level().dimension() != Level.OVERWORLD) {
            PlayerData.of(p).moving = false;
            return;
        }
        if (!Islands.own(p.server) || !p.isAlive() || p.isSpectator() || p.hasPermissions(2) && !PlayerData.of(p).moving) return;
        SkyData data = SkyData.get(p.server);
        if (Islands.at(data, p.level(), p.blockPosition()) != null) return;
        PlayerData.of(p).moving = false;
        Islands.Plot x = Islands.cell(data, p.blockPosition()), mine = Islands.of(p);
        BlockPos was = x == null ? null : p.blockPosition().subtract(x.grid());
        if (x == mine && x.world && was.closerThan(BlockPos.ZERO, 600) && p.getY() > p.level().getMinBuildHeight()) {
            p.teleportTo(of(p.server, x), p.getX() - x.grid().getX(), p.getY(), p.getZ() - x.grid().getZ(), p.getYRot(), p.getXRot());
        } else Island.goHome(p);
    }

    /** Beds stay where they are on the island. */
    static void moveBed(ServerPlayer p) {
        BlockPos bed = p.getRespawnPosition();
        if (bed == null || p.getRespawnDimension() != Level.OVERWORLD || !Islands.own(p.server)) return;
        Islands.Plot x = Islands.cell(SkyData.get(p.server), bed);
        if (x != null && x.world) p.setRespawnPosition(key(x.id), bed.offset(-x.grid().getX(), 0, -x.grid().getZ()), p.getRespawnAngle(), p.isRespawnForced(), false);
    }

    // ---- Moving islands out of the overworld ----

    /** Copies everything on this island's land. The blocks in the overworld stay as they are, as a backup. */
    private static void move(MinecraftServer server, SkyData data, Islands.Plot x) {
        long began = System.currentTimeMillis();
        int cx = ChunkPos.getX(x.id), cz = ChunkPos.getZ(x.id), chunks = 0;
        try {
            Path from = ((MinecraftServerAccessor) server).soloskyblock$storage().getDimensionPath(Level.OVERWORLD), to = folder(server, x.id);
            // The land is 2048 blocks wide with the island in the middle: exactly four by four region files.
            for (String kind : new String[] {"region", "entities", "poi"}) {
                for (int rx = -2; rx < 2; rx++) for (int rz = -2; rz < 2; rz++) {
                    Path file = from.resolve(kind).resolve("r." + (rx + cx * 4) + "." + (rz + cz * 4) + ".mca");
                    if (Files.exists(file) && Files.size(file) > 0) chunks += copy(file, to.resolve(kind), kind, rx, rz, cx * 4, cz * 4);
                }
            }
        } catch (IOException | RuntimeException e) {
            SkyblockMod.LOG.error("Could not give island {}, {} its own world. It stays where it is", cx, cz, e);
            return;
        }
        BlockPos by = x.grid().atY(0);
        ResourceKey<Level> key = key(x.id);
        shift(data.placed, x, key, by);
        shift(data.robots, x, key, by);
        x.home = x.home.subtract(by);
        x.types.replaceAll((k, at) -> at.subtract(by));
        x.world = true;
        SkyblockMod.LOG.info("Island {}, {} now has its own world: {} parts in {} ms", cx, cz, chunks, System.currentTimeMillis() - began);
    }

    private static <T> void shift(Map<GlobalPos, T> all, Islands.Plot x, ResourceKey<Level> key, BlockPos by) {
        Map<GlobalPos, T> moved = new LinkedHashMap<>();
        all.forEach((at, what) -> moved.put(at.dimension() == Level.OVERWORLD && Islands.gridId(at.pos()) == x.id ? GlobalPos.of(key, at.pos().subtract(by)) : at, what));
        all.clear();
        all.putAll(moved);
    }

    private static int copy(Path file, Path dir, String kind, int rx, int rz, int byX, int byZ) throws IOException {
        Files.createDirectories(dir);
        RegionStorageInfo info = new RegionStorageInfo("move", Level.OVERWORLD, kind);
        // The overworld has the original open, so this reads a copy. Very big chunks are in files beside it.
        Path temp = Files.createTempFile(dir, "move", ".tmp");
        int n = 0;
        try {
            Files.copy(file, temp, StandardCopyOption.REPLACE_EXISTING);
            try (RegionFile in = new RegionFile(info, temp, file.getParent(), false); RegionFile out = new RegionFile(info, dir.resolve("r." + rx + "." + rz + ".mca"), dir, false)) {
                for (int i = 0; i < 1024; i++) {
                    ChunkPos to = new ChunkPos(rx * 32 + i % 32, rz * 32 + i / 32), was = new ChunkPos(to.x + byX * 32, to.z + byZ * 32);
                    CompoundTag t;
                    try (DataInputStream stream = in.getChunkDataInputStream(was)) {
                        if (stream == null) continue;
                        t = NbtIo.read(stream);
                    }
                    shift(t, kind, to, -byX * 512, -byZ * 512);
                    try (DataOutputStream stream = out.getChunkDataOutputStream(to)) {
                        NbtIo.write(t, stream);
                    }
                    n++;
                }
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        return n;
    }

    /** Moves everything in a saved chunk that knows where it is. */
    static void shift(CompoundTag t, String kind, ChunkPos to, int dx, int dz) {
        switch (kind) {
            case "region" -> {
                t.putInt("xPos", to.x);
                t.putInt("zPos", to.z);
                // An empty world has none, and they would point to the old place.
                t.put("structures", new CompoundTag());
                for (String list : new String[] {"block_entities", "block_ticks", "fluid_ticks"}) {
                    for (Tag e : t.getList(list, Tag.TAG_COMPOUND)) {
                        add((CompoundTag) e, "x", dx);
                        add((CompoundTag) e, "z", dz);
                        inside(e, dx, dz);
                    }
                }
            }
            case "entities" -> {
                t.putIntArray("Position", new int[] {to.x, to.z});
                for (Tag e : t.getList("Entities", Tag.TAG_COMPOUND)) entity((CompoundTag) e, dx, dz);
            }
            default -> {
                CompoundTag sections = t.getCompound("Sections");
                for (String y : sections.getAllKeys()) for (Tag e : sections.getCompound(y).getList("Records", Tag.TAG_COMPOUND)) place((CompoundTag) e, "pos", dx, dz);
            }
        }
    }

    private static void entity(CompoundTag e, int dx, int dz) {
        ListTag pos = e.getList("Pos", Tag.TAG_DOUBLE);
        if (pos.size() == 3) {
            pos.set(0, DoubleTag.valueOf(pos.getDouble(0) + dx));
            pos.set(2, DoubleTag.valueOf(pos.getDouble(2) + dz));
        }
        for (String s : new String[] {"Tile", "HomePos", "TravelPos", "Sleeping", "Bound", "TreasurePos"}) {
            add(e, s + "X", dx);
            add(e, s + "Z", dz);
        }
        for (Tag rider : e.getList("Passengers", Tag.TAG_COMPOUND)) entity((CompoundTag) rider, dx, dz);
        CompoundTag rest = e.copy();
        rest.remove("Passengers");
        inside(rest, dx, dz);
        for (String k : rest.getAllKeys()) e.put(k, rest.get(k));
    }

    /** Places that bees, villagers and others remember, however deep they are. */
    private static void inside(Tag tag, int dx, int dz) {
        if (tag instanceof ListTag list) list.forEach(e -> inside(e, dx, dz));
        if (!(tag instanceof CompoundTag t)) return;
        for (String k : new String[] {"flower_pos", "hive_pos", "wander_target", "patrol_target", "leash", "exit_portal", "bound_pos"}) place(t, k, dx, dz);
        if (t.getString("dimension").equals("minecraft:overworld")) place(t, "pos", dx, dz);
        for (String k : t.getAllKeys()) if (!k.equals("components")) inside(t.get(k), dx, dz);
    }

    private static void place(CompoundTag t, String k, int dx, int dz) {
        if (t.get(k) instanceof IntArrayTag a && a.size() == 3) t.putIntArray(k, new int[] {a.getAsIntArray()[0] + dx, a.getAsIntArray()[1], a.getAsIntArray()[2] + dz});
    }

    private static void add(CompoundTag t, String k, int by) {
        if (t.contains(k, Tag.TAG_ANY_NUMERIC)) t.putInt(k, t.getInt(k) + by);
    }
}
