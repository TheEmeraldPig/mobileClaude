package com.theemeraldpig.skyblock;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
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
    /** By their cell of the grid. The game itself asks for these from other threads now and then. */
    public final Map<Long, Islands.Plot> islands = new ConcurrentHashMap<>();
    public final Map<GlobalPos, Placed> placed = new LinkedHashMap<>();
    public boolean hubMade;
    public final Map<GlobalPos, Robot> robots = new LinkedHashMap<>();

    /** What Market remembers: how much everything rose, and how far each item is from that. */
    public double marketRise;
    public final Map<String, Double> market = new HashMap<>();

    /** What players sell to each other, newest first. */
    public final List<PlayerShop.Offer> offers = new ArrayList<>();
    /** Tickets of the running lottery. */
    public final Map<UUID, Integer> lottery = new LinkedHashMap<>();
    public double lotteryPot;
    public long lotteryTicks;
    /** The hub of 1.8.0 stands beside the first one, which people may have changed. */
    public boolean newHub;

    /** Raise this when old saves need converting, and convert them in load. */
    static final int VERSION = 3;

    public static SkyData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "soloskyblock");
    }

    /** The island in the middle of the world. */
    public Islands.Plot main() {
        return islands.computeIfAbsent(0L, Islands.Plot::new);
    }

    /** What an island has reached; one that is gone counts as the one in the middle. */
    public int upgrade(long island, Upgrade u) {
        return islands.getOrDefault(island, main()).upgrade(u);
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
        ListTag plots = new ListTag();
        islands.values().forEach(x -> plots.add(x.save()));
        t.put("islands", plots);
        ListTag list = new ListTag();
        placed.forEach((pos, p) -> {
            CompoundTag c = new CompoundTag();
            c.putString("dim", pos.dimension().location().toString());
            c.putLong("pos", pos.pos().asLong());
            c.putBoolean("crate", p.crate);
            c.putString("type", p.type);
            c.putInt("count", p.count);
            c.putInt("radius", p.radius);
            c.putLong("island", p.island);
            CompoundTag addons = new CompoundTag();
            p.addons.forEach((a, n) -> addons.putInt(a.id(), n));
            c.put("addons", addons);
            list.add(c);
        });
        t.put("placed", list);
        t.putBoolean("hubMade", hubMade);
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
        ListTag shop = new ListTag();
        offers.forEach(o -> shop.add(o.save(registries)));
        t.put("offers", shop);
        CompoundTag tickets = new CompoundTag();
        lottery.forEach((id, n) -> tickets.putInt(id.toString(), n));
        t.put("lottery", tickets);
        t.putDouble("lotteryPot", lotteryPot);
        t.putLong("lotteryTicks", lotteryTicks);
        t.putBoolean("newHub", newHub);
        t.putInt("version", VERSION);
        t.putString("modVersion", SkyblockMod.version());
        return t;
    }

    /** Reads a save from this or any older version. Fields that are missing keep their normal starting value. */
    public static SkyData load(CompoundTag t, HolderLookup.Provider registries) {
        SkyData d = new SkyData();
        CompoundTag ps = t.getCompound("players");
        for (String k : ps.getAllKeys()) entry("player " + k, () -> d.players.put(UUID.fromString(k), PlayerData.load(ps.getCompound(k))));
        for (Tag e : t.getList("islands", Tag.TAG_COMPOUND)) {
            entry("island " + e, () -> {
                Islands.Plot x = Islands.Plot.load((CompoundTag) e);
                d.islands.put(x.id, x);
            });
        }
        if (!t.contains("islands")) d.shareOldIsland(t);
        for (Tag e : t.getList("placed", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            entry("placed block " + c, () -> {
                Placed p = new Placed(c.getBoolean("crate"), c.getString("type"), Math.max(1, c.getInt("count")));
                if (c.contains("radius")) p.radius = c.getInt("radius");
                p.island = c.getLong("island");
                CompoundTag addons = c.getCompound("addons");
                for (String k : addons.getAllKeys()) if (Addon.byId(k) != null) p.addons.put(Addon.byId(k), addons.getInt(k));
                d.placed.put(position(c), p);
            });
        }
        for (Tag e : t.getList("robots", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            entry("robot " + c, () -> d.robots.put(position(c), Robot.load(c, registries)));
        }
        d.hubMade = t.getBoolean("hubMade");
        for (Tag e : t.getList("offers", Tag.TAG_COMPOUND)) entry("offer " + e, () -> d.offers.add(PlayerShop.Offer.load((CompoundTag) e, registries)));
        CompoundTag tickets = t.getCompound("lottery");
        for (String k : tickets.getAllKeys()) entry("ticket " + k, () -> d.lottery.put(UUID.fromString(k), tickets.getInt(k)));
        d.lotteryPot = t.getDouble("lotteryPot");
        d.lotteryTicks = t.getLong("lotteryTicks");
        d.newHub = t.getBoolean("newHub");
        d.marketRise = t.getDouble("marketRise");
        CompoundTag prices = t.getCompound("market");
        for (String k : prices.getAllKeys()) d.market.put(k, prices.getDouble(k));
        return d;
    }

    /** Up to 1.6.0 everybody shared one island. It stays theirs; whoever played most owns it. */
    private void shareOldIsland(CompoundTag t) {
        CompoundTag old = t.copy();
        old.putLong("id", 0);
        old.putBoolean("made", t.getBoolean("islandMade"));
        Islands.Plot x = Islands.Plot.load(old);
        islands.put(x.id, x);
        players.forEach((id, d) -> {
            if (!d.joined) return;
            d.island = x.id;
            if (x.owner == null || d.playTicks > players.get(x.owner).playTicks) x.owner = id;
        });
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

    /**
     * Minecraft writes over the old file, so closing the server at that moment leaves half a file, and it would start over with nothing.
     * This writes beside it and then swaps the two, and keeps the one from before.
     */
    @Override
    public void save(File file, HolderLookup.Provider registries) {
        CompoundTag t = new CompoundTag();
        t.put("data", save(new CompoundTag(), registries));
        NbtUtils.addCurrentDataVersion(t);
        Path to = file.toPath(), fresh = to.resolveSibling(to.getFileName() + "_new"), old = previous(to);
        try {
            NbtIo.writeCompressed(t, fresh);
            read(fresh);
            if (Files.exists(to)) Files.copy(to, old, StandardCopyOption.REPLACE_EXISTING);
            Files.move(fresh, to, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            SkyblockMod.LOG.error("Could not save {}", file, e);
        }
    }

    private static Path previous(Path file) {
        return file.resolveSibling(file.getFileName() + "_old");
    }

    private static CompoundTag read(Path file) throws IOException {
        try {
            CompoundTag t = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            if (!t.contains("data")) throw new IOException("Nothing in " + file);
            return t.getCompound("data");
        } catch (RuntimeException e) {
            throw new IOException(e);
        }
    }

    /** Runs before the world loads. Goes back to the newest good copy if the save is damaged, and copies it before a different version of the mod touches it. */
    static void backup(Path file) {
        try {
            if (!Files.exists(file) && !Files.exists(previous(file))) return;
            CompoundTag data;
            try {
                data = read(file);
            } catch (IOException e) {
                SkyblockMod.LOG.error("{} is damaged; looking for a good copy", file, e);
                if (Files.exists(file)) Files.copy(file, file.resolveSibling("soloskyblock-damaged-" + System.currentTimeMillis() + ".bak"));
                data = restore(file);
                if (data == null) return;
            }
            String from = data.contains("modVersion") ? data.getString("modVersion") : "1.0.0";
            if (from.equals(SkyblockMod.version())) return;
            if (data.getInt("version") > VERSION) {
                SkyblockMod.LOG.warn("This world was last played with a newer Solo Skyblock ({}); newer things may be lost", from);
            }
            Path copy = file.resolveSibling("soloskyblock-" + from.replaceAll("[^A-Za-z0-9._-]", "_") + ".bak");
            Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
            SkyblockMod.LOG.info("Updating the save from {}; the old one is {}", from, copy);
        } catch (IOException e) {
            SkyblockMod.LOG.error("Could not back up {}", file, e);
        }
    }

    private static CompoundTag restore(Path file) throws IOException {
        List<Path> copies;
        try (var all = Files.list(file.getParent())) {
            copies = new ArrayList<>(all.filter(f -> f.getFileName().toString().matches("soloskyblock.*\\.bak|soloskyblock\\.dat_(old|new)")).toList());
        }
        copies.sort(java.util.Comparator.comparingLong(f -> -f.toFile().lastModified()));
        for (Path copy : copies) {
            try {
                CompoundTag data = read(copy);
                Files.copy(copy, file, StandardCopyOption.REPLACE_EXISTING);
                SkyblockMod.LOG.warn("Went back to the copy {}", copy);
                return data;
            } catch (IOException e) {
                SkyblockMod.LOG.warn("{} is no good either", copy);
            }
        }
        SkyblockMod.LOG.error("There is no good copy. Islands are still in the world: an operator can use /admin island lost and /admin island give");
        return null;
    }
}
