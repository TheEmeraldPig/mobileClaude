package com.theemeraldpig.skyblock;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.MagmaCube;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/** Mobs of the same kind merge into one mob that counts for many. */
public final class MobStacks {
    /** Marks mobs that came from a merged spawner. */
    public static final String SPAWNER_TAG = "ssb_spawned";
    private static final int MAX_LOOT_ROLLS = 1000;
    private static AttachmentType<Integer> count;

    private MobStacks() {}

    static void init() {
        count = AttachmentRegistry.createPersistent(ResourceLocation.fromNamespaceAndPath(SkyblockMod.ID, "stack"), Codec.INT);
    }

    public static int count(Entity e) {
        return e.getAttachedOrElse(count, 1);
    }

    public static void setCount(Mob m, int n) {
        if (n > 1) {
            m.setAttached(count, n);
            m.setCustomName(Text.of("§e§l" + n + "x §f" + m.getType().getDescription().getString()));
            m.setCustomNameVisible(true);
        } else if (count(m) > 1) {
            m.removeAttached(count);
            m.setCustomName(null);
            m.setCustomNameVisible(false);
        }
    }

    /** Mobs with the same key may merge; null means this one must stay on its own. */
    private static String key(Mob m) {
        if (!m.isAlive() || m.isPassenger() || m.isVehicle() || m.isLeashed() || m.isPersistenceRequired()) return null;
        if (m.hasCustomName() && count(m) == 1) return null;
        if (m instanceof TamableAnimal || m instanceof AbstractHorse) return null;
        if (m instanceof IronGolem g && g.isPlayerCreated()) return null;
        String id = EntityType.getKey(m.getType()).toString();
        if (Config.general.unstackableMobs.contains(id)) return null;
        if (m instanceof Animal a && (a.isInLove() || a.getAge() > 0)) return null;
        String key = id + (m.isBaby() ? "|baby" : "");
        if (m instanceof Sheep s) key += "|" + s.getColor() + s.isSheared();
        if (m instanceof Slime s) key += "|" + s.getSize();
        if (m instanceof Creeper c) key += "|" + c.isPowered();
        // Spawner mobs don't burn, so they stay apart from natural ones.
        return m.getTags().contains(SPAWNER_TAG) ? key + "|spawner" : key;
    }

    public static void mergeAll(ServerLevel level) {
        Map<String, List<Mob>> groups = new HashMap<>();
        for (Entity e : level.getAllEntities()) {
            if (e instanceof Mob m) {
                String key = key(m);
                if (key != null) groups.computeIfAbsent(key, k -> new ArrayList<>()).add(m);
            }
        }
        double range = Config.general.mobMergeRadius * Config.general.mobMergeRadius;
        for (List<Mob> group : groups.values()) {
            // Biggest stacks first, so small ones always join them.
            group.sort((a, b) -> count(b) - count(a));
            for (int i = 0; i < group.size(); i++) {
                Mob into = group.get(i);
                if (into.isRemoved()) continue;
                int total = count(into);
                for (int j = i + 1; j < group.size(); j++) {
                    Mob other = group.get(j);
                    if (other.isRemoved() || into.distanceToSqr(other) > range) continue;
                    if (total + count(other) > Config.general.mobMaxStack) continue;
                    total += count(other);
                    level.sendParticles(ParticleTypes.POOF, other.getX(), other.getY(0.5), other.getZ(), 4, 0.2, 0.2, 0.2, 0.01);
                    other.discard();
                }
                if (total != count(into)) setCount(into, total);
            }
        }
    }

    /** Adds mobs from a spawner: onto a stack close by when there is one, otherwise as a new stack. */
    public static void spawn(ServerLevel level, BlockPos pos, String mob, int amount) {
        EntityType<?> type = Text.entity(mob);
        if (type == null || level.getDifficulty() == Difficulty.PEACEFUL && type.getCategory() == MobCategory.MONSTER) return;
        amount = Math.min(amount, Config.general.mobMaxStack);
        for (Entity e : level.getEntities((Entity) null, new net.minecraft.world.phys.AABB(pos).inflate(8),
            e -> e.getType() == type && e.getTags().contains(SPAWNER_TAG))) {
            // Babies, sheared sheep and small slimes don't take new mobs.
            if (!(e instanceof Mob m) || key(m) == null || m.isBaby() || m instanceof Sheep s && s.isSheared()) continue;
            if (m instanceof Slime s && s.getSize() != spawnSize(s)) continue;
            setCount(m, Math.min(Config.general.mobMaxStack, count(m) + amount));
            level.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 10, 0.4, 0.4, 0.4, 0.01);
            return;
        }
        for (int i = 0; i < 40; i++) {
            double x = pos.getX() + 0.5 + (level.random.nextDouble() - level.random.nextDouble()) * 4;
            double y = pos.getY() + level.random.nextInt(3) - 1;
            double z = pos.getZ() + 0.5 + (level.random.nextDouble() - level.random.nextDouble()) * 4;
            if (!level.noCollision(type.getSpawnAABB(x, y, z)) || !groundBelow(level, BlockPos.containing(x, y, z))) continue;
            if (!(type.create(level) instanceof Mob m)) return;
            m.moveTo(x, y, z, level.random.nextFloat() * 360, 0);
            if (m instanceof Slime s) s.setSize(spawnSize(s), true);
            m.addTag(SPAWNER_TAG);
            setCount(m, amount);
            level.addFreshEntity(m);
            level.sendParticles(ParticleTypes.FLAME, x, y + 0.5, z, 10, 0.3, 0.3, 0.3, 0.01);
            return;
        }
    }

    // The smallest magma cubes drop nothing, the smallest slimes are the only ones that do.
    private static int spawnSize(Slime s) {
        return s instanceof MagmaCube ? 2 : 1;
    }

    /** So mobs aren't spawned over the void, while drops into a grinder still work. */
    private static boolean groundBelow(ServerLevel level, BlockPos pos) {
        for (int i = 1; i <= 30; i++) {
            BlockPos below = pos.below(i);
            if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty()) return true;
        }
        return false;
    }

    private static Mob copy(ServerLevel level, Mob m, int n) {
        CompoundTag t = m.saveWithoutId(new CompoundTag());
        t.remove("UUID");
        t.remove("Passengers");
        t.putFloat("Health", m.getMaxHealth());
        t.putShort("DeathTime", (short) 0);
        t.putShort("HurtTime", (short) 0);
        t.putShort("Fire", (short) 0);
        t.putFloat("FallDistance", 0);
        if (!(m.getType().create(level) instanceof Mob c)) return null;
        c.load(t);
        c.removeAttached(count);
        c.setCustomName(null);
        c.setCustomNameVisible(false);
        setCount(c, n);
        level.addFreshEntity(c);
        return c;
    }

    /** Takes one mob off its stack before a player shears, feeds, names or leashes it. */
    public static void splitForUse(ServerPlayer p, ItemStack held, Mob m) {
        int n = count(m);
        if (n <= 1 || !m.isAlive()) return;
        boolean single = held.is(Items.SHEARS) || held.is(Items.NAME_TAG) || held.is(Items.LEAD) || m instanceof Animal a && a.isFood(held);
        if (single && copy(p.serverLevel(), m, n - 1) != null) setCount(m, 1);
    }

    public static void onDeath(Mob m, DamageSource source) {
        if (!(m.level() instanceof ServerLevel level)) return;
        int n = count(m);
        ServerPlayer killer = source.getEntity() instanceof ServerPlayer p ? p : null;
        int extra = 0;
        if (n > 1) {
            // /kill and the void take the whole stack without loot.
            if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                setCount(m, 1);
                return;
            }
            if (killer != null) extra = 2 * SkyData.get(level.getServer()).upgrade(Upgrade.REAPER);
            else if (source.getEntity() == null && Config.general.grinderKillsWholeStack) extra = n - 1;
            extra = Math.min(extra, n - 1);
            int left = n - 1 - extra;
            if (left > 0) copy(level, m, left);
            // A dying slime passes its name on to the small ones, so this has to go.
            setCount(m, 1);
            if (extra > 0) dropExtraLoot(level, m, source, killer, extra);
        }
        if (killer != null) Rewards.onKills(killer, EntityType.getKey(m.getType()).toString(), 1 + extra);
    }

    private static void dropExtraLoot(ServerLevel level, Mob m, DamageSource source, ServerPlayer killer, int kills) {
        if (!level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT) || m.isBaby()) return;
        LootParams.Builder b = new LootParams.Builder(level)
            .withParameter(LootContextParams.THIS_ENTITY, m)
            .withParameter(LootContextParams.ORIGIN, m.position())
            .withParameter(LootContextParams.DAMAGE_SOURCE, source)
            .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, source.getEntity())
            .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, source.getDirectEntity());
        if (killer != null) b.withParameter(LootContextParams.LAST_DAMAGE_PLAYER, killer).withLuck(killer.getLuck());
        LootParams params = b.create(LootContextParamSets.ENTITY);
        LootTable table = level.getServer().reloadableRegistries().getLootTable(m.getLootTable());
        List<ItemStack> drops = new ArrayList<>();
        for (int i = 0; i < Math.min(kills, MAX_LOOT_ROLLS); i++) table.getRandomItems(params, s -> addDrop(drops, s));
        for (ItemStack s : drops) m.spawnAtLocation(s);
        if (killer != null) ExperienceOrb.award(level, m.position(), kills * m.getExperienceReward(level, killer));
    }

    private static void addDrop(List<ItemStack> drops, ItemStack s) {
        for (ItemStack d : drops) {
            if (!ItemStack.isSameItemSameComponents(d, s)) continue;
            int n = Math.min(s.getCount(), d.getMaxStackSize() - d.getCount());
            d.grow(n);
            s.shrink(n);
            if (s.isEmpty()) return;
        }
        if (!s.isEmpty()) drops.add(s.copy());
    }

    /** Zombies turning into drowned and the like keep their stack. */
    public static void onConversion(Mob from, Mob to) {
        int n = count(from);
        if (n <= 1) return;
        to.setCustomName(null);
        to.setCustomNameVisible(false);
        setCount(to, n);
    }
}
