package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.protocol.game.ClientboundResetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/** The board on the right of the screen. It is sent straight to each player and never touches the world's scoreboard. */
public final class Sidebar {
    private static final String NAME = "ssb_sidebar";
    private static final Map<UUID, List<String>> SHOWN = new HashMap<>();

    private Sidebar() {}

    public static void forget(ServerPlayer p) {
        SHOWN.remove(p.getUUID());
    }

    public static void update(ServerPlayer p) {
        PlayerData d = PlayerData.of(p);
        List<String> old = SHOWN.get(p.getUUID());
        if (!d.sidebar) {
            if (old != null) p.connection.send(new ClientboundSetObjectivePacket(objective(), ClientboundSetObjectivePacket.METHOD_REMOVE));
            SHOWN.remove(p.getUUID());
            return;
        }
        if (old == null) {
            Objective o = objective();
            p.connection.send(new ClientboundSetObjectivePacket(o, ClientboundSetObjectivePacket.METHOD_ADD));
            p.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, o));
            old = List.of();
        }
        List<String> lines = lines(p, d);
        for (int i = 0; i < lines.size(); i++) {
            if (i < old.size() && old.get(i).equals(lines.get(i))) continue;
            p.connection.send(new ClientboundSetScorePacket("ssb" + i, NAME, 100 - i, Optional.of(Text.of(lines.get(i))), Optional.empty()));
        }
        for (int i = lines.size(); i < old.size(); i++) p.connection.send(new ClientboundResetScorePacket("ssb" + i, NAME));
        SHOWN.put(p.getUUID(), lines);
    }

    private static Objective objective() {
        return new Scoreboard().addObjective(NAME, ObjectiveCriteria.DUMMY, Text.of("§b§lSOLO SKYBLOCK"),
            ObjectiveCriteria.RenderType.INTEGER, false, BlankFormat.INSTANCE);
    }

    private static List<String> lines(ServerPlayer p, PlayerData d) {
        SkyData data = SkyData.get(p.server);
        long spawners = Islands.spawners(data, Islands.of(p));
        List<String> l = new ArrayList<>();
        l.add("§r ");
        if (!Ranks.shown(d).prefix.isEmpty()) l.add("§7Rank: " + Ranks.shown(d).title());
        l.add("§7Balance: §a" + Text.shortMoney(d.balance));
        l.add("§7Gems: §d" + Text.number(d.gems));
        l.add("§7Level: §b" + Leveling.level(d) + " §8(" + Dungeon.Rank.of(Leveling.level(d)) + "-Rank)");
        l.add("§7Island level: §b" + Islands.of(p).level);
        l.add("§7Spawners: §d" + spawners);
        l.add("§7Crates: §e" + Crates.allOwned(p));
        l.add("§7Mob kills: §c" + String.format(java.util.Locale.ROOT, "%,d", d.stat("kills")));
        if (d.boostTicks > 0) l.add("§6" + d.boostMult + "x sell §7" + Text.time(d.boostTicks / 20));
        l.add("§r§r ");
        l.add("§f" + Guests.menuKey(p) + " §7for the menu");
        return l;
    }
}
