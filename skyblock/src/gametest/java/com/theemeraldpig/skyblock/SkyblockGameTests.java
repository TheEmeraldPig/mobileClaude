package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class SkyblockGameTests implements FabricGameTest {
    /** Sell upgrade (1.5x) times the best booster (2x). */
    static final double MAX_MULTIPLIER = 3;

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        Vec3 at = h.absoluteVec(new Vec3(1.5, 2, 1.5));
        p.moveTo(at.x, at.y, at.z);
        PlayerData d = PlayerData.of(p);
        d.balance = 0;
        return p;
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.STONE);
    }

    private static int count(ServerPlayer p, Item item) {
        return p.getInventory().countItem(item);
    }

    private static List<Mob> mobs(GameTestHelper h, EntityType<? extends Mob> type) {
        AABB box = new AABB(h.absolutePos(new BlockPos(4, 3, 4))).inflate(7);
        return new ArrayList<>(h.getLevel().getEntitiesOfClass(Mob.class, box, m -> m.getType() == type && m.isAlive()));
    }

    /** The helper's own spawn marks mobs as persistent, and those never merge. */
    private static Mob wild(GameTestHelper h, EntityType<? extends Mob> type, int x, int y, int z) {
        Mob m = type.create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(x + 0.5, y, z + 0.5));
        m.moveTo(at.x, at.y, at.z);
        m.setNoAi(true);
        h.getLevel().addFreshEntity(m);
        return m;
    }

    private static void place(ServerPlayer p, GameTestHelper h, BlockPos on) {
        BlockPos abs = h.absolutePos(on);
        PlacedBlocks.place(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void configIsClean(GameTestHelper h) {
        List<String> problems = Config.load();
        h.assertTrue(problems.isEmpty(), "config problems: " + problems);
        for (Config.Crate c : Config.crates) {
            for (Config.Reward r : c.rewards) {
                Crates.name(r);
            }
        }
        for (Config.Challenge c : Config.challenges) {
            h.assertTrue(Text.item(c.icon) != Items.AIR, "bad icon " + c.icon);
            h.assertTrue(c.key == null || Config.crate(c.key) != null, "bad key " + c.key);
        }
        for (Config.Crate c : Config.crates) h.assertTrue(Text.item(c.icon) != Items.AIR, "bad icon " + c.icon);
        h.succeed();
    }

    /** Nothing may be bought, crafted or smelted for less than it can sell for. */
    @GameTest(template = EMPTY_STRUCTURE)
    public void noInfiniteMoney(GameTestHelper h) {
        Map<Item, Double> cost = new HashMap<>();
        for (Config.Category c : Config.shop) {
            for (Config.ShopItem i : c.items) if (i.item != null && i.buy > 0) cost.merge(Text.item(i.item), i.buy, Math::min);
        }
        boolean changed = true;
        for (int round = 0; changed && round < 50; round++) {
            changed = false;
            for (RecipeHolder<?> r : h.getLevel().getRecipeManager().getRecipes()) {
                if (r.value().isSpecial()) continue;
                ItemStack out = r.value().getResultItem(h.getLevel().registryAccess());
                double sum = 0;
                for (Ingredient in : r.value().getIngredients()) {
                    if (in.isEmpty()) continue;
                    double best = Double.MAX_VALUE;
                    for (ItemStack s : in.getItems()) best = Math.min(best, cost.getOrDefault(s.getItem(), Double.MAX_VALUE));
                    sum += best;
                }
                if (out.isEmpty() || sum <= 0 || sum >= Double.MAX_VALUE) continue;
                double each = sum / out.getCount();
                if (each < cost.getOrDefault(out.getItem(), Double.MAX_VALUE) - 1e-9) {
                    cost.put(out.getItem(), each);
                    changed = true;
                }
            }
        }
        List<String> loops = new ArrayList<>();
        cost.forEach((item, c) -> {
            double sell = Config.sellPrice(item) * MAX_MULTIPLIER;
            if (sell > c) loops.add(Text.id(item) + " costs " + c + " but sells for " + sell);
        });
        // A bought key must not be worth more than its price on average.
        for (Config.Crate c : Config.crates) {
            double value = 0;
            for (Config.Reward r : c.rewards) {
                double v = switch (r.type) {
                    case "money" -> r.money;
                    case "item" -> r.count * Config.sellPrice(Text.item(r.id)) * MAX_MULTIPLIER;
                    default -> 0;
                };
                value += v * r.weight / c.totalWeight();
            }
            if (value > c.keyPrice) loops.add(c.id + " key costs " + c.keyPrice + " but pays " + value);
        }
        h.assertTrue(loops.isEmpty(), "money loops: " + loops);
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void shopBuysAndSells(GameTestHelper h) {
        ServerPlayer p = player(h);
        PlayerData d = PlayerData.of(p);
        Config.ShopItem cobble = Config.shopItem(Items.COBBLESTONE);
        Economy.buy(p, cobble, 64);
        h.assertTrue(count(p, Items.COBBLESTONE) == 0, "bought without money");
        d.balance = 1000;
        double price = 64 * Market.buy(SkyData.get(p.server), cobble);
        Economy.buy(p, cobble, 64);
        h.assertTrue(count(p, Items.COBBLESTONE) == 64, "should have 64 cobblestone");
        h.assertTrue(Math.abs(d.balance - (1000 - price)) < 0.01, "wrong price: " + d.balance);

        ItemStack named = Text.dress(new ItemStack(Items.DIAMOND), "Keepsake");
        p.getInventory().add(named);
        double before = d.balance, mult = Economy.multiplier(p), each = Market.sell(SkyData.get(p.server), cobble);
        Economy.sellInventory(p, null, Integer.MAX_VALUE);
        h.assertTrue(count(p, Items.COBBLESTONE) == 0, "cobblestone not sold");
        h.assertTrue(count(p, Items.DIAMOND) == 1, "named item was sold");
        double paid = d.balance - before;
        // The price falls by 1% over the stack.
        h.assertTrue(paid < 64 * each * mult && paid > 64 * each * mult * 0.985, "wrong sale: " + d.balance);
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void menuButtonsWorkAndItemsStayPut(GameTestHelper h) {
        ServerPlayer p = player(h);
        PlayerData.of(p).balance = 1000;
        Config.Category blocks = Config.shop.get(0);
        Gui.open(p, new Menus.CategoryPage(blocks));
        Gui g = (Gui) p.containerMenu;
        for (ClickType t : new ClickType[] {ClickType.SWAP, ClickType.THROW, ClickType.CLONE, ClickType.PICKUP_ALL}) g.clicked(0, 0, t, p);
        g.clicked(0, 0, ClickType.PICKUP, p);
        g.clicked(48, 0, ClickType.PICKUP, p);
        h.runAfterDelay(3, () -> {
            h.assertTrue(g.getCarried().isEmpty(), "took an icon out of the menu");
            h.assertTrue(p.getInventory().items.stream().mapToInt(ItemStack::getCount).sum() == 1, "should have bought exactly one block");
            h.assertTrue(g.page() instanceof Menus.ShopPage, "back button did not work");
            // Draw every page once.
            for (Config.Category c : Config.shop) g.show(new Menus.CategoryPage(c));
            for (Config.Crate c : Config.crates) g.show(new Menus.CratePage(c));
            g.show(new Menus.MainPage());
            g.show(new Menus.CratesPage());
            g.show(new Menus.UpgradesPage());
            g.show(new Quests.QuestsPage());
            p.closeContainer();
            h.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 200)
    public void spawnersMerge(GameTestHelper h) {
        floor(h);
        ServerPlayer p = player(h);
        ServerLevel level = h.getLevel();
        p.setItemInHand(InteractionHand.MAIN_HAND, Special.spawner("minecraft:pig", 10));
        place(p, h, new BlockPos(4, 1, 4));
        place(p, h, new BlockPos(6, 1, 4));
        BlockPos at = h.absolutePos(new BlockPos(4, 2, 4));
        Placed s = PlacedBlocks.at(level, at);
        h.assertTrue(s != null && s.count == 2, "two spawners should have merged");
        h.assertBlockPresent(Blocks.SPAWNER, 4, 2, 4);
        h.assertBlockPresent(Blocks.AIR, 6, 2, 4);
        p.setShiftKeyDown(true);
        place(p, h, new BlockPos(6, 1, 4));
        p.setShiftKeyDown(false);
        h.assertTrue(s.count == 10 && p.getMainHandItem().isEmpty(), "sneaking should add the whole hand");

        // A different mob gets its own block.
        p.setItemInHand(InteractionHand.MAIN_HAND, Special.spawner("minecraft:cow", 1));
        place(p, h, new BlockPos(6, 1, 4));
        h.assertTrue(PlacedBlocks.at(level, h.absolutePos(new BlockPos(6, 2, 4))) != null, "cow spawner missing");
        PlacedBlocks.take(p, level, h.absolutePos(new BlockPos(6, 2, 4)), 1);
        p.getInventory().clearContent();

        PlacedBlocks.take(p, level, at, 4);
        h.assertTrue(s.count == 6 && count(p, Items.SPAWNER) == 4, "should have taken 4");
        s.timer = 5;
        h.runAfterDelay(20, () -> {
            h.assertTrue(s.hologram != null && s.hologram.isAlive(), "no hologram");
            int pigs = mobs(h, EntityType.PIG).stream().mapToInt(MobStacks::count).sum();
            h.assertTrue(pigs >= 6 && pigs <= 12, "expected 6-12 pigs, got " + pigs);
            h.assertTrue(mobs(h, EntityType.PIG).size() == 1, "pigs should be one stack");
            // Blowing it up drops the rest as items.
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            h.runAfterDelay(3, () -> {
                int dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(4), i -> i.getItem().is(Items.SPAWNER))
                    .stream().mapToInt(i -> i.getItem().getCount()).sum();
                h.assertTrue(dropped == 6 || count(p, Items.SPAWNER) == 10, "destroyed spawner dropped " + dropped);
                h.assertTrue(PlacedBlocks.at(level, at) == null, "stack still remembered");
                mobs(h, EntityType.PIG).forEach(Mob::discard);
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 200)
    public void mobsMergeAndDieOneByOne(GameTestHelper h) {
        floor(h);
        ServerPlayer p = player(h);
        for (int i = 0; i < 5; i++) wild(h, EntityType.COW, 3 + i % 3, 2, 3);
        Mob named = wild(h, EntityType.COW, 4, 2, 5);
        named.setCustomName(Text.of("Bessie"));
        h.runAfterDelay(45, () -> {
            List<Mob> cows = mobs(h, EntityType.COW);
            h.assertTrue(cows.size() == 2, "expected a stack and Bessie, got " + cows.size());
            Mob stack = cows.stream().filter(m -> m != named).findFirst().orElseThrow();
            h.assertTrue(MobStacks.count(stack) == 5, "stack is " + MobStacks.count(stack));
            long kills = PlayerData.of(p).stat("kills");
            stack.hurt(h.getLevel().damageSources().playerAttack(p), 1000);
            List<Mob> after = mobs(h, EntityType.COW);
            Mob rest = after.stream().filter(m -> m != named).findFirst().orElseThrow();
            h.assertTrue(MobStacks.count(rest) == 4, "should be 4 left, not " + MobStacks.count(rest));
            h.assertTrue(rest.getHealth() == rest.getMaxHealth(), "next cow should be healthy");
            h.assertTrue(PlayerData.of(p).stat("kills") == kills + 1, "kill not counted");
            // Feeding takes one off the stack so it can breed.
            MobStacks.splitForUse(p, new ItemStack(Items.WHEAT), rest);
            h.assertTrue(MobStacks.count(rest) == 1 && !rest.hasCustomName(), "fed cow should stand alone");
            int total = mobs(h, EntityType.COW).stream().filter(m -> m != named).mapToInt(MobStacks::count).sum();
            h.assertTrue(total == 4, "splitting changed the number of cows: " + total);
            mobs(h, EntityType.COW).forEach(Mob::discard);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 200)
    public void grinderDropsLootForWholeStack(GameTestHelper h) {
        floor(h);
        Mob golem = h.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 4, 2, 4);
        MobStacks.setCount(golem, 20);
        golem.hurt(h.getLevel().damageSources().drown(), 10000);
        h.runAfterDelay(2, () -> {
            h.assertTrue(mobs(h, EntityType.IRON_GOLEM).isEmpty(), "stack survived");
            int iron = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(new BlockPos(4, 2, 4))).inflate(5), i -> i.getItem().is(Items.IRON_INGOT))
                .stream().mapToInt(i -> i.getItem().getCount()).sum();
            h.assertTrue(iron >= 60 && iron <= 100, "20 golems should drop 60-100 iron, got " + iron);
            h.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 400)
    public void cratesOpenAndPayOut(GameTestHelper h) {
        ServerPlayer p = player(h);
        PlayerData d = PlayerData.of(p);
        Config.Crate crate = Config.crate("legendary");
        long opened = d.stat("crates");
        Crates.open(p, crate);
        h.assertTrue(d.pendingCrate.isEmpty(), "opened without a crate");
        Economy.give(p, Special.crate(crate), 3);
        Crates.open(p, crate);
        h.assertTrue(Crates.owned(p, crate) == 2, "should use one crate");
        h.assertFalse(d.pendingCrate.isEmpty(), "reward should be remembered");
        h.runAfterDelay(250, () -> {
            h.assertTrue(d.pendingCrate.isEmpty() && d.stat("crates") == opened + 1, "animation never finished");
            // Closing early still pays.
            Crates.open(p, crate);
            p.closeContainer();
            h.assertTrue(d.pendingCrate.isEmpty() && d.stat("crates") == opened + 2, "closing early lost the reward");
            Crates.openAll(p, crate);
            h.assertTrue(Crates.owned(p, crate) == 0, "crates left over");
            // Every reward can be made.
            for (Config.Crate c : Config.crates) for (Config.Reward r : c.rewards) {
                h.assertFalse(Crates.icon(p, c, r).isEmpty(), "empty reward");
                Crates.grant(p, r);
            }
            h.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void crateOddsMatchWeights(GameTestHelper h) {
        Config.Crate c = Config.crate("common");
        int n = 200_000;
        int[] hits = new int[c.rewards.size()];
        RandomSource r = RandomSource.create(1);
        for (int i = 0; i < n; i++) hits[Crates.roll(c, r)]++;
        for (int i = 0; i < hits.length; i++) {
            double want = c.rewards.get(i).weight / c.totalWeight(), got = (double) hits[i] / n;
            h.assertTrue(Math.abs(want - got) < 0.005, "reward " + i + ": " + got + " instead of " + want);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 200)
    public void generatorMakesOres(GameTestHelper h) {
        SkyData data = SkyData.get(h.getLevel().getServer());
        data.main().upgrades.put(Upgrade.GENERATOR.name(), 0);
        OreGenerator.level = (l, b) -> 0;
        for (int i = 0; i < 500; i++) h.assertTrue(OreGenerator.replace(h.getLevel(), BlockPos.ZERO, Blocks.COBBLESTONE.defaultBlockState()).is(Blocks.COBBLESTONE), "ore at level 0");
        OreGenerator.level = (l, b) -> 8;
        int ores = 0;
        for (int i = 0; i < 5000; i++) if (!OreGenerator.replace(h.getLevel(), BlockPos.ZERO, Blocks.COBBLESTONE.defaultBlockState()).is(Blocks.COBBLESTONE)) ores++;
        OreGenerator.level = (l, b) -> 0;
        h.assertTrue(ores > 2300 && ores < 2850, "expected about 51% ores, got " + ores + " of 5000");
        // The real thing: flowing lava next to water still makes cobblestone.
        floor(h);
        h.setBlock(3, 2, 3, Blocks.LAVA.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 2));
        h.setBlock(4, 2, 3, Blocks.WATER);
        h.succeedWhen(() -> h.assertBlockPresent(Blocks.COBBLESTONE, 3, 2, 3));
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void saveKeepsEverything(GameTestHelper h) {
        SkyData a = new SkyData();
        PlayerData d = new PlayerData();
        d.balance = 1234.56;
        d.streak = 4;
        d.pendingCrate = "rare:3";
        d.stats.put("kills", 77L);
        d.claimed.add("log1");
        java.util.UUID id = java.util.UUID.randomUUID();
        a.players.put(id, d);
        a.main().upgrades.put("REAPER", 3);
        a.placed.put(net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), new BlockPos(-5, 70, 9)), new Placed(false, "minecraft:zombie", 42));
        a.main().made = true;
        a.main().home = new BlockPos(-3, 66, 8);
        a.main().bestLevel = 12;
        SkyData b = SkyData.load(a.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        PlayerData e = b.players.get(id);
        h.assertTrue(e.balance == 1234.56 && e.streak == 4 && e.pendingCrate.equals("rare:3") && e.stat("kills") == 77 && e.claimed.contains("log1"), "player data lost");
        Placed s = b.placed.get(net.minecraft.core.GlobalPos.of(h.getLevel().dimension(), new BlockPos(-5, 70, 9)));
        h.assertTrue(s != null && s.count == 42 && s.type.equals("minecraft:zombie"), "spawner lost");
        h.assertTrue(b.main().upgrade(Upgrade.REAPER) == 3 && b.main().made && b.main().home.equals(a.main().home) && b.main().bestLevel == 12, "world data lost");
        h.succeed();
    }
}
