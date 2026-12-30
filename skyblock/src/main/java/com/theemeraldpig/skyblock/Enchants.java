package com.theemeraldpig.skyblock;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What the mod's enchantments do. The enchantments themselves are in data/soloskyblock/enchantment.
 * Swift, Springs, Vitality and Experience need no code. Never delete or rename one: items in old worlds have them.
 */
public final class Enchants {
    public static final List<String> IDS = List.of("telekinesis", "auto_smelt", "vein_miner", "timber", "harvester",
        "stack_slayer", "greed", "beheading", "key_finder", "experience", "swift", "springs", "vitality");
    private static final Map<EntityType<?>, Item> HEADS = Map.of(EntityType.ZOMBIE, Items.ZOMBIE_HEAD, EntityType.SKELETON, Items.SKELETON_SKULL,
        EntityType.CREEPER, Items.CREEPER_HEAD, EntityType.WITHER_SKELETON, Items.WITHER_SKELETON_SKULL, EntityType.PIGLIN, Items.PIGLIN_HEAD);
    /** Set while an enchantment breaks extra blocks, so those don't set it off again. */
    private static boolean breaking;

    private Enchants() {}

    private static Holder<Enchantment> holder(RegistryAccess registries, String id) {
        return registries.registryOrThrow(Registries.ENCHANTMENT)
            .getHolder(ResourceLocation.fromNamespaceAndPath(SkyblockMod.ID, id)).orElse(null);
    }

    public static int level(ServerPlayer p, String id) {
        Holder<Enchantment> h = holder(p.registryAccess(), id);
        return h == null ? 0 : EnchantmentHelper.getItemEnchantmentLevel(h, p.getMainHandItem());
    }

    public static ItemStack book(RegistryAccess registries, String id, int level) {
        Holder<Enchantment> h = holder(registries, id);
        return h == null ? new ItemStack(Items.BOOK) : EnchantedBookItem.createForEnchantment(new EnchantmentInstance(h, level));
    }

    static boolean isOre(BlockState s) {
        return Text.id(s.getBlock().asItem()).endsWith("_ore") || s.is(net.minecraft.world.level.block.Blocks.ANCIENT_DEBRIS);
    }

    public static void onMined(ServerPlayer p, ServerLevel level, BlockPos pos, BlockState state) {
        if (!p.gameMode.isSurvival()) return;
        boolean collect = level(p, "telekinesis") > 0, smelt = level(p, "auto_smelt") > 0;
        // The drops appear after this event, so look for them at the end of the tick.
        if (collect || smelt) SkyblockMod.later(() -> handleDrops(p, level, Vec3.atCenterOf(pos), collect, smelt));

        int harvester = level(p, "harvester");
        if (harvester > 0 && Rewards.ripe(state)) {
            BlockState young = Crops.replanted(state);
            if (young != null) SkyblockMod.later(() -> {
                if (level.isEmptyBlock(pos) && young.canSurvive(level, pos)) level.setBlockAndUpdate(pos, young);
            });
        }
        if (breaking) return;

        List<BlockPos> more = new ArrayList<>();
        int vein = level(p, "vein_miner");
        if (vein > 0 && isOre(state)) more = vein(level, pos, state, vein * 8);
        if (level(p, "timber") > 0 && state.is(BlockTags.LOGS)) more = Trees.logs(level, pos);
        if (harvester > 1 && Rewards.ripe(state)) {
            int r = harvester - 1;
            for (BlockPos b : BlockPos.betweenClosed(pos.offset(-r, 0, -r), pos.offset(r, 0, r))) {
                BlockState s = level.getBlockState(b);
                if (!b.equals(pos) && Rewards.ripe(s) && Crops.replanted(s) != null) more.add(b.immutable());
            }
        }
        if (more.isEmpty()) return;
        List<BlockPos> targets = more;
        Item tool = p.getMainHandItem().getItem();
        SkyblockMod.later(() -> {
            breaking = true;
            try {
                for (BlockPos b : targets) {
                    // Stop when the tool broke or was put away.
                    if (!p.getMainHandItem().is(tool)) break;
                    p.gameMode.destroyBlock(b);
                }
            } finally {
                breaking = false;
            }
        });
    }

    private static List<BlockPos> vein(ServerLevel level, BlockPos start, BlockState ore, int max) {
        List<BlockPos> found = new ArrayList<>();
        Queue<BlockPos> open = new ArrayDeque<>(List.of(start));
        while (!open.isEmpty()) {
            BlockPos at = open.poll();
            for (BlockPos near : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                if (found.size() >= max) return found;
                if (near.equals(start) || found.contains(near) || !level.getBlockState(near).is(ore.getBlock())) continue;
                found.add(near.immutable());
                open.add(near.immutable());
            }
        }
        return found;
    }

    /** Smelts fresh drops around a spot and moves them into the player's inventory. */
    private static void handleDrops(ServerPlayer p, ServerLevel level, Vec3 at, boolean collect, boolean smelt) {
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(at, 3, 3, 3), e -> e.tickCount <= 2 && e.isAlive() && e.getOwner() == null)) {
            ItemStack s = e.getItem().copy();
            if (smelt) {
                SingleRecipeInput in = new SingleRecipeInput(s);
                ItemStack from = s;
                s = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, in, level)
                    .map(r -> r.value().assemble(in, level.registryAccess()))
                    .filter(r -> !r.isEmpty())
                    .map(r -> r.copyWithCount(Math.min(r.getMaxStackSize(), r.getCount() * from.getCount()))).orElse(from);
            }
            if (collect) p.getInventory().add(s);
            if (s.isEmpty()) e.discard();
            else e.setItem(s);
        }
    }

    public static void onKill(ServerPlayer p, ServerLevel level, Mob m, int kills) {
        int greed = level(p, "greed"), heads = level(p, "beheading");
        if (greed > 0) PlayerData.of(p).pay(greed * kills);
        Item head = HEADS.get(m.getType());
        if (heads > 0 && head != null && level.random.nextInt(100) < 2 * heads) m.spawnAtLocation(head);
        if (level(p, "telekinesis") > 0) {
            Vec3 at = m.position();
            SkyblockMod.later(() -> handleDrops(p, level, at, true, false));
        }
    }

    /** Right-clicking with a mystery book, scroll or repair kit. */
    public static void useItem(ServerPlayer p, ItemStack held) {
        ItemStack gear = p.getItemInHand(InteractionHand.OFF_HAND);
        PlayerData d = PlayerData.of(p);
        switch (Text.tag(held, "use")) {
            case "mystery_book" -> {
                held.shrink(1);
                String id = IDS.get(p.getRandom().nextInt(IDS.size()));
                int max = holder(p.registryAccess(), id).value().getMaxLevel(), level = 1;
                while (level < max && p.getRandom().nextInt(3) == 0) level++;
                ItemStack book = book(p.registryAccess(), id, level);
                Economy.give(p, book, 1);
                Text.send(p, "You found §d" + Enchantment.getFullname(holder(p.registryAccess(), id), level).getString() + "§7! Add it to gear in an anvil.");
                d.count(p, "enchants", 1);
                Sounds.play(p, SoundEvents.ENCHANTMENT_TABLE_USE, 1f, 1f);
            }
            case "scroll" -> {
                List<Holder<Enchantment>> can = new ArrayList<>();
                var on = gear.getEnchantments();
                for (Holder<Enchantment> h : on.keySet()) {
                    // Enchantments with one level, such as Mending, have nothing to gain.
                    int max = h.value().getMaxLevel();
                    if (max > 1 && on.getLevel(h) < max + 3 && !h.is(EnchantmentTags.CURSE)) can.add(h);
                }
                if (can.isEmpty()) {
                    Text.send(p, "§cPut enchanted gear in your other hand first (swap hands with F).");
                    Sounds.no(p);
                    return;
                }
                Holder<Enchantment> h = can.get(p.getRandom().nextInt(can.size()));
                int level = on.getLevel(h) + 1;
                EnchantmentHelper.updateEnchantments(gear, m -> m.set(h, level));
                held.shrink(1);
                Text.send(p, "§6Overcharged! §7Your " + gear.getHoverName().getString() + " now has §6" + Enchantment.getFullname(h, level).getString());
                d.count(p, "scrolls", 1);
                Sounds.play(p, SoundEvents.ANVIL_USE, 0.6f, 1.4f);
            }
            case "elixir" -> {
                held.shrink(1);
                Leveling.xp(p, 500);
                Sounds.play(p, SoundEvents.GENERIC_DRINK, 0.8f, 1f);
            }
            case "repair_kit" -> {
                if (!gear.isDamaged()) {
                    Text.send(p, "§cPut damaged gear in your other hand first (swap hands with F).");
                    Sounds.no(p);
                    return;
                }
                gear.setDamageValue(0);
                held.shrink(1);
                Text.send(p, "§aRepaired your " + gear.getHoverName().getString() + ".");
                Sounds.play(p, SoundEvents.ANVIL_USE, 0.6f, 1f);
            }
            default -> {}
        }
    }
}
