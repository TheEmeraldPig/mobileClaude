package com.theemeraldpig.skyblock;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Every dungeon monster and boss. The kind decides body and moves, the theme decides look, name and effects. */
public class DungeonMob extends Monster {
    public enum Kind {
        BRUTE("Brute", 0.8f, 2f, 30, 5, 0.25, List.of(Attack.SLAM)),
        CRAWLER("Crawler", 0.9f, 0.9f, 16, 3, 0.32, List.of(Attack.DASH)),
        WISP("Wisp", 0.7f, 1.4f, 14, 4, 0.24, List.of(Attack.SHOT)),
        BOSS("Boss", 0.8f, 2.2f, 100, 6, 0.27, List.of());

        final String title;
        final float width, height;
        final double health, damage, speed;
        final List<Attack> attacks;

        Kind(String title, float width, float height, double health, double damage, double speed, List<Attack> attacks) {
            this.title = title;
            this.width = width;
            this.height = height;
            this.health = health;
            this.damage = damage;
            this.speed = speed;
            this.attacks = attacks;
        }
    }

    /** Special moves. Each is announced by a short wind-up, and most by marks on the floor. */
    enum Attack { SHOT, SLAM, VOLLEY, NOVA, RAIN, DASH, SUMMON, PULL, BLINK }

    /** What makes an elite different. */
    enum Affix { SWIFT, ARMORED, VAMPIRIC, VOLATILE, GIANT }

    /** Its own kind of number, so that Guests can tell what players without the mod must not get. */
    public static final EntityDataSerializer<Integer> OURS = EntityDataSerializer.forValueType(ByteBufCodecs.VAR_INT);
    static {
        EntityDataSerializers.registerSerializer(OURS);
    }
    private static final EntityDataAccessor<Integer> THEME = SynchedEntityData.defineId(DungeonMob.class, OURS);
    private static final EntityDataAccessor<Integer> WINDUP = SynchedEntityData.defineId(DungeonMob.class, OURS);
    /** A flag that all entities have and Minecraft doesn't use. Marks our monsters for EntityDataMixin. */
    public static final int MARK = 2;
    final Kind kind;
    private Puppet puppet;
    Affix affix;
    private Attack next;
    private int windup, rest = 40, dashing;
    private boolean enraged;

    public DungeonMob(EntityType<? extends DungeonMob> type, Level level) {
        super(type, level);
        Kind found = Kind.BRUTE;
        for (Kind k : Kind.values()) if (DungeonBlocks.MOBS.get(k) == type) found = k;
        kind = found;
        setSharedFlag(MARK, true);
        // Goals are made before the kind is known.
        if (!level.isClientSide && kind != Kind.WISP) goalSelector.addGoal(2, new MeleeAttackGoal(this, 1, true));
    }

    static AttributeSupplier.Builder attributes(Kind k) {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, k.health).add(Attributes.ATTACK_DAMAGE, k.damage).add(Attributes.MOVEMENT_SPEED, k.speed)
            .add(Attributes.FOLLOW_RANGE, 32).add(Attributes.STEP_HEIGHT, 1).add(Attributes.KNOCKBACK_RESISTANCE, k == Kind.BOSS ? 1 : k == Kind.BRUTE ? 0.5 : 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(THEME, 0);
        b.define(WINDUP, 0);
    }

    public Theme theme() {
        return Theme.values()[Math.floorMod(entityData.get(THEME), Theme.values().length)];
    }

    void theme(Theme t) {
        entityData.set(THEME, t.ordinal());
    }

    public boolean windingUp() {
        return entityData.get(WINDUP) != 0;
    }

    @Override
    public void startSeenByPlayer(ServerPlayer p) {
        super.startSeenByPlayer(p);
        if (Guests.view(p) != Guests.View.PACK) return;
        if (puppet == null) puppet = new Puppet(this);
        puppet.show(p);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer p) {
        super.stopSeenByPlayer(p);
        if (puppet == null) return;
        puppet.hide(p);
        if (puppet.unseen()) puppet = null;
    }

    @Override
    public void tick() {
        super.tick();
        if (puppet != null) puppet.tick();
    }

    /** The theme goes along for Guests. */
    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity entity) {
        return new ClientboundAddEntityPacket(this, entity, theme().ordinal());
    }

    /** The name in chat says what kind of monster it is, which has to be one that everybody knows. */
    @Override
    protected HoverEvent createHoverEvent() {
        return new HoverEvent(HoverEvent.Action.SHOW_ENTITY, new HoverEvent.EntityTooltipInfo(Guests.monster(getType(), theme().ordinal()), getUUID(), getName()));
    }

    @Override
    protected Component getTypeName() {
        Theme t = theme();
        return Component.literal(kind == Kind.BOSS ? t.boss : t.word + " " + kind.title);
    }

    /** Makes this an elite: tougher, with a special trait and better loot. */
    void elite(Affix a) {
        affix = a;
        double health = a == Affix.GIANT ? 3.5 : 2.5;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(getAttributeBaseValue(Attributes.MAX_HEALTH) * health);
        if (a == Affix.SWIFT) getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(getAttributeBaseValue(Attributes.MOVEMENT_SPEED) * 1.4);
        getAttribute(Attributes.SCALE).setBaseValue(a == Affix.GIANT ? 1.6 : 1.25);
        setHealth(getMaxHealth());
        String name = a.name().charAt(0) + a.name().substring(1).toLowerCase(java.util.Locale.ROOT);
        setCustomName(Text.of("§6§l" + name + " " + getTypeName().getString()));
        setCustomNameVisible(true);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        LivingEntity target = getTarget();
        if (target == null || !target.isAlive()) return;
        if (kind == Kind.BOSS && !enraged && getHealth() < getMaxHealth() / 2) {
            enraged = true;
            rest = 0;
            getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(getAttributeBaseValue(Attributes.MOVEMENT_SPEED) * 1.2);
            playSound(SoundEvents.ENDER_DRAGON_GROWL, 1, 1.2f);
            if (target instanceof ServerPlayer p) p.displayClientMessage(Text.of(theme().color + "§l" + getName().getString() + " is enraged!"), true);
        }
        if (dashing > 0) {
            dashing--;
            ((ServerLevel) level()).sendParticles(theme().particle, getX(), getY(0.3), getZ(), 4, 0.3, 0.2, 0.3, 0.02);
            if (getBoundingBox().inflate(0.4).intersects(target.getBoundingBox())) {
                dashing = 0;
                doHurtTarget(target);
            }
        }
        if (windup > 0) {
            getNavigation().stop();
            getLookControl().setLookAt(target, 60, 60);
            if (--windup == 0) {
                entityData.set(WINDUP, 0);
                perform(target);
            }
            return;
        }
        double far = distanceTo(target);
        if (kind == Kind.WISP) keepAway(target, far);
        if (--rest > 0 || far > 24 || !hasLineOfSight(target)) return;
        List<Attack> all = kind == Kind.BOSS ? theme().attacks : kind.attacks;
        next = all.get(random.nextInt(all.size()));
        if (next == Attack.SLAM && far > 6 || next == Attack.DASH && far < 3) return;
        rest = switch (kind) {
            case BOSS -> enraged ? 30 : 60;
            case BRUTE -> 100;
            case CRAWLER -> 60;
            case WISP -> 45;
        };
        windup = kind == Kind.BOSS ? enraged ? 14 : 20 : 15;
        entityData.set(WINDUP, 1);
        // These two show where they are going to land.
        if (next == Attack.SLAM) Attacks.blast(this, position(), kind == Kind.BOSS ? 5 : 3, windup, power(1.5f), theme());
        if (next == Attack.RAIN) {
            for (int i = 0; i < 7; i++) {
                Vec3 at = i == 0 ? target.position() : target.position().add(random.nextInt(13) - 6, 0, random.nextInt(13) - 6);
                Attacks.blast(this, at, 2, windup + 5 + i * 3, power(1.2f), theme());
            }
        }
        playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 0.7f, kind == Kind.BOSS ? 0.7f : 1.5f);
    }

    private float power(float times) {
        return (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * times;
    }

    private void keepAway(LivingEntity target, double far) {
        if (far < 6 && getNavigation().isDone()) {
            Vec3 away = DefaultRandomPos.getPosAway(this, 8, 4, target.position());
            if (away != null) getNavigation().moveTo(away.x, away.y, away.z, 1.2);
        } else if (far > 12 || !hasLineOfSight(target)) getNavigation().moveTo(target, 1);
        else if (far >= 6) getNavigation().stop();
    }

    private void perform(LivingEntity target) {
        Theme t = theme();
        Vec3 from = getEyePosition(), at = target.getBoundingBox().getCenter().subtract(from).normalize();
        switch (next) {
            case SHOT -> Attacks.bolt(this, from, at.scale(0.7), power(1), t);
            case VOLLEY -> Attacks.fan(this, from, at.scale(0.8), 5, 0.25f, power(0.9f), t);
            case NOVA -> Attacks.fan(this, position().add(0, 0.8, 0), new Vec3(0.55, 0, 0), 16, Mth.TWO_PI / 16, power(1), t);
            case DASH -> {
                dashing = 12;
                setDeltaMovement(at.multiply(1, 0, 1).normalize().scale(kind == Kind.BOSS ? 1.7 : 1.1).add(0, 0.25, 0));
                hasImpulse = true;
            }
            case SUMMON -> Dungeon.summon(this, target);
            case PULL -> {
                Relic.push(target, position().subtract(target.position()).multiply(0.25, 0, 0.25).add(0, 0.3, 0));
                Attacks.blast(this, position(), 4.5, 22, power(1.6f), t);
            }
            case BLINK -> {
                Vec3 behind = target.position().subtract(target.getLookAngle().multiply(2.5, 0, 2.5));
                if (level().noCollision(this, getBoundingBox().move(behind.subtract(position())))) teleportTo(behind.x, behind.y, behind.z);
                Attacks.blast(this, position(), 3.5, 14, power(1.4f), t);
            }
            default -> {}
        }
        playSound(next == Attack.SLAM ? SoundEvents.MACE_SMASH_GROUND : SoundEvents.EVOKER_CAST_SPELL, 0.8f, 0.8f);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (!super.doHurtTarget(target)) return false;
        if (target instanceof LivingEntity e && random.nextInt(kind == Kind.CRAWLER || kind == Kind.BOSS ? 2 : 4) == 0) theme().afflict(e);
        if (affix == Affix.VAMPIRIC) heal(getMaxHealth() * 0.1f);
        return true;
    }

    @Override
    public void die(DamageSource source) {
        if (affix == Affix.VOLATILE && !dead && !level().isClientSide) Attacks.blast(this, position(), 4, 18, power(2), theme());
        super.die(source);
    }

    @Override
    public boolean fireImmune() {
        return theme() == Theme.INFERNO || super.fireImmune();
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return switch (kind) {
            case BRUTE, BOSS -> SoundEvents.ZOGLIN_AMBIENT;
            case CRAWLER -> SoundEvents.SPIDER_AMBIENT;
            case WISP -> SoundEvents.VEX_AMBIENT;
        };
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return kind == Kind.WISP ? SoundEvents.VEX_HURT : kind == Kind.CRAWLER ? SoundEvents.SPIDER_HURT : SoundEvents.ZOGLIN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return kind == Kind.WISP ? SoundEvents.VEX_DEATH : kind == Kind.CRAWLER ? SoundEvents.SPIDER_DEATH : SoundEvents.ZOGLIN_DEATH;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putInt("Theme", theme().ordinal());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        entityData.set(THEME, t.getInt("Theme"));
    }
}
