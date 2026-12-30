package com.theemeraldpig.skyblock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the config files contain when they are first written.
 *
 * Prices: with every bonus an item sells for up to 3x its base price, so nothing may be bought, crafted or
 * smelted for less than 3x what it sells for. SkyblockGameTests checks this against every recipe in the game.
 */
final class Defaults {
    private Defaults() {}

    // Everything 1.0.0 came with. Later versions write known.json; this is for players coming straight from that one.
    private static final Set<String> FIRST = Set.of(("shop:blocks shop:farming shop:mobs shop:ores shop:food shop:redstone shop:useful shop:decoration shop:spawners "
        + "crate:common crate:rare crate:epic crate:legendary crate:spawner "
        + "challenge:cobble1 challenge:cobble2 challenge:cobble3 challenge:log1 challenge:log2 challenge:ore1 challenge:ore2 "
        + "challenge:ore3 challenge:crop1 challenge:crop2 challenge:crop3 challenge:kill1 challenge:kill2 challenge:kill3 "
        + "challenge:kill4 challenge:blaze challenge:ender challenge:golem challenge:spawner1 challenge:spawner2 challenge:spawner3 "
        + "challenge:crate1 challenge:crate2 challenge:crate3 challenge:earn1 challenge:earn2 challenge:earn3 challenge:earn4 "
        + "challenge:level1 challenge:level2 challenge:level3 challenge:daily1 challenge:daily2").split(" "));

    /** Whether something was added after 1.0.0. New items in a page that 1.0.0 had already count as known. */
    static boolean addedSinceFirstVersion(String key) {
        int slash = key.indexOf('/');
        return !FIRST.contains(slash < 0 ? key : key.substring(0, slash));
    }

    /** Worst first. Gems below 0 makes it a staff rank. */
    static List<Config.Rank> ranks() {
        return new ArrayList<>(List.of(
            new Config.Rank("member", "", "gray", "minecraft:paper", 0, 2, 0, 0, false),
            new Config.Rank("vip", "&a[VIP]", "green", "minecraft:emerald", 50, 3, 10, 0, false),
            new Config.Rank("mvp", "&b[MVP]", "aqua", "minecraft:diamond", 500, 4, 20, 15, false),
            new Config.Rank("elite", "&d[ELITE]", "light_purple", "minecraft:amethyst_shard", 5_000, 5, 35, 30, true),
            new Config.Rank("legend", "&6&l[LEGEND]", "gold", "minecraft:nether_star", 50_000, 5, 50, 50, true),
            new Config.Rank("helper", "&3[Helper]", "dark_aqua", "minecraft:book", -1, 2, 0, 0, false),
            new Config.Rank("mod", "&2[Mod]", "dark_green", "minecraft:shield", -1, 2, 0, 0, false),
            new Config.Rank("admin", "&c[Admin]", "red", "minecraft:redstone", -1, 2, 0, 0, false),
            new Config.Rank("owner", "&4&l[Owner]", "dark_red", "minecraft:nether_star", -1, 2, 0, 0, false)));
    }

    // "item buy sell", 0 for not sold / not bought
    static List<Config.Category> shop() {
        List<Config.Category> all = new ArrayList<>();
        all.add(category("blocks", "§aBlocks", "grass_block", """
            dirt 4 0.1
            grass_block 12 0.2
            cobblestone 3 0.5
            stone 5 0.6
            sand 6 0.5
            red_sand 8 0.5
            gravel 6 0.5
            clay_ball 5 0.5
            andesite 5 0.4
            diorite 5 0.4
            granite 5 0.4
            deepslate 8 0.6
            cobbled_deepslate 6 0.5
            tuff 8 0.5
            calcite 12 0.5
            dripstone_block 12 0.5
            obsidian 60 6
            glass 9 0
            oak_log 12 2
            spruce_log 12 2
            birch_log 12 2
            jungle_log 12 2
            acacia_log 12 2
            dark_oak_log 12 2
            mangrove_log 12 2
            cherry_log 14 2
            crimson_stem 16 2
            warped_stem 16 2
            ice 40 0
            snow_block 12 0
            mycelium 60 0
            podzol 25 0
            moss_block 20 0
            netherrack 4 0.1
            soul_sand 20 0.5
            soul_soil 20 0.5
            basalt 8 0.4
            blackstone 8 0.4
            magma_block 40 0
            glowstone 60 0
            end_stone 20 0.5
            prismarine 45 0
            sea_lantern 90 0
            terracotta 12 0
            white_concrete 14 0
            white_wool 24 4
            bookshelf 160 0
            """));
        all.add(category("farming", "§eFarming", "wheat", """
            wheat_seeds 5 0.2
            wheat 20 3
            beetroot_seeds 6 0.2
            beetroot 18 2.5
            carrot 16 2
            potato 16 2
            baked_potato 20 2.2
            poisonous_potato 0 1
            melon_slice 8 0.8
            melon_seeds 15 0.2
            pumpkin 24 4
            pumpkin_seeds 15 0.2
            sugar_cane 20 3
            cactus 20 3
            bamboo 6 0.4
            kelp 8 0.5
            sweet_berries 14 1.5
            glow_berries 20 1.5
            cocoa_beans 20 2
            nether_wart 25 3.5
            chorus_fruit 30 4
            brown_mushroom 18 2
            red_mushroom 18 2
            honeycomb 60 8
            honey_bottle 60 6
            egg 10 1
            bone_meal 8 0.4
            oak_sapling 20 0.5
            spruce_sapling 20 0.5
            birch_sapling 20 0.5
            jungle_sapling 30 0.5
            acacia_sapling 20 0.5
            dark_oak_sapling 25 0.5
            cherry_sapling 40 0.5
            mangrove_propagule 30 0.5
            """));
        all.add(category("mobs", "§cMob Drops", "bone", """
            rotten_flesh 12 2.5
            bone 25 4
            arrow 12 1.5
            string 24 4
            spider_eye 30 6
            gunpowder 45 8
            slime_ball 55 10
            ender_pearl 120 20
            blaze_rod 130 20
            magma_cream 110 15
            ghast_tear 250 40
            feather 12 2
            leather 25 4
            rabbit_hide 8 1
            rabbit_foot 90 15
            ink_sac 20 3
            glow_ink_sac 40 6
            phantom_membrane 120 20
            shulker_shell 1500 200
            prismarine_shard 14 2
            prismarine_crystals 24 3
            turtle_scute 200 30
            wither_skeleton_skull 12000 2000
            nether_star 90000 15000
            totem_of_undying 6000 800
            """));
        all.add(category("ores", "§bOres & Minerals", "diamond", """
            coal 20 3
            charcoal 16 0.6
            raw_copper 14 2
            copper_ingot 16 2.2
            raw_iron 36 6
            iron_ingot 40 7
            iron_nugget 5 0.7
            raw_gold 55 10
            gold_ingot 60 11
            gold_nugget 8 1.2
            redstone 14 2
            lapis_lazuli 14 2
            quartz 24 4
            amethyst_shard 24 3
            diamond 400 70
            emerald 300 50
            netherite_scrap 4500 700
            ancient_debris 4500 700
            flint 9 1
            echo_shard 1500 0
            """));
        all.add(category("food", "§6Food", "cooked_beef", """
            bread 66 10
            apple 25 2
            golden_apple 600 0
            enchanted_golden_apple 25000 0
            golden_carrot 90 0
            beef 18 3
            cooked_beef 24 3.5
            porkchop 18 3
            cooked_porkchop 24 3.5
            chicken 13 2
            cooked_chicken 17 2.5
            mutton 16 2.5
            cooked_mutton 21 3
            rabbit 16 2.5
            cooked_rabbit 21 3
            cod 18 3
            cooked_cod 23 3.5
            salmon 20 3.5
            cooked_salmon 25 4
            tropical_fish 40 6
            pufferfish 40 6
            cake 250 0
            """));
        all.add(category("redstone", "§4Redstone", "redstone", """
            repeater 60 0
            comparator 90 0
            piston 90 0
            sticky_piston 150 0
            observer 100 0
            dispenser 140 0
            dropper 50 0
            hopper 320 0
            lever 10 0
            stone_button 6 0
            redstone_torch 18 0
            redstone_lamp 130 0
            tripwire_hook 40 0
            daylight_detector 110 0
            target 110 0
            note_block 60 0
            tnt 300 0
            rail 20 0
            powered_rail 80 0
            detector_rail 60 0
            minecart 220 0
            slime_block 520 0
            honey_block 260 0
            crafter 420 0
            """));
        all.add(category("useful", "§dUseful", "water_bucket", """
            bucket 130 0
            water_bucket 180 0
            lava_bucket 400 0
            chest 40 0
            barrel 40 0
            ender_chest 900 0
            shulker_box 3500 0
            furnace 30 0
            blast_furnace 260 0
            smoker 80 0
            campfire 70 0
            torch 6 0
            lantern 60 0
            ladder 10 0
            scaffolding 10 0
            anvil 1400 0
            grindstone 40 0
            brewing_stand 180 0
            enchanting_table 1300 0
            experience_bottle 60 0
            name_tag 400 0
            lead 90 0
            saddle 600 0
            shears 90 0
            fishing_rod 60 0
            flint_and_steel 60 0
            villager_spawn_egg 15000 0
            wolf_spawn_egg 5000 0
            cat_spawn_egg 5000 0
            horse_spawn_egg 8000 0
            bee_spawn_egg 6000 0
            axolotl_spawn_egg 8000 0
            elytra 150000 0
            trident 40000 0
            heart_of_the_sea 25000 0
            beacon 120000 0
            end_portal_frame 10000 0
            ender_eye 300 0
            """));
        all.add(category("decoration", "§5Decoration", "painting", """
            poppy 10 0
            dandelion 10 0
            cornflower 10 0
            lily_of_the_valley 10 0
            sunflower 18 0
            lilac 18 0
            rose_bush 18 0
            peony 18 0
            vine 10 0
            lily_pad 14 0
            short_grass 4 0
            fern 4 0
            azalea 20 0
            flowering_azalea 25 0
            spore_blossom 60 0
            painting 40 0
            item_frame 50 0
            armor_stand 80 0
            flower_pot 16 0
            white_bed 90 0
            white_banner 150 0
            white_carpet 17 0
            white_candle 60 0
            white_stained_glass 12 0
            iron_bars 20 0
            chain 60 0
            oak_leaves 6 0
            cherry_leaves 8 0
            pink_petals 10 0
            sea_pickle 25 0
            brain_coral_block 40 0
            bubble_coral_block 40 0
            fire_coral_block 40 0
            jukebox 460 0
            bell 700 0
            dragon_head 20000 0
            """));
        Config.Category spawners = category("spawners", "§d§lSpawners", "spawner", "");
        for (String line : """
            chicken 2000
            pig 4000
            zombie 5000
            sheep 6000
            spider 7000
            cow 8000
            skeleton 9000
            creeper 15000
            zombified_piglin 18000
            slime 20000
            magma_cube 25000
            witch 30000
            blaze 35000
            enderman 50000
            wither_skeleton 80000
            iron_golem 120000
            """.strip().split("\n")) {
            String[] w = line.strip().split(" ");
            spawners.items.add(new Config.ShopItem(null, "minecraft:" + w[0], Double.parseDouble(w[1]), 0));
        }
        all.add(spawners);
        all.add(specials("robots", "§b§lRobots", "dispenser", """
            robot:farmer 8000
            robot:miner 10000
            robot:lumberjack 12000
            robot:hunter 30000
            """));
        all.add(specials("addons", "§3§lSpawner Addons", "comparator", """
            addon:range 5000
            addon:still 7500
            addon:xp 8000
            addon:speed 20000
            addon:unbound 25000
            addon:amount 30000
            addon:drops 30000
            """));
        all.add(specials("enchants", "§d§lEnchanting", "enchanted_book", """
            mystery_book 6000
            repair_kit 10000
            scroll 75000
            book:telekinesis:1 5000
            book:harvester:1 4000
            book:vein_miner:1 8000
            book:timber:1 8000
            book:auto_smelt:1 10000
            book:key_finder:1 10000
            book:greed:1 10000
            book:stack_slayer:1 15000
            book:beheading:1 15000
            book:experience:1 6000
            book:swift:1 12000
            book:springs:1 8000
            book:vitality:1 25000
            """));
        all.add(specials("relics", "§6§lRelics", "echo_shard", """
            relic:home 1500
            relic:feather 4000
            elixir 5000
            relic:heart 10000
            relic:dagger 15000
            relic:staff 30000
            relic:whistle 50000
            """));
        all.add(category("dungeon", "§5§lDungeon Blocks", "crying_obsidian", """
            soloskyblock:crypt_rock 8 0
            soloskyblock:crypt_bricks 12 0
            soloskyblock:crypt_lamp 60 0
            soloskyblock:frost_rock 8 0
            soloskyblock:frost_bricks 12 0
            soloskyblock:frost_lamp 60 0
            soloskyblock:overgrown_rock 8 0
            soloskyblock:overgrown_bricks 12 0
            soloskyblock:overgrown_lamp 60 0
            soloskyblock:inferno_rock 8 0
            soloskyblock:inferno_bricks 12 0
            soloskyblock:inferno_lamp 60 0
            soloskyblock:void_rock 8 0
            soloskyblock:void_bricks 12 0
            soloskyblock:void_lamp 60 0
            """));
        return all;
    }

    private static Config.Category specials(String id, String name, String icon, String lines) {
        Config.Category c = category(id, name, icon, "");
        for (String line : lines.strip().split("\n")) {
            String[] w = line.strip().split(" ");
            c.items.add(Config.ShopItem.special(w[0], Double.parseDouble(w[1])));
        }
        return c;
    }

    private static Config.Category category(String id, String name, String icon, String lines) {
        Config.Category c = new Config.Category();
        c.id = id;
        c.name = name;
        c.icon = "minecraft:" + icon;
        for (String line : lines.split("\n")) {
            if (line.isBlank()) continue;
            String[] w = line.strip().split(" ");
            c.items.add(new Config.ShopItem(w[0].contains(":") ? w[0] : "minecraft:" + w[0], null, Double.parseDouble(w[1]), Double.parseDouble(w[2])));
        }
        return c;
    }

    static List<Config.Crate> crates() {
        List<Config.Crate> all = new ArrayList<>();
        all.add(crate("common", "Common", "§a", "lime_shulker_box", 2500,
            money(20, 500), money(10, 1200), item(14, "iron_ingot", 16), item(12, "cooked_beef", 24),
            item(12, "bone_meal", 32), item(8, "oak_log", 48), item(8, "gold_ingot", 8), item(5, "diamond", 2),
            gear(4, "iron_pickaxe", "§aMiner's Friend", "efficiency", 3, "unbreaking", 2),
            booster(4, 1.5, 10), spawner(2, "chicken", 1), box(1, "rare", 1)));
        all.add(crate("rare", "Rare", "§9", "blue_shulker_box", 12000,
            money(20, 3000), money(10, 7000), item(14, "diamond", 6), item(12, "golden_apple", 4),
            item(12, "experience_bottle", 32), item(8, "emerald", 12),
            gear(6, "diamond_pickaxe", "§9Deepcutter", "efficiency", 4, "unbreaking", 3, "fortune", 2),
            gear(6, "diamond_sword", "§9Mob Slicer", "sharpness", 4, "looting", 2, "unbreaking", 3),
            booster(5, 1.5, 20), spawner(3, "pig", 1), spawner(2, "zombie", 1), box(1.5, "epic", 1), wand(0.5)));
        all.add(crate("epic", "Epic", "§5", "purple_shulker_box", 50000,
            money(20, 12000), money(10, 30000), item(14, "diamond", 24), item(10, "netherite_scrap", 2),
            item(10, "enchanted_golden_apple", 1), item(8, "shulker_box", 2),
            gear(7, "diamond_chestplate", "§5Skyguard Plate", "protection", 4, "unbreaking", 3, "mending", 1),
            gear(7, "diamond_pickaxe", "§5Voidbreaker", "efficiency", 5, "unbreaking", 3, "fortune", 3, "mending", 1),
            booster(5, 2, 20), spawner(4, "skeleton", 1), spawner(3, "creeper", 1), box(1.5, "legendary", 1), wand(1.5)));
        all.add(crate("legendary", "Legendary", "§6", "yellow_shulker_box", 200000,
            money(20, 50000), money(8, 150000), item(12, "netherite_ingot", 2), item(8, "elytra", 1),
            item(8, "totem_of_undying", 3), item(6, "beacon", 1),
            gear(8, "netherite_sword", "§6§lReaper's Edge", "sharpness", 6, "looting", 5, "unbreaking", 5, "mending", 1),
            gear(8, "netherite_pickaxe", "§6§lWorldsplitter", "efficiency", 7, "fortune", 5, "unbreaking", 5, "mending", 1),
            booster(6, 2, 60), spawner(5, "blaze", 2), spawner(4, "enderman", 1), spawner(2, "iron_golem", 1), wand(5)));
        all.add(crate("spawner", "Spawner", "§d", "magenta_shulker_box", 25000,
            spawner(22, "chicken", 2), spawner(20, "pig", 2), spawner(16, "cow", 1), spawner(14, "sheep", 1),
            spawner(10, "skeleton", 1), spawner(7, "creeper", 1), spawner(5, "slime", 1), spawner(3, "blaze", 1),
            spawner(2, "enderman", 1), spawner(1, "iron_golem", 1)));
        all.add(crate("gadget", "Gadget", "§b", "light_blue_shulker_box", 15000,
            special(20, "mystery_book", 2), special(14, "repair_kit", 1), special(12, "addon:range", 1), special(10, "addon:still", 1),
            special(10, "addon:xp", 1), special(8, "robot:farmer", 1), special(7, "robot:miner", 1), special(5, "addon:speed", 1),
            special(4, "robot:lumberjack", 1), special(3, "addon:amount", 1), special(3, "addon:drops", 1),
            special(2, "robot:hunter", 1), special(2, "scroll", 1)));
        all.add(crate("dungeon", "Dungeon", "§3", "cyan_shulker_box", 40000,
            special(18, "loot:1:1", 1), special(16, "loot:2:2", 1), special(9, "loot:3:3", 1), special(3, "loot:4:4", 1), special(0.5, "loot:5:5", 1),
            special(8, "core:crypt", 3), special(8, "core:frost", 3), special(7, "core:overgrown", 3), special(6, "core:inferno", 3), special(5, "core:void", 3),
            special(8, "elixir", 2), special(5, "relic:heart", 1), special(3, "relic:staff", 1), special(2, "relic:whistle", 1), special(1, "relic:blade", 1)));
        more(all, "common", item(8, "apple", 32), item(8, "coal", 48), item(7, "redstone", 48), item(6, "lapis_lazuli", 24), item(5, "arrow", 64), item(5, "slime_ball", 12),
            item(4, "ender_pearl", 4), item(4, "name_tag", 2), gear(4, "iron_sword", "§aTraining Sword", "sharpness", 2, "unbreaking", 2),
            gear(3, "fishing_rod", "§aLucky Rod", "luck_of_the_sea", 2, "lure", 2), special(3, "loot:0:0", 1), special(1.5, "loot:1:0", 1), special(1, "mystery_book", 1),
            spawner(1, "pig", 1), booster(1, 2, 5));
        more(all, "rare", item(8, "gold_block", 4), item(7, "blaze_rod", 12), item(6, "ghast_tear", 4), item(6, "phantom_membrane", 8), item(5, "honey_bottle", 16),
            item(4, "ender_chest", 1), gear(5, "iron_chestplate", "§9Watchman's Plate", "protection", 4, "unbreaking", 3), gear(4, "bow", "§9Windpiercer", "power", 4, "unbreaking", 3),
            gear(4, "diamond_axe", "§9Timberfall", "efficiency", 4, "unbreaking", 3), special(5, "mystery_book", 1), special(4, "loot:1:1", 1), special(2.5, "loot:2:1", 1),
            special(3, "core:crypt", 2), special(3, "core:frost", 2), special(2, "elixir", 1), special(2, "repair_kit", 1), special(1, "relic:feather", 1));
        more(all, "epic", item(7, "emerald_block", 6), item(6, "netherite_ingot", 1), item(5, "wither_skeleton_skull", 1), item(4, "trident", 1), item(4, "totem_of_undying", 1),
            gear(6, "diamond_helmet", "§5Skyguard Helm", "protection", 4, "respiration", 3, "unbreaking", 3, "mending", 1),
            gear(6, "diamond_boots", "§5Cloudwalkers", "protection", 4, "feather_falling", 4, "unbreaking", 3, "mending", 1),
            gear(5, "bow", "§5Starfall", "power", 5, "infinity", 1, "punch", 2, "unbreaking", 3), special(5, "loot:2:3", 1), special(3, "loot:3:3", 1),
            special(4, "mystery_book", 3), special(4, "core:overgrown", 4), special(4, "core:inferno", 4), special(3, "elixir", 3), special(3, "addon:speed", 1),
            special(2, "relic:heart", 1), special(2, "relic:dagger", 1), special(1.5, "robot:hunter", 1));
        more(all, "legendary", item(6, "nether_star", 2), item(5, "diamond_block", 24), item(5, "enchanted_golden_apple", 5), item(3, "heavy_core", 1), item(3, "dragon_egg", 1),
            gear(6, "netherite_chestplate", "§6§lTitan's Heart", "protection", 6, "thorns", 3, "unbreaking", 5, "mending", 1),
            gear(6, "netherite_axe", "§6§lSkysplitter", "sharpness", 6, "efficiency", 7, "unbreaking", 5, "mending", 1), special(6, "loot:3:5", 1), special(4, "loot:4:5", 1),
            special(1, "loot:5:5", 1), special(5, "core:void", 8), special(5, "scroll", 2), special(4, "relic:whistle", 1), special(3, "relic:blade", 1),
            special(4, "addon:amount", 2), special(4, "addon:drops", 2), special(3, "elixir", 10));
        more(all, "spawner", spawner(9, "rabbit", 1), spawner(8, "spider", 1), spawner(6, "zombie", 2), spawner(3, "cow", 4), spawner(3, "creeper", 2), spawner(2, "witch", 1),
            special(6, "addon:range", 1), special(5, "addon:xp", 1), special(3, "addon:speed", 1), special(2, "addon:amount", 1));
        more(all, "gadget", special(6, "elixir", 1), special(5, "book:telekinesis:1", 1), special(5, "book:timber:1", 1), special(4, "book:vein_miner:1", 1), special(4, "book:auto_smelt:1", 1),
            special(3, "relic:feather", 1), special(2, "relic:heart", 1), special(2, "addon:unbound", 1), special(2, "loot:2:2", 1), wand(1));
        return all;
    }

    /** Rewards added to a crate after 1.3.0; see Reward.late. Put new ones here or in a crate, never remove or change old ones without need. */
    private static void more(List<Config.Crate> all, String id, Config.Reward... rewards) {
        for (Config.Reward r : rewards) r.late = true;
        for (Config.Crate c : all) if (c.id.equals(id)) c.rewards.addAll(List.of(rewards));
    }

    private static Config.Crate crate(String id, String name, String color, String icon, double price, Config.Reward... rewards) {
        Config.Crate c = new Config.Crate();
        c.id = id;
        c.name = name;
        c.color = color;
        c.icon = "minecraft:" + icon;
        c.keyPrice = price;
        c.rewards.addAll(List.of(rewards));
        return c;
    }

    private static Config.Reward reward(double weight, String type, String id, int count) {
        Config.Reward r = new Config.Reward();
        r.weight = weight;
        r.type = type;
        r.id = id;
        r.count = count;
        return r;
    }

    private static Config.Reward item(double w, String id, int n) { return reward(w, "item", "minecraft:" + id, n); }
    private static Config.Reward spawner(double w, String mob, int n) { return reward(w, "spawner", "minecraft:" + mob, n); }
    private static Config.Reward box(double w, String crate, int n) { return reward(w, "crate", crate, n); }
    private static Config.Reward special(double w, String id, int n) { return reward(w, "special", id, n); }
    private static Config.Reward wand(double w) { return reward(w, "wand", null, 1); }

    private static Config.Reward money(double w, double amount) {
        Config.Reward r = reward(w, "money", null, 1);
        r.money = amount;
        return r;
    }

    private static Config.Reward booster(double w, double boost, int minutes) {
        Config.Reward r = reward(w, "booster", null, 1);
        r.boost = boost;
        r.minutes = minutes;
        return r;
    }

    private static Config.Reward gear(double w, String id, String name, Object... enchants) {
        Config.Reward r = item(w, id, 1);
        r.name = name;
        Map<String, Integer> m = new HashMap<>();
        for (int i = 0; i < enchants.length; i += 2) m.put("minecraft:" + enchants[i], (Integer) enchants[i + 1]);
        r.enchants = m;
        return r;
    }

    // "id | name | icon | stat | target | money | crate key (or -)"
    static List<Config.Challenge> challenges() {
        List<Config.Challenge> all = new ArrayList<>();
        for (String line : """
            cobble1 | Getting Started | cobblestone | mine:minecraft:cobblestone | 64 | 200 | common
            cobble2 | Cobble Collector | cobblestone | mine:minecraft:cobblestone | 1000 | 1500 | common
            cobble3 | Cobble King | mossy_cobblestone | mine:minecraft:cobblestone | 10000 | 15000 | epic
            log1 | Lumberjack | oak_log | logs | 64 | 300 | common
            log2 | Forester | stripped_oak_log | logs | 1000 | 5000 | rare
            ore1 | Shiny! | coal_ore | ores | 50 | 1000 | common
            ore2 | Ore Hunter | iron_ore | ores | 500 | 6000 | rare
            ore3 | Deep Pockets | diamond_ore | ores | 5000 | 40000 | legendary
            crop1 | Green Thumb | wheat | crops | 64 | 300 | common
            crop2 | Farmer | hay_block | crops | 1000 | 5000 | rare
            crop3 | Harvest Lord | golden_hoe | crops | 10000 | 35000 | epic
            kill1 | Monster Slayer | wooden_sword | kills | 50 | 500 | common
            kill2 | Exterminator | iron_sword | kills | 1000 | 6000 | rare
            kill3 | Reaper | diamond_sword | kills | 10000 | 40000 | epic
            kill4 | Death Itself | netherite_sword | kills | 100000 | 250000 | legendary
            blaze | Fire Fighter | blaze_rod | kill:minecraft:blaze | 250 | 10000 | rare
            ender | Ender Ender | ender_pearl | kill:minecraft:enderman | 250 | 15000 | epic
            golem | Iron Maiden | iron_block | kill:minecraft:iron_golem | 250 | 25000 | epic
            spawner1 | Spawner Owner | spawner | spawners | 5 | 1500 | common
            spawner2 | Spawner Baron | spawner | spawners | 25 | 15000 | spawner
            spawner3 | Spawner Tycoon | spawner | spawners | 100 | 80000 | legendary
            crate1 | Lucky Dip | chest | crates | 5 | 500 | common
            crate2 | Crate Addict | ender_chest | crates | 50 | 10000 | epic
            crate3 | Unboxer | shulker_box | crates | 250 | 60000 | legendary
            earn1 | First Paycheck | gold_nugget | earned | 1000 | 250 | common
            earn2 | Making Bank | gold_ingot | earned | 25000 | 3000 | rare
            earn3 | Loaded | gold_block | earned | 500000 | 40000 | epic
            earn4 | Millionaire | emerald_block | earned | 5000000 | 300000 | legendary
            level1 | Home Improvement | grass_block | level | 10 | 1500 | common
            level2 | Island Architect | bricks | level | 50 | 15000 | rare
            level3 | Sky City | beacon | level | 200 | 100000 | legendary
            daily1 | Regular | clock | dailies | 7 | 5000 | rare
            daily2 | Devoted | clock | dailies | 30 | 50000 | legendary
            robot1 | Beep Boop | dispenser | robots | 1 | 1500 | gadget
            robot2 | Robot Army | observer | robots | 10 | 50000 | epic
            addon1 | Tinkerer | comparator | addons | 5 | 10000 | gadget
            enchant1 | Bookworm | enchanted_book | enchants | 5 | 5000 | gadget
            enchant2 | Overcharged | nether_star | scrolls | 5 | 60000 | legendary
            hunter1 | Awakened | iron_sword | hunter | 10 | 2000 | rare
            hunter2 | Elite Hunter | diamond_sword | hunter | 35 | 25000 | epic
            hunter3 | Monarch | netherite_sword | hunter | 100 | 500000 | legendary
            gate1 | Gate Crasher | ender_eye | gates | 1 | 1000 | common
            gate2 | Raider | ender_eye | gates | 25 | 30000 | epic
            gate3 | Dungeon Master | dragon_head | gates | 100 | 200000 | legendary
            boss1 | Boss Slayer | wither_skeleton_skull | bosses | 10 | 5000 | rare
            wave1 | Holding the Line | shield | waves | 25 | 6000 | rare
            wave2 | Last One Standing | shield | waves | 250 | 60000 | legendary
            forge1 | Blacksmith | anvil | forged | 5 | 3000 | rare
            forge2 | Master Smith | netherite_ingot | forged | 50 | 50000 | epic
            legend1 | Legendary | nether_star | legendary | 1 | 25000 | epic
            fish1 | Gone Fishing | fishing_rod | fish | 25 | 1500 | common
            fish2 | Angler | cod | fish | 250 | 12000 | rare
            fish3 | Sea Legend | pufferfish | fish | 1500 | 80000 | legendary
            cobble4 | Mountain Mover | deepslate | mine:minecraft:cobblestone | 50000 | 75000 | legendary
            iron1 | Iron Age | raw_iron | mine:minecraft:iron_ore | 100 | 3000 | common
            gold1 | Gold Rush | raw_gold | mine:minecraft:gold_ore | 50 | 6000 | rare
            diamond1 | Diamonds! | diamond | mine:minecraft:diamond_ore | 50 | 20000 | epic
            debris1 | From the Deep | ancient_debris | mine:minecraft:ancient_debris | 25 | 80000 | legendary
            log3 | Deforester | dark_oak_log | logs | 10000 | 40000 | epic
            crop4 | Feeding the World | golden_carrot | crops | 100000 | 200000 | legendary
            zombie1 | Undead Hunter | rotten_flesh | kill:minecraft:zombie | 100 | 2500 | common
            skeleton1 | Bone Collector | bone | kill:minecraft:skeleton | 200 | 6000 | rare
            creeper1 | Bomb Squad | gunpowder | kill:minecraft:creeper | 250 | 10000 | rare
            wither1 | Black Bones | wither_skeleton_skull | kill:minecraft:wither_skeleton | 500 | 50000 | legendary
            kill5 | One in a Million | dragon_head | kills | 1000000 | 1500000 | legendary
            clear_d | D-Rank Hunter | mossy_stone_bricks | clear:D | 3 | 5000 | rare
            clear_c | C-Rank Hunter | cut_sandstone | clear:C | 3 | 15000 | rare
            clear_b | B-Rank Hunter | deepslate_bricks | clear:B | 3 | 40000 | epic
            clear_a | A-Rank Hunter | polished_blackstone_bricks | clear:A | 3 | 100000 | legendary
            clear_s | S-Rank Hunter | purpur_block | clear:S | 3 | 300000 | legendary
            relic1 | Relic Master | echo_shard | relics | 250 | 15000 | epic
            robot3 | Full Automation | redstone_block | robots | 25 | 150000 | legendary
            spawner4 | Spawner Emperor | spawner | spawners | 500 | 400000 | legendary
            addon2 | Mad Engineer | redstone | addons | 50 | 75000 | epic
            earn5 | Billionaire's Path | diamond_block | earned | 100000000 | 2000000 | legendary
            """.strip().split("\n")) {
            String[] f = line.strip().split("\\s*\\|\\s*");
            all.add(new Config.Challenge(f[0], f[1], "minecraft:" + f[2], f[3], Long.parseLong(f[4]),
                Double.parseDouble(f[5]), f[6].equals("-") ? null : f[6]));
        }
        return all;
    }
}
