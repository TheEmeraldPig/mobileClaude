package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/** Server ranks from ranks.json: the bought ones have perks, the staff ones are only a title. Shown through teams, in chat, the player list and above heads. */
public final class Ranks {
    private static final String TEAM = "ssb_rank_";

    private Ranks() {}

    static List<Config.Rank> forSale() {
        return Config.ranks.stream().filter(r -> !r.staff).toList();
    }

    /** The rank that gives the perks. */
    static Config.Rank of(PlayerData d) {
        Config.Rank r = Config.rank(d.rank);
        return r != null ? r : forSale().isEmpty() ? new Config.Rank() : forSale().get(0);
    }

    static Config.Rank shown(PlayerData d) {
        Config.Rank r = Config.rank(d.staff);
        return r != null ? r : of(d);
    }

    /** What jobs, dungeons and daily rewards pay more. */
    static double bonus(PlayerData d) {
        return 1 + of(d).bonus / 100;
    }

    static void set(ServerPlayer p, Config.Rank r) {
        PlayerData d = PlayerData.of(p);
        if (r.staff) d.staff = r.id;
        else {
            d.rank = r.id;
            d.staff = "";
        }
        apply(p);
    }

    static boolean buy(ServerPlayer p, Config.Rank r) {
        PlayerData d = PlayerData.of(p);
        List<Config.Rank> all = forSale();
        if (r.gems <= 0 || all.indexOf(r) <= all.indexOf(of(d)) || !Currency.GEMS.charge(p, r.gems)) {
            Sounds.no(p);
            return false;
        }
        give(new Admin.Target(p.server, p.getUUID(), d), r);
        return true;
    }

    /** For somebody who paid, also in the web store and while they are away. Never takes a better rank away. */
    static boolean give(Admin.Target t, Config.Rank r) {
        List<Config.Rank> all = forSale();
        if (all.indexOf(r) <= all.indexOf(of(t.d()))) return false;
        t.d().rank = r.id;
        if (t.player() != null) {
            apply(t.player());
            Sounds.levelUp(t.player());
        } else Currency.tell(t.server(), t.id(), "§aYou are now " + r.title() + "§a!");
        Social.broadcast(t.server(), "§f" + t.name() + "§7 is now " + r.title() + "§7!");
        SkyblockMod.saveSoon();
        return true;
    }

    static String store() {
        String link = Config.general.storeLink == null ? "" : Config.general.storeLink.trim();
        return link.startsWith("https://") ? link : "";
    }

    static void openStore(ServerPlayer p) {
        if (store().isEmpty()) Text.send(p, p.hasPermissions(2) ? "§cThere is no web store yet. Put its https:// link in storeLink in config/soloskyblock/general.json, then type /ssb reload." : "§cThis server has no web store.");
        else p.sendSystemMessage(Text.of("§b§lSkyblock §8» §7Ranks for real money: §e§n" + store()).copy()
            .withStyle(s -> s.withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.OPEN_URL, store()))));
    }

    /** Puts the player in the team of the rank. Someone in another team stays there. */
    static void apply(ServerPlayer p) {
        Scoreboard board = p.server.getScoreboard();
        PlayerTeam old = board.getPlayersTeam(p.getScoreboardName());
        if (old != null && !old.getName().startsWith(TEAM)) return;
        Config.Rank r = shown(PlayerData.of(p));
        // The player list is sorted by team name: staff first, then the best ranks.
        int order = Config.ranks.indexOf(r) + (r.staff ? 50 : 0);
        String name = TEAM + String.format(java.util.Locale.ROOT, "%02d", 99 - Math.min(99, order)) + r.id;
        PlayerTeam team = board.getPlayerTeam(name);
        if (team == null) team = board.addPlayerTeam(name);
        team.setPlayerPrefix(Text.of(r.prefix == null || r.prefix.isEmpty() ? "" : r.prefix.replace('&', '§') + " "));
        ChatFormatting color = ChatFormatting.getByName(r.color);
        team.setColor(color == null ? ChatFormatting.WHITE : color);
        if (old != team) board.addPlayerToTeam(p.getScoreboardName(), team);
    }

    static boolean mayFly(ServerPlayer p) {
        return of(PlayerData.of(p)).fly && (p.level().dimension() == Level.OVERWORLD || Islands.world(p.level()) || Hub.inside(p));
    }

    static void toggleFly(ServerPlayer p) {
        PlayerData d = PlayerData.of(p);
        if (!of(d).fly) {
            Text.send(p, "§cYour rank can't fly. See §e/rank§c.", "rank");
            return;
        }
        d.fly = !d.fly;
        if (!d.fly) flying(p, false);
        tick(p);
        Text.send(p, "Flying is " + (d.fly ? "§aon§7. Jump twice to take off." : "§coff§7."));
    }

    static void tick(ServerPlayer p) {
        if (PlayerData.of(p).fly) flying(p, mayFly(p));
    }

    private static void flying(ServerPlayer p, boolean on) {
        if (!p.gameMode.isSurvival() || p.getAbilities().mayfly == on) return;
        p.getAbilities().mayfly = on;
        if (!on) p.getAbilities().flying = false;
        p.onUpdateAbilities();
    }

    public static class RanksPage extends Gui.Page {
        @Override
        public String title() {
            return "§8Ranks";
        }

        @Override
        String tab() {
            return "home";
        }

        @Override
        public void draw(Gui g) {
            PlayerData d = PlayerData.of(g.player);
            List<Config.Rank> all = forSale();
            int mine = all.indexOf(of(d));
            g.set(4, Text.look(Text.icon(Items.NAME_TAG, "§6§lYour rank: " + shown(d).title(), "§7Ranks last forever and count", "§7in all your profiles"), "ranks"));
            for (int i = 0; i < Math.min(27, all.size()); i++) {
                Config.Rank r = all.get(i);
                List<String> lore = new ArrayList<>();
                if (r.bonus > 0) lore.add("§7+" + Text.number(r.bonus) + "% from jobs, dungeons and daily rewards");
                if (r.gateWait > 0) lore.add("§7Dungeon gates reopen " + Text.number(r.gateWait) + "% sooner");
                if (i > 0) lore.add("§7Up to " + Math.min(Profiles.MAX, r.profiles) + " profiles");
                if (r.fly) lore.add("§7Fly on the island and in the hub: §e/fly");
                if (r.prefix != null && !r.prefix.isEmpty()) lore.add("§7Your name: " + r.title() + " §f" + g.player.getScoreboardName());
                if (lore.isEmpty()) lore.add("§7Everyone starts here");
                lore.add("");
                lore.add(i == mine ? "§aYou have this" : i < mine ? "§8You have a better one" : r.gems > 0 ? "§ePrice: " + Currency.GEMS.text(r.gems) : !store().isEmpty() ? "§eOnly in the web store" : "§8Not for sale");
                ItemStack icon = Text.look(Text.icon(Text.item(r.icon), r.title(), lore.toArray(String[]::new)), Config.RANK_ICONS.contains(r.id) ? "rank_" + r.id : "ranks");
                g.set((all.size() <= 5 ? 20 : 18) + i, i == mine ? Text.glint(icon) : icon, c -> {
                    buy(g.player, r);
                    g.redraw();
                });
            }
            if (of(d).fly) g.set(40, Text.look(Text.icon(Items.FEATHER, "§b§lFlying: " + (d.fly ? "§aon" : "§coff"), "§7Click to change"), "relic_feather"), c -> {
                toggleFly(g.player);
                g.redraw();
            });
            if (!store().isEmpty() || g.player.hasPermissions(2)) g.set(42, Text.look(Text.icon(Items.GOLD_INGOT, "§a§lWeb store", "§7Buy a rank with real money", store().isEmpty() ? "§cNot set up yet. Only operators see this" : "§eClick for the link"), "coins"), c -> {
                g.player.closeContainer();
                openStore(g.player);
            });
            g.set(38, Text.look(Text.icon(Items.AMETHYST_SHARD, "§d§lGet gems", "§7You have " + Currency.GEMS.text(d.gems)), "gems"), c -> g.show(Social.gems(g.player)));
            g.set(48, Text.icon(Items.OAK_DOOR, "§cBack"), c -> g.show(new Menus.MainPage()));
            g.set(50, Menus.balance(g.player));
            g.fill(0, Gui.SIZE - 1);
        }
    }
}
