package com.theemeraldpig.skyblock;

import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Gear, the forge, blessings, waves and what monsters do. */
public class DungeonTests implements FabricGameTest {
    private static final RandomSource RANDOM = RandomSource.create(1);

    private static ServerPlayer player(GameTestHelper h) {
        h.getLevel().getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(x, 1, z, Blocks.STONE);
        Vec3 at = h.absoluteVec(new Vec3(3.5, 2, 3.5));
        p.moveTo(at.x, at.y, at.z);
        p.setOnGround(true);
        return p;
    }

    private static double damage(ItemStack s) {
        double[] sum = {0};
        s.forEachModifier(EquipmentSlot.MAINHAND, (a, m) -> {
            if (a.is(Attributes.ATTACK_DAMAGE)) sum[0] += m.amount();
        });
        return sum[0];
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void everyPieceOfGearIsComplete(GameTestHelper h) {
        for (Gear.Kind k : Gear.Kind.values()) for (Theme t : Theme.values()) {
            double last = -10;
            for (Gear.Tier tier : Gear.Tier.values()) {
                ItemStack s = Gear.make(RANDOM, k, t, tier, 3);
                h.assertTrue(Gear.rolls(s).size() == tier.ordinal() && (tier.ordinal() == 0 || Gear.rolls(s).containsKey(t.stat)), "bonuses of " + tier + ": " + Gear.rolls(s));
                h.assertTrue(!Economy.sellable(s) && s.has(DataComponents.UNBREAKABLE), "could be sold or broken");
                if (k.armor != null) continue;
                h.assertTrue(damage(s) > last, tier + " is no better than the one below");
                last = damage(s);
                String look = Text.look(s);
                h.assertTrue(DungeonTests.class.getResource("/resourcepacks/skyblock_icons/assets/soloskyblock/textures/item/" + look + ".png") != null, "no icon " + look);
            }
        }
        int[] found = new int[6];
        for (int i = 0; i < 20000; i++) found[Gear.Tier.roll(RANDOM, 0).ordinal()]++;
        for (int i = 1; i < 6; i++) h.assertTrue(found[i] < found[i - 1] && found[i] > 0, "tier odds " + List.of(found[i - 1], found[i]));
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void setsAndStatsWork(GameTestHelper h) {
        ServerPlayer p = player(h);
        int i = 0;
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            Gear.Kind k = Gear.Kind.values()[5 + i++];
            h.assertTrue(Leveling.Stat.VITALITY.of(p) == (i > 2 ? 10 : 0), "set bonus with " + (i - 1) + " pieces: " + Leveling.Stat.VITALITY.of(p));
            p.setItemSlot(slot, Gear.make(RANDOM, k, Theme.OVERGROWN, Gear.Tier.COMMON, 0));
        }
        h.assertTrue(Gear.fullSet(p, Theme.OVERGROWN) && !Gear.fullSet(p, Theme.VOID), "full set");
        Leveling.tick(p);
        h.assertTrue(p.getMaxHealth() == 30, "health " + p.getMaxHealth());
        Mob zombie = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(5, 2, 5));
        PlayerData.of(p).stats.put("point:toughness", 60L);
        h.assertTrue(Math.abs(Combat.modify(p, p.damageSources().mobAttack(zombie), 10) - 7) < 0.01, "toughness");
        PlayerData.of(p).stats.put("point:precision", 200L);
        zombie.invulnerableTime = 0;
        h.assertTrue(Combat.modify(zombie, p.damageSources().playerAttack(p), 10) == 15, "critical hit");
        // A new player can't be hurt for three seconds.
        h.runAfterDelay(65, () -> {
            p.invulnerableTime = 0;
            zombie.invulnerableTime = 0;
            p.setHealth(20);
            h.assertTrue(p.hurt(p.damageSources().mobAttack(zombie), 8), "not hurt");
            h.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "thorns set does nothing");
            zombie.discard();
            // Wearing it off again takes the health away.
            p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
            Leveling.tick(p);
            h.assertTrue(p.getMaxHealth() == 20, "bonus stayed");
            h.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void weaponPowersHitMonsters(GameTestHelper h) {
        ServerPlayer p = player(h);
        p.setYRot(0);
        p.setXRot(0);
        Mob zombie = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.HUSK, new BlockPos(3, 2, 6));
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        weapon(h, p, zombie, 0);
    }

    private static void weapon(GameTestHelper h, ServerPlayer p, Mob target, int i) {
        if (i == 5) {
            target.discard();
            h.succeed();
            return;
        }
        Vec3 at = h.absoluteVec(new Vec3(3.5, 2, 3.5));
        p.moveTo(at.x, at.y, at.z, 0, 0);
        target.moveTo(at.x, at.y, at.z + 2);
        target.setHealth(1000);
        target.removeAllEffects();
        target.clearFire();
        target.invulnerableTime = 0;
        Gear.Kind k = Gear.Kind.values()[i];
        ItemStack s = Gear.make(RANDOM, k, Theme.FROST, Gear.Tier.RARE, 2);
        p.setItemSlot(EquipmentSlot.MAINHAND, s);
        Gear.use(p, s);
        h.runAfterDelay(12, () -> {
            h.assertTrue(target.getHealth() < 1000, k + " missed");
            weapon(h, p, target, i + 1);
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void forgeWorksAndCosts(GameTestHelper h) {
        ServerPlayer p = player(h);
        PlayerData d = PlayerData.of(p);
        d.balance = 1_000_000;
        ItemStack s = Gear.make(RANDOM, Gear.Kind.BLADE, Theme.VOID, Gear.Tier.EPIC, 0);
        s.set(DataComponents.CUSTOM_NAME, Text.of("Mine"));
        p.setItemSlot(EquipmentSlot.MAINHAND, s);
        double before = damage(s);
        click(h, p, 28);
        h.runAfterDelay(2, () -> {
            h.assertTrue(Gear.number(s, "up") == 0 && d.balance == 1_000_000, "upgraded without essence");
            d.stats.put("essence", 100L);
            Economy.give(p, Gear.core(Theme.VOID), 20);
            click(h, p, 28);
        });
        h.runAfterDelay(4, () -> {
            h.assertTrue(Gear.number(s, "up") == 1 && d.stat("essence") == 90 && d.balance == 999_500 && damage(s) > before, "upgrade");
            h.assertTrue(s.getHoverName().getString().equals("Mine"), "name from the anvil lost");
            click(h, p, 32);
        });
        h.runAfterDelay(6, () -> {
            h.assertTrue(Gear.tier(s) == Gear.Tier.LEGENDARY && Gear.rolls(s).size() == 4 && Gear.cores(p, Theme.VOID) == 12, "raise tier: " + Gear.cores(p, Theme.VOID));
            ItemStack spare = Gear.make(RANDOM, Gear.Kind.BOOTS, Theme.CRYPT, Gear.Tier.COMMON, 0);
            Economy.give(p, spare, 1);
            click(h, p, 47);
        });
        h.runAfterDelay(8, () -> {
            h.assertTrue(d.stat("essence") == 95 && p.getMainHandItem() == s && p.getInventory().items.stream().noneMatch(x -> Gear.kind(x) == Gear.Kind.BOOTS), "salvage");
            p.closeContainer();
            h.succeed();
        });
    }

    private static void click(GameTestHelper h, ServerPlayer p, int slot) {
        Gui.open(p, new Gear.ForgePage());
        ((Gui) p.containerMenu).clicked(slot, 0, net.minecraft.world.inventory.ClickType.PICKUP, p);
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 1500)
    public void wavesPayAndBlessingsEnd(GameTestHelper h) {
        ServerPlayer p = player(h);
        PlayerData d = PlayerData.of(p);
        Leveling.xp(p, 10_000_000);
        double before = d.balance;
        Dungeon run = Dungeon.enter(p, Theme.INFERNO, Dungeon.Mode.WAVES, Dungeon.Rank.E);
        // Real clients answer when they have arrived; nothing can hurt them before that.
        p.hasChangedDimension();
        h.assertTrue(run != null && run.wave == 1, "did not start");
        h.onEachTick(() -> {
            if (Dungeon.of(p) != run) return;
            p.setHealth(p.getMaxHealth());
            List.copyOf(run.mobs()).forEach(m -> m.hurt(p.serverLevel().damageSources().playerAttack(p), 100000));
            for (Map.Entry<BlockPos, List<Blessing>> a : Map.copyOf(run.altars).entrySet()) {
                h.assertTrue(p.serverLevel().getBlockState(a.getKey()).is(DungeonBlocks.ALTAR), "no altar");
                int had = run.blessings.size();
                run.bless(a.getKey(), Blessing.MIGHT);
                run.bless(a.getKey(), Blessing.MIGHT);
                h.assertTrue(run.blessings.size() == had + 1, "one altar gave two");
            }
        });
        h.runAfterDelay(800, () -> {
            h.assertTrue(run.wave >= 6 && d.stat("bosses") == 1 && d.stat("essence") > 20, "wave " + run.wave + ", bosses " + d.stat("bosses"));
            h.assertTrue(Leveling.Stat.STRENGTH.of(p) >= 12 && !run.blessings.isEmpty(), "blessing does nothing");
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().genericKill(), 1e6f);
            h.runAfterDelay(3, () -> {
                h.assertTrue(Dungeon.of(p) == null && p.isAlive() && d.balance >= before + 1500 * 0.12 * 5, "waves not paid");
                h.assertTrue(Dungeon.bonus(p, Leveling.Stat.STRENGTH) == 0, "blessing stayed");
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 700)
    public void bossesUseTheirMoves(GameTestHelper h) {
        ServerPlayer p = player(h);
        Leveling.xp(p, 10_000_000);
        Dungeon run = Dungeon.enter(p, Theme.VOID, Dungeon.Mode.RUSH, Dungeon.Rank.E);
        // Real clients answer when they have arrived; nothing can hurt them before that.
        p.hasChangedDimension();
        h.assertTrue(run != null, "did not start");
        // All moves of this boss can hit someone who is held in place; dashes and helpers of others can't.
        Dungeon.Den den = run.dens.stream().filter(d -> d.node.theme == Theme.VOID).findFirst().orElseThrow();
        run.visit(den);
        run.wake(den);
        h.assertTrue(run.mobs().get(0) instanceof DungeonMob m && m.kind == DungeonMob.Kind.BOSS && m.theme() == Theme.VOID && m.getMaxHealth() == 30, "no boss");
        boolean[] seen = new boolean[2];
        h.onEachTick(() -> {
            if (Dungeon.of(p) != run || !(run.mobs().get(0) instanceof DungeonMob m)) return;
            // Stay in front of it, so only its moves can hurt, and near enough for all of them.
            p.setPos(m.getX(), m.getY(), m.getZ() - 4);
            m.setHealth(m.getMaxHealth());
            // Test players count as creative, which makes monsters give up on them.
            m.removeAllGoals(goal -> true);
            m.setTarget(p);
            seen[0] |= m.windingUp();
            seen[1] |= p.getHealth() < p.getMaxHealth();
        });
        h.runAfterDelay(500, () -> {
            h.assertTrue(seen[0], "never wound up; ticks " + run.mobs().get(0).tickCount + " target " + run.mobs().get(0).getTarget() + " at " + run.mobs().get(0).position() + p.position());
            h.assertTrue(seen[1], "never hurt the player");
            Island.goHome(p);
            h.runAfterDelay(3, () -> {
                h.assertTrue(Dungeon.of(p) == null, "still running");
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void oldKeysBecomeCrates(GameTestHelper h) {
        ServerPlayer p = player(h);
        ItemStack key = Text.tag(new ItemStack(Items.TRIPWIRE_HOOK, 5), "key", "epic");
        p.getInventory().setItem(3, key);
        p.getInventory().setItem(4, new ItemStack(Items.TRIPWIRE_HOOK, 2));
        h.assertTrue(Crates.owned(p, Config.crate("epic")) == 5, "old keys don't count");
        Crates.convertKeys(p);
        ItemStack now = p.getInventory().getItem(3);
        h.assertTrue(Text.tag(now, "crate").equals("epic") && now.getCount() == 5 && Text.tag(now, "key").isEmpty(), "not turned into crates");
        h.assertTrue(p.getInventory().getItem(4).is(Items.TRIPWIRE_HOOK), "ordinary hooks changed");
        h.assertTrue(Crates.owned(p, Config.crate("epic")) == 5, "count changed");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void cavesAreVariedAndConnected(GameTestHelper h) {
        long before = System.nanoTime();
        java.util.Set<Integer> ways = new java.util.HashSet<>();
        for (int i = 0; i < 30; i++) {
            Cave c = Cave.make(RandomSource.create(i), Dungeon.Mode.values()[i % 3]);
            if (i % 3 == 1) continue;
            // From the start to each den by the trail, one step at a time.
            Cave.Node start = c.node(Cave.Kind.START);
            for (Cave.Node n : c.nodes) {
                if (n.kind != Cave.Kind.DEN) continue;
                int[] field = c.field(List.of(n));
                int far = c.at(field, c.center(start));
                List<BlockPos> way = c.way(field, c.center(start), 1000);
                h.assertTrue(far > 0 && way.size() == far && way.get(far - 1).equals(c.center(n)), "trail breaks off");
                ways.add(far);
                // Not a straight corridor.
                double line = Math.sqrt(c.center(start).distSqr(c.center(n)));
                h.assertTrue(far > line, "straight");
            }
            h.assertTrue(c.at(c.field(List.of(start)), c.center(c.node(Cave.Kind.BOSS))) < 0, "seal leaks");
            c.open();
            h.assertTrue(c.at(c.field(List.of(start)), c.center(c.node(Cave.Kind.BOSS))) > 0, "boss walled in");
        }
        SkyblockMod.LOG.info("CAVES {} ms each", (System.nanoTime() - before) / 30_000_000);
        h.assertTrue(ways.size() > 20, "all the same");
        h.succeed();
    }
}
