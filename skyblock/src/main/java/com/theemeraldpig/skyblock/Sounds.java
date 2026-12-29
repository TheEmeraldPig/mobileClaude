package com.theemeraldpig.skyblock;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

public final class Sounds {
    private Sounds() {}

    public static void play(ServerPlayer p, SoundEvent s, float volume, float pitch) {
        p.playNotifySound(s, SoundSource.MASTER, volume, pitch);
    }

    public static void click(ServerPlayer p) { play(p, SoundEvents.UI_BUTTON_CLICK.value(), 0.3f, 1.2f); }
    public static void tick(ServerPlayer p) { play(p, SoundEvents.NOTE_BLOCK_HAT.value(), 0.5f, 1.4f); }
    public static void coin(ServerPlayer p) { play(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.5f, 1.2f); }
    public static void no(ServerPlayer p) { play(p, SoundEvents.VILLAGER_NO, 0.6f, 1f); }
    public static void levelUp(ServerPlayer p) { play(p, SoundEvents.PLAYER_LEVELUP, 0.7f, 1.2f); }
}
