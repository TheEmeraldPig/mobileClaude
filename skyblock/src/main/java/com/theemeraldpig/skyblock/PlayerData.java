package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;

public class PlayerData {
    public double balance;
    public boolean joined;
    public boolean sidebar = true;
    public long lastDaily;
    public int streak;
    public long playTicks;
    public double boostMult = 1;
    public long boostTicks;
    /** A crate reward that was won but not handed over yet, as "crate:index". */
    public String pendingCrate = "";
    /** The bought rank, and a staff title that is shown in its place. */
    public String rank = "", staff = "";
    public boolean fly;
    /** The id of the island this player lives on, or null before they have one. See Islands.of. */
    public Long island;
    public long gems, mutedUntil;
    /** Messages from while the player was away. */
    public final List<String> mail = new ArrayList<>();
    public String name = "";
    /** Which profile is being played, and the others by their number. See Profiles. */
    public int profile;
    public final Map<Integer, CompoundTag> parked = new java.util.TreeMap<>();
    public long resetAt;
    /** Every profile that was reset, oldest first, and what an operator wants done when this player joins. */
    public final List<CompoundTag> backups = new ArrayList<>();
    public String waiting = "";
    /** What is the same in every profile. */
    private static final List<String> ACCOUNT = List.of("gems", "joined", "sidebar", "rank", "staff", "fly", "name", "mutedUntil", "mail", "profile", "parked", "resetAt", "backups", "waiting");
    public final Map<String, Long> stats = new HashMap<>();
    public final Set<String> claimed = new HashSet<>();

    public static PlayerData of(ServerPlayer p) {
        return SkyData.get(p.server).players.computeIfAbsent(p.getUUID(), u -> {
            PlayerData d = new PlayerData();
            d.balance = Config.general.startingMoney;
            return d;
        });
    }

    public void pay(double amount) {
        balance = Math.round((balance + amount) * 100) / 100.0;
    }

    public boolean take(double amount) {
        if (balance + 1e-6 < amount) return false;
        pay(-amount);
        return true;
    }

    public long stat(String key) {
        return stats.getOrDefault(key, 0L);
    }

    /** Adds to a counter and announces any challenge this finishes. */
    public void count(ServerPlayer p, String key, long n) {
        long before = stat(key), after = before + n;
        stats.put(key, after);
        for (Config.Challenge c : Config.challenges) {
            if (c.stat.equals(key) && before < c.target && after >= c.target && Quests.ready(this, c)) {
                Text.send(p, "§aQuest complete: §f" + c.name + "§a!", "quests");
                Sounds.levelUp(p);
            }
        }
    }

    /** Not saved: joined just now, and may still stand where the island was before it had its own world. */
    boolean moving;

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putDouble("balance", balance);
        t.putBoolean("joined", joined);
        t.putBoolean("sidebar", sidebar);
        t.putLong("lastDaily", lastDaily);
        t.putInt("streak", streak);
        t.putLong("playTicks", playTicks);
        t.putDouble("boostMult", boostMult);
        t.putLong("boostTicks", boostTicks);
        t.putString("pendingCrate", pendingCrate);
        t.putString("rank", rank);
        t.putString("staff", staff);
        t.putBoolean("fly", fly);
        if (island != null) t.putLong("island", island);
        t.putString("name", name);
        t.putLong("gems", gems);
        t.putLong("mutedUntil", mutedUntil);
        ListTag m = new ListTag();
        mail.forEach(s -> m.add(StringTag.valueOf(s)));
        t.put("mail", m);
        CompoundTag s = new CompoundTag();
        stats.forEach(s::putLong);
        t.put("stats", s);
        ListTag c = new ListTag();
        claimed.forEach(id -> c.add(StringTag.valueOf(id)));
        t.put("claimed", c);
        t.putInt("profile", profile);
        CompoundTag others = new CompoundTag();
        parked.forEach((i, x) -> others.put("" + i, x));
        t.put("parked", others);
        t.putLong("resetAt", resetAt);
        ListTag old = new ListTag();
        old.addAll(backups);
        t.put("backups", old);
        t.putString("waiting", waiting);
        return t;
    }

    /** Only what belongs to the profile that is being played. */
    CompoundTag saveProfile() {
        CompoundTag t = save();
        ACCOUNT.forEach(t::remove);
        return t;
    }

    /** Goes on with another profile, or with a new one. */
    void loadProfile(CompoundTag t) {
        if (t == null) {
            PlayerData fresh = new PlayerData();
            fresh.balance = Config.general.startingMoney;
            t = fresh.saveProfile();
        }
        CompoundTag all = save();
        saveProfile().getAllKeys().forEach(all::remove);
        read(all.merge(t));
    }

    public static PlayerData load(CompoundTag t) {
        PlayerData d = new PlayerData();
        d.read(t);
        return d;
    }

    private void read(CompoundTag t) {
        PlayerData d = this;
        d.balance = t.getDouble("balance");
        d.joined = t.getBoolean("joined");
        d.sidebar = t.getBoolean("sidebar");
        d.lastDaily = t.getLong("lastDaily");
        d.streak = t.getInt("streak");
        d.playTicks = t.getLong("playTicks");
        d.boostMult = Math.max(1, t.getDouble("boostMult"));
        d.boostTicks = t.getLong("boostTicks");
        d.pendingCrate = t.getString("pendingCrate");
        d.rank = t.getString("rank");
        d.staff = t.getString("staff");
        d.fly = t.getBoolean("fly");
        d.island = t.contains("island") ? t.getLong("island") : null;
        d.name = t.getString("name");
        d.gems = t.getLong("gems");
        d.mutedUntil = t.getLong("mutedUntil");
        d.mail.clear();
        for (Tag m : t.getList("mail", Tag.TAG_STRING)) d.mail.add(m.getAsString());
        CompoundTag s = t.getCompound("stats");
        d.stats.clear();
        for (String k : s.getAllKeys()) d.stats.put(k, s.getLong(k));
        d.claimed.clear();
        for (Tag c : t.getList("claimed", Tag.TAG_STRING)) d.claimed.add(c.getAsString());
        d.profile = t.getInt("profile");
        d.parked.clear();
        CompoundTag others = t.getCompound("parked");
        for (String k : others.getAllKeys()) {
            CompoundTag x = others.getCompound(k);
            // In 1.10.0 every profile had its own.
            d.gems += x.getLong("gems");
            x.remove("gems");
            d.parked.put(Integer.parseInt(k), x);
        }
        d.resetAt = t.getLong("resetAt");
        d.backups.clear();
        for (Tag b : t.getList("backups", Tag.TAG_COMPOUND)) d.backups.add((CompoundTag) b);
        d.waiting = t.getString("waiting");
    }
}
