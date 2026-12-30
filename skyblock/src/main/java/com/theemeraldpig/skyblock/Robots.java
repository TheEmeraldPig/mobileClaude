package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Rotations;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Placing robots, showing them and doing their work. */
public final class Robots {
    private Robots() {}

    public static InteractionResult place(ServerPlayer p, InteractionHand hand, BlockHitResult hit) {
        ServerLevel level = p.serverLevel();
        ItemStack stack = p.getItemInHand(hand);
        Robot.Kind kind = Robot.Kind.byId(Text.tag(stack, "robot"));
        SkyData data = SkyData.get(p.server);
        BlockPos pos = new BlockPlaceContext(p, hand, stack, hit).getClickedPos();
        GlobalPos at = GlobalPos.of(level.dimension(), pos);
        if (kind == null || !p.mayBuild() || level.isOutsideBuildHeight(pos) || data.robots.containsKey(at)
            || !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return InteractionResult.FAIL;
        long island = Islands.idFor(p, pos);
        Islands.Plot home = data.islands.getOrDefault(island, data.main());
        if (Islands.robots(data, home).size() >= Config.general.maxRobots) {
            Text.send(p, "§cAn island can have " + Config.general.maxRobots + " robots at once.");
            return InteractionResult.FAIL;
        }
        String lv = Text.tag(stack, "level");
        Robot r = new Robot(kind, p.getUUID(), lv.matches("\\d{1,2}") ? Integer.parseInt(lv) : 1);
        r.island = island;
        r.profile = PlayerData.of(p).profile;
        data.robots.put(at, r);
        stack.consume(1, p);
        level.playSound(null, pos, SoundEvents.IRON_GOLEM_REPAIR, SoundSource.BLOCKS, 0.6f, 1.5f);
        PlayerData d = PlayerData.of(p);
        int have = Islands.robots(data, home).size();
        if (have > d.stat("robots")) d.count(p, "robots", have - d.stat("robots"));
        return InteractionResult.SUCCESS;
    }

    /** Where the robot with this body stands, or null. */
    public static GlobalPos find(MinecraftServer server, Entity body) {
        for (Map.Entry<GlobalPos, Robot> e : SkyData.get(server).robots.entrySet()) if (e.getValue().body == body) return e.getKey();
        return null;
    }

    public static void collect(ServerPlayer p, Robot r) {
        for (ItemStack s : r.takeAll()) p.getInventory().placeItemBackInInventory(s);
        Sounds.coin(p);
    }

    public static void pickUp(ServerPlayer p, GlobalPos at) {
        Robot r = SkyData.get(p.server).robots.remove(at);
        if (r == null) return;
        if (r.body != null) PlacedBlocks.drop(r.body);
        collect(p, r);
        Economy.give(p, Special.robot(r.kind, r.level), 1);
    }

    public static void tick(MinecraftServer server) {
        SkyData data = SkyData.get(server);
        for (Map.Entry<GlobalPos, Robot> e : new ArrayList<>(data.robots.entrySet())) {
            ServerLevel level = server.getLevel(e.getKey().dimension());
            BlockPos pos = e.getKey().pos();
            Robot r = e.getValue();
            if (level == null || !level.isPositionEntityTicking(pos)) continue;
            if (r.body == null || r.body.isRemoved()) makeBody(level, pos, r);
            if (r.armTicks > 0 && --r.armTicks == 0) r.body.setRightArmPose(new Rotations(-20, 0, 0));
            if (--r.timer > 0) continue;
            r.timer = r.interval();
            unload(server, data, level, pos, r);
            String problem = r.full() ? "(storage full)" : work(level, pos, r);
            if (!problem.equals(r.problem)) {
                r.problem = problem;
                r.body.setCustomName(Text.of(r.label()));
            }
        }
    }

    private static void makeBody(ServerLevel level, BlockPos pos, Robot r) {
        if (r.body != null) PlacedBlocks.drop(r.body);
        ArmorStand a = EntityType.ARMOR_STAND.create(level);
        if (a == null) return;
        a.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        CompoundTag t = a.saveWithoutId(new CompoundTag());
        for (String flag : new String[] {"Small", "ShowArms", "NoBasePlate", "NoGravity", "Invulnerable"}) t.putBoolean(flag, true);
        a.load(t);
        a.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DISPENSER));
        a.setItemSlot(EquipmentSlot.CHEST, leather(Items.LEATHER_CHESTPLATE, r));
        a.setItemSlot(EquipmentSlot.LEGS, leather(Items.LEATHER_LEGGINGS, r));
        a.setItemSlot(EquipmentSlot.FEET, leather(Items.LEATHER_BOOTS, r));
        a.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(r.kind.tool));
        a.setRightArmPose(new Rotations(-20, 0, 0));
        a.setCustomName(Text.of(r.label()));
        a.setCustomNameVisible(true);
        PlacedBlocks.track(a);
        r.body = a;
        level.addFreshEntity(a);
    }

    private static ItemStack leather(Item item, Robot r) {
        ItemStack s = new ItemStack(item);
        s.set(DataComponents.DYED_COLOR, new DyedItemColor(r.kind.color, false));
        return s;
    }

    /** Sells or moves what the robot carries into chests that touch it. */
    private static void unload(MinecraftServer server, SkyData data, ServerLevel level, BlockPos pos, Robot r) {
        if (r.stored() == 0) return;
        if (r.autoSell && r.level >= Robot.AUTO_SELL_LEVEL) {
            ServerPlayer owner = server.getPlayerList().getPlayer(r.owner);
            PlayerData d = data.players.get(r.owner);
            double total = 0;
            for (int i = 0; i < r.storage.size() && d != null; i++) {
                ItemStack s = r.storage.get(i);
                if (!Economy.sellable(s)) continue;
                total += Market.sold(data, s.getItem(), s.getCount());
                r.storage.set(i, ItemStack.EMPTY);
            }
            if (total > 0 && owner != null && d.profile == r.profile) Economy.earn(owner, total * Economy.multiplier(owner));
            else if (total > 0) {
                double money = total * (1 + 0.05 * data.upgrade(r.island, Upgrade.SELL_BONUS));
                Profiles.with(d, r.profile, x -> x.pay(money));
            }
        }
        for (Direction side : Direction.values()) {
            Container c = HopperBlockEntity.getContainerAt(level, pos.relative(side));
            if (c == null) continue;
            for (int i = 0; i < r.storage.size(); i++) {
                if (!r.storage.get(i).isEmpty()) r.storage.set(i, HopperBlockEntity.addItem(null, c, r.storage.get(i), side.getOpposite()));
            }
        }
    }

    /** Does one job. Returns what is wrong, or nothing when all is well. */
    private static String work(ServerLevel level, BlockPos pos, Robot r) {
        return switch (r.kind) {
            case MINER -> mine(level, pos, r);
            case FARMER -> farm(level, pos, r);
            case LUMBERJACK -> chop(level, pos, r);
            case HUNTER -> hunt(level, pos, r);
        };
    }

    private static void store(ServerLevel level, BlockPos pos, Robot r, List<ItemStack> drops) {
        for (ItemStack s : drops) {
            r.store(s);
            if (!s.isEmpty()) Block.popResource(level, pos, s);
        }
    }

    /** Swings the tool towards the block or mob being worked on. */
    private static void act(Robot r, Vec3 target) {
        r.done++;
        float yaw = (float) Math.toDegrees(Math.atan2(-(target.x - r.body.getX()), target.z - r.body.getZ()));
        r.body.setYRot(yaw);
        r.body.setYBodyRot(yaw);
        r.body.setYHeadRot(yaw);
        r.body.setRightArmPose(new Rotations(-110, 0, 0));
        r.armTicks = 5;
    }

    private static List<ItemStack> dig(ServerLevel level, BlockPos b, BlockState s, Robot r) {
        List<ItemStack> drops = Block.getDrops(s, level, b, null, null, new ItemStack(Items.NETHERITE_PICKAXE));
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 12, 0.25, 0.25, 0.25, 0.05);
        level.playSound(null, b, s.getSoundType().getBreakSound(), SoundSource.BLOCKS, 0.4f, 1f);
        act(r, Vec3.atCenterOf(b));
        return drops;
    }

    private static Iterable<BlockPos> around(BlockPos pos, int r, int down, int up) {
        return BlockPos.betweenClosed(pos.offset(-r, -down, -r), pos.offset(r, up, r));
    }

    /** Only blocks touching both lava and water count, so it never eats the island or a cobblestone house. */
    private static String mine(ServerLevel level, BlockPos pos, Robot r) {
        for (BlockPos b : around(pos, r.range(), 2, 2)) {
            BlockState s = level.getBlockState(b);
            if (!s.is(Blocks.COBBLESTONE) && !s.is(Blocks.STONE) && !Enchants.isOre(s) || !generator(level, b)) continue;
            List<ItemStack> drops = dig(level, b, s, r);
            level.setBlockAndUpdate(b, Blocks.AIR.defaultBlockState());
            store(level, pos, r, drops);
            return "";
        }
        // Between two blocks the spot holds flowing lava, which is fine.
        for (BlockPos b : around(pos, r.range(), 2, 2)) if (level.getFluidState(b).is(FluidTags.LAVA)) return "";
        return "(no generator here)";
    }

    private static boolean generator(ServerLevel level, BlockPos b) {
        boolean lava = false, water = false;
        for (Direction d : Direction.values()) {
            var f = level.getFluidState(b.relative(d));
            lava |= f.is(FluidTags.LAVA);
            water |= f.is(FluidTags.WATER);
        }
        return lava && water;
    }

    private static String farm(ServerLevel level, BlockPos pos, Robot r) {
        int left = r.batch();
        boolean plants = false;
        for (BlockPos b : around(pos, r.range(), 1, 3)) {
            BlockState s = level.getBlockState(b);
            if (s.isAir()) continue;
            plants |= s.is(BlockTags.CROPS) || Rewards.ripe(s) || Crops.replanted(s) != null;
            if (!Rewards.ripe(s)) continue;
            BlockState young = Crops.replanted(s);
            if (young == null) {
                boolean tall = s.is(Blocks.SUGAR_CANE) || s.is(Blocks.CACTUS);
                // Of cane and cactus only the top is cut, and never the lowest block.
                if (tall && (!level.getBlockState(b.below()).is(s.getBlock()) || level.getBlockState(b.above()).is(s.getBlock()))) continue;
                if (!tall && !onStem(level, b)) continue;
            }
            List<ItemStack> drops = dig(level, b, s, r);
            if (young != null) {
                // Replanting uses one of the seeds.
                Item seed = s.getBlock().getCloneItemStack(level, b, s).getItem();
                for (ItemStack d : drops) {
                    if (d.is(seed)) {
                        d.shrink(1);
                        break;
                    }
                }
            }
            level.setBlockAndUpdate(b, young != null ? young : Blocks.AIR.defaultBlockState());
            store(level, pos, r, drops);
            if (--left == 0 || r.full()) break;
        }
        return plants ? "" : "(no crops here)";
    }

    private static boolean onStem(ServerLevel level, BlockPos fruit) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState s = level.getBlockState(fruit.relative(d));
            if (s.getBlock() instanceof AttachedStemBlock && s.getValue(AttachedStemBlock.FACING) == d.getOpposite()) return true;
        }
        return false;
    }

    private static String chop(ServerLevel level, BlockPos pos, Robot r) {
        boolean trees = false;
        for (BlockPos b : around(pos, r.range() + 1, 1, 3)) {
            BlockState s = level.getBlockState(b);
            trees |= s.is(BlockTags.SAPLINGS);
            if (!s.is(BlockTags.LOGS)) continue;
            BlockPos start = b.immutable();
            List<BlockPos> logs = new ArrayList<>(Trees.logs(level, start));
            if (logs.isEmpty()) continue;
            logs.add(start);
            for (BlockPos log : logs) {
                BlockState ls = level.getBlockState(log);
                List<ItemStack> drops = Block.getDrops(ls, level, log, null);
                level.setBlockAndUpdate(log, Blocks.AIR.defaultBlockState());
                store(level, pos, r, drops);
                Block sapling = Block.byItem(Text.item(Text.id(ls.getBlock().asItem()).replace("_log", "_sapling")));
                if (level.getBlockState(log.below()).is(BlockTags.DIRT) && sapling.defaultBlockState().is(BlockTags.SAPLINGS)) {
                    level.setBlockAndUpdate(log, sapling.defaultBlockState());
                }
            }
            level.playSound(null, start, s.getSoundType().getBreakSound(), SoundSource.BLOCKS, 1f, 0.8f);
            act(r, Vec3.atCenterOf(start));
            return "";
        }
        return trees ? "" : "(no trees here)";
    }

    private static String hunt(ServerLevel level, BlockPos pos, Robot r) {
        for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(r.range() + 3), MobStacks::prey)) {
            act(r, m.position());
            // With the owner around, drops that need a player's kill (such as blaze rods) work too.
            store(level, pos, r, MobStacks.harvest(level, m, r.batch(), level.getServer().getPlayerList().getPlayer(r.owner)));
            return "";
        }
        return "";
    }
}
