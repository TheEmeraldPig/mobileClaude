package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Robots, addons, enchantments and the attack recharge. */
public class GadgetTests implements FabricGameTest {
    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        Vec3 at = h.absoluteVec(new Vec3(1.5, 2, 1.5));
        p.moveTo(at.x, at.y, at.z);
        return p;
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.STONE);
    }

    private static Robot robot(GameTestHelper h, ServerPlayer p, Robot.Kind kind, int level, BlockPos on) {
        BlockPos abs = h.absolutePos(on);
        p.setItemInHand(InteractionHand.MAIN_HAND, Special.robot(kind, level));
        Robots.place(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
        Robot r = SkyData.get(p.server).robots.get(GlobalPos.of(p.level().dimension(), abs.above()));
        h.assertTrue(r != null && r.level == level && p.getMainHandItem().isEmpty(), "robot not placed");
        return r;
    }

    private static void remove(GameTestHelper h, ServerPlayer p, BlockPos on) {
        Robots.pickUp(p, GlobalPos.of(p.level().dimension(), h.absolutePos(on.above())));
    }

    private static int stored(Robot r, Item item) {
        return r.storage.stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static ItemStack enchanted(GameTestHelper h, Item item, String... enchants) {
        ItemStack s = new ItemStack(item);
        var reg = h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        for (String e : enchants) {
            String[] w = e.split(":");
            s.enchant(reg.getHolder(ResourceLocation.fromNamespaceAndPath(SkyblockMod.ID, w[0])).orElseThrow(), Integer.parseInt(w[1]));
        }
        return s;
    }

    private static List<Mob> mobs(GameTestHelper h, EntityType<?> type) {
        return new ArrayList<>(h.getLevel().getEntitiesOfClass(Mob.class, new AABB(h.absolutePos(new BlockPos(4, 3, 4))).inflate(9), m -> m.getType() == type && m.isAlive()));
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 300)
    public void farmerHarvestsAndReplants(GameTestHelper h) {
        ServerPlayer p = player(h);
        floor(h);
        for (int x = 3; x <= 5; x++) for (int z = 3; z <= 5; z++) if (x != 4 || z != 4) {
            h.setBlock(x, 1, z, Blocks.FARMLAND);
            h.setBlock(x, 2, z, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        }
        h.setBlock(6, 1, 4, Blocks.SUGAR_CANE);
        BlockPos at = new BlockPos(4, 1, 4);
        Robot r = robot(h, p, Robot.Kind.FARMER, 5, at);
        h.runAfterDelay(200, () -> {
            h.assertTrue(stored(r, Items.WHEAT) == 8, "wheat: " + stored(r, Items.WHEAT));
            for (int x = 3; x <= 5; x++) for (int z = 3; z <= 5; z++) if (x != 4 || z != 4) h.assertBlockPresent(Blocks.WHEAT, x, 2, z);
            h.assertTrue(r.body != null && r.body.isAlive(), "robot can't be seen");
            Robots.collect(p, r);
            h.assertTrue(p.getInventory().countItem(Items.WHEAT) == 8 && r.stored() == 0, "collecting failed");
            remove(h, p, at);
            h.assertTrue(Text.tag(p.getInventory().items.stream().filter(s -> s.is(Items.ARMOR_STAND)).findFirst().orElseThrow(), "level").equals("5"), "level lost when picked up");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 300)
    public void minerWorksOnlyOnGenerators(GameTestHelper h) {
        ServerPlayer p = player(h);
        floor(h);
        // The usual generator: the water falls into a hole just before the cobblestone.
        for (int x = 0; x <= 5; x++) for (int z = 2; z <= 4; z++) h.setBlock(x, 2, z, Blocks.STONE);
        h.setBlock(2, 0, 3, Blocks.STONE);
        h.setBlock(2, 1, 3, Blocks.AIR);
        h.setBlock(2, 2, 3, Blocks.AIR);
        h.setBlock(3, 2, 3, Blocks.COBBLESTONE);
        h.setBlock(4, 2, 3, Blocks.LAVA);
        h.setBlock(1, 2, 3, Blocks.WATER);
        h.setBlock(3, 2, 6, Blocks.COBBLESTONE);
        BlockPos at = new BlockPos(3, 1, 5);
        Robot r = robot(h, p, Robot.Kind.MINER, 10, at);
        h.setBlock(3, 2, 7, Blocks.CHEST);
        h.runAfterDelay(200, () -> {
            h.assertTrue(r.done >= 3, "mined only " + r.done);
            h.assertTrue(stored(r, Items.COBBLESTONE) == r.done, "cobblestone: " + stored(r, Items.COBBLESTONE) + " of " + r.done);
            h.assertBlockPresent(Blocks.COBBLESTONE, 3, 2, 6);
            remove(h, p, at);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 200)
    public void lumberjackFellsTreesNotHouses(GameTestHelper h) {
        ServerPlayer p = player(h);
        floor(h);
        h.setBlock(2, 1, 2, Blocks.DIRT);
        for (int y = 2; y <= 5; y++) h.setBlock(2, y, 2, Blocks.OAK_LOG);
        for (int x = 1; x <= 3; x++) for (int z = 1; z <= 3; z++) h.setBlock(x, 6, z, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
        for (int y = 2; y <= 4; y++) h.setBlock(6, y, 6, Blocks.SPRUCE_LOG);
        BlockPos at = new BlockPos(4, 1, 4);
        Robot r = robot(h, p, Robot.Kind.LUMBERJACK, 5, at);
        h.setBlock(5, 2, 4, Blocks.CHEST);
        h.runAfterDelay(160, () -> {
            h.assertBlockPresent(Blocks.OAK_SAPLING, 2, 2, 2);
            h.assertBlockPresent(Blocks.SPRUCE_LOG, 6, 3, 6);
            // The chest next to the robot is filled by itself.
            int logs = ((ChestBlockEntity) h.getBlockEntity(new BlockPos(5, 2, 4))).countItem(Items.OAK_LOG);
            h.assertTrue(logs == 4 && r.stored() == 0, "logs in the chest: " + logs);
            remove(h, p, at);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 200)
    public void hunterThinsStacksAndSells(GameTestHelper h) {
        ServerPlayer p = player(h);
        floor(h);
        Mob golem = EntityType.IRON_GOLEM.create(h.getLevel());
        Vec3 v = h.absoluteVec(new Vec3(3.5, 2, 3.5));
        golem.moveTo(v.x, v.y, v.z);
        golem.addTag(MobStacks.SPAWNER_TAG);
        MobStacks.setCount(golem, 50);
        h.getLevel().addFreshEntity(golem);
        BlockPos at = new BlockPos(5, 1, 5);
        Robot r = robot(h, p, Robot.Kind.HUNTER, 3, at);
        h.runAfterDelay(60, () -> {
            h.assertTrue(r.done > 0 && MobStacks.count(golem) == 50 - 3 * r.done, "golems left: " + MobStacks.count(golem) + " after " + r.done);
            int iron = stored(r, Items.IRON_INGOT);
            h.assertTrue(iron >= 9 * r.done && iron <= 15 * r.done, "iron: " + iron);
            golem.discard();
            double before = PlayerData.of(p).balance;
            r.autoSell = true;
            r.timer = 1;
            h.runAfterDelay(3, () -> {
                h.assertTrue(r.stored() == 0 || stored(r, Items.IRON_INGOT) == 0, "iron not sold");
                h.assertTrue(PlayerData.of(p).balance > before, "not paid");
                remove(h, p, at);
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void robotsAndAddonsAreSaved(GameTestHelper h) {
        var reg = h.getLevel().registryAccess();
        SkyData a = new SkyData();
        Robot r = new Robot(Robot.Kind.MINER, java.util.UUID.randomUUID(), 7);
        r.autoSell = true;
        r.store(new ItemStack(Items.DIAMOND, 100));
        GlobalPos at = GlobalPos.of(h.getLevel().dimension(), new BlockPos(3, 70, -8));
        a.robots.put(at, r);
        Placed s = new Placed(false, "minecraft:cow", 9);
        s.addons.put(Addon.DROPS, 3);
        s.radius = 8;
        a.placed.put(at, s);
        SkyData b = SkyData.load(a.save(new CompoundTag(), reg), reg);
        Robot q = b.robots.get(at);
        h.assertTrue(q != null && q.kind == r.kind && q.level == 7 && q.autoSell && q.owner.equals(r.owner) && stored(q, Items.DIAMOND) == 100, "robot changed");
        Placed t = b.placed.get(at);
        h.assertTrue(t.addon(Addon.DROPS) == 3 && t.radius == 8, "addons changed");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 200)
    public void addonsChangeSpawners(GameTestHelper h) {
        ServerPlayer p = player(h);
        floor(h);
        ServerLevel level = h.getLevel();
        BlockPos on = h.absolutePos(new BlockPos(4, 1, 4)), at = on.above();
        p.setItemInHand(InteractionHand.MAIN_HAND, Special.spawner("minecraft:zombie", 1));
        PlacedBlocks.place(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on), Direction.UP, on, false));
        Placed s = PlacedBlocks.at(level, at);
        s.timer = 1000;
        int interval = s.interval(SkyData.get(p.server));
        for (Addon a : Addon.values()) {
            ItemStack many = Special.addon(a).copyWithCount(a.max + 1);
            for (int i = 0; i <= a.max; i++) PlacedBlocks.install(p, s, many);
            h.assertTrue(s.addon(a) == a.max && many.getCount() == 1, a + " limit");
        }
        h.assertTrue(s.interval(SkyData.get(p.server)) < 0.6 * interval, "speed did nothing");
        s.count = 10;
        h.assertTrue(s.amount() == 25, "amount: " + s.amount());
        s.radius = 1;
        MobStacks.spawn(level, at, s, 100);
        Mob z = mobs(h, EntityType.ZOMBIE).get(0);
        h.assertTrue(MobStacks.count(z) == 100, "count");
        h.assertTrue(Math.abs(z.getX() - at.getX() - 0.5) <= 1 && Math.abs(z.getZ() - at.getZ() - 0.5) <= 1, "spawned too far away");
        Vec3 start = z.position();
        h.runAfterDelay(80, () -> {
            h.assertTrue(z.getTarget() == null && start.distanceTo(z.position()) < 1.5, "a still zombie moved");
            // Lucky Charm IV doubles the loot: about 200 rotten flesh for 100 zombies.
            z.hurt(level.damageSources().fall(), 10000);
            h.runAfterDelay(2, () -> {
                int flesh = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(6), i -> i.getItem().is(Items.ROTTEN_FLESH)).stream().mapToInt(i -> i.getItem().getCount()).sum();
                h.assertTrue(flesh > 150 && flesh < 250, "rotten flesh: " + flesh);
                p.getInventory().clearContent();
                PlacedBlocks.take(p, level, at, Integer.MAX_VALUE);
                h.assertTrue(p.getInventory().items.stream().filter(i -> !Text.tag(i, "addon").isEmpty()).mapToInt(ItemStack::getCount).sum() == 21, "addons not returned");
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 100)
    public void killingFromAStackRechargesTheAttack(GameTestHelper h) {
        ServerPlayer p = player(h);
        floor(h);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_AXE));
        Mob cow = EntityType.COW.create(h.getLevel());
        Vec3 v = h.absoluteVec(new Vec3(3.5, 2, 3.5));
        cow.moveTo(v.x, v.y, v.z);
        MobStacks.setCount(cow, 3);
        // The test player's weapon has no attack damage, so leave almost no health.
        cow.setHealth(0.1f);
        h.getLevel().addFreshEntity(cow);
        // Changing weapons empties the charge too, so wait for that first.
        h.runAfterDelay(3, () -> {
            p.attack(cow);
            p.swing(InteractionHand.MAIN_HAND);
            h.assertTrue(p.getAttackStrengthScale(0) < 0.5, "attack should start uncharged");
            h.runAfterDelay(3, () -> {
                h.assertTrue(p.getAttackStrengthScale(0) == 1, "attack not recharged");
                h.assertTrue(cow.isRemoved(), "the body is in the way");
                List<Mob> left = mobs(h, EntityType.COW);
                h.assertTrue(left.size() == 1 && MobStacks.count(left.get(0)) == 2, "stack wrong");
                // An ordinary hit still has its cooldown.
                p.attack(left.get(0));
                h.runAfterDelay(3, () -> {
                    h.assertTrue(p.getAttackStrengthScale(0) < 0.8, "cooldown gone for ordinary hits");
                    mobs(h, EntityType.COW).forEach(Mob::discard);
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 100)
    public void miningEnchantments(GameTestHelper h) {
        ServerPlayer p = player(h);
        floor(h);
        for (String id : Enchants.IDS) h.assertFalse(Enchants.book(h.getLevel().registryAccess(), id, 1).is(Items.BOOK), "missing enchantment " + id);
        for (int x = 2; x <= 5; x++) h.setBlock(x, 3, 3, Blocks.IRON_ORE);
        h.setBlock(6, 3, 5, Blocks.IRON_ORE);
        p.setItemInHand(InteractionHand.MAIN_HAND, enchanted(h, Items.DIAMOND_PICKAXE, "telekinesis:1", "auto_smelt:1", "vein_miner:1"));
        p.gameMode.destroyBlock(h.absolutePos(new BlockPos(3, 3, 3)));
        h.runAfterDelay(5, () -> {
            h.assertTrue(p.getInventory().countItem(Items.IRON_INGOT) == 4, "iron: " + p.getInventory().countItem(Items.IRON_INGOT));
            h.assertBlockPresent(Blocks.IRON_ORE, 6, 3, 5);
            for (int y = 2; y <= 5; y++) h.setBlock(2, y, 5, Blocks.BIRCH_LOG);
            for (int x = 1; x <= 3; x++) for (int z = 4; z <= 6; z++) h.setBlock(x, 6, z, Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
            p.setItemInHand(InteractionHand.MAIN_HAND, enchanted(h, Items.DIAMOND_AXE, "timber:1", "telekinesis:1"));
            p.gameMode.destroyBlock(h.absolutePos(new BlockPos(2, 2, 5)));
            for (int x = 4; x <= 6; x++) {
                h.setBlock(x, 1, 6, Blocks.FARMLAND);
                h.setBlock(x, 2, 6, Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, 7));
            }
            h.runAfterDelay(5, () -> {
                h.assertTrue(p.getInventory().countItem(Items.BIRCH_LOG) == 4, "logs: " + p.getInventory().countItem(Items.BIRCH_LOG));
                p.setItemInHand(InteractionHand.MAIN_HAND, enchanted(h, Items.DIAMOND_HOE, "harvester:2", "telekinesis:1"));
                p.gameMode.destroyBlock(h.absolutePos(new BlockPos(5, 2, 6)));
                h.runAfterDelay(5, () -> {
                    for (int x = 4; x <= 6; x++) h.assertBlockProperty(new BlockPos(x, 2, 6), CropBlock.AGE, 0);
                    h.assertTrue(p.getInventory().countItem(Items.CARROT) >= 6, "carrots: " + p.getInventory().countItem(Items.CARROT));
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void scrollsKitsAndMysteryBooks(GameTestHelper h) {
        ServerPlayer p = player(h);
        var reg = h.getLevel().registryAccess();
        var sharp = reg.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SHARPNESS);
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(sharp, 5);
        sword.setDamageValue(500);
        p.setItemInHand(InteractionHand.OFF_HAND, sword);
        ItemStack scrolls = Special.byId("scroll", reg).copyWithCount(5);
        for (int i = 0; i < 5; i++) Enchants.useItem(p, scrolls);
        h.assertTrue(sword.getEnchantments().getLevel(sharp) == 8 && scrolls.getCount() == 2, "should stop at 3 over the limit");
        ItemStack kit = Special.byId("repair_kit", reg);
        Enchants.useItem(p, kit);
        h.assertTrue(!sword.isDamaged() && kit.isEmpty(), "not repaired");
        ItemStack books = Special.byId("mystery_book", reg).copyWithCount(20);
        for (int i = 0; i < 20; i++) Enchants.useItem(p, books);
        h.assertTrue(p.getInventory().countItem(Items.ENCHANTED_BOOK) == 20, "books: " + p.getInventory().countItem(Items.ENCHANTED_BOOK));
        h.succeed();
    }
}
