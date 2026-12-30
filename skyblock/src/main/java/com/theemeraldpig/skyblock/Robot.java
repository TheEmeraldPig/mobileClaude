package com.theemeraldpig.skyblock;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A placed robot: what it is, its level and what it carries. */
public class Robot {
    /** Saved by name, so don't rename them. */
    public enum Kind {
        FARMER(Items.DIAMOND_HOE, 0x5FA83A, "Farmer", "Harvests grown crops and replants them", "Place it in the middle of your farm", 8000, 80),
        MINER(Items.DIAMOND_PICKAXE, 0x7A7F87, "Miner", "Mines your cobblestone generator", "Place it next to where the cobblestone forms", 10000, 80),
        LUMBERJACK(Items.DIAMOND_AXE, 0x8A5A2B, "Lumberjack", "Fells trees and plants new saplings", "Place it among your trees", 12000, 200),
        HUNTER(Items.DIAMOND_SWORD, 0xB03030, "Hunter", "Kills spawner mobs and monsters", "Place it next to your spawners", 30000, 100);

        public final Item tool;
        public final int color;
        public final String title, about, where;
        private final double price;
        private final int ticks;

        Kind(Item tool, int color, String title, String about, String where, double price, int ticks) {
            this.tool = tool;
            this.color = color;
            this.title = title;
            this.about = about;
            this.where = where;
            this.price = price;
            this.ticks = ticks;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Kind byId(String id) {
            for (Kind k : values()) if (k.id().equals(id)) return k;
            return null;
        }
    }

    public static final int MAX_LEVEL = 10;
    public static final int AUTO_SELL_LEVEL = 3;

    public final Kind kind;
    public final UUID owner;
    public int level;
    public boolean autoSell;
    /** The island it belongs to. */
    public long island;
    public final NonNullList<ItemStack> storage = NonNullList.withSize(27, ItemStack.EMPTY);
    public long done;
    /** Which profile of the owner earns the money. */
    public int profile;

    // Not saved.
    int timer = 40, armTicks;
    String problem = "";
    ArmorStand body;

    public Robot(Kind kind, UUID owner, int level) {
        this.kind = kind;
        this.owner = owner;
        this.level = Math.clamp(level, 1, MAX_LEVEL);
    }

    public int slots() {
        return 7 + 2 * level;
    }

    public int range() {
        return 2 + level / 3;
    }

    /** Ticks between two jobs. */
    public int interval() {
        return (int) Math.max(10, kind.ticks * Math.pow(0.85, level - 1));
    }

    /** Crops or mobs per job. */
    public int batch() {
        return kind == Kind.HUNTER ? level : 1 + level / 3;
    }

    public double upgradeCost() {
        return Math.round(kind.price * 0.5 * Math.pow(1.6, level - 1) / 100) * 100;
    }

    public boolean full() {
        for (int i = 0; i < slots(); i++) if (storage.get(i).isEmpty()) return false;
        return true;
    }

    public int stored() {
        return storage.stream().mapToInt(ItemStack::getCount).sum();
    }

    /** Stores what fits; the stack keeps the rest. */
    public void store(ItemStack s) {
        for (int i = 0; i < slots() && !s.isEmpty(); i++) {
            ItemStack have = storage.get(i);
            if (have.isEmpty()) storage.set(i, s.split(s.getMaxStackSize()));
            else if (ItemStack.isSameItemSameComponents(have, s)) {
                int n = Math.min(s.getCount(), have.getMaxStackSize() - have.getCount());
                have.grow(n);
                s.shrink(n);
            }
        }
    }

    String label() {
        return "§b§l" + kind.title + " Robot §7Lv " + level + (problem.isEmpty() ? "" : " §c" + problem);
    }

    CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag t = new CompoundTag();
        t.putString("kind", kind.id());
        t.putUUID("owner", owner);
        t.putInt("profile", profile);
        t.putInt("level", level);
        t.putBoolean("autoSell", autoSell);
        t.putLong("island", island);
        t.putLong("done", done);
        ContainerHelper.saveAllItems(t, storage, registries);
        return t;
    }

    static Robot load(CompoundTag t, HolderLookup.Provider registries) {
        Robot r = new Robot(java.util.Objects.requireNonNull(Kind.byId(t.getString("kind")), "unknown kind of robot"), t.getUUID("owner"), t.getInt("level"));
        r.autoSell = t.getBoolean("autoSell");
        r.island = t.getLong("island");
        r.profile = t.getInt("profile");
        r.done = t.getLong("done");
        ContainerHelper.loadAllItems(t, r.storage, registries);
        return r;
    }

    List<ItemStack> takeAll() {
        List<ItemStack> all = storage.stream().filter(s -> !s.isEmpty()).toList();
        storage.clear();
        return all;
    }
}
