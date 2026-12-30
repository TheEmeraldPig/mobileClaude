package com.theemeraldpig.skyblock;

import com.theemeraldpig.skyblock.Leveling.Stat;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** What stats, gear sets and blessings do in a fight. */
public final class Combat {
    private static boolean thorns;

    private Combat() {}

    static void init() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) -> {
            if (!(victim instanceof ServerPlayer p) || !(source.getEntity() instanceof LivingEntity) || !Gear.fullSet(p, Theme.VOID) || p.getRandom().nextInt(100) >= 15) return true;
            p.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY(0.5), p.getZ(), 20, 0.3, 0.5, 0.3, 0.05);
            return false;
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, base, taken, blocked) -> {
            if (victim instanceof ServerPlayer p) {
                if (!thorns && source.getEntity() instanceof LivingEntity e && e != p && Gear.fullSet(p, Theme.OVERGROWN)) {
                    thorns = true;
                    e.hurt(p.damageSources().thorns(p), base * 0.3f);
                    thorns = false;
                }
            } else if (source.getEntity() instanceof ServerPlayer p) {
                leech(p, taken);
                if (Gear.fullSet(p, Theme.FROST)) Theme.FROST.afflict(victim);
                if (Gear.fullSet(p, Theme.INFERNO)) Theme.INFERNO.afflict(victim);
                Theme weapon = Theme.byId(Text.tag(p.getMainHandItem(), "theme"));
                if (weapon != null && p.getRandom().nextInt(4) == 0) weapon.afflict(victim);
            }
        });
    }

    private static void leech(ServerPlayer p, float taken) {
        double part = (Gear.fullSet(p, Theme.CRYPT) ? 0.1 : 0) + 0.08 * Dungeon.blessings(p, Blessing.LEECH);
        if (part > 0) p.heal((float) Math.min(4, taken * part));
    }

    /** Called for every hit on the server; returns the new damage. */
    public static float modify(LivingEntity victim, DamageSource source, float amount) {
        if (victim.level().isClientSide || amount <= 0 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
        if (source.getEntity() instanceof ServerPlayer p && p != victim) {
            if (victim.invulnerableTime <= 10 && p.getRandom().nextDouble() < 0.005 * Stat.PRECISION.of(p)) {
                amount *= 1.5f + 0.015f * Stat.FEROCITY.of(p);
                p.serverLevel().sendParticles(ParticleTypes.ENCHANTED_HIT, victim.getX(), victim.getY(0.7), victim.getZ(), 15, 0.3, 0.3, 0.3, 0.3);
            }
            if (victim.getHealth() < victim.getMaxHealth() * 0.35) amount *= 1 + 0.3f * Dungeon.blessings(p, Blessing.EXECUTIONER);
            if (victim instanceof DungeonMob m && m.affix == DungeonMob.Affix.ARMORED) amount *= 0.65f;
        }
        if (victim instanceof ServerPlayer p) amount *= 1 - (float) Math.min(0.6, 0.005 * Stat.TOUGHNESS.of(p));
        return amount;
    }
}
