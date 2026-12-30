package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Quest trees, menu pages and that everything on them has its icon. */
public class MenuTests implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void questTreesFitTogether(GameTestHelper h) {
        Set<String> ids = new HashSet<>();
        PlayerData d = new PlayerData();
        for (Quests.Tree t : Quests.TREES) {
            Set<Integer> cells = new HashSet<>();
            Set<String> here = new HashSet<>();
            for (Quests.Node n : t.nodes()) {
                h.assertTrue(ids.add(n.id()) && cells.add(n.row() * 9 + n.column()), n.id() + " is twice in the trees or on another quest");
                h.assertTrue(n.row() < 5 && n.column() < 9 && Quests.quest(n.id()) != null, n.id() + " is outside or unknown");
                h.assertTrue(n.parent() == null || here.contains(n.parent()), n.id() + " needs a quest that isn't before it");
                here.add(n.id());
            }
            for (int line : Quests.lines(t, d).keySet()) h.assertFalse(cells.contains(line), "a line runs through a quest in " + t.id());
        }
        h.assertTrue(Quests.extra().isEmpty(), "not in a tree: " + Quests.extra().stream().map(c -> c.id).toList());
        for (Config.Challenge c : Config.challenges) h.assertFalse(Quests.describe(c).startsWith(c.stat + ":"), "no description for " + c.stat);
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void questsOpenInOrder(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        PlayerData d = PlayerData.of(p);
        Config.Challenge first = Quests.quest("cobble1"), second = Quests.quest("cobble2");
        d.count(p, first.stat, 5000);
        Rewards.claim(p, second);
        h.assertFalse(d.claimed.contains("cobble2"), "claimed before the quest it needs");
        Rewards.claim(p, first);
        Rewards.claim(p, second);
        h.assertTrue(d.claimed.contains("cobble1") && d.claimed.contains("cobble2"), "not claimed");
        // Claimed in an older version, before there were trees.
        d.claimed.add("kill3");
        h.assertTrue(Quests.open(d, "kill4"), "an old claim should open the next one");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void everyPageDrawsAndHasIcons(GameTestHelper h) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        PlayerData.of(p).count(p, "xp", 10_000_000);
        List<Gui.Page> pages = new ArrayList<>();
        for (Menus.Tab t : Menus.TABS) {
            Gui.Page page = t.page().get();
            h.assertTrue(t.id().equals(page.tab()), t.id() + " opens the tab " + page.tab());
            check(h, t.icon());
            pages.add(page);
        }
        for (Config.Category c : Config.shop) pages.add(new Menus.CategoryPage(c));
        pages.add(new Ranks.RanksPage());
        pages.add(new Profiles.ProfilesPage());
        Profiles.reset(p, true);
        pages.add(new Profiles.BackupsPage(new Admin.Target(p.server, p.getUUID(), PlayerData.of(p))));
        pages.add(new Islands.TeamPage());
        pages.add(new Islands.VisitPage());
        pages.add(new Social.CommunityPage());
        pages.add(new Social.FlipPage());
        pages.add(new Social.TopPage());
        pages.add(Social.gems(p));
        pages.add(Social.trade());
        pages.add(new Social.Choice("Pay with", c -> Social.trade()));
        for (Currency c : Currency.values()) pages.add(new PlayerShop.ShopPage(c));
        pages.add(new Picker.Item("Choose", (g, i) -> {}, Social.CommunityPage::new));
        pages.add(Admin.page());
        pages.add(new Admin.PlayerPage(new Admin.Target(p.server, p.getUUID(), PlayerData.of(p))));
        pages.add(new Admin.InventoryPage(p));
        for (Config.Crate c : Config.crates) pages.add(new Menus.CratePage(c));
        for (Gui.Page page : pages) {
            Gui.open(p, page);
            h.assertTrue(p.containerMenu instanceof Gui g && g.page() == page, "did not open " + page.title());
            for (int i = 0; i < Gui.SIZE; i++) check(h, p.containerMenu.getSlot(i).getItem());
        }
        for (int i = 0; i < Quests.TREES.size(); i++) check(h, "tree_" + Quests.TREES.get(i).id());
        p.closeContainer();
        h.succeed();
    }

    private static void check(GameTestHelper h, ItemStack s) {
        String look = Text.look(s);
        if (!look.isEmpty() && !look.equals("filler") && !look.startsWith("line_")) check(h, look);
    }

    private static void check(GameTestHelper h, String look) {
        for (String f : new String[] {"models/item/" + look + ".json", "textures/item/" + look + ".png"}) {
            h.assertTrue(MenuTests.class.getResource("/resourcepacks/skyblock_icons/assets/soloskyblock/" + f) != null, "missing " + f);
        }
    }
}
