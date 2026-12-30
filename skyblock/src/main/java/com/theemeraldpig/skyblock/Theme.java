package com.theemeraldpig.skyblock;

import com.theemeraldpig.skyblock.DungeonMob.Attack;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The kinds of dungeon, with their look, monsters, boss and gear. Names are saved in items: never rename or reorder. */
public enum Theme {
    CRYPT("§7", "Forgotten Crypt", "Grave", "Bone Tyrant", 1, 0x8FF0A8, ParticleTypes.SOUL, MobEffects.WEAKNESS, Leveling.Stat.STRENGTH,
        "You heal for 10% of the damage you deal", "weakens", Blocks.BONE_BLOCK, List.of(Attack.VOLLEY, Attack.SUMMON, Attack.SLAM), EntityType.SKELETON),
    FROST("§b", "Frozen Keep", "Frost", "Frost Warden", 8, 0xD8FBFF, ParticleTypes.SNOWFLAKE, MobEffects.MOVEMENT_SLOWDOWN, Leveling.Stat.TOUGHNESS,
        "Every hit slows your target", "slows", Blocks.PACKED_ICE, List.of(Attack.RAIN, Attack.NOVA, Attack.SLAM), EntityType.STRAY),
    OVERGROWN("§2", "Overgrown Hive", "Thorn", "Rot Mother", 15, 0xB4F04A, ParticleTypes.ITEM_SLIME, MobEffects.POISON, Leveling.Stat.VITALITY,
        "Attackers take 30% of their damage back", "poisons", Blocks.MOSS_BLOCK, List.of(Attack.SUMMON, Attack.RAIN, Attack.DASH), EntityType.CAVE_SPIDER),
    INFERNO("§c", "Ember Forge", "Ember", "Ember Lord", 25, 0xFF8C2A, ParticleTypes.FLAME, null, Leveling.Stat.FEROCITY,
        "Every hit sets your target on fire", "burns", Blocks.MAGMA_BLOCK, List.of(Attack.DASH, Attack.RAIN, Attack.NOVA), EntityType.BLAZE),
    VOID("§5", "Void Citadel", "Void", "Void Monarch", 40, 0xD070FF, ParticleTypes.REVERSE_PORTAL, MobEffects.WITHER, Leveling.Stat.PRECISION,
        "15% chance to dodge any hit", "withers", Blocks.CRYING_OBSIDIAN, List.of(Attack.PULL, Attack.BLINK, Attack.VOLLEY, Attack.NOVA), EntityType.WITHER_SKELETON);

    final String color, title, word, boss, set, effectWord;
    final int level, rgb;
    final ParticleOptions particle;
    final Leveling.Stat stat;
    final Block accent;
    final List<Attack> attacks;
    final EntityType<? extends Mob> guest;
    private final Holder<MobEffect> effect;

    Theme(String color, String title, String word, String boss, int level, int rgb, ParticleOptions particle, Holder<MobEffect> effect, Leveling.Stat stat,
          String set, String effectWord, Block accent, List<Attack> attacks, EntityType<? extends Mob> guest) {
        this.color = color;
        this.title = title;
        this.word = word;
        this.boss = boss;
        this.level = level;
        this.rgb = rgb;
        this.particle = particle;
        this.effect = effect;
        this.stat = stat;
        this.set = set;
        this.effectWord = effectWord;
        this.accent = accent;
        this.attacks = attacks;
        this.guest = guest;
    }

    String id() { return name().toLowerCase(Locale.ROOT); }

    static Theme byId(String id) {
        for (Theme t : values()) if (t.id().equals(id)) return t;
        return null;
    }

    /** What a hit of this theme does: slows, burns and so on. */
    void afflict(LivingEntity target) {
        if (effect == null) target.igniteForSeconds(3);
        else target.addEffect(new MobEffectInstance(effect, 60, this == FROST ? 1 : 0));
    }
}
