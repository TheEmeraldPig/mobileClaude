package com.theemeraldpig.skyblock;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/**
 * Several separate games for one player: island, money, level, quests and everything they carry. Only one is played at a time and is in
 * PlayerData as usual; the others are parked there. What belongs to the player and not to a profile is in PlayerData.ACCOUNT.
 */
public final class Profiles {
    static final int MAX = 5;
    private static final long HOUR = 3_600_000;

    private Profiles() {}

    static int allowed(PlayerData d) {
        return Math.clamp(Ranks.of(d).profiles, 1, MAX);
    }

    static boolean exists(PlayerData d, int i) {
        return i == d.profile || d.parked.containsKey(i);
    }

    /** Changes a profile, also one that isn't being played. */
    static void with(PlayerData d, int profile, Consumer<PlayerData> change) {
        CompoundTag t = d.parked.get(profile);
        if (t == null) {
            change.accept(d);
            return;
        }
        PlayerData x = PlayerData.load(t);
        change.accept(x);
        CompoundTag saved = x.saveProfile();
        saved.put("body", t.getCompound("body"));
        d.parked.put(profile, saved);
    }

    /** Plays another profile, or starts it if it is new. Counts from 0. */
    static boolean play(ServerPlayer p, int i) {
        PlayerData d = PlayerData.of(p);
        boolean made = exists(d, i);
        if (i == d.profile) return fail(p, "You are playing this profile already.");
        if (!made && i >= allowed(d)) return fail(p, "Your rank has room for " + allowed(d) + " profiles. See §e/rank§c.");
        String bad = ready(p);
        if (bad != null) return fail(p, bad);
        CompoundTag now = d.saveProfile(), next = d.parked.remove(i);
        now.put("body", body(p));
        d.parked.put(d.profile, now);
        d.profile = i;
        enter(p, next);
        Text.send(p, made ? "Welcome back to §bprofile " + (i + 1) + "§7." : "This is §bprofile " + (i + 1) + "§7, a fresh start on a new island. To go back to another one:", made ? "is" : "profile");
        return true;
    }

    /** For players themselves. */
    static boolean reset(ServerPlayer p, boolean always) {
        PlayerData d = PlayerData.of(p);
        long wait = d.resetAt + (long) (Config.general.profileResetHours * HOUR) - System.currentTimeMillis();
        if (!always && wait > 0 && !p.hasPermissions(2)) return fail(p, "You can reset a profile again in " + Text.time(wait / 1000) + ".");
        String bad = change(p.server, p.getUUID(), d, d.profile, null, p.getScoreboardName());
        if (bad != null) return fail(p, bad);
        d.resetAt = System.currentTimeMillis();
        Text.send(p, "§aProfile " + (d.profile + 1) + " starts over.§7 You kept your rank and gems.", "is");
        for (ServerPlayer o : p.server.getPlayerList().getPlayers()) {
            if (o != p && Admin.allowed(o)) Text.send(o, "§f" + p.getScoreboardName() + "§7 reset profile " + (d.profile + 1) + ". The backup:", "admin backups " + p.getScoreboardName());
        }
        return true;
    }

    // ---- Backups ----
    /** For operators: starts any profile over, or gives a backup back (by its time). What is played by somebody who is away has to wait until they join. */
    static String change(Admin.Target t, int slot, long backup, String by) {
        PlayerData d = t.d();
        CompoundTag old = backup == 0 ? null : d.backups.stream().filter(x -> info(x).getLong("time") == backup).findFirst().orElse(null);
        if (backup != 0 && old == null) return "§cThat backup is gone.";
        if (!exists(d, slot) && old == null) return "§c" + t.name() + " has no profile " + (slot + 1) + ".";
        String what = "Profile " + (slot + 1) + " of " + t.name() + (old == null ? " starts over" : " is back");
        if (slot == d.profile && t.player() == null) {
            d.waiting = (old == null ? "0" : "" + backup) + " " + by;
            return what + " as soon as they join.";
        }
        String bad = change(t.server(), t.id(), d, slot, old, by);
        if (bad != null) return "§c" + bad;
        Currency.tell(t.server(), t.id(), old == null ? "§cAn operator reset your profile " + (slot + 1) + "." : "§aAn operator gave you back your old profile " + (slot + 1) + ".");
        return what + ".";
    }

    /** Does what waited for this player to join. */
    static void joined(ServerPlayer p) {
        PlayerData d = PlayerData.of(p);
        if (d.waiting.isEmpty()) return;
        String[] job = d.waiting.split(" ", 2);
        String done = change(new Admin.Target(p.server, p.getUUID(), d), d.profile, Long.parseLong(job[0]), job[1]);
        SkyblockMod.LOG.info(done);
        // Dead players, for one, have to try again.
        if (!done.startsWith("§c") || done.contains("gone")) d.waiting = "";
    }

    static CompoundTag info(CompoundTag backup) {
        return backup.getCompound("backup");
    }

    /**
     * Puts a backup into a profile, or a fresh start if there is none. What was there becomes a backup itself, and its islands stay in the
     * world without an owner until they are given back. Returns what is in the way, or null.
     */
    private static String change(MinecraftServer server, UUID id, PlayerData d, int slot, CompoundTag old, String by) {
        SkyData data = SkyData.get(server);
        ServerPlayer p = slot == d.profile ? server.getPlayerList().getPlayer(id) : null;
        List<Islands.Plot> mine = Islands.own(server) ? data.islands.values().stream().filter(x -> id.equals(x.owner) && x.profile == slot).toList() : List.of();
        if (mine.stream().anyMatch(x -> Islands.members(data, x).stream().anyMatch(m -> !m.equals(id)))) return "Others live on that island. Take them off the team first: §e/is team";
        String bad = p == null ? null : ready(p);
        if (bad != null) return bad;

        if (exists(d, slot)) {
            CompoundTag now = p == null ? d.parked.get(slot) : d.saveProfile(), info = new CompoundTag();
            if (p != null) now.put("body", body(p));
            long time = System.currentTimeMillis();
            for (CompoundTag x : d.backups) time = Math.max(time, info(x).getLong("time") + 1);
            info.putLong("time", time);
            info.putInt("profile", slot);
            info.putString("by", by);
            info.putLongArray("islands", mine.stream().map(x -> x.id).toList());
            ListTag offers = new ListTag();
            for (PlayerShop.Offer o : List.copyOf(data.offers)) {
                if (!o.seller().equals(id) || o.profile() != slot) continue;
                offers.add(o.save(server.registryAccess()));
                data.offers.remove(o);
            }
            info.put("offers", offers);
            now.put("backup", info);
            d.backups.add(now);
            mine.forEach(Islands.Plot::abandon);
        }

        CompoundTag next = new PlayerData().saveProfile();
        next.putDouble("balance", Config.general.startingMoney);
        if (old != null) {
            d.backups.remove(old);
            next = old.copy();
            CompoundTag info = info(old);
            List<Long> back = new ArrayList<>();
            for (long i : info.getLongArray("islands")) {
                Islands.Plot x = data.islands.get(i);
                // An operator may have given it to somebody else since.
                if (x == null || x.owner != null) continue;
                x.owner = id;
                x.profile = slot;
                x.left = false;
                IslandWorlds.of(server, x);
                back.add(i);
            }
            Islands.Plot home = next.contains("island") ? data.islands.get(next.getLong("island")) : null;
            boolean lost = home == null || Arrays.stream(info.getLongArray("islands")).anyMatch(i -> i == home.id) ? home == null || !back.contains(home.id)
                : home.owner == null || Islands.members(data, home).size() >= Config.general.maxIslandMembers;
            if (lost) next.remove("island");
            for (Tag o : info.getList("offers", Tag.TAG_COMPOUND)) {
                PlayerShop.Offer x = PlayerShop.Offer.load((CompoundTag) o, server.registryAccess());
                data.offers.add(new PlayerShop.Offer(x.seller(), x.item(), x.currency(), x.price(), slot));
            }
            next.remove("backup");
            // Only backups from 1.10.0 have any.
            d.gems += next.getLong("gems");
            next.remove("gems");
        } else {
            // Or everybody would reset for another daily reward.
            next.putLong("lastDaily", info(d.backups.getLast()).contains("time") ? d.backups.getLast().getLong("lastDaily") : 0);
        }
        if (p != null) enter(p, next);
        else {
            d.parked.put(slot, next);
            SkyblockMod.saveSoon();
        }
        return null;
    }

    private static boolean fail(ServerPlayer p, String why) {
        Text.send(p, "§c" + why);
        Sounds.no(p);
        return false;
    }

    /** Puts away everything that is open, so nothing is left in a window. */
    private static String ready(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator() || Dungeon.inside(p)) return "That doesn't work while dead, watching or in a dungeon.";
        p.closeContainer();
        Projection.close(p.getUUID());
        Trade.forget(p.getUUID());
        Social.FLIPS.remove(p.getUUID());
        Islands.forget(p.getUUID());
        return null;
    }

    private static void enter(ServerPlayer p, CompoundTag profile) {
        PlayerData d = PlayerData.of(p);
        d.loadProfile(profile);
        body(p, profile == null ? new CompoundTag() : profile.getCompound("body"));
        Island.goHome(p);
        Crates.deliverPending(p);
        Sounds.levelUp(p);
        // What players carry and what the mod knows are two files. They have to change together.
        SkyblockMod.saveSoon();
    }

    /** What Minecraft itself remembers of a player and belongs to the profile. */
    private static CompoundTag body(ServerPlayer p) {
        CompoundTag t = new CompoundTag();
        t.put("items", p.getInventory().save(new ListTag()));
        t.put("ender", p.getEnderChestInventory().createTag(p.registryAccess()));
        t.putInt("levels", p.experienceLevel);
        t.putFloat("progress", p.experienceProgress);
        t.putInt("experience", p.totalExperience);
        t.putFloat("health", p.getHealth());
        p.getFoodData().addAdditionalSaveData(t);
        ListTag effects = new ListTag();
        p.getActiveEffects().forEach(e -> effects.add(e.save()));
        t.put("effects", effects);
        if (p.getRespawnPosition() != null) {
            t.putString("bedWorld", p.getRespawnDimension().location().toString());
            t.putLong("bed", p.getRespawnPosition().asLong());
            t.putFloat("bedAngle", p.getRespawnAngle());
        }
        return t;
    }

    /** An empty one is that of a new player. */
    private static void body(ServerPlayer p, CompoundTag t) {
        p.getInventory().load(t.getList("items", Tag.TAG_COMPOUND));
        p.getEnderChestInventory().fromTag(t.getList("ender", Tag.TAG_COMPOUND), p.registryAccess());
        p.totalExperience = t.getInt("experience");
        p.experienceProgress = t.getFloat("progress");
        p.setExperienceLevels(t.getInt("levels"));
        p.removeAllEffects();
        for (Tag e : t.getList("effects", Tag.TAG_COMPOUND)) {
            MobEffectInstance effect = MobEffectInstance.load((CompoundTag) e);
            if (effect != null) p.addEffect(effect);
        }
        if (t.contains("foodLevel")) p.getFoodData().readAdditionalSaveData(t);
        else {
            p.getFoodData().setFoodLevel(20);
            p.getFoodData().setSaturation(5);
            p.getFoodData().setExhaustion(0);
        }
        p.clearFire();
        Leveling.apply(p);
        p.setHealth(t.contains("health") ? Math.max(1, t.getFloat("health")) : p.getMaxHealth());
        boolean bed = t.contains("bed");
        p.setRespawnPosition(bed ? ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("bedWorld"))) : Level.OVERWORLD,
            bed ? BlockPos.of(t.getLong("bed")) : null, t.getFloat("bedAngle"), false, false);
        p.inventoryMenu.broadcastFullState();
    }

    static void register(CommandDispatcher<CommandSourceStack> d) {
        for (String name : List.of("profile", "profiles")) {
            d.register(Commands.literal(name).executes(c -> {
                Gui.open(c.getSource().getPlayerOrException(), new ProfilesPage());
                return 1;
            }).then(Commands.argument("number", IntegerArgumentType.integer(1, MAX)).executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                int i = IntegerArgumentType.getInteger(c, "number") - 1;
                SkyblockMod.later(() -> play(p, i));
                return 1;
            })).then(Commands.literal("reset").executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                Text.send(p, "§cThis deletes everything in profile " + (PlayerData.of(p).profile + 1) + ": §7island, money, levels, quests and all your items, also those in your ender chest. "
                    + "Only your rank and gems stay, and only an operator can bring the rest back. If you are sure, type §e/profile reset confirm");
                return 1;
            }).then(Commands.literal("confirm").executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                SkyblockMod.later(() -> reset(p, false));
                return 1;
            }))));
        }
    }

    private static List<String> about(SkyData data, PlayerData x) {
        Islands.Plot home = x.island == null ? null : data.islands.get(x.island);
        return List.of("§7Balance: §a" + Text.money(x.balance), "§7Level: §f" + Leveling.level(x),
            "§7Island level: §b" + (home == null ? 0 : home.level), "§7Time played: §f" + Text.time(x.playTicks / 20));
    }

    public static class ProfilesPage extends Gui.Page {
        private int sure;

        @Override
        public String title() {
            return "§8Profiles";
        }

        @Override
        String tab() {
            return "home";
        }

        @Override
        public void draw(Gui g) {
            ServerPlayer p = g.player;
            PlayerData d = PlayerData.of(p);
            SkyData data = SkyData.get(p.server);
            g.set(4, Text.look(Text.icon(Items.ARMOR_STAND, "§b§lProfiles", "§7Each is a game of its own, with its", "§7own island, money, level and items.", "§7Rank and gems count in all of them.",
                "§7Your rank has room for §f" + allowed(d)), "profiles"));
            for (int i = 0; i < MAX; i++) {
                int n = i;
                String name = "§b§lProfile " + (i + 1);
                List<String> lore = new ArrayList<>();
                ItemStack icon;
                if (exists(d, i)) {
                    lore.addAll(about(data, i == d.profile ? d : PlayerData.load(d.parked.get(i))));
                    lore.addAll(List.of("", i == d.profile ? "§aYou are playing this" : "§eClick to play"));
                    icon = Text.look(Text.icon(Items.GRASS_BLOCK, name, lore.toArray(String[]::new)), "island");
                    if (i == d.profile) Text.glint(icon);
                } else if (i < allowed(d)) icon = Text.look(Text.icon(Items.LIME_CONCRETE, "§a§lNew profile", "§7Start again on a new island.", "§7Your other profiles stay as they are.", "", "§eClick to start"), "plus");
                else {
                    Config.Rank needs = Ranks.forSale().stream().filter(r -> r.profiles > n).findFirst().orElse(null);
                    icon = Text.look(Text.icon(Items.BARRIER, "§c§lLocked", needs == null ? "§7Not available" : "§7Needs the rank " + needs.title(), needs == null ? null : "§eClick to see the ranks"), "locked");
                }
                g.set(20 + i, icon, c -> {
                    if (exists(d, n) ? n != d.profile : n < allowed(d)) play(p, n);
                    else if (n != d.profile) g.show(new Ranks.RanksPage());
                });
            }
            g.set(40, Text.look(Text.icon(Items.TNT, "§c§lReset profile " + (d.profile + 1), "§7Deletes its island, money,", "§7levels, quests and all your items.", "§7Only your rank and gems stay.", "§cOnly an operator can undo this!", "",
                sure == 0 ? "§eClick to start over" : sure == 1 ? "§cAre you sure? Click again" : "§4§lLast warning: click to delete it all"), "reset"), c -> {
                if (++sure > 2) {
                    sure = 0;
                    if (reset(p, false)) return;
                }
                g.redraw();
            });
            g.set(48, Text.icon(Items.OAK_DOOR, "§cBack"), c -> g.show(new Menus.MainPage()));
            g.set(50, Menus.balance(p));
            g.fill(0, Gui.SIZE - 1);
        }
    }

    /** For operators: every profile of somebody, to reset it, and below that everything that was ever reset, newest first. */
    static class BackupsPage extends Menus.ListPage<Integer> {
        private final Admin.Target t;
        private int sure = -1;

        BackupsPage(Admin.Target t) {
            this.t = t;
        }

        @Override
        public String title() {
            return "§8Profiles of " + t.name();
        }

        /** Profiles come first as 0 to 8, one row of them, then the backups. */
        @Override
        List<Integer> entries() {
            return IntStream.range(0, 9 + t.d().backups.size()).boxed().toList();
        }

        @Override
        Gui.Page parent() {
            return new Admin.PlayerPage(t);
        }

        @Override
        void drawEntry(Gui g, int slot, Integer i) {
            PlayerData d = t.d();
            SkyData data = SkyData.get(g.player.server);
            if (i < 9) {
                if (i >= MAX || !exists(d, i)) {
                    g.set(slot, Text.icon(Items.GRAY_STAINED_GLASS_PANE, "§r "));
                    return;
                }
                List<String> lore = new ArrayList<>(about(data, i == d.profile ? d : PlayerData.load(d.parked.get(i))));
                lore.addAll(List.of("", i == d.profile ? "§aPlayed at the moment" : "§8Not played at the moment", sure == i ? "§c§lClick again to reset it" : "§eClick to reset it", "§8It becomes a backup below"));
                click(g, slot, i, Text.look(Text.icon(Items.GRASS_BLOCK, "§b§lProfile " + (i + 1), lore.toArray(String[]::new)), "island"), i, 0);
                return;
            }
            CompoundTag b = d.backups.get(d.backups.size() - 1 - (i - 9)), info = info(b);
            int to = info.getInt("profile"), items = 0;
            for (String where : List.of("items", "ender")) items += b.getCompound("body").getList(where, Tag.TAG_COMPOUND).size();
            List<String> lore = new ArrayList<>(List.of("§7Reset §f" + Text.time((System.currentTimeMillis() - info.getLong("time")) / 1000) + "§7 ago by §f" + info.getString("by")));
            lore.addAll(about(data, PlayerData.load(b)));
            lore.addAll(List.of("§7Items: §f" + items + " stacks", "", sure == i ? "§a§lClick again to give it back" : "§eClick to give it back", "§8What is in profile " + (to + 1) + " now", "§8becomes a backup itself"));
            click(g, slot, i, Text.look(Text.icon(Items.CHEST, "§6§lBackup of profile " + (to + 1), lore.toArray(String[]::new)), "chest"), to, info.getLong("time"));
        }

        private void click(Gui g, int slot, int i, ItemStack icon, int to, long backup) {
            g.set(slot, sure == i ? Text.glint(icon) : icon, c -> {
                if (!Admin.allowed(g.player)) return;
                if (sure == i) {
                    sure = -1;
                    String done = Profiles.change(t, to, backup, g.player.getScoreboardName());
                    g.player.createCommandSourceStack().sendSuccess(() -> Text.of(done), true);
                } else sure = i;
                // Resetting yourself closes the menu.
                if (g.player.containerMenu == g) g.redraw();
            });
        }

        @Override
        void drawExtra(Gui g) {
            if (!t.d().waiting.isEmpty()) g.set(49, Text.look(Text.icon(Items.CLOCK, "§e§lWaiting until they join", t.d().waiting.startsWith("0 ") ? "§7Then their profile is reset" : "§7Then they get the backup", "§eClick to cancel"), "daily"), c -> {
                if (Admin.allowed(g.player)) t.d().waiting = "";
                g.redraw();
            });
        }
    }
}
