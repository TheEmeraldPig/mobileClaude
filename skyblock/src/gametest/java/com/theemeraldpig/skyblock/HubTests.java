package com.theemeraldpig.skyblock;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The hub, its NPCs and the ranks. */
public class HubTests implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void hubHasItsPeopleAndCantBeBroken(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        Hub.go(p);
        h.assertTrue(Hub.inside(p) && SkyData.get(p.server).hub == Hub.VERSION, "not in the hub");
        // Entities need a moment to appear in the new place.
        h.runAfterDelay(20, () -> {
            var people = p.serverLevel().getEntitiesOfClass(Villager.class, new AABB(BlockPos.containing(p.position())).inflate(30), Hub::isNpc);
            h.assertTrue(people.size() == Hub.STALLS.size(), people.size() + " NPCs");
            var commands = p.server.getCommands().getDispatcher();
            for (Hub.Stall s : Hub.STALLS) {
                h.assertTrue(commands.getRoot().getChild(s.command()) != null, "no command " + s.command());
                h.assertTrue(people.stream().anyMatch(v -> Hub.command(v).equals(s.command())), "nobody for " + s.command());
            }
            for (Villager v : people) {
                h.assertTrue(p.serverLevel().noCollision(v), v.getScoreboardName() + " stands in a block");
                float health = v.getHealth();
                p.attack(v);
                h.assertTrue(v.getHealth() == health, "NPC was hurt");
            }
            BlockPos floor = p.blockPosition().below();
            h.assertTrue(!p.gameMode.destroyBlock(floor) && !p.level().getBlockState(floor).isAir(), "the hub can be broken");
            ItemStack dirt = new ItemStack(Items.DIRT, 5);
            p.setItemInHand(InteractionHand.MAIN_HAND, dirt);
            p.gameMode.useItemOn(p, p.level(), dirt, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(floor.north(2)), net.minecraft.core.Direction.UP, floor.north(2), false));
            h.assertTrue(p.level().getBlockState(floor.north(2).above()).isAir(), "can build in the hub");
            h.assertTrue(!p.hurt(p.damageSources().generic(), 3), "players can be hurt in the hub");
            Hub.talk(p, people.stream().filter(v -> Hub.command(v).equals("shop")).findFirst().orElseThrow());
            h.runAfterDelay(2, () -> {
                h.assertTrue(p.containerMenu instanceof Gui g && g.page() instanceof Menus.ShopPage, "the shopkeeper opened nothing");
                p.closeContainer();
                h.succeed();
            });
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void ranksAreBoughtAndShown(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        PlayerData d = PlayerData.of(p);
        Config.Rank vip = Config.rank("vip"), elite = Config.rank("elite");
        d.balance = 1e9;
        d.gems = Math.round(vip.gems) - 1;
        h.assertTrue(!Ranks.buy(p, vip) && Ranks.bonus(d) == 1, "bought without the money");
        d.gems = Math.round(elite.gems + vip.gems);
        h.assertTrue(Ranks.buy(p, elite) && d.gems == vip.gems, "could not buy");
        h.assertTrue(!Ranks.buy(p, vip) && d.gems == vip.gems && d.balance == 1e9, "paid for a worse rank");
        h.assertTrue(!Ranks.buy(p, Config.rank("owner")), "staff ranks are for sale");
        h.assertTrue(p.getDisplayName().getString().startsWith("§d[ELITE]"), p.getDisplayName().getString());
        Ranks.set(p, Config.rank("owner"));
        h.assertTrue(p.getDisplayName().getString().contains("[Owner]") && Ranks.of(d) == elite, "staff title lost the perks");
        Ranks.toggleFly(p);
        h.assertTrue(p.getAbilities().mayfly, "can't fly");
        PlayerData copy = PlayerData.load(d.save());
        h.assertTrue(copy.rank.equals("elite") && copy.staff.equals("owner") && copy.fly, "not saved");
        Ranks.toggleFly(p);
        h.assertTrue(!p.getAbilities().mayfly, "still flying");
        h.succeed();
    }
}
