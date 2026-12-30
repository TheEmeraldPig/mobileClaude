package com.theemeraldpig.skyblock;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The place where players meet, and the NPCs: villagers that run a command for whoever clicks them. They work anywhere. */
public final class Hub {
    static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, DungeonBlocks.id("hub"));
    private static final String NPC = "ssb_npc ";
    static final int TOP = 64;
    /** Raise this and move CENTER to build a new hub. The old ones stay where they are, because people may have changed them. */
    static final int VERSION = 3;
    static final BlockPos CENTER = new BlockPos(1024, TOP, 0);

    /** A stall with its NPC. They stand around the square, clockwise, with the waterfall in the north. */
    record Stall(String name, String command, VillagerProfession job, VillagerType clothes, Block roof, Block prop) {}

    static final List<Stall> STALLS = List.of(
        new Stall("§a§lIsland Guide", "guide", VillagerProfession.CARTOGRAPHER, VillagerType.PLAINS, Blocks.LIME_WOOL, Blocks.CARTOGRAPHY_TABLE),
        new Stall("§e§lShopkeeper", "shop", VillagerProfession.FARMER, VillagerType.SAVANNA, Blocks.YELLOW_WOOL, Blocks.BARREL),
        new Stall("§d§lCrate Dealer", "crates", VillagerProfession.LEATHERWORKER, VillagerType.JUNGLE, Blocks.MAGENTA_WOOL, Blocks.ENDER_CHEST),
        new Stall("§3§lBlacksmith", "forge", VillagerProfession.WEAPONSMITH, VillagerType.TAIGA, Blocks.CYAN_WOOL, Blocks.SMITHING_TABLE),
        new Stall("§5§lDungeon Master", "dungeon", VillagerProfession.CLERIC, VillagerType.SWAMP, Blocks.PURPLE_WOOL, Blocks.CRYING_OBSIDIAN),
        new Stall("§b§lQuest Giver", "quests", VillagerProfession.LIBRARIAN, VillagerType.SNOW, Blocks.LIGHT_BLUE_WOOL, Blocks.BOOKSHELF),
        new Stall("§6§lRank Master", "rank", VillagerProfession.ARMORER, VillagerType.DESERT, Blocks.ORANGE_WOOL, Blocks.GOLD_BLOCK),
        new Stall("§c§lDaily Rewards", "daily", VillagerProfession.FISHERMAN, VillagerType.PLAINS, Blocks.RED_WOOL, Blocks.HAY_BLOCK),
        new Stall("§a§lPlayer Shop", "playershop", VillagerProfession.FLETCHER, VillagerType.PLAINS, Blocks.GREEN_WOOL, Blocks.CHISELED_BOOKSHELF),
        new Stall("§d§lGem Shop", "gemshop", VillagerProfession.CLERIC, VillagerType.SNOW, Blocks.PINK_WOOL, Blocks.AMETHYST_BLOCK));

    private Hub() {}

    static void go(ServerPlayer p) {
        ServerLevel level = p.server.getLevel(DIMENSION);
        if (level == null) {
            Text.send(p, "§cThe hub is missing. Restart the world to load it.");
            return;
        }
        SkyData data = SkyData.get(p.server);
        if (data.hub < VERSION) {
            HubLand.build(level);
            data.hub = VERSION;
        }
        p.stopRiding();
        p.teleportTo(level, CENTER.getX() + 0.5, TOP + 1, CENTER.getZ() + 0.5, 180, -4);
        p.setDeltaMovement(0, 0, 0);
        p.resetFallDistance();
    }

    /** Works on the client too. */
    static boolean inside(Entity e) {
        return e.level().dimension() == DIMENSION;
    }

    /** Only players in creative mode can change the hub or somebody else's island. */
    static boolean guarded(Player p) {
        return (p instanceof ServerPlayer && Projection.has(p.getUUID()) || inside(p) || Islands.visiting(p)) && !(p instanceof ServerPlayer s ? s.gameMode.isCreative() : p.isCreative());
    }

    /** Whether something can be used in the hub: food, armor and the mod's own items, but nothing that is thrown or placed. */
    static boolean harmless(ItemStack s) {
        return s.isEmpty() || s.has(DataComponents.FOOD) || s.getItem() instanceof ArmorItem
            || Text.special(s) && (Text.tag(s, "spawner") + Text.tag(s, "robot")).isEmpty();
    }

    static void tick(ServerPlayer p) {
        if (inside(p) && p.getY() < TOP - 45 && !p.isSpectator()) go(p);
        // NPCs look at whoever comes close.
        if (p.tickCount % 4 != 0) return;
        for (Villager v : p.serverLevel().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(7), Hub::isNpc)) {
            if (p.serverLevel().getNearestPlayer(v, 8) != p) continue;
            float yaw = (float) (Mth.atan2(v.getX() - p.getX(), p.getZ() - v.getZ()) * Mth.RAD_TO_DEG);
            v.setYRot(yaw);
            v.setYBodyRot(yaw);
            v.setYHeadRot(yaw);
            v.setXRot((float) Mth.clamp((v.getEyeY() - p.getEyeY()) * 12, -40, 40));
        }
    }

    // ---- NPCs ----
    static boolean isNpc(Entity e) {
        return e instanceof Villager && !command(e).isEmpty();
    }

    static String command(Entity e) {
        for (String t : e.getTags()) if (t.startsWith(NPC)) return t.substring(NPC.length());
        return "";
    }

    static Villager npc(ServerLevel level, Vec3 at, float yaw, String name, String command, VillagerProfession job, VillagerType clothes) {
        Villager v = new Villager(EntityType.VILLAGER, level);
        v.moveTo(at.x, at.y, at.z, yaw, 0);
        v.setYHeadRot(yaw);
        v.setYBodyRot(yaw);
        v.setVillagerData(new VillagerData(clothes, job, 5));
        v.setNoAi(true);
        v.setInvulnerable(true);
        v.setSilent(true);
        v.setPersistenceRequired();
        v.setCustomName(Text.of(name));
        v.setCustomNameVisible(true);
        v.addTag(NPC + command);
        level.addFreshEntity(v);
        return v;
    }

    /** Runs with the rights of the player who clicked. */
    static void talk(ServerPlayer p, Entity npc) {
        String command = command(npc);
        SkyblockMod.later(() -> {
            if (!p.hasDisconnected()) p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack(), command);
        });
    }
}
