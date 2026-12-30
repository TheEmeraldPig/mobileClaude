package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Merged spawners and placed crates: placing, breaking, holograms and spawning. */
public final class PlacedBlocks {
    private static final String HOLOGRAM_TAG = "ssb_hologram";
    private static final Set<Entity> HOLOGRAMS = Collections.newSetFromMap(new IdentityHashMap<>());

    private PlacedBlocks() {}

    public static Placed at(ServerLevel level, BlockPos pos) {
        return SkyData.get(level.getServer()).placed.get(GlobalPos.of(level.dimension(), pos));
    }

    private static Block block(boolean crate) {
        return crate ? Blocks.ENDER_CHEST : Blocks.SPAWNER;
    }

    /** Places a tagged spawner or crate item, merging spawners into a matching one nearby. */
    public static InteractionResult place(ServerPlayer p, InteractionHand hand, BlockHitResult hit) {
        ServerLevel level = p.serverLevel();
        ItemStack stack = p.getItemInHand(hand);
        String mob = Text.tag(stack, "spawner");
        boolean crate = mob.isEmpty();
        String type = crate ? Text.tag(stack, "crate") : mob;
        if (!p.mayBuild()) return InteractionResult.FAIL;

        int want = crate || !p.isShiftKeyDown() ? 1 : stack.getCount();
        if (!crate) {
            BlockPos target = findMerge(p, level, hit.getBlockPos(), type);
            if (target != null) {
                Placed s = at(level, target);
                int n = Math.min(want, Config.general.spawnerMaxStack - s.count);
                s.count += n;
                stack.consume(n, p);
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5, 20, 0.5, 0.5, 0.5, 0);
                level.playSound(null, target, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.4f, 1.6f);
                countSpawners(p);
                return InteractionResult.SUCCESS;
            }
        }

        BlockPlaceContext ctx = new BlockPlaceContext(p, hand, stack, hit);
        BlockPos pos = ctx.getClickedPos();
        BlockState state = block(crate).defaultBlockState();
        if (crate) state = block(true).getStateForPlacement(ctx);
        if (!ctx.canPlace() || level.isOutsideBuildHeight(pos) || !level.isUnobstructed(state, pos, CollisionContext.of(p))) {
            return InteractionResult.FAIL;
        }
        int n = crate ? 1 : Math.min(want, Config.general.spawnerMaxStack);
        level.setBlock(pos, state, Block.UPDATE_ALL);
        if (!crate) showMob(level, pos, type);
        Placed made = new Placed(crate, type, n);
        made.island = Islands.idFor(p, pos);
        SkyData.get(level.getServer()).placed.put(GlobalPos.of(level.dimension(), pos), made);
        stack.consume(n, p);
        level.playSound(null, pos, SoundEvents.METAL_PLACE, SoundSource.BLOCKS, 1f, 0.9f);
        if (!crate) countSpawners(p);
        return InteractionResult.SUCCESS;
    }

    /** The clicked spawner if it matches, otherwise the closest match in range that has room. */
    private static BlockPos findMerge(ServerPlayer p, ServerLevel level, BlockPos clicked, String type) {
        BlockPos best = null;
        double bestDist = Config.general.spawnerMergeRadius * Config.general.spawnerMergeRadius + 0.01;
        for (Map.Entry<GlobalPos, Placed> e : SkyData.get(level.getServer()).placed.entrySet()) {
            Placed s = e.getValue();
            if (s.crate || !s.type.equals(type) || s.count >= Config.general.spawnerMaxStack) continue;
            if (e.getKey().dimension() != level.dimension() || !Islands.mine(p, s.island)) continue;
            double d = e.getKey().pos().distSqr(clicked);
            if (d <= bestDist) {
                bestDist = d;
                best = e.getKey().pos();
            }
        }
        return best;
    }

    /** The challenge counts the most spawners ever placed at once, so moving one doesn't count twice. */
    private static void countSpawners(ServerPlayer p) {
        long total = Islands.spawners(SkyData.get(p.server), Islands.of(p));
        PlayerData d = PlayerData.of(p);
        if (total > d.stat("spawners")) d.count(p, "spawners", total - d.stat("spawners"));
    }

    /** Puts an addon item into a spawner. */
    static boolean install(ServerPlayer p, Placed s, ItemStack stack) {
        Addon a = Addon.byId(Text.tag(stack, "addon"));
        if (a == null) return false;
        if (s.addon(a) >= a.max) {
            Text.send(p, "§cThis spawner can't take more of " + a.title + ".");
            Sounds.no(p);
            return false;
        }
        stack.shrink(1);
        s.addons.merge(a, 1, Integer::sum);
        Text.send(p, "Installed §3" + a.title + "§7 (" + s.addon(a) + "/" + a.max + ")" + (a == Addon.RANGE ? ". Right-click the spawner to set the range." : ""));
        PlayerData.of(p).count(p, "addons", 1);
        Sounds.play(p, SoundEvents.SMITHING_TABLE_USE, 0.8f, 1.2f);
        return true;
    }

    /** Sets up the vanilla spawner block to show the mob but never spawn by itself. */
    private static void showMob(ServerLevel level, BlockPos pos, String mob) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof SpawnerBlockEntity)) return;
        CompoundTag entity = new CompoundTag(), data = new CompoundTag(), t = new CompoundTag();
        entity.putString("id", mob);
        data.put("entity", entity);
        t.put("SpawnData", data);
        t.putShort("Delay", (short) 200);
        t.putShort("MinSpawnDelay", (short) 200);
        t.putShort("MaxSpawnDelay", (short) 800);
        t.putShort("SpawnCount", (short) 0);
        t.putShort("MaxNearbyEntities", (short) 0);
        t.putShort("RequiredPlayerRange", (short) Config.general.spawnerPlayerRange);
        t.putShort("SpawnRange", (short) 4);
        be.loadWithComponents(t, level.registryAccess());
        be.setChanged();
        level.sendBlockUpdated(pos, be.getBlockState(), be.getBlockState(), Block.UPDATE_ALL);
    }

    /** Takes spawners off a stack, or the crate. Returns false when the block isn't one of ours. */
    public static boolean take(ServerPlayer p, ServerLevel level, BlockPos pos, int count) {
        Placed s = at(level, pos);
        if (s == null) return false;
        int n = Math.min(count, s.count);
        s.count -= n;
        if (s.count <= 0) {
            SkyData.get(level.getServer()).placed.remove(GlobalPos.of(level.dimension(), pos));
            dropHologram(s);
            level.removeBlock(pos, false);
        }
        ItemStack one = item(s);
        if (!one.isEmpty() && !(s.crate && p.isCreative())) Economy.give(p, one, n);
        if (s.count <= 0) s.addons.forEach((a, many) -> Economy.give(p, Special.addon(a), many));
        level.playSound(null, pos, SoundEvents.METAL_BREAK, SoundSource.BLOCKS, 1f, 1f);
        return true;
    }

    private static ItemStack item(Placed s) {
        if (!s.crate) return Special.spawner(s.type, 1);
        Config.Crate c = Config.crate(s.type);
        return c == null ? ItemStack.EMPTY : Special.crate(c);
    }

    /** Silk Touch picks up natural spawners, such as the ones in Nether fortresses. */
    public static boolean silkTouch(ServerPlayer p, ServerLevel level, BlockPos pos, BlockEntity be) {
        var silk = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SILK_TOUCH);
        if (!(be instanceof SpawnerBlockEntity) || EnchantmentHelper.getItemEnchantmentLevel(silk, p.getMainHandItem()) == 0) return false;
        String mob = be.saveWithoutMetadata(level.registryAccess()).getCompound("SpawnData").getCompound("entity").getString("id");
        if (Text.entity(mob) == null) return false;
        level.removeBlock(pos, false);
        Economy.give(p, Special.spawner(mob, 1), 1);
        return true;
    }

    public static void tick(MinecraftServer server) {
        SkyData data = SkyData.get(server);
        for (Map.Entry<GlobalPos, Placed> e : new ArrayList<>(data.placed.entrySet())) {
            ServerLevel level = server.getLevel(e.getKey().dimension());
            BlockPos pos = e.getKey().pos();
            Placed s = e.getValue();
            if (level == null || !level.isPositionEntityTicking(pos)) continue;
            if (!level.getBlockState(pos).is(block(s.crate))) {
                // Blown up or replaced by something else: give the whole stack back as items.
                data.placed.remove(e.getKey());
                dropHologram(s);
                ItemStack one = item(s);
                for (int left = s.count; left > 0 && !one.isEmpty(); left -= one.getMaxStackSize()) {
                    Block.popResource(level, pos, one.copyWithCount(Math.min(left, one.getMaxStackSize())));
                }
                s.addons.forEach((a, n) -> Block.popResource(level, pos, Special.addon(a).copyWithCount(n)));
                continue;
            }
            updateHologram(level, pos, s);
            if (!s.crate && --s.timer <= 0) {
                s.timer = s.interval(data);
                if (s.addon(Addon.UNBOUND) > 0 || level.hasNearbyAlivePlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, Config.general.spawnerPlayerRange)) {
                    // Each spawner makes one or two mobs.
                    MobStacks.spawn(level, pos, s, s.amount() + level.random.nextInt(s.amount() + 1));
                }
            }
        }
    }

    private static void updateHologram(ServerLevel level, BlockPos pos, Placed s) {
        String text = s.label();
        if (s.hologram != null && !s.hologram.isRemoved() && text.equals(s.hologramText)) return;
        dropHologram(s);
        Display.TextDisplay d = EntityType.TEXT_DISPLAY.create(level);
        if (d == null) return;
        d.setPos(pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5);
        CompoundTag t = d.saveWithoutId(new CompoundTag());
        t.putString("text", Component.Serializer.toJson(Text.of(text), level.registryAccess()));
        t.putString("billboard", "center");
        d.load(t);
        track(d);
        s.hologram = d;
        s.hologramText = text;
        level.addFreshEntity(d);
    }

    /** Marks an entity the mod makes again whenever its chunk loads. Call it before adding the entity. */
    static void track(Entity e) {
        e.addTag(HOLOGRAM_TAG);
        HOLOGRAMS.add(e);
    }

    static void drop(Entity e) {
        HOLOGRAMS.remove(e);
        if (!e.isRemoved()) e.discard();
    }

    static boolean tracked(Entity e) {
        return HOLOGRAMS.contains(e);
    }

    private static void dropHologram(Placed s) {
        if (s.hologram == null) return;
        drop(s.hologram);
        s.hologram = null;
    }

    /** Holograms saved with a chunk are leftovers; fresh ones are made when the chunk loads. */
    public static void onEntityLoad(Entity e) {
        if (e.getTags().contains(HOLOGRAM_TAG) && !HOLOGRAMS.contains(e)) SkyblockMod.later(e::discard);
    }

    public static void reset() {
        HOLOGRAMS.clear();
    }
}
