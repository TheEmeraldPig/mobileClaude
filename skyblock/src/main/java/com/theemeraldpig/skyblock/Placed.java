package com.theemeraldpig.skyblock;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.entity.Entity;

/** A block the mod looks after: a stack of spawners, or a crate. */
public class Placed {
    public final boolean crate;
    /** The mob a spawner makes, or the crate's id. */
    public final String type;
    public int count;
    /** Spawners only: installed addons, and how far away mobs may spawn. */
    public final Map<Addon, Integer> addons = new EnumMap<>(Addon.class);
    public int radius = 4;

    // Not saved.
    int timer;
    Entity hologram;
    String hologramText = "";

    /** The island it belongs to. */
    public long island;

    public Placed(boolean crate, String type, int count) {
        this.crate = crate;
        this.type = type;
        this.count = count;
    }

    int addon(Addon a) {
        return addons.getOrDefault(a, 0);
    }

    /** Ticks between spawns. */
    int interval(SkyData data) {
        return (int) Math.max(20, Config.general.spawnerIntervalTicks * (1 - 0.06 * data.upgrade(island, Upgrade.SPAWNER_SPEED)) * Math.pow(0.88, addon(Addon.SPEED)));
    }

    /** Fewest mobs per spawn; the most is twice as many. */
    int amount() {
        return (int) Math.round(count * (1 + 0.3 * addon(Addon.AMOUNT)));
    }

    String label() {
        int installed = addons.values().stream().mapToInt(n -> n).sum();
        if (!crate) return "§e§l" + count + "x §f" + Text.entityName(type) + " Spawner" + (installed > 0 ? "\n§3" + installed + (installed > 1 ? " addons" : " addon") : "");
        Config.Crate c = Config.crate(type);
        return c == null ? "§cMissing crate: " + type : c.title() + "\n§7Right-click to open";
    }
}
