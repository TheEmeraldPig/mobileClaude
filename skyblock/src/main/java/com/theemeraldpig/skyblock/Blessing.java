package com.theemeraldpig.skyblock;

import com.theemeraldpig.skyblock.Leveling.Stat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Buffs from altars. They last until the run ends, and the same one can be picked again. */
enum Blessing {
    MIGHT("§c", Items.BLAZE_POWDER, Stat.STRENGTH, 12, null),
    VIGOR("§a", Items.GOLDEN_APPLE, Stat.VITALITY, 12, null),
    HASTE("§b", Items.SUGAR, Stat.AGILITY, 15, null),
    FOCUS("§e", Items.TARGET, Stat.PRECISION, 25, null),
    FURY("§4", Items.REDSTONE, Stat.FEROCITY, 35, null),
    WARD("§3", Items.SHIELD, Stat.TOUGHNESS, 20, null),
    WISDOM("§9", Items.LAPIS_LAZULI, Stat.INTELLIGENCE, 20, null),
    LEECH("§5", Items.FERMENTED_SPIDER_EYE, null, 0, "Heal for 8% of your damage"),
    EXECUTIONER("§6", Items.NETHERITE_AXE, null, 0, "+30% damage to weak targets"),
    SHIELD("§e", Items.GOLD_INGOT, null, 0, "4 extra hearts now and in every new room");

    final Stat stat;
    final int amount;
    private final String color, about;
    private final Item icon;

    Blessing(String color, Item icon, Stat stat, int amount, String about) {
        this.color = color;
        this.icon = icon;
        this.stat = stat;
        this.amount = amount;
        this.about = about == null ? "+" + amount + " " + stat.plain() : about;
    }

    String title() { return color + "Blessing of " + name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT); }

    static List<Blessing> three(RandomSource random) {
        List<Blessing> all = new ArrayList<>(List.of(values())), out = new ArrayList<>();
        while (out.size() < 3) out.add(all.remove(random.nextInt(all.size())));
        return out;
    }

    static void shield(net.minecraft.server.level.ServerPlayer p, int times) {
        if (times > 0) p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 20 * 600, 2 * times - 1, false, false));
    }

    static class Page extends Gui.Page {
        private final Dungeon run;
        private final net.minecraft.core.BlockPos at;

        Page(Dungeon run, net.minecraft.core.BlockPos at) {
            this.run = run;
            this.at = at;
        }

        @Override
        public String title() {
            return "§8Choose a blessing";
        }

        @Override
        String tab() {
            return "dungeon";
        }

        @Override
        public void draw(Gui g) {
            List<Blessing> offer = run.altars.getOrDefault(at, List.of());
            for (int i = 0; i < offer.size(); i++) {
                Blessing b = offer.get(i);
                g.set(20 + 2 * i, Text.look(Text.icon(b.icon, b.title(), "§7" + b.about, "§8Until you leave the dungeon", "", "§eClick to take"), "buff_" + b.name().toLowerCase(Locale.ROOT)),
                    c -> run.bless(at, b));
            }
            int i = 0;
            for (Blessing b : run.blessings) {
                if (i < 9) g.set(45 + i++, Text.look(Text.icon(b.icon, b.title(), "§7" + b.about, "§aActive"), "buff_" + b.name().toLowerCase(Locale.ROOT)));
            }
            g.fill(0, Gui.SIZE - 1);
        }
    }
}
