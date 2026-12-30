package com.theemeraldpig.skyblock;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/** Who has which island. Each has a world of its own (IslandWorlds). Before 1.9.0 they lay on a grid in the overworld, whose cells are still their ids. */
public final class Islands {
    static final int SIZE = 2048;
    /** Lets the tests use islands in a world that isn't a skyblock world. */
    static boolean testing;
    private static final Map<UUID, Long> INVITES = new HashMap<>();

    private Islands() {}

    /** One island and what belongs to it. */
    public static class Plot {
        /** Its cell of the grid, packed like a chunk position. The middle one is 0. */
        public final long id;
        public UUID owner;
        /** Which of the owner's profiles it belongs to. */
        public int profile;
        /** Somebody lived here and started over. New players don't get it. */
        public boolean left;
        public BlockPos home;
        public boolean made, open = true;
        /** Whether it has its own world. */
        public boolean world;
        public int level, bestLevel;
        public final Map<String, Integer> upgrades = new ConcurrentHashMap<>();
        /** Bought island types, and where the middle of each is. */
        public final Map<String, BlockPos> types = new HashMap<>();

        Plot(long id) {
            this.id = id;
            home = center().above();
        }

        void abandon() {
            owner = null;
            left = true;
        }

        /** The grass block in the middle. */
        BlockPos center() {
            return world ? new BlockPos(0, Island.TOP, 0) : grid();
        }

        /** Where the middle is in the overworld, or was. */
        BlockPos grid() {
            return new BlockPos(ChunkPos.getX(id) * SIZE, Island.TOP, ChunkPos.getZ(id) * SIZE);
        }

        public int upgrade(Upgrade u) {
            return Math.min(u.max, upgrades.getOrDefault(u.name(), 0));
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag(), us = new CompoundTag();
            t.putLong("id", id);
            if (owner != null) t.putUUID("owner", owner);
            t.putInt("profile", profile);
            t.putBoolean("left", left);
            t.putLong("home", home.asLong());
            t.putBoolean("made", made);
            t.putBoolean("world", world);
            t.putBoolean("open", open);
            t.putInt("level", level);
            t.putInt("bestLevel", bestLevel);
            upgrades.forEach(us::putInt);
            t.put("upgrades", us);
            CompoundTag ts = new CompoundTag();
            types.forEach((k, at) -> ts.putLong(k, at.asLong()));
            t.put("types", ts);
            return t;
        }

        static Plot load(CompoundTag t) {
            Plot x = new Plot(t.getLong("id"));
            if (t.hasUUID("owner")) x.owner = t.getUUID("owner");
            x.profile = t.getInt("profile");
            x.left = t.getBoolean("left");
            if (t.contains("home")) x.home = BlockPos.of(t.getLong("home"));
            x.made = t.getBoolean("made");
            x.world = t.getBoolean("world");
            x.open = !t.contains("open") || t.getBoolean("open");
            x.level = t.getInt("level");
            x.bestLevel = t.getInt("bestLevel");
            CompoundTag us = t.getCompound("upgrades");
            for (String k : us.getAllKeys()) x.upgrades.put(k, us.getInt(k));
            CompoundTag ts = t.getCompound("types");
            for (String k : ts.getAllKeys()) x.types.put(k, BlockPos.of(ts.getLong(k)));
            return x;
        }
    }

    /** Whether everybody has their own island. Otherwise all share the one in the middle. */
    static boolean own(MinecraftServer server) {
        return testing || Config.general.ownIslands && Island.isSkyblock(server);
    }

    static boolean owns(UUID id, PlayerData d, Plot x) {
        return id.equals(x.owner) && x.profile == d.profile;
    }

    static boolean owns(ServerPlayer p, Plot x) {
        return owns(p.getUUID(), PlayerData.of(p), x);
    }

    /** The island this player lives on. New players get one here. */
    public static Plot of(ServerPlayer p) {
        SkyData data = SkyData.get(p.server);
        if (!own(p.server)) return data.main();
        PlayerData d = PlayerData.of(p);
        Plot x = d.island == null ? null : data.islands.get(d.island);
        if (x != null) return x;
        x = data.islands.values().stream().filter(i -> owns(p, i)).findFirst().orElse(null);
        if (x == null) x = data.main().owner == null && !data.main().left ? data.main() : create(p.server, data);
        x.owner = p.getUUID();
        x.profile = d.profile;
        d.island = x.id;
        // Kept from now on, whatever happens to the server.
        SkyblockMod.saveSoon();
        return x;
    }

    /** Builds an island in a new world. Its id is the first free one, going round the middle in growing squares. */
    private static Plot create(MinecraftServer server, SkyData data) {
        java.util.Set<Long> taken = IslandWorlds.all(server);
        for (int ring = 1; ; ring++) {
            for (int x = -ring; x <= ring; x++) {
                for (int z = -ring; z <= ring; z++) {
                    long id = ChunkPos.asLong(x, z);
                    if (Math.max(Math.abs(x), Math.abs(z)) != ring || data.islands.containsKey(id) || taken.contains(id)) continue;
                    Plot plot = new Plot(id);
                    // An island that lost its owner may still be there. Its id has to stay free for it.
                    if (!free(server.overworld(), plot.center())) continue;
                    plot.world = true;
                    plot.home = plot.center().above();
                    IslandType.build(IslandWorlds.of(server, plot), plot.center(), null);
                    plot.made = true;
                    data.islands.put(id, plot);
                    return plot;
                }
            }
        }
    }

    static boolean free(ServerLevel level, BlockPos center) {
        return BlockPos.betweenClosedStream(center.offset(-9, -9, -9), center.offset(9, 9, 9)).allMatch(level::isEmptyBlock);
    }

    /** Islands that belong to nobody any more, because the save was lost. */
    static List<Plot> lost(MinecraftServer server, SkyData data) {
        List<Plot> all = new ArrayList<>();
        java.util.Set<Long> worlds = IslandWorlds.all(server);
        for (long id : worlds) {
            Plot known = data.islands.get(id);
            if (known != null && known.owner != null) continue;
            Plot plot = known == null ? new Plot(id) : known;
            plot.world = true;
            if (known == null) plot.home = plot.center().above();
            all.add(plot);
        }
        // In the overworld, from before islands had worlds. They filled the rings from the inside, so after a ring without any there are no more.
        for (int ring = 0, empty = 0; empty < 1 && ring < 12; ring++) {
            empty++;
            for (int x = -ring; x <= ring; x++) for (int z = -ring; z <= ring; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) != ring) continue;
                long id = ChunkPos.asLong(x, z);
                Plot known = data.islands.get(id), plot = known == null ? new Plot(id) : known;
                if (known != null && known.owner != null || worlds.contains(id)) empty = 0;
                else if (!free(server.overworld(), plot.grid())) {
                    empty = 0;
                    all.add(plot);
                }
            }
        }
        return all;
    }

    /** Makes the land around this spot somebody's island. What they had is left where it is. */
    static String give(MinecraftServer server, UUID to, PlayerData d, Level level, BlockPos pos) {
        SkyData data = SkyData.get(server);
        Plot x = at(data, level, pos);
        Long world = IslandWorlds.id(level.dimension());
        if (x == null && world == null && (level.dimension() != Level.OVERWORLD || data.islands.containsKey(gridId(pos)))) return "§cStand on the island first.";
        if (x != null && x.owner != null && !owns(to, d, x)) return "§cThis island belongs to " + name(data, x.owner) + (to.equals(x.owner) ? ", in another profile." : ".");
        if (x == null) {
            x = new Plot(world != null ? world : gridId(pos));
            x.world = world != null;
            data.islands.put(x.id, x);
        }
        for (Plot other : data.islands.values()) if (other != x && owns(to, d, other)) other.abandon();
        x.owner = to;
        x.profile = d.profile;
        x.made = true;
        x.home = pos.immutable();
        d.island = x.id;
        SkyblockMod.saveSoon();
        return "This island now belongs to " + name(data, to) + ", with their home where you stand.";
    }

    static long gridId(BlockPos pos) {
        return ChunkPos.asLong(Math.floorDiv(pos.getX() + SIZE / 2, SIZE), Math.floorDiv(pos.getZ() + SIZE / 2, SIZE));
    }

    /** The island that is or was at this place in the overworld. */
    static Plot cell(SkyData data, BlockPos pos) {
        return data.islands.get(gridId(pos));
    }

    /** The island whose land this is, or null. */
    static Plot at(SkyData data, Level level, BlockPos pos) {
        Long world = IslandWorlds.id(level.dimension());
        if (world != null) return data.islands.get(world);
        Plot x = level.dimension() == Level.OVERWORLD ? cell(data, pos) : null;
        return x == null || x.world ? null : x;
    }

    /** Whether this is the world of an island. */
    public static boolean world(Level level) {
        return IslandWorlds.id(level.dimension()) != null;
    }

    /** True on somebody else's island. Always false on the client, which doesn't know. */
    public static boolean visiting(Player player) {
        if (!(player instanceof ServerPlayer p) || !world(p.level()) && p.level().dimension() != Level.OVERWORLD || !own(p.server)) return false;
        Plot here = at(SkyData.get(p.server), p.level(), p.blockPosition());
        return here != null && here != of(p);
    }

    /** A visitor who may not touch anything. */
    public static boolean guest(Player p) {
        return visiting(p) && !((ServerPlayer) p).gameMode.isCreative();
    }

    /** Whether this player may use a spawner, crate or robot of this island, wherever it stands. */
    static boolean mine(ServerPlayer p, long island) {
        return !own(p.server) || p.gameMode.isCreative() || of(p).id == island;
    }

    /** The island that something placed here belongs to. */
    static long idFor(ServerPlayer p, BlockPos pos) {
        Plot here = at(SkyData.get(p.server), p.level(), pos);
        return own(p.server) && here != null ? here.id : of(p).id;
    }

    static long spawners(SkyData data, Plot x) {
        return data.placed.values().stream().filter(s -> !s.crate && s.island == x.id).mapToLong(s -> s.count).sum();
    }

    static List<GlobalPos> robots(SkyData data, Plot x) {
        return data.robots.entrySet().stream().filter(e -> e.getValue().island == x.id).map(Map.Entry::getKey).toList();
    }

    /** Also those who are playing another profile right now. */
    static List<UUID> members(SkyData data, Plot x) {
        return data.players.entrySet().stream().filter(e -> e.getValue().island != null && e.getValue().island == x.id || e.getValue().parked.values().stream().anyMatch(t -> on(t, x))).map(Map.Entry::getKey).toList();
    }

    private static boolean on(CompoundTag profile, Plot x) {
        return profile.contains("island") && profile.getLong("island") == x.id;
    }

    static String name(SkyData data, UUID id) {
        PlayerData d = data.players.get(id);
        return d == null || d.name.isEmpty() ? "Someone" : d.name;
    }

    // ---- Visiting and living together ----
    static void visit(ServerPlayer p, Plot x) {
        if (!x.open && x != of(p) && !p.gameMode.isCreative()) {
            Text.send(p, "§cThat island is closed to visitors.");
            return;
        }
        Island.go(p, x);
        if (x != of(p)) Text.send(p, "Welcome to the island of §f" + name(SkyData.get(p.server), x.owner) + "§7. You can look around, but not change anything. To go back home:", "is");
    }

    static void lock(ServerPlayer p) {
        Plot x = of(p);
        x.open = !x.open;
        Text.send(p, "Your island is now " + (x.open ? "§aopen to visitors" : "§cclosed to visitors") + "§7.");
        if (x.open) return;
        for (ServerPlayer o : p.server.getPlayerList().getPlayers()) {
            if (guest(o) && at(SkyData.get(p.server), o.level(), o.blockPosition()) == x) Island.goHome(o);
        }
    }

    static void invite(ServerPlayer p, ServerPlayer to) {
        SkyData data = SkyData.get(p.server);
        Plot x = of(p);
        if (!own(p.server)) Text.send(p, "§cEverybody shares one island here.");
        else if (of(to) == x) Text.send(p, "§c" + to.getScoreboardName() + " already lives here.");
        else if (members(data, x).size() >= Config.general.maxIslandMembers) Text.send(p, "§cAn island has room for " + Config.general.maxIslandMembers + " players.");
        else {
            INVITES.put(to.getUUID(), x.id);
            Text.send(p, "Invited §f" + to.getScoreboardName() + "§7 to live on your island.");
            Text.send(to, "§f" + p.getScoreboardName() + "§7 invites you to live on their island. Yours stays as it is, for if you ever leave again. To move in:", "is accept");
        }
    }

    static void accept(ServerPlayer p) {
        SkyData data = SkyData.get(p.server);
        Long id = INVITES.get(p.getUUID());
        Plot x = id == null || !own(p.server) ? null : data.islands.get(id), old = of(p);
        if (x == null) Text.send(p, "§cNobody has invited you.");
        else if (members(data, x).size() >= Config.general.maxIslandMembers) Text.send(p, "§cThat island is full.");
        else if (owns(p, old) && members(data, old).size() > 1) Text.send(p, "§cOthers live on your island. Take them off your team first.", "is team");
        else {
            INVITES.remove(p.getUUID());
            PlayerData.of(p).island = x.id;
            Island.goHome(p);
            for (ServerPlayer o : p.server.getPlayerList().getPlayers()) if (of(o) == x) Text.send(o, "§a" + p.getScoreboardName() + " now lives on your island!");
        }
    }

    static void leave(ServerPlayer p) {
        if (!own(p.server) || owns(p, of(p))) {
            Text.send(p, "§cThis is your own island.");
            return;
        }
        remove(p.server, p.getUUID(), of(p));
        Text.send(p, "You are back on your own island.");
    }

    /** Sends somebody back to the island they own, or to a new one. What they placed stays. */
    static void remove(MinecraftServer server, UUID id, Plot x) {
        PlayerData d = SkyData.get(server).players.get(id);
        if (d == null) return;
        d.parked.values().stream().filter(t -> on(t, x)).forEach(t -> t.remove("island"));
        if (d.island == null || d.island != x.id) return;
        d.island = null;
        INVITES.remove(id);
        ServerPlayer p = server.getPlayerList().getPlayer(id);
        if (p == null) return;
        p.closeContainer();
        Island.goHome(p);
    }

    static void forget(UUID id) {
        INVITES.remove(id);
    }

    static void forget() {
        INVITES.clear();
    }

    static ItemStack head(SkyData data, UUID id, String... lore) {
        ItemStack s = Text.icon(Items.PLAYER_HEAD, "§b§l" + name(data, id), lore);
        s.set(DataComponents.PROFILE, new ResolvableProfile(new GameProfile(id, name(data, id))));
        return s;
    }

    /** The people who live here, then those who could. */
    public static class TeamPage extends Menus.ListPage<UUID> {
        private List<UUID> members = List.of(), all = List.of();
        private UUID sure;

        @Override
        public String title() {
            return "§8Island Team";
        }

        @Override
        String tab() {
            return "island";
        }

        @Override
        public void draw(Gui g) {
            members = members(SkyData.get(g.player.server), of(g.player));
            all = new ArrayList<>(members);
            for (ServerPlayer o : g.player.server.getPlayerList().getPlayers()) if (!all.contains(o.getUUID())) all.add(o.getUUID());
            super.draw(g);
        }

        @Override
        List<UUID> entries() {
            return all;
        }

        @Override
        Gui.Page parent() {
            return new Menus.IslandPage();
        }

        @Override
        void drawEntry(Gui g, int slot, UUID id) {
            ServerPlayer p = g.player;
            SkyData data = SkyData.get(p.server);
            Plot x = of(p);
            if (!members.contains(id)) {
                g.set(slot, head(data, id, "§7Lives on another island", "§eClick to invite them to yours"), c -> {
                    ServerPlayer to = p.server.getPlayerList().getPlayer(id);
                    if (to != null) invite(p, to);
                });
            } else if (id.equals(x.owner)) g.set(slot, head(data, id, "§6Owner of this island"));
            else if (!owns(p, x)) g.set(slot, head(data, id, "§aLives here"));
            else g.set(slot, head(data, id, "§aLives here", id.equals(sure) ? "§cClick again to take them off your team" : "§eClick to take them off your team"), c -> {
                if (id.equals(sure)) remove(p.server, id, x);
                sure = id.equals(sure) ? null : id;
                g.redraw();
            });
        }

        @Override
        void drawExtra(Gui g) {
            if (own(g.player.server) && !owns(g.player, of(g.player))) {
                g.set(46, Text.icon(Items.OAK_BOAT, "§cLeave this island", "§7You get an island of your own.", "§7Take your things with you first!"), c -> leave(g.player));
            }
        }
    }

    /** All islands, the best first. */
    public static class VisitPage extends Menus.ListPage<Plot> {
        @Override
        public String title() {
            return "§8Visit Islands";
        }

        @Override
        String tab() {
            return "island";
        }

        List<Plot> plots = List.of();

        @Override
        public void draw(Gui g) {
            plots = SkyData.get(g.player.server).islands.values().stream().filter(x -> x.owner != null)
                .sorted(Comparator.comparingInt((Plot x) -> -x.bestLevel).thenComparingLong(x -> x.id)).toList();
            super.draw(g);
        }

        @Override
        List<Plot> entries() {
            return plots;
        }

        @Override
        Gui.Page parent() {
            return new Menus.IslandPage();
        }

        @Override
        void drawEntry(Gui g, int slot, Plot x) {
            SkyData data = SkyData.get(g.player.server);
            List<UUID> members = members(data, x);
            long online = members.stream().filter(id -> g.player.server.getPlayerList().getPlayer(id) != null).count();
            g.set(slot, head(data, x.owner, "§7Place: §e#" + (plots.indexOf(x) + 1), "§7Best level: §b" + x.bestLevel, "§7Players: §f" + members.size() + " §8(" + online + " online)",
                x == of(g.player) ? "§aYour island" : x.open ? "§eClick to visit" : "§cClosed to visitors"), c -> {
                g.player.closeContainer();
                visit(g.player, x);
            });
        }
    }
}
