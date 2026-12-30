package com.theemeraldpig.skyblock;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** The moving prices, and what players without the mod get to see. */
public class MarketTests implements FabricGameTest {
    private static Config.ShopItem item(Item i) {
        return Config.shopItem(i);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void sellingMovesEveryPrice(GameTestHelper h) {
        SkyData d = new SkyData();
        Config.ShopItem cobble = item(Items.COBBLESTONE);
        Market.sold(d, Items.COBBLESTONE, 64);
        for (Config.Category c : Config.shop) for (Config.ShopItem i : c.items) {
            double f = Market.factor(d, i);
            if (i.sell <= 0) h.assertTrue(f == 1, i.key() + " should keep its price");
            else if (i.item.equals(cobble.item)) h.assertTrue(Math.abs(f - 0.99) < 1e-6 || f * i.sell <= 0.01 + 1e-9, "cobblestone fell to " + f);
            else h.assertTrue(f > 1, i.key() + " did not rise");
        }
        h.assertTrue(Market.sell(d, cobble) < cobble.sell && Market.buy(d, cobble) < cobble.buy, "both prices should fall");
        // Down to one cent and no further, and even then all others keep rising.
        Market.sold(d, Items.COBBLESTONE, 64 * 2000);
        h.assertTrue(Math.abs(Market.sell(d, cobble) - 0.01) < 1e-9, "lowest price is " + Market.sell(d, cobble));
        double before = Market.sell(d, item(Items.DIAMOND));
        h.assertTrue(Math.abs(Market.sold(d, Items.COBBLESTONE, 64) - 0.64) < 1e-6, "a stack at the lowest price should pay 64 cents");
        h.assertTrue(Market.sell(d, item(Items.DIAMOND)) > before, "selling at the lowest price should still raise others");
        h.assertTrue(Math.abs(Market.sell(d, cobble) - 0.01) < 1e-9, "left the lowest price");
        // Others selling brings it back.
        for (int i = 0; i < 200; i++) Market.sold(d, Items.DIAMOND, 64);
        h.assertTrue(Market.sell(d, cobble) > 0.01 && Market.buy(d, cobble) > Market.sell(d, cobble), "cobblestone did not recover");
        // Whatever happens, buying something to sell it again must not pay, best bonuses included.
        for (Config.Category c : Config.shop) for (Config.ShopItem i : c.items) {
            if (i.sell > 0 && i.buy > 0) h.assertTrue(Market.buy(d, i) + 1e-9 >= Market.sell(d, i) * SkyblockGameTests.MAX_MULTIPLIER, i.key() + " can be sold for more than it costs");
        }
        SkyData again = SkyData.load(d.save(new net.minecraft.nbt.CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(Math.abs(Market.sell(again, cobble) - Market.sell(d, cobble)) < 1e-9, "prices were not saved");
        h.succeed();
    }

    /** Players without the mod are thrown out by a single thing that they don't know. */
    @GameTest(template = EMPTY_STRUCTURE)
    public void guestsGetOnlyVanillaThings(GameTestHelper h) {
        boolean any = Guests.any;
        Guests.any = true;
        try {
            for (Guests.View view : List.of(Guests.View.PLAIN, Guests.View.PACK)) {
            Guests.writing(view);
            for (Registry<?> r : List.of(BuiltInRegistries.BLOCK, BuiltInRegistries.ITEM, BuiltInRegistries.ENTITY_TYPE)) {
                for (var e : r.entrySet()) if (e.getKey().location().getNamespace().equals(SkyblockMod.ID)) vanilla(h, r, e.getValue());
            }
            for (Block b : BuiltInRegistries.BLOCK) {
                if (!BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals(SkyblockMod.ID)) continue;
                for (BlockState s : b.getStateDefinition().getPossibleStates()) {
                    BlockState seen = Block.BLOCK_STATE_REGISTRY.byId(Block.BLOCK_STATE_REGISTRY.getId(s));
                    h.assertTrue(BuiltInRegistries.BLOCK.getKey(seen.getBlock()).getNamespace().equals("minecraft"), s + " is sent as " + seen);
                }
            }
            for (Theme t : Theme.values()) {
                ItemStack helmet = new ItemStack(DungeonBlocks.ARMOR.get(t).get(ArmorItem.Type.HELMET));
                RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
                ItemStack.STREAM_CODEC.encode(buf, helmet);
                ItemStack seen = ItemStack.STREAM_CODEC.decode(buf);
                h.assertTrue((view == Guests.View.PLAIN ? seen.is(Items.LEATHER_HELMET) && seen.has(DataComponents.DYED_COLOR) : seen.is(Items.NETHERITE_HELMET) && seen.has(DataComponents.TRIM)) && seen.getHoverName().getString().contains(t.word), "seen as " + seen.getHoverName().getString());
                h.assertTrue(ItemStack.matches(Guests.real(seen), helmet), "did not turn back into " + helmet);
                for (var type : DungeonBlocks.MOBS.values()) {
                    h.assertTrue(BuiltInRegistries.ENTITY_TYPE.getKey(Guests.monster(type, t.ordinal())).getNamespace().equals("minecraft"), "no stand-in for " + type);
                }
            }
            }
        } finally {
            Guests.writing(Guests.View.MOD);
            Guests.any = any;
        }
        h.succeed();
    }

    /** Each of the mod's own items must be in the pack, and come back unchanged from a guest in creative mode. */
    @GameTest(template = EMPTY_STRUCTURE)
    public void packHasEveryItem(GameTestHelper h) {
        for (Config.Category c : Config.shop) for (Config.ShopItem i : c.items) {
            if (i.special == null) continue;
            ItemStack real = Special.byId(i.special, h.getLevel().registryAccess()), seen = Guests.packStack(real, h.getLevel().registryAccess());
            if (Text.look(real).isEmpty()) continue;
            h.assertTrue(seen.has(DataComponents.CUSTOM_MODEL_DATA) && seen.getHoverName().getString().equals(real.getHoverName().getString()), i.special + " is not in the pack");
            h.assertTrue(ItemStack.matches(Guests.real(seen), real), i.special + " does not come back as it was");
        }
        for (var type : DungeonBlocks.MOBS.values()) for (Theme t : Theme.values()) {
            DungeonMob m = type.create(h.getLevel());
            m.theme(t);
            h.assertTrue(Guests.number("mob/" + Puppet.name(m) + "_head") > 0, "no head for " + Puppet.name(m));
            new Puppet(m).tick();
        }
        h.succeed();
    }

    @SuppressWarnings("unchecked")
    private static <T> void vanilla(GameTestHelper h, Registry<T> r, Object value) {
        T seen = r.byId(r.getId((T) value));
        h.assertTrue(r.getKey(seen).getNamespace().equals("minecraft"), value + " is sent as " + r.getKey(seen));
    }
}
