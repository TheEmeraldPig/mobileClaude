package com.theemeraldpig.skyblock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

/** Updating must never lose anything. The files in resources/v1 were written by the released version 1.0.0. */
public class UpdateTests implements FabricGameTest {
    private static Path oldFiles() throws IOException {
        Path dir = Files.createTempDirectory("skyblock-v1");
        for (String f : new String[] {"general.json", "shop.json", "crates.json", "challenges.json", "soloskyblock.dat"}) {
            try (InputStream in = UpdateTests.class.getResourceAsStream("/v1/" + f)) {
                Files.copy(in, dir.resolve(f));
            }
        }
        return dir;
    }

    private static Config.Category category(String id) {
        return Config.shop.stream().filter(c -> c.id.equals(id)).findFirst().orElse(null);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void oldConfigGetsNewThingsAndKeepsChanges(GameTestHelper h) throws IOException {
        Path dir = oldFiles();
        try {
            // The player made dirt expensive, stopped selling gravel and removed a crate.
            Path shop = dir.resolve("shop.json"), crates = dir.resolve("crates.json");
            String text = Files.readString(shop).replaceFirst("(\"item\": \"minecraft:dirt\",\\s*\"buy\": )[0-9.]+", "$199.0")
                .replaceFirst("\\{\\s*\"item\": \"minecraft:gravel\"[^}]*},", "");
            Files.writeString(shop, text);
            String c = Files.readString(crates);
            c = c.replaceFirst("\\{\\s*\"weight\": [0-9.]+,\\s*\"type\": \"item\",\\s*\"id\": \"minecraft:oak_log\"[^}]*},", "");
            h.assertFalse(c.contains("oak_log"), "the test could not delete the reward");
            Files.writeString(crates, c.replace("\"id\": \"epic\",\n    \"name\"", "\"id\": \"my_own\",\n    \"name\""));
            Files.writeString(dir.resolve("general.json"), Files.readString(dir.resolve("general.json")).replaceFirst("\"mobMaxStack\": \\d+", "\"mobMaxStack\": 77"));

            for (int round = 0; round < 2; round++) {
                Config.load(dir);
                h.assertTrue(category("robots") != null && category("addons") != null && category("enchants") != null && category("relics") != null, "new shop pages missing");
                h.assertTrue(Config.shop.stream().map(x -> x.id).distinct().count() == Config.shop.size(), "shop page added twice");
                h.assertTrue(Config.crate("gadget") != null && Config.crate("my_own") != null, "crates missing");
                h.assertTrue(Config.crate("epic") == null, "deleted crate came back");
                h.assertTrue(Config.crate("dungeon") != null && category("dungeon") != null && category("dungeon").items.size() == 15, "dungeon crate or blocks missing");
                List<Config.Reward> common = Config.crate("common").rewards;
                h.assertTrue(common.stream().filter(r -> "loot:0:0".equals(r.id)).count() == 1, "new crate reward missing or doubled");
                h.assertTrue(common.stream().noneMatch(r -> "minecraft:oak_log".equals(r.id)), "deleted crate reward came back");
                h.assertTrue(common.stream().filter(r -> r.type.equals("crate") && r.id.equals("rare")).count() == 1, "key reward should be one crate now");
                h.assertTrue(Config.challenges.stream().filter(x -> x.id.equals("robot1")).count() == 1, "new challenge missing or doubled");
                List<Config.ShopItem> blocks = category("blocks").items;
                h.assertTrue(blocks.stream().anyMatch(i -> i.item.equals("minecraft:dirt") && i.buy == 99), "changed price was reset");
                h.assertTrue(blocks.stream().noneMatch(i -> i.item.equals("minecraft:gravel")), "deleted item came back");
                h.assertTrue(Config.general.mobMaxStack == 77 && Config.general.maxRobots == 25, "general settings wrong");
            }
            try (var backups = Files.list(dir.resolve("backup"))) {
                h.assertTrue(backups.count() == 4, "each file should be backed up exactly once");
            }
            // Something deleted after the update stays away too.
            String updated = Files.readString(shop);
            h.assertTrue(updated.contains("robot:miner"), "update not written to shop.json");
            Files.writeString(shop, updated.replaceFirst("\\{\\s*\"special\": \"robot:miner\"[^}]*},", ""));
            Config.load(dir);
            h.assertTrue(category("robots").items.stream().noneMatch(i -> i.special.equals("robot:miner")), "deleted robot came back");
            // A file with a typo is left for the player to fix.
            Files.writeString(shop, "[ { oops");
            h.assertFalse(Config.load(dir).isEmpty(), "typo not reported");
            h.assertTrue(Files.readString(shop).equals("[ { oops"), "broken file was overwritten");
        } finally {
            Config.load();
        }
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void oldSaveLoads(GameTestHelper h) throws IOException {
        Path file = oldFiles().resolve("soloskyblock.dat");
        HolderLookup.Provider reg = h.getLevel().registryAccess();
        CompoundTag old = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompound("data");
        SkyData d = SkyData.load(old, reg);
        PlayerData p = d.players.values().iterator().next();
        h.assertTrue(p.balance == 1000 && p.stat("crates") == 1 && p.streak == 1 && p.joined, "player data lost");
        Placed s = d.placed.values().iterator().next();
        h.assertTrue(s.type.equals("minecraft:chicken") && s.count == 1 && s.radius == 4 && s.addons.isEmpty(), "spawner lost");
        h.assertTrue(d.main().made && d.main().home.getY() == 65 && d.players.containsKey(d.main().owner) && p.island == 0, "island lost");

        // One damaged entry doesn't take the rest with it.
        CompoundTag bad = old.copy();
        bad.getCompound("players").put("not a uuid", new CompoundTag());
        CompoundTag broken = new CompoundTag();
        broken.putString("dim", "NOT VALID!");
        bad.getList("placed", Tag.TAG_COMPOUND).add(0, broken);
        SkyData e = SkyData.load(bad, reg);
        h.assertTrue(e.players.size() == 1 && e.placed.size() == 1, "good entries lost with the bad ones");

        SkyData.backup(file);
        Path copy = file.resolveSibling("soloskyblock-1.0.0.bak");
        h.assertTrue(Files.mismatch(file, copy) == -1, "no backup");
        // Saves from this version need no backup.
        CompoundTag now = new CompoundTag();
        now.put("data", d.save(new CompoundTag(), reg));
        NbtIo.writeCompressed(now, file);
        Files.delete(copy);
        SkyData.backup(file);
        h.assertFalse(Files.exists(copy), "needless backup");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void damagedSavesComeBack(GameTestHelper h) throws java.io.IOException {
        var registries = h.getLevel().registryAccess();
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("ssb"), file = dir.resolve("soloskyblock.dat"), old = dir.resolve("soloskyblock.dat_old");
        SkyData d = new SkyData();
        java.util.UUID id = java.util.UUID.randomUUID();
        d.main().owner = id;
        d.main().made = true;
        PlayerData p = new PlayerData();
        p.balance = 77;
        d.players.put(id, p);
        d.save(file.toFile(), registries);
        d.save(file.toFile(), registries);
        h.assertTrue(java.nio.file.Files.exists(old) && !java.nio.file.Files.exists(dir.resolve("soloskyblock.dat_new")), "no copy kept");
        byte[] all = java.nio.file.Files.readAllBytes(file);
        // Half a file, an empty one and none at all.
        for (byte[] left : new byte[][] {java.util.Arrays.copyOf(all, all.length / 2), new byte[0], null}) {
            if (left == null) java.nio.file.Files.delete(file);
            else java.nio.file.Files.write(file, left);
            SkyData.backup(file);
            SkyData back = SkyData.load(net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.unlimitedHeap()).getCompound("data"), registries);
            h.assertTrue(id.equals(back.main().owner) && back.main().made && back.players.get(id).balance == 77, "islands lost");
        }
        h.succeed();
    }
}
