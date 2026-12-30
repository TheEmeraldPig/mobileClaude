package com.theemeraldpig.skyblock;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.WolfVariants;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

/** Items with a right-click power. Names are saved in items, so never rename one. Each needs its own base item for the cooldown. */
public enum Relic {
    FEATHER("§fCloud Feather", Items.FEATHER, 3, Map.of(), "Leap high and float down"),
    HOME("§aHome Stone", Items.RECOVERY_COMPASS, 10, Map.of(), "Return to your island"),
    HEART("§dHealing Tear", Items.GHAST_TEAR, 25, Map.of(), "Heals 4 hearts"),
    DAGGER("§5Shadowstep Dagger", Items.DIAMOND_SWORD, 4, Map.of(Enchantments.SHARPNESS, 3, Enchantments.UNBREAKING, 3), "Dash forward"),
    STAFF("§eStorm Staff", Items.LIGHTNING_ROD, 6, Map.of(), "Shocks every monster", "within 7 blocks"),
    WHISTLE("§8Shadow Whistle", Items.ECHO_SHARD, 90, Map.of(), "Three shadow wolves fight", "for you for a minute"),
    BLADE("§6§lMonarch's Blade", Items.NETHERITE_SWORD, 5, Map.of(Enchantments.SHARPNESS, 7, Enchantments.LOOTING, 4, Enchantments.UNBREAKING, 5),
        "A slash that cuts every", "monster within 6 blocks", "§8Only found in A and S gates");

    static final String SHADOW_TAG = "ssb_shadow";
    private final String title;
    private final Item item;
    private final int cooldown;
    private final Map<ResourceKey<Enchantment>, Integer> enchants;
    private final String[] about;

    Relic(String title, Item item, int cooldown, Map<ResourceKey<Enchantment>, Integer> enchants, String... about) {
        this.title = title;
        this.item = item;
        this.cooldown = cooldown;
        this.enchants = enchants;
        this.about = about;
    }

    static Relic byId(String id) {
        for (Relic r : values()) if (r.name().toLowerCase(Locale.ROOT).equals(id)) return r;
        return null;
    }

    ItemStack stack(RegistryAccess registries) {
        ItemStack s = Text.tag(new ItemStack(item), "relic", name().toLowerCase(Locale.ROOT));
        Text.dress(s, title, "§6Relic §8- right-click:");
        for (String l : about) Text.dress(s, null, "§7" + l);
        var all = registries.registryOrThrow(Registries.ENCHANTMENT);
        enchants.forEach((e, l) -> s.enchant(all.getHolderOrThrow(e), l));
        return Text.glint(Text.dress(s, null, "§8Cooldown " + cooldown + "s"));
    }

    void use(ServerPlayer p) {
        if (p.getCooldowns().isOnCooldown(item)) return;
        int mind = Leveling.Stat.INTELLIGENCE.of(p);
        float power = 1 + 0.03f * mind;
        ServerLevel level = p.serverLevel();
        p.getCooldowns().addCooldown(item, (int) (cooldown * 20 * haste(mind)));
        PlayerData.of(p).count(p, "relics", 1);
        switch (this) {
            case FEATHER -> {
                push(p, p.getLookAngle().multiply(0.7, 0, 0.7).add(0, 1, 0));
                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, false, false));
            }
            case HOME -> Island.goHome(p);
            case HEART -> p.heal(8 * power);
            case DAGGER -> push(p, p.getLookAngle().multiply(1.8, 0.6, 1.8).add(0, 0.2, 0));
            case STAFF -> strike(p, level, 7, 8 * power, true);
            case BLADE -> strike(p, level, 6, 16 * power, false);
            case WHISTLE -> {
                for (int i = 0; i < 3; i++) {
                    Wolf w = EntityType.WOLF.spawn(level, p.blockPosition(), MobSpawnType.MOB_SUMMONED);
                    if (w == null) continue;
                    w.setAge(0);
                    w.tame(p);
                    w.setVariant(level.registryAccess().registryOrThrow(Registries.WOLF_VARIANT).getHolderOrThrow(WolfVariants.BLACK));
                    w.addTag(SHADOW_TAG);
                    w.setCustomName(Text.of("§8Shadow"));
                    w.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40 * power);
                    w.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(6 * power);
                    w.setHealth(w.getMaxHealth());
                }
            }
        }
        level.sendParticles(ParticleTypes.SOUL, p.getX(), p.getY(0.5), p.getZ(), 20, 0.4, 0.5, 0.4, 0.03);
        Sounds.play(p, SoundEvents.EVOKER_CAST_SPELL, 0.6f, 1.3f);
    }

    /** Gear and blessings can take Intelligence past the cap for points. */
    static double haste(int mind) {
        return Math.max(0.35, 1 - 0.01 * mind);
    }

    static void push(LivingEntity e, Vec3 v) {
        e.setDeltaMovement(v);
        e.hasImpulse = true;
        if (e instanceof ServerPlayer p) p.connection.send(new ClientboundSetEntityMotionPacket(p));
    }

    private static void strike(ServerPlayer p, ServerLevel level, double radius, float damage, boolean storm) {
        List<LivingEntity> hit = level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius), e -> e instanceof Enemy && e.isAlive());
        for (LivingEntity e : hit) {
            e.hurt(level.damageSources().playerAttack(p), damage);
            level.sendParticles(storm ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.SWEEP_ATTACK, e.getX(), e.getY(0.5), e.getZ(), storm ? 25 : 2, 0.4, 0.6, 0.4, 0.1);
        }
    }

    /** Once a second near each player: sends shadows away when their minute is over. */
    static void tick(ServerPlayer p) {
        p.serverLevel().getEntitiesOfClass(Wolf.class, p.getBoundingBox().inflate(64), w -> w.tickCount > 1200 && w.getTags().contains(SHADOW_TAG)).forEach(Wolf::discard);
    }
}
