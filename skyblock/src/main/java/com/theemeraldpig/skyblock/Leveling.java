package com.theemeraldpig.skyblock;

import java.util.Locale;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Jobs, XP, hunter levels and stats. Everything is kept in PlayerData.stats: xp, job:NAME and point:NAME. */
public final class Leveling {
    public static final int MAX_LEVEL = 100, MAX_POINTS = 60, POINTS_PER_LEVEL = 3;
    private static final double RESPEC = 5000;

    private Leveling() {}

    /** Every step units of work pay money; every unit gives XP. */
    public enum Job {
        MINER("Miner", Items.COBBLESTONE, "cobblestone mined (ores count as 4)", 64, 100, 1),
        FARMER("Farmer", Items.WHEAT, "ripe crops harvested", 32, 120, 2),
        LUMBERJACK("Lumberjack", Items.OAK_LOG, "logs chopped", 32, 80, 2),
        SLAYER("Slayer", Items.BONE, "mobs killed", 20, 60, 4),
        FISHER("Fisher", Items.FISHING_ROD, "fish caught", 5, 200, 15);

        final String title, unit;
        final Item icon;
        final int step, pay, xp;

        Job(String title, Item icon, String unit, int step, int pay, int xp) {
            this.title = title;
            this.icon = icon;
            this.unit = unit;
            this.step = step;
            this.pay = pay;
            this.xp = xp;
        }

        String key() { return "job:" + name().toLowerCase(Locale.ROOT); }
    }

    public enum Stat {
        STRENGTH("§cStrength", Items.BLAZE_POWDER, "+0.2 attack damage", Attributes.ATTACK_DAMAGE, 0.2, Operation.ADD_VALUE),
        VITALITY("§aVitality", Items.GOLDEN_APPLE, "+1 health (half a heart)", Attributes.MAX_HEALTH, 1, Operation.ADD_VALUE),
        AGILITY("§bAgility", Items.SUGAR, "+0.5% speed", Attributes.MOVEMENT_SPEED, 0.005, Operation.ADD_MULTIPLIED_BASE),
        INTELLIGENCE("§9Intelligence", Items.ENCHANTED_BOOK, "+3% relic power, -1% relic cooldown", null, 0, null),
        FORTUNE("§6Fortune", Items.EMERALD, "+2% money from jobs and dungeons", Attributes.LUCK, 0.02, Operation.ADD_VALUE),
        PRECISION("§ePrecision", Items.TARGET, "+0.5% chance of a critical hit", null, 0, null),
        FEROCITY("§4Ferocity", Items.REDSTONE, "+1.5% critical damage (from 150%)", null, 0, null),
        TOUGHNESS("§3Toughness", Items.SHIELD, "-0.5% damage taken", null, 0, null),
        RECOVERY("§2Recovery", Items.GLISTERING_MELON_SLICE, "heals 0.02 health a second", null, 0, null);

        final String title, about;
        final Item icon;
        final Holder<Attribute> attribute;
        final double each;
        final Operation how;

        Stat(String title, Item icon, String about, Holder<Attribute> attribute, double each, Operation how) {
            this.title = title;
            this.icon = icon;
            this.about = about;
            this.attribute = attribute;
            this.each = each;
            this.how = how;
        }

        String key() { return "point:" + name().toLowerCase(Locale.ROOT); }
        String plain() { return title.substring(2); }
        /** Points, gear and blessings together. */
        int of(ServerPlayer p) { return (int) PlayerData.of(p).stat(key()) + extra(p); }
        int extra(ServerPlayer p) { return Gear.bonus(p, this) + Dungeon.bonus(p, this); }
    }

    static long xpFor(int level) {
        return 30L * (level - 1) * (level - 1);
    }

    public static int level(PlayerData d) {
        return (int) Math.min(MAX_LEVEL, 1 + Math.sqrt(d.stat("xp") / 30.0));
    }

    static long free(PlayerData d) {
        long used = 0;
        for (Stat s : Stat.values()) used += d.stat(s.key());
        return POINTS_PER_LEVEL * (level(d) - 1L) - used;
    }

    /** Money from work and dungeons grows with Fortune. */
    static double bonus(ServerPlayer p) {
        return (1 + 0.02 * Stat.FORTUNE.of(p)) * Ranks.bonus(PlayerData.of(p));
    }

    public static void work(ServerPlayer p, Job job, long n) {
        if (!p.gameMode.isSurvival() || n <= 0) return;
        PlayerData d = PlayerData.of(p);
        long before = d.stat(job.key()), times = (before + n) / job.step - before / job.step;
        d.count(p, job.key(), n);
        if (times > 0) {
            double pay = times * job.pay * bonus(p);
            Economy.earn(p, pay);
            p.displayClientMessage(Text.of("§e" + job.title + " job: §a+" + Text.money(pay)), true);
        }
        xp(p, n * job.xp);
    }

    public static void xp(ServerPlayer p, long n) {
        PlayerData d = PlayerData.of(p);
        int before = level(d);
        d.count(p, "xp", n);
        int now = level(d);
        if (now == before) return;
        d.count(p, "hunter", now - d.stat("hunter"));
        apply(p);
        p.setHealth(p.getMaxHealth());
        p.connection.send(new ClientboundSetSubtitleTextPacket(Text.of("§fYou are now level §b" + now + " §7(" + Dungeon.Rank.of(now) + "-Rank)")));
        p.connection.send(new ClientboundSetTitleTextPacket(Text.of("§b§lLEVEL UP!")));
        Text.send(p, "§bLevel " + now + "! §7You have §f" + free(d) + "§7 stat points to spend.", "stats");
        Sounds.levelUp(p);
    }

    /** Once a second: counts caught fish and keeps the bonuses from stats on the player. */
    static void tick(ServerPlayer p) {
        PlayerData d = PlayerData.of(p);
        long fish = p.getStats().getValue(Stats.CUSTOM.get(Stats.FISH_CAUGHT)), caught = fish - d.stat("fish");
        if (caught != 0) d.count(p, "fish", caught);
        work(p, Job.FISHER, caught);
        int recovery = Stat.RECOVERY.of(p);
        if (recovery > 0 && p.isAlive()) p.heal(0.02f * recovery);
        apply(p);
    }

    private static void apply(ServerPlayer p) {
        for (Stat s : Stat.values()) {
            if (s.attribute == null) continue;
            var a = p.getAttribute(s.attribute);
            var id = ResourceLocation.fromNamespaceAndPath(SkyblockMod.ID, "stat_" + s.name().toLowerCase(Locale.ROOT));
            var had = a.getModifier(id);
            double amount = s.of(p) * s.each;
            // Permanent ones are saved, so extra health is still there after logging in.
            if (had == null ? amount != 0 : had.amount() != amount) a.addOrReplacePermanentModifier(new AttributeModifier(id, amount, s.how));
        }
    }

    static void spend(ServerPlayer p, Stat s, long n) {
        PlayerData d = PlayerData.of(p);
        n = Math.min(n, Math.min(free(d), MAX_POINTS - d.stat(s.key())));
        if (n <= 0) {
            Sounds.no(p);
            return;
        }
        d.count(p, s.key(), n);
        apply(p);
    }

    public static class StatsPage extends Gui.Page {
        @Override
        public String title() {
            return "§8Hunter Stats and Jobs";
        }

        @Override
        String tab() {
            return "stats";
        }

        @Override
        public void draw(Gui g) {
            ServerPlayer p = g.player;
            PlayerData d = PlayerData.of(p);
            int level = level(d);
            g.set(4, Text.icon(Items.NETHER_STAR, "§b§lLevel " + level + " §7(" + Dungeon.Rank.of(level) + "-Rank)",
                level < MAX_LEVEL ? "§7XP: §f" + (d.stat("xp") - xpFor(level)) + "/" + (xpFor(level + 1) - xpFor(level)) : "§6Highest level!",
                "§7Stat points to spend: §f" + free(d), "§8Work and dungeons give XP"));
            for (Stat s : Stat.values()) {
                int extra = s.extra(p);
                g.set(18 + 2 * s.ordinal(), Text.look(Text.icon(s.icon, s.title + " §f" + d.stat(s.key()) + "/" + MAX_POINTS, "§7Each point: " + s.about, extra > 0 ? "§b+" + extra + " from gear and blessings" : null, "",
                    "§eClick §7to add 1", "§eShift-click §7to add 10"), "stat_" + s.name().toLowerCase(Locale.ROOT)), c -> {
                    spend(p, s, c.shift() ? 10 : 1);
                    g.redraw();
                });
            }
            for (Job j : Job.values()) {
                g.set(36 + 2 * j.ordinal(), Text.look(Text.icon(j.icon, "§e" + j.title, "§7" + Text.money(j.pay * bonus(p)) + " for every " + j.step, "§7" + j.unit,
                    "§7Next pay: §f" + d.stat(j.key()) % j.step + "/" + j.step, "§8" + j.xp + " XP each"), j.key().replace(':', '_')));
            }
            g.set(48, Text.icon(Items.OAK_DOOR, "§cBack"), c -> g.show(new Menus.MainPage()));
            g.set(50, Text.icon(Items.TNT, "§cReset stats", "§7Get every point back", "§7Price: §a" + Text.money(RESPEC)), c -> {
                boolean any = free(d) < POINTS_PER_LEVEL * (level(d) - 1L);
                if (any && Economy.charge(p, RESPEC)) {
                    for (Stat s : Stat.values()) d.stats.remove(s.key());
                    apply(p);
                }
                g.redraw();
            });
            g.set(53, Menus.balance(p));
            g.fill(0, Gui.SIZE - 1);
        }
    }
}
