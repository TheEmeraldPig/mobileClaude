package com.theemeraldpig.skyblock;

import com.theemeraldpig.skyblock.mixin.AttackChargeAccessor;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Fills the attack charge at once. Game and screen each keep their own charge, so the client is told too. */
public record Recharge() implements CustomPacketPayload {
    public static final Type<Recharge> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SkyblockMod.ID, "recharge"));
    private static final StreamCodec<RegistryFriendlyByteBuf, Recharge> CODEC = StreamCodec.unit(new Recharge());

    static void init() {
        PayloadTypeRegistry.playS2C().register(TYPE, CODEC);
    }

    static void give(ServerPlayer p) {
        // The arm swing arrives just after the hit and empties the charge again, hence the second time.
        SkyblockMod.later(() -> {
            now(p);
            SkyblockMod.later(() -> now(p));
        });
    }

    private static void now(ServerPlayer p) {
        fill(p);
        if (ServerPlayNetworking.canSend(p, TYPE)) ServerPlayNetworking.send(p, new Recharge());
    }

    /** More than any weapon needs to be fully charged. */
    public static void fill(LivingEntity e) {
        ((AttackChargeAccessor) e).soloskyblock$setAttackCharge(200);
    }

    @Override
    public Type<Recharge> type() {
        return TYPE;
    }
}
