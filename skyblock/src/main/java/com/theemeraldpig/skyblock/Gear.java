package com.theemeraldpig.skyblock;

import com.theemeraldpig.skyblock.Leveling.Stat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.phys.Vec3;

/**
 * Dungeon weapons and armor. Everything about one is in its hidden tags (gear, theme, tier, rank, up, rolls);
 * refresh() turns those into name, text and numbers. Names of kinds and tiers are saved: never rename one.
 */
public final class Gear {
    static final int MAX_UP = 10;

    public enum Tier {
        COMMON("§f", 1, 600), UNCOMMON("§a", 1.12, 250), RARE("§9", 1.25, 100), EPIC("§5", 1.4, 35), LEGENDARY("§6", 1.6, 9), MYTHIC("§d", 1.85, 1.5);

        final String color;
        final double power, weight;

        Tier(String color, double power, double weight) {
            this.color = color;
            this.power = power;
            this.weight = weight;
        }

        String title() { return color + "§l" + plain(this); }

        /** Better ranks and more luck shift the odds upwards. */
        static Tier roll(RandomSource random, double luck) {
            double total = 0;
            for (Tier t : values()) total += t.weight * Math.pow(1 + 0.3 * luck, t.ordinal());
            double at = random.nextDouble() * total;
            for (Tier t : values()) if ((at -= t.weight * Math.pow(1 + 0.3 * luck, t.ordinal())) < 0) return t;
            return COMMON;
        }
    }

    public enum Kind {
        BLADE(Items.IRON_SWORD, 7, 1.6, 4, "Three flying slashes"),
        GREATAXE(Items.IRON_AXE, 10, 0.9, 8, "Slams the ground around you"),
        DAGGER(Items.GOLDEN_SWORD, 4.5, 2.6, 4, "Dash through your enemies"),
        SCYTHE(Items.IRON_HOE, 8, 1.1, 7, "Pulls enemies in, cuts them and heals you"),
        STAFF(Items.BREEZE_ROD, 4, 1.4, 1, "Shoots a bolt; grows with Intelligence"),
        HELMET(ArmorItem.Type.HELMET, 3), CHESTPLATE(ArmorItem.Type.CHESTPLATE, 8), LEGGINGS(ArmorItem.Type.LEGGINGS, 6), BOOTS(ArmorItem.Type.BOOTS, 3);

        final Item base;
        final ArmorItem.Type armor;
        final double power, speed;
        final int cooldown;
        final String about;

        Kind(Item base, double power, double speed, int cooldown, String about) {
            this(base, null, power, speed, cooldown, about);
        }

        Kind(ArmorItem.Type armor, double power) {
            this(null, armor, power, 0, 0, null);
        }

        Kind(Item base, ArmorItem.Type armor, double power, double speed, int cooldown, String about) {
            this.base = base;
            this.armor = armor;
            this.power = power;
            this.speed = speed;
            this.cooldown = cooldown;
            this.about = about;
        }

        String id() { return name().toLowerCase(Locale.ROOT); }

        static Kind byId(String id) {
            for (Kind k : values()) if (k.id().equals(id)) return k;
            return null;
        }
    }

    private Gear() {}

    static String plain(Enum<?> e) {
        return e.name().charAt(0) + e.name().substring(1).toLowerCase(Locale.ROOT);
    }

    static Kind kind(ItemStack s) { return Kind.byId(Text.tag(s, "gear")); }
    static Theme theme(ItemStack s) { return Theme.byId(Text.tag(s, "theme")); }
    static int number(ItemStack s, String tag) { String v = Text.tag(s, tag); return v.isEmpty() ? 0 : Integer.parseInt(v); }
    static Tier tier(ItemStack s) { return Tier.values()[Math.min(number(s, "tier"), Tier.values().length - 1)]; }

    static ItemStack random(RandomSource random, Theme theme, int rank, double luck) {
        return make(random, Kind.values()[random.nextInt(Kind.values().length)], theme, Tier.roll(random, luck), rank);
    }

    static ItemStack make(RandomSource random, Kind k, Theme theme, Tier tier, int rank) {
        ItemStack s = new ItemStack(k.armor == null ? k.base : DungeonBlocks.ARMOR.get(theme).get(k.armor));
        Text.tag(s, "gear", k.id());
        Text.tag(s, "theme", theme.id());
        Text.tag(s, "tier", "" + tier.ordinal());
        Text.tag(s, "rank", "" + rank);
        reroll(random, s);
        return refresh(s);
    }

    /** One bonus per tier above Common. The first is always the theme's own stat. */
    static void reroll(RandomSource random, ItemStack s) {
        Map<Stat, Integer> rolls = new EnumMap<>(Stat.class);
        for (int i = 0; i < tier(s).ordinal(); i++) addRoll(random, s, rolls, i == 0);
        write(s, rolls);
    }

    private static void addRoll(RandomSource random, ItemStack s, Map<Stat, Integer> rolls, boolean own) {
        List<Stat> free = new ArrayList<>(List.of(Stat.values()));
        free.removeAll(rolls.keySet());
        Stat stat = own ? theme(s).stat : free.get(random.nextInt(free.size()));
        rolls.put(stat, 2 + (int) (number(s, "rank") * 0.6) + random.nextInt(2) + tier(s).ordinal() / 3);
    }

    private static void write(ItemStack s, Map<Stat, Integer> rolls) {
        StringBuilder b = new StringBuilder();
        rolls.forEach((k, v) -> b.append(b.isEmpty() ? "" : ",").append(k.name().toLowerCase(Locale.ROOT)).append(':').append(v));
        Text.tag(s, "rolls", b.toString());
    }

    static Map<Stat, Integer> rolls(ItemStack s) {
        Map<Stat, Integer> out = new EnumMap<>(Stat.class);
        for (String roll : Text.tag(s, "rolls").split(",")) {
            String[] w = roll.split(":");
            for (Stat stat : Stat.values()) if (w.length == 2 && stat.name().equalsIgnoreCase(w[0])) out.put(stat, Integer.parseInt(w[1]));
        }
        return out;
    }

    /** Works out name, text and attributes again after a change. Enchantments and names from an anvil stay. */
    static ItemStack refresh(ItemStack s) {
        Kind k = kind(s);
        Theme theme = theme(s);
        Tier tier = tier(s);
        int rank = number(s, "rank"), up = number(s, "up");
        double times = tier.power * (1 + 0.04 * up);
        s.set(DataComponents.ITEM_NAME, Text.of(tier.color + theme.word + " " + plain(k) + (up > 0 ? " +" + up : "")));
        s.remove(DataComponents.LORE);
        Text.dress(s, null, tier.title() + " §8" + Dungeon.Rank.values()[rank] + "-Rank");
        var attributes = ItemAttributeModifiers.builder();
        if (k.armor == null) {
            attributes.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, round(k.power * (1 + 0.2 * rank) * times) - 1, Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
            attributes.add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, k.speed - 4, Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
            Text.look(s, "gear_" + k.id() + "_" + theme.id());
        } else {
            EquipmentSlotGroup slot = EquipmentSlotGroup.bySlot(k.armor.getSlot());
            var id = net.minecraft.resources.ResourceLocation.withDefaultNamespace("armor." + k.armor.getName());
            attributes.add(Attributes.ARMOR, new AttributeModifier(id, round(k.power * (0.6 + 0.07 * rank) * times), Operation.ADD_VALUE), slot);
            attributes.add(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(id, round((0.5 + 0.4 * rank) * times), Operation.ADD_VALUE), slot);
        }
        s.set(DataComponents.ATTRIBUTE_MODIFIERS, attributes.build());
        s.set(DataComponents.UNBREAKABLE, new Unbreakable(false));
        rolls(s).forEach((stat, n) -> Text.dress(s, null, "§a+" + n + " " + stat.plain()));
        if (k.armor == null) Text.dress(s, null, "§7Sometimes " + theme.effectWord + " what it hits", "§6Right-click: §7" + k.about);
        else Text.dress(s, null, theme.color + theme.word + " set §8(armor pieces)", "§7 2: §f+10 " + theme.stat.plain(), "§7 4: §f" + theme.set);
        return tier.ordinal() >= Tier.LEGENDARY.ordinal() ? Text.glint(s) : s;
    }

    private static double round(double v) {
        return Math.round(v * 10) / 10.0;
    }

    private static int pieces(ServerPlayer p, Theme theme) {
        int n = 0;
        for (ItemStack s : p.getArmorSlots()) if (!s.isEmpty() && Text.tag(s, "theme").equals(theme.id())) n++;
        return n;
    }

    static boolean fullSet(ServerPlayer p, Theme theme) {
        return pieces(p, theme) == 4;
    }

    /** What worn gear and the held weapon add to a stat. */
    static int bonus(ServerPlayer p, Stat stat) {
        int n = 0;
        for (ItemStack s : p.getArmorSlots()) if (!Text.tag(s, "gear").isEmpty()) n += rolls(s).getOrDefault(stat, 0);
        Kind held = kind(p.getMainHandItem());
        if (held != null && held.armor == null) n += rolls(p.getMainHandItem()).getOrDefault(stat, 0);
        for (Theme t : Theme.values()) if (t.stat == stat && pieces(p, t) >= 2) n += 10;
        return n;
    }

    /** The weapon's right-click power. */
    static void use(ServerPlayer p, ItemStack s) {
        Kind k = kind(s);
        Theme theme = theme(s);
        if (k == null || k.armor != null || theme == null || p.getCooldowns().isOnCooldown(k.base)) return;
        int mind = Stat.INTELLIGENCE.of(p);
        p.getCooldowns().addCooldown(k.base, (int) (k.cooldown * 20 * Relic.haste(mind)));
        float power = (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE) * (1 + 0.01f * mind);
        Vec3 look = p.getLookAngle(), flat = look.multiply(1, 0, 1).normalize();
        switch (k) {
            case BLADE -> Attacks.fan(p, p.getEyePosition().add(0, -0.4, 0), look, 3, 0.2f, power * 0.8f, theme);
            case GREATAXE -> Attacks.blast(p, p.position(), 4.5, 5, power * 1.4f, theme);
            case DAGGER -> {
                Relic.push(p, flat.scale(1.6).add(0, 0.2, 0));
                for (int i = 1; i < 5; i++) Attacks.blast(p, p.position().add(flat.scale(1.8 * i)), 1.4, 1 + i, power * 1.3f, theme);
            }
            case SCYTHE -> {
                for (LivingEntity e : Attacks.targets(p, p.getBoundingBox().inflate(7, 2, 7))) {
                    Relic.push(e, p.position().subtract(e.position()).multiply(0.2, 0, 0.2).add(0, 0.2, 0));
                    if (Attacks.hit(p, e, power, theme)) p.heal(1);
                }
                p.sweepAttack();
            }
            case STAFF -> Attacks.bolt(p, p.getEyePosition(), look.scale(1.2), power * (1.5f + 0.02f * mind), theme);
            default -> {}
        }
        p.swing(p.getUsedItemHand(), true);
        Sounds.play(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 0.8f);
    }

    // ---- Dungeon cores ----

    static ItemStack core(Theme t) {
        ItemStack s = Text.tag(new ItemStack(Items.DISC_FRAGMENT_5), "core", t.id());
        return Text.dress(s, t.color + "§l" + t.word + " Core", "§7Forge or improve " + t.word + " gear", "§7in the Forge tab of the menu");
    }

    static int cores(ServerPlayer p, Theme t) {
        return p.getInventory().items.stream().filter(s -> Text.tag(s, "core").equals(t.id())).mapToInt(ItemStack::getCount).sum();
    }

    /** Takes everything a forge job costs, or nothing and says what is missing. */
    private static boolean pay(ServerPlayer p, double money, long essence, Theme theme, int cores) {
        PlayerData d = PlayerData.of(p);
        String missing = d.stat("essence") < essence ? essence - d.stat("essence") + " more essence" : cores > 0 && cores(p, theme) < cores ? cores - cores(p, theme) + " more " + theme.word + " Cores" : null;
        if (missing != null) {
            Text.send(p, "§cYou need " + missing + ". §7Dungeons drop them.");
            Sounds.no(p);
            return false;
        }
        if (!Economy.charge(p, money)) return false;
        if (essence > 0) d.count(p, "essence", -essence);
        for (ItemStack s : p.getInventory().items) {
            if (cores <= 0) break;
            if (!Text.tag(s, "core").equals(theme.id())) continue;
            int n = Math.min(cores, s.getCount());
            s.shrink(n);
            cores -= n;
        }
        return true;
    }

    static long salvageValue(ItemStack s) {
        int rank = number(s, "rank") + 1, up = number(s, "up");
        return 5L * (tier(s).ordinal() + 1) * rank + 5L * up * (up + 1) / 2 * rank;
    }

    public static class ForgePage extends Gui.Page {
        private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        private int chosen;

        @Override
        public String title() {
            return "§8Gear Forge";
        }

        @Override
        String tab() {
            return "forge";
        }

        @Override
        public void draw(Gui g) {
            ServerPlayer p = g.player;
            PlayerData d = PlayerData.of(p);
            g.set(4, Text.look(Text.icon(Items.PRISMARINE_CRYSTALS, "§b§lEssence: §f" + d.stat("essence"), "§7Dungeon monsters drop it.", "§7Hold or wear your dungeon gear,", "§7then pick it below."), "essence"));
            for (int i = 0; i < SLOTS.length; i++) {
                ItemStack s = p.getItemBySlot(SLOTS[i]);
                boolean gear = kind(s) != null;
                ItemStack icon = gear ? s.copy() : Text.icon(Items.IRON_BARS, i == 0 ? "§7No dungeon weapon in hand" : "§7No dungeon " + new String[] {"helmet", "chestplate", "leggings", "boots"}[i - 1]);
                if (i == chosen) Text.tag(icon, "frame", "on");
                int n = i;
                g.set(11 + i, icon, c -> {
                    chosen = n;
                    g.redraw();
                });
            }
            ItemStack s = p.getItemBySlot(SLOTS[chosen]);
            if (kind(s) != null) jobs(g, p, s);
            else g.set(31, Text.look(Text.icon(Items.ANVIL, "§7Pick gear above"), "forge"));
            int rank = Dungeon.Rank.of(Leveling.level(d)).ordinal();
            double price = 2000 * (rank + 1) * (rank + 1);
            for (Theme t : Theme.values()) {
                g.set(36 + 2 * t.ordinal(), Text.look(Text.icon(Items.NETHER_STAR, t.color + "§lForge " + t.word + " gear", "§7A random piece at your rank,", "§7Uncommon or better", "",
                    "§7Price: §a" + Text.money(price) + "§7 and §f5 " + t.word + " Cores", "§7You have §f" + cores(p, t) + "§7 cores"), "core_" + t.id()), c -> {
                    if (pay(p, price, 0, t, 5)) {
                        Tier tier = Tier.roll(p.getRandom(), rank + 1);
                        Kind k = Kind.values()[p.getRandom().nextInt(Kind.values().length)];
                        found(p, make(p.getRandom(), k, t, tier == Tier.COMMON ? Tier.UNCOMMON : tier, rank));
                    }
                    g.redraw();
                });
            }
            long all = p.getInventory().items.stream().filter(x -> junk(p, x)).count();
            g.set(47, Text.look(Text.icon(Items.LAVA_BUCKET, "§cSalvage spares", "§7Turns every Common, Uncommon and", "§7Rare piece in your inventory into", "§7essence. Not what you hold or wear,", "§7nor upgraded or enchanted ones.",
                "§7Pieces: §f" + all), "forge_salvage"), c -> {
                long sum = 0;
                for (ItemStack x : p.getInventory().items) if (junk(p, x)) {
                    sum += salvageValue(x);
                    x.shrink(1);
                }
                gain(p, sum);
                g.redraw();
            });
            g.set(49, Text.icon(Items.OAK_DOOR, "§cBack"), c -> g.show(new Menus.MainPage()));
            g.set(53, Menus.balance(p));
            g.fill(0, Gui.SIZE - 1);
        }

        private static boolean junk(ServerPlayer p, ItemStack s) {
            return kind(s) != null && s != p.getMainHandItem() && tier(s).ordinal() <= Tier.RARE.ordinal() && number(s, "up") == 0 && s.getEnchantments().isEmpty();
        }

        private void jobs(Gui g, ServerPlayer p, ItemStack s) {
            Tier tier = tier(s);
            Theme theme = theme(s);
            int rank = number(s, "rank") + 1, up = number(s, "up"), t = tier.ordinal() + 1;
            job(g, s, 28, "§a§lUpgrade", "forge_upgrade", up >= MAX_UP ? "§6Fully upgraded" : null, "§7+4% to +" + (up + 1) + " of +" + MAX_UP, 500.0 * rank * rank * (up + 1), 10L * rank * (up + 1), theme, 0, () -> {
                Text.tag(s, "up", "" + (up + 1));
                PlayerData.of(p).count(p, "forged", 1);
            });
            job(g, s, 30, "§d§lReroll bonuses", "forge_reroll", tier == Tier.COMMON ? "§cCommon gear has none" : null, "§7New random stats", 1000.0 * rank, 20L * rank, theme, 0, () -> reroll(p.getRandom(), s));
            job(g, s, 32, "§6§lRaise tier", "forge_tier", tier == Tier.MYTHIC ? "§dAlready Mythic" : null, tier == Tier.MYTHIC ? "" : "§7Becomes " + Tier.values()[t].title(), 2500.0 * rank * t * t, 0, theme, 2 * t, () -> {
                Map<Stat, Integer> rolls = rolls(s);
                Text.tag(s, "tier", "" + t);
                addRoll(p.getRandom(), s, rolls, rolls.isEmpty());
                write(s, rolls);
                if (t >= Tier.LEGENDARY.ordinal()) PlayerData.of(p).count(p, "legendary", 1);
            });
            g.set(34, Text.look(Text.icon(Items.LAVA_BUCKET, "§c§lSalvage this", "§7Destroys it for §b" + salvageValue(s) + " essence", "§eShift-click §7to do it"), "forge_salvage"), c -> {
                if (!c.shift() || p.getItemBySlot(SLOTS[chosen]) != s) return;
                gain(p, salvageValue(s));
                p.setItemSlot(SLOTS[chosen], ItemStack.EMPTY);
                g.redraw();
            });
        }

        private void job(Gui g, ItemStack s, int slot, String name, String icon, String no, String about, double money, long essence, Theme theme, int cores, Runnable work) {
            g.set(slot, Text.look(Text.icon(Items.ANVIL, name, no != null ? new String[] {no} : new String[] {about, "", "§7Price: §a" + Text.money(money),
                essence > 0 ? "§7and §b" + essence + " essence" : null, cores > 0 ? "§7and §f" + cores + " " + theme.word + " Cores" : null}), icon), c -> {
                ServerPlayer p = g.player;
                // The piece could have been moved while the menu was open.
                if (no != null || p.getItemBySlot(SLOTS[chosen]) != s || !pay(p, money, essence, theme, cores)) {
                    if (no != null) Sounds.no(p);
                    return;
                }
                work.run();
                refresh(s);
                Sounds.play(p, SoundEvents.ANVIL_USE, 0.6f, 1.2f);
                g.redraw();
            });
        }

        private static void gain(ServerPlayer p, long essence) {
            if (essence <= 0) {
                Sounds.no(p);
                return;
            }
            PlayerData.of(p).count(p, "essence", essence);
            Text.send(p, "Salvaged for §b" + essence + " essence§7.");
            Sounds.play(p, SoundEvents.GRINDSTONE_USE, 0.7f, 1f);
        }
    }

    /** Hands over a piece and makes some noise about the good ones. */
    static void found(ServerPlayer p, ItemStack s) {
        Tier tier = tier(s);
        Text.send(p, "You found §f" + s.getHoverName().getString() + " §8(" + tier.title() + "§8)");
        Economy.give(p, s, 1);
        if (tier.ordinal() < Tier.LEGENDARY.ordinal()) return;
        PlayerData.of(p).count(p, "legendary", 1);
        Sounds.play(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
    }
}
