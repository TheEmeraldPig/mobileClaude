package com.theemeraldpig.skyblock;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The Island Guide's menu: an island of real blocks that spins in front of the player, with what comes with it, in an empty place far from everything.
 * Only that player sees it, and it exists only in packets, so it works without the mod. Scrolling changes the island.
 */
final class Projection {
    private static final Map<UUID, Projection> OPEN = new HashMap<>();
    private static final int TURN = 20;
    /** The empty places, one for each player, in a row in the dimension of the hub where nothing else is. */
    private static final int FAR = -20_000, APART = 1_000;
    private static final float SIZE = 2;

    private final ServerPlayer p;
    private final Vec3 middle, start;
    private final Object level;
    private final ServerLevel fromLevel;
    private final Vec3 from;
    private final float fromYaw, fromPitch;
    private final int place;
    private final List<Display> spinning = new ArrayList<>(), all = new ArrayList<>();
    private Display.TextDisplay text;
    private int index, slot, opened, swung = -99;
    private boolean sure;
    private float yaw;

    private Projection(ServerPlayer p, ServerLevel level, int place) {
        this.p = p;
        this.level = level;
        this.place = place;
        fromLevel = p.serverLevel();
        from = p.position();
        fromYaw = p.getYRot();
        fromPitch = p.getXRot();
        start = new Vec3(FAR - place * APART + 0.5, 100, 0.5);
        middle = start.add(0, 1.62 - 0.55 * SIZE, -3.6 * SIZE);
        slot = p.getInventory().selected;
        opened = p.server.getTickCount();
    }

    static boolean has(java.util.UUID id) {
        return OPEN.containsKey(id);
    }

    static void open(ServerPlayer p) {
        close(p.getUUID());
        ServerLevel level = p.server.getLevel(Hub.DIMENSION);
        if (level == null || Dungeon.inside(p)) {
            Text.send(p, "§cYou can't look at islands here.");
            return;
        }
        p.closeContainer();
        int place = 0;
        while (taken(place)) place++;
        Projection x = new Projection(p, level, place);
        OPEN.put(p.getUUID(), x);
        // Something to stand on that can't be seen.
        for (BlockPos b : BlockPos.betweenClosed(BlockPos.containing(x.start).offset(-1, -1, -1), BlockPos.containing(x.start).offset(1, -1, 1))) level.setBlockAndUpdate(b, Blocks.BARRIER.defaultBlockState());
        p.stopRiding();
        p.teleportTo(level, x.start.x, x.start.y, x.start.z, 180, 0);
        p.setDeltaMovement(0, 0, 0);
        p.resetFallDistance();
        x.show();
        p.displayClientMessage(Text.of("§eScroll§7: next island   §eLeft-click§7: choose   §eSneak§7: go back"), true);
    }

    private static boolean taken(int place) {
        return OPEN.values().stream().anyMatch(x -> x.place == place);
    }

    /** Takes the player back to where they were, unless something else has moved them already. */
    private void back() {
        if (p.level() != level || !p.isAlive() || p.position().distanceTo(start) > 60) return;
        p.teleportTo(fromLevel, from.x, from.y, from.z, fromYaw, fromPitch);
        p.setDeltaMovement(0, 0, 0);
        p.resetFallDistance();
    }

    static void close(UUID id) {
        Projection x = OPEN.remove(id);
        if (x == null || x.p.hasDisconnected()) return;
        x.hide();
        x.back();
    }

    static void forget() {
        OPEN.clear();
    }

    private IslandType type() {
        return index == 0 ? null : IslandType.values()[index - 1];
    }

    // ---- What is shown ----
    private void hide() {
        p.connection.send(new ClientboundRemoveEntitiesPacket(all.stream().mapToInt(Display::getId).toArray()));
        all.clear();
        spinning.clear();
    }

    private void show() {
        List<Display> old = new ArrayList<>(all);
        all.clear();
        spinning.clear();
        Nature plan = IslandType.plan(type());
        float scale = SIZE / 8;
        plan.blocks.forEach((at, s) -> {
            boolean hidden = true;
            for (Direction d : Direction.values()) hidden &= plan.blocks.getOrDefault(at.relative(d), Blocks.AIR.defaultBlockState()).canOcclude();
            if (!hidden) block(s, new Vector3f(at.getX() - 0.5f, at.getY() - 1.5f, at.getZ() - 0.5f).mul(scale), new Vector3f(scale));
        });
        block(Blocks.CHEST.defaultBlockState(), new Vector3f(-4.5f, plan.top(-4, 0) - 0.5f, -0.5f).mul(scale), new Vector3f(scale));
        // The light that it seems to come from.
        block(Blocks.SEA_LANTERN.defaultBlockState(), new Vector3f(-0.35f, -1.75f, -0.35f).mul(SIZE), new Vector3f(0.7f, 0.03f, 0.7f).mul(SIZE));
        block(Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(), new Vector3f(-0.6f, -1.73f, -0.6f).mul(SIZE), new Vector3f(1.2f, 0.04f, 1.2f).mul(SIZE));
        Vec3 look = middle.subtract(start).multiply(1, 0, 1).normalize(), right = new Vec3(-look.z, 0, look.x);
        text = new Display.TextDisplay(EntityType.TEXT_DISPLAY, p.level());
        text.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        text.setBackgroundColor(0xB0101828);
        text.setLineWidth(400);
        write();
        add(text, middle.add(right.scale(-2.55 * SIZE)).add(look.scale(-0.4 * SIZE)).add(0, -0.35 * SIZE, 0), new Vector3f(), new Vector3f(0.42f * SIZE));
        ItemStack[] items = IslandType.chest(type());
        int row = Math.min(items.length, 6);
        for (int i = 0; i < row; i++) {
            Display.ItemDisplay d = new Display.ItemDisplay(EntityType.ITEM_DISPLAY, p.level());
            d.setItemStack(items[i]);
            d.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
            add(d, middle.add(right.scale((-2.55 + (i - (row - 1) / 2.0) * 0.33) * SIZE)).add(look.scale(-0.4 * SIZE)).add(0, -0.62 * SIZE, 0), new Vector3f(), new Vector3f(0.28f * SIZE));
        }
        List<Packet<? super ClientGamePacketListener>> packets = new ArrayList<>();
        for (Display d : all) {
            d.setBrightnessOverride(Brightness.FULL_BRIGHT);
            packets.add(new ClientboundAddEntityPacket(d.getId(), d.getUUID(), d.getX(), d.getY(), d.getZ(), 0, spinning.contains(d) ? yaw : 0, d.getType(), 0, Vec3.ZERO, 0));
            var values = d.getEntityData().getNonDefaultValues();
            if (values != null) packets.add(new ClientboundSetEntityDataPacket(d.getId(), values));
        }
        // The old one goes in the same moment.
        if (!old.isEmpty()) packets.add(new ClientboundRemoveEntitiesPacket(old.stream().mapToInt(Display::getId).toArray()));
        for (int i = 0; i < packets.size(); i += 2000) p.connection.send(new ClientboundBundlePacket(packets.subList(i, Math.min(packets.size(), i + 2000))));
        p.playNotifySound(net.minecraft.sounds.SoundEvents.BEACON_POWER_SELECT, net.minecraft.sounds.SoundSource.PLAYERS, 0.3f, 1.8f);
    }

    private void block(BlockState s, Vector3f at, Vector3f scale) {
        // Liquids can't be shown this way.
        if (!s.getFluidState().isEmpty()) s = (s.is(Blocks.LAVA) ? Blocks.SHROOMLIGHT : Blocks.LIGHT_BLUE_STAINED_GLASS).defaultBlockState();
        Display.BlockDisplay d = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, p.level());
        d.setBlockState(s);
        d.setPosRotInterpolationDuration(TURN + 1);
        spinning.add(d);
        add(d, middle, at, scale);
    }

    private void add(Display d, Vec3 at, Vector3f move, Vector3f scale) {
        d.setPos(at.x, at.y, at.z);
        d.setTransformation(new Transformation(move, new Quaternionf(), scale, new Quaternionf()));
        all.add(d);
    }

    private void write() {
        IslandType t = type();
        boolean mine = t == null || Islands.of(p).types.containsKey(t.id());
        StringBuilder b = new StringBuilder(t == null ? "§a§lYour Island" : t.title).append("\n§7").append(t == null ? "Where everything started" : t.about);
        if (t != null) b.append("\n§7A new island beside yours,\n§7in your own world");
        b.append("\n\n§fIn the chest:");
        for (ItemStack s : IslandType.chest(t)) b.append("\n§7").append(s.getCount()).append("x §f").append(s.getHoverName().getString());
        b.append("\n\n").append(mine ? "§a§lYours §7- §eleft-click to go there" : "§7Price: " + Currency.GEMS.text(t.price()) + " §7(you have " + Text.number(PlayerData.of(p).gems) + ")");
        if (!mine) b.append(sure ? "\n§a§lClick again to buy it" : "\n§eLeft-click to buy");
        b.append("\n§7").append(index + 1).append(" of ").append(IslandType.values().length + 1).append(" - scroll for more, sneak to close");
        text.setText(Text.of(b.toString()));
    }

    // ---- What the player does ----
    static void tick(ServerPlayer p) {
        Projection x = OPEN.get(p.getUUID());
        if (x != null) x.tick();
    }

    private void tick() {
        int now = p.server.getTickCount();
        if (p.level() != level || !p.isAlive() || p.containerMenu != p.inventoryMenu || p.position().distanceTo(start) > 5 || p.isShiftKeyDown() && now - opened > 10) {
            OPEN.remove(p.getUUID());
            if (p.level() == level) hide();
            back();
            return;
        }
        int selected = p.getInventory().selected;
        if (selected != slot) {
            int by = Math.floorMod(selected - slot, 9) <= 4 ? 1 : -1;
            slot = selected;
            index = Math.floorMod(index + by, IslandType.values().length + 1);
            sure = false;
            show();
        } else if ((now - opened) % TURN == 1) {
            yaw += 24;
            byte turned = (byte) (yaw * 256 / 360);
            List<Packet<? super ClientGamePacketListener>> packets = new ArrayList<>();
            for (Display d : spinning) packets.add(new ClientboundMoveEntityPacket.Rot(d.getId(), turned, (byte) 0, false));
            p.connection.send(new ClientboundBundlePacket(packets));
        }
    }

    /** Every swing of the arm. Holding the button down counts once. */
    static void click(ServerPlayer p) {
        Projection x = OPEN.get(p.getUUID());
        if (x == null) return;
        int now = p.server.getTickCount(), last = x.swung;
        x.swung = now;
        if (now - last > 4 && now - x.opened > 10) x.choose();
    }

    void choose() {
        IslandType t = type();
        if (t != null && !Islands.of(p).types.containsKey(t.id())) {
            if (!sure) {
                sure = true;
                Sounds.click(p);
            } else {
                sure = false;
                // Straight to the new island.
                if (IslandType.unlock(p, t, false)) {
                    leave(t);
                    return;
                }
            }
            write();
            p.connection.send(new ClientboundSetEntityDataPacket(text.getId(), text.getEntityData().packDirty()));
            return;
        }
        leave(t);
    }

    private void leave(IslandType t) {
        OPEN.remove(p.getUUID());
        hide();
        Islands.Plot x = Islands.of(p);
        if (t == null) Island.go(p, x);
        else Island.go(p, IslandWorlds.of(p.server, x), x.types.get(t.id()).above(), true);
    }

    /** For tests. */
    static Projection of(ServerPlayer p) {
        return OPEN.get(p.getUUID());
    }

    void select(int i) {
        index = i;
        sure = false;
        show();
    }

    int size() {
        return all.size();
    }
}
