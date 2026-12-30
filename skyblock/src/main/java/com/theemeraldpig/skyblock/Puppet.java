package com.theemeraldpig.skyblock;

import com.mojang.math.Transformation;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A dungeon monster for players who have only the resource pack: its parts are items that ride an animal nobody sees.
 * They exist only in packets. Pivots and movement follow DungeonModels.
 */
final class Puppet {
    private final DungeonMob mob;
    private final Map<String, Display.ItemDisplay> parts = new LinkedHashMap<>();
    private final Set<ServerPlayer> viewers = new LinkedHashSet<>();
    private boolean red;

    Puppet(DungeonMob mob) {
        this.mob = mob;
        String[] names = switch (mob.kind) {
            case BRUTE -> new String[] {"head", "body", "right_arm", "left_arm", "right_leg", "left_leg"};
            case BOSS -> new String[] {"head", "body", "right_arm", "left_arm", "right_leg", "left_leg", "cape"};
            case CRAWLER -> new String[] {"head", "body", "legs_a", "legs_b"};
            case WISP -> new String[] {"head", "robe", "ring"};
        };
        for (String n : names) parts.put(n, new Display.ItemDisplay(EntityType.ITEM_DISPLAY, mob.level()));
        parts.values().forEach(d -> d.setTransformationInterpolationDuration(3));
        paint();
        pose();
    }

    boolean unseen() {
        return viewers.isEmpty();
    }

    void show(ServerPlayer p) {
        viewers.add(p);
        IntArrayList ids = new IntArrayList();
        for (Display.ItemDisplay d : parts.values()) {
            p.connection.send(new ClientboundAddEntityPacket(d.getId(), d.getUUID(), mob.getX(), mob.getY(), mob.getZ(), 0, 0, d.getType(), 0, Vec3.ZERO, 0));
            var values = d.getEntityData().getNonDefaultValues();
            if (values != null) p.connection.send(new ClientboundSetEntityDataPacket(d.getId(), values));
            ids.add(d.getId());
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(mob.getId());
        buf.writeVarIntArray(ids.toIntArray());
        p.connection.send(ClientboundSetPassengersPacket.STREAM_CODEC.decode(buf));
    }

    void hide(ServerPlayer p) {
        if (viewers.remove(p)) p.connection.send(new ClientboundRemoveEntitiesPacket(parts.values().stream().mapToInt(Display::getId).toArray()));
    }

    void tick() {
        if (mob.tickCount % 2 != 0) return;
        if (red != mob.hurtTime > 0) paint();
        pose();
        List<Packet<?>> changes = new ArrayList<>();
        for (Display.ItemDisplay d : parts.values()) {
            var values = d.getEntityData().packDirty();
            if (values != null) changes.add(new ClientboundSetEntityDataPacket(d.getId(), values));
        }
        for (ServerPlayer p : viewers) changes.forEach(p.connection::send);
    }

    private void paint() {
        red = mob.hurtTime > 0;
        parts.forEach((name, d) -> {
            ItemStack s = new ItemStack(Items.LEATHER_HORSE_ARMOR);
            s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(Guests.number("mob/" + name(mob) + "_" + name)));
            s.set(DataComponents.DYED_COLOR, new DyedItemColor(red ? 0xFF7070 : 0xFFFFFF, false));
            d.setItemStack(s);
        });
    }

    static String name(DungeonMob m) {
        return m.kind.name().toLowerCase(java.util.Locale.ROOT) + "_" + m.theme().id();
    }

    private void pose() {
        // The animal is invisible and so is its name.
        Display.ItemDisplay top = parts.get("head");
        top.setCustomName(mob.getCustomName());
        top.setCustomNameVisible(mob.isCustomNameVisible());
        float walk = mob.walkAnimation.position(), speed = Math.min(1, mob.walkAnimation.speed()), age = mob.tickCount, up = mob.windingUp() ? 1 : 0;
        float swing = Mth.cos(walk * 0.66f) * speed, hit = Mth.sin(mob.getAttackAnim(1) * Mth.PI), idle = 0.08f + Mth.cos(age * 0.07f) * 0.04f;
        float yaw = Mth.wrapDegrees(mob.yHeadRot - mob.yBodyRot) * Mth.DEG_TO_RAD, pitch = mob.getXRot() * Mth.DEG_TO_RAD;
        switch (mob.kind) {
            case WISP -> {
                float y = 8 + Mth.sin(age * 0.1f) * 2;
                part("head", 0, y, 0, 0, yaw, 0);
                part("robe", 0, y, 0, 0.15f + Mth.sin(age * 0.08f) * 0.1f, yaw, 0);
                part("ring", 0, y - 4, 0, 0, age * (up > 0 ? 0.5f : 0.08f), 0);
            }
            case CRAWLER -> {
                part("head", 0, 16, -6, pitch - 0.5f * hit, yaw, 0);
                part("body", 0, 16, 0, -0.25f * up, 0, 0);
                float step = Mth.cos(walk * 1.2f) * speed;
                part("legs_a", 0, 16, step * 2.5f, 0, step * 0.15f, 0);
                part("legs_b", 0, 16, -step * 2.5f, 0, -step * 0.15f, 0);
            }
            default -> {
                part("head", 0, 2, -1, pitch, yaw, 0);
                part("body", 0, 2, 0, 0, 0, 0);
                part("right_arm", -6, 4, 0, -swing * 0.8f - hit * 1.8f - up * 2.6f, 0, idle);
                part("left_arm", 6, 4, 0, swing * 0.8f - up * 2.6f, 0, -idle);
                part("right_leg", -3, 14, 0, swing, 0, 0);
                part("left_leg", 3, 14, 0, -swing, 0, 0);
                if (parts.containsKey("cape")) part("cape", 0, 2, 3.6f, 0.15f + speed * 0.6f + Mth.sin(age * 0.06f) * 0.05f, 0, 0);
            }
        }
    }

    /** Places a part. The numbers mean the same as in DungeonModels: y points down from 24 above the feet, and the front is at -z. */
    private void part(String name, float x, float y, float z, float rx, float ry, float rz) {
        float scale = mob.getScale();
        // Riders sit on top of the animal, and everything is counted from there.
        double seat = Guests.host(mob.kind).getDimensions().attachments().get(EntityAttachment.PASSENGER, 0, 0).y * scale;
        Matrix4f m = new Matrix4f().translate(0, (float) -seat, 0);
        // Monsters fall over when they die.
        m.rotateY((180 - mob.yBodyRot) * Mth.DEG_TO_RAD).rotateY(Mth.PI);
        if (mob.deathTime > 0) m.rotateZ(Math.min(1, mob.deathTime / 15f) * Mth.HALF_PI);
        m.scale(scale).translate(x / 16, (24 - y) / 16, -z / 16);
        m.rotate(new Quaternionf().rotationZYX(-rz, -ry, rx));
        Display.ItemDisplay d = parts.get(name);
        d.setTransformation(new Transformation(m.getTranslation(new Vector3f()), m.getUnnormalizedRotation(new Quaternionf()), new Vector3f(scale), null));
        // A new number makes the client start gliding to the new pose.
        d.setTransformationInterpolationDelay(mob.tickCount / 2 % 2 == 0 ? 0 : -1);
    }
}
