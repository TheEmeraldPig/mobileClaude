package com.theemeraldpig.skyblock;

import java.util.ArrayDeque;
import java.util.Queue;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SkyblockMod implements ModInitializer {
    public static final String ID = "soloskyblock";
    public static final Logger LOG = LoggerFactory.getLogger(ID);
    private static final Queue<Runnable> LATER = new ArrayDeque<>();

    public static String version() {
        return FabricLoader.getInstance().getModContainer(ID).orElseThrow().getMetadata().getVersion().getFriendlyString();
    }

    /** Runs something at the end of the current server tick. */
    public static final int SAVE_EVERY = 1200;
    private static int saveIn = SAVE_EVERY;

    public static void later(Runnable r) {
        LATER.add(r);
    }

    @Override
    public void onInitialize() {
        DungeonBlocks.init();
        Config.load();
        Combat.init();
        MobStacks.init();
        Recharge.init();
        Guests.init();

        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> Commands.register(dispatcher));
        ServerLifecycleEvents.SERVER_STARTING.register(server ->
            SkyData.backup(server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("soloskyblock.dat")));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            // Everything that is on an island comes from the save, so this is the first thing that reads it.
            IslandWorlds.start(server);
            Island.createIfNeeded(server);
            saveSoon();
            SkyData data = SkyData.get(server);
            OreGenerator.level = (level, pos) -> {
                Islands.Plot x = Islands.at(data, level, pos);
                return (x == null || !Islands.own(server) ? data.main() : x).upgrade(Upgrade.GENERATOR);
            };
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> Dungeon.endAll());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            LATER.clear();
            Attacks.clear();
            PlacedBlocks.reset();
            Islands.forget();
            Social.FLIPS.clear();
            Projection.forget();
            OreGenerator.level = (l, b) -> 0;
        });
        ServerTickEvents.END_SERVER_TICK.register(SkyblockMod::tick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> later(() -> onJoin(handler.player)));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Sidebar.forget(handler.player);
            Guests.forget(handler.player);
            Social.FLIPS.remove(handler.player.getUUID());
            Trade.forget(handler.player.getUUID());
            Projection.close(handler.player.getUUID());
        });

        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, p, type) -> Admin.mayTalk(p));
        ServerMessageEvents.ALLOW_COMMAND_MESSAGE.register((message, source, type) -> source.getPlayer() == null || Admin.mayTalk(source.getPlayer()));
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> PlacedBlocks.onEntityLoad(entity));
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> !(entity instanceof ServerPlayer p && Dungeon.saved(p)));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof Mob m) MobStacks.onDeath(m, source);
        });
        ServerLivingEntityEvents.MOB_CONVERSION.register((from, to, keepEquipment) -> MobStacks.onConversion(from, to));

        // Visitors can't be hurt, and can't hurt what lives on the island.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
            || !(entity instanceof ServerPlayer p && (Hub.inside(p) || Islands.visiting(p))) && !(source.getEntity() instanceof ServerPlayer by && Hub.guarded(by)));
        // Without a bed everybody wakes up on the first island.
        ServerPlayerEvents.AFTER_RESPAWN.register((old, p, alive) -> later(() -> {
            if (!p.hasDisconnected() && (Islands.visiting(p) || p.level() == p.server.overworld() && Islands.own(p.server))) Island.goHome(p);
        }));

        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (Hub.isNpc(entity)) {
                if (player instanceof ServerPlayer p && !p.isSpectator() && hit != null && hand == InteractionHand.MAIN_HAND) Hub.talk(p, entity);
                if (player instanceof ServerPlayer p) Guests.clicked(p);
                return InteractionResult.SUCCESS;
            }
            if (Hub.guarded(player)) return InteractionResult.FAIL;
            if (player instanceof ServerPlayer p && !p.isSpectator() && PlacedBlocks.tracked(entity)) {
                GlobalPos at = Robots.find(p.server, entity);
                // Every click arrives twice; only one of them has the exact spot.
                if (at != null && !Islands.mine(p, SkyData.get(p.server).robots.get(at).island)) Text.send(p, "§cThat robot belongs to another island.");
                else if (at != null && hit != null && hand == InteractionHand.MAIN_HAND) later(() -> Gui.open(p, new Menus.RobotPage(at)));
                Guests.clicked(p);
                return InteractionResult.SUCCESS;
            }
            if (player instanceof ServerPlayer p && !p.isSpectator() && entity instanceof Mob m) MobStacks.splitForUse(p, p.getItemInHand(hand), m);
            return InteractionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
            Hub.guarded(player) || Hub.isNpc(entity) ? InteractionResult.FAIL : !level.isClientSide && PlacedBlocks.tracked(entity) ? InteractionResult.SUCCESS : InteractionResult.PASS);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            InteractionResult result = useBlock(player, level, hand, hit);
            if (result != InteractionResult.PASS && player instanceof ServerPlayer p) Guests.clicked(p);
            if (player instanceof ServerPlayer p) Guests.touched(p, hit.getBlockPos().relative(hit.getDirection()));
            return result;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (player instanceof ServerPlayer p && Guests.again(p)) return InteractionResultHolder.fail(stack);
            if (Dungeon.inside(player) && !player.isCreative() && stack.getItem() instanceof BucketItem || Hub.guarded(player) && !Hub.harmless(stack)) {
                if (player instanceof ServerPlayer p) Guests.clicked(p);
                return InteractionResultHolder.fail(stack);
            }
            if (player.isSpectator() || !Text.special(stack) || stack.getItem() instanceof ArmorItem) return InteractionResultHolder.pass(stack);
            if (player instanceof ServerPlayer p) {
                useSpecial(p, stack, hand);
                Guests.clicked(p);
            }
            return InteractionResultHolder.success(stack);
        });
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> {
            if (!(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer p)) return true;
            if (Hub.guarded(p)) return false;
            if (Dungeon.inside(p) && state.is(DungeonBlocks.POT)) Dungeon.smash(p, pos);
            else if (Dungeon.inside(p) && !p.isCreative()) return false;
            if (!state.is(Blocks.SPAWNER) && !state.is(Blocks.ENDER_CHEST)) return true;
            Placed s = PlacedBlocks.at(sl, pos);
            if (s != null && !Islands.mine(p, s.island)) {
                Text.send(p, "§cThat belongs to another island.");
                return false;
            }
            // Sneaking takes the whole stack.
            if (PlacedBlocks.take(p, sl, pos, p.isShiftKeyDown() ? Integer.MAX_VALUE : 1)) return false;
            return !PlacedBlocks.silkTouch(p, sl, pos, be);
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (player instanceof ServerPlayer p) {
                Guests.touched(p, pos);
                Rewards.onMined(p, state);
                Enchants.onMined(p, p.serverLevel(), pos, state);
            }
        });
    }

    public static void openMenu(ServerPlayer p) {
        later(() -> Gui.open(p, new Menus.MainPage()));
    }

    private static void onJoin(ServerPlayer p) {
        if (p.hasDisconnected()) return;
        PlayerData d = PlayerData.of(p);
        boolean hub = p.server.isDedicatedServer() && Island.isSkyblock(p.server) && (Config.general.alwaysJoinInHub || !d.joined && Config.general.newPlayersInHub);
        d.name = p.getScoreboardName();
        d.moving = true;
        IslandWorlds.moveBed(p);
        Ranks.apply(p);
        if (!d.joined) {
            d.joined = true;
            if (Island.isSkyblock(p.server)) {
                Island.goHome(p);
                if (hub) Text.send(p, "Welcome! Right-click the people here to talk to them. The §aIsland Guide§7 takes you to your island, where a chest gets you started.", "is");
                else Text.send(p, "Welcome to your island! Look in the chest to get started.");
            } else {
                Text.send(p, "§eThis isn't a skyblock world. For the island, make a new world and set World > World Type to §fSkyblock Island§e.");
            }
            if (Guests.is(p)) Text.send(p, "Hold §eSneak§7 and press §eF§7 (swap hands) for the menu, or type §e/menu§7.", "menu");
            else Text.send(p, "Press §eM§7 for the menu. It is in your inventory and the pause screen too.", "menu");
        }
        // The game was closed in the middle of a dungeon.
        if (hub) Hub.go(p);
        else if (Dungeon.lost(p)) Island.goHome(p);
        Crates.deliverPending(p);
        // Those who left in the hub from before 1.8.0.
        if (Hub.inside(p) && p.getX() < Hub.CENTER.getX() - 150) Hub.go(p);
        Profiles.joined(p);
        d.mail.forEach(s -> Text.send(p, s));
        d.mail.clear();
    }

    /** Right-clicking with one of the mod's items when the block doesn't matter. */
    private static void useSpecial(ServerPlayer p, ItemStack stack, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return;
        Relic relic = Relic.byId(Text.tag(stack, "relic"));
        if (relic != null) later(() -> relic.use(p));
        else if (!Text.tag(stack, "gear").isEmpty()) later(() -> Gear.use(p, stack));
        else if (!Text.tag(stack, "core").isEmpty()) Text.send(p, "Use cores in the forge.", "forge");
        else if (Config.crate(Text.tag(stack, "crate")) instanceof Config.Crate c) later(() -> {
            if (p.isShiftKeyDown()) Crates.openAll(p, c);
            else Crates.open(p, c);
        });
        else if (!Text.tag(stack, "use").isEmpty()) Enchants.useItem(p, stack);
        else if (!Text.tag(stack, "addon").isEmpty()) Text.send(p, "Right-click a placed spawner to install this.");
    }

    /** Saves the world at the next tick. */
    static void saveSoon() {
        saveIn = Math.min(saveIn, 1);
    }

    public static void swung(ServerPlayer p) {
        Projection.click(p);
    }

    private static InteractionResult useBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (player.isSpectator()) return InteractionResult.PASS;
        ItemStack stack = player.getItemInHand(hand);
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        boolean special = Text.special(stack) && !(stack.getItem() instanceof ArmorItem), sneaking = player.isShiftKeyDown();
        boolean opens = !sneaking && state.getMenuProvider(level, pos) != null;
        if (Hub.guarded(player)) {
            if (stack.isEmpty() || !special || !Hub.harmless(stack)) return InteractionResult.FAIL;
            if (player instanceof ServerPlayer p) useSpecial(p, stack, hand);
            return InteractionResult.SUCCESS;
        }
        // Relics are held in fights, so chests still have to open with one in hand.
        if ((opens || state.is(DungeonBlocks.ALTAR)) && !(Text.tag(stack, "relic") + Text.tag(stack, "gear")).isEmpty()) return InteractionResult.PASS;
        // Nothing can be built in a dungeon: it would be gone afterwards.
        if (Dungeon.inside(player) && !player.isCreative() && !opens && (stack.getItem() instanceof BlockItem && !special || !Text.tag(stack, "robot").isEmpty()
            || !Text.tag(stack, "spawner").isEmpty())) return InteractionResult.FAIL;
        if (level.isClientSide) {
            // Don't guess on the client; the server decides.
            return special || state.is(Blocks.SPAWNER) && !sneaking ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        ServerPlayer p = (ServerPlayer) player;
        ServerLevel sl = (ServerLevel) level;
        Placed placed = PlacedBlocks.at(sl, pos);
        if (!Text.tag(stack, "spawner").isEmpty()) return PlacedBlocks.place(p, hand, hit);
        if (placed != null && !placed.crate && !sneaking && !Islands.mine(p, placed.island)) {
            Text.send(p, "§cThat spawner belongs to another island.");
            return InteractionResult.FAIL;
        }
        if (placed != null && placed.crate && !sneaking && Text.tag(stack, "crate").isEmpty()) {
            Config.Crate c = Config.crate(placed.type);
            if (c != null) {
                later(() -> {
                    if (Crates.owned(p, c) > 0) Crates.open(p, c);
                    else Gui.open(p, new Menus.CratePage(c));
                });
            }
            return InteractionResult.SUCCESS;
        }
        if (!Text.tag(stack, "robot").isEmpty()) return Robots.place(p, hand, hit);
        if (placed != null && !placed.crate && !Text.tag(stack, "addon").isEmpty()) {
            PlacedBlocks.install(p, placed, stack);
            return InteractionResult.SUCCESS;
        }
        if (!Text.tag(stack, "wand").isEmpty()) {
            Container c = HopperBlockEntity.getContainerAt(level, pos);
            if (c != null) Economy.sellContainer(p, c);
            else Text.send(p, "Right-click a chest to sell what's inside.");
            return InteractionResult.SUCCESS;
        }
        if (special) {
            useSpecial(p, stack, hand);
            return InteractionResult.SUCCESS;
        }
        if (placed != null && !placed.crate && !sneaking) {
            later(() -> Gui.open(p, new Menus.SpawnerPage(sl, pos)));
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private static void tick(MinecraftServer server) {
        int now = server.getTickCount();
        for (int n = LATER.size(); n > 0; n--) {
            Runnable r = LATER.poll();
            if (r != null) r.run();
        }
        PlacedBlocks.tick(server);
        Robots.tick(server);
        Dungeon.tickAll();
        Social.tick(server);
        IslandWorlds.tick(server);
        // Minecraft does this every five minutes only, and whoever closes the window loses everything since. /save-off still counts.
        if (--saveIn <= 0) {
            saveIn = SAVE_EVERY;
            server.saveEverything(true, false, false);
        }
        Attacks.tick();
        if (now % Math.max(1, Config.general.mobMergeIntervalTicks) == 0) server.getAllLevels().forEach(MobStacks::mergeAll);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Rewards.tick(p);
            Island.rescue(p);
            IslandWorlds.leaveOverworld(p);
            Hub.tick(p);
            Projection.tick(p);
            growCrops(p, Islands.of(p).upgrade(Upgrade.CROPS));
            if (p.containerMenu instanceof Gui g) g.page().tick(g);
            if (now % 20 == 0) {
                Leveling.tick(p);
                Crates.convertKeys(p);
                Relic.tick(p);
                Ranks.tick(p);
                Sidebar.update(p);
            }
        }
    }

    /** Extra random ticks for plants near the player; 4 per level adds about half the normal speed. */
    private static void growCrops(ServerPlayer p, int upgrade) {
        ServerLevel level = p.serverLevel();
        RandomSource r = level.random;
        for (int i = 0; i < upgrade * 4; i++) {
            BlockPos pos = p.blockPosition().offset(r.nextInt(33) - 16, r.nextInt(9) - 4, r.nextInt(33) - 16);
            if (!level.isLoaded(pos)) continue;
            BlockState s = level.getBlockState(pos);
            Block b = s.getBlock();
            if (b instanceof CropBlock || b instanceof StemBlock || b instanceof NetherWartBlock || b instanceof CocoaBlock
                || b instanceof SugarCaneBlock || b instanceof CactusBlock) s.randomTick(level, pos, r);
        }
    }
}
