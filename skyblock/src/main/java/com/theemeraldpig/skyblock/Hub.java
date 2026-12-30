package com.theemeraldpig.skyblock;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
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
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The place where players meet, and the NPCs: villagers that run a command for whoever clicks them. They work anywhere. */
public final class Hub {
    static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, DungeonBlocks.id("hub"));
    private static final String NPC = "ssb_npc ";
    private static final int TOP = 64;

    /** A stall with its NPC. They stand in a circle, clockwise from the north. */
    record Stall(String name, String command, VillagerProfession job, VillagerType clothes, Block roof, Block prop) {}

    static final List<Stall> STALLS = List.of(
        new Stall("§a§lIsland Guide", "is", VillagerProfession.CARTOGRAPHER, VillagerType.PLAINS, Blocks.LIME_WOOL, Blocks.CARTOGRAPHY_TABLE),
        new Stall("§e§lShopkeeper", "shop", VillagerProfession.FARMER, VillagerType.SAVANNA, Blocks.YELLOW_WOOL, Blocks.BARREL),
        new Stall("§d§lCrate Dealer", "crates", VillagerProfession.LEATHERWORKER, VillagerType.JUNGLE, Blocks.MAGENTA_WOOL, Blocks.ENDER_CHEST),
        new Stall("§3§lBlacksmith", "forge", VillagerProfession.WEAPONSMITH, VillagerType.TAIGA, Blocks.CYAN_WOOL, Blocks.SMITHING_TABLE),
        new Stall("§5§lDungeon Master", "dungeon", VillagerProfession.CLERIC, VillagerType.SWAMP, Blocks.PURPLE_WOOL, Blocks.CRYING_OBSIDIAN),
        new Stall("§b§lQuest Giver", "quests", VillagerProfession.LIBRARIAN, VillagerType.SNOW, Blocks.LIGHT_BLUE_WOOL, Blocks.BOOKSHELF),
        new Stall("§6§lRank Master", "rank", VillagerProfession.ARMORER, VillagerType.DESERT, Blocks.ORANGE_WOOL, Blocks.GOLD_BLOCK),
        new Stall("§c§lDaily Rewards", "daily", VillagerProfession.FISHERMAN, VillagerType.PLAINS, Blocks.RED_WOOL, Blocks.HAY_BLOCK));

    private Hub() {}

    static void go(ServerPlayer p) {
        ServerLevel level = p.server.getLevel(DIMENSION);
        if (level == null) {
            Text.send(p, "§cThe hub is missing. Restart the world to load it.");
            return;
        }
        SkyData data = SkyData.get(p.server);
        if (!data.hubMade) {
            build(level);
            data.hubMade = true;
        }
        p.stopRiding();
        p.teleportTo(level, 0.5, TOP + 1, 0.5, 180, 0);
        p.setDeltaMovement(0, 0, 0);
        p.resetFallDistance();
    }

    /** Works on the client too. */
    static boolean inside(Entity e) {
        return e.level().dimension() == DIMENSION;
    }

    /** Only players in creative mode can change the hub or somebody else's island. */
    static boolean guarded(Player p) {
        return (inside(p) || Islands.visiting(p)) && !(p instanceof ServerPlayer s ? s.gameMode.isCreative() : p.isCreative());
    }

    /** Whether something can be used in the hub: food, armor and the mod's own items, but nothing that is thrown or placed. */
    static boolean harmless(ItemStack s) {
        return s.isEmpty() || s.has(DataComponents.FOOD) || s.getItem() instanceof ArmorItem
            || Text.special(s) && (Text.tag(s, "spawner") + Text.tag(s, "robot")).isEmpty();
    }

    static void tick(ServerPlayer p) {
        if (inside(p) && p.getY() < TOP - 35 && !p.isSpectator()) go(p);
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

    // ---- Building ----
    static void build(ServerLevel level) {
        RandomSource r = RandomSource.create(7);
        for (int x = -28; x <= 28; x++) for (int z = -28; z <= 28; z++) {
            double d = Math.sqrt(x * x + z * z), a = Math.atan2(z, x), edge = 24 + 1.5 * Math.sin(3 * a) + Math.sin(5 * a + 1);
            if (d > edge) continue;
            set(level, x, TOP, z, ground(x, z, d, r));
            int depth = 3 + (int) ((1 - d * d / edge / edge) * 14 + r.nextDouble() * 2.5);
            for (int y = 1; y < depth; y++) set(level, x, TOP - y, z, y < 3 ? Blocks.DIRT : r.nextInt(5) == 0 ? Blocks.ANDESITE : y > 11 ? Blocks.DEEPSLATE : Blocks.STONE);
            if (level.getBlockState(new BlockPos(x, TOP, z)).is(Blocks.GRASS_BLOCK) && r.nextInt(6) == 0) {
                set(level, x, TOP + 1, z, List.of(Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.AZURE_BLUET, Blocks.CORNFLOWER, Blocks.PINK_TULIP).get(r.nextInt(5)));
            }
        }
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            stall(level, STALLS.get(i), (int) Math.round(Math.sin(a) * 15), (int) Math.round(-Math.cos(a) * 15), i * 45);
            a += Math.PI / 8;
            int x = (int) Math.round(Math.sin(a) * 10), z = (int) Math.round(-Math.cos(a) * 10);
            set(level, x, TOP, z, Blocks.STONE_BRICKS);
            set(level, x, TOP + 1, z, Blocks.STONE_BRICK_WALL);
            for (int y = 2; y < 4; y++) set(level, x, TOP + y, z, Blocks.DARK_OAK_FENCE);
            set(level, x, TOP + 4, z, Blocks.LANTERN);
            tree(level, r, (int) Math.round(Math.sin(a) * 19), (int) Math.round(-Math.cos(a) * 19), i % 2 == 0);
        }
        CompoundTag sign = new CompoundTag();
        sign.putString("id", "minecraft:text_display");
        sign.putString("text", Component.Serializer.toJson(Text.of("§b§lSOLO SKYBLOCK\n§fWelcome to the hub!\n§eRight-click someone to talk to them"), level.registryAccess()));
        sign.putString("billboard", "center");
        Entity e = EntityType.loadEntityRecursive(sign, level, x -> x);
        e.moveTo(0.5, TOP + 5.2, -7.5);
        level.addFreshEntity(e);
    }

    private static Block ground(int x, int z, double d, RandomSource r) {
        if (d < 3.6) return x * x + z * z == 4 && x * z == 0 ? Blocks.SEA_LANTERN : d < 1 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.SMOOTH_QUARTZ;
        if (d < 4.7) return Blocks.DARK_PRISMARINE;
        boolean path = d < 8.4;
        for (int i = 0; i < 4 && !path; i++) path = d < 17 && Math.abs(x * Math.cos(i * Math.PI / 4) + z * Math.sin(i * Math.PI / 4)) < 1.5;
        if (path) return r.nextInt(4) == 0 ? Blocks.POLISHED_ANDESITE : r.nextInt(8) == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS;
        return d < 9.4 ? Blocks.DEEPSLATE_TILES : Blocks.GRASS_BLOCK;
    }

    private static void stall(ServerLevel level, Stall s, int cx, int cz, float yaw) {
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            boolean corner = Math.abs(x) == 2 && Math.abs(z) == 2;
            set(level, cx + x, TOP, cz + z, corner ? Blocks.STRIPPED_SPRUCE_WOOD : Blocks.SPRUCE_PLANKS);
            for (int y = 1; y < 4; y++) set(level, cx + x, TOP + y, cz + z, corner ? Blocks.SPRUCE_FENCE : Blocks.AIR);
            set(level, cx + x, TOP + 4, cz + z, (Math.abs(cx) > Math.abs(cz) + 2 ? z : x) % 2 == 0 ? s.roof : Blocks.WHITE_WOOL);
        }
        // The goods stand behind the NPC.
        int bx = Integer.signum(cx), bz = Integer.signum(cz);
        if (Math.abs(cx) < 5) for (int i = -1; i <= 1; i++) set(level, cx + i, TOP + 1, cz + bz * 2, s.prop);
        else if (Math.abs(cz) < 5) for (int i = -1; i <= 1; i++) set(level, cx + bx * 2, TOP + 1, cz + i, s.prop);
        else for (int i = 0; i < 2; i++) {
            set(level, cx + bx * 2, TOP + 1, cz + bz * i, s.prop);
            set(level, cx + bx * i, TOP + 1, cz + bz * 2, s.prop);
        }
        npc(level, new Vec3(cx + 0.5, TOP + 1, cz + 0.5), yaw, s.name, s.command, s.job, s.clothes);
    }

    private static void tree(ServerLevel level, RandomSource r, int cx, int cz, boolean cherry) {
        int h = 4 + r.nextInt(2);
        BlockState leaves = (cherry ? Blocks.CHERRY_LEAVES : Blocks.OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int x = -2; x <= 2; x++) for (int y = -1; y <= 2; y++) for (int z = -2; z <= 2; z++) {
            if (x * x + z * z + y * y * 1.5 <= 5.5 + r.nextInt(2)) level.setBlock(new BlockPos(cx + x, TOP + h + y, cz + z), leaves, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        set(level, cx, TOP, cz, Blocks.DIRT);
        for (int y = 1; y <= h; y++) set(level, cx, TOP + y, cz, cherry ? Blocks.CHERRY_LOG : Blocks.OAK_LOG);
    }

    private static void set(ServerLevel level, int x, int y, int z, Block b) {
        level.setBlock(new BlockPos(x, y, z), b.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
}
