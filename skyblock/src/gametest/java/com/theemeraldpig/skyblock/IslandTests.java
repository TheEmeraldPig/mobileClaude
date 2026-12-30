package com.theemeraldpig.skyblock;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Everybody's own island, who may do what there, and living together. */
public class IslandTests implements FabricGameTest {
    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    private static InteractionResult use(ServerPlayer p, ItemStack held, BlockPos at) {
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        return p.gameMode.useItemOn(p, p.level(), held, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    // All in one go: other tests share one island, so this must not last longer than a tick.
    @GameTest(template = EMPTY_STRUCTURE)
    public void everybodyHasTheirOwnIsland(GameTestHelper h) {
        ServerPlayer a = player(h), b = player(h);
        SkyData data = SkyData.get(a.server);
        var mainOwner = data.main().owner;
        data.main().owner = java.util.UUID.randomUUID();
        Islands.testing = true;
        try {
            Islands.Plot x = Islands.of(a), y = Islands.of(b);
            h.assertTrue(x != y && x.id != 0 && y.id != 0 && Islands.of(a) == x, "not two islands");
            var level = IslandWorlds.of(a.server, x);
            h.assertTrue(level != IslandWorlds.of(a.server, y) && level != a.server.overworld() && Islands.world(level), "not in worlds of their own");
            BlockPos chest = x.center().offset(-4, 1, 0), grass = x.center().offset(1, 0, 1);
            h.assertTrue(level.getBlockEntity(chest) instanceof ChestBlockEntity c && c.countItem(Items.LAVA_BUCKET) == 1 && level.getBlockState(grass).is(Blocks.GRASS_BLOCK), "island not built");

            // The save was lost: the island is still there and can be given back.
            data.islands.remove(x.id);
            var lost = Islands.lost(a.server, data);
            h.assertTrue(lost.stream().anyMatch(l -> l.id == x.id) && lost.stream().noneMatch(l -> l.id == y.id), "lost island not found");
            data.islands.put(x.id, x);
            h.assertTrue(Islands.give(a.server, b.getUUID(), PlayerData.of(b), level, x.home).contains("belongs to") && Islands.of(b) == y, "took somebody's island");

            // The owner can do everything.
            Island.goHome(a);
            h.assertTrue(!Islands.visiting(a) && a.blockPosition().equals(x.home), "not at home");
            use(a, new ItemStack(Items.DIRT), grass);
            h.assertTrue(level.getBlockState(grass.above()).is(Blocks.DIRT), "the owner can't build");
            use(a, Special.spawner("minecraft:cow", 1), x.center().offset(-2, 0, 0));
            BlockPos spawner = x.center().offset(-2, 1, 0);
            Placed s = PlacedBlocks.at(level, spawner);
            h.assertTrue(s != null && s.island == x.id && Islands.spawners(data, x) == 1 && Islands.spawners(data, y) == 0, "spawner on the wrong island");
            x.upgrades.put("REAPER", 2);
            x.upgrades.put("GENERATOR", 8);
            h.assertTrue(y.upgrade(Upgrade.REAPER) == 0 && data.main().upgrade(Upgrade.GENERATOR) == 0, "upgrades are shared");
            int points = Island.measure(a);
            h.assertTrue(x.level == points && y.level == 0, "level on the wrong island");

            // The Nether leads back to the island, and portals can be lit there.
            h.assertTrue(IslandWorlds.back(a.server.overworld(), a) == level && IslandWorlds.back(a.server.overworld(), b) == IslandWorlds.of(b.server, y), "portals lead somewhere else");
            BlockPos fire = x.center().offset(0, 20, 0);
            for (int fx = -1; fx <= 2; fx++) for (int fy = -1; fy <= 3; fy++) if (fx == -1 || fx == 2 || fy == -1 || fy == 3) level.setBlockAndUpdate(fire.offset(fx, fy, 0), Blocks.OBSIDIAN.defaultBlockState());
            level.setBlockAndUpdate(fire, Blocks.FIRE.defaultBlockState());
            h.assertTrue(level.getBlockState(fire).is(Blocks.NETHER_PORTAL), "no portal on the island");

            // A visitor can only look.
            Islands.visit(b, x);
            h.assertTrue(Islands.visiting(b), "not visiting");
            h.assertTrue(!b.gameMode.destroyBlock(grass) && !b.gameMode.destroyBlock(spawner) && !level.getBlockState(grass).isAir() && PlacedBlocks.at(level, spawner) == s, "a visitor broke something");
            ItemStack stone = new ItemStack(Items.STONE);
            use(b, stone, x.center().offset(2, 0, -2));
            h.assertTrue(level.getBlockState(x.center().offset(2, 1, -2)).isAir() && stone.getCount() == 1, "a visitor built something");
            for (ItemStack held : new ItemStack[] {ItemStack.EMPTY, Special.byId("relic:feather", b.registryAccess()), Special.byId("wand", b.registryAccess())}) {
                use(b, held, chest);
                h.assertTrue(b.containerMenu == b.inventoryMenu, "a visitor opened the chest with " + held);
            }
            h.assertTrue(level.getBlockEntity(chest) instanceof ChestBlockEntity c && c.getItem(9).getCount() == 16, "a visitor emptied the chest");
            h.assertTrue(!b.hurt(level.damageSources().generic(), 4), "a visitor was hurt");
            Cow cow = EntityType.COW.create(level);
            cow.moveTo(Vec3.atBottomCenterOf(x.home));
            h.assertTrue(!cow.hurt(level.damageSources().playerAttack(b), 4) && cow.hurt(level.damageSources().playerAttack(a), 4), "wrong player hurt the cow");
            ItemEntity drop = new ItemEntity(level, b.getX(), b.getY(), b.getZ(), new ItemStack(Items.DIAMOND));
            b.getInventory().clearContent();
            drop.playerTouch(b);
            h.assertTrue(b.getInventory().isEmpty(), "a visitor took a drop");
            level.setBlockAndUpdate(grass.north(), Blocks.FARMLAND.defaultBlockState());
            FarmBlock.turnToDirt(b, level.getBlockState(grass.north()), level, grass.north());
            h.assertTrue(level.getBlockState(grass.north()).is(Blocks.FARMLAND), "a visitor trampled the field");
            b.teleportTo(level, x.home.getX() + 2.5, x.home.getY(), 0.5, 0, 0);
            b.setOnGround(true);
            Island.setHome(b);
            h.assertTrue(!y.home.equals(b.blockPosition()), "home on another island");

            // Closing the island sends visitors away.
            Islands.lock(a);
            h.assertTrue(!Islands.visiting(b) && b.level() == IslandWorlds.of(b.server, y), "visitor still there");
            Islands.visit(b, x);
            h.assertTrue(!Islands.visiting(b) && b.blockPosition().equals(y.home), "a closed island was visited");

            // Living together, and leaving again.
            Islands.accept(b);
            h.assertTrue(Islands.of(b) == y, "moved in without an invitation");
            Islands.invite(a, b);
            Islands.accept(b);
            h.assertTrue(Islands.of(b) == x && Islands.members(data, x).size() == 2 && b.blockPosition().equals(x.home), "did not move in");
            h.assertTrue(b.gameMode.destroyBlock(grass.above()), "a member can't break blocks");
            Islands.leave(a);
            h.assertTrue(Islands.of(a) == x, "the owner left");
            Islands.leave(b);
            h.assertTrue(Islands.of(b) == y && b.blockPosition().equals(y.home), "did not get the old island back");

            SkyData again = SkyData.load(data.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
            Islands.Plot z = again.islands.get(x.id);
            h.assertTrue(z.owner.equals(a.getUUID()) && !z.open && z.upgrade(Upgrade.REAPER) == 2 && z.home.equals(x.home) && z.world && again.players.get(b.getUUID()).island == y.id
                && again.placed.get(GlobalPos.of(level.dimension(), spawner)).island == x.id, "islands not saved");
        } finally {
            Islands.testing = false;
            data.main().owner = mainOwner;
        }
        h.succeed();
    }

    /** Several people played on the one island before the update. */
    @GameTest(template = EMPTY_STRUCTURE)
    public void theOldIslandStaysShared(GameTestHelper h) {
        CompoundTag t = new CompoundTag(), players = new CompoundTag();
        var ids = new java.util.UUID[] {java.util.UUID.randomUUID(), java.util.UUID.randomUUID()};
        for (int i = 0; i < 2; i++) {
            PlayerData d = new PlayerData();
            d.joined = true;
            d.playTicks = 100 + i;
            players.put(ids[i].toString(), d.save());
        }
        t.put("players", players);
        t.putBoolean("islandMade", true);
        t.putInt("bestLevel", 9);
        t.putLong("home", new BlockPos(4, 70, -2).asLong());
        CompoundTag up = new CompoundTag();
        up.putInt("CROPS", 3);
        t.put("upgrades", up);
        SkyData d = SkyData.load(t, h.getLevel().registryAccess());
        Islands.Plot x = d.main();
        h.assertTrue(d.islands.size() == 1 && x.made && x.open && x.bestLevel == 9 && x.home.equals(new BlockPos(4, 70, -2)) && x.upgrade(Upgrade.CROPS) == 3, "island lost");
        h.assertTrue(x.owner.equals(ids[1]) && Islands.members(d, x).size() == 2, "players lost their island");
        h.succeed();
    }

    /** Chunks from the overworld are moved so that the middle of the island is at 0, 0. */
    @GameTest(template = EMPTY_STRUCTURE)
    public void savedChunksAreMoved(GameTestHelper h) throws Exception {
        CompoundTag chunk = net.minecraft.nbt.TagParser.parseTag("{xPos:-128,zPos:129,structures:{References:{a:[L;1L]}},block_entities:[{id:\"minecraft:beehive\",x:-2047,y:65,z:2065,flower_pos:[I;-2040,64,2050],Items:[{components:{x:5}}]}],block_ticks:[{x:-2046,z:2066}]}");
        IslandWorlds.shift(chunk, "region", new net.minecraft.world.level.ChunkPos(0, 1), 2048, -2048);
        CompoundTag be = chunk.getList("block_entities", 10).getCompound(0);
        h.assertTrue(chunk.getInt("xPos") == 0 && chunk.getInt("zPos") == 1 && be.getInt("x") == 1 && be.getInt("z") == 17 && be.getIntArray("flower_pos")[0] == 8 && be.getIntArray("flower_pos")[2] == 2
            && be.getList("Items", 10).getCompound(0).getCompound("components").getInt("x") == 5 && chunk.getList("block_ticks", 10).getCompound(0).getInt("x") == 2 && chunk.getCompound("structures").isEmpty(), "chunk: " + chunk);
        CompoundTag mobs = net.minecraft.nbt.TagParser.parseTag("{Position:[I;-128,129],Entities:[{Pos:[-2047.5d,65d,2064.5d],TileX:-2047,TileZ:2064,Brain:{memories:{home:{value:{dimension:\"minecraft:overworld\",pos:[I;-2048,64,2048]}}}},Passengers:[{Pos:[-2047.5d,66d,2064.5d]}]}]}");
        IslandWorlds.shift(mobs, "entities", new net.minecraft.world.level.ChunkPos(0, 1), 2048, -2048);
        CompoundTag mob = mobs.getList("Entities", 10).getCompound(0);
        h.assertTrue(mob.getList("Pos", 6).getDouble(0) == 0.5 && mob.getInt("TileX") == 1 && mob.getList("Passengers", 10).getCompound(0).getList("Pos", 6).getDouble(2) == 16.5
            && mob.getCompound("Brain").getCompound("memories").getCompound("home").getCompound("value").getIntArray("pos")[0] == 0, "entities: " + mobs);
        CompoundTag poi = net.minecraft.nbt.TagParser.parseTag("{Sections:{\"4\":{Records:[{pos:[I;-2048,64,2048]}]}}}");
        IslandWorlds.shift(poi, "poi", new net.minecraft.world.level.ChunkPos(0, 1), 2048, -2048);
        h.assertTrue(poi.getCompound("Sections").getCompound("4").getList("Records", 10).getCompound(0).getIntArray("pos")[0] == 0, "poi: " + poi);
        h.succeed();
    }
}
