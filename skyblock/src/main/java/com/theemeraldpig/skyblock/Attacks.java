package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Magic bolts and marked blasts made of particles, for monsters and for players' weapons. */
final class Attacks {
    /** Each runs once a tick until it returns false. */
    private static final List<BooleanSupplier> LIVE = new ArrayList<>();

    private Attacks() {}

    static void tick() {
        // Bolts can start new things while they run.
        for (BooleanSupplier a : List.copyOf(LIVE)) if (!a.getAsBoolean()) LIVE.remove(a);
    }

    static void clear() {
        LIVE.clear();
    }

    /** Players hit monsters and everyone else hits players. */
    static List<LivingEntity> targets(LivingEntity owner, AABB box) {
        return owner.level().getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && (owner instanceof Player ? e instanceof Enemy
            : e instanceof Player p && !p.getAbilities().invulnerable));
    }

    static boolean hit(LivingEntity owner, LivingEntity target, float damage, Theme theme) {
        DamageSource source = owner instanceof Player p ? owner.damageSources().playerAttack(p) : owner.damageSources().mobAttack(owner);
        if (!target.hurt(source, damage)) return false;
        if (theme != null) theme.afflict(target);
        return true;
    }

    private static DustParticleOptions dust(Theme t, float size) {
        return new DustParticleOptions(Vec3.fromRGB24(t.rgb).toVector3f(), size);
    }

    static void bolt(LivingEntity owner, Vec3 from, Vec3 speed, float damage, Theme theme) {
        ServerLevel level = (ServerLevel) owner.level();
        Vec3[] at = {from};
        int[] life = {50};
        LIVE.add(() -> {
            if (owner.isRemoved() || owner.level() != level || --life[0] < 0) return false;
            for (int i = 0; i < 2; i++) {
                at[0] = at[0].add(speed.scale(0.5));
                BlockPos in = BlockPos.containing(at[0]);
                boolean wall = !level.getBlockState(in).getCollisionShape(level, in).isEmpty();
                List<LivingEntity> hit = targets(owner, AABB.ofSize(at[0], 0.7, 0.7, 0.7));
                level.sendParticles(dust(theme, 1.3f), at[0].x, at[0].y, at[0].z, 3, 0.08, 0.08, 0.08, 0);
                if (!wall && hit.isEmpty()) continue;
                if (!hit.isEmpty()) hit(owner, hit.get(0), damage, theme);
                level.sendParticles(theme.particle, at[0].x, at[0].y, at[0].z, 10, 0.2, 0.2, 0.2, 0.05);
                return false;
            }
            return true;
        });
    }

    /** Several bolts side by side, or all around. */
    static void fan(LivingEntity owner, Vec3 from, Vec3 speed, int n, float angle, float damage, Theme theme) {
        for (int i = 0; i < n; i++) bolt(owner, from, speed.yRot((i - (n - 1) / 2f) * angle), damage, theme);
    }

    /** Marks a circle on the floor and hits everything in it when the time is up. */
    static void blast(LivingEntity owner, Vec3 center, double radius, int delay, float damage, Theme theme) {
        ServerLevel level = (ServerLevel) owner.level();
        int[] left = {delay};
        LIVE.add(() -> {
            if (owner.isRemoved() || owner.level() != level) return false;
            if (left[0]-- > 0) {
                int n = (int) (radius * 7);
                if (left[0] % 3 == 0) for (int i = 0; i < n; i++) {
                    double a = Mth.TWO_PI * i / n, r = i % 3 == 0 ? radius * (1 - left[0] / (double) delay) : radius;
                    level.sendParticles(dust(theme, 1), center.x + Math.cos(a) * r, center.y + 0.15, center.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
                }
                return true;
            }
            for (LivingEntity e : targets(owner, AABB.ofSize(center, 2 * radius, 5, 2 * radius))) {
                if (e.position().subtract(center).horizontalDistance() <= radius + 0.3 && hit(owner, e, damage, theme)) Relic.push(e, e.getDeltaMovement().add(0, 0.35, 0));
            }
            level.sendParticles(theme.particle, center.x, center.y + 0.3, center.z, (int) (radius * 14), radius / 2, 0.3, radius / 2, 0.06);
            level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y + 0.5, center.z, (int) radius, radius / 3, 0.1, radius / 3, 0);
            level.playSound(null, BlockPos.containing(center), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.5f, 1.3f);
            return false;
        });
    }
}
