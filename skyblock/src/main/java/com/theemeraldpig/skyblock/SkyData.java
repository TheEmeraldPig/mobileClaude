package com.theemeraldpig.skyblock;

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
    public boolean islandMade;
    public BlockPos home = new BlockPos(0, 65, 0);
    public int bestLevel;
    public int level;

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
            list.add(c);
        });
        t.put("placed", list);
        t.putBoolean("islandMade", islandMade);
        t.putLong("home", home.asLong());
        t.putInt("bestLevel", bestLevel);
        t.putInt("level", level);
        return t;
    }

    public static SkyData load(CompoundTag t, HolderLookup.Provider registries) {
        SkyData d = new SkyData();
        CompoundTag ps = t.getCompound("players");
        for (String k : ps.getAllKeys()) d.players.put(UUID.fromString(k), PlayerData.load(ps.getCompound(k)));
        CompoundTag us = t.getCompound("upgrades");
        for (String k : us.getAllKeys()) d.upgrades.put(k, us.getInt(k));
        for (Tag e : t.getList("placed", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(c.getString("dim")));
            d.placed.put(GlobalPos.of(dim, BlockPos.of(c.getLong("pos"))),
                new Placed(c.getBoolean("crate"), c.getString("type"), c.getInt("count")));
        }
        d.islandMade = t.getBoolean("islandMade");
        d.home = BlockPos.of(t.getLong("home"));
        d.bestLevel = t.getInt("bestLevel");
        d.level = t.getInt("level");
        return d;
    }
}
