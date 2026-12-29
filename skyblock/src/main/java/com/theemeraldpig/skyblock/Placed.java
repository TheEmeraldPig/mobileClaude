package com.theemeraldpig.skyblock;

import net.minecraft.world.entity.Entity;

/** A block the mod looks after: a stack of spawners, or a crate. */
public class Placed {
    public final boolean crate;
    /** The mob a spawner makes, or the crate's id. */
    public final String type;
    public int count;

    // Not saved.
    int timer;
    Entity hologram;
    String hologramText = "";

    public Placed(boolean crate, String type, int count) {
        this.crate = crate;
        this.type = type;
        this.count = count;
    }

    String label() {
        if (!crate) return "§e§l" + count + "x §f" + Text.entityName(type) + " Spawner";
        Config.Crate c = Config.crate(type);
        return c == null ? "§cMissing crate: " + type : c.title() + "\n§7Right-click to open";
    }
}
