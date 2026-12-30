package com.theemeraldpig.skyblock;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/** Everything the mod remembers about a world. Saved in data/soloskyblock.dat. */
public class SkyData extends SavedData {
    private static final Factory<SkyData> FACTORY = new Factory<>(SkyData::new, SkyData::load, null);

    public final Map<UUID, PlayerData> players = new HashMap<>();
    public final Map<String, Integer> upgrades = new HashMap<>();
    public final Map<GlobalPos, Placed> placed = new LinkedHashMap<>();
    public boolean islandMade, hubMade;
    public BlockPos home = new BlockPos(0, 65, 0);
    public int bestLevel;
    public int level;
    public final Map<GlobalPos, Robot> robots = new LinkedHashMap<>();

    /** What Market remembers: how much everything rose, and how far each item is from that. */
    public double marketRise;
    public final Map<String, Double> market = new HashMap<>();

    /** Raise this when old saves need converting, and convert them in load. */
    static final int VERSION = 2;

    public static SkyData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "soloskyblock");
    }

    public int upgrade(Upgrade u) {
        return Math.min(u.max, upgrades.getOrDefault(u.name(), 0));
    }

    @Override
    public boolean isDirty() {
        return true;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider registries) {
        CompoundTag ps = new CompoundTag();
        players.forEach((id, d) -> ps.put(id.toString(), d.save()));
        t.put("players", ps);
        CompoundTag us = new CompoundTag();
        upgrades.forEach(us::putInt);
        t.put("upgrades", us);
        ListTag list = new ListTag();
        placed.forEach((pos, p) -> {
            CompoundTag c = new CompoundTag();
            c.putString("dim", pos.dimension().location().toString());
            c.putLong("pos", pos.pos().asLong());
            c.putBoolean("crate", p.crate);
            c.putString("type", p.type);
            c.putInt("count", p.count);
            c.putInt("radius", p.radius);
            CompoundTag addons = new CompoundTag();
            p.addons.forEach((a, n) -> addons.putInt(a.id(), n));
            c.put("addons", addons);
            list.add(c);
        });
        t.put("placed", list);
        t.putBoolean("islandMade", islandMade);
        t.putBoolean("hubMade", hubMade);
        t.putLong("home", home.asLong());
        t.putInt("bestLevel", bestLevel);
        t.putInt("level", level);
        ListTag bots = new ListTag();
        robots.forEach((pos, r) -> {
            CompoundTag c = r.save(registries);
            c.putString("dim", pos.dimension().location().toString());
            c.putLong("pos", pos.pos().asLong());
            bots.add(c);
        });
        t.put("robots", bots);
        CompoundTag prices = new CompoundTag();
        market.forEach(prices::putDouble);
        t.put("market", prices);
        t.putDouble("marketRise", marketRise);
        t.putInt("version", VERSION);
        t.putString("modVersion", SkyblockMod.version());
        return t;
    }

    /** Reads a save from this or any older version. Fields that are missing keep their normal starting value. */
    public static SkyData load(CompoundTag t, HolderLookup.Provider registries) {
        SkyData d = new SkyData();
        CompoundTag ps = t.getCompound("players");
        for (String k : ps.getAllKeys()) entry("player " + k, () -> d.players.put(UUID.fromString(k), PlayerData.load(ps.getCompound(k))));
        CompoundTag us = t.getCompound("upgrades");
        for (String k : us.getAllKeys()) d.upgrades.put(k, us.getInt(k));
        for (Tag e : t.getList("placed", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            entry("placed block " + c, () -> {
                Placed p = new Placed(c.getBoolean("crate"), c.getString("type"), Math.max(1, c.getInt("count")));
                if (c.contains("radius")) p.radius = c.getInt("radius");
                CompoundTag addons = c.getCompound("addons");
                for (String k : addons.getAllKeys()) if (Addon.byId(k) != null) p.addons.put(Addon.byId(k), addons.getInt(k));
                d.placed.put(position(c), p);
            });
        }
        for (Tag e : t.getList("robots", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            entry("robot " + c, () -> d.robots.put(position(c), Robot.load(c, registries)));
        }
        d.islandMade = t.getBoolean("islandMade");
        d.hubMade = t.getBoolean("hubMade");
        if (t.contains("home")) d.home = BlockPos.of(t.getLong("home"));
        d.bestLevel = t.getInt("bestLevel");
        d.level = t.getInt("level");
        d.marketRise = t.getDouble("marketRise");
        CompoundTag prices = t.getCompound("market");
        for (String k : prices.getAllKeys()) d.market.put(k, prices.getDouble(k));
        return d;
    }

    private static GlobalPos position(CompoundTag c) {
        ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(c.getString("dim")));
        return GlobalPos.of(dim, BlockPos.of(c.getLong("pos")));
    }

    /** One damaged entry must not lose the rest: Minecraft starts over with an empty file when loading fails. */
    private static void entry(String what, Runnable load) {
        try {
            load.run();
        } catch (RuntimeException e) {
            SkyblockMod.LOG.error("Skipped {} in the save", what, e);
        }
    }

    /** Copies the save before a different version of the mod touches it. Runs before the world loads. */
    static void backup(Path file) {
        if (!Files.exists(file)) return;
        String from;
        try {
            CompoundTag data = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompound("data");
            from = data.contains("modVersion") ? data.getString("modVersion") : "1.0.0";
            if (from.equals(SkyblockMod.version())) return;
            if (data.getInt("version") > VERSION) {
                SkyblockMod.LOG.warn("This world was last played with a newer Solo Skyblock ({}); newer things may be lost", from);
            }
        } catch (Exception e) {
            SkyblockMod.LOG.error("{} is damaged; keeping a copy", file, e);
            from = "damaged-" + System.currentTimeMillis();
        }
        try {
            Path copy = file.resolveSibling("soloskyblock-" + from.replaceAll("[^A-Za-z0-9._-]", "_") + ".bak");
            Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
            SkyblockMod.LOG.info("Updating the save from {}; the old one is {}", from, copy);
        } catch (IOException e) {
            SkyblockMod.LOG.error("Could not back up {}", file, e);
        }
    }
}
